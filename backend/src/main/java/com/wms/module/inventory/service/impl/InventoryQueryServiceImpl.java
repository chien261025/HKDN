package com.wms.module.inventory.service.impl;

import com.wms.common.exception.BusinessException;
import com.wms.common.exception.ErrorCode;
import com.wms.module.identity.entity.User;
import com.wms.module.identity.repository.UserRepository;
import com.wms.module.inventory.dto.response.ExpiringBatchAlertResponse;
import com.wms.module.inventory.dto.response.InventoryBalanceResponse;
import com.wms.module.inventory.dto.response.SafetyStockAlertResponse;
import com.wms.module.inventory.dto.response.SlowMovingStockAlertResponse;
import com.wms.module.inventory.dto.response.StockLedgerResponse;
import com.wms.module.inventory.entity.Inventory;
import com.wms.module.inventory.entity.ProductBatch;
import com.wms.module.inventory.entity.StockLedger;
import com.wms.module.inventory.repository.InventoryRepository;
import com.wms.module.inventory.repository.ProductBatchRepository;
import com.wms.module.inventory.repository.StockLedgerRepository;
import com.wms.module.inventory.service.InventoryQueryService;
import com.wms.module.masterdata.entity.Category;
import com.wms.module.masterdata.entity.Location;
import com.wms.module.masterdata.entity.Product;
import com.wms.module.masterdata.entity.Warehouse;
import com.wms.module.masterdata.repository.CategoryRepository;
import com.wms.module.masterdata.repository.LocationRepository;
import com.wms.module.masterdata.repository.ProductRepository;
import com.wms.module.masterdata.repository.WarehouseRepository;
import com.wms.module.order.dto.response.OutboundStockResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InventoryQueryServiceImpl implements InventoryQueryService {

    private final InventoryRepository inventoryRepository;
    private final StockLedgerRepository stockLedgerRepository;
    private final ProductRepository productRepository;
    private final LocationRepository locationRepository;
    private final ProductBatchRepository productBatchRepository;
    private final CategoryRepository categoryRepository;
    private final WarehouseRepository warehouseRepository;
    private final UserRepository userRepository;
    private final com.wms.module.inventory.service.WarehouseStockService warehouseStockService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.wms.module.identity.service.WarehouseAccessService warehouseAccessService;

    @Override
    @Transactional(readOnly = true)
    public List<OutboundStockResponse> getClosingBalances(Long warehouseId) {
        if (warehouseId != null && warehouseAccessService != null) {
            warehouseAccessService.requireWarehouseAccess(warehouseId);
        }
        return warehouseStockService.getClosingBalances(warehouseId, true);
    }

    @Override
    @Transactional(readOnly = true)
    public List<InventoryBalanceResponse> getAllBalances(Long warehouseId) {
        if (warehouseId != null && warehouseAccessService != null) {
            warehouseAccessService.requireWarehouseAccess(warehouseId);
        }
        Optional<Set<Long>> allowedOpt = (warehouseId == null && warehouseAccessService != null)
                ? warehouseAccessService.getAllowedWarehouseIds()
                : Optional.empty();
        if (allowedOpt.isPresent() && allowedOpt.get().isEmpty()) {
            return Collections.emptyList();
        }

        List<Inventory> allInventory = inventoryRepository.findAll();
        if (allInventory.isEmpty()) {
            return Collections.emptyList();
        }

        Map<Long, Product> productMap = productRepository.findAll().stream()
                .collect(Collectors.toMap(Product::getId, p -> p, (a, b) -> a));
        Map<Long, Location> locationMap = locationRepository.findAll().stream()
                .collect(Collectors.toMap(Location::getId, l -> l, (a, b) -> a));
        Map<Long, ProductBatch> batchMap = productBatchRepository.findAll().stream()
                .collect(Collectors.toMap(ProductBatch::getId, b -> b, (a, b) -> a));
        Map<Long, Category> categoryMap = categoryRepository.findAll().stream()
                .collect(Collectors.toMap(Category::getId, c -> c, (a, b) -> a));
        Map<Long, Warehouse> warehouseMap = warehouseRepository.findAll().stream()
                .collect(Collectors.toMap(Warehouse::getId, w -> w, (a, b) -> a));

        LocalDate soonThreshold = LocalDate.now().plusDays(30);

        return allInventory.stream()
                .filter(inv -> {
                    if (!productMap.containsKey(inv.getProductId()) || productMap.get(inv.getProductId()).getDeletedAt() != null) {
                        return false;
                    }
                    Location loc = locationMap.get(inv.getLocationId());
                    if (loc == null) return false;
                    Long whId = loc.getWarehouseId() != null ? loc.getWarehouseId() : 1L;
                    if (warehouseId != null && !warehouseId.equals(whId)) {
                        return false;
                    }
                    return allowedOpt.isEmpty() || allowedOpt.get().contains(whId);
                })
                .map(inv -> {
            Product prod = productMap.get(inv.getProductId());
            Location loc = locationMap.get(inv.getLocationId());
            ProductBatch batch = batchMap.get(inv.getBatchId());
            Category cat = (prod != null && prod.getCategoryId() != null) ? categoryMap.get(prod.getCategoryId()) : null;

            LocalDate today = LocalDate.now();
            boolean isExpiringSoon = false;
            boolean isExpired = false;
            String expiryStatus = "NO_EXPIRY";
            Long daysRemaining = null;
            LocalDate expDate = null;
            LocalDate mfgDate = null;
            String batchNum = "BATCH-" + inv.getBatchId();

            boolean isQuarantined = (batch != null && batch.getStatus() != null && !"ACTIVE".equalsIgnoreCase(batch.getStatus()));
            boolean isLocationActive = (loc != null && Boolean.TRUE.equals(loc.getIsActive()));
            boolean isQuarantineZone = (loc != null && loc.getZoneCode() != null && loc.getZoneCode().toUpperCase(Locale.ROOT).contains("QUA"));

            if (batch != null) {
                batchNum = batch.getBatchNumber();
                expDate = batch.getExpiryDate();
                mfgDate = batch.getManufactureDate();
                if (expDate != null) {
                    daysRemaining = java.time.temporal.ChronoUnit.DAYS.between(today, expDate);
                    if (expDate.isBefore(today)) {
                        isExpired = true;
                        expiryStatus = "EXPIRED";
                    } else if (!expDate.isAfter(soonThreshold)) {
                        isExpiringSoon = true;
                        expiryStatus = "EXPIRING_SOON";
                    } else {
                        expiryStatus = "VALID";
                    }
                }
            }

            int onHand = inv.getOnHandQty() != null ? inv.getOnHandQty() : 0;
            int reserved = inv.getReservedQty() != null ? inv.getReservedQty() : 0;
            int unavailable = 0;
            int available = 0;

            if (isExpired || isQuarantined || !isLocationActive || isQuarantineZone) {
                // Khi lô quá hạn, cách ly/thu hồi, ZONE_QUA hoặc kệ ngưng hoạt động:
                // Toàn bộ tồn vật lý bị phong tỏa thương mại -> Khả dụng (ATP) bắt buộc = 0
                unavailable = onHand;
                available = 0;
            } else {
                available = Math.max(0, onHand - reserved);
            }

            Long whId = loc != null && loc.getWarehouseId() != null ? loc.getWarehouseId() : 1L;
            Warehouse wh = warehouseMap.get(whId);
            String whName = wh != null ? wh.getName() : (whId != null ? "Kho #" + whId : "N/A");

            return InventoryBalanceResponse.builder()
                    .id(inv.getId())
                    .productId(inv.getProductId())
                    .warehouseId(whId)
                    .warehouseName(whName)
                    .sku(prod != null ? prod.getSku() : "SKU-" + inv.getProductId())
                    .barcode(prod != null ? prod.getBarcode() : "")
                    .productName(prod != null ? prod.getName() : "Sản Phẩm #" + inv.getProductId())
                    .categoryName(cat != null ? cat.getName() : "Chưa phân loại")
                    .unit(prod != null && prod.getUnit() != null ? prod.getUnit() : "")
                    .storageCondition(prod != null && prod.getStorageCondition() != null ? prod.getStorageCondition() : "AMBIENT")
                    .locationId(inv.getLocationId())
                    .locationBarcode(loc != null ? loc.getBinBarcode() : "LOC-" + inv.getLocationId())
                    .zoneCode(loc != null ? loc.getZoneCode() : "")
                    .aisle(loc != null ? loc.getAisle() : "")
                    .rack(loc != null ? loc.getRack() : "")
                    .shelf(loc != null ? loc.getShelf() : "")
                    .bin(loc != null ? loc.getBin() : "")
                    .batchId(inv.getBatchId())
                    .batchNumber(batchNum)
                    .batchStatus(batch != null && batch.getStatus() != null ? batch.getStatus() : "ACTIVE")
                    .quarantineReason(batch != null ? batch.getNotes() : null)
                    .manufactureDate(mfgDate)
                    .expiryDate(expDate)
                    .isExpiringSoon(isExpiringSoon)
                    .isExpired(isExpired)
                    .expiryStatus(expiryStatus)
                    .daysRemaining(daysRemaining)
                    .onHandQty(onHand)
                    .reservedQty(reserved)
                    .unavailableQty(unavailable)
                    .availableQty(available)
                    .lastUpdatedAt(inv.getLastUpdatedAt())
                    .build();
        }).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<StockLedgerResponse> getRecentLedgers(int limit) {
        return getTargetedLedgers(null, null, null, null, null, limit);
    }

    @Override
    @Transactional(readOnly = true)
    public List<StockLedgerResponse> getTargetedLedgers(Long warehouseId, Long productId, Long locationId, Long batchId, String transactionType, int limit) {
        if (warehouseId != null && warehouseAccessService != null) {
            warehouseAccessService.requireWarehouseAccess(warehouseId);
        }
        Optional<Set<Long>> allowedOpt = (warehouseId == null && warehouseAccessService != null)
                ? warehouseAccessService.getAllowedWarehouseIds()
                : Optional.empty();
        if (allowedOpt.isPresent() && allowedOpt.get().isEmpty()) {
            return Collections.emptyList();
        }

        List<StockLedger> ledgers;
        if (productId != null || locationId != null || batchId != null || transactionType != null
                || warehouseId != null || allowedOpt.isPresent()) {
            ledgers = stockLedgerRepository.findTargetedLedgers(productId, locationId, batchId, transactionType);
        } else {
            ledgers = stockLedgerRepository.findTop50ByOrderByCreatedAtDesc();
        }

        if (ledgers.isEmpty()) {
            return Collections.emptyList();
        }

        Map<Long, Product> productMap = productRepository.findAll().stream()
                .collect(Collectors.toMap(Product::getId, p -> p, (a, b) -> a));
        Map<Long, Location> locationMap = locationRepository.findAll().stream()
                .collect(Collectors.toMap(Location::getId, l -> l, (a, b) -> a));
        Map<Long, ProductBatch> batchMap = productBatchRepository.findAll().stream()
                .collect(Collectors.toMap(ProductBatch::getId, b -> b, (a, b) -> a));
        Map<Long, User> userMap = userRepository.findAll().stream()
                .collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));

        return ledgers.stream()
                .filter(l -> {
                    Location loc = locationMap.get(l.getLocationId());
                    if (loc == null) return warehouseId == null && allowedOpt.isEmpty();
                    Long whId = loc.getWarehouseId() != null ? loc.getWarehouseId() : 1L;
                    if (warehouseId != null && !warehouseId.equals(whId)) {
                        return false;
                    }
                    return allowedOpt.isEmpty() || allowedOpt.get().contains(whId);
                })
                .limit(limit > 0 ? limit : 100)
                .map(l -> mapToLedgerResponse(l, productMap, locationMap, batchMap, userMap))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<StockLedgerResponse> getLedgersByReferenceCode(String referenceCode) {
        Optional<Set<Long>> allowedOpt = warehouseAccessService != null
                ? warehouseAccessService.getAllowedWarehouseIds()
                : Optional.empty();
        if (allowedOpt.isPresent() && allowedOpt.get().isEmpty()) {
            return Collections.emptyList();
        }

        List<StockLedger> ledgers = stockLedgerRepository.findByReferenceCodeOrderByCreatedAtDesc(referenceCode);
        if (ledgers.isEmpty()) return Collections.emptyList();

        Map<Long, Product> productMap = productRepository.findAll().stream()
                .collect(Collectors.toMap(Product::getId, p -> p, (a, b) -> a));
        Map<Long, Location> locationMap = locationRepository.findAll().stream()
                .collect(Collectors.toMap(Location::getId, l -> l, (a, b) -> a));
        Map<Long, ProductBatch> batchMap = productBatchRepository.findAll().stream()
                .collect(Collectors.toMap(ProductBatch::getId, b -> b, (a, b) -> a));
        Map<Long, User> userMap = userRepository.findAll().stream()
                .collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));

        return ledgers.stream()
                .filter(l -> {
                    if (allowedOpt.isEmpty()) return true;
                    Location loc = locationMap.get(l.getLocationId());
                    return loc != null && loc.getWarehouseId() != null && allowedOpt.get().contains(loc.getWarehouseId());
                })
                .map(l -> mapToLedgerResponse(l, productMap, locationMap, batchMap, userMap))
                .collect(Collectors.toList());
    }

    private StockLedgerResponse mapToLedgerResponse(StockLedger l, Map<Long, Product> productMap,
                                                    Map<Long, Location> locationMap,
                                                    Map<Long, ProductBatch> batchMap, Map<Long, User> userMap) {
        Product prod = productMap.get(l.getProductId());
        Location loc = locationMap.get(l.getLocationId());
        ProductBatch batch = batchMap.get(l.getBatchId());
        User user = userMap.get(l.getPerformedBy());

        int before = (l.getBalanceAfter() != null ? l.getBalanceAfter() : 0) - (l.getQtyChange() != null ? l.getQtyChange() : 0);

        return StockLedgerResponse.builder()
                .warehouseId(loc != null ? loc.getWarehouseId() : null)
                .id(l.getId())
                .transactionType(l.getTransactionType())
                .referenceCode(l.getReferenceCode())
                .locationId(l.getLocationId())
                .locationBarcode(loc != null ? loc.getBinBarcode() : "LOC-" + l.getLocationId())
                .productId(l.getProductId())
                .productSku(prod != null ? prod.getSku() : "SKU-" + l.getProductId())
                .productName(prod != null ? prod.getName() : "Sản phẩm #" + l.getProductId())
                .unit(prod != null && prod.getUnit() != null ? prod.getUnit() : "")
                .batchId(l.getBatchId())
                .batchNumber(batch != null ? batch.getBatchNumber() : "BATCH-" + l.getBatchId())
                .expiryDate(batch != null ? batch.getExpiryDate() : null)
                .qtyChange(l.getQtyChange())
                .balanceBefore(before)
                .balanceAfter(l.getBalanceAfter())
                .performedBy(l.getPerformedBy())
                .performedByName(user != null ? user.getFullName() : "Nhân viên kho #" + l.getPerformedBy())
                .notes(l.getNotes())
                .createdAt(l.getCreatedAt())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Inventory> getInventory(Long productId, Long locationId, Long batchId) {
        return inventoryRepository.findByProductIdAndLocationIdAndBatchId(productId, locationId, batchId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SafetyStockAlertResponse> getSafetyStockAlerts(Long warehouseId) {
        if (warehouseId != null && warehouseAccessService != null) {
            warehouseAccessService.requireWarehouseAccess(warehouseId);
        }
        var allowedOpt = warehouseAccessService != null ? warehouseAccessService.getAllowedWarehouseIds() : Optional.<Set<Long>>empty();
        List<Product> products = productRepository.findAll();
        List<Inventory> allInventory = inventoryRepository.findAll();
        Map<Long, Location> locationMap = locationRepository.findAll().stream()
                .collect(Collectors.toMap(Location::getId, l -> l, (a, b) -> a));
        Map<Long, ProductBatch> batchMap = productBatchRepository.findAll().stream()
                .collect(Collectors.toMap(ProductBatch::getId, b -> b, (a, b) -> a));
        Map<Long, Category> categoryMap = categoryRepository.findAll().stream()
                .collect(Collectors.toMap(Category::getId, c -> c, (a, b) -> a));
        Map<Long, Warehouse> warehouseMap = warehouseRepository.findAll().stream()
                .collect(Collectors.toMap(Warehouse::getId, w -> w, (a, b) -> a));

        LocalDate today = LocalDate.now();
        Map<Long, Integer> onHandMap = new HashMap<>();
        Map<Long, Integer> reservedMap = new HashMap<>();
        Map<Long, Integer> availableMap = new HashMap<>();

        for (Inventory inv : allInventory) {
            Location loc = locationMap.get(inv.getLocationId());
            if (loc == null) continue;
            Long whId = loc.getWarehouseId() != null ? loc.getWarehouseId() : 1L;
            if (warehouseId != null && !warehouseId.equals(whId)) {
                continue;
            }
            if (warehouseId == null && allowedOpt.isPresent() && !allowedOpt.get().contains(whId)) {
                continue;
            }

            ProductBatch batch = inv.getBatchId() != null ? batchMap.get(inv.getBatchId()) : null;
            boolean binActive = Boolean.TRUE.equals(loc.getIsActive());
            boolean isQuaZone = loc.getZoneCode() != null && loc.getZoneCode().toUpperCase(Locale.ROOT).contains("QUA");
            boolean batchUsable = batch != null && "ACTIVE".equalsIgnoreCase(batch.getStatus())
                    && (batch.getExpiryDate() == null || !batch.getExpiryDate().isBefore(today));
            int usableAvail = (binActive && !isQuaZone && batchUsable) ? inv.getAvailableQty() : 0;

            onHandMap.merge(inv.getProductId(), inv.getOnHandQty(), Integer::sum);
            reservedMap.merge(inv.getProductId(), inv.getReservedQty(), Integer::sum);
            availableMap.merge(inv.getProductId(), usableAvail, Integer::sum);
        }

        List<SafetyStockAlertResponse> alerts = new ArrayList<>();
        String currentWhName = warehouseId != null && warehouseMap.containsKey(warehouseId)
                ? warehouseMap.get(warehouseId).getName()
                : "Toàn bộ chi nhánh kho";

        for (Product product : products) {
            if (product.getDeletedAt() != null || !Boolean.TRUE.equals(product.getIsActive())) continue;

            int onHand = onHandMap.getOrDefault(product.getId(), 0);
            int reserved = reservedMap.getOrDefault(product.getId(), 0);
            int available = availableMap.getOrDefault(product.getId(), 0);
            int safety = product.getSafetyStock() != null ? product.getSafetyStock() : 10;
            int reorder = product.getReorderPoint() != null ? product.getReorderPoint() : 20;

            String alertLevel;
            String message;
            int suggestedOrderQty;

            if (available <= 0) {
                alertLevel = "OUT_OF_STOCK";
                suggestedOrderQty = Math.max(reorder * 2, 50);
                message = String.format("Mặt hàng %s (%s) đã hoàn toàn hết tồn khả dụng tại %s! Cần lập đơn đặt hàng khẩn cấp.",
                        product.getName(), product.getSku(), currentWhName);
            } else if (available <= safety) {
                alertLevel = "CRITICAL";
                suggestedOrderQty = (reorder * 2) - available;
                message = String.format("Tồn kho khả dụng (%d %s) tụt xuống dưới mức an toàn (%d %s)! Nguy cơ thiếu hụt đơn xuất.",
                        available, product.getUnit(), safety, product.getUnit());
            } else if (available <= reorder) {
                alertLevel = "WARNING";
                suggestedOrderQty = (reorder * 2) - available;
                message = String.format("Tồn kho (%d %s) chạm ngưỡng điểm tái đặt hàng ROP (%d). Nên lên kế hoạch nhập hàng.",
                        available, product.getUnit(), reorder);
            } else {
                continue;
            }

            Category cat = product.getCategoryId() != null ? categoryMap.get(product.getCategoryId()) : null;

            alerts.add(SafetyStockAlertResponse.builder()
                    .warehouseId(warehouseId)
                    .warehouseName(currentWhName)
                    .productId(product.getId())
                    .sku(product.getSku())
                    .barcode(product.getBarcode())
                    .productName(product.getName())
                    .categoryName(cat != null ? cat.getName() : "Chưa phân loại")
                    .unit(product.getUnit())
                    .currentOnHand(onHand)
                    .currentReserved(reserved)
                    .currentAvailable(available)
                    .safetyStock(safety)
                    .reorderPoint(reorder)
                    .suggestedReorderQty(suggestedOrderQty)
                    .alertLevel(alertLevel)
                    .message(message)
                    .build());
        }

        alerts.sort((a, b) -> {
            int scoreA = "OUT_OF_STOCK".equals(a.getAlertLevel()) ? 3 : "CRITICAL".equals(a.getAlertLevel()) ? 2 : 1;
            int scoreB = "OUT_OF_STOCK".equals(b.getAlertLevel()) ? 3 : "CRITICAL".equals(b.getAlertLevel()) ? 2 : 1;
            return Integer.compare(scoreB, scoreA);
        });

        return alerts;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExpiringBatchAlertResponse> getExpiringBatchAlerts(Long warehouseId) {
        if (warehouseId != null && warehouseAccessService != null) {
            warehouseAccessService.requireWarehouseAccess(warehouseId);
        }
        var allowedOpt = warehouseAccessService != null ? warehouseAccessService.getAllowedWarehouseIds() : Optional.<Set<Long>>empty();
        List<Inventory> allInventory = inventoryRepository.findAll();
        if (allInventory.isEmpty()) {
            return Collections.emptyList();
        }

        Map<Long, Product> productMap = productRepository.findAll().stream()
                .collect(Collectors.toMap(Product::getId, p -> p, (a, b) -> a));
        Map<Long, Location> locationMap = locationRepository.findAll().stream()
                .collect(Collectors.toMap(Location::getId, l -> l, (a, b) -> a));
        Map<Long, ProductBatch> batchMap = productBatchRepository.findAll().stream()
                .collect(Collectors.toMap(ProductBatch::getId, b -> b, (a, b) -> a));
        Map<Long, Category> categoryMap = categoryRepository.findAll().stream()
                .collect(Collectors.toMap(Category::getId, c -> c, (a, b) -> a));
        Map<Long, Warehouse> warehouseMap = warehouseRepository.findAll().stream()
                .collect(Collectors.toMap(Warehouse::getId, w -> w, (a, b) -> a));

        LocalDate today = LocalDate.now();
        List<ExpiringBatchAlertResponse> alerts = new ArrayList<>();

        for (Inventory inv : allInventory) {
            if (inv.getOnHandQty() == null || inv.getOnHandQty() <= 0) {
                continue;
            }

            Location loc = locationMap.get(inv.getLocationId());
            if (loc == null) continue;
            Long whId = loc.getWarehouseId() != null ? loc.getWarehouseId() : 1L;
            if (warehouseId != null && !warehouseId.equals(whId)) {
                continue;
            }
            if (warehouseId == null && allowedOpt.isPresent() && !allowedOpt.get().contains(whId)) {
                continue;
            }

            ProductBatch batch = batchMap.get(inv.getBatchId());
            if (batch == null || batch.getExpiryDate() == null) {
                continue;
            }

            long daysRemaining = java.time.temporal.ChronoUnit.DAYS.between(today, batch.getExpiryDate());
            // Cảnh báo nếu đã quá hạn, không ở trạng thái ACTIVE (QUARANTINE/EXPIRED), hoặc còn dưới 45 ngày
            boolean isBatchInactive = batch.getStatus() != null && !"ACTIVE".equalsIgnoreCase(batch.getStatus());
            if (daysRemaining > 45 && !isBatchInactive) {
                continue;
            }

            Product prod = productMap.get(inv.getProductId());
            if (prod == null || prod.getDeletedAt() != null) {
                continue;
            }
            Category cat = prod.getCategoryId() != null ? categoryMap.get(prod.getCategoryId()) : null;
            Warehouse wh = warehouseMap.get(whId);

            boolean isQuaZone = loc.getZoneCode() != null && loc.getZoneCode().toUpperCase(Locale.ROOT).contains("QUA");
            boolean isUsable = Boolean.TRUE.equals(loc.getIsActive()) && !isQuaZone && !isBatchInactive && daysRemaining >= 0;
            int usableAvailable = isUsable ? inv.getAvailableQty() : 0;

            String alertLevel;
            String message;

            if (isBatchInactive) {
                alertLevel = "EXPIRED";
                message = String.format("Lô %s của mặt hàng %s đang ở trạng thái %s! Nghiêm cấm cấp phát xuất kho.",
                        batch.getBatchNumber(), prod.getName(), batch.getStatus());
            } else if (daysRemaining < 0) {
                alertLevel = "EXPIRED";
                message = String.format("Lô %s của mặt hàng %s đã QUÁ HẠN %d ngày! Cần lập tức cách ly ô kệ %s.",
                        batch.getBatchNumber(), prod.getName(), Math.abs(daysRemaining), loc.getBinBarcode());
            } else if (daysRemaining == 0) {
                alertLevel = "CRITICAL";
                message = String.format("Lô %s hết hạn vào HÔM NAY! Cần xử lý xuất khẩn cấp hoặc chuyển trạng thái kiểm định.",
                        batch.getBatchNumber());
            } else if (daysRemaining <= 15) {
                alertLevel = "CRITICAL";
                message = String.format("Lô %s chỉ còn %d ngày sử dụng! Ưu tiên xuất FEFO khẩn cấp tại ô %s.",
                        batch.getBatchNumber(), daysRemaining, loc.getBinBarcode());
            } else {
                alertLevel = "WARNING";
                message = String.format("Lô %s còn %d ngày sử dụng. Cần giám sát và ưu tiên phân bổ đơn xuất.",
                        batch.getBatchNumber(), daysRemaining);
            }

            alerts.add(ExpiringBatchAlertResponse.builder()
                    .warehouseId(whId)
                    .warehouseName(wh != null ? wh.getName() : (whId != null ? "Kho #" + whId : "N/A"))
                    .productId(prod.getId())
                    .sku(prod.getSku())
                    .productName(prod.getName())
                    .categoryName(cat != null ? cat.getName() : "Chưa phân loại")
                    .unit(prod.getUnit())
                    .batchId(batch.getId())
                    .batchNumber(batch.getBatchNumber())
                    .batchStatus(batch.getStatus())
                    .manufactureDate(batch.getManufactureDate())
                    .expiryDate(batch.getExpiryDate())
                    .daysRemaining(daysRemaining)
                    .locationId(inv.getLocationId())
                    .locationBarcode(loc.getBinBarcode())
                    .onHandQty(inv.getOnHandQty())
                    .reservedQty(inv.getReservedQty())
                    .availableQty(usableAvailable)
                    .alertLevel(alertLevel)
                    .message(message)
                    .build());
        }

        alerts.sort(Comparator.comparingLong(ExpiringBatchAlertResponse::getDaysRemaining));
        return alerts;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SlowMovingStockAlertResponse> getSlowMovingStockAlerts(Long warehouseId) {
        if (warehouseId != null && warehouseAccessService != null) {
            warehouseAccessService.requireWarehouseAccess(warehouseId);
        }
        var allowedOpt = warehouseAccessService != null ? warehouseAccessService.getAllowedWarehouseIds() : Optional.<Set<Long>>empty();
        boolean showPrices = warehouseAccessService == null || warehouseAccessService.canViewPrices();

        List<Inventory> allInventory = inventoryRepository.findAll();
        if (allInventory.isEmpty()) {
            return Collections.emptyList();
        }

        Map<Long, Product> productMap = productRepository.findAll().stream()
                .collect(Collectors.toMap(Product::getId, p -> p, (a, b) -> a));
        Map<Long, Location> locationMap = locationRepository.findAll().stream()
                .collect(Collectors.toMap(Location::getId, l -> l, (a, b) -> a));
        Map<Long, ProductBatch> batchMap = productBatchRepository.findAll().stream()
                .collect(Collectors.toMap(ProductBatch::getId, b -> b, (a, b) -> a));
        Map<Long, Category> categoryMap = categoryRepository.findAll().stream()
                .collect(Collectors.toMap(Category::getId, c -> c, (a, b) -> a));
        Map<Long, Warehouse> warehouseMap = warehouseRepository.findAll().stream()
                .collect(Collectors.toMap(Warehouse::getId, w -> w, (a, b) -> a));

        // Lấy thời điểm giao dịch xuất hàng (OUTBOUND) hoặc nhập mới (INBOUND) gần nhất theo từng kho (Aggregate SQL tránh full-table scan)
        List<Object[]> movementRows = stockLedgerRepository.findLastInboundOrOutboundMovement();
        Map<String, Instant> lastMovementMap = new HashMap<>();
        if (movementRows != null) {
            for (Object[] row : movementRows) {
                Long mLocId = row[0] instanceof Number n ? n.longValue() : null;
                Long mProdId = row[1] instanceof Number n ? n.longValue() : null;
                Long mBatchId = row[2] instanceof Number n ? n.longValue() : null;
                Instant mCreatedAt = row[3] instanceof Instant inst ? inst : null;
                if (mProdId == null || mBatchId == null || mCreatedAt == null) continue;
                Location lLoc = mLocId != null ? locationMap.get(mLocId) : null;
                Long ledgerWhId = (lLoc != null && lLoc.getWarehouseId() != null) ? lLoc.getWarehouseId() : 1L;
                String key = ledgerWhId + "_" + mProdId + "_" + mBatchId;
                Instant current = lastMovementMap.get(key);
                if (current == null || mCreatedAt.isAfter(current)) {
                    lastMovementMap.put(key, mCreatedAt);
                }
            }
        }

        LocalDate today = LocalDate.now();
        Instant now = Instant.now();
        List<SlowMovingStockAlertResponse> alerts = new ArrayList<>();

        for (Inventory inv : allInventory) {
            if (inv.getOnHandQty() == null || inv.getOnHandQty() <= 0) {
                continue;
            }

            Location loc = locationMap.get(inv.getLocationId());
            if (loc == null) continue;
            Long whId = loc.getWarehouseId() != null ? loc.getWarehouseId() : 1L;
            if (warehouseId != null && !warehouseId.equals(whId)) {
                continue;
            }
            if (warehouseId == null && allowedOpt.isPresent() && !allowedOpt.get().contains(whId)) {
                continue;
            }

            Product prod = productMap.get(inv.getProductId());
            if (prod == null || prod.getDeletedAt() != null) {
                continue;
            }

            ProductBatch batch = batchMap.get(inv.getBatchId());
            String key = whId + "_" + inv.getProductId() + "_" + inv.getBatchId();
            Instant lastMove = lastMovementMap.get(key);
            if (lastMove == null && batch != null && batch.getManufactureDate() != null) {
                lastMove = batch.getManufactureDate().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant();
            } else if (lastMove == null && batch != null && batch.getCreatedAt() != null) {
                lastMove = batch.getCreatedAt();
            } else if (lastMove == null && inv.getLastUpdatedAt() != null) {
                lastMove = inv.getLastUpdatedAt();
            } else if (lastMove == null) {
                lastMove = now.minus(java.time.Duration.ofDays(30));
            }

            long daysInStock = java.time.temporal.ChronoUnit.DAYS.between(
                    lastMove.atZone(java.time.ZoneId.systemDefault()).toLocalDate(), today);

            if (daysInStock < 45) {
                continue;
            }

            boolean isQuaZone = loc.getZoneCode() != null && loc.getZoneCode().toUpperCase(Locale.ROOT).contains("QUA");
            boolean batchUsable = batch == null || ("ACTIVE".equalsIgnoreCase(batch.getStatus())
                    && (batch.getExpiryDate() == null || !batch.getExpiryDate().isBefore(today)));
            int usableAvailable = (Boolean.TRUE.equals(loc.getIsActive()) && !isQuaZone && batchUsable) ? inv.getAvailableQty() : 0;

            Category cat = prod.getCategoryId() != null ? categoryMap.get(prod.getCategoryId()) : null;
            Warehouse wh = warehouseMap.get(whId);

            BigDecimal purchasePrice = showPrices ? (prod.getPurchasePrice() != null ? prod.getPurchasePrice() : BigDecimal.ZERO) : null;
            BigDecimal holdingValue = showPrices && purchasePrice != null ? purchasePrice.multiply(BigDecimal.valueOf(inv.getOnHandQty())) : null;

            String alertLevel;
            String message;
            String suggestedAction;

            if (daysInStock >= 90) {
                alertLevel = "DEAD_STOCK";
                message = String.format("Mặt hàng %s (Lô %s) tồn đọng %d ngày không phát sinh xuất bán tại ô %s!",
                        prod.getName(), batch != null ? batch.getBatchNumber() : "N/A", daysInStock, loc.getBinBarcode());
                suggestedAction = "Lập tức lập chương trình thanh lý / xả kho chiết khấu hoặc điều chuyển sang đại lý cấp 2";
            } else {
                alertLevel = "SLOW_MOVING";
                message = String.format("Mặt hàng %s (Lô %s) chậm luân chuyển (%d ngày lưu kho). Tốc độ giải phóng hàng thấp.",
                        prod.getName(), batch != null ? batch.getBatchNumber() : "N/A", daysInStock);
                suggestedAction = "Ưu tiên chào hàng kênh bán buôn, đóng gói combo khuyến mãi hoặc kích cầu bán lẻ";
            }

            alerts.add(SlowMovingStockAlertResponse.builder()
                    .warehouseId(whId)
                    .warehouseName(wh != null ? wh.getName() : (whId != null ? "Kho #" + whId : "N/A"))
                    .productId(prod.getId())
                    .sku(prod.getSku())
                    .productName(prod.getName())
                    .categoryName(cat != null ? cat.getName() : "Chưa phân loại")
                    .unit(prod.getUnit())
                    .batchId(batch != null ? batch.getId() : inv.getBatchId())
                    .batchNumber(batch != null ? batch.getBatchNumber() : "BATCH-" + inv.getBatchId())
                    .locationId(inv.getLocationId())
                    .locationBarcode(loc.getBinBarcode())
                    .onHandQty(inv.getOnHandQty())
                    .availableQty(usableAvailable)
                    .purchasePrice(purchasePrice)
                    .holdingValue(holdingValue)
                    .daysInStock(daysInStock)
                    .lastMovementDate(lastMove)
                    .alertLevel(alertLevel)
                    .message(message)
                    .suggestedAction(suggestedAction)
                    .build());
        }

        alerts.sort((a, b) -> Long.compare(b.getDaysInStock(), a.getDaysInStock()));
        return alerts;
    }

    @Override
    @Transactional
    public void quarantineBatch(Long batchId, String reason) {
        ProductBatch batch = productBatchRepository.findByIdForUpdate(batchId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy lô hàng: " + batchId));
        List<Inventory> batchStocks = inventoryRepository.findAll().stream()
                .filter(inv -> batchId.equals(inv.getBatchId()) && (inv.getOnHandQty() != null && inv.getOnHandQty() > 0))
                .toList();
        // Khóa từng dòng tồn của lô để tránh race condition giữ chỗ SO song song với lệnh cách ly
        List<Inventory> lockedStocks = new ArrayList<>();
        for (Inventory inv : batchStocks) {
            inventoryRepository.findByProductLocationAndBatchForUpdate(inv.getProductId(), inv.getLocationId(), inv.getBatchId())
                    .ifPresent(lockedStocks::add);
        }
        if (warehouseAccessService != null && !warehouseAccessService.isAdmin() && !lockedStocks.isEmpty()) {
            Set<Long> allowed = warehouseAccessService.getAllowedWarehouseIds().orElse(Set.of());
            Map<Long, Location> locMap = locationRepository.findAll().stream()
                    .collect(Collectors.toMap(Location::getId, l -> l, (a, b) -> a));
            boolean hasAllowedStock = lockedStocks.stream().anyMatch(inv -> {
                Location loc = locMap.get(inv.getLocationId());
                return loc != null && loc.getWarehouseId() != null && allowed.contains(loc.getWarehouseId());
            });
            if (!hasAllowedStock) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "Bạn không có quyền cách ly lô hàng thuộc chi nhánh kho khác!");
            }
        }
        int totalReserved = lockedStocks.stream()
                .mapToInt(inv -> inv.getReservedQty() != null ? inv.getReservedQty() : 0)
                .sum();
        if (totalReserved > 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    String.format("Lô hàng %s đang có %d đơn vị được giữ chỗ cho đơn xuất kho. Vui lòng hủy/cập nhật phân bổ trước khi cách ly!",
                            batch.getBatchNumber(), totalReserved));
        }
        batch.setStatus("QUARANTINE");
        if (reason != null && !reason.isBlank()) {
            String trimmed = reason.trim();
            batch.setNotes(trimmed.length() > 255 ? trimmed.substring(0, 255) : trimmed);
        }
        batch.setUpdatedAt(Instant.now());
        productBatchRepository.save(batch);
    }
}
