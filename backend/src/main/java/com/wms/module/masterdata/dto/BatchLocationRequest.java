package com.wms.module.masterdata.dto;

import jakarta.validation.constraints.*;
import lombok.*;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BatchLocationRequest {

    @NotNull(message = "Chi nhánh kho không được để trống")
    private Long warehouseId;

    @NotBlank(message = "Mã phân khu không được để trống")
    private String zoneCode;

    @NotNull(message = "Số lối đi (Aisle) không được để trống")
    @Min(value = 1, message = "Số lối đi tối thiểu là 1")
    @Max(value = 20, message = "Số lối đi tối đa mỗi đợt là 20")
    private Integer aisleCount;

    @NotNull(message = "Số dãy kệ / lối đi (Rack) không được để trống")
    @Min(value = 1, message = "Số dãy kệ tối thiểu là 1")
    @Max(value = 20, message = "Số dãy kệ tối đa mỗi lối là 20")
    private Integer racksPerAisle;

    @NotNull(message = "Số tầng / dãy kệ (Shelf) không được để trống")
    @Min(value = 1, message = "Số tầng tối thiểu là 1")
    @Max(value = 10, message = "Số tầng tối đa mỗi kệ là 10")
    private Integer shelvesPerRack;

    @NotNull(message = "Số ô / tầng (Bin) không được để trống")
    @Min(value = 1, message = "Số ô mỗi tầng tối thiểu là 1")
    @Max(value = 20, message = "Số ô mỗi tầng tối đa là 20")
    private Integer binsPerShelf;

    @Min(value = 1, message = "Số thứ tự lối đi bắt đầu phải >= 1")
    @Max(value = 99, message = "Số thứ tự lối đi bắt đầu tối đa 99")
    private Integer startAisleIndex;

    @Min(value = 1, message = "Số thứ tự kệ bắt đầu phải >= 1")
    @Max(value = 99, message = "Số thứ tự kệ bắt đầu tối đa 99")
    @Builder.Default
    private Integer startRackIndex = 1;

    @NotNull(message = "Tải trọng tối đa mỗi ô không được để trống")
    @DecimalMin(value = "1.0", message = "Tải trọng tối đa mỗi ô tối thiểu là 1 kg")
    @DecimalMax(value = "50000.0", message = "Tải trọng tối đa mỗi ô không vượt quá 50.000 kg")
    private BigDecimal maxWeightKg;

    @Builder.Default
    private Boolean skipDuplicates = false;
}

