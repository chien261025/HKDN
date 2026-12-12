# 01. CÔNG NGHỆ, KIẾN TRÚC VÀ CẤU TRÚC MÃ NGUỒN (`01_TECH_STACK_AND_ARCHITECTURE.md`)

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

