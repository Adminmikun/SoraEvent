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
import vn.soramc.soraevent.legacy.NoelLegacyBridge;
import vn.soramc.soraevent.util.TextUtil;
import vn.soramc.soraevent.util.TimeUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tạo, đọc PDC và đồng bộ ItemMeta tại chỗ (in-place sync) cho vật phẩm sự kiện.
 * Hỗ trợ Universal Legacy Bridge: tự nhận diện đồ cũ từ bất kỳ plugin nào đã capture hoặc cả 14 món SoraNoelEvent.
 */
public final class ItemFactory {

    private static final Pattern LEVEL_TEXT_PATTERN = Pattern.compile("(?i)(?:lv\\.?|level|cấp)\\s*(\\d{1,3})");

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
                Enchantment ench = key != null ? enchantRegistry.get(key) : null;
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
     * 1. Nếu là đồ cũ từ plugin đã capture hoặc SoraNoelEvent -> tự gắn PDC soraevent:* (giữ nguyên toàn bộ enchant/tên/cấp).
     * 2. Nếu là đồ preview_locked nhưng mùa đã chuyển sang ACTIVE -> tự động gỡ khóa giao dịch!
     */
    public boolean syncItemInPlace(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || !stack.hasItemMeta()) return false;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return false;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        boolean changed = false;

        String itemId = pdc.get(keys.itemId, PersistentDataType.STRING);
        if (itemId == null) {
            Optional<EventItemDefinition> mapped = matchAnyLegacyDefinition(stack, meta, pdc);
            if (mapped.isPresent()) {
                int lvl = detectLegacyLevel(meta, pdc, mapped.get());
                pdc.set(keys.itemId, PersistentDataType.STRING, mapped.get().getItemId());
                pdc.set(keys.seasonId, PersistentDataType.STRING, mapped.get().getSeasonId());
                pdc.set(keys.level, PersistentDataType.INTEGER, Math.max(1, lvl));
                itemId = mapped.get().getItemId();
                changed = true;
            }
        }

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

        return matchAnyLegacyDefinition(stack, meta, pdc).map(EventItemDefinition::getItemId);
    }

    public int getItemLevel(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) return 1;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return 1;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        if (pdc.has(keys.level, PersistentDataType.INTEGER)) {
            return Math.max(1, pdc.getOrDefault(keys.level, PersistentDataType.INTEGER, 1));
        }
        Optional<EventItemDefinition> def = matchAnyLegacyDefinition(stack, meta, pdc);
        return detectLegacyLevel(meta, pdc, def.orElse(null));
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

    public String readPdcValueAsString(PersistentDataContainer pdc, NamespacedKey key) {
        if (pdc == null || key == null) return null;
        if (pdc.has(key, PersistentDataType.STRING)) {
            return pdc.get(key, PersistentDataType.STRING);
        }
        if (pdc.has(key, PersistentDataType.INTEGER)) {
            Integer v = pdc.get(key, PersistentDataType.INTEGER);
            return v != null ? String.valueOf(v) : null;
        }
        if (pdc.has(key, PersistentDataType.LONG)) {
            Long v = pdc.get(key, PersistentDataType.LONG);
            return v != null ? String.valueOf(v) : null;
        }
        if (pdc.has(key, PersistentDataType.BYTE)) {
            Byte v = pdc.get(key, PersistentDataType.BYTE);
            return v != null ? String.valueOf(v) : null;
        }
        if (pdc.has(key, PersistentDataType.DOUBLE)) {
            Double v = pdc.get(key, PersistentDataType.DOUBLE);
            return v != null ? String.valueOf(v) : null;
        }
        if (pdc.has(key, PersistentDataType.SHORT)) {
            Short v = pdc.get(key, PersistentDataType.SHORT);
            return v != null ? String.valueOf(v) : null;
        }
        if (pdc.getKeys().contains(key)) {
            return "*";
        }
        return null;
    }

    private Optional<EventItemDefinition> matchAnyLegacyDefinition(ItemStack stack, ItemMeta meta, PersistentDataContainer pdc) {
        Optional<EventItemDefinition> captured = plugin.getSeasonManager().matchLegacyItem(stack, meta, pdc, this);
        if (captured.isPresent()) {
            return captured;
        }
        return detectLegacyNoelDefinition(stack, pdc);
    }

    /**
     * Tự động nhận diện TOÀN BỘ 14 vật phẩm của SoraNoelEvent v2.4.x bất kể tên khóa PDC bên trong namespace soranoel/noel.
     */
    private Optional<EventItemDefinition> detectLegacyNoelDefinition(ItemStack stack, PersistentDataContainer pdc) {
        String direct = pdc.get(keys.legacyNoelItemId, PersistentDataType.STRING);
        if (direct == null) direct = pdc.get(keys.legacyNoelItemType, PersistentDataType.STRING);
        if (direct != null) {
            String mappedId = NoelLegacyBridge.mapNoelLegacyKeyToItemId(direct);
            if (mappedId != null) {
                Optional<EventItemDefinition> exact = plugin.getSeasonManager().getItemDefinition(mappedId);
                if (exact.isPresent()) return exact;
            }
            Optional<EventItemDefinition> byIdx = plugin.getSeasonManager().getByLegacyNoelId(direct);
            if (byIdx.isPresent()) return byIdx;
        }

        boolean hasNoelNamespace = false;
        for (NamespacedKey k : pdc.getKeys()) {
            String ns = k.getNamespace().toLowerCase(Locale.ROOT);
            if (!ns.contains("soranoel") && !ns.contains("noel")) continue;
            hasNoelNamespace = true;
            String val = readPdcValueAsString(pdc, k);
            if (val != null) {
                String mappedId = NoelLegacyBridge.mapNoelLegacyKeyToItemId(val);
                if (mappedId != null) {
                    Optional<EventItemDefinition> exact = plugin.getSeasonManager().getItemDefinition(mappedId);
                    if (exact.isPresent()) return exact;
                }
            }
        }

        // Nếu vật phẩm mang bất kỳ khóa PDC nào của SoraNoelEvent -> tự động khớp theo loại vật phẩm (Material)
        if (hasNoelNamespace) {
            String mat = stack.getType().name();
            String mappedByMat = mapNoelMaterialToItemId(mat);
            if (mappedByMat != null) {
                return plugin.getSeasonManager().getItemDefinition(mappedByMat);
            }
        }
        return Optional.empty();
    }

    private String mapNoelMaterialToItemId(String mat) {
        if (mat == null) return null;
        if (mat.equals("MACE")) return "noel_mace";
        if (mat.equals("TRIDENT")) return "noel_trident";
        if (mat.equals("BOW")) return "noel_bow";
        if (mat.equals("CROSSBOW")) return "noel_crossbow";
        if (mat.equals("BELL")) return "noel_bell";
        if (mat.equals("BREEZE_ROD") || mat.equals("BLAZE_ROD") || mat.equals("STICK")) return "noel_staff";
        if (mat.endsWith("_SWORD")) return "noel_sword";
        if (mat.endsWith("_PICKAXE")) return "noel_pickaxe";
        if (mat.endsWith("_AXE")) return "noel_axe";
        if (mat.endsWith("_HOE")) return "noel_hoe";
        if (mat.endsWith("_HELMET")) return "noel_helmet";
        if (mat.endsWith("_CHESTPLATE")) return "noel_chestplate";
        if (mat.endsWith("_LEGGINGS")) return "noel_leggings";
        if (mat.endsWith("_BOOTS")) return "noel_boots";
        return null;
    }

    private int detectLegacyLevel(ItemMeta meta, PersistentDataContainer pdc, EventItemDefinition def) {
        if (def != null && def.getLegacyLevelKey() != null && !def.getLegacyLevelKey().isBlank()) {
            NamespacedKey lk = NamespacedKey.fromString(def.getLegacyLevelKey().toLowerCase(Locale.ROOT));
            if (lk != null) {
                Integer parsed = readPdcInt(pdc, lk);
                if (parsed != null && parsed > 0) return parsed;
            }
        }
        if (pdc.has(keys.legacyNoelLevel, PersistentDataType.INTEGER)) {
            return Math.max(1, pdc.getOrDefault(keys.legacyNoelLevel, PersistentDataType.INTEGER, 1));
        }
        for (NamespacedKey k : pdc.getKeys()) {
            if ("soraevent".equalsIgnoreCase(k.getNamespace())) continue;
            String keyLower = k.getKey().toLowerCase(Locale.ROOT);
            if (keyLower.contains("level") || keyLower.contains("lvl") || keyLower.contains("tier")) {
                Integer parsed = readPdcInt(pdc, k);
                if (parsed != null && parsed > 0) return parsed;
            }
        }
        if (meta != null && meta.hasDisplayName()) {
            int fromName = extractLevelFromText(TextUtil.plain(meta.displayName()));
            if (fromName > 1) return fromName;
        }
        if (meta != null && meta.hasLore() && meta.lore() != null) {
            for (Component line : meta.lore()) {
                int fromLore = extractLevelFromText(TextUtil.plain(line));
                if (fromLore > 1) return fromLore;
            }
        }
        return 1;
    }

    private Integer readPdcInt(PersistentDataContainer pdc, NamespacedKey key) {
        if (pdc.has(key, PersistentDataType.INTEGER)) {
            return pdc.get(key, PersistentDataType.INTEGER);
        }
        if (pdc.has(key, PersistentDataType.BYTE)) {
            Byte b = pdc.get(key, PersistentDataType.BYTE);
            return b != null ? (int) b : null;
        }
        if (pdc.has(key, PersistentDataType.SHORT)) {
            Short s = pdc.get(key, PersistentDataType.SHORT);
            return s != null ? (int) s : null;
        }
        if (pdc.has(key, PersistentDataType.STRING)) {
            String raw = pdc.get(key, PersistentDataType.STRING);
            if (raw != null) {
                try {
                    return Integer.parseInt(raw.trim());
                } catch (NumberFormatException ignored) {}
            }
        }
        return null;
    }

    private int extractLevelFromText(String text) {
        if (text == null || text.isBlank()) return 1;
        Matcher m = LEVEL_TEXT_PATTERN.matcher(text);
        if (m.find()) {
            try {
                return Math.max(1, Math.min(100, Integer.parseInt(m.group(1))));
            } catch (NumberFormatException ignored) {}
        }
        return 1;
    }
}
