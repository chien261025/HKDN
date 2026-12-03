# LỘ TRÌNH PHÁT TRIỂN & ĐỐI CHIẾU TRIỂN KHAI DỰ ÁN SMART WMS

> **Hệ thống:** Hệ Thống Quản Lý Kho Hàng Thông Minh (**Modular Monolith** trên Spring Boot 3.5.0 & React 18)  
> **Mục tiêu:** Tổng hợp lộ trình 5 giai đoạn phát triển thực tế của dự án, đối chiếu đúng các module/tệp nguồn đã hoàn thành, quy trình kiểm thử nghiệm thu và phân tách rõ phần chưa triển khai / hướng mở rộng tương lai.

---

## TỔNG QUAN LỘ TRÌNH 5 GIAI ĐOẠN (ĐÃ HOÀN THÀNH)

```text
[GIAI ĐOẠN 1: TUẦN 1-2] ──► [GIAI ĐOẠN 2: TUẦN 3-4] ──► [GIAI ĐOẠN 3: TUẦN 5-6] ──► [GIAI ĐOẠN 4: TUẦN 7-8] ──► [GIAI ĐOẠN 5: TUẦN 9-10]
  Hạ Tầng Docker             Lõi Tồn Kho Chống Âm        Xuất Kho FEFO & RTV        RabbitMQ Báo Cáo Excel     Kiểm Thử 63 Backend TC
  Master Data 6 Cấp & SKU    Khóa Bi Quan (20 Luồng)     Lộ Trình 2D & Sổ Cái       Kora AI (Function Calling  155 Live E2E Scenarios
  JWT, RBAC & Phiên FIFO     Nhập QC & Put-away S01      Kiểm Kê Mù 2 Vòng & SoD    + JSqlParser 4.9 AST)      Nghiệm Thu & Tài Liệu
```

---

## GIAI ĐOẠN 1: NỀN TẢNG DOCKER, BẢO MẬT & DANH MỤC KHO

### Mục tiêu & Kết quả đạt được
Khởi chạy đồng bộ hạ tầng Docker Compose, hoàn thiện hệ thống định danh/phân quyền đa kho và số hóa sơ đồ vị trí 6 cấp.

### Các thành phần đã triển khai
1. **Hạ tầng Docker (`docker-compose.yml`):**
   - Khởi chạy 5 container: `wms-mysql` (`MySQL 8.0`, cổng `3307`, DB `wms_db`, user `root`, pass `password123`), `wms-redis` (`Redis 7`), `wms-rabbitmq` (`RabbitMQ 3`), `wms-backend` (cổng `8080`, `context-path: /api/v1`) và `wms-frontend` (Nginx cổng `3000`, proxy `/api` → `:8080/api/v1`).
   - Flyway tự động khởi tạo `31` bảng, views (`v_stock_summary`, `v_expiring_batches`), triggers (`trg_ledger_no_update`, `trg_ledger_no_delete`) và dữ liệu mẫu 4 chi nhánh kho (`WH01`–`WH04`) qua `V1`–`V4`.
2. **Phân hệ Định danh & Bảo mật (`backend/src/main/java/com/wms/module/identity/`):**
   - API đăng nhập `POST /api/v1/auth/login` (`AuthController.java`), JWT Stateless + Redis Blacklist (`RedisJwtBlacklistService.java`).
   - Giới hạn tối đa **2 thiết bị đồng thời theo FIFO** (`UserSessionServiceImpl.java`), khóa Brute-Force lũy tiến theo tài khoản + IP + Device Fingerprint (`RedisLoginAttemptService.java`), khôi phục mật khẩu OTP (`ForgotPasswordController.java`) và Ma trận RBAC động + cô lập kho (`WarehouseAccessService.java`).
3. **Danh mục gốc & Giao diện Web (`masterdata`, `frontend/src/features/`):**
   - Frontend: `LoginPage.tsx`, `UsersManagementPage.tsx`, `LocationLayoutPage.tsx` (Sơ đồ kho 2D Floor Plan & Rack Elevation), `WarehousesManagementPage.tsx`, `ProductsPage.tsx` và `BarcodePrintingPage.tsx`.
   - Swagger UI kiểm thử API tại `http://localhost:8080/api/v1/swagger-ui/index.html`.

---

## GIAI ĐOẠN 2: LÕI TỒN KHO, CHỐNG ÂM KHO & NHẬP KHO PUT-AWAY

### Mục tiêu & Kết quả đạt được
Xử lý bài toán tranh chấp đa luồng bằng **Pessimistic Locking (`SELECT ... FOR UPDATE`)**, kiểm định QC đầu vào và điều phối cất kệ thông minh.

### Các thành phần đã triển khai
1. **Lõi khóa tồn kho & Concurrency (`backend/src/main/java/com/wms/module/inventory/`):**
   - `InventoryLockService.java` và `InventoryRepository.java` áp dụng `@Lock(LockModeType.PESSIMISTIC_WRITE)`.
   - Bài kiểm thử `backend/src/test/java/com/wms/concurrency/InventoryLockingTest.java` chứng minh 20 luồng tranh chấp đồng thời không gây âm kho (`on_hand_qty >= reserved_qty >= 0`).
2. **Nhập kho QC & Put-away (`InboundService.java`, `StorageConditionUtil.java`):**
   - Kiểm nhận QC (`receiveInboundOrder`): tách hàng đạt & hàng lỗi (`rejectedQty`), chặn lô đã hết hạn, kiểm soát dung sai vượt giao +10%, hỗ trợ đóng đơn không tồn (`CLOSED_NO_STOCK`) hoặc chốt thiếu (`SHORT_CLOSED`).
   - Gợi ý ô kệ (`suggestOptimalPutAwayLocation`): ánh xạ `AMBIENT → ZONE_A`, `COOL/COLD → ZONE_B`, `SECURE → ZONE_C`, cấm cất hàng thương mại vào `ZONE_QUA`, ưu tiên tầng trệt `S01` cho hàng nặng (`> 100kg`), và chống cất trùng bằng `expectedStockedQty` (`409 CONCURRENCY_CONFLICT`).
3. **Giao diện Web & PDA:**
   - `frontend/src/components/scanner/CameraBarcodeScanner.tsx`, `frontend/src/features/inventory/pages/InventoryBalancePage.tsx`, `frontend/src/features/inbound/pages/InboundOrdersPage.tsx` và `frontend/src/features/operator/pages/OperatorPortalPage.tsx`.

---

## GIAI ĐOẠN 3: XUẤT KHO FEFO, ĐIỀU CHUYỂN, SỔ CÁI & KIỂM KÊ MÙ (SoD)

### Mục tiêu & Kết quả đạt được
Vận hành xuất kho ưu tiên hạn sử dụng gần nhất (**FEFO**), hỗ trợ xuất trả nhà cung cấp (`RTV-*`), điều chuyển nội bộ và kiểm kê mù phân tách nhiệm vụ (`SoD`).

### Các thành phần đã triển khai
1. **Xuất kho FEFO, Short-Pick & RTV (`OutboundService.java`):**
   - Cấp phát FEFO bi quan (`allocateOutboundOrderFefo`) trên `wms_inventory` theo `idx_batch_fefo_active (product_id, expiry_date, status)`, hỗ trợ lấy thiếu (`Short-Pick`) và hoàn trả `reserved_qty` khi hủy đơn `ALLOCATED`/`PICKING` (kèm cảnh báo `PUTBACK`).
   - Hỗ trợ luồng xuất trả hàng cách ly/hết hạn về nhà cung cấp (`RTV-*`).
2. **Điều chuyển nội bộ & Sổ cái bất biến (`StockTransferService.java`, `StockLedger.java`):**
   - Kiểm tra cùng kho, tải trọng tối đa và quy tắc cách ly `ZONE_QUA`; khóa theo thứ tự `location_id` tăng dần chống Deadlock.
   - Mọi biến động ghi vào `wms_stock_ledger` (được bảo vệ bởi Trigger `trg_ledger_no_update` và `trg_ledger_no_delete`).
3. **Kiểm kê mù 2 vòng & SoD (`InventoryAuditService.java`, `impl/InventoryAuditServiceImpl.java`):**
   - Ẩn `systemQty`/`differenceQty` đối với `ROLE_OPERATOR` cho tới khi `APPROVED`; bắt buộc người đếm lại Vòng 2 khác Vòng 1 và chặn người tạo/đếm tự phê duyệt cân đối (`reconcile`).
4. **Giao diện Frontend:**
   - `frontend/src/features/outbound/pages/OutboundOrdersPage.tsx` (kèm `PickPathVisualizerModal.tsx`), `frontend/src/features/audit/pages/AuditManagementPage.tsx` và các tab PDA tại `frontend/src/features/operator/components/tabs/`.

---

## GIAI ĐOẠN 4: BÁO CÁO BẤT ĐỒNG BỘ RABBITMQ, SSE & TRỢ LÝ KORA AI

### Mục tiêu & Kết quả đạt được
Tách tác vụ xuất Excel nặng khỏi luồng HTTP bằng RabbitMQ, đẩy cảnh báo thời gian thực qua SSE và triển khai trợ lý Kora AI đa lớp bảo mật.

### Các thành phần đã triển khai
1. **Xuất báo cáo Excel qua RabbitMQ (`module/reporting/`):**
   - `ReportJobController.java` lưu `ReportJob` (`QUEUED`, `reportMonth`, `warehouseId`) và đẩy `ReportTaskMessage` (kèm quyền `includePrices`) qua `ReportTaskProducer.java` vào queue `wms.report.task.queue`.
   - `ReportTaskConsumer.java` gọi `ExcelStreamingWorker.java` (`SXSSFWorkbook`), cập nhật `COMPLETED` và dọn tệp tạm ngay trong `finally`; tệp được sinh on-the-fly và kiểm tra quyền sở hữu khi tải tại `GET /api/v1/reports/jobs/{id}/download`.
2. **Thông báo thời gian thực SSE (`module/notification/`, `NotificationContext.tsx`):**
   - Duy trì luồng `/api/v1/notifications/stream` trên `AppHeader.tsx` & `NotificationContext.tsx`, lọc thông báo `blindProtected = true` khỏi Thủ kho và cô lập theo kho.
3. **Trợ lý Kora AI (`module/smartquery/`, `frontend/src/features/smartquery/`):**
   - Nhánh chẩn đoán sự cố (`GeminiDiagnosticService.java` + 4 công cụ Read-Only trong `WmsDiagnosticTools.java`).
   - Nhánh Text-to-SQL (`AiChatService.java` + `SqlAstSanitizer.java` dùng JSqlParser `4.9`): chỉ cho phép `SELECT` từ `v_stock_summary` và `v_expiring_batches`, tự tiêm điều kiện `warehouse_code` và giới hạn `LIMIT` (mặc định `50`, tối đa `100`).
   - Giao diện: `SmartAssistantPage.tsx` (`/smartquery`), `GeminiAssistantDrawer.tsx`, `AiDiagnosisCard.tsx` (xuất CSV kết quả truy vấn).

---

## GIAI ĐOẠN 5: KIỂM THỬ TỔNG THỂ & NGHIỆM THU HỆ THỐNG

### Quy trình kiểm thử thực tế đã thực thi
1. **Kiểm thử Unit, Integration & Concurrency Backend (`63/63 Đạt`):**
   ```powershell
   make test
   # Hoặc chạy trực tiếp:
   docker compose -f compose.test.yml up --abort-on-container-exit --exit-code-from tests
   ```
   Bao gồm `WarehouseLifecycleTest.java`, `InventoryLockingTest.java`, `SqlAstSanitizerUnitTest.java`, `OutboundServiceUnitTest.java`, `InboundServiceUnitTest.java`, `InventoryLockServiceUnitTest.java`, `BusinessLogicRegressionUnitTest.java`, v.v.
2. **Kiểm thử tích hợp API Live E2E (`155 TC + Smoke — 100% Đạt`):**
   ```powershell
   powershell -ExecutionPolicy Bypass -File scripts/e2e/run_all.ps1
   ```
3. **Kiểm thử giao diện trực tiếp Chrome (`1440×900`):** Toàn bộ 6 phân hệ đã được kiểm thử live và lưu `79` ảnh minh chứng tại `docs/test-reports/screenshots/group01..group06/` cùng báo cáo chi tiết tại [docs/test-reports/README.md](./docs/test-reports/README.md).

---

## PHÂN ĐỊNH PHẦN CHƯA TRIỂN KHAI & HƯỚNG PHÁT TRIỂN TƯƠNG LAI

- **Chưa triển khai hoàn thiện (mới chuẩn bị hạ tầng / một phần):**
  - Worker/Poller xử lý bảng `wms_outbox_event` theo mẫu Transactional Outbox.
  - Tách `DataSource` riêng cho tài khoản MySQL `ai_readonly` khi chạy Text-to-SQL và chuyển `OtpService` từ `ConcurrentHashMap` sang Redis TTL.
- **Hướng phát triển tương lai:**
  - Bổ sung Outbox Scheduler và Read-Only DataSource riêng cho AI để nâng cao khả năng chịu lỗi và mở rộng quy mô.
