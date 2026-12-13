# 06. GIAO DIỆN NGƯỜI DÙNG VÀ PHÂN QUYỀN (`06_UI_AND_ROLE_PERMISSIONS.md`)

> Tổng hợp đầy đủ **Mục 3.5 (Phân quyền người dùng)** và **Mục 3.12 (Phân tích giao diện người dùng)** dựa trên `SecurityConfig.java`, `JwtAuthenticationFilter.java`, `RbacPolicy.java`, `RbacGuard.java`, `UserServiceImpl.java`, `UserSessionServiceImpl.java`, `WarehouseAccessService.java`, `V3__seed_core_rbac.sql`, `V6__sync_rbac_matrix_rules.sql`, `App.tsx`, `AppRoutes.tsx`, `AppSidebar.tsx`, `AppHeader.tsx`, `ProtectedRoute.tsx`, `permissionUtils.ts`, `RbacMatrixModal.tsx` và toàn bộ 14 trang Frontend.

---

## PHẦN I. PHÂN QUYỀN NGƯỜI DÙNG VÀ QUẢN LÝ PHIÊN (Mục 3.5)

### 1. Các vai trò (Role) thực tế trong hệ thống

Hệ thống sử dụng đúng **3 vai trò** trong bảng `wms_role` (`V3__seed_core_rbac.sql:9-13`), chuẩn hóa qua `UserMapper.normalizeRoleName`:

| STT | Role thực tế trong DB/JWT | Nhóm đối tượng đối chiếu | Tài khoản seed mẫu (`V3`) | Phạm vi mặc định |
|---:|---|---|---|---|
| 1 | `ROLE_ADMIN` | ADMIN | `admin`, `admin1` (mật khẩu `[REDACTED]`) | Quản trị toàn hệ thống, xem tất cả kho (`Optional.empty()`) |
| 2 | `ROLE_WAREHOUSE_MANAGER` | WAREHOUSE MANAGER | `manager01` (mật khẩu `[REDACTED]`) | Quản lý điều hành tại các kho được gán (`WH01`, `WH04`) |
| 3 | `ROLE_OPERATOR` | Thủ kho / Nhân viên hiện trường | `operator01` (mật khẩu `[REDACTED]`) | Vận hành hiện trường tại các kho được gán (`WH01`) |

### 2. Ma trận 20 Permission chi tiết trong Database (`wms_permission` & `wms_role_permission`, `V3` + `V6`)

Hệ thống kết hợp mô hình **Role Ceiling + Dynamic Permission (`@rbac.has`) + Warehouse Scope + Business Rules/SoD** (`RbacPolicy.java`, `RbacGuard.java`, `V6__sync_rbac_matrix_rules.sql`):
- **Quyền cố định chỉ dành cho `ROLE_ADMIN`** (`USER_MANAGE`, `SECURITY_AUDIT`): Khóa cứng checkbox ở Ma trận, Backend từ chối gán cho vai trò khác.
- **Quyền cấm đối với `ROLE_OPERATOR`** (`USER_VIEW`, `USER_MANAGE`, `SECURITY_AUDIT`, `PO_CREATE`, `SO_CREATE`, `STOCK_LEDGER_VIEW`, `AUDIT_CREATE`, `AUDIT_APPROVE`, `REPORT_VIEW`, `PRICE_VIEW`): Khóa cứng ở UI & Backend để bảo vệ SoD, Blind Count và giá vốn.
- **Các quyền còn lại (`PO_*`, `SO_*`, `INVENTORY_*`, `AUDIT_*`, `REPORT_VIEW`, `USER_VIEW`, `PRICE_VIEW`)**: Bật/tắt động từ `POST /users/rbac/matrix`, có hiệu lực tức thì trên các JWT session đang hoạt động thông qua `JwtAuthenticationFilter` và đồng bộ Frontend qua `GET /auth/me/permissions`.

| ID | Permission Code | Module | `ROLE_ADMIN` | `ROLE_WAREHOUSE_MANAGER` (Mặc định) | `ROLE_OPERATOR` (Mặc định) | Ghi chú thực thi & Phụ thuộc |
|---:|---|---|:---:|:---:|:---:|---|
| 1 | `PO_VIEW` | `INBOUND` | ✓ *(cố định)* | ✓ *(tùy chỉnh)* | ✓ *(tùy chỉnh)* | Bảo vệ `GET /orders/inbound`; UI route `/inbound` & PDA. |
| 2 | `PO_CREATE` | `INBOUND` | ✓ *(cố định)* | ✓ *(tùy chỉnh)* | — *(khóa)* | Phụ thuộc `PO_VIEW`; bảo vệ `POST /orders/inbound`, `PUT /close`. |
| 3 | `PO_RECEIVE` | `INBOUND` | ✓ *(cố định)* | ✓ *(tùy chỉnh)* | ✓ *(tùy chỉnh)* | Phụ thuộc `PO_VIEW`; bảo vệ `PUT /orders/inbound/{id}/receive`. |
| 4 | `PO_PUTAWAY` | `INBOUND` | ✓ *(cố định)* | ✓ *(tùy chỉnh)* | ✓ *(tùy chỉnh, đã bật ở `V6`)* | Phụ thuộc `PO_VIEW`; bảo vệ `/putaway` & `/suggest-location` (Web + PDA). |
| 5 | `SO_VIEW` | `OUTBOUND` | ✓ *(cố định)* | ✓ *(tùy chỉnh)* | ✓ *(tùy chỉnh)* | Bảo vệ `GET /orders/outbound*`; UI route `/outbound` & PDA. |
| 6 | `SO_CREATE` | `OUTBOUND` | ✓ *(cố định)* | ✓ *(tùy chỉnh)* | — *(khóa)* | Phụ thuộc `SO_VIEW`; bảo vệ `POST /orders/outbound`, `/allocate-fefo`, `/cancel`. |
| 7 | `SO_PICK` | `OUTBOUND` | ✓ *(cố định)* | ✓ *(tùy chỉnh)* | ✓ *(tùy chỉnh)* | Phụ thuộc `SO_VIEW`; bảo vệ `PUT /confirm-picking` (`/start-picking`). |
| 8 | `SO_DISPATCH` | `OUTBOUND` | ✓ *(cố định)* | ✓ *(tùy chỉnh)* | ✓ *(tùy chỉnh, đã bật ở `V6`)* | Phụ thuộc `SO_VIEW`; bảo vệ `PUT /orders/outbound/{id}/dispatch`. |
| 9 | `INVENTORY_VIEW` | `INVENTORY` | ✓ *(cố định)* | ✓ *(tùy chỉnh)* | ✓ *(tùy chỉnh)* | Bảo vệ `GET /inventory`, `/closing-balances`, `/alerts/*`, `/reserve`, `/release`, `PUT /quarantine`. |
| 10 | `INVENTORY_TRANSFER` | `INVENTORY` | ✓ *(cố định)* | ✓ *(tùy chỉnh)* | ✓ *(tùy chỉnh, đã bật ở `V6`)* | Phụ thuộc `INVENTORY_VIEW`; bảo vệ `GET/POST /inventory/transfers`. |
| 11 | `STOCK_LEDGER_VIEW` | `INVENTORY` | ✓ *(cố định)* | ✓ *(tùy chỉnh)* | — *(khóa)* | Bảo vệ `GET /inventory/ledger*` (chặn Operator đọc sổ cái trực tiếp). |
| 12 | `AUDIT_VIEW` | `AUDIT` | ✓ *(cố định)* | ✓ *(tùy chỉnh)* | ✓ *(tùy chỉnh)* | Bảo vệ `GET /inventory/audit*` (vẫn che `systemQty` cho Operator - Blind Count). |
| 13 | `AUDIT_CREATE` | `AUDIT` | ✓ *(cố định)* | ✓ *(tùy chỉnh)* | — *(khóa)* | Phụ thuộc `AUDIT_VIEW`; bảo vệ `POST /audit/preview`, `POST /audit`, `PUT /cancel`. |
| 14 | `AUDIT_COUNT` | `AUDIT` | ✓ *(cố định)* | ✓ *(tùy chỉnh)* | ✓ *(tùy chỉnh)* | Phụ thuộc `AUDIT_VIEW`; bảo vệ `POST /audit/{id}/count` & `/recount` (kèm check SoD). |
| 15 | `AUDIT_APPROVE` | `AUDIT` | ✓ *(cố định)* | ✓ *(tùy chỉnh)* | — *(khóa SoD)* | Phụ thuộc `AUDIT_VIEW`; bảo vệ `PUT /audit/{id}/reconcile` (kèm check SoD `counter != approver`). |
| 16 | `REPORT_VIEW` | `REPORT` | ✓ *(cố định)* | ✓ *(tùy chỉnh)* | — *(khóa)* | Bảo vệ toàn bộ endpoint `ReportJobController` (`/reports/*`). |
| 17 | `USER_VIEW` | `IDENTITY` | ✓ *(cố định)* | ✓ *(tùy chỉnh)* | — *(khóa)* | Bảo vệ `GET /users`, `GET /users/{id}` theo phạm vi kho. |
| 18 | `USER_MANAGE` | `IDENTITY` | ✓ *(cố định)* | — *(khóa)* | — *(khóa)* | Tạo/sửa/khóa/reset mật khẩu user chỉ dành cho `ROLE_ADMIN`. |
| 19 | `SECURITY_AUDIT` | `IDENTITY` | ✓ *(cố định)* | — *(khóa)* | — *(khóa)* | Security log, audit logs, force-logout, `trusted-networks`, `GET/POST /users/rbac/matrix` chỉ cho `ROLE_ADMIN`. |
| 20 | `PRICE_VIEW` | `MASTER_DATA` | ✓ *(cố định)* | ✓ *(tùy chỉnh)* | — *(khóa)* | Che/hiện đơn giá nhập–xuất & giá vốn (`WarehouseAccessService.canViewPrices` & `canViewCostPrice`). |

> **Cơ chế đồng bộ quyền tức thì giữa Backend – Database – Frontend:**
> 1. Trên mỗi request, `JwtAuthenticationFilter` truy vấn trực tiếp `Role.getPermissions()` từ DB (có lọc qua trần `RbacPolicy.isAllowedForRole`), và mọi Controller nghiệp vụ kiểm tra qua `@PreAuthorize("... @rbac.has(authentication, '...')")`. Do đó, Admin lưu Ma trận (`POST /users/rbac/matrix`) là token hiện hữu của Manager/Operator chịu hiệu lực ngay lập tức mà không cần đợi JWT hết hạn.
> 2. Ở Frontend, `AuthTokenResponse` & endpoint `GET /auth/me/permissions` đồng bộ danh sách quyền thực tế vào `AuthSession.permissions` khi đăng nhập, chuyển trang, focus cửa sổ, định kỳ mỗi `15s` và khi gặp `403`. `ProtectedRoute.tsx`, `AppSidebar.tsx`, nút thao tác tại Web/PDA đều phản ánh theo `permissionUtils.ts` (`hasRouteAccess`, `hasPermission`, `useRbacPermissions`).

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
| 5 | Quản lý chi nhánh kho | `/warehouses` | Xem lưới/bảng mạng lưới kho, tạo/sửa kho (gồm `warehouseType`/`region`), tạo nhanh Manager, cảnh báo kho chưa có ô thương mại, chuyển sang Wizard cấu trúc kho | `ADMIN`, `WAREHOUSE_MANAGER` | `/masterdata/warehouses*`, `/locations/occupancy`, `/locations/warehouse-stats`, `/users` | `features/masterdata/pages/WarehousesManagementPage.tsx` |
| 6 | Sơ đồ mặt bằng ô kệ | `/layout` | Xem 2D Floor Plan & Rack Elevation từng Zone/dãy, Wizard thiết lập cấu trúc kho (`BATCH`/`SINGLE`), inspector lô hàng, sửa tải trọng, xóa ô trống, khóa/mở ô kệ, điều chuyển | `ADMIN`, `WAREHOUSE_MANAGER` | `/masterdata/warehouses`, `/locations*`, `/inventory/transfers` | `features/masterdata/pages/LocationLayoutPage.tsx` |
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

