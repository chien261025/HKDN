package com.wms.module.masterdata.service.impl;

import com.wms.common.exception.BusinessException;
import com.wms.common.exception.ErrorCode;
import com.wms.module.inventory.entity.Inventory;
import com.wms.module.inventory.repository.InventoryRepository;
import com.wms.module.inventory.repository.ProductBatchRepository;
import com.wms.module.masterdata.dto.*;
import com.wms.module.masterdata.entity.Location;
import com.wms.module.masterdata.entity.Product;
import com.wms.module.masterdata.entity.Warehouse;
import com.wms.module.masterdata.repository.LocationRepository;
import com.wms.module.masterdata.repository.ProductRepository;
import com.wms.module.masterdata.service.LocationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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
                    .binNumber(loc.getBin() != null && !loc.getBin().isBlank()
                            ? loc.getBin()
                            : (loc.getBinBarcode() != null && loc.getBinBarcode().length() >= 3
                                    ? loc.getBinBarcode().substring(loc.getBinBarcode().length() - 3) : "B01"))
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

    private static final int MAX_BATCH_BINS = 500;
    private static final Set<String> VALID_ZONES = Set.of("ZONE_A", "ZONE_B", "ZONE_C", "ZONE_QUA");
    private static final Pattern TRAILING_DIGITS = Pattern.compile("(\\d+)$");

    @Override
    @Transactional
    public Location createLocation(CreateLocationRequest request) {
        warehouseAccessService.requireWarehouseAccess(request.getWarehouseId());
        Warehouse wh = warehouseRepository.findById(request.getWarehouseId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND,
                        "Không tìm thấy chi nhánh kho ID: " + request.getWarehouseId()));

        String zoneCode = normalizeZoneCode(request.getZoneCode());
        String aisle = normalizeSegment(request.getAisle(), resolveAislePrefix(zoneCode));
        String rack = normalizeSegment(request.getRack(), "R");
        String shelf = normalizeSegment(request.getShelf(), "S");
        String bin = normalizeSegment(request.getBin(), "B");
        String barcode = buildBarcode(wh.getCode(), zoneCode, aisle, rack, shelf, bin);

        if (locationRepository.existsByWarehouseIdAndZoneCodeAndAisleAndRackAndShelfAndBin(
                wh.getId(), zoneCode, aisle, rack, shelf, bin)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    String.format("Tọa độ vị trí %s/%s/%s/%s/%s đã tồn tại trong kho %s!",
                            zoneCode, aisle, rack, shelf, bin, wh.getCode()));
        }
        if (locationRepository.existsByBinBarcode(barcode)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "Mã vạch ô kệ đã tồn tại trong hệ thống: " + barcode);
        }

        Location entity = Location.builder()
                .warehouseId(wh.getId())
                .zoneCode(zoneCode)
                .aisle(aisle)
                .rack(rack)
                .shelf(shelf)
                .bin(bin)
                .binBarcode(barcode)
                .maxWeightKg(request.getMaxWeightKg())
                .isActive(request.getIsActive() == null || Boolean.TRUE.equals(request.getIsActive()))
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        try {
            return locationRepository.save(entity);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(ErrorCode.CONCURRENCY_CONFLICT,
                    "Vị trí hoặc mã vạch ô kệ vừa được tạo trùng lặp: " + barcode);
        }
    }

    @Override
    public BatchLocationPreviewResponse previewBatchLocations(BatchLocationRequest request) {
        warehouseAccessService.requireWarehouseAccess(request.getWarehouseId());
        Warehouse wh = warehouseRepository.findById(request.getWarehouseId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND,
                        "Không tìm thấy chi nhánh kho ID: " + request.getWarehouseId()));

        String zoneCode = normalizeZoneCode(request.getZoneCode());
        if ("ZONE_QUA".equals(zoneCode)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "Không hỗ trợ tạo hàng loạt trong phân khu cách ly ZONE_QUA. Vui lòng tạo ô thương mại (ZONE_A, ZONE_B, ZONE_C) hoặc dùng thêm đơn lẻ.");
        }

        int totalRequested = validateBatchCount(request);
        List<Location> existingLocs = locationRepository.findByWarehouseId(wh.getId());
        int suggestedNextAisle = computeSuggestedNextAisle(existingLocs, zoneCode);
        int startAisle = request.getStartAisleIndex() != null ? request.getStartAisleIndex() : suggestedNextAisle;
        int startRack = request.getStartRackIndex() != null ? request.getStartRackIndex() : 1;

        Set<String> existingCoordKeys = existingLocs.stream()
                .map(l -> coordKey(l.getZoneCode(), l.getAisle(), l.getRack(), l.getShelf(), l.getBin()))
                .collect(Collectors.toSet());
        Set<String> existingBarcodes = existingLocs.stream()
                .map(Location::getBinBarcode)
                .filter(Objects::nonNull)
                .map(String::toUpperCase)
                .collect(Collectors.toSet());

        String aislePrefix = resolveAislePrefix(zoneCode);
        List<String> sampleBarcodes = new ArrayList<>();
        List<String> duplicateBarcodes = new ArrayList<>();
        List<String> newBarcodes = new ArrayList<>();

        for (int a = startAisle; a < startAisle + request.getAisleCount(); a++) {
            String aisle = aislePrefix + String.format("%02d", a);
            for (int r = startRack; r < startRack + request.getRacksPerAisle(); r++) {
                String rack = "R" + String.format("%02d", r);
                for (int s = 1; s <= request.getShelvesPerRack(); s++) {
                    String shelf = "S" + String.format("%02d", s);
                    for (int b = 1; b <= request.getBinsPerShelf(); b++) {
                        String bin = "B" + String.format("%02d", b);
                        String barcode = buildBarcode(wh.getCode(), zoneCode, aisle, rack, shelf, bin);
                        String ck = coordKey(zoneCode, aisle, rack, shelf, bin);
                        boolean dup = existingCoordKeys.contains(ck)
                                || existingBarcodes.contains(barcode.toUpperCase())
                                || locationRepository.existsByBinBarcode(barcode);
                        if (dup) {
                            if (duplicateBarcodes.size() < 20) duplicateBarcodes.add(barcode);
                        } else {
                            newBarcodes.add(barcode);
                        }
                    }
                }
            }
        }

        if (!newBarcodes.isEmpty()) {
            sampleBarcodes.add(newBarcodes.get(0));
            if (newBarcodes.size() > 1) sampleBarcodes.add(newBarcodes.get(1));
            if (newBarcodes.size() > 2) sampleBarcodes.add(newBarcodes.get(newBarcodes.size() - 1));
        }

        int dupCount = totalRequested - newBarcodes.size();
        return BatchLocationPreviewResponse.builder()
                .warehouseId(wh.getId())
                .warehouseCode(wh.getCode())
                .warehouseName(wh.getName())
                .zoneCode(zoneCode)
                .zoneName(resolveZoneDisplayName(zoneCode))
                .startAisleIndex(startAisle)
                .startRackIndex(startRack)
                .suggestedNextAisle(suggestedNextAisle)
                .totalRacks(request.getAisleCount() * request.getRacksPerAisle())
                .totalRequested(totalRequested)
                .newCount(newBarcodes.size())
                .duplicateCount(dupCount)
                .maxWeightKg(request.getMaxWeightKg())
                .sampleBarcodes(sampleBarcodes)
                .duplicateBarcodes(duplicateBarcodes)
                .build();
    }

    @Override
    @Transactional
    public List<Location> createBatchLocations(BatchLocationRequest request) {
        warehouseAccessService.requireWarehouseAccess(request.getWarehouseId());
        Warehouse wh = warehouseRepository.findById(request.getWarehouseId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND,
                        "Không tìm thấy chi nhánh kho ID: " + request.getWarehouseId()));

        String zoneCode = normalizeZoneCode(request.getZoneCode());
        if ("ZONE_QUA".equals(zoneCode)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "Không hỗ trợ tạo hàng loạt trong phân khu cách ly ZONE_QUA.");
        }

        validateBatchCount(request);
        List<Location> existingLocs = locationRepository.findByWarehouseId(wh.getId());
        int suggestedNextAisle = computeSuggestedNextAisle(existingLocs, zoneCode);
        int startAisle = request.getStartAisleIndex() != null ? request.getStartAisleIndex() : suggestedNextAisle;
        int startRack = request.getStartRackIndex() != null ? request.getStartRackIndex() : 1;

        Set<String> existingCoordKeys = existingLocs.stream()
                .map(l -> coordKey(l.getZoneCode(), l.getAisle(), l.getRack(), l.getShelf(), l.getBin()))
                .collect(Collectors.toSet());
        Set<String> existingBarcodes = existingLocs.stream()
                .map(Location::getBinBarcode)
                .filter(Objects::nonNull)
                .map(String::toUpperCase)
                .collect(Collectors.toSet());

        String aislePrefix = resolveAislePrefix(zoneCode);
        List<Location> toSave = new ArrayList<>();
        List<String> duplicates = new ArrayList<>();
        Instant now = Instant.now();

        for (int a = startAisle; a < startAisle + request.getAisleCount(); a++) {
            String aisle = aislePrefix + String.format("%02d", a);
            for (int r = startRack; r < startRack + request.getRacksPerAisle(); r++) {
                String rack = "R" + String.format("%02d", r);
                for (int s = 1; s <= request.getShelvesPerRack(); s++) {
                    String shelf = "S" + String.format("%02d", s);
                    for (int b = 1; b <= request.getBinsPerShelf(); b++) {
                        String bin = "B" + String.format("%02d", b);
                        String barcode = buildBarcode(wh.getCode(), zoneCode, aisle, rack, shelf, bin);
                        String ck = coordKey(zoneCode, aisle, rack, shelf, bin);
                        boolean isDup = existingCoordKeys.contains(ck)
                                || existingBarcodes.contains(barcode.toUpperCase())
                                || locationRepository.existsByBinBarcode(barcode);
                        if (isDup) {
                            duplicates.add(barcode);
                            continue;
                        }
                        toSave.add(Location.builder()
                                .warehouseId(wh.getId())
                                .zoneCode(zoneCode)
                                .aisle(aisle)
                                .rack(rack)
                                .shelf(shelf)
                                .bin(bin)
                                .binBarcode(barcode)
                                .maxWeightKg(request.getMaxWeightKg())
                                .isActive(true)
                                .createdAt(now)
                                .updatedAt(now)
                                .build());
                    }
                }
            }
        }

        if (!duplicates.isEmpty() && !Boolean.TRUE.equals(request.getSkipDuplicates())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    String.format("Phát hiện %d vị trí bị trùng tọa độ/mã vạch (VD: %s). Vui lòng tăng số lối đi bắt đầu hoặc chọn bỏ qua ô trùng!",
                            duplicates.size(), duplicates.get(0)));
        }

        if (toSave.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Không có ô kệ mới nào được tạo vì toàn bộ tọa độ đã tồn tại.");
        }

        try {
            List<Location> saved = locationRepository.saveAll(toSave);
            log.info("Da tao hang loat {} o ke moi cho kho {} ({})", saved.size(), wh.getCode(), zoneCode);
            return saved;
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(ErrorCode.CONCURRENCY_CONFLICT,
                    "Xung đột dữ liệu khi tạo hàng loạt ô kệ (có thao tác đồng thời tạo trùng vị trí). Vui lòng tải lại và thử lại!");
        }
    }

    @Override
    @Transactional
    public Location updateLocation(Long id, UpdateLocationRequest request) {
        Location location = locationRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy ô kệ với ID: " + id));
        warehouseAccessService.requireWarehouseAccess(location.getWarehouseId());

        if (request.getMaxWeightKg() != null) {
            BigDecimal currentWeight = computeCurrentWeightKg(id);
            if (request.getMaxWeightKg().compareTo(currentWeight) < 0) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        String.format("Không thể giảm tải trọng tối đa xuống %.1f kg vì ô kệ %s đang chứa %.1f kg hàng hóa!",
                                request.getMaxWeightKg(), location.getBinBarcode(), currentWeight));
            }
            location.setMaxWeightKg(request.getMaxWeightKg());
        }

        if (request.getZoneCode() != null && !request.getZoneCode().isBlank()) {
            String nextZone = normalizeZoneCode(request.getZoneCode());
            if (!nextZone.equalsIgnoreCase(location.getZoneCode())) {
                if (isProtectedQuarantine(location) || "ZONE_QUA".equals(nextZone)) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST,
                            "Không được phép chuyển đổi qua lại phân khu cách ly ZONE_QUA!");
                }
                long refs = locationRepository.countOperationalReferences(id);
                if (refs > 0) {
                    // Nếu đang chứa tồn kho, kiểm tra điều kiện bảo quản và chặn đổi zone làm sai mã vạch truy vết
                    var binInvs = inventoryRepository.findByLocationId(id);
                    for (Inventory inv : binInvs) {
                        if (inv.getOnHandQty() != null && inv.getOnHandQty() > 0) {
                            Product p = productRepository.findById(inv.getProductId()).orElse(null);
                            if (p != null) {
                                com.wms.common.util.StorageConditionUtil.validateBinCompatibility(
                                        p.getName(), p.getSku(), p.getStorageCondition(), nextZone, location.getBinBarcode());
                            }
                        }
                    }
                    throw new BusinessException(ErrorCode.BAD_REQUEST,
                            String.format("Không thể đổi phân khu của ô kệ %s vì đã phát sinh tồn kho hoặc lịch sử giao dịch truy vết!",
                                    location.getBinBarcode()));
                }
                Warehouse wh = warehouseRepository.findById(location.getWarehouseId())
                        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy kho hàng"));
                String nextBarcode = buildBarcode(wh.getCode(), nextZone, location.getAisle(), location.getRack(), location.getShelf(), location.getBin());
                if (locationRepository.existsByWarehouseIdAndZoneCodeAndAisleAndRackAndShelfAndBin(
                        wh.getId(), nextZone, location.getAisle(), location.getRack(), location.getShelf(), location.getBin())
                        || locationRepository.existsByBinBarcode(nextBarcode)) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST,
                            "Tọa độ hoặc mã vạch mới (" + nextBarcode + ") đã tồn tại!");
                }
                location.setZoneCode(nextZone);
                location.setBinBarcode(nextBarcode);
            }
        }

        if (request.getIsActive() != null && !Objects.equals(request.getIsActive(), location.getIsActive())) {
            updateLocationStatus(id, request.getIsActive());
        }

        location.setUpdatedAt(Instant.now());
        return locationRepository.save(location);
    }

    @Override
    @Transactional
    public void deleteLocation(Long id) {
        Location location = locationRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy ô kệ với ID: " + id));
        warehouseAccessService.requireWarehouseAccess(location.getWarehouseId());

        if (isProtectedQuarantine(location)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    String.format("Không được phép xóa ô kệ cách ly hệ thống ZONE_QUA (%s)!", location.getBinBarcode()));
        }

        long refs = locationRepository.countOperationalReferences(id);
        if (refs > 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    String.format("Không thể xóa ô kệ %s vì đã phát sinh tồn kho, sổ cái hoặc lịch sử kiểm kê/điều chuyển. Vui lòng dùng tính năng Khóa Bảo Trì!",
                            location.getBinBarcode()));
        }
        locationRepository.delete(location);
    }

    @Override
    public List<WarehouseStructureStatsResponse> getWarehouseStructureStats(Long warehouseId) {
        List<Warehouse> warehouses;
        if (warehouseId != null) {
            warehouseAccessService.requireWarehouseAccess(warehouseId);
            warehouses = List.of(warehouseRepository.findById(warehouseId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy kho hàng ID: " + warehouseId)));
        } else {
            var allowedOpt = warehouseAccessService.getAllowedWarehouseIds();
            warehouses = warehouseRepository.findAll().stream()
                    .filter(w -> allowedOpt.isEmpty() || allowedOpt.get().contains(w.getId()))
                    .toList();
        }

        List<Location> allLocations = locationRepository.findAll();
        List<Inventory> allInventories = inventoryRepository.findAll();
        Map<Long, Product> prodMap = productRepository.findAll().stream()
                .collect(Collectors.toMap(Product::getId, p -> p, (a, b) -> a));

        Map<Long, Integer> onHandByLoc = new HashMap<>();
        Map<Long, BigDecimal> weightByLoc = new HashMap<>();
        for (Inventory inv : allInventories) {
            int qty = inv.getOnHandQty() != null ? inv.getOnHandQty() : 0;
            if (qty <= 0) continue;
            onHandByLoc.merge(inv.getLocationId(), qty, Integer::sum);
            Product p = prodMap.get(inv.getProductId());
            BigDecimal unitW = (p != null && p.getWeightKg() != null) ? p.getWeightKg() : BigDecimal.ONE;
            weightByLoc.merge(inv.getLocationId(), unitW.multiply(BigDecimal.valueOf(qty)), BigDecimal::add);
        }

        Map<Long, List<Location>> locsByWh = allLocations.stream()
                .collect(Collectors.groupingBy(Location::getWarehouseId));

        return warehouses.stream().map(wh -> {
            List<Location> whLocs = locsByWh.getOrDefault(wh.getId(), Collections.emptyList());
            List<String> zones = whLocs.stream()
                    .map(l -> l.getZoneCode() != null ? l.getZoneCode() : "ZONE_A")
                    .distinct()
                    .sorted()
                    .toList();

            int totalBins = whLocs.size();
            int quarantineBins = 0;
            int commercialTotal = 0;
            int commercialActive = 0;
            int occupiedCommercial = 0;
            int inactiveBins = 0;
            BigDecimal currentStoredWeight = BigDecimal.ZERO;
            BigDecimal totalCommercialWeightCap = BigDecimal.ZERO;

            for (Location loc : whLocs) {
                boolean active = !Boolean.FALSE.equals(loc.getIsActive());
                if (!active) inactiveBins++;

                boolean isQua = isProtectedQuarantine(loc);
                if (isQua) {
                    quarantineBins++;
                    continue;
                }

                commercialTotal++;
                if (active) {
                    commercialActive++;
                    if (loc.getMaxWeightKg() != null) {
                        totalCommercialWeightCap = totalCommercialWeightCap.add(loc.getMaxWeightKg());
                    }
                    int qty = onHandByLoc.getOrDefault(loc.getId(), 0);
                    if (qty > 0) {
                        occupiedCommercial++;
                    }
                    currentStoredWeight = currentStoredWeight.add(weightByLoc.getOrDefault(loc.getId(), BigDecimal.ZERO));
                }
            }

            int emptyCommercial = Math.max(0, commercialActive - occupiedCommercial);
            double utilization = commercialActive > 0
                    ? Math.round((occupiedCommercial * 1000.0) / commercialActive) / 10.0
                    : 0.0;
            double weightUtil = totalCommercialWeightCap.compareTo(BigDecimal.ZERO) > 0
                    ? currentStoredWeight.multiply(BigDecimal.valueOf(100))
                        .divide(totalCommercialWeightCap, 1, RoundingMode.HALF_UP)
                        .doubleValue()
                    : 0.0;

            return WarehouseStructureStatsResponse.builder()
                    .warehouseId(wh.getId())
                    .warehouseCode(wh.getCode())
                    .warehouseName(wh.getName())
                    .warehouseType(wh.getWarehouseType() != null ? wh.getWarehouseType() : "DISTRIBUTION")
                    .region(wh.getRegion() != null ? wh.getRegion() : "SOUTH")
                    .isActive(!Boolean.FALSE.equals(wh.getIsActive()))
                    .structureReady(commercialActive > 0)
                    .totalZones(zones.size())
                    .zonesList(zones)
                    .totalBins(totalBins)
                    .quarantineBins(quarantineBins)
                    .commercialTotalBins(commercialTotal)
                    .commercialActiveBins(commercialActive)
                    .occupiedCommercialBins(occupiedCommercial)
                    .emptyCommercialBins(emptyCommercial)
                    .inactiveBins(inactiveBins)
                    .utilizationRatePct(utilization)
                    .currentStoredWeightKg(currentStoredWeight.setScale(1, RoundingMode.HALF_UP))
                    .totalCommercialWeightCapacityKg(totalCommercialWeightCap.setScale(1, RoundingMode.HALF_UP))
                    .weightUtilizationPct(weightUtil)
                    .build();
        }).toList();
    }

    private BigDecimal computeCurrentWeightKg(Long locationId) {
        List<Inventory> binInvs = inventoryRepository.findByLocationId(locationId);
        BigDecimal total = BigDecimal.ZERO;
        for (Inventory inv : binInvs) {
            int qty = inv.getOnHandQty() != null ? inv.getOnHandQty() : 0;
            if (qty <= 0) continue;
            Product p = productRepository.findById(inv.getProductId()).orElse(null);
            BigDecimal w = (p != null && p.getWeightKg() != null) ? p.getWeightKg() : BigDecimal.ONE;
            total = total.add(w.multiply(BigDecimal.valueOf(qty)));
        }
        return total;
    }

    private boolean isProtectedQuarantine(Location loc) {
        String zone = loc.getZoneCode() != null ? loc.getZoneCode() : "";
        String bc = loc.getBinBarcode() != null ? loc.getBinBarcode().toUpperCase() : "";
        return "ZONE_QUA".equalsIgnoreCase(zone) || bc.contains("-ZQ-QUA-");
    }

    private int validateBatchCount(BatchLocationRequest request) {
        int total = request.getAisleCount()
                * request.getRacksPerAisle()
                * request.getShelvesPerRack()
                * request.getBinsPerShelf();
        if (total <= 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Số lượng ô kệ tạo mới phải lớn hơn 0!");
        }
        if (total > MAX_BATCH_BINS) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    String.format("Số lượng ô kệ tạo hàng loạt vượt quá giới hạn cho phép (%d > %d ô/lần). Vui lòng chia thành nhiều đợt!",
                            total, MAX_BATCH_BINS));
        }
        return total;
    }

    private int computeSuggestedNextAisle(List<Location> existingLocs, String zoneCode) {
        int maxIdx = 0;
        for (Location l : existingLocs) {
            if (!zoneCode.equalsIgnoreCase(l.getZoneCode())) continue;
            if (l.getAisle() == null) continue;
            Matcher m = TRAILING_DIGITS.matcher(l.getAisle().trim());
            if (m.find()) {
                try {
                    int n = Integer.parseInt(m.group(1));
                    if (n > maxIdx) maxIdx = n;
                } catch (NumberFormatException ignored) {}
            }
        }
        return Math.min(99, maxIdx + 1);
    }

    private String normalizeZoneCode(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Mã phân khu không được để trống!");
        }
        String norm = raw.trim().toUpperCase();
        if (!VALID_ZONES.contains(norm)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "Mã phân khu không hợp lệ: '" + raw + "'. Hệ thống chỉ hỗ trợ: ZONE_A, ZONE_B, ZONE_C, ZONE_QUA.");
        }
        return norm;
    }

    private String resolveZoneShortCode(String zoneCode) {
        return switch (zoneCode) {
            case "ZONE_B" -> "ZB";
            case "ZONE_C" -> "ZC";
            case "ZONE_QUA" -> "ZQ";
            default -> "ZA";
        };
    }

    private String resolveAislePrefix(String zoneCode) {
        return switch (zoneCode) {
            case "ZONE_B" -> "B";
            case "ZONE_C" -> "C";
            case "ZONE_QUA" -> "Q";
            default -> "A";
        };
    }

    private String resolveZoneDisplayName(String zoneCode) {
        return switch (zoneCode) {
            case "ZONE_B" -> "Kho Mát & Thực Phẩm (2°C - 8°C)";
            case "ZONE_C" -> "Khu Hàng Giá Trị Cao & An Ninh";
            case "ZONE_QUA" -> "Khu Cách Ly & Chờ Xử Lý";
            default -> "Khu Hàng Thường & Tiêu Dùng";
        };
    }

    private String normalizeSegment(String raw, String fallbackPrefix) {
        String val = raw == null ? "" : raw.trim().toUpperCase();
        if (val.matches("^\\d+$")) {
            int n = Integer.parseInt(val);
            return fallbackPrefix + String.format("%02d", n);
        }
        if (val.matches("^[A-Z]+\\d$")) {
            return val.substring(0, val.length() - 1) + "0" + val.charAt(val.length() - 1);
        }
        return val;
    }

    private String buildBarcode(String whCode, String zoneCode, String aisle, String rack, String shelf, String bin) {
        String code = whCode != null ? whCode.trim().toUpperCase() : "WH01";
        String zShort = resolveZoneShortCode(zoneCode);
        String bc = String.format("%s-%s-%s-%s-%s-%s", code, zShort, aisle, rack, shelf, bin);
        if (bc.length() > 50) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Mã vạch ô kệ vượt quá 50 ký tự: " + bc);
        }
        return bc;
    }

    private String coordKey(String zone, String aisle, String rack, String shelf, String bin) {
        return (zone + "|" + aisle + "|" + rack + "|" + shelf + "|" + bin).toUpperCase();
    }
}
