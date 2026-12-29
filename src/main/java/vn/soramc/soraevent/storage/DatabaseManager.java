package vn.soramc.soraevent.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.bukkit.plugin.Plugin;
import vn.soramc.soraevent.api.SeasonDefinition;
import vn.soramc.soraevent.api.SeasonState;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

/**
 * Quản lý cơ sở dữ liệu SQLite (chế độ WAL) bất đồng bộ theo season_id.
 * Lưu snapshot định nghĩa mùa, điểm số, top, Sổ Sưu Tập, giới hạn mua Shop và cooldown mượn đồ thử.
 */
public final class DatabaseManager {

    private final Plugin plugin;
    private final Gson gson = new GsonBuilder().disableHtmlEscaping().create();
    private final ExecutorService dbExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "SoraEvent-SQLite");
        t.setDaemon(true);
        return t;
    });
    private Connection connection;

    public record LeaderboardEntry(UUID uuid, String playerName, int points) {}

    public DatabaseManager(Plugin plugin) {
        this.plugin = plugin;
    }

    public void init() throws SQLException {
        File dataFolder = plugin.getDataFolder();
        if (!dataFolder.exists()) {
            dataFolder.mkdirs();
        }
        File dbFile = new File(dataFolder, "soraevent.db");
        String url = "jdbc:sqlite:" + dbFile.getAbsolutePath();
        connection = DriverManager.getConnection(url);

        try (Statement st = connection.createStatement()) {
            st.execute("PRAGMA journal_mode=WAL;");
            st.execute("PRAGMA synchronous=NORMAL;");
            st.execute("PRAGMA busy_timeout=5000;");

            // Snapshot định nghĩa các mùa để xóa plugin phụ vẫn giữ nguyên đồ & kỹ năng
            st.execute("""
                CREATE TABLE IF NOT EXISTS season_snapshots (
                    season_id TEXT PRIMARY KEY,
                    json_data TEXT NOT NULL,
                    manual_state TEXT,
                    updated_at INTEGER NOT NULL
                );
            """);

            // Điểm số & trạng thái tham gia theo mùa (tách điểm PREVIEW và điểm ACTIVE)
            st.execute("""
                CREATE TABLE IF NOT EXISTS player_season_stats (
                    uuid TEXT NOT NULL,
                    season_id TEXT NOT NULL,
                    player_name TEXT NOT NULL,
                    points INTEGER NOT NULL DEFAULT 0,
                    preview_points INTEGER NOT NULL DEFAULT 0,
                    preview_participated INTEGER NOT NULL DEFAULT 0,
                    pioneer_claimed INTEGER NOT NULL DEFAULT 0,
                    updated_at INTEGER NOT NULL,
                    PRIMARY KEY (uuid, season_id)
                );
            """);

            // Xu Hồi Ức dùng chung toàn cục cho Kho Hồi Ức
            st.execute("""
                CREATE TABLE IF NOT EXISTS player_legacy_tokens (
                    uuid TEXT PRIMARY KEY,
                    player_name TEXT NOT NULL,
                    tokens INTEGER NOT NULL DEFAULT 0,
                    updated_at INTEGER NOT NULL
                );
            """);

            // Sổ Sưu Tập (Event Codex)
            st.execute("""
                CREATE TABLE IF NOT EXISTS player_codex (
                    uuid TEXT NOT NULL,
                    season_id TEXT NOT NULL,
                    item_id TEXT NOT NULL,
                    unlocked_at INTEGER NOT NULL,
                    PRIMARY KEY (uuid, season_id, item_id)
                );
            """);

            // Mốc thưởng Sổ Sưu Tập đã nhận
            st.execute("""
                CREATE TABLE IF NOT EXISTS player_codex_claims (
                    uuid TEXT NOT NULL,
                    season_id TEXT NOT NULL,
                    milestone_id TEXT NOT NULL,
                    claimed_at INTEGER NOT NULL,
                    PRIMARY KEY (uuid, season_id, milestone_id)
                );
            """);

            // Giới hạn mua Shop (theo ngày UTC+7 hoặc toàn mùa với day_key = 'ALL')
            st.execute("""
                CREATE TABLE IF NOT EXISTS player_shop_limits (
                    uuid TEXT NOT NULL,
                    season_id TEXT NOT NULL,
                    offer_id TEXT NOT NULL,
                    day_key TEXT NOT NULL,
                    bought_count INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY (uuid, season_id, offer_id, day_key)
                );
            """);

            // Cooldown mượn đồ dùng thử pha PREVIEW
            st.execute("""
                CREATE TABLE IF NOT EXISTS player_trial_cooldowns (
                    uuid TEXT NOT NULL,
                    season_id TEXT NOT NULL,
                    item_id TEXT NOT NULL,
                    cooldown_until INTEGER NOT NULL,
                    PRIMARY KEY (uuid, season_id, item_id)
                );
            """);

            st.execute("CREATE INDEX IF NOT EXISTS idx_stats_season_points ON player_season_stats (season_id, points DESC);");
            ensureColumnExists(st, "player_season_stats", "pioneer_claimed", "INTEGER NOT NULL DEFAULT 0");
        }
    }

    public void close() {
        dbExecutor.shutdown();
        try {
            if (!dbExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                dbExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            dbExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        synchronized (this) {
            if (connection != null) {
                try {
                    connection.close();
                } catch (SQLException e) {
                    plugin.getLogger().log(Level.WARNING, "Lỗi đóng SQLite SoraEvent", e);
                }
            }
        }
    }

    public void runAsync(Runnable task) {
        dbExecutor.submit(() -> {
            try {
                task.run();
            } catch (Throwable t) {
                plugin.getLogger().log(Level.SEVERE, "Lỗi tác vụ SQLite bất đồng bộ", t);
            }
        });
    }

    public synchronized void saveSeasonSnapshot(SeasonDefinition def) {
        String sql = """
            INSERT INTO season_snapshots (season_id, json_data, manual_state, updated_at)
            VALUES (?, ?, ?, ?)
            ON CONFLICT(season_id) DO UPDATE SET
                json_data = excluded.json_data,
                manual_state = COALESCE(season_snapshots.manual_state, excluded.manual_state),
                updated_at = excluded.updated_at
        """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, def.getSeasonId());
            ps.setString(2, gson.toJson(def));
            ps.setString(3, def.getManualStateOverride() != null ? def.getManualStateOverride().name() : null);
            ps.setLong(4, System.currentTimeMillis());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Không thể lưu snapshot mùa " + def.getSeasonId(), e);
        }
    }

    public synchronized void updateManualState(String seasonId, SeasonState state) {
        String sql = "UPDATE season_snapshots SET manual_state = ?, updated_at = ? WHERE season_id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, state != null ? state.name() : null);
            ps.setLong(2, System.currentTimeMillis());
            ps.setString(3, seasonId);
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Không thể cập nhật trạng thái mùa " + seasonId, e);
        }
    }

    public synchronized Map<String, SeasonDefinition> loadAllSnapshots() {
        Map<String, SeasonDefinition> map = new LinkedHashMap<>();
        String sql = "SELECT season_id, json_data, manual_state FROM season_snapshots ORDER BY updated_at ASC";
        try (Statement st = connection.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                String json = rs.getString("json_data");
                String manual = rs.getString("manual_state");
                SeasonDefinition def = gson.fromJson(json, SeasonDefinition.class);
                if (def != null && def.getSeasonId() != null) {
                    if (manual != null && !manual.isBlank()) {
                        try {
                            def.setManualStateOverride(SeasonState.valueOf(manual));
                        } catch (IllegalArgumentException ignored) {}
                    }
                    map.put(def.getSeasonId(), def);
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Không thể đọc danh sách snapshot mùa", e);
        }
        return map;
    }

    public synchronized void addPoints(UUID uuid, String playerName, String seasonId, int amount, boolean previewMode) {
        String sql = previewMode
                ? """
                    INSERT INTO player_season_stats (uuid, season_id, player_name, points, preview_points, preview_participated, updated_at)
                    VALUES (?, ?, ?, 0, MAX(0, ?), 1, ?)
                    ON CONFLICT(uuid, season_id) DO UPDATE SET
                        player_name = excluded.player_name,
                        preview_points = MAX(0, player_season_stats.preview_points + excluded.preview_points),
                        preview_participated = 1,
                        updated_at = excluded.updated_at
                  """
                : """
                    INSERT INTO player_season_stats (uuid, season_id, player_name, points, preview_points, preview_participated, updated_at)
                    VALUES (?, ?, ?, MAX(0, ?), 0, 0, ?)
                    ON CONFLICT(uuid, season_id) DO UPDATE SET
                        player_name = excluded.player_name,
                        points = MAX(0, player_season_stats.points + excluded.points),
                        updated_at = excluded.updated_at
                  """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, seasonId);
            ps.setString(3, playerName);
            ps.setInt(4, amount);
            ps.setLong(5, System.currentTimeMillis());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Lỗi cộng điểm sự kiện", e);
        }
    }

    public synchronized int getPoints(UUID uuid, String seasonId) {
        String sql = "SELECT points FROM player_season_stats WHERE uuid = ? AND season_id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, seasonId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt("points") : 0;
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Lỗi đọc dữ liệu số từ SQLite", e);
            return 0;
        }
    }

    public synchronized int getPreviewPoints(UUID uuid, String seasonId) {
        String sql = "SELECT preview_points FROM player_season_stats WHERE uuid = ? AND season_id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, seasonId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt("preview_points") : 0;
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Lỗi đọc dữ liệu số từ SQLite", e);
            return 0;
        }
    }

    public synchronized List<LeaderboardEntry> getTopPlayers(String seasonId, int limit) {
        List<LeaderboardEntry> list = new ArrayList<>();
        String sql = """
            SELECT uuid, player_name, points
            FROM player_season_stats
            WHERE season_id = ? AND points > 0
            ORDER BY points DESC, updated_at ASC
            LIMIT ?
        """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, seasonId);
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new LeaderboardEntry(
                            UUID.fromString(rs.getString("uuid")),
                            rs.getString("player_name"),
                            rs.getInt("points")
                    ));
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Lỗi đọc bảng xếp hạng mùa " + seasonId, e);
        }
        return list;
    }

    public synchronized int getLegacyTokens(UUID uuid) {
        String sql = "SELECT tokens FROM player_legacy_tokens WHERE uuid = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt("tokens") : 0;
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Lỗi đọc dữ liệu số từ SQLite", e);
            return 0;
        }
    }

    public synchronized void addLegacyTokens(UUID uuid, String playerName, int delta) {
        String sql = """
            INSERT INTO player_legacy_tokens (uuid, player_name, tokens, updated_at)
            VALUES (?, ?, MAX(0, ?), ?)
            ON CONFLICT(uuid) DO UPDATE SET
                player_name = excluded.player_name,
                tokens = MAX(0, player_legacy_tokens.tokens + ?),
                updated_at = excluded.updated_at
        """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, playerName);
            ps.setInt(3, delta);
            ps.setLong(4, System.currentTimeMillis());
            ps.setInt(5, delta);
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Lỗi cập nhật Xu Hồi Ức", e);
        }
    }

    public synchronized boolean unlockCodexItem(UUID uuid, String seasonId, String itemId) {
        String sql = "INSERT OR IGNORE INTO player_codex (uuid, season_id, item_id, unlocked_at) VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, seasonId);
            ps.setString(3, itemId);
            ps.setLong(4, System.currentTimeMillis());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Lỗi kiểm tra/ghi trạng thái SQLite", e);
            return false;
        }
    }

    public synchronized Set<String> getUnlockedCodexItems(UUID uuid, String seasonId) {
        Set<String> set = new HashSet<>();
        String sql = "SELECT item_id FROM player_codex WHERE uuid = ? AND season_id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, seasonId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    set.add(rs.getString("item_id"));
                }
            }
        } catch (SQLException e) { plugin.getLogger().log(Level.WARNING, "Lỗi truy vấn SQLite", e); }
        return set;
    }

    public synchronized boolean hasClaimedCodexMilestone(UUID uuid, String seasonId, String milestoneId) {
        String sql = "SELECT 1 FROM player_codex_claims WHERE uuid = ? AND season_id = ? AND milestone_id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, seasonId);
            ps.setString(3, milestoneId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Lỗi kiểm tra/ghi trạng thái SQLite", e);
            return false;
        }
    }

    public synchronized boolean claimCodexMilestone(UUID uuid, String seasonId, String milestoneId) {
        String sql = "INSERT OR IGNORE INTO player_codex_claims (uuid, season_id, milestone_id, claimed_at) VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, seasonId);
            ps.setString(3, milestoneId);
            ps.setLong(4, System.currentTimeMillis());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Lỗi kiểm tra/ghi trạng thái SQLite", e);
            return false;
        }
    }

    public synchronized int getShopBoughtCount(UUID uuid, String seasonId, String offerId, String dayKey) {
        String sql = "SELECT bought_count FROM player_shop_limits WHERE uuid = ? AND season_id = ? AND offer_id = ? AND day_key = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, seasonId);
            ps.setString(3, offerId);
            ps.setString(4, dayKey);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt("bought_count") : 0;
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Lỗi đọc dữ liệu số từ SQLite", e);
            return 0;
        }
    }

    public synchronized void incrementShopBoughtCount(UUID uuid, String seasonId, String offerId, String dayKey, int delta) {
        if (delta <= 0) return;
        String sql = """
            INSERT INTO player_shop_limits (uuid, season_id, offer_id, day_key, bought_count)
            VALUES (?, ?, ?, ?, ?)
            ON CONFLICT(uuid, season_id, offer_id, day_key) DO UPDATE SET
                bought_count = player_shop_limits.bought_count + excluded.bought_count
        """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, seasonId);
            ps.setString(3, offerId);
            ps.setString(4, dayKey);
            ps.setInt(5, delta);
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Lỗi lưu giới hạn mua Shop", e);
        }
    }

    public synchronized long getTrialCooldownUntil(UUID uuid, String seasonId, String itemId) {
        String sql = "SELECT cooldown_until FROM player_trial_cooldowns WHERE uuid = ? AND season_id = ? AND item_id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, seasonId);
            ps.setString(3, itemId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong("cooldown_until") : 0L;
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Lỗi đọc cooldown từ SQLite", e);
            return 0L;
        }
    }

    public synchronized void setTrialCooldownUntil(UUID uuid, String seasonId, String itemId, long cooldownUntilEpochMs) {
        String sql = """
            INSERT INTO player_trial_cooldowns (uuid, season_id, item_id, cooldown_until)
            VALUES (?, ?, ?, ?)
            ON CONFLICT(uuid, season_id, item_id) DO UPDATE SET
                cooldown_until = excluded.cooldown_until
        """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, seasonId);
            ps.setString(3, itemId);
            ps.setLong(4, cooldownUntilEpochMs);
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Lỗi lưu cooldown mượn đồ thử", e);
        }
    }

    public synchronized void markPreviewParticipated(UUID uuid, String playerName, String seasonId) {
        String sql = """
            INSERT INTO player_season_stats (uuid, season_id, player_name, points, preview_points, preview_participated, pioneer_claimed, updated_at)
            VALUES (?, ?, ?, 0, 0, 1, 0, ?)
            ON CONFLICT(uuid, season_id) DO UPDATE SET
                player_name = excluded.player_name,
                preview_participated = 1,
                updated_at = excluded.updated_at
        """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, seasonId);
            ps.setString(3, playerName);
            ps.setLong(4, System.currentTimeMillis());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Lỗi đánh dấu tham gia PREVIEW", e);
        }
    }

    public synchronized boolean tryClaimPioneerReward(UUID uuid, String seasonId) {
        String sql = """
            UPDATE player_season_stats
            SET pioneer_claimed = 1, updated_at = ?
            WHERE uuid = ? AND season_id = ? AND preview_participated = 1 AND pioneer_claimed = 0
        """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, System.currentTimeMillis());
            ps.setString(2, uuid.toString());
            ps.setString(3, seasonId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Lỗi nhận Quà Người Tiên Phong", e);
            return false;
        }
    }

    private void ensureColumnExists(Statement st, String table, String column, String definition) throws SQLException {
        if (!table.matches("^[a-zA-Z0-9_]+$") || !column.matches("^[a-zA-Z0-9_]+$")) {
            throw new IllegalArgumentException("Tên bảng/cột SQLite không hợp lệ");
        }
        boolean found = false;
        try (ResultSet rs = st.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("name"))) {
                    found = true;
                    break;
                }
            }
        }
        if (!found) {
            st.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        }
    }

    public synchronized void setPointsAtLeast(UUID uuid, String playerName, String seasonId, int minPoints) {
        if (minPoints <= 0) return;
        String sql = """
            INSERT INTO player_season_stats (uuid, season_id, player_name, points, preview_points, preview_participated, pioneer_claimed, updated_at)
            VALUES (?, ?, ?, ?, 0, 0, 0, ?)
            ON CONFLICT(uuid, season_id) DO UPDATE SET
                player_name = excluded.player_name,
                points = MAX(player_season_stats.points, excluded.points),
                updated_at = excluded.updated_at
        """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, seasonId);
            ps.setString(3, playerName);
            ps.setInt(4, minPoints);
            ps.setLong(5, System.currentTimeMillis());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Lỗi nhập điểm idempotent cho " + playerName, e);
        }
    }

    public synchronized String tryReserveShopPurchase(UUID uuid, String playerName, String seasonId, String offerId,
                                                      String dayKey, int dailyLimit, int seasonLimit,
                                                      int pointCost, int tokenCost) {
        try {
            connection.setAutoCommit(false);
            if (dailyLimit > 0 && getShopBoughtCount(uuid, seasonId, offerId, dayKey) >= dailyLimit) {
                connection.rollback();
                return "LIMIT";
            }
            if (seasonLimit > 0 && getShopBoughtCount(uuid, seasonId, offerId, "ALL") >= seasonLimit) {
                connection.rollback();
                return "LIMIT";
            }
            if (pointCost > 0) {
                try (PreparedStatement ps = connection.prepareStatement(
                        "UPDATE player_season_stats SET points = points - ?, updated_at = ? WHERE uuid = ? AND season_id = ? AND points >= ?")) {
                    ps.setInt(1, pointCost);
                    ps.setLong(2, System.currentTimeMillis());
                    ps.setString(3, uuid.toString());
                    ps.setString(4, seasonId);
                    ps.setInt(5, pointCost);
                    if (ps.executeUpdate() <= 0) {
                        connection.rollback();
                        return "POINTS";
                    }
                }
            }
            if (tokenCost > 0) {
                try (PreparedStatement ps = connection.prepareStatement(
                        "UPDATE player_legacy_tokens SET tokens = tokens - ?, updated_at = ? WHERE uuid = ? AND tokens >= ?")) {
                    ps.setInt(1, tokenCost);
                    ps.setLong(2, System.currentTimeMillis());
                    ps.setString(3, uuid.toString());
                    ps.setInt(4, tokenCost);
                    if (ps.executeUpdate() <= 0) {
                        connection.rollback();
                        return "TOKENS";
                    }
                }
            }
            if (dailyLimit > 0) incrementShopBoughtCount(uuid, seasonId, offerId, dayKey, 1);
            if (seasonLimit > 0) incrementShopBoughtCount(uuid, seasonId, offerId, "ALL", 1);
            connection.commit();
            return "OK";
        } catch (SQLException e) {
            try { connection.rollback(); } catch (SQLException ex) { plugin.getLogger().log(Level.WARNING, "Rollback SQLite thất bại", ex); }
            plugin.getLogger().log(Level.SEVERE, "Lỗi giao dịch mua Shop nguyên tử", e);
            return "ERROR";
        } finally {
            try { connection.setAutoCommit(true); } catch (SQLException ex) { plugin.getLogger().log(Level.WARNING, "Lỗi bật lại autoCommit SQLite", ex); }
        }
    }
}
