# BÁO CÁO TỔNG HỢP KIỂM THỬ HỆ THỐNG SMART WMS

**Môi trường triển khai:** Spring Boot 3.5 (Java 25), React 18 + TypeScript + Vite, MySQL 8.0 (Flyway `V1`–`V4`), Redis, RabbitMQ trên Docker Compose.

*(Ghi chú quy ước đường dẫn: các kịch bản E2E gọi qua Nginx Reverse Proxy cổng `3000` sử dụng tiền tố `/api/...`, tương ứng với `server.servlet.context-path: /api/v1` khi gọi trực tiếp Backend cổng `8080`.)*

---

## 1. Thông tin chung & Phương pháp kiểm thử

- **Hệ thống:** Smart WMS — Hệ thống Quản lý Kho Doanh nghiệp.
- **Tài liệu đối chiếu nghiệp vụ:** Chuẩn quy trình kho vận (Inbound QC, Put-away, Outbound FEFO, Transfer nội bộ, Kiểm kê mù SoD, Phân quyền RBAC theo chi nhánh kho).
- **Phương pháp thực hiện:**
  1. **Kiểm thử đơn vị và tích hợp Backend (`compose.test.yml`):** Thực thi `63` bài kiểm thử tự động bằng JUnit 5, Mockito, MockMvc và kiểm thử tranh chấp đa luồng (20 luồng đồng thời) trên container MySQL 8.0 độc lập. Kết quả: **63/63 Đạt**.
  2. **Kiểm thử tích hợp API theo luồng nghiệp vụ (`scripts/e2e/`):** Thực thi tự động `155` kịch bản kiểm tra trên 6 nhóm chức năng cùng 1 kịch bản luồng tổng hợp xuyên suốt (`live_e2e.ps1`) trực tiếp trên Docker stack. Kết quả: **100% Đạt**.
  3. **Kiểm thử giao diện trực tiếp trên trình duyệt Chrome (`1440x900`):** Xác minh các luồng tương tác UI, phân quyền hiển thị theo từng vai trò (`Admin`, `Manager`, `Operator`) và thu thập hình ảnh minh chứng cho báo cáo.

| Nhóm kiểm thử | Nội dung chính | Kiểm thử API / Luồng | Kiểm thử Backend (Java) | Hình ảnh UI | Kết quả | Tài liệu chi tiết |
| :---: | :--- | :---: | :---: | :---: | :---: | :--- |
| **Nhóm 01** | Xác thực, Phiên FIFO, Chống Brute-Force & Phân quyền RBAC | 42 TC | 07 TC | 23 hình | **Đạt** | [01_AUTH_SESSION_RBAC.md](./01_AUTH_SESSION_RBAC.md) |
| **Nhóm 02** | Danh mục gốc, Sơ đồ kho, Khóa bin & Phân khu `ZONE_QUA` | 35 TC | 04 TC | 17 hình | **Đạt** | [02_MASTERDATA_WAREHOUSE_LAYOUT.md](./02_MASTERDATA_WAREHOUSE_LAYOUT.md) |
| **Nhóm 03** | Quy trình Nhập kho (Inbound QC), Cất hàng Put-away & Khóa 409 | 18 TC | 08 TC | 11 hình | **Đạt** | [03_INBOUND_QC_PUTAWAY.md](./03_INBOUND_QC_PUTAWAY.md) |
| **Nhóm 04** | Xuất kho FEFO, Short-Pick, Hủy đơn khi Picking & Trả hàng RTV | 10 + 4 TC | 23 TC | 10 hình | **Đạt** | [04_OUTBOUND_FEFO_PICK_RTV.md](./04_OUTBOUND_FEFO_PICK_RTV.md) |
| **Nhóm 05** | Giữ hàng, Cách ly lô, Chuyển bin & Kiểm kê mù (SoD) | 30 TC | 09 TC | 10 hình | **Đạt** | [05_INVENTORY_TRANSFER_BLIND_AUDIT.md](./05_INVENTORY_TRANSFER_BLIND_AUDIT.md) |
| **Nhóm 06** | Báo cáo RabbitMQ, Thông báo bảo mật & Truy vấn AI (SmartQuery) | 16 TC | 12 TC | 08 hình | **Đạt** | [06_REPORTING_RABBITMQ_ALERT_SMARTQUERY.md](./06_REPORTING_RABBITMQ_ALERT_SMARTQUERY.md) |
| **Tổng cộng** | **Toàn bộ 6 phân hệ nghiệp vụ Smart WMS** | **155 TC + Smoke** | **63 TC** | **79 hình** | **Đạt** | **[run_all.ps1](../../scripts/e2e/run_all.ps1)** |

---

## 2. Chi tiết phân bổ các cụm kiểm thử

### Nhóm 01: Xác thực, Quản lý phiên & Phân quyền (`01_AUTH_SESSION_RBAC.md`)

| Phần | Nội dung kiểm thử | Số lượng | Kết quả | Tài liệu |
| :--- | :--- | :---: | :---: | :--- |
| 2.1 | Đăng nhập đa vai trò, khởi tạo tài khoản & kiểm soát phân quyền RBAC (`SEC-01` – `SEC-09`) | 09 TC | 09/09 Đạt | [Xem báo cáo Nhóm 01](./01_AUTH_SESSION_RBAC.md) |
| 2.2 | Chống truy cập chéo (IDOR) & quản lý phiên đồng thời tối đa 2 thiết bị theo FIFO (`SEC-10` – `SEC-20`) | 11 TC | 11/11 Đạt | [Xem báo cáo Nhóm 01](./01_AUTH_SESSION_RBAC.md) |
| 2.3 | Cưỡng chế đăng xuất, khóa/mở khóa tài khoản, bảo vệ Root Admin & đổi mật khẩu (`SEC-21` – `SEC-32`) | 12 TC | 12/12 Đạt | [Xem báo cáo Nhóm 01](./01_AUTH_SESSION_RBAC.md) |
| 2.4 | Khôi phục mật khẩu OTP, khóa đăng nhập sai 5 lần (Brute-Force) & nhật ký kiểm toán (`SEC-33` – `SEC-42`) | 10 TC | 10/10 Đạt | [Xem báo cáo Nhóm 01](./01_AUTH_SESSION_RBAC.md) |
| Unit Test | `LoginAttemptServiceUnitTest` (4 TC), `BusinessLogicRegressionUnitTest` (3 TC) | 07 TC | 07/07 Đạt | [Xem báo cáo Nhóm 01](./01_AUTH_SESSION_RBAC.md) |

### Nhóm 02: Danh mục gốc, Sơ đồ kho & Quản lý ô kệ (`02_MASTERDATA_WAREHOUSE_LAYOUT.md`)

| Phần | Nội dung kiểm thử | Số lượng | Kết quả | Tài liệu |
| :--- | :--- | :---: | :---: | :--- |
| 2.1 | Quản lý cây danh mục (chặn vòng lặp, ràng buộc xóa/khôi phục) & nhà cung cấp (`MD-01` – `MD-13`) | 13 TC | 13/13 Đạt | [Xem báo cáo Nhóm 02](./02_MASTERDATA_WAREHOUSE_LAYOUT.md) |
| 2.2 | Sản phẩm, ngưỡng tồn kho, mã vạch EAN-13, ẩn giá `PRICE_VIEW` & xóa cứng (`MD-14` – `MD-23`) | 10 TC | 10/10 Đạt | [Xem báo cáo Nhóm 02](./02_MASTERDATA_WAREHOUSE_LAYOUT.md) |
| 2.3 | Cấu hình dải IP tin cậy (`trustedIps`), khóa bảo trì bin, bảo vệ `ZONE_QUA` & cô lập kho (`MD-24` – `MD-35`) | 12 TC | 12/12 Đạt | [Xem báo cáo Nhóm 02](./02_MASTERDATA_WAREHOUSE_LAYOUT.md) |
| Unit Test | Kiểm tra ánh xạ phân khu, gộp tồn đa lô, khóa thuộc tính SKU & CIDR (`UT-MD-01` – `UT-MD-04`) | 04 TC | 04/04 Đạt | [Xem báo cáo Nhóm 02](./02_MASTERDATA_WAREHOUSE_LAYOUT.md) |

### Nhóm 03: Quy trình Nhập kho & Cất hàng Put-away (`03_INBOUND_QC_PUTAWAY.md`)

| Phần | Nội dung kiểm thử | Số lượng | Kết quả | Tài liệu |
| :--- | :--- | :---: | :---: | :--- |
| 2.1 | Khởi tạo dữ liệu kho/SKU & kiểm soát tiếp nhận QC (`INB-01` – `INB-08`) | 08 TC | 08/08 Đạt | [Xem báo cáo Nhóm 03](./03_INBOUND_QC_PUTAWAY.md) |
| 2.2 | Quy tắc cất kệ (`S01`, `maxWeightKg`), khóa lạc quan 409 & đóng đơn nhập (`INB-09` – `INB-18`) | 10 TC | 10/10 Đạt | [Xem báo cáo Nhóm 03](./03_INBOUND_QC_PUTAWAY.md) |
| Unit & Int | `InboundServiceUnitTest` (6 TC) & `WarehouseLifecycleTest` (2 TC, gồm trigger `append-only`) | 08 TC | 08/08 Đạt | [Xem báo cáo Nhóm 03](./03_INBOUND_QC_PUTAWAY.md) |

### Nhóm 04: Quy trình Xuất kho FEFO & Trả hàng Nhà cung cấp (`04_OUTBOUND_FEFO_PICK_RTV.md`)

| Phần | Nội dung kiểm thử | Số lượng | Kết quả | Tài liệu |
| :--- | :--- | :---: | :---: | :--- |
| 2.1 | Cấp phát FEFO, hủy đơn khi đang `PICKING` (cảnh báo `PUTBACK`) & xuất trả RTV (`OUT-01` – `OUT-10`) | 10 TC | 10/10 Đạt | [Xem báo cáo Nhóm 04](./04_OUTBOUND_FEFO_PICK_RTV.md) |
| 2.2 | Kịch bản lấy thiếu hàng (`4/6`), hoàn trả dự trữ & ẩn đơn giá với Thủ kho (`OUT-S01` – `OUT-S04`) | 04 TC | 04/04 Đạt | [Xem báo cáo Nhóm 04](./04_OUTBOUND_FEFO_PICK_RTV.md) |
| Unit Test | `OutboundService` (3 TC), `OutboundStock` (15 TC), `Consistency` (3 TC), `Regression` (2 TC) | 23 TC | 23/23 Đạt | [Xem báo cáo Nhóm 04](./04_OUTBOUND_FEFO_PICK_RTV.md) |

### Nhóm 05: Kiểm soát Tồn kho, Chuyển bin & Kiểm kê mù (`05_INVENTORY_TRANSFER_BLIND_AUDIT.md`)

| Phần | Nội dung kiểm thử | Số lượng | Kết quả | Tài liệu |
| :--- | :--- | :---: | :---: | :--- |
| 2.1 | Giữ/mở khóa tồn kho thủ công và bảo vệ hàng đã cấp phát cho đơn xuất (`INV-01` – `INV-09`) | 09 TC | 09/09 Đạt | [Xem báo cáo Nhóm 05](./05_INVENTORY_TRANSFER_BLIND_AUDIT.md) |
| 2.2 | Cách ly lô (`QUARANTINE`) & điều chuyển nội bộ sang phân khu `ZONE_QUA` (`INV-10` – `INV-20`) | 11 TC | 11/11 Đạt | [Xem báo cáo Nhóm 05](./05_INVENTORY_TRANSFER_BLIND_AUDIT.md) |
| 2.3 | Kiểm kê mù (`Blind Count`), lọc đúng mã SKU & kiểm soát phân tách nhiệm vụ SoD (`INV-21` – `INV-30`) | 10 TC | 10/10 Đạt | [Xem báo cáo Nhóm 05](./05_INVENTORY_TRANSFER_BLIND_AUDIT.md) |
| Unit & Conc | Kiểm thử tranh chấp 20 luồng (`1`), `InventoryLockService` (`3`), hồi quy Audit/SoD (`5`) | 09 TC | 09/09 Đạt | [Xem báo cáo Nhóm 05](./05_INVENTORY_TRANSFER_BLIND_AUDIT.md) |

### Nhóm 06: Báo cáo Bất đồng bộ, Thông báo & SmartQuery AI (`06_REPORTING_RABBITMQ_ALERT_SMARTQUERY.md`)

| Phần | Nội dung kiểm thử | Số lượng | Kết quả | Tài liệu |
| :--- | :--- | :---: | :---: | :--- |
| 2.1 | Xuất Excel qua hàng đợi RabbitMQ, phân quyền sở hữu job & dọn tệp tạm (`RPT-01` – `RPT-08`) | 08 TC | 08/08 Đạt | [Xem báo cáo Nhóm 06](./06_REPORTING_RABBITMQ_ALERT_SMARTQUERY.md) |
| 2.2 | Thông báo ẩn chênh lệch kiểm kê, kiểm duyệt SQL bằng AST & view `v_stock_summary` (`RPT-09` – `RPT-16`) | 08 TC | 08/08 Đạt | [Xem báo cáo Nhóm 06](./06_REPORTING_RABBITMQ_ALERT_SMARTQUERY.md) |
| Unit Test | `SqlAstSanitizerUnitTest` (9 TC) & hồi quy Reporting/Diagnostic (3 TC) | 12 TC | 12/12 Đạt | [Xem báo cáo Nhóm 06](./06_REPORTING_RABBITMQ_ALERT_SMARTQUERY.md) |

---

## 3. Cấu trúc thư mục tài liệu & Cách chạy kiểm thử lại

```text
docs/test-reports/
├── README.md                                       # Tài liệu tổng hợp kết quả kiểm thử toàn hệ thống
├── 01_AUTH_SESSION_RBAC.md                         # Báo cáo Nhóm 01 (42 TC API + 7 Unit Test + 23 hình UI)
├── 02_MASTERDATA_WAREHOUSE_LAYOUT.md               # Báo cáo Nhóm 02 (35 TC API + 4 Unit Test + 17 hình UI)
├── 03_INBOUND_QC_PUTAWAY.md                        # Báo cáo Nhóm 03 (18 TC API + 8 Unit/Integration Test + 11 hình UI)
├── 04_OUTBOUND_FEFO_PICK_RTV.md                    # Báo cáo Nhóm 04 (10+4 TC API + 23 Unit Test + 10 hình UI)
├── 05_INVENTORY_TRANSFER_BLIND_AUDIT.md            # Báo cáo Nhóm 05 (30 TC API + 9 Unit/Concurrency Test + 10 hình UI)
├── 06_REPORTING_RABBITMQ_ALERT_SMARTQUERY.md       # Báo cáo Nhóm 06 (16 TC API + 12 Unit Test + 8 hình UI)
└── screenshots/
    ├── group01/                                    # Thư mục lưu 23 ảnh chụp màn hình kiểm thử Nhóm 01
    ├── group02/                                    # Thư mục lưu 17 ảnh chụp màn hình kiểm thử Nhóm 02
    ├── group03/                                    # Thư mục lưu 11 ảnh chụp màn hình kiểm thử Nhóm 03
    ├── group04/                                    # Thư mục lưu 10 ảnh chụp màn hình kiểm thử Nhóm 04
    ├── group05/                                    # Thư mục lưu 10 ảnh chụp màn hình kiểm thử Nhóm 05
    └── group06/                                    # Thư mục lưu 8 ảnh chụp màn hình kiểm thử Nhóm 06

scripts/e2e/
├── run_all.ps1                                     # Script chạy tuần tự toàn bộ 6 kịch bản kiểm thử
├── live_e2e.ps1                                    # Kịch bản kiểm thử luồng tổng hợp xuyên suốt
├── module1_live_security_e2e.ps1                   # Kịch bản kiểm thử Nhóm 01
├── module2_live_masterdata_e2e.ps1                 # Kịch bản kiểm thử Nhóm 02
├── module3_live_orders_e2e.ps1                     # Kịch bản kiểm thử Nhóm 03 và Nhóm 04
├── module4_live_inventory_e2e.ps1                  # Kịch bản kiểm thử Nhóm 05
└── module5_live_reporting_ai_e2e.ps1               # Kịch bản kiểm thử Nhóm 06
```

**Các lệnh thực thi kiểm thử:**
```powershell
# 1. Chạy 63 Unit / Integration / Concurrency Test của Backend trên MySQL 8.0 cô lập
make test
# (Hoặc trên Windows không có GNU make:)
docker compose -f compose.test.yml up --force-recreate --abort-on-container-exit --exit-code-from tests

# 2. Chạy toàn bộ kịch bản kiểm thử tích hợp API trên Docker Stack (http://localhost:3000)
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/e2e/run_all.ps1
```
