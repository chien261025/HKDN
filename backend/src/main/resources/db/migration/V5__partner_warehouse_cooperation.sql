CREATE TABLE wms_supplier_warehouse (
    supplier_id BIGINT NOT NULL,
    warehouse_id BIGINT NOT NULL,
    PRIMARY KEY (supplier_id, warehouse_id),
    CONSTRAINT fk_supplier_warehouse_supplier FOREIGN KEY (supplier_id) REFERENCES wms_supplier(id),
    CONSTRAINT fk_supplier_warehouse_warehouse FOREIGN KEY (warehouse_id) REFERENCES wms_warehouse(id)
);

-- Cooperation is assigned explicitly in partner management, never inferred from stock or old orders.
