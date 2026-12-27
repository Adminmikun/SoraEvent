package vn.soramc.soraevent.core;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import vn.soramc.soraevent.SoraEventPlugin;
import vn.soramc.soraevent.api.SeasonDefinition;
import vn.soramc.soraevent.api.SeasonState;
import vn.soramc.soraevent.util.TextUtil;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Giám sát vòng đời mùa theo đồng hồ UTC+7:
 * - Gửi thông báo Chat + Âm thanh (không dùng Title) toàn server khi mùa chuyển sang PREVIEW / ACTIVE / ENDED.
 * - Tự động gỡ khóa preview_locked và phát Quà Người Tiên Phong cho rank cao khi mùa mở ACTIVE.
 */
public final class SeasonLifecycleTask {

    private final SoraEventPlugin plugin;
    private final Map<String, SeasonState> lastKnownStates = new ConcurrentHashMap<>();
    private BukkitTask task;

    public SeasonLifecycleTask(SoraEventPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        for (SeasonDefinition def : plugin.getSeasonManager().getAllSeasons()) {
            lastKnownStates.put(def.getSeasonId(), plugin.getSeasonManager().getSeasonState(def.getSeasonId()));
        }
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 300L, 300L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    public void notifyManualStateChange(SeasonDefinition def, SeasonState newState) {
        if (def == null || newState == null) return;
        SeasonState old = lastKnownStates.put(def.getSeasonId(), newState);
        if (old != newState) {
            handleStateTransition(def, newState);
        }
    }

    private void tick() {
        for (SeasonDefinition def : plugin.getSeasonManager().getAllSeasons()) {
            SeasonState current = plugin.getSeasonManager().getSeasonState(def.getSeasonId());
            SeasonState previous = lastKnownStates.put(def.getSeasonId(), current);
            if (previous != null && previous != current) {
                handleStateTransition(def, current);
            }
        }
    }

    private void handleStateTransition(SeasonDefinition def, SeasonState newState) {
        if (newState == SeasonState.DISABLED) return;

        String prefix = plugin.getConfig().getString("prefix", "");
        String msgKey = switch (newState) {
            case PREVIEW -> "announcements.state-preview";
            case ACTIVE -> "announcements.state-active";
            case ENDED -> "announcements.state-ended";
            default -> null;
        };
        if (msgKey != null && plugin.getConfig().getBoolean("announcements.enabled", true)) {
            List<String> lines = plugin.getConfig().getStringList(msgKey);
            Sound sound = resolveSound(plugin.getConfig().getString("announcements.sound", "entity.experience_orb.pickup"));
            for (Player p : Bukkit.getOnlinePlayers()) {
                for (String line : lines) {
                    p.sendMessage(TextUtil.color(line
                            .replace("%prefix%", prefix)
                            .replace("%season%", def.getDisplayName())));
                }
                p.playSound(p.getLocation(), sound, 0.9f, 1.1f);
            }
        }

        if (newState == SeasonState.ACTIVE) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                for (var item : p.getInventory().getContents()) {
                    if (item != null && !item.getType().isAir()) {
                        plugin.getItemFactory().syncItemInPlace(item);
                    }
                }
                checkAndGrantPioneerReward(p, def);
            }
        }
    }

    /**
     * Kiểm tra và phát Quà Người Tiên Phong (chỉ 1 lần/mùa) cho rank cao đã từng tham gia pha PREVIEW.
     */
    public void checkAndGrantPioneerReward(Player player, SeasonDefinition def) {
        if (player == null || def == null) return;
        if (!plugin.getConfig().getBoolean("preview.pioneer-reward.enabled", true)) return;
        if (plugin.getSeasonManager().getSeasonState(def.getSeasonId()) != SeasonState.ACTIVE) return;

        var uuid = player.getUniqueId();
        String seasonId = def.getSeasonId();
        plugin.getDatabaseManager().runAsync(() -> {
            boolean claimedNow = plugin.getDatabaseManager().tryClaimPioneerReward(uuid, seasonId);
            if (!claimedNow) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!player.isOnline()) return;
                double money = plugin.getConfig().getDouble("preview.pioneer-reward.vault-money", 100000.0);
                int tokens = plugin.getConfig().getInt("preview.pioneer-reward.legacy-tokens", 3);
                List<String> cmds = plugin.getConfig().getStringList("preview.pioneer-reward.commands");

                if (money > 0) plugin.getHookManager().depositMoney(player, money);
                if (tokens > 0) {
                    plugin.getDatabaseManager().runAsync(() ->
                            plugin.getDatabaseManager().addLegacyTokens(player.getUniqueId(), player.getName(), tokens));
                }
                for (String cmd : cmds) {
                    if (cmd != null && !cmd.isBlank()) {
                        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", player.getName()));
                    }
                }

                String prefix = plugin.getConfig().getString("prefix", "");
                String msg = plugin.getConfig().getString("messages.pioneer-reward-granted",
                        "&aCảm ơn bạn đã trải nghiệm sớm mùa %season%! Bạn nhận được Quà Người Tiên Phong!");
                player.sendMessage(TextUtil.color(prefix + msg.replace("%season%", def.getDisplayName())));
                player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 1.2f);
            });
        });
    }

    /**
     * Tra cứu Sound chuẩn Paper 26.2 qua RegistryKey.SOUND_EVENT (tương thích interface Sound).
     */
    private Sound resolveSound(String raw) {
        if (raw == null || raw.isBlank()) {
            return Sound.ENTITY_EXPERIENCE_ORB_PICKUP;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        if (!normalized.contains(".") && normalized.contains("_")) {
            normalized = normalized.replace('_', '.');
        }
        NamespacedKey key = NamespacedKey.fromString(normalized);
        if (key == null) {
            plugin.getLogger().warning("Tên âm thanh không hợp lệ trong config.yml: '" + raw + "', dùng mặc định.");
            return Sound.ENTITY_EXPERIENCE_ORB_PICKUP;
        }
        Sound resolved = RegistryAccess.registryAccess().getRegistry(RegistryKey.SOUND_EVENT).get(key);
        if (resolved == null) {
            plugin.getLogger().warning("Không tìm thấy Sound '" + key + "' trong Registry, dùng mặc định.");
            return Sound.ENTITY_EXPERIENCE_ORB_PICKUP;
        }
        return resolved;
    }
}
