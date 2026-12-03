package com.wms.module.masterdata.service;

import com.wms.module.masterdata.dto.LocationOccupancyDto;
import com.wms.module.masterdata.entity.Location;

import java.util.List;

public interface LocationService {
    List<Location> getAllLocations();
    List<Location> getAllLocations(Long warehouseId);
    List<Location> getLocationsByZone(String zoneCode);
    Location getLocationByBarcode(String binBarcode);
    List<LocationOccupancyDto> getLocationOccupancy();
    Location updateLocationStatus(Long id, boolean isActive);
}
