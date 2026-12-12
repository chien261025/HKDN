package com.wms.module.identity.service;

import com.wms.common.exception.BusinessException;
import com.wms.common.exception.ErrorCode;
import com.wms.module.identity.entity.Permission;
import com.wms.module.identity.entity.Role;
import com.wms.module.identity.entity.User;
import com.wms.module.identity.entity.UserWarehouseAccess;
import com.wms.module.identity.repository.UserRepository;
import com.wms.module.identity.repository.UserWarehouseAccessRepository;
import com.wms.module.identity.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Thực thi phân quyền phạm vi kho (wms_user_warehouse_access) và quyền nhạy cảm (PRICE_VIEW)
 * thống nhất trên toàn bộ Backend APIs thay vì chỉ kiểm tra ở SmartQuery AI.
 */
@Service
@RequiredArgsConstructor
public class WarehouseAccessService {

    private final UserRepository userRepository;
    private final UserWarehouseAccessRepository userWarehouseAccessRepository;

    public boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return true; // Non-web background jobs / unauthenticated unit call fallback
        }
        if (auth instanceof org.springframework.security.authentication.AnonymousAuthenticationToken
                || !auth.isAuthenticated()
                || "anonymousUser".equalsIgnoreCase(auth.getName())) {
            return false;
        }
        for (GrantedAuthority ga : auth.getAuthorities()) {
            if ("ROLE_ADMIN".equalsIgnoreCase(ga.getAuthority()) || "ADMIN".equalsIgnoreCase(ga.getAuthority())) {
                return true;
            }
        }
        return false;
    }

    public boolean isOperatorOnly() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null
                || auth instanceof org.springframework.security.authentication.AnonymousAuthenticationToken
                || !auth.isAuthenticated()
                || "anonymousUser".equalsIgnoreCase(auth.getName())) {
            return false;
        }
        boolean hasOperator = false;
        boolean hasPrivilegeRole = false;
        for (GrantedAuthority ga : auth.getAuthorities()) {
            String a = ga.getAuthority();
            if ("ROLE_OPERATOR".equalsIgnoreCase(a) || "OPERATOR".equalsIgnoreCase(a)) {
                hasOperator = true;
            }
            if ("ROLE_ADMIN".equalsIgnoreCase(a) || "ROLE_WAREHOUSE_MANAGER".equalsIgnoreCase(a)
                    || "ADMIN".equalsIgnoreCase(a) || "WAREHOUSE_MANAGER".equalsIgnoreCase(a)) {
                hasPrivilegeRole = true;
            }
        }
        return hasOperator && !hasPrivilegeRole;
    }

    /**
     * Kiểm tra quyền xem giá vốn / giá bán (PRICE_VIEW) theo RBAC Matrix trong DB
     * hoặc fallback hợp lý cho Spring Security MockUser trong test.
     */
    @Transactional(readOnly = true)
    public boolean canViewPrices() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return true;
        }
        if (auth instanceof org.springframework.security.authentication.AnonymousAuthenticationToken
                || !auth.isAuthenticated()
                || "anonymousUser".equalsIgnoreCase(auth.getName())) {
            return false;
        }
        if (isAdmin()) {
            return true;
        }
        String username = auth.getName();
        Optional<User> userOpt = (username != null) ? userRepository.findByUsername(username) : Optional.empty();
        if (userOpt.isPresent()) {
            User user = userOpt.get();
            if (user.getRoles() != null && !user.getRoles().isEmpty()) {
                for (Role r : user.getRoles()) {
                    if (!com.wms.module.identity.security.RbacPolicy.isAllowedForRole(r.getName(), "PRICE_VIEW")) {
                        continue;
                    }
                    if (r.getPermissions() != null) {
                        for (Permission p : r.getPermissions()) {
                            if ("PRICE_VIEW".equalsIgnoreCase(p.getCode())) {
                                return true;
                            }
                        }
                    }
                }
                return false;
            }
        }
        return !isOperatorOnly();
    }

    /**
     * Trả về Optional rỗng nếu user được xem toàn hệ thống (ROLE_ADMIN hoặc background job),
     * hoặc Set warehouseId được cấp quyền trong wms_user_warehouse_access.
     */
    @Transactional(readOnly = true)
    public Optional<Set<Long>> getAllowedWarehouseIds() {
        if (isAdmin()) {
            return Optional.empty();
        }
        Optional<String> usernameOpt = SecurityUtils.getCurrentUsername();
        if (usernameOpt.isEmpty()) {
            return Optional.of(Set.of());
        }
        Optional<User> userOpt = userRepository.findByUsername(usernameOpt.get());
        if (userOpt.isEmpty()) {
            return Optional.of(Set.of());
        }
        Set<Long> allowed = userWarehouseAccessRepository.findByUserId(userOpt.get().getId()).stream()
                .map(u -> u.getWarehouse() != null ? u.getWarehouse().getId() : null)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
        return Optional.of(allowed);
    }

    @Transactional(readOnly = true)
    public void requireWarehouseAccess(Long warehouseId) {
        if (warehouseId == null) {
            return;
        }
        Optional<Set<Long>> allowedOpt = getAllowedWarehouseIds();
        if (allowedOpt.isEmpty()) {
            return;
        }
        if (!allowedOpt.get().contains(warehouseId)) {
            String user = SecurityUtils.getCurrentUsername().orElse("unknown");
            throw new BusinessException(ErrorCode.FORBIDDEN,
                    String.format("Từ chối truy cập liên kho: Tài khoản '%s' không được phân công thao tác tại kho ID %d.",
                            user, warehouseId));
        }
    }

    @Transactional(readOnly = true)
    public Long resolveCurrentUserIdOrDefault(Long fallbackUserId) {
        return SecurityUtils.getCurrentUserIdOrDefault(userRepository, fallbackUserId);
    }
}

