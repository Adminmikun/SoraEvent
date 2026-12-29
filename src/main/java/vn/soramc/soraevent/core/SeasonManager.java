package vn.soramc.soraevent.core;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import vn.soramc.soraevent.SoraEventPlugin;
import vn.soramc.soraevent.api.EventItemDefinition;
import vn.soramc.soraevent.api.SeasonDefinition;
import vn.soramc.soraevent.api.SeasonState;
import vn.soramc.soraevent.api.SoraEventAPI;
import vn.soramc.soraevent.storage.DatabaseManager;
import vn.soramc.soraevent.util.TimeUtil;

import java.time.ZonedDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Quản lý vòng đời tất cả các mùa sự kiện (cả mùa đang cài plugin phụ lẫn mùa cũ đọc từ SQLite snapshot).
 */
public final class SeasonManager implements SoraEventAPI {

    private final SoraEventPlugin plugin;
    private final DatabaseManager db;
    private final Map<String, SeasonDefinition> seasons = Collections.synchronizedMap(new LinkedHashMap<>());
    private final Map<String, EventItemDefinition> itemRegistry = new ConcurrentHashMap<>();
    private final Map<String, EventItemDefinition> legacyNoelIndex = new ConcurrentHashMap<>();

    public SeasonManager(SoraEventPlugin plugin, DatabaseManager db) {
        this.plugin = plugin;
        this.db = db;
    }

    public void loadSnapshotsFromDb() {
        Map<String, SeasonDefinition> loaded = db.loadAllSnapshots();
        for (SeasonDefinition def : loaded.values()) {
            putInMemory(def);
        }
        plugin.getLogger().info("Đã nạp " + loaded.size() + " mùa sự kiện từ SQLite snapshot (" + itemRegistry.size() + " vật phẩm).");
    }

    private void putInMemory(SeasonDefinition def) {
        seasons.put(def.getSeasonId(), def);
        if (def.getItems() != null) {
            for (EventItemDefinition item : def.getItems()) {
                if (item.getItemId() == null) continue;
                if (item.getSeasonId() == null || item.getSeasonId().isBlank()) {
                    item.setSeasonId(def.getSeasonId());
                }
                itemRegistry.put(item.getItemId(), item);
                if (item.getLegacyNoelId() != null && !item.getLegacyNoelId().isBlank()) {
                    legacyNoelIndex.put(item.getLegacyNoelId().toLowerCase(Locale.ROOT), item);
                }
            }
        }
    }

    @Override
    public void registerSeason(SeasonDefinition definition) {
        if (definition == null || definition.getSeasonId() == null || definition.getSeasonId().isBlank()) {
            throw new IllegalArgumentException("SeasonDefinition hoặc seasonId không được rỗng");
        }
        SeasonDefinition existing = seasons.get(definition.getSeasonId());
        if (existing != null && existing.getManualStateOverride() != null && definition.getManualStateOverride() == null) {
            definition.setManualStateOverride(existing.getManualStateOverride());
        }
        putInMemory(definition);
        db.runAsync(() -> db.saveSeasonSnapshot(definition));
        plugin.getLogger().info("Đã đăng ký mùa sự kiện: " + definition.getSeasonId() + " (" + definition.getItems().size() + " vật phẩm).");
    }

    public void setManualState(String seasonId, SeasonState state) {
        SeasonDefinition def = seasons.get(seasonId);
        if (def == null) return;
        def.setManualStateOverride(state);
        db.runAsync(() -> db.updateManualState(seasonId, state));
    }

    @Override
    public Optional<SeasonDefinition> getSeason(String seasonId) {
        return Optional.ofNullable(seasons.get(seasonId));
    }

    @Override
    public Collection<SeasonDefinition> getAllSeasons() {
        synchronized (seasons) { return List.copyOf(seasons.values()); }
    }

    public Optional<EventItemDefinition> getItemDefinition(String itemId) {
        if (itemId == null) return Optional.empty();
        return Optional.ofNullable(itemRegistry.get(itemId));
    }

    public Optional<EventItemDefinition> getByLegacyNoelId(String legacyId) {
        if (legacyId == null) return Optional.empty();
        return Optional.ofNullable(legacyNoelIndex.get(legacyId.toLowerCase(Locale.ROOT)));
    }

    public Collection<EventItemDefinition> getAllItems() {
        return Collections.unmodifiableCollection(itemRegistry.values());
    }

    /**
     * Tìm mùa ưu tiên hiển thị chính trong /event:
     * Ưu tiên ACTIVE -> PREVIEW -> mùa mới nhất khác DISABLED.
     */
    public Optional<SeasonDefinition> getFeaturedSeason() {
        SeasonDefinition previewCandidate = null;
        SeasonDefinition endedCandidate = null;
        for (SeasonDefinition def : getAllSeasons()) {
            SeasonState st = getSeasonState(def.getSeasonId());
            if (st == SeasonState.ACTIVE) return Optional.of(def);
            if (st == SeasonState.PREVIEW && previewCandidate == null) previewCandidate = def;
            if (st == SeasonState.ENDED) endedCandidate = def;
        }
        if (previewCandidate != null) return Optional.of(previewCandidate);
        return Optional.ofNullable(endedCandidate);
    }

    @Override
    public SeasonState getSeasonState(String seasonId) {
        SeasonDefinition def = seasons.get(seasonId);
        if (def == null) return SeasonState.DISABLED;
        if (def.getManualStateOverride() != null) {
            return def.getManualStateOverride();
        }
        ZonedDateTime now = TimeUtil.nowVn();
        ZonedDateTime previewStart = TimeUtil.parseIsoOrNull(def.getPreviewStartIso());
        ZonedDateTime activeStart = TimeUtil.parseIsoOrNull(def.getActiveStartIso());
        ZonedDateTime endTime = TimeUtil.parseIsoOrNull(def.getEndIso());

        if (endTime != null && !now.isBefore(endTime)) {
            return SeasonState.ENDED;
        }
        if (activeStart != null && !now.isBefore(activeStart)) {
            return SeasonState.ACTIVE;
        }
        if (previewStart != null && !now.isBefore(previewStart)) {
            return SeasonState.PREVIEW;
        }
        return SeasonState.DISABLED;
    }

    @Override
    public boolean canAccessPreview(Player player, String seasonId) {
        if (player == null) return false;
        return player.hasPermission("soraevent.admin")
                || player.hasPermission("soraevent.preview")
                || player.hasPermission("soraevent.preview." + seasonId);
    }

    @Override
    public void addPoints(UUID playerUuid, String playerName, String seasonId, int amount) {
        SeasonState state = getSeasonState(seasonId);
        if (state == SeasonState.DISABLED || state == SeasonState.ENDED) return;
        boolean preview = (state == SeasonState.PREVIEW);
        db.runAsync(() -> db.addPoints(playerUuid, playerName, seasonId, amount, preview));
    }

    @Override
    public int getPoints(UUID playerUuid, String seasonId) {
        return db.getPoints(playerUuid, seasonId);
    }

    @Override
    public Optional<ItemStack> createEventItem(String itemId, int level, boolean previewLocked, boolean trial, long trialExpireEpochMs) {
        Optional<EventItemDefinition> opt = getItemDefinition(itemId);
        if (opt.isEmpty()) return Optional.empty();
        return Optional.of(plugin.getItemFactory().createItem(opt.get(), level, previewLocked, trial, trialExpireEpochMs));
    }

    @Override
    public boolean giveEventItem(Player player, String itemId, int level, int amount) {
        Optional<EventItemDefinition> opt = getItemDefinition(itemId);
        if (opt.isEmpty()) return false;
        EventItemDefinition def = opt.get();
        SeasonState state = getSeasonState(def.getSeasonId());
        boolean previewLocked = (state == SeasonState.PREVIEW);

        ItemStack prototype = plugin.getItemFactory().createItem(def, level, previewLocked, false, 0L);
        int remaining = Math.max(1, amount);
        int maxStack = Math.max(1, prototype.getMaxStackSize());
        while (remaining > 0) {
            ItemStack chunk = prototype.clone();
            int give = Math.min(remaining, maxStack);
            chunk.setAmount(give);
            remaining -= give;
            Map<Integer, ItemStack> overflow = player.getInventory().addItem(chunk);
            if (!overflow.isEmpty()) {
                for (ItemStack extra : overflow.values()) {
                    player.getWorld().dropItemNaturally(player.getLocation(), extra);
                }
            }
        }
        // Tự động đóng dấu Sổ Sưu Tập khi nhận mới (không đóng dấu đồ dùng thử)
        if (def.isCodexTrackable() && !previewLocked) {
            unlockCodexAndNotify(player, def);
        }
        return true;
    }

    public void unlockCodexAndNotify(Player player, EventItemDefinition def) {
        if (player == null || def == null || !def.isCodexTrackable()) return;
        UUID uuid = player.getUniqueId();
        String seasonId = def.getSeasonId();
        String itemId = def.getItemId();
        db.runAsync(() -> {
            boolean newlyUnlocked = db.unlockCodexItem(uuid, seasonId, itemId);
            if (newlyUnlocked) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (!player.isOnline()) return;
                    String seasonName = getSeason(seasonId).map(SeasonDefinition::getDisplayName).orElse(seasonId);
                    String msg = plugin.getConfig().getString("messages.codex-unlocked",
                            "&a[Sổ Sưu Tập] &fBạn vừa đóng dấu vật phẩm &e%item% &fvào mùa &b%season%&f!");
                    msg = msg.replace("%item%", def.getDisplayName()).replace("%season%", seasonName);
                    player.sendMessage(vn.soramc.soraevent.util.TextUtil.color(
                            plugin.getConfig().getString("prefix", "") + msg));
                });
            }
        });
    }
}
