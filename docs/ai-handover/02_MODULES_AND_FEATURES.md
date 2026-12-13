# 02. PHÂN TÍCH TOÀN BỘ MODULE VÀ CHỨC NĂNG (`02_MODULES_AND_FEATURES.md`)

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
- **Ràng buộc & Ngoại lệ:** Bảng Admin (`DashboardPageV2.tsx`) hiển thị trực tiếp `occupiedCommercialBins / commercialActiveBins` (`ô lưu trữ thương mại`) từ `/masterdata/locations/warehouse-stats` và nhãn `Chưa thiết lập ô kệ` nếu kho chưa có ô thương mại; hiển thị banner thử lại nếu `>= 3` API lõi lỗi.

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
- **Mục đích & Đối tượng:** Quản lý mạng lưới chi nhánh kho (`WH01`–`WH04`+) và thiết lập động sơ đồ ô kệ 6 cấp (`Zone -> Aisle -> Rack -> Shelf -> Bin`) cho `ADMIN` và `WAREHOUSE_MANAGER`.
- **Màn hình:** `WarehousesManagementPage.tsx` (`/warehouses`), `LocationLayoutPage.tsx` (`/layout`: chế độ `FLOOR_PLAN` 2D & `RACK_ELEVATION` mặt cắt, `WarehouseStructureWizardModal` tạo hàng loạt/lẻ, `BinDetailPanel` sửa tải trọng & xóa ô chưa dùng).
- **Thao tác & Bộ lọc:** Tạo/sửa kho với `warehouseType` & `region` lưu DB (`V7`), tạo nhanh tài khoản quản lý, cảnh báo `Chưa thiết lập ô kệ thương mại` khi kho mới chỉ có `ZONE_QUA`, nút `Thiết lập cấu trúc kho` mở Wizard tạo ma trận (`aisleCount × racksPerAisle × shelvesPerRack × binsPerShelf`), xem trước & chống trùng tọa độ, lọc theo vùng/loại/trạng thái, xem tỷ lệ sử dụng ô lưu trữ thương mại (`occupiedCommercialBins / commercialActiveBins`, loại trừ `ZONE_QUA`), khóa/mở ô kệ (`PATCH /locations/{id}/status`), sửa tải trọng (`PUT /locations/{id}`), xóa ô chưa phát sinh giao dịch (`DELETE /locations/{id}`).
- **Controller & Service:** `WarehouseController` + `WarehouseServiceImpl`; `LocationController` + `LocationServiceImpl`.
- **Entity & Bảng:** `Warehouse` (`wms_warehouse`), `Location` (`wms_location`).
- **Quy tắc nghiệp vụ:**
  - Tạo kho mới tự động sinh ô cách ly `{code}-ZQ-QUA-R99-S01-B99` (`maxWeightKg = 5000.00`). Chỉ `ROLE_ADMIN` được tạo kho và sửa `trustedIps`; `ROLE_WAREHOUSE_MANAGER` chỉ cấu hình cấu trúc trong các kho được phân quyền; `ROLE_OPERATOR` bị chặn `403`.
  - Tạo hàng loạt hỗ trợ `ZONE_A`/`ZONE_B`/`ZONE_C` (chặn batch `ZONE_QUA`, trần `500` ô/đợt), tự sinh barcode `{code}-{ZA|ZB|ZC}-Axx-Rxx-Sxx-Bxx`, tự gợi ý `suggestedNextAisle` và hỗ trợ `skipDuplicates`.
  - Chặn ngưng hoạt động kho nếu còn tồn/giữ chỗ hoặc còn PO/SO mở.
  - Chặn khóa hoặc xóa ô `ZONE_QUA`; chặn hạ `maxWeightKg` thấp hơn trọng lượng hàng đang chứa; chặn xóa ô đang có tồn/giữ chỗ hoặc từng phát sinh `wms_stock_ledger`/`wms_stock_transfer`/`wms_inventory_audit_item`.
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
- **Thực tế:** Hoạt động đầy đủ khi có `GEMINI_API_KEY`; nếu thiếu key thì ném lỗi `400` (không có rule-based offline fallback cho chat/diagnose). Lịch sử chat lưu theo username trong `localStorage` phía client. Chi tiết đầy đủ xem tại `08_KORA_AI.md`.

