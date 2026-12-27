# WIKI — SoraEvent v1.0.0 (SoraMC)

## 1. Lệnh người chơi
Người chơi có thể dùng **`/event`**, **`/sukien`** hoặc **`/soraevent`** (đều giống nhau):
- `/event` (`/sukien`): Mở GUI 54 ô chính (Banner mùa đang chạy, Shop, Sổ Sưu Tập, Đua Top, Kho Hồi Ức, Mượn Đồ Dùng Thử & danh sách các mùa cũ bên dưới).
- `/event top`: Mở nhanh Bảng Xếp Hạng mùa hiện tại.
- `/event codex` (hoặc `/sukien bosuutap`): Mở nhanh Sổ Sưu Tập.
- `/event shop`: Mở nhanh Shop Đổi Quà.

## 2. Lệnh quản trị (`soraevent.admin`)
- `/event admin state <season_id> <AUTO|DISABLED|PREVIEW|ACTIVE|ENDED>`: Đổi thủ công trạng thái mùa hoặc trả về lịch tự động `UTC+7`.
- `/event admin give <player> <item_id> [level] [amount]`: Trao vật phẩm sự kiện chuẩn PDC `soraevent:*`.
- `/event admin token give <player> <amount>`: Cộng Xu Hồi Ức (dùng trong Kho Hồi Ức).
- `/event admin points give <player> <season_id> <amount>`: Cộng điểm sự kiện mùa.
- `/event admin sync [player|all]`: Đồng bộ lại `ItemMeta` / Legacy Bridge Noel / gỡ khóa `preview_locked` ngay lập tức.
- `/event admin import soranoel`: Nhập dữ liệu từ `plugins/SoraNoelEvent/data.yml` vào SQLite mùa `noel_2026`.
- `/event admin reload`: Tải lại `config.yml`.

## 3. Phân quyền LuckPerms (dùng `server: global`, không gắn `server=chill`)
Cấp quyền Trải Nghiệm Trước (`PREVIEW`) cho các rank cao:

```text
lp group luxury permission set soraevent.preview true
```

```text
lp group royal permission set soraevent.preview true
```

```text
lp group emperor permission set soraevent.preview true
```

Hoặc cấp riêng theo từng mùa (ví dụ chỉ mùa Tết 2027):

```text
lp group luxury permission set soraevent.preview.tet_2027 true
```

## 4. Quy trình xóa `SoraNoelEvent` an toàn không mất dữ liệu
1. Gỡ file `plugins/SoraNoelEvent.jar`, **giữ lại** thư mục `plugins/SoraNoelEvent/` tạm thời.
2. Cài `plugins/SoraEvent-1.0.0.jar` và khởi động server.
3. Chạy lệnh trong console hoặc in-game:
   ```text
   /event admin import soranoel
   ```
4. Khi thấy báo nhập thành công, bạn có thể **xóa hẳn thư mục `plugins/SoraNoelEvent/`**. Đồ Noel cũ trên tay/trong rương người chơi vẫn giữ nguyên cấp độ và kỹ năng (Chùy Băng Giá đập Mace, đóng băng Lv.6–7, phát sáng Lv.2+).

## 5. PlaceholderAPI
- `%soraevent_season%` — ID mùa nổi bật hiện tại (VD: `tet_2027`, `noel_2026`)
- `%soraevent_season_name%` — Tên hiển thị mùa hiện tại
- `%soraevent_state%` — Trạng thái (`PREVIEW`, `ACTIVE`, `ENDED`, `DISABLED`)
- `%soraevent_points%` — Điểm mùa hiện tại của người chơi
- `%soraevent_tokens%` — Số Xu Hồi Ức của người chơi
- `%soraevent_codex_percent%` — Phần trăm hoàn thành Sổ Sưu Tập mùa hiện tại

## 6. Dành cho Dev: Cắm plugin mùa phụ (VD: `SoraTet2027.jar`)
1. Thêm `depend: [SoraEvent]` vào `plugin.yml` của `SoraTet2027.jar`.
2. Trong `onEnable()`, lấy API qua `SoraEventAPI api = SoraEventPlugin.getApi();` (hoặc `Bukkit.getServicesManager().load(SoraEventAPI.class)`).
3. Tạo đối tượng `SeasonDefinition` (đặt lịch ISO-8601 chuẩn `+07:00`, khai báo `EventItemDefinition` sử dụng các `SkillType` có sẵn ở Core, khai báo `ShopOffer`, `CodexMilestone` và callback `setPreviewBossTestHandler(...)`) rồi gọi `api.registerSeason(tet2027)`.
4. Hết mùa Tết, chuyển mùa sang `ENDED` rồi xóa `SoraTet2027.jar` & folder `plugins/SoraTet2027/` — mọi vật phẩm và kỹ năng Tết vẫn chạy vĩnh viễn trong `SoraEvent`!
