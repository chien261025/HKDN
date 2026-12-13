package com.wms.module.masterdata.dto;

import lombok.*;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WarehouseStructureStatsResponse {
    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private String warehouseType;
    private String region;
    private Boolean isActive;
    private boolean structureReady;
    private int totalZones;
    private List<String> zonesList;
    private int totalBins;
    private int quarantineBins;
    private int commercialTotalBins;
    private int commercialActiveBins;
    private int occupiedCommercialBins;
    private int emptyCommercialBins;
    private int inactiveBins;
    private double utilizationRatePct;
    private BigDecimal currentStoredWeightKg;
    private BigDecimal totalCommercialWeightCapacityKg;
    private double weightUtilizationPct;
}

