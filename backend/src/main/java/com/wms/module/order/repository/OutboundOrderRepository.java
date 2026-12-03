package com.wms.module.order.repository;

import com.wms.module.order.entity.OutboundOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface OutboundOrderRepository extends JpaRepository<OutboundOrder, Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("SELECT o FROM OutboundOrder o WHERE o.id = :id")
    Optional<OutboundOrder> findForUpdate(@org.springframework.data.repository.query.Param("id") Long id);

    Optional<OutboundOrder> findByOrderCode(String orderCode);

    long countByWarehouseIdAndStatusIn(Long warehouseId, java.util.Collection<String> statuses);

    @org.springframework.data.jpa.repository.Query("SELECT COUNT(DISTINCT o.id) FROM OutboundOrder o JOIN o.items i WHERE i.productId = :productId AND o.status IN ('PENDING', 'ALLOCATED', 'PICKING')")
    long countOpenOrdersByProductId(@org.springframework.data.repository.query.Param("productId") Long productId);

    @org.springframework.data.jpa.repository.Query("SELECT COUNT(i) FROM OutboundOrderItem i WHERE i.productId = :productId")
    long countAnyItemsByProductId(@org.springframework.data.repository.query.Param("productId") Long productId);
}
