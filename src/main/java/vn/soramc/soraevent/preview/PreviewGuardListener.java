package vn.soramc.soraevent.preview;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.ShulkerBox;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.scheduler.BukkitTask;
import vn.soramc.soraevent.SoraEventPlugin;
import vn.soramc.soraevent.item.ItemFactory;
import vn.soramc.soraevent.util.TextUtil;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Bảo vệ tuyệt đối pha Trải Nghiệm Trước (PREVIEW) và Đồ Dùng Thử (Trial Gear):
 * - Quét đệ quy cả Bundle (BundleMeta) và ShulkerBox (BlockStateMeta) chống giấu đồ.
 * - Chặn thả, cất rương, Hotbar Swap (1-9), Offhand Swap (F), Hopper, Crafter, Anvil, Grindstone, Smithing, Craft.
 * - Chặn gắn lên ItemFrame, ArmorStand, DecoratedPot, ChiseledBookshelf, Lectern, Jukebox, Campfire, FlowerPot.
 * - Thu hồi đồ dùng thử hết hạn ngay lúc đăng nhập (kể cả trên cursor), định kỳ 5s, và khi chết.
 */
public final class PreviewGuardListener implements Listener {

    private static final Set<Material> RESTRICTED_CONTAINERS = Set.of(
            Material.DECORATED_POT,
            Material.CHISELED_BOOKSHELF,
            Material.LECTERN,
            Material.JUKEBOX,
            Material.CAMPFIRE,
            Material.SOUL_CAMPFIRE,
            Material.FLOWER_POT
    );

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
            if (item == null || item.getType().isAir()) continue;
            if (isExpiredTrial(factory, item, now)) {
                notifyExpired(player, item);
                contents[i] = null;
                updated = true;
            } else if (stripExpiredTrialFromContainer(factory, item, now)) {
                updated = true;
            }
        }

        if (updated) {
            player.getInventory().setContents(contents);
        }

        ItemStack cursor = player.getItemOnCursor();
        if (cursor != null && !cursor.getType().isAir()) {
            if (isExpiredTrial(factory, cursor, now)) {
                notifyExpired(player, cursor);
                player.setItemOnCursor(null);
            } else {
                stripExpiredTrialFromContainer(factory, cursor, now);
            }
        }
    }

    private boolean isExpiredTrial(ItemFactory factory, ItemStack item, long now) {
        if (!factory.isTrialItem(item)) return false;
        long exp = factory.getTrialExpireMs(item);
        return exp > 0 && now >= exp;
    }

    private boolean stripExpiredTrialFromContainer(ItemFactory factory, ItemStack container, long now) {
        if (container == null || !container.hasItemMeta()) return false;
        if (container.getItemMeta() instanceof BundleMeta bm) {
            List<ItemStack> items = new ArrayList<>(bm.getItems());
            boolean changed = items.removeIf(sub -> isExpiredTrial(factory, sub, now) || stripExpiredTrialFromContainer(factory, sub, now));
            if (changed) {
                bm.setItems(items);
                container.setItemMeta(bm);
                return true;
            }
        } else if (container.getItemMeta() instanceof BlockStateMeta bsm && bsm.getBlockState() instanceof ShulkerBox box) {
            Inventory inv = box.getInventory();
            boolean changed = false;
            for (int i = 0; i < inv.getSize(); i++) {
                ItemStack sub = inv.getItem(i);
                if (sub == null || sub.getType().isAir()) continue;
                if (isExpiredTrial(factory, sub, now)) {
                    inv.setItem(i, null);
                    changed = true;
                } else if (stripExpiredTrialFromContainer(factory, sub, now)) {
                    changed = true;
                }
            }
            if (changed) {
                bsm.setBlockState(box);
                container.setItemMeta(bsm);
                return true;
            }
        }
        return false;
    }

    private void notifyExpired(Player player, ItemStack item) {
        String display = item.hasItemMeta() && item.getItemMeta().hasDisplayName()
                ? TextUtil.plain(item.getItemMeta().displayName())
                : item.getType().name();
        String msg = plugin.getConfig().getString("messages.trial-item-expired",
                "&eVật phẩm dùng thử &f%item% &eđã hết thời gian trải nghiệm và tự động thu hồi.");
        player.sendMessage(TextUtil.color(plugin.getConfig().getString("prefix", "") + msg.replace("%item%", display)));
    }

    /** Kiểm tra đệ quy vật phẩm (kể cả bên trong Bundle / ShulkerBox) có phải đồ trial hoặc preview_locked không. */
    private boolean containsTrial(ItemFactory factory, ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        if (factory.isTrialItem(item)) return true;
        if (item.hasItemMeta()) {
            if (item.getItemMeta() instanceof BundleMeta bm) {
                for (ItemStack sub : bm.getItems()) {
                    if (containsTrial(factory, sub)) return true;
                }
            } else if (item.getItemMeta() instanceof BlockStateMeta bsm && bsm.getBlockState() instanceof ShulkerBox box) {
                for (ItemStack sub : box.getInventory().getContents()) {
                    if (containsTrial(factory, sub)) return true;
                }
            }
        }
        return false;
    }

    private boolean containsPreviewLocked(ItemFactory factory, ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        if (factory.isPreviewLocked(item)) return true;
        if (item.hasItemMeta()) {
            if (item.getItemMeta() instanceof BundleMeta bm) {
                for (ItemStack sub : bm.getItems()) {
                    if (containsPreviewLocked(factory, sub)) return true;
                }
            } else if (item.getItemMeta() instanceof BlockStateMeta bsm && bsm.getBlockState() instanceof ShulkerBox box) {
                for (ItemStack sub : box.getInventory().getContents()) {
                    if (containsPreviewLocked(factory, sub)) return true;
                }
            }
        }
        return false;
    }

    private boolean containsRestricted(ItemFactory factory, ItemStack item) {
        return containsTrial(factory, item) || containsPreviewLocked(factory, item);
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        sweepPlayerTrialItems(player, System.currentTimeMillis());
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) return;
            sweepPlayerTrialItems(player, System.currentTimeMillis());
            syncInventory(player.getInventory());
            for (var season : plugin.getSeasonManager().getAllSeasons()) {
                plugin.getLifecycleTask().checkAndGrantPioneerReward(player, season);
            }
        }, 20L);
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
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
        if (containsTrial(factory, stack)) {
            event.setCancelled(true);
            sendBlocked(event.getPlayer(), "messages.trial-item-blocked");
            return;
        }
        if (containsPreviewLocked(factory, stack)) {
            event.setCancelled(true);
            sendBlocked(event.getPlayer(), "messages.preview-locked-action");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getInventory().getHolder() instanceof vn.soramc.soraevent.gui.EventGuiHolder) return;

        ItemFactory factory = plugin.getItemFactory();
        ItemStack current = event.getCurrentItem();
        ItemStack cursor = event.getCursor();
        ItemStack hotbarItem = null;

        if (event.getClick() == ClickType.NUMBER_KEY && event.getHotbarButton() >= 0) {
            hotbarItem = player.getInventory().getItem(event.getHotbarButton());
        } else if (event.getClick() == ClickType.SWAP_OFFHAND) {
            hotbarItem = player.getInventory().getItemInOffHand();
        }

        // Chặn nhét đồ trial / preview_locked vào Bundle ngay cả trong túi đồ cá nhân
        boolean involvesBundle = (current != null && current.getType() == Material.BUNDLE)
                || (cursor != null && cursor.getType() == Material.BUNDLE);
        Inventory top = event.getView().getTopInventory();
        boolean inExternalContainer = (top.getType() != InventoryType.CRAFTING && top.getType() != InventoryType.PLAYER);

        if (!inExternalContainer && !involvesBundle) return;

        boolean isTrial = containsTrial(factory, current) || containsTrial(factory, cursor) || containsTrial(factory, hotbarItem);
        boolean isPreviewLocked = containsPreviewLocked(factory, current) || containsPreviewLocked(factory, cursor) || containsPreviewLocked(factory, hotbarItem);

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
        if (containsRestricted(factory, oldCursor)) {
            event.setCancelled(true);
            sendBlocked(player, containsTrial(factory, oldCursor) ? "messages.trial-item-blocked" : "messages.preview-locked-action");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryMove(InventoryMoveItemEvent event) {
        if (containsRestricted(plugin.getItemFactory(), event.getItem())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryPickup(InventoryPickupItemEvent event) {
        if (containsRestricted(plugin.getItemFactory(), event.getItem().getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        ItemFactory factory = plugin.getItemFactory();
        for (ItemStack item : event.getInventory().getMatrix()) {
            if (containsRestricted(factory, item)) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCrafterCraft(CrafterCraftEvent event) {
        if (containsRestricted(plugin.getItemFactory(), event.getResult())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareAnvil(PrepareAnvilEvent event) {
        ItemFactory factory = plugin.getItemFactory();
        for (ItemStack item : event.getInventory().getContents()) {
            if (containsRestricted(factory, item)) {
                event.setResult(null);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareGrindstone(PrepareGrindstoneEvent event) {
        ItemFactory factory = plugin.getItemFactory();
        for (ItemStack item : event.getInventory().getContents()) {
            if (containsRestricted(factory, item)) {
                event.setResult(null);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareSmithing(PrepareSmithingEvent event) {
        ItemFactory factory = plugin.getItemFactory();
        for (ItemStack item : event.getInventory().getContents()) {
            if (containsRestricted(factory, item)) {
                event.setResult(null);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        if (!RESTRICTED_CONTAINERS.contains(event.getClickedBlock().getType())) return;
        checkHandBlocked(event.getPlayer(), event);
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

    private void checkHandBlocked(Player player, Cancellable event) {
        ItemFactory factory = plugin.getItemFactory();
        ItemStack main = player.getInventory().getItemInMainHand();
        ItemStack off = player.getInventory().getItemInOffHand();
        boolean isTrial = containsTrial(factory, main) || containsTrial(factory, off);
        boolean isPreview = containsPreviewLocked(factory, main) || containsPreviewLocked(factory, off);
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

        ItemFactory factory = plugin.getItemFactory();
        for (ItemStack item : player.getInventory().getContents()) {
            if (containsTrial(factory, item)) {
                event.setCancelled(true);
                sendBlocked(player, "messages.trial-item-blocked");
                return;
            }
            if (containsPreviewLocked(factory, item)) {
                event.setCancelled(true);
                sendBlocked(player, "messages.preview-locked-action");
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        ItemFactory factory = plugin.getItemFactory();
        Iterator<ItemStack> it = event.getDrops().iterator();
        while (it.hasNext()) {
            if (containsTrial(factory, it.next())) {
                it.remove();
            }
        }
        // Xử lý thêm trường hợp keepInventory = true
        ItemStack[] contents = event.getEntity().getInventory().getContents();
        boolean changed = false;
        for (int i = 0; i < contents.length; i++) {
            if (containsTrial(factory, contents[i])) {
                contents[i] = null;
                changed = true;
            }
        }
        if (changed) {
            event.getEntity().getInventory().setContents(contents);
        }
    }

    private void sendBlocked(Player player, String key) {
        String msg = plugin.getConfig().getString(key, "&cHành động này tạm thời bị khóa!");
        player.sendMessage(TextUtil.color(plugin.getConfig().getString("prefix", "") + msg));
    }
}
