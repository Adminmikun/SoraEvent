package vn.soramc.soraevent.api;

/**
 * Các loại kỹ năng dùng chung nằm ở tầng Core của SoraEvent.
 * Mọi vật phẩm từ plugin phụ (VD: SoraTet2027.jar) hoặc đồ Noel cũ sử dụng các kỹ năng này
 * sẽ hoạt động VĨNH VIỄN kể cả khi đã xóa plugin phụ.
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
    DROP_GLOW_NAME
}
