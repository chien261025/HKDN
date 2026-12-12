package com.wms.module.identity.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Thông tin phản hồi sau khi xác thực thành công")
public class AuthTokenResponse {

    @Schema(description = "JWT Access Token dùng để gắn vào header: Authorization: Bearer <token>")
    private String accessToken;

    @Schema(description = "Loại Token", example = "Bearer")
    @Builder.Default
    private String tokenType = "Bearer";

    @Schema(description = "Tên đăng nhập", example = "manager01")
    private String username;

    @Schema(description = "Họ và tên", example = "Trần Trưởng Kho")
    private String fullName;

    @Schema(description = "Vai trò trong hệ thống", example = "ROLE_WAREHOUSE_MANAGER")
    private String role;

    @Schema(description = "Danh sách mã quyền chi tiết thực tế theo RBAC Matrix")
    private java.util.List<String> permissions;

    @Schema(description = "Email công vụ", example = "manager01@smartwms.vn")
    private String email;

    @Schema(description = "Kho chính phụ trách", example = "Kho Tổng Tân Bình - TP.HCM")
    private String primaryWarehouse;

    @Schema(description = "Danh sách kho được phân quyền", example = "Kho Tổng Tân Bình - TP.HCM")
    private String assignedWarehouse;

    @Schema(description = "Thời gian hết hạn của Token (mili-giây)", example = "86400000")
    private Long expiresIn;

    @Schema(description = "Yêu cầu đổi mật khẩu ở lần đăng nhập tới", example = "false")
    @Builder.Default
    private Boolean mustChangePassword = false;
}
