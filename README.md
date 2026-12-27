# SoraEvent v1.0.0

**SoraEvent** là plugin lõi (Core) vận hành toàn bộ hệ thống sự kiện theo mùa cho máy chủ **SoraMC** (Leaf/Paper `26.2`, Java `25`, Cross-Play Java & Bedrock/Geyser).

## Điểm nổi bật
- **Trái tim giữ đồ & kỹ năng vĩnh viễn:** Mỗi plugin mùa phụ (ví dụ `SoraTet2027.jar`) bỏ thẳng vào thư mục `plugins/` với `depend: [SoraEvent]`. Khi mùa kết thúc và bạn xóa plugin phụ đi, bản sao định nghĩa vật phẩm (SQLite snapshot) và bộ máy kỹ năng (`SkillEngine`) trong `SoraEvent` vẫn giữ nguyên 100% chỉ số, particle và kỹ năng chiến đấu.
- **Vòng đời 4 trạng thái chuẩn giờ Việt Nam (`UTC+7`):** `DISABLED` → `PREVIEW` → `ACTIVE` → `ENDED`. Tự động thông báo Chat + Âm thanh toàn server (không dùng Title che màn hình).
- **Trải Nghiệm Trước (`PREVIEW`) cho Rank Cao:** Cho phép mượn đồ dùng thử (`Trial Gear`, tự thu hồi khi hết giờ, khóa drop/rương/AH/trade), test Boss thử nghiệm, đóng băng Đua Top và tự động gửi **Quà Người Tiên Phong** khi sự kiện mở chính thức.
- **GUI 54 ô thân thiện Java & Bedrock:** Thiết kế 1 chạm, để trống các ô không dùng (không kính màu), tích hợp Shop Mùa, Kho Hồi Ức, Sổ Sưu Tập (đóng dấu tự động khi nhận mới + đóng dấu tay không mất đồ cũ) và Bảng Xếp Hạng.
- **Legacy Bridge cho `SoraNoelEvent`:** Tự nhận diện PDC đồ Noel cũ (như Chùy Băng Giá đập Mace, đóng băng Lv.6–7, phát sáng khi rơi Lv.2+) và lệnh `/event admin import soranoel` nhập toàn bộ `data.yml` vào SQLite trước khi xóa plugin cũ.

## Hướng dẫn Build trên Termux / Linux
Yêu cầu **JDK 25** và **Maven 3.9+**:

```bash
unzip SoraEvent-v1.0.0-src.zip
cd SoraEvent
mvn clean package
```

File thành phẩm sau khi build nằm tại:
`target/SoraEvent-1.0.0.jar`

## Cài đặt nhanh
1. Copy `target/SoraEvent-1.0.0.jar` vào thư mục `plugins/` của server backend `chill`.
2. Khởi động lại server.
3. Xem chi tiết lệnh, phân quyền LuckPerms, PlaceholderAPI và hướng dẫn viết plugin phụ trong file **[WIKI.md](WIKI.md)**.
