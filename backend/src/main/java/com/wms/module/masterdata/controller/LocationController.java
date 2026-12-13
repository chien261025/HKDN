package com.wms.module.masterdata.controller;

import com.wms.common.response.ApiResponse;
import com.wms.module.masterdata.dto.*;
import com.wms.module.masterdata.entity.Location;
import com.wms.module.masterdata.service.LocationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/masterdata/locations")
@RequiredArgsConstructor
@Tag(name = "2. Master Data - Sơ đồ Vị trí Kho (Locations)", description = "APIs quản lý ô kệ, phân khu Zone, Dãy Aisle, Kệ Rack, Tầng Shelf")
public class LocationController {

    private final LocationService locationService;

    @GetMapping
    @Operation(summary = "Lấy danh sách ô kệ trong kho", description = "Trả về danh sách các ô kệ vật lý, hỗ trợ lọc theo warehouseId")
    public ApiResponse<List<Location>> getAllLocations(@RequestParam(required = false) Long warehouseId) {
        return ApiResponse.success("Lấy danh sách ô kệ thành công!", locationService.getAllLocations(warehouseId));
    }

    @GetMapping("/occupancy")
    @Operation(summary = "Sơ đồ ô kệ kèm dữ liệu tồn kho thực tế (Digital Twin)", description = "Trả về trạng thái thực tế của từng ô kệ: EMPTY, OCCUPIED, EXPIRING, RESERVED kèm chi tiết sản phẩm, lô hàng và hạn dùng")
    public ApiResponse<List<LocationOccupancyDto>> getLocationOccupancy() {
        return ApiResponse.success("Lấy sơ đồ ô kệ thời gian thực thành công!", locationService.getLocationOccupancy());
    }

    @GetMapping("/zone/{zoneCode}")
    @Operation(summary = "Lọc ô kệ theo Phân khu (Zone)", description = "VD: ZONE_A (Kho Khô), ZONE_B (Kho Mát)")
    public ApiResponse<List<Location>> getLocationsByZone(
            @Parameter(description = "Mã phân khu (ZONE_A hoặc ZONE_B)", example = "ZONE_A") @PathVariable String zoneCode) {
        return ApiResponse.success("Lấy danh sách ô kệ theo Zone " + zoneCode + " thành công!",
                locationService.getLocationsByZone(zoneCode));
    }

    @GetMapping("/barcode/{binBarcode}")
    @Operation(summary = "Tìm ô kệ theo mã vạch dán trên kệ", description = "VD: ZA-A01-R01-S01-B01")
    public ApiResponse<Location> getLocationByBarcode(
            @Parameter(description = "Mã vạch trên kệ", example = "ZA-A01-R01-S01-B01") @PathVariable String binBarcode) {
        return ApiResponse.success(locationService.getLocationByBarcode(binBarcode));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    @Operation(summary = "Khóa bảo trì hoặc mở khóa ô kệ", description = "Cập nhật trạng thái hoạt động is_active của ô kệ trong cơ sở dữ liệu")
    public ApiResponse<Location> updateLocationStatus(
            @PathVariable Long id,
            @RequestParam Boolean isActive) {
        boolean nextActive = Boolean.TRUE.equals(isActive);
        Location updated = locationService.updateLocationStatus(id, nextActive);
        String msg = nextActive
                ? "Đã mở khóa ô kệ " + updated.getBinBarcode() + " thành công!"
                : "Đã khóa bảo trì ô kệ " + updated.getBinBarcode() + " thành công!";
        return ApiResponse.success(msg, updated);
    }

    @GetMapping("/warehouse-stats")
    @Operation(summary = "Thống kê cấu trúc lưu trữ và tỷ lệ sử dụng ô theo chi nhánh kho",
               description = "Tính toán tổng phân khu, tổng ô kệ, ô thương mại hoạt động, ô đang chứa hàng (loại trừ ZONE_QUA khỏi mẫu số thương mại)")
    public ApiResponse<List<WarehouseStructureStatsResponse>> getWarehouseStructureStats(
            @RequestParam(required = false) Long warehouseId) {
        return ApiResponse.success("Lấy thống kê cấu trúc kho thành công!",
                locationService.getWarehouseStructureStats(warehouseId));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    @Operation(summary = "Tạo mới một vị trí ô kệ đơn lẻ",
               description = "Tạo 1 ô kệ mới trong phân khu, kiểm tra trùng tọa độ, trùng mã vạch và phạm vi kho")
    public ApiResponse<Location> createLocation(@Valid @RequestBody CreateLocationRequest request) {
        Location created = locationService.createLocation(request);
        return ApiResponse.success("Đã tạo ô kệ " + created.getBinBarcode() + " thành công!", created);
    }

    @PostMapping("/batch/preview")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    @Operation(summary = "Xem trước cấu hình tạo hàng loạt ô kệ (Aisle × Rack × Shelf × Bin)",
               description = "Tính toán tổng số ô mới, số ô trùng và sinh mẫu mã vạch trước khi lưu")
    public ApiResponse<BatchLocationPreviewResponse> previewBatchLocations(
            @Valid @RequestBody BatchLocationRequest request) {
        return ApiResponse.success("Đã tính toán xem trước cấu trúc ô kệ!",
                locationService.previewBatchLocations(request));
    }

    @PostMapping("/batch")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    @Operation(summary = "Tạo hàng loạt ô kệ theo cấu trúc phân cấp",
               description = "Sinh tự động toàn bộ bản ghi trong wms_location trong một giao dịch an toàn")
    public ApiResponse<List<Location>> createBatchLocations(
            @Valid @RequestBody BatchLocationRequest request) {
        List<Location> created = locationService.createBatchLocations(request);
        return ApiResponse.success("Đã tạo thành công " + created.size() + " vị trí ô kệ mới!", created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    @Operation(summary = "Cập nhật tải trọng tối đa, phân khu hoặc trạng thái ô kệ",
               description = "Chặn giảm tải trọng dưới trọng lượng hàng đang chứa và bảo vệ ô đã có lịch sử truy vết")
    public ApiResponse<Location> updateLocation(
            @PathVariable Long id,
            @Valid @RequestBody UpdateLocationRequest request) {
        Location updated = locationService.updateLocation(id, request);
        return ApiResponse.success("Đã cập nhật thông tin ô kệ " + updated.getBinBarcode() + " thành công!", updated);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    @Operation(summary = "Xóa ô kệ chưa phát sinh giao dịch",
               description = "Từ chối xóa ô cách ly hệ thống hoặc ô đã có tồn kho / lịch sử sổ cái / kiểm kê")
    public ApiResponse<String> deleteLocation(@PathVariable Long id) {
        locationService.deleteLocation(id);
        return ApiResponse.success("Đã xóa vị trí ô kệ thành công!", "DELETED");
    }
}
