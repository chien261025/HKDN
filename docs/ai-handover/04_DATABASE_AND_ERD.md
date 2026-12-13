# 04. PHÂN TÍCH CƠ SỞ DỮ LIỆU VÀ SƠ ĐỒ ERD (`04_DATABASE_AND_ERD.md`)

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
| 9 | `wms_warehouse` | Chi nhánh kho | `id` (bigint AI), `code` (varchar 20 NN), `name` (varchar 255 NN), `warehouse_type` (varchar 30 NN default `DISTRIBUTION` — **V7**), `region` (varchar 20 NN default `SOUTH` — **V7**), `address` (varchar 255), `contact_phone` (varchar 20), `trusted_ips` (varchar 255), `is_active` (tinyint(1)), `created_at`, `updated_at` | PK: `id`; UK: `code` | FK: —; IDX: `PRIMARY`, `code` | `Warehouse` (`masterdata`) |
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
- **Dữ liệu khởi tạo & di trú chuẩn (`V3`–`V8`):**
  - `V3`: `3` roles, `20` permissions (`25` bản ghi `wms_role_permission`), `4` tài khoản mẫu (`admin`, `manager01`, `operator01`, `admin1` — mật khẩu `[REDACTED]`), `4` chi nhánh kho (`WH01`–`WH04`), `7` phân quyền kho (`wms_user_warehouse_access`), `35` vị trí ô kệ (gồm 4 ô `ZONE_QUA` ở 4 kho), `1` audit log khởi tạo.
  - `V4`: `11` danh mục (`10` active), `19` đối tác (`13` `SUP-*`, `6` `CUST-*`), `20` liên kết `wms_supplier_category`, `15` sản phẩm, `19` lô hàng (`18` `ACTIVE`, `1` `QUARANTINE`), `17` dòng tồn kho tại `WH01`, `4` bút toán `INITIAL_IMPORT`, `4` PO, `5` SO, `1` transfer, `1` audit đang kiểm kê kèm `1` adjustment chờ duyệt.
  - `V6`: Đồng bộ ràng buộc RBAC `ROLE_OPERATOR` và ma trận quyền trên `wms_role_permission`.
  - `V7`: Bổ sung `warehouse_type`, `region` cho `wms_warehouse` và cập nhật dữ liệu phân loại vùng miền chuẩn cho `WH01`–`WH04`.
  - `V8`: Tách 5 quyền thực địa hiện trường (`PO_RECEIVE`, `PO_PUTAWAY`, `SO_PICK`, `SO_DISPATCH`, `AUDIT_COUNT`) khỏi mặc định của `ROLE_WAREHOUSE_MANAGER` (còn 13 quyền quản lý/phê duyệt mặc định chuẩn SoD; Admin vẫn có thể bật lại qua Ma trận).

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

