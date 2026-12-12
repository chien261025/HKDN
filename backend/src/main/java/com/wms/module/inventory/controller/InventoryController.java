package com.wms.module.inventory.controller;

import com.wms.common.response.ApiResponse;
import com.wms.module.inventory.dto.request.ReserveStockRequest;
import com.wms.module.inventory.entity.Inventory;
import com.wms.module.inventory.repository.InventoryRepository;
import com.wms.module.inventory.service.InventoryLockService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/inventory")
@RequiredArgsConstructor
@Tag(name = "4. Lõi Tồn Kho & Khóa Đồng Thời (Core Inventory)", description = "APIs tra cứu tồn thực tế và test Pessimistic Locking chống âm kho")
public class InventoryController {

    private final com.wms.module.inventory.service.InventoryQueryService inventoryQueryService;
    private final InventoryLockService inventoryLockService;
    private final com.wms.module.inventory.service.InventoryAuditService inventoryAuditService;
    private final com.wms.module.inventory.service.StockTransferService stockTransferService;
    private final com.wms.module.masterdata.repository.ProductRepository productRepository;
    private final com.wms.module.inventory.repository.InventoryRepository inventoryRepository;
    private final com.wms.module.masterdata.repository.LocationRepository locationRepository;
    private final com.wms.module.identity.service.WarehouseAccessService warehouseAccessService;

    @GetMapping
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasAnyRole('WAREHOUSE_MANAGER', 'OPERATOR') and @rbac.has(authentication, 'INVENTORY_VIEW'))")
    @Operation(summary = "Xem bảng cân đối tồn kho thực tế", description = "Trả về số lượng On-hand (vật lý), Reserved (đang giữ), Available (khả dụng) kèm thông tin chi tiết Sản phẩm, Ô kệ, Lô hàng")
    public ApiResponse<List<com.wms.module.inventory.dto.response.InventoryBalanceResponse>> getInventoryBalances(
            @RequestParam(required = false) Long warehouseId) {
        List<com.wms.module.inventory.dto.response.InventoryBalanceResponse> inventories = inventoryQueryService.getAllBalances(warehouseId);
        return ApiResponse.success("Lấy số dư tồn kho thành công!", inventories);
    }

    @GetMapping("/closing-balances")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasAnyRole('WAREHOUSE_MANAGER', 'OPERATOR') and @rbac.has(authentication, 'INVENTORY_VIEW'))")
    public ApiResponse<List<com.wms.module.order.dto.response.OutboundStockResponse>> getClosingBalances(
            @RequestParam(required = false) Long warehouseId) {
        return ApiResponse.success(inventoryQueryService.getClosingBalances(warehouseId));
    }

    @GetMapping("/alerts/safety-stock")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasAnyRole('WAREHOUSE_MANAGER', 'OPERATOR') and @rbac.has(authentication, 'INVENTORY_VIEW'))")
    @Operation(summary = "Cảnh báo Tồn kho an toàn & Điểm tái đặt hàng (Safety Stock Alert & ROP)",
               description = "Quét toàn bộ sản phẩm trong kho, phát hiện các mặt hàng có tồn khả dụng chạm ngưỡng Tồn an toàn hoặc Điểm đặt hàng lại (ROP).")
    public ApiResponse<List<com.wms.module.inventory.dto.response.SafetyStockAlertResponse>> getSafetyStockAlerts(
            @RequestParam(required = false) Long warehouseId) {
        List<com.wms.module.inventory.dto.response.SafetyStockAlertResponse> alerts = inventoryQueryService.getSafetyStockAlerts(warehouseId);
        return ApiResponse.success("Lấy danh sách cảnh báo tồn kho an toàn thành công!", alerts);
    }

    @GetMapping("/alerts/expiring")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasAnyRole('WAREHOUSE_MANAGER', 'OPERATOR') and @rbac.has(authentication, 'INVENTORY_VIEW'))")
    @Operation(summary = "Cảnh báo Lô hàng Hết hạn & Cận date (Expiring Batches - FEFO)",
               description = "Phát hiện các lô hàng đã quá hạn hoặc còn dưới 45 ngày sử dụng để ưu tiên xuất hàng FEFO hoặc cách ly.")
    public ApiResponse<List<com.wms.module.inventory.dto.response.ExpiringBatchAlertResponse>> getExpiringBatchAlerts(
            @RequestParam(required = false) Long warehouseId) {
        List<com.wms.module.inventory.dto.response.ExpiringBatchAlertResponse> alerts = inventoryQueryService.getExpiringBatchAlerts(warehouseId);
        return ApiResponse.success("Lấy danh sách cảnh báo hàng cận date / hết hạn thành công!", alerts);
    }

    @GetMapping("/alerts/slow-moving")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasAnyRole('WAREHOUSE_MANAGER', 'OPERATOR') and @rbac.has(authentication, 'INVENTORY_VIEW'))")
    @Operation(summary = "Cảnh báo Hàng tồn lâu & Chậm luân chuyển (Dead Stock / Slow-Moving)",
               description = "Phát hiện các mặt hàng nằm trong kho trên 45 ngày không phát sinh xuất bán, gây ứ đọng diện tích và vốn.")
    public ApiResponse<List<com.wms.module.inventory.dto.response.SlowMovingStockAlertResponse>> getSlowMovingStockAlerts(
            @RequestParam(required = false) Long warehouseId) {
        List<com.wms.module.inventory.dto.response.SlowMovingStockAlertResponse> alerts = inventoryQueryService.getSlowMovingStockAlerts(warehouseId);
        return ApiResponse.success("Lấy danh sách cảnh báo hàng tồn lâu thành công!", alerts);
    }

    @GetMapping("/ledger")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasRole('WAREHOUSE_MANAGER') and @rbac.has(authentication, 'STOCK_LEDGER_VIEW'))")
    @Operation(summary = "Lấy lịch sử sổ cái thẻ kho bất biến", description = "Truy vấn sổ cái chi tiết theo Mặt hàng, Vị trí, Lô hàng hoặc Mã giao dịch")
    public ApiResponse<List<com.wms.module.inventory.dto.response.StockLedgerResponse>> getRecentStockLedger(
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) Long locationId,
            @RequestParam(required = false) Long batchId,
            @RequestParam(required = false) String transactionType,
            @RequestParam(defaultValue = "100") int limit) {
        List<com.wms.module.inventory.dto.response.StockLedgerResponse> ledgers = inventoryQueryService.getTargetedLedgers(
                warehouseId, productId, locationId, batchId, transactionType, limit);
        return ApiResponse.success("Lấy sổ cái thẻ kho thành công!", ledgers);
    }

    @GetMapping("/ledger/reference/{referenceCode}")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasRole('WAREHOUSE_MANAGER') and @rbac.has(authentication, 'STOCK_LEDGER_VIEW'))")
    @Operation(summary = "Truy vấn sổ cái theo mã chứng từ tham chiếu", description = "Xem 2 vế đối ứng của lệnh điều chuyển hoặc toàn bộ chứng từ đơn xuất/nhập")
    public ApiResponse<List<com.wms.module.inventory.dto.response.StockLedgerResponse>> getLedgerByReference(
            @PathVariable String referenceCode) {
        List<com.wms.module.inventory.dto.response.StockLedgerResponse> ledgers = inventoryQueryService.getLedgersByReferenceCode(referenceCode);
        return ApiResponse.success("Lấy bút toán chứng từ thành công!", ledgers);
    }

    @PutMapping("/batches/{id}/quarantine")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasRole('WAREHOUSE_MANAGER') and @rbac.has(authentication, 'INVENTORY_VIEW'))")
    @Operation(summary = "Cách ly lô hàng (Quarantine Batch)", description = "Khóa lô hàng quá hạn hoặc có dấu hiệu hư hỏng, không cho phép cấp phát xuất kho")
    public ApiResponse<String> quarantineBatch(@PathVariable Long id, @RequestParam(required = false) String reason) {
        inventoryQueryService.quarantineBatch(id, reason);
        return ApiResponse.success("Đã chuyển lô hàng sang trạng thái CÁCH LY an toàn!", "QUARANTINE");
    }

    @GetMapping("/audit")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasAnyRole('WAREHOUSE_MANAGER', 'OPERATOR') and @rbac.has(authentication, 'AUDIT_VIEW'))")
    @Operation(summary = "Lấy danh sách các đợt kiểm kê kho", description = "Trả về các phiên kiểm kê mù định kỳ, có hỗ trợ lọc theo chi nhánh kho")
    public ApiResponse<List<com.wms.module.inventory.dto.response.InventoryAuditResponse>> getAllAudits(
            @RequestParam(required = false) Long warehouseId) {
        List<com.wms.module.inventory.dto.response.InventoryAuditResponse> audits = inventoryAuditService.getAllAudits(warehouseId);
        return ApiResponse.success("Lấy danh sách đợt kiểm kê thành công!", audits);
    }

    @GetMapping("/audit/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasAnyRole('WAREHOUSE_MANAGER', 'OPERATOR') and @rbac.has(authentication, 'AUDIT_VIEW'))")
    @Operation(summary = "Xem chi tiết một đợt kiểm kê kho", description = "Trả về thông tin phiên kiểm kê kèm danh sách ô kệ và kết quả đếm")
    public ApiResponse<com.wms.module.inventory.dto.response.InventoryAuditResponse> getAuditById(@PathVariable Long id) {
        com.wms.module.inventory.dto.response.InventoryAuditResponse audit = inventoryAuditService.getAuditById(id);
        return ApiResponse.success("Lấy thông tin đợt kiểm kê thành công!", audit);
    }

    @PostMapping("/audit/preview")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasRole('WAREHOUSE_MANAGER') and @rbac.has(authentication, 'AUDIT_CREATE'))")
    @Operation(summary = "Xem trước phạm vi kiểm kê kho", description = "Tính toán số lượng vị trí, SKU và dòng tồn kho theo cấu hình phạm vi")
    public ApiResponse<com.wms.module.inventory.dto.response.AuditScopePreviewResponse> previewScope(
            @Valid @RequestBody com.wms.module.inventory.dto.request.AuditScopePreviewRequest request) {
        com.wms.module.inventory.dto.response.AuditScopePreviewResponse preview = inventoryAuditService.previewScope(request);
        return ApiResponse.success("Tính toán phạm vi kiểm kê thành công!", preview);
    }

    @PostMapping("/audit")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasRole('WAREHOUSE_MANAGER') and @rbac.has(authentication, 'AUDIT_CREATE'))")
    @Operation(summary = "Khởi tạo đợt kiểm kê mới", description = "Tạo phiên kiểm kê theo phạm vi kho, Zone, Bin hoặc SKU")
    public ApiResponse<com.wms.module.inventory.dto.response.InventoryAuditResponse> createAudit(
            @Valid @RequestBody com.wms.module.inventory.dto.request.CreateAuditRequest request) {
        com.wms.module.inventory.dto.response.InventoryAuditResponse saved = inventoryAuditService.createAudit(request);
        return ApiResponse.success("Khởi tạo đợt kiểm kê thành công!", saved);
    }

    @PostMapping("/audit/{id}/count")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasAnyRole('WAREHOUSE_MANAGER', 'OPERATOR') and @rbac.has(authentication, 'AUDIT_COUNT'))")
    @Operation(summary = "Ghi nhận kết quả đếm kiểm kê thực tế tại ô kệ", 
               description = "Cập nhật số lượng đếm thực tế của kiểm kê mù, tính toán chênh lệch")
    public ApiResponse<com.wms.module.inventory.dto.response.InventoryAuditResponse> recordCount(
            @PathVariable Long id,
            @Valid @RequestBody com.wms.module.inventory.dto.request.RecordCountRequest request
    ) {
        com.wms.module.inventory.dto.response.InventoryAuditResponse saved = inventoryAuditService.recordCount(
                id, request.getItemId(), request.getLocationId(), request.getProductId(), request.getEffectiveCountedQty(), request.getNotes()
        );
        return ApiResponse.success("Ghi nhận số lượng đếm kiểm kê thành công!", saved);
    }

    @PostMapping("/audit/{id}/recount")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasAnyRole('WAREHOUSE_MANAGER', 'OPERATOR') and @rbac.has(authentication, 'AUDIT_COUNT'))")
    @Operation(summary = "Ghi nhận kết quả đếm lại dòng sai lệch", description = "Đếm lại vòng 2 và đối chiếu với số dư hệ thống")
    public ApiResponse<com.wms.module.inventory.dto.response.InventoryAuditResponse> recountItem(
            @PathVariable Long id,
            @Valid @RequestBody com.wms.module.inventory.dto.request.RecordCountRequest request
    ) {
        com.wms.module.inventory.dto.response.InventoryAuditResponse saved = inventoryAuditService.recountItem(
                id, request.getItemId(), request.getEffectiveCountedQty(), request.getNotes()
        );
        return ApiResponse.success("Ghi nhận kết quả đếm lại thành công!", saved);
    }

    @PutMapping("/audit/{id}/reconcile")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasRole('WAREHOUSE_MANAGER') and @rbac.has(authentication, 'AUDIT_APPROVE'))")
    @Operation(summary = "Phê duyệt đối soát cân chỉnh kiểm kê", description = "Duyệt kết quả kiểm kê, tự động sinh phiếu điều chỉnh kho và ghi sổ cái bất biến")
    public ApiResponse<com.wms.module.inventory.dto.response.InventoryAuditResponse> reconcileAudit(@PathVariable Long id) {
        com.wms.module.inventory.dto.response.InventoryAuditResponse saved = inventoryAuditService.reconcileAudit(id);
        return ApiResponse.success("Phê duyệt cân chỉnh kiểm kê và ghi sổ cái thành công!", saved);
    }

    @PutMapping("/audit/{id}/cancel")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasRole('WAREHOUSE_MANAGER') and @rbac.has(authentication, 'AUDIT_CREATE'))")
    @Operation(summary = "Hủy đợt kiểm kê", description = "Hủy đợt kiểm kê đang thực hiện hoặc chưa phê duyệt (khi tồn thực tế đã biến động)")
    public ApiResponse<com.wms.module.inventory.dto.response.InventoryAuditResponse> cancelAudit(
            @PathVariable Long id,
            @RequestParam(required = false, defaultValue = "Hủy đợt kiểm kê theo yêu cầu quản lý") String reason
    ) {
        return ApiResponse.success("Đã hủy đợt kiểm kê thành công!", inventoryAuditService.cancelAudit(id, reason));
    }

    @PostMapping("/reserve")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasRole('WAREHOUSE_MANAGER') and @rbac.has(authentication, 'INVENTORY_VIEW'))")
    @Operation(summary = "Giữ hàng thủ công với Khóa bi quan (Pessimistic Locking)",
               description = "Giữ hàng an toàn trong Database Transaction, chống Race Condition khi nhiều nhân viên cùng xuất 1 lúc")
    public ApiResponse<Map<String, Object>> reserveStock(@Valid @RequestBody ReserveStockRequest request) {
        log.info("API goi giu hang: ProductId={}, Loc={}, Batch={}, Qty={}, Ref={}, Reason={}",
                request.getProductId(), request.getLocationId(), request.getBatchId(),
                request.getRequestedQty(), request.getReferenceCode(), request.getReason());

        com.wms.module.masterdata.entity.Location loc = locationRepository.findById(request.getLocationId())
                .orElseThrow(() -> new com.wms.common.exception.BusinessException(
                        com.wms.common.exception.ErrorCode.NOT_FOUND, "Không tìm thấy vị trí ô kệ ID: " + request.getLocationId()));
        warehouseAccessService.requireWarehouseAccess(loc.getWarehouseId());

        inventoryLockService.reserveStock(
                request.getProductId(),
                request.getLocationId(),
                request.getBatchId(),
                request.getRequestedQty()
        );

        Inventory updated = inventoryQueryService.getInventory(
                request.getProductId(), request.getLocationId(), request.getBatchId()).orElseThrow();

        return ApiResponse.success("Khóa và giữ hàng thành công!", Map.of(
                "productId", request.getProductId(),
                "locationId", request.getLocationId(),
                "batchId", request.getBatchId(),
                "onHandQty", updated.getOnHandQty(),
                "reservedQty", updated.getReservedQty(),
                "availableQty", updated.getAvailableQty()
        ));
    }

    @PostMapping("/release")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasRole('WAREHOUSE_MANAGER') and @rbac.has(authentication, 'INVENTORY_VIEW'))")
    @Operation(summary = "Giải phóng giữ chỗ thủ công",
               description = "Nhả số lượng giữ chỗ thủ công (chặn giải phóng phần tồn đang gắn chặt với đơn xuất SO đang xử lý)")
    public ApiResponse<Map<String, Object>> releaseReservedStock(@Valid @RequestBody ReserveStockRequest request) {
        log.info("API giai phong giu cho: ProductId={}, Loc={}, Batch={}, Qty={}, Reason={}",
                request.getProductId(), request.getLocationId(), request.getBatchId(),
                request.getRequestedQty(), request.getReason());

        com.wms.module.masterdata.entity.Location loc = locationRepository.findById(request.getLocationId())
                .orElseThrow(() -> new com.wms.common.exception.BusinessException(
                        com.wms.common.exception.ErrorCode.NOT_FOUND, "Không tìm thấy vị trí ô kệ ID: " + request.getLocationId()));
        warehouseAccessService.requireWarehouseAccess(loc.getWarehouseId());

        Inventory updated = inventoryLockService.releaseManualStock(
                request.getProductId(),
                request.getLocationId(),
                request.getBatchId(),
                request.getRequestedQty()
        );

        return ApiResponse.success("Đã giải phóng giữ chỗ tồn kho thành công!", Map.of(
                "productId", request.getProductId(),
                "locationId", request.getLocationId(),
                "batchId", request.getBatchId(),
                "onHandQty", updated.getOnHandQty(),
                "reservedQty", updated.getReservedQty(),
                "availableQty", updated.getAvailableQty()
        ));
    }

    @GetMapping("/transfers")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasAnyRole('WAREHOUSE_MANAGER', 'OPERATOR') and @rbac.has(authentication, 'INVENTORY_TRANSFER'))")
    @Operation(summary = "Lấy lịch sử điều chuyển nội bộ giữa các ô kệ", description = "Trả về danh sách các đợt chuyển hàng trong kho (hỗ trợ lọc theo chi nhánh kho)")
    public ApiResponse<List<com.wms.module.inventory.dto.response.StockTransferResponse>> getAllTransfers(
            @RequestParam(required = false) Long warehouseId) {
        List<com.wms.module.inventory.dto.response.StockTransferResponse> transfers = stockTransferService.getAllTransfers(warehouseId);
        return ApiResponse.success("Lấy lịch sử điều chuyển thành công!", transfers);
    }

    @PostMapping("/transfers")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasAnyRole('WAREHOUSE_MANAGER', 'OPERATOR') and @rbac.has(authentication, 'INVENTORY_TRANSFER'))")
    @Operation(summary = "Thực hiện điều chuyển tồn kho giữa 2 ô kệ",
               description = "Trừ tồn ô nguồn, cộng tồn ô đích, khóa dòng dữ liệu chống race condition và tự động ghi 2 bút toán đối ứng vào sổ cái")
    public ApiResponse<com.wms.module.inventory.dto.response.StockTransferResponse> executeTransfer(
            @Valid @RequestBody com.wms.module.inventory.dto.request.CreateStockTransferRequest request) {
        com.wms.module.inventory.dto.response.StockTransferResponse response = stockTransferService.executeTransfer(request);
        return ApiResponse.success("Điều chuyển tồn kho thành công!", response);
    }
}

