package com.wms.module.identity.controller;

import com.wms.common.response.ApiResponse;
import com.wms.module.identity.dto.request.CreateUserRequest;
import com.wms.module.identity.dto.request.UpdateUserRoleRequest;
import com.wms.module.identity.dto.request.UpdateUserStatusRequest;
import com.wms.module.identity.dto.response.UserResponse;
import com.wms.module.identity.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
@Tag(name = "1.1 Quản lý Người dùng & RBAC (User Management)", description = "APIs quản lý danh sách tài khoản, phân quyền và khóa/mở khóa tài khoản")
public class UserController {

    private final UserService userService;

    @GetMapping
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasRole('WAREHOUSE_MANAGER') and @rbac.has(authentication, 'USER_VIEW'))")
    @Operation(summary = "Lấy danh sách tất cả người dùng trong hệ thống", description = "Truy vấn toàn bộ tài khoản người dùng và vai trò RBAC từ cơ sở dữ liệu MySQL")
    public ApiResponse<List<UserResponse>> getAllUsers() {
        log.info("API lay danh sach tat ca nguoi dung");
        List<UserResponse> users = userService.getAllUsers();
        return ApiResponse.success("Lấy danh sách người dùng thành công!", users);
    }

    @GetMapping("/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasRole('WAREHOUSE_MANAGER') and @rbac.has(authentication, 'USER_VIEW'))")
    @Operation(summary = "Lấy thông tin chi tiết một người dùng", description = "Tìm kiếm người dùng theo mã định danh ID")
    public ApiResponse<UserResponse> getUserById(@PathVariable Long id) {
        log.info("API lay thong tin nguoi dung id: {}", id);
        UserResponse user = userService.getUserById(id);
        return ApiResponse.success("Lấy thông tin người dùng thành công!", user);
    }

    @PostMapping
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Thêm người dùng mới từ trang Quản trị", description = "Admin khởi tạo tài khoản mới với mật khẩu và phân quyền ban đầu")
    public ApiResponse<UserResponse> createUser(@Valid @RequestBody CreateUserRequest request) {
        log.info("API tao moi nguoi dung: {}", request.getUsername());
        UserResponse createdUser = userService.createUser(request);
        return ApiResponse.success("Tạo tài khoản mới thành công!", createdUser);
    }

    @PutMapping("/{id}/status")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Khóa hoặc Mở khóa tài khoản người dùng", description = "Cập nhật trạng thái isActive (true = Hoạt động, false = Tạm khóa)")
    public ApiResponse<UserResponse> updateUserStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserStatusRequest request) {
        log.info("API cap nhat trang thai user id: {} -> isActive: {}", id, request.getIsActive());
        UserResponse updatedUser = userService.updateUserStatus(id, request.getIsActive());
        String msg = Boolean.TRUE.equals(request.getIsActive())
                ? "Mở khóa tài khoản thành công!"
                : "Đã tạm khóa tài khoản người dùng!";
        return ApiResponse.success(msg, updatedUser);
    }

    @PutMapping("/bulk-status")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Khóa hoặc Mở khóa hàng loạt tài khoản", description = "Admin cập nhật trạng thái nhiều tài khoản người dùng cùng lúc")
    public ApiResponse<String> bulkUpdateStatus(
            @Valid @RequestBody com.wms.module.identity.dto.request.BulkUpdateStatusRequest request) {
        log.info("API cap nhat trang thai hang loat cho {} user -> isActive: {}", request.getUserIds().size(), request.getIsActive());
        userService.bulkUpdateStatus(request);
        String msg = Boolean.TRUE.equals(request.getIsActive())
                ? "Đã mở khóa thành công " + request.getUserIds().size() + " tài khoản!"
                : "Đã tạm khóa và thu hồi phiên làm việc của " + request.getUserIds().size() + " tài khoản!";
        return ApiResponse.success(msg, "SUCCESS");
    }

    @PutMapping("/{id}/role")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Cập nhật vai trò phân quyền người dùng", description = "Gán vai trò mới theo RBAC: ROLE_ADMIN, ROLE_WAREHOUSE_MANAGER, ROLE_OPERATOR")
    public ApiResponse<UserResponse> updateUserRole(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserRoleRequest request) {
        log.info("API cap nhat vai tro user id: {} -> role: {}", id, request.getRole());
        UserResponse updatedUser = userService.updateUserRole(id, request.getRole());
        return ApiResponse.success("Cập nhật vai trò thành công!", updatedUser);
    }

    @PutMapping("/{id}/reset-password")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Khôi phục mật khẩu tài khoản về mặc định", description = "Đặt lại mật khẩu thành 123456 hoặc mật khẩu mới chỉ định")
    public ApiResponse<String> resetPassword(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, Object> payload) {
        String newPassword = null;
        boolean mustChangePassword = false;
        if (payload != null) {
            Object rawPass = payload.get("newPassword");
            if (rawPass != null) {
                if (!(rawPass instanceof String passStr)) {
                    throw new com.wms.common.exception.BusinessException(
                            com.wms.common.exception.ErrorCode.BAD_REQUEST, "Mật khẩu mới phải là chuỗi ký tự hợp lệ!");
                }
                if (passStr.length() > 128) {
                    throw new com.wms.common.exception.BusinessException(
                            com.wms.common.exception.ErrorCode.BAD_REQUEST, "Mật khẩu mới không được vượt quá 128 ký tự!");
                }
                newPassword = passStr;
            }
            Object mcp = payload.get("mustChangePassword");
            if (mcp instanceof Boolean b) {
                mustChangePassword = b;
            } else if (mcp instanceof String s) {
                mustChangePassword = Boolean.parseBoolean(s);
            }
        }
        log.info("API reset mat khau user id: {}, mustChangePassword: {}", id, mustChangePassword);
        userService.resetPassword(id, newPassword, mustChangePassword);
        return ApiResponse.success("Mật khẩu đã được đặt lại thành công!");
    }

    @PutMapping("/change-password")
    @Operation(summary = "Người dùng tự đổi mật khẩu cá nhân", description = "Xác thực mật khẩu cũ và đổi sang mật khẩu mới")
    public ApiResponse<String> changePassword(
            @Valid @RequestBody com.wms.module.identity.dto.request.ChangePasswordRequest request,
            java.security.Principal principal) {
        if (principal != null && !principal.getName().equalsIgnoreCase(request.getUsername())) {
            throw new com.wms.common.exception.BusinessException(
                    com.wms.common.exception.ErrorCode.FORBIDDEN,
                    "Bạn không được phép đổi mật khẩu của tài khoản khác!");
        }
        log.info("API nguoi dung {} doi mat khau", request.getUsername());
        userService.changePassword(request);
        return ApiResponse.success("Đổi mật khẩu thành công! Vui lòng ghi nhớ mật khẩu mới cho các lần đăng nhập tiếp theo.", "SUCCESS");
    }

    @PutMapping("/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Cập nhật thông tin và vai trò tài khoản", description = "Admin cập nhật họ tên, email, vai trò và kho phụ trách")
    public ApiResponse<UserResponse> updateUser(
            @PathVariable Long id,
            @Valid @RequestBody com.wms.module.identity.dto.request.UpdateUserRequest request) {
        log.info("API cap nhat thong tin user id: {}", id);
        UserResponse updated = userService.updateUser(id, request);
        return ApiResponse.success("Cập nhật thông tin tài khoản thành công!", updated);
    }

    @PostMapping("/{id}/force-logout")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Cưỡng chế hủy phiên đăng nhập (Force Logout)", description = "Thu hồi toàn bộ Token và đăng xuất tài khoản ngay lập tức")
    public ApiResponse<String> forceLogout(@PathVariable Long id) {
        log.info("API cuong che dang xuat user id: {}", id);
        userService.forceLogout(id);
        return ApiResponse.success("Đã cưỡng chế đăng xuất và thu hồi phiên làm việc của người dùng!", "LOGGED_OUT");
    }

    @GetMapping("/{id}/security-log")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Xem nhật ký an ninh và lịch sử đăng nhập", description = "Truy vết lịch sử IP, thiết bị và đánh giá mức độ rủi ro")
    public ApiResponse<com.wms.module.identity.dto.response.UserSecurityLogResponse> getSecurityLog(@PathVariable Long id) {
        log.info("API lay security audit log user id: {}", id);
        var logResponse = userService.getUserSecurityLog(id);
        return ApiResponse.success("Lấy nhật ký an ninh thành công!", logResponse);
    }

    @GetMapping("/audit-logs")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Lấy nhật ký kiểm toán an ninh toàn hệ thống", description = "Truy vết các thao tác nhạy cảm: đổi mật khẩu, phân quyền, khóa tài khoản, đăng xuất")
    public ApiResponse<List<com.wms.module.identity.dto.response.AuditLogResponse>> getSystemAuditLogs() {
        log.info("API lay danh sach nhat ky kiem toan he thong");
        List<com.wms.module.identity.dto.response.AuditLogResponse> logs = userService.getAuditLogs();
        return ApiResponse.success("Lấy nhật ký kiểm toán thành công!", logs);
    }

    @GetMapping("/{id}/audit-logs")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Lấy nhật ký kiểm toán của một người dùng cụ thể", description = "Truy vết các thay đổi liên quan đến tài khoản chỉ định")
    public ApiResponse<List<com.wms.module.identity.dto.response.AuditLogResponse>> getUserAuditLogs(@PathVariable Long id) {
        log.info("API lay nhat ky kiem toan cho user id: {}", id);
        List<com.wms.module.identity.dto.response.AuditLogResponse> logs = userService.getUserAuditLogs(id);
        return ApiResponse.success("Lấy nhật ký kiểm toán tài khoản thành công!", logs);
    }

    @GetMapping("/rbac/matrix")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Lấy ma trận phân quyền chi tiết Role-Permission Matrix", description = "Trả về toàn bộ quyền hạn theo từng phân hệ và vai trò")
    public ApiResponse<List<com.wms.module.identity.dto.response.RbacMatrixResponse>> getRbacMatrix() {
        log.info("API lay ma tran phan quyen RBAC chi tiet");
        List<com.wms.module.identity.dto.response.RbacMatrixResponse> matrix = userService.getRbacMatrix();
        return ApiResponse.success("Lấy ma trận phân quyền thành công!", matrix);
    }

    @PostMapping("/rbac/matrix")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Cập nhật ma trận phân quyền cho vai trò", description = "Admin cấu hình danh sách quyền hạn chi tiết cho từng vai trò")
    public ApiResponse<String> updateRbacMatrix(@Valid @RequestBody com.wms.module.identity.dto.request.UpdateRbacMatrixRequest request) {
        log.info("API cap nhat ma tran quyen cho vai tro: {}", request.getRoleName());
        userService.updateRbacMatrix(request);
        return ApiResponse.success("Cập nhật ma trận phân quyền thành công!", "SUCCESS");
    }
}


