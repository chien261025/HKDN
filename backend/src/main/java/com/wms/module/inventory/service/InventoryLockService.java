package com.wms.module.inventory.service;

import com.wms.common.exception.BusinessException;
import com.wms.common.exception.ErrorCode;
import com.wms.module.inventory.entity.Inventory;
import com.wms.module.inventory.entity.ProductBatch;
import com.wms.module.inventory.repository.InventoryRepository;
import com.wms.module.inventory.repository.ProductBatchRepository;
import com.wms.module.masterdata.entity.Location;
import com.wms.module.masterdata.repository.LocationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Locale;

@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryLockService {

    private final InventoryRepository inventoryRepository;
    private final ProductBatchRepository productBatchRepository;

    @Autowired(required = false)
    private LocationRepository locationRepository;

    @Autowired(required = false)
    private com.wms.module.inventory.repository.StockReservationRepository stockReservationRepository;

    /**
     * Giữ hàng an toàn chống Race Condition với Transaction ACID & Pessimistic Lock
     */
    @Transactional
    public void reserveStock(Long productId, Long locationId, Long batchId, int requestedQty) {
        reserveStock(productId, locationId, batchId, requestedQty, false);
    }

    /**
     * Giữ hàng có tùy chọn cho phép xuất trả NCC (RTV) đối với lô hàng cách ly hoặc hết hạn.
     */
    @Transactional
    public void reserveStock(Long productId, Long locationId, Long batchId, int requestedQty, boolean allowRtvNonActiveBatch) {
        log.info("Bat dau giu hang: Product={}, Loc={}, Batch={}, Qty={}, allowRtv={}", productId, locationId, batchId, requestedQty, allowRtvNonActiveBatch);

        if (requestedQty <= 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Số lượng giữ chỗ phải lớn hơn 0!");
        }

        // 1. Kiểm tra vị trí ô kệ đang hoạt động (không bị khóa bảo trì) và loại trừ khu cách ly với đơn xuất thương mại
        if (locationId != null && locationRepository != null) {
            Location loc = locationRepository.findById(locationId).orElse(null);
            if (loc != null && !Boolean.TRUE.equals(loc.getIsActive())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        String.format("Ô kệ %s đang bị khóa bảo trì, không thể giữ hàng xuất kho!", loc.getBinBarcode()));
            }
            if (!allowRtvNonActiveBatch && loc != null && loc.getZoneCode() != null
                    && loc.getZoneCode().toUpperCase(Locale.ROOT).contains("QUA")) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        String.format("Ô kệ %s thuộc khu cách ly (%s), không thể giữ hàng cho đơn xuất thương mại!",
                                loc.getBinBarcode(), loc.getZoneCode()));
            }
        }

        // 2. Kiểm tra tính hợp lệ của lô hàng (Bắt buộc ACTIVE & còn hạn với đơn xuất bán thông thường; RTV được phép xuất trả lô QUARANTINE/hết hạn)
        if (batchId != null) {
            ProductBatch batch = productBatchRepository.findById(batchId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy thông tin lô hàng: " + batchId));

            if (!allowRtvNonActiveBatch) {
                if (!"ACTIVE".equalsIgnoreCase(batch.getStatus())) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST,
                            String.format("Lô hàng %s đang ở trạng thái %s, nghiêm cấm giữ hàng hoặc cấp phát xuất kho!",
                                    batch.getBatchNumber(), batch.getStatus()));
                }

                if (batch.getExpiryDate() != null && batch.getExpiryDate().isBefore(LocalDate.now())) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST,
                            String.format("Lô hàng %s đã HẾT HẠN sử dụng (%s), không thể giữ hàng xuất bán!",
                                    batch.getBatchNumber(), batch.getExpiryDate()));
                }
            }
        }

        // 3. Kích hoạt SELECT FOR UPDATE: khóa dòng dữ liệu trong DB
        Inventory inventory = inventoryRepository.findByProductLocationAndBatchForUpdate(productId, locationId, batchId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy mặt hàng tại vị trí này"));

        // 4. Kiểm tra tồn kho khả dụng
        if (inventory.getAvailableQty() < requestedQty) {
            log.warn("Khong du ton kho kha dung: Available={}, Requested={}", inventory.getAvailableQty(), requestedQty);
            throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK,
                    String.format("Không đủ hàng khả dụng! Khả dụng: %d, Yêu cầu: %d", inventory.getAvailableQty(), requestedQty));
        }

        // 5. Tăng số lượng đã giữ (reserved_qty)
        inventory.setReservedQty(inventory.getReservedQty() + requestedQty);
        inventoryRepository.save(inventory);

        log.info("Giu hang thanh cong! Reserved moi={}", inventory.getReservedQty());
    }

    /**
     * Giải phóng số lượng tồn kho đã giữ (Reservation Release) theo đúng khóa Pessimistic Lock (product, location, batch)
     */
    @Transactional
    public void releaseStock(Long productId, Long locationId, Long batchId, int qtyToRelease) {
        log.info("Bat dau giai phong hang giu: Product={}, Loc={}, Batch={}, Qty={}", productId, locationId, batchId, qtyToRelease);
        if (qtyToRelease <= 0 || productId == null || locationId == null || batchId == null) {
            return;
        }

        Inventory inventory = inventoryRepository.findByProductLocationAndBatchForUpdate(productId, locationId, batchId)
                .orElse(null);

        if (inventory != null) {
            int currentReserved = inventory.getReservedQty() != null ? inventory.getReservedQty() : 0;
            int newReserved = Math.max(0, currentReserved - qtyToRelease);
            inventory.setReservedQty(newReserved);
            inventoryRepository.save(inventory);
            log.info("Giai phong hang thanh cong! LocationId={}, Reserved moi={}", inventory.getLocationId(), inventory.getReservedQty());
        } else {
            log.warn("Khong tim thay ban ghi ton kho chinh xac (Product={}, Loc={}, Batch={}) de giai phong giu hang.", productId, locationId, batchId);
        }
    }

    /**
     * Giải phóng giữ chỗ thủ công trong cùng Transaction + Pessimistic Lock (chống TOCTOU xóa nhầm giữ chỗ SO)
     */
    @Transactional
    public Inventory releaseManualStock(Long productId, Long locationId, Long batchId, int qtyToRelease) {
        if (qtyToRelease <= 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Số lượng giải phóng phải lớn hơn 0!");
        }
        Inventory inventory = inventoryRepository.findByProductLocationAndBatchForUpdate(productId, locationId, batchId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy dòng tồn kho tương ứng"));

        int currentReserved = inventory.getReservedQty() != null ? inventory.getReservedQty() : 0;
        int orderBoundReserved = 0;
        if (stockReservationRepository != null) {
            orderBoundReserved = stockReservationRepository
                    .findByLocationIdAndProductIdAndBatchId(locationId, productId, batchId)
                    .stream()
                    .filter(sr -> "RESERVED".equalsIgnoreCase(sr.getStatus()))
                    .mapToInt(sr -> sr.getReservedQty() != null ? sr.getReservedQty() : 0)
                    .sum();
        }
        int maxManualRelease = Math.max(0, currentReserved - orderBoundReserved);
        if (qtyToRelease > maxManualRelease) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    String.format("Chỉ có thể giải phóng tối đa %d đơn vị giữ chỗ thủ công (%d đơn vị đang gắn với đơn xuất SO). Vui lòng hủy/sửa đơn xuất nếu muốn nhả phần còn lại!",
                            maxManualRelease, orderBoundReserved));
        }

        inventory.setReservedQty(currentReserved - qtyToRelease);
        return inventoryRepository.save(inventory);
    }
}
