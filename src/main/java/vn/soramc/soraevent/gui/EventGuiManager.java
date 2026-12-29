package vn.soramc.soraevent.gui;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import vn.soramc.soraevent.SoraEventPlugin;
import vn.soramc.soraevent.api.CodexMilestone;
import vn.soramc.soraevent.api.EventItemDefinition;
import vn.soramc.soraevent.api.SeasonDefinition;
import vn.soramc.soraevent.api.SeasonState;
import vn.soramc.soraevent.api.ShopOffer;
import vn.soramc.soraevent.storage.DatabaseManager;
import vn.soramc.soraevent.util.TextUtil;
import vn.soramc.soraevent.util.TimeUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Hệ thống GUI 54 ô (6 hàng) không kính màu, 1 chạm hoàn toàn tương thích Java & Bedrock (Geyser).
 */
public final class EventGuiManager implements Listener {

    private final SoraEventPlugin plugin;
    private final Map<UUID, Long> clickCooldowns = new ConcurrentHashMap<>();

    public EventGuiManager(SoraEventPlugin plugin) {
        this.plugin = plugin;
    }

    public void openHub(Player player, String selectedSeasonId) {
        Optional<SeasonDefinition> opt = selectedSeasonId != null
                ? plugin.getSeasonManager().getSeason(selectedSeasonId)
                : plugin.getSeasonManager().getFeaturedSeason();

        String seasonId = opt.map(SeasonDefinition::getSeasonId).orElse(null);
        EventGuiHolder holder = new EventGuiHolder(EventGuiHolder.PageType.HUB, seasonId);
        Inventory inv = Bukkit.createInventory(holder, 54, TextUtil.color("&#FFD166&lSỰ KIỆN SORAMC"));
        holder.setInventory(inv);

        int tokens = plugin.getDatabaseManager().getLegacyTokens(player.getUniqueId());

        if (opt.isPresent()) {
            SeasonDefinition season = opt.get();
            SeasonState state = plugin.getSeasonManager().getSeasonState(season.getSeasonId());
            int points = plugin.getDatabaseManager().getPoints(player.getUniqueId(), season.getSeasonId());
            boolean canPreview = plugin.getSeasonManager().canAccessPreview(player, season.getSeasonId());

            // Slot 4: Banner mùa đang chọn
            List<String> bannerLore = new ArrayList<>();
            if (season.getSubtitle() != null && !season.getSubtitle().isBlank()) {
                bannerLore.add(season.getSubtitle());
            }
            bannerLore.add("");
            bannerLore.add("&7Trạng thái: " + formatStateBadge(state));
            if (state == SeasonState.PREVIEW) {
                bannerLore.add("&eMở chính thức sau: &f" + TimeUtil.formatRemaining(TimeUtil.parseIsoOrNull(season.getActiveStartIso())));
                bannerLore.add(canPreview
                        ? "&a✓ Bạn có đặc quyền Trải Nghiệm Trước (PREVIEW)!"
                        : "&7Đặc quyền Trải Nghiệm Trước dành cho Rank Cao.");
            } else if (state == SeasonState.ACTIVE && season.getEndIso() != null) {
                bannerLore.add("&7Kết thúc sau: &f" + TimeUtil.formatRemaining(TimeUtil.parseIsoOrNull(season.getEndIso())));
            }
            bannerLore.add("");
            bannerLore.add("&7Điểm sự kiện của bạn: &e" + points);
            bannerLore.add("&7Xu Hồi Ức hiện có: &#F4A261" + tokens);

            inv.setItem(4, buildButton(parseMat(season.getIconMaterial(), Material.NETHER_STAR),
                    season.getDisplayName(), bannerLore, null, null, true));

            // Hàng 3 (slots 19..25): Các chức năng chính cách thoáng, không kính màu
            inv.setItem(20, buildButton(Material.EMERALD, "&#52B788&lShop Đổi Quà",
                    List.of("&7Đổi vật phẩm, danh hiệu và quà", "&7của mùa " + season.getDisplayName(), "", "&eChạm để mở"),
                    "OPEN_SHOP", season.getSeasonId(), false));

            inv.setItem(21, buildButton(Material.BOOK, "&#4CC9F0&lSổ Sưu Tập (Codex)",
                    List.of("&7Xem bộ sưu tập & đóng dấu đồ cũ", "&7không làm mất vật phẩm.", "&7Nhận thưởng mốc 50% / 100%!", "", "&eChạm để mở"),
                    "OPEN_CODEX", season.getSeasonId(), false));

            inv.setItem(22, buildButton(Material.GOLD_INGOT, "&#FFD166&lBảng Xếp Hạng",
                    List.of(state == SeasonState.PREVIEW
                            ? "&eĐang đóng băng Đua Top trong pha PREVIEW"
                            : "&7Xem Top 10 người chơi dẫn đầu mùa này", "", "&eChạm để xem"),
                    "OPEN_TOP", season.getSeasonId(), false));

            inv.setItem(23, buildButton(Material.ENDER_CHEST, "&#F4A261&lKho Hồi Ức",
                    List.of("&7Dùng Xu Hồi Ức đổi lại vật phẩm", "&7trang trí từ các mùa trước.", "&7Hiện có: &#F4A261" + tokens + " Xu", "", "&eChạm để mở"),
                    "OPEN_LEGACY", season.getSeasonId(), false));

            if (state == SeasonState.PREVIEW) {
                inv.setItem(24, buildButton(Material.DIAMOND_SWORD,
                        canPreview ? "&#80FFDB&lMượn Đồ Dùng Thử" : "&8Mượn Đồ Dùng Thử (Khóa)",
                        canPreview
                                ? List.of("&7Trải nghiệm trước giáp & vũ khí mùa mới", "&7trong thời hạn dùng thử (không rơi khi chết).", "", "&eChạm để chọn món")
                                : List.of("&cChỉ mở trong pha PREVIEW cho Rank Cao.", "&7Hãy chờ ngày mở chính thức nhé!"),
                        canPreview ? "OPEN_TRIAL" : null, season.getSeasonId(), canPreview));

                if (season.getPreviewBossTestHandler() != null) {
                    inv.setItem(25, buildButton(Material.WITHER_SKELETON_SKULL,
                            canPreview ? "&#FF6B6B&lTest Boss Thử Nghiệm" : "&8Test Boss (Khóa)",
                            canPreview
                                    ? List.of("&7Tham gia thử sức với Boss mùa mới", "&7trước khi mở chính thức.", "", "&eChạm để bắt đầu")
                                    : List.of("&cChỉ mở trong pha PREVIEW cho Rank Cao."),
                            canPreview ? "TEST_BOSS" : null, season.getSeasonId(), false));
                }
            }
        } else {
            inv.setItem(22, buildButton(Material.CLOCK, "&eChưa Có Sự Kiện Nào",
                    List.of("&7Hiện chưa có mùa sự kiện nào được đăng ký.", "&7Hãy quay lại sau nhé!"), null, null, false));
        }

        // Hàng 5 (slots 37..43): Danh sách tất cả các mùa (kể cả mùa cũ đã xóa plugin phụ)
        int slot = 37;
        for (SeasonDefinition s : plugin.getSeasonManager().getAllSeasons()) {
            if (slot > 43) break;
            SeasonState st = plugin.getSeasonManager().getSeasonState(s.getSeasonId());
            if (st == SeasonState.DISABLED && !player.hasPermission("soraevent.admin")) continue;
            boolean isSelected = s.getSeasonId().equals(seasonId);
            inv.setItem(slot++, buildButton(
                    parseMat(s.getIconMaterial(), Material.PAPER),
                    s.getDisplayName() + (isSelected ? " &a[Đang Xem]" : ""),
                    List.of("&7Trạng thái: " + formatStateBadge(st), "", "&eChạm để chuyển sang mùa này"),
                    "SELECT_SEASON", s.getSeasonId(), isSelected));
        }

        inv.setItem(49, buildButton(Material.BARRIER, "&cĐóng Menu", List.of("&7Chạm để thoát"), "CLOSE", "", false));
        player.openInventory(inv);
    }

    public void openShop(Player player, String seasonId, boolean legacyVault) {
        Optional<SeasonDefinition> opt = plugin.getSeasonManager().getSeason(seasonId);
        if (opt.isEmpty() && !legacyVault) {
            openHub(player, null);
            return;
        }
        EventGuiHolder holder = new EventGuiHolder(
                legacyVault ? EventGuiHolder.PageType.LEGACY_VAULT : EventGuiHolder.PageType.SHOP,
                seasonId);
        String title = legacyVault ? "&#F4A261&lKHO HỒI ỨC" : "&#52B788&lSHOP ĐỔI QUÀ";
        Inventory inv = Bukkit.createInventory(holder, 54, TextUtil.color(title));
        holder.setInventory(inv);

        List<ShopOffer> offers = new ArrayList<>();
        if (legacyVault) {
            for (SeasonDefinition s : plugin.getSeasonManager().getAllSeasons()) {
                for (ShopOffer o : s.getShopOffers()) {
                    if (o.isAvailableInLegacyVault()) offers.add(o);
                }
            }
        } else {
            offers.addAll(opt.get().getShopOffers());
        }

        String today = TimeUtil.todayKeyVn();
        int slot = 10;
        for (ShopOffer offer : offers) {
            if (slot == 17) slot = 19;
            if (slot == 26) slot = 28;
            if (slot == 35) slot = 37;
            if (slot > 43) break;

            List<String> lore = new ArrayList<>(offer.getDescription());
            lore.add("");
            if (!legacyVault && offer.getPointCost() > 0) lore.add("&7Giá điểm mùa: &e" + offer.getPointCost());
            if (offer.getVaultMoneyCost() > 0) lore.add("&7Giá tiền: &a" + String.format("%,.0f$", offer.getVaultMoneyCost()));
            if (offer.getLegacyTokenCost() > 0) lore.add("&7Giá Xu Hồi Ức: &#F4A261" + offer.getLegacyTokenCost());

            if (offer.getDailyLimit() > 0) {
                int bought = plugin.getDatabaseManager().getShopBoughtCount(player.getUniqueId(), offer.getSeasonId(), offer.getOfferId(), today);
                lore.add("&7Giới hạn ngày (VN): &f" + bought + "/" + offer.getDailyLimit());
            }
            if (offer.getSeasonLimit() > 0) {
                int bought = plugin.getDatabaseManager().getShopBoughtCount(player.getUniqueId(), offer.getSeasonId(), offer.getOfferId(), "ALL");
                lore.add("&7Giới hạn mùa: &f" + bought + "/" + offer.getSeasonLimit());
            }
            lore.add("");
            lore.add("&eChạm để đổi ngay");

            inv.setItem(slot++, buildButton(
                    parseMat(offer.getDisplayMaterial(), Material.CHEST),
                    offer.getDisplayName() != null ? offer.getDisplayName() : offer.getOfferId(),
                    lore,
                    legacyVault ? "BUY_LEGACY" : "BUY_SHOP",
                    offer.getSeasonId() + "|" + offer.getOfferId(),
                    false));
        }

        if (offers.isEmpty()) {
            inv.setItem(22, buildButton(Material.BARRIER, "&7Chưa có vật phẩm nào",
                    List.of(legacyVault
                            ? "&7Hiện chưa có vật phẩm hồi ức nào được mở bán."
                            : "&7Mùa này hiện chưa có vật phẩm trong Shop."), null, null, false));
        }

        inv.setItem(49, buildButton(Material.ARROW, "&eQuay Lại", List.of("&7Về menu chính /event"), "BACK_HUB", seasonId != null ? seasonId : "", false));
        player.openInventory(inv);
    }

    public void openCodex(Player player, String seasonId) {
        Optional<SeasonDefinition> opt = plugin.getSeasonManager().getSeason(seasonId);
        if (opt.isEmpty()) {
            openHub(player, null);
            return;
        }
        SeasonDefinition season = opt.get();
        EventGuiHolder holder = new EventGuiHolder(EventGuiHolder.PageType.CODEX, seasonId);
        Inventory inv = Bukkit.createInventory(holder, 54, TextUtil.color("&#4CC9F0&lSỔ SƯU TẬP"));
        holder.setInventory(inv);

        Set<String> unlocked = plugin.getDatabaseManager().getUnlockedCodexItems(player.getUniqueId(), seasonId);
        List<EventItemDefinition> trackables = season.getItems().stream().filter(EventItemDefinition::isCodexTrackable).toList();
        int total = trackables.size();
        long validUnlocked = trackables.stream().filter(i -> unlocked.contains(i.getItemId())).count();
        int percent = total == 0 ? 100 : (int) Math.min(100, Math.round((validUnlocked * 100.0) / total));

        int slot = 10;
        for (EventItemDefinition item : trackables) {
            if (slot == 17) slot = 19;
            if (slot == 26) slot = 28;
            if (slot > 34) break;

            boolean hasUnlocked = unlocked.contains(item.getItemId());
            List<String> lore = new ArrayList<>();
            if (hasUnlocked) {
                lore.add("&a✓ Đã đóng dấu vào Sổ Sưu Tập");
            } else {
                lore.add("&7Chưa đóng dấu");
                lore.add("&eNếu đang giữ món này trong túi đồ,");
                lore.add("&echạm vào đây để đóng dấu (không mất đồ)!");
            }
            if (item.isLimited()) {
                lore.add("&#FFD166★ Vật phẩm giới hạn (LIMITED)");
            }

            inv.setItem(slot++, buildButton(
                    hasUnlocked ? parseMat(item.getMaterial(), Material.NETHER_STAR) : Material.GRAY_DYE,
                    (hasUnlocked ? "&a" : "&7") + item.getDisplayName(),
                    lore,
                    hasUnlocked ? null : "STAMP_CODEX",
                    seasonId + "|" + item.getItemId(),
                    hasUnlocked));
        }

        // Hàng 5 (slots 38..42): Mốc thưởng Sổ Sưu Tập
        int mSlot = 38;
        for (CodexMilestone ms : season.getCodexMilestones()) {
            if (mSlot > 42) break;
            boolean claimed = plugin.getDatabaseManager().hasClaimedCodexMilestone(player.getUniqueId(), seasonId, ms.getMilestoneId());
            boolean reached = percent >= ms.getRequiredPercent();
            List<String> lore = new ArrayList<>();
            lore.add("&7Tiến độ hiện tại: &b" + percent + "% &7/ &e" + ms.getRequiredPercent() + "%");
            if (ms.getVaultMoneyReward() > 0) lore.add("&7Thưởng tiền: &a" + String.format("%,.0f$", ms.getVaultMoneyReward()));
            if (ms.getDeluxeTagId() != null && !ms.getDeluxeTagId().isBlank()) lore.add("&7Thưởng Tag: &d" + ms.getDeluxeTagId());
            lore.add("");
            if (claimed) lore.add("&a✓ Đã nhận thưởng");
            else if (reached) lore.add("&eChạm để nhận thưởng ngay!");
            else lore.add("&cChưa đủ mốc sưu tầm");

            inv.setItem(mSlot++, buildButton(
                    claimed ? Material.LIME_CONCRETE : (reached ? Material.CHEST_MINECART : Material.MINECART),
                    "&#FFD166&l" + ms.getTitle(),
                    lore,
                    (!claimed && reached) ? "CLAIM_CODEX" : null,
                    seasonId + "|" + ms.getMilestoneId(),
                    !claimed && reached));
        }

        inv.setItem(49, buildButton(Material.ARROW, "&eQuay Lại", List.of("&7Về menu chính /event"), "BACK_HUB", seasonId, false));
        player.openInventory(inv);
    }

    public void openTop(Player player, String seasonId) {
        Optional<SeasonDefinition> opt = plugin.getSeasonManager().getSeason(seasonId);
        if (opt.isEmpty()) {
            openHub(player, null);
            return;
        }
        SeasonState state = plugin.getSeasonManager().getSeasonState(seasonId);
        EventGuiHolder holder = new EventGuiHolder(EventGuiHolder.PageType.TOP, seasonId);
        Inventory inv = Bukkit.createInventory(holder, 54, TextUtil.color("&#FFD166&lBẢNG XẾP HẠNG"));
        holder.setInventory(inv);

        if (state == SeasonState.PREVIEW) {
            inv.setItem(22, buildButton(Material.ICE, "&bĐua Top Đang Đóng Băng",
                    List.of("&7Đang trong pha Trải Nghiệm Trước (PREVIEW).", "&7Bảng xếp hạng sẽ mở khi sự kiện chính thức bắt đầu!"),
                    null, null, true));
        } else {
            List<DatabaseManager.LeaderboardEntry> top = plugin.getDatabaseManager().getTopPlayers(seasonId, 10);
            int[] slots = {13, 21, 23, 29, 30, 31, 32, 33, 39, 41};
            for (int i = 0; i < top.size() && i < slots.length; i++) {
                DatabaseManager.LeaderboardEntry e = top.get(i);
                Material icon = switch (i) {
                    case 0 -> Material.NETHER_STAR;
                    case 1 -> Material.GOLD_BLOCK;
                    case 2 -> Material.IRON_BLOCK;
                    default -> Material.PAPER;
                };
                inv.setItem(slots[i], buildButton(icon,
                        "&#FFD166#" + (i + 1) + " &f" + e.playerName(),
                        List.of("&7Điểm sự kiện: &e" + e.points()),
                        null, null, i < 3));
            }
            if (top.isEmpty()) {
                inv.setItem(22, buildButton(Material.PAPER, "&7Chưa có dữ liệu xếp hạng",
                        List.of("&7Hãy là người đầu tiên ghi điểm mùa này!"), null, null, false));
            }
        }

        inv.setItem(49, buildButton(Material.ARROW, "&eQuay Lại", List.of("&7Về menu chính /event"), "BACK_HUB", seasonId, false));
        player.openInventory(inv);
    }

    public void openTrialMenu(Player player, String seasonId) {
        Optional<SeasonDefinition> opt = plugin.getSeasonManager().getSeason(seasonId);
        if (opt.isEmpty()) {
            openHub(player, null);
            return;
        }
        EventGuiHolder holder = new EventGuiHolder(EventGuiHolder.PageType.TRIAL, seasonId);
        Inventory inv = Bukkit.createInventory(holder, 54, TextUtil.color("&#80FFDB&lMƯỢN ĐỒ DÙNG THỬ"));
        holder.setInventory(inv);

        int durMins = plugin.getConfig().getInt("preview.trial-duration-minutes", 15);
        int slot = 10;
        for (EventItemDefinition item : opt.get().getItems()) {
            if (!item.isTrialAllowed()) continue;
            if (slot == 17) slot = 19;
            if (slot == 26) slot = 28;
            if (slot > 34) break;

            long cdUntil = plugin.getDatabaseManager().getTrialCooldownUntil(player.getUniqueId(), seasonId, item.getItemId());
            boolean onCd = System.currentTimeMillis() < cdUntil;
            List<String> lore = new ArrayList<>(item.getLore());
            lore.add("");
            lore.add("&bThời lượng dùng thử: &f" + durMins + " phút");
            lore.add(onCd ? "&cĐang hồi chiêu: &e" + TimeUtil.formatRemainingMs(cdUntil) : "&eChạm để mượn ngay!");

            inv.setItem(slot++, buildButton(
                    parseMat(item.getMaterial(), Material.DIAMOND_SWORD),
                    item.getDisplayName(),
                    lore,
                    onCd ? null : "BORROW_TRIAL",
                    seasonId + "|" + item.getItemId(),
                    !onCd));
        }

        if (slot == 10) {
            inv.setItem(22, buildButton(Material.BARRIER, "&7Chưa có đồ dùng thử",
                    List.of("&7Mùa này chưa cấu hình vật phẩm dùng thử."), null, null, false));
        }

        inv.setItem(49, buildButton(Material.ARROW, "&eQuay Lại", List.of("&7Về menu chính /event"), "BACK_HUB", seasonId, false));
        player.openInventory(inv);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        clickCooldowns.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof EventGuiHolder)) return;
        event.setCancelled(true);
        if (event.getClickedInventory() == null || !(event.getClickedInventory().getHolder() instanceof EventGuiHolder)) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType().isAir() || !clicked.hasItemMeta()) return;
        PersistentDataContainer pdc = clicked.getItemMeta().getPersistentDataContainer();
        String action = pdc.get(plugin.getPdcKeys().guiAction, PersistentDataType.STRING);
        String payload = pdc.getOrDefault(plugin.getPdcKeys().guiPayload, PersistentDataType.STRING, "");
        if (action == null || action.isBlank()) return;

        long now = System.currentTimeMillis();
        long last = clickCooldowns.getOrDefault(player.getUniqueId(), 0L);
        if (now - last < 400L) return;
        clickCooldowns.put(player.getUniqueId(), now);

        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.1f);

        switch (action) {
            case "CLOSE" -> player.closeInventory();
            case "BACK_HUB", "SELECT_SEASON" -> openHub(player, payload.isBlank() ? null : payload);
            case "OPEN_SHOP" -> openShop(player, payload, false);
            case "OPEN_LEGACY" -> openShop(player, payload, true);
            case "OPEN_CODEX" -> openCodex(player, payload);
            case "OPEN_TOP" -> openTop(player, payload);
            case "OPEN_TRIAL" -> openTrialMenu(player, payload);
            case "TEST_BOSS" -> {
                player.closeInventory();
                plugin.getSeasonManager().getSeason(payload).ifPresent(s -> {
                    if (s.getPreviewBossTestHandler() != null && plugin.getSeasonManager().canAccessPreview(player, s.getSeasonId())) {
                        plugin.getDatabaseManager().runAsync(() ->
                                plugin.getDatabaseManager().markPreviewParticipated(player.getUniqueId(), player.getName(), s.getSeasonId()));
                        s.getPreviewBossTestHandler().accept(player);
                    }
                });
            }
            case "STAMP_CODEX" -> handleManualStamp(player, payload);
            case "CLAIM_CODEX" -> handleClaimCodexMilestone(player, payload);
            case "BUY_SHOP" -> handleBuyOffer(player, payload, false);
            case "BUY_LEGACY" -> handleBuyOffer(player, payload, true);
            case "BORROW_TRIAL" -> handleBorrowTrial(player, payload);
            default -> {}
        }
    }

    private void handleManualStamp(Player player, String payload) {
        String[] parts = payload.split("\\|", 2);
        if (parts.length < 2) return;
        String seasonId = parts[0];
        String itemId = parts[1];

        boolean foundInInv = false;
        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack == null || stack.getType().isAir()) continue;
            if (plugin.getItemFactory().isTrialItem(stack) || plugin.getItemFactory().isPreviewLocked(stack)) continue;
            Optional<String> foundId = plugin.getItemFactory().getEventItemId(stack);
            if (foundId.isPresent() && foundId.get().equals(itemId)) {
                foundInInv = true;
                break;
            }
        }
        if (!foundInInv) {
            player.sendMessage(TextUtil.color(plugin.getConfig().getString("prefix", "")
                    + "&cBạn cần mang vật phẩm này trong túi đồ (không phải đồ dùng thử/PREVIEW) để đóng dấu!"));
            return;
        }
        plugin.getSeasonManager().getItemDefinition(itemId).ifPresent(def -> {
            if (!seasonId.equals(def.getSeasonId())) return;
            plugin.getDatabaseManager().runAsync(() -> {
                plugin.getDatabaseManager().unlockCodexItem(player.getUniqueId(), seasonId, itemId);
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (!player.isOnline()) return;
                    String seasonName = plugin.getSeasonManager().getSeason(seasonId).map(SeasonDefinition::getDisplayName).orElse(seasonId);
                    String msg = plugin.getConfig().getString("messages.codex-unlocked",
                            "&a[Sổ Sưu Tập] &fBạn vừa đóng dấu vật phẩm &e%item% &fvào mùa &b%season%&f!");
                    player.sendMessage(TextUtil.color(plugin.getConfig().getString("prefix", "")
                            + msg.replace("%item%", def.getDisplayName()).replace("%season%", seasonName)));
                    openCodex(player, seasonId);
                });
            });
        });
    }

    private void handleClaimCodexMilestone(Player player, String payload) {
        String[] parts = payload.split("\\|", 2);
        if (parts.length < 2) return;
        String seasonId = parts[0];
        String milestoneId = parts[1];

        Optional<SeasonDefinition> opt = plugin.getSeasonManager().getSeason(seasonId);
        if (opt.isEmpty()) return;
        CodexMilestone ms = opt.get().getCodexMilestones().stream()
                .filter(m -> m.getMilestoneId().equals(milestoneId)).findFirst().orElse(null);
        if (ms == null) return;

        List<EventItemDefinition> trackables = opt.get().getItems().stream().filter(EventItemDefinition::isCodexTrackable).toList();
        Set<String> unlocked = plugin.getDatabaseManager().getUnlockedCodexItems(player.getUniqueId(), seasonId);
        long validUnlocked = trackables.stream().filter(i -> unlocked.contains(i.getItemId())).count();
        int percent = trackables.isEmpty() ? 100 : (int) Math.min(100, Math.round((validUnlocked * 100.0) / trackables.size()));
        if (percent < ms.getRequiredPercent()) {
            player.sendMessage(TextUtil.color(plugin.getConfig().getString("prefix", "")
                    + "&cBạn chưa đạt đủ mốc sưu tầm (" + percent + "% / " + ms.getRequiredPercent() + "%)."));
            return;
        }
        if (ms.getVaultMoneyReward() > 0 && !plugin.getHookManager().hasEconomy()) {
            player.sendMessage(TextUtil.color(plugin.getConfig().getString("prefix", "")
                    + "&cHệ thống kinh tế Vault chưa sẵn sàng, vui lòng thử lại sau."));
            return;
        }
        if (!plugin.getDatabaseManager().claimCodexMilestone(player.getUniqueId(), seasonId, milestoneId)) return;

        if (ms.getVaultMoneyReward() > 0) {
            plugin.getHookManager().depositMoney(player, ms.getVaultMoneyReward());
        }
        if (ms.getDeluxeTagId() != null && !ms.getDeluxeTagId().isBlank()) {
            plugin.getHookManager().grantDeluxeTag(player, ms.getDeluxeTagId());
        }
        for (String cmd : ms.getCommands()) {
            plugin.getHookManager().dispatchRewardCommand(player, cmd);
        }
        String msg = plugin.getConfig().getString("messages.codex-milestone-claimed", "&aBạn đã nhận thưởng mốc &e%title%!");
        player.sendMessage(TextUtil.color(plugin.getConfig().getString("prefix", "") + msg.replace("%title%", ms.getTitle())));
        openCodex(player, seasonId);
    }

    private void handleBuyOffer(Player player, String payload, boolean legacyVault) {
        String[] parts = payload.split("\\|", 2);
        if (parts.length < 2) return;
        String seasonId = parts[0];
        String offerId = parts[1];

        Optional<SeasonDefinition> opt = plugin.getSeasonManager().getSeason(seasonId);
        if (opt.isEmpty()) return;
        if (!legacyVault) {
            SeasonState st = plugin.getSeasonManager().getSeasonState(seasonId);
            if (st == SeasonState.DISABLED || st == SeasonState.ENDED) {
                player.sendMessage(TextUtil.color(plugin.getConfig().getString("prefix", "")
                        + "&cShop mùa này đã đóng! Vui lòng dùng Kho Hồi Ức nếu muốn đổi đồ trang trí cũ."));
                return;
            }
        }
        ShopOffer offer = opt.get().getShopOffers().stream()
                .filter(o -> o.getOfferId().equals(offerId)).findFirst().orElse(null);
        if (offer == null) return;
        if (legacyVault && !offer.isAvailableInLegacyVault()) {
            sendMsg(player, "messages.no-permission", "");
            return;
        }

        int pointCost = legacyVault ? 0 : Math.max(0, offer.getPointCost());
        int tokenCost = Math.max(0, offer.getLegacyTokenCost());
        double moneyCost = Math.max(0.0, offer.getVaultMoneyCost());
        if (legacyVault && tokenCost <= 0 && moneyCost <= 0.0) {
            player.sendMessage(TextUtil.color(plugin.getConfig().getString("prefix", "")
                    + "&cVật phẩm này chưa cấu hình giá đổi trong Kho Hồi Ức!"));
            return;
        }

        if (moneyCost > 0 && !plugin.getHookManager().hasEnoughMoney(player, moneyCost)) {
            sendMsg(player, "messages.shop-not-enough-money", String.format("%,.0f", moneyCost));
            return;
        }

        // 1. Giữ chỗ & trừ điểm/Xu/giới hạn bằng 1 transaction SQLite nguyên tử (chống race condition dupe)
        String today = TimeUtil.todayKeyVn();
        String reserveResult = plugin.getDatabaseManager().tryReserveShopPurchase(
                player.getUniqueId(), player.getName(), seasonId, offerId, today,
                offer.getDailyLimit(), offer.getSeasonLimit(), pointCost, tokenCost
        );
        switch (reserveResult) {
            case "LIMIT" -> { sendMsg(player, "messages.shop-limit-reached", ""); return; }
            case "POINTS" -> { sendMsg(player, "messages.shop-not-enough-points", String.valueOf(pointCost)); return; }
            case "TOKENS" -> { sendMsg(player, "messages.shop-not-enough-tokens", String.valueOf(tokenCost)); return; }
            case "OK" -> {}
            default -> {
                player.sendMessage(TextUtil.color(plugin.getConfig().getString("prefix", "") + "&cGiao dịch tạm lỗi, vui lòng thử lại!"));
                return;
            }
        }

        // 2. Trừ tiền Vault & kiểm tra kết quả boolean — hoàn điểm/Xu nếu Vault từ chối
        if (moneyCost > 0 && !plugin.getHookManager().withdrawMoney(player, moneyCost)) {
            if (pointCost > 0) plugin.getDatabaseManager().addPoints(player.getUniqueId(), player.getName(), seasonId, pointCost, false);
            if (tokenCost > 0) plugin.getDatabaseManager().addLegacyTokens(player.getUniqueId(), player.getName(), tokenCost);
            sendMsg(player, "messages.shop-not-enough-money", String.format("%,.0f", moneyCost));
            return;
        }

        // 3. Trao quà
        if (offer.getRewardItemId() != null && !offer.getRewardItemId().isBlank()) {
            plugin.getSeasonManager().giveEventItem(player, offer.getRewardItemId(), 1, offer.getRewardAmount());
        }
        if (offer.getRewardTagId() != null && !offer.getRewardTagId().isBlank()) {
            plugin.getHookManager().grantDeluxeTag(player, offer.getRewardTagId());
        }
        for (String cmd : offer.getRewardCommands()) {
            plugin.getHookManager().dispatchRewardCommand(player, cmd);
        }

        String msg = plugin.getConfig().getString("messages.shop-purchased", "&aĐổi thành công &f%item% &ax%amount%&a!")
                .replace("%item%", offer.getDisplayName() != null ? offer.getDisplayName() : offer.getOfferId())
                .replace("%amount%", String.valueOf(offer.getRewardAmount()));
        player.sendMessage(TextUtil.color(plugin.getConfig().getString("prefix", "") + msg));
        openShop(player, seasonId, legacyVault);
    }

    private void handleBorrowTrial(Player player, String payload) {
        String[] parts = payload.split("\\|", 2);
        if (parts.length < 2) return;
        String seasonId = parts[0];
        String itemId = parts[1];

        if (plugin.getSeasonManager().getSeasonState(seasonId) != SeasonState.PREVIEW
                || !plugin.getSeasonManager().canAccessPreview(player, seasonId)) {
            sendMsg(player, "messages.no-permission", "");
            return;
        }
        Optional<EventItemDefinition> opt = plugin.getSeasonManager().getItemDefinition(itemId);
        if (opt.isEmpty() || !opt.get().isTrialAllowed()) return;

        long cdUntil = plugin.getDatabaseManager().getTrialCooldownUntil(player.getUniqueId(), seasonId, itemId);
        if (System.currentTimeMillis() < cdUntil) {
            String msg = plugin.getConfig().getString("messages.trial-cooldown", "&cCần chờ thêm &e%time%")
                    .replace("%time%", TimeUtil.formatRemainingMs(cdUntil));
            player.sendMessage(TextUtil.color(plugin.getConfig().getString("prefix", "") + msg));
            return;
        }

        int durMins = Math.max(1, plugin.getConfig().getInt("preview.trial-duration-minutes", 15));
        int cdMins = Math.max(durMins, plugin.getConfig().getInt("preview.trial-cooldown-minutes", 60));
        long expireAt = System.currentTimeMillis() + (durMins * 60_000L);
        long nextCd = System.currentTimeMillis() + (cdMins * 60_000L);

        if (player.getInventory().firstEmpty() == -1) {
            player.sendMessage(TextUtil.color(plugin.getConfig().getString("prefix", "")
                    + "&cTúi đồ của bạn đang đầy! Hãy dọn trống ít nhất 1 ô trước khi mượn đồ dùng thử."));
            return;
        }
        ItemStack trialStack = plugin.getItemFactory().createItem(opt.get(), 1, false, true, expireAt);
        player.getInventory().addItem(trialStack);
        plugin.getDatabaseManager().setTrialCooldownUntil(player.getUniqueId(), seasonId, itemId, nextCd);
        plugin.getDatabaseManager().runAsync(() ->
                plugin.getDatabaseManager().markPreviewParticipated(player.getUniqueId(), player.getName(), seasonId));

        String msg = plugin.getConfig().getString("messages.trial-granted", "&aĐã mượn &f%item% &atrong &e%minutes% phút")
                .replace("%item%", opt.get().getDisplayName())
                .replace("%minutes%", String.valueOf(durMins));
        player.sendMessage(TextUtil.color(plugin.getConfig().getString("prefix", "") + msg));
        player.closeInventory();
    }

    private void sendMsg(Player player, String key, String cost) {
        String msg = plugin.getConfig().getString(key, "&cKhông thể thực hiện.").replace("%cost%", cost);
        player.sendMessage(TextUtil.color(plugin.getConfig().getString("prefix", "") + msg));
    }

    private ItemStack buildButton(Material mat, String name, List<String> lore, String action, String payload, boolean glow) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.color(name));
            meta.lore(TextUtil.colorList(lore));
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            if (glow) meta.setEnchantmentGlintOverride(true);
            if (action != null && !action.isBlank()) {
                PersistentDataContainer pdc = meta.getPersistentDataContainer();
                pdc.set(plugin.getPdcKeys().guiAction, PersistentDataType.STRING, action);
                pdc.set(plugin.getPdcKeys().guiPayload, PersistentDataType.STRING, payload != null ? payload : "");
            }
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private Material parseMat(String name, Material fallback) {
        if (name == null || name.isBlank()) return fallback;
        Material m = Material.matchMaterial(name);
        return (m != null && m.isItem()) ? m : fallback;
    }

    private String formatStateBadge(SeasonState st) {
        return switch (st) {
            case PREVIEW -> "&bTRẢI NGHIỆM TRƯỚC (PREVIEW)";
            case ACTIVE -> "&aĐANG DIỄN RA (ACTIVE)";
            case ENDED -> "&7ĐÃ KẾT THÚC (ENDED)";
            case DISABLED -> "&8ĐANG TẮT (DISABLED)";
        };
    }
}
