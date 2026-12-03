package com.wms.module.masterdata.service.impl;

import com.wms.common.exception.BusinessException;
import com.wms.common.exception.ErrorCode;
import com.wms.module.inventory.repository.InventoryRepository;
import com.wms.module.inventory.repository.ProductBatchRepository;
import com.wms.module.masterdata.dto.LocationOccupancyDto;
import com.wms.module.masterdata.entity.Location;
import com.wms.module.masterdata.entity.Product;
import com.wms.module.masterdata.repository.LocationRepository;
import com.wms.module.masterdata.repository.ProductRepository;
import com.wms.module.masterdata.service.LocationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LocationServiceImpl implements LocationService {

    private final LocationRepository locationRepository;
    private final InventoryRepository inventoryRepository;
    private final ProductRepository productRepository;
    private final ProductBatchRepository productBatchRepository;
    private final com.wms.module.identity.service.WarehouseAccessService warehouseAccessService;
    private final com.wms.module.masterdata.repository.WarehouseRepository warehouseRepository;

    @Override
    public List<Location> getAllLocations() {
        return getAllLocations(null);
    }

    @Override
    public List<Location> getAllLocations(Long warehouseId) {
        if (warehouseId != null) {
            warehouseAccessService.requireWarehouseAccess(warehouseId);
            return locationRepository.findByWarehouseId(warehouseId);
        }
        var allowedOpt = warehouseAccessService.getAllowedWarehouseIds();
        List<Location> all = locationRepository.findAll();
        if (allowedOpt.isEmpty()) {
            return all;
        }
        return all.stream()
                .filter(loc -> allowedOpt.get().contains(loc.getWarehouseId()))
                .toList();
    }

    @Override
    public List<Location> getLocationsByZone(String zoneCode) {
        var allowedOpt = warehouseAccessService.getAllowedWarehouseIds();
        List<Location> zoneLocs = locationRepository.findByZoneCode(zoneCode);
        if (allowedOpt.isEmpty()) {
            return zoneLocs;
        }
        return zoneLocs.stream()
                .filter(loc -> allowedOpt.get().contains(loc.getWarehouseId()))
                .toList();
    }

    @Override
    public Location getLocationByBarcode(String binBarcode) {
        Location loc = locationRepository.findByBinBarcode(binBarcode)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy ô kệ có mã vạch: " + binBarcode));
        warehouseAccessService.requireWarehouseAccess(loc.getWarehouseId());
        return loc;
    }

    @Override
    @Transactional
    public Location updateLocationStatus(Long id, boolean isActive) {
        Location location = locationRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy ô kệ với ID: " + id));
        warehouseAccessService.requireWarehouseAccess(location.getWarehouseId());
        if (!isActive) {
            String zone = location.getZoneCode() != null ? location.getZoneCode() : "";
            String bc = location.getBinBarcode() != null ? location.getBinBarcode().toUpperCase() : "";
            if ("ZONE_QUA".equalsIgnoreCase(zone) || bc.contains("-ZQ-QUA-")) {
                throw new BusinessException(
                        ErrorCode.BAD_REQUEST,
                        String.format("Không được phép khóa bảo trì ô kệ cách ly hệ thống ZONE_QUA (%s)!", location.getBinBarcode())
                );
            }
            var binInvs = inventoryRepository.findByLocationId(id);
            int totalReserved = binInvs.stream()
                    .filter(inv -> inv.getReservedQty() != null && inv.getReservedQty() > 0)
                    .mapToInt(com.wms.module.inventory.entity.Inventory::getReservedQty)
                    .sum();
            if (totalReserved > 0) {
                throw new BusinessException(
                        ErrorCode.BAD_REQUEST,
                        String.format("Không thể khóa bảo trì ô kệ %s vì đang có %d sản phẩm được giữ cho đơn xuất kho!",
                                location.getBinBarcode(), totalReserved)
                );
            }
            int totalOnHand = binInvs.stream()
                    .filter(inv -> inv.getOnHandQty() != null && inv.getOnHandQty() > 0)
                    .mapToInt(com.wms.module.inventory.entity.Inventory::getOnHandQty)
                    .sum();
            if (totalOnHand > 0) {
                throw new BusinessException(
                        ErrorCode.BAD_REQUEST,
                        String.format("Không thể khóa bảo trì ô kệ %s vì đang chứa %d sản phẩm tồn kho! Vui lòng chuyển hàng sang ô kệ khác trước.",
                                location.getBinBarcode(), totalOnHand)
                );
            }
        }
        location.setIsActive(isActive);
        return locationRepository.save(location);
    }

    @Override
    public List<LocationOccupancyDto> getLocationOccupancy() {
        List<Location> locations = getAllLocations();
        List<com.wms.module.inventory.entity.Inventory> inventories = inventoryRepository.findAll();

        Map<Long, com.wms.module.inventory.entity.ProductBatch> batchMap = productBatchRepository.findAll().stream()
                .collect(Collectors.toMap(com.wms.module.inventory.entity.ProductBatch::getId, b -> b, (a, b) -> a));

        // Chuẩn FEFO (First-Expired, First-Out): Gom nhóm toàn bộ các lô có tồn > 0 trong cùng 1 ô kệ, ưu tiên lô cận hạn nhất lên đầu
        Map<Long, List<com.wms.module.inventory.entity.Inventory>> invsByLoc = inventories.stream()
                .filter(i -> i.getOnHandQty() != null && i.getOnHandQty() > 0)
                .sorted(Comparator.comparing(i -> {
                    com.wms.module.inventory.entity.ProductBatch b = batchMap.get(i.getBatchId());
                    return (b != null && b.getExpiryDate() != null) ? b.getExpiryDate() : LocalDate.of(2099, 1, 1);
                }))
                .collect(Collectors.groupingBy(com.wms.module.inventory.entity.Inventory::getLocationId));

        Map<Long, Product> prodMap = productRepository.findAll().stream()
                .collect(Collectors.toMap(Product::getId, p -> p, (a, b) -> a));
        Map<Long, String> warehouseCodeMap = warehouseRepository.findAll().stream()
                .collect(Collectors.toMap(
                        com.wms.module.masterdata.entity.Warehouse::getId,
                        com.wms.module.masterdata.entity.Warehouse::getCode,
                        (a, b) -> a));

        Map<Long, BigDecimal> weightByLoc = inventories.stream()
                .filter(i -> i.getOnHandQty() != null && i.getOnHandQty() > 0)
                .collect(Collectors.groupingBy(
                        com.wms.module.inventory.entity.Inventory::getLocationId,
                        Collectors.reducing(BigDecimal.ZERO, i -> {
                            Product p = prodMap.get(i.getProductId());
                            BigDecimal w = (p != null && p.getWeightKg() != null) ? p.getWeightKg() : BigDecimal.ONE;
                            return w.multiply(BigDecimal.valueOf(i.getOnHandQty()));
                        }, BigDecimal::add)
                ));

        LocalDate today = LocalDate.now();
        LocalDate thresholdDate = today.plusDays(30);

        return locations.stream().map(loc -> {
            String zoneCode = loc.getZoneCode() != null ? loc.getZoneCode() : "ZONE_A";
            String zoneName = zoneCode.contains("B")
                    ? "Kho Mát & Thực Phẩm (2°C - 8°C)"
                    : zoneCode.contains("C")
                    ? "Kho Hàng Giá Trị Cao & Điện Tử"
                    : zoneCode.contains("QUA")
                    ? "Khu Vực Cách Ly & Chờ Xử Lý"
                    : "Kho Hàng Khô & Tiêu Dùng Thường";

            List<com.wms.module.inventory.entity.Inventory> locInvs = invsByLoc.get(loc.getId());
            com.wms.module.inventory.entity.Inventory inv = (locInvs != null && !locInvs.isEmpty()) ? locInvs.get(0) : null;

            String status = "EMPTY";
            BigDecimal currentWeight = BigDecimal.ZERO;
            Long productId = null;
            Long batchId = null;
            String productName = null;
            String sku = null;
            String unit = null;
            int batchCount = 0;
            Integer qty = null;
            Integer onHandQty = 0;
            Integer reservedQty = 0;
            Integer availableQty = 0;
            Boolean isExpired = false;
            String batch = null;
            LocalDate expiry = null;

            if (inv != null) {
                batchCount = locInvs.size();
                productId = inv.getProductId();
                batchId = inv.getBatchId();
                onHandQty = locInvs.stream().mapToInt(i -> i.getOnHandQty() != null ? i.getOnHandQty() : 0).sum();
                reservedQty = locInvs.stream().mapToInt(i -> i.getReservedQty() != null ? i.getReservedQty() : 0).sum();
                availableQty = Math.max(0, onHandQty - reservedQty);
                qty = onHandQty;
                Product p = prodMap.get(productId);
                if (p != null) {
                    productName = p.getName();
                    sku = p.getSku();
                    unit = p.getUnit();
                }

                com.wms.module.inventory.entity.ProductBatch b = batchMap.get(inv.getBatchId());
                if (b != null) {
                    batch = b.getBatchNumber();
                    expiry = b.getExpiryDate();
                    if (expiry != null && (expiry.isBefore(today) || expiry.isEqual(today))) {
                        isExpired = true;
                    }
                }

                if (availableQty <= 0 && reservedQty > 0) {
                    status = "RESERVED";
                } else if (isExpired || (expiry != null && (expiry.isBefore(thresholdDate) || expiry.isEqual(thresholdDate)))) {
                    status = "EXPIRING";
                } else {
                    status = "OCCUPIED";
                }

                // Tải trọng thực tế của toàn bộ hàng hóa đang lưu trữ tại ô kệ
                BigDecimal actualWeight = weightByLoc.getOrDefault(loc.getId(), BigDecimal.ZERO);
                currentWeight = actualWeight.setScale(1, java.math.RoundingMode.HALF_UP);
            }

            Long whId = loc.getWarehouseId();
            String whCode = loc.getBinBarcode() != null && loc.getBinBarcode().contains("-")
                    ? loc.getBinBarcode().split("-")[0]
                    : (whId != null ? warehouseCodeMap.getOrDefault(whId, "WH" + whId) : "");

            return LocationOccupancyDto.builder()
                    .id(loc.getId())
                    .warehouseId(whId)
                    .warehouseCode(whCode)
                    .zone(zoneCode)
                    .zoneName(zoneName)
                    .aisle(loc.getAisle())
                    .rack(loc.getRack())
                    .shelf(loc.getShelf())
                    .binNumber(loc.getBinBarcode() != null && loc.getBinBarcode().length() >= 3
                            ? loc.getBinBarcode().substring(loc.getBinBarcode().length() - 3) : "B01")
                    .barcode(loc.getBinBarcode())
                    .maxWeight(loc.getMaxWeightKg())
                    .currentWeight(currentWeight)
                    .status(status)
                    .isActive(loc.getIsActive() != null ? loc.getIsActive() : Boolean.TRUE)
                    .productId(productId)
                    .batchId(batchId)
                    .productName(productName)
                    .sku(sku)
                    .unit(unit)
                    .batchCount(batchCount)
                    .qty(qty)
                    .onHandQty(onHandQty)
                    .reservedQty(reservedQty)
                    .availableQty(availableQty)
                    .isExpired(isExpired)
                    .batch(batch)
                    .expiry(expiry)
                    .temperature("ZONE_B".equals(zoneCode) ? "2°C - 8°C" : null)
                    .build();
        }).toList();
    }
}
