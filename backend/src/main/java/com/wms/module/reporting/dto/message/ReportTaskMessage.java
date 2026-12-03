package com.wms.module.reporting.dto.message;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.Set;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReportTaskMessage implements Serializable {
    private UUID jobId;
    private String reportType; // RPT-LEDGER, RPT-INBOUND, RPT-EXPIRY, RPT-SLOTTING, RPT-FULFILLMENT
    private String requestedBy;
    private long requestedAtTimestamp;
    private Long createdBy;
    private String month;
    private Set<Long> allowedWarehouseIds;
    private Boolean includePrices;
}
