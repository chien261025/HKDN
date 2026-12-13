-- Bổ sung metadata Loại hình kho và Vùng miền thực tế cho bảng wms_warehouse
ALTER TABLE `wms_warehouse`
    ADD COLUMN `warehouse_type` VARCHAR(30) NOT NULL DEFAULT 'DISTRIBUTION',
    ADD COLUMN `region` VARCHAR(20) NOT NULL DEFAULT 'SOUTH';

UPDATE `wms_warehouse` SET `warehouse_type` = 'CENTRAL', `region` = 'SOUTH' WHERE `code` = 'WH01';
UPDATE `wms_warehouse` SET `warehouse_type` = 'DISTRIBUTION', `region` = 'NORTH' WHERE `code` = 'WH02';
UPDATE `wms_warehouse` SET `warehouse_type` = 'HUB', `region` = 'CENTRAL_VN' WHERE `code` = 'WH03';
UPDATE `wms_warehouse` SET `warehouse_type` = 'DISTRIBUTION', `region` = 'SOUTH' WHERE `code` = 'WH04';

