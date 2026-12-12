# 24. DANH SÁCH LỖI / GIỚI HẠN ĐÃ BIẾT & PHƯƠNG ÁN DỰ PHÒNG DEMO (`KNOWN ISSUES & FALLBACK`)

> Tài liệu này tổng hợp trung thực toàn bộ **các lỗi thực tế, chức năng chưa kết nối UI hoặc tính năng mới triển khai một phần** phát hiện trực tiếp trong mã nguồn SMART WMS. Mục tiêu kép:
> 1. Giúp thí sinh **KHÔNG bấm nhầm vào các nút chưa nối** khi đang đứng trước hội đồng.
> 2. Chuẩn bị **phương án trả lời trung thực và kịch bản dự phòng an toàn** nếu giảng viên hỏi đúng vào các điểm này.

---

## 1. Bảng lỗi kỹ thuật & Chức năng chưa nối hoàn chỉnh trên Giao diện (Cần tránh khi Demo)

| Mã | Vị trí mã nguồn | Hiện tượng thực tế trong mã nguồn | Cách xử lý an toàn khi Demo |
|---|---|---|---|
| **BUG-01** | `frontend/.../App.tsx:167-175` | Nút **`Quét Barcode Camera`** trên **Sidebar Desktop** chỉ gọi `alert(...)` thông báo tạm, không bật camera quét thật. | **Tuyệt đối không bấm** nút trên Sidebar Desktop. Luôn mở **`/operator` → `Quét Camera`** (`F1`) hoặc **`/labels` → `Quét & Tra Cứu Mã`** để quét camera thật bằng `html5-qrcode`. |
| **BUG-02** | `backend/.../JwtAuthenticationFilter.java:72-77` | Khi user bị gắn cờ `mustChangePassword = true`, filter kiểm tra sai đường dẫn (`/users/change-password` vs `uri.substring(4)` cắt prefix `/api` thành `/v1/...`), dẫn đến có thể kẹt vòng lặp nếu bật cờ bắt đổi mật khẩu lần đầu. | Khi demo tạo user mới ở `/users` (`SC-ADM-02`), **BỎ CHỌN** ô `Yêu cầu đổi mật khẩu ở lần đăng nhập tới`. Khi demo đổi mật khẩu (`SC-AUTH-04`), thực hiện với tài khoản hoạt động bình thường. |
| **BUG-03** | `frontend/.../ReportsRealPage.tsx` | Nút **`Hỏi Kora`** ở phần header màn hình `/reports` chưa được truyền prop `onOpenAssistant` nên bấm vào không mở Drawer. | Không bấm nút đó ở `/reports`; khi cần demo Kora AI mở thẳng Sidebar **`Kora AI`** (`/smartquery`) hoặc nút `Kora` ở `/outbound`, `/inventory`. |
| **BUG-04** | `frontend/.../LabelsPage` | Dropdown chọn **`Khổ giấy`** (`Decal 100×60 mm` vs `Decal A4`) hiện chỉ thay đổi dòng chữ mô tả trên bản xem trước, chưa đổi CSS kích thước khung tem khi in thật. | Chỉ trình diễn tạo & xem trước mã vạch `CODE128` cho ô kệ (`WH01-ZA-...`) và kiểm tra tính năng quét tra cứu. |
| **BUG-05** | `frontend/.../WarehousesManagementPage` & `ProductTable` | Màn hình kho chưa nối nút ngưng hoạt động chi nhánh kho trên giao diện; bảng `ProductTable` có hàm `handleProductStatus` nhưng chưa gắn vào cột thao tác từng dòng (dù API `PATCH .../status` ở Backend vẫn có). | Chỉ demo tạo/sửa kho ở UI và tạo/sửa sản phẩm ở modal chi tiết; nếu hội đồng hỏi khóa kho/SP có thể giải thích API Backend đã sẵn sàng. |
| **BUG-06 *(Đã khắc phục)*** | `RbacPolicy`, `RbacGuard`, Controllers, `V6` & `RbacMatrixModal` | Ma trận RBAC động tại `/users` đã kết nối đồng bộ Backend–DB–Frontend: bật/tắt quyền cho Trưởng kho/Thủ kho có hiệu lực tức thì trên API (`403`), Menu, Route, nút thao tác và các tab PDA `/operator`; các quyền cố định (`USER_MANAGE`, `SECURITY_AUDIT`) và quyền cấm theo SoD/giá vốn (`AUDIT_APPROVE`, `PRICE_VIEW`) được khóa an toàn. | Admin mở Ma trận RBAC trên Chrome thường, bỏ tick `PO_CREATE` hoặc `PO_PUTAWAY` → Lưu → sang Chrome Ẩn danh của `manager01` / `operator01` thấy nút tạo đơn/tab Cất kệ biến mất ngay và API trả `403`. *(Lưu ý khôi phục lại tick sau khi demo xong.)* |

---

## 2. Chức năng Triển khai một phần / Chưa triển khai (Phải nói trung thực nếu Hội đồng hỏi)

| Mã | Phạm vi nghiệp vụ | Trạng thái thực tế trong mã nguồn | Câu trả lời chuẩn trước hội đồng |
|---|---|---|---|
| **GAP-01** | **Điều chuyển hàng liên kho (`Inter-Warehouse Transfer`)** | **CHƯA TRIỂN KHAI.** `InventoryController` (`/inventory/transfers`) chỉ hỗ trợ chuyển hàng giữa hai `location_id` trong **cùng một `warehouse_id`**. | *"Hiện hệ thống tập trung vào điều chuyển nội bộ giữa các ô kệ/phân khu trong cùng chi nhánh kho; nghiệp vụ xuất–nhập liên kho có chứng từ vận chuyển trung chuyển (In-Transit) được xếp vào hướng phát triển tiếp theo."* |
| **GAP-02** | **Hoàn hàng vật lý khi hủy đơn `PICKING` (`PUTBACK`)** | **TRIỂN KHAI MỘT PHẦN.** Hủy đơn đang `PICKING` sẽ giải phóng `reservedQty` về `availableQty` và phát cảnh báo/cờ **`PUTBACK`** cho nhân sự biết cần mang hàng cất lại kệ, chưa có chứng từ quét Putback riêng cho hàng xuất hủy. | *"Nhóm đã giải quyết bước chốt an toàn là giải phóng tồn giữ chỗ và phát ngay cảnh báo PUTBACK để tránh thất lạc xe hàng đã lấy dở; phần luồng nhiệm vụ Putback có quét barcode xác nhận trả đúng ô sẽ hoàn thiện ở giai đoạn sau."* |
| **GAP-03** | **Tự động hủy giữ chỗ hết hạn (`StockReservation.expiresAt`)** | **TRIỂN KHAI MỘT PHẦN.** Cột `expires_at` đã có trong DB và Entity `StockReservation`, nhưng chưa có `@Scheduled` cronjob tự động quét giải phóng khi hết hạn. | *"Hiện giải phóng giữ chỗ thực hiện chủ động khi hủy đơn SO hoặc qua API/màn hình Giải phóng thủ công; bổ sung Scheduler quét `expires_at` định kỳ là nâng cấp nhỏ dễ thêm vào Spring."* |
| **GAP-04** | **Kiểm kê nâng cao (`includeEmptyBins`, `isIndependentVerificationRequired`)** | Các cờ cấu hình trong modal tạo kiểm kê được truyền lên nhưng logic snapshot/duyệt chủ yếu dựa trên các ô có phát sinh tồn và quy tắc SoD chuẩn. | Giải thích đúng luồng Blind Count + Recount + SoD hiện hành. |
| **GAP-05** | **Bảng `wms_supplier_warehouse` (Migration `V5`)** | Migration `V5__partner_warehouse_cooperation.sql` tạo bảng thứ 32 liên kết đối tác–kho đã chạy ở DB, nhưng logic Backend/Frontend hiện chưa lọc bắt buộc đối tác theo bảng này. | Nói rõ V5 là bước mở rộng cấu trúc dữ liệu sẵn sàng cho liên kết đối tác theo từng chi nhánh kho. |
| **GAP-06** | **Bảo mật & Hạ tầng AI (`ai_readonly`) & Notification In-memory** | User MySQL `ai_readonly` mới tạo trong `V2` (Java vẫn dùng `JdbcTemplate` mặc định được bảo vệ bởi **JSqlParser AST** `SqlAstSanitizer`); lịch sử chat Kora lưu ở client state; thông báo SSE lưu trong RAM (`CopyOnWriteArrayList`, tối đa `50` bản ghi/user, mất khi restart container Backend). | Trình bày rạch ròi lớp bảo vệ hiện tại đã chặn SQL ghi ở AST Guard và nêu 2 điểm này vào phần **Hướng phát triển Production Hardening**. |

---

## 3. Kịch bản Cứu hộ Trực tiếp khi gặp Sự cố trên Sân khấu (`Live Fallback Playbook`)

| Sự cố bất ngờ lúc Demo | Dấu hiệu nhận biết | Thao tác xử lý tức thì trong `< 10` giây |
|---|---|---|
| **1. Quên hoặc đè phiên đăng nhập khi dùng chung Chrome** | Đang mở tab `manager01` bỗng dưng quay sang trang `/operator` hoặc mất quyền `PUT` với lỗi `403`. | Đóng tab bị đè, giữ **Chrome thường = `manager01`/`admin`**, mở **Chrome Ẩn danh (`Ctrl+Shift+N`) = `operator01`**. |
| **2. Gemini API lỗi mạng / hết hạn mức / trả `400`** | Kora AI xoay lâu hoặc báo lỗi kết nối dịch vụ AI. | Chuyển sang **PowerShell** gọi API nội bộ `POST /api/v1/smartquery/sanitize-sql` chứng minh JSqlParser AST Guard hoạt động không cần Internet, sau đó mở file `WmsDiagnosticTools.java` và màn hình `/inventory` của `SKU-DEMO-LOCK` giải thích kết quả. |
| **3. Tài khoản bị khóa Brute-Force ngay giữa lúc demo** | Màn hình đăng nhập báo tài khoản tạm khóa sau khi lỡ gõ sai mật khẩu hoặc mới test `SC-AUTH-02`. | **Nguyên tắc:** Không test gõ sai mật khẩu trên `admin` hoặc `manager01` trong nửa đầu buổi demo — chỉ test trên `admin1` hoặc test ở cuối buổi. Nếu lỡ khóa `manager01`, dùng `admin` đăng nhập ở cửa sổ khác để mở khóa hoặc chờ hết TTL Redis. |
| **4. Số lượng `SKU-DEMO-FEFO` bị hao hụt do vừa chạy thử lại bị thiếu** | Tạo đơn `60` hộp báo không đủ hàng. | Dùng `SKU-E2E-WATER` vừa nhập (`100` chai) hoặc đổi số lượng đơn xuất xuống `20`–`30` theo tồn thực tế đang hiện trên ô chọn SKU. |
| **5. RabbitMQ vừa khởi động chưa kịp xuất file Excel (`Xuất Ngầm`)** | Dòng lịch sử đứng ở `Đang chờ hàng đợi RabbitMQ...` quá 5 giây. | Bấm ngay nút **`Xuất Báo Cáo`** (chế độ tải đồng bộ trực tiếp trên cùng thẻ báo cáo) để tải ngay file `.xlsx` cho hội đồng kiểm chứng, không để thời gian chết trên sân khấu. |
| **6. Docker `compose.test.yml` chạy lâu khi thầy cô hỏi vội** | Hội đồng chỉ còn 1 phút muốn xem bằng chứng kiểm thử `65/65`. | Mở trực tiếp ảnh **`SMART_WMS_Ket_Qua_Test_7_5_4_1.png`** (ghi nhận rõ `Tests run: 65, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS`) kèm file `InventoryLockingTest.java` & `WarehouseLifecycleTest.java`. |

