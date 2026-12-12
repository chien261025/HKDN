-- =============================================================================
-- SMART WMS — SCRIPT CHUẨN BỊ BỘ DỮ LIỆU DEMO ĐỒNG BỘ (CHẠY TRÊN MÔI TRƯỜNG DEMO)
-- Chú ý:
--   1. KHÔNG chạy trên database production.
--   2. KHÔNG xóa wms_stock_ledger (do có trigger append-only trg_ledger_no_delete).
--   3. Sử dụng ngày tương đối CURDATE() để luôn hợp lệ tại thời điểm bảo vệ.
-- =============================================================================

SET NAMES utf8mb4;

-- 1. Tạo tài khoản Manager phụ trách riêng WH02 để test cách ly kho (mật khẩu copy từ manager01)
INSERT INTO `wms_user` (`username`, `password_hash`, `full_name`, `email`, `phone`, `is_active`, `must_change_password`)
SELECT 'demo_mgr_wh02', `password_hash`, 'Phạm Quản Lý Bắc Ninh', 'mgr.wh02@smartwms.vn', '0901000099', TRUE, FALSE
FROM `wms_user` WHERE `username` = 'manager01'
ON DUPLICATE KEY UPDATE `is_active` = TRUE;

INSERT IGNORE INTO `wms_user_role` (`user_id`, `role_id`)
SELECT `id`, 2 FROM `wms_user` WHERE `username` = 'demo_mgr_wh02';

INSERT IGNORE INTO `wms_user_warehouse_access` (`user_id`, `warehouse_id`, `is_primary`)
SELECT `id`, 2, TRUE FROM `wms_user` WHERE `username` = 'demo_mgr_wh02';

-- 2. Tạo 1 ô kệ bị khóa (is_active = FALSE) tại WH01 để test chặn Putaway/Transfer/Xuất
INSERT INTO `wms_location` (`warehouse_id`, `zone_code`, `aisle`, `rack`, `shelf`, `bin`, `bin_barcode`, `max_weight_kg`, `is_active`)
VALUES (1, 'ZONE_A', 'A02', 'R02', 'S02', 'B19', 'WH01-ZA-A02-R02-S02-B19', 500.00, FALSE)
ON DUPLICATE KEY UPDATE `is_active` = FALSE;

-- 3. Tạo 4 sản phẩm DEMO có quy cách & số lượng dễ nhẩm tay (100 / 50 / 20 / 10)
INSERT INTO `wms_product` (
    `sku`, `barcode`, `name`, `description`, `category_id`, `supplier_id`, `unit`,
    `length_cm`, `width_cm`, `height_cm`, `weight_kg`, `storage_condition`,
    `safety_stock`, `reorder_point`, `max_stock`, `purchase_price`, `selling_price`,
    `business_status`, `is_active`, `is_batch_managed`, `is_expiry_managed`, `shelf_life_days`, `outbound_strategy`
) VALUES
('SKU-DEMO-FEFO', '8939990000014', 'Sữa Tiệt Trùng Demo FEFO 1L', 'Sản phẩm demo thuật toán xuất kho 3 lô FEFO', 2, 1, 'Hộp',
 10.00, 8.00, 20.00, 1.00, 'COOL', 30, 50, 500, 25000.00, 35000.00, 'ACTIVE', TRUE, TRUE, TRUE, 180, 'FEFO'),
('SKU-DEMO-LOCK', '8939990000021', 'Nước Yến Demo Khóa Tồn', 'Sản phẩm demo tồn vật lý 50 nhưng khả dụng = 0', 6, 1, 'Hộp',
 15.00, 10.00, 12.00, 2.00, 'AMBIENT', 20, 40, 300, 120000.00, 160000.00, 'ACTIVE', TRUE, TRUE, TRUE, 365, 'FEFO'),
('SKU-DEMO-FIFO', '8939990000038', 'Gạo ST25 Bao 5kg Demo FIFO', 'Sản phẩm demo chiến lược xuất FIFO và Putaway chia đợt', 7, 4, 'Bao',
 40.00, 30.00, 12.00, 5.00, 'AMBIENT', 20, 40, 500, 150000.00, 190000.00, 'ACTIVE', TRUE, TRUE, FALSE, 365, 'FIFO'),
('SKU-DEMO-ZERO', '8939990000045', 'Nước Suối Demo Hết Hàng', 'Sản phẩm demo cảnh báo dưới tồn an toàn (OnHand = 0)', 6, 6, 'Thùng',
 38.00, 26.00, 22.00, 10.00, 'AMBIENT', 20, 40, 300, 70000.00, 95000.00, 'ACTIVE', TRUE, TRUE, TRUE, 365, 'FEFO')
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`), `is_active` = TRUE;

-- 4. Tạo các lô hàng tương đối theo CURDATE()
INSERT INTO `wms_product_batch` (`product_id`, `batch_number`, `manufacture_date`, `expiry_date`, `status`, `supplier_id`, `notes`)
SELECT `id`, 'LOT-FEFO-NEAR', DATE_SUB(CURDATE(), INTERVAL 170 DAY), DATE_ADD(CURDATE(), INTERVAL 10 DAY), 'ACTIVE', 1, 'Lô cận hạn nhất (+10 ngày)'
FROM `wms_product` WHERE `sku` = 'SKU-DEMO-FEFO'
ON DUPLICATE KEY UPDATE `expiry_date` = VALUES(`expiry_date`), `status` = 'ACTIVE';

INSERT INTO `wms_product_batch` (`product_id`, `batch_number`, `manufacture_date`, `expiry_date`, `status`, `supplier_id`, `notes`)
SELECT `id`, 'LOT-FEFO-MID', DATE_SUB(CURDATE(), INTERVAL 140 DAY), DATE_ADD(CURDATE(), INTERVAL 40 DAY), 'ACTIVE', 1, 'Lô trung bình (+40 ngày)'
FROM `wms_product` WHERE `sku` = 'SKU-DEMO-FEFO'
ON DUPLICATE KEY UPDATE `expiry_date` = VALUES(`expiry_date`), `status` = 'ACTIVE';

INSERT INTO `wms_product_batch` (`product_id`, `batch_number`, `manufacture_date`, `expiry_date`, `status`, `supplier_id`, `notes`)
SELECT `id`, 'LOT-FEFO-FAR', DATE_SUB(CURDATE(), INTERVAL 10 DAY), DATE_ADD(CURDATE(), INTERVAL 180 DAY), 'ACTIVE', 1, 'Lô hạn xa (+180 ngày)'
FROM `wms_product` WHERE `sku` = 'SKU-DEMO-FEFO'
ON DUPLICATE KEY UPDATE `expiry_date` = VALUES(`expiry_date`), `status` = 'ACTIVE';

INSERT INTO `wms_product_batch` (`product_id`, `batch_number`, `manufacture_date`, `expiry_date`, `status`, `supplier_id`, `notes`)
SELECT `id`, 'LOT-DEMO-ACT', DATE_SUB(CURDATE(), INTERVAL 30 DAY), DATE_ADD(CURDATE(), INTERVAL 200 DAY), 'ACTIVE', 1, 'Lô bình thường nhưng đã giữ hết chỗ'
FROM `wms_product` WHERE `sku` = 'SKU-DEMO-LOCK'
ON DUPLICATE KEY UPDATE `expiry_date` = VALUES(`expiry_date`), `status` = 'ACTIVE';

INSERT INTO `wms_product_batch` (`product_id`, `batch_number`, `manufacture_date`, `expiry_date`, `status`, `supplier_id`, `notes`)
SELECT `id`, 'LOT-DEMO-EXP', DATE_SUB(CURDATE(), INTERVAL 370 DAY), DATE_SUB(CURDATE(), INTERVAL 5 DAY), 'ACTIVE', 1, 'Lô đã quá hạn 5 ngày'
FROM `wms_product` WHERE `sku` = 'SKU-DEMO-LOCK'
ON DUPLICATE KEY UPDATE `expiry_date` = VALUES(`expiry_date`), `status` = 'ACTIVE';

INSERT INTO `wms_product_batch` (`product_id`, `batch_number`, `manufacture_date`, `expiry_date`, `status`, `supplier_id`, `notes`)
SELECT `id`, 'LOT-DEMO-QUA', DATE_SUB(CURDATE(), INTERVAL 20 DAY), DATE_ADD(CURDATE(), INTERVAL 120 DAY), 'QUARANTINE', 1, 'Lô cách ly QC sẵn sàng xuất trả RTV'
FROM `wms_product` WHERE `sku` = 'SKU-DEMO-LOCK'
ON DUPLICATE KEY UPDATE `status` = 'QUARANTINE';

INSERT INTO `wms_product_batch` (`product_id`, `batch_number`, `manufacture_date`, `expiry_date`, `status`, `supplier_id`, `notes`)
SELECT `id`, 'LOT-FIFO-OLD', DATE_SUB(CURDATE(), INTERVAL 60 DAY), NULL, 'ACTIVE', 4, 'Lô sản xuất cũ hơn cho demo FIFO'
FROM `wms_product` WHERE `sku` = 'SKU-DEMO-FIFO'
ON DUPLICATE KEY UPDATE `manufacture_date` = VALUES(`manufacture_date`), `status` = 'ACTIVE';

INSERT INTO `wms_product_batch` (`product_id`, `batch_number`, `manufacture_date`, `expiry_date`, `status`, `supplier_id`, `notes`)
SELECT `id`, 'LOT-FIFO-NEW', DATE_SUB(CURDATE(), INTERVAL 5 DAY), NULL, 'ACTIVE', 4, 'Lô mới hơn cho demo FIFO'
FROM `wms_product` WHERE `sku` = 'SKU-DEMO-FIFO'
ON DUPLICATE KEY UPDATE `manufacture_date` = VALUES(`manufacture_date`), `status` = 'ACTIVE';

-- 5. Thiết lập tồn kho chính xác tại WH01
-- 5a. 3 lô FEFO của SKU-DEMO-FEFO đặt tại ZONE_B (20, 50, 100)
INSERT INTO `wms_inventory` (`location_id`, `product_id`, `batch_id`, `on_hand_qty`, `reserved_qty`, `version`)
SELECT 9, p.`id`, b.`id`, 20, 0, 0
FROM `wms_product` p JOIN `wms_product_batch` b ON b.`product_id` = p.`id` AND b.`batch_number` = 'LOT-FEFO-NEAR'
WHERE p.`sku` = 'SKU-DEMO-FEFO'
ON DUPLICATE KEY UPDATE `on_hand_qty` = 20, `reserved_qty` = 0;

INSERT INTO `wms_inventory` (`location_id`, `product_id`, `batch_id`, `on_hand_qty`, `reserved_qty`, `version`)
SELECT 10, p.`id`, b.`id`, 50, 0, 0
FROM `wms_product` p JOIN `wms_product_batch` b ON b.`product_id` = p.`id` AND b.`batch_number` = 'LOT-FEFO-MID'
WHERE p.`sku` = 'SKU-DEMO-FEFO'
ON DUPLICATE KEY UPDATE `on_hand_qty` = 50, `reserved_qty` = 0;

INSERT INTO `wms_inventory` (`location_id`, `product_id`, `batch_id`, `on_hand_qty`, `reserved_qty`, `version`)
SELECT 11, p.`id`, b.`id`, 100, 0, 0
FROM `wms_product` p JOIN `wms_product_batch` b ON b.`product_id` = p.`id` AND b.`batch_number` = 'LOT-FEFO-FAR'
WHERE p.`sku` = 'SKU-DEMO-FEFO'
ON DUPLICATE KEY UPDATE `on_hand_qty` = 100, `reserved_qty` = 0;

-- 5b. SKU-DEMO-LOCK: OnHand = 50 nhưng Available = 0 (20 reserved, 20 expired, 10 quarantine tại ZONE_QUA)
INSERT INTO `wms_inventory` (`location_id`, `product_id`, `batch_id`, `on_hand_qty`, `reserved_qty`, `version`)
SELECT 4, p.`id`, b.`id`, 20, 20, 0
FROM `wms_product` p JOIN `wms_product_batch` b ON b.`product_id` = p.`id` AND b.`batch_number` = 'LOT-DEMO-ACT'
WHERE p.`sku` = 'SKU-DEMO-LOCK'
ON DUPLICATE KEY UPDATE `on_hand_qty` = 20, `reserved_qty` = 20;

INSERT INTO `wms_inventory` (`location_id`, `product_id`, `batch_id`, `on_hand_qty`, `reserved_qty`, `version`)
SELECT 7, p.`id`, b.`id`, 20, 0, 0
FROM `wms_product` p JOIN `wms_product_batch` b ON b.`product_id` = p.`id` AND b.`batch_number` = 'LOT-DEMO-EXP'
WHERE p.`sku` = 'SKU-DEMO-LOCK'
ON DUPLICATE KEY UPDATE `on_hand_qty` = 20, `reserved_qty` = 0;

INSERT INTO `wms_inventory` (`location_id`, `product_id`, `batch_id`, `on_hand_qty`, `reserved_qty`, `version`)
SELECT q.`id`, p.`id`, b.`id`, 10, 0, 0
FROM `wms_product` p
JOIN `wms_product_batch` b ON b.`product_id` = p.`id` AND b.`batch_number` = 'LOT-DEMO-QUA'
JOIN `wms_location` q ON q.`bin_barcode` = 'WH01-ZQ-QUA-R99-S01-B99'
WHERE p.`sku` = 'SKU-DEMO-LOCK'
ON DUPLICATE KEY UPDATE `on_hand_qty` = 10, `reserved_qty` = 0;

-- 5c. SKU-DEMO-FIFO (50 + 50 tại WH01-ZA)
INSERT INTO `wms_inventory` (`location_id`, `product_id`, `batch_id`, `on_hand_qty`, `reserved_qty`, `version`)
SELECT 1, p.`id`, b.`id`, 50, 0, 0
FROM `wms_product` p JOIN `wms_product_batch` b ON b.`product_id` = p.`id` AND b.`batch_number` = 'LOT-FIFO-OLD'
WHERE p.`sku` = 'SKU-DEMO-FIFO'
ON DUPLICATE KEY UPDATE `on_hand_qty` = 50, `reserved_qty` = 0;

INSERT INTO `wms_inventory` (`location_id`, `product_id`, `batch_id`, `on_hand_qty`, `reserved_qty`, `version`)
SELECT 3, p.`id`, b.`id`, 50, 0, 0
FROM `wms_product` p JOIN `wms_product_batch` b ON b.`product_id` = p.`id` AND b.`batch_number` = 'LOT-FIFO-NEW'
WHERE p.`sku` = 'SKU-DEMO-FIFO'
ON DUPLICATE KEY UPDATE `on_hand_qty` = 50, `reserved_qty` = 0;

-- 6. Đơn xuất giữ chỗ SO-DEMO-HOLD cho 20 hộp SKU-DEMO-LOCK (khớp reserved_qty = 20)
INSERT INTO `wms_outbound_order` (`order_code`, `warehouse_id`, `customer_name`, `status`, `created_by`, `required_date`, `notes`)
VALUES ('SO-DEMO-HOLD', 1, 'Hệ thống Siêu thị WinMart Thảo Điền', 'ALLOCATED', 2, DATE_ADD(NOW(), INTERVAL 1 DAY), 'Đơn mẫu giữ hết 20 hộp khả dụng của SKU-DEMO-LOCK')
ON DUPLICATE KEY UPDATE `status` = 'ALLOCATED';

INSERT IGNORE INTO `wms_outbound_order_item` (`outbound_order_id`, `product_id`, `requested_qty`, `allocated_qty`, `picked_qty`, `unit_price`, `status`)
SELECT o.`id`, p.`id`, 20, 20, 0, 160000.00, 'ALLOCATED'
FROM `wms_outbound_order` o, `wms_product` p
WHERE o.`order_code` = 'SO-DEMO-HOLD' AND p.`sku` = 'SKU-DEMO-LOCK';

INSERT IGNORE INTO `wms_pick_allocation` (`outbound_order_item_id`, `product_id`, `location_id`, `batch_id`, `allocated_qty`, `picked_qty`, `status`)
SELECT oi.`id`, p.`id`, 4, b.`id`, 20, 0, 'ALLOCATED'
FROM `wms_outbound_order` o
JOIN `wms_outbound_order_item` oi ON oi.`outbound_order_id` = o.`id`
JOIN `wms_product` p ON p.`id` = oi.`product_id`
JOIN `wms_product_batch` b ON b.`product_id` = p.`id` AND b.`batch_number` = 'LOT-DEMO-ACT'
WHERE o.`order_code` = 'SO-DEMO-HOLD';

INSERT IGNORE INTO `wms_stock_reservation` (`outbound_order_id`, `outbound_order_item_id`, `location_id`, `product_id`, `batch_id`, `reserved_qty`, `status`, `expires_at`)
SELECT o.`id`, oi.`id`, 4, p.`id`, b.`id`, 20, 'RESERVED', DATE_ADD(NOW(), INTERVAL 24 HOUR)
FROM `wms_outbound_order` o
JOIN `wms_outbound_order_item` oi ON oi.`outbound_order_id` = o.`id`
JOIN `wms_product` p ON p.`id` = oi.`product_id`
JOIN `wms_product_batch` b ON b.`product_id` = p.`id` AND b.`batch_number` = 'LOT-DEMO-ACT'
WHERE o.`order_code` = 'SO-DEMO-HOLD';

-- 7. Đơn nhập PO-DEMO-STAGING đang chờ Putaway (100 bao FIFO tại Staging)
INSERT INTO `wms_inbound_order` (`order_code`, `warehouse_id`, `supplier_id`, `status`, `created_by`, `expected_date`, `notes`)
VALUES ('PO-DEMO-STAGING', 1, 4, 'RECEIVED', 2, CURDATE(), 'Đơn mẫu 100 bao đã QC đạt, chờ Putaway lên kệ')
ON DUPLICATE KEY UPDATE `status` = 'RECEIVED';

INSERT IGNORE INTO `wms_inbound_order_item` (
    `inbound_order_id`, `product_id`, `product_batch_id`, `batch_number`,
    `manufacture_date`, `expiry_date`, `expected_qty`, `received_qty`, `rejected_qty`, `stocked_qty`, `over_delivery_tolerance_pct`, `unit_price`, `status`
)
SELECT i.`id`, p.`id`, b.`id`, 'LOT-FIFO-NEW', DATE_SUB(CURDATE(), INTERVAL 5 DAY), NULL, 100, 100, 0, 0, 10.00, 150000.00, 'RECEIVED'
FROM `wms_inbound_order` i, `wms_product` p, `wms_product_batch` b
WHERE i.`order_code` = 'PO-DEMO-STAGING' AND p.`sku` = 'SKU-DEMO-FIFO' AND b.`product_id` = p.`id` AND b.`batch_number` = 'LOT-FIFO-NEW';

