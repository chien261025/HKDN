package com.wms.module.inventory.repository;

import com.wms.module.inventory.entity.ProductBatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface ProductBatchRepository extends JpaRepository<ProductBatch, Long> {

    /**
     * Sắp xếp các lô hàng theo thứ tự Hạn sử dụng tăng dần (Hạn gần nhất lên đầu -> Hỗ trợ FEFO)
     * Chỉ chọn các lô đang ở trạng thái ACTIVE (loại trừ QUARANTINE, RECALLED, EXPIRED)
     * Đối với các lô không có HSD (expiryDate IS NULL), đẩy về cuối danh sách (NULLS LAST)
     */
    @Query("SELECT b FROM ProductBatch b WHERE b.productId = :productId AND b.status = 'ACTIVE' AND (b.expiryDate IS NULL OR b.expiryDate >= :currentDate) ORDER BY b.expiryDate ASC NULLS LAST, b.createdAt ASC, b.id ASC")
    List<ProductBatch> findActiveBatchesOrderByExpiryAsc(
            @Param("productId") Long productId,
            @Param("currentDate") LocalDate currentDate
    );

    /**
     * Sắp xếp các lô hàng theo thứ tự Nhập trước xuất trước (FIFO: Ngày sản xuất / Ngày tạo lô tăng dần)
     */
    @Query("SELECT b FROM ProductBatch b WHERE b.productId = :productId AND b.status = 'ACTIVE' AND (b.expiryDate IS NULL OR b.expiryDate >= :currentDate) ORDER BY b.manufactureDate ASC NULLS LAST, b.createdAt ASC, b.id ASC")
    List<ProductBatch> findActiveBatchesOrderByFifoAsc(
            @Param("productId") Long productId,
            @Param("currentDate") LocalDate currentDate
    );

    /**
     * Tìm các lô sắp hết hạn trong N ngày tới (Chỉ xét các lô đang ACTIVE và có quản lý HSD)
     */
    @Query("SELECT b FROM ProductBatch b WHERE b.status = 'ACTIVE' AND b.expiryDate IS NOT NULL AND b.expiryDate BETWEEN :today AND :targetDate ORDER BY b.expiryDate ASC")
    List<ProductBatch> findBatchesExpiringSoon(
            @Param("today") LocalDate today,
            @Param("targetDate") LocalDate targetDate
    );

    java.util.Optional<ProductBatch> findByProductIdAndBatchNumber(Long productId, String batchNumber);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM ProductBatch b WHERE b.id = :id")
    java.util.Optional<ProductBatch> findByIdForUpdate(@Param("id") Long id);

    List<ProductBatch> findByProductId(Long productId);
}
