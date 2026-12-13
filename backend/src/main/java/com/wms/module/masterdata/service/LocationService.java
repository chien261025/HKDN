package com.wms.module.masterdata.service;

import com.wms.module.masterdata.dto.*;
import com.wms.module.masterdata.entity.Location;

import java.util.List;

public interface LocationService {
    List<Location> getAllLocations();
    List<Location> getAllLocations(Long warehouseId);
    List<Location> getLocationsByZone(String zoneCode);
    Location getLocationByBarcode(String binBarcode);
    List<LocationOccupancyDto> getLocationOccupancy();
    Location updateLocationStatus(Long id, boolean isActive);
    Location createLocation(CreateLocationRequest request);
    BatchLocationPreviewResponse previewBatchLocations(BatchLocationRequest request);
    List<Location> createBatchLocations(BatchLocationRequest request);
    Location updateLocation(Long id, UpdateLocationRequest request);
    void deleteLocation(Long id);
    List<WarehouseStructureStatsResponse> getWarehouseStructureStats(Long warehouseId);
}
