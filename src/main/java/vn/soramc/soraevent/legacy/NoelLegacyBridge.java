package vn.soramc.soraevent.legacy;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import vn.soramc.soraevent.SoraEventPlugin;
import vn.soramc.soraevent.api.CodexMilestone;
import vn.soramc.soraevent.api.EventItemDefinition;
import vn.soramc.soraevent.api.SeasonDefinition;
import vn.soramc.soraevent.api.SeasonState;
import vn.soramc.soraevent.api.SkillSpec;
import vn.soramc.soraevent.api.SkillType;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Cầu nối tương thích ngược (Legacy Bridge) hoàn chỉnh cho SoraNoelEvent v2.4.x.
 * - Đăng ký sẵn đầy đủ 14 vật phẩm Noel 2026 (6 Vũ Khí Shop + 4 Công Cụ Huyền Băng + 4 Giáp Huyền Băng).
 * - Tự động nhập toàn bộ người chơi (online-minutes -> điểm mùa noel_2026) và mở khóa Sổ Sưu Tập
 *   (owned-shop-items, maxed-gears) từ plugins/SoraNoelEvent/data.yml khi bật server hoặc qua lệnh import.
 */
public final class NoelLegacyBridge {

    public static final String NOEL_SEASON_ID = "noel_2026";
    private static final List<String> POINT_KEYS = List.of(
            "online-minutes", "online_minutes", "points", "point", "score", "scores", "diem",
            "snowflakes", "snowflake", "candy", "candies", "keo", "gifts", "gift", "qua",
            "total", "total_points", "total-points", "boss-damage", "boss_damage", "damage",
            "kills", "boss_kills", "boss-kills", "collected", "exp", "tokens", "xu"
    );
    private static final Set<String> IGNORED_NUMERIC_KEYS = Set.of(
            "last_claim", "last-claim", "cooldown", "timestamp", "updated_at", "created_at", "last_login"
    );

    public record ImportResult(int importedCount, int codexUnlocks, boolean fileFound, List<String> detectedRootKeys) {}

    private final SoraEventPlugin plugin;

    public NoelLegacyBridge(SoraEventPlugin plugin) {
        this.plugin = plugin;
    }

    public void ensureNoelLegacySeasonRegistered() {
        Optional<SeasonDefinition> existing = plugin.getSeasonManager().getSeason(NOEL_SEASON_ID);
        // Nếu đã đăng ký đủ 14 vật phẩm Noel rồi thì giữ nguyên
        if (existing.isPresent() && existing.get().getItems().size() >= 14) {
            return;
        }

        List<EventItemDefinition> items = List.of(
                // === 6 VŨ KHÍ SKILL ĐỘC QUYỀN SHOP NOEL ===
                new EventItemDefinition()
                        .setItemId("noel_mace")
                        .setSeasonId(NOEL_SEASON_ID)
                        .setLegacyNoelId("mace")
                        .setMaterial("MACE")
                        .setDisplayName("&#80FFDB&lChùy Băng Giá Noel")
                        .setLore(List.of(
                                "&7Vũ khí độc quyền Shop Noel 2026",
                                "&bĐập từ trên cao: &fĐóng băng 5s & gây sát thương băng giá",
                                "&bChuột phải: &fTriệu hồi sóng băng AoE (hồi chiêu 6s)"
                        ))
                        .setGlowing(true).setLimited(true).setCodexTrackable(true)
                        .setSkills(List.of(
                                new SkillSpec(SkillType.MACE_SMASH_FROST, 1, 1.0, 6.0, 100, 3, Map.of("particle", "SNOWFLAKE", "sound", "block.glass.break")),
                                new SkillSpec(SkillType.RIGHT_CLICK_AOE, 1, 1.0, 8.0, 100, 6, Map.of("radius", "4.0", "effect", "slowness", "particle", "SNOWFLAKE", "sound", "block.glass.break")),
                                new SkillSpec(SkillType.FREEZE_SLOW, 1, 0.35, 2.0, 80, 4, Map.of("particle", "SNOWFLAKE")),
                                new SkillSpec(SkillType.DROP_GLOW_NAME, 1, 1.0, 1.0, 0, 0, Map.of()),
                                new SkillSpec(SkillType.PARTICLE_AURA, 1, 1.0, 1.0, 0, 0, Map.of("particle", "SNOWFLAKE", "count", "3"))
                        )),
                new EventItemDefinition()
                        .setItemId("noel_trident")
                        .setSeasonId(NOEL_SEASON_ID)
                        .setLegacyNoelId("trident")
                        .setMaterial("TRIDENT")
                        .setDisplayName("&#66D9FF&lĐinh Ba Huyền Băng")
                        .setLore(List.of(
                                "&7Vũ khí độc quyền Shop Noel 2026",
                                "&bChuột phải: &fLướt băng & bùng nổ băng giá 6s"
                        ))
                        .setGlowing(true).setLimited(true).setCodexTrackable(true)
                        .setSkills(List.of(
                                new SkillSpec(SkillType.RIGHT_CLICK_DASH, 1, 1.0, 1.35, 0, 5, Map.of("particle", "SNOWFLAKE", "sound", "entity.ender_dragon.flap")),
                                new SkillSpec(SkillType.RIGHT_CLICK_AOE, 1, 1.0, 7.0, 120, 6, Map.of("radius", "4.0", "effect", "slowness", "particle", "SNOWFLAKE", "sound", "block.glass.break")),
                                new SkillSpec(SkillType.FREEZE_SLOW, 1, 0.35, 2.0, 100, 4, Map.of("particle", "SNOWFLAKE")),
                                new SkillSpec(SkillType.DROP_GLOW_NAME, 1, 1.0, 1.0, 0, 0, Map.of()),
                                new SkillSpec(SkillType.PARTICLE_AURA, 1, 1.0, 1.0, 0, 0, Map.of("particle", "SNOWFLAKE", "count", "3"))
                        )),
                new EventItemDefinition()
                        .setItemId("noel_staff")
                        .setSeasonId(NOEL_SEASON_ID)
                        .setLegacyNoelId("staff")
                        .setMaterial("BREEZE_ROD")
                        .setDisplayName("&#80E5FF&lQuyền Trượng Băng Giá")
                        .setLore(List.of(
                                "&7Vũ khí độc quyền Shop Noel 2026",
                                "&bChuột phải: &fGọi sét băng & sóng làm chậm diện rộng"
                        ))
                        .setGlowing(true).setLimited(true).setCodexTrackable(true)
                        .setSkills(List.of(
                                new SkillSpec(SkillType.RIGHT_CLICK_LIGHTNING, 1, 1.0, 7.0, 80, 6, Map.of("radius", "14", "particle", "SNOWFLAKE", "sound", "entity.lightning_bolt.thunder")),
                                new SkillSpec(SkillType.FREEZE_SLOW, 1, 0.35, 2.0, 80, 4, Map.of("particle", "SNOWFLAKE")),
                                new SkillSpec(SkillType.DROP_GLOW_NAME, 1, 1.0, 1.0, 0, 0, Map.of()),
                                new SkillSpec(SkillType.PARTICLE_AURA, 1, 1.0, 1.0, 0, 0, Map.of("particle", "SNOWFLAKE", "count", "2"))
                        )),
                new EventItemDefinition()
                        .setItemId("noel_bow")
                        .setSeasonId(NOEL_SEASON_ID)
                        .setLegacyNoelId("bow")
                        .setMaterial("BOW")
                        .setDisplayName("&#80E5FF&lCung Băng Giá Noel")
                        .setLore(List.of("&7Vũ khí độc quyền Shop Noel 2026"))
                        .setGlowing(true).setLimited(true).setCodexTrackable(true)
                        .setSkills(List.of(
                                new SkillSpec(SkillType.FREEZE_SLOW, 1, 0.35, 2.0, 80, 4, Map.of("particle", "SNOWFLAKE")),
                                new SkillSpec(SkillType.BONUS_DAMAGE_PVE, 1, 1.0, 15.0, 0, 0, Map.of()),
                                new SkillSpec(SkillType.DROP_GLOW_NAME, 1, 1.0, 1.0, 0, 0, Map.of()),
                                new SkillSpec(SkillType.PARTICLE_AURA, 1, 1.0, 1.0, 0, 0, Map.of("particle", "SNOWFLAKE", "count", "2"))
                        )),
                new EventItemDefinition()
                        .setItemId("noel_crossbow")
                        .setSeasonId(NOEL_SEASON_ID)
                        .setLegacyNoelId("crossbow")
                        .setMaterial("CROSSBOW")
                        .setDisplayName("&#80E5FF&lNỏ Băng Giá Noel")
                        .setLore(List.of("&7Vũ khí độc quyền Shop Noel 2026"))
                        .setGlowing(true).setLimited(true).setCodexTrackable(true)
                        .setSkills(List.of(
                                new SkillSpec(SkillType.FREEZE_SLOW, 1, 0.40, 2.0, 80, 4, Map.of("particle", "SNOWFLAKE")),
                                new SkillSpec(SkillType.BONUS_DAMAGE_PVE, 1, 1.0, 20.0, 0, 0, Map.of()),
                                new SkillSpec(SkillType.DROP_GLOW_NAME, 1, 1.0, 1.0, 0, 0, Map.of()),
                                new SkillSpec(SkillType.PARTICLE_AURA, 1, 1.0, 1.0, 0, 0, Map.of("particle", "SNOWFLAKE", "count", "2"))
                        )),
                new EventItemDefinition()
                        .setItemId("noel_bell")
                        .setSeasonId(NOEL_SEASON_ID)
                        .setLegacyNoelId("bell")
                        .setMaterial("BELL")
                        .setDisplayName("&#FFD700&lChuông Giáng Sinh Huyền Băng")
                        .setLore(List.of(
                                "&7Vật phẩm độc quyền Shop Noel 2026",
                                "&bChuột phải: &fHồi phục & đẩy lùi băng giá quanh bản thân"
                        ))
                        .setGlowing(true).setLimited(true).setCodexTrackable(true)
                        .setSkills(List.of(
                                new SkillSpec(SkillType.RIGHT_CLICK_BUFF, 1, 1.0, 2.0, 140, 8, Map.of("effect", "regeneration", "particle", "HAPPY_VILLAGER", "sound", "block.bell.use")),
                                new SkillSpec(SkillType.RIGHT_CLICK_AOE, 1, 1.0, 6.0, 80, 8, Map.of("radius", "5.0", "effect", "slowness", "particle", "SNOWFLAKE")),
                                new SkillSpec(SkillType.DROP_GLOW_NAME, 1, 1.0, 1.0, 0, 0, Map.of()),
                                new SkillSpec(SkillType.PARTICLE_AURA, 1, 1.0, 1.0, 0, 0, Map.of("particle", "SNOWFLAKE", "count", "2"))
                        )),

                // === 4 CÔNG CỤ HUYỀN BĂNG LV.1 - LV.7 ===
                new EventItemDefinition()
                        .setItemId("noel_sword")
                        .setSeasonId(NOEL_SEASON_ID)
                        .setLegacyNoelId("sword")
                        .setMaterial("NETHERITE_SWORD")
                        .setDisplayName("&#64DFDF&lKiếm Huyền Băng")
                        .setLore(List.of("&7Công cụ Huyền Băng mùa Noel 2026", "&bLv.6+: &fĐóng băng & làm chậm kẻ địch"))
                        .setGlowing(true).setCodexTrackable(true)
                        .setSkills(List.of(
                                new SkillSpec(SkillType.FREEZE_SLOW, 6, 0.30, 2.0, 70, 4, Map.of("particle", "SNOWFLAKE")),
                                new SkillSpec(SkillType.DROP_GLOW_NAME, 2, 1.0, 1.0, 0, 0, Map.of()),
                                new SkillSpec(SkillType.PARTICLE_AURA, 4, 1.0, 1.0, 0, 0, Map.of("particle", "SNOWFLAKE", "count", "2"))
                        )),
                new EventItemDefinition()
                        .setItemId("noel_pickaxe")
                        .setSeasonId(NOEL_SEASON_ID)
                        .setLegacyNoelId("pickaxe")
                        .setMaterial("NETHERITE_PICKAXE")
                        .setDisplayName("&#64DFDF&lCúp Huyền Băng")
                        .setLore(List.of("&7Công cụ Huyền Băng mùa Noel 2026"))
                        .setGlowing(true).setCodexTrackable(true)
                        .setSkills(List.of(
                                new SkillSpec(SkillType.PASSIVE_POTION, 5, 1.0, 1.0, 60, 0, Map.of("effect", "haste")),
                                new SkillSpec(SkillType.DROP_GLOW_NAME, 2, 1.0, 1.0, 0, 0, Map.of()),
                                new SkillSpec(SkillType.PARTICLE_AURA, 4, 1.0, 1.0, 0, 0, Map.of("particle", "SNOWFLAKE", "count", "2"))
                        )),
                new EventItemDefinition()
                        .setItemId("noel_axe")
                        .setSeasonId(NOEL_SEASON_ID)
                        .setLegacyNoelId("axe")
                        .setMaterial("NETHERITE_AXE")
                        .setDisplayName("&#64DFDF&lRìu Huyền Băng")
                        .setLore(List.of("&7Công cụ Huyền Băng mùa Noel 2026"))
                        .setGlowing(true).setCodexTrackable(true)
                        .setSkills(List.of(
                                new SkillSpec(SkillType.FREEZE_SLOW, 6, 0.30, 2.0, 70, 4, Map.of("particle", "SNOWFLAKE")),
                                new SkillSpec(SkillType.BONUS_DAMAGE_PVE, 5, 1.0, 12.0, 0, 0, Map.of()),
                                new SkillSpec(SkillType.DROP_GLOW_NAME, 2, 1.0, 1.0, 0, 0, Map.of()),
                                new SkillSpec(SkillType.PARTICLE_AURA, 4, 1.0, 1.0, 0, 0, Map.of("particle", "SNOWFLAKE", "count", "2"))
                        )),
                new EventItemDefinition()
                        .setItemId("noel_hoe")
                        .setSeasonId(NOEL_SEASON_ID)
                        .setLegacyNoelId("hoe")
                        .setMaterial("NETHERITE_HOE")
                        .setDisplayName("&#64DFDF&lCuốc Huyền Băng")
                        .setLore(List.of("&7Công cụ Huyền Băng mùa Noel 2026"))
                        .setGlowing(true).setCodexTrackable(true)
                        .setSkills(List.of(
                                new SkillSpec(SkillType.PASSIVE_POTION, 5, 1.0, 1.0, 60, 0, Map.of("effect", "speed")),
                                new SkillSpec(SkillType.DROP_GLOW_NAME, 2, 1.0, 1.0, 0, 0, Map.of()),
                                new SkillSpec(SkillType.PARTICLE_AURA, 4, 1.0, 1.0, 0, 0, Map.of("particle", "SNOWFLAKE", "count", "2"))
                        )),

                // === 4 GIÁP HUYỀN BĂNG LV.1 - LV.7 ===
                new EventItemDefinition()
                        .setItemId("noel_helmet")
                        .setSeasonId(NOEL_SEASON_ID)
                        .setLegacyNoelId("helmet")
                        .setMaterial("NETHERITE_HELMET")
                        .setDisplayName("&#64DFDF&lMũ Huyền Băng")
                        .setLore(List.of("&7Giáp Huyền Băng mùa Noel 2026"))
                        .setGlowing(true).setCodexTrackable(true)
                        .setSkills(List.of(
                                new SkillSpec(SkillType.PASSIVE_POTION, 6, 1.0, 1.0, 260, 0, Map.of("effect", "night_vision")),
                                new SkillSpec(SkillType.DROP_GLOW_NAME, 2, 1.0, 1.0, 0, 0, Map.of()),
                                new SkillSpec(SkillType.PARTICLE_AURA, 5, 1.0, 1.0, 0, 0, Map.of("particle", "SNOWFLAKE", "count", "1"))
                        )),
                new EventItemDefinition()
                        .setItemId("noel_chestplate")
                        .setSeasonId(NOEL_SEASON_ID)
                        .setLegacyNoelId("chestplate")
                        .setMaterial("NETHERITE_CHESTPLATE")
                        .setDisplayName("&#64DFDF&lÁo Giáp Huyền Băng")
                        .setLore(List.of("&7Giáp Huyền Băng mùa Noel 2026"))
                        .setGlowing(true).setCodexTrackable(true)
                        .setSkills(List.of(
                                new SkillSpec(SkillType.PASSIVE_POTION, 6, 1.0, 1.0, 60, 0, Map.of("effect", "resistance")),
                                new SkillSpec(SkillType.DROP_GLOW_NAME, 2, 1.0, 1.0, 0, 0, Map.of()),
                                new SkillSpec(SkillType.PARTICLE_AURA, 5, 1.0, 1.0, 0, 0, Map.of("particle", "SNOWFLAKE", "count", "1"))
                        )),
                new EventItemDefinition()
                        .setItemId("noel_leggings")
                        .setSeasonId(NOEL_SEASON_ID)
                        .setLegacyNoelId("leggings")
                        .setMaterial("NETHERITE_LEGGINGS")
                        .setDisplayName("&#64DFDF&lQuần Huyền Băng")
                        .setLore(List.of("&7Giáp Huyền Băng mùa Noel 2026"))
                        .setGlowing(true).setCodexTrackable(true)
                        .setSkills(List.of(
                                new SkillSpec(SkillType.PASSIVE_POTION, 6, 1.0, 1.0, 60, 0, Map.of("effect", "speed")),
                                new SkillSpec(SkillType.DROP_GLOW_NAME, 2, 1.0, 1.0, 0, 0, Map.of()),
                                new SkillSpec(SkillType.PARTICLE_AURA, 5, 1.0, 1.0, 0, 0, Map.of("particle", "SNOWFLAKE", "count", "1"))
                        )),
                new EventItemDefinition()
                        .setItemId("noel_boots")
                        .setSeasonId(NOEL_SEASON_ID)
                        .setLegacyNoelId("boots")
                        .setMaterial("NETHERITE_BOOTS")
                        .setDisplayName("&#64DFDF&lGiày Huyền Băng")
                        .setLore(List.of("&7Giáp Huyền Băng mùa Noel 2026"))
                        .setGlowing(true).setCodexTrackable(true)
                        .setSkills(List.of(
                                new SkillSpec(SkillType.PASSIVE_POTION, 6, 1.0, 1.0, 60, 0, Map.of("effect", "speed")),
                                new SkillSpec(SkillType.DROP_GLOW_NAME, 2, 1.0, 1.0, 0, 0, Map.of()),
                                new SkillSpec(SkillType.PARTICLE_AURA, 5, 1.0, 1.0, 0, 0, Map.of("particle", "SNOWFLAKE", "count", "1"))
                        ))
        );

        SeasonDefinition noel = new SeasonDefinition()
                .setSeasonId(NOEL_SEASON_ID)
                .setDisplayName("&#72EFDD&lGIÁNG SINH BĂNG GIÁ 2026")
                .setSubtitle("&7Mùa kỷ niệm Noel 2026 (Legacy Bridge)")
                .setIconMaterial("SNOWBALL")
                .setManualStateOverride(SeasonState.ENDED)
                .setItems(items)
                .setCodexMilestones(List.of(
                        new CodexMilestone("noel_50", "Nhà Sưu Tầm Noel (50%)", 50, 250_000.0, null, List.of("soraevent admin token give %player% 5")),
                        new CodexMilestone("noel_100", "Huyền Thoại Băng Giá (100%)", 100, 500_000.0, null, List.of("soraevent admin token give %player% 15"))
                ));

        plugin.getSeasonManager().registerSeason(noel);
    }

    /**
     * Quét file plugins/SoraNoelEvent/data.yml:
     * - Nhập điểm từ online-minutes (hoặc khóa điểm tương đương) bằng setPointsAtLeast (idempotent).
     * - Tự động mở khóa Sổ Sưu Tập từ owned-shop-items và maxed-gears.
     */
    public ImportResult importFromSoraNoelDataYml() {
        File pluginsDir = plugin.getDataFolder().getParentFile();
        File dataFile = new File(new File(pluginsDir, "SoraNoelEvent"), "data.yml");
        if (!dataFile.exists()) {
            return new ImportResult(0, 0, false, List.of());
        }

        YamlConfiguration yml = YamlConfiguration.loadConfiguration(dataFile);
        List<String> rootKeys = new ArrayList<>(yml.getKeys(false));

        Map<UUID, Integer> collectedPoints = new HashMap<>();
        Map<UUID, String> collectedNames = new HashMap<>();
        Map<UUID, Set<String>> collectedCodex = new HashMap<>();
        scanSectionForPlayers(yml, collectedPoints, collectedNames, collectedCodex, 0);

        int imported = 0;
        int codexUnlocks = 0;
        for (Map.Entry<UUID, Integer> entry : collectedPoints.entrySet()) {
            UUID uuid = entry.getKey();
            int pts = entry.getValue();
            if (pts <= 0) continue;

            String name = collectedNames.get(uuid);
            if (name == null || name.isBlank()) {
                name = uuid.toString().substring(0, 8);
            }
            plugin.getDatabaseManager().setPointsAtLeast(uuid, name, NOEL_SEASON_ID, pts);
            imported++;
        }

        for (Map.Entry<UUID, Set<String>> entry : collectedCodex.entrySet()) {
            UUID uuid = entry.getKey();
            for (String itemId : entry.getValue()) {
                if (plugin.getDatabaseManager().unlockCodexItem(uuid, NOEL_SEASON_ID, itemId)) {
                    codexUnlocks++;
                }
            }
        }

        return new ImportResult(imported, codexUnlocks, true, rootKeys);
    }

    private void scanSectionForPlayers(
            ConfigurationSection section,
            Map<UUID, Integer> pointsMap,
            Map<UUID, String> namesMap,
            Map<UUID, Set<String>> codexMap,
            int depth) {
        if (section == null || depth > 4) return;

        for (String key : section.getKeys(false)) {
            UUID parsedUuid = tryParseUuid(key);
            if (parsedUuid != null) {
                int pts = extractPoints(section, key);
                if (pts > 0) {
                    pointsMap.merge(parsedUuid, pts, Integer::max);
                }
                ConfigurationSection sub = section.getConfigurationSection(key);
                if (sub != null) {
                    String n = sub.getString("name", sub.getString("player", sub.getString("username", null)));
                    if (n != null && !n.isBlank()) {
                        namesMap.put(parsedUuid, n);
                    }
                    Set<String> unlocked = codexMap.computeIfAbsent(parsedUuid, k -> new HashSet<>());
                    for (String shopKey : sub.getStringList("owned-shop-items")) {
                        String mapped = mapNoelLegacyKeyToItemId(shopKey);
                        if (mapped != null) unlocked.add(mapped);
                    }
                    for (String gearKey : sub.getStringList("maxed-gears")) {
                        String mapped = mapNoelLegacyKeyToItemId(gearKey);
                        if (mapped != null) unlocked.add(mapped);
                    }
                }
                continue;
            }

            ConfigurationSection child = section.getConfigurationSection(key);
            if (child != null) {
                scanSectionForPlayers(child, pointsMap, namesMap, codexMap, depth + 1);
            }
        }
    }

    public static String mapNoelLegacyKeyToItemId(String raw) {
        if (raw == null || raw.isBlank()) return null;
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "mace", "chuy_bang_gia", "noel_mace" -> "noel_mace";
            case "trident", "noel_trident" -> "noel_trident";
            case "staff", "noel_staff" -> "noel_staff";
            case "bow", "noel_bow" -> "noel_bow";
            case "crossbow", "noel_crossbow" -> "noel_crossbow";
            case "bell", "noel_bell" -> "noel_bell";
            case "sword", "kiem_tuyet", "noel_sword" -> "noel_sword";
            case "pickaxe", "noel_pickaxe" -> "noel_pickaxe";
            case "axe", "noel_axe" -> "noel_axe";
            case "hoe", "noel_hoe" -> "noel_hoe";
            case "helmet", "noel_helmet" -> "noel_helmet";
            case "chestplate", "noel_chestplate" -> "noel_chestplate";
            case "leggings", "noel_leggings" -> "noel_leggings";
            case "boots", "noel_boots" -> "noel_boots";
            default -> null;
        };
    }

    private int extractPoints(ConfigurationSection parent, String key) {
        if (parent.isInt(key)) return parent.getInt(key);
        if (parent.isLong(key)) return (int) Math.min(Integer.MAX_VALUE, parent.getLong(key));
        if (parent.isDouble(key)) return (int) Math.round(parent.getDouble(key));

        ConfigurationSection sec = parent.getConfigurationSection(key);
        if (sec == null) return 0;

        for (String pk : POINT_KEYS) {
            if (sec.contains(pk)) {
                if (sec.isInt(pk)) return Math.max(0, sec.getInt(pk));
                if (sec.isDouble(pk)) return Math.max(0, (int) Math.round(sec.getDouble(pk)));
                if (sec.isLong(pk)) return (int) Math.max(0, Math.min(Integer.MAX_VALUE, sec.getLong(pk)));
            }
        }

        int best = 0;
        for (String k : sec.getKeys(false)) {
            String lower = k.toLowerCase(Locale.ROOT);
            if (IGNORED_NUMERIC_KEYS.contains(lower) || lower.contains("time") || lower.contains("date")) continue;
            if (sec.isInt(k)) {
                int v = sec.getInt(k);
                if (v > best && v < 100_000_000) best = v;
            } else if (sec.isDouble(k)) {
                int v = (int) Math.round(sec.getDouble(k));
                if (v > best && v < 100_000_000) best = v;
            }
        }
        return best;
    }

    private UUID tryParseUuid(String raw) {
        if (raw == null || raw.length() != 36) return null;
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
