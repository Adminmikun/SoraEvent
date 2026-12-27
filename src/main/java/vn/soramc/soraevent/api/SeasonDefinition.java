package vn.soramc.soraevent.api;

import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Hồ sơ hoàn chỉnh của một mùa sự kiện (VD: noel_2026, tet_2027).
 * Các plugin phụ như SoraTet2027.jar tạo đối tượng này và truyền vào SoraEventAPI.registerSeason().
 */
public final class SeasonDefinition {
    private String seasonId;
    private String displayName;
    private String iconMaterial = "NETHER_STAR";
    private String subtitle = "";
    /** Định dạng ISO-8601 theo giờ Việt Nam UTC+7, VD: "2027-01-25T18:00:00+07:00" */
    private String previewStartIso;
    private String activeStartIso;
    private String endIso;
    private SeasonState manualStateOverride;
    private List<EventItemDefinition> items = new ArrayList<>();
    private List<ShopOffer> shopOffers = new ArrayList<>();
    private List<CodexMilestone> codexMilestones = new ArrayList<>();

    /** Callback không lưu JSON — chỉ chạy khi plugin phụ đang được cài trên server để test Boss pha PREVIEW */
    private transient Consumer<Player> previewBossTestHandler;

    public SeasonDefinition() {}

    public String getSeasonId() { return seasonId; }
    public SeasonDefinition setSeasonId(String seasonId) { this.seasonId = seasonId; return this; }

    public String getDisplayName() { return displayName; }
    public SeasonDefinition setDisplayName(String displayName) { this.displayName = displayName; return this; }

    public String getIconMaterial() { return iconMaterial; }
    public SeasonDefinition setIconMaterial(String iconMaterial) { this.iconMaterial = iconMaterial; return this; }

    public String getSubtitle() { return subtitle; }
    public SeasonDefinition setSubtitle(String subtitle) { this.subtitle = subtitle; return this; }

    public String getPreviewStartIso() { return previewStartIso; }
    public SeasonDefinition setPreviewStartIso(String previewStartIso) { this.previewStartIso = previewStartIso; return this; }

    public String getActiveStartIso() { return activeStartIso; }
    public SeasonDefinition setActiveStartIso(String activeStartIso) { this.activeStartIso = activeStartIso; return this; }

    public String getEndIso() { return endIso; }
    public SeasonDefinition setEndIso(String endIso) { this.endIso = endIso; return this; }

    public SeasonState getManualStateOverride() { return manualStateOverride; }
    public SeasonDefinition setManualStateOverride(SeasonState manualStateOverride) { this.manualStateOverride = manualStateOverride; return this; }

    public List<EventItemDefinition> getItems() { return items; }
    public SeasonDefinition setItems(List<EventItemDefinition> items) { this.items = items != null ? new ArrayList<>(items) : new ArrayList<>(); return this; }

    public List<ShopOffer> getShopOffers() { return shopOffers; }
    public SeasonDefinition setShopOffers(List<ShopOffer> shopOffers) { this.shopOffers = shopOffers != null ? new ArrayList<>(shopOffers) : new ArrayList<>(); return this; }

    public List<CodexMilestone> getCodexMilestones() { return codexMilestones; }
    public SeasonDefinition setCodexMilestones(List<CodexMilestone> codexMilestones) { this.codexMilestones = codexMilestones != null ? new ArrayList<>(codexMilestones) : new ArrayList<>(); return this; }

    public Consumer<Player> getPreviewBossTestHandler() { return previewBossTestHandler; }
    public SeasonDefinition setPreviewBossTestHandler(Consumer<Player> previewBossTestHandler) { this.previewBossTestHandler = previewBossTestHandler; return this; }
}
