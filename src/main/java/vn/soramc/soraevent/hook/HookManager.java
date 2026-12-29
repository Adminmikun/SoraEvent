package vn.soramc.soraevent.hook;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import vn.soramc.soraevent.SoraEventPlugin;
import vn.soramc.soraevent.api.EventItemDefinition;
import vn.soramc.soraevent.api.SeasonDefinition;
import vn.soramc.soraevent.api.SeasonState;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Quản lý tích hợp Vault, PlaceholderAPI và DeluxeTags.
 * - Validate tên người chơi và tagId chống Command Injection.
 * - Trả false an toàn khi Vault economy == null.
 */
public final class HookManager {

    private static final Pattern SAFE_PLAYER_NAME = Pattern.compile("^[a-zA-Z0-9_.]{1,32}$");
    private static final Pattern SAFE_TAG_ID = Pattern.compile("^[a-zA-Z0-9_-]{1,64}$");

    private final SoraEventPlugin plugin;
    private Economy economy;
    private boolean papiHooked = false;

    public HookManager(SoraEventPlugin plugin) {
        this.plugin = plugin;
    }

    public void initHooks() {
        setupVault();
        setupPlaceholderApi();
    }

    private void setupVault() {
        if (Bukkit.getPluginManager().getPlugin("Vault") == null) {
            plugin.getLogger().info("Không tìm thấy Vault — các phần thưởng/mua bằng tiền sẽ tạm ẩn.");
            return;
        }
        RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
        if (rsp != null) {
            economy = rsp.getProvider();
            plugin.getLogger().info("Đã kết nối Vault Economy: " + economy.getName());
        }
    }

    private void setupPlaceholderApi() {
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new SoraEventExpansion(plugin).register();
            papiHooked = true;
            plugin.getLogger().info("Đã đăng ký PlaceholderAPI expansion (%soraevent_*%).");
        }
    }

    public boolean hasEconomy() {
        return economy != null;
    }

    public boolean hasEnoughMoney(Player player, double amount) {
        if (amount <= 0) return true;
        return economy != null && economy.has(player, amount);
    }

    public boolean withdrawMoney(Player player, double amount) {
        if (amount <= 0) return true;
        if (economy == null) return false;
        return economy.withdrawPlayer(player, amount).transactionSuccess();
    }

    public void depositMoney(Player player, double amount) {
        if (economy != null && amount > 0) {
            economy.depositPlayer(player, amount);
        }
    }

    public boolean isValidPlayerName(String name) {
        return name != null && SAFE_PLAYER_NAME.matcher(name).matches();
    }

    public void dispatchRewardCommand(Player player, String commandTemplate) {
        if (player == null || commandTemplate == null || commandTemplate.isBlank()) return;
        if (!isValidPlayerName(player.getName())) {
            plugin.getLogger().warning("Từ chối chạy lệnh thưởng vì tên người chơi không hợp lệ: " + player.getName());
            return;
        }
        String cmd = commandTemplate.replace("%player%", player.getName());
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
    }

    public void grantDeluxeTag(Player player, String tagId) {
        if (player == null || tagId == null || tagId.isBlank()) return;
        if (!SAFE_TAG_ID.matcher(tagId).matches()) {
            plugin.getLogger().warning("Từ chối cấp DeluxeTag không hợp lệ (nguy cơ injection): " + tagId);
            return;
        }
        if (!isValidPlayerName(player.getName())) {
            plugin.getLogger().warning("Tên người chơi không hợp lệ khi cấp DeluxeTag: " + player.getName());
            return;
        }
        String template = plugin.getConfig().getString(
                "hooks.deluxetags-grant-command",
                "lp user %player% permission set deluxetags.tag.%tag% true"
        );
        String cmd = template.replace("%player%", player.getName()).replace("%tag%", tagId);
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
    }

    public boolean isPapiHooked() {
        return papiHooked;
    }

    private static final class SoraEventExpansion extends PlaceholderExpansion {
        private final SoraEventPlugin plugin;

        private SoraEventExpansion(SoraEventPlugin plugin) {
            this.plugin = plugin;
        }

        @Override
        public String getIdentifier() {
            return "soraevent";
        }

        @Override
        public String getAuthor() {
            return "Adminmikun";
        }

        @Override
        public String getVersion() {
            return plugin.getPluginMeta().getVersion();
        }

        @Override
        public boolean persist() {
            return true;
        }

        @Override
        public String onRequest(OfflinePlayer player, String params) {
            Optional<SeasonDefinition> featured = plugin.getSeasonManager().getFeaturedSeason();
            return switch (params.toLowerCase(Locale.ROOT)) {
                case "season" -> featured.map(SeasonDefinition::getSeasonId).orElse("none");
                case "season_name" -> featured.map(SeasonDefinition::getDisplayName).orElse("Chưa có sự kiện");
                case "state" -> featured.map(s -> plugin.getSeasonManager().getSeasonState(s.getSeasonId()).name()).orElse(SeasonState.DISABLED.name());
                case "points" -> {
                    if (player == null || featured.isEmpty()) yield "0";
                    yield String.valueOf(plugin.getDatabaseManager().getPoints(player.getUniqueId(), featured.get().getSeasonId()));
                }
                case "tokens" -> {
                    if (player == null) yield "0";
                    yield String.valueOf(plugin.getDatabaseManager().getLegacyTokens(player.getUniqueId()));
                }
                case "codex_percent" -> {
                    if (player == null || featured.isEmpty()) yield "0";
                    SeasonDefinition s = featured.get();
                    List<EventItemDefinition> trackables = s.getItems().stream().filter(EventItemDefinition::isCodexTrackable).toList();
                    if (trackables.isEmpty()) yield "100";
                    Set<String> unlocked = plugin.getDatabaseManager().getUnlockedCodexItems(player.getUniqueId(), s.getSeasonId());
                    long validUnlocked = trackables.stream().filter(i -> unlocked.contains(i.getItemId())).count();
                    yield String.valueOf((int) Math.min(100, Math.round((validUnlocked * 100.0) / trackables.size())));
                }
                default -> null;
            };
        }
    }
}
