# SMART WMS — TÀI LIỆU NGỮ CẢNH TOÀN DIỆN DÀNH CHO AI (STANDALONE HANDOVER)

> **Hướng dẫn sử dụng dành cho AI tiếp nhận (ChatGPT / LLM khác):**
> Tài liệu này tổng hợp đầy đủ, độc lập và nguyên bản trạng thái thực tế của toàn bộ dự án **SMART WMS** (`D:\Project-Tot-Nghiep\smart-wms`), bao gồm Backend (Java 25 / Spring Boot 3.5), Frontend (React 18 / TypeScript), Database (MySQL 8.0 / Flyway V1–V5), Infrastructure (Docker Compose, Redis, RabbitMQ, Nginx, CI/CD), Trợ lý Kora AI (Gemini + JSqlParser AST) và Hệ thống kiểm thử.
> Mọi nhận định, công thức, trạng thái, API và bảng CSDL đều được đối chiếu trực tiếp từ mã nguồn thực tế; những chỗ triển khai một phần, chưa dùng hoặc có sai lệch đều được ghi rõ. Mọi thông tin nhạy cảm (mật khẩu, khóa bí mật, hash, API Key) được ẩn dưới dạng `[REDACTED]`.
> Tài liệu có tính **tự đủ hoàn toàn (self-contained)**: mọi thông tin cần thiết đều nằm trực tiếp bên dưới.

---

## MỤC LỤC TỔNG HỢP

1. [PHẦN 0. TỔNG QUAN DỰ ÁN](#phần-0-tổng-quan-dự-án)
2. [PHẦN I. CÔNG NGHỆ, KIẾN TRÚC VÀ CẤU TRÚC MÃ NGUỒN](#phần-i-công-nghệ-kiến-trúc-và-cấu-trúc-mã-nguồn)
3. [PHẦN II. TOÀN BỘ MODULE VÀ CHỨC NĂNG THỰC TẾ](#phần-ii-toàn-bộ-module-và-chức-năng-thực-tế)
4. [PHẦN III. LUỒNG NGHIỆP VỤ CỐT LÕI VÀ TRẠNG THÁI HỆ THỐNG](#phần-iii-luồng-nghiệp-vụ-cốt-lõi-và-trạng-thái-hệ-thống)
5. [PHẦN IV. CƠ SỞ DỮ LIỆU VÀ SƠ ĐỒ ERD](#phần-iv-cơ-sở-dữ-liệu-và-sơ-đồ-erd)
6. [PHẦN V. HỆ THỐNG REST API TOÀN BỘ 114 ENDPOINT](#phần-v-hệ-thống-rest-api-toàn-bộ-114-endpoint)
7. [PHẦN VI. GIAO DIỆN NGƯỜI DÙNG VÀ PHÂN QUYỀN](#phần-vi-giao-diện-người-dùng-và-phân-quyền)
8. [PHẦN VII. LOGIC QUẢN LÝ TỒN KHO VÀ QUY TẮC NGHIỆP VỤ](#phần-vii-logic-quản-lý-tồn-kho-và-quy-tắc-nghiệp-vụ)
9. [PHẦN VIII. KIẾN TRÚC VÀ CHỨC NĂNG TRỢ LÝ KORA AI](#phần-viii-kiến-trúc-và-chức-năng-trợ-lý-kora-ai)
10. [PHẦN IX. BẢO MẬT, PHI CHỨC NĂNG VÀ KIỂM THỬ](#phần-ix-bảo-mật-phi-chức-năng-và-kiểm-thử)
11. [PHẦN X. ĐÁNH GIÁ MỨC ĐỘ HOÀN THIỆN, HẠN CHẾ, RỦI RO VÀ HƯỚNG PHÁT TRIỂN](#phần-x-đánh-giá-mức-độ-hoàn-thiện-hạn-chế-rủi-ro-và-hướng-phát-triển)

---


## PHẦN 0. TỔNG QUAN DỰ ÁN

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
  - **Nhóm lõi vận hành (Master Data, Inbound/QC/Putaway, Outbound FEFO/Short-pick/RTV, Inventory/Transfer/Ledger, Audit Blind Count/SoD, Auth/Session/JWT/Redis, Reporting SXSSF + RabbitMQ, Operator PDA, Kora AI):** **ĐÃ TRIỂN KHAI** đầy đủ từ DB, Backend API đến Frontend UI (vẫn còn một số điểm lệch/bug cụ thể được liệt kê rõ tại tài liệu Phần X trong tài liệu này).
  - **Nhóm triển khai một phần / chưa nối hoàn chỉnh:** Quản lý đối tác theo chi nhánh kho (`V5__partner_warehouse_cooperation.sql` tạo bảng `wms_supplier_warehouse` nhưng Java chưa dùng), kênh thông báo real-time (dùng **SSE**, chưa có **WebSocket** như một số chú thích/Swagger), danh sách thông báo chỉ lưu in-memory (mất khi restart), OTP quên mật khẩu lưu in-memory, tài khoản DB `ai_readonly` đã tạo ở `V2` nhưng Java chạy Text-to-SQL bằng datasource mặc định, bảng Transactional Outbox (`wms_outbox_event`, `wms_processed_event`) đã tạo nhưng chưa có code sử dụng, và một số nút/API chưa nối hết trên UI.
  - **Nhóm chưa triển khai:** Luân chuyển hàng liên kho (Inter-Warehouse Transfer), xác nhận hoàn hàng vật lý về kệ sau khi hủy đơn đang `PICKING` (hiện mới ghi chú cảnh báo `PUTBACK`), cơ chế tự động hết hạn `wms_stock_reservation.expires_at` theo lịch, tính toán giá vốn FIFO/bình quân gia quyền phức tạp hoặc tích hợp máy in/ERP ngoài.

---


## PHẦN I. CÔNG NGHỆ, KIẾN TRÚC VÀ CẤU TRÚC MÃ NGUỒN

> Căn cứ trực tiếp trên `backend/pom.xml`, `frontend/package.json`, `docker-compose.yml`, `compose.test.yml`, `.github/workflows/deploy.yml`, `frontend/nginx.conf`, toàn bộ cây thư mục mã nguồn hiện tại và thống kê đo trực tiếp trên hệ thống tệp. Mọi mật khẩu/khóa bí mật được thay bằng `[REDACTED]`.

---

## 1. Thống kê công nghệ sử dụng thực tế

### 1.1. Backend (`backend/pom.xml`)

| Nhóm công nghệ | Tên & Phiên bản xác định | Vai trò thực tế | Vị trí sử dụng chính |
|---|---|---|---|
| **Ngôn ngữ lập trình** | Java `25` | Ngôn ngữ triển khai toàn bộ Backend | `backend/pom.xml:22,143-144` |
| **Backend Framework** | Spring Boot `3.5.0` (`spring-boot-starter-parent`) | Modular Monolith REST API, DI, Lifecycle | `backend/pom.xml:10-12`, `WmsApplication.java` |
| **Web / REST** | `spring-boot-starter-web` | Spring MVC, Tomcat, Jackson JSON, `RestClient` | `backend/pom.xml:31-33`, `GeminiClient.java` |
| **ORM / Data Access** | `spring-boot-starter-data-jpa` (Hibernate/Spring Data JPA) | Ánh xạ Entity, `@Lock(PESSIMISTIC_WRITE)`, `@Version`, JPQL | `backend/pom.xml:35-37`, `application.yml:9-10` |
| **Database** | MySQL `8.0` + `mysql-connector-j` | Lưu trữ quan hệ 32 bảng, 2 View, 2 Trigger | `docker-compose.yml:4`, `backend/pom.xml:60-64` |
| **Database Migration** | `flyway-core` + `flyway-mysql` | Quản lý lược đồ `V1`–`V5` và kiểm chứng (`validate-on-migrate`) | `backend/pom.xml:68-74`, `application.yml:11-18` |
| **Authentication & Security** | `spring-boot-starter-security` + JJWT `0.12.5` (`jjwt-api`, `jjwt-impl`, `jjwt-jackson`) + `BCryptPasswordEncoder` | Stateless JWT HS256, RBAC `@PreAuthorize`, mã hóa mật khẩu, Security Headers | `backend/pom.xml:25,39-41,78-93`, `SecurityConfig.java`, `JwtTokenProvider.java` |
| **Validation** | `spring-boot-starter-validation` (Jakarta Validation) | Kiểm tra hợp lệ `@Valid` trên Request DTO | `backend/pom.xml:43-45` |
| **Cache & Distributed State** | Redis `7-alpine` + `spring-boot-starter-data-redis` (`StringRedisTemplate`) | JWT Blacklist, chống brute-force đăng nhập, Rate-limit API theo IP | `docker-compose.yml:51`, `backend/pom.xml:55-57`, `RedisConfig.java` |
| **Message Queue** | RabbitMQ `3-management-alpine` + `spring-boot-starter-amqp` | Hàng đợi bất đồng bộ tác vụ xuất báo cáo Excel (`wms.report.task.queue`) | `docker-compose.yml:27`, `backend/pom.xml:47-49`, `RabbitMqConfig.java` |
| **Email** | `spring-boot-starter-mail` (`JavaMailSender`) | Gửi mã OTP 6 số đặt lại mật khẩu qua SMTP TLS | `backend/pom.xml:51-53`, `EmailService.java` |
| **Reporting / Excel** | Apache POI `5.2.5` (`poi-ooxml`, `SXSSFWorkbook`) | Kết xuất 5 loại báo cáo `.xlsx` dạng streaming (flush mỗi 100 dòng) | `backend/pom.xml:23,97-100`, `ExcelStreamingWorker.java` |
| **AI & SQL AST Parser** | Google Gemini REST API (`gemini-1.5-flash` / `gemini-flash-lite-latest` / fallback) + JSqlParser `4.9` | Hỏi đáp Text-to-SQL, Function Calling chẩn đoán (`Kora AI`), gợi ý SKU (`AiSkuService`), phân tích cây cú pháp chặn SQL nguy hiểm | `backend/pom.xml:24,104-107`, `GeminiClient.java`, `SqlAstSanitizer.java` |
| **API Docs** | `springdoc-openapi-starter-webmvc-ui` `2.5.0` | Sinh tài liệu Swagger OpenAPI 3 (`/swagger-ui`, `/v3/api-docs`) | `backend/pom.xml:111-114`, `SwaggerOpenApiConfig.java` |
| **Boilerplate Reduction** | Lombok `1.18.48` | `@Getter`, `@Setter`, `@Builder`, `@RequiredArgsConstructor`, `@Slf4j` | `backend/pom.xml:118-122` |
| **Kiểm thử Backend** | `spring-boot-starter-test` (JUnit 5, Mockito, MockMvc) + `spring-security-test` | 10 lớp kiểm thử (62 Unit, 2 Integration, 1 Concurrency 20 luồng) | `backend/pom.xml:126-134`, `backend/src/test/java` |

### 1.2. Frontend & Hạ tầng (`frontend/package.json`, `docker-compose.yml`, CI/CD)

| Nhóm công nghệ | Tên & Phiên bản xác định | Vai trò thực tế | Vị trí sử dụng chính |
|---|---|---|---|
| **Ngôn ngữ & Framework** | TypeScript `^5.5.3` + React `^18.3.1` + `react-dom` `^18.3.1` | SPA giao diện Web quản trị & cổng PDA | `frontend/package.json:17-18,30` |
| **Routing** | `react-router-dom` `^6.25.1` | Điều hướng 13 route nội bộ + `/login` + `/register` | `frontend/package.json:19`, `App.tsx`, `AppRoutes.tsx` |
| **CSS & UI Styling** | Tailwind CSS `^3.4.6` + PostCSS `^8.4.39` + Autoprefixer `^10.4.19` + `lucide-react` `^0.417.0` | Giao diện responsive, layout Web & PDA, bộ icon Lucide | `frontend/package.json:15,27-29`, `index.css` |
| **Quản lý trạng thái** | React Built-in (`useState`, `useMemo`, `useTransition`, Context `NotificationContext`) + `localStorage`/`sessionStorage` + `CustomEvent` | Không dùng Redux/Zustand/React Query; đồng bộ kho đang chọn, thông báo, hội thoại AI | `NotificationContext.tsx`, `App.tsx`, `AppHeader.tsx` |
| **HTTP Client** | `axios` `^1.7.2` + trình duyệt `fetch` (cho SSE stream) | Gửi REST request qua `/api`, tự đính Bearer JWT & `X-Device-Fingerprint`, xử lý `401` | `frontend/package.json:12`, `src/services/api.ts`, `notificationService.ts` |
| **Biểu đồ & Trực quan hóa** | HTML/Tailwind + Inline SVG tự cài đặt (**không cài thư viện biểu đồ ngoài**) | Biểu đồ cột Nhập–Xuất 6 tháng, thanh sức chứa Zone, sơ đồ kho 2D, kệ dọc, bản đồ pick path | `DashboardPageV2.tsx`, `WarehouseFloorPlan2D.tsx`, `RackElevationGrid.tsx`, `WarehouseFloorMapSvg.tsx` |
| **Mã vạch & QR Code** | `jsbarcode` `^3.12.3` + `qrcode` `^1.5.4` + `html5-qrcode` `^2.3.8` + Web Audio API | Sinh tem CODE128/EAN13, sinh QR Code, quét camera/ảnh/keyboard wedge, âm thanh PDA | `frontend/package.json:13-14,16`, `BarcodeSvg.tsx`, `QrCodeSvg.tsx`, `CameraBarcodeScanner.tsx` |
| **Build Tool & Web Server** | Vite `^5.3.4` (`@vitejs/plugin-react` `^4.3.1`) + Node `20-alpine` + Nginx `alpine` | Đóng gói production static assets và reverse proxy `/api/` -> Backend | `frontend/package.json:26,31`, `frontend/Dockerfile`, `frontend/nginx.conf` |
| **Container & CI/CD** | Docker / Docker Compose + GitHub Actions (`self-hosted, Windows, X64` chạy `podman compose -p hkdn`) | Khởi chạy 5 container (`mysql`, `rabbitmq`, `redis`, `backend`, `frontend`), môi trường test `compose.test.yml`, auto-deploy nhánh `master` | `docker-compose.yml`, `compose.test.yml`, `Makefile`, `.github/workflows/deploy.yml` |

---

## 2. Kiến trúc tổng thể và Luồng xử lý

### 2.1. Kiến trúc ứng dụng
- **Tổng thể:** Ứng dụng web 3 tầng đóng gói container hóa:
  - **Presentation Tier:** React 18 SPA phục vụ bởi Nginx (cổng `3000 -> 80`), chia 2 trải nghiệm: Web quản trị (`AppSidebar` + `AppHeader`) và cổng thao tác hiện trường (`/operator` chế độ PDA `max-w-[480px]` hoặc Expanded). Nginx phục vụ SPA fallback (`try_files $uri $uri/ /index.html`) và proxy toàn bộ `/api/` sang `http://wms-backend:8080/api/v1/` (tắt buffering để hỗ trợ SSE).
  - **Application Tier:** Spring Boot 3.5 **Modular Monolith** (cổng `8080`, context-path `/api/v1`), tổ chức theo 7 module nghiệp vụ (`identity`, `masterdata`, `order`, `inventory`, `reporting`, `notification`, `smartquery`) dùng chung gói hạ tầng `common` (`config`, `exception`, `response`, `util`, `outbox`).
  - **Data & Infrastructure Tier:** MySQL `8.0` (`wms_db`, cổng `3307 -> 3306`, volume cố định `hkdn_wms_mysqldata`), Redis `7-alpine` (cổng `6379`), RabbitMQ `3-management-alpine` (AMQP `5672`, UI `15672`), và kết nối ngoài tới Google Gemini API + SMTP Gmail.

### 2.2. Các tầng xử lý trong Backend & Giao tiếp
1. **Security & Filter Layer:** `ApiRateLimitingFilter` -> `JwtAuthenticationFilter` -> Spring Security FilterChain -> `@PreAuthorize` method security.
2. **Controller Layer (`@RestController`):** Tiếp nhận HTTP, gắn `@Valid` cho DTO request, phân quyền mức vai trò (`hasRole`/`hasAnyRole`), trả về chuẩn `ApiResponse<T>` (`success`, `message`, `data`, `timestamp`) hoặc tệp nhị phân `.xlsx` / SSE stream.
3. **Service Layer (`@Service`, `@Transactional`):** Xử lý quy tắc nghiệp vụ, cách ly kho (`WarehouseAccessService`), khóa bi quan, phát thông báo nội bộ (`NotificationService.broadcast`) và gọi bất đồng bộ RabbitMQ (`ReportTaskProducer`) hoặc Gemini REST (`GeminiClient`).
4. **Repository / Persistence Layer (`JpaRepository` + `JdbcTemplate`):** Spring Data JPA (`hibernate.ddl-auto: validate`, `open-in-view: false`) giao tiếp với MySQL 8.0 (HikariCP); riêng Text-to-SQL trong `AiChatService` dùng `JdbcTemplate` thực thi câu `SELECT` đã kiểm duyệt AST.

### 2.3. Luồng xử lý một HTTP Request tiêu chuẩn
1. Frontend (`api.ts`) gửi request tới `/api/<resource>` qua Axios, đính kèm `X-Device-Fingerprint` và `Authorization: Bearer <jwt>`.
2. Nginx (`frontend/nginx.conf:15-28`) chuyển tiếp tới `http://wms-backend:8080/api/v1/<resource>`, bảo toàn `X-Real-IP`, `X-Forwarded-For`, `X-Device-Fingerprint`.
3. `ApiRateLimitingFilter` kiểm tra bộ đếm Redis `wms:ratelimit:api:ip:<ip>` (ngưỡng `3000` req/phút cho IP công cộng).
4. `JwtAuthenticationFilter` giải mã HS256 JWT (`JwtTokenProvider`), kiểm tra blacklist Redis + trạng thái active của `wms_user_session`, tải `User` từ DB, kiểm tra `isActive`/`expiresAt`/`mustChangePassword`, nạp `ROLE_*` và `Permission.code` vào `SecurityContextHolder`.
5. DispatcherServlet định tuyến vào `@RestController`, Hibernate Validator kiểm tra `@Valid`, Aspect kiểm tra `@PreAuthorize`.
6. Service mở giao dịch `@Transactional`, kiểm tra `WarehouseAccessService.requireWarehouseAccess(...)`, thực thi khóa `PESSIMISTIC_WRITE` (nếu có thay đổi tồn/đơn/phiên), lưu JPA xuống MySQL (nếu vi phạm check/trigger như `wms_stock_ledger` thì MySQL ném lỗi và transaction rollback).
7. Nếu có ngoại lệ (`BusinessException`, `MethodArgumentNotValidException`, `ConcurrencyFailureException`, `AccessDeniedException`...), `GlobalExceptionHandler` ánh xạ sang `ApiResponse.error(...)` với HTTP status tương ứng (`400`, `401`, `403`, `404`, `409`, `500`).
8. Axios nhận JSON; nếu `401`, interceptor xóa `localStorage` và chuyển về `/login?expired=true`; nếu `4xx/5xx` có `data.message`, gán trực tiếp vào `error.message` cho UI hiển thị.

### 2.4. Cơ chế bảo đảm tính nhất quán dữ liệu, Transaction & Design Patterns
- **Transaction & Concurrency:** `@EnableTransactionManagement`, `open-in-view: false`, dùng `LockModeType.PESSIMISTIC_WRITE` (`SELECT ... FOR UPDATE`) trên `User`, `InboundOrder`, `OutboundOrder`, `Location`, `ProductBatch`, `Inventory`, `InventoryAudit`, kết hợp `@Version` optimistic lock trên `Inventory` (`Inventory.java:36-39`), lock theo thứ tự `locationId` tăng dần trong `StockTransferService` để tránh deadlock, và kiểm tra `expectedStockedQty` (optimistic guard) trong `InboundService.executePutaway`.
- **Database Integrity:** 32 bảng InnoDB với Foreign Key (`RESTRICT`/`CASCADE`), Unique Constraints (`sku`, `barcode`, `order_code`, `uq_inventory_loc_batch`), `CHECK` constraints (`on_hand_qty >= reserved_qty`, `requested_qty >= allocated_qty >= picked_qty`), cột sinh tự động `STORED` ở bảng kiểm kê/điều chỉnh, và 2 trigger chặn sửa/xóa `wms_stock_ledger`.
- **Design Patterns thực tế:**
  - *Modular Monolith* chia theo domain package (`module/*`) + *Layered Architecture* (`Controller -> Service -> Repository -> Entity`).
  - *Standard API Envelope* (`ApiResponse<T>`) & *Centralized Exception Translation* (`GlobalExceptionHandler`).
  - *Mapper / DTO Pattern* (`UserMapper`, `outbound/inventory DTOs` — một số controller như `Inbound`/`Masterdata` còn trả thẳng Entity).
  - *Strategy / Policy Pattern* (chọn chiến lược xuất `FEFO` vs `FIFO` trên `Product.outboundStrategy`, `StorageConditionUtil`, `WarehouseAccessService`).
  - *Producer–Consumer Async Queue* (RabbitMQ `ReportTaskProducer` / `ReportTaskConsumer` + fallback đồng bộ).
  - *Circuit-Breaker / Fail-Open Fallback* (`RedisLoginAttemptService` fallback sang `LoginAttemptService` bộ nhớ cục bộ; `ApiRateLimitingFilter` fail-open khi Redis lỗi).
  - *Transactional Outbox Pattern (đã tạo khung nhưng chưa nối)*: `OutboxEvent`, `ProcessedEvent`, `OutboxEventRepository` tồn tại nhưng chưa được service nào gọi.

### 2.5. Kiến trúc tích hợp AI (Kora AI & AI SKU)
- **Tích hợp AI qua HTTP (`GeminiClient`):** Backend gọi Gemini `generateContent` qua Spring `RestClient` kèm danh sách fallback model (`RESILIENT_MODELS`), hỗ trợ cả `jsonMode` (cho Text-to-SQL) và vòng lặp `Function Calling` tối đa 4 vòng (cho chẩn đoán).
- **Hai luồng chính trong `smartquery`:**
  1. *Diagnostic Function Calling (`/smartquery/diagnose` & nhánh chẩn đoán của `/chat`):* `GeminiDiagnosticService` cung cấp 4 tool chỉ đọc trong `WmsDiagnosticTools` (`getOutboundOrderDiagnosis`, `getSkuStockBreakdown`, `getIncomingPipeline`, `getWarehouseExceptions`), tất cả đều đi qua `WmsWarehouseAccessGuard`.
  2. *Text-to-SQL có kiểm duyệt AST (`/smartquery/chat` & `/sanitize-sql`):* `AiChatService` sinh `SqlPlan` JSON -> `AiSqlGuard` (regex cấm + bắt buộc 2 view `v_stock_summary`, `v_expiring_batches`) -> `SqlAstSanitizer` (**JSqlParser 4.9**) kiểm tra chỉ cho `PlainSelect`, giới hạn `LIMIT <= 100` (mặc định `50`) và tiêm `warehouse_code` vào toàn bộ `WHERE`/subquery/CTE -> `JdbcTemplate` truy vấn DB -> Gemini tóm tắt kết quả. *(Lưu ý: `JdbcTemplate` hiện dùng datasource mặc định, chưa dùng user `ai_readonly` tạo ở `V2`.)*
- **Gợi ý SKU (`/masterdata/products/ai-suggest-sku`):** `AiSkuService` ưu tiên gọi `GeminiClient`, nếu không khả dụng sẽ tự động dùng bộ từ điển Regex 8 nhóm hàng hóa + `ensureUniqueSku` chống trùng SKU.

### 2.6. Sơ đồ kiến trúc tổng thể (Mermaid)

```mermaid
flowchart LR
    subgraph Client["Tầng Người Dùng (Browser / PDA)"]
        WebUI["React 18 Web Admin UI<br/>(Desktop / Mobile Responsive)"]
        PdaUI["Cổng PDA /operator<br/>(Barcode Wedge / html5-qrcode)"]
    end

    subgraph Proxy["Reverse Proxy (:3000 -> :80)"]
        Nginx["Nginx Alpine<br/>Static SPA + proxy /api/ -> :8080/api/v1/"]
    end

    subgraph Backend["Spring Boot 3.5 Modular Monolith (:8080, /api/v1)"]
        Filters["Filters: ApiRateLimitingFilter -> JwtAuthenticationFilter"]
        subgraph Modules["7 Domain Modules"]
            Id["identity (Auth, Session, RBAC, WarehouseAccess)"]
            Md["masterdata (Warehouse, Location, Product, Category, Supplier, AiSku)"]
            Ord["order (Inbound PO/QC/Putaway, Outbound SO/FEFO/Pick/Dispatch/RTV)"]
            Inv["inventory (Balances, Lock, Transfer, Blind Audit, Ledger)"]
            Rpt["reporting (ReportJob, ExcelStreamingWorker SXSSF)"]
            Notif["notification (In-memory SSE, EmailService SMTP)"]
            Ai["smartquery (Kora AI: Chat, Diagnose, WmsDiagnosticTools, SqlAstSanitizer)"]
        end
    end

    subgraph DataInfra["Hạ tầng Dữ liệu & Dịch vụ Ngoài"]
        MySQL[("MySQL 8.0 (:3307)<br/>wms_db: 32 bảng, 2 Views, 2 Triggers<br/>Volume: hkdn_wms_mysqldata")]
        Redis[("Redis 7 (:6379)<br/>JWT Blacklist, Login Lockout, Rate-Limit")]
        RMQ[("RabbitMQ 3 (:5672 / :15672)<br/>wms.report.exchange -> wms.report.task.queue")]
        Gemini["Google Gemini API<br/>(generateContent / Function Calling)"]
        SMTP["SMTP Server (Gmail :587)<br/>Password Reset OTP"]
    end

    WebUI & PdaUI -->|HTTPS/HTTP + SSE| Nginx
    Nginx --> Filters --> Modules
    Ord & Inv & Md & Id & Rpt -->|JPA / Hibernate + Pessimistic Lock| MySQL
    Ai -->|JdbcTemplate SELECT trên Views| MySQL
    Id & Filters -->|JWT Blacklist / Brute-force / IP Rate-limit| Redis
    Rpt <-->|Produce / Consume ReportTaskMessage| RMQ
    Ai & Md -->|RestClient| Gemini
    Notif -->|JavaMailSender| SMTP
```

---

## 3. Cấu trúc thư mục và phân tích thành phần mã nguồn

### 3.1. Cây thư mục dự án (đã loại bỏ `node_modules`, `target`, `dist`, `build`, `.git`)

```text
smart-wms/
├── .env / .env.example / .gitignore
├── .github/workflows/deploy.yml          # CI/CD Windows self-hosted (podman compose -p hkdn)
├── docker-compose.yml                    # Stack 5 container production/local
├── compose.test.yml                      # Stack kiểm thử Backend cô lập (MySQL 8 tmpfs + Maven test)
├── Makefile                              # Tiện ích up, down, logs, test, clean
├── docker/
│   ├── mysql/init/01-init-db.sql         # Khởi tạo schema wms_db utf8mb4_unicode_ci
│   └── rabbitmq/                         # definitions.json, rabbitmq.conf
├── docs/                                 # Báo cáo kiểm thử (docs/test-reports/, screenshots/) & docs/ai-handover/
├── scripts/e2e/                          # 7 kịch bản PowerShell E2E (run_all.ps1 + 5 nhóm + smoke)
├── backend/
│   ├── Dockerfile                        # Multi-stage maven:3.9-eclipse-temurin-25 -> jre-25-alpine
│   ├── pom.xml
│   └── src/
│       ├── main/resources/
│       │   ├── application.yml           # Context-path /api/v1, Flyway config (validate-on-migrate)
│       │   ├── application-dev.yml / application-prod.yml
│       │   └── db/migration/             # V1__init_schema.sql .. V5__partner_warehouse_cooperation.sql
│       ├── main/java/com/wms/
│       │   ├── WmsApplication.java
│       │   ├── common/
│       │   │   ├── config/               # RedisConfig, SecurityConfig, SwaggerOpenApiConfig
│       │   │   ├── constant/             # MessageConstants
│       │   │   ├── exception/            # BusinessException, ErrorCode, GlobalExceptionHandler
│       │   │   ├── outbox/               # OutboxEvent, ProcessedEvent, OutboxEventRepository (khung chưa dùng)
│       │   │   ├── response/             # ApiResponse<T>
│       │   │   └── util/                 # StorageConditionUtil
│       │   └── module/
│       │       ├── identity/             # Auth, User, Role, Permission, Session, Security Filters, WarehouseAccess
│       │       ├── masterdata/           # Warehouse, Location, Product, Category, Supplier, AiSkuService
│       │       ├── order/                # InboundService, OutboundService, OrderController, PO/SO/PickAllocation
│       │       ├── inventory/            # InventoryQuery, Audit, Lock, Transfer, WarehouseStock, StockLedger
│       │       ├── reporting/            # ReportJobController, RabbitMqConfig, Producer/Consumer, ExcelStreamingWorker
│       │       ├── notification/         # NotificationController, NotificationService (SSE), EmailService
│       │       └── smartquery/           # SmartQueryController, AiChatService, GeminiClient, DiagnosticTools, SqlAstSanitizer
│       └── test/java/com/wms/
│           ├── concurrency/              # InventoryLockingTest (1)
│           ├── integration/              # WarehouseLifecycleTest (2)
│           └── unit/                     # 8 Unit Test classes (62)
└── frontend/
    ├── Dockerfile / nginx.conf / index.html / package.json / tsconfig.json / vite.config.ts / tailwind.config.js
    └── src/
        ├── main.tsx / index.css
        ├── app/                          # App.tsx, AppHeader.tsx, AppRoutes.tsx, AppSidebar.tsx
        ├── components/                   # common/* (10 files), scanner/* (2 files)
        ├── constants/index.ts            # Config, storage keys, role labels, zones, statuses
        ├── services/                     # api.ts (Axios), printService.ts (A4 iframe print)
        └── features/                     # 14 feature folders
            ├── audit/                    # Kiểm kê & cân đối chênh lệch
            ├── auth/                     # Login, ForgotPassword OTP, FirstTimeChangePassword, IdleTimeout, Fingerprint
            ├── dashboard/                # DashboardPageV2
            ├── inbound/                  # Đơn nhập PO, nhận/QC, cất hàng Putaway, phiếu nhập
            ├── inventory/                # Tồn kho 4 chiều, thẻ kho Ledger, cảnh báo, chuyển vị trí
            ├── labels/                   # Trung tâm in nhãn Bin/Batch/Pallet & quét kiểm tra
            ├── masterdata/               # Chi nhánh kho, sơ đồ mặt bằng 2D, kệ dọc, ca làm việc
            ├── notifications/            # SSE Context, chuông thông báo, Toast
            ├── operator/                 # Cổng PDA /operator (5 tab + scanner wedge + sound)
            ├── outbound/                 # Đơn xuất SO/RTV, giữ chỗ FEFO, Pick Path SVG, phiếu xuất
            ├── products/                 # Sản phẩm, Nhà cung cấp, Danh mục, Import CSV, AI SKU
            ├── reporting/                # 5 mẫu Excel, tiến trình jobs bất đồng bộ
            ├── smartquery/               # Trang Kora AI, FloatingGeminiWidget, GeminiAssistantDrawer
            └── users/                    # Quản trị tài khoản, RBAC Matrix, phiên thiết bị, IP tin cậy
```

### 3.2. Phân tích trách nhiệm các nhóm thành phần

- **Controller (14 lớp):** `AuthController`, `ForgotPasswordController`, `UserController`, `UserSessionController` (`identity`); `WarehouseController`, `LocationController`, `ProductController`, `CategoryController`, `SupplierController` (`masterdata`); `OrderController` (`order`); `InventoryController` (`inventory`); `ReportJobController` (`reporting`); `NotificationController` (`notification`); `SmartQueryController` (`smartquery`). Tiếp nhận REST, kiểm tra DTO và `@PreAuthorize`, ủy quyền toàn bộ nghiệp vụ cho Service.
- **Service (33 tệp trong `service/`, `mq/`, `ai/`, `text2sql/`):** Gồm 9 cặp Interface + `*ServiceImpl` (`User`, `UserSession`, `Category`, `Location`, `Product`, `Supplier`, `Warehouse`, `InventoryAudit`, `InventoryQuery`), 14 class nghiệp vụ/tiện ích trực tiếp (`InboundService`, `OutboundService`, `WarehouseAccessService`, `LoginAttemptService`, `RedisLoginAttemptService`, `OtpService`, `RedisJwtBlacklistService`, `InventoryLockService`, `StockTransferService`, `WarehouseStockService`, `AiSkuService`, `EmailService`, `NotificationService`, `ExcelStreamingWorker`), 2 MQ (`ReportTaskProducer`, `ReportTaskConsumer`), 6 AI (`AiChatService`, `AiLlmProperties`, `AiSqlGuard`, `GeminiClient`, `GeminiDiagnosticService`, `WmsDiagnosticTools`, `WmsWarehouseAccessGuard` = 7 class trong `ai/` + `SqlAstSanitizer` trong `text2sql/`), và 1 `ApplicationRunner` (`LegacyProductSupplierBackfill`).
- **Repository (23 interface):** 22 repository nghiệp vụ (`User`, `Role`, `Permission`, `UserSession`, `UserWarehouseAccess`, `AuditLog`, `Warehouse`, `Location`, `Product`, `Category`, `Supplier`, `InboundOrder`, `OutboundOrder`, `PickAllocation`, `Inventory`, `ProductBatch`, `StockLedger`, `StockReservation`, `StockTransfer`, `InventoryAudit`, `StockAdjustment`, `ReportJob`) + `OutboxEventRepository`. Đảm nhận truy vấn JPQL và khóa bi quan `find...ForUpdate`.
- **Entity (28 lớp):** Ánh xạ 28 bảng dữ liệu thực (3 bảng nối `wms_role_permission`, `wms_user_role`, `wms_supplier_category` dùng `@JoinTable`, 1 bảng V5 `wms_supplier_warehouse` chưa ánh xạ JPA).
- **DTO (53 lớp trong Backend):** Tách Request DTO (`@Valid`) và Response DTO cho `identity`, `order`, `inventory`, `masterdata`, `reporting`, `notification`, `smartquery`. Lưu ý một số API của `InboundOrder`, `Masterdata` (`Warehouse`, `Location`, `Product`, `Category`, `Supplier`) và `AuthController.getMyProfile` trả thẳng JPA Entity.
- **Configuration, Security & Exception:** `SecurityConfig`, `RedisConfig`, `SwaggerOpenApiConfig`, `ApiRateLimitingFilter`, `JwtAuthenticationFilter`, `JwtTokenProvider`, `SecurityConstants`, `GlobalExceptionHandler`, `BusinessException`, `ErrorCode` (enum duy nhất ở Backend).
- **Mapper:** Chỉ có 1 class mapper chuyên biệt là `UserMapper` (`identity/mapper`); các module `order` và `inventory` chuyển đổi DTO trực tiếp bên trong `OutboundService`, `InventoryQueryServiceImpl`, `InventoryAuditServiceImpl`, `StockTransferService`.
- **Frontend Core (`App`, `Layout`, `Components`, `Hooks`, `Services`, `Routes`):**
  - *Routes:* 13 internal routes trong `AppRoutes.tsx` + `/login` + `/register` (redirect `/login`) trong `App.tsx`, ánh xạ 14 `*Page*.tsx`.
  - *Layout:* `App.tsx` bọc `<NotificationProvider>`, `<IdleTimeoutGuard>`, `<ToastNotificationContainer>`, `<AppSidebar>` + `<AppHeader>` cho Desktop, hoặc `<OperatorPortalPage>` độc lập cho `/operator`.
  - *Hooks:* 2 custom hooks trong `features/auth/hooks/`: `useLoginLockout.ts`, `useOtpInput.ts`.
  - *API Services:* 12 service files (`src/services/api.ts`, `printService.ts`, và 10 feature services: `authService`, `geolocationService`, `userService`, `warehouseService`, `locationService`, `warehouseShiftService`, `productService`, `inboundService`, `outboundService`, `inventoryService`, `auditService`, `reportService`, `notificationService`, `smartQueryApi`, `operatorService`).
  - *Utilities:* `deviceFingerprint.ts`, `permissionUtils.ts`, `warehouseRoutingEngine.ts`, `barcodeUtils.ts`, `productBadges.tsx`, `smartSkuGenerator.ts`, `userBadges.tsx`, `soundEffects.ts`, `scannerAudio.ts`.

---

## 4. Thống kê quy mô dự án (Section 3.18)

- **Phương pháp thống kê:** Quét đệ quy bằng PowerShell `Get-ChildItem` trên `D:\Project-Tot-Nghiep\smart-wms`, loại trừ toàn bộ `.git`, `node_modules`, `target`, `dist`, `build`, `.idea`, `.vscode`, `.agents`, `.postman`, `archify`, `gk`, `skills`. Đếm dòng vật lý bằng `Measure-Object -Line` (bao gồm cả dòng trống và chú thích; không đếm file sinh tự động).

| Chỉ số | Số lượng đo được | Ghi chú xác minh |
|---|---:|---|
| **Tổng số module nghiệp vụ Backend** | **7** (+ `common`) | `identity`, `masterdata`, `order`, `inventory`, `reporting`, `notification`, `smartquery` |
| **Tổng số feature folder Frontend** | **14** | `audit`, `auth`, `dashboard`, `inbound`, `inventory`, `labels`, `masterdata`, `notifications`, `operator`, `outbound`, `products`, `reporting`, `smartquery`, `users` |
| **Tổng số Role hệ thống** | **3** | `ROLE_ADMIN`, `ROLE_WAREHOUSE_MANAGER`, `ROLE_OPERATOR` |
| **Tổng số bảng cơ sở dữ liệu** | **32** (+ 2 Views, 2 Triggers) | 31 bảng trong `V1`, 1 bảng (`wms_supplier_warehouse`) trong `V5`; chưa tính `flyway_schema_history` |
| **Tổng số JPA Entity** | **28** | 26 Entity trong các module + `OutboxEvent`, `ProcessedEvent` |
| **Tổng số Controller** | **14** | Nằm trong 7 module nghiệp vụ |
| **Tổng số lớp/interface tầng Service & AI/MQ** | **43 tệp** | 9 interface + 9 `*ServiceImpl` + 14 service cụ thể + 1 `ApplicationRunner` + 2 MQ + 7 AI (`smartquery/ai`) + 1 `SqlAstSanitizer` |
| **Tổng số Repository** | **23** | 22 module repos + `OutboxEventRepository` |
| **Tổng số REST API Endpoint** | **114** handler (**115** URI) | `@PutMapping` `confirm-picking` và `start-picking` dùng chung 1 method trong `OrderController` |
| **Tổng số Route Frontend** | **15** (`13` nội bộ + `/login`, `/register`) | `AppRoutes.tsx` có 13 route + wildcard `*`; `App.tsx` có `/login` & `/register` |
| **Tổng số Page (`*Page*.tsx`)** | **14** | Tương ứng 13 màn hình sau đăng nhập + `LoginPage` |
| **Tổng số Java `enum` / nhóm trạng thái** | **1** enum (`ErrorCode`) / **11** nhóm status `String` | Tất cả trạng thái nghiệp vụ lưu `String` (không dùng `@Enumerated`) |
| **Tổng số lớp & bài kiểm thử** | **10** lớp Backend (**65** `@Test`) + **7** script E2E | 62 Unit + 2 Integration + 1 Concurrency; 7 file PowerShell E2E |
| **Tổng số file & dòng mã nguồn Backend chính** | **179** file `.java` / **15.308** dòng | Cộng thêm **8** file resources/SQL (**1.230** dòng) |
| **Tổng số file & dòng kiểm thử Backend** | **10** file `.java` / **1.664** dòng | `backend/src/test/java` |
| **Tổng số file & dòng mã nguồn Frontend** | **182** file (`.ts`/`.tsx`/`.css`) / **50.304** dòng | Trong `frontend/src/` (không tính `node_modules`/`dist`) |
| **Tổng số file & dòng Script E2E** | **7** file `.ps1` / **1.049** dòng | Trong `scripts/e2e/` |

---


## PHẦN II. TOÀN BỘ MODULE VÀ CHỨC NĂNG THỰC TẾ

> Đối chiếu toàn bộ 29 nhóm chức năng yêu cầu (và các thành phần phát hiện thêm) dựa trên **cả Frontend, Backend và Database**. Trạng thái hoàn thiện được phân loại nghiêm ngặt thành: **ĐÃ TRIỂN KHAI**, **TRIỂN KHAI MỘT PHẦN**, **CHƯA TRIỂN KHAI**, hoặc **CHƯA XÁC MINH**.

---

## Bảng tổng hợp mức độ triển khai theo danh sách đối chiếu

| STT | Nhóm chức năng đối chiếu | Trạng thái | Tóm tắt căn cứ thực tế |
|---:|---|---|---|
| 1 | Dashboard | **ĐÃ TRIỂN KHAI** | `DashboardPageV2.tsx`, tổng hợp từ `/inventory`, `/orders/*`, `/masterdata/*`, `/users/*` (không có Backend DashboardController riêng). |
| 2 | Quản lý người dùng | **ĐÃ TRIỂN KHAI** | `UserController`, `UserServiceImpl`, `UsersManagementPage.tsx` (lưu ý Manager thấy UI `/users` rộng hơn quyền Backend ở nút sửa/khóa). |
| 3 | Quản lý phân quyền & truy cập kho | **TRIỂN KHAI MỘT PHẦN** | Bảng RBAC `wms_role`/`wms_permission`/`wms_user_warehouse_access` chạy thật; tuy nhiên `@PreAuthorize` chỉ check `hasRole`, chưa check `hasAuthority`, và Frontend không lưu `permissions[]` khi login. |
| 4 | Quản lý kho hàng | **ĐÃ TRIỂN KHAI** | `WarehouseController`, `WarehouseServiceImpl`, `WarehousesManagementPage.tsx` (tạo kho tự sinh `ZONE_QUA`, bảo vệ `trustedIps`). |
| 5 | Quản lý khu vực và vị trí lưu trữ | **ĐÃ TRIỂN KHAI** | `LocationController`, `LocationServiceImpl`, `LocationLayoutPage.tsx` (2D Floor Plan + Rack Elevation + khóa/mở ô kệ). |
| 6 | Quản lý sản phẩm | **ĐÃ TRIỂN KHAI** | `ProductController`, `ProductServiceImpl`, `AiSkuService`, `ProductsPage.tsx` (thiếu nối nút toggle status/restore trên `ProductTable`). |
| 7 | Quản lý danh mục và đơn vị tính | **TRIỂN KHAI MỘT PHẦN** | Danh mục (`CategoryController`, `CategoryServiceImpl`, phân cấp cha-con) **ĐÃ TRIỂN KHAI**; Đơn vị tính (`unit`, `packagingUnit`, `conversionRate`) chỉ là thuộc tính chuỗi/số trên `wms_product`, không có bảng/module danh mục ĐVT riêng. |
| 8 | Quản lý nhà cung cấp | **ĐÃ TRIỂN KHAI** | `SupplierController`, `SupplierServiceImpl`, `SupplierTable.tsx` (mã `SUP-*` bất biến, gắn `wms_supplier_category`; chưa nối `V5 wms_supplier_warehouse`). |
| 9 | Quản lý khách hàng | **TRIỂN KHAI MỘT PHẦN** | Dùng chung bảng `wms_supplier` phân biệt bằng tiền tố mã `CUST-*` (không có bảng/controller khách hàng riêng), hoặc nhập tên khách hàng tự do khi tạo SO. |
| 10 | Quản lý nhập kho (Inbound) | **ĐÃ TRIỂN KHAI** | `OrderController`, `InboundService`, `InboundOrdersPage.tsx`. |
| 11 | Tiếp nhận hàng (Receiving) | **ĐÃ TRIỂN KHAI** | `PUT /orders/inbound/{id}/receive`, `ReceiveQcModal.tsx`, `InboundStagingTab.tsx` (kiểm soát dung sai 10%, giao tách đợt). |
| 12 | Cất hàng vào vị trí (Putaway) | **ĐÃ TRIỂN KHAI** | `POST /orders/inbound/suggest-location`, `/putaway`, `PutawayExecutionModal.tsx`, `PutawayTab.tsx` (kiểm tra tải trọng, điều kiện bảo quản, `expectedStockedQty`). |
| 13 | Quản lý xuất kho (Outbound) | **ĐÃ TRIỂN KHAI** | `OrderController`, `OutboundService`, `OutboundOrdersPage.tsx` (hỗ trợ đối tác hoặc khách ngoài 2–100 ký tự). |
| 14 | Phân bổ hàng (Allocation) | **ĐÃ TRIỂN KHAI** | `PUT /orders/outbound/{id}/allocate-fefo`, `performFefoAllocation`, `InventoryLockService` (`PESSIMISTIC_WRITE`). |
| 15 | Lấy hàng (Picking) | **ĐÃ TRIỂN KHAI** | `PUT /orders/outbound/{id}/confirm-picking` (`/start-picking`), `PickingExecutionModal.tsx`, `PickPathVisualizerModal.tsx`, `PickingFefoTab.tsx` (hỗ trợ short-pick). |
| 16 | Xuất hàng (Dispatch) | **ĐÃ TRIỂN KHAI** | `PUT /orders/outbound/{id}/dispatch`, trừ `on_hand` & `reserved`, ghi `wms_stock_ledger` (`OUTBOUND`). |
| 17 | Quản lý tồn kho (Inventory) | **ĐÃ TRIỂN KHAI** | `InventoryController`, `InventoryQueryServiceImpl`, `WarehouseStockService`, `InventoryLockService`, `InventoryBalancePage.tsx` (giữ chỗ/giải phóng thủ công). |
| 18 | Kiểm kê kho (Stocktake/Cycle Count) | **ĐÃ TRIỂN KHAI** | `InventoryAuditServiceImpl`, `AuditManagementPage.tsx`, `BlindCountTab.tsx` (Blind Count, Recount, SoD; riêng `includeEmptyBins` chưa hoạt động ở query). |
| 19 | Điều chỉnh tồn kho (Stock Adjustment) | **TRIỂN KHAI MỘT PHẦN** | Chỉ sinh tự động `StockAdjustment` trạng thái `APPROVED` khi `reconcileAudit` có chênh lệch; không có màn hình/API tạo phiếu điều chỉnh độc lập ngoài kiểm kê. |
| 20 | Chuyển kho và chuyển vị trí nội bộ | **TRIỂN KHAI MỘT PHẦN** | Chuyển vị trí **nội bộ trong cùng 1 kho** (`StockTransferService`) **ĐÃ TRIỂN KHAI**; **Chuyển hàng liên kho** giữa `WH01 -> WH02` **CHƯA TRIỂN KHAI** (bị chặn cứng `400`). |
| 21 | Trả hàng nhà cung cấp (RTV) | **ĐÃ TRIỂN KHAI** | Phân biệt qua mã đơn `RTV-*` trong `OutboundService` & `CreateOutboundModal`, lấy từ `ZONE_QUA` hoặc lô hết hạn/cách ly (`rtvEligibleQty`). |
| 22 | Quản lý chất lượng & cách ly (QC/Quarantine) | **ĐÃ TRIỂN KHAI** | QC khi nhận PO (`rejectedQty`), khu `ZONE_QUA` theo từng kho, phong tỏa lô `PUT /inventory/batches/{id}/quarantine` (`SafetyStockAlertsPanel.tsx`). *(Lưu ý: `rejectedQty` khi nhận PO không tự cộng vào tồn `ZONE_QUA`.)* |
| 23 | Quản lý lô hàng và hạn sử dụng | **ĐÃ TRIỂN KHAI** | `wms_product_batch`, FEFO/FIFO, `v_expiring_batches`, `/inventory/alerts/expiring`, `BatchLabelPrintSection.tsx`. |
| 24 | Lịch sử giao dịch tồn kho (Stock Ledger) | **ĐÃ TRIỂN KHAI** | `wms_stock_ledger` bất biến (`trg_ledger_no_update`, `trg_ledger_no_delete`), `/inventory/ledger*`, `RecentLedgerCard.tsx`, `StockLedgerModal.tsx`. |
| 25 | Báo cáo và thống kê | **ĐÃ TRIỂN KHAI** | `ReportJobController`, `ExcelStreamingWorker` (5 mẫu `.xlsx`), RabbitMQ queue + fallback đồng bộ, `ReportsRealPage.tsx`. |
| 26 | Thông báo và cảnh báo | **TRIỂN KHAI MỘT PHẦN** | Cảnh báo tồn (Safety Stock, Expiring, Slow-Moving) + SSE + Email OTP chạy thật; nhưng thông báo lưu RAM (mất khi restart), WebSocket không tồn tại dù Swagger ghi tên, nút test alert chưa nối UI. |
| 27 | Giao diện PDA cho nhân viên hiện trường | **ĐÃ TRIỂN KHAI** | `OperatorPortalPage.tsx` (`/operator`), 5 tab (`STAGING`, `PUTAWAY`, `PICKING`, `TRANSFER`, `AUDIT`), keyboard wedge, `html5-qrcode`, âm thanh PDA. |
| 28 | Trợ lý thông minh Kora AI | **ĐÃ TRIỂN KHAI** | `SmartQueryController`, `AiChatService`, `GeminiDiagnosticService`, `WmsDiagnosticTools`, `SqlAstSanitizer`, `SmartAssistantPage`, `FloatingGeminiWidget`, `GeminiAssistantDrawer` (yêu cầu có `GEMINI_API_KEY`; DB `ai_readonly` chưa gắn Java). |
| 29 | Trung tâm In Tem Nhãn (Phát hiện thêm) | **ĐÃ TRIỂN KHAI** | `BarcodePrintingPage.tsx` (`/labels`): in tem ô kệ (`CODE128`), tem lô (`QR` + `Barcode`), tem pallet (tạo mã client-side từ PO) với `LabelScannerInspectorModal`. |
| 30 | Quên mật khẩu OTP & Quản lý phiên đa thiết bị (Phát hiện thêm) | **ĐÃ TRIỂN KHAI** | `ForgotPasswordController` (Email SMTP OTP 3 phút, lưu RAM), `UserSessionController` (tối đa 2 thiết bị FIFO, thu hồi phiên, IP tin cậy). |
| 31 | Hợp tác đối tác theo từng kho (`V5 wms_supplier_warehouse`) & Transactional Outbox (`wms_outbox_event`) | **CHƯA TRIỂN KHAI** (chỉ có DB/Entity khung) | Bảng đã tạo trong `V5`/`V1`, chưa có logic nghiệp vụ hay truy vấn đọc/ghi nào trong Java/UI. |

---

## Chi tiết từng Module thực tế trong hệ thống

### Module 1: Dashboard điều hành (`dashboard`) — `ĐÃ TRIỂN KHAI`
- **Mục đích & Đối tượng:** Tổng hợp KPI tồn kho, sức chứa phân khu, lưu lượng nhập–xuất 6 tháng, công việc ưu tiên và lô cận hạn cho `ROLE_ADMIN` và `ROLE_WAREHOUSE_MANAGER`.
- **Giao diện & Thành phần:** `DashboardPageV2.tsx` (tuyến `/`).
- **Trường dữ liệu & Bộ lọc:** Toggle chế độ `SYSTEM` (quản trị hạ tầng, audit log) vs `OPERATIONS` (chỉ Admin thấy nút chuyển); lọc theo chi nhánh kho, kỳ (`THIS_MONTH`, `TODAY`, `7_DAYS`, `CUSTOM`, `ALL`), bảng xếp hạng Top SKU xuất (`QUANTITY` vs `VALUE`), modal chi tiết theo tháng & modal tất cả công việc ưu tiên.
- **API & Nguồn dữ liệu:** Không có controller `/dashboard` riêng; Frontend gọi tổng hợp `/masterdata/warehouses`, `/masterdata/locations/occupancy`, `/inventory`, `/inventory/alerts/expiring`, `/orders/inbound`, `/orders/outbound`, `/inventory/audit`, `/masterdata/products`, và thêm `/users`, `/users/audit-logs` cho Admin.
- **Ràng buộc & Ngoại lệ:** Fallback `(w.capacityPallets || 3000)` ở bảng Admin (`DashboardPageV2.tsx:1204`); hiển thị banner thử lại nếu `>= 3` API lõi lỗi.

### Module 2 & 3: Quản lý Người dùng, Phiên, RBAC & Phạm vi Kho (`identity`) — `ĐÃ TRIỂN KHAI` (RBAC động: `TRIỂN KHAI MỘT PHẦN`)
- **Mục đích & Đối tượng:** Quản trị vòng đời tài khoản, khóa/mở khóa, đặt lại mật khẩu, theo dõi thiết bị PDA/Web, cấu hình ma trận RBAC và IP tin cậy kho. Chủ yếu cho `ROLE_ADMIN` (và `ROLE_WAREHOUSE_MANAGER` xem danh sách nhân sự thuộc kho mình, tự quản lý phiên cá nhân `/users/me/sessions`).
- **Màn hình & File:** `UsersManagementPage.tsx` (`/users`), `LoginPage.tsx`, `UserProfileModal.tsx`, `PdaDeviceManagerTab.tsx`, `RbacMatrixModal.tsx`, `UserSecurityAuditModal.tsx`.
- **Chức năng & Thao tác:** Tạo tài khoản 3 bước, sửa hồ sơ/hạn tài khoản/kho được gán, khóa đơn lẻ & hàng loạt (`bulk-status`), đặt lại mật khẩu kèm ép đổi mật khẩu lần đầu (`mustChangePassword`), đổi mật khẩu cá nhân, ép đăng xuất (`force-logout`), thu hồi từng phiên hoặc phiên khác, xem nhật ký an ninh & 50 bản ghi audit gần nhất, xem/cập nhật ma trận 20 quyền, cập nhật `trusted_ips` (IPv4/CIDR).
- **API, Controller & Service:** `AuthController` (`/auth/*`), `ForgotPasswordController` (`/auth/forgot-password/*`), `UserController` (`/users/*`), `UserSessionController` (`/users/{id}/sessions*`, `/users/me/sessions*`, `/users/trusted-networks*`); xử lý bởi `UserServiceImpl`, `UserSessionServiceImpl`, `WarehouseAccessService`, `RedisLoginAttemptService`, `RedisJwtBlacklistService`, `OtpService`.
- **Entity & Bảng:** `User` (`wms_user`), `Role` (`wms_role`), `Permission` (`wms_permission`), `UserSession` (`wms_user_session`), `UserWarehouseAccess` (`wms_user_warehouse_access`), `AuditLog` (`wms_audit_log`), bảng nối `wms_user_role`, `wms_role_permission`.
- **Quy tắc & Ngoại lệ:**
  - Chặn tự khóa/hạ quyền chính mình, chặn khóa/xóa quyền/đổi mật khẩu root `admin`, chặn khóa Admin hoạt động cuối cùng.
  - Khóa đăng nhập lũy tiến sau 5 lần sai (`60s -> 180s -> 900s -> 3600s`); giới hạn 2 phiên đồng thời thu hồi theo FIFO (`KICKED_FIFO_BY_NEW_DEVICE`).
  - *Điểm chưa hoàn thiện đã phát hiện:* `JwtAuthenticationFilter` cắt sai prefix `/api/` trên `/api/v1/...` gây chặn người dùng đang bị ép `mustChangePassword`; `@PreAuthorize` chỉ kiểm tra `hasRole` nên cấu hình RBAC chi tiết ở `wms_role_permission` không chặn ở API; Frontend không lưu mảng `permissions` từ response đăng nhập.

### Module 4 & 5: Quản lý Kho hàng & Sơ đồ Vị trí Lưu trữ (`masterdata`) — `ĐÃ TRIỂN KHAI`
- **Mục đích & Đối tượng:** Quản lý mạng lưới chi nhánh kho (`WH01`–`WH04`+) và sơ đồ ô kệ 6 cấp cho `ADMIN` và `WAREHOUSE_MANAGER`.
- **Màn hình:** `WarehousesManagementPage.tsx` (`/warehouses`), `LocationLayoutPage.tsx` (`/layout`: chế độ `FLOOR_PLAN` 2D & `RACK_ELEVATION` 3D/mặt cắt + `BinDetailPanel`).
- **Thao tác & Bộ lọc:** Tạo/sửa kho (hỗ trợ tạo nhanh tài khoản quản lý ngay trong modal tạo kho), lọc theo vùng/loại/trạng thái, xem tỷ lệ lấp đầy từng ô kệ, khóa/mở ô kệ (`PATCH /locations/{id}/status`), kích hoạt chuyển vị trí ngay từ `BinDetailPanel`.
- **Controller & Service:** `WarehouseController` + `WarehouseServiceImpl`; `LocationController` + `LocationServiceImpl`.
- **Entity & Bảng:** `Warehouse` (`wms_warehouse`), `Location` (`wms_location`).
- **Quy tắc nghiệp vụ:**
  - Tạo kho mới tự động sinh ô cách ly `{code}-ZQ-QUA-R99-S01-B99` (`maxWeightKg = 5000.00`). Chỉ `ROLE_ADMIN` được tạo kho và sửa `trustedIps`.
  - Chặn ngưng hoạt động kho nếu còn tồn/giữ chỗ hoặc còn PO/SO mở.
  - Chặn khóa ô kệ `ZONE_QUA` hoặc ô còn `onHandQty > 0` / `reservedQty > 0`.
  - Trạng thái ô kệ tính động trong `LocationOccupancyDto`: `EMPTY`, `RESERVED`, `EXPIRING` (hết hạn hoặc `<= 30` ngày), `OCCUPIED`.

### Module 6, 7, 8 & 9: Sản phẩm, Danh mục, Đơn vị tính, Nhà cung cấp & Khách hàng (`masterdata`)
- **Phạm vi & Đối tượng:** Quản trị SKU, mã vạch EAN-13, giá vốn/giá bán, danh mục phân cấp, đối tác cung ứng/nhận hàng (`ADMIN`, `WAREHOUSE_MANAGER`).
- **Màn hình:** `ProductsPage.tsx` (`/products`) gồm 3 tab (`PRODUCTS`, `SUPPLIERS`, `CATEGORIES`) cùng 7 modal (bao gồm `ImportProductsModal` nhập CSV/JSON hàng loạt và `BarcodeLabelModal`).
- **Controller, Service & Bảng:** `ProductController`/`ProductServiceImpl`/`AiSkuService` (`wms_product`); `CategoryController`/`CategoryServiceImpl` (`wms_category`); `SupplierController`/`SupplierServiceImpl` (`wms_supplier`, `wms_supplier_category`).
- **Quy tắc nghiệp vụ:**
  - *Sản phẩm:* Auto sinh EAN-13 prefix `893` nếu bỏ trống; kiểm tra `safetyStock <= reorderPoint <= maxStock`; SKU bất biến; cấm sửa `unit`, `storageCondition`, `conversionRate`, `isBatchManaged`, `isExpiryManaged` khi đang có tồn hoặc lô; chỉ người có quyền `PRICE_VIEW` mới xem/sửa được `purchasePrice`, `sellingPrice`; soft-delete chặn khi còn tồn/đơn mở; hard-delete chỉ cho `ROLE_ADMIN` khi chưa phát sinh bất kỳ tham chiếu nào.
  - *Danh mục:* Chặn vòng lặp cha-con (`validateParentCategory`), chặn khóa/xóa khi còn danh mục con hoặc sản phẩm.
  - *Đối tác (Nhà cung cấp & Khách hàng):* Dùng chung bảng `wms_supplier`; mã bắt đầu bằng `SUP-` là nhà cung cấp, `CUST-` là khách hàng B2B (ngoài ra đơn xuất `SO` cho phép nhập tự do tên khách hàng 2–100 ký tự mà không lưu vào `wms_supplier`). Mã đối tác khóa sửa sau khi tạo; gán nhóm hàng qua `wms_supplier_category`. Bảng `wms_supplier_warehouse` (V5) tồn tại trong DB nhưng chưa được đọc/ghi ở tầng ứng dụng.
  - *Đơn vị tính:* Chỉ lưu dạng thuộc tính trên `wms_product` (`unit`, `packaging_unit`, `conversion_rate`), không có danh mục ĐVT riêng.

### Module 10, 11 & 12: Nhập kho, Tiếp nhận QC & Cất hàng Putaway (`order`) — `ĐÃ TRIỂN KHAI`
- **Đối tượng:** `ADMIN`, `WAREHOUSE_MANAGER` (tạo/đóng đơn PO); cả 3 vai trò gồm `OPERATOR` (tiếp nhận/QC, gợi ý ô kệ, cất hàng Putaway).
- **Màn hình:** `InboundOrdersPage.tsx` (`/inbound` + `CreatePoModal`, `ReceiveQcModal`, `PutawayExecutionModal`, `InboundDetailModal`, `InboundVoucherModal`) và `/operator` tab `1` (`InboundStagingTab`), tab `2` (`PutawayTab`).
- **API & Xử lý:** `OrderController` -> `InboundService`. Bảng `wms_inbound_order`, `wms_inbound_order_item`, `wms_product_batch`, `wms_inventory`, `wms_stock_ledger`.
- **Quy tắc chính:** Dung sai nhận vượt mặc định `10%` (`over_delivery_tolerance_pct`); trừ `rejected_qty` trước khi tính `remainingQty`; sản phẩm quản lý HSD bắt buộc `expiry_date >= today`; gợi ý kệ từ chối `ZONE_QUA` và ưu tiên tầng `S01` cho hàng `> 100kg`; `executePutaway` kiểm tra `StorageConditionUtil`, `max_weight_kg` và `expectedStockedQty` (`409 CONCURRENCY_CONFLICT`).

### Module 13, 14, 15, 16 & 21: Xuất kho, Phân bổ FEFO, Picking, Dispatch & Xuất trả RTV (`order`) — `ĐÃ TRIỂN KHAI`
- **Đối tượng:** `ADMIN`, `WAREHOUSE_MANAGER` (tạo SO/RTV, phân bổ giữ chỗ FEFO, hủy đơn); cả 3 vai trò gồm `OPERATOR` (xác nhận lấy hàng Picking, xuất kho Dispatch).
- **Màn hình:** `OutboundOrdersPage.tsx` (`/outbound` + `CreateOutboundModal`, `OutboundDetailModal`, `PickingExecutionModal`, `PickPathVisualizerModal`, `WarehouseFloorMapSvg`, `OutboundVoucherModal`) và `/operator` tab `3` (`PickingFefoTab`).
- **API & Xử lý:** `OrderController` -> `OutboundService` + `WarehouseStockService` + `InventoryLockService`. Bảng `wms_outbound_order`, `wms_outbound_order_item`, `wms_pick_allocation`, `wms_stock_reservation`, `wms_inventory`, `wms_stock_ledger`.
- **Quy tắc chính:**
  - Phân biệt SO vs RTV dựa trên tiền tố `orderCode` bắt đầu bằng `RTV-`. SO có thể gắn `partnerId` (không phải `SUP-` nếu đang có `CUST-`) hoặc nhập `customerName` ngoài danh mục; RTV cấm chọn đối tác `CUST-*` và chỉ phân bổ hàng từ `ZONE_QUA` hoặc lô non-`ACTIVE`/hết hạn (`rtvEligibleQty`).
  - Hỗ trợ `FEFO` (mặc định) và `FIFO` (`Product.outboundStrategy`), khóa `PESSIMISTIC_WRITE` trên `wms_inventory`, hỗ trợ **Short-pick** (giải phóng phần thiếu) và hủy đơn khi đang `PICKING` (giải phóng giữ chỗ + ghi chú `[YÊU CẦU TRẢ HÀNG VỀ KỆ - PUTBACK]` + phát cảnh báo `ERROR`).

### Module 17, 19, 20, 22, 23 & 24: Tồn kho, Khóa/Giữ chỗ, Điều chuyển, Cách ly, Lô/HSD & Sổ cái (`inventory`) — `ĐÃ TRIỂN KHAI` (Điều chuyển liên kho: `CHƯA TRIỂN KHAI`)
- **Màn hình:** `InventoryBalancePage.tsx` (`/inventory`: 4 tab `balance` [xem theo sản phẩm/vị trí/lô/tuổi tồn], `ledger`, `alerts`, `transfer`) và `/operator` tab `4` (`StockTransferTab`).
- **Controller & Service:** `InventoryController` -> `InventoryQueryServiceImpl`, `WarehouseStockService`, `InventoryLockService`, `StockTransferService`.
- **Bảng:** `wms_inventory`, `wms_product_batch`, `wms_stock_ledger`, `wms_stock_reservation`, `wms_stock_transfer`.
- **Quy tắc chính:**
  - `InventoryLockService` hỗ trợ giữ/nhả tồn thủ công (`/inventory/reserve`, `/release`), nhưng bảo vệ phần giữ chỗ gắn với `StockReservation` đang `RESERVED` (không cho giải phóng thủ công phần đang giữ cho đơn SO).
  - Phong tỏa lô (`PUT /inventory/batches/{id}/quarantine`) bị chặn nếu lô đang có `reservedQty > 0`.
  - Chuyển vị trí (`POST /inventory/transfers`) chỉ cho cùng `warehouseId`; lô hết hạn/cách ly chỉ được chuyển tới ô cách ly; ghi đúng 2 dòng sổ cái `TRANSFER` (`-qty` nguồn, `+qty` đích).
  - Sổ cái `wms_stock_ledger` bất biến (`@Immutable` + MySQL trigger).

### Module 18 & 19 (một phần): Kiểm kê mù (Blind Count) & Điều chỉnh tồn (`inventory`) — `ĐÃ TRIỂN KHAI`
- **Màn hình:** `AuditManagementPage.tsx` (`/audit` + `CreateAuditSessionModal` có `previewScope`, `AuditCountingModal`, `AuditDiscrepancyModal`) và `/operator` tab `5` (`BlindCountTab`).
- **Controller & Service:** `InventoryController` -> `InventoryAuditServiceImpl`. Bảng `wms_inventory_audit`, `wms_inventory_audit_item`, `wms_stock_adjustment`, `wms_stock_adjustment_item`.
- **Quy tắc chính:** Hỗ trợ phạm vi `ALL`/`ZONE`/`BIN`/`SKU`; ẩn `systemQty`, `differenceQty` với `OPERATOR` trước khi duyệt nếu `isBlindCount=true`; bắt buộc SoD giữa người đếm vòng 1 (`countedBy`), người phúc tra (`recountedBy`) và người phê duyệt (`reconcileAudit`); phát hiện trôi tồn (`CONCURRENCY_CONFLICT`) nếu `onHandQty != systemQty` tại thời điểm duyệt; tự động sinh `StockAdjustment` (`APPROVED`) và bút toán `ADJUSTMENT` khi có chênh lệch. *(Hạn chế: `includeEmptyBins` không hoạt động do query lọc `onHandQty > 0`; `isIndependentVerificationRequired` không chặn duyệt khi chưa recount; `StockAdjustment` chưa có luồng tạo độc lập.)*

### Module 25: Báo cáo & Thống kê (`reporting`) — `ĐÃ TRIỂN KHAI`
- **Màn hình:** `ReportsRealPage.tsx` (`/reports`) chỉ dành cho `ADMIN` và `WAREHOUSE_MANAGER`.
- **API & Hạ tầng:** `ReportJobController`, `RabbitMqConfig`, `ReportTaskProducer`, `ReportTaskConsumer`, `ExcelStreamingWorker` (`SXSSFWorkbook`), `wms_report_job`.
- **Tính năng:** 5 mẫu báo cáo Excel (`RPT-LEDGER`, `RPT-INBOUND`, `RPT-EXPIRY`, `RPT-SLOTTING`, `RPT-FULFILLMENT`), chạy bất đồng bộ qua RabbitMQ (có fallback đồng bộ khi queue lỗi) hoặc tải trực tiếp; ẩn cột `Đơn giá` thành `"***"` trên `RPT-INBOUND` nếu thiếu quyền `PRICE_VIEW`; file tạm trên server bị xóa ngay sau khi gửi nên thao tác tải lại từ lịch sử (`/jobs/{id}/download`) thực chất sinh lại từ dữ liệu hiện tại.

### Module 26: Thông báo & Cảnh báo (`notification`) — `TRIỂN KHAI MỘT PHẦN`
- **Thành phần:** `NotificationController`, `NotificationService`, `EmailService`, `NotificationContext.tsx`, `NotificationCenterDropdown.tsx`, `ToastNotificationContainer.tsx`.
- **Thực tế triển khai:**
  - **Cảnh báo tồn kho API:** 3 API `/inventory/alerts/safety-stock`, `/expiring`, `/slow-moving` hoạt động đầy đủ dựa trên DB thật.
  - **Thông báo real-time:** Dùng **SSE** (`GET /notifications/stream`, tối đa 6 kết nối/user, 3 phút timeout) + lưu tối đa 50 thông báo & trạng thái đã đọc **trong RAM** (mất khi restart). **Không có WebSocket/STOMP** dù tiêu đề Swagger có nhắc tên. Che thông báo `AUDIT_DISCREPANCY` / `blindProtected` với `OPERATOR` và lọc theo kho.
  - **Email:** Chỉ có `sendOtpEmail` cho luồng quên mật khẩu; chưa gửi email cảnh báo tồn/đơn hàng.

### Module 27 & 29: Cổng PDA Hiện trường (`/operator`) & Trung tâm In Tem Nhãn (`/labels`) — `ĐÃ TRIỂN KHAI`
- **Cổng PDA (`/operator`):** `OperatorPortalPage.tsx` cho phép cả 3 role truy cập, mặc định cho `ROLE_OPERATOR`. Gồm 5 tab tương ứng 5 nghiệp vụ hiện trường (`1` Receiving/Staging, `2` Putaway, `3` Picking FEFO & Dispatch, `4` Transfer, `5` Blind Count), hỗ trợ 2 bố cục `PDA` (`max-w-[480px]`) / `EXPANDED`, phím tắt `1`–`5`, `F1`/`Ctrl+K`, nhận dữ liệu máy quét hardware wedge (<150ms + Enter), `CameraBarcodeScanner` (`html5-qrcode`) và âm thanh phản hồi Web Audio.
- **In Tem Nhãn (`/labels`):** `BarcodePrintingPage.tsx` (không có Backend controller riêng, lấy dữ liệu từ `/masterdata/locations`, `/inventory`, `/orders/inbound`), dùng `jsbarcode` + `qrcode` và `printService.ts` in khổ nhiệt `100x60mm` hoặc `A4`. Pallet label được tạo mã động phía client (`PLT-{poCode}-{idx}`).

### Module 28: Trợ lý thông minh Kora AI (`smartquery`) — `ĐÃ TRIỂN KHAI`
- **Thành phần:** `SmartQueryController` (`/smartquery/chat`, `/diagnose`, `/sanitize-sql`), `AiChatService`, `GeminiDiagnosticService`, `WmsDiagnosticTools`, `GeminiClient`, `AiSqlGuard`, `SqlAstSanitizer`, `WmsWarehouseAccessGuard`. Giao diện gồm `SmartAssistantPage.tsx`, `FloatingGeminiWidget.tsx`, `GeminiAssistantDrawer.tsx`.
- **Thực tế:** Hoạt động đầy đủ khi có `GEMINI_API_KEY`; nếu thiếu key thì ném lỗi `400` (không có rule-based offline fallback cho chat/diagnose). Lịch sử chat lưu theo username trong `localStorage` phía client. Chi tiết đầy đủ xem tại Phần VIII trong tài liệu này.

---


## PHẦN III. LUỒNG NGHIỆP VỤ CỐT LÕI VÀ TRẠNG THÁI HỆ THỐNG

> Bao phủ đầy đủ **Mục 3.7 (Các luồng nghiệp vụ cốt lõi A–F)** và **Mục 3.9 (Phân tích trạng thái nghiệp vụ & Enum)** đối chiếu trực tiếp trên `InboundService.java`, `OutboundService.java`, `InventoryAuditServiceImpl.java`, `StockTransferService.java`, `InventoryQueryServiceImpl.java`, `WarehouseStockService.java`, `StorageConditionUtil.java`, `OrderController.java`, `InventoryController.java` và `ErrorCode.java`.

---

## PHẦN I. CÁC LUỒNG NGHIỆP VỤ CỐT LÕI (A–F)

### A. Quy trình Nhập kho (Inbound -> QC Receiving -> Putaway)

#### 1. Tóm tắt thông số quy trình
- **Tác nhân:** `ROLE_ADMIN`, `ROLE_WAREHOUSE_MANAGER` (tạo PO, đóng PO); `ROLE_ADMIN`, `ROLE_WAREHOUSE_MANAGER`, `ROLE_OPERATOR` (tiếp nhận/QC tại Staging, gợi ý vị trí, cất hàng Putaway).
- **Điều kiện bắt đầu:** Kho đích đang hoạt động (`isActive = true`), người dùng được phân quyền kho, nhà cung cấp đang hoạt động (`code` không bắt đầu bằng `CUST-`), các sản phẩm ở trạng thái hoạt động (không `DISCONTINUED`, không `SUSPENDED`, không bị soft-delete) và có liên kết hợp lệ với nhà cung cấp.
- **Lưu ý thực tế:** Hệ thống **không có bước "Xác nhận/Duyệt PO" riêng** — PO vừa tạo ở trạng thái `PENDING` là có thể tiếp nhận hàng ngay (`InboundService.java:110, 217`).

#### 2. Các bước xử lý chi tiết & Trạng thái

| Bước | Hành động & API | Tác nhân | Đầu vào chính | Trạng thái trước -> sau | Thay đổi DB & Kiểm tra chính | Ngoại lệ chính |
|---:|---|---|---|---|---|---|
| **1** | **Khởi tạo đơn nhập**<br>`POST /api/v1/orders/inbound` | `ADMIN`, `WAREHOUSE_MANAGER` | `warehouseId`, `supplierId`, `expectedDate`, `notes`, `items[{productId, expectedQty, batchNumber, manufactureDate, expiryDate, overDeliveryTolerancePct, unitPrice}]` | *(Chưa tồn tại)* -> PO: `PENDING`; Item: `PENDING` | Ghi `wms_inbound_order`, `wms_inbound_order_item`. Sinh mã `PO-{ms % 1e6}` nếu trống. Kiểm tra `PRICE_VIEW` nếu sửa `unitPrice`. Tính cảnh báo tải trọng Zone (chỉ log `WARN`, không chặn). | `400` nếu SP ngưng KD/tạm ngưng hoặc khác NCC; `403` nếu sai quyền kho hoặc thiếu `PRICE_VIEW`. |
| **2** | **Tiếp nhận & Kiểm định QC**<br>`PUT /api/v1/orders/inbound/{id}/receive` | `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` | `items[{inboundOrderItemId, receivedQty, rejectedQty, batchNumber, manufactureDate, expiryDate}]` | PO: `PENDING` / `PARTIALLY_STOCKED` -> `RECEIVED` (nếu còn hàng đạt chờ cất) hoặc `CLOSED_NO_STOCK` (nếu từ chối 100% và chưa từng cất). Item -> `RECEIVED`/`PARTIAL`/`COMPLETED` | Khóa bi quan `InboundOrder`. Bắt buộc gửi đủ mọi dòng PO. `sum(receivedQty) > 0`; `rejectedQty <= receivedQty`. Kiểm tra dung sai: `netAccepted <= expectedQty * (1 + tol/100)`. Nếu SP quản lý HSD: bắt buộc `expiryDate >= today`. Cập nhật `received_qty`, `rejected_qty`, `batch_number`, `expiry_date`. *(Chưa tạo `wms_inventory` hay `wms_stock_ledger`.)* | `400` vượt dung sai (`> 110%`), hết hạn, lô trùng đã khóa (`!= ACTIVE`) hoặc lệch `expiryDate`. |
| **3** | **Gợi ý vị trí cất hàng**<br>`POST /api/v1/orders/inbound/suggest-location` | `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` | `warehouseId`, `productId`, `quantity`, `excludeLocationIds` | Không đổi DB | Loại bỏ `ZONE_QUA`, ô ngưng hoạt động, ô đã loại trừ và ô vượt `maxWeightKg`. Khớp `StorageConditionUtil.validateBinCompatibility`. Nếu tổng nặng `> 100 kg` ưu tiên kệ tầng thấp `shelf == "S01"`, sắp xếp `aisle`, `shelf`. | `400` nếu không còn ô đạt chuẩn bảo quản hoặc quá tải trọng. |
| **4** | **Cất hàng vào ô kệ (Putaway)**<br>`POST /api/v1/orders/inbound/putaway` | `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` | `orderId`, `orderItemId`, `productId`, `locationId`, `quantity`, `expectedStockedQty` | PO: `RECEIVED` / `PARTIALLY_STOCKED` -> `STOCKED` (đủ `expectedQty`), hoặc `PARTIALLY_STOCKED` (cất xong hàng đạt nhưng thiếu so với `expectedQty`). Item -> `PARTIAL` / `COMPLETED` | Khóa PO & `Location`. Chặn nếu `expectedStockedQty != stockedQty` (`409 CONCURRENCY_CONFLICT`). Kiểm tra `0 < qty <= remainingQty`, `StorageConditionUtil`, `maxWeightKg`. Tìm/tạo `wms_product_batch` (`ACTIVE`). Khóa `wms_inventory`, tăng `on_hand_qty += qty`. Ghi `wms_stock_ledger` (`INBOUND`, `+qty`). Cộng `stocked_qty`. Phát SSE `INBOUND_ORDER_STOCKED` khi toàn bộ dòng hết hàng chờ. | `409` thao tác cất trùng; `400` sai điều kiện bảo quản hoặc quá tải ô kệ. |
| **5** | **Đóng sớm / Hủy PO**<br>`PUT /api/v1/orders/inbound/{id}/close?reason=...` | `ADMIN`, `WAREHOUSE_MANAGER` | `id`, `reason` | PO: `PENDING` / `RECEIVED` / `PARTIALLY_STOCKED` -> `SHORT_CLOSED` (nếu đã cất `> 0`) hoặc `CANCELLED` (nếu chưa cất) | Khóa PO. Cấm đóng nếu còn hàng đạt chưa cất (`remainingQty > 0` tại Staging) hoặc đã ở trạng thái kết thúc. Chuyển tất cả item còn lại sang `COMPLETED`. | `400` nếu còn hàng ở Staging chưa Putaway hoặc đơn đã kết thúc. |

```mermaid
flowchart TD
    Start([Bắt đầu: Tạo PO<br/>POST /orders/inbound]) --> PENDING[PO: PENDING]
    PENDING -->|PUT /receive<br/>Có hàng đạt QC| RECEIVED[PO: RECEIVED<br/>Hàng đạt nằm ở Staging]
    PENDING -->|PUT /receive<br/>Từ chối QC 100%| CLOSED_NO[PO: CLOSED_NO_STOCK<br/>0 tồn, 0 sổ cái]
    PENDING -->|PUT /close<br/>Chưa nhận hàng| CANCELLED[PO: CANCELLED]
    RECEIVED -->|POST /putaway<br/>Còn dòng khác ở Staging| PARTIAL[PO: PARTIALLY_STOCKED]
    PARTIAL -->|PUT /receive đợt tiếp| RECEIVED
    RECEIVED -->|POST /putaway xong hết<br/>Tổng cất+lỗi >= dự kiến| STOCKED[PO: STOCKED]
    RECEIVED -->|POST /putaway xong hết<br/>Nhưng thiếu so với dự kiến| PARTIAL
    PARTIAL -->|PUT /close<br/>Staging = 0, đã cất > 0| SHORT_CLOSED[PO: SHORT_CLOSED]
```

---

### B. Quy trình Xuất kho (Outbound SO -> FEFO Allocate -> Picking/Short-pick -> Dispatch / Cancel & Putback)

#### 1. Tóm tắt thông số quy trình
- **Tác nhân:** `ROLE_ADMIN`, `ROLE_WAREHOUSE_MANAGER` (tạo SO, phân bổ giữ chỗ FEFO, hủy đơn); `ROLE_ADMIN`, `ROLE_WAREHOUSE_MANAGER`, `ROLE_OPERATOR` (lấy hàng Picking, xuất kho Dispatch).
- **Điều kiện bắt đầu:** Kho đang hoạt động, sản phẩm đang hoạt động (không bị soft-delete và không `DISCONTINUED`; cho phép `SUSPENDED` bán nốt tồn kho), `requestedQty <= availableQty` tại kho xuất.

#### 2. Các bước xử lý chi tiết

| Bước | Hành động & API | Tác nhân | Đầu vào chính | Trạng thái trước -> sau | Thay đổi DB & Logic nghiệp vụ | Ngoại lệ chính |
|---:|---|---|---|---|---|---|
| **1** | **Khởi tạo đơn xuất SO**<br>`POST /api/v1/orders/outbound` | `ADMIN`, `WAREHOUSE_MANAGER` | `warehouseId`, `partnerId` (tuỳ chọn) hoặc `customerName` (2–100 ký tự), `requiredDate`, `notes`, `items[{productId, requestedQty, unitPrice}]` | *(Chưa có)* -> Order: `PENDING`; Item: `PENDING` | Kiểm tra không trùng `productId`. Nếu có `partnerId`, xác thực đối tác đang hoạt động và ghi đè `customerName = partner.name`. Kiểm tra tồn khả dụng tổng hợp của kho (`WarehouseStockService`). Lưu `wms_outbound_order` + `wms_outbound_order_item`. *(Chưa trừ tồn, chưa giữ chỗ.)* | `400` nếu thiếu đối tác & tên khách hàng, hoặc vượt `availableQty`. |
| **2** | **Phân bổ & Giữ chỗ lô hàng**<br>`PUT /api/v1/orders/outbound/{id}/allocate-fefo` | `ADMIN`, `WAREHOUSE_MANAGER` | `id` | Order: `PENDING` -> `ALLOCATED`; Item -> `ALLOCATED`; `PickAllocation` -> `ALLOCATED`; `StockReservation` -> `RESERVED` | Khóa bi quan SO. Giải phóng giữ chỗ cũ (nếu có). Chọn chiến lược `FIFO` hoặc `FEFO` (`Product.outboundStrategy`). Lọc lô `ACTIVE` còn hạn, ô kệ active, ngoài `ZONE_QUA`. Khóa từng dòng `wms_inventory`, tăng `reserved_qty`, tạo `wms_pick_allocation` và `wms_stock_reservation` (`expiresAt = +24h`). Phát SSE `OUTBOUND_ORDER_ALLOCATED`. | `409 INSUFFICIENT_STOCK` nếu tại thời điểm khóa không đủ tồn khả dụng -> rollback toàn bộ. |
| **3** | **Lấy hàng & Short-pick**<br>`PUT /api/v1/orders/outbound/{id}/confirm-picking` (`/start-picking`) | `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` | `ConfirmPickingRequest{pickerName, notes, items[{pickAllocationId / orderItemId, pickedQty}]}` (tuỳ chọn) | Order: `ALLOCATED`/`PICKING` -> `PICKING`; Item -> `PICKING` (hoặc `CANCELLED` nếu pick=0); `PickAllocation` -> `PICKING`/`CANCELLED` | Khóa SO. Nếu `request == null/rỗng`, mặc định pick 100% `allocatedQty`. Nếu **Short-pick** (`pickedQty < allocatedQty`): gọi `InventoryLockService.releaseStock` trả chênh lệch vào `availableQty`, cập nhật `StockReservation` (`reserved_qty = pickedQty` hoặc `RELEASED` nếu `pickedQty == 0`). Nếu `pickedQty == 0`, đặt `PickAllocation.status = CANCELLED` nhưng giữ `allocated_qty > 0` vì ràng buộc DB CHECK. Yêu cầu tổng pick cả đơn `> 0`. Phát SSE `OUTBOUND_ORDER_PICKING`. | `400` nếu picked > allocated hoặc tổng pick toàn đơn = 0. |
| **4** | **Xuất kho (Dispatch)**<br>`PUT /api/v1/orders/outbound/{id}/dispatch` | `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` | `id` | Order: `PENDING`/`ALLOCATED`/`PICKING` -> `DISPATCHED`; Item -> `SHIPPED`; `PickAllocation` & `StockReservation` -> `PICKED` | Khóa SO. Nếu đơn đang `PENDING` (xuất thẳng), tự chạy `performFefoAllocation` trước. Lặp từng `PickAllocation` chưa hủy: `deduct = pickedQty > 0 ? pickedQty : allocatedQty`. Khóa `wms_inventory`, kiểm tra lại ô active, không `QUA`, lô hợp lệ, `onHandQty >= deduct`, `reservedQty >= deduct`. Trừ đồng thời `onHandQty -= deduct` và `reservedQty -= deduct`. Ghi `wms_stock_ledger` (`OUTBOUND`, `-deduct`). Phát SSE `OUTBOUND_ORDER_DISPATCHED`. | `409` thiếu tồn thực/giữ chỗ; `400` nếu lô vừa bị phong tỏa/hết hạn trước khi dispatch. |
| **5** | **Hủy đơn & Hoàn hàng (Putback)**<br>`PUT /api/v1/orders/outbound/{id}/cancel` | `ADMIN`, `WAREHOUSE_MANAGER` | `id` | Order: `PENDING`/`ALLOCATED`/`PICKING` -> `CANCELLED`; `PickAllocation` -> `CANCELLED`; `StockReservation` -> `RELEASED` | Cấm hủy đơn `DISPATCHED` hoặc `CANCELLED`. Giải phóng toàn bộ giữ chỗ qua `releaseStock`. Nếu trước đó đơn ở trạng thái **`PICKING`**, nối vào `order.notes` cảnh báo `[YÊU CẦU TRẢ HÀNG VỀ KỆ - PUTBACK]` và phát thông báo mức `ERROR`. *(Chưa có bước/API xác nhận thủ kho đã đặt hàng lại lên kệ.)* | `400` nếu đơn đã `DISPATCHED` hoặc `CANCELLED`. |

---

### C. Quy trình Kiểm kê và Điều chỉnh tồn kho (Cycle Count / Blind Audit -> Recount -> Reconcile)

- **Tác nhân:** `ADMIN`, `WAREHOUSE_MANAGER` (xem trước phạm vi, tạo đợt kiểm kê, hủy, duyệt cân đối); `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` (nhập số đếm vòng 1 & phúc tra).
- **Quy trình 4 bước:**
  1. **Xem trước & Tạo đợt kiểm kê** (`POST /inventory/audit/preview`, `POST /inventory/audit`): Chụp snapshot các dòng `wms_inventory` có `on_hand_qty > 0` tại kho (lọc theo `ALL`, `ZONE`, `BIN`, `SKU` phân tách dấu phẩy; tham số `includeEmptyBins` chưa có tác dụng thực tế). Tạo `InventoryAudit` (`IN_PROGRESS`), `InventoryAuditItem` (`PENDING`), phát `AUDIT_CREATED`.
  2. **Kiểm đếm (Blind Count)** (`POST /inventory/audit/{id}/count`): Yêu cầu `IN_PROGRESS`. Nếu `isBlindCount = true`, `ROLE_OPERATOR` không thấy `systemQty` trên API `GET /audit*`. Nhập số đếm (`countedQty` hoặc `actualQuantity`); hệ thống tính `MATCHED` (`== systemQty`) hoặc `DISCREPANCY` (`!= systemQty`), phát `AUDIT_DISCREPANCY` (gắn `blindProtected = true` ẩn với Operator). Khi đủ tất cả dòng, tự chuyển `audit.status = COMPLETED` (nhưng chưa gán `completedAt`).
  3. **Phúc tra độc lập (Recount)** (`POST /inventory/audit/{id}/recount`): Bắt buộc **SoD** (`recountedBy != item.countedBy`), ghi `secondCountQty`, đánh dấu `isVerified = true`. *(Lưu ý: `reconcileAudit` chưa bắt buộc phải có bước này dù cờ `isIndependentVerificationRequired = true`.)*
  4. **Duyệt cân đối kho (Reconcile)** (`PUT /inventory/audit/{id}/reconcile`): Kiểm tra 0 dòng chưa đếm và kiểm tra **SoD** (`currentUserId` không được trùng `assignedOperatorId/createdBy`, `countedBy`, `recountedBy`). Nếu có lệch: tạo `StockAdjustment` (`ADJ-{auditCode}`, trạng thái `APPROVED` ngay), khóa `Inventory`, kiểm tra chống trôi tồn (`inv.onHandQty == item.systemQty`, lệch báo `409 CONCURRENCY_CONFLICT`), kiểm tra `after >= reservedQty`, cập nhật `onHandQty = countedQty` và ghi `wms_stock_ledger` (`ADJUSTMENT`, `diff = countedQty - systemQty`). Chuyển audit sang `APPROVED`.

---

### D. Quy trình Chuyển kho và Chuyển vị trí nội bộ (Stock Transfer)

- **Phạm vi thực tế:** **Chỉ hỗ trợ chuyển vị trí trong cùng một kho (`fromLoc.warehouseId == toLoc.warehouseId`)** — chuyển hàng liên kho giữa 2 chi nhánh **chưa triển khai**.
- **Tác nhân & API:** `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` via `POST /api/v1/inventory/transfers` (`StockTransferService.executeTransfer`).
- **Luồng xử lý:**
  1. Kiểm tra `fromLocationId != toLocationId`; khóa 2 `Location` theo thứ tự ID tăng dần để tránh deadlock.
  2. Kiểm tra cùng `warehouseId`, cả 2 ô đang active, và quyền truy cập kho.
  3. Kiểm tra quy tắc cách ly & bảo quản: nếu lô bị khóa/hết hạn (`status != ACTIVE` hoặc `expiryDate < today`) thì ô đích **bắt buộc** phải là khu cách ly; nếu ô đích là khu thường thì kiểm tra `StorageConditionUtil.validateBinCompatibility` và tải trọng `maxWeightKg`.
  4. Khóa 2 bản ghi `Inventory` theo `locationId` tăng dần; kiểm tra `sourceInv.availableQty >= quantity`.
  5. Trừ `sourceInv.onHandQty -= quantity`, cộng `targetInv.onHandQty += quantity` (tạo mới nếu chưa có).
  6. Lưu `StockTransfer` thẳng ở trạng thái `COMPLETED`, ghi **2 bút toán đối ứng** trên `wms_stock_ledger` (`TRANSFER`: `-quantity` ở nguồn và `+quantity` ở đích với cùng `transferCode`), phát SSE `STOCK_TRANSFER`.

---

### E. Quy trình Trả hàng Nhà cung cấp (Return to Vendor — RTV)

- **Cách nhận diện:** Dùng chung luồng `OutboundService` và bảng `wms_outbound_order` khi `orderCode` bắt đầu bằng **`RTV-`** (không phân biệt hoa thường).
- **Quy tắc đặc thù (`OutboundService.java:195-198, 207-244, 345-408`):**
  1. **Tạo phiếu RTV (`POST /orders/outbound`):** Đối tác bắt buộc phải là nhà cung cấp hợp lệ (cấm đối tác có mã `CUST-*` và cấm không chọn `partnerId` đối với mã `RTV-`). Kiểm tra hạn mức `requestedQty <= rtvEligibleQty` (tổng `onHand - reserved` nằm ở ô đang active thuộc `ZONE_QUA` hoặc thuộc lô không phải `ACTIVE`/đã hết hạn).
  2. **Phân bổ & Xuất RTV (`allocate-fefo` -> `confirm-picking` -> `dispatch`):** Cho phép lấy từ `ZONE_QUA` (`allowQuarantineZone = true`), bắt buộc điều kiện `(batchBlockedOrExpired || isQuarantineLocation)`, và gọi `InventoryLockService.reserveStock(..., true)` để bỏ qua ràng buộc chỉ xuất hàng thương mại. Khi `dispatch`, trừ `onHandQty` & `reservedQty`, ghi sổ cái `OUTBOUND` với `orderCode = RTV-...`.

---

### F. Quy trình Quản lý Chất lượng & Cách ly hàng hóa (QC & Quarantine)

1. **Cách ly ở đầu vào (PO QC):** Khi gọi `PUT /orders/inbound/{id}/receive`, thủ kho nhập `rejectedQty`. Số lượng này bị trừ khỏi phần chờ cất (`remainingQty`) nên không thể đưa lên kệ thương mại. *(Hạn chế: `rejectedQty` không tạo bản ghi tồn trong `ZONE_QUA` hay `StockLedger`.)*
2. **Khu vực biệt trữ `ZONE_QUA`:** Mỗi kho có sẵn 1 ô cách ly (`{WH}-ZQ-QUA-R99-S01-B99`, tự tạo khi lập kho mới tại `WarehouseServiceImpl:86-99`). Ô `ZONE_QUA` bị cấm vô hiệu hóa (`LocationServiceImpl:88-93`), bị loại khỏi gợi ý Putaway thương mại và khỏi tồn `availableQty`.
3. **Phong tỏa lô hàng đang lưu kho:** `ADMIN` hoặc `WAREHOUSE_MANAGER` gọi `PUT /api/v1/inventory/batches/{id}/quarantine?reason=...` (`InventoryQueryServiceImpl:704-740`). Hệ thống khóa `ProductBatch` và toàn bộ `Inventory` còn tồn, từ chối nếu đang có bất kỳ `reservedQty > 0`, rồi chuyển `ProductBatch.status = "QUARANTINE"` (ghi chú lý do vào `batch.notes`). Ngay lập tức tồn khả dụng thương mại của lô về `0` và chuyển sang `rtvEligibleQty`.
4. **Điều chuyển vào khu cách ly:** Sử dụng `POST /inventory/transfers` chuyển từ kệ thường sang `ZONE_QUA` để gom hàng lỗi/cận hết hạn chờ xuất trả RTV.

---

## PHẦN II. PHÂN TÍCH TRẠNG THÁI NGHIỆP VỤ VÀ ENUM (Mục 3.9)

### 1. Java Enum duy nhất trong Backend: `ErrorCode` (`com/wms/common/exception/ErrorCode.java`)
| Giá trị Enum | HttpStatus | Ý nghĩa |
|---|---|---|
| `INTERNAL_SERVER_ERROR` | `500` | Lỗi hệ thống nội bộ chưa xác định |
| `BAD_REQUEST` | `400` | Dữ liệu/trạng thái nghiệp vụ không hợp lệ |
| `UNAUTHORIZED` | `401` | Chưa xác thực, JWT hết hạn hoặc bị thu hồi |
| `FORBIDDEN` | `403` | Không đủ vai trò/quyền hoặc vi phạm phạm vi kho |
| `NOT_FOUND` | `404` | Không tìm thấy bản ghi theo ID/mã |
| `INSUFFICIENT_STOCK` | `409` | Tồn kho khả dụng không đủ để phân bổ/giữ chỗ |
| `CONCURRENCY_CONFLICT` | `409` | Xung đột đồng thời (`expectedStockedQty`, snapshot kiểm kê, optimistic lock) |
| `LOCATION_FULL` | `400` | Ô kệ vượt tải trọng tối đa |
| `INVALID_BARCODE` | `400` | Mã vạch không hợp lệ |
| `BATCH_EXPIRED` | `400` | Lô hàng đã hết hạn sử dụng |

*(Toàn bộ 11 đối tượng trạng thái nghiệp vụ còn lại đều lưu kiểu `String`, không dùng Java `enum` / `@Enumerated`.)*

### 2. Tổng hợp 11 bảng/nhóm trạng thái nghiệp vụ thực tế

1. **`InboundOrder.status`:** `PENDING`, `RECEIVED`, `PARTIALLY_STOCKED`, `STOCKED` *(cuối)*, `CLOSED_NO_STOCK` *(cuối)*, `SHORT_CLOSED` *(cuối)*, `CANCELLED` *(cuối)*.
2. **`InboundOrderItem.status`:** `PENDING`, `RECEIVED`, `PARTIAL`, `COMPLETED` *(cuối)*.
3. **`OutboundOrder.status`:** `PENDING`, `ALLOCATED`, `PICKING`, `DISPATCHED` *(cuối)*, `CANCELLED` *(cuối)*. *(Lưu ý comment ở `OutboundOrder.java:36` ghi nhầm `PICKED`, thực tế code dùng `PICKING`.)*
4. **`OutboundOrderItem.status`:** `PENDING`, `ALLOCATED`, `PICKING`, `SHIPPED` *(cuối)*, `CANCELLED` *(cuối)*.
5. **`PickAllocation.status`:** `ALLOCATED`, `PICKING`, `PICKED` *(cuối)*, `CANCELLED` *(cuối)*.
6. **`StockReservation.status`:** `RESERVED`, `PICKED` *(cuối)*, `RELEASED` *(cuối)*.
7. **`ProductBatch.status`:** `ACTIVE`, `QUARANTINE` (đặt qua API quarantine), `RECALLED` / `EXPIRED` (khai báo ở comment/kiểm tra `!= ACTIVE`, chưa có API ghi trực tiếp).
8. **`StockTransfer.status`:** Khai báo `PENDING`, `IN_TRANSIT`, `COMPLETED`, `CANCELLED` — thực tế `StockTransferService` ghi thẳng `COMPLETED` ngay khi tạo.
9. **`InventoryAudit.status`:** `IN_PROGRESS`, `COMPLETED`, `APPROVED` *(cuối)*, `CANCELLED` *(cuối)*, `REJECTED` *(khai báo ở kiểm tra, chưa có luồng gán)*.
10. **`InventoryAuditItem.status`:** `PENDING`, `MATCHED`, `DISCREPANCY`, `ADJUSTED` *(cuối)*; giá trị ảo trên DTO khi Blind Count chưa duyệt: `COUNTED`.
11. **`StockAdjustment.status` & `ReportJob.status` & `Product.businessStatus`:**
    - `StockAdjustment.status`: Khai báo `PENDING`, `APPROVED`, `REJECTED` — thực tế sinh từ kiểm kê trực tiếp ở `APPROVED`.
    - `ReportJob.status`: `PENDING` (default schema), `QUEUED`, `PROCESSING`, `COMPLETED`, `FAILED`.
    - `Product.businessStatus`: `ACTIVE`, `SUSPENDED` (cấm tạo PO mới, vẫn cho xuất bán tồn), `DISCONTINUED` (cấm cả PO và SO mới).

### 3. Sơ đồ State Diagram cho các đối tượng nghiệp vụ chính (Mermaid)

```mermaid
stateDiagram-v2
    direction LR
    state "InboundOrder (PO)" as PO {
        [*] --> PENDING : Tạo PO (ADMIN/MGR)
        PENDING --> RECEIVED : receive() có hàng đạt QC
        PENDING --> CLOSED_NO_STOCK : receive() từ chối 100%
        PENDING --> CANCELLED : close() chưa có hàng cất
        RECEIVED --> PARTIALLY_STOCKED : putaway() còn dòng ở Staging\nhoặc thiếu so với expectedQty
        PARTIALLY_STOCKED --> RECEIVED : receive() đợt giao bổ sung
        RECEIVED --> STOCKED : putaway() đủ 100%
        PARTIALLY_STOCKED --> STOCKED : putaway() đủ sau đợt bổ sung
        PARTIALLY_STOCKED --> SHORT_CLOSED : close() khi Staging = 0
        RECEIVED --> CANCELLED : close() khi Staging = 0 & chưa cất
    }
```

```mermaid
stateDiagram-v2
    direction LR
    state "OutboundOrder (SO / RTV)" as SO {
        [*] --> PENDING : Tạo SO/RTV (ADMIN/MGR)
        PENDING --> ALLOCATED : allocate-fefo() (ADMIN/MGR)
        PENDING --> DISPATCHED : dispatch() trực tiếp (tự allocate trước)
        ALLOCATED --> PICKING : confirm-picking() (ALL ROLES)
        PICKING --> PICKING : confirm-picking() cập nhật lại
        ALLOCATED --> DISPATCHED : dispatch() (ALL ROLES)
        PICKING --> DISPATCHED : dispatch() (ALL ROLES)
        PENDING --> CANCELLED : cancel() (ADMIN/MGR)
        ALLOCATED --> CANCELLED : cancel() + releaseStock
        PICKING --> CANCELLED : cancel() + releaseStock + note PUTBACK
    }
```

```mermaid
stateDiagram-v2
    direction LR
    state "InventoryAudit (Kiểm kê)" as AUD {
        [*] --> IN_PROGRESS : createAudit() snapshot tồn
        IN_PROGRESS --> COMPLETED : recordCount()/recountItem()\nkhi 100% dòng đã có countedQty
        IN_PROGRESS --> APPROVED : reconcileAudit() (nếu mọi dòng đã đếm & đạt SoD)
        COMPLETED --> APPROVED : reconcileAudit() -> tạo StockAdjustment APPROVED
        IN_PROGRESS --> CANCELLED : cancelAudit() (ADMIN/MGR)
        COMPLETED --> CANCELLED : cancelAudit() (ADMIN/MGR)
    }
```

---


## PHẦN IV. CƠ SỞ DỮ LIỆU VÀ SƠ ĐỒ ERD

> Căn cứ trực tiếp trên `backend/src/main/resources/db/migration/V1__init_schema.sql`..`V5__partner_warehouse_cooperation.sql`, `docker/mysql/init/01-init-db.sql`, và tất cả 28 lớp `@Entity` trong `backend/src/main/java/com/wms/`. Toàn bộ mật khẩu và chuỗi hash đều được ẩn bằng `[REDACTED]`.

---

## 1. Tổng quan kiến trúc cơ sở dữ liệu

- **Hệ quản trị CSDL:** MySQL `8.0` (`wms_db`, engine `InnoDB`, bảng mã `utf8mb4_unicode_ci`).
- **Công cụ Migration:** Flyway (`validate-on-migrate: true`, `out-of-order: false`, `baseline-on-migrate: true`, `baseline-version: 4` trong `application.yml`). Hibernate chạy chế độ `ddl-auto: validate` ở `prod` (`application-prod.yml:24`) và `dev`.
- **Thống kê cấu trúc:**
  - **5 file Flyway Migration:** `V1` (635 dòng, 31 bảng), `V2` (104 dòng, 2 Views + 2 Triggers + user `ai_readonly`), `V3` (156 dòng, seed RBAC + 4 user + 4 kho + 35 ô kệ), `V4` (239 dòng, seed 11 danh mục + 19 đối tác + 15 SKU + 19 lô + tồn kho + chứng từ mẫu), `V5` (9 dòng, bảng `wms_supplier_warehouse`).
  - **Tổng số bảng:** **32 bảng nghiệp vụ** (chưa tính bảng quản lý nội bộ `flyway_schema_history`). Trong đó **28 bảng** có `@Entity` trực tiếp, **3 bảng nối** ánh xạ qua `@JoinTable` (`wms_role_permission`, `wms_user_role`, `wms_supplier_category`), và **1 bảng** (`wms_supplier_warehouse` từ V5) **chưa được ánh xạ trong JPA**.
  - **Optimistic & Pessimistic Locking:** `wms_inventory.version` dùng `@Version`; các bảng đơn, tồn kho, ô kệ, lô, người dùng, kiểm kê hỗ trợ `SELECT ... FOR UPDATE` (`PESSIMISTIC_WRITE`).

---

## 2. Thống kê chi tiết 32 bảng dữ liệu thực tế

### Nhóm A: Identity, RBAC & Bảo mật (`module/identity`)

| # | Tên bảng | Mục đích | Cột chính & Kiểu dữ liệu | PK / UK / Check | FK & Index | Entity / Module |
|---:|---|---|---|---|---|---|
| 1 | `wms_role` | Vai trò người dùng | `id` (int AI), `name` (varchar 50 NN), `description` (varchar 255) | PK: `id`; UK: `name` | FK: —; IDX: `PRIMARY`, `name` | `Role` (`identity`) |
| 2 | `wms_permission` | Quyền chi tiết RBAC | `id` (int AI), `code` (varchar 50 NN), `name` (varchar 100 NN), `module` (varchar 50 NN), `description` (varchar 255) | PK: `id`; UK: `code` | FK: —; IDX: `PRIMARY`, `code` | `Permission` (`identity`) |
| 3 | `wms_role_permission` | Liên kết Role–Permission (M:N) | `role_id` (int NN), `permission_id` (int NN) | PK: `(role_id, permission_id)` | FK -> `wms_role`, `wms_permission` (`CASCADE`); IDX: `fk_rp_permission` | `@JoinTable` trên `Role.permissions` (`identity`) |
| 4 | `wms_user` | Tài khoản người dùng | `id` (bigint AI), `username` (varchar 50 NN), `password_hash` (varchar 255 NN), `full_name` (varchar 100 NN), `email` (varchar 100 NN), `phone` (varchar 20), `is_active` (tinyint(1)), `expires_at` (datetime(6)), `must_change_password` (tinyint(1) NN), `created_at`, `updated_at` | PK: `id`; UK: `username`, `email` | FK: —; IDX: `PRIMARY`, `username`, `email` | `User` (`identity`) |
| 5 | `wms_user_role` | Liên kết User–Role (M:N) | `user_id` (bigint NN), `role_id` (int NN) | PK: `(user_id, role_id)` | FK -> `wms_user`, `wms_role` (`CASCADE`); IDX: `fk_user_role_role` | `@JoinTable` trên `User.roles` (`identity`) |
| 6 | `wms_user_session` | Phiên thiết bị đăng nhập | `id` (varchar 36 NN), `user_id` (bigint NN), `device_name` (varchar 100 NN), `device_type` (varchar 30 NN), `ip_address` (varchar 50 NN), `location_name` (varchar 150 NN), `token_hash` (varchar 64 NN), `is_active` (tinyint(1)), `created_at`, `last_active_at`, `revoked_reason` (varchar 100) | PK: `id` | FK -> `wms_user(id)` (`CASCADE`); IDX: `idx_user_session_user_id`, `idx_user_session_active`, `idx_user_session_token` | `UserSession` (`identity`) |
| 7 | `wms_user_warehouse_access` | Phạm vi kho của tài khoản | `id` (bigint AI), `user_id` (bigint NN), `warehouse_id` (bigint NN), `is_primary` (tinyint(1) NN), `created_at` | PK: `id`; UK: `uk_user_warehouse (user_id, warehouse_id)` | FK -> `wms_user`, `wms_warehouse` (`CASCADE`); IDX: `uk_user_warehouse`, `fk_uwa_warehouse` | `UserWarehouseAccess` (`identity`) |
| 8 | `wms_audit_log` | Nhật ký kiểm toán an ninh | `id` (bigint AI), `action` (varchar 50 NN), `actor_username` (varchar 50 NN), `target_type` (varchar 50 NN), `target_id` (varchar 50), `target_name` (varchar 100), `details` (text), `ip_address` (varchar 50), `user_agent` (varchar 255), `created_at` | PK: `id` | FK: —; IDX: chỉ `PRIMARY` *(thiếu index phụ)* | `AuditLog` (`identity`) |

### Nhóm B: Master Data & Cấu trúc kho (`module/masterdata`)

| # | Tên bảng | Mục đích | Cột chính & Kiểu dữ liệu | PK / UK / Check | FK & Index | Entity / Module |
|---:|---|---|---|---|---|---|
| 9 | `wms_warehouse` | Chi nhánh kho | `id` (bigint AI), `code` (varchar 20 NN), `name` (varchar 255 NN), `address` (varchar 255), `contact_phone` (varchar 20), `trusted_ips` (varchar 255), `is_active` (tinyint(1)), `created_at`, `updated_at` | PK: `id`; UK: `code` | FK: —; IDX: `PRIMARY`, `code` | `Warehouse` (`masterdata`) |
| 10 | `wms_location` | Vị trí ô kệ 6 cấp | `id` (bigint AI), `warehouse_id` (bigint NN), `zone_code`, `aisle`, `rack`, `shelf`, `bin` (varchar 20 NN), `bin_barcode` (varchar 50 NN), `max_weight_kg` (decimal 38,2), `is_active` (tinyint(1)), `created_at`, `updated_at` | PK: `id`; UK: `bin_barcode`, `uq_location_coords (warehouse_id, zone_code, aisle, rack, shelf, bin)` | FK -> `wms_warehouse(id)` (`RESTRICT`); IDX: `bin_barcode`, `uq_location_coords` | `Location` (`masterdata`) |
| 11 | `wms_category` | Danh mục sản phẩm đa cấp | `id` (bigint AI), `code` (varchar 50 NN), `name` (varchar 100 NN), `parent_id` (bigint), `is_active` (tinyint(1)), `created_at`, `updated_at`, `deleted_at` (datetime(6)) | PK: `id`; UK: `code` | FK -> `wms_category(id)` (`RESTRICT`); IDX: `code`, `fk_category_parent` | `Category` (`masterdata`) |
| 12 | `wms_supplier` | Nhà cung cấp (`SUP-*`) & Khách hàng (`CUST-*`) | `id` (bigint AI), `code` (varchar 50 NN), `name` (varchar 255 NN), `contact_phone` (varchar 50), `is_active` (tinyint(1) NN), `contact_person` (varchar 100), `email` (varchar 100), `address` (varchar 255), `created_at`, `updated_at` | PK: `id`; UK: `code` | FK: —; IDX: `PRIMARY`, `code` | `Supplier` (`masterdata`) |
| 13 | `wms_supplier_category` | Nhóm hàng cung ứng của đối tác (M:N) | `supplier_id` (bigint NN), `category_id` (bigint NN) | PK: `(supplier_id, category_id)` | FK -> `wms_supplier`, `wms_category` (`CASCADE`); IDX: `fk_supcat_category` | `@JoinTable` trên `Supplier.categories` (`masterdata`) |
| 14 | `wms_supplier_warehouse` | Hợp tác đối tác theo chi nhánh kho (**V5**) | `supplier_id` (bigint NN), `warehouse_id` (bigint NN) | PK: `(supplier_id, warehouse_id)` | FK -> `wms_supplier`, `wms_warehouse` (không CASCADE) | **Chưa ánh xạ Entity/Chưa dùng** |
| 15 | `wms_product` | Danh mục hàng hóa (SKU) | `id` (bigint AI), `sku` (varchar 50 NN), `barcode` (varchar 100 NN), `name` (varchar 255 NN), `description` (varchar 500), `category_id`, `supplier_id`, `unit` (varchar 20 NN), `brand`, `origin`, `image_url` (longtext), `storage_condition` (varchar 50), `weight_kg`, `length_cm`, `width_cm`, `height_cm` (decimal 10,2), `safety_stock`, `reorder_point`, `max_stock` (int), `purchase_price`, `selling_price` (decimal 15,2), `business_status` (varchar 30), `is_active` (tinyint(1) NN), `deleted_at`, `is_batch_managed`, `is_expiry_managed`, `shelf_life_days`, `outbound_strategy`, `packaging_unit`, `conversion_rate`, `created_at`, `updated_at` | PK: `id`; UK: `sku`, `barcode` | FK -> `wms_category` (`SET NULL`), `wms_supplier` (`SET NULL`); IDX: `sku`, `barcode`, `fk_product_category`, `fk_product_supplier` | `Product` (`masterdata`) |

### Nhóm C: Tồn kho, Lô hàng, Sổ cái, Giữ chỗ, Điều chuyển & Kiểm kê (`module/inventory`)

| # | Tên bảng | Mục đích | Cột chính & Kiểu dữ liệu | PK / UK / Check | FK & Index | Entity / Module |
|---:|---|---|---|---|---|---|
| 16 | `wms_product_batch` | Lô sản phẩm & hạn sử dụng | `id` (bigint AI), `product_id` (bigint NN), `batch_number` (varchar 100 NN), `manufacture_date` (date), `expiry_date` (date), `status` (varchar 20 NN default `ACTIVE`), `supplier_id` (bigint), `notes` (varchar 255), `created_at`, `updated_at` | PK: `id`; UK: `uq_product_batch (product_id, batch_number)`, `uq_product_batch_id_product (id, product_id)` | FK -> `wms_product` (`RESTRICT`), `wms_supplier`; IDX: `uq_*`, `fk_batch_supplier`, `idx_batch_fefo_active (product_id, expiry_date, status)` | `ProductBatch` (`inventory`) |
| 17 | `wms_inventory` | Tồn kho hiện hành theo Vị trí × Sản phẩm × Lô | `id` (bigint AI), `location_id` (bigint NN), `product_id` (bigint NN), `batch_id` (bigint NN), `on_hand_qty` (int NN), `reserved_qty` (int NN), `version` (bigint NN), `last_updated_at` | PK: `id`; UK: `uq_inventory_loc_batch (location_id, product_id, batch_id)`; CHECK: `on_hand_qty >= reserved_qty AND reserved_qty >= 0` | FK -> `wms_location`, `wms_product`, `wms_product_batch`, composite `(batch_id, product_id)` (`RESTRICT`); IDX: `uq_inventory_loc_batch`, `fk_inventory_batch_product`, `idx_inv_product_loc` | `Inventory` (`inventory`) |
| 18 | `wms_stock_ledger` | Sổ cái lịch sử biến động bất biến | `id` (bigint AI), `transaction_type` (varchar 30 NN), `reference_code` (varchar 100 NN), `location_id`, `product_id`, `batch_id` (bigint NN), `qty_change` (int NN), `balance_after` (int NN), `performed_by` (bigint NN), `notes` (varchar 255), `created_at` | PK: `id` *(Trigger chặn UPDATE/DELETE)* | FK -> `wms_location`, `wms_product`, `wms_product_batch`, composite `(batch_id, product_id)`, `wms_user` (`RESTRICT`); IDX: `idx_ledger_product_loc`, `idx_ledger_ref_code`, `idx_ledger_created_at DESC`, `idx_ledger_batch` | `StockLedger` (`inventory`) |
| 19 | `wms_stock_reservation` | Phiếu giữ chỗ tồn kho cho đơn xuất | `id` (bigint AI), `outbound_order_id`, `outbound_order_item_id`, `location_id`, `product_id`, `batch_id` (bigint NN), `reserved_qty` (int NN), `status` (varchar 30 NN), `expires_at` (datetime(6)), `created_at` | PK: `id`; CHECK: `reserved_qty > 0` | FK -> `wms_outbound_order` (`CASCADE`), `wms_outbound_order_item` (`CASCADE`), `wms_inventory(location_id, product_id, batch_id)` (`RESTRICT`); IDX: `idx_reservation_order`, `idx_reservation_loc_batch`, `fk_*` | `StockReservation` (`inventory`) |
| 20 | `wms_stock_transfer` | Lệnh điều chuyển vị trí nội bộ | `id` (bigint AI), `transfer_code` (varchar 50 NN), `warehouse_id`, `from_location_id`, `to_location_id`, `product_id`, `batch_id` (bigint NN), `quantity` (int NN), `status` (varchar 30 NN), `created_by` (bigint NN), `completed_by` (bigint), `notes`, `created_at`, `completed_at` | PK: `id`; UK: `transfer_code`; CHECK: `from_location_id <> to_location_id`, `quantity > 0` | FK -> `wms_warehouse`, `wms_location` x2, `wms_product`, `wms_product_batch`, `(batch_id, product_id)`, `wms_user` x2 (`RESTRICT`); IDX: `idx_transfer_wh_status` + các FK | `StockTransfer` (`inventory`) |
| 21 | `wms_inventory_audit` | Đợt kiểm kê kho | `id` (bigint AI), `audit_code` (varchar 50 NN), `title` (varchar 255), `warehouse_id` (bigint NN), `audit_type`, `scope_type`, `scope_value`, `is_blind_count`, `is_independent_verification_required`, `include_empty_bins`, `status` (varchar 30 NN), `created_by` (bigint NN), `assigned_operator_id` (bigint), `approved_by` (bigint), `adjustment_code`, `notes`, `created_at`, `completed_at` | PK: `id`; UK: `audit_code` | FK -> `wms_warehouse`, `wms_user` (`created_by`, `approved_by`) (`RESTRICT`); IDX: `PRIMARY`, `audit_code` + FK *(thiếu FK/index cho `assigned_operator_id`)* | `InventoryAudit` (`inventory`) |
| 22 | `wms_inventory_audit_item` | Chi tiết dòng kiểm kê (2 vòng đếm) | `id` (bigint AI), `audit_id`, `location_id`, `product_id`, `batch_id` (bigint NN), `system_qty` (int NN), `counted_qty`, `first_count_qty`, `second_count_qty` (int), `is_verified` (tinyint(1) NN), `recounted_by`, `counted_by` (bigint), `difference_qty` (`GENERATED ALWAYS STORED`), `status` (varchar 30 NN), `counter_notes`, `counted_at` | PK: `id` | FK -> `wms_inventory_audit` (`CASCADE`), `wms_location`, `wms_product`, `wms_product_batch`, `(batch_id, product_id)` (`RESTRICT`); IDX: `idx_audit_item_audit`, `idx_audit_item_loc_prod`, `fk_audit_item_inventory` | `InventoryAuditItem` (`inventory`) |
| 23 | `wms_stock_adjustment` | Phiếu điều chỉnh tồn kho sau kiểm kê | `id` (bigint AI), `adjustment_code` (varchar 50 NN), `audit_id` (bigint), `warehouse_id` (bigint NN), `reason` (varchar 255 NN), `status` (varchar 30 NN), `created_by` (bigint NN), `approved_by` (bigint), `approved_at`, `notes`, `created_at`, `updated_at` | PK: `id`; UK: `adjustment_code` | FK -> `wms_inventory_audit` (`SET NULL`), `wms_warehouse`, `wms_user` x2 (`RESTRICT`); IDX: `idx_adj_audit`, `adjustment_code` + FK | `StockAdjustment` (`inventory`) |
| 24 | `wms_stock_adjustment_item` | Chi tiết dòng điều chỉnh | `id` (bigint AI), `adjustment_id`, `location_id`, `product_id`, `batch_id` (bigint NN), `system_qty`, `actual_qty` (int NN), `adjusted_qty` (`GENERATED ALWAYS STORED`), `created_at` | PK: `id` | FK -> `wms_stock_adjustment` (`CASCADE`), `wms_inventory(location_id, product_id, batch_id)` (`RESTRICT`); IDX: `idx_adj_item_adj`, `fk_adj_item_inventory` | `StockAdjustmentItem` (`inventory`) |

### Nhóm D: Đơn Nhập – Xuất & Phân bổ lấy hàng (`module/order`)

| # | Tên bảng | Mục đích | Cột chính & Kiểu dữ liệu | PK / UK / Check | FK & Index | Entity / Module |
|---:|---|---|---|---|---|---|
| 25 | `wms_inbound_order` | Đơn nhập kho (PO) | `id` (bigint AI), `order_code` (varchar 50 NN), `warehouse_id` (bigint NN), `supplier_id` (bigint), `status` (varchar 30 NN), `created_by` (bigint NN), `notes` (text), `expected_date` (date), `created_at`, `updated_at` | PK: `id`; UK: `order_code` | FK -> `wms_warehouse`, `wms_user` (`RESTRICT`), `wms_supplier`; IDX: `order_code` + các FK | `InboundOrder` (`order`) |
| 26 | `wms_inbound_order_item` | Dòng hàng nhập kho, QC & tiến độ cất kệ | `id` (bigint AI), `inbound_order_id` (bigint NN), `product_id` (bigint NN), `product_batch_id` (bigint), `batch_number` (varchar 100), `manufacture_date`, `expiry_date`, `expected_qty`, `received_qty`, `rejected_qty`, `stocked_qty` (int NN), `over_delivery_tolerance_pct` (decimal 5,2), `unit_price` (decimal 15,2), `status` (varchar 30 NN), `created_at` | PK: `id`; CHECK: `netAccepted <= expected_qty * (1 + tol/100)`, `stocked_qty <= received_qty - rejected_qty`, `expected_qty > 0`, `received_qty >= 0`, `rejected_qty >= 0`, `stocked_qty >= 0` | FK -> `wms_inbound_order` (`CASCADE`), `wms_product` (`RESTRICT`), `wms_product_batch` (`SET NULL`); IDX: `idx_inbound_item_order`, `idx_inbound_item_product`, `fk_inbound_item_batch` | `InboundOrderItem` (`order`) |
| 27 | `wms_outbound_order` | Đơn xuất kho (`SO-*`) & Xuất trả (`RTV-*`) | `id` (bigint AI), `order_code` (varchar 50 NN), `warehouse_id` (bigint NN), `customer_name` (varchar 100), `status` (varchar 30 NN), `created_by` (bigint NN), `notes` (text), `required_date` (datetime), `created_at`, `updated_at` | PK: `id`; UK: `order_code` | FK -> `wms_warehouse`, `wms_user` (`RESTRICT`); IDX: `order_code` + FK | `OutboundOrder` (`order`) |
| 28 | `wms_outbound_order_item` | Chi tiết dòng hàng đơn xuất | `id` (bigint AI), `outbound_order_id` (bigint NN), `product_id` (bigint NN), `requested_qty`, `allocated_qty`, `picked_qty` (int NN), `unit_price` (decimal 15,2), `status` (varchar 30 NN), `created_at` | PK: `id`; UK: `uq_outbound_item_id_product (id, product_id)`; CHECK: `requested_qty >= allocated_qty >= picked_qty`, `requested_qty > 0` | FK -> `wms_outbound_order` (`CASCADE`), `wms_product` (`RESTRICT`); IDX: `idx_outbound_item_order`, `idx_outbound_item_product`, `uq_outbound_item_id_product` | `OutboundOrderItem` (`order`) |
| 29 | `wms_pick_allocation` | Chi tiết phân bổ lô & ô kệ cần lấy | `id` (bigint AI), `outbound_order_item_id`, `product_id`, `location_id`, `batch_id` (bigint NN), `allocated_qty`, `picked_qty` (int NN), `status` (varchar 30 NN), `created_at`, `picked_at` | PK: `id`; CHECK: `allocated_qty >= picked_qty`, `allocated_qty > 0`, `picked_qty >= 0` | FK -> `wms_outbound_order_item(id, product_id)` (`CASCADE`), `wms_product_batch(id, product_id)` (`RESTRICT`), `wms_inventory(location_id, product_id, batch_id)` (`RESTRICT`); IDX: `idx_pick_alloc_item`, `idx_pick_alloc_loc_batch`, `idx_pick_alloc_prod_batch` | `PickAllocation` (`order`) |

### Nhóm E: Báo cáo & Transactional Outbox (`module/reporting`, `common/outbox`)

| # | Tên bảng | Mục đích | Cột chính & Kiểu dữ liệu | PK / UK / Check | FK & Index | Entity / Module |
|---:|---|---|---|---|---|---|
| 30 | `wms_report_job` | Theo dõi tiến trình xuất báo cáo Excel | `id` (varchar 36 NN), `report_name` (varchar 100 NN), `report_month` (varchar 7), `warehouse_id` (bigint), `status` (varchar 30 NN), `download_url`, `error_message` (varchar 255), `created_by` (bigint), `created_at`, `completed_at` | PK: `id` | FK -> `wms_user(created_by)` (`SET NULL`); IDX: `PRIMARY`, `fk_report_job_user` | `ReportJob` (`reporting`) |
| 31 | `wms_outbox_event` | Bảng Transactional Outbox (**khung chưa dùng**) | `id` (binary 16 NN), `aggregate_type` (varchar 50 NN), `aggregate_id`, `event_type`, `payload` (json NN), `status` (varchar 20 NN), `retry_count` (int), `locked_at`, `locked_by`, `next_retry_at`, `last_error`, `idempotency_key` (varchar 100), `created_at`, `published_at` | PK: `id`; UK: `idempotency_key` | FK: —; IDX: `idx_outbox_status_retry (status, next_retry_at)` | `OutboxEvent` (`common/outbox`) |
| 32 | `wms_processed_event` | Bảng chống xử lý trùng Consumer (**khung chưa dùng**) | `event_id` (binary 16 NN), `event_type` (varchar 100 NN), `processed_at` | PK: `event_id` | FK: —; IDX: `PRIMARY` | `ProcessedEvent` (`common/outbox`) |

---

## 3. Views, Triggers, Tài khoản DB & Dữ liệu khởi tạo (V1–V5)

- **Hai Analytical Views (`V2__views_triggers_and_security.sql`):**
  1. `v_stock_summary`: Kết nối `wms_inventory`, `wms_location`, `wms_warehouse`, `wms_product`, `wms_category`, `wms_product_batch` (loại `deleted_at IS NOT NULL`), tự tính cột `unavailable_qty` và `available_qty` (chỉ dương khi ô `is_active = 1`, ngoài khu `QUA`, lô `ACTIVE` và chưa hết hạn).
  2. `v_expiring_batches`: Nhóm tồn kho theo `(warehouse, product, batch)` đối với các lô có `on_hand_qty > 0` và `expiry_date <= CURRENT_DATE + 30 ngày`, kèm số ngày còn lại `days_until_expiry`.
- **Hai Trigger bảo toàn sổ cái (`V2:89-99`):** `trg_ledger_no_update` (`BEFORE UPDATE`) và `trg_ledger_no_delete` (`BEFORE DELETE`) trên `wms_stock_ledger`, cùng phát `SQLSTATE '45000' ('Stock ledger is append-only')`.
- **Tài khoản DB chỉ đọc cho AI (`V2:102-104`):** Tạo user `'ai_readonly'@'%'` (mật khẩu `[REDACTED]`) chỉ có quyền `SELECT` trên `v_stock_summary` và `v_expiring_batches`. *(Cảnh báo thực tế: Java `AiChatService` hiện dùng `JdbcTemplate` gắn với datasource chính chứ chưa cấu hình datasource riêng cho `ai_readonly`.)*
- **Dữ liệu khởi tạo chuẩn (`V3` + `V4`):**
  - `V3`: `3` roles, `20` permissions (`25` bản ghi `wms_role_permission`), `4` tài khoản mẫu (`admin`, `manager01`, `operator01`, `admin1` — mật khẩu `[REDACTED]`), `4` chi nhánh kho (`WH01`–`WH04`), `7` phân quyền kho (`wms_user_warehouse_access`), `35` vị trí ô kệ (gồm 4 ô `ZONE_QUA` ở 4 kho), `1` audit log khởi tạo.
  - `V4`: `11` danh mục (`10` active), `19` đối tác (`13` `SUP-*`, `6` `CUST-*`), `20` liên kết `wms_supplier_category`, `15` sản phẩm, `19` lô hàng (`18` `ACTIVE`, `1` `QUARANTINE`), `17` dòng tồn kho tại `WH01`, `4` bút toán `INITIAL_IMPORT`, `4` PO, `5` SO, `1` transfer, `1` audit đang kiểm kê kèm `1` adjustment chờ duyệt.

---

## 4. Phân tích quan hệ & Toàn vẹn dữ liệu

- **Quan hệ 1:1 / Định danh tổng hợp:** Khóa phức hợp `(location_id, product_id, batch_id)` là xương sống liên kết `wms_inventory` với `wms_stock_reservation`, `wms_pick_allocation`, `wms_stock_adjustment_item`; khóa phức hợp `(batch_id, product_id)` bảo đảm không bao giờ gán nhầm lô của SKU này sang SKU khác.
- **Quan hệ 1:N:** `Warehouse -> Location` (đa kho & 6 cấp tọa độ), `InboundOrder -> InboundOrderItem`, `OutboundOrder -> OutboundOrderItem -> PickAllocation / StockReservation`, `InventoryAudit -> InventoryAuditItem`, `StockAdjustment -> StockAdjustmentItem`, `Category -> Category` (tự tham chiếu cha-con).
- **Quan hệ M:N:** `User <-> Role` (`wms_user_role`), `Role <-> Permission` (`wms_role_permission`), `User <-> Warehouse` (`wms_user_warehouse_access`), `Supplier <-> Category` (`wms_supplier_category`), và bảng dự phòng `Supplier <-> Warehouse` (`wms_supplier_warehouse` trong V5).

---

## 5. Sơ đồ ERD tổng thể (Mermaid)

```mermaid
erDiagram
    wms_role ||--o{ wms_role_permission : has
    wms_permission ||--o{ wms_role_permission : granted_in
    wms_user ||--o{ wms_user_role : assigned
    wms_role ||--o{ wms_user_role : groups
    wms_user ||--o{ wms_user_session : owns
    wms_user ||--o{ wms_user_warehouse_access : scoped_to
    wms_warehouse ||--o{ wms_user_warehouse_access : permits
    wms_warehouse ||--o{ wms_location : contains

    wms_category ||--o{ wms_category : parent_of
    wms_category ||--o{ wms_product : classifies
    wms_supplier ||--o{ wms_supplier_category : supplies
    wms_category ||--o{ wms_supplier_category : mapped_to
    wms_supplier ||--o{ wms_product : supplies
    wms_supplier ||--o{ wms_supplier_warehouse : cooperates_V5_unused
    wms_warehouse ||--o{ wms_supplier_warehouse : host_V5_unused

    wms_product ||--o{ wms_product_batch : has_lots
    wms_supplier ||--o{ wms_product_batch : provides
    wms_location ||--o{ wms_inventory : stores
    wms_product ||--o{ wms_inventory : stocked_at
    wms_product_batch ||--o{ wms_inventory : tracks

    wms_warehouse ||--o{ wms_inbound_order : receives
    wms_supplier ||--o{ wms_inbound_order : fulfills
    wms_inbound_order ||--o{ wms_inbound_order_item : contains
    wms_product ||--o{ wms_inbound_order_item : ordered
    wms_product_batch ||--o{ wms_inbound_order_item : linked_lot

    wms_warehouse ||--o{ wms_outbound_order : ships_from
    wms_outbound_order ||--o{ wms_outbound_order_item : requests
    wms_product ||--o{ wms_outbound_order_item : requested
    wms_outbound_order_item ||--o{ wms_pick_allocation : allocates
    wms_inventory ||--o{ wms_pick_allocation : reserved_by_bin_lot
    wms_outbound_order ||--o{ wms_stock_reservation : locks
    wms_outbound_order_item ||--o{ wms_stock_reservation : locks_line
    wms_inventory ||--o{ wms_stock_reservation : held_on

    wms_location ||--o{ wms_stock_ledger : bin_history
    wms_product ||--o{ wms_stock_ledger : sku_history
    wms_product_batch ||--o{ wms_stock_ledger : lot_history
    wms_user ||--o{ wms_stock_ledger : performed_by

    wms_warehouse ||--o{ wms_stock_transfer : intra_wh_transfer
    wms_location ||--o{ wms_stock_transfer : from_and_to
    wms_warehouse ||--o{ wms_inventory_audit : audited_in
    wms_inventory_audit ||--o{ wms_inventory_audit_item : snapshots
    wms_inventory_audit ||--o{ wms_stock_adjustment : generates
    wms_stock_adjustment ||--o{ wms_stock_adjustment_item : adjusts
    wms_inventory ||--o{ wms_stock_adjustment_item : reconciles
    wms_user ||--o{ wms_report_job : requests_report
```

---


## PHẦN V. HỆ THỐNG REST API TOÀN BỘ 114 ENDPOINT

> Thống kê đầy đủ toàn bộ **114 phương thức xử lý REST API** (**115 đường dẫn URI** do 1 endpoint có alias) thuộc **14 Controller** tại Backend (`server.servlet.context-path: /api/v1`), kèm đối chiếu trực tiếp những API đang được Frontend gọi (`apiClient` dùng `baseURL: '/api'`, được Nginx `proxy_pass` sang `/api/v1/`) và các API chưa tìm thấy nơi gọi ở Frontend. Tất cả mật khẩu/token/bí mật được ẩn là `[REDACTED]`.

---

## 1. Quy ước chung

- **Base URL Backend:** `http://localhost:8080/api/v1` (qua Nginx proxy từ Frontend: `/api/...`).
- **Format phản hồi chuẩn (`ApiResponse<T>`):** `{ "success": boolean, "message": string, "data": T, "timestamp": Instant }` (ngoại trừ API tải Excel trả binary `application/vnd.openxmlformats-officedocument.spreadsheetml.sheet` và SSE trả `text/event-stream`).
- **Xác thực:** Header `Authorization: Bearer <JWT>` (ngoại trừ 4 endpoint public trong `AuthController` và `ForgotPasswordController`), khuyến nghị gửi kèm `X-Device-Fingerprint`.
- **Chú ý quan trọng:** Các API không gắn `@PreAuthorize` được bảo vệ bởi `.anyRequest().authenticated()` trong `SecurityConfig.java:105` — nghĩa là mọi role đã đăng nhập (kể cả `ROLE_OPERATOR`) đều có thể gọi trực tiếp nếu có JWT.

---

## 2. Danh sách chi tiết toàn bộ 114 Endpoint theo Module

### 2.1. Module `identity` — Xác thực & Quên mật khẩu (`AuthController`, `ForgotPasswordController` — 8 endpoint)

| # | Method | Full Endpoint (`/api/v1/...`) | Mục đích | Request Body / Params | Response | Role / `@PreAuthorize` | Controller.Method / Service | Điều kiện & Frontend Usage |
|---:|---|---|---|---|---|---|---|---|
| 1 | `POST` | `/auth/login` | Đăng nhập cấp JWT + Session | `LoginRequest{username, password, clientLocation, clientIp}` + headers `X-Device-Fingerprint`, `User-Agent` | `AuthTokenResponse` (token, expiresAt, role, assignedWarehouseIds...) | `permitAll` | `AuthController.login` / `UserSessionService` | Chống brute-force 5 lần khóa lũy tiến; tối đa 2 phiên FIFO. **Frontend: Có (`LoginPage`)**. |
| 2 | `GET` | `/auth/me` | Lấy profile User hiện tại | Header `Authorization` | `User` (**Entity thô**, ẩn `passwordHash`) | Authenticated | `AuthController.getMyProfile` | Kiểm tra token active & `expiresAt`. **Frontend: Chưa gọi**. |
| 3 | `POST` | `/auth/logout` | Đăng xuất & thu hồi token | Header `Authorization` | `String` | Authenticated | `AuthController.logout` / `UserSessionServiceImpl` | Blacklist Redis + đóng `UserSession`. **Frontend: Có (`AppHeader`, `OperatorHeader`)**. |
| 4 | `GET` | `/auth/session-status` | Kiểm tra phiên còn sống | Header `Authorization` | `Map{active, maxConcurrentDevices, reason}` | Authenticated | `AuthController.getSessionStatus` | Kiểm tra `isTokenRevoked`. **Frontend: Có (`App.tsx` polling 30s)**. |
| 5 | `GET` | `/auth/lockout-status` | Kiểm tra khóa đăng nhập | `?username&deviceFingerprint` | `Map{blocked, remainingSeconds, lockLevel, clientIp}` | `permitAll` | `AuthController.checkLockoutStatus` / `RedisLoginAttemptService` | Kiểm tra khóa theo username/IP/fingerprint. **Frontend: Có (`useLoginLockout`)**. |
| 6 | `POST` | `/auth/forgot-password/send-otp` | Gửi OTP 6 số qua Email | `SendOtpRequest{identifier}` | `Map{email?, emailSent, expiresInSeconds}` | `permitAll` | `ForgotPasswordController.sendForgotPasswordOtp` / `OtpService`, `EmailService` | TTL 180s (lưu RAM); ẩn chi tiết nếu user không tồn tại/bị khóa. **Frontend: Có (`ForgotPasswordModal`)**. |
| 7 | `POST` | `/auth/forgot-password/verify-otp` | Xác thực OTP (không tiêu thụ) | `VerifyOtpRequest{identifier, otpCode}` | `Boolean` | `permitAll` | `ForgotPasswordController.verifyForgotPasswordOtp` / `OtpService` | Tối đa 5 lần nhập sai OTP. **Frontend: Có (`ForgotPasswordModal`)**. |
| 8 | `POST` | `/auth/forgot-password/reset` | Đặt lại mật khẩu mới | `ForgotPasswordResetRequest{identifier, newPassword, otpCode}` | `String` (username) | `permitAll` | `ForgotPasswordController.resetForgottenPassword` | Tiêu thụ OTP, BCrypt hash, thu hồi toàn bộ phiên cũ. **Frontend: Có (`ForgotPasswordModal`)**. |

### 2.2. Module `identity` — Quản trị Tài khoản, RBAC & Phiên (`UserController`, `UserSessionController` — 24 endpoint)

| # | Method | Full Endpoint (`/api/v1/...`) | Mục đích | Request Body / Params | Response | Role / `@PreAuthorize` | Controller.Method / Service | Điều kiện & Frontend Usage |
|---:|---|---|---|---|---|---|---|---|
| 9 | `GET` | `/users` | Danh sách nhân sự | — | `List<UserResponse>` | `ADMIN`, `WAREHOUSE_MANAGER` | `UserController.getAllUsers` / `UserServiceImpl` | Manager chỉ thấy user cùng kho. **Frontend: Có (`UsersManagementPage`, `DashboardPageV2`, `WarehousesManagementPage`, `PickingExecutionModal`)**. |
| 10 | `GET` | `/users/{id}` | Chi tiết 1 nhân sự | `@PathVariable id` | `UserResponse` | `ADMIN`, `WAREHOUSE_MANAGER` | `UserController.getUserById` / `UserServiceImpl` | Manager bị `403` nếu không chung kho. **Frontend: Chưa gọi** (UI đọc từ danh sách `GET /users`). |
| 11 | `POST` | `/users` | Tạo tài khoản mới | `CreateUserRequest` | `UserResponse` | `ADMIN` | `UserController.createUser` / `UserServiceImpl` | Kiểm tra trùng username/email; mặc định gán kho đầu tiên nếu trống; ghi `AuditLog`. **Frontend: Có (`CreateUserModal`, `WarehousesManagementPage`)**. |
| 12 | `PUT` | `/users/{id}/status` | Khóa/mở khóa tài khoản | `UpdateUserStatusRequest{isActive}` | `UserResponse` | `ADMIN` | `UserController.updateUserStatus` / `UserServiceImpl` | Bảo vệ root `admin`, chính mình & Admin cuối cùng; thu hồi phiên khi khóa. **Frontend: Có (`LockUserModal`)**. |
| 13 | `PUT` | `/users/bulk-status` | Khóa/mở hàng loạt | `BulkUpdateStatusRequest{userIds, isActive}` | `String` | `ADMIN` | `UserController.bulkUpdateStatus` / `UserServiceImpl` | Bỏ qua `admin`/chính mình khi khóa. **Frontend: Có (`UserListTable`)**. |
| 14 | `PUT` | `/users/{id}/role` | Đổi vai trò tài khoản | `UpdateUserRoleRequest{role}` | `UserResponse` | `ADMIN` | `UserController.updateUserRole` / `UserServiceImpl` | Thu hồi phiên nếu đổi role. **Frontend: Chưa gọi** (Form Edit gọi `PUT /users/{id}`). |
| 15 | `PUT` | `/users/{id}/reset-password` | Admin đặt lại mật khẩu | `Map{newPassword, mustChangePassword}` | `String` | `ADMIN` | `UserController.resetPassword` / `UserServiceImpl` | Cấm reset `admin`; độ dài 6–128; thu hồi toàn bộ phiên. **Frontend: Có (`ResetPasswordModal`)**. |
| 16 | `PUT` | `/users/change-password` | User tự đổi mật khẩu | `ChangePasswordRequest` | `String` | Authenticated (`principal` khớp username) | `UserController.changePassword` / `UserServiceImpl` | Kiểm tra mật khẩu cũ; không trùng cũ; xóa `mustChangePassword`; thu hồi phiên. **Frontend: Có (`FirstTimeChangePasswordModal`, `ChangePasswordTab`)**. |
| 17 | `PUT` | `/users/{id}` | Cập nhật hồ sơ & kho | `UpdateUserRequest` | `UserResponse` | `ADMIN` | `UserController.updateUser` / `UserServiceImpl` | Thu hồi phiên nếu đổi `expiresAt`/role/warehouses. **Frontend: Có (`EditUserModal`)**. |
| 18 | `POST` | `/users/{id}/force-logout` | Ép đăng xuất tất cả phiên | `@PathVariable id` | `String` | `ADMIN` | `UserController.forceLogout` / `UserServiceImpl` | Thu hồi DB + Redis, ghi `AuditLog`. **Frontend: Có (`LockUserModal`, `UserSecurityAuditModal`)**. |
| 19 | `GET` | `/users/{id}/security-log` | Nhật ký rủi ro & phiên gần nhất | `@PathVariable id` | `UserSecurityLogResponse` | `ADMIN` | `UserController.getUserSecurityLog` / `UserServiceImpl` | Mức rủi ro `LOCKED`/`WARNING`/`SAFE`. **Frontend: Có (`UserSecurityAuditModal`)**. |
| 20 | `GET` | `/users/audit-logs` | 50 Audit Log mới nhất | — | `List<AuditLogResponse>` | `ADMIN` | `UserController.getAuditLogs` / `UserServiceImpl` | **Frontend: Có (`DashboardPageV2`)**. |
| 21 | `GET` | `/users/{id}/audit-logs` | Audit Log theo User | `@PathVariable id` | `List<AuditLogResponse>` | `ADMIN` | `UserController.getUserAuditLogs` / `UserServiceImpl` | Lọc theo `targetName == username`. **Frontend: Có (`UserSecurityAuditModal`)**. |
| 22 | `GET` | `/users/rbac/matrix` | Xem ma trận 20 quyền RBAC | — | `List<RbacMatrixResponse>` | `ADMIN`, `WAREHOUSE_MANAGER` | `UserController.getRbacMatrix` / `UserServiceImpl` | `adminAllowed` luôn gán `true`. **Frontend: Có (`RbacMatrixModal`)**. |
| 23 | `POST` | `/users/rbac/matrix` | Lưu quyền theo vai trò | `UpdateRbacMatrixRequest` | `String` | `ADMIN` | `UserController.updateRbacMatrix` / `UserServiceImpl` | Cấm sửa `ROLE_ADMIN`. **Frontend: Có (`RbacMatrixModal`)**. |
| 24 | `GET` | `/users/{userId}/sessions` | Xem phiên của User | `@PathVariable userId` | `List<UserSessionResponse>` | `ADMIN`, `WAREHOUSE_MANAGER` + `enforceSelfOrAdmin` | `UserSessionController.getUserSessions` | Manager chỉ xem phiên của chính mình. **Frontend: Có (`PdaDeviceManagerTab`, `UserSecurityAuditModal`)**. |
| 25 | `DELETE` | `/users/{userId}/sessions/{sessionId}` | Thu hồi 1 phiên của User | `userId`, `sessionId` | `String` | `ADMIN`, `WAREHOUSE_MANAGER` + `enforceSelfOrAdmin` | `UserSessionController.revokeSession` | Blacklist Redis + cập nhật `UserSession`. **Frontend: Có (`PdaDeviceManagerTab`)**. |
| 26 | `DELETE` | `/users/{userId}/sessions/others` | Thu hồi các phiên khác của User | `userId` | `String` | `ADMIN`, `WAREHOUSE_MANAGER` + `enforceSelfOrAdmin` | `UserSessionController.revokeOtherSessions` | **Frontend: Chưa gọi** (hàm `revokeOtherDeviceSessions` khai báo chưa dùng). |
| 27 | `GET` | `/users/me/sessions` | Xem các phiên của tôi | Bearer Token | `List<UserSessionResponse>` | Authenticated | `UserSessionController.getMySessions` | **Frontend: Có (`ActiveSessionsTab`)**. |
| 28 | `DELETE` | `/users/me/sessions/{sessionId}` | Thu hồi 1 phiên của tôi | `sessionId` | `String` | Authenticated | `UserSessionController.revokeMySession` | **Frontend: Có (`ActiveSessionsTab`)**. |
| 29 | `DELETE` | `/users/me/sessions/others` | Đóng các thiết bị khác của tôi | Bearer Token | `String` | Authenticated | `UserSessionController.revokeMyOtherSessions` | **Frontend: Có (`ActiveSessionsTab`)**. |
| 30 | `PUT` | `/users/me/sessions/current-location` | Cập nhật vị trí/IP phiên hiện tại | `Map{location, ip}` | `String` | Authenticated | `UserSessionController.updateCurrentLocation` | **Frontend: Có (nền sau login tại `authService`)**. |
| 31 | `GET` | `/users/trusted-networks` | Lấy cấu hình IP tin cậy các kho | — | `List<Warehouse>` (**Entity thô**) | `ADMIN`, `WAREHOUSE_MANAGER` | `UserSessionController.getTrustedNetworks` | Lọc theo `allowedWarehouseIds`. **Frontend: Có (`PdaDeviceManagerTab`)**. |
| 32 | `PUT` | `/users/trusted-networks/{warehouseId}` | Cập nhật IPv4/CIDR tin cậy | `Map{trustedIps}` | `String` | `ADMIN` | `UserSessionController.updateTrustedNetwork` | Kiểm tra hợp lệ qua `DeviceDetectorUtil.validateTrustedIps`. **Frontend: Có (`PdaDeviceManagerTab`)**. |

### 2.3. Module `masterdata` — Kho, Vị trí, Sản phẩm, Danh mục, Đối tác (30 endpoint)

| # | Method | Full Endpoint (`/api/v1/...`) | Mục đích | Request Body / Params | Response | Role / `@PreAuthorize` | Controller.Method / Service | Điều kiện & Frontend Usage |
|---:|---|---|---|---|---|---|---|---|
| 33 | `GET` | `/masterdata/warehouses` | Danh sách chi nhánh kho | — | `List<Warehouse>` | Authenticated | `WarehouseController.getAllWarehouses` / `WarehouseServiceImpl` | Lọc theo `allowedWarehouseIds`. **Frontend: Có**. |
| 34 | `GET` | `/masterdata/warehouses/{id}` | Chi tiết 1 kho | `@PathVariable id` | `Warehouse` | Authenticated | `WarehouseController.getWarehouseById` | Kiểm tra `requireWarehouseAccess`. **Frontend: Chưa gọi**. |
| 35 | `POST` | `/masterdata/warehouses` | Tạo chi nhánh kho mới | `Warehouse` | `Warehouse` | `ADMIN` | `WarehouseController.createWarehouse` | Tự sinh `WH*` & ô `ZONE_QUA` mặc định. **Frontend: Có (`WarehousesManagementPage`)**. |
| 36 | `PUT` | `/masterdata/warehouses/{id}` | Cập nhật thông tin kho | `Warehouse` | `Warehouse` | `ADMIN`, `WAREHOUSE_MANAGER` | `WarehouseController.updateWarehouse` | Chỉ `ADMIN` sửa được `trustedIps`. **Frontend: Có (`WarehousesManagementPage`)**. |
| 37 | `PATCH` | `/masterdata/warehouses/{id}/status` | Bật/tắt trạng thái kho | `Map{isActive}` | `Warehouse` | `ADMIN`, `WAREHOUSE_MANAGER` | `WarehouseController.updateStatus` | Cấm tắt khi còn tồn/giữ chỗ hoặc đơn PO/SO mở. **Frontend: Chưa gọi** (`deleteWarehouse` chưa gắn UI). |
| 38 | `GET` | `/masterdata/locations` | Danh sách ô kệ | `?warehouseId` | `List<Location>` | Authenticated | `LocationController.getAllLocations` / `LocationServiceImpl` | Lọc theo `allowedWarehouseIds`. **Frontend: Có**. |
| 39 | `GET` | `/masterdata/locations/occupancy` | Mức độ lấp đầy ô kệ | — | `List<LocationOccupancyDto>` | Authenticated | `LocationController.getLocationOccupancy` | Lọc kho; tính cân nặng, lô FEFO, trạng thái `EMPTY`/`OCCUPIED`/`RESERVED`/`EXPIRING`. **Frontend: Có (`LocationLayoutPage`, `DashboardPageV2`, `PutawayExecutionModal`, `CustomLabelPrintSection`)**. |
| 40 | `GET` | `/masterdata/locations/zone/{zoneCode}` | Ô kệ theo phân khu | `@PathVariable zoneCode` | `List<Location>` | Authenticated | `LocationController.getLocationsByZone` | **Frontend: Chưa gọi**. |
| 41 | `GET` | `/masterdata/locations/barcode/{binBarcode}` | Tìm ô kệ theo barcode | `@PathVariable binBarcode` | `Location` | Authenticated | `LocationController.getLocationByBarcode` | Kiểm tra quyền kho. **Frontend: Chưa gọi**. |
| 42 | `PATCH` | `/masterdata/locations/{id}/status` | Khóa / mở khóa ô kệ | `?isActive` | `Location` | `ADMIN`, `WAREHOUSE_MANAGER` | `LocationController.updateLocationStatus` | Cấm khóa `ZONE_QUA` hoặc ô có `onHand > 0` / `reserved > 0`. **Frontend: Có (`BinDetailPanel`, `BinLabelPrintSection`)**. |
| 43 | `POST` | `/masterdata/products/ai-suggest-sku` | Gợi ý SKU & danh mục từ tên | `Map{name}` | `AiSkuSuggestionDto` | `ADMIN`, `WAREHOUSE_MANAGER` | `ProductController.suggestSkuByAi` / `AiSkuService` | Gọi Gemini, fallback Regex 8 nhóm + Zero-Collision. **Frontend: Có (`CreateProductModal`)**. |
| 44 | `GET` | `/masterdata/products` | Danh sách SKU active/không xóa | — | `List<Product>` | Authenticated | `ProductController.getAllProducts` / `ProductServiceImpl` | Che giá nếu thiếu `PRICE_VIEW`. **Frontend: Có**. |
| 45 | `GET` | `/masterdata/products/barcode/{barcode}` | Tìm SP theo mã vạch | `barcode` | `Product` | Authenticated | `ProductController.getProductByBarcode` | **Frontend: Chưa gọi**. |
| 46 | `GET` | `/masterdata/products/sku/{sku}` | Tìm SP theo SKU | `sku` | `Product` | Authenticated | `ProductController.getProductBySku` | **Frontend: Chưa gọi**. |
| 47 | `POST` | `/masterdata/products` | Tạo sản phẩm mới | `Product` | `Product` | `ADMIN`, `WAREHOUSE_MANAGER` | `ProductController.createProduct` | Auto sinh EAN-13 `893*`; kiểm tra `safety<=reorder<=max`, category-supplier match. **Frontend: Có (`CreateProductModal`, `ImportProductsModal`)**. |
| 48 | `PUT` | `/masterdata/products/{id}` | Cập nhật sản phẩm | `Product` | `Product` | `ADMIN`, `WAREHOUSE_MANAGER` | `ProductController.updateProduct` | Cấm đổi SKU; khóa sửa unit/storageCondition/batch/expiry nếu đang có tồn/lô; cấm sửa giá nếu thiếu `PRICE_VIEW`. **Frontend: Có (`EditProductModal`)**. |
| 49 | `PATCH` | `/masterdata/products/{id}/status` | Đổi trạng thái kích hoạt SP | `Map{isActive}` | `Product` | `ADMIN`, `WAREHOUSE_MANAGER` | `ProductController.updateProductStatus` | **Frontend: Chưa nối** (`handleProductStatus` không truyền vào `ProductTable`). |
| 50 | `DELETE` | `/masterdata/products/{id}` | Xóa mềm sản phẩm | `@PathVariable id` | `Product` | `ADMIN`, `WAREHOUSE_MANAGER` | `ProductController.deleteProduct` | Chặn nếu còn tồn hoặc PO/SO mở. **Frontend: Có (`EditProductModal`)**. |
| 51 | `DELETE` | `/masterdata/products/{id}/hard` | Xóa cứng sản phẩm | `@PathVariable id` | `Void` | `ADMIN` | `ProductController.hardDeleteProduct` | Chặn nếu từng phát sinh lô, tồn hoặc dòng PO/SO. **Frontend: Chưa gọi**. |
| 52 | `POST` | `/masterdata/products/{id}/restore` | Khôi phục sản phẩm đã xóa mềm | `@PathVariable id` | `Product` | `ADMIN`, `WAREHOUSE_MANAGER` | `ProductController.restoreProduct` | Yêu cầu danh mục cha còn active. **Frontend: Chưa nối**. |
| 53 | `GET` | `/masterdata/categories` | Danh sách danh mục | — | `List<Category>` | Authenticated | `CategoryController.getAllCategories` | Kèm `productCount`, `childCount`. **Frontend: Có (`ProductsPage`)**. |
| 54 | `POST` | `/masterdata/categories` | Tạo danh mục | `Category` | `Category` | `ADMIN`, `WAREHOUSE_MANAGER` | `CategoryController.createCategory` | Kiểm tra danh mục cha hợp lệ. **Frontend: Có (`CategoryTable`)**. |
| 55 | `PUT` | `/masterdata/categories/{id}` | Sửa danh mục | `Category` | `Category` | `ADMIN`, `WAREHOUSE_MANAGER` | `CategoryController.updateCategory` | Chặn vòng lặp cha-con; cấm đổi `code` khi đã gắn SP/con. **Frontend: Có (`CategoryTable`)**. |
| 56 | `PATCH` | `/masterdata/categories/{id}/status` | Bật/tắt danh mục | `Map{isActive}` | `Category` | `ADMIN`, `WAREHOUSE_MANAGER` | `CategoryController.updateCategoryStatus` | Chặn tắt khi còn con active. **Frontend: Có (`CategoryTable`)**. |
| 57 | `DELETE` | `/masterdata/categories/{id}` | Xóa mềm danh mục | `id` | `Category` | `ADMIN`, `WAREHOUSE_MANAGER` | `CategoryController.deleteCategory` | Chặn nếu còn SP/danh mục con. **Frontend: Có (`CategoryTable`)**. |
| 58 | `POST` | `/masterdata/categories/{id}/restore` | Khôi phục danh mục | `id` | `Category` | `ADMIN`, `WAREHOUSE_MANAGER` | `CategoryController.restoreCategory` | Chặn nếu cha bị khóa/xóa. **Frontend: Có (`CategoryTable`)**. |
| 59 | `GET` | `/masterdata/suppliers` | Danh sách NCC / Đối tác | — | `List<Supplier>` | Authenticated | `SupplierController.getAllSuppliers` | Kèm `activeProductsCount`. **Frontend: Có (`ProductsPage`, `CreatePoModal`)**. |
| 60 | `POST` | `/masterdata/suppliers` | Tạo NCC / Khách hàng B2B | `Supplier` | `Supplier` | `ADMIN`, `WAREHOUSE_MANAGER` | `SupplierController.createSupplier` | Gắn `categories`; auto mã `SUP-*` nếu trống. **Frontend: Có (`CreateSupplierModal`)**. |
| 61 | `PUT` | `/masterdata/suppliers/{id}` | Cập nhật đối tác | `Supplier` | `Supplier` | `ADMIN`, `WAREHOUSE_MANAGER` | `SupplierController.updateSupplier` | Khóa cứng `code`; chặn gỡ nhóm hàng nếu còn SP dùng. **Frontend: Có (`EditSupplierModal`)**. |
| 62 | `PATCH` | `/masterdata/suppliers/{id}/status` | Bật/tắt đối tác | `Map{isActive}` | `Supplier` | `ADMIN`, `WAREHOUSE_MANAGER` | `SupplierController.updateSupplierStatus` | Chặn tắt khi còn PO mở. **Frontend: Có (`SupplierTable`)**. |

### 2.4. Module `order` — Đơn Nhập, Xuất & RTV (`OrderController` — 14 endpoint / 15 URI)

| # | Method | Full Endpoint (`/api/v1/...`) | Mục đích | Request Body / Params | Response | Role / `@PreAuthorize` | Controller.Method / Service | Điều kiện & Frontend Usage |
|---:|---|---|---|---|---|---|---|---|
| 63 | `GET` | `/orders/inbound` | Danh sách đơn nhập PO | `?warehouseId` | `List<InboundOrder>` (Entity) | Authenticated | `OrderController.getInboundOrders` / `InboundService` | Lọc kho; che giá nếu thiếu `PRICE_VIEW`. **Frontend: Có**. |
| 64 | `POST` | `/orders/inbound` | Tạo đơn nhập PO | `CreateInboundOrderRequest` | `InboundOrder` | `ADMIN`, `WAREHOUSE_MANAGER` | `OrderController.createInboundOrder` / `InboundService` | Kiểm tra NCC (`!CUST-*`), SP active & khớp NCC. **Frontend: Có (`CreatePoModal`)**. |
| 65 | `PUT` | `/orders/inbound/{id}/receive` | Tiếp nhận & QC tại Staging | `ReceiveInboundRequest` | `InboundOrder` | `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` | `OrderController.receiveInbound` / `InboundService` | Kiểm tra dung sai `10%`, HSD `>= today`. **Frontend: Có (`ReceiveQcModal`, `InboundStagingTab`)**. |
| 66 | `PUT` | `/orders/inbound/{id}/close` | Đóng sớm / hủy PO | `?reason=...` | `InboundOrder` | `ADMIN`, `WAREHOUSE_MANAGER` | `OrderController.closeInboundOrder` / `InboundService` | Cấm đóng nếu Staging còn hàng chưa cất. **Frontend: Có (`InboundOrdersPage`)**. |
| 67 | `POST` | `/orders/inbound/putaway` | Cất hàng lên ô kệ | `ExecutePutawayRequest` | `InboundOrder` | `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` | `OrderController.executePutaway` / `InboundService` | Chặn cất trùng `expectedStockedQty`, tải trọng, bảo quản; ghi `INBOUND` ledger. **Frontend: Có (`PutawayExecutionModal`, `PutawayTab`)**. |
| 68 | `POST` | `/orders/inbound/suggest-location` | Gợi ý ô kệ tối ưu | `SuggestLocationRequest` | `Location` (Entity) | `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` | `OrderController.suggestOptimalPutAwayLocation` | Tránh `ZONE_QUA`, khớp bảo quản, `> 100 kg` ưu tiên tầng `S01`. **Frontend: Có (`PutawayExecutionModal`, `PutawayTab`)**. |
| 69 | `GET` | `/orders/outbound` | Danh sách đơn xuất SO/RTV | `?warehouseId` | `List<OutboundOrderResponse>` | Authenticated | `OrderController.getOutboundOrders` / `OutboundService` | Lọc kho; che `unitPrice` nếu thiếu `PRICE_VIEW`. **Frontend: Có**. |
| 70 | `GET` | `/orders/outbound/partners` | Đối tác nhận cho xuất kho | `?warehouseId` | `List<Supplier>` | Authenticated | `OrderController.getWarehousePartners` / `OutboundService` | Trả tất cả `Supplier` active có mã (chưa lọc theo V5 `wms_supplier_warehouse`). **Frontend: Có (`CreateOutboundModal`)**. |
| 71 | `GET` | `/orders/outbound/available-products` | Tồn khả dụng theo kho | `?warehouseId&includeUnavailable` | `List<OutboundStockResponse>` | Authenticated | `OrderController.getAvailableProducts` / `OutboundService` | **Frontend: Chưa gọi** (Modal xuất gọi `/inventory/closing-balances`). |
| 72 | `POST` | `/orders/outbound` | Tạo đơn xuất SO / RTV | `CreateOutboundOrderRequest` | `OutboundOrderResponse` | `ADMIN`, `WAREHOUSE_MANAGER` | `OrderController.createOutboundOrder` / `OutboundService` | SO chấp nhận `partnerId` hoặc `customerName` 2–100 ký tự; RTV cấm `CUST-*` và kiểm tra `rtvEligibleQty`. **Frontend: Có (`CreateOutboundModal`)**. |
| 73 | `PUT` | `/orders/outbound/{id}/allocate-fefo` | Phân bổ & giữ chỗ FEFO/FIFO | `@PathVariable id` | `OutboundOrderResponse` | `ADMIN`, `WAREHOUSE_MANAGER` | `OrderController.allocateFefo` / `OutboundService` | Khóa `PESSIMISTIC_WRITE`, tạo `PickAllocation` + `StockReservation`. **Frontend: Có (`OutboundOrderTable`)**. |
| 74 | `PUT` | `/orders/outbound/{id}/confirm-picking` *(alias `/outbound/{id}/start-picking`)* | Xác nhận lấy hàng / Short-pick | `ConfirmPickingRequest` (tùy chọn) | `OutboundOrderResponse` | `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` | `OrderController.confirmPicking` / `OutboundService` | Chuyển `PICKING`, giải phóng phần thiếu nếu short-pick. **Frontend: Có (`PickingExecutionModal`, `PickingFefoTab` dùng `/confirm-picking`)**. |
| 75 | `PUT` | `/orders/outbound/{id}/dispatch` | Xuất kho chính thức | `@PathVariable id` | `OutboundOrderResponse` | `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` | `OrderController.dispatchOutboundOrder` / `OutboundService` | Tự allocate nếu `PENDING`; trừ `on_hand` & `reserved`, ghi `OUTBOUND` ledger. **Frontend: Có (`OutboundOrderTable`, `PickingFefoTab`)**. |
| 76 | `PUT` | `/orders/outbound/{id}/cancel` | Hủy đơn xuất | `@PathVariable id` | `OutboundOrderResponse` | `ADMIN`, `WAREHOUSE_MANAGER` | `OrderController.cancelOutboundOrder` / `OutboundService` | Giải phóng giữ chỗ; ghi chú `PUTBACK` + alert `ERROR` nếu đang `PICKING`. **Frontend: Có (`OutboundOrdersPage`, `OutboundDetailModal`)**. |

### 2.5. Module `inventory` — Tồn kho, Cảnh báo, Sổ cái, Chuyển vị trí & Kiểm kê (`InventoryController` — 20 endpoint)

| # | Method | Full Endpoint (`/api/v1/...`) | Mục đích | Request Body / Params | Response | Role / `@PreAuthorize` | Controller.Method / Service | Điều kiện & Frontend Usage |
|---:|---|---|---|---|---|---|---|---|
| 77 | `GET` | `/inventory` | Tồn chi tiết theo vị trí × lô | `?warehouseId` | `List<InventoryBalanceResponse>` | Authenticated | `InventoryController.getAllBalances` / `InventoryQueryServiceImpl` | **Frontend: Có (`InventoryBalancePage`, `DashboardPageV2`, `ProductsPage`, `BatchLabelPrintSection`, `OperatorPortalPage`, `LabelScannerInspectorModal`)**. |
| 78 | `GET` | `/inventory/closing-balances` | Tổng hợp tồn theo SKU × Kho | `?warehouseId` | `List<OutboundStockResponse>` | Authenticated | `InventoryController.getClosingBalances` / `WarehouseStockService` | Tính `onHand`, `reserved`, `unavailable`, `available`, `rtvEligible`. **Frontend: Có (`CreateOutboundModal`, `InventoryBalancePage`, `productService`)**. |
| 79 | `GET` | `/inventory/alerts/safety-stock` | Cảnh báo dưới tồn an toàn | `?warehouseId` | `List<SafetyStockAlertResponse>` | Authenticated | `InventoryController.getSafetyStockAlerts` | Ngưỡng `OUT_OF_STOCK` / `CRITICAL` / `WARNING`. **Frontend: Có (`InventoryBalancePage`)**. |
| 80 | `GET` | `/inventory/alerts/expiring` | Cảnh báo lô cận hạn (<=45 ngày) | `?warehouseId` | `List<ExpiringBatchAlertResponse>` | Authenticated | `InventoryController.getExpiringBatchAlerts` | **Frontend: Có (`InventoryBalancePage`, `DashboardPageV2`)**. |
| 81 | `GET` | `/inventory/alerts/slow-moving` | Cảnh báo hàng tồn chậm (>=45 ngày) | `?warehouseId` | `List<SlowMovingStockAlertResponse>` | Authenticated | `InventoryController.getSlowMovingStockAlerts` | Che giá vốn/giá trị tồn nếu thiếu `PRICE_VIEW`. **Frontend: Có (`InventoryBalancePage`)**. |
| 82 | `PUT` | `/inventory/batches/{id}/quarantine` | Phong tỏa lô hàng sang `QUARANTINE` | `?reason=...` | `String` (`"QUARANTINE"`) | `ADMIN`, `WAREHOUSE_MANAGER` | `InventoryController.quarantineBatch` | Chặn nếu lô đang có `reservedQty > 0`. **Frontend: Có (`SafetyStockAlertsPanel`)**. |
| 83 | `GET` | `/inventory/ledger` | Tra cứu sổ cái thẻ kho | `?warehouseId&productId&locationId&batchId&transactionType&limit=100` | `List<StockLedgerResponse>` | Authenticated | `InventoryController.getStockLedgers` | *(Lưu ý: Admin không filter bị giới hạn top 50 mặc định)*. **Frontend: Có (`InventoryBalancePage`)**. |
| 84 | `GET` | `/inventory/ledger/reference/{referenceCode}` | Sổ cái theo mã chứng từ | `@PathVariable referenceCode` | `List<StockLedgerResponse>` | Authenticated | `InventoryController.getLedgersByReferenceCode` | **Frontend: Có (`OutboundOrdersPage`, `StockTransferHistoryTable`)**. |
| 85 | `GET` | `/inventory/audit` | Danh sách đợt kiểm kê | `?warehouseId` | `List<InventoryAuditResponse>` | Authenticated | `InventoryController.getAllAudits` / `InventoryAuditServiceImpl` | Ẩn tồn hệ thống nếu `Blind Count` & `OPERATOR`. **Frontend: Có (`AuditManagementPage`, `DashboardPageV2`, `BlindCountTab`)**. |
| 86 | `GET` | `/inventory/audit/{id}` | Chi tiết 1 đợt kiểm kê | `@PathVariable id` | `InventoryAuditResponse` | Authenticated | `InventoryController.getAuditById` | Có áp dụng Blind Count masking. **Frontend: Có (`AuditManagementPage`)**. |
| 87 | `POST` | `/inventory/audit/preview` | Xem trước số dòng phạm vi kiểm kê | `AuditScopePreviewRequest` | `AuditScopePreviewResponse` | `ADMIN`, `WAREHOUSE_MANAGER` | `InventoryController.previewAuditScope` | Hỗ trợ `ALL`/`ZONE`/`BIN`/`SKU`. **Frontend: Có (`CreateAuditSessionModal`)**. |
| 88 | `POST` | `/inventory/audit` | Tạo đợt kiểm kê & chốt snapshot | `CreateAuditRequest` | `InventoryAuditResponse` | `ADMIN`, `WAREHOUSE_MANAGER` | `InventoryController.createAudit` | Từ chối nếu 0 dòng tồn khớp phạm vi. **Frontend: Có (`AuditManagementPage`)**. |
| 89 | `POST` | `/inventory/audit/{id}/count` | Nhập số lượng thực đếm | `RecordCountRequest` (`countedQty` hoặc `actualQuantity`) | `InventoryAuditResponse` | `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` | `InventoryController.recordCount` | **Frontend: Có (`AuditCountingModal` gửi `countedQty`, `BlindCountTab` gửi `actualQuantity`)**. |
| 90 | `POST` | `/inventory/audit/{id}/recount` | Phúc tra vòng 2 (khác người đếm) | `RecordCountRequest` | `InventoryAuditResponse` | `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` | `InventoryController.recountItem` | Bắt buộc SoD `!= countedBy`. **Frontend: Có (`AuditDiscrepancyModal`)**. |
| 91 | `PUT` | `/inventory/audit/{id}/reconcile` | Duyệt cân đối & điều chỉnh tồn | `@PathVariable id` | `InventoryAuditResponse` | `ADMIN`, `WAREHOUSE_MANAGER` | `InventoryController.reconcileAudit` | Bắt buộc SoD; sinh `StockAdjustment` + `ADJUSTMENT` ledger. **Frontend: Có (`AuditDiscrepancyModal`)**. |
| 92 | `PUT` | `/inventory/audit/{id}/cancel` | Hủy đợt kiểm kê | `?reason=...` | `InventoryAuditResponse` | `ADMIN`, `WAREHOUSE_MANAGER` | `InventoryController.cancelAudit` | **Frontend: Chưa gọi**. |
| 93 | `POST` | `/inventory/reserve` | Giữ chỗ tồn kho thủ công | `ReserveStockRequest` | `Map` (trạng thái tồn mới) | `ADMIN`, `WAREHOUSE_MANAGER` | `InventoryController.reserveStock` / `InventoryLockService` | Kiểm tra kho tại Controller, khóa bi quan. **Frontend: Có (`StockBalanceTable`)**. |
| 94 | `POST` | `/inventory/release` | Giải phóng giữ chỗ thủ công | `ReserveStockRequest` | `Map` (trạng thái tồn mới) | `ADMIN`, `WAREHOUSE_MANAGER` | `InventoryController.releaseStock` / `InventoryLockService` | Bảo vệ phần đang giữ cho `StockReservation` của đơn SO. **Frontend: Có (`StockBalanceTable`)**. |
| 95 | `GET` | `/inventory/transfers` | Lịch sử điều chuyển vị trí | `?warehouseId` | `List<StockTransferResponse>` | `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` | `InventoryController.getAllTransfers` / `StockTransferService` | **Frontend: Có (`InventoryBalancePage`)**. |
| 96 | `POST` | `/inventory/transfers` | Thực hiện chuyển vị trí nội bộ | `CreateStockTransferRequest` | `StockTransferResponse` | `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` | `InventoryController.executeTransfer` / `StockTransferService` | Cùng kho, lock tăng dần `locationId`, ghi 2 dòng `TRANSFER`. **Frontend: Có (`StockTransferModal`, `StockTransferTab`)**. |

### 2.6. Module `reporting`, `notification` & `smartquery` (18 endpoint)

| # | Method | Full Endpoint (`/api/v1/...`) | Mục đích | Request Body / Params | Response | Role / `@PreAuthorize` | Controller.Method / Service | Điều kiện & Frontend Usage |
|---:|---|---|---|---|---|---|---|---|
| 97 | `GET` | `/reports/jobs` | Lịch sử các job xuất báo cáo | `?month=YYYY-MM` | `List<ReportJob>` | `ADMIN`, `WAREHOUSE_MANAGER` | `ReportJobController.getReportJobs` | Admin xem hết; Manager chỉ xem của mình. **Frontend: Có (`ReportsRealPage`)**. |
| 98 | `GET` | `/reports/transactions/excel` | Tải ngay báo cáo giao dịch | `?month&warehouseId` | Binary `.xlsx` | `ADMIN`, `WAREHOUSE_MANAGER` | `ReportJobController.exportTransactionsExcel` | `RPT-LEDGER`. **Frontend: Có**. |
| 99 | `GET` | `/reports/inbound/excel` | Tải ngay báo cáo nhập kho | `?month&warehouseId` | Binary `.xlsx` | `ADMIN`, `WAREHOUSE_MANAGER` | `ReportJobController.exportInboundExcel` | `RPT-INBOUND` (ẩn giá nếu thiếu `PRICE_VIEW`). **Frontend: Có**. |
| 100 | `GET` | `/reports/expiry/excel` | Tải ngay báo cáo cân đối FEFO | `?month&warehouseId` | Binary `.xlsx` | `ADMIN`, `WAREHOUSE_MANAGER` | `ReportJobController.exportExpiryExcel` | `RPT-EXPIRY`. **Frontend: Có**. |
| 101 | `GET` | `/reports/slotting/excel` | Tải ngay báo cáo lấp đầy ô kệ | `?month&warehouseId` | Binary `.xlsx` | `ADMIN`, `WAREHOUSE_MANAGER` | `ReportJobController.exportSlottingExcel` | `RPT-SLOTTING`. **Frontend: Có**. |
| 102 | `GET` | `/reports/fulfillment/excel` | Tải ngay báo cáo hiệu suất SLA | `?month&warehouseId` | Binary `.xlsx` | `ADMIN`, `WAREHOUSE_MANAGER` | `ReportJobController.exportFulfillmentExcel` | `RPT-FULFILLMENT`. **Frontend: Có**. |
| 103 | `GET` | `/reports/jobs/{id}/download` | Tải lại file từ lịch sử job | `@PathVariable id`, `?month&warehouseId` | Binary `.xlsx` | `ADMIN`, `WAREHOUSE_MANAGER` | `ReportJobController.downloadReportJob` | Sinh lại Excel trực tiếp từ DB hiện tại. **Frontend: Có (`ReportsRealPage`)**. |
| 104 | `POST` | `/reports/export` | Đẩy job xuất Excel qua RabbitMQ | `ExportReportRequest{reportType, month, warehouseId}` | `ReportJob` (`QUEUED` hoặc `COMPLETED`) | `ADMIN`, `WAREHOUSE_MANAGER` | `ReportJobController.createExportJob` / `ReportTaskProducer` | Fallback đồng bộ nếu RabbitMQ lỗi. **Frontend: Có (`ReportsRealPage`)**. |
| 105 | `DELETE` | `/reports/jobs/{id}` | Xóa bản ghi lịch sử báo cáo | `@PathVariable id` | `Void` | `ADMIN`, `WAREHOUSE_MANAGER` | `ReportJobController.deleteReportJob` | Check ownership (`createdBy` hoặc `ADMIN`). **Frontend: Có (`ReportsRealPage`)**. |
| 106 | `GET` | `/notifications/recent` | Danh sách thông báo gần đây (RAM) | — | `List<NotificationMessage>` | Authenticated | `NotificationController.getRecentNotifications` | Lọc theo kho & ẩn `blindProtected` với `OPERATOR`. **Frontend: Có (`NotificationContext`)**. |
| 107 | `GET` | `/notifications/unread-count` | Đếm số thông báo chưa đọc | — | `Map{unreadCount}` | Authenticated | `NotificationController.getUnreadCount` | **Frontend: Chưa gọi** (tự đếm trên client từ `/recent`). |
| 108 | `GET` | `/notifications/stream` | Kênh đẩy thông báo SSE | — | `SseEmitter` (`text/event-stream`) | Authenticated | `NotificationController.streamNotifications` | Max 6 kết nối/user, timeout 180s. **Frontend: Có (`NotificationContext`)**. |
| 109 | `PUT` | `/notifications/{id}/read` | Đánh dấu 1 thông báo đã đọc | `@PathVariable id` | `Void` | Authenticated | `NotificationController.markAsRead` | Lưu in-memory theo `username`. **Frontend: Có**. |
| 110 | `PUT` | `/notifications/read-all` | Đánh dấu tất cả đã đọc | — | `Void` | Authenticated | `NotificationController.markAllAsRead` | **Frontend: Có**. |
| 111 | `POST` | `/notifications/test` | Bắn thông báo test qua SSE | `?title&message&severity&type&warehouseId&blindProtected` | `NotificationMessage` | `ADMIN`, `WAREHOUSE_MANAGER` | `NotificationController.sendTestNotification` | **Frontend: Chưa nối nút UI** (`triggerTestAlert` chưa bind). |
| 112 | `POST` | `/smartquery/chat` | Hỏi đáp Kora AI (Text-to-SQL / Chẩn đoán) | `AiChatRequest{question, warehouseCode, history}` | `AiChatResponse` | `ADMIN`, `WAREHOUSE_MANAGER` | `SmartQueryController.chat` / `AiChatService` | Yêu cầu `GEMINI_API_KEY`; kiểm duyệt AST trên 2 View. **Frontend: Có (`SmartAssistantPage`, `FloatingGeminiWidget`)**. |
| 113 | `POST` | `/smartquery/diagnose` | Chẩn đoán SO/SKU/Kho bằng AI Tools | `AiDiagnoseRequest` | `AiDiagnosisResponse` | `ADMIN`, `WAREHOUSE_MANAGER` | `SmartQueryController.diagnose` / `GeminiDiagnosticService` | Function Calling 4 tool đọc kho thật. **Frontend: Có (`GeminiAssistantDrawer`)**. |
| 114 | `POST` | `/smartquery/sanitize-sql` | Kiểm duyệt câu lệnh SQL qua AST | `SanitizeSqlRequest{sql}` | `Map{inputSql, sanitizedSql}` | `ADMIN`, `WAREHOUSE_MANAGER` | `SmartQueryController.sanitizeSql` / `AiSqlGuard`, `SqlAstSanitizer` | Chặn write/system tables, ép `LIMIT`, tiêm `warehouse_code` cho non-Admin. **Frontend: Chưa gọi trực tiếp**. |

---

## 3. Thống kê đối chiếu API đang dùng vs Chưa gọi từ Frontend

- **Tổng số API đang được Frontend gọi:** **96 / 114** endpoint (`~84.2%`).
- **Tổng số API Backend chưa tìm thấy nơi gọi từ Frontend (18 endpoint):**
  1. `GET /auth/me`
  2. `GET /users/{id}` *(UI đọc trực tiếp từ danh sách `GET /users`)*
  3. `PUT /users/{id}/role` *(hàm `userService.updateUserRole` tồn tại nhưng Form sửa dùng `PUT /users/{id}`)*
  4. `DELETE /users/{userId}/sessions/others` *(Frontend chỉ gọi `/users/me/sessions/others`)*
  5. `GET /masterdata/warehouses/{id}`
  6. `PATCH /masterdata/warehouses/{id}/status` *(`warehouseService.deleteWarehouse` chưa nối UI)*
  7. `GET /masterdata/locations/zone/{zoneCode}`
  8. `GET /masterdata/locations/barcode/{binBarcode}`
  9. `GET /masterdata/products/barcode/{barcode}`
  10. `GET /masterdata/products/sku/{sku}`
  11. `PATCH /masterdata/products/{id}/status` *(đã viết hàm nhưng chưa truyền vào `ProductTable`)*
  12. `DELETE /masterdata/products/{id}/hard`
  13. `POST /masterdata/products/{id}/restore` *(chỉ nằm trong `handleProductStatus` chưa nối `ProductTable`)*
  14. `GET /orders/outbound/available-products` *(`outboundService.getAvailableProducts` chưa dùng vì Modal dùng `/inventory/closing-balances`)*
  15. `PUT /inventory/audit/{id}/cancel`
  16. `GET /notifications/unread-count`
  17. `POST /notifications/test` *(`NotificationContext.triggerTestAlert` chưa nối nút UI)*
  18. `POST /smartquery/sanitize-sql` *(dùng trong script E2E & kiểm thử bảo mật)*

---


## PHẦN VI. GIAO DIỆN NGƯỜI DÙNG VÀ PHÂN QUYỀN

> Tổng hợp đầy đủ **Mục 3.5 (Phân quyền người dùng)** và **Mục 3.12 (Phân tích giao diện người dùng)** dựa trên `SecurityConfig.java`, `JwtAuthenticationFilter.java`, `UserServiceImpl.java`, `UserSessionServiceImpl.java`, `WarehouseAccessService.java`, `V3__seed_core_rbac.sql`, `App.tsx`, `AppRoutes.tsx`, `AppSidebar.tsx`, `AppHeader.tsx`, `ProtectedRoute.tsx`, `rbacModulesData.ts` và toàn bộ 14 trang Frontend.

---

## PHẦN I. PHÂN QUYỀN NGƯỜI DÙNG VÀ QUẢN LÝ PHIÊN (Mục 3.5)

### 1. Các vai trò (Role) thực tế trong hệ thống

Hệ thống sử dụng đúng **3 vai trò** trong bảng `wms_role` (`V3__seed_core_rbac.sql:9-13`), chuẩn hóa qua `UserMapper.normalizeRoleName`:

| STT | Role thực tế trong DB/JWT | Nhóm đối tượng đối chiếu | Tài khoản seed mẫu (`V3`) | Phạm vi mặc định |
|---:|---|---|---|---|
| 1 | `ROLE_ADMIN` | ADMIN | `admin`, `admin1` (mật khẩu `[REDACTED]`) | Quản trị toàn hệ thống, xem tất cả kho (`Optional.empty()`) |
| 2 | `ROLE_WAREHOUSE_MANAGER` | WAREHOUSE MANAGER | `manager01` (mật khẩu `[REDACTED]`) | Quản lý điều hành tại các kho được gán (`WH01`, `WH04`) |
| 3 | `ROLE_OPERATOR` | Thủ kho / Nhân viên hiện trường | `operator01` (mật khẩu `[REDACTED]`) | Vận hành hiện trường tại các kho được gán (`WH01`) |

### 2. Ma trận 20 Permission chi tiết trong Database (`wms_permission` & `wms_role_permission`, `V3`)

| ID | Permission Code | Module | `ROLE_ADMIN` | `ROLE_WAREHOUSE_MANAGER` | `ROLE_OPERATOR` | Ghi chú đối chiếu Backend thực thi |
|---:|---|---|:---:|:---:|:---:|---|
| 1 | `PO_VIEW` | `INBOUND` | ✓ *(tính ẩn qua Admin)* | ✓ | — | `GET /orders/inbound` không gắn `@PreAuthorize`, Operator vẫn gọi được trực tiếp API nếu có token. |
| 2 | `PO_CREATE` | `INBOUND` | ✓ *(qua `hasAnyRole`)* | ✓ | — | `POST /orders/inbound`, `PUT /close` dùng `hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')`. |
| 3 | `PO_RECEIVE` | `INBOUND` | ✓ *(qua `hasAnyRole`)* | ✓ | ✓ | `PUT /orders/inbound/{id}/receive` dùng `hasAnyRole` gồm cả `OPERATOR`. |
| 4 | `PO_PUTAWAY` | `INBOUND` | ✓ *(qua `hasAnyRole`)* | ✓ | — *(lệch)* | **Lệch:** Seed DB không gán `PO_PUTAWAY` cho Operator, nhưng `OrderController` cho phép `OPERATOR` gọi `/putaway` & `/suggest-location` và PDA Tab `2` phục vụ Operator! |
| 5 | `SO_VIEW` | `OUTBOUND` | ✓ *(tính ẩn)* | ✓ | — | `GET /orders/outbound` không gắn `@PreAuthorize`. |
| 6 | `SO_CREATE` | `OUTBOUND` | ✓ *(qua `hasAnyRole`)* | ✓ | — | `POST /orders/outbound`, `PUT /allocate-fefo`, `PUT /cancel` cho `ADMIN`/`WAREHOUSE_MANAGER`. |
| 7 | `SO_PICK` | `OUTBOUND` | ✓ *(qua `hasAnyRole`)* | ✓ | ✓ | `PUT /confirm-picking` (`/start-picking`) cho cả 3 role. |
| 8 | `SO_DISPATCH` | `OUTBOUND` | ✓ *(qua `hasAnyRole`)* | ✓ | — *(lệch)* | **Lệch:** Seed DB không gán `SO_DISPATCH` cho Operator, nhưng `OrderController.dispatchOutboundOrder` cho phép `OPERATOR` và PDA Tab `3` có nút Dispatch! |
| 9 | `INVENTORY_VIEW` | `INVENTORY` | ✓ *(tính ẩn)* | ✓ | ✓ | `GET /inventory`, `/closing-balances`, `/alerts/*` mở cho mọi user đã xác thực. |
| 10 | `INVENTORY_TRANSFER` | `INVENTORY` | ✓ *(qua `hasAnyRole`)* | ✓ | — *(lệch)* | **Lệch:** Seed DB không gán `INVENTORY_TRANSFER` cho Operator, nhưng `InventoryController` cho `OPERATOR` gọi `GET/POST /inventory/transfers` và PDA Tab `4` phục vụ Operator! |
| 11 | `STOCK_LEDGER_VIEW` | `INVENTORY` | ✓ *(tính ẩn)* | ✓ | — | `GET /inventory/ledger*` không gắn `@PreAuthorize`. |
| 12 | `AUDIT_VIEW` | `AUDIT` | ✓ *(tính ẩn)* | ✓ | — | `GET /inventory/audit*` không gắn `@PreAuthorize` (có lọc Blind Count cho Operator). |
| 13 | `AUDIT_CREATE` | `AUDIT` | ✓ *(qua `hasAnyRole`)* | ✓ | — | `POST /audit/preview`, `POST /audit`, `PUT /cancel` cho `ADMIN`/`WAREHOUSE_MANAGER`. |
| 14 | `AUDIT_COUNT` | `AUDIT` | ✓ *(qua `hasAnyRole`)* | ✓ | ✓ | `POST /audit/{id}/count` & `/recount` cho cả 3 role (kèm check SoD). |
| 15 | `AUDIT_APPROVE` | `AUDIT` | ✓ *(qua `hasAnyRole`)* | ✓ | — | `PUT /audit/{id}/reconcile` cho `ADMIN`/`WAREHOUSE_MANAGER` (kèm check SoD). |
| 16 | `REPORT_VIEW` | `REPORT` | ✓ *(qua `hasAnyRole`)* | ✓ | — | `ReportJobController` chặn toàn bộ `OPERATOR` ở class level. |
| 17 | `USER_VIEW` | `IDENTITY` | ✓ | ✓ | — | `GET /users`, `/users/{id}`, `/users/rbac/matrix` cho `ADMIN`/`WAREHOUSE_MANAGER`. |
| 18 | `USER_MANAGE` | `IDENTITY` | ✓ | — | — | Tạo/sửa/khóa/reset mật khẩu user chỉ cho `ROLE_ADMIN`. |
| 19 | `SECURITY_AUDIT` | `IDENTITY` | ✓ | — | — | Security log, audit logs, force-logout, `PUT /trusted-networks/{id}`, `POST /rbac/matrix` chỉ cho `ROLE_ADMIN`. |
| 20 | `PRICE_VIEW` | `MASTER_DATA` | ✓ | ✓ | — | **Quyền duy nhất được kiểm tra động qua `Permission.code` trong Java (`WarehouseAccessService.canViewPrices`)**. |

> **Phát hiện quan trọng về cách kiểm tra quyền ở Backend vs Frontend:**
> 1. Dù `JwtAuthenticationFilter` nạp cả `ROLE_*` và 20 `Permission.code` vào `SecurityContextHolder`, **0 endpoint** dùng `@PreAuthorize("hasAuthority(...)")` — mọi `@PreAuthorize` đều dùng `hasRole`/`hasAnyRole`. Vì vậy việc Admin thay đổi ma trận quyền trên UI (`POST /users/rbac/matrix`) **chỉ có hiệu lực thực sự ở API đối với quyền `PRICE_VIEW`** (`canViewPrices()`), không tự mở/đóng API nghiệp vụ khác.
> 2. Ở Frontend, `ProtectedRoute.tsx` và `AppSidebar.tsx` kiểm tra dựa trên file tĩnh `INITIAL_RBAC_MODULES` (`rbacModulesData.ts`), **không đồng bộ** với bảng DB sau khi cập nhật `/users/rbac/matrix`, và `authService.ts` không lưu danh sách `permissions` từ response đăng nhập vào `AuthSession`.

### 3. Sự khác biệt thực tế giữa `ROLE_ADMIN` và `ROLE_WAREHOUSE_MANAGER`

| Tiêu chí | `ROLE_ADMIN` | `ROLE_WAREHOUSE_MANAGER` |
|---|---|---|
| **Phạm vi dữ liệu kho** | Toàn bộ hệ thống (`getAllowedWarehouseIds()` trả về `Optional.empty()`). | Chỉ các kho được gán trong `wms_user_warehouse_access`; truy cập kho khác bị `403`. |
| **Quản lý nhân sự (`/users`)** | Toàn quyền xem, tạo, sửa, khóa/mở khóa đơn lẻ & hàng loạt, đổi role, reset password, force-logout, xem security-log & audit-log, sửa RBAC matrix. | Chỉ được gọi API **xem** nhân sự cùng kho (`GET /users`, `GET /users/{id}`) và `GET /users/rbac/matrix`. *(Lưu ý: UI `/users` vẫn hiển thị bảng nhân sự nhưng `PdaDeviceManagerTab` & nút RBAC bị ẩn; nếu Manager bấm khóa/sửa trên UI sẽ gặp `403` từ Backend.)* |
| **Kho & IP tin cậy** | Tạo kho mới (`POST /masterdata/warehouses`), sửa `trustedIps` (`PUT /users/trusted-networks/{id}` & trong Warehouse update). | Không được tạo kho mới, không được sửa `trustedIps`; chỉ sửa thông tin/trạng thái kho thuộc phạm vi. |
| **Xóa cứng sản phẩm** | Được gọi `DELETE /masterdata/products/{id}/hard`. | Chỉ được xóa mềm (`DELETE /masterdata/products/{id}`). |
| **Lịch sử báo cáo (`/reports/jobs`)** | Xem toàn bộ job báo cáo của mọi người. | Chỉ xem & tải các job do chính mình tạo (`createdBy`). |
| **Chế độ Dashboard** | Có thêm nút chuyển giữa **Quản trị Hệ thống** (`SYSTEM`, xem User & Audit Log) và **Vận hành** (`OPERATIONS`). | Chỉ xem góc nhìn **Vận hành**. |

### 4. Cơ chế cách ly dữ liệu theo kho (Warehouse Data Isolation)
1. **Nguồn sự thật:** Bảng `wms_user_warehouse_access` liên kết `user_id` với `warehouse_id` (đánh dấu `is_primary`).
2. **Dịch vụ kiểm soát trung tâm (`WarehouseAccessService.java`):**
   - `getAllowedWarehouseIds()`: trả `Optional.empty()` nếu `ROLE_ADMIN`, ngược lại trả `Set<Long>` các `warehouse_id` hợp lệ.
   - `requireWarehouseAccess(Long warehouseId)`: ném `BusinessException(ErrorCode.FORBIDDEN)` (`403`) nếu `warehouseId` không nằm trong tập kho được phép.
   - Áp dụng nhất quán trên: `UserServiceImpl`, `UserSessionServiceImpl`, `WarehouseServiceImpl`, `LocationServiceImpl`, `InboundService`, `OutboundService`, `WarehouseStockService`, `InventoryQueryServiceImpl`, `InventoryAuditServiceImpl`, `StockTransferService`, `ReportJobController`, `ExcelStreamingWorker`, `NotificationService`, `WmsWarehouseAccessGuard` và `SqlAstSanitizer.enforceWarehouseScope` (tiêm `warehouse_code = '...'` vào SQL của Kora AI).
   - *(Lưu ý kỹ thuật đã ghi nhận: `WarehouseAccessService.isAdmin()` trả `true` khi `SecurityContext` trống `auth == null` và `requireWarehouseAccess(null)` bỏ qua kiểm tra — xem chi tiết rủi ro ở `09`/`10`.)*

### 5. Quy trình Đăng nhập, Quản lý phiên (Max 2 FIFO) và Đăng xuất

1. **Đăng nhập (`POST /auth/login`):**
   - Tìm user theo `username` hoặc `email` (`UserRepository`).
   - Kiểm tra khóa đăng nhập lũy tiến (`RedisLoginAttemptService`, fallback `LoginAttemptService`) trên 3 khóa: `username` chuẩn hóa, `ip:<clientIp>`, `dev:<deviceFingerprint>`. Sai 5 lần liên tiếp trong 15 phút khóa lần lượt `60s -> 180s -> 900s -> tối đa 3600s`.
   - Đối chiếu `BCrypt`, kiểm tra `isActive`, `expiresAt` và danh sách `roles` không rỗng.
   - Cấp JWT HS256 thời hạn 24 giờ (`86.400.000 ms`).
   - Khóa bi quan hàng `User` (`findByIdForUpdate`) -> giữ tối đa `MAX_CONCURRENT_SESSIONS = 2` phiên `isActive = true`: nếu đã `>= 2`, thu hồi phiên có `lastActiveAt` cũ nhất (`KICKED_FIFO_BY_NEW_DEVICE`) và đưa `tokenHash` vào Redis blacklist (`24h`). Tạo dòng mới trong `wms_user_session` với `SHA-256(jwt)`.
   - Trả về `AuthTokenResponse`; Frontend lưu `smart_wms_token` & `smart_wms_session` vào `localStorage`, đồng thời chạy nền định vị IP/GPS gửi lên `PUT /users/me/sessions/current-location`.
2. **Duy trì phiên trên Frontend:**
   - `App.tsx` kiểm tra `GET /auth/session-status` mỗi `30s` và khi focus cửa sổ; `IdleTimeoutGuard.tsx` đếm ngược cảnh báo ở phút `14` và tự động đăng xuất ở phút `15` nếu không có thao tác.
3. **Đăng xuất & Thu hồi (`POST /auth/logout`, `/force-logout`, `DELETE /sessions/{id}`):**
   - Đánh dấu `UserSession.isActive = false`, đưa token/hash vào Redis blacklist; các request tiếp theo bằng token đó bị `JwtAuthenticationFilter` từ chối ngay (`401`).

---

## PHẦN II. PHÂN TÍCH GIAO DIỆN NGƯỜI DÙNG (Mục 3.12)

### 1. Bố cục tổng thể & Trải nghiệm dùng chung
- **Bố cục Desktop/Responsive (`MainLayout` trong `App.tsx`):**
  - `AppSidebar` (`#0b1120`, rộng `220px` hoặc thu gọn `64px` bằng `Ctrl+B`, thành mobile drawer trên `< md`): Nhóm menu riêng cho Admin (2 nhóm, 12 mục) và Manager (5 nhóm, 12 mục).
  - `AppHeader`: Nút thu gọn menu, Breadcrumb, tìm kiếm toàn cục `Ctrl+K` (tự nhận diện mã ô kệ chuyển hướng `/layout?search=...`, còn lại phát sự kiện `smart_wms_global_search` hoặc điều hướng `/inventory`), đồng hồ ca làm việc (`Ca Sáng`/`Chiều`/`Đêm`), bộ chọn chi nhánh kho (`ALL` hoặc kho cụ thể, đồng bộ qua `smart_wms_warehouse_changed`), chuông thông báo SSE (`NotificationCenterDropdown`), modal hồ sơ cá nhân (`UserProfileModal`), nút đăng xuất.
  - `FloatingGeminiWidget`: Nút nổi góc phải dưới cho `ADMIN`/`WAREHOUSE_MANAGER` (ẩn ở `/login`, `/operator`, `/smartquery`, hoặc khi drawer chẩn đoán đang mở).
  - `ToastNotificationContainer`: Hiện tối đa 5 toast SSE tự tắt sau 6–7s.
- **Trạng thái giao diện chuẩn:**
  - *Phân trang:* Dùng `Pagination.tsx` (`PAGE_SIZE = 10`, riêng Pallet Labels là `8`) tại bảng Nhân sự, Sản phẩm, Đơn nhập, Đơn xuất, Tồn kho, Sổ cái, Kiểm kê, Tem nhãn, Lịch sử báo cáo.
  - *Xác nhận / Phản hồi:* Dùng hộp thoại tùy chỉnh ở `OutboundOrdersPage` (hủy đơn), `AuditDiscrepancyModal`, `EditProductModal`; một số chỗ còn dùng `window.confirm` (`InboundOrdersPage`, `UserListTable`) hoặc `alert` (`App.tsx` global scanner, `CameraBarcodeScanner`, `BinLabelPrintSection`).
  - *Responsive:* Hầu hết bảng lớn đều có cặp component `*MobileCards` (`UserMobileCards`, `ProductMobileCards`, `OutboundMobileCards`, `StockBalanceMobileCards`) cho màn hình nhỏ.

### 2. Bảng danh sách toàn bộ 15 Route & 14 Màn hình thực tế

| STT | Màn hình | Route | Chức năng chính | Role trên UI (`AppRoutes` + `ProtectedRoute` + `App.tsx`) | API chính được gọi | File Page chính |
|---:|---|---|---|---|---|---|
| 1 | Đăng nhập & Khôi phục MK | `/login` *(và `/register` redirect -> `/login`)* | Đăng nhập, đếm ngược khóa 5 lần sai, ép đổi MK lần đầu (`FirstTimeChangePasswordModal`), quên MK OTP 4 bước (`ForgotPasswordModal`) | Public (chưa đăng nhập) | `POST /auth/login`, `/auth/lockout-status`, `/auth/forgot-password/*`, `PUT /users/change-password` | `features/auth/pages/LoginPage.tsx` |
| 2 | Tổng quan điều hành (Dashboard) | `/` | KPI, biểu đồ Nhập–Xuất 6 tháng, sức chứa Zone, lô cận hạn, hàng chờ ưu tiên, chế độ Admin System/Operations | `ADMIN`, `WAREHOUSE_MANAGER` | `/masterdata/warehouses`, `/locations/occupancy`, `/inventory`, `/alerts/expiring`, `/orders/*`, `/inventory/audit`, `/products`, `/users*` | `features/dashboard/pages/DashboardPageV2.tsx` |
| 3 | Quản lý nhân sự & thiết bị | `/users` | Danh sách user, tạo 3 bước, sửa, khóa/mở hàng loạt, reset MK, security log, audit log, ma trận RBAC, tab thiết bị PDA & IP tin cậy (Admin) | `ADMIN`, `WAREHOUSE_MANAGER` *(trên UI)* | `/users`, `/users/{id}*`, `/users/rbac/matrix`, `/users/trusted-networks*`, `/masterdata/warehouses` | `features/users/pages/UsersManagementPage.tsx` |
| 4 | Sản phẩm, NCC & Danh mục | `/products` | 3 tab Sản phẩm / NCC / Danh mục, AI gợi ý SKU, in tem SP, import hàng loạt, CRUD | `ADMIN`, `WAREHOUSE_MANAGER` | `/masterdata/products*`, `/categories*`, `/suppliers*`, `/inventory/closing-balances`, `/masterdata/warehouses` | `features/products/pages/ProductsPage.tsx` |
| 5 | Quản lý chi nhánh kho | `/warehouses` | Xem lưới/bảng mạng lưới kho, tạo/sửa kho, tạo nhanh Manager, xem chi tiết | `ADMIN`, `WAREHOUSE_MANAGER` | `/masterdata/warehouses*`, `/locations/occupancy`, `/users` | `features/masterdata/pages/WarehousesManagementPage.tsx` |
| 6 | Sơ đồ mặt bằng ô kệ | `/layout` | Xem 2D Floor Plan & Rack Elevation từng Zone/dãy, inspector lô hàng, khóa/mở ô kệ, gọi modal điều chuyển | `ADMIN`, `WAREHOUSE_MANAGER` | `/masterdata/warehouses`, `/locations/occupancy`, `/locations/{id}/status`, `/inventory/transfers` | `features/masterdata/pages/LocationLayoutPage.tsx` |
| 7 | Quản lý đơn nhập kho (PO) | `/inbound` | Tạo PO, tiếp nhận & QC tại Staging, gợi ý vị trí & Putaway, đóng PO sớm, xem & in phiếu nhập | `ADMIN`, `WAREHOUSE_MANAGER` | `/orders/inbound*`, `/masterdata/warehouses`, `/products`, `/suppliers`, `/locations*` | `features/inbound/pages/InboundOrdersPage.tsx` |
| 8 | Quản lý đơn xuất kho (SO/RTV) | `/outbound` | Xem tồn khả dụng đầu trang, tạo SO (đối tác/khách ngoài) & RTV, phân bổ FEFO, Picking & sơ đồ lộ trình lấy hàng SVG, Dispatch, Hủy đơn, Drawer Kora AI | `ADMIN`, `WAREHOUSE_MANAGER` | `/orders/outbound*`, `/inventory/closing-balances`, `/inventory/ledger/reference/*`, `/smartquery/diagnose`, `/users` | `features/outbound/pages/OutboundOrdersPage.tsx` |
| 9 | Tồn kho, Sổ cái & Điều chuyển | `/inventory` | 4 tab: Tồn kho 4 chiều (giữ/nhả thủ công), Thẻ kho sổ cái, Cảnh báo an toàn/HSD/tồn chậm + phong tỏa lô, Điều chuyển; Drawer Kora AI | `ADMIN`, `WAREHOUSE_MANAGER` | `/inventory*`, `/inventory/alerts/*`, `/batches/{id}/quarantine`, `/ledger*`, `/transfers`, `/reserve`, `/release`, `/smartquery/diagnose` | `features/inventory/pages/InventoryBalancePage.tsx` |
| 10 | Quản lý kiểm kê kho | `/audit` | Xem trước & tạo đợt kiểm kê, đếm vòng 1, phúc tra vòng 2, duyệt cân đối SoD, in biên bản | `ADMIN`, `WAREHOUSE_MANAGER` | `/inventory/audit*`, `/masterdata/warehouses`, `/locations`, `/products` | `features/audit/pages/AuditManagementPage.tsx` |
| 11 | Trung tâm in tem mã vạch & QR | `/labels` | In tem ô kệ (`CODE128`), tem lô hàng (`QR`+`Barcode`), tem pallet; quét kiểm tra camera/ảnh (`LabelScannerInspectorModal`) | `ADMIN`, `WAREHOUSE_MANAGER` | `/masterdata/warehouses`, `/locations*`, `/inventory`, `/products`, `/orders/inbound` | `features/labels/pages/BarcodePrintingPage.tsx` |
| 12 | Trợ lý Kora AI | `/smartquery` | Chat hỏi dữ liệu kho (bảng kết quả, xuất CSV, link điều hướng SO/PO/SKU/WH), lịch sử 15 phiên/user trong `localStorage`, nhận handoff từ Widget/Drawer | `ADMIN`, `WAREHOUSE_MANAGER` | `POST /smartquery/chat` | `features/smartquery/pages/SmartAssistantPage.tsx` |
| 13 | Báo cáo & Thống kê Excel | `/reports` | Chọn 5 mẫu báo cáo theo tháng/kho, tải ngay hoặc đẩy qua RabbitMQ polling `1.5s`, tải lại & xóa job | `ADMIN`, `WAREHOUSE_MANAGER` | `/reports/jobs*`, `/reports/export`, `/reports/*/excel`, `/masterdata/warehouses` | `features/reporting/pages/ReportsRealPage.tsx` |
| 14 | Cổng thao tác hiện trường (PDA) | `/operator` | Giao diện độc lập không sidebar; 5 tab (`STAGING`, `PUTAWAY`, `PICKING`, `TRANSFER`, `AUDIT`), chế độ `PDA` (`max-w-[480px]`) / `EXPANDED`, phím tắt `1-5`, scanner hardware wedge + camera + âm thanh | `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` *(mặc định cho Operator)* | `/orders/inbound*`, `/orders/outbound*`, `/inventory*`, `/masterdata/locations`, `/products` | `features/operator/pages/OperatorPortalPage.tsx` |

### 3. Quy trình thao tác thực tế trên Cổng PDA `/operator`
1. **Phân luồng tự động:** Khi `ROLE_OPERATOR` đăng nhập, `App.tsx:121-123` tự động chuyển hướng mọi URL về `/operator` và ẩn hoàn toàn thanh menu quản trị.
2. **Thiết bị & Nhập liệu:** Nhân viên chọn chế độ `PDA` (khung `max-w-[480px]`) hoặc `EXPANDED`; dùng phím `1`–`5` chuyển nhanh 5 nghiệp vụ, bấm `F1`/`Ctrl+K` bật `CameraBarcodeScanner`, hoặc bắn trực tiếp máy quét Bluetooth/USB (nhận chuỗi ký tự gõ nhanh `<150ms` + `Enter`).
3. **Âm thanh & Rung phản hồi:** Thành công phát tiếng bíp cao (`playSuccessBeep`), lỗi phát âm trầm (`playErrorBuzz`), hoàn tất bước phát hợp âm (`playCompleteChime`). Khi kiểm kê mù (`BlindCountTab`), cột tồn hệ thống hoàn toàn ẩn.

---


## PHẦN VII. LOGIC QUẢN LÝ TỒN KHO VÀ QUY TẮC NGHIỆP VỤ

> Tài liệu đặc tả sâu toán học tồn kho, thuật toán phân bổ, quy tắc kiểm soát đồng thời, ngoại lệ và giả mã khớp 1-1 với mã nguồn thực tế trong `Inventory.java`, `InboundOrderItem.java`, `WarehouseStockService.java`, `InventoryQueryServiceImpl.java`, `InventoryLockService.java`, `InboundService.java`, `OutboundService.java`, `StockTransferService.java`, `InventoryAuditServiceImpl.java`, `StorageConditionUtil.java`, `ProductBatchRepository.java` và `V2__views_triggers_and_security.sql`.

---

## 1. Biểu diễn các loại số lượng và Công thức tính tồn kho

### 1.1. Các khái niệm số lượng tồn trong hệ thống

| Loại tồn kho | Tên trường trong Entity / DTO / View | Ý nghĩa & Nguồn dữ liệu thực tế | Vị trí mã nguồn |
|---|---|---|---|
| **Tồn thực tế / Tồn vật lý** | `onHandQty` (`wms_inventory.on_hand_qty`) | Tổng số lượng hàng vật lý thực tế đang nằm tại một cặp `(location_id, product_id, batch_id)`. Tăng khi `Putaway`/`Transfer-In`/`Audit(+)`, giảm khi `Dispatch`/`Transfer-Out`/`Audit(-)`. | `Inventory.java:25`, `V1__init_schema.sql:264` |
| **Tồn đang giữ chỗ / Đã phân bổ** | `reservedQty` (`wms_inventory.reserved_qty`) | Số lượng đang bị khóa giữ chỗ bởi các đơn xuất đã phân bổ (`StockReservation`) hoặc thao tác giữ chỗ thủ công (`/inventory/reserve`). Luôn thỏa DB constraint `on_hand_qty >= reserved_qty >= 0`. | `Inventory.java:29`, `V1__init_schema.sql:271` |
| **Tồn khả dụng thương mại** | `availableQty` (`Available`) | Lượng hàng **hợp lệ để bán/xuất thương mại (`SO`) hoặc chuyển vị trí**. Phải đồng thời thỏa mãn: ô kệ `isActive = true`, `zoneCode` **không chứa** `QUA`, lô hàng `status = 'ACTIVE'` và chưa quá hạn sử dụng (`expiryDate == null || expiryDate >= today`). | `WarehouseStockService.java:92-100`, `InventoryQueryServiceImpl.java:145-157`, `V2:29-44` |
| **Tồn không khả dụng** | `unavailableQty` (`Blocked` / `Unavailable`) | Tồn vật lý đang nằm ở ô bị khóa, ô thuộc `ZONE_QUA`, hoặc lô có trạng thái khác `ACTIVE` (`QUARANTINE`, `RECALLED`, `EXPIRED`) hoặc đã hết hạn `expiryDate < today`. | `WarehouseStockService.java:101-103`, `InventoryQueryServiceImpl.java:150-152`, `V2:29-36` |
| **Tồn đủ điều kiện xuất trả NCC** | `rtvEligibleQty` (`OutboundStockResponse`) | Lượng tồn chưa giữ chỗ nằm trên ô **đang hoạt động** nhưng thuộc `ZONE_QUA` hoặc lô không phải `ACTIVE`/đã hết hạn — dùng riêng cho phiếu xuất trả `RTV-*`. | `WarehouseStockService.java:104-106`, `OutboundService.java:234` |
| **Tồn đang chờ cất kệ (Staging)** | `InboundOrderItem.getRemainingQty()` | Lượng hàng đạt kiểm định QC tại khu vực tiếp nhận chưa được đưa vào ô kệ (`wms_inventory` **chưa** ghi nhận lượng này). | `InboundOrderItem.java:60-62` |
| **Tồn cách ly** | *(Không có cột riêng)* | Biểu diễn động qua các bản ghi `wms_inventory` đặt tại ô có `zone_code` chứa `QUA` hoặc có `wms_product_batch.status != 'ACTIVE'`. | `StorageConditionUtil.java:19-21`, `V3:139-143` |

### 1.2. Các công thức tính toán thực tế

1. **Tồn khả dụng mức Entity thô** (`Inventory.getAvailableQty()`, `Inventory.java:48-50` — chỉ dùng sau khi đã lọc điều kiện ô/lô ở Service):
   $$\text{rawAvailable} = \text{onHandQty} - \text{reservedQty}$$
2. **Tồn khả dụng và không khả dụng từng dòng tồn kho (`InventoryQueryServiceImpl.getAllBalances`, `L145-157`, khớp với SQL View `v_stock_summary` `V2:29-44`):**
   - Đặt điều kiện thương mại hợp lệ:
     $$\text{eligible} \iff (\text{loc.isActive} = \text{true}) \land (\text{QUA} \notin \text{upper}(\text{loc.zoneCode})) \land (\text{batch.status} = \text{'ACTIVE'}) \land (\text{batch.expiryDate} = \text{null} \lor \text{batch.expiryDate} \ge \text{today})$$
   - Nếu $\text{eligible}$:
     $$\text{availableQty} = \max(0,\; \text{onHandQty} - \text{reservedQty}), \qquad \text{unavailableQty} = 0$$
   - Ngược lại:
     $$\text{availableQty} = 0, \qquad \text{unavailableQty} = \text{onHandQty}$$
3. **Tổng hợp tồn kho mức Sản phẩm × Kho (`WarehouseStockService.getClosingBalances`, `L96-108`):**
   Với mỗi bản ghi `inv` thuộc `(productId, warehouseId)`:
   - $\text{totalOnHand} \mathrel{+}= \text{onHand}$
   - Nếu $\text{eligible}$: $\text{totalReserved} \mathrel{+}= \text{reserved}$; $\text{totalAvailable} \mathrel{+}= \max(0, \text{onHand} - \text{reserved})$
   - Ngược lại: $\text{totalUnavailable} \mathrel{+}= \text{onHand}$; và nếu $\text{loc.isActive} \land (\text{isQuarantineZone} \lor \neg\text{isBatchEligible})$ thì:
     $$\text{rtvEligibleQty} \mathrel{+}= \max(0,\; \text{onHand} - \text{reserved})$$
   *(Chú ý: nhánh bất hợp lệ ở `WarehouseStockService` không cộng `reserved` vào `totalReserved` — xem chi tiết sai lệch ở Phần X trong tài liệu này.)*
4. **Số lượng chờ Putaway tại Staging (`InboundOrderItem.java:60-62`):**
   $$\text{remainingQty} = \text{receivedQty} - \text{rejectedQty} - \text{stockedQty}$$
5. **Giới hạn nhận vượt dung sai trên PO (`InboundService.java:247-253` & `V1:354`):**
   $$\text{netAccepted} = \text{totalReceived} - \text{totalRejected} \le \text{expectedQty} \times \left(1 + \frac{\text{overDeliveryTolerancePct}}{100.0}\right)$$
   *(Mặc định `overDeliveryTolerancePct = 10.00%`.)*
6. **Tải trọng hiện tại của ô kệ (`InboundService.java:425-433`, `StockTransferService.java:119-128`):**
   $$\text{currentWeightKg} = \sum_{\text{inv} \in \text{loc}} (\text{inv.onHandQty} \times \text{productWeightKg}), \qquad \text{currentWeightKg} + \text{qty} \times \text{weightKg} \le \text{loc.maxWeightKg}$$
7. **Tồn trước giao dịch trên Sổ cái (`InventoryQueryServiceImpl.java:295`):**
   $$\text{balanceBefore} = \text{balanceAfter} - \text{qtyChange}$$

---

## 2. Cơ chế tăng / giảm tồn, Giữ chỗ & Giải phóng tồn kho

### 2.1. Bảng tác động lên `wms_inventory` và `wms_stock_ledger`

| Thao tác nghiệp vụ | Hàm xử lý | Thay đổi `on_hand_qty` | Thay đổi `reserved_qty` | Bút toán `wms_stock_ledger` |
|---|---|---:|---:|---|
| Tiếp nhận & QC PO | `InboundService.receiveInboundOrder` | `0` | `0` | Không ghi |
| Cất hàng Putaway | `InboundService.executePutaway` | `+qty` | `0` | `INBOUND` (`+qty`) |
| Tạo đơn SO / RTV | `OutboundService.createOutboundOrder` | `0` | `0` | Không ghi |
| Phân bổ giữ chỗ FEFO/FIFO | `OutboundService.allocateOutboundOrderFefo` | `0` | `+allocatedQty` | Không ghi (ghi `wms_stock_reservation`) |
| Lấy hàng đủ / Short-pick | `OutboundService.confirmPicking` | `0` | `- (allocated - picked)` | Không ghi |
| Xuất kho Dispatch | `OutboundService.dispatchOutboundOrder` | `-deduct` | `-deduct` | `OUTBOUND` (`-deduct`) |
| Hủy đơn `ALLOCATED`/`PICKING` | `OutboundService.cancelOutboundOrder` | `0` | `-allocatedQty` | Không ghi |
| Giữ chỗ / Giải phóng thủ công | `InventoryLockService.reserveStock` / `releaseManualStock` | `0` | `+qty` / `-qty` | Không ghi |
| Điều chuyển nội bộ | `StockTransferService.executeTransfer` | Nguồn `-qty`, Đích `+qty` | `0` | 2 dòng `TRANSFER` (`-qty`, `+qty`) |
| Duyệt cân đối kiểm kê | `InventoryAuditServiceImpl.reconcileAudit` | `= countedQty` (`+diff`) | `0` (cấm `< reserved`) | `ADJUSTMENT` (`counted - system`) |

### 2.2. Bảo vệ phần giữ chỗ của đơn hàng khi giải phóng thủ công (`InventoryLockService.releaseManualStock`, `L134-169`)
- Tính tổng lượng đang giữ gắn với đơn xuất thật: `orderBoundReserved = sum(StockReservation.reservedQty where status = 'RESERVED')` trên cặp `(productId, locationId, batchId)`.
- Lượng tối đa được phép giải phóng thủ công: `manualReleasable = max(0, inv.reservedQty - orderBoundReserved)`.
- Nếu `releaseQty > manualReleasable`, ném `BusinessException(BAD_REQUEST)`, ngăn nhân viên giải phóng nhầm hàng đã khóa cho đơn `SO-*`.

---

## 3. Thuật toán lựa chọn lô (FEFO / FIFO) và Quy tắc loại trừ

- **Lựa chọn chiến lược theo sản phẩm (`Product.outboundStrategy`, mặc định `"FEFO"`):**
  - **Chiến lược `FEFO`** (`ProductBatchRepository.findActiveBatchesOrderByExpiryAsc`, `L20-24`):
    Lọc `status = 'ACTIVE' AND (expiryDate IS NULL OR expiryDate >= :today)`, sắp xếp **`expiryDate ASC NULLS LAST, createdAt ASC, id ASC`**.
  - **Chiến lược `FIFO`** (`ProductBatchRepository.findActiveBatchesOrderByFifoAsc`, `L29-33`):
    Lọc `status = 'ACTIVE' AND (expiryDate IS NULL OR expiryDate >= :today)`, sắp xếp **`manufactureDate ASC NULLS LAST, createdAt ASC, id ASC`**.
- **Điều kiện loại trừ trong xuất thương mại (`SO`):**
  1. Ô kệ ngưng hoạt động (`loc.isActive != true`) hoặc thuộc khác `warehouseId`.
  2. Ô kệ thuộc khu cách ly (`loc.zoneCode.toUpperCase().contains("QUA")`).
  3. Lô có `status != "ACTIVE"` (`QUARANTINE`, `RECALLED`, `EXPIRED`) hoặc `expiryDate < LocalDate.now()`.
- **Ngoại lệ cho Xuất trả NCC (`RTV-*`):** Lấy danh sách toàn bộ lô theo `expiryDate ASC`, mở khóa lọc `ZONE_QUA` (`allowQuarantineZone = true`), và **chỉ lấy** các dòng có `(batch.status != 'ACTIVE' || batch.expiryDate < today || isQuarantineLocation(loc))`.

---

## 4. Kiểm soát bất biến vận hành và Đồng thời (Concurrency Control)

| Rủi ro nghiệp vụ | Cơ chế kiểm soát thực tế | Bằng chứng mã nguồn |
|---|---|---|
| **Tranh chấp giữ tồn đồng thời** | Khóa bi quan `SELECT ... FOR UPDATE` (`LockModeType.PESSIMISTIC_WRITE`) trên `wms_inventory` tại `InventoryLockService.reserveStock`, `OutboundService.performFefoAllocation`, `dispatchOutboundOrder`, `StockTransferService`, `InboundService`, `InventoryAuditServiceImpl` + `@Version` trên `Inventory`. | `InventoryRepository.findByProductLocationAndBatchForUpdate`, `InventoryLockingTest` (20 luồng) |
| **Tồn kho âm / Giữ chỗ vượt tồn** | Kiểm tra `available >= qty` dưới khóa bi quan; DB check constraint `chk_inventory_qty CHECK (on_hand_qty >= reserved_qty AND reserved_qty >= 0)`. | `InventoryLockService.java:91-96`, `V1__init_schema.sql:271` |
| **Deadlock khi điều chuyển 2 vị trí** | Khóa 2 `Location` và 2 dòng `Inventory` theo **thứ tự `locationId` tăng dần** (`Math.min` -> `Math.max`). | `StockTransferService.java:60-67, 139-157` |
| **Thao tác cất hàng trùng lặp (Double Putaway)** | Truyền `expectedStockedQty` từ client và đối chiếu nghiêm ngặt `expectedStockedQty == targetItem.stockedQty` dưới khóa bi quan PO -> trả `409 CONCURRENCY_CONFLICT`. | `InboundService.java:397-399`, `WarehouseLifecycleTest` |
| **Trôi tồn trong lúc kiểm kê (Snapshot Drift)** | Khi duyệt kiểm kê có chênh lệch, đối chiếu lại `inv.onHandQty == item.systemQty` dưới khóa bi quan -> trả `409 CONCURRENCY_CONFLICT` nếu có giao dịch chen ngang; kiểm tra `after >= inv.reservedQty`. | `InventoryAuditServiceImpl.java:555-566` |
| **Nhập vượt dung sai** | Kiểm tra `(received - rejected) <= expected * (1 + tol/100)` ở cả Service và DB check `chk_inbound_item_over_delivery`. | `InboundService.java:247-253`, `V1__init_schema.sql:354` |
| **Sửa / Xóa lịch sử tồn kho** | `@Immutable`, `@PreUpdate`/`@PreRemove` trên `StockLedger` + Trigger MySQL `trg_ledger_no_update`, `trg_ledger_no_delete`. | `StockLedger.java:11,53-61`, `V2:89-99` |
| **Đặt hàng lạnh/bảo mật sai phân khu** | `StorageConditionUtil.validateBinCompatibility`: `COOL`/`COLD` chỉ vào `ZONE_B`; `SECURE` chỉ vào `ZONE_C`; thương mại cấm `ZONE_QUA`. | `StorageConditionUtil.java:34-60` |

---

## 5. Giả mã tổng hợp các thuật toán lõi (Pseudocode)

```text
// 1. Giữ chỗ tồn kho có khóa bi quan (InventoryLockService.reserveStock)
function reserveStock(productId, locationId, batchId, qty, allowRtv):
  assert qty > 0
  loc = findLocation(locationId)
  assert loc.isActive == true
  if not allowRtv:
    assert not isQuarantineZone(loc.zoneCode)
    batch = findBatch(batchId)
    assert batch.status == "ACTIVE" and (batch.expiryDate == null or batch.expiryDate >= today)

  inv = findByProductLocationAndBatchForUpdate(productId, locationId, batchId) // SELECT ... FOR UPDATE
  avail = inv.onHandQty - inv.reservedQty
  if avail < qty: throw INSUFFICIENT_STOCK
  inv.reservedQty += qty
  saveAndFlush(inv)

// 2. Phân bổ xuất kho FEFO / FIFO (OutboundService.performFefoAllocation)
function performFefoAllocation(order):
  isRtv = order.orderCode startsWithIgnoreCase "RTV-"
  for item in order.items:
    releaseOldAllocationsAndReservations(item)
    batches = getOrderedBatches(item.productId, isRtv) // FEFO or FIFO
    remaining = item.requestedQty
    for batch in batches while remaining > 0:
      for inv in findInventories(item.productId, batch.id) while remaining > 0:
        if not validBinForOrder(inv, order.warehouseId, isRtv, batch): continue
        lockedInv = lockInventory(inv)
        avail = lockedInv.onHandQty - lockedInv.reservedQty
        if avail <= 0: continue
        toTake = min(avail, remaining)
        reserveStock(item.productId, inv.locationId, batch.id, toTake, allowRtv=isRtv)
        create PickAllocation(ALLOCATED, toTake) & StockReservation(RESERVED, toTake, +24h)
        remaining -= toTake
    if remaining > 0: throw INSUFFICIENT_STOCK // Rollback toàn bộ @Transactional
```

---


## PHẦN VIII. KIẾN TRÚC VÀ CHỨC NĂNG TRỢ LÝ KORA AI

> Phân tích dựa hoàn toàn trên mã nguồn thực tế trong `backend/src/main/java/com/wms/module/smartquery/`, `V2__views_triggers_and_security.sql`, `application*.yml`, `docker-compose.yml` và `frontend/src/features/smartquery/`. Kora AI chỉ hoạt động ở chế độ **chỉ đọc & chẩn đoán** — không có khả năng tự động tạo/sửa/xóa đơn hàng, tồn kho hay cấu hình trên hệ thống.

---

## 1. Mục đích, Mô hình & Cấu hình tích hợp AI

- **Mục đích tích hợp:** Hỗ trợ người dùng quản lý (`ROLE_ADMIN`, `ROLE_WAREHOUSE_MANAGER`) hỏi đáp số liệu tồn kho/hạn dùng bằng tiếng Việt tự nhiên (Text-to-SQL) và chẩn đoán nguyên nhân thiếu hàng, kẹt lô cách ly, đơn xuất `SO-*` không phân bổ được hoặc tắc nghẽn tại kho thông qua Function Calling.
- **Nhà cung cấp & Giao thức:** Google Gemini REST API (`POST {baseUrl}/models/{model}:generateContent`, header `x-goog-api-key`), thực thi qua Spring `RestClient` với `SimpleClientHttpRequestFactory` (`GeminiClient.java:211-220`).
- **Thông số cấu hình (`AiLlmProperties.java:11-20`):**
  - `ai.llm.enabled`: `true` (`AI_ENABLED`)
  - `ai.llm.api-key`: `[REDACTED]` (`GEMINI_API_KEY`)
  - `ai.llm.base-url`: `https://generativelanguage.googleapis.com/v1beta` (`GEMINI_BASE_URL`)
  - `ai.llm.model`: Giá trị mặc định khác nhau theo lớp/file: class Java mặc định `gemini-3.8-flash`; `application-dev.yml:70` & `application-prod.yml:68` đặt `gemini-1.5-flash`; `docker-compose.yml:97` đặt `gemini-flash-lite-latest`.
  - `ai.llm.max-tokens`: `1000` (`GEMINI_MAX_TOKENS`)
  - `ai.llm.temperature`: `0.1` (`GEMINI_TEMPERATURE`)
  - `ai.llm.timeout-ms`: `30000` (`GEMINI_TIMEOUT_MS`)
- **Cơ chế Fallback Model (`GeminiClient.java:21-26, 175-209`):** Thử model cấu hình trước, sau đó thử lần lượt `RESILIENT_MODELS`: `["gemini-3-flash-preview", "gemini-flash-lite-latest", "gemini-3.1-flash-lite", "gemini-3.8-flash"]`. Dừng ngay nếu gặp `400`/`401`/`403`; chuyển model tiếp theo nếu gặp `404`/`429`/`5xx` hoặc lỗi mạng.
- **Hành vi khi thiếu `GEMINI_API_KEY` hoặc tắt `AI_ENABLED`:** **Không có offline/rule-based fallback cho `/smartquery/*`** (`AiChatService.java:122-125` và `GeminiDiagnosticService.java:69-72` đều ném `BusinessException(BAD_REQUEST)`). *(Riêng tính năng gợi ý SKU khi tạo sản phẩm `/masterdata/products/ai-suggest-sku` ở `AiSkuService` mới có fallback Regex 8 nhóm hàng hóa khi không có key Gemini.)*

---

## 2. Kiến trúc & Quy trình xử lý câu hỏi

```mermaid
flowchart TD
    Q["POST /api/v1/smartquery/chat<br/>(question, warehouseCode, history)"] --> Hint["resolveEffectiveWarehouseHint()<br/>Khớp tên/mã kho trong câu hỏi"]
    Hint --> DiagCheck{"isDiagnosticIntent(question)?"}
    DiagCheck -->|Có: từ khóa thiếu tồn, SO-, vì sao...| DiagSvc["GeminiDiagnosticService.diagnose()"]
    DiagSvc --> Loop["Gemini Function Calling (tối đa 4 vòng)<br/>4 Tools chỉ đọc trong WmsDiagnosticTools"]

    DiagCheck -->|Không| Guard["WmsWarehouseAccessGuard<br/>+ Kiểm tra từ khóa nhạy cảm / tấn công SQL"]
    Guard -->|Vi phạm bảo mật / ngoài phạm vi| Rej["Trả astStatus = REJECTED<br/>(không gọi Gemini)"]
    Guard -->|Hợp lệ| KeyCheck{"GEMINI_API_KEY khả dụng?"}
    KeyCheck -->|Không| Err["400 BAD_REQUEST"]
    KeyCheck -->|Có| Planner["GeminiClient (SQL_SYSTEM, jsonMode=true)<br/>Sinh SqlPlan{inScope, sql, directReply}"]
    Planner -->|inScope=false hoặc sql rỗng| Conv["GeminiClient (CONVERSATIONAL_SYSTEM)<br/>Hỏi đáp chung có ngày giờ & kho"]
    Planner -->|inScope=true| Ast["AiSqlGuard + SqlAstSanitizer (JSqlParser 4.9)<br/>Chỉ SELECT trên 2 View, LIMIT<=100, tiêm warehouse_code"]
    Ast -->|Hợp lệ| Jdbc["JdbcTemplate.query(safeSql)<br/>(trên datasource mặc định)"]
    Jdbc --> Ans["GeminiClient (ANSWER_SYSTEM)<br/>Tóm tắt bảng dữ liệu trả về UI"]
```

---

## 3. System Prompts và Ngữ cảnh cung cấp cho Gemini

1. **`SQL_SYSTEM` (`AiChatService.java:38-52`):** Ép trả về JSON `{"inScope": true|false, "sql": "...", "directReply": "..."}`. Cung cấp cấu trúc đúng 2 khung nhìn `v_stock_summary` và `v_expiring_batches` (lưu ý dùng `bin_barcode`, `total_on_hand`, `zone_code` chuẩn hóa `ZONE_A`/`ZONE_B`/`ZONE_C`/`ZONE_QUA`), quy tắc `GROUP BY sku, product_name, unit` trừ khi hỏi ô kệ hoặc lô, `LIMIT <= 50`. User prompt gắn thêm điều kiện phạm vi kho `warehouse_code='<code>'`.
2. **`ANSWER_SYSTEM` (`AiChatService.java:53-62`):** Quy định tóm tắt kết quả `rows` bằng tiếng Việt không bịa số; nếu `> 5` dòng chỉ nêu tổng quan và 3–5 điểm nổi bật (`reserved`, `blocked`, sắp hết) rồi hướng dẫn xem bảng; nếu `1–5` dòng liệt kê từng dòng kèm SKU, số lượng, đơn vị.
3. **`CONVERSATIONAL_SYSTEM` (`AiChatService.java:63-72, 248-254`):** Hỗ trợ giải thích khái niệm WMS, cấm bịa số liệu tồn/đơn hàng và cấm dùng LaTeX (`$...$`). Tiêm động `[Thời gian thực tế]` (`Asia/Ho_Chi_Minh`), `[Kho đang làm việc]` và ngữ cảnh hội thoại gần nhất.
4. **`GEMINI_SYSTEM_PROMPT` (`GeminiDiagnosticService.java:46-59`):** Chỉ đạo bắt buộc gọi công cụ chỉ đọc trước khi trả lời chẩn đoán, giải thích đủ 4 phần tồn kho (`Vật lý = Giữ chỗ + Khóa + Khả dụng`), liệt kê đủ các dòng của đơn hàng, cấm dùng tên biến camelCase hoặc LaTeX, và ưu tiên gọi `getOutboundOrderDiagnosis` cho đơn `SO-*` / `getIncomingPipeline` cho hàng chờ `PO-*`. Ngữ cảnh truyền vào gồm lịch sử hội thoại, câu hỏi hiện tại và `[Ngữ cảnh hệ thống]` (`warehouseCode`, `orderCode`, `sku`, `requestedQty`).

---

## 4. Các công cụ truy cập dữ liệu & Lớp kiểm soát SQL AST

### 4.1. Bốn công cụ chẩn đoán chỉ đọc (`WmsDiagnosticTools.java`)
Mọi công cụ đều chạy `@Transactional(readOnly = true)` và đi qua `WmsWarehouseAccessGuard`:

1. **`getOutboundOrderDiagnosis(orderCode)` (`L69-177`):** Tra cứu đơn xuất `wms_outbound_order` (`SO-*`/`RTV-*`), liệt kê đầy đủ `orderLineItems` kèm tồn khả dụng tại kho của đơn, sau đó gọi chi tiết `getSkuStockBreakdown` cho dòng đầu tiên bị thiếu phân bổ (hoặc dòng đầu tiên).
2. **`getSkuStockBreakdown(warehouseHint, skuOrName, requestedQty)` (`L183-407`):** Bóc tách 4 phần tồn kho (`onHandQty`, `reservedQty`, `unavailableQty` tách rõ `expiredQty`/`quarantineQty`/`lockedBinQty`, `availableQty`), kiểm tra tính nhất quán (`consistent`), tìm các đơn `SO-*` đang giữ hàng (`StockReservation`/`PickAllocation`) kể cả cảnh báo giữ chỗ kẹt ở ô khóa/hết hạn, gọi `getIncomingPipeline` tìm hàng sắp về, và kiểm tra tồn khả dụng ở các kho khác mà user có quyền xem.
3. **`getIncomingPipeline(warehouseHint, skuOrName)` (`L414-513`):** Đọc các đơn nhập `wms_inbound_order` chưa đóng (loại trừ `STOCKED`, `CANCELLED`, `CLOSED_NO_STOCK`, `SHORT_CLOSED`), phân loại `CHO_PUTAWAY` vs `DANG_VE_KHO` (tối đa 30 dòng).
4. **`getWarehouseExceptions(warehouseHint)` (`L519-713`):** Quét tình trạng toàn kho: ô quá tải (`currentWeight > maxWeightKg`), ô bị khóa, lô cận hạn/hết hạn (`<= 30 ngày`), đơn xuất đang chờ (`pendingOrderCodes`, tối đa 15), và tổng quan `onHand`/`reserved`/`blocked`/`available` + top 10 SKU đang bị khóa/giữ nhiều.

### 4.2. Hàng rào bảo vệ Text-to-SQL (`AiSqlGuard.java` & `SqlAstSanitizer.java`)
1. **`AiSqlGuard`:** Regex chặn `UNION`, `SLEEP`, `BENCHMARK`, `LOAD_FILE`, `INTO OUTFILE`, `FOR UPDATE`, `INFORMATION_SCHEMA`, `MYSQL.`, `SYS.`; bắt buộc `FROM`/`JOIN` tới `v_stock_summary` hoặc `v_expiring_batches`.
2. **`SqlAstSanitizer` (JSqlParser `4.9`):**
   - Regex chặn `DROP`, `DELETE`, `UPDATE`, `INSERT`, `TRUNCATE`, `ALTER`, `GRANT`, `REVOKE`, `EXEC`, `CREATE`.
   - Phân tích cây AST `CCJSqlParserUtil.parse(rawSql)`: bắt buộc câu lệnh gốc là `Select` với thân `PlainSelect` (chặn thao tác tập hợp `UNION`/`INTERSECT`).
   - Dùng `TablesNamesFinder` đối chiếu toàn bộ bảng tham chiếu (trừ alias CTE trong `WITH`) chỉ được nằm trong `{"v_stock_summary", "v_expiring_batches"}`.
   - Bổ sung `LIMIT 50` nếu thiếu, hoặc hạ xuống tối đa `MAX_LIMIT = 100`.
   - `enforceWarehouseScope(safeSql, warehouseCode)` đệ quy qua CTE, subquery trong `SELECT`/`WHERE`/`FROM`/`JOIN` để bọc điều kiện hiện tại trong ngoặc `(existing) AND [alias.]warehouse_code = '...'` chống vượt lọc bằng toán tử `OR`.

---

## 5. Giao diện Chatbot & Quản lý lịch sử hội thoại (`frontend/src/features/smartquery/`)

- **3 bề mặt giao diện:**
  1. `SmartAssistantPage.tsx` (`/smartquery`): Toàn màn hình chat, bảng kết quả SQL có header tiếng Việt + xuất CSV UTF-8 BOM + liên kết điều hướng trực tiếp tới `/outbound`, `/inbound`, `/inventory`, `/layout`.
  2. `FloatingGeminiWidget.tsx`: Widget nổi góc dưới phải trên các trang quản trị (gửi kèm ngữ cảnh màn hình hiện tại).
  3. `GeminiAssistantDrawer.tsx`: Ngăn kéo chẩn đoán (`/smartquery/diagnose`) gọi từ `OutboundOrdersPage`, `CreateOutboundModal` (khi nhập quá tồn khả dụng hoặc gặp lỗi thiếu tồn) và `InventoryBalancePage`.
- **Quản lý lịch sử hội thoại:**
  - Backend **stateless** (không lưu lịch sử chat vào DB). Client gửi mảng `history` lên mỗi request; Backend chỉ giữ tối đa **4 lượt gần nhất**, cắt mỗi lượt tối đa **300 ký tự** (`AiChatService.java:172-186`).
  - Frontend lưu tối đa **15 phiên** (mỗi phiên tối đa **20 tin nhắn**) theo từng `username` vào `localStorage` (`kora_ai_chat_sessions_v1_<username>`), và hỗ trợ chuyển phiên từ Widget/Drawer sang trang toàn màn hình qua `sessionStorage` (`kora_ai_handoff_session_v1`).
- **Lưu ý hiển thị UI:** Trường `sqlQuery` có lưu trong state tin nhắn ở Frontend nhưng **không hiển thị câu SQL cho người dùng cuối**; endpoint `POST /smartquery/sanitize-sql` cũng không có nút gọi riêng trên UI (chỉ dùng cho kiểm thử tự động/API).

---

## 6. Kiểm soát quyền truy cập & Giới hạn thực tế của Kora AI

- **Phân quyền:** Toàn bộ `SmartQueryController` chặn `ROLE_OPERATOR` bằng `@PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")`. `WmsWarehouseAccessGuard` kiểm tra phạm vi kho được gán trước khi chạy SQL hoặc gọi Tool.
- **Các giới hạn và rủi ro đã xác minh trong mã nguồn:**
  1. **User `ai_readonly` trong MySQL (`V2:102-104`) chưa được Java sử dụng:** `AiChatService.java:148` chạy truy vấn Text-to-SQL bằng `JdbcTemplate` mặc định (quyền `root`), chưa cấu hình secondary `DataSource` cho `ai_readonly`.
  2. **`Admin` chọn `ALL` kho bị lệch prompt vs AST:** `AiChatService.java:128` nhắc Gemini lọc theo kho chính ngay cả khi Admin chọn `ALL`, trong khi `enforceWarehouseScope` được bỏ qua với Admin khi không chỉ định 1 kho.
  3. **Trường `SqlPlan.directReply` bị bỏ phí & `SQL_SYSTEM` thiếu lịch sử:** Khi `inScope = false`, `AiChatService` bỏ qua `directReply` từ Gemini và gọi thêm 1 request Gemini khác; ngoài ra `SQL_SYSTEM` không nhận `history` nên câu hỏi nối tiếp dạng bảng dễ mất ngữ cảnh.
  4. **Thứ tự kiểm tra trong `diagnose()`:** `GeminiDiagnosticService.diagnose()` kiểm tra `geminiClient.isAvailable()` trước `accessGuard`, khiến user không hợp lệ nhận `400` thay vì `403` nếu hệ thống chưa cấu hình `GEMINI_API_KEY`.
  5. **Hiệu năng `WmsDiagnosticTools.getWarehouseExceptions`:** Truy vấn N+1 gọi `inventoryRepository.findByLocationId` trong vòng lặp các ô kệ tới **2 lần** và tải toàn bộ bảng `product`, `productBatch`, `outboundOrder` vào RAM (`findAll()`).
  6. **Chẩn đoán đơn nhiều dòng (`getOutboundOrderDiagnosis`):** Khối `DiagnosisBreakdown` chỉ bóc tách sâu cho dòng hàng đầu tiên chưa đủ phân bổ (dù `orderLineItems` liệt kê đủ tất cả dòng cho Gemini).
  7. **Phạm vi truy vấn AST `HAVING`/`ORDER BY`:** `SqlAstSanitizer.scopeExpressionSubqueries` chưa duyệt các subquery nằm trong mệnh đề `HAVING` hoặc `ORDER BY`.
  8. **Mâu thuẫn tên model mặc định:** Java `AiLlmProperties` mặc định `"gemini-3.8-flash"`, YAML mặc định `"gemini-1.5-flash"`, còn `docker-compose.yml` dùng `"gemini-flash-lite-latest"`.

---


## PHẦN IX. BẢO MẬT, PHI CHỨC NĂNG VÀ KIỂM THỬ

> Bao phủ đầy đủ **Mục 3.14 (Bảo mật & Phi chức năng)** và **Mục 3.15 (Kiểm thử & Chất lượng hệ thống)** dựa trên `SecurityConfig.java`, `JwtAuthenticationFilter.java`, `ApiRateLimitingFilter.java`, `JwtTokenProvider.java`, `RedisLoginAttemptService.java`, `RedisJwtBlacklistService.java`, `OtpService.java`, `GlobalExceptionHandler.java`, `WarehouseAccessService.java`, `backend/src/test/java/`, `scripts/e2e/` và `docs/test-reports/`. Tất cả mật khẩu/secret đều được ẩn là `[REDACTED]`.

---

## PHẦN I. BẢO MẬT VÀ YÊU CẦU PHI CHỨC NĂNG (Mục 3.14)

### 1. Bảng đối chiếu các cơ chế đã triển khai vs Chưa hoàn chỉnh / Rủi ro

| Hạng mục | Cơ chế đã triển khai thực tế | Khoảng trống / Rủi ro xác minh được trong mã nguồn |
|---|---|---|
| **Authentication** | Stateless JWT Bearer qua `JwtAuthenticationFilter` + kiểm tra `User.isActive`, `expiresAt`, `mustChangePassword` và trạng thái phiên trong `wms_user_session` + Redis blacklist. | Bug cắt prefix `uri.substring(4)` trên context-path `/api/v1` ở `JwtAuthenticationFilter.java:72-77` biến `/api/v1/users/change-password` thành `/v1/users/change-password`, làm tài khoản bị ép `mustChangePassword = true` bị chặn `403` ngay tại endpoint đổi mật khẩu & đăng xuất! |
| **Authorization (RBAC)** | `@EnableMethodSecurity(prePostEnabled = true)` với `@PreAuthorize("hasRole(...)")`/`hasAnyRole(...)` + URL matchers trong `SecurityConfig.java`. | **0 endpoint** dùng `@PreAuthorize("hasAuthority(...)")`; nhiều API `GET` (`/orders/*`, `/inventory/*`, `/masterdata/*`, `/notifications/*`) không gắn `@PreAuthorize`; ma trận quyền động DB chỉ thực sự ảnh hưởng quyền `PRICE_VIEW`. |
| **Password Hashing** | `BCryptPasswordEncoder` (mặc định strength 10) ở `SecurityConfig.java`. | Các tài khoản seed trong `V3` có mật khẩu demo cố định `[REDACTED]` và `must_change_password = FALSE`. |
| **JWT** | JJWT `0.12.5` ký **HS256**, TTL 24 giờ (`86.400.000 ms`), claim `jti` (UUID), `sub`, `role`. Blacklist trong Redis (`SHA-256`) và thu hồi theo FIFO tối đa 2 phiên (`wms_user_session`). | Có fallback secret key mặc định `[REDACTED]` trong mã nguồn Java, YAML và `docker-compose.yml`; một số hàm thu hồi ghi Redis `SHA-256(tokenHash)` (double-hash) với TTL cứng `24h`. |
| **CORS** | `CorsConfigurationSource` trong `SecurityConfig.java:116-130`: `allowedOriginPatterns` chỉ gồm `http://localhost:*` và `http://127.0.0.1:*` (không dùng `*`), `allowCredentials: true`, giới hạn `allowedHeaders` & `allowedMethods`. | Chưa cấu hình domain production (`https://api.khowms.id.vn` hoặc origin web thật) nếu gọi cross-origin trực tiếp không qua Nginx same-origin `/api/`. |
| **Input Validation** | `@Valid` + Jakarta Validation annotations (`@NotBlank`, `@NotNull`, `@NotEmpty`, `@Size`, `@Positive`, `@Min`, `@Email`) trên đa số Request DTO. | 3 endpoint nhận `Map<String, ...>` không có validation annotation (`resetPassword`, `updateCurrentLocation`, `updateTrustedNetwork`); `ForgotPasswordResetRequest.otpCode` thiếu `@NotBlank`; các API Masterdata nhận thẳng JPA Entity. |
| **SQL Injection Prevention** | Spring Data JPA parameterized queries + JPQL; riêng Text-to-SQL qua qua lớp lọc regex `AiSqlGuard` và phân tích AST **JSqlParser 4.9** (`SqlAstSanitizer`, chỉ cho `PlainSelect` trên 2 View `v_stock_summary`, `v_expiring_batches`). | Tài khoản DB `'ai_readonly'@'%'` tạo ở `V2` chưa được dùng trong Java (`AiChatService` dùng datasource chính `root`); `SqlAstSanitizer.scopeExpressionSubqueries` chưa duyệt subquery trong `HAVING`/`ORDER BY`. |
| **XSS Prevention** | React tự động escape DOM; Spring Security gắn header `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Content-Security-Policy: default-src 'self'; frame-ancestors 'none'`, `Permissions-Policy`. | Nginx phục vụ tệp tĩnh Frontend (`frontend/nginx.conf`) chưa gắn các security header trên cho `index.html`; `SmartMarkdownText` render JSX thủ công (không dùng `dangerouslySetInnerHTML`). |
| **Rate Limiting & Brute-Force** | `ApiRateLimitingFilter` (3.000 req/phút/IP trong Redis); `RedisLoginAttemptService` khóa lũy tiến 5 lần sai (`60s -> 180s -> 900s -> 3600s`) theo username + IP + fingerprint, fallback sang `LoginAttemptService` in-memory. | `ApiRateLimitingFilter` & `DeviceDetectorUtil` tin cậy mù quáng header `X-Forwarded-For` / `CF-Connecting-IP` (kẻ tấn công có thể giả mạo `127.0.0.1` để bỏ qua rate limit); khi Redis lỗi thì blacklist & rate limit fail-open; `OtpService` (lưu RAM) không có rate limit gửi email. |
| **Data Isolation** | `WarehouseAccessService` lọc `wms_user_warehouse_access` trên mọi nghiệp vụ kho; `SqlAstSanitizer.enforceWarehouseScope` ép điều kiện `warehouse_code`; Blind Count ẩn số tồn và thông báo lệch với `OPERATOR`. | `WarehouseAccessService.isAdmin()` và `canViewPrices()` trả về **`true` (fail-open)** khi `SecurityContext` trống (`auth == null`); `OPERATOR` vẫn đọc được tồn kho qua `GET /inventory` khi đang kiểm kê mù; `V5 wms_supplier_warehouse` chưa được sử dụng để cách ly đối tác theo kho. |
| **Exception Handling & Logging** | `GlobalExceptionHandler` chuẩn hóa `ApiResponse.error` không lộ stack trace; `application-prod.yml` log `root: WARN`, `com.wms: INFO`. | Log qua stdout container (chưa tích hợp centralized log/ELK/Prometheus/Actuator monitoring). |
| **Audit Trail** | `wms_audit_log` (quản trị tài khoản & RBAC) + `wms_stock_ledger` bất biến (`@Immutable` + 2 trigger MySQL `trg_ledger_no_update`, `trg_ledger_no_delete`). | `AuditLog.userAgent` luôn để `null`; đăng nhập thất bại và reset mật khẩu bằng OTP không ghi vào `wms_audit_log`. |
| **Transaction & Concurrency** | `@EnableTransactionManagement`, `open-in-view: false`, khóa `PESSIMISTIC_WRITE` (`User`, `InboundOrder`, `OutboundOrder`, `Location`, `Inventory`, `ProductBatch`, `InventoryAudit`), `@Version` trên `Inventory`. | Vẫn còn một số race condition nhỏ: `InventoryLockService` đọc `ProductBatch` trước khi lock (TOCTOU với `quarantineBatch`); `executePutaway` tạo `ProductBatch` mới chưa khóa trước; `InventoryLockService.quarantineBatch` lock `Inventory` chưa theo thứ tự cố định. |
| **Hiệu năng & Mở rộng** | Apache POI `SXSSFWorkbook(100)` giảm RAM khi tạo Excel; RabbitMQ chạy nền xuất báo cáo; HikariCP pool 30 connections (`prod`); SSE giới hạn 6 kết nối/user. | Nhiều service gọi `findAll()` tải toàn bộ bảng vào RAM (`OutboundService`, `InventoryQueryServiceImpl`, `LocationServiceImpl`, `ExcelStreamingWorker`, `WmsDiagnosticTools`); `OtpService`, `NotificationService`, `SseEmitter` lưu trong RAM đơn node → **chưa sẵn sàng chạy đa replica (horizontal scaling)**; còn thiếu index phụ trên `wms_audit_log`, `wms_inbound_order(warehouse_id, status)`, `wms_outbound_order(warehouse_id, status)`. |
| **Bảo trì & Cấu hình** | Đóng gói Docker Compose 5 container + healthcheck + volume cố định `hkdn_wms_mysqldata`, Flyway `validate-on-migrate`, CI/CD Windows Podman Compose, tách cấu hình qua `.env`. | Chưa có HTTPS/TLS tại Nginx container (dựa vào reverse proxy/tunnel ngoài); container Dockerfile chưa cấu hình non-root `USER`; chưa có kịch bản backup tự động. |

---

## PHẦN II. KIỂM THỬ VÀ CHẤT LƯỢNG HỆ THỐNG (Mục 3.15)

### 1. Bộ kiểm thử tự động Backend (`backend/src/test/java`)
- **Tổng quy mô xác minh trực tiếp trong mã nguồn:** **10 lớp kiểm thử**, **`65` phương thức `@Test`** (`62` Unit + `2` Integration + `1` Concurrency). *(Lưu ý đối chiếu: tài liệu cũ `docs/test-reports/README.md` và `04_OUTBOUND_FEFO_PICK_RTV.md` ghi 63 bài vì liệt kê `OutboundStockUnitTest` là 15 bài thay vì đúng **17** `@Test` hiện có.)*
- **Trạng thái thực thi đã kiểm chứng trong phiên làm việc:** Đã chạy lại toàn bộ bằng `docker compose -f compose.test.yml` (MySQL 8.0 container + Maven Surefire 3.5.3) sau lần chỉnh sửa kiểm thử xuất kho cuối cùng, kết quả đạt **`Tests run: 65, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`, `37.064 s`).

| Loại | Tên lớp kiểm thử | Số `@Test` | Nội dung & Quy tắc nghiệp vụ được kiểm chứng |
|---|---|---:|---|
| **Concurrency** | `InventoryLockingTest` | **1** | Mô phỏng 20 luồng đồng thời (`CountDownLatch`) gọi `InventoryLockService.reserveStock(qty=1)` trên dòng tồn `onHand=10` -> đúng 10 thành công, 10 thất bại (`INSUFFICIENT_STOCK`), `reserved=10`, `available=0`. |
| **Integration** | `WarehouseLifecycleTest` | **2** | `@SpringBootTest` + `MockMvc` + MySQL thật: kiểm tra vòng đời PO nhận tách phần + cất trùng (`409 CONCURRENCY_CONFLICT`) -> FEFO allocate -> dispatch -> blind audit & chứng minh trigger chặn `UPDATE`/`DELETE` trên `wms_stock_ledger`; kịch bản từ chối QC 100% -> `CLOSED_NO_STOCK` với 0 tồn & 0 sổ cái. |
| **Unit** | `SqlAstSanitizerUnitTest` | **9** | Tự động thêm `LIMIT 50`, giữ nguyên `LIMIT` hợp lệ, chặn `DROP`, `DELETE`, `UPDATE`, `INSERT`, SQL rỗng, lỗi cú pháp, và các toán tử tập hợp `UNION`. |
| **Unit** | `InboundServiceUnitTest` | **6** | Gợi ý vị trí ưu tiên kệ `S01` cho hàng nặng (`> 100 kg`), kiểm tra tải trọng `maxWeightKg`, từ chối `ZONE_QUA`, thiếu zone, quá tải, loại trừ danh sách vị trí đã chọn. |
| **Unit** | `WarehouseStockConsistencyUnitTest` | **3** | DTO `CreateOutboundOrderRequest` cho phép nhập tên khách hàng tự do và chặn `partnerId` âm; cộng dồn tồn khả dụng đúng kho; phân biệt số dư hiện tại với sổ cái lịch sử. |
| **Unit** | `OutboundStockUnitTest` | **17** | Loại trừ lô hết hạn/cách ly khỏi tồn khả dụng; chặn tạo SO vượt tồn/trùng SKU/đối tác ngưng hoạt động/tên khách trống; chấp nhận khách hàng ngoài danh mục; kiểm tra FEFO nhiều lô, cô lập khác kho, không cho cấp phát trùng, xuất kho trừ chính xác và không đụng giữ chỗ đơn khác. |
| **Unit** | `BusinessLogicRegressionUnitTest` | **17** | Ánh xạ điều kiện bảo quản `ZONE_A`/`B`/`C`/`QUA`; Blind Count ẩn `systemQty`; `SqlAstSanitizer` chặn bảng nhạy cảm & tiêm `warehouse_code`; tách `ZONE_QUA` khỏi tồn thương mại; thông báo kiểm kê mù ẩn diff; xử lý `ReportTaskConsumer`; `UserMapper`; RTV chỉ lấy hàng cách ly/hết hạn; SoD vòng 1 & duyệt; phong tỏa lô giữ nguyên ràng buộc giữ chỗ; `WmsDiagnosticTools`; `PRICE_VIEW` fail-closed; `LocationOccupancy` nhiều lô; chặn sửa sản phẩm khi có tồn; kiểm tra CIDR `trustedIps`. |
| **Unit** | `OutboundServiceUnitTest` | **3** | Phân bổ FEFO ưu tiên lô cận hạn nhất trước, phân bổ gộp nhiều lô, ném `BusinessException` khi thiếu tồn. |
| **Unit** | `InventoryLockServiceUnitTest` | **3** | Giữ chỗ thành công, thiếu tồn, không tìm thấy tồn kho. |
| **Unit** | `LoginAttemptServiceUnitTest` | **4** | Chưa khóa trước 5 lần sai, khóa ở lần sai thứ 5, xóa khóa khi đăng nhập thành công, dọn dẹp bộ nhớ hết hạn. |

### 2. Bộ kịch bản kiểm thử đầu–cuối E2E (`scripts/e2e/`) & Hồ sơ kiểm thử (`docs/test-reports/`)
- **7 kịch bản PowerShell (`scripts/e2e/`, 1.049 dòng):** `run_all.ps1` (runner tổng), `live_e2e.ps1` (smoke toàn luồng), `module1_live_security_e2e.ps1` (`42` checks bảo mật/phiên/RBAC/OTP/brute-force), `module2_live_masterdata_e2e.ps1` (`35` checks danh mục/SP/EAN-13/tải trọng/cách ly bin), `module3_live_orders_e2e.ps1` (`28` checks PO/QC/Putaway/SO/RTV/PUTBACK), `module4_live_inventory_e2e.ps1` (`30` checks giữ chỗ/cách ly/transfer/blind audit/SoD), `module5_live_reporting_ai_e2e.ps1` (`16` checks báo cáo RabbitMQ/SSE/Kora AI AST).
- **Hồ sơ kết quả đã lưu tại `docs/test-reports/`:** Ghi nhận **155** kịch bản API (42 + 35 + 18 + 14 + 30 + 16), **79** ảnh minh chứng UI (`docs/test-reports/screenshots/group01..group06`) và báo cáo Backend tại thời điểm lập hồ sơ (chưa chạy lại tự động toàn bộ 155 kịch bản PowerShell E2E trong phiên phân tích tĩnh hiện tại).

---


## PHẦN X. ĐÁNH GIÁ MỨC ĐỘ HOÀN THIỆN, HẠN CHẾ, RỦI RO VÀ HƯỚNG PHÁT TRIỂN

> Bao phủ **Mục 3.16 (Đánh giá mức độ hoàn thiện)** và **Mục 3.17 (Hạn chế, rủi ro và hướng phát triển)** dựa hoàn toàn trên bằng chứng kiểm chứng trực tiếp từ mã nguồn. Tuyệt đối không đưa ra tỷ lệ phần trăm cảm tính và không sửa đổi mã nguồn ứng dụng.

---

## PHẦN I. ĐÁNH GIÁ MỨC ĐỘ HOÀN THIỆN THEO THÀNH PHẦN (Mục 3.16)

| Thành phần / Chiều đánh giá | Mức độ đánh giá | Căn cứ xác minh cụ thể |
|---|---|---|
| **Cơ sở dữ liệu (Database)** | **ĐÃ TRIỂN KHAI** (còn 3 bảng/tính năng chờ nối) | 32 bảng InnoDB chuẩn hóa, 2 Views (`v_stock_summary`, `v_expiring_batches`), 2 Triggers bảo vệ `wms_stock_ledger`, nhiều `CHECK` & Composite FK. Riêng `wms_supplier_warehouse` (V5), `wms_outbox_event` và `wms_processed_event` (V1) đã có cấu trúc bảng nhưng chưa có luồng nghiệp vụ sử dụng. |
| **Backend Core & Nghiệp vụ** | **ĐÃ TRIỂN KHAI** (có một số điểm lệch/bug cụ thể) | 14 Controller, 114 endpoint REST bao phủ toàn bộ vòng đời kho (Identity, MasterData, Inbound/QC/Putaway, Outbound/FEFO/Picking/Dispatch/RTV, Inventory/Transfer/Ledger/Audit, Reporting RabbitMQ + SXSSF, SSE Notifications, Kora AI). Còn lỗ hổng ở lọc `mustChangePassword` với `/api/v1`, thiếu `@PreAuthorize` cho API `GET`, vài race condition nhỏ và `findAll()` chưa tối ưu. |
| **Frontend (Web + PDA)** | **ĐÃ TRIỂN KHAI** (còn 1 số nút/API chưa nối) | 14 màn hình đầy đủ Web Admin/Manager và cổng PDA `/operator`, hỗ trợ bảng biểu, lọc/tìm/phân trang, modal thao tác, in nhãn Barcode/QR, 2D floor map. Còn tồn tại nút/hàm chưa nối (`ProductTable` status/restore, `WarehousesManagementPage` status toggle, nút global scanner chỉ `alert()`, `LocationLayoutPage`/`WarehousesManagementPage` thiếu banner lỗi). |
| **Phân quyền (RBAC & Kho)** | **TRIỂN KHAI MỘT PHẦN** | Phân tách 3 Role (`ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR`) và cách ly theo `wms_user_warehouse_access` hoạt động ổn định. Tuy nhiên, phân quyền chi tiết 20 `Permission.code` ở `wms_role_permission` chưa được gắn lên `@PreAuthorize("hasAuthority(...)")` (chỉ mới dùng cho `PRICE_VIEW`); Frontend kiểm tra quyền theo file tĩnh `rbacModulesData.ts` và không lưu `permissions[]` khi đăng nhập. |
| **Trợ lý Kora AI** | **ĐÃ TRIỂN KHAI** | Hoạt động cả 2 nhánh Text-to-SQL (`JSqlParser` AST + tiêm `warehouse_code`) và Function Calling chẩn đoán 4 tool đọc kho thật khi có `GEMINI_API_KEY`. Tài khoản DB `ai_readonly` đã tạo ở SQL nhưng Java chưa cấu hình DataSource riêng cho nó. |
| **Thông báo & Cảnh báo** | **TRIỂN KHAI MỘT PHẦN** | Cảnh báo tồn kho (Safety Stock, Expiring, Slow-Moving) và đẩy thông báo real-time qua **SSE** + Email OTP chạy thật. Tuy nhiên chưa có DB lưu thông báo (lưu RAM tối đa 50 tin), WebSocket không tồn tại dù Javadoc/Swagger ghi tên, và chưa có email cảnh báo vận hành. |
| **Kiểm thử & Chất lượng** | **ĐÃ TRIỂN KHAI** | 10 lớp kiểm thử Backend (`65/65` `@Test` đạt trong môi trường Docker `compose.test.yml`) gồm cả concurrency 20 luồng và integration với MySQL triggers + 7 kịch bản PowerShell E2E (`scripts/e2e/`) + hồ sơ kiểm thử 155 kịch bản API & 79 ảnh. |

---

## PHẦN II. HẠN CHẾ, RỦI RO VÀ ĐIỂM CHƯA HOÀN CHỈNH (Mục 3.17)

### Mức độ 1: Nghiêm trọng (Critical / High)

1. **Tài khoản bị ép đổi mật khẩu (`mustChangePassword = true`) bị khóa kẹt trên API:**
   - `JwtAuthenticationFilter.java:72-77`: `uri.startsWith("/api/") ? uri.substring(4) : uri` cắt sai trên đường dẫn có context-path `/api/v1`, khiến `/api/v1/users/change-password` biến thành `/v1/users/change-password` và không khớp danh sách miễn trừ (`/users/change-password`, `/auth/`). User sau khi Admin reset mật khẩu sẽ nhận `403` khi gọi API đổi mật khẩu.
2. **Thông tin nhạy cảm/Secret fallback cứng trong mã nguồn và cấu hình:**
   - `JwtTokenProvider.java:16`, `application-dev.yml`, `application-prod.yml`, `docker-compose.yml:108` có fallback JWT secret giống nhau `[REDACTED]`, DB root password `[REDACTED]`, RabbitMQ pass `[REDACTED]`; `V2:102` tạo `ai_readonly` với mật khẩu cứng `[REDACTED]`. Nếu triển khai thiếu biến môi trường `.env`, hệ thống chạy bằng secret công khai trong repo.
3. **Fail-open quyền Admin khi `SecurityContext` trống:**
   - `WarehouseAccessService.java:35-38, 81-84`: `if (auth == null) return true;` trả về quyền `isAdmin() = true` và `canViewPrices() = true`, và `requireWarehouseAccess(null)` không báo lỗi. Mọi luồng chạy nền hoặc filter chạy ngoài context chuẩn có nguy cơ vượt kiểm soát kho.
4. **Tài khoản `ai_readonly` chưa được cấu hình trong Java (`V2:102-104` vs `AiChatService.java:148`):**
   - `AiChatService` thực thi SQL sinh bởi AI bằng `JdbcTemplate` mặc định (user `root`) thay vì user chỉ đọc `ai_readonly`. Nếu có kỹ thuật lách AST (ví dụ qua `HAVING`/`ORDER BY` subquery mà `SqlAstSanitizer.scopeExpressionSubqueries` chưa duyệt), truy vấn sẽ có quyền DB cao hơn mức tối thiểu.
5. **Chênh lệch RBAC động vs tĩnh & lỗ hổng các API `GET` không gắn `@PreAuthorize`:**
   - Toàn bộ `@PreAuthorize` dùng `hasRole`/`hasAnyRole`; `GET /inventory`, `GET /inventory/closing-balances`, `GET /inventory/ledger` không có `@PreAuthorize`, cho phép `ROLE_OPERATOR` gọi trực tiếp API đọc toàn bộ tồn hệ thống dù đang kiểm kê mù (`Blind Count` chỉ che trên API `/audit*`).
   - Seed `V3` không gán `PO_PUTAWAY`, `SO_DISPATCH`, `INVENTORY_TRANSFER` cho `ROLE_OPERATOR`, nhưng `OrderController` và `InventoryController` cho phép `OPERATOR` gọi và cổng PDA `/operator` có đủ tab cho Operator thực hiện.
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

---
