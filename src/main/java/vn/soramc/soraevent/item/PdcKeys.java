package vn.soramc.soraevent.item;

import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;

/**
 * Toàn bộ khóa PersistentDataContainer (PDC) chuẩn của SoraEvent
 * cùng khóa đọc tương thích ngược (Legacy Bridge) cho SoraNoelEvent cũ.
 */
public final class PdcKeys {

    public final NamespacedKey itemId;
    public final NamespacedKey seasonId;
    public final NamespacedKey level;
    public final NamespacedKey trial;
    public final NamespacedKey trialExpire;
    public final NamespacedKey previewLocked;
    public final NamespacedKey limitedSerial;
    public final NamespacedKey guiAction;
    public final NamespacedKey guiPayload;

    // Legacy Bridge keys cho SoraNoelEvent (hỗ trợ nhiều dạng tên khóa có thể đã dùng ở v2.3-v2.4)
    public final NamespacedKey legacyNoelItemId;
    public final NamespacedKey legacyNoelItemType;
    public final NamespacedKey legacyNoelLevel;

    public PdcKeys(Plugin plugin) {
        this.itemId = new NamespacedKey(plugin, "item_id");
        this.seasonId = new NamespacedKey(plugin, "season_id");
        this.level = new NamespacedKey(plugin, "level");
        this.trial = new NamespacedKey(plugin, "trial");
        this.trialExpire = new NamespacedKey(plugin, "trial_expire");
        this.previewLocked = new NamespacedKey(plugin, "preview_locked");
        this.limitedSerial = new NamespacedKey(plugin, "limited_serial");
        this.guiAction = new NamespacedKey(plugin, "gui_action");
        this.guiPayload = new NamespacedKey(plugin, "gui_payload");

        this.legacyNoelItemId = new NamespacedKey("soranoelevent", "item_id");
        this.legacyNoelItemType = new NamespacedKey("soranoelevent", "item_type");
        this.legacyNoelLevel = new NamespacedKey("soranoelevent", "level");
    }
}
