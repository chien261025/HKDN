-- Đồng bộ mặc định chuẩn phân tách nhiệm vụ (SoD) cho ROLE_WAREHOUSE_MANAGER:
-- Trưởng kho mặc định tập trung lập kế hoạch, điều phối, giám sát, báo cáo và phê duyệt (13 quyền);
-- 5 quyền thực địa hiện trường PDA (PO_RECEIVE, PO_PUTAWAY, SO_PICK, SO_DISPATCH, AUDIT_COUNT) mặc định giao cho Thủ kho (ROLE_OPERATOR).
-- Admin vẫn có thể bật/tắt lại 5 quyền này cho Trưởng kho trong Ma trận phân quyền động khi cần.
DELETE rw
FROM `wms_role_permission` rw
JOIN `wms_role` r ON rw.`role_id` = r.`id`
JOIN `wms_permission` p ON rw.`permission_id` = p.`id`
WHERE r.`name` = 'ROLE_WAREHOUSE_MANAGER'
  AND p.`code` IN ('PO_RECEIVE', 'PO_PUTAWAY', 'SO_PICK', 'SO_DISPATCH', 'AUDIT_COUNT');

