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
    boolean existsByBinBarcode(String binBarcode);
    boolean existsByWarehouseIdAndZoneCodeAndAisleAndRackAndShelfAndBin(
            Long warehouseId, String zoneCode, String aisle, String rack, String shelf, String bin);
    List<Location> findByZoneCode(String zoneCode);
    List<Location> findByWarehouseId(Long warehouseId);
    List<Location> findByWarehouseIdAndZoneCode(Long warehouseId, String zoneCode);
    List<Location> findByIsActiveTrue();

    @Query(value = "SELECT (" +
            "(SELECT COUNT(*) FROM wms_inventory WHERE location_id = :locId) + " +
            "(SELECT COUNT(*) FROM wms_stock_ledger WHERE location_id = :locId) + " +
            "(SELECT COUNT(*) FROM wms_stock_transfer WHERE from_location_id = :locId OR to_location_id = :locId) + " +
            "(SELECT COUNT(*) FROM wms_inventory_audit_item WHERE location_id = :locId)" +
            ")", nativeQuery = true)
    long countOperationalReferences(@Param("locId") Long locId);
}
