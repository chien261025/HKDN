package com.wms.module.identity.security;

import com.wms.common.exception.BusinessException;
import com.wms.common.exception.ErrorCode;
import com.wms.module.identity.entity.Permission;
import com.wms.module.identity.entity.Role;
import com.wms.module.identity.entity.User;

import java.util.*;

/**
 * Chính sách tập trung phân loại 20 Permission chuẩn WMS, trần quyền theo Role (Role Ceiling)
 * và phụ thuộc quyền (Permission Dependencies).
 */
public final class RbacPolicy {

    private RbacPolicy() {}

    public static final List<String> ALL_PERMISSION_CODES = List.of(
            "PO_VIEW", "PO_CREATE", "PO_RECEIVE", "PO_PUTAWAY",
            "SO_VIEW", "SO_CREATE", "SO_PICK", "SO_DISPATCH",
            "INVENTORY_VIEW", "INVENTORY_TRANSFER", "STOCK_LEDGER_VIEW",
            "AUDIT_VIEW", "AUDIT_CREATE", "AUDIT_COUNT", "AUDIT_APPROVE",
            "REPORT_VIEW",
            "USER_VIEW", "USER_MANAGE", "SECURITY_AUDIT",
            "PRICE_VIEW"
    );

    /**
     * Các quyền quản trị cố định CHỈ dành riêng cho ROLE_ADMIN.
     * Không cho phép gán cho Trưởng kho hoặc Thủ kho qua RBAC Matrix hay DB override.
     */
    public static final Set<String> ADMIN_ONLY_PERMISSIONS = Set.of(
            "USER_MANAGE",
            "SECURITY_AUDIT"
    );

    /**
     * Các quyền KHÔNG BAO GIỜ cấp cho Thủ kho hiện trường (ROLE_OPERATOR)
     * nhằm bảo đảm Segregation of Duties (SoD), bảo mật giá vốn và kiểm kê mù.
     */
    public static final Set<String> OPERATOR_FORBIDDEN_PERMISSIONS = Set.of(
            "USER_VIEW",
            "USER_MANAGE",
            "SECURITY_AUDIT",
            "PO_CREATE",
            "SO_CREATE",
            "STOCK_LEDGER_VIEW",
            "AUDIT_CREATE",
            "AUDIT_APPROVE",
            "REPORT_VIEW",
            "PRICE_VIEW"
    );

    /**
     * 5 quyền thực địa PDA mặc định tách sang Thủ kho (ROLE_OPERATOR) theo chuẩn SoD:
     * Trưởng kho mặc định chỉ lập đơn, phân bổ, giám sát, điều chuyển nội bộ và duyệt kiểm kê;
     * Admin vẫn có thể bật lại linh hoạt qua Ma trận RBAC nếu chi nhánh quy mô nhỏ cần kiêm nhiệm.
     */
    public static final Set<String> MANAGER_DEFAULT_DELEGATED_TO_OPERATOR = Set.of(
            "PO_RECEIVE",
            "PO_PUTAWAY",
            "SO_PICK",
            "SO_DISPATCH",
            "AUDIT_COUNT"
    );
    /**
     * Quyền con phụ thuộc quyền cha: bật quyền hành động bắt buộc phải có quyền xem tương ứng.
     */
    public static final Map<String, List<String>> PERMISSION_DEPENDENCIES = Map.ofEntries(
            Map.entry("PO_CREATE", List.of("PO_VIEW")),
            Map.entry("PO_RECEIVE", List.of("PO_VIEW")),
            Map.entry("PO_PUTAWAY", List.of("PO_VIEW")),
            Map.entry("SO_CREATE", List.of("SO_VIEW")),
            Map.entry("SO_PICK", List.of("SO_VIEW")),
            Map.entry("SO_DISPATCH", List.of("SO_VIEW")),
            Map.entry("INVENTORY_TRANSFER", List.of("INVENTORY_VIEW")),
            Map.entry("AUDIT_CREATE", List.of("AUDIT_VIEW")),
            Map.entry("AUDIT_COUNT", List.of("AUDIT_VIEW")),
            Map.entry("AUDIT_APPROVE", List.of("AUDIT_VIEW"))
    );

    public static boolean isManagerEditable(String permissionCode) {
        return !ADMIN_ONLY_PERMISSIONS.contains(permissionCode);
    }

    public static boolean isOperatorEditable(String permissionCode) {
        return !OPERATOR_FORBIDDEN_PERMISSIONS.contains(permissionCode);
    }

    public static boolean isDefaultManagerAllowed(String permissionCode) {
        return isManagerEditable(permissionCode) && !MANAGER_DEFAULT_DELEGATED_TO_OPERATOR.contains(permissionCode);
    }

    public static boolean isDefaultOperatorAllowed(String permissionCode) {
        return isOperatorEditable(permissionCode);
    }

    public static String getManagerLockReason(String permissionCode) {
        if (ADMIN_ONLY_PERMISSIONS.contains(permissionCode)) {
            return "Quyền quản trị hệ thống cố định chỉ dành riêng cho Quản trị viên (ROLE_ADMIN).";
        }
        return null;
    }

    public static String getOperatorLockReason(String permissionCode) {
        if (ADMIN_ONLY_PERMISSIONS.contains(permissionCode)) {
            return "Quyền quản trị hệ thống cố định chỉ dành riêng cho Quản trị viên (ROLE_ADMIN).";
        }
        if ("AUDIT_APPROVE".equals(permissionCode)) {
            return "Bị khóa theo nguyên tắc Separation of Duties (SoD): Thủ kho hiện trường không được tự phê duyệt điều chỉnh tồn kho.";
        }
        if ("PRICE_VIEW".equals(permissionCode)) {
            return "Bị khóa để bảo mật đơn giá nhập, giá bán và giá trị tồn kho khỏi giao diện hiện trường PDA.";
        }
        if (OPERATOR_FORBIDDEN_PERMISSIONS.contains(permissionCode)) {
            return "Quyền điều hành/kiểm toán ngoài phạm vi tác nghiệp hiện trường PDA của Thủ kho.";
        }
        return null;
    }

    public static List<String> getDependencies(String permissionCode) {
        return PERMISSION_DEPENDENCIES.getOrDefault(permissionCode, List.of());
    }

    public static boolean isAllowedForRole(String roleName, String permissionCode) {
        if (roleName == null || permissionCode == null) return false;
        String norm = roleName.startsWith("ROLE_") ? roleName.toUpperCase() : "ROLE_" + roleName.toUpperCase();
        if ("ROLE_ADMIN".equals(norm)) {
            return true;
        }
        if ("ROLE_WAREHOUSE_MANAGER".equals(norm) || "ROLE_MANAGER".equals(norm)) {
            return isManagerEditable(permissionCode);
        }
        if ("ROLE_OPERATOR".equals(norm)) {
            return isOperatorEditable(permissionCode);
        }
        return false;
    }

    public static void validateMatrixUpdate(String roleName, Set<String> targetCodes) {
        String norm = roleName.startsWith("ROLE_") ? roleName.toUpperCase() : "ROLE_" + roleName.toUpperCase();
        if ("ROLE_ADMIN".equals(norm)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Không thể giới hạn quyền của Quản trị viên tối cao (ROLE_ADMIN)!");
        }
        for (String code : targetCodes) {
            if (!isAllowedForRole(norm, code)) {
                String reason = "ROLE_OPERATOR".equals(norm) ? getOperatorLockReason(code) : getManagerLockReason(code);
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        "Không thể gán quyền '" + code + "' cho vai trò " + norm + ": " + (reason != null ? reason : "vượt phạm vi vai trò!"));
            }
            for (String requiredParent : getDependencies(code)) {
                if (!targetCodes.contains(requiredParent)) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST,
                            "Quyền '" + code + "' yêu cầu phải bật kèm quyền phụ thuộc '" + requiredParent + "'!");
                }
            }
        }
    }

    public static List<String> resolveEffectivePermissions(User user) {
        if (user == null || user.getRoles() == null || user.getRoles().isEmpty()) {
            return List.of();
        }
        boolean isAdmin = user.getRoles().stream()
                .anyMatch(r -> r.getName() != null && "ROLE_ADMIN".equalsIgnoreCase(r.getName()));
        if (isAdmin) {
            return ALL_PERMISSION_CODES;
        }
        Set<String> resolved = new LinkedHashSet<>();
        for (Role r : user.getRoles()) {
            if (r.getPermissions() == null) continue;
            for (Permission p : r.getPermissions()) {
                if (p.getCode() != null && isAllowedForRole(r.getName(), p.getCode())) {
                    resolved.add(p.getCode());
                }
            }
        }
        return new ArrayList<>(resolved);
    }
}

