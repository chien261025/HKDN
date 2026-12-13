package com.wms.module.order.service;

import com.wms.common.exception.BusinessException;
import com.wms.common.exception.ErrorCode;
import com.wms.module.identity.entity.User;
import com.wms.module.identity.repository.UserRepository;
import com.wms.module.inventory.entity.Inventory;
import com.wms.module.inventory.entity.ProductBatch;
import com.wms.module.inventory.entity.StockLedger;
import com.wms.module.inventory.repository.InventoryRepository;
import com.wms.module.inventory.repository.ProductBatchRepository;
import com.wms.module.inventory.repository.StockLedgerRepository;
import com.wms.module.inventory.service.InventoryLockService;
import com.wms.module.masterdata.entity.Category;
import com.wms.module.masterdata.entity.Location;
import com.wms.module.masterdata.entity.Product;
import com.wms.module.masterdata.repository.CategoryRepository;
import com.wms.module.masterdata.repository.LocationRepository;
import com.wms.module.masterdata.repository.ProductRepository;
import com.wms.module.masterdata.repository.SupplierRepository;
import com.wms.module.masterdata.entity.Supplier;
import com.wms.module.notification.dto.NotificationMessage;
import com.wms.module.notification.service.NotificationService;
import com.wms.module.order.dto.request.CreateOutboundOrderRequest;
import com.wms.module.order.dto.request.ConfirmPickingRequest;
import com.wms.module.order.dto.response.OutboundOrderItemResponse;
import com.wms.module.order.dto.response.OutboundOrderResponse;
import com.wms.module.order.dto.response.OutboundStockResponse;
import com.wms.module.order.dto.response.PickAllocationResponse;
import com.wms.module.order.dto.response.PickListItemResponse;
import com.wms.module.order.entity.OutboundOrder;
import com.wms.module.order.entity.OutboundOrderItem;
import com.wms.module.order.entity.PickAllocation;
import com.wms.module.order.repository.OutboundOrderRepository;
import com.wms.module.order.repository.PickAllocationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class OutboundService {

    private final ProductRepository productRepository;
    private final ProductBatchRepository productBatchRepository;
    private final InventoryRepository inventoryRepository;
    private final LocationRepository locationRepository;
    private final CategoryRepository categoryRepository;
    private final InventoryLockService inventoryLockService;
    private final OutboundOrderRepository outboundOrderRepository;
    private final PickAllocationRepository pickAllocationRepository;
    private final StockLedgerRepository stockLedgerRepository;
    private final NotificationService notificationService;
    private final UserRepository userRepository;
    private final SupplierRepository supplierRepository;
    private final com.wms.module.inventory.service.WarehouseStockService warehouseStockService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.wms.module.inventory.repository.StockReservationRepository stockReservationRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.wms.module.identity.service.WarehouseAccessService warehouseAccessService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.wms.module.masterdata.repository.WarehouseRepository warehouseRepository;

    @Transactional(readOnly = true)
    public List<Supplier> getWarehousePartners(Long warehouseId) {
        if (warehouseAccessService != null && warehouseId != null) {
            warehouseAccessService.requireWarehouseAccess(warehouseId);
        }
        return supplierRepository.findAll().stream()
                .filter(p -> p.getCode() != null && Boolean.TRUE.equals(p.getIsActive()))
                .sorted((a, b) -> {
                    boolean aCust = a.getCode().startsWith("CUST-");
                    boolean bCust = b.getCode().startsWith("CUST-");
                    if (aCust != bCust)
                        return aCust ? -1 : 1;
                    return a.getName().compareToIgnoreCase(b.getName());
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<OutboundStockResponse> getAvailableProducts() {
        return getStockProducts(false);
    }

    @Transactional(readOnly = true)
    public List<OutboundStockResponse> getStockProducts(boolean includeUnavailable) {
        return warehouseStockService.getClosingBalances(includeUnavailable);
    }

    @Transactional(readOnly = true)
    public List<OutboundStockResponse> getStockProducts(Long warehouseId, boolean includeUnavailable) {
        return warehouseStockService.getClosingBalances(warehouseId, includeUnavailable);
    }

    private boolean isQuarantineLocation(Location location) {
        return location != null && location.getZoneCode() != null
                && location.getZoneCode().toUpperCase(Locale.ROOT).contains("QUA");
    }

    private boolean isRtvOrder(OutboundOrder order) {
        return order != null && isRtvOrderCode(order.getOrderCode());
    }

    private boolean isRtvOrderCode(String code) {
        return code != null && code.trim().toUpperCase(Locale.ROOT).startsWith("RTV-");
    }

    private boolean isInWarehouse(Inventory inv, Long warehouseId) {
        return isInWarehouse(inv, warehouseId, false);
    }

    private boolean isInWarehouse(Inventory inv, Long warehouseId, boolean allowQuarantineZone) {
        return locationRepository.findById(inv.getLocationId())
                .map(location -> warehouseId.equals(location.getWarehouseId())
                        && Boolean.TRUE.equals(location.getIsActive())
                        && (allowQuarantineZone || !isQuarantineLocation(location)))
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public List<OutboundOrderResponse> getAllOutboundOrders() {
        return getAllOutboundOrders(null);
    }

    @Transactional(readOnly = true)
    public List<OutboundOrderResponse> getAllOutboundOrders(Long warehouseId) {
        if (warehouseId != null && warehouseAccessService != null) {
            warehouseAccessService.requireWarehouseAccess(warehouseId);
        }
        List<OutboundOrder> orders = new ArrayList<>(outboundOrderRepository.findAll());
        if (orders.isEmpty()) {
            return Collections.emptyList();
        }
        if (warehouseId != null) {
            orders = orders.stream().filter(o -> warehouseId.equals(o.getWarehouseId())).collect(Collectors.toList());
        } else if (warehouseAccessService != null) {
            var allowedOpt = warehouseAccessService.getAllowedWarehouseIds();
            if (allowedOpt.isPresent()) {
                orders = orders.stream().filter(o -> allowedOpt.get().contains(o.getWarehouseId()))
                        .collect(Collectors.toList());
            }
        }
        orders.sort((a, b) -> b.getId().compareTo(a.getId()));
        return toResponses(orders);
    }

    @Transactional(readOnly = true)
    public OutboundOrderResponse getOutboundOrderById(Long id) {
        OutboundOrder order = outboundOrderRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy đơn xuất: " + id));
        if (warehouseAccessService != null) {
            warehouseAccessService.requireWarehouseAccess(order.getWarehouseId());
        }
        return toResponse(order);
    }

    @Transactional
    public OutboundOrderResponse createOutboundOrder(CreateOutboundOrderRequest request) {
        if (request.getItems() == null || request.getItems().isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Đơn xuất phải có ít nhất một sản phẩm!");
        }
        Long warehouseId = request.getWarehouseId() != null ? request.getWarehouseId() : 1L;
        if (warehouseAccessService != null) {
            warehouseAccessService.requireWarehouseAccess(warehouseId);
        }
        if (warehouseRepository != null) {
            var wh = warehouseRepository.findById(warehouseId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND,
                            "Không tìm thấy chi nhánh kho ID: " + warehouseId));
            if (!Boolean.TRUE.equals(wh.getIsActive())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        "Kho '" + wh.getName() + "' đang tạm ngừng hoạt động, không thể lập đơn xuất!");
            }
        }
        boolean isRtv = isRtvOrderCode(request.getOrderCode());
        if (request.getPartnerId() != null) {
            Supplier partner = getWarehousePartners(warehouseId).stream()
                    .filter(p -> p.getId().equals(request.getPartnerId())).findFirst()
                    .orElseThrow(() -> new BusinessException(ErrorCode.BAD_REQUEST,
                            "Đơn vị nhận không phải đối tác đang hoạt động của kho!"));
            if (isRtv && partner.getCode() != null && partner.getCode().toUpperCase(Locale.ROOT).startsWith("CUST-")) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        "Đơn xuất trả Nhà Cung Cấp (RTV) bắt buộc chọn đối tác Nhà cung cấp (SUP-*), không chọn Khách hàng!");
            }
            request.setCustomerName(partner.getName());
        } else if (request.getCustomerName() == null || request.getCustomerName().trim().length() < 2
                || request.getCustomerName().trim().length() > 100) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "Vui lòng nhập tên khách hàng ngoài danh mục (2–100 ký tự)!");
        } else {
            request.setCustomerName(request.getCustomerName().trim());
        }
        Map<Long, Integer> available = (isRtv ? getStockProducts(true) : getAvailableProducts()).stream()
                .filter(p -> warehouseId.equals(p.getWarehouseId()))
                .collect(Collectors.toMap(
                        OutboundStockResponse::getProductId,
                        p -> isRtv ? p.getRtvEligibleQty() : p.getAvailableQty(),
                        Integer::sum));
        Set<Long> seen = new HashSet<>();
        Map<Long, Product> loadedProducts = new HashMap<>();
        for (CreateOutboundOrderRequest.ItemRequest item : request.getItems()) {
            if (item == null || item.getProductId() == null || item.getRequestedQty() == null
                    || item.getRequestedQty() <= 0 || !seen.add(item.getProductId())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        "Sản phẩm không hợp lệ, bị trùng hoặc số lượng xuất không hợp lệ!");
            }
            Product product = productRepository.findById(item.getProductId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND,
                            "Không tìm thấy sản phẩm: " + item.getProductId()));
            loadedProducts.put(product.getId(), product);
            if (!Boolean.TRUE.equals(product.getIsActive()) || product.getDeletedAt() != null
                    || "DISCONTINUED".equalsIgnoreCase(product.getBusinessStatus())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        "Sản phẩm đã ngừng kinh doanh (DISCONTINUED) hoặc bị vô hiệu hóa, không thể tạo đơn xuất: "
                                + product.getName());
            }
            if (item.getRequestedQty() > available.getOrDefault(item.getProductId(), 0)) {
                String prodName = product.getName() != null ? product.getName() : "ID " + item.getProductId();
                String prodSku = product.getSku() != null ? product.getSku() : "";
                String unit = product.getUnit() != null ? product.getUnit() : "đơn vị";
                int curAvail = available.getOrDefault(item.getProductId(), 0);
                throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK,
                        isRtv
                                ? String.format(
                                        "Sản phẩm '%s' (%s) không đủ tồn cách ly/hết hạn hợp lệ để xuất trả NCC (RTV)! (Yêu cầu: %d %s, Có thể trả: %d %s)",
                                        prodName, prodSku, item.getRequestedQty(), unit, curAvail, unit)
                                : String.format(
                                        "Sản phẩm '%s' (%s) không đủ tồn khả dụng trong kho đã chọn! (Yêu cầu: %d %s, Khả dụng: %d %s)",
                                        prodName, prodSku, item.getRequestedQty(), unit, curAvail, unit));
            }
        }
        String code = request.getOrderCode() != null && !request.getOrderCode().isBlank()
                ? request.getOrderCode().trim()
                : (isRtv ? "RTV-" : "SO-") + System.currentTimeMillis() % 1000000;
        if (outboundOrderRepository.findByOrderCode(code).isPresent()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Mã đơn xuất '" + code + "' đã tồn tại trong hệ thống!");
        }

        OutboundOrder order = OutboundOrder.builder()
                .orderCode(code)
                .warehouseId(warehouseId)
                .customerName(request.getCustomerName() != null ? request.getCustomerName() : "Khách Hàng Doanh Nghiệp")
                .status("PENDING")
                .notes(request.getNotes())
                .requiredDate(parseRequiredDate(request.getRequiredDate()))
                .createdBy(com.wms.module.identity.util.SecurityUtils.getCurrentUserIdOrDefault(userRepository, 1L))
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        if (request.getItems() != null) {
            List<OutboundOrderItem> items = new ArrayList<>();
            for (CreateOutboundOrderRequest.ItemRequest itemReq : request.getItems()) {
                if (itemReq.getUnitPrice() != null) {
                    if (itemReq.getUnitPrice().compareTo(java.math.BigDecimal.ZERO) < 0) {
                        throw new BusinessException(ErrorCode.BAD_REQUEST, "Đơn giá xuất không được âm!");
                    }
                    if (warehouseAccessService != null && !warehouseAccessService.canViewPrices()) {
                        throw new BusinessException(ErrorCode.FORBIDDEN,
                                "Tài khoản không có quyền PRICE_VIEW nên không thể tự chỉ định đơn giá trên đơn xuất!");
                    }
                }
                Product loadedProd = loadedProducts.get(itemReq.getProductId());
                java.math.BigDecimal fallbackPrice = loadedProd == null
                        ? java.math.BigDecimal.ZERO
                        : (isRtv
                                ? (loadedProd.getPurchasePrice() != null ? loadedProd.getPurchasePrice()
                                        : java.math.BigDecimal.ZERO)
                                : (loadedProd.getSellingPrice() != null ? loadedProd.getSellingPrice()
                                        : java.math.BigDecimal.ZERO));
                java.math.BigDecimal resolvedPrice = itemReq.getUnitPrice() != null ? itemReq.getUnitPrice()
                        : fallbackPrice;
                OutboundOrderItem item = OutboundOrderItem.builder()
                        .outboundOrder(order)
                        .productId(itemReq.getProductId())
                        .requestedQty(itemReq.getRequestedQty())
                        .allocatedQty(0)
                        .pickedQty(0)
                        .unitPrice(resolvedPrice)
                        .status("PENDING")
                        .createdAt(Instant.now())
                        .build();
                items.add(item);
            }
            order.setItems(items);
        }
        OutboundOrder saved = outboundOrderRepository.save(order);
        return toResponse(saved);
    }

    private void performFefoAllocation(OutboundOrder order) {
        if (order.getItems() != null) {
            for (OutboundOrderItem item : order.getItems()) {
                // Giải phóng giữ chỗ (reserved_qty) và xóa phân bổ cũ nếu có
                List<PickAllocation> oldAllocs = pickAllocationRepository.findByOutboundOrderItemId(item.getId());
                if (oldAllocs != null) {
                    for (PickAllocation oldAlloc : oldAllocs) {
                        if (!"CANCELLED".equals(oldAlloc.getStatus()) && !"PICKED".equals(oldAlloc.getStatus())) {
                            inventoryRepository.findByProductLocationAndBatchForUpdate(
                                    oldAlloc.getProductId(), oldAlloc.getLocationId(), oldAlloc.getBatchId())
                                    .ifPresent(inv -> {
                                        inv.setReservedQty(
                                                Math.max(0, inv.getReservedQty() - oldAlloc.getAllocatedQty()));
                                        inventoryRepository.save(inv);
                                    });
                        }
                    }
                }
                if (stockReservationRepository != null && order.getId() != null) {
                    for (var sr : stockReservationRepository.findByOutboundOrderId(order.getId())) {
                        if (item.getId() != null && item.getId().equals(sr.getOutboundOrderItemId())
                                && "RESERVED".equalsIgnoreCase(sr.getStatus())) {
                            sr.setStatus("RELEASED");
                            stockReservationRepository.save(sr);
                        }
                    }
                }
                pickAllocationRepository.deleteByOutboundOrderItemId(item.getId());
                if (item.getAllocations() != null) {
                    item.getAllocations().clear();
                } else {
                    item.setAllocations(new ArrayList<>());
                }

                int required = item.getRequestedQty();
                if (required <= 0)
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "Số lượng xuất phải lớn hơn 0!");
                boolean isRtv = isRtvOrder(order);
                LocalDate today = LocalDate.now();
                List<ProductBatch> candidateBatches;
                if (isRtv) {
                    candidateBatches = productBatchRepository.findAll().stream()
                            .filter(b -> item.getProductId().equals(b.getProductId()))
                            .sorted(Comparator
                                    .comparing(b -> b.getExpiryDate() == null ? LocalDate.MAX : b.getExpiryDate()))
                            .toList();
                } else {
                    Product prodForStrat = productRepository.findById(item.getProductId()).orElse(null);
                    boolean isFifo = prodForStrat != null
                            && "FIFO".equalsIgnoreCase(prodForStrat.getOutboundStrategy());
                    candidateBatches = isFifo
                            ? productBatchRepository.findActiveBatchesOrderByFifoAsc(item.getProductId(), today)
                            : productBatchRepository.findActiveBatchesOrderByExpiryAsc(item.getProductId(), today);
                }
                if (candidateBatches.isEmpty()) {
                    Product prod = productRepository.findById(item.getProductId()).orElse(null);
                    String prodName = prod != null ? prod.getName() : "ID " + item.getProductId();
                    String prodSku = prod != null ? prod.getSku() : "";
                    throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK,
                            isRtv
                                    ? String.format("Sản phẩm '%s' (%s) không có lô hàng nào để xuất trả NCC!",
                                            prodName, prodSku)
                                    : String.format("Sản phẩm '%s' (%s) không có lô hàng nào còn hạn dùng khả dụng!",
                                            prodName, prodSku));
                }

                int remaining = required;
                for (ProductBatch batch : candidateBatches) {
                    if (remaining <= 0)
                        break;
                    boolean batchBlockedOrExpired = (batch.getStatus() != null
                            && !"ACTIVE".equalsIgnoreCase(batch.getStatus()))
                            || (batch.getExpiryDate() != null && batch.getExpiryDate().isBefore(today));
                    List<Inventory> batchInvs = inventoryRepository.findByProductIdAndBatchId(item.getProductId(),
                            batch.getId());
                    if (batchInvs == null || batchInvs.isEmpty()) {
                        batchInvs = inventoryRepository.findAll().stream()
                                .filter(i -> i.getProductId().equals(item.getProductId())
                                        && i.getBatchId().equals(batch.getId()))
                                .toList();
                    }
                    for (Inventory inv : batchInvs) {
                        if (remaining <= 0)
                            break;
                        if (!isInWarehouse(inv, order.getWarehouseId(), isRtv))
                            continue;
                        if (isRtv) {
                            Location loc = locationRepository.findById(inv.getLocationId()).orElse(null);
                            if (!batchBlockedOrExpired && !isQuarantineLocation(loc)) {
                                continue; // RTV chỉ xuất trả hàng cách ly / hết hạn / tại ZONE_QUA
                            }
                        }
                        Inventory locked = inventoryRepository.findByProductLocationAndBatchForUpdate(
                                inv.getProductId(), inv.getLocationId(), inv.getBatchId())
                                .orElseThrow(() -> new BusinessException(ErrorCode.INSUFFICIENT_STOCK,
                                        "Không tìm thấy tồn kho!"));
                        int avail = locked.getAvailableQty();
                        if (avail <= 0)
                            continue;
                        int toTake = Math.min(avail, remaining);

                        // Khóa tồn an toàn (cho phép lô QUARANTINE/hết hạn nếu là đơn xuất trả NCC RTV)
                        if (isRtv) {
                            inventoryLockService.reserveStock(item.getProductId(), inv.getLocationId(), batch.getId(),
                                    toTake, true);
                        } else {
                            inventoryLockService.reserveStock(item.getProductId(), inv.getLocationId(), batch.getId(),
                                    toTake);
                        }

                        // Lưu bản ghi Phân bổ Lô FEFO thực tế (PickAllocation)
                        PickAllocation alloc = PickAllocation.builder()
                                .outboundOrderItem(item)
                                .productId(item.getProductId())
                                .locationId(inv.getLocationId())
                                .batchId(batch.getId())
                                .allocatedQty(toTake)
                                .pickedQty(0)
                                .status("ALLOCATED")
                                .createdAt(Instant.now())
                                .build();
                        PickAllocation savedAlloc = pickAllocationRepository.save(alloc);
                        item.getAllocations().add(savedAlloc);

                        if (stockReservationRepository != null && order.getId() != null && item.getId() != null) {
                            stockReservationRepository.save(com.wms.module.inventory.entity.StockReservation.builder()
                                    .outboundOrderId(order.getId())
                                    .outboundOrderItemId(item.getId())
                                    .locationId(inv.getLocationId())
                                    .productId(item.getProductId())
                                    .batchId(batch.getId())
                                    .reservedQty(toTake)
                                    .status("RESERVED")
                                    .expiresAt(Instant.now().plus(24, ChronoUnit.HOURS))
                                    .createdAt(Instant.now())
                                    .build());
                        }

                        remaining -= toTake;
                    }
                }

                if (remaining > 0) {
                    Product prod = productRepository.findById(item.getProductId()).orElse(null);
                    String prodName = prod != null ? prod.getName() : "ID " + item.getProductId();
                    String prodSku = prod != null ? prod.getSku() : "";
                    String unit = prod != null && prod.getUnit() != null ? prod.getUnit() : "đơn vị";
                    throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK,
                            String.format(
                                    "Không đủ tồn kho khả dụng để cấp phát FEFO cho sản phẩm '%s' (%s)! Thiếu: %d %s",
                                    prodName, prodSku, remaining, unit));
                }

                item.setAllocatedQty(required);
                item.setStatus("ALLOCATED");
            }
        }

        order.setStatus("ALLOCATED");
        order.setUpdatedAt(Instant.now());
    }

    @Transactional
    public OutboundOrderResponse allocateOutboundOrderFefo(Long id) {
        OutboundOrder order = outboundOrderRepository.findForUpdate(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy đơn xuất: " + id));
        if (warehouseAccessService != null) {
            warehouseAccessService.requireWarehouseAccess(order.getWarehouseId());
        }

        if (!"PENDING".equalsIgnoreCase(order.getStatus())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Chỉ có thể cấp phát đơn đang chờ duyệt!");
        }

        performFefoAllocation(order);
        OutboundOrder saved = outboundOrderRepository.save(order);

        if (notificationService != null) {
            notificationService.broadcast(NotificationMessage.builder()
                    .type("OUTBOUND_ORDER_ALLOCATED")
                    .title("Cấp Phát Lô FEFO " + order.getOrderCode())
                    .message("Đơn xuất " + order.getOrderCode()
                            + " đã được cấp phát tự động theo hạn dùng FEFO thành công.")
                    .severity("INFO")
                    .referenceCode(order.getOrderCode())
                    .warehouseId(saved.getWarehouseId())
                    .link("/outbound")
                    .build());
        }

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public String requestAllocation(Long id) {
        OutboundOrder order = outboundOrderRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy đơn xuất: " + id));
        if (warehouseAccessService != null) {
            warehouseAccessService.requireWarehouseAccess(order.getWarehouseId());
        }
        if (!"PENDING".equalsIgnoreCase(order.getStatus())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "Đơn xuất " + order.getOrderCode() + " hiện ở trạng thái " + order.getStatus()
                            + ", không ở trạng thái chờ phân bổ!");
        }
        String username = com.wms.module.identity.util.SecurityUtils.getCurrentUsername().orElse("operator");
        String requesterLabel = userRepository.findByUsername(username)
                .map(u -> (u.getFullName() != null && !u.getFullName().isBlank())
                        ? u.getFullName() + " (@" + username + ")"
                        : "@" + username)
                .orElse("@" + username);

        if (notificationService != null) {
            notificationService.broadcast(NotificationMessage.builder()
                    .type("OUTBOUND_ALLOCATION_REQUESTED")
                    .title("Yêu Cầu Phân Bổ Lô " + order.getOrderCode())
                    .message("Thủ kho " + requesterLabel + " yêu cầu phân bổ lô FEFO để lấy hàng cho đơn xuất "
                            + order.getOrderCode() + ".")
                    .severity("WARNING")
                    .referenceCode(order.getOrderCode())
                    .warehouseId(order.getWarehouseId())
                    .link("/outbound?soCode=" + order.getOrderCode())
                    .build());
        }
        return order.getOrderCode();
    }

    @Transactional
    public OutboundOrderResponse confirmPicking(Long id, ConfirmPickingRequest request) {
        OutboundOrder order = outboundOrderRepository.findForUpdate(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy đơn xuất: " + id));
        if (warehouseAccessService != null) {
            warehouseAccessService.requireWarehouseAccess(order.getWarehouseId());
        }

        if (!Set.of("ALLOCATED", "PICKING").contains(order.getStatus())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "Chỉ đơn ở trạng thái Đã Giữ Hàng (ALLOCATED) mới có thể chuyển sang Đang Lấy Hàng (PICKING)!");
        }

        order.setStatus("PICKING");
        order.setUpdatedAt(Instant.now());

        // Ghi nhận danh tính nhân viên nhặt hàng và ghi chú gom hàng vào lịch sử đơn
        // xuất (Audit Trail)
        if (request != null) {
            StringBuilder auditTrail = new StringBuilder();
            String existing = order.getNotes();
            if (request.getPickerName() != null && !request.getPickerName().isBlank()
                    && (existing == null || !existing.contains("[Thủ kho nhặt:"))) {
                auditTrail.append("[Thủ kho nhặt: ").append(request.getPickerName().trim()).append("]");
            }
            if (request.getNotes() != null && !request.getNotes().isBlank()) {
                if (auditTrail.length() > 0)
                    auditTrail.append(" ");
                auditTrail.append("[Ghi chú gom hàng: ").append(request.getNotes().trim()).append("]");
            }
            if (auditTrail.length() > 0) {
                if (existing != null && !existing.isBlank()) {
                    order.setNotes(existing + " | " + auditTrail);
                } else {
                    order.setNotes(auditTrail.toString());
                }
            }
        }

        // Tạo map số lượng thực nhặt theo từng pickAllocationId (chính xác từng bin/lô)
        // và fallback theo orderItemId
        Map<Long, Integer> allocPickedMap = new HashMap<>();
        Map<Long, Integer> itemPickedMap = new HashMap<>();
        if (request != null && request.getItems() != null) {
            for (ConfirmPickingRequest.ItemPickingRequest ipr : request.getItems()) {
                if (ipr.getPickedQty() != null && ipr.getPickedQty() < 0) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "Số lượng thực lấy không được âm!");
                }
                if (ipr.getPickAllocationId() != null && ipr.getPickedQty() != null) {
                    allocPickedMap.put(ipr.getPickAllocationId(), ipr.getPickedQty());
                } else if (ipr.getOrderItemId() != null && ipr.getPickedQty() != null) {
                    itemPickedMap.merge(ipr.getOrderItemId(), ipr.getPickedQty(), Integer::sum);
                }
            }
        }

        int grandTotalPicked = 0;
        if (order.getItems() != null) {
            List<com.wms.module.inventory.entity.StockReservation> orderReservations = (stockReservationRepository != null
                    && order.getId() != null)
                            ? stockReservationRepository.findByOutboundOrderId(order.getId())
                            : Collections.emptyList();

            for (OutboundOrderItem item : order.getItems()) {
                List<PickAllocation> allocations = pickAllocationRepository.findByOutboundOrderItemId(item.getId());
                boolean hasExplicitAllocMode = allocations != null
                        && allocations.stream().anyMatch(a -> allocPickedMap.containsKey(a.getId()));
                int requestedItemPickQty = itemPickedMap.getOrDefault(item.getId(), item.getAllocatedQty());
                if (!hasExplicitAllocMode && requestedItemPickQty > item.getAllocatedQty()) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST,
                            "Số lượng thực lấy (" + requestedItemPickQty
                                    + ") không được vượt quá số lượng đã cấp phát (" + item.getAllocatedQty() + ")!");
                }
                int totalItemPicked = 0;

                if (allocations != null) {
                    int remainingToPickForAllocations = requestedItemPickQty;
                    for (PickAllocation alloc : allocations) {
                        if (!"CANCELLED".equals(alloc.getStatus())) {
                            int allocatedQty = alloc.getAllocatedQty();
                            int actualPickQty;
                            if (hasExplicitAllocMode) {
                                int requestedAllocQty = allocPickedMap.getOrDefault(alloc.getId(), 0);
                                if (requestedAllocQty > allocatedQty) {
                                    throw new BusinessException(ErrorCode.BAD_REQUEST,
                                            "Số lượng thực lấy tại vị trí (" + requestedAllocQty
                                                    + ") vượt quá phân bổ (" + allocatedQty + ")!");
                                }
                                actualPickQty = requestedAllocQty;
                            } else {
                                actualPickQty = Math.min(allocatedQty, remainingToPickForAllocations);
                            }

                            // Nếu nhặt ít hơn phân bổ ban đầu (Short-picking), giải phóng phần dôi dư an
                            // toàn
                            if (actualPickQty < allocatedQty) {
                                int unpickedDiff = allocatedQty - actualPickQty;
                                inventoryLockService.releaseStock(
                                        alloc.getProductId(),
                                        alloc.getLocationId(),
                                        alloc.getBatchId(),
                                        unpickedDiff);
                                syncReservationOnPick(orderReservations, item.getId(), alloc, actualPickQty);
                                // Giữ allocatedQty > 0 để tuân thủ CHECK wms_pick_allocation_chk_1 khi
                                // actualPickQty == 0
                                if (actualPickQty == 0) {
                                    alloc.setStatus("CANCELLED");
                                    alloc.setPickedQty(0);
                                    alloc.setPickedAt(Instant.now());
                                    pickAllocationRepository.save(alloc);
                                    continue;
                                }
                                alloc.setAllocatedQty(actualPickQty);
                            } else {
                                syncReservationOnPick(orderReservations, item.getId(), alloc, actualPickQty);
                            }

                            alloc.setStatus("PICKING");
                            alloc.setPickedQty(actualPickQty);
                            alloc.setPickedAt(Instant.now());
                            pickAllocationRepository.save(alloc);
                            totalItemPicked += actualPickQty;
                            if (!hasExplicitAllocMode) {
                                remainingToPickForAllocations -= actualPickQty;
                            }
                        }
                    }
                }
                item.setAllocatedQty(totalItemPicked);
                item.setPickedQty(totalItemPicked);
                item.setStatus(totalItemPicked > 0 ? "PICKING" : "CANCELLED");
                grandTotalPicked += totalItemPicked;
            }
        }
        if (grandTotalPicked <= 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "Tổng số lượng thực lấy của cả đơn phải lớn hơn 0! Nếu không lấy được hàng, vui lòng hủy đơn xuất.");
        }

        OutboundOrder saved = outboundOrderRepository.save(order);

        if (notificationService != null) {
            notificationService.broadcast(NotificationMessage.builder()
                    .type("OUTBOUND_ORDER_PICKING")
                    .title("Xác Nhận Lấy Hàng " + order.getOrderCode())
                    .message("Đơn xuất " + order.getOrderCode() + " đã gom hàng xong, sẵn sàng đóng gói và xuất kho.")
                    .severity("INFO")
                    .referenceCode(order.getOrderCode())
                    .warehouseId(saved.getWarehouseId())
                    .link("/outbound")
                    .build());
        }

        return toResponse(saved);
    }

    private void syncReservationOnPick(
            List<com.wms.module.inventory.entity.StockReservation> reservations,
            Long itemId, PickAllocation alloc, int actualQty) {
        if (stockReservationRepository == null || reservations == null)
            return;
        for (var sr : reservations) {
            if ("RESERVED".equalsIgnoreCase(sr.getStatus())
                    && itemId.equals(sr.getOutboundOrderItemId())
                    && alloc.getLocationId().equals(sr.getLocationId())
                    && alloc.getBatchId().equals(sr.getBatchId())) {
                if (actualQty <= 0) {
                    sr.setStatus("RELEASED");
                } else {
                    sr.setReservedQty(actualQty);
                }
                stockReservationRepository.save(sr);
            }
        }
    }

    @Transactional
    public OutboundOrderResponse dispatchOutboundOrder(Long id) {
        OutboundOrder order = outboundOrderRepository.findForUpdate(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy đơn xuất: " + id));
        if (warehouseAccessService != null) {
            warehouseAccessService.requireWarehouseAccess(order.getWarehouseId());
        }
        if (!Set.of("PENDING", "ALLOCATED", "PICKING").contains(order.getStatus())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Đơn xuất đã hoàn tất hoặc không thể xuất kho!");
        }
        if (order.getItems() == null || order.getItems().isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Đơn xuất không có sản phẩm!");
        }
        boolean wasPicking = "PICKING".equalsIgnoreCase(order.getStatus());
        boolean missingAllocations = !wasPicking && order.getItems().stream()
                .allMatch(it -> pickAllocationRepository.findByOutboundOrderItemId(it.getId()).isEmpty());
        // Direct dispatch runs warehouse-scoped FEFO allocation for PENDING orders (or
        // legacy allocated orders without pick rows).
        if ("PENDING".equals(order.getStatus()) || missingAllocations) {
            performFefoAllocation(order);
            order = outboundOrderRepository.saveAndFlush(order);
        }
        Long currentUserId = com.wms.module.identity.util.SecurityUtils.getCurrentUserIdOrDefault(userRepository, 1L);
        boolean isRtv = isRtvOrderCode(order.getOrderCode());

        int totalOrderPicked = 0;
        for (OutboundOrderItem item : order.getItems()) {
            List<PickAllocation> allocations = pickAllocationRepository.findByOutboundOrderItemId(item.getId());
            int allocated = allocations.stream().filter(a -> !"CANCELLED".equals(a.getStatus()))
                    .mapToInt(PickAllocation::getAllocatedQty).sum();
            if (wasPicking && allocated == 0 && (item.getPickedQty() == null || item.getPickedQty() == 0)) {
                item.setAllocatedQty(0);
                item.setPickedQty(0);
                item.setStatus("CANCELLED");
                continue;
            }
            if (allocated <= 0 || (!wasPicking && allocated != item.getRequestedQty())) {
                throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK,
                        "Đơn hàng chưa có phân bổ hợp lệ hoặc chưa đủ số lượng yêu cầu để xuất!");
            }
            int totalPickedForItem = 0;
            for (PickAllocation alloc : allocations) {
                if ("CANCELLED".equals(alloc.getStatus()))
                    continue;
                int deduct = alloc.getPickedQty() > 0 ? alloc.getPickedQty() : alloc.getAllocatedQty();
                if (deduct <= 0)
                    continue;

                Inventory inv = inventoryRepository.findByProductLocationAndBatchForUpdate(
                        alloc.getProductId(), alloc.getLocationId(), alloc.getBatchId())
                        .orElseThrow(() -> new BusinessException(ErrorCode.INSUFFICIENT_STOCK,
                                "Không tìm thấy tồn kho đã phân bổ!"));
                boolean batchValid = isRtv
                        ? productBatchRepository.findById(alloc.getBatchId()).isPresent()
                        : productBatchRepository.findActiveBatchesOrderByExpiryAsc(item.getProductId(), LocalDate.now())
                                .stream().anyMatch(batch -> batch.getId().equals(alloc.getBatchId()));
                if (!item.getProductId().equals(alloc.getProductId())
                        || !isInWarehouse(inv, order.getWarehouseId(), isRtv)
                        || !batchValid || deduct <= 0 || inv.getOnHandQty() < deduct || inv.getReservedQty() < deduct) {
                    Product prod = productRepository.findById(item.getProductId()).orElse(null);
                    String prodName = prod != null ? prod.getName() : "ID " + item.getProductId();
                    throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK,
                            "Tồn kho thực tế hoặc số lượng giữ chỗ (Reserved) của sản phẩm '" + prodName
                                    + "' không đủ để xuất kho!");
                }
                inv.setOnHandQty(inv.getOnHandQty() - deduct);
                inv.setReservedQty(inv.getReservedQty() - deduct);
                inv.setLastUpdatedAt(Instant.now());
                inventoryRepository.saveAndFlush(inv);

                String ledgerNote = isRtv
                        ? "Xuất trả hàng nhà cung cấp (RTV): " + order.getOrderCode()
                        : "Xuất kho bán hàng (SO): " + order.getOrderCode();

                stockLedgerRepository.save(StockLedger.builder()
                        .transactionType("OUTBOUND").referenceCode(order.getOrderCode())
                        .locationId(inv.getLocationId()).productId(inv.getProductId()).batchId(inv.getBatchId())
                        .qtyChange(-deduct).balanceAfter(inv.getOnHandQty()).performedBy(currentUserId)
                        .notes(ledgerNote).createdAt(Instant.now()).build());
                alloc.setStatus("PICKED");
                alloc.setPickedQty(deduct);
                alloc.setPickedAt(Instant.now());
                pickAllocationRepository.save(alloc);
                totalPickedForItem += deduct;
            }
            item.setAllocatedQty(totalPickedForItem);
            item.setPickedQty(totalPickedForItem);
            item.setStatus("SHIPPED");
            totalOrderPicked += totalPickedForItem;
        }
        if (totalOrderPicked <= 0) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK,
                    "Đơn hàng không có sản phẩm nào đủ điều kiện xuất kho!");
        }
        if (stockReservationRepository != null && order.getId() != null) {
            for (var sr : stockReservationRepository.findByOutboundOrderId(order.getId())) {
                if ("RESERVED".equalsIgnoreCase(sr.getStatus())) {
                    sr.setStatus("PICKED");
                    stockReservationRepository.save(sr);
                }
            }
        }
        order.setStatus("DISPATCHED");
        order.setUpdatedAt(Instant.now());
        OutboundOrder saved = outboundOrderRepository.save(order);
        if (notificationService != null) {
            String notifTitle = isRtv ? "Xuất Trả Hàng (RTV) " + order.getOrderCode()
                    : "Xuất Kho " + order.getOrderCode();
            String notifMsg = isRtv
                    ? "Đã hoàn tất xuất trả hàng lỗi/QC cho nhà cung cấp và ghi sổ cái Stock Ledger."
                    : "Đã xuất đủ hàng và cập nhật tồn cuối kho.";
            notificationService.broadcast(NotificationMessage.builder()
                    .type("OUTBOUND_ORDER_DISPATCHED").title(notifTitle)
                    .message(notifMsg).severity("SUCCESS")
                    .referenceCode(order.getOrderCode())
                    .warehouseId(saved.getWarehouseId())
                    .link("/outbound").build());
        }
        return toResponse(saved);
    }

    @Transactional
    public OutboundOrderResponse cancelOutboundOrder(Long id) {
        OutboundOrder order = outboundOrderRepository.findForUpdate(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy đơn xuất: " + id));
        if (warehouseAccessService != null) {
            warehouseAccessService.requireWarehouseAccess(order.getWarehouseId());
        }

        if ("DISPATCHED".equalsIgnoreCase(order.getStatus())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "Đơn xuất đã hoàn tất xuất xưởng (DISPATCHED), không thể hủy!");
        }

        if ("CANCELLED".equalsIgnoreCase(order.getStatus())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Đơn xuất đã ở trạng thái hủy trước đó!");
        }

        boolean wasPicking = "PICKING".equalsIgnoreCase(order.getStatus());

        // Nếu đơn đã phân bổ (ALLOCATED hoặc PICKING), giải phóng số lượng đã giữ trong
        // Inventory
        if (order.getItems() != null) {
            for (OutboundOrderItem item : order.getItems()) {
                List<PickAllocation> allocations = pickAllocationRepository.findByOutboundOrderItemId(item.getId());
                if (allocations != null) {
                    for (PickAllocation alloc : allocations) {
                        if (!"CANCELLED".equalsIgnoreCase(alloc.getStatus()) && alloc.getAllocatedQty() > 0) {
                            inventoryLockService.releaseStock(
                                    alloc.getProductId(),
                                    alloc.getLocationId(),
                                    alloc.getBatchId(),
                                    alloc.getAllocatedQty());
                            alloc.setStatus("CANCELLED");
                            alloc.setPickedQty(0);
                            pickAllocationRepository.save(alloc);
                        }
                    }
                }
                item.setAllocatedQty(0);
                item.setPickedQty(0);
                item.setStatus("CANCELLED");
            }
        }
        if (stockReservationRepository != null && order.getId() != null) {
            for (var sr : stockReservationRepository.findByOutboundOrderId(order.getId())) {
                if ("RESERVED".equalsIgnoreCase(sr.getStatus())) {
                    sr.setStatus("RELEASED");
                    stockReservationRepository.save(sr);
                }
            }
        }

        if (wasPicking) {
            String putbackNote = "[YÊU CẦU TRẢ HÀNG VỀ KỆ - PUTBACK]: Đơn bị hủy khi đang lấy hàng (PICKING). Thủ kho cần chuyển hoàn hàng từ khu đệm Dock về lại các ô kệ ban đầu theo bảng kê.";
            String existingNotes = order.getNotes();
            order.setNotes(existingNotes != null && !existingNotes.isBlank() ? existingNotes + " | " + putbackNote
                    : putbackNote);
        }

        order.setStatus("CANCELLED");
        order.setUpdatedAt(Instant.now());
        OutboundOrder saved = outboundOrderRepository.save(order);

        if (notificationService != null) {
            String title = wasPicking
                    ? "Cảnh Báo Hủy Đơn Đang Lấy (Cần Putback): " + order.getOrderCode()
                    : "Hủy Đơn Xuất Kho " + order.getOrderCode();
            String message = wasPicking
                    ? "Đơn xuất " + order.getOrderCode()
                            + " bị hủy khi đang gom hàng. Thủ kho BẮT BUỘC trả hàng từ khu đệm Dock về lại các ô kệ ban đầu."
                    : "Đơn xuất " + order.getOrderCode()
                            + " đã được hủy thành công và giải phóng toàn bộ số lượng hàng giữ trước (Reserved).";
            String severity = wasPicking ? "ERROR" : "WARNING";

            notificationService.broadcast(NotificationMessage.builder()
                    .type("OUTBOUND_ORDER_CANCELLED")
                    .title(title)
                    .message(message)
                    .severity(severity)
                    .referenceCode(order.getOrderCode())
                    .warehouseId(saved.getWarehouseId())
                    .link("/outbound")
                    .build());
        }

        return toResponse(saved);
    }

    @Transactional
    public List<PickListItemResponse> generateFefoPickList(Long productId, int totalRequiredQty) {
        log.info("Bắt đầu sinh Pick List FEFO: ProductId={}, RequiredQty={}", productId, totalRequiredQty);

        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy sản phẩm"));

        boolean isFifo = "FIFO".equalsIgnoreCase(product.getOutboundStrategy());
        List<ProductBatch> activeBatches = isFifo
                ? productBatchRepository.findActiveBatchesOrderByFifoAsc(productId, LocalDate.now())
                : productBatchRepository.findActiveBatchesOrderByExpiryAsc(productId, LocalDate.now());
        if (activeBatches.isEmpty()) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK, "Sản phẩm không có lô hàng nào còn hạn sử dụng!");
        }

        List<PickListItemResponse> pickList = new ArrayList<>();
        int remainingToPick = totalRequiredQty;
        int stepOrder = 1;

        for (ProductBatch batch : activeBatches) {
            if (remainingToPick <= 0)
                break;

            List<Inventory> batchInvs = inventoryRepository.findByProductIdAndBatchId(productId, batch.getId());
            if (batchInvs == null || batchInvs.isEmpty()) {
                batchInvs = inventoryRepository.findAll().stream()
                        .filter(i -> i.getProductId().equals(productId) && i.getBatchId().equals(batch.getId()))
                        .toList();
            }

            Optional<Set<Long>> allowedOpt = warehouseAccessService != null
                    ? warehouseAccessService.getAllowedWarehouseIds()
                    : Optional.empty();
            List<Inventory> inventories = batchInvs.stream()
                    .filter(i -> i.getAvailableQty() > 0)
                    .filter(i -> {
                        Location l = locationRepository.findById(i.getLocationId()).orElse(null);
                        if (l == null) {
                            return allowedOpt.isEmpty();
                        }
                        if (!Boolean.TRUE.equals(l.getIsActive()) || isQuarantineLocation(l)) {
                            return false;
                        }
                        return allowedOpt.isEmpty()
                                || (l.getWarehouseId() != null && allowedOpt.get().contains(l.getWarehouseId()));
                    })
                    .toList();

            for (Inventory inv : inventories) {
                if (remainingToPick <= 0)
                    break;

                int available = inv.getAvailableQty();
                int takeQty = Math.min(available, remainingToPick);

                inventoryLockService.reserveStock(productId, inv.getLocationId(), batch.getId(), takeQty);

                Location loc = locationRepository.findById(inv.getLocationId()).orElse(null);
                String binBarcode = (loc != null) ? loc.getBinBarcode() : "LOC-" + inv.getLocationId();

                pickList.add(PickListItemResponse.builder()
                        .binBarcode(binBarcode)
                        .productSku(product.getSku())
                        .productName(product.getName())
                        .batchNumber(batch.getBatchNumber())
                        .expiryDate(batch.getExpiryDate())
                        .pickQty(takeQty)
                        .stepOrder(stepOrder++)
                        .build());

                remainingToPick -= takeQty;
            }
        }

        if (remainingToPick > 0) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK,
                    String.format("Không đủ tồn kho khả dụng! Thiếu: %d cái", remainingToPick));
        }

        log.info("Sinh Pick List thành công gồm {} điểm dừng", pickList.size());
        return pickList;
    }

    private static final DateTimeFormatter REQUIRED_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    /**
     * Parses UI strings ("yyyy-MM-dd HH:mm", "yyyy-MM-dd", or ISO-8601) into
     * LocalDateTime.
     */
    private LocalDateTime parseRequiredDate(String raw) {
        if (raw == null || raw.isBlank())
            return null;
        String trimmed = raw.trim();
        try {
            return LocalDateTime.parse(trimmed, REQUIRED_DATE_FORMAT);
        } catch (Exception ignored) {
        }
        try {
            return LocalDateTime.parse(trimmed, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        } catch (Exception ignored) {
        }
        try {
            return LocalDate.parse(trimmed, DateTimeFormatter.ISO_LOCAL_DATE).atTime(18, 0);
        } catch (Exception ignored) {
        }
        throw new BusinessException(ErrorCode.BAD_REQUEST,
                "Định dạng thời hạn giao hàng không hợp lệ (dùng YYYY-MM-DD HH:mm hoặc YYYY-MM-DD): " + trimmed);
    }

    private OutboundOrderResponse toResponse(OutboundOrder order) {
        return toResponses(Collections.singletonList(order)).get(0);
    }

    private List<OutboundOrderResponse> toResponses(List<OutboundOrder> orders) {
        Map<Long, Product> productMap = productRepository.findAll().stream()
                .collect(Collectors.toMap(Product::getId, p -> p, (a, b) -> a));
        Map<Long, Location> locationMap = locationRepository.findAll().stream()
                .collect(Collectors.toMap(Location::getId, l -> l, (a, b) -> a));
        Map<Long, ProductBatch> batchMap = productBatchRepository.findAll().stream()
                .collect(Collectors.toMap(ProductBatch::getId, b -> b, (a, b) -> a));
        Map<Long, Category> categoryMap = categoryRepository.findAll().stream()
                .collect(Collectors.toMap(Category::getId, c -> c, (a, b) -> a));
        Map<Long, User> userMap = userRepository.findAll().stream()
                .collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));

        LocalDate today = LocalDate.now();
        boolean showPrices = warehouseAccessService == null || warehouseAccessService.canViewPrices();

        return orders.stream().map(order -> {
            User user = userMap.get(order.getCreatedBy());

            List<OutboundOrderItemResponse> itemResponses = new ArrayList<>();
            if (order.getItems() != null) {
                for (OutboundOrderItem item : order.getItems()) {
                    Product prod = productMap.get(item.getProductId());
                    Category cat = (prod != null && prod.getCategoryId() != null)
                            ? categoryMap.get(prod.getCategoryId())
                            : null;

                    List<PickAllocation> allocations = pickAllocationRepository.findByOutboundOrderItemId(item.getId());
                    List<PickAllocationResponse> allocResponses = new ArrayList<>();

                    LocalDate earliestBatchExpiry = productBatchRepository
                            .findActiveBatchesOrderByExpiryAsc(item.getProductId(), today)
                            .stream()
                            .map(ProductBatch::getExpiryDate)
                            .filter(Objects::nonNull)
                            .findFirst()
                            .orElse(null);

                    if (allocations != null && !allocations.isEmpty()) {
                        for (PickAllocation a : allocations) {
                            Location loc = locationMap.get(a.getLocationId());
                            ProductBatch batch = batchMap.get(a.getBatchId());

                            Long daysRemaining = null;
                            if (batch != null && batch.getExpiryDate() != null) {
                                daysRemaining = ChronoUnit.DAYS.between(today, batch.getExpiryDate());
                            }
                            boolean nearest = batch != null && earliestBatchExpiry != null
                                    && earliestBatchExpiry.equals(batch.getExpiryDate());

                            allocResponses.add(PickAllocationResponse.builder()
                                    .id(a.getId())
                                    .outboundOrderItemId(a.getOutboundOrderItem().getId())
                                    .productId(a.getProductId())
                                    .productSku(prod != null ? prod.getSku() : "SKU-" + a.getProductId())
                                    .productName(prod != null ? prod.getName() : "Sản phẩm #" + a.getProductId())
                                    .locationId(a.getLocationId())
                                    .locationBarcode(loc != null ? loc.getBinBarcode() : "LOC-" + a.getLocationId())
                                    .zoneCode(loc != null ? loc.getZoneCode() : "")
                                    .batchId(a.getBatchId())
                                    .batchNumber(batch != null ? batch.getBatchNumber() : "BATCH-" + a.getBatchId())
                                    .expiryDate(batch != null ? batch.getExpiryDate() : null)
                                    .daysRemaining(daysRemaining)
                                    .isNearestExpiry(nearest)
                                    .allocatedQty(a.getAllocatedQty())
                                    .pickedQty(a.getPickedQty())
                                    .status(a.getStatus())
                                    .createdAt(a.getCreatedAt())
                                    .pickedAt(a.getPickedAt())
                                    .build());
                        }
                    }

                    itemResponses.add(OutboundOrderItemResponse.builder()
                            .id(item.getId())
                            .productId(item.getProductId())
                            .sku(prod != null ? prod.getSku() : "SKU-" + item.getProductId())
                            .barcode(prod != null ? prod.getBarcode() : "")
                            .productName(prod != null ? prod.getName() : "Sản phẩm #" + item.getProductId())
                            .categoryName(cat != null ? cat.getName() : "Chưa phân loại")
                            .unit(prod != null && prod.getUnit() != null ? prod.getUnit() : "")
                            .requestedQty(item.getRequestedQty())
                            .allocatedQty(item.getAllocatedQty())
                            .pickedQty(item.getPickedQty())
                            .unitPrice(showPrices ? item.getUnitPrice() : null)
                            .status(item.getStatus())
                            .createdAt(item.getCreatedAt())
                            .allocations(allocResponses)
                            .build());
                }
            }

            return OutboundOrderResponse.builder()
                    .id(order.getId())
                    .orderCode(order.getOrderCode())
                    .warehouseId(order.getWarehouseId())
                    .customerName(order.getCustomerName())
                    .status(order.getStatus())
                    .createdBy(order.getCreatedBy())
                    .createdByName(user != null ? user.getFullName() : "Nhân viên kho #" + order.getCreatedBy())
                    .notes(order.getNotes())
                    .requiredDate(order.getRequiredDate() != null ? order.getRequiredDate().format(REQUIRED_DATE_FORMAT)
                            : null)
                    .createdAt(order.getCreatedAt())
                    .updatedAt(order.getUpdatedAt())
                    .items(itemResponses)
                    .build();
        }).collect(Collectors.toList());
    }
}
