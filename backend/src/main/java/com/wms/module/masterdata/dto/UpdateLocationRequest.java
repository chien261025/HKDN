package com.wms.module.masterdata.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import lombok.*;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateLocationRequest {

    @DecimalMin(value = "1.0", message = "Tải trọng tối đa phải từ 1 kg trở lên")
    @DecimalMax(value = "50000.0", message = "Tải trọng tối đa không vượt quá 50.000 kg")
    private BigDecimal maxWeightKg;

    private String zoneCode;

    private Boolean isActive;
}

