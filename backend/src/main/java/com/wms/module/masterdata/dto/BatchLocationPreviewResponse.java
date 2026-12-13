package com.wms.module.masterdata.dto;

import lombok.*;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BatchLocationPreviewResponse {
    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private String zoneCode;
    private String zoneName;
    private int startAisleIndex;
    private int startRackIndex;
    private int suggestedNextAisle;
    private int totalRacks;
    private int totalRequested;
    private int newCount;
    private int duplicateCount;
    private BigDecimal maxWeightKg;
    private List<String> sampleBarcodes;
    private List<String> duplicateBarcodes;
}

