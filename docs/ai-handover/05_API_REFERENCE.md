# 05. TÀI LIỆU HỆ THỐNG REST API (`05_API_REFERENCE.md`)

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
| 42b | `GET` | `/masterdata/locations/warehouse-stats` | Thống kê cấu trúc & sử dụng ô kệ theo kho | `?warehouseId` | `List<WarehouseStructureStatsResponse>` | Authenticated | `LocationController.getWarehouseStructureStats` | Tính phân khu, tổng ô, ô thương mại, ô đang dùng (trừ `ZONE_QUA`), tải trọng & `structureReady`. **Frontend: Có (`warehouseService`, `WarehousesManagementPage`, `DashboardPageV2`)**. |
| 42c | `POST` | `/masterdata/locations` | Tạo 1 vị trí ô kệ mới | `CreateLocationRequest` | `Location` | `ADMIN`, `WAREHOUSE_MANAGER` | `LocationController.createLocation` | Kiểm tra phạm vi kho, trùng tọa độ & trùng barcode, tải trọng > 0. **Frontend: Có (`WarehouseStructureWizardModal`)**. |
| 42d | `POST` | `/masterdata/locations/batch/preview` | Xem trước tạo hàng loạt ô kệ | `BatchLocationRequest` | `BatchLocationPreviewResponse` | `ADMIN`, `WAREHOUSE_MANAGER` | `LocationController.previewBatchLocations` | Tính tổng dãy/ô, số ô trùng, gợi ý dãy tiếp theo (`ZONE_A`/`B`/`C`, trần 500 ô). **Frontend: Có (`WarehouseStructureWizardModal`)**. |
| 42e | `POST` | `/masterdata/locations/batch` | Tạo hàng loạt ô kệ (ma trận) | `BatchLocationRequest` | `List<Location>` | `ADMIN`, `WAREHOUSE_MANAGER` | `LocationController.createBatchLocations` | Sinh tọa độ & barcode hàng loạt trong transaction; hỗ trợ `skipDuplicates`. **Frontend: Có (`WarehouseStructureWizardModal`)**. |
| 42f | `PUT` | `/masterdata/locations/{id}` | Cập nhật tải trọng / phân khu / trạng thái ô kệ | `UpdateLocationRequest` | `Location` | `ADMIN`, `WAREHOUSE_MANAGER` | `LocationController.updateLocation` | Cấm hạ tải trọng dưới hàng đang chứa; cấm đổi `ZONE_QUA` hoặc phân khu khi đã có lịch sử. **Frontend: Có (`BinDetailPanel`)**. |
| 42g | `DELETE` | `/masterdata/locations/{id}` | Xóa vị trí ô kệ chưa sử dụng | `@PathVariable id` | `String` | `ADMIN`, `WAREHOUSE_MANAGER` | `LocationController.deleteLocation` | Cấm xóa `ZONE_QUA` hoặc ô có tồn/lịch sử giao dịch (`inventory`, `ledger`, `transfer`, `audit`). **Frontend: Có (`BinDetailPanel`)**. |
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
