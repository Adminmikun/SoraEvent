package vn.soramc.soraevent.legacy;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Cầu nối tương thích ngược (Legacy Bridge) cho plugin SoraNoelEvent cũ.
 * - Đăng ký sẵn định nghĩa mùa noel_2026 (Chùy Băng Giá, vũ khí/giáp Noel) để xóa SoraNoelEvent.jar đồ vẫn sống 100%.
 * - Hỗ trợ lệnh /event admin import soranoel để nhập điểm & lịch sử từ plugins/SoraNoelEvent/data.yml vào SQLite.
 */
public final class NoelLegacyBridge {

    public static final String NOEL_SEASON_ID = "noel_2026";
    private final SoraEventPlugin plugin;

    public NoelLegacyBridge(SoraEventPlugin plugin) {
        this.plugin = plugin;
    }

    public void ensureNoelLegacySeasonRegistered() {
        if (plugin.getSeasonManager().getSeason(NOEL_SEASON_ID).isPresent()) {
            return;
        }
        SeasonDefinition noel = new SeasonDefinition()
                .setSeasonId(NOEL_SEASON_ID)
                .setDisplayName("&#72EFDD&lGIÁNG SINH BĂNG GIÁ 2026")
                .setSubtitle("&7Mùa kỷ niệm Noel 2026 (Legacy Bridge)")
                .setIconMaterial("SNOWBALL")
                .setManualStateOverride(SeasonState.ENDED)
                .setItems(List.of(
                        new EventItemDefinition()
                                .setItemId("noel_chuy_bang_gia")
                                .setSeasonId(NOEL_SEASON_ID)
                                .setLegacyNoelId("chuy_bang_gia")
                                .setMaterial("MACE")
                                .setDisplayName("&#80FFDB&lChùy Băng Giá Noel")
                                .setLore(List.of(
                                        "&7Vũ khí huyền thoại mùa Noel 2026",
                                        "&bKỹ năng: &fĐập Mace từ trên cao đóng băng & gây thêm sát thương",
                                        "&bLv.6+: &fĐánh thường có tỉ lệ đóng băng & làm chậm mục tiêu"
                                ))
                                .setGlowing(true)
                                .setLimited(true)
                                .setCodexTrackable(true)
                                .setSkills(List.of(
                                        new SkillSpec(SkillType.MACE_SMASH_FROST, 1, 1.0, 6.0, 100, 3, Map.of()),
                                        new SkillSpec(SkillType.FREEZE_SLOW, 6, 0.35, 2.0, 80, 4, Map.of()),
                                        new SkillSpec(SkillType.DROP_GLOW_NAME, 2, 1.0, 1.0, 0, 0, Map.of()),
                                        new SkillSpec(SkillType.PARTICLE_AURA, 4, 1.0, 1.0, 0, 0, Map.of("particle", "SNOWFLAKE", "count", "2"))
                                )),
                        new EventItemDefinition()
                                .setItemId("noel_kiem_tuyet")
                                .setSeasonId(NOEL_SEASON_ID)
                                .setLegacyNoelId("kiem_tuyet")
                                .setMaterial("NETHERITE_SWORD")
                                .setDisplayName("&#64DFDF&lKiếm Tuyết Mùa Đông")
                                .setLore(List.of(
                                        "&7Vũ khí mùa Noel 2026",
                                        "&bLv.6+: &fĐóng băng & làm chậm kẻ địch khi giao chiến"
                                ))
                                .setGlowing(true)
                                .setCodexTrackable(true)
                                .setSkills(List.of(
                                        new SkillSpec(SkillType.FREEZE_SLOW, 6, 0.30, 2.0, 70, 4, Map.of()),
                                        new SkillSpec(SkillType.DROP_GLOW_NAME, 2, 1.0, 1.0, 0, 0, Map.of()),
                                        new SkillSpec(SkillType.PARTICLE_AURA, 5, 1.0, 1.0, 0, 0, Map.of("particle", "SNOWFLAKE", "count", "2"))
                                ))
                ))
                .setCodexMilestones(List.of(
                        new CodexMilestone("noel_50", "Nhà Sưu Tầm Noel (50%)", 50, 250_000.0, null, List.of("soraevent admin token give %player% 5")),
                        new CodexMilestone("noel_100", "Huyền Thoại Băng Giá (100%)", 100, 500_000.0, null, List.of("soraevent admin token give %player% 15"))
                ));

        plugin.getSeasonManager().registerSeason(noel);
    }

    /**
     * Đọc file plugins/SoraNoelEvent/data.yml và nhập điểm vào bảng noel_2026 trong SQLite.
     * @return số lượng người chơi đã nhập thành công, hoặc -1 nếu không tìm thấy file.
     */
    public int importFromSoraNoelDataYml() {
        File pluginsDir = plugin.getDataFolder().getParentFile();
        File dataFile = new File(new File(pluginsDir, "SoraNoelEvent"), "data.yml");
        if (!dataFile.exists()) {
            return -1;
        }
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(dataFile);
        ConfigurationSection playersSec = yml.getConfigurationSection("players");
        if (playersSec == null) {
            playersSec = yml;
        }

        int imported = 0;
        for (String key : playersSec.getKeys(false)) {
            UUID uuid;
            try {
                uuid = UUID.fromString(key);
            } catch (IllegalArgumentException ignored) {
                continue;
            }
            ConfigurationSection pSec = playersSec.getConfigurationSection(key);
            int points = 0;
            String name = null;
            if (pSec != null) {
                points = pSec.getInt("points", pSec.getInt("score", pSec.getInt("snowflakes", 0)));
                name = pSec.getString("name", null);
            } else if (playersSec.isInt(key)) {
                points = playersSec.getInt(key);
            }
            if (name == null || name.isBlank()) {
                OfflinePlayer op = Bukkit.getOfflinePlayer(uuid);
                name = op.getName() != null ? op.getName() : uuid.toString().substring(0, 8);
            }
            if (points > 0) {
                plugin.getDatabaseManager().addPoints(uuid, name, NOEL_SEASON_ID, points, false);
                imported++;
            }
        }
        return imported;
    }
}
