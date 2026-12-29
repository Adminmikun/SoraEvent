package vn.soramc.soraevent.item;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import vn.soramc.soraevent.SoraEventPlugin;
import vn.soramc.soraevent.api.EventItemDefinition;
import vn.soramc.soraevent.api.SeasonState;
import vn.soramc.soraevent.util.TextUtil;
import vn.soramc.soraevent.util.TimeUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Tạo, đọc PDC và đồng bộ ItemMeta tại chỗ (in-place sync) cho vật phẩm sự kiện.
 * Tích hợp Legacy Bridge tự nhận diện đồ cũ từ SoraNoelEvent.
 */
public final class ItemFactory {

    private final SoraEventPlugin plugin;
    private final PdcKeys keys;

    public ItemFactory(SoraEventPlugin plugin, PdcKeys keys) {
        this.plugin = plugin;
        this.keys = keys;
    }

    public ItemStack createItem(EventItemDefinition def, int level, boolean previewLocked, boolean trial, long trialExpireEpochMs) {
        Material mat = Material.matchMaterial(def.getMaterial() != null ? def.getMaterial() : "PAPER");
        if (mat == null || !mat.isItem()) mat = Material.PAPER;

        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack;

        applyDefinitionToMeta(meta, def, Math.max(1, level), previewLocked, trial, trialExpireEpochMs);
        stack.setItemMeta(meta);
        return stack;
    }

    private void applyDefinitionToMeta(ItemMeta meta, EventItemDefinition def, int level, boolean previewLocked, boolean trial, long trialExpireEpochMs) {
        String name = def.getDisplayName() != null ? def.getDisplayName() : def.getItemId();
        if (level > 1 && !name.contains("Lv.")) {
            name = name + " &e[Lv." + level + "]";
        }
        if (trial) {
            name = "&b[Dùng Thử] &r" + name;
        }
        meta.displayName(TextUtil.color(name));

        List<Component> lore = new ArrayList<>(TextUtil.colorList(def.getLore()));
        if (def.isLimited()) {
            lore.add(TextUtil.color("&#FFD166★ Vật Phẩm Giới Hạn (LIMITED)"));
        }
        if (previewLocked) {
            lore.add(TextUtil.color("&e[PREVIEW] Tạm khóa giao dịch cho đến giờ mở chính thức"));
        }
        if (trial) {
            lore.add(TextUtil.color("&b[TRẢI NGHIỆM] Tự thu hồi sau: &f" + TimeUtil.formatRemainingMs(trialExpireEpochMs)));
            lore.add(TextUtil.color("&7Không thể thả, cất rương hoặc giao dịch"));
        }
        meta.lore(lore);

        if (def.getCustomModelData() > 0) {
            meta.setCustomModelData(def.getCustomModelData());
        }
        meta.setUnbreakable(def.isUnbreakable());
        if (def.isUnbreakable()) {
            meta.addItemFlags(ItemFlag.HIDE_UNBREAKABLE);
        }

        if (def.getEnchants() != null && !def.getEnchants().isEmpty()) {
            var enchantRegistry = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT);
            for (Map.Entry<String, Integer> e : def.getEnchants().entrySet()) {
                NamespacedKey key = NamespacedKey.fromString(e.getKey().toLowerCase(Locale.ROOT));
                Enchantment ench = enchantRegistry.get(key);
                if (ench != null && e.getValue() > 0) {
                    meta.addEnchant(ench, e.getValue(), true);
                }
            }
        } else if (def.isGlowing()) {
            meta.setEnchantmentGlintOverride(true);
        }

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(keys.itemId, PersistentDataType.STRING, def.getItemId());
        pdc.set(keys.seasonId, PersistentDataType.STRING, def.getSeasonId());
        pdc.set(keys.level, PersistentDataType.INTEGER, level);

        if (previewLocked) {
            pdc.set(keys.previewLocked, PersistentDataType.BYTE, (byte) 1);
        } else {
            pdc.remove(keys.previewLocked);
        }

        if (trial) {
            pdc.set(keys.trial, PersistentDataType.BYTE, (byte) 1);
            pdc.set(keys.trialExpire, PersistentDataType.LONG, trialExpireEpochMs);
        } else {
            pdc.remove(keys.trial);
            pdc.remove(keys.trialExpire);
        }
    }

    /**
     * Đồng bộ ItemMeta tại chỗ:
     * 1. Nếu là đồ cũ của SoraNoelEvent -> tự gắn PDC soraevent:* (giữ nguyên toàn bộ enchant/tên/cấp).
     * 2. Nếu là đồ preview_locked nhưng mùa đã chuyển sang ACTIVE -> tự động gỡ khóa giao dịch!
     */
    public boolean syncItemInPlace(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || !stack.hasItemMeta()) return false;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return false;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        boolean changed = false;

        // 1. Legacy Bridge: nhận diện mọi khóa PDC thuộc namespace soranoelevent
        String itemId = pdc.get(keys.itemId, PersistentDataType.STRING);
        if (itemId == null) {
            Optional<EventItemDefinition> mapped = detectLegacyNoelDefinition(pdc);
            if (mapped.isPresent()) {
                int lvl = detectLegacyNoelLevel(pdc);
                pdc.set(keys.itemId, PersistentDataType.STRING, mapped.get().getItemId());
                pdc.set(keys.seasonId, PersistentDataType.STRING, mapped.get().getSeasonId());
                pdc.set(keys.level, PersistentDataType.INTEGER, Math.max(1, lvl));
                itemId = mapped.get().getItemId();
                changed = true;
            }
        }

        // 2. Tự động gỡ preview_locked khi mùa đã chuyển sang ACTIVE hoặc ENDED
        if (itemId != null && pdc.has(keys.previewLocked, PersistentDataType.BYTE)) {
            String seasonId = pdc.get(keys.seasonId, PersistentDataType.STRING);
            if (seasonId != null) {
                SeasonState st = plugin.getSeasonManager().getSeasonState(seasonId);
                if (st == SeasonState.ACTIVE || st == SeasonState.ENDED) {
                    pdc.remove(keys.previewLocked);
                    List<Component> currentLore = meta.lore();
                    if (currentLore != null) {
                        List<Component> cleaned = new ArrayList<>();
                        for (Component line : currentLore) {
                            if (!TextUtil.plain(line).contains("[PREVIEW]")) {
                                cleaned.add(line);
                            }
                        }
                        meta.lore(cleaned);
                    }
                    changed = true;
                }
            }
        }

        if (changed) {
            stack.setItemMeta(meta);
        }
        return changed;
    }

    public Optional<String> getEventItemId(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || !stack.hasItemMeta()) return Optional.empty();
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return Optional.empty();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        String id = pdc.get(keys.itemId, PersistentDataType.STRING);
        if (id != null) return Optional.of(id);

        // Fallback đọc nhanh Legacy Noel nếu chưa kịp sync
        return detectLegacyNoelDefinition(pdc).map(EventItemDefinition::getItemId);
    }

    public int getItemLevel(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) return 1;
        PersistentDataContainer pdc = stack.getItemMeta().getPersistentDataContainer();
        if (pdc.has(keys.level, PersistentDataType.INTEGER)) {
            return Math.max(1, pdc.getOrDefault(keys.level, PersistentDataType.INTEGER, 1));
        }
        return detectLegacyNoelLevel(pdc);
    }

    public boolean isTrialItem(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || !stack.hasItemMeta()) return false;
        return stack.getItemMeta().getPersistentDataContainer().has(keys.trial, PersistentDataType.BYTE);
    }

    public long getTrialExpireMs(ItemStack stack) {
        if (!isTrialItem(stack)) return 0L;
        return stack.getItemMeta().getPersistentDataContainer().getOrDefault(keys.trialExpire, PersistentDataType.LONG, 0L);
    }

    public boolean isPreviewLocked(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || !stack.hasItemMeta()) return false;
        return stack.getItemMeta().getPersistentDataContainer().has(keys.previewLocked, PersistentDataType.BYTE);
    }

    private Optional<EventItemDefinition> detectLegacyNoelDefinition(PersistentDataContainer pdc) {
        String direct = pdc.get(keys.legacyNoelItemId, PersistentDataType.STRING);
        if (direct == null) direct = pdc.get(keys.legacyNoelItemType, PersistentDataType.STRING);
        if (direct != null) {
            Optional<EventItemDefinition> exact = plugin.getSeasonManager().getByLegacyNoelId(direct);
            if (exact.isPresent()) return exact;
        }
        for (NamespacedKey k : pdc.getKeys()) {
            if (!"soranoelevent".equalsIgnoreCase(k.getNamespace())) continue;
            String kn = k.getKey().toLowerCase(Locale.ROOT);
            if (!kn.equals("item_id") && !kn.equals("item_type") && !kn.equals("id") && !kn.equals("type")) continue;
            String val = pdc.get(k, PersistentDataType.STRING);
            if (val == null) continue;
            String lower = val.toLowerCase(Locale.ROOT);
            Optional<EventItemDefinition> exact = plugin.getSeasonManager().getByLegacyNoelId(lower);
            if (exact.isPresent()) return exact;
            if (lower.contains("chuy") || lower.contains("mace") || lower.contains("bang")) {
                return plugin.getSeasonManager().getItemDefinition("noel_chuy_bang_gia");
            }
            if (lower.contains("kiem") || lower.contains("sword") || lower.contains("tuyet")) {
                return plugin.getSeasonManager().getItemDefinition("noel_kiem_tuyet");
            }
        }
        return Optional.empty();
    }

    private int detectLegacyNoelLevel(PersistentDataContainer pdc) {
        if (pdc.has(keys.legacyNoelLevel, PersistentDataType.INTEGER)) {
            return Math.max(1, pdc.getOrDefault(keys.legacyNoelLevel, PersistentDataType.INTEGER, 1));
        }
        for (NamespacedKey k : pdc.getKeys()) {
            if (!"soranoelevent".equalsIgnoreCase(k.getNamespace())) continue;
            String kn = k.getKey().toLowerCase(Locale.ROOT);
            if (!kn.equals("item_id") && !kn.equals("item_type") && !kn.equals("id") && !kn.equals("type")) continue;
            String keyLower = k.getKey().toLowerCase(Locale.ROOT);
            if ((keyLower.contains("level") || keyLower.contains("lvl")) && pdc.has(k, PersistentDataType.INTEGER)) {
                return Math.max(1, pdc.getOrDefault(k, PersistentDataType.INTEGER, 1));
            }
        }
        return 1;
    }
}
