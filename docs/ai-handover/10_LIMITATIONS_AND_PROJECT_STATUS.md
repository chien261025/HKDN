# 10. ĐÁNH GIÁ MỨC ĐỘ HOÀN THIỆN, HẠN CHẾ, RỦI RO VÀ HƯỚNG PHÁT TRIỂN (`10_LIMITATIONS_AND_PROJECT_STATUS.md`)

> Bao phủ **Mục 3.16 (Đánh giá mức độ hoàn thiện)** và **Mục 3.17 (Hạn chế, rủi ro và hướng phát triển)** dựa hoàn toàn trên bằng chứng kiểm chứng trực tiếp từ mã nguồn. Tuyệt đối không đưa ra tỷ lệ phần trăm cảm tính và không sửa đổi mã nguồn ứng dụng.

---

## PHẦN I. ĐÁNH GIÁ MỨC ĐỘ HOÀN THIỆN THEO THÀNH PHẦN (Mục 3.16)

| Thành phần / Chiều đánh giá | Mức độ đánh giá | Căn cứ xác minh cụ thể |
|---|---|---|
| **Cơ sở dữ liệu (Database)** | **ĐÃ TRIỂN KHAI** (còn 3 bảng/tính năng chờ nối) | 32 bảng InnoDB chuẩn hóa, 2 Views (`v_stock_summary`, `v_expiring_batches`), 2 Triggers bảo vệ `wms_stock_ledger`, nhiều `CHECK` & Composite FK. Riêng `wms_supplier_warehouse` (V5), `wms_outbox_event` và `wms_processed_event` (V1) đã có cấu trúc bảng nhưng chưa có luồng nghiệp vụ sử dụng. |
| **Backend Core & Nghiệp vụ** | **ĐÃ TRIỂN KHAI** | 14 Controller, >120 endpoint REST bao phủ toàn bộ vòng đời kho (Identity, MasterData & Thiết lập cấu trúc kho động `Zone/Aisle/Rack/Shelf/Bin`, Inbound/QC/Putaway, Outbound/FEFO/Picking/Dispatch/RTV, Inventory/Transfer/Ledger/Audit, Reporting RabbitMQ + SXSSF, SSE Notifications, Kora AI). Đã khắc phục cắt chuỗi `/api/v1` ở `mustChangePassword`, bổ sung `@PreAuthorize("@rbac.has(...)")`, và bổ sung `V7__warehouse_metadata.sql`. |
| **Frontend (Web + PDA)** | **ĐÃ TRIỂN KHAI** (còn vài nút phụ chưa nối) | 14 màn hình đầy đủ Web Admin/Manager và cổng PDA `/operator`, đồng bộ quyền động RBAC realtime trên Sidebar, Route, nút thao tác và các tab PDA. Còn tồn tại vài nút phụ chưa nối (`ProductTable` status/restore, `WarehousesManagementPage` status toggle, nút global scanner chỉ `alert()`). |
| **Phân quyền (RBAC & Kho)** | **ĐÃ TRIỂN KHAI** | Hoàn thiện đầy đủ mô hình **Role Ceiling + Dynamic Permission (`@rbac.has`) + Warehouse Scope + SoD/Blind Count**: 20 `Permission.code` được thực thi đồng bộ giữa Flyway `V6`, `RbacPolicy`/`RbacGuard`, Controller `@PreAuthorize`, `JwtAuthenticationFilter`, `GET /auth/me/permissions` và Frontend Web/PDA (`RbacMatrixModal` khóa quyền cố định & kiểm tra phụ thuộc). |
| **Trợ lý Kora AI** | **ĐÃ TRIỂN KHAI** | Hoạt động cả 2 nhánh Text-to-SQL (`JSqlParser` AST + tiêm `warehouse_code`) và Function Calling chẩn đoán 4 tool đọc kho thật khi có `GEMINI_API_KEY`. Tài khoản DB `ai_readonly` đã tạo ở SQL nhưng Java chưa cấu hình DataSource riêng cho nó. |
| **Thông báo & Cảnh báo** | **TRIỂN KHAI MỘT PHẦN** | Cảnh báo tồn kho (Safety Stock, Expiring, Slow-Moving) và đẩy thông báo real-time qua **SSE** + Email OTP chạy thật. Tuy nhiên chưa có DB lưu thông báo (lưu RAM tối đa 50 tin), WebSocket không tồn tại dù Javadoc/Swagger ghi tên, và chưa có email cảnh báo vận hành. |
| **Kiểm thử & Chất lượng** | **ĐÃ TRIỂN KHAI** | 12 lớp kiểm thử Backend (`70/70` `@Test` đạt trong môi trường Docker `compose.test.yml`, gồm cả `RbacDynamicEnforcementTest`, `WarehouseStructureLifecycleTest` kiểm chứng vòng đời WH05 69 ô kệ -> Putaway/Transfer/Audit/Outbound, concurrency 20 luồng và integration MySQL triggers) + 7 kịch bản PowerShell E2E (`scripts/e2e/`). |

---

## PHẦN II. HẠN CHẾ, RỦI RO VÀ ĐIỂM CHƯA HOÀN CHỈNH (Mục 3.17)

### Mức độ 1: Nghiêm trọng (Critical / High)

1. *(Đã khắc phục)* **Lỗi cắt prefix `/api/v1` ở `mustChangePassword`** trong `JwtAuthenticationFilter.java` đã được sửa (`uri.substring(7)` cho `/api/v1/`).
2. **Thông tin nhạy cảm/Secret fallback cứng trong mã nguồn và cấu hình:**
   - `JwtTokenProvider.java:16`, `application-dev.yml`, `application-prod.yml`, `docker-compose.yml:108` có fallback JWT secret giống nhau `[REDACTED]`, DB root password `[REDACTED]`, RabbitMQ pass `[REDACTED]`; `V2:102` tạo `ai_readonly` với mật khẩu cứng `[REDACTED]`. Nếu triển khai thiếu biến môi trường `.env`, hệ thống chạy bằng secret công khai trong repo.
3. **Fail-open quyền Admin khi `SecurityContext` trống:**
   - `WarehouseAccessService.java:35-38, 81-84`: `if (auth == null) return true;` trả về quyền `isAdmin() = true` và `canViewPrices() = true`, và `requireWarehouseAccess(null)` không báo lỗi. Mọi luồng chạy nền hoặc filter chạy ngoài context chuẩn có nguy cơ vượt kiểm soát kho.
4. **Tài khoản `ai_readonly` chưa được cấu hình trong Java (`V2:102-104` vs `AiChatService.java:148`):**
   - `AiChatService` thực thi SQL sinh bởi AI bằng `JdbcTemplate` mặc định (user `root`) thay vì user chỉ đọc `ai_readonly`. Nếu có kỹ thuật lách AST (ví dụ qua `HAVING`/`ORDER BY` subquery mà `SqlAstSanitizer.scopeExpressionSubqueries` chưa duyệt), truy vấn sẽ có quyền DB cao hơn mức tối thiểu.
5. *(Đã khắc phục)* **Đồng bộ RBAC động & bảo vệ các endpoint `GET`:**
   - Toàn bộ Controller nghiệp vụ (`OrderController`, `InventoryController`, `UserController`, `UserSessionController`, `ReportJobController`, `SmartQueryController`) đã áp dụng `@PreAuthorize` kết hợp `@rbac.has(authentication, '...')` theo `RbacPolicy`; `V6__sync_rbac_matrix_rules.sql` đồng bộ `PO_PUTAWAY`, `SO_DISPATCH`, `INVENTORY_TRANSFER`, `AUDIT_VIEW` cho `ROLE_OPERATOR` và khóa chặt các quyền `ADMIN`/`SoD`. Frontend đồng bộ realtime qua `/auth/me/permissions`.
6. **Chống Brute-Force & Rate Limit dễ bị qua mặt bằng giả mạo HTTP Header:**
   - `ApiRateLimitingFilter.java:48-54, 90-100` và `DeviceDetectorUtil.java:9-26` tin cậy trực tiếp `X-Forwarded-For` / `CF-Connecting-IP` từ client mà không xác thực proxy tin cậy; gửi `X-Forwarded-For: 127.0.0.1` sẽ bỏ qua hoàn toàn bộ giới hạn IP.
7. **Rủi ro TOCTOU & Deadlock nhỏ giữa giữ chỗ và phong tỏa lô:**
   - `InventoryLockService.java:70` đọc `ProductBatch` *trước* khi khóa `Inventory` ở dòng 89; trong khi `InventoryQueryServiceImpl.quarantineBatch` (`L705-715`) khóa `ProductBatch` trước rồi mới khóa `Inventory` (không sắp xếp thứ tự ID) → tiềm ẩn race condition/deadlock dưới tải đồng thời cao. Ngoài ra `InboundService.executePutaway:446-457` chưa khóa trước khi tạo `ProductBatch` mới.

### Mức độ 2: Trung bình (Medium — Logic nghiệp vụ & Kiến trúc)

8. **Bảng `V5 wms_supplier_warehouse` chưa được kết nối (`V5:1-7` vs `OutboundService.java:78-92`):**
   - `OutboundService.getWarehousePartners(warehouseId)` và `SupplierServiceImpl` chưa lọc/gán đối tác theo kho qua bảng này; vẫn trả về tất cả đối tác đang hoạt động trên toàn hệ thống.
9. **Số lượng bị từ chối QC khi nhập hàng (`rejectedQty`) biến mất khỏi tồn & sổ cái (`InboundService.java:241-289`):**
   - `rejectedQty` chỉ bị trừ khỏi phần chờ cất, không tự động tạo tồn trong `ZONE_QUA` và không ghi `StockLedger`. Nếu Delivery #1 của PO bị từ chối 100%, đơn chuyển sang `CLOSED_NO_STOCK` và bị khóa, không thể nhận lô bù tiếp theo trên cùng PO đó. Ngoài ra, nhận tách đợt ghi đè `batchNumber`/`expiryDate`/`productBatchId` ngay trên dòng item PO cũ.
10. **Lệch tiêu chí nhận diện khu cách ly giữa Transfer và Outbound/Stock:**
    - `StockTransferService.java:99-115` coi bất kỳ ô nào có `binBarcode` chứa `"QUA"`, `"SCRAP"`, `"DISPOSAL"` là ô cách ly dù `zoneCode` vẫn là `ZONE_A` — trong khi `WarehouseStockService` và `v_stock_summary` lọc theo `zoneCode` chứa `"QUA"`. Điều này có thể làm lô hết hạn/cách ly bị chuyển vào ô `ZONE_A` có mã chứa chữ `QUA` rồi bị tính nhầm thành `availableQty`. Hơn nữa chưa chặn chuyển lô `ACTIVE` *từ* `ZONE_QUA` ngược ra khu thương mại.
11. **Tham số kiểm kê chưa thực thi triệt để (`InventoryAuditServiceImpl.java`):**
    - `includeEmptyBins = true` không có tác dụng vì `InventoryRepository.findAuditStock` lọc `i.onHandQty > 0`.
    - `isIndependentVerificationRequired = true` không chặn duyệt kiểm kê khi chưa gọi `recountItem`.
    - Gọi lại `recordCount` trên dòng đã đếm ghi đè `secondCountQty` mà bỏ qua kiểm tra SoD (chỉ `recountItem` mới kiểm tra SoD); `recordCount` chuyển sang `COMPLETED` nhưng quên set `completedAt`.
    - `reconcileAudit` chỉ kiểm tra chống trôi tồn (`onHandQty == systemQty`) trên dòng lệch (`DISCREPANCY`), bỏ qua dòng `MATCHED`.
12. **Hạn chế ở Outbound / Picking / Reservation:**
    - `confirmPicking` khi truyền thiếu dòng `pickAllocationId` của cùng 1 item sẽ mặc định `pickedQty = 0` và **tự động hủy** các allocation còn lại chưa gửi lên (`OutboundService.java:563-586`).
    - Hủy đơn đang `PICKING` mới dừng ở việc giải phóng giữ chỗ và ghi chú `PUTBACK` vào `notes` + phát cảnh báo — **chưa có luồng/màn hình xác nhận thủ kho đã hoàn hàng vật lý từ Dock về lại ô kệ**.
    - `StockReservation.expiresAt` (+24h) được ghi nhưng **không có `@Scheduled` job tự động giải phóng** giữ chỗ quá hạn.
    - `OutboundService.generateFefoPickList` (method nội bộ không expose qua Controller) tăng `reservedQty` mà không tạo `StockReservation`.
    - `OutboundService.createOutboundOrder` chỉ nhận diện `RTV` nếu client tự truyền `orderCode` bắt đầu bằng `RTV-`.
    - `WarehouseStockService.getClosingBalances` không cộng `reservedQty` ở nhánh hàng không hợp lệ (`ZONE_QUA`/lô khóa), làm lệch tổng `reservedQty` với dòng `Inventory` khi đang giữ chỗ RTV.
13. **Hạn chế Kora AI & Reporting & Notification:**
    - Thông báo (`NotificationService`) và OTP (`OtpService`) lưu **in-memory** → mất khi restart backend và không đồng bộ khi chạy nhiều node; không có DB `wms_notification`; không có `WebSocket/STOMP` dù Swagger mô tả có WebSocket.
    - Kora AI phụ thuộc hoàn toàn vào `GEMINI_API_KEY` (không có rule-based offline fallback cho chat/diagnose), `SQL_SYSTEM` không nhận lịch sử hội thoại, `sqlQuery` không hiển thị trên UI, `diagnose()` check API key trước `accessGuard`.
    - Báo cáo `RPT-EXPIRY` và `RPT-SLOTTING` bỏ qua tham số `month` (luôn chụp hiện tại); file Excel không lưu lưu trữ vật lý mà sinh lại từ dữ liệu sống khi tải lại từ lịch sử; `InventoryQueryServiceImpl.getTargetedLedgers` giới hạn cứng 50 dòng cho Admin khi không lọc dù mặc định `limit=100`.
14. **Lỗi / Chức năng dở dang ở Frontend:**
    - `AuditManagementPage` (`auditService`) gửi `countedQty` trong khi PDA (`operatorService`) gửi `actualQuantity` (Backend `RecordCountRequest` đã phải thêm `getEffectiveCountedQty()` để đỡ gãy).
    - Nút `"Quét Barcode Camera"` ở Sidebar Desktop (`App.tsx:167-175`) mới chỉ `alert(code)` rồi đóng.
    - Nút toggle status / restore sản phẩm (`ProductsPage.tsx:212`) chưa nối xuống `ProductTable`; `WarehousesManagementPage` chưa nối nút ngưng hoạt động kho; `NotificationCenterDropdown` chưa nối nút gửi thông báo test.
    - `BatchLabelPrintSection` tự sinh mã lô giả `LOT-${sku}-01` (SL `0`) nếu tồn kho trống; `CustomLabelPrintSection` tự sinh mã pallet giả `PLT-...`; `InventoryBalancePage` tự dựng dòng `SNAPSHOT-...`/`SLOW-...` giả lập ở client khi không khớp lịch sử sổ cái.
    - `WarehousesManagementPage.tsx:56` gán `isAdmin = !currentSession?.role || ...` (nguy cơ hiểu nhầm khi thiếu session); `LocationLayoutPage` & `WarehousesManagementPage` thiếu banner báo lỗi khi API tải danh sách thất bại.

### Mức độ 3: Thấp / Nợ kỹ thuật (Low — Tech Debt & Hiệu năng)

15. **Code dư thừa / Chưa dùng:** Bảng & Entity `OutboxEvent`, `ProcessedEvent` (`common/outbox`), 18 Backend endpoints chưa được gọi từ Frontend (`GET /users/{id}`, `GET /auth/me`, `PUT /users/{id}/role`...), `OutboundOrder` thiếu endpoint `GET /orders/outbound/{id}` dù `OutboundService.getOutboundOrderById` đã tồn tại, `LegacyProductSupplierBackfill` vẫn chạy `findAll()` mỗi lần boot ứng dụng.
16. **Hiệu năng & CSDL:** Nhiều hàm sử dụng `findAll()` tải toàn bộ bảng vào Java và vòng lặp N+1 (`OutboundService.toResponses`, `LocationServiceImpl.getLocationOccupancy`, `ExcelStreamingWorker`, `WmsDiagnosticTools.getWarehouseExceptions`), thiếu index trên `wms_audit_log`, `wms_inbound_order(warehouse_id, status)`, `wms_outbound_order(warehouse_id, status)`, `wms_report_job(created_by, created_at)`, `wms_product(deleted_at)`.
17. **Hardcode & Hạ tầng:** Nhiều giá trị fallback `warehouseId = 1L`, `userId = 1L`, ngưỡng `100.0 kg`/`S01`, ca làm việc cố định ở Frontend, tên chuỗi bán lẻ trong `cleanOutboundText`, Dockerfile chưa cấu hình non-root `USER`, thiếu TLS tại Nginx container và thiếu cron sao lưu DB tự động.

---

## PHẦN III. ĐỊNH HƯỚNG PHÁT TRIỂN TIẾP THEO

1. **Khắc phục lỗi bảo mật & vận hành cấp bách:** Sửa logic cắt prefix `/api/v1` trong `JwtAuthenticationFilter`; bỏ secret mặc định hardcoded bằng biến môi trường bắt buộc; cấu hình DataSource riêng sử dụng user DB `ai_readonly` cho Kora AI; chuyển `WarehouseAccessService.isAdmin()` về fail-closed (`false` khi `auth == null`); gắn `@PreAuthorize` chặt cho các API `GET` tồn kho và tích hợp thực sự bảng `wms_supplier_warehouse` (V5) hoặc xóa nếu chưa dùng.
2. **Hoàn thiện tính khép kín nghiệp vụ kho:** Bổ sung quy trình xác nhận hoàn hàng vật lý (`PUTBACK`) khi hủy đơn `PICKING`; lưu vết `rejectedQty` vào `ZONE_QUA` hoặc sổ cái riêng; triển khai `@Scheduled` tự giải phóng `StockReservation` quá hạn `expiresAt`; chuẩn hóa chuyển hàng **liên kho** (Inter-Warehouse Transfer với trạng thái `IN_TRANSIT`).
3. **Nâng cấp độ tin cậy, phân tán & hiệu năng:** Chuyển `NotificationService` (lưu DB `wms_notification`) và `OtpService` (lưu Redis) để hỗ trợ scale đa instance; bổ sung index MySQL và thay các `findAll()` bằng truy vấn JPQL lọc phân trang server-side; kích hoạt Transactional Outbox (`wms_outbox_event`) cho RabbitMQ.
4. **Mở rộng khai thác dữ liệu & tự động hóa vận hành:** Tách Data Mart lịch sử từ `wms_stock_ledger` để dự báo nhu cầu, gợi ý tái đặt hàng (ROP) và tối ưu hóa sơ đồ xếp dỡ (Slotting ABC/XYZ); thiết lập backup `mysqldump` định kỳ ngoài host.
