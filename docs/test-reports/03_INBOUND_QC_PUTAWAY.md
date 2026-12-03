# BÁO CÁO KIỂM THỬ NHÓM 03: TIẾP NHẬN HÀNG NHẬP (QC), CỔNG KIỂM SOÁT CẤT KỆ VÀ VÒNG ĐỜI ĐƠN NHẬP (PO)

- **Kịch bản kiểm thử API tích hợp:** [module3_live_orders_e2e.ps1](../../scripts/e2e/module3_live_orders_e2e.ps1) — Phần Thiết lập và Nhập kho (bước `1` đến `18`: `18/18` trường hợp đạt yêu cầu)
- **Kiểm thử đơn vị và tích hợp Backend (Java):**
  - [InboundServiceUnitTest.java](../../backend/src/test/java/com/wms/unit/InboundServiceUnitTest.java) (`6/6` trường hợp đạt yêu cầu)
  - [WarehouseLifecycleTest.java](../../backend/src/test/java/com/wms/integration/WarehouseLifecycleTest.java) (`2/2` trường hợp đạt yêu cầu)
- **Kiểm thử giao diện trực tiếp trên trình duyệt Chrome (`1440x900`):** Xác minh đầy đủ luồng tạo PO, hủy PO `PENDING` (`CANCELLED`), kiểm đếm QC & cảnh báo dung sai `+10%`, cất kệ theo tải trọng trống thực tế, đóng non PO (`SHORT_CLOSED`), in phiếu nhập kho A4 (GRN) và phân quyền cổng PDA Thủ kho (`11` ảnh chụp minh chứng tại [screenshots/group03/](./screenshots/group03/)).
- **Môi trường và dữ liệu kiểm thử:**
  - Khởi tạo hai mã SKU kiểm thử chuyên biệt tại `WH01`: mã hàng lạnh `SKU-M3C-*` (`storageCondition = COLD`, `weightKg = 105`, bắt buộc quản lý lô và hạn sử dụng) và mã hàng thường `SKU-M3A-*` (`storageCondition = AMBIENT`, `weightKg = 5`).
  - Truy vấn từ `/api/masterdata/locations/occupancy` để lấy 4 vị trí mục tiêu: một ô `ZONE_A` còn tải trống lớn (`>= 150 kg`), một ô `ZONE_A` sát tải (`free < 5 kg`), một ô `ZONE_B` tải trống lớn, và ô cách ly `WH01-ZQ-QUA-R99-S01-B99`.

---

## 1. Bảng tổng hợp kết quả kiểm thử (`18` trường hợp tích hợp, `8` kiểm thử Backend, `11` hình ảnh UI)

| TT | Mã TC | Nội dung kiểm thử | Vai trò thực hiện | Mức độ | Minh chứng UI | Kết quả |
| :---: | :--- | :--- | :--- | :---: | :---: | :---: |
| 1 | `INB-01` | Đăng nhập 3 vai trò Admin, Manager, Operator | Quản trị viên, Trưởng kho, Thủ kho | Nghiêm trọng | [Hình 3.1](#hinh-31) | **Đạt** |
| 2 | `INB-02` | Xác định đủ 4 phân vùng ô kệ mục tiêu tại `WH01` | Trưởng kho `WH01` (`manager01`) | Trung bình | [Hình 3.6](#hinh-36) | **Đạt** |
| 3 | `INB-03` | Tạo cặp SKU `COLD` (`105 kg`) và `AMBIENT` (`5 kg`) | Quản trị viên (`admin`) | Trung bình | Kiểm thử API | **Đạt** |
| 4 | `INB-04` | Chặn Thủ kho tạo đơn nhập hàng `POST /orders/inbound` | Thủ kho `WH01` (`operator01`) | Nghiêm trọng | [Hình 3.10](#hinh-310) | **Đạt** |
| 5 | `INB-05` | Trưởng kho tạo PO lưu đúng `expectedDate` và tải trọng dự kiến | Trưởng kho `WH01` (`manager01`) | Cao | [Hình 3.2](#hinh-32), [Hình 3.3](#hinh-33) | **Đạt** |
| 6 | `INB-06` | Chặn tiếp nhận lô hàng đã hết hạn sử dụng (`400`) | Thủ kho `WH01` (`operator01`) | Nghiêm trọng | Kiểm thử API | **Đạt** |
| 7 | `INB-07` | Chặn tiếp nhận vượt dung sai giao thừa `> 110%` (`400`) | Thủ kho `WH01` (`operator01`) | Cao | [Hình 3.4](#hinh-34) | **Đạt** |
| 8 | `INB-08` | Tiếp nhận QC hợp lệ (`received > 0`, ghi nhận hàng lỗi) → `RECEIVED` | Thủ kho `WH01` (`operator01`) | Nghiêm trọng | [Hình 3.5](#hinh-35) | **Đạt** |
| 9 | `INB-09` | Chặn đóng PO khi vẫn còn hàng chờ tại Staging (`400`) | Trưởng kho `WH01` (`manager01`) | Nghiêm trọng | [Hình 3.5](#hinh-35) | **Đạt** |
| 10 | `INB-10` | Chặn cất SKU `COLD` vào phân khu thường `ZONE_A` (`400`) | Thủ kho `WH01` (`operator01`) | Nghiêm trọng | Kiểm thử API | **Đạt** |
| 11 | `INB-11` | `suggest-location` cho kiện nặng & tra cứu tải trọng trống thực tế | Thủ kho `WH01` (`operator01`) | Cao | [Hình 3.6](#hinh-36), [Hình 3.11](#hinh-311) | **Đạt** |
| 12 | `INB-12` | Cất kệ với `expectedStockedQty` cũ bị chặn `409 CONCURRENCY_CONFLICT` | Thủ kho `WH01` (`operator01`) | Nghiêm trọng | Kiểm thử API | **Đạt** |
| 13 | `INB-13` | Cất một phần hàng đạt QC lên kệ → `PARTIALLY_STOCKED` | Thủ kho `WH01` (`operator01`) | Nghiêm trọng | [Hình 3.7](#hinh-37) | **Đạt** |
| 14 | `INB-14` | Đóng ngắn PO nhập một phần → `SHORT_CLOSED` & khớp tiền GRN A4 | Trưởng kho `WH01` (`manager01`) | Cao | [Hình 3.8](#hinh-38), [Hình 3.9](#hinh-39) | **Đạt** |
| 15 | `INB-15` | Từ chối QC 100% (`rejected = 5/5`) → `CLOSED_NO_STOCK` | Trưởng kho & Thủ kho | Nghiêm trọng | Kiểm thử API | **Đạt** |
| 16 | `INB-16` | Xác nhận `CLOSED_NO_STOCK` phát sinh `0` tồn kho bán được | Quản trị viên (`admin`) | Nghiêm trọng | Kiểm thử API | **Đạt** |
| 17 | `INB-17` | Chặn cất kệ vượt tải trọng `maxWeightKg` tại ô kệ chật (`400`) | Thủ kho `WH01` (`operator01`) | Cao | Kiểm thử API | **Đạt** |
| 18 | `INB-18` | Cất đủ `5` đơn vị `AMBIENT` vào `ZONE_A` → `STOCKED` | Thủ kho `WH01` (`operator01`) | Nghiêm trọng | Kiểm thử API | **Đạt** |

---

## 2. Đặc tả chi tiết kịch bản kiểm thử

### 2.1. Khởi tạo và Cổng kiểm soát tiếp nhận QC (`INB-01` – `INB-08`)

#### `INB-01`: Đăng nhập 3 vai trò phục vụ luồng nhập–xuất
- **Vai trò thực hiện:** Quản trị viên (`admin`), Trưởng kho (`manager01`), Thủ kho (`operator01`) | **Mức độ:** Nghiêm trọng
- **Trình tự thực hiện:** Gọi `POST /api/auth/login` lần lượt cho 3 tài khoản mặc định.
- **Kết quả mong đợi & thực tế:** Cả 3 tài khoản đều đăng nhập thành công (`200 OK`) và nhận JWT hợp lệ. Trạng thái: **Đạt**.

#### `INB-02`: Xác định chính xác trạng thái và tải trọng các ô kệ mục tiêu tại `WH01`
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Trung bình
- **Trình tự thực hiện:** Gửi `GET /api/masterdata/locations/occupancy`, lọc theo `warehouseId = 1` và `isActive = true`.
- **Kết quả mong đợi & thực tế:** Xác định đầy đủ 4 ô kệ kiểm thử: `ZA` (`WH01-ZA-A01-R01-S01-B01`), `ZA_TIGHT` (`WH01-ZA-A01-R02-S01-B03`, dư `0.50 kg`), `ZB` (`WH01-ZB-B01-R01-S01-B05`), và `ZQ` (`WH01-ZQ-QUA-R99-S01-B99`). Trạng thái: **Đạt**.

#### `INB-03`: Tạo 2 SKU kiểm thử chuyên biệt (`COLD 105 kg` và `AMBIENT 5 kg`)
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Trung bình
- **Trình tự thực hiện:** Gửi 2 yêu cầu `POST /api/masterdata/products` với `isBatchManaged = true`, `isExpiryManaged = true`.
- **Kết quả mong đợi & thực tế:** Tạo thành công `coldProdId` (`105 kg`, `COLD`) và `ambProdId` (`5 kg`, `AMBIENT`). Trạng thái: **Đạt**.

#### `INB-04`: Chặn Thủ kho tự ý tạo đơn đặt hàng nhập (PO)
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Nghiêm trọng (RBAC)
- **Trình tự thực hiện:** Gửi `POST /api/orders/inbound` bằng tài khoản `operator01`.
- **Kết quả mong đợi & thực tế:** Bị chặn với mã **`403 Forbidden`**. Trạng thái: **Đạt**.

#### `INB-05`: Trưởng kho tạo đơn nhập hàng lạnh và lưu ngày dự kiến (`expectedDate`)
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Cao
- **Tiền điều kiện:** Đã có `coldProdId` và nhà cung cấp hợp lệ.
- **Trình tự thực hiện:** Gửi `POST /api/orders/inbound` (`orderCode` dạng `PO-M3C-*`, `warehouseId = 1`, `expectedDate = "2026-12-28"`, `expectedQty = 10`).
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, đơn nhập lưu chính xác `expectedDate == "2026-12-28"`. Trạng thái: **Đạt**.

#### `INB-06`: Chặn tiếp nhận lô hàng đã quá hạn sử dụng tại cổng QC
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** PO hàng lạnh vừa tạo đang ở trạng thái chờ tiếp nhận.
- **Trình tự thực hiện:** Gửi `PUT /api/orders/inbound/{poColdId}/receive` với `expiryDate = "2020-01-01"`, `receivedQty = 2`, `rejectedQty = 0`.
- **Kết quả mong đợi & thực tế:** Bị từ chối **`400 Bad Request`**. Trạng thái: **Đạt**.

#### `INB-07`: Chặn tiếp nhận vượt dung sai giao hàng (`> 110%`)
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Cao (Kiểm tra biên)
- **Tiền điều kiện:** PO đặt `expectedQty = 10`; dung sai tối đa 10% tương đương tối đa `11` đơn vị đạt chuẩn.
- **Trình tự thực hiện:** Gửi `PUT /api/orders/inbound/{poColdId}/receive` với `receivedQty = 12`, `rejectedQty = 0`, `expiryDate = "2027-06-01"`.
- **Kết quả mong đợi & thực tế:** Vượt ngưỡng `11`, bị từ chối với **`400 Bad Request`**. Trạng thái: **Đạt**.

#### `INB-08`: Tiếp nhận QC hợp lệ một phần vào khu đệm Staging
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Nghiêm trọng
- **Trình tự thực hiện:** Gửi `PUT /api/orders/inbound/{poColdId}/receive` với `receivedQty = 2`, `rejectedQty = 1`, `batchNumber` dạng `LOT-C-*`, `expiryDate = "2027-06-01"`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, trạng thái PO chuyển sang **`RECEIVED`** (có `1` đơn vị đạt QC nằm chờ cất kệ tại Staging). Trạng thái: **Đạt**.

---

### 2.2. Cổng cất kệ Put-away, Khóa lạc quan `409` và Kết thúc PO (`INB-09` – `INB-18`)

#### `INB-09`: Chặn đóng ngắn PO khi vẫn còn hàng chờ tại Staging
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** Vẫn còn `1` đơn vị đạt QC chưa cất lên kệ từ bước `INB-08`.
- **Trình tự thực hiện:** Gửi `PUT /api/orders/inbound/{poColdId}/close?reason=Early`.
- **Kết quả mong đợi & thực tế:** Bị từ chối **`400 Bad Request`** (không cho phép đóng khi Staging chưa trống). Trạng thái: **Đạt**.

#### `INB-10`: Chặn cất hàng lạnh (`COLD`) vào phân khu thường (`ZONE_A`)
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** Sản phẩm `coldProdId` yêu cầu điều kiện bảo quản `COLD`.
- **Trình tự thực hiện:** Gửi `POST /api/orders/inbound/putaway` chỉ định `locationId = zoneABin.id` (`ZONE_A`).
- **Kết quả mong đợi & thực tế:** Sai phân khu bảo quản, bị từ chối **`400 Bad Request`**. Trạng thái: **Đạt**.

#### `INB-11`: Thuật toán gợi ý ô kệ đặt kiện hàng nặng `> 100 kg` xuống tầng trệt `S01`
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Cao
- **Tiền điều kiện:** Kiện hàng nặng `105 kg` (`> 100 kg`), phân khu lạnh `ZONE_B`.
- **Trình tự thực hiện:** Gửi `POST /api/orders/inbound/suggest-location` với `warehouseId = 1`, `preferredZone = "ZONE_B"`, `totalWeightKg = 105`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, ô kệ được gợi ý nằm ở tầng trệt `shelf == "S01"` (`WH01-ZB-B01-R01-S01-B05`). Trạng thái: **Đạt**.

#### `INB-12`: Phát hiện xung đột đồng thời `409 CONCURRENCY_CONFLICT` khi cất kệ
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Nghiêm trọng (Đồng thời)
- **Tiền điều kiện:** Dòng hàng hiện có `stockedQty = 0`; gửi kèm phiên bản cũ giả lập `expectedStockedQty = 99`.
- **Trình tự thực hiện:** Gửi `POST /api/orders/inbound/putaway` với `locationId = zoneBBin.id`, `quantity = 1`, `expectedStockedQty = 99`.
- **Kết quả mong đợi & thực tế:** Trả về **`409 Conflict` (`CONCURRENCY_CONFLICT`)** nhằm ngăn cất trùng số lượng. Trạng thái: **Đạt**.

#### `INB-13`: Cất kệ hợp lệ `1` đơn vị `COLD` vào `ZONE_B` → `PARTIALLY_STOCKED`
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** `expectedStockedQty = 0` khớp với dữ liệu thực tế trong cơ sở dữ liệu.
- **Trình tự thực hiện:** Gửi `POST /api/orders/inbound/putaway` với `locationId = zoneBBin.id`, `quantity = 1`, `expectedStockedQty = 0`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, Staging trống, trạng thái PO chuyển sang **`PARTIALLY_STOCKED`** (do mới nhập `1/10` theo PO). Trạng thái: **Đạt**.

#### `INB-14`: Trưởng kho chốt đóng ngắn PO nhập một phần (`SHORT_CLOSED`)
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Cao
- **Tiền điều kiện:** Staging đã trống (`0`), PO đang ở trạng thái `PARTIALLY_STOCKED`.
- **Trình tự thực hiện:** Gửi `PUT /api/orders/inbound/{poColdId}/close?reason=E2E_Complete`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, PO chuyển sang trạng thái **`SHORT_CLOSED`**. Trạng thái: **Đạt**.

#### `INB-15`: PO bị QC từ chối 100% tự động đóng sang `CLOSED_NO_STOCK`
- **Vai trò thực hiện:** Trưởng kho (`manager01`) và Thủ kho (`operator01`) | **Mức độ:** Nghiêm trọng
- **Trình tự thực hiện:**
  1. Trưởng kho tạo PO kiểm thử (`expectedQty = 5`, sản phẩm `ambProdId`).
  2. Thủ kho gọi `PUT /api/orders/inbound/{poRejId}/receive` với `receivedQty = 5`, `rejectedQty = 5`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, PO tự động đóng sang **`CLOSED_NO_STOCK`** mà không qua bước cất kệ. Trạng thái: **Đạt**.

#### `INB-16`: Xác minh `CLOSED_NO_STOCK` không phát sinh tồn kho bán được
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** Ngay sau `INB-15` khi `ambProdId` chưa có bất kỳ lô nào được cất kệ.
- **Trình tự thực hiện:** Gửi `GET /api/orders/outbound/available-products?warehouseId=1` lọc theo `ambProdId`.
- **Kết quả mong đợi & thực tế:** Không phát sinh dòng tồn khả dụng hoặc `onHandQty == 0`. Trạng thái: **Đạt**.

#### `INB-17`: Chặn cất kệ vượt sức chứa trọng lượng tối đa (`maxWeightKg`)
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Cao (Kiểm tra biên)
- **Tiền điều kiện:** Tạo PO nhận `5` đơn vị `AMBIENT` (`5 kg/đơn vị`), chọn ô kệ `ZA_TIGHT` đang chỉ còn dư `< 5 kg`.
- **Trình tự thực hiện:** Gửi `POST /api/orders/inbound/putaway` để cất `1` đơn vị (`5 kg`) vào `zoneATightBin.id`.
- **Kết quả mong đợi & thực tế:** Vượt `maxWeightKg` nên bị từ chối với **`400 Bad Request`**. Trạng thái: **Đạt**.

#### `INB-18`: Cất đủ toàn bộ `5` đơn vị `AMBIENT` vào `ZONE_A` → `STOCKED`
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** Ô kệ `ZA` còn đủ sức chứa (`>= 150 kg`).
- **Trình tự thực hiện:** Gửi `POST /api/orders/inbound/putaway` với `locationId = zoneABin.id`, `quantity = 5`, `expectedStockedQty = 0`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, PO hoàn tất với trạng thái **`STOCKED`** (tạo sẵn `5` đơn vị tồn `AMBIENT` cho kịch bản Nhóm 04). Trạng thái: **Đạt**.

---

## 3. Kiểm thử đơn vị và tích hợp Backend (`8` trường hợp)

#### `UT-INB-01`: `InboundServiceUnitTest.testSuggestLocation_HeavyItemPrefersS01`
- **Mục tiêu:** Đảm bảo kiện hàng nặng `150 kg (> 100 kg)` ưu tiên chọn kệ tầng trệt `S01` thay vì `S02` dù `S02` xuất hiện trước trong danh sách. Trạng thái: **Đạt**.

#### `UT-INB-02`: `InboundServiceUnitTest.testSuggestLocation_RespectsWeightCapacity`
- **Mục tiêu:** Kiện hàng `80 kg` loại bỏ ô kệ `S01` chỉ chịu tải `50 kg` và chọn đúng ô kệ `S02` chịu tải `300 kg`. Trạng thái: **Đạt**.

#### `UT-INB-03`: `InboundServiceUnitTest.testSuggestLocation_ZoneNotFound`
- **Mục tiêu:** Phân khu `ZONE_Z` không tồn tại ô kệ nào sẽ ném `BusinessException(ErrorCode.NOT_FOUND)`. Trạng thái: **Đạt**.

#### `UT-INB-04`: `InboundServiceUnitTest.testSuggestLocation_LocationFull`
- **Mục tiêu:** Kiện hàng `500 kg` vượt mọi `maxWeightKg` (`100 kg`) sẽ ném `BusinessException(ErrorCode.LOCATION_FULL)`. Trạng thái: **Đạt**.

#### `UT-INB-05`: `InboundServiceUnitTest.testSuggestLocation_RejectsQuarantineZone`
- **Mục tiêu:** Chặn thuật toán Put-away gợi ý cất hàng thương mại vào phân khu cách ly `ZONE_QUA` (`400 BAD_REQUEST`). Trạng thái: **Đạt**.

#### `UT-INB-06`: `InboundServiceUnitTest.testSuggestLocation_ExcludesPreviouslySuggestedLocations`
- **Mục tiêu:** Hỗ trợ tham số `excludeLocationIds` để khi Thủ kho bấm đổi ô kệ trên PDA, hệ thống trả về ô kệ thay thế hợp lệ tiếp theo. Trạng thái: **Đạt**.

#### `IT-INB-01`: `WarehouseLifecycleTest.receivedRejectedStagedAllocatedAndDispatchedQuantitiesReconcile`
- **Mục tiêu:** Kiểm thử tích hợp với `MockMvc` và MySQL thực tế: xác minh chu trình nhận `80` / từ chối `5` (`received_qty = 80`, `rejected_qty = 5`, `stocked_qty = 0`), chặn tiếp nhận lặp lại 2 lần, chặn cất nhầm sang ô kệ của kho `WH02`, kiểm tra khóa lạc quan, đối soát sổ cái `+50, +25, -20` (`balance_after: 50 -> 75 -> 55`), kiểm kê kho cô lập theo chi nhánh và trigger cơ sở dữ liệu chặn `UPDATE`/`DELETE` trên bảng `wms_stock_ledger` (`append-only`). Trạng thái: **Đạt**.

#### `IT-INB-02`: `WarehouseLifecycleTest.fullRejectionClosesReceiptWithoutStockOrLedger`
- **Mục tiêu:** Kiểm thử tích hợp với `MockMvc` và MySQL thực tế: khi `receivedQty = 5`, `rejectedQty = 5`, PO tự chuyển sang `CLOSED_NO_STOCK`, `remainingQty = 0` và `0` bản ghi được ghi vào `wms_stock_ledger`. Trạng thái: **Đạt**.

---

## 4. Minh chứng kiểm thử giao diện trực tiếp trên Chrome (`1440x900`)

<a id="hinh-31"></a>
**Hình 3.1.** Toàn cảnh màn hình Quản lý Đơn Nhập Kho (`/inbound`) dưới quyền Trưởng kho (`manager01`): 4 thẻ KPI trạng thái, bộ lọc phạm vi kho, hiển thị giá trị PO và nút `Hủy PO` cho đơn `PENDING`.
![Quản lý Đơn Nhập Kho Manager](./screenshots/group03/01_inbound_dashboard_manager.png)

<a id="hinh-32"></a>
**Hình 3.2.** Hộp thoại Tạo Đơn Nhập Kho (PO) mới với NCC Vinamilk (`10` Hộp `SKU-MILK-100`), tự động nạp giá vốn chuẩn `32.000 ₫`, tính tổng giá trị `320.000 VNĐ` và tổng tải trọng `10,5 kg`.
![Tạo Đơn Nhập Kho PO](./screenshots/group03/02_create_po_modal.png)

<a id="hinh-33"></a>
**Hình 3.3.** Trạng thái `ĐÃ HỦY ĐƠN` (`CANCELLED`) và tiến độ `0% · Đã hủy đơn` sau khi Trưởng kho bấm nút `Hủy PO` trên đơn `PO-WH01-2026-915` chưa tiếp nhận hàng.
![Hủy PO PENDING sang CANCELLED](./screenshots/group03/03_inbound_po_cancelled.png)

<a id="hinh-34"></a>
**Hình 3.4.** Cảnh báo vượt dung sai giao nhận `+10%` khi nhập thực nhận `12/10` trên đơn `PO-WH01-2026-502` (vượt tối đa `11`), tự động khóa nút xác nhận cho đến khi điều chỉnh hoặc tách số lượng trả xe.
![Cảnh báo vượt dung sai QC](./screenshots/group03/04_receive_qc_tolerance_warning.png)

<a id="hinh-35"></a>
**Hình 3.5.** Kết quả tiếp nhận một phần vào khu đệm Staging (`received = 6`, `rejected = 1`): đơn chuyển sang `TẠI KHU ĐỆM` (`RECEIVED`), hiển thị badge `Hàng lỗi: 1 Hộp` và chỉ mở hành động hợp lệ `Cất Lên Kệ`.
![Đơn tại khu đệm Staging sau QC](./screenshots/group03/05_inbound_staging_received.png)

<a id="hinh-36"></a>
**Hình 3.6.** Hộp thoại Cất hàng lên kệ sử dụng thuật toán gợi ý chọn đúng phân khu `ZONE_B` (`WH01-ZB-B01-R01-S01-B05`), hiển thị tải trọng trống thực tế `116 / 200 kg` và tải trọng dư sau khi cất `110,75 kg`.
![Gợi ý ô kệ Putaway và tải trọng trống thực tế](./screenshots/group03/06_putaway_modal_suggest.png)

<a id="hinh-37"></a>
**Hình 3.7.** Sau khi cất `5` Hộp lên kệ, đơn `PO-WH01-2026-502` chuyển sang trạng thái `ĐÃ CẤT KỆ 1 PHẦN` (`PARTIALLY_STOCKED`) với tiến độ `50%` (`5/10 Hộp · Còn thiếu 5 Hộp`), mở khóa nút `Nhận Đợt Tiếp` và `Đóng Non PO`.
![Đơn đã cất kệ một phần](./screenshots/group03/07_inbound_partially_stocked.png)

<a id="hinh-38"></a>
**Hình 3.8.** Phiếu Nhập Kho & Biên Bản Tiếp Nhận (GRN) khổ A4 của đơn đã đóng ngắn `SHORT_CLOSED`: đối soát chính xác `Thực Nhập Kho = 5`, `Từ chối = 1` và `Tổng cộng = 160.000 đ` khớp đúng thực tế nhập kho.
![Phiếu nhập kho A4 GRN khớp tiền thực nhập](./screenshots/group03/08_inbound_grn_voucher_short_closed.png)

<a id="hinh-39"></a>
**Hình 3.9.** Chi tiết đơn nhập `PO-WH01-2026-502` hiển thị đầy đủ mã lô, hạn sử dụng, số lượng thực nhận/đặt và ghi chú lý do `Đóng non PO (Short-Close)`.
![Chi tiết đơn nhập PO](./screenshots/group03/09_inbound_detail_modal.png)

<a id="hinh-310"></a>
**Hình 3.10.** Cổng tác nghiệp Thủ kho PDA (`/operator`) — Tab `Tiếp Nhận Hàng`: tài khoản `operator01` được điều hướng chuyên biệt về giao diện hiện trường và ẩn toàn bộ thông tin giá vốn (`PRICE_VIEW`).
![Cổng PDA Thủ kho Tab Tiếp Nhận Hàng](./screenshots/group03/10_operator_pda_staging_tab.png)

<a id="hinh-311"></a>
**Hình 3.11.** Cổng tác nghiệp Thủ kho PDA (`/operator`) — Tab `Cất Kệ Lưu Kho`: danh sách các lô hàng đang chờ tại Staging kèm nút gợi ý ô kệ theo phân khu và tải trọng.
![Cổng PDA Thủ kho Tab Cất Kệ Lưu Kho](./screenshots/group03/11_operator_pda_putaway_tab.png)
