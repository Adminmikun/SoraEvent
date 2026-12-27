package vn.soramc.soraevent.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/**
 * Định danh các màn hình GUI của SoraEvent (54 ô không kính màu, 1 chạm Java & Bedrock).
 */
public final class EventGuiHolder implements InventoryHolder {

    public enum PageType {
        HUB,
        SHOP,
        LEGACY_VAULT,
        CODEX,
        TOP,
        TRIAL
    }

    private final PageType pageType;
    private final String seasonId;
    private Inventory inventory;

    public EventGuiHolder(PageType pageType, String seasonId) {
        this.pageType = pageType;
        this.seasonId = seasonId;
    }

    public PageType getPageType() {
        return pageType;
    }

    public String getSeasonId() {
        return seasonId;
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
