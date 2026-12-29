package vn.soramc.soraevent.legacy;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import vn.soramc.soraevent.SoraEventPlugin;
import vn.soramc.soraevent.api.CodexMilestone;
import vn.soramc.soraevent.api.EventItemDefinition;
import vn.soramc.soraevent.api.SeasonDefinition;
import vn.soramc.soraevent.api.SeasonState;
import vn.soramc.soraevent.api.SkillSpec;
import vn.soramc.soraevent.api.SkillType;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Cầu nối tương thích ngược (Legacy Bridge) cho plugin SoraNoelEvent cũ.
 * - Đăng ký sẵn định nghĩa mùa noel_2026 (Chùy Băng Giá, Kiếm Tuyết Noel) để xóa SoraNoelEvent.jar đồ vẫn sống 100%.
 * - Hỗ trợ lệnh /event admin import soranoel với bộ quét đệ quy thông minh mọi cấu trúc data.yml.
 */
public final class NoelLegacyBridge {

    public static final String NOEL_SEASON_ID = "noel_2026";
    private static final List<String> POINT_KEYS = List.of(
            "points", "point", "score", "scores", "diem", "snowflakes", "snowflake",
            "candy", "candies", "keo", "gifts", "gift", "qua", "total", "total_points",
            "total-points", "boss-damage", "boss_damage", "damage", "kills", "boss_kills",
            "boss-kills", "collected", "exp", "tokens", "xu"
    );
    private static final Set<String> IGNORED_NUMERIC_KEYS = Set.of(
            "last_claim", "last-claim", "cooldown", "timestamp", "updated_at", "created_at", "last_login"
    );

    public record ImportResult(int importedCount, boolean fileFound, List<String> detectedRootKeys) {}

    private final SoraEventPlugin plugin;

    public NoelLegacyBridge(SoraEventPlugin plugin) {
        this.plugin = plugin;
    }

    public void ensureNoelLegacySeasonRegistered() {
        if (plugin.getSeasonManager().getSeason(NOEL_SEASON_ID).isPresent()) {
            return;
        }
        SeasonDefinition noel = new SeasonDefinition()
                .setSeasonId(NOEL_SEASON_ID)
                .setDisplayName("&#72EFDD&lGIÁNG SINH BĂNG GIÁ 2026")
                .setSubtitle("&7Mùa kỷ niệm Noel 2026 (Legacy Bridge)")
                .setIconMaterial("SNOWBALL")
                .setManualStateOverride(SeasonState.ENDED)
                .setItems(List.of(
                        new EventItemDefinition()
                                .setItemId("noel_chuy_bang_gia")
                                .setSeasonId(NOEL_SEASON_ID)
                                .setLegacyNoelId("chuy_bang_gia")
                                .setMaterial("MACE")
                                .setDisplayName("&#80FFDB&lChùy Băng Giá Noel")
                                .setLore(List.of(
                                        "&7Vũ khí huyền thoại mùa Noel 2026",
                                        "&bKỹ năng: &fĐập Mace từ trên cao đóng băng & gây thêm sát thương",
                                        "&bLv.6+: &fĐánh thường có tỉ lệ đóng băng & làm chậm mục tiêu"
                                ))
                                .setGlowing(true)
                                .setLimited(true)
                                .setCodexTrackable(true)
                                .setSkills(List.of(
                                        new SkillSpec(SkillType.MACE_SMASH_FROST, 1, 1.0, 6.0, 100, 3, Map.of()),
                                        new SkillSpec(SkillType.FREEZE_SLOW, 6, 0.35, 2.0, 80, 4, Map.of()),
                                        new SkillSpec(SkillType.DROP_GLOW_NAME, 2, 1.0, 1.0, 0, 0, Map.of()),
                                        new SkillSpec(SkillType.PARTICLE_AURA, 4, 1.0, 1.0, 0, 0, Map.of("particle", "SNOWFLAKE", "count", "2"))
                                )),
                        new EventItemDefinition()
                                .setItemId("noel_kiem_tuyet")
                                .setSeasonId(NOEL_SEASON_ID)
                                .setLegacyNoelId("kiem_tuyet")
                                .setMaterial("NETHERITE_SWORD")
                                .setDisplayName("&#64DFDF&lKiếm Tuyết Mùa Đông")
                                .setLore(List.of(
                                        "&7Vũ khí mùa Noel 2026",
                                        "&bLv.6+: &fĐóng băng & làm chậm kẻ địch khi giao chiến"
                                ))
                                .setGlowing(true)
                                .setCodexTrackable(true)
                                .setSkills(List.of(
                                        new SkillSpec(SkillType.FREEZE_SLOW, 6, 0.30, 2.0, 70, 4, Map.of()),
                                        new SkillSpec(SkillType.DROP_GLOW_NAME, 2, 1.0, 1.0, 0, 0, Map.of()),
                                        new SkillSpec(SkillType.PARTICLE_AURA, 5, 1.0, 1.0, 0, 0, Map.of("particle", "SNOWFLAKE", "count", "2"))
                                ))
                ))
                .setCodexMilestones(List.of(
                        new CodexMilestone("noel_50", "Nhà Sưu Tầm Noel (50%)", 50, 250_000.0, null, List.of("soraevent admin token give %player% 5")),
                        new CodexMilestone("noel_100", "Huyền Thoại Băng Giá (100%)", 100, 500_000.0, null, List.of("soraevent admin token give %player% 15"))
                ));

        plugin.getSeasonManager().registerSeason(noel);
    }

    /**
     * Quét thông minh file plugins/SoraNoelEvent/data.yml (hỗ trợ nhiều cấu trúc lưu trữ khác nhau).
     * An toàn gọi từ async thread (không gọi blocking network lookup).
     */
    public ImportResult importFromSoraNoelDataYml() {
        File pluginsDir = plugin.getDataFolder().getParentFile();
        File dataFile = new File(new File(pluginsDir, "SoraNoelEvent"), "data.yml");
        if (!dataFile.exists()) {
            return new ImportResult(0, false, List.of());
        }

        YamlConfiguration yml = YamlConfiguration.loadConfiguration(dataFile);
        List<String> rootKeys = new ArrayList<>(yml.getKeys(false));

        Map<UUID, Integer> collectedPoints = new HashMap<>();
        Map<UUID, String> collectedNames = new HashMap<>();
        scanSectionForPlayers(yml, collectedPoints, collectedNames, 0);

        int imported = 0;
        for (Map.Entry<UUID, Integer> entry : collectedPoints.entrySet()) {
            UUID uuid = entry.getKey();
            int pts = entry.getValue();
            if (pts <= 0) continue;

            String name = collectedNames.get(uuid);
            if (name == null || name.isBlank()) {
                name = uuid.toString().substring(0, 8);
            }
            // Dùng setPointsAtLeast (idempotent) để chạy import lại 2 lần KHÔNG bao giờ bị nhân đôi điểm
            plugin.getDatabaseManager().setPointsAtLeast(uuid, name, NOEL_SEASON_ID, pts);
            imported++;
        }

        return new ImportResult(imported, true, rootKeys);
    }

    private void scanSectionForPlayers(ConfigurationSection section, Map<UUID, Integer> pointsMap, Map<UUID, String> namesMap, int depth) {
        if (section == null || depth > 4) return;

        for (String key : section.getKeys(false)) {
            UUID parsedUuid = tryParseUuid(key);
            if (parsedUuid != null) {
                int pts = extractPoints(section, key);
                if (pts > 0) {
                    pointsMap.merge(parsedUuid, pts, Integer::max);
                }
                ConfigurationSection sub = section.getConfigurationSection(key);
                if (sub != null) {
                    String n = sub.getString("name", sub.getString("player", sub.getString("username", null)));
                    if (n != null && !n.isBlank()) {
                        namesMap.put(parsedUuid, n);
                    }
                }
                continue;
            }

            ConfigurationSection child = section.getConfigurationSection(key);
            if (child != null) {
                scanSectionForPlayers(child, pointsMap, namesMap, depth + 1);
            }
        }
    }

    private int extractPoints(ConfigurationSection parent, String key) {
        if (parent.isInt(key)) return parent.getInt(key);
        if (parent.isLong(key)) return (int) Math.min(Integer.MAX_VALUE, parent.getLong(key));
        if (parent.isDouble(key)) return (int) Math.round(parent.getDouble(key));

        ConfigurationSection sec = parent.getConfigurationSection(key);
        if (sec == null) return 0;

        // 1. Ưu tiên đọc theo danh sách khóa điểm phổ biến
        for (String pk : POINT_KEYS) {
            if (sec.contains(pk)) {
                if (sec.isInt(pk)) return Math.max(0, sec.getInt(pk));
                if (sec.isDouble(pk)) return Math.max(0, (int) Math.round(sec.getDouble(pk)));
                if (sec.isLong(pk)) return (int) Math.max(0, Math.min(Integer.MAX_VALUE, sec.getLong(pk)));
            }
        }

        // 2. Fallback: tìm khóa số dương hợp lệ bất kỳ trong section của người chơi (bỏ qua timestamp)
        int best = 0;
        for (String k : sec.getKeys(false)) {
            String lower = k.toLowerCase(Locale.ROOT);
            if (IGNORED_NUMERIC_KEYS.contains(lower) || lower.contains("time") || lower.contains("date")) continue;
            if (sec.isInt(k)) {
                int v = sec.getInt(k);
                if (v > best && v < 100_000_000) best = v;
            } else if (sec.isDouble(k)) {
                int v = (int) Math.round(sec.getDouble(k));
                if (v > best && v < 100_000_000) best = v;
            }
        }
        return best;
    }

    private UUID tryParseUuid(String raw) {
        if (raw == null || raw.length() != 36) return null;
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
