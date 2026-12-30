package vn.soramc.soraevent.legacy;

import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import vn.soramc.soraevent.SoraEventPlugin;
import vn.soramc.soraevent.api.EventItemDefinition;
import vn.soramc.soraevent.api.SkillSpec;
import vn.soramc.soraevent.api.SkillType;
import vn.soramc.soraevent.util.TextUtil;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;

/**
 * Quản lý việc chụp (capture) vật phẩm, khóa PDC gốc và cấu hình skill/effect/particle/sound
 * của bất kỳ plugin cũ nào vào file plugins/SoraEvent/legacy-items.yml + SQLite snapshot.
 */
public final class LegacyItemCaptureManager {

    private final SoraEventPlugin plugin;
    private final File legacyFile;

    public LegacyItemCaptureManager(SoraEventPlugin plugin) {
        this.plugin = plugin;
        this.legacyFile = new File(plugin.getDataFolder(), "legacy-items.yml");
    }

    public record CaptureResult(boolean success, String message, int pdcCount, String detectedLevelKey) {}

    /**
     * Nạp toàn bộ vật phẩm và kỹ năng từ plugins/SoraEvent/legacy-items.yml vào SeasonManager & SQLite.
     */
    public int loadFromYaml() {
        if (!legacyFile.exists()) {
            return 0;
        }
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(legacyFile);
        ConfigurationSection itemsSec = yml.getConfigurationSection("items");
        if (itemsSec == null) {
            return 0;
        }
        int loaded = 0;
        for (String itemId : itemsSec.getKeys(false)) {
            ConfigurationSection sec = itemsSec.getConfigurationSection(itemId);
            if (sec == null) continue;
            String seasonId = sec.getString("season-id", "legacy_vault");
            String seasonName = sec.getString("season-display-name", "&b&l" + seasonId.toUpperCase(Locale.ROOT));

            EventItemDefinition def = new EventItemDefinition()
                    .setItemId(itemId)
                    .setSeasonId(seasonId)
                    .setMaterial(sec.getString("material", "PAPER"))
                    .setDisplayName(sec.getString("display-name", itemId))
                    .setLore(sec.getStringList("lore"))
                    .setCustomModelData(sec.getInt("custom-model-data", 0))
                    .setUnbreakable(sec.getBoolean("unbreakable", true))
                    .setGlowing(sec.getBoolean("glowing", false))
                    .setLimited(sec.getBoolean("limited", false))
                    .setCodexTrackable(sec.getBoolean("codex-trackable", true))
                    .setLegacyLevelKey(sec.getString("legacy-level-key", null))
                    .setLegacyNameContains(sec.getString("legacy-name-contains", null));

            Map<String, Integer> enchants = new LinkedHashMap<>();
            ConfigurationSection enchSec = sec.getConfigurationSection("enchants");
            if (enchSec != null) {
                for (String ek : enchSec.getKeys(false)) {
                    enchants.put(ek, enchSec.getInt(ek, 1));
                }
            }
            def.setEnchants(enchants);

            Map<String, String> matchers = new LinkedHashMap<>();
            ConfigurationSection pdcSec = sec.getConfigurationSection("legacy-pdc-matchers");
            if (pdcSec != null) {
                for (String rawKey : pdcSec.getKeys(false)) {
                    String restoredKey = rawKey.replace("__", ":");
                    matchers.put(restoredKey, pdcSec.getString(rawKey, "*"));
                }
            }
            def.setLegacyPdcMatchers(matchers);

            List<SkillSpec> skills = new ArrayList<>();
            List<Map<?, ?>> rawSkills = sec.getMapList("skills");
            for (Map<?, ?> map : rawSkills) {
                Object typeObj = map.get("type");
                if (typeObj == null) continue;
                try {
                    SkillType type = SkillType.valueOf(String.valueOf(typeObj).trim().toUpperCase(Locale.ROOT));
                    int minLevel = toInt(map.get("min-level"), 1);
                    double chance = toDouble(map.get("chance"), 1.0);
                    double power = toDouble(map.get("power"), 1.0);
                    int durationTicks = toInt(map.get("duration-ticks"), 80);
                    int cooldownSec = toInt(map.get("cooldown-seconds"), 0);
                    Map<String, String> params = new LinkedHashMap<>();
                    Object paramsObj = map.get("params");
                    if (paramsObj instanceof Map<?, ?> pm) {
                        for (Map.Entry<?, ?> pe : pm.entrySet()) {
                            params.put(String.valueOf(pe.getKey()), String.valueOf(pe.getValue()));
                        }
                    }
                    skills.add(new SkillSpec(type, minLevel, chance, power, durationTicks, cooldownSec, params));
                } catch (IllegalArgumentException ex) {
                    plugin.getLogger().warning("Bỏ qua skill không hợp lệ '" + typeObj + "' trong legacy-items.yml (" + itemId + ")");
                }
            }
            def.setSkills(skills);

            plugin.getSeasonManager().upsertSeasonItem(seasonId, seasonName, def);
            loaded++;
        }
        if (loaded > 0) {
            plugin.getLogger().info("Đã nạp " + loaded + " vật phẩm legacy từ legacy-items.yml.");
        }
        return loaded;
    }

    /**
     * Chụp toàn bộ thông số + khóa PDC gốc của vật phẩm trên tay người chơi và lưu vĩnh viễn.
     */
    public CaptureResult captureHeldItem(Player player, String seasonId, String itemId) {
        ItemStack held = player.getInventory().getItemInMainHand();
        if (held.getType().isAir()) {
            return new CaptureResult(false, "&cBạn cần cầm vật phẩm muốn lưu trên tay chính!", 0, null);
        }
        ItemMeta meta = held.getItemMeta();
        if (meta == null) {
            return new CaptureResult(false, "&cVật phẩm này không có ItemMeta hợp lệ.", 0, null);
        }

        String safeSeason = seasonId.trim().toLowerCase(Locale.ROOT);
        String safeItem = itemId.trim().toLowerCase(Locale.ROOT);
        if (!safeSeason.matches("^[a-z0-9_-]{1,48}$") || !safeItem.matches("^[a-z0-9_-]{1,48}$")) {
            return new CaptureResult(false, "&cseason_id và item_id chỉ được chứa chữ thường, số, gạch dưới (_) hoặc gạch ngang (-)!", 0, null);
        }

        Map<String, String> pdcMatchers = new LinkedHashMap<>();
        String detectedLevelKey = null;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        for (NamespacedKey key : pdc.getKeys()) {
            if ("soraevent".equalsIgnoreCase(key.getNamespace())) continue;
            String fullKey = key.getNamespace() + ":" + key.getKey();
            String keyLower = key.getKey().toLowerCase(Locale.ROOT);
            if (keyLower.contains("level") || keyLower.contains("lvl") || keyLower.contains("tier")) {
                detectedLevelKey = fullKey;
                // Không đưa khóa level vào matcher để 1 định nghĩa khớp được mọi cấp độ (Lv.1 -> Lv.10)
                continue;
            }
            String val = plugin.getItemFactory().readPdcValueAsString(pdc, key);
            if (val != null) {
                pdcMatchers.put(fullKey, val);
            }
        }

        String plainDisplay = meta.hasDisplayName() ? TextUtil.plain(meta.displayName()) : held.getType().name();
        List<String> loreLines = new ArrayList<>();
        if (meta.hasLore() && meta.lore() != null) {
            for (Component c : meta.lore()) {
                loreLines.add(TextUtil.plain(c));
            }
        }

        Map<String, Integer> enchants = new LinkedHashMap<>();
        for (Map.Entry<Enchantment, Integer> e : meta.getEnchants().entrySet()) {
            enchants.put(e.getKey().getKey().getKey(), e.getValue());
        }

        // Giữ lại danh sách skill cũ nếu admin capture đè lên itemId đã có sẵn
        List<SkillSpec> existingSkills = plugin.getSeasonManager().getItemDefinition(safeItem)
                .map(EventItemDefinition::getSkills)
                .map(ArrayList::new)
                .orElseGet(ArrayList::new);

        EventItemDefinition def = new EventItemDefinition()
                .setItemId(safeItem)
                .setSeasonId(safeSeason)
                .setMaterial(held.getType().name())
                .setDisplayName(plainDisplay)
                .setLore(loreLines)
                .setCustomModelData(meta.hasCustomModelData() ? meta.getCustomModelData() : 0)
                .setUnbreakable(meta.isUnbreakable())
                .setGlowing(!enchants.isEmpty() || (meta.hasEnchantmentGlintOverride() && meta.getEnchantmentGlintOverride()))
                .setEnchants(enchants)
                .setSkills(existingSkills)
                .setLegacyPdcMatchers(pdcMatchers)
                .setLegacyLevelKey(detectedLevelKey)
                .setLegacyNameContains(pdcMatchers.isEmpty() ? plainDisplay : null);

        plugin.getSeasonManager().upsertSeasonItem(safeSeason, null, def);
        saveItemToYaml(def);
        plugin.getItemFactory().syncItemInPlace(held);

        String msg = "&aĐã lưu vật phẩm &e" + safeItem + " &avào mùa &b" + safeSeason
                + " &a(&f" + pdcMatchers.size() + " khóa PDC"
                + (detectedLevelKey != null ? "&a, khóa cấp: &e" + detectedLevelKey : "")
                + (pdcMatchers.isEmpty() ? "&a, khớp theo tên: &f" + plainDisplay : "")
                + "&a)!";
        return new CaptureResult(true, msg, pdcMatchers.size(), detectedLevelKey);
    }

    /**
     * Gắn thêm một SkillSpec (hiệu ứng, particle, sound, cooldown) vào vật phẩm và lưu ngay vào legacy-items.yml + SQLite.
     */
    public boolean addSkillToItem(String itemId, SkillSpec spec) {
        Optional<EventItemDefinition> opt = plugin.getSeasonManager().getItemDefinition(itemId);
        if (opt.isEmpty()) return false;
        EventItemDefinition def = opt.get();
        List<SkillSpec> skills = new ArrayList<>(def.getSkills());
        skills.add(spec);
        def.setSkills(skills);
        plugin.getSeasonManager().upsertSeasonItem(def.getSeasonId(), null, def);
        saveItemToYaml(def);
        return true;
    }

    public boolean clearSkillsFromItem(String itemId) {
        Optional<EventItemDefinition> opt = plugin.getSeasonManager().getItemDefinition(itemId);
        if (opt.isEmpty()) return false;
        EventItemDefinition def = opt.get();
        def.setSkills(new ArrayList<>());
        plugin.getSeasonManager().upsertSeasonItem(def.getSeasonId(), null, def);
        saveItemToYaml(def);
        return true;
    }

    /**
     * Trả về báo cáo chi tiết PDC, cấp độ và danh sách skill đang nhận diện của vật phẩm trên tay.
     */
    public List<String> inspectHeldItem(Player player) {
        List<String> lines = new ArrayList<>();
        ItemStack held = player.getInventory().getItemInMainHand();
        if (held.getType().isAir() || !held.hasItemMeta()) {
            lines.add("&cBạn cần cầm một vật phẩm có dữ liệu trên tay chính.");
            return lines;
        }
        ItemMeta meta = held.getItemMeta();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        Optional<String> matchedId = plugin.getItemFactory().getEventItemId(held);
        int level = plugin.getItemFactory().getItemLevel(held);

        lines.add("&e=== Soi Vật Phẩm (SoraEvent Inspector) ===");
        lines.add("&7Loại: &f" + held.getType().name()
                + " &7| Tên: &f" + (meta.hasDisplayName() ? TextUtil.plain(meta.displayName()) : "(không có)"));
        lines.add("&7Nhận diện SoraEvent: " + (matchedId.isPresent() ? "&a" + matchedId.get() + " &e(Lv." + level + ")" : "&cChưa khớp (dùng /event admin capture để lưu!)"));

        if (pdc.getKeys().isEmpty()) {
            lines.add("&7Khóa PDC: &8(Trống — sẽ khớp bằng tên hiển thị khi capture)");
        } else {
            lines.add("&7Các khóa PDC tìm thấy (&f" + pdc.getKeys().size() + "&7):");
            for (NamespacedKey k : pdc.getKeys()) {
                String val = plugin.getItemFactory().readPdcValueAsString(pdc, k);
                lines.add(" &8- &b" + k.getNamespace() + ":" + k.getKey() + " &7= &f" + (val != null ? val : "?"));
            }
        }

        if (matchedId.isPresent()) {
            plugin.getSeasonManager().getItemDefinition(matchedId.get()).ifPresent(def -> {
                lines.add("&7Kỹ năng đang gắn (&f" + def.getSkills().size() + "&7):");
                for (SkillSpec s : def.getSkills()) {
                    String activeTag = level >= s.getMinLevel() ? "&a[ĐANG CHẠY]" : "&c[Cần Lv." + s.getMinLevel() + "]";
                    lines.add(" &8- " + activeTag + " &e" + s.getType().name()
                            + " &7(power=" + s.getPower() + ", dur=" + s.getDurationTicks() + "t, cd=" + s.getCooldownSeconds() + "s, params=" + s.getParams() + ")");
                }
            });
        }
        return lines;
    }

    private void saveItemToYaml(EventItemDefinition def) {
        YamlConfiguration yml = legacyFile.exists()
                ? YamlConfiguration.loadConfiguration(legacyFile)
                : new YamlConfiguration();
        String base = "items." + def.getItemId();
        yml.set(base + ".season-id", def.getSeasonId());
        yml.set(base + ".material", def.getMaterial());
        yml.set(base + ".display-name", def.getDisplayName());
        yml.set(base + ".lore", def.getLore());
        yml.set(base + ".custom-model-data", def.getCustomModelData());
        yml.set(base + ".unbreakable", def.isUnbreakable());
        yml.set(base + ".glowing", def.isGlowing());
        yml.set(base + ".limited", def.isLimited());
        yml.set(base + ".codex-trackable", def.isCodexTrackable());
        yml.set(base + ".legacy-level-key", def.getLegacyLevelKey());
        yml.set(base + ".legacy-name-contains", def.getLegacyNameContains());

        yml.set(base + ".enchants", null);
        for (Map.Entry<String, Integer> e : def.getEnchants().entrySet()) {
            yml.set(base + ".enchants." + e.getKey(), e.getValue());
        }

        yml.set(base + ".legacy-pdc-matchers", null);
        for (Map.Entry<String, String> e : def.getLegacyPdcMatchers().entrySet()) {
            String safeKey = e.getKey().replace(":", "__");
            yml.set(base + ".legacy-pdc-matchers." + safeKey, e.getValue());
        }

        List<Map<String, Object>> skillMaps = new ArrayList<>();
        for (SkillSpec s : def.getSkills()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("type", s.getType().name());
            m.put("min-level", s.getMinLevel());
            m.put("chance", s.getChance());
            m.put("power", s.getPower());
            m.put("duration-ticks", s.getDurationTicks());
            m.put("cooldown-seconds", s.getCooldownSeconds());
            if (!s.getParams().isEmpty()) {
                m.put("params", new LinkedHashMap<>(s.getParams()));
            }
            skillMaps.add(m);
        }
        yml.set(base + ".skills", skillMaps);

        try {
            if (!plugin.getDataFolder().exists()) {
                plugin.getDataFolder().mkdirs();
            }
            yml.save(legacyFile);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Không thể lưu legacy-items.yml!", e);
        }
    }

    private int toInt(Object o, int def) {
        if (o instanceof Number n) return n.intValue();
        if (o == null) return def;
        try { return Integer.parseInt(String.valueOf(o).trim()); } catch (NumberFormatException e) { return def; }
    }

    private double toDouble(Object o, double def) {
        if (o instanceof Number n) return n.doubleValue();
        if (o == null) return def;
        try { return Double.parseDouble(String.valueOf(o).trim()); } catch (NumberFormatException e) { return def; }
    }
}
