package com.wms.module.identity.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Thông tin chi tiết tài khoản người dùng")
public class UserResponse {

    @Schema(description = "Mã định danh ID tài khoản", example = "1")
    private Long id;

    @Schema(description = "Tên đăng nhập hệ thống", example = "manager01")
    private String username;

    @Schema(description = "Họ và tên đầy đủ", example = "Trần Trưởng Kho")
    private String fullName;

    @Schema(description = "Địa chỉ email", example = "manager@smartwms.vn")
    private String email;

    @Schema(description = "Mã vai trò RBAC chính", example = "ROLE_WAREHOUSE_MANAGER")
    private String role;

    @Schema(description = "Tên vai trò hiển thị thân thiện", example = "Quản Lý Kho (Manager)")
    private String roleDescription;

    @Schema(description = "Trạng thái kích hoạt (true = Hoạt động, false = Bị khóa)", example = "true")
    private Boolean isActive;

    @Schema(description = "Trạng thái hiển thị (ACTIVE hoặc LOCKED)", example = "ACTIVE")
    private String status;

    @Schema(description = "Kho hàng mặc định phụ trách", example = "Kho Tổng Tân Bình (ZONE A & B)")
    private String assignedWarehouse;

    @Schema(description = "Danh sách tất cả các kho được phân quyền truy cập")
    private java.util.List<String> assignedWarehouses;

    @Schema(description = "Kho chính mặc định khi đăng nhập")
    private String primaryWarehouse;

    @Schema(description = "Số điện thoại liên hệ", example = "0900000002")
    private String phone;

    @Schema(description = "Thời gian hết hạn hợp đồng / tài khoản (nếu là nhân sự thời vụ)", example = "2026-12-31T23:59:59Z")
    private Instant expiresAt;

    @Schema(description = "Tài khoản đã hết hạn hay chưa", example = "false")
    private Boolean isExpired;

    @Schema(description = "Tài khoản thử nghiệm an ninh / brute-force (Victim Test)")
    private Boolean isTestAccount;

    @Schema(description = "Danh sách mã quyền chi tiết của người dùng")
    private java.util.List<String> permissions;

    @Schema(description = "Thời gian đăng nhập gần nhất")
    private Instant lastLoginAt;

    @Schema(description = "Địa chỉ IP đăng nhập gần nhất", example = "171.243.49.196")
    private String lastLoginIp;

    @Schema(description = "Thời gian khởi tạo tài khoản")
    private Instant createdAt;

    @Schema(description = "Thời gian cập nhật gần nhất")
    private Instant updatedAt;
}
