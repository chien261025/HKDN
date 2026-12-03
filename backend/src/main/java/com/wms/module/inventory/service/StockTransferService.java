package com.wms.module.inventory.service;

import com.wms.common.exception.BusinessException;
import com.wms.common.exception.ErrorCode;
import com.wms.module.inventory.dto.request.CreateStockTransferRequest;
import com.wms.module.inventory.dto.response.StockTransferResponse;
import com.wms.module.inventory.entity.Inventory;
import com.wms.module.inventory.entity.ProductBatch;
import com.wms.module.inventory.entity.StockLedger;
import com.wms.module.inventory.entity.StockTransfer;
import com.wms.module.inventory.repository.InventoryRepository;
import com.wms.module.inventory.repository.ProductBatchRepository;
import com.wms.module.inventory.repository.StockLedgerRepository;
import com.wms.module.inventory.repository.StockTransferRepository;
import com.wms.module.masterdata.entity.Location;
import com.wms.module.masterdata.entity.Product;
import com.wms.module.masterdata.repository.LocationRepository;
import com.wms.module.masterdata.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class StockTransferService {

    private final StockTransferRepository stockTransferRepository;
    private final InventoryRepository inventoryRepository;
    private final StockLedgerRepository stockLedgerRepository;
    private final LocationRepository locationRepository;
    private final ProductRepository productRepository;
    private final ProductBatchRepository productBatchRepository;
    private final com.wms.module.notification.service.NotificationService notificationService;
    private final com.wms.module.identity.repository.UserRepository userRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.wms.module.identity.service.WarehouseAccessService warehouseAccessService;

    /**
     * Thực hiện điều chuyển tồn kho giữa 2 ô kệ với Khóa bi quan và ghi sổ cái bất biến
     */
    @Transactional
    public StockTransferResponse executeTransfer(CreateStockTransferRequest request) {
        log.info("Yeu cau dieu chuyen ton kho: Product={}, FromLoc={}, ToLoc={}, Batch={}, Qty={}",
                request.getProductId(), request.getFromLocationId(), request.getToLocationId(),
                request.getBatchId(), request.getQuantity());

        // 1. Kiểm tra logic ô nguồn và ô đích
        if (request.getFromLocationId().equals(request.getToLocationId())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Ô đích phải khác ô nguồn!");
        }

        // Khóa bi quan 2 ô kệ theo thứ tự ID tăng dần chống Race Condition tải trọng & deadlock
        Long firstLocId = Math.min(request.getFromLocationId(), request.getToLocationId());
        Long secondLocId = Math.max(request.getFromLocationId(), request.getToLocationId());
        Location firstLocked = locationRepository.findByIdForUpdate(firstLocId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy ô kệ: " + firstLocId));
        Location secondLocked = locationRepository.findByIdForUpdate(secondLocId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy ô kệ: " + secondLocId));
        Location fromLoc = firstLocId.equals(request.getFromLocationId()) ? firstLocked : secondLocked;
        Location toLoc = firstLocId.equals(request.getToLocationId()) ? firstLocked : secondLocked;

        if (warehouseAccessService != null) {
            warehouseAccessService.requireWarehouseAccess(fromLoc.getWarehouseId());
        }

        if (!Boolean.TRUE.equals(fromLoc.getIsActive())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Ô kệ nguồn " + fromLoc.getBinBarcode() + " đang bị khóa hoặc ngưng hoạt động!");
        }

        if (!Boolean.TRUE.equals(toLoc.getIsActive())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Ô kệ đích " + toLoc.getBinBarcode() + " đang bị khóa hoặc ngưng hoạt động!");
        }

        if (!fromLoc.getWarehouseId().equals(toLoc.getWarehouseId())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    String.format("Điều chuyển ô kệ nội bộ chỉ áp dụng trong cùng chi nhánh kho! Ô nguồn thuộc kho #%d, ô đích thuộc kho #%d. Đối với điều chuyển liên kho có thời gian vận chuyển, vui lòng sử dụng quy trình Chuyển Liên Kho (Inter-Warehouse Transfer)!",
                            fromLoc.getWarehouseId(), toLoc.getWarehouseId()));
        }

        Product product = productRepository.findById(request.getProductId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy sản phẩm: " + request.getProductId()));

        ProductBatch batch = productBatchRepository.findById(request.getBatchId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy lô hàng: " + request.getBatchId()));

        // --- RÀNG BUỘC NGHIỆP VỤ WMS ENTERPRISE ---
        // 1. Kiểm tra trạng thái Lô Hết Hạn hoặc Cách ly (Expired / Quarantine Batch Rules)
        java.time.LocalDate today = java.time.LocalDate.now();
        boolean isBatchBlocked = (batch.getExpiryDate() != null && batch.getExpiryDate().isBefore(today))
                || !"ACTIVE".equalsIgnoreCase(batch.getStatus());

        boolean isToLocQuarantine = "ZONE_QUA".equalsIgnoreCase(toLoc.getZoneCode())
                || (toLoc.getBinBarcode() != null && (
                    toLoc.getBinBarcode().contains("QUA") ||
                    toLoc.getBinBarcode().contains("SCRAP") ||
                    toLoc.getBinBarcode().contains("DISPOSAL")));

        if (isBatchBlocked && !isToLocQuarantine) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    String.format("Lô hàng %s đang ở trạng thái %s hoặc đã hết hạn (%s)! Không được phép điều chuyển sang ô lưu trữ thương mại (%s). Chỉ được chuyển vào Phân Khu Cách Ly (ZONE_QUA)!",
                            batch.getBatchNumber(), batch.getStatus(), batch.getExpiryDate(), toLoc.getBinBarcode()));
        }

        // 2. Kiểm tra Tương Thích Điều Kiện Bảo Quản Zone (Storage Condition Compatibility)
        if (!isToLocQuarantine) {
            com.wms.common.util.StorageConditionUtil.validateBinCompatibility(
                    product.getName(), product.getSku(), product.getStorageCondition(), toLoc.getZoneCode(), toLoc.getBinBarcode());
        }

        // Kiểm tra sức chứa tối đa của ô kệ đích (Bin Capacity Validation - TR04)
        if (toLoc.getMaxWeightKg() != null) {
            java.math.BigDecimal prodWeight = product.getWeightKg() != null ? product.getWeightKg() : java.math.BigDecimal.ONE;
            java.math.BigDecimal transferWeight = prodWeight.multiply(java.math.BigDecimal.valueOf(request.getQuantity()));

            java.math.BigDecimal currentWeight = inventoryRepository.findByLocationId(request.getToLocationId()).stream()
                    .filter(i -> i.getOnHandQty() != null && i.getOnHandQty() > 0)
                    .map(i -> {
                        Product p = productRepository.findById(i.getProductId()).orElse(null);
                        java.math.BigDecimal w = (p != null && p.getWeightKg() != null) ? p.getWeightKg() : java.math.BigDecimal.ONE;
                        return w.multiply(java.math.BigDecimal.valueOf(i.getOnHandQty()));
                    })
                    .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);

            if (currentWeight.add(transferWeight).compareTo(toLoc.getMaxWeightKg()) > 0) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        String.format("Ô kệ đích %s vượt quá sức chứa tối đa (%s kg)! Hiện tại: %s kg, chuyển thêm: %s kg.",
                                toLoc.getBinBarcode(), toLoc.getMaxWeightKg(), currentWeight, transferWeight));
            }
        }

        // 2. Khóa dòng dữ liệu tồn kho theo thứ tự LocationId tăng dần để tránh Deadlock khi chuyển chéo A->B / B->A
        Inventory sourceInv;
        Inventory targetInv;
        if (request.getFromLocationId() < request.getToLocationId()) {
            sourceInv = inventoryRepository.findByProductLocationAndBatchForUpdate(
                    request.getProductId(), request.getFromLocationId(), request.getBatchId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND,
                            String.format("Không tìm thấy hàng tại ô nguồn %s cho sản phẩm %s (Lô %s)",
                                    fromLoc.getBinBarcode(), product.getSku(), batch.getBatchNumber())));
            targetInv = inventoryRepository.findByProductLocationAndBatchForUpdate(
                    request.getProductId(), request.getToLocationId(), request.getBatchId()).orElse(null);
        } else {
            targetInv = inventoryRepository.findByProductLocationAndBatchForUpdate(
                    request.getProductId(), request.getToLocationId(), request.getBatchId()).orElse(null);
            sourceInv = inventoryRepository.findByProductLocationAndBatchForUpdate(
                    request.getProductId(), request.getFromLocationId(), request.getBatchId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND,
                            String.format("Không tìm thấy hàng tại ô nguồn %s cho sản phẩm %s (Lô %s)",
                                    fromLoc.getBinBarcode(), product.getSku(), batch.getBatchNumber())));
        }

        // 3. Kiểm tra số lượng khả dụng
        if (sourceInv.getAvailableQty() < request.getQuantity()) {
            log.warn("Khong du ton kha dung de dieu chuyen: Co={}, Yeu cau={}", sourceInv.getAvailableQty(), request.getQuantity());
            throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK,
                    String.format("Không đủ hàng khả dụng tại ô nguồn! Khả dụng: %d, Yêu cầu chuyển: %d",
                            sourceInv.getAvailableQty(), request.getQuantity()));
        }

        // 4. Trừ tồn kho tại ô nguồn
        sourceInv.setOnHandQty(sourceInv.getOnHandQty() - request.getQuantity());
        inventoryRepository.save(sourceInv);

        // 5. Cộng tồn kho tại ô đích
        Long warehouseId = fromLoc.getWarehouseId() != null ? fromLoc.getWarehouseId() : 1L;

        if (targetInv == null) {
            targetInv = Inventory.builder()
                    .locationId(request.getToLocationId())
                    .productId(request.getProductId())
                    .batchId(request.getBatchId())
                    .onHandQty(request.getQuantity())
                    .reservedQty(0)
                    .build();
        } else {
            targetInv.setOnHandQty(targetInv.getOnHandQty() + request.getQuantity());
        }
        inventoryRepository.save(targetInv);

        // BẮT BUỘC: Ép Hibernate flush các câu lệnh UPDATE/INSERT wms_inventory xuống CSDL ngay lập tức!
        inventoryRepository.flush();

        // 6. Tạo mã phiếu chống trùng (timestamp + UUID 4 ký tự)
        String suffix = java.util.UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        String transferCode = "TRF-" + (System.currentTimeMillis() % 1000000) + "-" + suffix;
        String notes = request.getNotes() != null && !request.getNotes().isBlank()
                ? request.getNotes()
                : String.format("Điều chuyển từ ô %s sang ô %s", fromLoc.getBinBarcode(), toLoc.getBinBarcode());

        Instant now = Instant.now();
        Long currentUserId = com.wms.module.identity.util.SecurityUtils.getCurrentUserIdOrDefault(userRepository, 1L);

        StockTransfer transfer = StockTransfer.builder()
                .transferCode(transferCode)
                .warehouseId(warehouseId)
                .fromLocationId(request.getFromLocationId())
                .toLocationId(request.getToLocationId())
                .productId(request.getProductId())
                .batchId(request.getBatchId())
                .quantity(request.getQuantity())
                .status("COMPLETED")
                .createdBy(currentUserId)
                .completedBy(currentUserId)
                .notes(notes)
                .createdAt(now)
                .completedAt(now)
                .build();
        StockTransfer savedTransfer = stockTransferRepository.save(transfer);

        // 7. Ghi 2 bút toán đối ứng vào Sổ cái thẻ kho bất biến (wms_stock_ledger)
        // Bút toán 1: Xuất khỏi ô nguồn
        StockLedger outLedger = StockLedger.builder()
                .transactionType("TRANSFER")
                .referenceCode(transferCode)
                .locationId(request.getFromLocationId())
                .productId(request.getProductId())
                .batchId(request.getBatchId())
                .qtyChange(-request.getQuantity())
                .balanceAfter(sourceInv.getOnHandQty())
                .performedBy(currentUserId)
                .notes("Xuất điều chuyển sang ô " + toLoc.getBinBarcode())
                .createdAt(now)
                .build();
        stockLedgerRepository.save(outLedger);

        // Bút toán 2: Nhập vào ô đích
        StockLedger inLedger = StockLedger.builder()
                .transactionType("TRANSFER")
                .referenceCode(transferCode)
                .locationId(request.getToLocationId())
                .productId(request.getProductId())
                .batchId(request.getBatchId())
                .qtyChange(request.getQuantity())
                .balanceAfter(targetInv.getOnHandQty())
                .performedBy(currentUserId)
                .notes("Nhập nhận điều chuyển từ ô " + fromLoc.getBinBarcode())
                .createdAt(now)
                .build();
        stockLedgerRepository.save(inLedger);

        log.info("Dieu chuyen ton kho thanh cong! Ma phieu: {}", transferCode);

        if (notificationService != null) {
            String unitLabel = product.getUnit() != null && !product.getUnit().isBlank() ? product.getUnit() : "đơn vị";
            notificationService.broadcast(com.wms.module.notification.dto.NotificationMessage.builder()
                    .type("STOCK_TRANSFER")
                    .title("Điều Chuyển Ô Kệ " + transferCode)
                    .message(String.format("Đã chuyển %d %s %s từ ô %s sang ô %s.",
                            request.getQuantity(), unitLabel, product.getName(), fromLoc.getBinBarcode(), toLoc.getBinBarcode()))
                    .severity("INFO")
                    .referenceCode(transferCode)
                    .warehouseId(savedTransfer.getWarehouseId())
                    .link("/inventory")
                    .build());
        }

        return mapToResponse(savedTransfer, fromLoc.getBinBarcode(), toLoc.getBinBarcode(),
                product.getSku(), product.getName(), batch.getBatchNumber());
    }

    /**
     * Lấy toàn bộ lịch sử các đợt điều chuyển trong kho (tùy chọn lọc theo chi nhánh kho)
     */
    @Transactional(readOnly = true)
    public List<StockTransferResponse> getAllTransfers() {
        return getAllTransfers(null);
    }

    @Transactional(readOnly = true)
    public List<StockTransferResponse> getAllTransfers(Long warehouseId) {
        if (warehouseId != null && warehouseAccessService != null) {
            warehouseAccessService.requireWarehouseAccess(warehouseId);
        }
        List<StockTransfer> transfers = stockTransferRepository.findAllByOrderByCreatedAtDesc();
        if (warehouseId != null) {
            transfers = transfers.stream().filter(t -> warehouseId.equals(t.getWarehouseId())).toList();
        } else if (warehouseAccessService != null) {
            var allowedOpt = warehouseAccessService.getAllowedWarehouseIds();
            if (allowedOpt.isPresent()) {
                transfers = transfers.stream().filter(t -> allowedOpt.get().contains(t.getWarehouseId())).toList();
            }
        }
        if (transfers.isEmpty()) {
            return List.of();
        }

        java.util.Set<Long> locIds = new java.util.HashSet<>();
        java.util.Set<Long> prodIds = new java.util.HashSet<>();
        java.util.Set<Long> batchIds = new java.util.HashSet<>();
        for (StockTransfer t : transfers) {
            if (t.getFromLocationId() != null) locIds.add(t.getFromLocationId());
            if (t.getToLocationId() != null) locIds.add(t.getToLocationId());
            if (t.getProductId() != null) prodIds.add(t.getProductId());
            if (t.getBatchId() != null) batchIds.add(t.getBatchId());
        }
        java.util.Map<Long, Location> locMap = locationRepository.findAllById(locIds).stream()
                .collect(Collectors.toMap(Location::getId, l -> l, (a, b) -> a));
        java.util.Map<Long, Product> prodMap = productRepository.findAllById(prodIds).stream()
                .collect(Collectors.toMap(Product::getId, p -> p, (a, b) -> a));
        java.util.Map<Long, ProductBatch> batchMap = productBatchRepository.findAllById(batchIds).stream()
                .collect(Collectors.toMap(ProductBatch::getId, b -> b, (a, b) -> a));

        return transfers.stream().map(t -> {
            Location fromLoc = locMap.get(t.getFromLocationId());
            Location toLoc = locMap.get(t.getToLocationId());
            Product prod = prodMap.get(t.getProductId());
            ProductBatch batch = batchMap.get(t.getBatchId());

            String fromBarcode = fromLoc != null ? fromLoc.getBinBarcode() : "LOC-" + t.getFromLocationId();
            String toBarcode = toLoc != null ? toLoc.getBinBarcode() : "LOC-" + t.getToLocationId();
            String sku = prod != null ? prod.getSku() : "SKU-" + t.getProductId();
            String name = prod != null ? prod.getName() : "Sản phẩm #" + t.getProductId();
            String batchNum = batch != null ? batch.getBatchNumber() : "BATCH-" + t.getBatchId();

            return mapToResponse(t, fromBarcode, toBarcode, sku, name, batchNum);
        }).collect(Collectors.toList());
    }

    private StockTransferResponse mapToResponse(StockTransfer t, String fromBarcode, String toBarcode,
                                                String sku, String name, String batchNumber) {
        return StockTransferResponse.builder()
                .id(t.getId())
                .transferCode(t.getTransferCode())
                .fromLocationId(t.getFromLocationId())
                .fromLocationBarcode(fromBarcode)
                .toLocationId(t.getToLocationId())
                .toLocationBarcode(toBarcode)
                .productId(t.getProductId())
                .productSku(sku)
                .productName(name)
                .batchId(t.getBatchId())
                .batchNumber(batchNumber)
                .quantity(t.getQuantity())
                .status(t.getStatus())
                .notes(t.getNotes())
                .createdAt(t.getCreatedAt())
                .completedAt(t.getCompletedAt())
                .build();
    }
}
