package com.wms.module.masterdata.service.impl;

import com.wms.common.exception.BusinessException;
import com.wms.common.exception.ErrorCode;
import com.wms.module.identity.service.WarehouseAccessService;
import com.wms.module.inventory.entity.Inventory;
import com.wms.module.inventory.repository.InventoryRepository;
import com.wms.module.masterdata.entity.Location;
import com.wms.module.masterdata.entity.Warehouse;
import com.wms.module.masterdata.repository.LocationRepository;
import com.wms.module.masterdata.repository.WarehouseRepository;
import com.wms.module.masterdata.service.WarehouseService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class WarehouseServiceImpl implements WarehouseService {

    private final WarehouseRepository warehouseRepository;
    private final LocationRepository locationRepository;
    private final InventoryRepository inventoryRepository;
    private final WarehouseAccessService warehouseAccessService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.wms.module.order.repository.InboundOrderRepository inboundOrderRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.wms.module.order.repository.OutboundOrderRepository outboundOrderRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.wms.module.identity.repository.UserWarehouseAccessRepository userWarehouseAccessRepository;

    @Override
    @Transactional(readOnly = true)
    public List<Warehouse> getAllWarehouses() {
        var allowedOpt = warehouseAccessService.getAllowedWarehouseIds();
        List<Warehouse> all = warehouseRepository.findAll();
        if (allowedOpt.isEmpty()) {
            return all;
        }
        return all.stream().filter(w -> allowedOpt.get().contains(w.getId())).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Warehouse getWarehouseById(Long id) {
        warehouseAccessService.requireWarehouseAccess(id);
        return warehouseRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy kho hàng với ID: " + id));
    }

    @Override
    public Warehouse createWarehouse(Warehouse warehouse) {
        if (warehouse.getName() == null || warehouse.getName().isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Tên kho hàng không được để trống!");
        }
        if (warehouse.getCode() == null || warehouse.getCode().isBlank()) {
            warehouse.setCode("WH" + String.format("%02d", warehouseRepository.count() + 1));
        } else {
            if (warehouseRepository.findByCode(warehouse.getCode()).isPresent()) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "Mã kho hàng đã tồn tại: " + warehouse.getCode());
            }
        }
        if (warehouse.getTrustedIps() != null && !warehouse.getTrustedIps().isBlank()) {
            if (!warehouseAccessService.isAdmin()) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "Chỉ Quản trị viên (ADMIN) mới có quyền cấu hình dải IP tin cậy cho kho!");
            }
            warehouse.setTrustedIps(com.wms.module.identity.util.DeviceDetectorUtil.validateTrustedIps(warehouse.getTrustedIps()));
        }
        warehouse.setCode(warehouse.getCode().trim().toUpperCase());
        warehouse.setWarehouseType(normalizeWarehouseType(warehouse.getWarehouseType()));
        warehouse.setRegion(normalizeRegion(warehouse.getRegion()));
        warehouse.setCreatedAt(Instant.now());
        warehouse.setUpdatedAt(Instant.now());
        if (warehouse.getIsActive() == null) {
            warehouse.setIsActive(true);
        }
        Warehouse saved = warehouseRepository.save(warehouse);
        assignManagerAccess(warehouse.getManagerId(), saved);

        // Tự động khởi tạo ô kệ cách ly mặc định ZONE_QUA cho chi nhánh kho mới (đồng bộ với seed WH01-WH04)
        String quaBarcode = saved.getCode() + "-ZQ-QUA-R99-S01-B99";
        if (locationRepository.findByBinBarcode(quaBarcode).isEmpty()) {
            locationRepository.save(Location.builder()
                    .warehouseId(saved.getId())
                    .zoneCode("ZONE_QUA")
                    .aisle("QUA")
                    .rack("R99")
                    .shelf("S01")
                    .bin("B99")
                    .binBarcode(quaBarcode)
                    .maxWeightKg(java.math.BigDecimal.valueOf(5000.00))
                    .isActive(true)
                    .build());
        }
        return saved;
    }

    @Override
    public Warehouse updateWarehouse(Long id, Warehouse warehouseUpdate) {
        Warehouse existing = getWarehouseById(id);
        if (warehouseUpdate.getName() != null && !warehouseUpdate.getName().isBlank()) {
            existing.setName(warehouseUpdate.getName());
        }
        if (warehouseUpdate.getAddress() != null) {
            existing.setAddress(warehouseUpdate.getAddress());
        }
        if (warehouseUpdate.getContactPhone() != null) {
            existing.setContactPhone(warehouseUpdate.getContactPhone());
        }
        if (warehouseUpdate.getTrustedIps() != null) {
            String newIps = warehouseUpdate.getTrustedIps().trim();
            String oldIps = existing.getTrustedIps() != null ? existing.getTrustedIps().trim() : "";
            if (!newIps.equals(oldIps)) {
                if (!warehouseAccessService.isAdmin()) {
                    throw new BusinessException(ErrorCode.FORBIDDEN, "Chỉ Quản trị viên (ADMIN) mới có quyền thay đổi dải IP tin cậy của kho!");
                }
                existing.setTrustedIps(com.wms.module.identity.util.DeviceDetectorUtil.validateTrustedIps(newIps));
            }
        }
        if (warehouseUpdate.getWarehouseType() != null && !warehouseUpdate.getWarehouseType().isBlank()) {
            existing.setWarehouseType(normalizeWarehouseType(warehouseUpdate.getWarehouseType()));
        }
        if (warehouseUpdate.getRegion() != null && !warehouseUpdate.getRegion().isBlank()) {
            existing.setRegion(normalizeRegion(warehouseUpdate.getRegion()));
        }
        if (warehouseUpdate.getIsActive() != null) {
            if (Boolean.FALSE.equals(warehouseUpdate.getIsActive())) {
                ensureWarehouseCanDeactivate(id, existing.getCode());
            }
            existing.setIsActive(warehouseUpdate.getIsActive());
        }
        existing.setUpdatedAt(Instant.now());
        Warehouse saved = warehouseRepository.save(existing);
        assignManagerAccess(warehouseUpdate.getManagerId(), saved);
        return saved;
    }

    private String normalizeWarehouseType(String type) {
        if (type == null || type.isBlank()) return "DISTRIBUTION";
        String upper = type.trim().toUpperCase();
        return Set.of("CENTRAL", "DISTRIBUTION", "HUB", "COLD_STORAGE").contains(upper) ? upper : "DISTRIBUTION";
    }

    private String normalizeRegion(String region) {
        if (region == null || region.isBlank()) return "SOUTH";
        String upper = region.trim().toUpperCase();
        return Set.of("NORTH", "CENTRAL_VN", "SOUTH", "MEKONG").contains(upper) ? upper : "SOUTH";
    }

    private void assignManagerAccess(Long managerId, Warehouse warehouse) {
        if (managerId == null || warehouse == null || warehouse.getId() == null
                || userWarehouseAccessRepository == null || !warehouseAccessService.isAdmin()) {
            return;
        }
        List<com.wms.module.identity.entity.UserWarehouseAccess> existingList =
                userWarehouseAccessRepository.findByUserId(managerId);
        boolean alreadyAssigned = existingList.stream()
                .anyMatch(a -> a.getWarehouse() != null && warehouse.getId().equals(a.getWarehouse().getId()));
        if (!alreadyAssigned) {
            userWarehouseAccessRepository.save(com.wms.module.identity.entity.UserWarehouseAccess.builder()
                    .userId(managerId)
                    .warehouse(warehouse)
                    .isPrimary(existingList.isEmpty())
                    .build());
        }
    }

    @Override
    public Warehouse updateStatus(Long id, Boolean active) {
        Warehouse existing = getWarehouseById(id);
        if (Boolean.FALSE.equals(active)) {
            ensureWarehouseCanDeactivate(id, existing.getCode());
        }
        existing.setIsActive(active);
        existing.setUpdatedAt(Instant.now());
        return warehouseRepository.save(existing);
    }

    private void ensureWarehouseCanDeactivate(Long warehouseId, String code) {
        Set<Long> locIds = locationRepository.findByWarehouseId(warehouseId).stream()
                .map(Location::getId)
                .collect(Collectors.toSet());
        if (!locIds.isEmpty()) {
            var warehouseInvs = inventoryRepository.findAll().stream()
                    .filter(i -> locIds.contains(i.getLocationId()))
                    .toList();
            int totalStock = warehouseInvs.stream()
                    .mapToInt(i -> (i.getOnHandQty() != null ? i.getOnHandQty() : 0))
                    .sum();
            int totalReserved = warehouseInvs.stream()
                    .mapToInt(i -> (i.getReservedQty() != null ? i.getReservedQty() : 0))
                    .sum();
            if (totalStock > 0 || totalReserved > 0) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        String.format("Không thể ngừng hoạt động kho '%s' vì vẫn còn %d sản phẩm tồn kho thực tế (đang giữ chỗ: %d)!",
                                code, totalStock, totalReserved));
            }
        }
        long openPo = inboundOrderRepository != null
                ? inboundOrderRepository.countByWarehouseIdAndStatusIn(warehouseId, java.util.List.of("PENDING", "RECEIVED", "PARTIALLY_STOCKED"))
                : 0;
        long openSo = outboundOrderRepository != null
                ? outboundOrderRepository.countByWarehouseIdAndStatusIn(warehouseId, java.util.List.of("PENDING", "ALLOCATED", "PICKING"))
                : 0;
        if (openPo > 0 || openSo > 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    String.format("Không thể ngừng hoạt động kho '%s' vì đang có %d đơn nhập (PO) và %d đơn xuất (SO) chưa hoàn tất!",
                            code, openPo, openSo));
        }
    }
}

