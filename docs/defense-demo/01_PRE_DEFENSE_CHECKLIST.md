# 22. CHECKLIST CHUẨN BỊ TRƯỚC BUỔI BẢO VỆ (`PRE-DEFENSE CHECKLIST`)

> Thực hiện tuần tự danh sách **20 hạng mục** dưới đây trước giờ bảo vệ ít nhất **60 phút** (và kiểm tra nhanh lại **15 phút** trước khi bước vào hội trường).

---

## A. Kiểm tra hạ tầng Container & Dịch vụ (Hạng mục 1–7)

- [ ] **1. Docker Stack 5 container chạy khỏe (`Up` / `healthy`):**
  ```powershell
  Set-Location "D:\Project-Tot-Nghiep\smart-wms"
  docker compose ps
  ```
  *(Đảm bảo đủ 5 dịch vụ: MySQL, Redis, RabbitMQ, Spring Boot Backend, Frontend/Nginx)*

- [ ] **2. Backend API sẵn sàng (cổng `8080` / proxy Nginx `3000`):**
  ```powershell
  Invoke-RestMethod -Uri "http://localhost:3000/api/v1/auth/lockout-status?username=admin" -Method Get
  ```

- [ ] **3. Frontend SPA tải sạch trên Chrome Desktop (`1440×900`) & PDA (`430×880`):**
  Mở `http://localhost:3000/login` — không có màn hình trắng hay lỗi console đỏ.

- [ ] **4. MySQL 8.0 đã chạy đủ Flyway `V1`–`V5` và Trigger bất biến:**
  Kiểm tra không có migration lỗi (`flyway_schema_history` success = `1` toàn bộ).

- [ ] **5. Redis hoạt động bình thường:**
  Thử đăng nhập sai 1 lần hoặc đăng xuất thử 1 tài khoản phụ để xác nhận JWT Blacklist & Lockout không báo lỗi kết nối Redis.

- [ ] **6. RabbitMQ sẵn sàng xử lý `Xuất Ngầm`:**
  Kiểm tra container RabbitMQ đang chạy để khi bấm **`Xuất Ngầm`** tại `/reports` không bị treo ở trạng thái `Đang chờ hàng đợi RabbitMQ...`.

- [ ] **7. Kết nối mạng Internet & `GEMINI_API_KEY` cho Kora AI:**
  Kiểm tra trong `.env` có `GEMINI_API_KEY` (không đọc/chiếu key lên màn hình trước hội đồng!) và gửi thử 1 câu ngắn vào `/smartquery` xem Gemini phản hồi trong `< 5` giây. Nếu Wi-Fi hội trường yếu/chặn, chuẩn bị sẵn **4G Phát Wifi (Hotspot)**.

---

## B. Kiểm tra Tài khoản & Dữ liệu DEMO (Hạng mục 8–12)

- [ ] **8. Sẵn sàng đủ 3 tài khoản + tài khoản dự phòng (đã ghi chú riêng mật khẩu, không để trong slide công khai):**
  - `admin` (`ROLE_ADMIN`)
  - `manager01` (`ROLE_WAREHOUSE_MANAGER` — `WH01`, `WH04`)
  - `operator01` (`ROLE_OPERATOR` — `WH01`)
  - `demo_mgr_wh02` (nếu demo cô lập `WH02`) & `admin1` (nếu demo 3 phiên FIFO).

- [ ] **9. Dữ liệu `DEMO-*` đã nạp sạch & khớp ngày hiện tại:**
  Nếu vừa tập dượt nháp làm thay đổi số lượng `SKU-DEMO-FEFO` hay `PO-DEMO-STAGING`, khôi phục bản sạch trước giờ G (xem Mục 19 bên dưới).

- [ ] **10. Kiểm tra lại Hạn sử dụng (`expiry_date`) của các lô Demo:**
  - `LOT-FEFO-NEAR` phải là **tương lai gần** (`CURDATE() + 10` ngày) để thuật toán FEFO vẫn chọn nó làm lô số 1!
  - `LOT-DEMO-EXP` phải là **quá khứ** (`CURDATE() - 5` ngày) để bị loại khỏi xuất thương mại!
  - `LOT-DEMO-QUA` phải đang trạng thái `QUARANTINE` tại `WH01-ZQ-QUA-R99-S01-B99`.

- [ ] **11. Kiểm tra trạng thái các chứng từ mồi:**
  - `PO-DEMO-STAGING` phải đang ở `RECEIVED` (`Staging = 100` chưa cất).
  - `SO-DEMO-HOLD` phải đang giữ `20` hộp `SKU-DEMO-LOCK` (`ALLOCATED`).
  - `SKU-DEMO-FEFO` có đúng `170` (`20 + 50 + 100`), `Reserved = 0`.
  - `SKU-DEMO-LOCK` có đúng `OnHand = 50`, `Reserved = 20`, **`Available = 0`**.

- [ ] **12. Tránh xung đột phiên trình duyệt khi demo 2 vai trò:**
  - Mở **Chrome thường (`1440×900`)** cho `manager01` / `admin`.
  - Mở **Chrome Ẩn danh (`Ctrl+Shift+N`)** bật DevTools Responsive `430×880` cho `operator01` tại `/operator` (HOẶC dùng điện thoại thật).

---

## C. Kiểm tra Thiết bị, Camera, File & Kịch bản dự phòng (Hạng mục 13–20)

- [ ] **13. Điện thoại truy cập được hệ thống (nếu demo 2 thiết bị thật):**
  - Lấy IP Wi-Fi máy tính: `ipconfig` (ví dụ `192.168.1.50`).
  - Thử truy cập `http://<IP>:3000/operator` trên trình duyệt điện thoại. Nếu firewall Windows chặn cổng `3000`, dùng ngay cửa sổ Chrome Ẩn danh `430×880` thay thế.

- [ ] **14. Camera Scanner & Tem mẫu in sẵn:**
  - Mở `/operator` trên `http://localhost:3000/operator`, bấm **`Quét Camera`** (`F1`) cấp quyền Camera sẵn để tránh hộp thoại xin quyền làm khựng giữa giờ demo.
  - Mở sẵn 1 tab ẩn chứa ảnh mã `CODE128` (`WH01-ZA-A01-R01-S01-B01`) hoặc in ra 2 miếng giấy cầm tay đưa trước webcam.
  - **Nhắc nhớ:** KHÔNG bấm nút `Quét Barcode Camera` ở Sidebar Desktop vì nút đó chỉ là `alert(...)`.

- [ ] **15. Kiểm tra phần mềm mở File Excel (`.xlsx`) & CSV:**
  Đảm bảo máy đã cài sẵn Microsoft Excel (hoặc LibreOffice Calc) và mở nhanh `< 3` giây khi tải báo cáo từ `/reports` hay xuất CSV từ Kora AI.

- [ ] **16. Chuẩn bị sẵn Terminal chạy bộ kiểm thử Backend (`65/65`):**
  Mở sẵn cửa sổ PowerShell trỏ tại `D:\Project-Tot-Nghiep\smart-wms` với lệnh đã test sẵn:
  `docker compose -f compose.test.yml up --abort-on-container-exit --exit-code-from wms-backend-test`
  *(và lưu ý không chạy `scripts/e2e/run_all.ps1` trực tiếp lên DB demo ngay trước giờ trình bày để giữ số liệu sạch).*

- [ ] **17. Chuẩn bị sẵn Ảnh minh chứng & File dự phòng:**
  - Ảnh kết quả test `SMART_WMS_Ket_Qua_Test_7_5_4_1.png` (`65/65 BUILD SUCCESS`).
  - Thư mục `docs/test-reports/` và `docs/defense-demo/`.

- [ ] **18. Kiểm tra tình huống ngoại lệ không làm hỏng số liệu chính:**
  Đặt sẵn ghi chú chỉ dùng `SKU-DEMO-LOCK` / ô khóa `B19` cho các tình huống thử lỗi, giữ nguyên `SKU-DEMO-FEFO` và `SKU-E2E-WATER` sạch cho kịch bản E2E.

- [ ] **19. Sẵn sàng quy trình Sao lưu & Khôi phục nhanh DB Demo (`mysqldump`):**
  **Trước khi tổng duyệt (tạo snapshot sạch):**
  ```powershell
  docker compose exec -T wms-mysql mysqldump -u root -p"$env:MYSQL_ROOT_PASSWORD" --single-transaction --routines --triggers --events wms_db > "C:\temp\wms_demo_clean.sql"
  ```
  *(Lưu ý: dùng đúng biến môi trường mật khẩu của container DB trong phiên shell hiện tại, không ghi password ra tài liệu).*
  **Khi cần khôi phục nguyên trạng sạch chỉ trong 5 giây:**
  ```powershell
  docker compose stop wms-backend
  Get-Content "C:\temp\wms_demo_clean.sql" | docker compose exec -T wms-mysql mysql -u root -p"$env:MYSQL_ROOT_PASSWORD" wms_db
  docker compose start wms-backend
  ```

- [ ] **20. Xử lý các sự cố có thể gây gián đoạn trên sân khấu:**
  - **Tài khoản bị khóa vì demo gõ sai nhiều lần:** Dùng `admin` vào `/users` mở khóa hoặc thử trên tài khoản phụ (`admin1`), không thử lockout trên `admin` hay `manager01` trước khi hoàn thành phần nghiệp vụ!
  - **Mất mạng Gemini API:** Chuyển sang test `POST /api/v1/smartquery/sanitize-sql` bằng PowerShell (chạy 100% nội bộ) và giải thích 4 tool trong `WmsDiagnosticTools.java`.
  - **Tạo tài khoản mới bị kẹt đổi mật khẩu:** Nhớ BỎ CHỌN checkbox **`Yêu cầu đổi mật khẩu ở lần đăng nhập tới`** khi demo tạo user ở `/users`.

