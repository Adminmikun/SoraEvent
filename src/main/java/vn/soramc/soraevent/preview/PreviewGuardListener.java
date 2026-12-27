package vn.soramc.soraevent.preview;

import org.bukkit.Bukkit;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import vn.soramc.soraevent.SoraEventPlugin;
import vn.soramc.soraevent.item.ItemFactory;
import vn.soramc.soraevent.util.TextUtil;

import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * Bảo vệ tuyệt đối pha Trải Nghiệm Trước (PREVIEW) và Đồ Dùng Thử (Trial Gear):
 * - Chặn thả, cất rương (bao gồm Hotbar Swap phím 1-9 & phím F), đặt lên ItemFrame/ArmorStand.
 * - Chặn lệnh giao dịch/đấu giá (/ah, /plugin:ah, /trade, /sellall...) kiểm tra toàn bộ túi đồ.
 * - Tự động thu hồi đồ dùng thử hết hạn ngay khi đăng nhập và định kỳ mỗi 5 giây.
 * - Tự động đồng bộ Legacy Bridge & gỡ preview_locked khi mùa chuyển sang ACTIVE.
 */
public final class PreviewGuardListener implements Listener {

    private final SoraEventPlugin plugin;
    private BukkitTask cleanupTask;

    public PreviewGuardListener(SoraEventPlugin plugin) {
        this.plugin = plugin;
    }

    public void startTasks() {
        cleanupTask = Bukkit.getScheduler().runTaskTimer(plugin, this::sweepExpiredTrialItems, 100L, 100L);
    }

    public void stopTasks() {
        if (cleanupTask != null) {
            cleanupTask.cancel();
            cleanupTask = null;
        }
    }

    private void sweepExpiredTrialItems() {
        long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            sweepPlayerTrialItems(player, now);
        }
    }

    private void sweepPlayerTrialItems(Player player, long now) {
        ItemFactory factory = plugin.getItemFactory();
        ItemStack[] contents = player.getInventory().getContents();
        boolean updated = false;
        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            if (factory.isTrialItem(item)) {
                long exp = factory.getTrialExpireMs(item);
                if (exp > 0 && now >= exp) {
                    String display = item.hasItemMeta() && item.getItemMeta().hasDisplayName()
                            ? TextUtil.plain(item.getItemMeta().displayName())
                            : item.getType().name();
                    contents[i] = null;
                    updated = true;
                    String msg = plugin.getConfig().getString("messages.trial-item-expired",
                            "&eVật phẩm dùng thử &f%item% &eđã hết thời gian trải nghiệm và tự động thu hồi.");
                    player.sendMessage(TextUtil.color(plugin.getConfig().getString("prefix", "") + msg.replace("%item%", display)));
                }
            }
        }
        if (updated) {
            player.getInventory().setContents(contents);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) return;
            sweepPlayerTrialItems(player, System.currentTimeMillis());
            syncInventory(player.getInventory());
            for (var season : plugin.getSeasonManager().getAllSeasons()) {
                plugin.getLifecycleTask().checkAndGrantPioneerReward(player, season);
            }
        }, 20L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player)) return;
        if (event.getInventory().getHolder() instanceof vn.soramc.soraevent.gui.EventGuiHolder) return;
        syncInventory(event.getInventory());
    }

    private void syncInventory(Inventory inv) {
        ItemFactory factory = plugin.getItemFactory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack item = inv.getItem(i);
            if (item != null && !item.getType().isAir()) {
                factory.syncItemInPlace(item);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        ItemStack stack = event.getItemDrop().getItemStack();
        ItemFactory factory = plugin.getItemFactory();
        if (factory.isTrialItem(stack)) {
            event.setCancelled(true);
            sendBlocked(event.getPlayer(), "messages.trial-item-blocked");
            return;
        }
        if (factory.isPreviewLocked(stack)) {
            event.setCancelled(true);
            sendBlocked(event.getPlayer(), "messages.preview-locked-action");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getInventory().getHolder() instanceof vn.soramc.soraevent.gui.EventGuiHolder) return;

        Inventory top = event.getView().getTopInventory();
        if (top.getType() == InventoryType.CRAFTING || top.getType() == InventoryType.PLAYER) return;

        ItemFactory factory = plugin.getItemFactory();
        ItemStack current = event.getCurrentItem();
        ItemStack cursor = event.getCursor();
        ItemStack hotbarItem = null;

        // Vá exploit Hotbar Swap (phím 1-9) và Swap Offhand (phím F) khi mở rương
        if (event.getClick() == ClickType.NUMBER_KEY && event.getHotbarButton() >= 0) {
            hotbarItem = player.getInventory().getItem(event.getHotbarButton());
        } else if (event.getClick() == ClickType.SWAP_OFFHAND) {
            hotbarItem = player.getInventory().getItemInOffHand();
        }

        boolean isTrial = factory.isTrialItem(current) || factory.isTrialItem(cursor) || factory.isTrialItem(hotbarItem);
        boolean isPreviewLocked = factory.isPreviewLocked(current) || factory.isPreviewLocked(cursor) || factory.isPreviewLocked(hotbarItem);

        if (isTrial || isPreviewLocked) {
            event.setCancelled(true);
            sendBlocked(player, isTrial ? "messages.trial-item-blocked" : "messages.preview-locked-action");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory top = event.getView().getTopInventory();
        if (top.getType() == InventoryType.CRAFTING || top.getType() == InventoryType.PLAYER) return;

        ItemStack oldCursor = event.getOldCursor();
        ItemFactory factory = plugin.getItemFactory();
        if (factory.isTrialItem(oldCursor) || factory.isPreviewLocked(oldCursor)) {
            event.setCancelled(true);
            sendBlocked(player, factory.isTrialItem(oldCursor) ? "messages.trial-item-blocked" : "messages.preview-locked-action");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityInteract(PlayerInteractEntityEvent event) {
        if (event.getRightClicked() instanceof ItemFrame) {
            checkHandBlocked(event.getPlayer(), event);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onArmorStandInteract(PlayerInteractAtEntityEvent event) {
        if (event.getRightClicked() instanceof ArmorStand) {
            checkHandBlocked(event.getPlayer(), event);
        }
    }

    private void checkHandBlocked(Player player, org.bukkit.event.Cancellable event) {
        ItemFactory factory = plugin.getItemFactory();
        ItemStack main = player.getInventory().getItemInMainHand();
        ItemStack off = player.getInventory().getItemInOffHand();
        boolean isTrial = factory.isTrialItem(main) || factory.isTrialItem(off);
        boolean isPreview = factory.isPreviewLocked(main) || factory.isPreviewLocked(off);
        if (isTrial || isPreview) {
            event.setCancelled(true);
            sendBlocked(player, isTrial ? "messages.trial-item-blocked" : "messages.preview-locked-action");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        String rawMsg = event.getMessage().trim().toLowerCase(Locale.ROOT);
        if (!rawMsg.startsWith("/")) return;

        // Tách lệnh đầu tiên và bỏ namespace plugin (VD: /auctionhouse:ah -> /ah)
        String firstToken = rawMsg.split("\\s+", 2)[0];
        int colon = firstToken.indexOf(':');
        String baseCmd = colon >= 0 ? "/" + firstToken.substring(colon + 1) : firstToken;

        List<String> blocked = plugin.getConfig().getStringList("preview.blocked-commands");
        boolean matches = false;
        for (String cmd : blocked) {
            String c = cmd.toLowerCase(Locale.ROOT).trim();
            if (baseCmd.equals(c) || firstToken.equals(c)) {
                matches = true;
                break;
            }
        }
        if (!matches) return;

        // Quét cả túi đồ (chống bypass /sellall, /sellgui khi cất đồ ở ô khác không cầm trên tay)
        ItemFactory factory = plugin.getItemFactory();
        for (ItemStack item : player.getInventory().getContents()) {
            if (factory.isTrialItem(item)) {
                event.setCancelled(true);
                sendBlocked(player, "messages.trial-item-blocked");
                return;
            }
            if (factory.isPreviewLocked(item)) {
                event.setCancelled(true);
                sendBlocked(player, "messages.preview-locked-action");
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        ItemFactory factory = plugin.getItemFactory();
        Iterator<ItemStack> it = event.getDrops().iterator();
        while (it.hasNext()) {
            if (factory.isTrialItem(it.next())) {
                it.remove();
            }
        }
    }

    private void sendBlocked(Player player, String key) {
        String msg = plugin.getConfig().getString(key, "&cHành động này tạm thời bị khóa!");
        player.sendMessage(TextUtil.color(plugin.getConfig().getString("prefix", "") + msg));
    }
}
