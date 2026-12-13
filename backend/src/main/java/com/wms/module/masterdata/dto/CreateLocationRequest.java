package com.wms.module.masterdata.dto;

import jakarta.validation.constraints.*;
import lombok.*;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateLocationRequest {

    @NotNull(message = "Chi nhánh kho không được để trống")
    private Long warehouseId;

    @NotBlank(message = "Mã phân khu không được để trống")
    private String zoneCode;

    @NotBlank(message = "Mã dãy/lối đi (Aisle) không được để trống")
    @Size(max = 20, message = "Mã lối đi tối đa 20 ký tự")
    private String aisle;

    @NotBlank(message = "Mã dãy kệ (Rack) không được để trống")
    @Size(max = 20, message = "Mã kệ tối đa 20 ký tự")
    private String rack;

    @NotBlank(message = "Mã tầng kệ (Shelf) không được để trống")
    @Size(max = 20, message = "Mã tầng tối đa 20 ký tự")
    private String shelf;

    @NotBlank(message = "Mã ô lưu trữ (Bin) không được để trống")
    @Size(max = 20, message = "Mã ô tối đa 20 ký tự")
    private String bin;

    @NotNull(message = "Tải trọng tối đa không được để trống")
    @DecimalMin(value = "1.0", message = "Tải trọng tối đa tối thiểu phải là 1 kg")
    @DecimalMax(value = "50000.0", message = "Tải trọng tối đa mỗi ô không vượt quá 50.000 kg")
    private BigDecimal maxWeightKg;

    @Builder.Default
    private Boolean isActive = true;
}

