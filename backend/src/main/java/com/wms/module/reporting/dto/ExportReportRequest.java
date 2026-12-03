package com.wms.module.reporting.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Yêu cầu kích hoạt tác vụ xuất báo cáo dữ liệu lớn ngầm")
public class ExportReportRequest {

    @NotBlank(message = "Loại báo cáo không được để trống")
    @Schema(description = "Loại báo cáo (VD: RPT-LEDGER, RPT-INBOUND, RPT-EXPIRY, RPT-SLOTTING, RPT-FULFILLMENT)", example = "RPT-LEDGER")
    private String reportType;

    @Schema(description = "Kỳ tháng báo cáo (YYYY-MM)", example = "2026-12")
    private String month;

    @Schema(description = "ID kho cần lọc (tùy chọn)")
    private Long warehouseId;
}
