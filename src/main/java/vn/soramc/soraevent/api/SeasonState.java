package vn.soramc.soraevent.api;

/**
 * Trạng thái vòng đời của một mùa sự kiện trong SoraEvent.
 * Tự động chuyển theo lịch UTC+7 hoặc qua lệnh /event admin state.
 */
public enum SeasonState {
    /** Tắt hoàn toàn, ẩn khỏi menu /event */
    DISABLED,
    /** Trải nghiệm trước cho rank cao (mượn đồ dùng thử, test Boss, khóa giao dịch & đóng băng Top) */
    PREVIEW,
    /** Đang diễn ra chính thức toàn server */
    ACTIVE,
    /** Đã kết thúc: tắt Boss/drop để nhẹ TPS, giữ nguyên skill item, Sổ Sưu Tập và Top cũ */
    ENDED
}
