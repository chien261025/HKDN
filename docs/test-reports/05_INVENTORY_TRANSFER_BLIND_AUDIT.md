# BÁO CÁO KIỂM THỬ NHÓM 05: KHÓA/MỞ KHÓA TỒN KHO, CÁCH LY LÔ, ĐIỀU CHUYỂN NỘI BỘ VÀ KIỂM KÊ MÙ (BLIND AUDIT SoD)

- **Kịch bản kiểm thử API tích hợp:** [module4_live_inventory_e2e.ps1](../../scripts/e2e/module4_live_inventory_e2e.ps1) (`30/30` trường hợp kiểm thử đạt yêu cầu)
- **Kiểm thử đơn vị và đồng thời Backend (Java):**
  - [InventoryLockingTest.java](../../backend/src/test/java/com/wms/concurrency/InventoryLockingTest.java) (`1/1` trường hợp đạt yêu cầu — kiểm tra 20 luồng đồng thời)
  - [InventoryLockServiceUnitTest.java](../../backend/src/test/java/com/wms/unit/InventoryLockServiceUnitTest.java) (`3/3` trường hợp đạt yêu cầu)
  - [BusinessLogicRegressionUnitTest.java](../../backend/src/test/java/com/wms/unit/BusinessLogicRegressionUnitTest.java) (`5/5` trường hợp đạt yêu cầu)
- **Kiểm thử giao diện trực tiếp trên trình duyệt Chrome (`1440x900`):** Xác minh đầy đủ luồng Tồn kho & Thẻ kho (`/inventory`), giữ/nhả tồn kho thủ công (`VIP-HOLD-QA`), điều chuyển ô kệ nội bộ kèm sổ cái 2 chiều (`StockLedger`), tạo phiếu kiểm kê mù (`/audit`), đếm mù & chuyển kệ trên cổng PDA Thủ kho (`/operator`) và đối soát phê duyệt độc lập SoD dưới tài khoản Quản trị viên (`10` ảnh chụp minh chứng tại [screenshots/group05/](./screenshots/group05/)).
- **Môi trường và dữ liệu kiểm thử:**
  - Khởi tạo cặp SKU kiểm thử dễ gây trùng chuỗi con tại `WH01`: `p1` (hậu tố `-1`, `4` đơn vị, `2 kg/đơn vị`) và `p10` (hậu tố `-10`, `10` đơn vị, `2 kg/đơn vị`), cùng cất vào ô kệ `WH01-ZA-A01-R01-S01-B01`.

---

## 1. Bảng tổng hợp kết quả kiểm thử (`30` trường hợp tích hợp, `9` kiểm thử Backend, `10` hình ảnh UI)

| TT | Mã TC | Nội dung kiểm thử | Vai trò thực hiện | Mức độ | Minh chứng UI | Kết quả |
| :---: | :--- | :--- | :--- | :---: | :---: | :---: |
| 1 | `INV-01` | Đăng nhập 3 vai trò Admin, Manager, Operator | Quản trị viên, Trưởng kho, Thủ kho | Nghiêm trọng | [Hình 5.1](#hinh-51) | **Đạt** |
| 2 | `INV-02` | Xác định 5 ô kệ thử nghiệm tại `WH01` và `WH02` | Trưởng kho & Quản trị viên | Trung bình | [Hình 5.3](#hinh-53) | **Đạt** |
| 3 | `INV-03` | Tạo cặp SKU hậu tố `-1` và `-10` kiểm tra khớp chính xác | Quản trị viên (`admin`) | Trung bình | Kiểm thử API | **Đạt** |
| 4 | `INV-04` | Nhập và cất `4` đơn vị `p1` và `10` đơn vị `p10` vào `binA1` | Trưởng kho & Thủ kho | Trung bình | Kiểm thử API | **Đạt** |
| 5 | `INV-05` | `InventoryBalanceResponse` trả về `storageCondition` và `batchStatus` | Trưởng kho `WH01` (`manager01`) | Cao | [Hình 5.1](#hinh-51) | **Đạt** |
| 6 | `INV-06` | Chặn Thủ kho giữ hàng thủ công `POST /inventory/reserve` | Thủ kho `WH01` (`operator01`) | Nghiêm trọng | Kiểm thử API | **Đạt** |
| 7 | `INV-07` | Giữ hàng thủ công (`VIP-HOLD-QA`) cập nhật `reservedQty` | Trưởng kho `WH01` (`manager01`) | Cao | [Hình 5.2](#hinh-52) | **Đạt** |
| 8 | `INV-08` | Chặn mở khóa thủ công vượt quá phần giữ thủ công (`4 > 3`) | Trưởng kho `WH01` (`manager01`) | Nghiêm trọng | Kiểm thử API | **Đạt** |
| 9 | `INV-09` | Mở khóa đúng phần giữ thủ công, bảo toàn phần giữ của SO | Trưởng kho `WH01` (`manager01`) | Nghiêm trọng | [Hình 5.2](#hinh-52) | **Đạt** |
| 10 | `INV-10` | Chặn đưa lô sang `QUARANTINE` khi còn `reservedQty > 0` | Trưởng kho `WH01` (`manager01`) | Nghiêm trọng | Kiểm thử API | **Đạt** |
| 11 | `INV-11` | Cách ly lô sau khi hủy SO giữ chỗ (`reserved = 0`) | Trưởng kho `WH01` (`manager01`) | Cao | Kiểm thử API | **Đạt** |
| 12 | `INV-12` | Lô `QUARANTINE` trả `availableQty = 0`, lưu `quarantineReason` | Trưởng kho `WH01` (`manager01`) | Nghiêm trọng | Kiểm thử API | **Đạt** |
| 13 | `INV-13` | Chặn chuyển ô kệ trùng vị trí (`from == to`) | Thủ kho `WH01` (`operator01`) | Cao | Kiểm thử API | **Đạt** |
| 14 | `INV-14` | Chặn chuyển ô kệ chéo kho `WH01 -> WH02` | Quản trị viên (`admin`) | Nghiêm trọng | Kiểm thử API | **Đạt** |
| 15 | `INV-15` | Chặn chuyển hàng `QUARANTINE` vào ô thương mại `ZONE_A` | Thủ kho `WH01` (`operator01`) | Nghiêm trọng | Kiểm thử API | **Đạt** |
| 16 | `INV-16` | Chuyển toàn bộ `10` đơn vị `QUARANTINE` sang `ZONE_QUA` | Thủ kho `WH01` (`operator01`) | Cao | Kiểm thử API | **Đạt** |
| 17 | `INV-17` | Sổ cái `TRANSFER` ghi đúng 2 bút toán đối ứng kèm đơn vị | Trưởng kho `WH01` (`manager01`) | Nghiêm trọng | [Hình 5.4](#hinh-54), [Hình 5.5](#hinh-55) | **Đạt** |
| 18 | `INV-18` | `GET /inventory/transfers?warehouseId` lọc chính xác theo kho | Quản trị viên (`admin`) | Cao | Kiểm thử API | **Đạt** |
| 19 | `INV-19` | Chặn chuyển ô kệ vượt sức chứa trọng lượng `maxWeightKg` | Thủ kho `WH01` (`operator01`) | Cao | Kiểm thử API | **Đạt** |
| 20 | `INV-20` | Chuyển ô kệ hợp lệ cùng Zone trong kho | Thủ kho `WH01` (`operator01`) | Cao | [Hình 5.3](#hinh-53), [Hình 5.9](#hinh-59) | **Đạt** |
| 21 | `INV-21` | `audit/preview` khớp chính xác mã SKU/phạm vi kiểm kê | Trưởng kho `WH01` (`manager01`) | Nghiêm trọng | [Hình 5.7](#hinh-57) | **Đạt** |
| 22 | `INV-22` | Tạo Blind Audit che hoàn toàn số liệu hệ thống (`systemQty = null`) | Trưởng kho `WH01` (`manager01`) | Nghiêm trọng | [Hình 5.6](#hinh-56), [Hình 5.7](#hinh-57) | **Đạt** |
| 23 | `INV-23` | Ghi nhận kết quả đếm Vòng 1 trên phiếu kiểm kê mù | Thủ kho & Trưởng kho | Cao | [Hình 5.8](#hinh-58) | **Đạt** |
| 24 | `INV-24` | Thủ kho xem phiếu vẫn bị ẩn số liệu hệ thống (`Blind Masking`) | Thủ kho `WH01` (`operator01`) | Nghiêm trọng | [Hình 5.8](#hinh-58) | **Đạt** |
| 25 | `INV-25` | Chặn SoD: người đã đếm Vòng 1 không được tự `reconcile` | Trưởng kho `WH01` (`manager01`) | Nghiêm trọng | [Hình 5.10](#hinh-510) | **Đạt** |
| 26 | `INV-26` | Quản trị viên độc lập duyệt `reconcile` → `APPROVED` (`ADJ-AUD-*`) | Quản trị viên (`admin`) | Nghiêm trọng | [Hình 5.10](#hinh-510) | **Đạt** |
| 27 | `INV-27` | Chặn duyệt `reconcile` trùng lần 2 trên cùng phiếu | Quản trị viên (`admin`) | Cao | Kiểm thử API | **Đạt** |
| 28 | `INV-28` | Sổ cái ghi `ADJUSTMENT` cân đối theo chênh lệch thực tế | Quản trị viên (`admin`) | Nghiêm trọng | [Hình 5.5](#hinh-55) | **Đạt** |
| 29 | `INV-29` | Xuất dọn `3` đơn vị `p1` còn lại về `0` | Quản trị viên (`admin`) | Trung bình | Kiểm thử API | **Đạt** |
| 30 | `INV-30` | Xuất dọn `10` đơn vị `p10` cách ly qua RTV về `0` | Quản trị viên (`admin`) | Trung bình | Kiểm thử API | **Đạt** |

---

## 2. Đặc tả chi tiết kịch bản kiểm thử

### 2.1. Khởi tạo và Bảo toàn hàng giữ thủ công so với hàng giữ đơn xuất (`INV-01` – `INV-09`)

#### `INV-01` – `INV-04`: Chuẩn bị tài khoản, vị trí và cặp SKU đối chứng `-1` / `-10`
- **`INV-01` (Quản trị viên, Trưởng kho, Thủ kho):** Đăng nhập nhận đủ JWT hợp lệ cho 3 tài khoản mặc định. Trạng thái: **Đạt**.
- **`INV-02` (Trưởng kho & Quản trị viên):** Gọi `GET /api/masterdata/locations/occupancy` xác định `binA1` (`WH01-ZA-A01-R01-S01-B01`), `binA2` (`WH01-ZA-A01-R01-S02-B02`), `binTight`, `binQua` (`ZONE_QUA`) và `binWh2` (`WH02`). Trạng thái: **Đạt**.
- **`INV-03` (Quản trị viên):** Tạo cặp SKU `p1` (hậu tố `-1`) và `p10` (hậu tố `-10`). Trạng thái: **Đạt**.
- **`INV-04` (Trưởng kho & Thủ kho):** Tạo đơn nhập và cất vào `binA1` đúng `4` đơn vị `p1` và `10` đơn vị `p10`. Trạng thái: **Đạt**.

#### `INV-05`: Xác minh API tồn kho trả đầy đủ thông tin bảo quản và trạng thái lô
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Cao
- **Trình tự thực hiện:** Gọi `GET /api/inventory?warehouseId=1` lọc theo `p10Id` tại `binA1`.
- **Kết quả mong đợi & thực tế:** Bản ghi trả về chứa `storageCondition == "AMBIENT"` và `batchStatus == "ACTIVE"`. Trạng thái: **Đạt**.

#### `INV-06`: Chặn Thủ kho thực hiện giữ hàng thủ công
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Nghiêm trọng (RBAC)
- **Trình tự thực hiện:** Gửi `POST /api/inventory/reserve` (`requestedQty = 1`) bằng tài khoản `operator01`.
- **Kết quả mong đợi & thực tế:** Bị chặn với mã **`403 Forbidden`**. Trạng thái: **Đạt**.

#### `INV-07`: Trưởng kho giữ hàng thủ công 3 đơn vị (`VIP-HOLD`)
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Cao
- **Trình tự thực hiện:** Gửi `POST /api/inventory/reserve` với `requestedQty = 3`, `referenceCode` dạng `VIP-HOLD-*`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, cập nhật `reservedQty = 3` và `availableQty = 7`. Trạng thái: **Đạt**.

#### `INV-08`: Chặn mở khóa thủ công vượt quá phần giữ thủ công để bảo vệ SO
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** Tạo tiếp một SO kiểm thử (`SO-M4GRD-*`) và chạy `allocate-fefo` để giữ thêm `2` đơn vị (tổng giữ chỗ gồm `3` thủ công và `2` của SO, tổng `reserved = 5`).
- **Trình tự thực hiện:** Gửi `POST /api/inventory/release` yêu cầu giải phóng **`4`** đơn vị.
- **Kết quả mong đợi & thực tế:** Do chỉ có `3` đơn vị được giữ thủ công nên yêu cầu giải phóng `4` bị từ chối với **`400 Bad Request`** nhằm bảo toàn `2` đơn vị đang giữ cho SO. Trạng thái: **Đạt**.

#### `INV-09`: Mở khóa đúng 3 đơn vị thủ công, giữ nguyên 2 đơn vị của SO
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Nghiêm trọng
- **Trình tự thực hiện:** Gửi `POST /api/inventory/release` với `requestedQty = 3`, `reason = "Release E2E"`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, tồn tại `binA1` cập nhật `reservedQty == 2` và `availableQty == 8`. Trạng thái: **Đạt**.

---

### 2.2. Cách ly lô (`QUARANTINE`) và Điều chuyển nội bộ (`INV-10` – `INV-20`)

#### `INV-10`: Chặn đưa lô vào cách ly khi còn hàng đang giữ chỗ (`reservedQty > 0`)
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** Lô `b10Id` đang có `reservedQty = 2` thuộc đơn xuất giữ chỗ.
- **Trình tự thực hiện:** Gửi `PUT /api/inventory/batches/{b10Id}/quarantine?reason=Bi+loi`.
- **Kết quả mong đợi & thực tế:** Bị từ chối **`400 Bad Request`**. Trạng thái: **Đạt**.

#### `INV-11`: Cách ly lô thành công sau khi đã hủy SO giữ chỗ
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Cao
- **Trình tự thực hiện:** Hủy đơn xuất giữ chỗ (`reserved = 0`), sau đó gọi `PUT /api/inventory/batches/{b10Id}/quarantine?reason=Kiem+dinh+bao+bi+M4`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, lô chuyển sang trạng thái `QUARANTINE`. Trạng thái: **Đạt**.

#### `INV-12`: Xác nhận tồn cách ly bị loại khỏi `availableQty` và lưu `quarantineReason`
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Nghiêm trọng
- **Trình tự thực hiện:** Gửi `GET /api/inventory?warehouseId=1` đọc lại thông tin lô `b10Id`.
- **Kết quả mong đợi & thực tế:** `availableQty == 0`, `unavailableQty == 10`, `batchStatus == "QUARANTINE"`, `quarantineReason == "Kiem dinh bao bi M4"`. Trạng thái: **Đạt**.

#### `INV-13`: Chặn chuyển ô kệ trùng vị trí nguồn và đích
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Cao
- **Trình tự thực hiện:** Gửi `POST /api/inventory/transfers` với `fromLocationId == binA1.id`, `toLocationId == binA1.id`.
- **Kết quả mong đợi & thực tế:** Bị từ chối **`400 Bad Request`**. Trạng thái: **Đạt**.

#### `INV-14`: Chặn chuyển ô kệ giữa hai chi nhánh kho khác nhau (`WH01 -> WH02`)
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Nghiêm trọng
- **Trình tự thực hiện:** Gửi `POST /api/inventory/transfers` với `fromLocationId = binA1.id` (`WH01`), `toLocationId = binWh2.id` (`WH02`).
- **Kết quả mong đợi & thực tế:** Bị từ chối **`400 Bad Request`**. Trạng thái: **Đạt**.

#### `INV-15`: Chặn chuyển hàng `QUARANTINE` vào phân khu thương mại `ZONE_A`
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Nghiêm trọng
- **Trình tự thực hiện:** Gửi `POST /api/inventory/transfers` chuyển `p10` đang ở trạng thái `QUARANTINE` sang `binA2` (`ZONE_A`).
- **Kết quả mong đợi & thực tế:** Bị từ chối **`400 Bad Request`**. Trạng thái: **Đạt**.

#### `INV-16`: Chuyển toàn bộ 10 đơn vị `QUARANTINE` sang ô cách ly `ZONE_QUA`
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Cao
- **Trình tự thực hiện:** Gửi `POST /api/inventory/transfers` chuyển `10` đơn vị `p10` từ `binA1` sang `binQua` (`ZONE_QUA`).
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, hệ thống sinh mã phiếu chuyển `transferCode`. Trạng thái: **Đạt**.

#### `INV-17`: Kiểm tra cân đối 2 chiều trên sổ cái `StockLedger` cho phiếu điều chuyển
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Nghiêm trọng
- **Trình tự thực hiện:** Gọi `GET /api/inventory/ledger/reference/{trfCode}`.
- **Kết quả mong đợi & thực tế:** Ghi nhận đúng `2` bút toán `TRANSFER` cân bằng: một dòng `-10` tại `binA1` và một dòng `+10` tại `binQua` kèm đơn vị `unit == "Hop"`. Trạng thái: **Đạt**.

#### `INV-18`: API danh sách điều chuyển lọc chính xác theo `warehouseId`
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Cao
- **Trình tự thực hiện:** Gọi `GET /api/inventory/transfers?warehouseId=1` và `?warehouseId=2`.
- **Kết quả mong đợi & thực tế:** Mã `trfCode` xuất hiện đúng `1` lần tại `WH01` và `0` lần tại `WH02`. Trạng thái: **Đạt**.

#### `INV-19`: Chặn chuyển ô kệ vượt sức chứa trọng lượng đích (`maxWeightKg`)
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Cao
- **Trình tự thực hiện:** Chuyển `1` đơn vị `p1` (`2 kg`) sang ô `binTight` (đang còn dư tải nhỏ hơn trọng lượng kiện hàng).
- **Kết quả mong đợi & thực tế:** Bị từ chối **`400 Bad Request`**. Trạng thái: **Đạt**.

#### `INV-20`: Chuyển hợp lệ `4` đơn vị `p1` từ `binA1` sang `binA2`
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Cao
- **Trình tự thực hiện:** Gửi `POST /api/inventory/transfers` (`from = binA1`, `to = binA2`, `quantity = 4`).
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, hoàn tất chuyển hàng sang `binA2`. Trạng thái: **Đạt**.

---

### 2.3. Kiểm kê mù (`Blind Count`), Khớp SKU chính xác và Kiểm soát tách nhiệm vụ SoD (`INV-21` – `INV-30`)

#### `INV-21`: Xem trước phạm vi kiểm kê khớp chính xác mã SKU (`*-1` không dính `*-10`)
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Nghiêm trọng
- **Trình tự thực hiện:** Gửi `POST /api/inventory/audit/preview` với `scopeType = "SKU"`, `scopeValue = sku1`.
- **Kết quả mong đợi & thực tế:** Trả về `totalLines == 1` và `sampleItems[0].sku == sku1`, không bị khớp nhầm sang mã `*-10`. Trạng thái: **Đạt**.

#### `INV-22`: Tạo phiếu kiểm kê mù (`Blind Count`) che hoàn toàn số liệu hệ thống
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Nghiêm trọng
- **Trình tự thực hiện:** Gửi `POST /api/inventory/audit` (`blindCount = true`, `requireRecount = true`, `assignedOperatorId = opId`).
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, danh sách có `1` dòng kiểm kê và **`items[0].systemQty == null`**. Trạng thái: **Đạt**.

#### `INV-23`: Ghi nhận kết quả đếm Vòng 1 (`countedQty = 3` so với tồn `4`)
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Cao
- **Tiền điều kiện:** Phiếu được gán `assignedOperatorId = operator01`, nhưng người trực tiếp thực hiện đếm Vòng 1 là `manager01`.
- **Trình tự thực hiện:** Gửi `POST /api/inventory/audit/{audId}/count` với `countedQty = 3`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, phiếu chuyển trạng thái **`COMPLETED`** và lưu vết `countedBy = manager01`. Trạng thái: **Đạt**.

#### `INV-24`: Thủ kho xem phiếu đã đếm xong vẫn bị ẩn số liệu hệ thống (`Blind Masking`)
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Nghiêm trọng (Bảo mật)
- **Trình tự thực hiện:** Gửi `GET /api/inventory/audit/{audId}` bằng tài khoản `operator01`.
- **Kết quả mong đợi & thực tế:** Hệ thống trả về `discrepanciesCount == 0`, `systemQty == null`, `differenceQty == null`. Trạng thái: **Đạt**.

#### `INV-25`: Chặn SoD — Người đã đếm Vòng 1 bị cấm tự phê duyệt điều chỉnh
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Nghiêm trọng (Bảo mật)
- **Tiền điều kiện:** Mặc dù `assignedOperatorId` là tài khoản khác, người trực tiếp đếm (`countedBy`) ở Vòng 1 chính là `manager01`.
- **Trình tự thực hiện:** Gửi `PUT /api/inventory/audit/{audId}/reconcile` bằng tài khoản `manager01`.
- **Kết quả mong đợi & thực tế:** Vi phạm nguyên tắc Separation of Duties (`countedBy`) nên bị chặn **`400 Bad Request`**. Trạng thái: **Đạt**.

#### `INV-26`: Quản trị viên độc lập phê duyệt điều chỉnh kiểm kê (`ADJ-AUD-*`)
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** Tài khoản `admin` không tham gia đếm Vòng 1 hoặc Vòng 2 trên phiếu `audId`.
- **Trình tự thực hiện:** Gửi `PUT /api/inventory/audit/{audId}/reconcile` bằng tài khoản `admin`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, `status == "APPROVED"`, sinh mã điều chỉnh `adjustmentCode` dạng `ADJ-AUD-*`. Trạng thái: **Đạt**.

#### `INV-27`: Chặn phê duyệt điều chỉnh lặp lại lần thứ 2 trên cùng phiếu
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Cao
- **Trình tự thực hiện:** Gọi lại `PUT /api/inventory/audit/{audId}/reconcile`.
- **Kết quả mong đợi & thực tế:** Trạng thái đã là `APPROVED` nên bị từ chối với **`400 Bad Request`**. Trạng thái: **Đạt**.

#### `INV-28`: Kiểm tra sổ cái `ADJUSTMENT` ghi nhận đúng chênh lệch `-1` và số dư mới `3`
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Nghiêm trọng
- **Trình tự thực hiện:** Gọi `GET /api/inventory/ledger?warehouseId=1&productId={p1Id}&transactionType=ADJUSTMENT`.
- **Kết quả mong đợi & thực tế:** Có đúng `1` dòng với `qtyChange == -1` và `balanceAfter == 3`. Trạng thái: **Đạt**.

#### `INV-29` & `INV-30`: Dọn sạch tồn kho kiểm thử (`3` đơn vị `p1` qua SO và `10` đơn vị `p10` qua RTV)
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Trung bình
- **Trình tự thực hiện:** Xuất SO `3` đơn vị `p1` và xuất RTV `10` đơn vị `p10` (`dispatch`), sau đó xóa mềm 2 SKU kiểm thử.
- **Kết quả mong đợi & thực tế:** Cả 2 đơn đều đạt trạng thái `DISPATCHED`, trả sạch tồn kiểm thử về `0`. Trạng thái: **Đạt**.

---

## 3. Kiểm thử đơn vị và đồng thời Backend (`9` trường hợp)

### 3.1. Kiểm thử truy cập đồng thời (`1` trường hợp)
- **`CT-INV-01` (`InventoryLockingTest.testConcurrentReservation`):** Khởi tạo `onHand = 10, reserved = 0` trong MySQL thực tế; dùng `CountDownLatch(20)` cùng `ExecutorService(20)` cho 20 luồng gọi `reserveStock(..., 1)` đồng thời qua khóa bi quan (`SELECT ... FOR UPDATE`). Kết quả thu được đúng **`10` luồng thành công**, **`10` luồng thất bại**, tồn cuối giữ ở mức `reserved = 10, available = 0` (không bao giờ âm kho). Trạng thái: **Đạt**.

### 3.2. `InventoryLockServiceUnitTest` (`3` trường hợp)
- **`UT-INV-01` (`testReserveStock_Success`):** `onHand = 20, reserved = 5`, giữ thêm `5` → `reserved = 10, available = 10`, gọi `save()` 1 lần. Trạng thái: **Đạt**.
- **`UT-INV-02` (`testReserveStock_InsufficientStock`):** `onHand = 10, reserved = 8` (còn 2 khả dụng), yêu cầu giữ `10` → ném `INSUFFICIENT_STOCK`, không gọi `save()`. Trạng thái: **Đạt**.
- **`UT-INV-03` (`testReserveStock_NotFound`):** Không tìm thấy bản ghi tồn tại `(999, 999, 999)` → ném `ErrorCode.NOT_FOUND`. Trạng thái: **Đạt**.

### 3.3. `BusinessLogicRegressionUnitTest` (`5` trường hợp nhóm Inventory/Audit)
- **`UT-INV-04` (`warehouseStockExcludesZoneQuaFromCommercialAvailable`):** Lô `ACTIVE` chứa `15` đơn vị nằm tại `ZONE_QUA` → `onHandQty = 15, availableQty = 0, unavailableQty = 15, rtvEligibleQty = 15`. Trạng thái: **Đạt**.
- **`UT-INV-05` (`blindCountHidesSystemQtyFromOperatorBeforeApproval`):** Khi `isOperatorOnly() == true` và phiếu `IN_PROGRESS` (`blindCount = true`), DTO trả `discrepanciesCount = 0, systemQty = null, differenceQty = null, status = "COUNTED"`. Trạng thái: **Đạt**.
- **`UT-INV-06` (`blindCountBroadcastHidesDiffAndReconcileEnforcesRecounterSoD`):** Thông báo `AUDIT_DISCREPANCY` mang cờ `blindProtected = true` và nội dung không chứa số chênh lệch `-8`; `reconcileAudit` chặn người thực hiện `recountedBy` tự phê duyệt (`"Separation of Duties"`). Trạng thái: **Đạt**.
- **`UT-INV-07` (`auditRoundOneCountedByEnforcesSoDAndExactScope`):** `previewScope` với `SKU-10` trả `totalLines = 1` không dính `SKU-1`; `reconcileAudit` chặn người đếm Vòng 1 (`countedBy`) dù `assignedOperatorId` là người dùng khác (`99L`). Trạng thái: **Đạt**.
- **`UT-INV-08` (`quarantineBatchBlocksReservedStockAndPersistsReason`):** Chặn cách ly khi `reservedQty = 4`; khi `reservedQty = 0`, cập nhật `status = "QUARANTINE"` và lưu lý do vào `batch.notes`. Trạng thái: **Đạt**.

---

## 4. Minh chứng kiểm thử giao diện trực tiếp trên Chrome (`1440x900`)

<a id="hinh-51"></a>
**Hình 5.1.** Toàn cảnh màn hình Tồn Kho & Thẻ Kho (`/inventory`) dưới quyền Trưởng kho (`manager01`): 4 thẻ KPI (`Tổng tồn vật lý`, `Đang giữ cho đơn`, `Khóa xuất & cách ly`, `Tồn khả dụng xuất`) và bảng tồn kho chi tiết theo lô/vị trí/HSD.
![Tồn kho và thẻ kho Manager](./screenshots/group05/01_inventory_balance_manager.png)

<a id="hinh-52"></a>
**Hình 5.2.** Kết quả giữ hàng thủ công `2 Hộp` (`SKU-MILK-100`, `BATCH-MILK-26A`, `VIP-HOLD-QA`): cột `Đang giữ chỗ` tăng lên `2 Hộp`, cột `Khả dụng` giảm còn `78 Hộp` và mở nút `Nhả Giữ` để giải phóng khi cần.
![Giữ hàng và nhả giữ thủ công](./screenshots/group05/02_inventory_reserve_manual.png)

<a id="hinh-53"></a>
**Hình 5.3.** Hộp thoại Điều chuyển ô kệ nội bộ (`StockTransferModal`): chọn chuyển `1 Túi` `SKU-OMO-MATIC` từ `WH01-ZA-A01-R02-S01-B03` sang `WH01-ZA-A01-R01-S01-B01` cùng phân khu `ZONE_A` kèm kiểm tra tải trọng.
![Điều chuyển ô kệ nội bộ](./screenshots/group05/03_inventory_transfer_modal.png)

<a id="hinh-54"></a>
**Hình 5.4.** Sổ cái Thẻ Kho chi tiết cho mã điều chuyển `TRF-566772-EC66`: hiển thị đầy đủ 2 bút toán đối ứng `TRANSFER` (`-1` từ `60 -> 59` ở ô nguồn và `+1` từ `0 -> 1` ở ô đích) trong cùng giao dịch ACID.
![Sổ cái thẻ kho 2 chiều Transfer](./screenshots/group05/04_inventory_stock_ledger_modal.png)

<a id="hinh-55"></a>
**Hình 5.5.** Tab Thẻ Kho Xuất Nhập (`StockLedger`) hiển thị lịch sử 100 bút toán biến động tồn kho bất biến (`INBOUND`, `OUTBOUND`, `TRANSFER`, `ADJUSTMENT`).
![Tab Thẻ Kho Xuất Nhập](./screenshots/group05/05_inventory_ledger_alerts_tab.png)

<a id="hinh-56"></a>
**Hình 5.6.** Toàn cảnh màn hình Quản lý Kiểm Kê Kho Hàng (`/audit`) với thống kê các đợt kiểm kê theo trạng thái `IN_PROGRESS`, `COMPLETED`, `APPROVED`.
![Danh sách đợt kiểm kê kho](./screenshots/group05/06_audit_sessions_dashboard.png)

<a id="hinh-57"></a>
**Hình 5.7.** Hộp thoại Tạo Đợt Kiểm Kê Mới (`CreateAuditSessionModal`) với phạm vi `ZONE_A`, xem trước chính xác số ô kệ/SKU/dòng và bật chế độ `Kiểm kê mù (Blind Count)`.
![Tạo đợt kiểm kê mù](./screenshots/group05/07_create_blind_audit_modal.png)

<a id="hinh-58"></a>
**Hình 5.8.** Cổng PDA Thủ kho (`/operator`) — Tab `Kiểm Kê Kho`: ẩn hoàn toàn số lượng hệ thống (`Blind Masking`) và hiển thị rõ Mã lô (`BATCH-S24-01`, `BATCH-OMO-01`) cùng HSD để Thủ kho đếm chính xác từng lô trong cùng ô kệ.
![Cổng PDA Thủ kho Tab Kiểm Kê Mù](./screenshots/group05/08_operator_pda_blind_count_tab.png)

<a id="hinh-59"></a>
**Hình 5.9.** Cổng PDA Thủ kho (`/operator`) — Tab `Điều Chuyển Kệ`: giao diện quét mã vạch ô nguồn/đích hỗ trợ điều chuyển hàng nhanh ngay tại hiện trường.
![Cổng PDA Thủ kho Tab Điều Chuyển Kệ](./screenshots/group05/09_operator_pda_transfer_tab.png)

<a id="hinh-510"></a>
**Hình 5.10.** Màn hình Đối soát & Phê duyệt Kiểm kê (`AuditDiscrepancyModal`) dưới tài khoản Quản trị viên độc lập (`admin`): hiển thị đầy đủ cột `Tồn sổ sách`, `Thực tế đếm`, `Chênh lệch` và nút `Duyệt Cân Đối Kho & Ghi Sổ Cái` tuân thủ nguyên tắc SoD.
![Đối soát và phê duyệt kiểm kê độc lập SoD](./screenshots/group05/10_admin_audit_discrepancy_reconcile.png)
