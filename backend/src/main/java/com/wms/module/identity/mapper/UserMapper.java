package com.wms.module.identity.mapper;

import com.wms.module.identity.dto.response.UserResponse;
import com.wms.module.identity.dto.response.UserSecurityLogResponse;
import com.wms.module.identity.entity.User;
import com.wms.module.identity.entity.UserSession;
import com.wms.module.identity.entity.UserWarehouseAccess;
import org.springframework.stereotype.Component;

import java.time.LocalTime;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Mapper chuyển đổi thực thể User sang các DTO phản hồi.
 * Tuân thủ nguyên lý Single Responsibility Principle (SRP).
 */
@Component
public class UserMapper {

    public UserResponse toResponse(User user) {
        return toResponse(user, Collections.emptyList());
    }

    public UserResponse toResponse(User user, List<UserWarehouseAccess> accesses) {
        return toResponse(user, accesses, null);
    }

    public UserResponse toResponse(User user, List<UserWarehouseAccess> accesses, UserSession latestSession) {
        String roleName = (user.getRoles() != null && !user.getRoles().isEmpty())
                ? user.getRoles().iterator().next().getName() : "ROLE_OPERATOR";
        boolean isExpired = user.getExpiresAt() != null && user.getExpiresAt().isBefore(java.time.Instant.now());
        boolean active = Boolean.TRUE.equals(user.getIsActive());

        // Extract warehouse info
        List<String> warehouseNames = (accesses != null && !accesses.isEmpty())
                ? accesses.stream()
                        .map(a -> a.getWarehouse() != null ? a.getWarehouse().getName() : null)
                        .filter(java.util.Objects::nonNull)
                        .collect(Collectors.toList())
                : Collections.emptyList();

        String primaryWh = (accesses != null && !accesses.isEmpty())
                ? accesses.stream()
                        .filter(a -> Boolean.TRUE.equals(a.getIsPrimary()))
                        .findFirst()
                        .map(a -> a.getWarehouse() != null ? a.getWarehouse().getName() : null)
                        .orElse(warehouseNames.isEmpty() ? "Chưa gán kho" : warehouseNames.get(0))
                : "Chưa gán kho";

        // Extract permissions
        List<String> permissionCodes = (user.getRoles() != null)
                ? user.getRoles().stream()
                        .filter(r -> r.getPermissions() != null)
                        .flatMap(r -> r.getPermissions().stream())
                        .map(p -> p.getCode())
                        .distinct()
                        .sorted()
                        .collect(Collectors.toList())
                : Collections.emptyList();

        boolean isTestAccount = user.getUsername().toLowerCase().startsWith("brute_")
                || user.getUsername().toLowerCase().contains("victim");

        java.time.Instant lastLoginAt = latestSession != null
                ? (latestSession.getLastActiveAt() != null ? latestSession.getLastActiveAt() : latestSession.getCreatedAt())
                : null;
        String lastLoginIp = latestSession != null ? latestSession.getIpAddress() : null;

        return UserResponse.builder()
                .id(user.getId())
                .username(user.getUsername())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .role(roleName)
                .roleDescription(getRoleDescription(roleName))
                .isActive(active)
                .status(isExpired ? "EXPIRED" : (active ? "ACTIVE" : "LOCKED"))
                .assignedWarehouse(primaryWh)
                .assignedWarehouses(warehouseNames)
                .primaryWarehouse(primaryWh)
                .phone(user.getPhone())
                .expiresAt(user.getExpiresAt())
                .isExpired(isExpired)
                .isTestAccount(isTestAccount)
                .permissions(permissionCodes)
                .lastLoginAt(lastLoginAt)
                .lastLoginIp(lastLoginIp)
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }

    public UserSecurityLogResponse toSecurityLogResponse(User user, List<UserSession> dbSessions, long activeCount) {
        String role = user.getRoles() != null && !user.getRoles().isEmpty()
                ? user.getRoles().iterator().next().getName() : "ROLE_OPERATOR";
        boolean active = Boolean.TRUE.equals(user.getIsActive());

        List<UserSecurityLogResponse.LoginHistoryEntry> history;
        if (!dbSessions.isEmpty()) {
            history = dbSessions.stream().limit(5).map(s -> new UserSecurityLogResponse.LoginHistoryEntry(
                    s.getCreatedAt().toString().replace("T", " ").substring(0, 16),
                    s.getIpAddress(),
                    s.getLocationName(),
                    s.getDeviceName(),
                    Boolean.TRUE.equals(s.getIsActive()) ? "SUCCESS" : "REVOKED (" + (s.getRevokedReason() != null ? s.getRevokedReason() : "KICKED") + ")"
            )).toList();
        } else {
            history = Collections.emptyList();
        }

        long revokedCount = dbSessions.stream()
                .filter(s -> Boolean.FALSE.equals(s.getIsActive()))
                .count();
        String computedRisk = !active ? "LOCKED" : (revokedCount >= 3 ? "WARNING" : "SAFE");
        java.time.Instant lastLogin = !dbSessions.isEmpty() && dbSessions.get(0).getCreatedAt() != null
                ? dbSessions.get(0).getCreatedAt()
                : null;

        return UserSecurityLogResponse.builder()
                .userId(user.getId())
                .username(user.getUsername())
                .fullName(user.getFullName())
                .role(role)
                .status(active ? "ACTIVE" : "LOCKED")
                .isActive(active)
                .lastLoginAt(lastLogin)
                .lastLoginIp(!dbSessions.isEmpty() ? dbSessions.get(0).getIpAddress() : "Chưa có IP đăng nhập")
                .failedLoginAttempts((int) revokedCount)
                .riskLevel(computedRisk)
                .activeSessionsCount((int) activeCount)
                .recentLogins(history)
                .build();
    }

    public String normalizeRoleName(String role) {
        if (role == null || role.isBlank()) return "ROLE_OPERATOR";
        String normalized = role.trim().toUpperCase();
        if (!normalized.startsWith("ROLE_")) normalized = "ROLE_" + normalized;
        if ("ROLE_MANAGER".equals(normalized)) normalized = "ROLE_WAREHOUSE_MANAGER";
        if (!java.util.Set.of("ROLE_ADMIN", "ROLE_WAREHOUSE_MANAGER", "ROLE_OPERATOR").contains(normalized)) {
            throw new com.wms.common.exception.BusinessException(
                    com.wms.common.exception.ErrorCode.BAD_REQUEST,
                    "Vai trò không hợp lệ: " + role + ". Chỉ hỗ trợ ROLE_ADMIN, ROLE_WAREHOUSE_MANAGER, ROLE_OPERATOR.");
        }
        return normalized;
    }

    public String getRoleDescription(String roleName) {
        return switch (roleName) {
            case "ROLE_ADMIN" -> "Quản Trị Viên (Toàn quyền)";
            case "ROLE_WAREHOUSE_MANAGER" -> "Quản Lý Kho (Điều hành)";
            case "ROLE_OPERATOR" -> "Thủ Kho (PDA Mobile)";
            default -> "Nhân viên vận hành";
        };
    }
}
