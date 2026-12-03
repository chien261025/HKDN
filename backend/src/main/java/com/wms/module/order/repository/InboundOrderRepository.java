package com.wms.module.order.repository;

import com.wms.module.order.entity.InboundOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface InboundOrderRepository extends JpaRepository<InboundOrder, Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select o from InboundOrder o where o.id = :id")
    Optional<InboundOrder> findForUpdate(@org.springframework.data.repository.query.Param("id") Long id);
    Optional<InboundOrder> findByOrderCode(String orderCode);
    java.util.List<InboundOrder> findByWarehouseIdOrderByCreatedAtDesc(Long warehouseId);
    java.util.List<InboundOrder> findAllByOrderByCreatedAtDesc();

    long countByWarehouseIdAndStatusIn(Long warehouseId, java.util.Collection<String> statuses);

    @org.springframework.data.jpa.repository.Query("SELECT COUNT(o) FROM InboundOrder o WHERE o.supplierId = :supplierId AND o.status IN ('PENDING', 'RECEIVED', 'PARTIALLY_STOCKED')")
    long countOpenOrdersBySupplierId(@org.springframework.data.repository.query.Param("supplierId") Long supplierId);

    @org.springframework.data.jpa.repository.Query("SELECT COUNT(DISTINCT o.id) FROM InboundOrder o JOIN o.items i WHERE i.productId = :productId AND o.status IN ('PENDING', 'RECEIVED', 'PARTIALLY_STOCKED')")
    long countOpenOrdersByProductId(@org.springframework.data.repository.query.Param("productId") Long productId);

    @org.springframework.data.jpa.repository.Query("SELECT COUNT(i) FROM InboundOrderItem i WHERE i.productId = :productId")
    long countAnyItemsByProductId(@org.springframework.data.repository.query.Param("productId") Long productId);
}
