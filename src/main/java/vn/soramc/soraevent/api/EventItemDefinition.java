package vn.soramc.soraevent.api;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Định nghĩa chuẩn của một vật phẩm sự kiện.
 * Khi plugin phụ đăng ký mùa mới, SoraEvent Core tự động lưu snapshot lớp này vào SQLite.
 * Khi xóa plugin phụ, Core vẫn tạo, đồng bộ và chạy kỹ năng vật phẩm này bình thường.
 */
public final class EventItemDefinition {
    private String itemId;
    private String seasonId;
    private String material;
    private int customModelData;
    private String displayName;
    private List<String> lore = new ArrayList<>();
    private Map<String, Integer> enchants = new HashMap<>();
    private List<SkillSpec> skills = new ArrayList<>();
    private boolean unbreakable = true;
    private boolean glowing = false;
    private boolean limited = false;
    private boolean trialAllowed = false;
    private boolean codexTrackable = true;
    private String legacyNoelId;

    public EventItemDefinition() {}

    public String getItemId() { return itemId; }
    public EventItemDefinition setItemId(String itemId) { this.itemId = itemId; return this; }

    public String getSeasonId() { return seasonId; }
    public EventItemDefinition setSeasonId(String seasonId) { this.seasonId = seasonId; return this; }

    public String getMaterial() { return material; }
    public EventItemDefinition setMaterial(String material) { this.material = material; return this; }

    public int getCustomModelData() { return customModelData; }
    public EventItemDefinition setCustomModelData(int customModelData) { this.customModelData = customModelData; return this; }

    public String getDisplayName() { return displayName; }
    public EventItemDefinition setDisplayName(String displayName) { this.displayName = displayName; return this; }

    public List<String> getLore() { return lore; }
    public EventItemDefinition setLore(List<String> lore) { this.lore = lore != null ? new ArrayList<>(lore) : new ArrayList<>(); return this; }

    public Map<String, Integer> getEnchants() { return enchants; }
    public EventItemDefinition setEnchants(Map<String, Integer> enchants) { this.enchants = enchants != null ? new HashMap<>(enchants) : new HashMap<>(); return this; }

    public List<SkillSpec> getSkills() { return skills; }
    public EventItemDefinition setSkills(List<SkillSpec> skills) { this.skills = skills != null ? new ArrayList<>(skills) : new ArrayList<>(); return this; }

    public boolean isUnbreakable() { return unbreakable; }
    public EventItemDefinition setUnbreakable(boolean unbreakable) { this.unbreakable = unbreakable; return this; }

    public boolean isGlowing() { return glowing; }
    public EventItemDefinition setGlowing(boolean glowing) { this.glowing = glowing; return this; }

    public boolean isLimited() { return limited; }
    public EventItemDefinition setLimited(boolean limited) { this.limited = limited; return this; }

    public boolean isTrialAllowed() { return trialAllowed; }
    public EventItemDefinition setTrialAllowed(boolean trialAllowed) { this.trialAllowed = trialAllowed; return this; }

    public boolean isCodexTrackable() { return codexTrackable; }
    public EventItemDefinition setCodexTrackable(boolean codexTrackable) { this.codexTrackable = codexTrackable; return this; }

    public String getLegacyNoelId() { return legacyNoelId; }
    public EventItemDefinition setLegacyNoelId(String legacyNoelId) { this.legacyNoelId = legacyNoelId; return this; }
}
