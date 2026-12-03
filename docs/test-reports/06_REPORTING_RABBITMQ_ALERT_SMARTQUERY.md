# BÁO CÁO KIỂM THỬ NHÓM 06: BÁO CÁO BẤT ĐỒNG BỘ QUA RABBITMQ, THÔNG BÁO BẢO MẬT VÀ TRUY VẤN SMARTQUERY AST

- **Kịch bản kiểm thử API tích hợp:** [module5_live_reporting_ai_e2e.ps1](../../scripts/e2e/module5_live_reporting_ai_e2e.ps1) (`16/16` trường hợp kiểm thử đạt yêu cầu)
- **Kiểm thử đơn vị Backend (Java):**
  - [SqlAstSanitizerUnitTest.java](../../backend/src/test/java/com/wms/unit/SqlAstSanitizerUnitTest.java) (`9/9` trường hợp đạt yêu cầu)
  - [BusinessLogicRegressionUnitTest.java](../../backend/src/test/java/com/wms/unit/BusinessLogicRegressionUnitTest.java) (`3/3` trường hợp đạt yêu cầu)
- **Kiểm thử giao diện trực tiếp trên trình duyệt Chrome (`1440x900`):** `08` ảnh chụp màn hình minh chứng tại [screenshots/group06/](./screenshots/group06/)
- **Môi trường và dữ liệu kiểm thử:**
  - Hệ thống RabbitMQ (`wms-rabbitmq`), cơ sở dữ liệu MySQL (`wms_db` với các view `v_stock_summary`, `v_expiring_batches`), và dịch vụ `wms-backend` đang vận hành.
  - Mọi `ReportJob` phát sinh trong kịch bản đều được dọn dẹp sau khi kết thúc kiểm thử.

---

## 1. Bảng tổng hợp kết quả kiểm thử (`16` trường hợp tích hợp, `12` kiểm thử đơn vị)

| TT | Mã TC | Nội dung kiểm thử | Vai trò thực hiện | Mức độ | Kết quả | Minh chứng UI |
| :---: | :--- | :--- | :--- | :---: | :---: | :---: |
| 1 | `RPT-01` | Đăng nhập 3 vai trò Admin, Manager, Operator | Quản trị viên, Trưởng kho, Thủ kho | Nghiêm trọng | **Đạt** | [Hình 6.1](#hinh-61-giao-dien-tong-quan-bao-cao--thong-ke-va-hang-doi-xuat-excel) |
| 2 | `RPT-02` | Chặn Thủ kho tạo yêu cầu xuất báo cáo Excel (`403`) | Thủ kho `WH01` (`operator01`) | Nghiêm trọng | **Đạt** | [Hình 6.8](#hinh-68-rbac-chan-thu-kho-truy-cap-bao-cao-va-chuyen-huong-ve-cong-operator) |
| 3 | `RPT-03` | Chặn Thủ kho xem danh sách tác vụ báo cáo (`403`) | Thủ kho `WH01` (`operator01`) | Nghiêm trọng | **Đạt** | [Hình 6.8](#hinh-68-rbac-chan-thu-kho-truy-cap-bao-cao-va-chuyen-huong-ve-cong-operator) |
| 4 | `RPT-04` | Trưởng kho đẩy yêu cầu xuất `.xlsx` vào hàng đợi RabbitMQ | Trưởng kho `WH01` (`manager01`) | Cao | **Đạt** | [Hình 6.2](#hinh-62-tac-vu-xuat-bao-cao-qua-rabbitmq-hoan-tat-completed) |
| 5 | `RPT-05` | Tác vụ hoàn tất lưu đúng phạm vi `reportMonth` và `warehouseId` | Consumer / Trưởng kho | Cao | **Đạt** | [Hình 6.2](#hinh-62-tac-vu-xuat-bao-cao-qua-rabbitmq-hoan-tat-completed) |
| 6 | `RPT-06` | RabbitMQ Consumer chuyển tác vụ sang trạng thái `COMPLETED` | RabbitMQ Consumer | Cao | **Đạt** | [Hình 6.2](#hinh-62-tac-vu-xuat-bao-cao-qua-rabbitmq-hoan-tat-completed) |
| 7 | `RPT-07` | Chặn Trưởng kho tải hoặc xóa tác vụ báo cáo do Admin tạo (`403`) | Quản trị viên / Trưởng kho | Nghiêm trọng | **Đạt** | [Hình 6.1](#hinh-61-giao-dien-tong-quan-bao-cao--thong-ke-va-hang-doi-xuat-excel) |
| 8 | `RPT-08` | Tải tệp `.xlsx` hợp lệ và kiểm tra `0` tệp tạm sót lại trong `/tmp` | Trưởng kho & Container | Cao | **Đạt** | [Hình 6.2](#hinh-62-tac-vu-xuat-bao-cao-qua-rabbitmq-hoan-tat-completed) |
| 9 | `RPT-09` | Chặn Thủ kho gọi endpoint phát thông báo thử nghiệm (`403`) | Thủ kho `WH01` (`operator01`) | Cao | **Đạt** | [Hình 6.7](#hinh-67-thu-kho-khong-nhin-thay-canh-bao-blind-count-bao-mat) |
| 10 | `RPT-10` | Trưởng kho phát thông báo đánh dấu `blindProtected = true` | Trưởng kho `WH01` (`manager01`) | Cao | **Đạt** | [Hình 6.3](#hinh-63-hop-thoai-thong-bao-thoi-gian-thuc-tren-thanh-dieu-huong) |
| 11 | `RPT-11` | Thông báo `blindProtected` hiển thị với Trưởng kho (`1`), ẩn khỏi Thủ kho (`0`) | Trưởng kho / Thủ kho | Nghiêm trọng | **Đạt** | [Hình 6.3](#hinh-63-hop-thoai-thong-bao-thoi-gian-thuc-tren-thanh-dieu-huong), [Hình 6.7](#hinh-67-thu-kho-khong-nhin-thay-canh-bao-blind-count-bao-mat) |
| 12 | `RPT-12` | Đánh dấu đã đọc tất cả thông báo (`read-all`) → `unreadCount = 0` | Trưởng kho `WH01` (`manager01`) | Trung bình | **Đạt** | [Hình 6.3](#hinh-63-hop-thoai-thong-bao-thoi-gian-thuc-tren-thanh-dieu-huong) |
| 13 | `RPT-13` | Chặn Thủ kho truy cập `/smartquery/sanitize-sql` và `/chat` (`403`) | Thủ kho `WH01` (`operator01`) | Nghiêm trọng | **Đạt** | [Hình 6.8](#hinh-68-rbac-chan-thu-kho-truy-cap-bao-cao-va-chuyen-huong-ve-cong-operator) |
| 14 | `RPT-14` | SmartQuery AST chặn truy vấn `UNION` và bảng nhạy cảm `wms_user` | Quản trị viên & Trưởng kho | Nghiêm trọng | **Đạt** | [Hình 6.4](#hinh-64-khong-gian-tro-ly-kora-ai-va-bo-chon-pham-vi-kho) |
| 15 | `RPT-15` | SQL hợp lệ của Trưởng kho tự gắn `warehouse_code = 'WH01'` và `LIMIT 50` | Trưởng kho `WH01` (`manager01`) | Nghiêm trọng | **Đạt** | [Hình 6.5](#hinh-65-ket-qua-chan-doan-du-lieu-thuc-te-tu-kora-ai) |
| 16 | `RPT-16` | View `v_stock_summary` trong MySQL loại trừ `ZONE_QUA` | Hệ thống / Lược đồ MySQL | Nghiêm trọng | **Đạt** | [Hình 6.5](#hinh-65-ket-qua-chan-doan-du-lieu-thuc-te-tu-kora-ai), [Hình 6.6](#hinh-66-ngan-tro-ly-kora-ai-noi-tren-man-hinh-bao-cao) |

---

## 2. Đặc tả chi tiết kịch bản kiểm thử

### 2.1. Xuất báo cáo Excel bất đồng bộ qua RabbitMQ (`RPT-01` – `RPT-08`)

#### `RPT-01`: Đăng nhập 3 vai trò hệ thống
- **Vai trò thực hiện:** Quản trị viên (`admin`), Trưởng kho (`manager01`), Thủ kho (`operator01`) | **Mức độ:** Nghiêm trọng
- **Trình tự thực hiện:** Gọi `POST /api/auth/login` lần lượt cho 3 tài khoản mặc định.
- **Kết quả mong đợi & thực tế:** Cả 3 tài khoản đều đăng nhập thành công (`200 OK`) và nhận được JWT tương ứng. Trạng thái: **Đạt**.

#### `RPT-02`: Chặn Thủ kho gửi yêu cầu tạo báo cáo Excel
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Nghiêm trọng (RBAC)
- **Trình tự thực hiện:** Gửi `POST /api/reports/export` (`reportType = "RPT-LEDGER"`, `month = "2026-10"`, `warehouseId = 1`).
- **Kết quả mong đợi & thực tế:** Bị chặn với mã **`403 Forbidden`**. Trạng thái: **Đạt**.

#### `RPT-03`: Chặn Thủ kho xem lịch sử các tác vụ báo cáo
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Nghiêm trọng (RBAC)
- **Trình tự thực hiện:** Gửi `GET /api/reports/jobs` bằng tài khoản `operator01`.
- **Kết quả mong đợi & thực tế:** Bị chặn với mã **`403 Forbidden`**. Trạng thái: **Đạt**.

#### `RPT-04`: Trưởng kho đẩy tác vụ xuất báo cáo vào hàng đợi RabbitMQ
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Cao
- **Trình tự thực hiện:** Gửi `POST /api/reports/export` với `reportType = "TRANSACTIONS"`, `month = "2026-10"`, `warehouseId = 1`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK` kèm `data.jobId` (UUID) để consumer tiếp nhận và xử lý bất đồng bộ. Trạng thái: **Đạt**.

#### `RPT-05` & `RPT-06`: Consumer hoàn tất tác vụ và lưu đúng phạm vi `reportMonth` / `warehouseId`
- **Vai trò thực hiện:** RabbitMQ Consumer / Trưởng kho `WH01` | **Mức độ:** Cao
- **Trình tự thực hiện:**
  1. Truy vấn định kỳ `GET /api/reports/jobs?month=2026-12` (tối đa `15 x 600 ms`) để theo dõi `jobId`.
  2. Kiểm tra `status`, `reportMonth` và `warehouseId` của bản ghi sau khi hoàn tất.
- **Kết quả mong đợi & thực tế:** Consumer chuyển `status == "COMPLETED"` (`RPT-06`), đồng thời lưu chính xác `reportMonth == "2026-10"` và `warehouseId == 1` (`RPT-05`). Trạng thái: **Đạt**.

#### `RPT-07`: Chặn truy cập chéo khi tải và xóa tác vụ báo cáo giữa các người dùng
- **Vai trò thực hiện:** Quản trị viên tạo tác vụ; Trưởng kho `WH01` thực hiện truy cập trái phép | **Mức độ:** Nghiêm trọng (Bảo mật)
- **Tiền điều kiện:** Quản trị viên tạo tác vụ `admJobId` (`RPT-SLOTTING`, `warehouseId = 1`).
- **Trình tự thực hiện:**
  1. Trưởng kho gọi `GET /api/reports/jobs/{admJobId}/download`.
  2. Trưởng kho gọi `DELETE /api/reports/jobs/{admJobId}`.
- **Kết quả mong đợi & thực tế:** Cả hai thao tác tải và xóa tác vụ của người khác đều bị chặn với mã **`403 Forbidden`**. Trạng thái: **Đạt**.

#### `RPT-08`: Tải tệp `.xlsx` hợp lệ và không sót tệp tạm trên container
- **Vai trò thực hiện:** Trưởng kho `WH01` và Container `wms-backend` | **Mức độ:** Cao
- **Trình tự thực hiện:**
  1. Trưởng kho tải `GET /api/reports/jobs/{mgrJobId}/download` ra tệp cục bộ và kiểm tra dung lượng.
  2. Kiểm tra trên container `wms-backend` qua lệnh: `ls /tmp/wms_*.xlsx 2>/dev/null | wc -l`.
- **Kết quả mong đợi & thực tế:** Tệp tải về đạt `3,597 bytes` (`> 2,000 bytes`, đúng định dạng OpenXML `.xlsx`) và có đúng **`0`** tệp tạm còn sót trong `/tmp`. Trạng thái: **Đạt**.

---

### 2.2. Bảo mật thông báo kiểm kê mù và An toàn SmartQuery AST (`RPT-09` – `RPT-16`)

#### `RPT-09`: Chặn Thủ kho phát thông báo thử nghiệm `/notifications/test`
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Cao (RBAC)
- **Trình tự thực hiện:** Gửi `POST /api/notifications/test` bằng tài khoản `operator01`.
- **Kết quả mong đợi & thực tế:** Bị chặn với mã **`403 Forbidden`**. Trạng thái: **Đạt**.

#### `RPT-10`: Trưởng kho phát thông báo gắn cờ bảo mật kiểm kê mù (`blindProtected = true`)
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Cao
- **Trình tự thực hiện:** Gửi `POST /api/notifications/test` (`type = "AUDIT_DISCREPANCY"`, `warehouseId = 1`, `blindProtected = true`, `title` dạng `SecretBlind-*`).
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, thông báo được tạo thành công. Trạng thái: **Đạt**.

#### `RPT-11`: Cách ly thông báo `blindProtected` — Trưởng kho thấy (`1`), Thủ kho bị ẩn (`0`)
- **Vai trò thực hiện:** Trưởng kho `WH01` và Thủ kho `WH01` | **Mức độ:** Nghiêm trọng (Bảo mật)
- **Tiền điều kiện:** Thông báo kiểm thử ở `RPT-10` vừa được phát.
- **Trình tự thực hiện:** Cả hai tài khoản `manager01` và `operator01` gọi `GET /api/notifications/recent` rồi lọc theo tiêu đề thông báo `SecretBlind-*`.
- **Kết quả mong đợi & thực tế:** Tài khoản Trưởng kho nhận được **`1`** thông báo; tài khoản Thủ kho nhận được **`0`** thông báo (tránh lộ chênh lệch kiểm kê mù qua SSE hoặc hộp thư thông báo). Trạng thái: **Đạt**.

#### `RPT-12`: Đánh dấu đã đọc tất cả thông báo cho Trưởng kho
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Trung bình
- **Trình tự thực hiện:** Gọi `PUT /api/notifications/read-all`, sau đó gọi `GET /api/notifications/unread-count`.
- **Kết quả mong đợi & thực tế:** Số lượng chưa đọc cập nhật về `unreadCount == 0`. Trạng thái: **Đạt**.

#### `RPT-13`: Chặn Thủ kho sử dụng các endpoint SmartQuery AI và SQL Sanitizer
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Nghiêm trọng (RBAC)
- **Trình tự thực hiện:** Gửi yêu cầu tới `POST /api/smartquery/sanitize-sql` và `POST /api/smartquery/chat` bằng tài khoản `operator01`.
- **Kết quả mong đợi & thực tế:** Cả 2 endpoint đều trả về **`403 Forbidden`**. Trạng thái: **Đạt**.

#### `RPT-14`: Bộ phân tích AST chặn truy vấn `UNION` và bảng nhạy cảm `wms_user`
- **Vai trò thực hiện:** Quản trị viên (`UNION`) và Trưởng kho (`wms_user`) | **Mức độ:** Nghiêm trọng (Bảo mật)
- **Trình tự thực hiện:**
  1. Quản trị viên gửi câu `SELECT sku FROM v_stock_summary UNION SELECT batch_number FROM v_expiring_batches`.
  2. Trưởng kho gửi câu `SELECT username, password_hash FROM wms_user LIMIT 10`.
- **Kết quả mong đợi & thực tế:** Bộ phân tích JSqlParser AST chặn cả hai truy vấn với mã **`403 Forbidden`**. Trạng thái: **Đạt**.

#### `RPT-15`: Truy vấn view hợp lệ của Trưởng kho tự động khóa phạm vi `WH01` và ép `LIMIT 50`
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Nghiêm trọng (Bảo mật)
- **Trình tự thực hiện:** Gửi `POST /api/smartquery/sanitize-sql` với `{"sql": "SELECT sku, available_qty FROM v_stock_summary"}`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, chuỗi `sanitizedSql` chứa đồng thời điều kiện `warehouse_code = 'WH01'` và `LIMIT 50`. Trạng thái: **Đạt**.

#### `RPT-16`: Kiểm tra định nghĩa DDL của view `v_stock_summary` trong MySQL
- **Vai trò thực hiện:** Hệ thống / Lược đồ MySQL | **Mức độ:** Nghiêm trọng
- **Trình tự thực hiện:** Thực thi `SHOW CREATE VIEW v_stock_summary;` trực tiếp trên `wms_db`.
- **Kết quả mong đợi & thực tế:** Biểu thức DDL có điều kiện lọc loại trừ `QUA` (`NOT LIKE '%QUA%'`), đảm bảo SmartQuery AI không tính tồn kho cách ly `ZONE_QUA` vào `available_qty`. Trạng thái: **Đạt**.

---

## 3. Kiểm thử đơn vị Backend (`12` trường hợp)

### 3.1. `SqlAstSanitizerUnitTest` (`9` trường hợp)
- **`UT-RPT-01` (`testSanitize_EnforcesLimit50`):** `SELECT sku, product_name, available_qty FROM v_stock_summary WHERE available_qty > 0` → tự động chèn `LIMIT 50`. Trạng thái: **Đạt**.
- **`UT-RPT-02` (`testSanitize_PreservesExistingLimit`):** Truy vấn đã có `LIMIT 10` → giữ nguyên `LIMIT 10`, không ghi đè thành `50`. Trạng thái: **Đạt**.
- **`UT-RPT-03` (`testSanitize_BlocksDropTable`):** `DROP TABLE wms_inventory;` → ném `ErrorCode.FORBIDDEN`. Trạng thái: **Đạt**.
- **`UT-RPT-04` (`testSanitize_BlocksDelete`):** `DELETE FROM wms_user WHERE id = 1` → ném `ErrorCode.FORBIDDEN`. Trạng thái: **Đạt**.
- **`UT-RPT-05` (`testSanitize_BlocksUpdate`):** `UPDATE wms_inventory SET on_hand_qty = 99999...` → ném `ErrorCode.FORBIDDEN`. Trạng thái: **Đạt**.
- **`UT-RPT-06` (`testSanitize_BlocksInsert`):** `INSERT INTO wms_role ...` → ném `ErrorCode.FORBIDDEN`. Trạng thái: **Đạt**.
- **`UT-RPT-07` (`testSanitize_ThrowsOnEmpty`):** Chuỗi rỗng `""` hoặc `null` → ném `ErrorCode.BAD_REQUEST`. Trạng thái: **Đạt**.
- **`UT-RPT-08` (`testSanitize_ThrowsOnSyntaxError`):** Cú pháp SQL lỗi `"SELECT FROM WHERE ..."` → ném `ErrorCode.BAD_REQUEST`. Trạng thái: **Đạt**.
- **`UT-RPT-09` (`testSanitize_BlocksSetOperations`):** Truy vấn `UNION` gọi trực tiếp `sanitizeAndValidateTables` → ném `ErrorCode.FORBIDDEN`. Trạng thái: **Đạt**.

### 3.2. `BusinessLogicRegressionUnitTest` (`3` trường hợp nhóm Reporting & AI)
- **`UT-RPT-10` (`reportTaskConsumerTransitionsJobToCompleted`):** `normalizeReportName` chuẩn hóa `TRANSACTIONS -> RPT-LEDGER`, `inbound -> RPT-INBOUND`; `consumeReportTask` chuyển tác vụ `QUEUED -> COMPLETED`, ghi `completedAt` và xóa tệp tạm. Trạng thái: **Đạt**.
- **`UT-RPT-11` (`sqlSanitizerBlocksSensitiveTablesAndScopesWarehouse`):** Chặn `wms_user` và `UNION`, hạ trần `LIMIT 999 -> LIMIT 100`, đồng thời bọc ngoặc biểu thức `OR` thành `(sku = 'A' OR sku = 'B') AND warehouse_code = 'WH02'` trước khi gắn điều kiện phạm vi kho. Trạng thái: **Đạt**.
- **`UT-RPT-12` (`diagnosticToolsExcludesZoneQuaFromAvailableQty`):** `WmsDiagnosticTools.getSkuStockBreakdown("WH01", "SKU-QUA-AI", 5)` đối với lô `ACTIVE` nằm ở `ZONE_QUA` trả về `onHandQty = 12, availableQty = 0, unavailableQty = 12`, nhất quán với `WarehouseStockService`. Trạng thái: **Đạt**.

---

## 4. Minh chứng kiểm thử giao diện trực tiếp (Chrome 1440×900)

### 4.1. Giao diện tổng quan Báo cáo & Thống kê và hàng đợi xuất Excel
<a id="hinh-61-giao-dien-tong-quan-bao-cao--thong-ke-va-hang-doi-xuat-excel"></a>
![Hình 6.1: Giao diện tổng quan Báo cáo & Thống kê và hàng đợi xuất Excel](./screenshots/group06/01_reports_overview.png)
*Hình 6.1: Trang `/reports` của Trưởng kho `WH01` hiển thị đầy đủ các mẫu báo cáo vận hành (`RPT-LEDGER`, `RPT-EXPIRY`, `RPT-SLOTTING`, `RPT-FULFILLMENT`, `RPT-INBOUND`) cùng chỉ số `ĐÃ HOÀN TẤT: 10`, `ĐANG XỬ LÝ: 0` (không tính nhầm job `FAILED` là đang xử lý).*

### 4.2. Tác vụ xuất báo cáo qua RabbitMQ hoàn tất (`COMPLETED`)
<a id="hinh-62-tac-vu-xuat-bao-cao-qua-rabbitmq-hoan-tat-completed"></a>
![Hình 6.2: Tác vụ xuất báo cáo qua RabbitMQ hoàn tất (COMPLETED)](./screenshots/group06/02_reports_rabbitmq_completed.png)
*Hình 6.2: Sau khi bấm `Xuất Ngầm`, tác vụ `Cân đối tồn & hạn dùng FEFO/FIFO` được RabbitMQ Consumer xử lý thành công sang `COMPLETED` (`Sẵn Sàng Tải Về`), chỉ số `ĐÃ HOÀN TẤT` tăng lên `11`.*

### 4.3. Hộp thoại thông báo thời gian thực trên thanh điều hướng
<a id="hinh-63-hop-thoai-thong-bao-thoi-gian-thuc-tren-thanh-dieu-huong"></a>
![Hình 6.3: Hộp thoại thông báo thời gian thực trên thanh điều hướng](./screenshots/group06/03_notification_bell_dropdown.png)
*Hình 6.3: Chuông thông báo của Trưởng kho hiển thị đầy đủ thông báo vận hành và thông báo đánh dấu `blindProtected = true` (`SecretBlind-...`), trong khi kết nối SSE duy trì ổn định không bị ngắt khi chuyển trang.*

### 4.4. Không gian trợ lý Kora AI và bộ chọn phạm vi kho
<a id="hinh-64-khong-gian-tro-ly-kora-ai-va-bo-chon-pham-vi-kho"></a>
![Hình 6.4: Không gian trợ lý Kora AI và bộ chọn phạm vi kho](./screenshots/group06/04_kora_ai_workspace.png)
*Hình 6.4: Trang `/smartquery` với bộ chọn kho hiển thị đúng mã `WH01`, `WH04` đồng bộ hai chiều với Header, kèm các gợi ý truy vấn chẩn đoán nhanh.*

### 4.5. Kết quả chẩn đoán dữ liệu thực tế từ Kora AI
<a id="hinh-65-ket-qua-chan-doan-du-lieu-thuc-te-tu-kora-ai"></a>
![Hình 6.5: Kết quả chẩn đoán dữ liệu thực tế từ Kora AI](./screenshots/group06/05_kora_ai_response.png)
*Hình 6.5: Kora AI phản hồi dữ liệu lô hàng sắp hết hạn trong 30 ngày tại `WH01` (`SKU-YOGURT-04`, `SKU-MILK-100`) kèm huy hiệu `Đã xác thực` và nút `Xuất CSV`.*

### 4.6. Ngăn trợ lý Kora AI nổi trên màn hình Báo cáo
<a id="hinh-66-ngan-tro-ly-kora-ai-noi-tren-man-hinh-bao-cao"></a>
![Hình 6.6: Ngăn trợ lý Kora AI nổi trên màn hình Báo cáo](./screenshots/group06/06_kora_ai_drawer.png)
*Hình 6.6: Ngăn kéo `GeminiAssistantDrawer` mở mượt mà ngay trên màn hình `/reports`, hiển thị ngữ cảnh kho `WH01` hiện tại và giới hạn nhập liệu an toàn (`maxLength = 1000`).*

### 4.7. Thủ kho không nhìn thấy cảnh báo Blind Count bảo mật
<a id="hinh-67-thu-kho-khong-nhin-thay-canh-bao-blind-count-bao-mat"></a>
![Hình 6.7: Thủ kho không nhìn thấy cảnh báo Blind Count bảo mật](./screenshots/group06/07_operator_notifications.png)
*Hình 6.7: Cổng Thủ kho (`operator01`) tại `/operator` tách biệt hoàn toàn với thông báo chênh lệch kiểm kê mù (`blindProtected`) và không lộ dữ liệu quản trị.*

### 4.8. RBAC chặn Thủ kho truy cập Báo cáo và chuyển hướng về cổng Operator
<a id="hinh-68-rbac-chan-thu-kho-truy-cap-bao-cao-va-chuyen-huong-ve-cong-operator"></a>
![Hình 6.8: RBAC chặn Thủ kho truy cập Báo cáo và chuyển hướng về cổng Operator](./screenshots/group06/08_operator_rbac_redirect.png)
*Hình 6.8: Khi `operator01` truy cập trực tiếp `/reports`, cơ chế bảo vệ tuyến đường RBAC tự động chặn và điều hướng an toàn về `/operator`.*
