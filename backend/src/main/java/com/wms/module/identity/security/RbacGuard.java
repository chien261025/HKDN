package com.wms.module.identity.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;

/**
 * Spring Security SpEL Bean (@rbac) kiểm tra quyền thao tác chi tiết kết hợp trần vai trò.
 * Dùng trong @PreAuthorize("@rbac.has(authentication, 'PO_CREATE')").
 */
@Component("rbac")
public class RbacGuard {

    public boolean has(Authentication authentication, String permissionCode) {
        if (authentication == null || !authentication.isAuthenticated() || permissionCode == null) {
            return false;
        }
        boolean isAdmin = false;
        boolean hasAuthority = false;
        boolean hasEligibleRole = false;

        for (GrantedAuthority authority : authentication.getAuthorities()) {
            String authName = authority.getAuthority();
            if ("ROLE_ADMIN".equalsIgnoreCase(authName)) {
                isAdmin = true;
                break;
            }
            if (permissionCode.equalsIgnoreCase(authName)) {
                hasAuthority = true;
            }
            if (authName.startsWith("ROLE_") && RbacPolicy.isAllowedForRole(authName, permissionCode)) {
                hasEligibleRole = true;
            }
        }
        return isAdmin || (hasAuthority && hasEligibleRole);
    }

    public boolean hasAny(Authentication authentication, String... permissionCodes) {
        if (permissionCodes == null || permissionCodes.length == 0) {
            return false;
        }
        for (String code : permissionCodes) {
            if (has(authentication, code)) {
                return true;
            }
        }
        return false;
    }
}

