package vn.soramc.soraevent;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import vn.soramc.soraevent.api.SoraEventAPI;
import vn.soramc.soraevent.command.EventCommand;
import vn.soramc.soraevent.core.SeasonLifecycleTask;
import vn.soramc.soraevent.core.SeasonManager;
import vn.soramc.soraevent.gui.EventGuiManager;
import vn.soramc.soraevent.hook.HookManager;
import vn.soramc.soraevent.item.ItemFactory;
import vn.soramc.soraevent.item.PdcKeys;
import vn.soramc.soraevent.legacy.LegacyItemCaptureManager;
import vn.soramc.soraevent.legacy.NoelLegacyBridge;
import vn.soramc.soraevent.preview.PreviewGuardListener;
import vn.soramc.soraevent.skill.SkillEngine;
import vn.soramc.soraevent.storage.DatabaseManager;

import java.util.logging.Level;

/**
 * SoraEvent v1.1.2 — Trái tim vận hành hệ thống sự kiện theo mùa của SoraMC.
 */
public final class SoraEventPlugin extends JavaPlugin {

    private static SoraEventPlugin instance;

    private PdcKeys pdcKeys;
    private DatabaseManager databaseManager;
    private SeasonManager seasonManager;
    private ItemFactory itemFactory;
    private HookManager hookManager;
    private SkillEngine skillEngine;
    private PreviewGuardListener previewGuardListener;
    private EventGuiManager guiManager;
    private NoelLegacyBridge noelLegacyBridge;
    private LegacyItemCaptureManager legacyCaptureManager;
    private SeasonLifecycleTask lifecycleTask;

    public static SoraEventPlugin getInstance() {
        return instance;
    }

    public static SoraEventAPI getApi() {
        return instance != null ? instance.seasonManager : null;
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        this.pdcKeys = new PdcKeys(this);
        this.databaseManager = new DatabaseManager(this);
        try {
            this.databaseManager.init();
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Không thể khởi tạo SQLite cho SoraEvent! Tắt plugin.", e);
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        this.seasonManager = new SeasonManager(this, databaseManager);
        this.itemFactory = new ItemFactory(this, pdcKeys);
        this.hookManager = new HookManager(this);
        this.skillEngine = new SkillEngine(this);
        this.previewGuardListener = new PreviewGuardListener(this);
        this.guiManager = new EventGuiManager(this);
        this.noelLegacyBridge = new NoelLegacyBridge(this);
        this.legacyCaptureManager = new LegacyItemCaptureManager(this);
        this.lifecycleTask = new SeasonLifecycleTask(this);

        // Nạp lại toàn bộ snapshot mùa cũ từ SQLite (kể cả khi plugin phụ đã bị xóa)
        this.seasonManager.loadSnapshotsFromDb();
        // Đảm bảo mùa Noel 2026 (đủ 14 vật phẩm) luôn có mặt cho Legacy Bridge
        this.noelLegacyBridge.ensureNoelLegacySeasonRegistered();
        // Nạp các vật phẩm & skill đã capture từ plugins/SoraEvent/legacy-items.yml
        this.legacyCaptureManager.loadFromYaml();

        // Tự động nhập dữ liệu SoraNoelEvent/data.yml nếu tồn tại (idempotent, chạy async không lag main thread)
        this.databaseManager.runAsync(() -> {
            var res = this.noelLegacyBridge.importFromSoraNoelDataYml();
            if (res.fileFound() && (res.importedCount() > 0 || res.codexUnlocks() > 0)) {
                getLogger().info("[Auto-Import SoraNoelEvent] Đã tự động đồng bộ " + res.importedCount()
                        + " người chơi và " + res.codexUnlocks() + " lượt mở khóa Sổ Sưu Tập mới từ plugins/SoraNoelEvent/data.yml!");
            }
        });

        // Đăng ký dịch vụ API cho các plugin phụ (VD: SoraTet2027.jar)
        Bukkit.getServicesManager().register(SoraEventAPI.class, this.seasonManager, this, ServicePriority.Normal);

        // Kết nối Vault, PlaceholderAPI, DeluxeTags
        this.hookManager.initHooks();

        // Đăng ký Listeners & Tasks
        Bukkit.getPluginManager().registerEvents(this.skillEngine, this);
        Bukkit.getPluginManager().registerEvents(this.previewGuardListener, this);
        Bukkit.getPluginManager().registerEvents(this.guiManager, this);
        this.skillEngine.startTasks();
        this.previewGuardListener.startTasks();
        this.lifecycleTask.start();

        // Đăng ký lệnh /event (/sukien, /soraevent)
        PluginCommand cmd = getCommand("event");
        if (cmd != null) {
            EventCommand executor = new EventCommand(this);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }

        getLogger().info("SoraEvent v" + getPluginMeta().getVersion() + " đã khởi động thành công (UTC+7 / SQLite WAL / Auto-Import Noel / Legacy Capture)!");
    }

    @Override
    public void onDisable() {
        if (this.skillEngine != null) this.skillEngine.stopTasks();
        if (this.lifecycleTask != null) this.lifecycleTask.stop();
        if (this.previewGuardListener != null) this.previewGuardListener.stopTasks();
        Bukkit.getServicesManager().unregisterAll(this);
        if (this.databaseManager != null) this.databaseManager.close();
        instance = null;
    }

    public PdcKeys getPdcKeys() { return pdcKeys; }
    public DatabaseManager getDatabaseManager() { return databaseManager; }
    public SeasonManager getSeasonManager() { return seasonManager; }
    public ItemFactory getItemFactory() { return itemFactory; }
    public HookManager getHookManager() { return hookManager; }
    public EventGuiManager getGuiManager() { return guiManager; }
    public NoelLegacyBridge getNoelLegacyBridge() { return noelLegacyBridge; }
    public LegacyItemCaptureManager getLegacyCaptureManager() { return legacyCaptureManager; }
    public SeasonLifecycleTask getLifecycleTask() { return lifecycleTask; }
}
