package vn.soramc.soraevent.api;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

/**
 * Giao diện lập trình (Public API) của SoraEvent Core.
 * Các plugin mùa phụ (VD: SoraTet2027.jar) chỉ cần khai báo depend: [SoraEvent]
 * và gọi SoraEventAPI.get() để đăng ký mùa, cộng điểm, hoặc cấp vật phẩm.
 */
public interface SoraEventAPI {

    /**
     * Đăng ký hoặc cập nhật một mùa sự kiện vào SoraEvent Core.
     * Core tự động lưu bản sao JSON (snapshot) định nghĩa vật phẩm, Shop và Sổ Sưu Tập vào SQLite
     * để khi plugin phụ bị xóa sau mùa, toàn bộ item và kỹ năng vẫn hoạt động bình thường.
     */
    void registerSeason(SeasonDefinition definition);

    /**
     * Lấy thông tin mùa theo seasonId (bao gồm cả mùa đã xóa plugin phụ nhờ snapshot).
     */
    Optional<SeasonDefinition> getSeason(String seasonId);

    /**
     * Lấy danh sách tất cả mùa đã từng đăng ký.
     */
    Collection<SeasonDefinition> getAllSeasons();

    /**
     * Tính trạng thái hiện tại của mùa theo đồng hồ UTC+7 (hoặc trạng thái admin ép thủ công).
     */
    SeasonState getSeasonState(String seasonId);

    /**
     * Kiểm tra người chơi có quyền trải nghiệm trước (PREVIEW) một mùa hay không.
     */
    boolean canAccessPreview(Player player, String seasonId);

    /**
     * Cộng điểm sự kiện cho người chơi.
     * Nếu mùa đang ở trạng thái PREVIEW, điểm sẽ lưu riêng vào preview_points (không tính Đua Top).
     */
    void addPoints(UUID playerUuid, String playerName, String seasonId, int amount);

    /**
     * Lấy điểm sự kiện chính thức (ACTIVE) của người chơi trong mùa.
     */
    int getPoints(UUID playerUuid, String seasonId);

    /**
     * Tạo vật phẩm sự kiện chuẩn PDC soraevent:* (có tự động gắn preview_locked nếu đang ở pha PREVIEW).
     */
    Optional<ItemStack> createEventItem(String itemId, int level, boolean previewLocked, boolean trial, long trialExpireEpochMs);

    /**
     * Trao vật phẩm sự kiện cho người chơi và tự động đóng dấu vào Sổ Sưu Tập nếu codexTrackable = true.
     */
    boolean giveEventItem(Player player, String itemId, int level, int amount);
}
