package com.wms.module.order.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateOutboundOrderRequest {

    private String orderCode;

    private Long warehouseId;

    private String customerName;
    @NotNull(message = "Vui lòng chọn đối tác nhận hàng của kho")
    @Positive(message = "Đối tác nhận hàng không hợp lệ")
    private Long partnerId;

    private String notes;

    private String requiredDate;

    @NotEmpty(message = "Danh sách sản phẩm xuất không được để trống")
    @Valid
    private List<ItemRequest> items;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ItemRequest {
        @NotNull(message = "ID sản phẩm không được để trống")
        private Long productId;

        @NotNull(message = "Số lượng yêu cầu xuất không được để trống")
        @Positive(message = "Số lượng xuất phải lớn hơn 0")
        private Integer requestedQty;

        private Integer allocatedQty;

        @DecimalMin(value = "0.00", inclusive = true, message = "Đơn giá xuất không được âm")
        private BigDecimal unitPrice;
    }
}
