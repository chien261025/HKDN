# 01. THIẾT KẾ VÀ THIẾT LẬP BỘ DỮ LIỆU DEMO THỐNG NHẤT (`01_DEMO_DATA_SETUP.md`)

> Bộ dữ liệu demo này tận dụng tối đa dữ liệu chuẩn từ `V3__seed_core_rbac.sql` và `V4__seed_demo_data.sql`, bổ sung thêm các kịch bản lô **3 hạn sử dụng (`100 / 50 / 20 / 10`)**, ô kệ sắp đầy tải trọng, ô kệ bị khóa, khách hàng B2B và lô cách ly với **ngày tương đối (`CURDATE() + X`)** để luôn hợp lệ bất kể ngày diễn ra buổi bảo vệ.
> **Tuyệt đối không** tự ý chạy script reset lên cơ sở dữ liệu đang phục vụ vận hành thật; chỉ nạp trên môi trường demo/trình diễn theo đúng hướng dẫn ở Mục 5.

---

## 1. Tài khoản người dùng DEMO (`V3__seed_core_rbac.sql`)

> Mật khẩu mặc định của dữ liệu mẫu trong hệ thống không được in ra dưới dạng văn bản thuần tại tài liệu này (`[REDACTED]`). Người thực hiện bảo vệ dùng tài khoản đã cấu hình trong `.env` / ghi chú cá nhân khi đăng nhập.

| Tài khoản | Vai trò | Kho được gán | Mục đích trong buổi bảo vệ |
|---|---|---|---|
| `admin` | `ROLE_ADMIN` | Tất cả kho (gồm `WH01`, `WH02`...) | Trình diễn Dashboard System, tạo/khóa user, cấp quyền kho, kiểm toán an ninh, quản lý chi nhánh kho. |
| `manager01` | `ROLE_WAREHOUSE_MANAGER` | `WH01` (chính), `WH04` | **Tài khoản demo nghiệp vụ chính** tại `WH01` (Kho Tổng Tân Bình): tạo sản phẩm/PO/SO/RTV, phân bổ FEFO, duyệt kiểm kê, báo cáo, Kora AI. |
| `operator01` | `ROLE_OPERATOR` | `WH01` | **Tài khoản hiện trường trên PDA `/operator`:** tiếp nhận & QC, Putaway, quét Picking FEFO, Dispatch, Transfer, Blind Count. |
| `admin1` *(dự phòng)* | `ROLE_ADMIN` | `WH01`, `WH02` | Dùng làm tài khoản Admin thứ hai để kiểm thử khóa phiên FIFO hoặc thử chức năng khóa user mà không đụng root `admin`. |
| `demo_mgr_wh02` *(khuyến nghị tạo thêm khi demo đa kho)* | `ROLE_WAREHOUSE_MANAGER` | Chỉ `WH02` (Bắc Ninh) | Chứng minh cách ly dữ liệu theo kho: đăng nhập `demo_mgr_wh02` sẽ bị `403` nếu truy cập đơn/tồn của `WH01`. |

---

## 2. Cấu trúc Kho & Vị trí lưu trữ (`WH01` là kho trình diễn chính, `WH02` kiểm chứng cô lập)

| Mã kho / Ô kệ (`bin_barcode`) | Phân khu (`zone_code`) | Tải trọng tối đa (`max_weight_kg`) | Trạng thái / Đặc tính trong bộ DEMO |
|---|---|---:|---|
| **`WH01` — Kho Tổng Tân Bình - TP.HCM** | *(Kho chính)* | — | Kho chính chạy toàn bộ chuỗi E2E demo. |
| **`WH02` — Kho Phân Phối VSIP Bắc Ninh** | *(Kho đối chứng)* | — | Dùng để chứng minh `manager01` bị chặn truy cập `WH02` (`403`) và chứng minh không cho chuyển hàng liên kho. |
| `WH01-ZA-A01-R01-S01-B01` (ID `1`) | `ZONE_A` (Hàng khô / tầng đáy `S01`) | `500.00 kg` | Ô chuẩn bình thường, ưu tiên cho hàng nặng `> 100 kg` khi gợi ý Putaway. |
| `WH01-ZA-A01-R01-S02-B02` (ID `2`) | `ZONE_A` (Tầng 2 `S02`) | `300.00 kg` | Ô đích dùng cho chuyển vị trí nội bộ từ `B01`. |
| `WH01-ZB-B01-R01-S01-B05` (ID `5`) | `ZONE_B` (Kho mát `2°C–8°C`) | `200.00 kg` | Dùng để cất hàng lạnh (`COOL`), chứng minh từ chối khi đưa hàng `COOL` vào `ZONE_A`, hoặc test vượt tải trọng `200 kg`. |
| `WH01-ZB-B01-R01-S02-B06` (ID `6`) | `ZONE_B` (Kho mát) | `200.00 kg` | Hiện chứa lô sữa sắp hết hạn `BATCH-MILK-26B` (`200` hộp × `1.05 kg` = `210 kg` hoặc chỉnh tải demo để thử gần đầy). |
| `WH01-ZC-C01-R01-S01-B13` (ID `13`) | `ZONE_C` (Kho an ninh `SECURE`) | `300.00 kg` | Chỉ nhận hàng điện tử giá trị cao (`SKU-SAMS-S24`, `SKU-APPL-IP16`). |
| `WH01-ZA-A02-R02-S02-B19` *(tạo trong script demo)* | `ZONE_A` | `500.00 kg` | **Ô kệ bị khóa (`is_active = 0`)** dùng để chứng minh không thể Putaway, Transfer hay xuất hàng từ ô khóa. |
| `WH01-ZQ-QUA-R99-S01-B99` | `ZONE_QUA` (Cách ly) | `5000.00 kg` | **Khu cách ly bắt buộc của `WH01`:** không cho xóa/khóa, loại khỏi `availableQty`, là nguồn xuất `RTV-*`. |

---

## 3. Danh mục Sản phẩm, Đối tác & Bộ Lô hàng tính nhẩm nhanh (`100 / 50 / 20 / 10`)

Ngoài các mã có sẵn ở `V4` (`SKU-MILK-100`, `SKU-SAMS-S24`, `SKU-BEER-330`, `SKU-YOGURT-04`, `SKU-APPL-IP16`, `SKU-MAGGI-700` [inactive]), bộ script [demo_seed_reset.sql](file:///D:/Project-Tot-Nghiep/smart-wms/docs/defense-demo/demo_seed_reset.sql) bổ sung cụm dữ liệu **dễ nhẩm tay** phục vụ trình diễn trực tiếp:

| Mã SKU / Đối tác | Tên hiển thị | Đặc tính & Số lượng chuẩn trong Demo | Mục đích trình diễn |
|---|---|---|---|
| **`SKU-DEMO-FEFO`** | Sữa Tiệt Trùng Demo FEFO 1L | `COOL` (`ZONE_B`), `weight = 1.00 kg`, `safety_stock = 30`, `reorder_point = 50`, `OUTBOUND = FEFO`. **Gồm 3 lô tại `WH01`:**<br>• `LOT-FEFO-NEAR` (HSD `CURDATE() + 10`): `20` hộp tại `WH01-ZB-B02-R01-S01-B09`<br>• `LOT-FEFO-MID` (HSD `CURDATE() + 40`): `50` hộp tại `WH01-ZB-B02-R01-S02-B10`<br>• `LOT-FEFO-FAR` (HSD `CURDATE() + 180`): `100` hộp tại `WH01-ZB-B02-R02-S01-B11` | **Demo xuất kho 3 lô FEFO (`60` hộp):** lấy hết `20` hộp lô `NEAR` + `40` hộp lô `MID` (còn `10`), giữ nguyên `100` hộp lô `FAR`! |
| **`SKU-DEMO-LOCK`** | Nước Yến Cao Cấp Demo Lock | `AMBIENT` (`ZONE_A`), `weight = 2.00 kg`, `safety_stock = 20`. **Tổng `OnHand = 50`, nhưng `Available = 0`** do:<br>• `20` hộp đang bị giữ chỗ cho đơn `SO-DEMO-HOLD`<br>• `20` hộp ở lô `LOT-DEMO-EXP` đã hết hạn (`CURDATE() - 5`)<br>• `10` hộp ở lô `LOT-DEMO-QUA` (`QUARANTINE`) tại `ZONE_QUA` (`RTV Eligible = 10`) | Chứng minh bài toán kinh điển: **Tồn vật lý 50 nhưng Khả dụng = 0** (kèm phân tích Kora AI & xuất trả `RTV` `10` hộp). |
| **`SKU-DEMO-FIFO`** | Gạo ST25 Bao 5kg (FIFO) | `AMBIENT` (`ZONE_A`), `weight = 5.00 kg`, `outbound_strategy = FIFO`, `is_expiry_managed = 0`. Lô `LOT-FIFO-OLD` (`CURDATE() - 60`, SL `50`) & `LOT-FIFO-NEW` (`CURDATE() - 5`, SL `50`). | Demo chuyển chiến lược sang **FIFO** (ưu tiên ngày sản xuất/nhập cũ hơn). |
| **`SKU-DEMO-ZERO`** | Nước Suối Đóng Chai Demo (Hết hàng) | `AMBIENT`, `safety_stock = 20`, `reorder_point = 40`, **`OnHand = 0`** | Demo cảnh báo **Hết hàng hoàn toàn (`OUT_OF_STOCK`)** & tạo PO bổ sung. |
| **`PO-DEMO-STAGING`** | Đơn nhập mẫu đang ở khu đệm | Trạng thái `RECEIVED` tại `WH01`: `100` hộp `SKU-DEMO-FIFO` chờ cất kệ (`Staging remaining = 100`). | Demo ngay Putaway chia đợt (`50` + `50`) và test chặn cất trùng `409`. |
| **`SUP-VINAMILK`** / **`CUST-WINMART`** | Đối tác cung ứng & khách hàng B2B | Đang hoạt động (`is_active = 1`) | Dùng cho PO, SO đối tác và RTV (cấm chọn `CUST-WINMART` khi tạo `RTV-`). |

---

## 4. Quy trình chuẩn bị, nạp và khôi phục dữ liệu giữa các lượt Demo

### Phương án A — Khôi phục nhanh toàn bộ môi trường sạch (Khuyên dùng trước giờ G)
Nếu muốn đưa toàn bộ DB về trạng thái nguyên bản `V1`–`V5` (cẩn thận: thao tác này xóa dữ liệu đã phát sinh khi tập dượt):
1. Dừng Backend để tránh ghi dở dang: `docker compose stop wms-backend`
2. Khôi phục từ bản backup chuẩn đã tạo trước khi tập dượt *(xem Mục 22)* hoặc dùng script reset dữ liệu demo riêng.
3. Khởi động lại Backend: `docker compose start wms-backend`

### Phương án B — Chỉ nạp / Reset riêng cụm dữ liệu `DEMO-*` (`demo_seed_reset.sql`)
File SQL riêng nằm tại [demo_seed_reset.sql](file:///D:/Project-Tot-Nghiep/smart-wms/docs/defense-demo/demo_seed_reset.sql). File này:
- **Không** sửa/xóa dữ liệu chuẩn `V3`/`V4` hay các dòng `wms_stock_ledger` đã có (vì `wms_stock_ledger` bất biến bởi trigger!).
- Luôn dùng ngày tương đối `DATE_ADD(CURDATE(), INTERVAL ... DAY)` nên không bao giờ bị hết hạn sai lệch vào ngày bảo vệ.
- Gắn tiền tố rõ `DEMO-` / `LOT-DEMO-` / `LOT-FEFO-` để không va chạm chứng từ chính thức, có thể nạp trực tiếp vào môi trường test trước khi chạy chuỗi E2E.

