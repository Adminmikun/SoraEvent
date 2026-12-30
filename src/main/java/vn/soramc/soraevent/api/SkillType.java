package vn.soramc.soraevent.api;

/**
 * Các loại kỹ năng dùng chung nằm ở tầng Core của SoraEvent.
 * Mọi vật phẩm từ plugin phụ (VD: SoraTet2027.jar), đồ Noel cũ hoặc đồ được capture từ plugin khác
 * sử dụng các kỹ năng này sẽ hoạt động VĨNH VIỄN kể cả khi đã xóa plugin gốc.
 */
public enum SkillType {
    /** Đóng băng + làm chậm mục tiêu khi đánh trúng (tương thích đồ Noel Lv.6-7) */
    FREEZE_SLOW,
    /** Kích hoạt hiệu ứng băng giá khi đập Mace chuẩn vanilla (fallDistance > 1.5f) */
    MACE_SMASH_FROST,
    /** Hút máu theo phần trăm sát thương gây ra */
    LIFESTEAL,
    /** Tăng phần trăm sát thương lên quái / Boss */
    BONUS_DAMAGE_PVE,
    /** Gây thiêu đốt / bùng nổ nhẹ diện rộng khi đánh trúng */
    FLAME_BURST,
    /** Tạo vòng hạt particle nhẹ quanh người chơi khi cầm hoặc mặc */
    PARTICLE_AURA,
    /** Tăng tốc độ di chuyển hoặc sức mạnh nhẹ khi mặc đủ bộ / cầm tay */
    PASSIVE_POTION,
    /** Phát sáng + hiện tên vật phẩm khi rơi xuống đất (tương thích đồ Noel Lv.2+) */
    DROP_GLOW_NAME,
    /** Đánh trúng gây Potion Effect tùy chỉnh (param: effect, particle, sound) */
    ON_HIT_POTION,
    /** Chuột phải lướt tới trước (power = tốc độ 0.5-2.5, param: particle, sound) */
    RIGHT_CLICK_DASH,
    /** Chuột phải tạo sóng nổ AoE quanh người chơi (power = sát thương, param: radius, pvp, effect, particle, sound) */
    RIGHT_CLICK_AOE,
    /** Chuột phải gọi sét tại mục tiêu/vị trí đang nhìn (power = sát thương cộng thêm, param: radius, particle, sound) */
    RIGHT_CLICK_LIGHTNING,
    /** Chuột phải tự buff Potion Effect cho bản thân (power = cấp 1+, param: effect, particle, sound) */
    RIGHT_CLICK_BUFF
}
