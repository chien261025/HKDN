package com.wms.module.masterdata.repository;

import com.wms.module.masterdata.entity.Location;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LocationRepository extends JpaRepository<Location, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM Location l WHERE l.id = :id")
    Optional<Location> findByIdForUpdate(@Param("id") Long id);

    Optional<Location> findByBinBarcode(String binBarcode);
    List<Location> findByZoneCode(String zoneCode);
    List<Location> findByWarehouseId(Long warehouseId);
    List<Location> findByWarehouseIdAndZoneCode(Long warehouseId, String zoneCode);
    List<Location> findByIsActiveTrue();
}
