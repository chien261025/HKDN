# BÁO CÁO KIỂM THỬ NHÓM 01: XÁC THỰC, QUẢN LÝ PHIÊN ĐĂNG NHẬP & PHÂN QUYỀN (RBAC)

- **Phạm vi kiểm thử:** Đăng nhập hệ thống, quản lý phiên đồng thời theo chính sách FIFO (tối đa 2 thiết bị), phòng chống tấn công dò mật khẩu (Brute-Force), phân quyền RBAC theo vai trò, chống truy cập chéo tài khoản (IDOR), quản lý vòng đời người dùng và nhật ký kiểm toán an ninh.
- **Môi trường kiểm thử:** Docker (`wms-backend`, `wms-frontend`, `wms-mysql`, `wms-redis`), trình duyệt Chrome độ phân giải `1440x900`.
- **Dữ liệu tài khoản sử dụng:**
  - Tài khoản quản trị mặc định: `admin` (`ROLE_ADMIN`), Trưởng kho: `manager01` (`ROLE_WAREHOUSE_MANAGER`, kho `WH01`, `WH04`), Thủ kho: `operator01` (`ROLE_OPERATOR`, kho `WH01`).
  - Tài khoản nhân viên kiểm thử cô lập: tạo mới theo từng lượt chạy với vai trò `ROLE_OPERATOR`, gán kho `WH01`, gắn IP giả lập (`203.0.113.77` – `203.0.113.79`) và tự động dọn dẹp sau khi kết thúc.
- **Kết quả tổng hợp:**
  - Kịch bản kiểm thử tích hợp API ([module1_live_security_e2e.ps1](../../scripts/e2e/module1_live_security_e2e.ps1)): **42/42 Đạt**.
  - Kiểm thử đơn vị Backend ([LoginAttemptServiceUnitTest.java](../../backend/src/test/java/com/wms/unit/LoginAttemptServiceUnitTest.java), [BusinessLogicRegressionUnitTest.java](../../backend/src/test/java/com/wms/unit/BusinessLogicRegressionUnitTest.java)): **7/7 Đạt**.
  - Kiểm thử giao diện thực tế trên Chrome: Hoàn thành đầy đủ các luồng, không phát sinh lỗi `4xx`/`5xx` ngoài kịch bản và không có lỗi JavaScript Console (**23 hình ảnh minh chứng**).

---

## 1. Bảng tổng hợp các Test Case (`SEC-01` đến `SEC-42`)

| STT | Mã TC | Nội dung kiểm thử | Vai trò thực hiện | Mức độ | Minh chứng / Hình ảnh | Kết quả |
| :---: | :--- | :--- | :--- | :---: | :--- | :---: |
| 1 | `SEC-01` | Đăng nhập hệ thống bằng tài khoản Quản trị viên | Quản trị viên (`admin`) | Nghiêm trọng | [Hình 1.1](screenshots/group01/01_login_page.png), [Hình 1.6](screenshots/group01/05_admin_users_dashboard.png) | Đạt |
| 2 | `SEC-02` | Đăng nhập hệ thống bằng tài khoản Trưởng kho WH01 | Trưởng kho (`manager01`) | Nghiêm trọng | [Hình 1.22](screenshots/group01/21_manager_users_rbac.png) | Đạt |
| 3 | `SEC-03` | Tạo mới tài khoản nhân viên gán phạm vi kho WH01 | Quản trị viên (`admin`) | Cao | [Hình 1.7](screenshots/group01/06_create_user_wizard.png) | Đạt |
| 4 | `SEC-04` | Kiểm tra trường `lastLoginIp` và `lastLoginAt` bằng `null` trước lần đăng nhập đầu | Quản trị viên (`admin`) | Trung bình | [Hình 1.6](screenshots/group01/05_admin_users_dashboard.png) | Đạt |
| 5 | `SEC-05` | Đăng nhập tài khoản kiểm thử trên Thiết bị 1 với IP riêng | Thủ kho kiểm thử | Cao | [Hình 1.18](screenshots/group01/16_profile_info_operator.png), [Hình 1.23](screenshots/group01/22_operator_rbac_guard.png) | Đạt |
| 6 | `SEC-06` | Chặn Thủ kho truy cập API danh sách tài khoản (`GET /users`) | Thủ kho kiểm thử | Nghiêm trọng | [Hình 1.23](screenshots/group01/22_operator_rbac_guard.png) (API trả `403`) | Đạt |
| 7 | `SEC-07` | Chặn Thủ kho đọc cấu hình Ma trận phân quyền (`GET /users/rbac/matrix`) | Thủ kho kiểm thử | Nghiêm trọng | [Hình 1.14](screenshots/group01/12_rbac_matrix_fixed.png) (API trả `403`) | Đạt |
| 8 | `SEC-08` | Chặn Thủ kho gọi API tạo mới người dùng (`POST /users`) | Thủ kho kiểm thử | Nghiêm trọng | Kiểm thử API (trả `403`) | Đạt |
| 9 | `SEC-09` | Chặn Trưởng kho thực thi lệnh cưỡng chế đăng xuất của Admin | Trưởng kho (`manager01`) | Nghiêm trọng | [Hình 1.22](screenshots/group01/21_manager_users_rbac.png) (API trả `403`) | Đạt |
| 10 | `SEC-10` | Chặn IDOR đọc danh sách phiên đăng nhập của tài khoản khác (`id = 1`) | Thủ kho kiểm thử | Nghiêm trọng | Kiểm thử API (trả `403`) | Đạt |
| 11 | `SEC-11` | Chặn IDOR thu hồi phiên đăng nhập của tài khoản khác (`id = 1`) | Thủ kho kiểm thử | Nghiêm trọng | Kiểm thử API (trả `403`) | Đạt |
| 12 | `SEC-12` | Xem danh sách phiên cá nhân (`/users/me/sessions`) hiển thị đúng IP thực | Thủ kho kiểm thử | Cao | [Hình 1.20](screenshots/group01/18_profile_active_sessions.png) | Đạt |
| 13 | `SEC-13` | Đăng nhập bổ sung trên Thiết bị 2 bằng cùng tài khoản | Thủ kho kiểm thử | Cao | [Hình 1.20](screenshots/group01/18_profile_active_sessions.png) | Đạt |
| 14 | `SEC-14` | Xác nhận Thiết bị 1 và Thiết bị 2 cùng hoạt động đồng thời | Thủ kho kiểm thử | Cao | [Hình 1.16](screenshots/group01/14_security_sessions_tab.png) | Đạt |
| 15 | `SEC-15` | Đăng nhập trên Thiết bị 3 vượt quá giới hạn tối đa 2 thiết bị | Thủ kho kiểm thử | Nghiêm trọng | [Hình 1.20](screenshots/group01/18_profile_active_sessions.png) | Đạt |
| 16 | `SEC-16` | Kiểm tra cơ chế FIFO tự động thu hồi phiên cũ nhất (Thiết bị 1 trả `401`) | Thủ kho kiểm thử | Nghiêm trọng | Kiểm thử API (trả `401`) | Đạt |
| 17 | `SEC-17` | Xác nhận Thiết bị 2 và Thiết bị 3 vẫn hoạt động bình thường sau FIFO | Thủ kho kiểm thử | Cao | Kiểm thử API (trả `200`) | Đạt |
| 18 | `SEC-18` | Tự đăng xuất tất cả các thiết bị khác từ Thiết bị 3 | Thủ kho kiểm thử | Cao | [Hình 1.20](screenshots/group01/18_profile_active_sessions.png) | Đạt |
| 19 | `SEC-19` | Xác nhận Thiết bị 2 mất hiệu lực (`401`), Thiết bị 3 giữ nguyên (`200`) | Thủ kho kiểm thử | Cao | Kiểm thử API (`401` / `200`) | Đạt |
| 20 | `SEC-20` | Danh sách nhân sự cập nhật đúng IP đăng nhập gần nhất từ Thiết bị 3 | Quản trị viên (`admin`) | Trung bình | [Hình 1.6](screenshots/group01/05_admin_users_dashboard.png), [Hình 1.8](screenshots/group01/07_user_detail_modal.png) | Đạt |
| 21 | `SEC-21` | Quản trị viên thực hiện cưỡng chế đăng xuất nhân viên (`force-logout`) | Quản trị viên (`admin`) | Nghiêm trọng | [Hình 1.16](screenshots/group01/14_security_sessions_tab.png), [Hình 1.15](screenshots/group01/13_security_audit_logs_tab.png) | Đạt |
| 22 | `SEC-22` | Token của Thiết bị 3 bị từ chối ngay sau lệnh `force-logout` (`401`) | Thủ kho kiểm thử | Nghiêm trọng | Kiểm thử API (trả `401`) | Đạt |
| 23 | `SEC-23` | Quản trị viên khóa tài khoản nhân viên (`isActive = false`) | Quản trị viên (`admin`) | Nghiêm trọng | [Hình 1.11](screenshots/group01/10_lock_user_modal.png), [Hình 1.12](screenshots/group01/11_user_locked_table.png) | Đạt |
| 24 | `SEC-24` | Token đang sử dụng trước lúc bị khóa mất hiệu lực ngay (`401`) | Thủ kho kiểm thử | Nghiêm trọng | Kiểm thử API (trả `401`) | Đạt |
| 25 | `SEC-25` | Tài khoản bị khóa không thể đăng nhập mới vào hệ thống (`403`) | Thủ kho kiểm thử | Nghiêm trọng | [Hình 1.13](screenshots/group01/20_locked_user_login_403.png) | Đạt |
| 26 | `SEC-26` | Bảo vệ tài khoản Quản trị viên gốc (`id = 1`) không thể bị khóa (`400`) | Quản trị viên (`admin`) | Nghiêm trọng | [Hình 1.6](screenshots/group01/05_admin_users_dashboard.png) | Đạt |
| 27 | `SEC-27` | Quản trị viên mở khóa tài khoản nhân viên (`isActive = true`) | Quản trị viên (`admin`) | Cao | Kiểm thử API (trả `200`) | Đạt |
| 28 | `SEC-28` | Từ chối đổi mật khẩu khi nhập sai mật khẩu hiện tại (`400`) | Thủ kho kiểm thử | Cao | [Hình 1.19](screenshots/group01/17_profile_change_password.png) | Đạt |
| 29 | `SEC-29` | Chặn hành vi đổi hộ mật khẩu cho tài khoản khác (`manager01` trả `403`) | Thủ kho kiểm thử | Nghiêm trọng | Kiểm thử API (trả `403`) | Đạt |
| 30 | `SEC-30` | Thực hiện đổi mật khẩu cá nhân thành công với mật khẩu hiện tại đúng | Thủ kho kiểm thử | Cao | [Hình 1.19](screenshots/group01/17_profile_change_password.png) | Đạt |
| 31 | `SEC-31` | Token cũ bị thu hồi ngay sau khi người dùng đổi mật khẩu (`401`) | Thủ kho kiểm thử | Nghiêm trọng | Kiểm thử API (trả `401`) | Đạt |
| 32 | `SEC-32` | Đăng nhập thành công bằng mật khẩu mới cập nhật | Thủ kho kiểm thử | Cao | [Hình 1.1](screenshots/group01/01_login_page.png) | Đạt |
| 33 | `SEC-33` | Chống dò tài khoản (Anti-Enumeration) khi gửi OTP cho user không tồn tại | Người dùng chưa đăng nhập | Nghiêm trọng | [Hình 1.2](screenshots/group01/02_forgot_password_modal.png), [Hình 1.3](screenshots/group01/02b_forgot_password_otp_verify.png) | Đạt |
| 34 | `SEC-34` | Từ chối xác thực khi nhập sai mã OTP 6 chữ số (`verify-otp` trả `400`) | Người dùng chưa đăng nhập | Cao | [Hình 1.3](screenshots/group01/02b_forgot_password_otp_verify.png) | Đạt |
| 35 | `SEC-35` | Chặn đặt lại mật khẩu khi mã OTP 6 chữ số chưa xác thực (`reset` trả `400`) | Người dùng chưa đăng nhập | Nghiêm trọng | [Hình 1.3](screenshots/group01/02b_forgot_password_otp_verify.png) | Đạt |
| 36 | `SEC-36` | Nhập sai mật khẩu lần 1/5 trả mã `401` (chưa kích hoạt khóa) | Người dùng chưa đăng nhập | Cao | [Hình 1.4](screenshots/group01/03_login_invalid_401.png) | Đạt |
| 37 | `SEC-37` | Nhập sai mật khẩu lần 2/5 trả mã `401` (chưa kích hoạt khóa) | Người dùng chưa đăng nhập | Cao | [Hình 1.4](screenshots/group01/03_login_invalid_401.png) | Đạt |
| 38 | `SEC-38` | Nhập sai mật khẩu lần 3/5 trả mã `401` (chưa kích hoạt khóa) | Người dùng chưa đăng nhập | Cao | [Hình 1.4](screenshots/group01/03_login_invalid_401.png) | Đạt |
| 39 | `SEC-39` | Nhập sai mật khẩu lần 4/5 trả mã `401` (chưa kích hoạt khóa) | Người dùng chưa đăng nhập | Cao | [Hình 1.4](screenshots/group01/03_login_invalid_401.png) | Đạt |
| 40 | `SEC-40` | Nhập sai mật khẩu lần 5/5 kích hoạt khóa Brute-Force mức 1 (`400`) | Người dùng chưa đăng nhập | Nghiêm trọng | [Hình 1.5](screenshots/group01/04_bruteforce_lockout_level1.png) | Đạt |
| 41 | `SEC-41` | API `GET /auth/lockout-status` xác nhận trạng thái khóa `blocked = true` | Người dùng chưa đăng nhập | Cao | [Hình 1.5](screenshots/group01/04_bruteforce_lockout_level1.png) | Đạt |
| 42 | `SEC-42` | Nhật ký kiểm toán ghi nhận đầy đủ các sự kiện bảo mật phát sinh | Quản trị viên (`admin`) | Cao | [Hình 1.15](screenshots/group01/13_security_audit_logs_tab.png) | Đạt |

---

## 2. Đặc tả chi tiết các kịch bản kiểm thử

### 2.1. Đăng nhập, khởi tạo tài khoản và kiểm soát phân quyền RBAC (`SEC-01` – `SEC-09`)

#### `SEC-01`: Đăng nhập bằng tài khoản Quản trị viên (`admin`)
- **Tác nhân:** Quản trị viên (`admin`).
- **Điều kiện ban đầu:** Hệ thống đã khởi tạo dữ liệu phân quyền mặc định từ migration `V3__seed_core_rbac.sql`.
- **Các bước thực hiện:** Gửi yêu cầu `POST /api/auth/login` với `username = "admin"`, `password = "123456"`.
- **Kết quả mong đợi:** Hệ thống trả về HTTP `200 OK` kèm `accessToken` và thông tin vai trò `ROLE_ADMIN`.
- **Kết quả thực tế:** Đăng nhập thành công, nhận token quản trị hợp lệ. Trạng thái: **Đạt**.

#### `SEC-02`: Đăng nhập bằng tài khoản Trưởng kho (`manager01`)
- **Tác nhân:** Trưởng kho WH01 (`manager01`).
- **Điều kiện ban đầu:** Tài khoản `manager01` đang hoạt động và được gán quản lý kho `WH01`.
- **Các bước thực hiện:** Gửi `POST /api/auth/login` với `username = "manager01"`, `password = "1234567"`.
- **Kết quả mong đợi:** Trả về HTTP `200 OK` và `accessToken` mang vai trò `ROLE_WAREHOUSE_MANAGER`.
- **Kết quả thực tế:** Đăng nhập thành công, nhận token hợp lệ. Trạng thái: **Đạt**.

#### `SEC-03`: Tạo mới tài khoản nhân viên gán phạm vi kho WH01
- **Tác nhân:** Quản trị viên (`admin`).
- **Điều kiện ban đầu:** Đã đăng nhập bằng quyền Quản trị viên.
- **Các bước thực hiện:** Gửi `POST /api/users` với thông tin tài khoản thử nghiệm mới (`role = "ROLE_OPERATOR"`, `assignedWarehouseIds = [1]`, `primaryWarehouseId = 1`).
- **Kết quả mong đợi:** HTTP `200 OK`, lưu thông tin nhân viên mới kèm bản ghi phân quyền kho `WH01`.
- **Kết quả thực tế:** Tạo thành công tài khoản mới với đầy đủ thông tin và mã định danh trong CSDL. Trạng thái: **Đạt**.

#### `SEC-04`: Kiểm tra dữ liệu đăng nhập ban đầu của tài khoản mới tạo
- **Tác nhân:** Quản trị viên (`admin`).
- **Điều kiện ban đầu:** Tài khoản ở `SEC-03` chưa từng thực hiện đăng nhập.
- **Các bước thực hiện:** Kiểm tra các trường `lastLoginIp` và `lastLoginAt` trong dữ liệu phản hồi từ API quản lý nhân sự.
- **Kết quả mong đợi:** Cả `lastLoginIp` và `lastLoginAt` đều mang giá trị `null` (trên giao diện hiển thị `"Chưa đăng nhập"`).
- **Kết quả thực tế:** Hệ thống trả đúng `lastLoginIp = null` và `lastLoginAt = null`. Trạng thái: **Đạt**.

#### `SEC-05`: Đăng nhập trên Thiết bị 1 kèm địa chỉ IP giả lập
- **Tác nhân:** Thủ kho kiểm thử.
- **Điều kiện ban đầu:** Tài khoản tạo ở `SEC-03` đã kích hoạt.
- **Các bước thực hiện:** Gửi `POST /api/auth/login` kèm header `X-Forwarded-For: 203.0.113.77` và `User-Agent: Chrome/120 Device1`.
- **Kết quả mong đợi:** HTTP `200 OK`, cấp JWT cho phiên Thiết bị 1 và ghi nhận phiên làm việc mới vào CSDL.
- **Kết quả thực tế:** Đăng nhập thành công, nhận JWT Thiết bị 1. Trạng thái: **Đạt**.

#### `SEC-06`: Chặn Thủ kho truy cập API danh sách tài khoản
- **Tác nhân:** Thủ kho kiểm thử (Thiết bị 1).
- **Điều kiện ban đầu:** Đang sử dụng token mang vai trò `ROLE_OPERATOR`.
- **Các bước thực hiện:** Gửi `GET /api/users`.
- **Kết quả mong đợi:** Bộ lọc bảo mật chặn yêu cầu với mã HTTP `403 Forbidden`.
- **Kết quả thực tế:** Hệ thống từ chối truy cập và trả về mã `403`. Trạng thái: **Đạt**.

#### `SEC-07`: Chặn Thủ kho xem cấu hình Ma trận phân quyền RBAC
- **Tác nhân:** Thủ kho kiểm thử (Thiết bị 1).
- **Điều kiện ban đầu:** Đang sử dụng token `ROLE_OPERATOR`.
- **Các bước thực hiện:** Gửi `GET /api/users/rbac/matrix`.
- **Kết quả mong đợi:** Trả về HTTP `403 Forbidden`.
- **Kết quả thực tế:** Hệ thống trả về mã `403`. Trạng thái: **Đạt**.

#### `SEC-08`: Chặn Thủ kho gọi API khởi tạo người dùng mới
- **Tác nhân:** Thủ kho kiểm thử (Thiết bị 1).
- **Điều kiện ban đầu:** Đang sử dụng token `ROLE_OPERATOR`.
- **Các bước thực hiện:** Gửi `POST /api/users` với dữ liệu tạo tài khoản mới.
- **Kết quả mong đợi:** Trả về HTTP `403 Forbidden`.
- **Kết quả thực tế:** Hệ thống trả về mã `403`. Trạng thái: **Đạt**.

#### `SEC-09`: Chặn Trưởng kho gọi chức năng cưỡng chế đăng xuất của Admin
- **Tác nhân:** Trưởng kho (`manager01`).
- **Điều kiện ban đầu:** Đang sử dụng token `ROLE_WAREHOUSE_MANAGER`.
- **Các bước thực hiện:** Gửi `POST /api/users/{id}/force-logout` nhắm vào tài khoản nhân viên kiểm thử.
- **Kết quả mong đợi:** Do API này chỉ dành riêng cho Quản trị viên hệ thống, hệ thống phải trả HTTP `403 Forbidden`.
- **Kết quả thực tế:** Hệ thống từ chối với mã `403`. Trạng thái: **Đạt**.

---

### 2.2. Chống truy cập chéo (IDOR) & Quản lý phiên đồng thời FIFO (`SEC-10` – `SEC-20`)

#### `SEC-10`: Chặn hành vi IDOR đọc danh sách phiên của tài khoản khác
- **Tác nhân:** Thủ kho kiểm thử.
- **Điều kiện ban đầu:** Tài khoản thử nghiệm có ID khác `1`.
- **Các bước thực hiện:** Dùng token của Thủ kho gọi `GET /api/users/1/sessions` (xem phiên của Root Admin).
- **Kết quả mong đợi:** Cơ chế `enforceSelfOrAdmin` phát hiện truy cập trái phép và trả HTTP `403 Forbidden`.
- **Kết quả thực tế:** Hệ thống trả về mã `403`. Trạng thái: **Đạt**.

#### `SEC-11`: Chặn hành vi IDOR thu hồi phiên của tài khoản khác
- **Tác nhân:** Thủ kho kiểm thử.
- **Điều kiện ban đầu:** Tài khoản thử nghiệm có ID khác `1`.
- **Các bước thực hiện:** Gửi `DELETE /api/users/1/sessions/fake-session-id`.
- **Kết quả mong đợi:** Trả về HTTP `403 Forbidden`.
- **Kết quả thực tế:** Hệ thống trả về mã `403`. Trạng thái: **Đạt**.

#### `SEC-12`: Đọc danh sách phiên cá nhân và xác minh địa chỉ IP ghi nhận
- **Tác nhân:** Thủ kho kiểm thử (Thiết bị 1).
- **Điều kiện ban đầu:** Đã đăng nhập Thiết bị 1 với IP `203.0.113.77`.
- **Các bước thực hiện:** Gửi `GET /api/users/me/sessions`.
- **Kết quả mong đợi:** HTTP `200 OK`, danh sách trả về đúng `1` phiên hoạt động có `ipAddress = "203.0.113.77"`.
- **Kết quả thực tế:** Số lượng phiên bằng `1`, địa chỉ IP khớp chính xác. Trạng thái: **Đạt**.

#### `SEC-13`: Đăng nhập bổ sung trên Thiết bị 2 cùng tài khoản
- **Tác nhân:** Thủ kho kiểm thử.
- **Điều kiện ban đầu:** Tài khoản đang có 1 phiên hoạt động.
- **Các bước thực hiện:** Gửi `POST /api/auth/login` kèm `X-Forwarded-For: 203.0.113.78` và `User-Agent: Chrome/120 Device2`.
- **Kết quả mong đợi:** HTTP `200 OK`, cấp JWT cho Thiết bị 2.
- **Kết quả thực tế:** Đăng nhập thành công, nhận JWT Thiết bị 2. Trạng thái: **Đạt**.

#### `SEC-14`: Kiểm tra hai thiết bị hoạt động song song ở ngưỡng tối đa (2 thiết bị)
- **Tác nhân:** Thủ kho kiểm thử (Thiết bị 1 và Thiết bị 2).
- **Điều kiện ban đầu:** Đã có token của Thiết bị 1 và Thiết bị 2.
- **Các bước thực hiện:** Gọi `GET /api/auth/me` lần lượt bằng token Thiết bị 1 và token Thiết bị 2.
- **Kết quả mong đợi:** Cả hai thiết bị đều hợp lệ và nhận HTTP `200 OK`.
- **Kết quả thực tế:** Cả hai yêu cầu đều trả `200 OK`. Trạng thái: **Đạt**.

#### `SEC-15`: Đăng nhập trên Thiết bị 3 vượt quá giới hạn cho phép
- **Tác nhân:** Thủ kho kiểm thử.
- **Điều kiện ban đầu:** Tài khoản đang giữ đủ 2 phiên hoạt động (Thiết bị 1 và 2).
- **Các bước thực hiện:** Chờ `150ms` để phân tách dấu thời gian tạo phiên, sau đó gửi `POST /api/auth/login` với `X-Forwarded-For: 203.0.113.79` và `User-Agent: Chrome/120 Device3`.
- **Kết quả mong đợi:** HTTP `200 OK`, hệ thống cho phép đăng nhập Thiết bị 3 và kích hoạt quy tắc FIFO.
- **Kết quả thực tế:** Đăng nhập Thiết bị 3 thành công. Trạng thái: **Đạt**.

#### `SEC-16`: Cơ chế FIFO tự động thu hồi phiên cũ nhất (Thiết bị 1)
- **Tác nhân:** Thủ kho kiểm thử (Thiết bị 1).
- **Điều kiện ban đầu:** Thiết bị 3 vừa đăng nhập ở `SEC-15`.
- **Các bước thực hiện:** Dùng token cũ của Thiết bị 1 gọi `GET /api/auth/me` và `GET /api/auth/session-status`.
- **Kết quả mong đợi:** Phiên Thiết bị 1 đã bị đẩy vào danh sách thu hồi trên Redis và CSDL; `/auth/me` trả `401 Unauthorized` và `/auth/session-status` từ chối phiên.
- **Kết quả thực tế:** `/auth/me` trả `401` và trạng thái phiên bị từ chối. Trạng thái: **Đạt**.

#### `SEC-17`: Hai thiết bị mới hơn (Thiết bị 2 và 3) tiếp tục duy trì hoạt động
- **Tác nhân:** Thủ kho kiểm thử (Thiết bị 2 và Thiết bị 3).
- **Điều kiện ban đầu:** Thiết bị 1 đã bị thu hồi ở `SEC-16`.
- **Các bước thực hiện:** Gọi `GET /api/auth/me` bằng token của Thiết bị 2 và Thiết bị 3.
- **Kết quả mong đợi:** Cả hai thiết bị đều nhận HTTP `200 OK`.
- **Kết quả thực tế:** Thiết bị 2 và Thiết bị 3 đều trả `200 OK`. Trạng thái: **Đạt**.

#### `SEC-18`: Người dùng tự thu hồi các thiết bị đăng nhập khác
- **Tác nhân:** Thủ kho kiểm thử (Thiết bị 3).
- **Điều kiện ban đầu:** Đang có hai phiên song song là Thiết bị 2 và Thiết bị 3.
- **Các bước thực hiện:** Từ Thiết bị 3 gửi yêu cầu `DELETE /api/users/me/sessions/others`.
- **Kết quả mong đợi:** HTTP `200 OK`, thu hồi mọi phiên khác ngoại trừ Thiết bị 3.
- **Kết quả thực tế:** Thu hồi thành công (`200 OK`). Trạng thái: **Đạt**.

#### `SEC-19`: Xác nhận Thiết bị 2 bị thu hồi trong khi Thiết bị 3 vẫn giữ nguyên hiệu lực
- **Tác nhân:** Thủ kho kiểm thử (Thiết bị 2 và Thiết bị 3).
- **Điều kiện ban đầu:** Vừa thực thi `SEC-18`.
- **Các bước thực hiện:** Gọi `GET /api/auth/me` lần lượt bằng token Thiết bị 2 và token Thiết bị 3.
- **Kết quả mong đợi:** Thiết bị 2 nhận `401 Unauthorized`, Thiết bị 3 tiếp tục nhận `200 OK`.
- **Kết quả thực tế:** Thiết bị 2 trả `401`, Thiết bị 3 trả `200 OK`. Trạng thái: **Đạt**.

#### `SEC-20`: Đồng bộ thông tin IP và thời gian đăng nhập mới nhất lên danh sách quản trị
- **Tác nhân:** Quản trị viên (`admin`).
- **Điều kiện ban đầu:** Lần đăng nhập gần nhất của tài khoản kiểm thử là từ Thiết bị 3 (`203.0.113.79`).
- **Các bước thực hiện:** Gửi `GET /api/users` và kiểm tra thông tin của tài khoản kiểm thử.
- **Kết quả mong đợi:** `lastLoginIp = "203.0.113.79"` và `lastLoginAt` khác `null`.
- **Kết quả thực tế:** Dữ liệu hiển thị khớp đúng IP `203.0.113.79` và dấu thời gian tương ứng. Trạng thái: **Đạt**.

---

### 2.3. Cưỡng chế đăng xuất, Khóa/Mở khóa tài khoản & Đổi mật khẩu (`SEC-21` – `SEC-32`)

#### `SEC-21`: Quản trị viên thực hiện cưỡng chế đăng xuất nhân viên
- **Tác nhân:** Quản trị viên (`admin`).
- **Điều kiện ban đầu:** Tài khoản kiểm thử đang còn phiên Thiết bị 3 hoạt động.
- **Các bước thực hiện:** Gửi `POST /api/users/{id}/force-logout`.
- **Kết quả mong đợi:** HTTP `200 OK`, thu hồi toàn bộ phiên đang tồn tại của tài khoản mục tiêu.
- **Kết quả thực tế:** Thực thi thành công (`200 OK`). Trạng thái: **Đạt**.

#### `SEC-22`: Token hiện hành mất hiệu lực ngay sau lệnh cưỡng chế đăng xuất
- **Tác nhân:** Thủ kho kiểm thử (Thiết bị 3).
- **Điều kiện ban đầu:** Vừa thực thi `SEC-21`.
- **Các bước thực hiện:** Gọi `GET /api/auth/me` bằng token Thiết bị 3.
- **Kết quả mong đợi:** Trả về HTTP `401 Unauthorized`.
- **Kết quả thực tế:** Hệ thống từ chối với mã `401`. Trạng thái: **Đạt**.

#### `SEC-23`: Quản trị viên khóa tài khoản nhân viên (`isActive = false`)
- **Tác nhân:** Quản trị viên (`admin`).
- **Điều kiện ban đầu:** Đăng nhập lại tài khoản kiểm thử để tạo phiên mới, sau đó Admin thực hiện khóa tài khoản.
- **Các bước thực hiện:** Gửi `PUT /api/users/{id}/status` với nội dung `{"isActive": false}`.
- **Kết quả mong đợi:** HTTP `200 OK`, tài khoản chuyển sang trạng thái khóa và toàn bộ phiên bị thu hồi.
- **Kết quả thực tế:** Khóa tài khoản thành công. Trạng thái: **Đạt**.

#### `SEC-24`: Token đang hoạt động bị vô hiệu hóa tức thì khi tài khoản bị khóa
- **Tác nhân:** Thủ kho kiểm thử.
- **Điều kiện ban đầu:** Tài khoản vừa bị khóa ở `SEC-23` trong khi token vẫn còn hạn 24 giờ.
- **Các bước thực hiện:** Dùng token trước lúc khóa gọi `GET /api/auth/me`.
- **Kết quả mong đợi:** Trả về HTTP `401 Unauthorized`.
- **Kết quả thực tế:** Hệ thống trả mã `401`. Trạng thái: **Đạt**.

#### `SEC-25`: Chặn tài khoản đang bị khóa thực hiện đăng nhập mới
- **Tác nhân:** Thủ kho kiểm thử.
- **Điều kiện ban đầu:** Tài khoản đang ở trạng thái khóa (`isActive = false`).
- **Các bước thực hiện:** Gửi `POST /api/auth/login` với đúng tên đăng nhập và mật khẩu.
- **Kết quả mong đợi:** Từ chối đăng nhập với mã HTTP `403 Forbidden`.
- **Kết quả thực tế:** Hệ thống chặn đăng nhập với mã `403`. Trạng thái: **Đạt**.

#### `SEC-26`: Chặn khóa tài khoản Quản trị viên gốc (`id = 1`)
- **Tác nhân:** Quản trị viên (`admin`).
- **Điều kiện ban đầu:** Tài khoản gốc `admin` giữ quyền quản trị tối cao của hệ thống.
- **Các bước thực hiện:** Gửi `PUT /api/users/1/status` với `{"isActive": false}`.
- **Kết quả mong đợi:** Từ chối thao tác để bảo đảm không mất quyền quản trị, trả mã HTTP `400 Bad Request`.
- **Kết quả thực tế:** Hệ thống từ chối với mã `400`. Trạng thái: **Đạt**.

#### `SEC-27`: Quản trị viên mở khóa lại tài khoản nhân viên
- **Tác nhân:** Quản trị viên (`admin`).
- **Điều kiện ban đầu:** Tài khoản kiểm thử đang bị khóa.
- **Các bước thực hiện:** Gửi `PUT /api/users/{id}/status` với `{"isActive": true}`.
- **Kết quả mong đợi:** HTTP `200 OK`, tài khoản khôi phục trạng thái hoạt động.
- **Kết quả thực tế:** Mở khóa thành công (`200 OK`). Trạng thái: **Đạt**.

#### `SEC-28`: Từ chối đổi mật khẩu khi nhập sai mật khẩu hiện tại
- **Tác nhân:** Thủ kho kiểm thử.
- **Điều kiện ban đầu:** Tài khoản đã mở khóa và đăng nhập lại thành công.
- **Các bước thực hiện:** Gửi `PUT /api/users/change-password` với trường `currentPassword` sai.
- **Kết quả mong đợi:** Trả về HTTP `400 Bad Request`.
- **Kết quả thực tế:** Hệ thống trả mã `400`. Trạng thái: **Đạt**.

#### `SEC-29`: Chặn hành vi đổi hộ mật khẩu cho người dùng khác
- **Tác nhân:** Thủ kho kiểm thử.
- **Điều kiện ban đầu:** Đang sử dụng token của Thủ kho kiểm thử.
- **Các bước thực hiện:** Gửi `PUT /api/users/change-password` nhưng truyền `username = "manager01"` trong phần thân yêu cầu.
- **Kết quả mong đợi:** Phát hiện bất khớp với danh tính JWT hiện hành, trả HTTP `403 Forbidden`.
- **Kết quả thực tế:** Hệ thống chặn với mã `403`. Trạng thái: **Đạt**.

#### `SEC-30`: Đổi mật khẩu cá nhân thành công với mật khẩu hợp lệ
- **Tác nhân:** Thủ kho kiểm thử.
- **Điều kiện ban đầu:** Nhập đúng mật khẩu hiện tại và mật khẩu mới đạt quy chuẩn.
- **Các bước thực hiện:** Gửi `PUT /api/users/change-password`.
- **Kết quả mong đợi:** HTTP `200 OK`, lưu mã băm BCrypt của mật khẩu mới.
- **Kết quả thực tế:** Đổi mật khẩu thành công (`200 OK`). Trạng thái: **Đạt**.

#### `SEC-31`: Thu hồi ngay token cũ sau khi đổi mật khẩu
- **Tác nhân:** Thủ kho kiểm thử.
- **Điều kiện ban đầu:** Vừa thực hiện xong `SEC-30`.
- **Các bước thực hiện:** Dùng token trước lúc đổi mật khẩu gọi `GET /api/auth/me`.
- **Kết quả mong đợi:** Token cũ bị hủy, trả về HTTP `401 Unauthorized`.
- **Kết quả thực tế:** Hệ thống trả mã `401`. Trạng thái: **Đạt**.

#### `SEC-32`: Đăng nhập lại thành công bằng mật khẩu mới
- **Tác nhân:** Thủ kho kiểm thử.
- **Điều kiện ban đầu:** Mật khẩu mới đã được áp dụng ở `SEC-30`.
- **Các bước thực hiện:** Gửi `POST /api/auth/login` với mật khẩu mới.
- **Kết quả mong đợi:** HTTP `200 OK`, cấp token truy cập mới.
- **Kết quả thực tế:** Đăng nhập thành công. Trạng thái: **Đạt**.

---

### 2.4. Quên mật khẩu OTP, Chống dò mật khẩu (Brute-Force) & Nhật ký kiểm toán (`SEC-33` – `SEC-42`)

#### `SEC-33`: Chính sách Anti-Enumeration khi gửi OTP cho tài khoản không tồn tại
- **Tác nhân:** Người dùng chưa đăng nhập.
- **Điều kiện ban đầu:** Định danh nhập vào không tồn tại trong cơ sở dữ liệu.
- **Các bước thực hiện:** Gửi `POST /api/auth/forgot-password/send-otp` với một tên đăng nhập không tồn tại.
- **Kết quả mong đợi:** Trả về phản hồi trung tính HTTP `200 OK` (`emailSent = true`) để kẻ tấn công không dò được tài khoản nào có thật trong hệ thống.
- **Kết quả thực tế:** Phản hồi HTTP `200 OK`, `emailSent = true`. Trạng thái: **Đạt**.

#### `SEC-34`: Từ chối xác thực khi nhập sai mã OTP
- **Tác nhân:** Người dùng chưa đăng nhập.
- **Điều kiện ban đầu:** Không có mã OTP hợp lệ khớp `"000000"`.
- **Các bước thực hiện:** Gửi `POST /api/auth/forgot-password/verify-otp` với `otpCode = "000000"`.
- **Kết quả mong đợi:** Trả về HTTP `400 Bad Request`.
- **Kết quả thực tế:** Hệ thống từ chối với mã `400`. Trạng thái: **Đạt**.

#### `SEC-35`: Chặn đặt lại mật khẩu bằng OTP chưa được xác thực
- **Tác nhân:** Người dùng chưa đăng nhập.
- **Điều kiện ban đầu:** Chưa xác thực OTP hợp lệ cho tài khoản mục tiêu.
- **Các bước thực hiện:** Gửi `POST /api/auth/forgot-password/reset` với `otpCode = "000000"` và mật khẩu mới.
- **Kết quả mong đợi:** Trả về HTTP `400 Bad Request`.
- **Kết quả thực tế:** Hệ thống từ chối với mã `400`. Trạng thái: **Đạt**.

#### `SEC-36` – `SEC-39`: Nhập sai mật khẩu lần 1 đến lần 4 (chưa chạm ngưỡng khóa)
- **Tác nhân:** Người dùng chưa đăng nhập.
- **Điều kiện ban đầu:** Bộ đếm sai mật khẩu trên Redis đang ở trạng thái ban đầu (`0`).
- **Các bước thực hiện:** Thực hiện lần lượt 4 lần gửi `POST /api/auth/login` với mật khẩu sai kèm `X-Forwarded-For: 203.0.113.77` và `X-Device-Fingerprint` cố định.
- **Kết quả mong đợi:** Cả 4 lần (tương ứng `SEC-36`, `SEC-37`, `SEC-38`, `SEC-39`) đều trả mã HTTP `401 Unauthorized` kèm số lần thử còn lại giảm dần.
- **Kết quả thực tế:** Cả 4 lần thử sai đều trả `401`, chưa kích hoạt khóa. Trạng thái: **Đạt**.

#### `SEC-40`: Nhập sai mật khẩu lần 5 kích hoạt khóa Brute-Force mức 1
- **Tác nhân:** Người dùng chưa đăng nhập.
- **Điều kiện ban đầu:** Đã ghi nhận 4 lần sai liên tiếp (`MAX_FAILED_LOGIN_ATTEMPTS = 5`).
- **Các bước thực hiện:** Gửi tiếp yêu cầu `POST /api/auth/login` lần thứ 5 với mật khẩu sai.
- **Kết quả mong đợi:** Hệ thống kích hoạt khóa mức 1 (`60` giây) theo tài khoản, IP và thiết bị; trả về HTTP `400 Bad Request`.
- **Kết quả thực tế:** Lần thứ 5 bị chặn ngay với mã `400`. Trạng thái: **Đạt**.

#### `SEC-41`: Kiểm tra API trạng thái khóa đăng nhập (`lockout-status`)
- **Tác nhân:** Người dùng chưa đăng nhập.
- **Điều kiện ban đầu:** Tài khoản vừa bị khóa ở `SEC-40`.
- **Các bước thực hiện:** Gửi `GET /api/auth/lockout-status` kèm tham số tài khoản và `deviceFingerprint`.
- **Kết quả mong đợi:** HTTP `200 OK`, trả về `blocked = true`, `lockLevel = 1` và `remainingSeconds > 0`.
- **Kết quả thực tế:** `blocked = true`, `lockLevel = 1`, `remainingSeconds > 0`. Trạng thái: **Đạt**.

#### `SEC-42`: Kiểm tra tính đầy đủ của nhật ký kiểm toán an ninh (`wms_audit_log`)
- **Tác nhân:** Quản trị viên (`admin`).
- **Điều kiện ban đầu:** Đã thực thi xong chuỗi thao tác tạo, cưỡng chế đăng xuất, khóa, mở khóa và đổi mật khẩu trên tài khoản kiểm thử.
- **Các bước thực hiện:** Gửi `GET /api/users/{id}/audit-logs`.
- **Kết quả mong đợi:** Danh sách nhật ký phải ghi nhận đủ 5 loại hành động: `USER_CREATE`, `FORCE_LOGOUT`, `USER_LOCK`, `USER_UNLOCK`, `USER_CHANGE_PASSWORD`.
- **Kết quả thực tế:** Đầy đủ cả 5 mã sự kiện kiểm toán với thời gian và IP thực hiện chính xác. Trạng thái: **Đạt**.

---

## 3. Kiểm thử đơn vị Backend (`UT-SEC-01` đến `UT-SEC-07`)

| Mã TC | Lớp & Phương thức kiểm thử | Nội dung kiểm tra | Kết quả |
| :--- | :--- | :--- | :---: |
| `UT-SEC-01` | `LoginAttemptServiceUnitTest.shouldNotBlockBeforeMaxAttempts` | 4 lần đăng nhập sai đầu tiên không khóa tài khoản; `remainingAttempts` đếm lùi đúng `4 → 3 → 2 → 1`. | Đạt |
| `UT-SEC-02` | `LoginAttemptServiceUnitTest.shouldBlockAtFifthAttempt` | Lần đăng nhập sai thứ 5 kích hoạt khóa mức 1 (`lockLevel = 1`) với thời gian khóa `60` giây. | Đạt |
| `UT-SEC-03` | `LoginAttemptServiceUnitTest.shouldResetOnSuccessfulLogin` | Sau 3 lần sai, đăng nhập đúng mật khẩu sẽ xóa lịch sử sai và khôi phục `5` lượt thử. | Đạt |
| `UT-SEC-04` | `LoginAttemptServiceUnitTest.shouldCleanupExpiredRecordsWithoutError` | Tác vụ dọn dẹp các bản ghi hết hạn chạy an toàn, không phát sinh lỗi bộ nhớ. | Đạt |
| `UT-SEC-05` | `BusinessLogicRegressionUnitTest.userMapperIncludesLastLoginIpAndTimeFromSession` | `UserMapper` ánh xạ chính xác `lastLoginIp` và `lastLoginAt` từ phiên gần nhất hoặc trả `null` khi chưa từng đăng nhập. | Đạt |
| `UT-SEC-06` | `BusinessLogicRegressionUnitTest.warehouseAccessPriceViewFailsClosedWhenManagerLacksPermission` | Khi Trưởng kho bị tắt quyền `PRICE_VIEW` trong CSDL, `canViewPrices()` trả `false` thay vì tự động cho phép. | Đạt |
| `UT-SEC-07` | `BusinessLogicRegressionUnitTest.userMapperRejectsUnknownRoleName` | `normalizeRoleName()` chuẩn hóa `"manager"` thành `ROLE_WAREHOUSE_MANAGER` và từ chối vai trò không nằm trong danh sách cho phép. | Đạt |

---

## 4. Tổng hợp kiểm soát tuân thủ bảo mật hệ thống

| Tiêu chí bảo mật | Cơ chế kiểm soát đã cài đặt | Phương thức kiểm chứng | Kết quả |
| :--- | :--- | :--- | :---: |
| **Xác thực JWT gắn trạng thái CSDL** (`JwtAuthenticationFilter`, `AuthController`) | Kiểm tra chữ ký JWT, danh sách thu hồi Redis/DB, cờ `isActive` và `expiresAt` trực tiếp từ `wms_user`; từ chối token nếu người dùng không tồn tại hoặc không có vai trò; yêu cầu đổi mật khẩu trước khi gọi API nghiệp vụ nếu `mustChangePassword = true`. | Filter bảo mật + API E2E (`SEC-22`, `SEC-24`, `SEC-31`) | Đạt |
| **Chống Brute-Force đa định danh** (`AuthController`, `RedisLoginAttemptService`) | Cho phép đăng nhập bằng tên đăng nhập hoặc email nhưng quy về cùng khóa tài khoản chuẩn hóa, IP và Device Fingerprint; khóa lũy tiến (`60s` → `180s` → `900s` → `3600s`) và xóa bộ đếm khi đăng nhập đúng. | Unit Test (`UT-SEC-01..04`) + API E2E (`SEC-36..41`) + UI Chrome | Đạt |
| **Quản lý phiên FIFO & Chống IDOR** (`UserSessionServiceImpl`, `UserSessionController`) | Giới hạn tối đa 2 thiết bị đồng thời kèm khóa `PESSIMISTIC_WRITE` (`findByIdForUpdate`); tự động thu hồi phiên khi thay đổi vai trò, phạm vi kho, thời hạn sử dụng hoặc mật khẩu; kiểm tra quyền `ROLE_ADMIN` từ `SecurityContextHolder`. | API E2E (`SEC-10..21`) + UI Chrome | Đạt |
| **Bảo vệ tài khoản quản trị & quyền `PRICE_VIEW`** (`UserServiceImpl`, `WarehouseAccessService`, `UserMapper`) | Ngăn tự khóa hoặc tự hạ quyền tài khoản đang đăng nhập, bảo vệ Root Admin (`id = 1`) và duy trì tối thiểu 1 Admin còn hạn sử dụng; kiểm tra quyền `PRICE_VIEW` theo cấu hình thực tế trên Ma trận RBAC. | Unit Test (`UT-SEC-06`, `UT-SEC-07`) + API E2E (`SEC-26`) | Đạt |
| **Phân tách giao diện theo vai trò** (Frontend Auth / Users / Operator) | Hiển thị thống nhất quyền Quản trị viên (`[✓]`) trên Ma trận RBAC; ẩn các nút thao tác quản trị (`Thêm`, `Sửa`, `Khóa`, `Nhật ký an ninh`, `Ma trận`) khỏi Manager và chặn truy cập `/users` đối với Operator; cung cấp quản lý hồ sơ/mật khẩu/phiên cho Thủ kho trên `/operator`. | Kiểm thử trực tiếp trên Chrome (không phát sinh lỗi Console hoặc `403`) | Đạt |

---

## 5. Hình ảnh minh chứng giao diện thực tế (`1440x900`)

### 5.1. Đăng nhập, Quên mật khẩu OTP & Phòng chống Brute-Force
| Hình 1.1: Màn hình đăng nhập Smart WMS (`SEC-01`) | Hình 1.2: Khôi phục mật khẩu — Bước 1 nhập tài khoản/email (`SEC-33`) | Hình 1.3: Khôi phục mật khẩu — Bước 2 nhập mã OTP 6 chữ số có hạn 3 phút (`SEC-34`, `SEC-35`) |
| :---: | :---: | :---: |
| ![Màn hình đăng nhập](screenshots/group01/01_login_page.png) | ![Hộp thoại quên mật khẩu bước 1](screenshots/group01/02_forgot_password_modal.png) | ![Xác thực mã OTP 6 chữ số](screenshots/group01/02b_forgot_password_otp_verify.png) |

| Hình 1.4: Thông báo sai mật khẩu `401` (`SEC-36` – `SEC-39`) | Hình 1.5: Khóa Brute-Force mức 1 kèm bộ đếm 60s (`SEC-40`, `SEC-41`) |
| :---: | :---: |
| ![Báo lỗi đăng nhập 401](screenshots/group01/03_login_invalid_401.png) | ![Khóa Brute-Force mức 1](screenshots/group01/04_bruteforce_lockout_level1.png) |

### 5.2. Quản lý vòng đời tài khoản nhân sự (`/users`)
| Hình 1.6: Danh sách nhân sự, KPI & IP đăng nhập cuối (`SEC-04`, `SEC-20`, `SEC-26`) | Hình 1.7: Biểu mẫu 3 bước thêm tài khoản mới (`SEC-03`) | Hình 1.8: Xem chi tiết hồ sơ & kho phụ trách (`SEC-20`) |
| :---: | :---: | :---: |
| ![Danh sách nhân sự](screenshots/group01/05_admin_users_dashboard.png) | ![Thêm tài khoản mới](screenshots/group01/06_create_user_wizard.png) | ![Chi tiết nhân sự](screenshots/group01/07_user_detail_modal.png) |

| Hình 1.9: Chỉnh sửa thông tin, vai trò & phạm vi kho | Hình 1.10: Cấp lại mật khẩu bảo mật | Hình 1.11: Hộp thoại xác nhận khóa tài khoản (`SEC-23`) |
| :---: | :---: | :---: |
| ![Chỉnh sửa tài khoản](screenshots/group01/08_edit_user_modal.png) | ![Cấp lại mật khẩu](screenshots/group01/09_reset_password_modal.png) | ![Khóa tài khoản](screenshots/group01/10_lock_user_modal.png) |

| Hình 1.12: Trạng thái tài khoản `Đã Khóa` trên bảng (`SEC-23`) | Hình 1.13: Chặn tài khoản đang khóa đăng nhập `403` (`SEC-25`) |
| :---: | :---: |
| ![Trạng thái đã khóa](screenshots/group01/11_user_locked_table.png) | ![Chặn tài khoản khóa đăng nhập](screenshots/group01/20_locked_user_login_403.png) |

### 5.3. Ma trận phân quyền RBAC, Nhật ký kiểm toán & Mạng kho tin cậy
| Hình 1.14: Ma trận phân quyền theo vai trò (`SEC-07`) | Hình 1.15: Nhật ký kiểm toán 5 sự kiện bảo mật (`SEC-42`) |
| :---: | :---: |
| ![Ma trận phân quyền](screenshots/group01/12_rbac_matrix_fixed.png) | ![Nhật ký kiểm toán](screenshots/group01/13_security_audit_logs_tab.png) |

| Hình 1.16: Danh sách phiên & cưỡng chế đăng xuất (`SEC-14`, `SEC-21`) | Hình 1.17: Cấu hình dải IP mạng kho CIDR & phiên thiết bị (`SEC-15`) |
| :---: | :---: |
| ![Quản lý phiên thiết bị](screenshots/group01/14_security_sessions_tab.png) | ![Mạng kho tin cậy](screenshots/group01/15_pda_trusted_networks_tab.png) |

### 5.4. Hồ sơ cá nhân, Phiên đồng thời FIFO & Cô lập quyền Manager / Operator
| Hình 1.18: Thủ kho mở hồ sơ cá nhân tại `/operator` (`SEC-05`) | Hình 1.19: Giao diện đổi mật khẩu cá nhân (`SEC-28`, `SEC-30`) | Hình 1.20: Danh sách thiết bị đăng nhập tối đa `2/2` (`SEC-12`, `SEC-13`, `SEC-18`) |
| :---: | :---: | :---: |
| ![Hồ sơ Thủ kho](screenshots/group01/16_profile_info_operator.png) | ![Đổi mật khẩu cá nhân](screenshots/group01/17_profile_change_password.png) | ![Thiết bị đăng nhập FIFO](screenshots/group01/18_profile_active_sessions.png) |

| Hình 1.21: Thông báo đăng xuất an toàn | Hình 1.22: Giao diện Trưởng kho xem nhân sự (`SEC-02`, `SEC-09`) | Hình 1.23: Route Guard điều hướng Thủ kho về `/operator` (`SEC-06`) |
| :---: | :---: | :---: |
| ![Đăng xuất thành công](screenshots/group01/19_logout_success_banner.png) | ![Giao diện Trưởng kho](screenshots/group01/21_manager_users_rbac.png) | ![Chặn Thủ kho vào trang quản trị](screenshots/group01/22_operator_rbac_guard.png) |
