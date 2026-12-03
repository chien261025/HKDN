package com.wms.common.util;

import com.wms.common.exception.BusinessException;
import com.wms.common.exception.ErrorCode;

/**
 * Chuẩn hóa ánh xạ Điều kiện bảo quản (Storage Condition) -> Phân khu (Zone Code)
 * làm 1 nguồn sự thật duy nhất giữa Inbound, Putaway và StockTransfer.
 * <ul>
 *   <li>AMBIENT -> ZONE_A (Kho thường / Khô)</li>
 *   <li>COOL / COLD -> ZONE_B (Kho mát / Lạnh 2°C - 8°C)</li>
 *   <li>SECURE -> ZONE_C (Khu an ninh cao - thiết bị điện tử giá trị lớn)</li>
 *   <li>QUARANTINE / EXPIRED -> ZONE_QUA (Khu cách ly / Chờ hủy)</li>
 * </ul>
 */
public final class StorageConditionUtil {

    private StorageConditionUtil() {
    }

    public static String resolvePreferredZone(String storageCondition) {
        if (storageCondition == null || storageCondition.isBlank()) {
            return "ZONE_A";
        }
        String cond = storageCondition.trim().toUpperCase();
        return switch (cond) {
            case "COOL", "COLD" -> "ZONE_B";
            case "SECURE" -> "ZONE_C";
            case "QUARANTINE", "EXPIRED" -> "ZONE_QUA";
            default -> "ZONE_A";
        };
    }

    public static void validateBinCompatibility(
            String productName,
            String sku,
            String storageCondition,
            String targetZoneCode,
            String targetBinBarcode
    ) {
        String cond = storageCondition != null ? storageCondition.trim().toUpperCase() : "AMBIENT";
        String zone = targetZoneCode != null ? targetZoneCode.trim().toUpperCase() : "";

        boolean isQuarantineItem = "QUARANTINE".equals(cond) || "EXPIRED".equals(cond);
        if (!isQuarantineItem && zone.contains("QUA")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    String.format("Sản phẩm '%s' (%s) ở trạng thái thương mại bình thường (%s) không được phép cất trực tiếp vào Khu Cách Ly (%s)!",
                            productName, sku != null ? sku : "", cond, targetBinBarcode));
        }
        if (("COOL".equals(cond) || "COLD".equals(cond)) && !zone.contains("ZONE_B")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    String.format("Vi phạm điều kiện bảo quản! Sản phẩm '%s' (%s) yêu cầu kho mát/lạnh %s (2°C - 8°C tại ZONE_B). Không được phép xếp vào ô %s (%s)!",
                            productName, sku != null ? sku : "", cond, targetBinBarcode, targetZoneCode));
        }
        if ("SECURE".equals(cond) && !zone.contains("ZONE_C")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    String.format("Vi phạm quy tắc an ninh kho! Sản phẩm giá trị cao '%s' (%s) bắt buộc lưu tại Khu An Ninh Cao (ZONE_C). Không được phép xếp vào ô %s (%s)!",
                            productName, sku != null ? sku : "", targetBinBarcode, targetZoneCode));
        }
    }
}

