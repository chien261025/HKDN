-- Đồng bộ lại ma trận phân quyền mặc định theo quy tắc nghiệp vụ WMS & Segregation of Duties (SoD)
-- 1. ROLE_ADMIN (id=1): Đầy đủ toàn bộ 20 quyền chuẩn hệ thống
INSERT INTO `wms_role_permission` (`role_id`, `permission_id`)
SELECT 1, `id` FROM `wms_permission`
ON DUPLICATE KEY UPDATE `permission_id` = VALUES(`permission_id`);

-- 2. ROLE_WAREHOUSE_MANAGER (id=2): Gỡ bỏ tuyệt đối 2 quyền quản trị cố định của Admin (USER_MANAGE=18, SECURITY_AUDIT=19)
DELETE FROM `wms_role_permission` WHERE `role_id` = 2 AND `permission_id` IN (18, 19);

-- Bổ sung đủ quyền vận hành kho & kiểm đếm cho Manager (bao gồm AUDIT_COUNT=14 để phục vụ phúc tra & kiểm thử SoD, nhưng luôn bị chặn tự duyệt)
INSERT INTO `wms_role_permission` (`role_id`, `permission_id`) VALUES
(2, 1), (2, 2), (2, 3), (2, 4),
(2, 5), (2, 6), (2, 7), (2, 8),
(2, 9), (2, 10), (2, 11),
(2, 12), (2, 13), (2, 14), (2, 15),
(2, 16), (2, 17), (2, 20)
ON DUPLICATE KEY UPDATE `permission_id` = VALUES(`permission_id`);

-- 3. ROLE_OPERATOR (id=3): Gỡ mọi quyền quản trị, lập đơn, sổ cái, duyệt kiểm kê, báo cáo và xem giá vốn
DELETE FROM `wms_role_permission` WHERE `role_id` = 3 AND `permission_id` IN (2, 6, 11, 13, 15, 16, 17, 18, 19, 20);

-- Đồng bộ đầy đủ quyền thực địa PDA thực tế cho Thủ kho: xem đơn nhập/xuất, nhận hàng, cất kệ, nhặt hàng, giao hàng, xem tồn, điều chuyển, xem & đếm kiểm kê
INSERT INTO `wms_role_permission` (`role_id`, `permission_id`) VALUES
(3, 1), (3, 3), (3, 4),
(3, 5), (3, 7), (3, 8),
(3, 9), (3, 10),
(3, 12), (3, 14)
ON DUPLICATE KEY UPDATE `permission_id` = VALUES(`permission_id`);

