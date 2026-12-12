# 00. TỔNG QUAN DỰ ÁN SMART WMS (`00_PROJECT_OVERVIEW.md`)

> Tài liệu này được biên soạn trực tiếp từ mã nguồn hiện tại của dự án **SMART WMS** (`D:\Project-Tot-Nghiep\smart-wms`), phục vụ chuyển giao ngữ cảnh kỹ thuật và nghiệp vụ toàn diện. Mọi nhận định đều căn cứ trên implementation thực tế ở Backend, Frontend và Database. Toàn bộ thông tin nhạy cảm (mật khẩu, khóa bí mật, API Key, hash) đã được ẩn dưới dạng `[REDACTED]`.

---

## 1. Định danh dự án

- **Tên hệ thống:** SMART WMS (Smart Warehouse Management System — Hệ thống Quản lý Kho Thông minh Đa chi nhánh).
- **Artifact Backend:** `com.wms:smart-wms-backend:1.0.0` (`backend/pom.xml:15-17`).
- **Package Frontend:** `smart-wms-frontend:1.0.0` (`frontend/package.json:2-4`).
- **Ngôn ngữ giao diện & nghiệp vụ:** Tiếng Việt (`vi-VN`), chuẩn doanh nghiệp phân phối – bán lẻ – thương mại điện tử đa kho.

---

## 2. Mục tiêu xây dựng hệ thống

SMART WMS được xây dựng nhằm số hóa và kiểm soát khép kín vòng đời vận hành kho hàng từ tiếp nhận đầu vào, lưu trữ theo tọa độ ô kệ, phân bổ xuất kho theo hạn sử dụng, kiểm kê chu kỳ đến phân tích số liệu điều hành, cụ thể:

1. **Chuẩn hóa nghiệp vụ kho theo tọa độ vật lý 6 cấp:** `Warehouse -> Zone -> Aisle -> Rack -> Shelf -> Bin` (`wms_warehouse`, `wms_location`), phân biệt rõ khu vực thương mại (`ZONE_A`, `ZONE_B`, `ZONE_C`) và khu biệt trữ/cách ly (`ZONE_QUA`).
2. **Bảo đảm tính toàn vẹn tồn kho và truy vết tài chính:** Tách biệt rạch ròi 3 trạng thái số lượng (`on_hand_qty`, `reserved_qty`, `available_qty`) kết hợp sổ cái tồn kho bất biến `wms_stock_ledger` (`append-only` được bảo vệ bằng database trigger).
3. **Ngăn chặn sai lệch đồng thời và quá tải:** Kiểm soát tranh chấp giữ hàng bằng khóa bi quan `PESSIMISTIC_WRITE`, chống cất trùng bằng kiểm tra số lượng kỳ vọng (`expectedStockedQty`), và kiểm soát tải trọng từng ô kệ (`max_weight_kg`).
4. **Phân quyền đa lớp theo vai trò và chi nhánh kho:** Kết hợp RBAC (`ROLE_ADMIN`, `ROLE_WAREHOUSE_MANAGER`, `ROLE_OPERATOR`), cách ly dữ liệu theo kho được gán (`wms_user_warehouse_access`), kiểm kê mù (`Blind Count`) và phân tách nhiệm vụ (`Separation of Duties — SoD`).
5. **Tích hợp vận hành hiện trường (PDA), báo cáo bất đồng bộ và trợ lý AI (Kora AI):** Cung cấp cổng thao tác di động `/operator` hỗ trợ quét Barcode/QR, xuất báo cáo Excel streaming qua RabbitMQ và hỗ trợ hỏi đáp/chẩn đoán tồn kho bằng Gemini AI với lớp kiểm duyệt SQL AST (`JSqlParser`).

---

## 3. Bài toán thực tế mà hệ thống giải quyết

Trong quản lý kho truyền thống bằng sổ sách hoặc bảng tính rời rạc, doanh nghiệp thường gặp các bài toán sau mà SMART WMS xử lý trực tiếp trong mã nguồn:

| Bài toán thực tế | Giải pháp triển khai thực tế trong SMART WMS | Bằng chứng mã nguồn |
|---|---|---|
| **Bán trùng / giữ quá tồn khả dụng khi nhiều nhân viên tạo đơn cùng lúc** | Sử dụng `SELECT ... FOR UPDATE` (`PESSIMISTIC_WRITE`) trên bản ghi `wms_inventory` kết hợp DB check constraint `on_hand_qty >= reserved_qty`. | `InventoryRepository.findByProductLocationAndBatchForUpdate`, `InventoryLockService.java:89`, `V1__init_schema.sql:271` |
| **Thất thoát hoặc hủy hàng do hết hạn sử dụng** | Quản lý tồn kho đến cấp lô (`wms_product_batch`), mặc định chọn lô xuất theo **FEFO** (`expiry_date ASC`, hỗ trợ cấu hình **FIFO** theo sản phẩm), cảnh báo lô cận hạn trong 30–45 ngày. | `ProductBatchRepository.findActiveBatchesOrderByExpiryAsc`, `OutboundService.performFefoAllocation`, `V2__views_triggers_and_security.sql:54-86` |
| **Nhầm lẫn hàng lỗi/hết hạn vào đơn bán thương mại** | Loại trừ tự động phân khu `ZONE_QUA`, ô kệ ngưng hoạt động, lô `QUARANTINE`/`RECALLED`/`EXPIRED` khỏi `availableQty`; chỉ cho phép xuất trả nhà cung cấp (`RTV-`) lấy từ hàng cách ly/lỗi. | `WarehouseStockService.java:92-108`, `OutboundService.java:393-395`, `V2__views_triggers_and_security.sql:29-44` |
| **Gian lận hoặc sai sót khi sửa/xóa lịch sử nhập xuất** | Sổ cái `wms_stock_ledger` chặn `UPDATE`/`DELETE` ở cả tầng JPA (`@Immutable`, `@PreUpdate`, `@PreRemove`) và MySQL triggers. | `StockLedger.java:11,53-61`, `V2__views_triggers_and_security.sql:89-99` |
| **Nhân viên kiểm kê chép lại số tồn máy tính thay vì đếm thực tế** | Chế độ **Blind Count** ẩn `system_qty`, chênh lệch và thông báo sai lệch với `ROLE_OPERATOR`; yêu cầu **SoD** (người tạo/đếm không được tự duyệt hoặc tự phúc tra). | `InventoryAuditServiceImpl.java:405-408,478-489,734-805`, `NotificationService.java:169-177` |
| **Quá tải kệ nặng hoặc đặt hàng lạnh sai khu vực** | Quy tắc tương thích điều kiện bảo quản (`AMBIENT` -> `ZONE_A`, `COOL`/`COLD` -> `ZONE_B`, `SECURE` -> `ZONE_C`), ưu tiên kệ thấp `S01` cho hàng `> 100 kg`, chặn vượt `max_weight_kg`. | `StorageConditionUtil.java`, `InboundService.java:333,352,418-442`, `StockTransferService.java:110-136` |
| **Khó truy vết nguyên nhân đơn xuất bị thiếu hàng trên giao diện** | Kora AI (`/smartquery/diagnose`) bóc tách 4 phần tồn kho (`Vật lý = Giữ chỗ + Khóa + Khả dụng`), truy vết đơn `SO-*` đang giữ hàng và lô nhập `PO-*` đang về. | `WmsDiagnosticTools.java`, `GeminiDiagnosticService.java` |

---

## 4. Đối tượng sử dụng

Hệ thống phục vụ 3 nhóm người dùng chính khớp với 3 vai trò trong bảng `wms_role` (`V3__seed_core_rbac.sql:9-13`):

1. **Quản trị viên hệ thống (`ROLE_ADMIN`):** Quản lý tài khoản, phân quyền RBAC, quản lý mạng lưới chi nhánh kho, cấu hình IP tin cậy, giám sát phiên đăng nhập, nhật ký kiểm toán an ninh (`wms_audit_log`), và có toàn quyền truy cập dữ liệu đa kho.
2. **Quản lý trưởng kho (`ROLE_WAREHOUSE_MANAGER`):** Điều hành nghiệp vụ tại các chi nhánh kho được phân công (`wms_user_warehouse_access`), bao gồm theo dõi Dashboard KPI, quản lý danh mục sản phẩm/đối tác, tạo đơn nhập PO, tạo đơn xuất SO/RTV, phân bổ FEFO, quản lý lô cách ly, tạo và duyệt cân đối kiểm kê, xuất báo cáo Excel và sử dụng Kora AI.
3. **Thủ kho / Nhân viên vận hành hiện trường (`ROLE_OPERATOR`):** Thao tác trực tiếp trên cổng PDA `/operator` tại kho được gán, thực hiện tiếp nhận/QC hàng nhập tại Staging, cất hàng vào ô kệ (`Putaway`), nhặt hàng theo chỉ dẫn FEFO (`Picking`), xuất kho (`Dispatch`), chuyển vị trí nội bộ (`Transfer`) và đếm hàng trong đợt kiểm kê (`Blind Count`).

---

## 5. Phạm vi nghiệp vụ và Mô hình hoạt động

- **Kiến trúc ứng dụng:** Modular Monolith trên Spring Boot 3.5.0 (7 module nghiệp vụ: `identity`, `masterdata`, `order`, `inventory`, `reporting`, `notification`, `smartquery` + gói hạ tầng `common`) kết hợp Single-Page Application React 18 + TypeScript, triển khai đa container qua Docker Compose (`wms-mysql`, `wms-redis`, `wms-rabbitmq`, `wms-backend`, `wms-frontend`/Nginx).
- **Mô hình luồng vận hành khép kín:**
  - **Đầu vào:** Tạo PO -> Tiếp nhận & kiểm tra chất lượng (QC, dung sai mặc định 10%) -> Gợi ý ô kệ & Cất hàng (`Putaway`) -> Ghi nhận `wms_inventory` + `wms_stock_ledger` (`INBOUND`).
  - **Nội bộ:** Điều chuyển vị trí cùng kho (`TRANSFER`), phong tỏa lô cách ly (`QUARANTINE`), kiểm kê mù (`Blind Count` + `Recount` + `Reconcile` -> `ADJUSTMENT`).
  - **Đầu ra:** Tạo SO (đối tác danh mục hoặc khách hàng vãng lai) hoặc RTV (xuất trả hàng lỗi/cách ly cho NCC) -> Giữ chỗ theo FEFO/FIFO (`StockReservation` + `PickAllocation`) -> Lấy hàng / Short-pick trên PDA -> Xuất kho (`DISPATCHED`) hoặc Hủy đơn (`PUTBACK`).
  - **Điều hành & Phân tích:** Dashboard tổng hợp, thông báo real-time qua SSE, báo cáo Excel streaming (5 mẫu báo cáo qua RabbitMQ), và trợ lý Kora AI (Function Calling + Text-to-SQL qua `JSqlParser` AST).

---

## 6. Khả năng quản lý nhiều kho hàng (Multi-Warehouse)

- Hỗ trợ quản lý nhiều chi nhánh độc lập trong bảng `wms_warehouse` (dữ liệu mẫu gồm `WH01` Tân Bình, `WH02` VSIP Bắc Ninh, `WH03` Đà Nẵng, `WH04` Sóng Thần; khi tạo kho mới tự động sinh 1 ô cách ly `ZONE_QUA`).
- Cách ly truy cập dữ liệu ở tầng dịch vụ qua `WarehouseAccessService` dựa trên bảng `wms_user_warehouse_access`: người dùng không phải `ROLE_ADMIN` chỉ nhìn thấy và thao tác trên chứng từ, ô kệ, tồn kho, báo cáo và truy vấn AI thuộc các kho được gán.
- Mọi chứng từ nghiệp vụ (`InboundOrder`, `OutboundOrder`, `StockTransfer`, `InventoryAudit`, `StockAdjustment`) đều gắn chặt `warehouse_id`; chuyển kho nội bộ (`StockTransferService`) bắt buộc `fromLocation` và `toLocation` thuộc **cùng một `warehouse_id`** — **chưa hỗ trợ nghiệp vụ luân chuyển hàng liên kho (Inter-Warehouse Transfer)**.

---

## 7. Đặc điểm nổi bật và Mức độ hoàn thiện tổng thể

- **Đặc điểm nổi bật:**
  - Khóa dữ liệu đa tầng (`PESSIMISTIC_WRITE` + `@Version` trên `Inventory` + DB `CHECK` constraints) đã có bài test đồng thời 20 luồng (`InventoryLockingTest`).
  - Sổ cái `wms_stock_ledger` bất biến ở cả tầng ORM lẫn MySQL Triggers.
  - Quy trình kiểm kê mù + phân tách nhiệm vụ (SoD) hai vòng đếm.
  - Hai chế độ giao diện chuyên biệt: Web quản trị Desktop/Responsive và cổng PDA (`/operator`) hỗ trợ phím tắt `1`–`5`, đầu đọc barcode hardware wedge và camera scanner (`html5-qrcode`).
  - Tích hợp trợ lý **Kora AI** (Gemini API) có kiểm duyệt SQL AST (`JSqlParser`) và tiêm điều kiện kho tự động.
- **Đánh giá mức độ hoàn thiện (theo kiểm chứng mã nguồn):**
  - **Nhóm lõi vận hành (Master Data, Inbound/QC/Putaway, Outbound FEFO/Short-pick/RTV, Inventory/Transfer/Ledger, Audit Blind Count/SoD, Auth/Session/JWT/Redis, Reporting SXSSF + RabbitMQ, Operator PDA, Kora AI):** **ĐÃ TRIỂN KHAI** đầy đủ từ DB, Backend API đến Frontend UI (vẫn còn một số điểm lệch/bug cụ thể được liệt kê rõ tại tài liệu `10_LIMITATIONS_AND_PROJECT_STATUS.md`).
  - **Nhóm triển khai một phần / chưa nối hoàn chỉnh:** Quản lý đối tác theo chi nhánh kho (`V5__partner_warehouse_cooperation.sql` tạo bảng `wms_supplier_warehouse` nhưng Java chưa dùng), kênh thông báo real-time (dùng **SSE**, chưa có **WebSocket** như một số chú thích/Swagger), danh sách thông báo chỉ lưu in-memory (mất khi restart), OTP quên mật khẩu lưu in-memory, tài khoản DB `ai_readonly` đã tạo ở `V2` nhưng Java chạy Text-to-SQL bằng datasource mặc định, bảng Transactional Outbox (`wms_outbox_event`, `wms_processed_event`) đã tạo nhưng chưa có code sử dụng, và một số nút/API chưa nối hết trên UI.
  - **Nhóm chưa triển khai:** Luân chuyển hàng liên kho (Inter-Warehouse Transfer), xác nhận hoàn hàng vật lý về kệ sau khi hủy đơn đang `PICKING` (hiện mới ghi chú cảnh báo `PUTBACK`), cơ chế tự động hết hạn `wms_stock_reservation.expires_at` theo lịch, tính toán giá vốn FIFO/bình quân gia quyền phức tạp hoặc tích hợp máy in/ERP ngoài.

