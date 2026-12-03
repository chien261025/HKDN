# TÀI LIỆU ĐẶC TẢ KIẾN TRÚC HỆ THỐNG QUẢN LÝ KHO THÔNG MINH (SMART WMS)

> **Hệ thống:** Hệ Thống Quản Lý Kho Hàng Thông Minh Tích Hợp Trợ Lý Kora AI & Hàng Đợi Bất Đồng Bộ  
> **Kiến trúc chủ đạo:** **Modular Monolith** (Nguyên khối phân tách module theo miền nghiệp vụ) kết hợp xử lý bất đồng bộ qua RabbitMQ  
> **Tech Stack thực tế:** Java `25`, Spring Boot `3.5.0`, React `18.3.1` + TypeScript `5.5.3` + Vite `5.3.4`, MySQL `8.0` (Flyway `V1`–`V4`), Redis `7`, RabbitMQ `3`, Docker Compose & Nginx.

---

## MỤC LỤC
1. [TỔNG QUAN VỀ KIẾN TRÚC HỆ THỐNG](#1-tổng-quan-về-kiến-trúc-hệ-thống)
2. [CÂY CẤU TRÚC THƯ MỤC THỰC TẾ](#2-cây-cấu-trúc-thư-mục-thực-tế)
3. [BÓC TÁCH CHI TIẾT TỪNG TẦNG VÀ PHÂN HỆ (DEEP-DIVE)](#3-bóc-tách-chi-tiết-từng-tầng-và-phân-hệ-deep-dive)
   - [3.1. Tầng Hạ tầng & Điều phối (Docker & Nginx)](#31-tầng-hạ-tầng--điều-phối-docker--nginx)
   - [3.2. Backend: Tầng Dùng Chung (`common`)](#32-backend-tầng-dùng-chung-common)
   - [3.3. Module 1: Định danh, Phiên & Phân quyền (`identity`)](#33-module-1-định-danh-phiên--phân-quyền-identity)
   - [3.4. Module 2: Dữ liệu Master & Sơ đồ Kho (`masterdata`)](#34-module-2-dữ-liệu-master--sơ-đồ-kho-masterdata)
   - [3.5. Module 3: Lõi Tồn kho, Chuyển kho & Kiểm kê (`inventory`)](#35-module-3-lõi-tồn-kho-chuyển-kho--kiểm-kê-inventory)
   - [3.6. Module 4: Điều phối Nhập – Xuất (`order`)](#36-module-4-điều-phối-nhập--xuất-order)
   - [3.7. Module 5: Thông báo Thời gian thực (`notification`)](#37-module-5-thông-báo-thời-gian-thực-notification)
   - [3.8. Module 6: Báo cáo Excel Bất đồng bộ qua RabbitMQ (`reporting`)](#38-module-6-báo-cáo-excel-bất-đồng-bộ-qua-rabbitmq-reporting)
   - [3.9. Module 7: Trợ lý Kora AI (`smartquery`)](#39-module-7-trợ-lý-kora-ai-smartquery)
   - [3.10. Frontend: React 18 + TypeScript + Vite](#310-frontend-react-18--typescript--vite)
4. [SƠ ĐỒ CÁC LUỒNG NGHIỆP VỤ QUAN TRỌNG (SEQUENCE FLOWS)](#4-sơ-đồ-các-luồng-nghiệp-vụ-quan-trọng-sequence-flows)
5. [CÂU HỎI KỸ THUẬT & FAQ HỆ THỐNG](#5-câu-hỏi-kỹ-thuật--faq-hệ-thống)
6. [PHẠM VI HIỆN TẠI, HẠN CHẾ & HƯỚNG PHÁT TRIỂN TƯƠNG LAI](#6-phạm-vi-hiện-tại-hạn-chế--hướng-phát-triển-tương-lai)

---

## 1. TỔNG QUAN VỀ KIẾN TRÚC HỆ THỐNG

### 1.1. Định vị kiến trúc: Modular Monolith + Async Reporting
Hệ thống **Smart WMS** được thiết kế theo mô hình **Modular Monolith** (đóng gói thành 1 Spring Boot JAR duy nhất `smart-wms-backend-1.0.0.jar`, dùng chung 1 cơ sở dữ liệu `wms_db`) kết hợp hàng đợi **RabbitMQ** cho phân hệ xuất báo cáo nặng:
- **Nguyên khối theo phân hệ (`com.wms.module.*`):** Tách biệt ranh giới giữa 7 phân hệ: `identity`, `masterdata`, `inventory`, `order`, `notification`, `reporting`, `smartquery`.
- **Toàn vẹn dữ liệu ACID nghiêm ngặt:** Mọi thao tác giữ hàng, xuất kho FEFO, chuyển kho và cân đối kiểm kê chạy trong Database Transaction của MySQL 8.0 kết hợp `@Lock(LockModeType.PESSIMISTIC_WRITE)` (`SELECT ... FOR UPDATE`), `@Version` trên `Inventory` và Trigger bất biến `trg_ledger_no_update` / `trg_ledger_no_delete`.
- **Tách biệt tác vụ xuất Excel nặng (`reporting`):** Đẩy yêu cầu xuất `.xlsx` sang RabbitMQ (`wms.report.task.queue`) để `ExcelStreamingWorker` xử lý nền bằng Apache POI `SXSSFWorkbook` (có cơ chế fallback đồng bộ khi broker tắt).

### 1.2. Bảng đối chiếu Phiên bản Công nghệ, Cấu hình & Nơi Sử dụng Thực tế

| Công nghệ / Thư viện | Phiên bản thực tế | File cấu hình | Nơi sử dụng thực tế trong code |
| :--- | :---: | :--- | :--- |
| **Java / Spring Boot** | `25` / `3.5.0` | `backend/pom.xml`, `backend/Dockerfile`, `application*.yml` | Toàn bộ `backend/src/main/java/com/wms/` (`WmsApplication.java`) |
| **MySQL & Flyway** | `mysql:8.0` / Flyway | `docker-compose.yml`, `application*.yml`, `db/migration/V1..V4` | Toàn bộ JPA Entities/Repositories, Views & Triggers `V2` |
| **Redis** | `redis:7-alpine` | `docker-compose.yml`, `application*.yml`, `RedisConfig.java` | `RedisJwtBlacklistService` (thu hồi JWT), `RedisLoginAttemptService` (khóa Brute-Force), `ApiRateLimitingFilter` (giới hạn tần suất API) |
| **RabbitMQ (`spring-boot-starter-amqp`)** | `rabbitmq:3-management-alpine` | `docker-compose.yml`, `docker/rabbitmq/*`, `RabbitMqConfig.java` | `ReportTaskProducer` (`wms.report.exchange`) & `ReportTaskConsumer` (`wms.report.task.queue`) cho phân hệ `reporting` |
| **Apache POI (`poi-ooxml`)** | `5.2.5` | `backend/pom.xml` | `ExcelStreamingWorker.java` (`SXSSFWorkbook` streaming `.xlsx`) |
| **JSqlParser** | `4.9` | `backend/pom.xml` | `SqlAstSanitizer.java` (phân tích AST & ép `warehouse_code`, `LIMIT`) |
| **JJWT (`jjwt-*`)** | `0.12.5` | `backend/pom.xml`, `application*.yml` | `JwtTokenProvider.java`, `JwtAuthenticationFilter.java` |
| **React / TypeScript / Vite** | `18.3.1` / `5.5.3` / `5.3.4` | `frontend/package.json`, `vite.config.ts`, `tsconfig.json` | Toàn bộ SPA tại `frontend/src/` |
| **Tailwind CSS / Axios** | `3.4.6` / `1.7.2` | `frontend/package.json`, `tailwind.config.js` | Giao diện Responsive & HTTP client `services/api.ts` (quản lý state bằng React Hooks/Context + `localStorage`) |
| **JsBarcode / qrcode** | `3.12.3` / `1.5.4` | `frontend/package.json` | `BarcodeSvg.tsx`, `QrCodeSvg.tsx`, `BarcodePrintingPage.tsx` |

```mermaid
graph TB
    subgraph Clients ["GIAO DIỆN NGƯỜI DÙNG (REACT 18 + VITE)"]
        WebAdmin["Web Quản Trị & Điều Hành (Dashboard / Inventory / Audit / Kora AI)"]
        MobilePDA["Cổng Thủ Kho PDA (/operator — Scanner Wedge & Camera)"]
    end

    subgraph Gateway ["PROXY & SPA ROUTING"]
        Nginx["Nginx Reverse Proxy (frontend/nginx.conf :3000 -> :8080/api/v1)"]
    end

    subgraph SpringBootApp ["BACKEND CORE (SPRING BOOT 3.5.0 — JAVA 25 MODULAR MONOLITH)"]
        direction TB
        subgraph REST_Controllers ["REST API & Security (JWT + ApiRateLimitingFilter + RBAC)"]
            IdentityCtrl["identity (AuthController / UserController / UserSessionController / ForgotPasswordController)"]
            MasterCtrl["masterdata (Warehouse / Location / Product / Supplier / Category)"]
            InvCtrl["inventory (InventoryController — Stock / Transfer / Audit)"]
            OrderCtrl["order (OrderController — Inbound / Putaway / Outbound / RTV)"]
            NotifCtrl["notification (NotificationController — SSE Stream)"]
            ReportCtrl["reporting (ReportJobController — Export & On-Demand Download)"]
            KoraCtrl["smartquery (SmartQueryController — Chat / Diagnose / Sanitize SQL)"]
        end

        subgraph Workers_AI ["Workers & AI Tools"]
            ExcelWorker["ExcelStreamingWorker (SXSSFWorkbook)"]
            GeminiEngine["AiChatService + GeminiDiagnosticService + WmsDiagnosticTools + SqlAstSanitizer"]
        end
    end

    subgraph Storage_Infra ["HẠ TẦNG DỮ LIỆU & HÀNG ĐỢI"]
        MySQL[(MySQL 8.0 Database: wms_db :3307)]
        Redis[(Redis 7: JWT Blacklist & Brute-Force Lockout)]
        RabbitMQ[(RabbitMQ 3: wms.report.task.queue)]
    end

    WebAdmin & MobilePDA -->|HTTP / SSE| Nginx
    Nginx --> IdentityCtrl & MasterCtrl & InvCtrl & OrderCtrl & NotifCtrl & ReportCtrl & KoraCtrl
    IdentityCtrl & MasterCtrl & InvCtrl & OrderCtrl -->|ACID & SELECT FOR UPDATE| MySQL
    IdentityCtrl --> Redis
    ReportCtrl -->|Publish Job| RabbitMQ
    RabbitMQ -->|Consume| ExcelWorker
    ExcelWorker -->|Update ReportJob| MySQL
    ReportCtrl -->|Generate .xlsx On-Demand| MySQL
    KoraCtrl --> GeminiEngine
    GeminiEngine -->|Views & Read-Only Tools| MySQL
```

---

## 2. CÂY CẤU TRÚC THƯ MỤC THỰC TẾ

```text
smart-wms/
├── docker/
│   ├── mysql/init/01-init-db.sql
│   └── rabbitmq/{definitions.json, rabbitmq.conf}
├── docker-compose.yml                              # 5 containers: mysql, redis, rabbitmq, backend, frontend
├── compose.test.yml                                # Chạy 63 tests Backend trên MySQL 8.0 cô lập
├── Makefile                                        # Lệnh vận hành & make test
├── scripts/e2e/                                    # run_all.ps1, live_e2e.ps1, module1..5_live_*_e2e.ps1
├── docs/test-reports/                              # Báo cáo kiểm thử 6 nhóm & 79 ảnh minh chứng UI
│
├── backend/                                        # JAVA 25 + SPRING BOOT 3.5.0
│   ├── Dockerfile
│   ├── pom.xml                                     # Spring Boot 3.5.0, POI 5.2.5, JSqlParser 4.9
│   └── src/
│       ├── main/java/com/wms/
│       │   ├── WmsApplication.java
│       │   ├── common/
│       │   │   ├── config/                         # RedisConfig, SecurityConfig, SwaggerOpenApiConfig
│       │   │   ├── constant/MessageConstants.java
│       │   │   ├── exception/                      # BusinessException, ErrorCode, GlobalExceptionHandler
│       │   │   ├── outbox/                         # OutboxEvent, ProcessedEvent, OutboxEventRepository (dự phòng)
│       │   │   ├── response/ApiResponse.java
│       │   │   └── util/StorageConditionUtil.java
│       │   └── module/
│       │       ├── identity/                       # AuthController, ForgotPasswordController, UserController, UserSessionController,
│       │       │                                   # ApiRateLimitingFilter, JwtAuthenticationFilter, JwtTokenProvider,
│       │       │                                   # RedisJwtBlacklistService, RedisLoginAttemptService, OtpService, WarehouseAccessService
│       │       ├── masterdata/                     # CategoryController, LocationController, ProductController, SupplierController,
│       │       │                                   # WarehouseController, AiSkuService
│       │       ├── inventory/                      # InventoryController, InventoryLockService, InventoryQueryService,
│       │       │                                   # InventoryAuditServiceImpl, StockTransferService, WarehouseStockService
│       │       ├── order/                          # OrderController, InboundService, OutboundService
│       │       ├── notification/                   # NotificationController, NotificationService, EmailService
│       │       ├── reporting/                      # RabbitMqConfig, ReportJobController, ReportTaskProducer,
│       │       │                                   # ReportTaskConsumer, ExcelStreamingWorker
│       │       └── smartquery/                     # SmartQueryController, AiChatService, GeminiClient, GeminiDiagnosticService,
│       │                                           # WmsDiagnosticTools, WmsWarehouseAccessGuard, AiSqlGuard, SqlAstSanitizer
│       ├── main/resources/
│       │   ├── application.yml                     # server.servlet.context-path=/api/v1, Flyway enabled
│       │   ├── application-dev.yml / application-prod.yml
│       │   └── db/migration/                       # V1__init_schema.sql, V2__views_triggers_and_security.sql,
│       │                                           # V3__seed_core_rbac.sql, V4__seed_demo_data.sql
│       └── test/java/com/wms/                      # 63 tests: concurrency/InventoryLockingTest, integration/WarehouseLifecycleTest,
│                                                   # unit/{BusinessLogicRegressionUnitTest, InboundServiceUnitTest,
│                                                   # InventoryLockServiceUnitTest, LoginAttemptServiceUnitTest,
│                                                   # OutboundServiceUnitTest, OutboundStockUnitTest,
│                                                   # SqlAstSanitizerUnitTest, WarehouseStockConsistencyUnitTest}
│
└── frontend/                                       # REACT 18.3 + TYPESCRIPT 5.5 + VITE 5.3
    ├── Dockerfile
    ├── nginx.conf                                  # Proxy /api -> backend:8080/api/v1 & SPA fallback
    ├── package.json
    └── src/
        ├── app/                                    # App.tsx, components/{AppHeader, AppSidebar, AppRoutes}
        ├── components/                             # common/*, scanner/CameraBarcodeScanner.tsx
        ├── services/                               # api.ts, printService.ts
        └── features/
            ├── audit/                              # AuditManagementPage.tsx
            ├── auth/                               # LoginPage.tsx, hooks/useLoginLockout, IdleTimeoutGuard
            ├── dashboard/                          # DashboardPageV2.tsx
            ├── inbound/                            # InboundOrdersPage.tsx
            ├── inventory/                          # InventoryBalancePage.tsx
            ├── labels/                             # BarcodePrintingPage.tsx
            ├── masterdata/                         # LocationLayoutPage.tsx, WarehousesManagementPage.tsx
            ├── notifications/                      # NotificationContext.tsx (SSE + Toast)
            ├── operator/                           # OperatorPortalPage.tsx + tabs (Staging, Putaway, Picking, Transfer, Audit)
            ├── outbound/                           # OutboundOrdersPage.tsx, PickPathVisualizerModal.tsx
            ├── products/                           # ProductsPage.tsx
            ├── reporting/                          # ReportsRealPage.tsx
            ├── smartquery/                         # SmartAssistantPage.tsx, GeminiAssistantDrawer.tsx, AiDiagnosisCard.tsx
            └── users/                              # UsersManagementPage.tsx, RbacMatrixModal.tsx, ActiveSessionsTab.tsx
```

---

## 3. BÓC TÁCH CHI TIẾT TỪNG TẦNG VÀ PHÂN HỆ (DEEP-DIVE)

### 3.1. Tầng Hạ tầng & Điều phối (Docker & Nginx)
- **`docker-compose.yml`:** Điều phối 5 container trong mạng cầu nối: `wms-mysql` (MySQL 8.0, cổng `3307`), `wms-redis` (Redis 7), `wms-rabbitmq` (AMQP `5672`, UI `15672`), `wms-backend` (`8080`) và `wms-frontend` (`3000`).
- **`frontend/nginx.conf`:** Phục vụ SPA tĩnh trên cổng `80` (ánh xạ cổng `3000` ra ngoài) và định tuyến `/api/` tới `wms-backend:8080/api/v1/`. Giới hạn tốc độ API (Rate Limiting) do `ApiRateLimitingFilter` tại tầng Spring Boot đảm nhiệm.
- **Flyway `V1`–`V4`:** Khởi tạo `31` bảng (`V1`), Views `v_stock_summary` / `v_expiring_batches`, Triggers `trg_ledger_no_update` / `trg_ledger_no_delete`, user MySQL `ai_readonly` (`V2`), RBAC & 4 kho `WH01`–`WH04` (`V3`) và dữ liệu mẫu (`V4`).

### 3.2. Backend: Tầng Dùng Chung (`common`)
- `GlobalExceptionHandler.java` & `ApiResponse.java`: Chuẩn hóa phản hồi JSON và mã lỗi (`ErrorCode`, `BusinessException`).
- `SecurityConfig.java`, `RedisConfig.java`, `SwaggerOpenApiConfig.java`: Cấu hình bảo mật Stateless, RedisTemplate và OpenAPI/Swagger.
- `StorageConditionUtil.java`: Nguồn chân lý duy nhất cho ánh xạ `AMBIENT → ZONE_A`, `COOL/COLD → ZONE_B`, `SECURE → ZONE_C`, `QUARANTINE/EXPIRED → ZONE_QUA`.

### 3.3. Module 1: Định danh, Phiên & Phân quyền (`identity`)
- **Xác thực & Phiên:** JWT Stateless (`JwtTokenProvider`, `JwtAuthenticationFilter`), thu hồi token tức thì qua Redis (`RedisJwtBlacklistService`) và giới hạn **tối đa 2 thiết bị đồng thời theo FIFO** (`UserSessionServiceImpl`).
- **Chống tấn công & Quên mật khẩu:** `RedisLoginAttemptService` khóa lũy tiến theo tài khoản + IP + Device Fingerprint; `ApiRateLimitingFilter` giới hạn tần suất gọi API; `ForgotPasswordController` + `OtpService` xử lý OTP 6 số chống dò tài khoản (Anti-Enumeration).
- **RBAC & Cô lập kho:** `ROLE_ADMIN`, `ROLE_WAREHOUSE_MANAGER`, `ROLE_OPERATOR`; kiểm soát danh sách kho được phép truy cập qua `WarehouseAccessService` (`wms_user_warehouse_access`) và ẩn giá vốn/giá bán (`PRICE_VIEW`).

### 3.4. Module 2: Dữ liệu Master & Sơ đồ Kho (`masterdata`)
- Quản lý 4 chi nhánh kho (`WH01`–`WH04`), topology 6 cấp (`Warehouse → Zone → Aisle → Rack → Shelf → Bin`), khóa bảo trì ô kệ (`is_active`), dải IP tin cậy (`trustedIps`), cây danh mục sản phẩm, nhà cung cấp (`wms_supplier_category`) và gợi ý SKU (`AiSkuService`).

### 3.5. Module 3: Lõi Tồn kho, Chuyển kho & Kiểm kê (`inventory`)
- **Chống âm kho & Concurrency:** `InventoryLockService` & `InventoryRepository` dùng `@Lock(LockModeType.PESSIMISTIC_WRITE)` (`SELECT ... FOR UPDATE`), kết hợp `@Version` trên `Inventory` và ràng buộc `chk_inventory_qty (on_hand_qty >= reserved_qty >= 0)`.
- **Điều chuyển nội bộ (`StockTransferService`):** Kiểm tra cùng kho, tải trọng `max_weight_kg`, quy tắc `ZONE_QUA` và khóa 2 ô theo thứ tự `location_id` tăng dần chống Deadlock.
- **Sổ cái bất biến (`StockLedger`):** Append-only, được bảo vệ bởi Trigger `trg_ledger_no_update` và `trg_ledger_no_delete`.
- **Kiểm kê mù 2 vòng & SoD (`InventoryAuditServiceImpl`):** Ẩn `systemQty`/`differenceQty` với `ROLE_OPERATOR` trước khi `APPROVED`, tách người đếm Vòng 1 và Vòng 2, chặn người tạo/đếm tự `reconcile`.

### 3.6. Module 4: Điều phối Nhập – Xuất (`order`)
- **Nhập kho & Put-away (`InboundService`):** Kiểm nhận QC tại Staging (dung sai +10%, chặn lô hết hạn, hỗ trợ `CLOSED_NO_STOCK`), gợi ý ô theo `StorageConditionUtil` và ưu tiên tầng trệt `S01` cho hàng nặng (`> 100kg`), chống cất trùng bằng `expectedStockedQty` (`409`).
- **Nghiệp vụ 1 — Cấp phát & Giữ chỗ theo FEFO (Backend `OutboundService.allocateOutboundOrderFefo`):**
  - Thuật toán chọn lô `ACTIVE` chưa hết hạn theo thứ tự **`expiry_date ASC`** (tối ưu bằng composite index `idx_batch_fefo_active (product_id, expiry_date, status)`), sau đó khóa từng dòng tồn kho bằng `SELECT ... FOR UPDATE` (`InventoryLockService`) để tăng `reserved_qty` và tạo `wms_pick_allocation`.
  - Hỗ trợ Short-Pick, giải phóng `reserved_qty` khi hủy đơn `ALLOCATED`/`PICKING` (kèm cảnh báo `PUTBACK`), và luồng xuất trả nhà cung cấp `RTV-*`.
- **Nghiệp vụ 2 — Tối ưu hóa Lộ trình Nhặt hàng / Picking Path Optimization (Frontend `warehouseRoutingEngine.ts` + `PickPathVisualizerModal.tsx`):**
  - Hoạt động độc lập ở bước **thực thi lấy hàng** sau khi đơn đã cấp phát xong vị trí ô kệ.
  - Mô hình hóa mặt bằng kho thành **đồ thị lưới trực giao (Orthogonal Warehouse Graph)** gồm hành lang chính (`MAIN_AISLE_Y = 450`), hành lang trên (`TOP_AISLE_Y = 55`) và các lối đi dọc (`A01, A02, B01, B02`), hỗ trợ 2 thuật toán:
    1. **Dijkstra / Graph Shortest Path (`calculateDijkstraShortestRoute`):** So sánh tổng khoảng cách quay đầu hành lang dưới (`distViaBottom`) và đi xuyên ra hành lang trên (`distViaTop`) tại từng dãy để chọn lộ trình ngắn nhất.
    2. **S-Shape Heuristic (`calculateSShapeHeuristicRoute`):** Gom điểm dừng theo dãy kệ và di chuyển xuyên dãy hình chữ S để hạn chế quay đầu trong lối hẹp.

### 3.7. Module 5: Thông báo Thời gian thực (`notification`)
- `NotificationController` & `NotificationService` đẩy sự kiện qua **SSE** (`/api/v1/notifications/stream`), lọc thông báo `blindProtected = true` khỏi `ROLE_OPERATOR` và cô lập theo `warehouseId`.

### 3.8. Module 6: Báo cáo Excel Bất đồng bộ qua RabbitMQ (`reporting`)
- `ReportJobController` tạo `ReportJob` (`QUEUED`, lưu `reportMonth`, `warehouseId`), đẩy `ReportTaskMessage` (kèm cờ `includePrices`) qua `ReportTaskProducer` vào queue `wms.report.task.queue` (có fallback đồng bộ khi broker tắt).
- `ReportTaskConsumer` gọi `ExcelStreamingWorker` (`SXSSFWorkbook`), cập nhật `COMPLETED` và xóa tệp tạm trong `finally`. Khi tải qua `GET /api/v1/reports/jobs/{id}/download`, Controller kiểm tra quyền sở hữu và sinh lại `.xlsx` on-the-fly (`ByteArrayResource`).

### 3.9. Module 7: Trợ lý Kora AI (`smartquery`)
- **Endpoint thực tế (`SmartQueryController`):** `/api/v1/smartquery/chat`, `/api/v1/smartquery/diagnose`, `/api/v1/smartquery/sanitize-sql`.
- **Nhánh Chẩn đoán (`GeminiDiagnosticService` + `WmsDiagnosticTools`):** 4 công cụ Read-Only (`getOutboundOrderDiagnosis`, `getSkuStockBreakdown`, `getIncomingPipeline`, `getWarehouseExceptions`).
- **Nhánh Text-to-SQL (`AiChatService` + `AiSqlGuard` + `SqlAstSanitizer`):** Dùng `JSqlParser 4.9` chỉ cho phép `SELECT` từ `v_stock_summary` và `v_expiring_batches`, chặn từ khóa ghi/xóa/`UNION`/bảng nhạy cảm, tự động tiêm điều kiện `warehouse_code` vào mọi `PlainSelect` (gồm CTE/subquery) theo quyền kho `WmsWarehouseAccessGuard`, ép `LIMIT` mặc định `50` (tối đa `100`).

### 3.10. Frontend: React 18 + TypeScript + Vite
- `AppRoutes.tsx`, `AppHeader.tsx` (Omni-Search `Ctrl+K`, Notification Bell), `AppSidebar.tsx`, `NotificationContext.tsx` (SSE ổn định không ngắt khi chuyển route).
- Hỗ trợ 2 chế độ quét mã: `CameraBarcodeScanner.tsx` và Hardware Scanner Wedge trên `OperatorPortalPage.tsx`.

---

## 4. SƠ ĐỒ CÁC LUỒNG NGHIỆP VỤ QUAN TRỌNG (SEQUENCE FLOWS)

### Luồng 1: Xuất kho an toàn chống Race Condition theo chiến lược FEFO

```mermaid
sequenceDiagram
    autonumber
    actor Mgr as Quản lý kho
    participant FE as React Frontend
    participant Ctrl as OrderController
    participant Svc as OutboundService
    participant LockSvc as InventoryLockService
    participant Repo as InventoryRepository
    participant DB as MySQL (wms_db)

    Mgr->>FE: Bấm cấp phát FEFO cho đơn xuất #SO-101
    FE->>Ctrl: PUT /api/v1/orders/outbound/101/allocate-fefo
    Ctrl->>Svc: allocateOutboundOrderFefo(101)
    activate Svc
    Svc->>LockSvc: reserveStock(productId, locationId, batchId, qty)
    activate LockSvc
    LockSvc->>Repo: findByProductLocationAndBatchForUpdate(...)
    Repo->>DB: SELECT * FROM wms_inventory ... FOR UPDATE
    DB-->>Repo: Khóa dòng thành công
    alt Tồn khả dụng >= Số lượng yêu cầu
        LockSvc->>DB: UPDATE wms_inventory SET reserved_qty = reserved_qty + qty
        LockSvc-->>Svc: Giữ hàng thành công
        Svc->>DB: Tạo wms_stock_reservation & wms_pick_allocation
        Svc-->>Ctrl: Cập nhật OutboundOrder -> ALLOCATED
        Ctrl-->>FE: HTTP 200 OK
    else Không đủ tồn khả dụng
        LockSvc-->>Svc: Ném BusinessException("INSUFFICIENT_STOCK")
        Svc-->>Ctrl: Rollback Transaction
        Ctrl-->>FE: HTTP 400 Bad Request
    end
    deactivate LockSvc
    deactivate Svc
```

### Luồng 2: Xuất báo cáo Excel bất đồng bộ qua RabbitMQ

```mermaid
sequenceDiagram
    autonumber
    actor User as Quản lý kho / Admin
    participant FE as ReportsRealPage
    participant Ctrl as ReportJobController
    participant Producer as ReportTaskProducer
    participant MQ as RabbitMQ (wms.report.task.queue)
    participant Consumer as ReportTaskConsumer
    participant Worker as ExcelStreamingWorker
    participant DB as MySQL (wms_report_job)

    User->>FE: Chọn mẫu báo cáo & bấm "Xuất Ngầm"
    FE->>Ctrl: POST /api/v1/reports/export
    Ctrl->>DB: Lưu ReportJob (Status: QUEUED, reportMonth, warehouseId)
    Ctrl->>Producer: pushReportTask(ReportTaskMessage + includePrices)
    Producer->>MQ: Gửi message vào wms.report.exchange
    Ctrl-->>FE: HTTP 200 OK { jobId, status: "QUEUED" }

    MQ->>Consumer: Tiêu thụ message
    Consumer->>DB: Cập nhật Status: PROCESSING
    Consumer->>Worker: generateByReportType(jobId, type, month, warehouses, includePrices)
    Worker->>DB: Truy vấn dữ liệu & xuất SXSSFWorkbook ra tệp tạm
    Consumer->>DB: Cập nhật Status: COMPLETED
    Consumer->>Worker: Xóa tệp tạm trong finally

    User->>FE: Bấm "Tải về"
    FE->>Ctrl: GET /api/v1/reports/jobs/{jobId}/download
    Ctrl->>Worker: Sinh lại tệp .xlsx on-the-fly theo quyền sở hữu & scope
    Ctrl-->>FE: ByteArrayResource (.xlsx)
```

### Luồng 3: Trợ lý Kora AI Text-to-SQL an toàn với JSqlParser 4.9

```mermaid
sequenceDiagram
    autonumber
    actor Mgr as Quản lý kho
    participant FE as SmartAssistantPage / Drawer
    participant Ctrl as SmartQueryController
    participant Svc as AiChatService
    participant Guard as WmsWarehouseAccessGuard & AiSqlGuard
    participant AST as SqlAstSanitizer (JSqlParser 4.9)
    participant DB as MySQL (v_stock_summary / v_expiring_batches)

    Mgr->>FE: Nhập câu hỏi số liệu kho
    FE->>Ctrl: POST /api/v1/smartquery/chat { message, warehouseCode }
    Ctrl->>Svc: chat(request)
    Svc->>Guard: Kiểm tra quyền kho theo JWT & chặn từ khóa cấm
    Svc->>AST: sanitizeAndValidateTables(sql, allowedViews) + enforceWarehouseScope(sql, whCode)
    Note over AST: 1. Chỉ cho phép SELECT trên v_stock_summary, v_expiring_batches<br/>2. Tiêm điều kiện warehouse_code vào CTE/subquery/JOIN<br/>3. Ép LIMIT mặc định 50 (tối đa 100)
    AST-->>Svc: Trả về safeSql
    Svc->>DB: jdbcTemplate.query(safeSql)
    DB-->>Svc: Trả về kết quả bảng
    Svc-->>Ctrl: AiChatResponse (summary + rows + sql)
    Ctrl-->>FE: Hiển thị câu trả lời & bảng số liệu (Xuất CSV)
```

---

## 5. CÂU HỎI KỸ THUẬT & FAQ HỆ THỐNG

1. **Tại sao chọn Modular Monolith thay vì Microservices?**
   - Hệ thống kho đòi hỏi **Strict ACID Consistency** trong từng giao dịch trừ/giữ tồn kho; Modular Monolith dùng chung một MySQL Transaction giúp loại bỏ rủi ro sai lệch dữ liệu phân tán mà vẫn phân chia ranh giới module rõ ràng theo gói `com.wms.module.*`.
2. **Xử lý Race Condition khi nhiều đơn xuất cùng lúc như thế nào?**
   - `InventoryLockService` & `InventoryRepository` dùng `@Lock(LockModeType.PESSIMISTIC_WRITE)` (`SELECT ... FOR UPDATE`), kết hợp `@Version` và `chk_inventory_qty`. Bài test `InventoryLockingTest` (20 luồng đồng thời) xác nhận không bao giờ âm tồn kho.
3. **Bảo vệ Text-to-SQL của Kora AI bằng cách nào?**
   - Qua 3 lớp: `WmsWarehouseAccessGuard` (kiểm soát phạm vi kho theo JWT), `AiSqlGuard` (chặn bảng nhạy cảm và từ khóa nguy hiểm) và `SqlAstSanitizer` (`JSqlParser 4.9` chỉ cho phép `SELECT` trên `v_stock_summary`/`v_expiring_batches`, tiêm `warehouse_code`, mặc định `LIMIT 50`, tối đa `100`).
4. **Vai trò của RabbitMQ trong hệ thống?**
   - Đẩy các tác vụ xuất Excel nặng khỏi luồng HTTP qua `wms.report.task.queue` để `ExcelStreamingWorker` xử lý bằng `SXSSFWorkbook` (kèm fallback đồng bộ khi RabbitMQ tắt).
5. **Làm sao đảm bảo tính bất biến của Sổ cái `wms_stock_ledger`?**
   - Thiết kế Append-Only kết hợp hai Trigger MySQL `trg_ledger_no_update` và `trg_ledger_no_delete` chặn mọi lệnh sửa/xóa; sai lệch chỉ được điều chỉnh bằng bút toán `ADJUSTMENT` mới.
6. **Vì sao dùng SSE cho thông báo thời gian thực?**
   - Thông báo kho chủ yếu là đẩy một chiều từ Server xuống Client (`/api/v1/notifications/stream`), chạy qua HTTP chuẩn và đi qua Nginx Reverse Proxy đơn giản hơn WebSocket.

---

## 6. PHẠM VI HIỆN TẠI, HẠN CHẾ & HƯỚNG PHÁT TRIỂN TƯƠNG LAI

### 6.1. Đã triển khai hoàn chỉnh
- Modular Monolith Spring Boot `3.5.0` (Java `25`), React `18.3` / TypeScript `5.5`, MySQL `8.0` (Flyway `V1`–`V4`, 31 bảng), Redis `7`, RabbitMQ `3`, Nginx Reverse Proxy.
- Đầy đủ 7 phân hệ backend + 14 feature frontend, được kiểm chứng bởi `63/63` tests Backend (`compose.test.yml`) và `155` kịch bản Live E2E (`scripts/e2e/run_all.ps1`).

### 6.2. Chưa triển khai hoàn thiện (mới chuẩn bị hạ tầng / một phần)
- **Transactional Outbox (`wms_outbox_event`):** Đã có bảng & Entity nhưng chưa có Poller/Scheduler đọc phát sự kiện.
- **Tách DataSource `ai_readonly` & OTP Redis:** Tài khoản `ai_readonly` đã tạo ở `V2`, nhưng `AiChatService` hiện dùng `JdbcTemplate` chính (bảo vệ bằng AST/Guard); `OtpService` hiện lưu OTP trong `ConcurrentHashMap` (in-memory).

### 6.3. Hướng phát triển tương lai (Đề xuất mở rộng)
- Bổ sung Outbox Poller cho `wms_outbox_event` và tách `DataSource` riêng sử dụng user `ai_readonly`.
- Chuyển `OtpService` sang Redis TTL và nghiên cứu tách các phân hệ tải cao (`reporting`, `smartquery`) thành dịch vụ độc lập khi mở rộng quy mô đa doanh nghiệp.
