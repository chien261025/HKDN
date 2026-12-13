package com.wms.module.order.controller;



import com.wms.common.response.ApiResponse;

import com.wms.module.masterdata.entity.Location;

import com.wms.module.order.dto.request.ReceiveInboundRequest;

import com.wms.module.order.dto.request.SuggestLocationRequest;

import com.wms.module.order.dto.response.PickListItemResponse;

import com.wms.module.order.entity.InboundOrder;

import com.wms.module.order.service.InboundService;

import com.wms.module.order.service.OutboundService;

import io.swagger.v3.oas.annotations.Operation;

import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import lombok.extern.slf4j.Slf4j;

import org.springframework.web.bind.annotation.*;



import java.util.List;



@Slf4j

@RestController

@RequestMapping("/orders")

@RequiredArgsConstructor

@Tag(name = "5. Điều Phối Đơn Hàng (Order Operations)", description = "APIs quản lý đơn nhập PO, xuất SO, thuật toán Put-away và FEFO")

public class OrderController {



    private final InboundService inboundService;

    private final OutboundService outboundService;

    private final com.wms.module.identity.service.WarehouseAccessService warehouseAccessService;

    @GetMapping("/inbound")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasAnyRole('WAREHOUSE_MANAGER', 'OPERATOR') and @rbac.has(authentication, 'PO_VIEW'))")
    @Operation(summary = "Lấy danh sách đơn nhập hàng PO", description = "Trả về danh sách đơn đặt mua hàng từ nhà cung cấp, hỗ trợ lọc theo kho")
    public ApiResponse<List<InboundOrder>> getAllInboundOrders(@RequestParam(required = false) Long warehouseId) {
        boolean showPrice = warehouseAccessService.canViewPrices();
        List<InboundOrder> orders = inboundService.getAllInboundOrders(warehouseId);
        if (showPrice) {
            return ApiResponse.success("Lấy danh sách đơn nhập kho thành công!", orders);
        }
        List<InboundOrder> sanitized = orders.stream().map(o -> maskInboundPrices(o)).toList();
        return ApiResponse.success("Lấy danh sách đơn nhập kho thành công!", sanitized);
    }

    private InboundOrder maskInboundPrices(InboundOrder o) {
        List<com.wms.module.order.entity.InboundOrderItem> maskedItems = o.getItems() == null ? List.of()
                : o.getItems().stream().map(it -> {
                    com.wms.module.masterdata.entity.Product maskedProd = null;
                    if (it.getProduct() != null) {
                        var sp = it.getProduct();
                        maskedProd = com.wms.module.masterdata.entity.Product.builder()
                                .id(sp.getId()).sku(sp.getSku()).barcode(sp.getBarcode()).name(sp.getName())
                                .description(sp.getDescription()).categoryId(sp.getCategoryId()).supplierId(sp.getSupplierId())
                                .unit(sp.getUnit()).brand(sp.getBrand()).origin(sp.getOrigin()).imageUrl(sp.getImageUrl())
                                .storageCondition(sp.getStorageCondition()).weightKg(sp.getWeightKg())
                                .lengthCm(sp.getLengthCm()).widthCm(sp.getWidthCm()).heightCm(sp.getHeightCm())
                                .safetyStock(sp.getSafetyStock()).reorderPoint(sp.getReorderPoint()).maxStock(sp.getMaxStock())
                                .businessStatus(sp.getBusinessStatus())
                                .isBatchManaged(sp.getIsBatchManaged()).isExpiryManaged(sp.getIsExpiryManaged())
                                .shelfLifeDays(sp.getShelfLifeDays()).outboundStrategy(sp.getOutboundStrategy())
                                .packagingUnit(sp.getPackagingUnit()).conversionRate(sp.getConversionRate())
                                .isActive(sp.getIsActive()).deletedAt(sp.getDeletedAt())
                                .purchasePrice(null).sellingPrice(null).build();
                    }
                    return com.wms.module.order.entity.InboundOrderItem.builder()
                            .id(it.getId()).productId(it.getProductId()).product(maskedProd)
                            .productBatchId(it.getProductBatchId()).batchNumber(it.getBatchNumber())
                            .manufactureDate(it.getManufactureDate()).expiryDate(it.getExpiryDate())
                            .expectedQty(it.getExpectedQty()).receivedQty(it.getReceivedQty())
                            .rejectedQty(it.getRejectedQty()).stockedQty(it.getStockedQty())
                            .overDeliveryTolerancePct(it.getOverDeliveryTolerancePct())
                            .unitPrice(null).status(it.getStatus()).createdAt(it.getCreatedAt()).build();
                }).toList();
        return InboundOrder.builder()
                .id(o.getId()).orderCode(o.getOrderCode()).warehouseId(o.getWarehouseId())
                .supplierId(o.getSupplierId()).supplier(o.getSupplier()).status(o.getStatus())
                .createdBy(o.getCreatedBy()).notes(o.getNotes()).expectedDate(o.getExpectedDate())
                .createdAt(o.getCreatedAt()).updatedAt(o.getUpdatedAt()).items(maskedItems).build();
    }



    @PostMapping("/inbound")

    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasRole('WAREHOUSE_MANAGER') and @rbac.has(authentication, 'PO_CREATE'))")

    @Operation(summary = "Tạo mới đơn nhập hàng PO", description = "Tạo mới đơn nhập hàng từ nhà cung ứng với danh sách sản phẩm và số lượng")

    public ApiResponse<InboundOrder> createInboundOrder(@Valid @RequestBody com.wms.module.order.dto.request.CreateInboundOrderRequest request) {
        InboundOrder order = inboundService.createInboundOrder(request);
        if (!warehouseAccessService.canViewPrices()) {
            order = maskInboundPrices(order);
        }
        return ApiResponse.success("Tạo đơn nhập kho thành công!", order);
    }

    @PutMapping("/inbound/{id}/receive")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasAnyRole('WAREHOUSE_MANAGER', 'OPERATOR') and @rbac.has(authentication, 'PO_RECEIVE'))")
    @Operation(summary = "Ghi số thực nhận, số lỗi và lô theo từng dòng PO")
    public ApiResponse<InboundOrder> receiveInboundOrder(@PathVariable Long id, @Valid @RequestBody ReceiveInboundRequest request) {
        InboundOrder order = inboundService.receiveInboundOrder(id, request);
        if (!warehouseAccessService.canViewPrices()) {
            order = maskInboundPrices(order);
        }
        return ApiResponse.success("Tiếp nhận đơn hàng nhập kho thành công!", order);
    }

    @PutMapping("/inbound/{id}/close")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasRole('WAREHOUSE_MANAGER') and @rbac.has(authentication, 'PO_CREATE'))")
    @Operation(summary = "Đóng đơn nhập kho và hủy phần thừa")
    public ApiResponse<InboundOrder> closeInboundOrder(
            @PathVariable Long id,
            @RequestParam(required = false, defaultValue = "Vượt sức chứa kho") String reason) {
        InboundOrder order = inboundService.closeInboundOrder(id, reason);
        if (!warehouseAccessService.canViewPrices()) {
            order = maskInboundPrices(order);
        }
        return ApiResponse.success("Đóng đơn nhập kho thành công!", order);
    }

    @PostMapping("/inbound/putaway")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasAnyRole('WAREHOUSE_MANAGER', 'OPERATOR') and @rbac.has(authentication, 'PO_PUTAWAY'))")
    @Operation(summary = "Thực hiện cất hàng lên ô kệ (Put-away Execution)",
               description = "Chuyển hàng từ khu đệm Staging lên ô kệ, tăng số lượng On-hand và ghi sổ cái bất biến.")
    public ApiResponse<InboundOrder> executePutaway(@Valid @RequestBody com.wms.module.order.dto.request.ExecutePutawayRequest request) {
        InboundOrder order = inboundService.executePutaway(request);
        if (!warehouseAccessService.canViewPrices()) {
            order = maskInboundPrices(order);
        }
        return ApiResponse.success("Cất hàng lên ô kệ thành công!", order);
    }

    @GetMapping("/outbound")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasAnyRole('WAREHOUSE_MANAGER', 'OPERATOR') and @rbac.has(authentication, 'SO_VIEW'))")
    @Operation(summary = "Lấy danh sách đơn xuất hàng SO", description = "Trả về danh sách đơn bán hàng xuất kho, hỗ trợ lọc theo warehouseId")
    public ApiResponse<List<com.wms.module.order.dto.response.OutboundOrderResponse>> getAllOutboundOrders(
            @RequestParam(required = false) Long warehouseId) {
        return ApiResponse.success("Lấy danh sách đơn xuất kho thành công!", outboundService.getAllOutboundOrders(warehouseId));
    }

    @GetMapping("/outbound/partners")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasAnyRole('WAREHOUSE_MANAGER', 'OPERATOR') and @rbac.hasAny(authentication, 'SO_VIEW', 'INVENTORY_VIEW'))")
    public ApiResponse<List<com.wms.module.masterdata.entity.Supplier>> getOutboundPartners(
            @RequestParam(required = false) Long warehouseId) {
        return ApiResponse.success(outboundService.getWarehousePartners(warehouseId));
    }

    @GetMapping("/outbound/available-products")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasAnyRole('WAREHOUSE_MANAGER', 'OPERATOR') and @rbac.hasAny(authentication, 'SO_VIEW', 'INVENTORY_VIEW'))")
    public ApiResponse<List<com.wms.module.order.dto.response.OutboundStockResponse>> getOutboundProducts(
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(defaultValue = "false") boolean includeUnavailable) {
        return ApiResponse.success("Danh sách sản phẩm có thể xuất kho", outboundService.getStockProducts(warehouseId, includeUnavailable));
    }



    @PostMapping("/outbound")

    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasRole('WAREHOUSE_MANAGER') and @rbac.has(authentication, 'SO_CREATE'))")

    @Operation(summary = "Tạo mới đơn xuất hàng SO", description = "Tạo mới đơn xuất hàng bán cho khách hàng")

    public ApiResponse<com.wms.module.order.dto.response.OutboundOrderResponse> createOutboundOrder(@Valid @RequestBody com.wms.module.order.dto.request.CreateOutboundOrderRequest request) {

        return ApiResponse.success("Tạo đơn xuất kho thành công!", outboundService.createOutboundOrder(request));

    }



    @PutMapping("/outbound/{id}/allocate-fefo")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasRole('WAREHOUSE_MANAGER') and @rbac.has(authentication, 'SO_CREATE'))")
    @Operation(summary = "Thuật toán cấp phát lô tự động theo FEFO cho đơn xuất SO", 
               description = "Tự động phân bổ các lô hàng có hạn sử dụng gần nhất (First Expired, First Out) và khóa giữ tồn kho an toàn.")
    public ApiResponse<com.wms.module.order.dto.response.OutboundOrderResponse> allocateOutboundOrderFefo(@PathVariable Long id) {
        return ApiResponse.success("Cấp phát lô hàng theo FEFO và khóa tồn thành công!", outboundService.allocateOutboundOrderFefo(id));
    }

    @PostMapping("/outbound/{id}/request-allocation")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasAnyRole('WAREHOUSE_MANAGER', 'OPERATOR') and @rbac.hasAny(authentication, 'SO_VIEW', 'SO_PICK'))")
    @Operation(summary = "Thủ kho gửi thông báo yêu cầu Quản lý phân bổ lô FEFO",
               description = "Phát thông báo thời gian thực (SSE + chuông báo) tới Quản lý kho phụ trách chi nhánh và Admin.")
    public ApiResponse<String> requestOutboundAllocation(@PathVariable Long id) {
        String orderCode = outboundService.requestAllocation(id);
        return ApiResponse.success("Đã gửi yêu cầu phân bổ lô FEFO cho đơn " + orderCode + " tới Quản lý kho!", orderCode);
    }

    @PutMapping(value = {"/outbound/{id}/confirm-picking", "/outbound/{id}/start-picking"})
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasAnyRole('WAREHOUSE_MANAGER', 'OPERATOR') and @rbac.has(authentication, 'SO_PICK'))")
    @Operation(summary = "Xác nhận hoàn tất lấy hàng (Picking Confirmation)",
               description = "Chuyển trạng thái đơn sang PICKING khi nhân viên bắt đầu hoặc hoàn tất nhặt hàng theo lộ trình ô kệ.")
    public ApiResponse<com.wms.module.order.dto.response.OutboundOrderResponse> confirmPickingOutboundOrder(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) com.wms.module.order.dto.request.ConfirmPickingRequest request) {
        return ApiResponse.success("Xác nhận lấy hàng thành công!", outboundService.confirmPicking(id, request));
    }



    @PutMapping("/outbound/{id}/dispatch")

    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasAnyRole('WAREHOUSE_MANAGER', 'OPERATOR') and @rbac.has(authentication, 'SO_DISPATCH'))")

    @Operation(summary = "Xuất kho và bàn giao vận chuyển đơn SO", description = "Chuyển trạng thái đơn thành DISPATCHED")

    public ApiResponse<com.wms.module.order.dto.response.OutboundOrderResponse> dispatchOutboundOrder(@PathVariable Long id) {

        return ApiResponse.success("Xuất kho và bàn giao vận chuyển thành công!", outboundService.dispatchOutboundOrder(id));

    }



    @PutMapping("/outbound/{id}/cancel")

    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasRole('WAREHOUSE_MANAGER') and @rbac.has(authentication, 'SO_CREATE'))")

    @Operation(summary = "Hủy đơn xuất kho và giải phóng hàng đã giữ (Release Reservation)",

               description = "Hủy đơn SO và tự động giải phóng toàn bộ số lượng tồn kho đã khóa giữ (Reserved Qty).")

    public ApiResponse<com.wms.module.order.dto.response.OutboundOrderResponse> cancelOutboundOrder(@PathVariable Long id) {

        return ApiResponse.success("Hủy đơn xuất kho và giải phóng hàng thành công!", outboundService.cancelOutboundOrder(id));

    }



    @PostMapping("/inbound/suggest-location")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasAnyRole('WAREHOUSE_MANAGER', 'OPERATOR') and @rbac.hasAny(authentication, 'PO_VIEW', 'PO_PUTAWAY'))")
    @Operation(summary = "Thuật toán gợi ý ô kệ cất hàng (Put-away Algorithm)",

               description = "Nhập phân khu và trọng lượng. Hệ thống tự động phân tích: nếu hàng nặng (>100kg) sẽ ưu tiên xếp vào tầng trệt S01 để an toàn.")

    public ApiResponse<Location> suggestPutAwayLocation(@Valid @RequestBody SuggestLocationRequest request) {

        Location location = inboundService.suggestOptimalPutAwayLocation(
                request.getWarehouseId(),
                request.getPreferredZone(),
                request.getTotalWeightKg(),
                request.getExcludeLocationIds());

        return ApiResponse.success("Gợi ý ô kệ cất hàng tối ưu thành công!", location);

    }

}

