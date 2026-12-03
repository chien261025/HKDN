package com.wms.module.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "wms_inventory_audit_item")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InventoryAuditItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "audit_id", nullable = false)
    private InventoryAudit audit;

    @Column(name = "location_id", nullable = false)
    private Long locationId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "batch_id")
    private Long batchId;

    @Column(name = "system_qty", nullable = false)
    private Integer systemQty;

    @Column(name = "counted_qty")
    private Integer countedQty;

    @Column(name = "first_count_qty")
    private Integer firstCountQty;

    @Column(name = "second_count_qty")
    private Integer secondCountQty;

    @Column(name = "is_verified")
    @Builder.Default
    private Boolean isVerified = false;

    @Column(name = "recounted_by")
    private Long recountedBy;

    @Column(name = "counted_by")
    private Long countedBy;

    @Column(name = "difference_qty", insertable = false, updatable = false)
    private Integer differenceQty;

    @Column(nullable = false, length = 30)
    @Builder.Default
    private String status = "PENDING"; // PENDING, MATCHED, DISCREPANCY, ADJUSTED

    @Column(name = "counter_notes")
    private String counterNotes;

    @Column(name = "counted_at")
    private Instant countedAt;
}
