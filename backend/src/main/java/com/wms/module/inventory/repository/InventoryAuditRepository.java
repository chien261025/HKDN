package com.wms.module.inventory.repository;

import com.wms.module.inventory.entity.InventoryAudit;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface InventoryAuditRepository extends JpaRepository<InventoryAudit, Long> {
    Optional<InventoryAudit> findByAuditCode(String auditCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM InventoryAudit a WHERE a.id = :id")
    Optional<InventoryAudit> findForUpdate(@Param("id") Long id);
}
