package vn.soramc.soraevent.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import vn.soramc.soraevent.SoraEventPlugin;
import vn.soramc.soraevent.api.EventItemDefinition;
import vn.soramc.soraevent.api.SeasonDefinition;
import vn.soramc.soraevent.api.SeasonState;
import vn.soramc.soraevent.util.TextUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Xử lý lệnh /event và alias /sukien, /soraevent.
 */
public final class EventCommand implements CommandExecutor, TabCompleter {

    private final SoraEventPlugin plugin;

    public EventCommand(SoraEventPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String prefix = plugin.getConfig().getString("prefix", "");

        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(TextUtil.color(prefix + plugin.getConfig().getString("messages.player-only", "")));
                return true;
            }
            plugin.getGuiManager().openHub(player, null);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "top" -> {
                if (!(sender instanceof Player p)) return true;
                String sId = plugin.getSeasonManager().getFeaturedSeason().map(SeasonDefinition::getSeasonId).orElse(null);
                plugin.getGuiManager().openTop(p, sId);
                return true;
            }
            case "codex", "bosuutap" -> {
                if (!(sender instanceof Player p)) return true;
                String sId = plugin.getSeasonManager().getFeaturedSeason().map(SeasonDefinition::getSeasonId).orElse(null);
                plugin.getGuiManager().openCodex(p, sId);
                return true;
            }
            case "shop" -> {
                if (!(sender instanceof Player p)) return true;
                String sId = plugin.getSeasonManager().getFeaturedSeason().map(SeasonDefinition::getSeasonId).orElse(null);
                plugin.getGuiManager().openShop(p, sId, false);
                return true;
            }
            case "admin" -> {
                if (!sender.hasPermission("soraevent.admin")) {
                    sender.sendMessage(TextUtil.color(prefix + plugin.getConfig().getString("messages.no-permission", "")));
                    return true;
                }
                handleAdmin(sender, args, prefix);
                return true;
            }
            default -> {
                if (sender instanceof Player p) {
                    plugin.getGuiManager().openHub(p, null);
                }
                return true;
            }
        }
    }

    private void handleAdmin(CommandSender sender, String[] args, String prefix) {
        if (args.length < 2) {
            sender.sendMessage(TextUtil.color(prefix + "&eLệnh quản trị SoraEvent:"));
            sender.sendMessage(TextUtil.color("&7/event admin state <season_id> <AUTO|DISABLED|PREVIEW|ACTIVE|ENDED>"));
            sender.sendMessage(TextUtil.color("&7/event admin give <player> <item_id> [level] [amount]"));
            sender.sendMessage(TextUtil.color("&7/event admin token give <player> <amount>"));
            sender.sendMessage(TextUtil.color("&7/event admin points give <player> <season_id> <amount>"));
            sender.sendMessage(TextUtil.color("&7/event admin sync [player|all]"));
            sender.sendMessage(TextUtil.color("&7/event admin import soranoel"));
            sender.sendMessage(TextUtil.color("&7/event admin reload"));
            return;
        }

        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "reload" -> {
                plugin.reloadConfig();
                sender.sendMessage(TextUtil.color(prefix + plugin.getConfig().getString("messages.reloaded", "&aĐã tải lại!")));
            }
            case "state" -> {
                if (args.length < 4) {
                    sender.sendMessage(TextUtil.color(prefix + "&cDùng: /event admin state <season_id> <AUTO|DISABLED|PREVIEW|ACTIVE|ENDED>"));
                    return;
                }
                String seasonId = args[2];
                if (plugin.getSeasonManager().getSeason(seasonId).isEmpty()) {
                    sender.sendMessage(TextUtil.color(prefix + "&cKhông tìm thấy mùa: " + seasonId));
                    return;
                }
                if (args[3].equalsIgnoreCase("AUTO")) {
                    plugin.getSeasonManager().setManualState(seasonId, null);
                    plugin.getSeasonManager().getSeason(seasonId).ifPresent(d -> plugin.getLifecycleTask().notifyManualStateChange(d, plugin.getSeasonManager().getSeasonState(seasonId)));
                    sender.sendMessage(TextUtil.color(prefix + "&aĐã đưa mùa &e" + seasonId + " &avề lịch tự động UTC+7."));
                } else {
                    try {
                        SeasonState st = SeasonState.valueOf(args[3].toUpperCase(Locale.ROOT));
                        plugin.getSeasonManager().setManualState(seasonId, st);
                        plugin.getSeasonManager().getSeason(seasonId).ifPresent(d -> plugin.getLifecycleTask().notifyManualStateChange(d, st));
                        sender.sendMessage(TextUtil.color(prefix + "&aĐã chuyển mùa &e" + seasonId + " &asang trạng thái &b" + st.name()));
                    } catch (IllegalArgumentException e) {
                        sender.sendMessage(TextUtil.color(prefix + "&cTrạng thái hợp lệ: AUTO, DISABLED, PREVIEW, ACTIVE, ENDED"));
                    }
                }
            }
            case "give" -> {
                if (args.length < 4) {
                    sender.sendMessage(TextUtil.color(prefix + "&cDùng: /event admin give <player> <item_id> [level] [amount]"));
                    return;
                }
                Player target = Bukkit.getPlayerExact(args[2]);
                if (target == null) {
                    sender.sendMessage(TextUtil.color(prefix + "&cKhông tìm thấy người chơi đang online: " + args[2]));
                    return;
                }
                int level = Math.max(1, Math.min(100, args.length >= 5 ? parseInt(args[4], 1) : 1));
                int amount = Math.max(1, Math.min(64, args.length >= 6 ? parseInt(args[5], 1) : 1));
                boolean ok = plugin.getSeasonManager().giveEventItem(target, args[3], level, amount);
                sender.sendMessage(TextUtil.color(prefix + (ok
                        ? "&aĐã trao &f" + args[3] + " Lv." + level + " x" + amount + " &acho &e" + target.getName()
                        : "&cKhông tìm thấy item_id: " + args[3])));
            }
            case "token" -> {
                if (args.length < 5 || !args[2].equalsIgnoreCase("give")) {
                    sender.sendMessage(TextUtil.color(prefix + "&cDùng: /event admin token give <player> <amount>"));
                    return;
                }
                Player target = Bukkit.getPlayerExact(args[3]);
                if (target == null) {
                    sender.sendMessage(TextUtil.color(prefix + "&cNgười chơi không online: " + args[3]));
                    return;
                }
                int amount = Math.max(-1_000_000, Math.min(1_000_000, parseInt(args[4], 0)));
                if (amount == 0) { sender.sendMessage(TextUtil.color(prefix + "&cSố Xu Hồi Ức phải khác 0.")); return; }
                plugin.getDatabaseManager().runAsync(() ->
                        plugin.getDatabaseManager().addLegacyTokens(target.getUniqueId(), target.getName(), amount));
                sender.sendMessage(TextUtil.color(prefix + "&aĐã cộng &e" + amount + " Xu Hồi Ức &acho &f" + target.getName()));
            }
            case "points" -> {
                if (args.length < 6 || !args[2].equalsIgnoreCase("give")) {
                    sender.sendMessage(TextUtil.color(prefix + "&cDùng: /event admin points give <player> <season_id> <amount>"));
                    return;
                }
                Player target = Bukkit.getPlayerExact(args[3]);
                if (target == null) {
                    sender.sendMessage(TextUtil.color(prefix + "&cNgười chơi không online: " + args[3]));
                    return;
                }
                if (plugin.getSeasonManager().getSeason(args[4]).isEmpty()) {
                    sender.sendMessage(TextUtil.color(prefix + "&cKhông tìm thấy mùa: " + args[4]));
                    return;
                }
                int amount = Math.max(-1_000_000, Math.min(1_000_000, parseInt(args[5], 0)));
                if (amount == 0) {
                    sender.sendMessage(TextUtil.color(prefix + "&cSố điểm phải khác 0."));
                    return;
                }
                plugin.getSeasonManager().addPoints(target.getUniqueId(), target.getName(), args[4], amount);
                sender.sendMessage(TextUtil.color(prefix + "&aĐã cộng &e" + amount + " điểm mùa " + args[4] + " &acho &f" + target.getName()));
            }
            case "sync" -> {
                int syncedItems = 0;
                if (args.length >= 3 && !args[2].equalsIgnoreCase("all")) {
                    Player target = Bukkit.getPlayerExact(args[2]);
                    if (target == null) {
                        sender.sendMessage(TextUtil.color(prefix + "&cNgười chơi không online: " + args[2]));
                        return;
                    }
                    syncedItems += syncPlayer(target);
                } else {
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        syncedItems += syncPlayer(p);
                    }
                }
                sender.sendMessage(TextUtil.color(prefix + "&aĐã đồng bộ thành công &e" + syncedItems + " &avật phẩm tại chỗ!"));
            }
            case "import" -> {
                if (args.length >= 3 && args[2].equalsIgnoreCase("soranoel")) {
                    sender.sendMessage(TextUtil.color(prefix + "&7Đang quét và nhập dữ liệu từ SoraNoelEvent..."));
                    plugin.getDatabaseManager().runAsync(() -> {
                        var res = plugin.getNoelLegacyBridge().importFromSoraNoelDataYml();
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (!res.fileFound()) {
                                sender.sendMessage(TextUtil.color(prefix + "&cKhông tìm thấy file plugins/SoraNoelEvent/data.yml!"));
                            } else if (res.importedCount() <= 0) {
                                sender.sendMessage(TextUtil.color(prefix + "&eChưa nhập được người chơi nào (0) — &cKHÔNG xóa folder SoraNoelEvent vội!"));
                                sender.sendMessage(TextUtil.color(prefix + "&7Các khóa gốc tìm thấy trong data.yml: &f" + String.join(", ", res.detectedRootKeys())));
                            } else {
                                sender.sendMessage(TextUtil.color(prefix + "&aĐã nhập xong dữ liệu của &e" + res.importedCount() + " &angười chơi từ SoraNoelEvent vào SQLite mùa noel_2026! Giờ bạn có thể xóa folder SoraNoelEvent an toàn."));
                            }
                        });
                    });
                } else {
                    sender.sendMessage(TextUtil.color(prefix + "&cDùng: /event admin import soranoel"));
                }
            }
            default -> sender.sendMessage(TextUtil.color(prefix + "&cLệnh con không hợp lệ. Gõ /event admin để xem hướng dẫn."));
        }
    }

    private int syncPlayer(Player p) {
        int count = 0;
        for (ItemStack item : p.getInventory().getContents()) {
            if (plugin.getItemFactory().syncItemInPlace(item)) count++;
        }
        return count;
    }

    private int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            out.addAll(List.of("top", "codex", "bosuutap", "shop"));
            if (sender.hasPermission("soraevent.admin")) out.add("admin");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("admin") && sender.hasPermission("soraevent.admin")) {
            out.addAll(List.of("state", "give", "token", "points", "sync", "import", "reload"));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("admin") && sender.hasPermission("soraevent.admin")) {
            if (args[1].equalsIgnoreCase("state")) {
                plugin.getSeasonManager().getAllSeasons().forEach(s -> out.add(s.getSeasonId()));
            } else if (args[1].equalsIgnoreCase("import")) {
                out.add("soranoel");
            } else if (args[1].equalsIgnoreCase("token") || args[1].equalsIgnoreCase("points")) {
                out.add("give");
            } else if (args[1].equalsIgnoreCase("give") || args[1].equalsIgnoreCase("sync")) {
                Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
                if (args[1].equalsIgnoreCase("sync")) out.add("all");
            }
        } else if (args.length == 4 && args[0].equalsIgnoreCase("admin") && sender.hasPermission("soraevent.admin")) {
            if (args[1].equalsIgnoreCase("state")) {
                out.addAll(List.of("AUTO", "DISABLED", "PREVIEW", "ACTIVE", "ENDED"));
            } else if (args[1].equalsIgnoreCase("give")) {
                plugin.getSeasonManager().getAllItems().stream().map(EventItemDefinition::getItemId).forEach(out::add);
            }
        }
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        return out.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(last)).toList();
    }
}
