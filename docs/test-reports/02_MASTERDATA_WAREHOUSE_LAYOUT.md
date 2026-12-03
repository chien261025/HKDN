# BÁO CÁO KIỂM THỬ NHÓM 02: DANH MỤC DỮ LIỆU GỐC, CẤU TRÚC KHO, KHÓA Ô KỆ VÀ KHU CÁCH LY `ZONE_QUA`

- **Phạm vi kiểm thử:** Quản lý cây danh mục sản phẩm (phân cấp Cha–Con, chống vòng lặp, ràng buộc xóa/khôi phục), nhà cung cấp và phạm vi danh mục cung ứng (`wms_supplier_category`), hàng hóa và mã vạch chuẩn GS1 EAN-13, bảo mật che đơn giá (`PRICE_VIEW`), an ninh mạng kho (`trustedIps` IPv4/CIDR), sơ đồ mặt bằng ô kệ Digital Twin, khóa bảo trì ô kệ và bảo vệ phân khu cách ly `ZONE_QUA`.
- **Môi trường kiểm thử:** Docker (`wms-backend`, `wms-frontend`, `wms-mysql`, `wms-redis`), trình duyệt Chrome độ phân giải `1440x900`.
- **Dữ liệu kiểm thử:**
  - Cơ sở dữ liệu MySQL đã khởi tạo qua Flyway (`V1`–`V4`), gồm 4 kho `WH01`–`WH04`, mỗi kho có ô kệ cách ly `ZONE_QUA` (`*-ZQ-QUA-R99-S01-B99`) và 15 sản phẩm mẫu có đầy đủ đơn giá nhập/bán.
  - Ba tài khoản phân quyền theo vai trò: `admin` (`ROLE_ADMIN` — toàn quyền danh mục, đơn giá, xóa cứng, khai báo kho mới và cấu hình `trustedIps`), `manager01` (`ROLE_WAREHOUSE_MANAGER` — quản lý kho `WH01` và `WH04`), và `operator01` (`ROLE_OPERATOR` tại `WH01` — không có quyền `PRICE_VIEW` và không được sửa danh mục).
- **Kết quả tổng hợp:**
  - Kịch bản kiểm thử tích hợp API ([module2_live_masterdata_e2e.ps1](../../scripts/e2e/module2_live_masterdata_e2e.ps1)): **35/35 Đạt**.
  - Kiểm thử đơn vị Backend ([BusinessLogicRegressionUnitTest.java](../../backend/src/test/java/com/wms/unit/BusinessLogicRegressionUnitTest.java)): **4/4 Đạt**.
  - Kiểm thử giao diện trực tiếp trên Chrome (`1440x900`): Hoàn thành đầy đủ các màn hình danh mục, nhà cung cấp, sản phẩm, mạng lưới kho, sơ đồ ô kệ Digital Twin, in tem mã vạch và cổng Thủ kho; `0` lỗi `4xx`/`5xx` ngoài kịch bản và `0` lỗi JavaScript Console (**17 hình ảnh minh chứng**).

---

## 1. Bảng tổng hợp kết quả kiểm thử (`MD-01` đến `MD-35`)

| STT | Mã TC | Nội dung kiểm thử | Vai trò thực hiện | Mức độ | Minh chứng / Hình ảnh | Kết quả |
| :---: | :--- | :--- | :--- | :---: | :--- | :---: |
| 1 | `MD-01` | Đăng nhập 3 vai trò mặc định (`admin`, `manager01`, `operator01`) | Quản trị viên, Trưởng kho, Thủ kho | Nghiêm trọng | [Hình 2.1](screenshots/group02/01_products_catalog.png) | Đạt |
| 2 | `MD-02` | Chặn Thủ kho tạo danh mục sản phẩm | Thủ kho `WH01` (`operator01`) | Cao | Kiểm thử API (trả `403`) | Đạt |
| 3 | `MD-03` | Tạo cây danh mục phân cấp Cha–Con | Quản trị viên (`admin`) | Cao | [Hình 2.5](screenshots/group02/05_categories_tab.png) | Đạt |
| 4 | `MD-04` | Chặn xóa mềm danh mục cha khi còn danh mục con hoạt động | Quản trị viên (`admin`) | Cao | [Hình 2.5](screenshots/group02/05_categories_tab.png) | Đạt |
| 5 | `MD-05` | Phát hiện và chặn tham chiếu vòng lặp trên cây danh mục | Quản trị viên (`admin`) | Cao | [Hình 2.5](screenshots/group02/05_categories_tab.png) | Đạt |
| 6 | `MD-06` | Xóa mềm danh mục con trước danh mục cha | Quản trị viên (`admin`) | Trung bình | Kiểm thử API (trả `200`) | Đạt |
| 7 | `MD-07` | Xóa mềm danh mục cha sau khi danh mục con đã xóa | Quản trị viên (`admin`) | Trung bình | Kiểm thử API (trả `200`) | Đạt |
| 8 | `MD-08` | Chặn khôi phục danh mục con khi danh mục cha vẫn đang bị xóa | Quản trị viên (`admin`) | Cao | Kiểm thử API (trả `400`) | Đạt |
| 9 | `MD-09` | Khôi phục danh mục cha thành công | Quản trị viên (`admin`) | Trung bình | Kiểm thử API (trả `200`) | Đạt |
| 10 | `MD-10` | Khôi phục danh mục con sau khi danh mục cha hoạt động trở lại | Quản trị viên (`admin`) | Trung bình | Kiểm thử API (trả `200`) | Đạt |
| 11 | `MD-11` | Chặn Thủ kho tạo nhà cung cấp | Thủ kho `WH01` (`operator01`) | Cao | Kiểm thử API (trả `403`) | Đạt |
| 12 | `MD-12` | Tạo nhà cung cấp và gán phạm vi danh mục cung ứng (`wms_supplier_category`) | Quản trị viên (`admin`) | Cao | [Hình 2.6](screenshots/group02/06_suppliers_tab.png) | Đạt |
| 13 | `MD-13` | Chặn sửa mã `code` bất biến của nhà cung cấp (`400`) | Quản trị viên (`admin`) | Cao | [Hình 2.6](screenshots/group02/06_suppliers_tab.png) | Đạt |
| 14 | `MD-14` | Gợi ý mã SKU và phân khu lưu trữ (`ai-suggest-sku`) | Trưởng kho `WH01` (`manager01`) | Trung bình | [Hình 2.2](screenshots/group02/02_create_product_modal.png) | Đạt |
| 15 | `MD-15` | Chặn tạo sản phẩm khi `safetyStock > reorderPoint` | Quản trị viên (`admin`) | Cao | [Hình 2.2](screenshots/group02/02_create_product_modal.png) | Đạt |
| 16 | `MD-16` | Chặn tạo sản phẩm khi `reorderPoint > maxStock` | Quản trị viên (`admin`) | Cao | [Hình 2.2](screenshots/group02/02_create_product_modal.png) | Đạt |
| 17 | `MD-17` | Chặn tạo sản phẩm khi nhà cung cấp không cung ứng danh mục đã chọn | Quản trị viên (`admin`) | Cao | [Hình 2.2](screenshots/group02/02_create_product_modal.png) | Đạt |
| 18 | `MD-18` | Tạo sản phẩm hợp lệ và tự sinh mã vạch chuẩn GS1 EAN-13 (`893...`) | Quản trị viên (`admin`) | Cao | [Hình 2.3](screenshots/group02/03_product_detail_modal.png) | Đạt |
| 19 | `MD-19` | Che đơn giá (`PRICE_VIEW`) khi Thủ kho tra cứu theo Barcode/SKU | Thủ kho `WH01` (`operator01`) | Nghiêm trọng | [Hình 2.17](screenshots/group02/17_operator_price_masking.png) | Đạt |
| 20 | `MD-20` | Chặn Thủ kho sửa đơn giá sản phẩm qua `PUT /products/{id}` | Thủ kho `WH01` (`operator01`) | Nghiêm trọng | Kiểm thử API (trả `403`) | Đạt |
| 21 | `MD-21` | Chặn Trưởng kho gọi API xóa cứng sản phẩm (chỉ dành cho Admin) | Trưởng kho `WH01` (`manager01`) | Nghiêm trọng | [Hình 2.4](screenshots/group02/04_edit_product_modal.png) (API trả `403`) | Đạt |
| 22 | `MD-22` | Chặn Quản trị viên xóa cứng sản phẩm đã phát sinh lô/tồn kho | Quản trị viên (`admin`) | Nghiêm trọng | Kiểm thử API (trả `400`) | Đạt |
| 23 | `MD-23` | Xóa cứng thành công sản phẩm kiểm thử chưa phát sinh giao dịch | Quản trị viên (`admin`) | Trung bình | Kiểm thử API (trả `200`) | Đạt |
| 24 | `MD-24` | Chặn Trưởng kho tạo kho mới hoặc thiết lập `trustedIps` | Trưởng kho `WH01` (`manager01`) | Nghiêm trọng | [Hình 2.10](screenshots/group02/10_warehouses_manager_scope.png) (API trả `403`) | Đạt |
| 25 | `MD-25` | Chặn Trưởng kho chỉnh sửa `trustedIps` của `WH01` | Trưởng kho `WH01` (`manager01`) | Nghiêm trọng | [Hình 2.9](screenshots/group02/09_edit_warehouse_trusted_ips.png) (API trả `403`) | Đạt |
| 26 | `MD-26` | Chặn ngừng hoạt động kho `WH01` khi đang còn tồn kho thực tế | Quản trị viên (`admin`) | Nghiêm trọng | [Hình 2.7](screenshots/group02/07_warehouses_grid_admin.png), [Hình 2.8](screenshots/group02/08_warehouse_detail_modal.png) | Đạt |
| 27 | `MD-27` | Trưởng kho khóa bảo trì một ô kệ đang trống (`EMPTY`) | Trưởng kho `WH01` (`manager01`) | Cao | [Hình 2.13](screenshots/group02/13_layout_empty_bin_lock_unlock.png) | Đạt |
| 28 | `MD-28` | Trưởng kho mở khóa lại ô kệ vừa bảo trì | Trưởng kho `WH01` (`manager01`) | Cao | [Hình 2.13](screenshots/group02/13_layout_empty_bin_lock_unlock.png) | Đạt |
| 29 | `MD-29` | Kiểm chứng `/locations/occupancy` phản ánh `reservedQty > 0` | Quản trị viên (`admin`) | Cao | [Hình 2.11](screenshots/group02/11_layout_digital_twin.png) | Đạt |
| 30 | `MD-30` | Chặn khóa bảo trì ô kệ đang có hàng giữ chỗ (`reservedQty > 0`) | Trưởng kho `WH01` (`manager01`) | Nghiêm trọng | Kiểm thử API (trả `400`) | Đạt |
| 31 | `MD-31` | Chặn Trưởng kho `WH01` truy cập danh sách ô kệ kho `WH02` | Trưởng kho `WH01` (`manager01`) | Nghiêm trọng | [Hình 2.10](screenshots/group02/10_warehouses_manager_scope.png) (API trả `403`) | Đạt |
| 32 | `MD-32` | Chặn khóa bảo trì ô kệ cách ly hệ thống `ZONE_QUA` | Quản trị viên (`admin`) | Nghiêm trọng | [Hình 2.14](screenshots/group02/14_layout_zone_qua_guard.png) (API trả `400`) | Đạt |
| 33 | `MD-33` | Chặn khóa bảo trì ô kệ đang chứa tồn kho thực tế (`onHandQty > 0`) | Trưởng kho `WH01` (`manager01`) | Nghiêm trọng | [Hình 2.12](screenshots/group02/12_layout_occupied_bin_guard.png) (API trả `400`) | Đạt |
| 34 | `MD-34` | Chặn thay đổi điều kiện bảo quản trên sản phẩm đang có tồn kho | Quản trị viên (`admin`) | Nghiêm trọng | Kiểm thử API (trả `400`) | Đạt |
| 35 | `MD-35` | Chặn cấu hình `trustedIps` sai định dạng IPv4/CIDR (`999.999.1.0/99`) | Quản trị viên (`admin`) | Cao | [Hình 2.9](screenshots/group02/09_edit_warehouse_trusted_ips.png) (API trả `400`) | Đạt |

---

## 2. Đặc tả chi tiết kịch bản kiểm thử

### 2.1. Danh mục phân cấp và Nhà cung cấp (`MD-01` – `MD-13`)

#### `MD-01`: Đăng nhập 3 vai trò Admin, Manager và Operator
- **Vai trò thực hiện:** Quản trị viên (`admin`), Trưởng kho (`manager01`), Thủ kho (`operator01`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** Hệ thống khởi chạy với dữ liệu khởi tạo mặc định.
- **Trình tự thực hiện:** Gọi `POST /api/auth/login` lần lượt cho `admin`, `manager01` và `operator01`.
- **Kết quả mong đợi & thực tế:** Cả 3 tài khoản đăng nhập thành công (`200 OK`) và nhận được `accessToken` tương ứng với vai trò. Trạng thái: **Đạt**.

#### `MD-02`: Chặn Thủ kho tạo danh mục sản phẩm
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Cao (RBAC)
- **Tiền điều kiện:** Phiên đăng nhập hợp lệ của `operator01`.
- **Trình tự thực hiện:** Gửi `POST /api/masterdata/categories` với `{"code": "CATOP-TEST", "name": "Denied"}`.
- **Kết quả mong đợi & thực tế:** Hệ thống từ chối truy cập với mã **`403 Forbidden`**. Trạng thái: **Đạt**.

#### `MD-03`: Tạo cấu trúc danh mục phân cấp Cha–Con
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Cao
- **Tiền điều kiện:** Mã danh mục cha và con kiểm thử chưa tồn tại trong cơ sở dữ liệu.
- **Trình tự thực hiện:**
  1. Gửi `POST /api/masterdata/categories` tạo danh mục cha (`CAT-P-*`) để nhận `parentCatId`.
  2. Gửi `POST /api/masterdata/categories` tạo danh mục con (`CAT-C-*`) kèm `"parentId": parentCatId` để nhận `childCatId`.
- **Kết quả mong đợi & thực tế:** Cả hai danh mục được tạo thành công (`200 OK`), giữ đúng quan hệ cha–con. Trạng thái: **Đạt**.

#### `MD-04`: Chặn xóa mềm danh mục cha khi danh mục con đang hoạt động
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Cao
- **Tiền điều kiện:** `childCatId` đang ở trạng thái hoạt động và tham chiếu tới `parentCatId`.
- **Trình tự thực hiện:** Gửi `DELETE /api/masterdata/categories/{parentCatId}`.
- **Kết quả mong đợi & thực tế:** Bị chặn để bảo toàn toàn vẹn cây danh mục, trả về **`400 Bad Request`**. Trạng thái: **Đạt**.

#### `MD-05`: Phát hiện và chặn vòng lặp cây danh mục (Hierarchy Cycle)
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Cao
- **Tiền điều kiện:** `childCatId` là danh mục con trực tiếp của `parentCatId`.
- **Trình tự thực hiện:** Gửi `PUT /api/masterdata/categories/{parentCatId}` với `"parentId": childCatId`.
- **Kết quả mong đợi & thực tế:** Hệ thống phát hiện tham chiếu vòng lặp và từ chối với **`400 Bad Request`**. Trạng thái: **Đạt**.

#### `MD-06`: Xóa mềm danh mục con trước
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Trung bình
- **Tiền điều kiện:** `childCatId` chưa phát sinh sản phẩm phụ thuộc.
- **Trình tự thực hiện:** Gửi `DELETE /api/masterdata/categories/{childCatId}`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, xóa mềm danh mục con thành công. Trạng thái: **Đạt**.

#### `MD-07`: Xóa mềm danh mục cha sau khi đã xóa danh mục con
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Trung bình
- **Tiền điều kiện:** Danh mục con đã bị xóa mềm ở bước `MD-06`.
- **Trình tự thực hiện:** Gửi `DELETE /api/masterdata/categories/{parentCatId}`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, xóa mềm danh mục cha thành công. Trạng thái: **Đạt**.

#### `MD-08`: Chặn khôi phục danh mục con khi danh mục cha vẫn đang bị xóa
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Cao
- **Tiền điều kiện:** Cả danh mục cha và con đều đang ở trạng thái xóa mềm.
- **Trình tự thực hiện:** Gửi `POST /api/masterdata/categories/{childCatId}/restore`.
- **Kết quả mong đợi & thực tế:** Không cho phép khôi phục nhánh con khi cha chưa hoạt động, trả về **`400 Bad Request`**. Trạng thái: **Đạt**.

#### `MD-09`: Khôi phục danh mục cha thành công
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Trung bình
- **Tiền điều kiện:** Danh mục cha đang ở trạng thái xóa mềm.
- **Trình tự thực hiện:** Gửi `POST /api/masterdata/categories/{parentCatId}/restore`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, danh mục cha được khôi phục. Trạng thái: **Đạt**.

#### `MD-10`: Khôi phục danh mục con sau khi danh mục cha đã hoạt động
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Trung bình
- **Tiền điều kiện:** Danh mục cha đã được khôi phục ở bước `MD-09`.
- **Trình tự thực hiện:** Gửi `POST /api/masterdata/categories/{childCatId}/restore`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, danh mục con được khôi phục hợp lệ. Trạng thái: **Đạt**.

#### `MD-11`: Chặn Thủ kho tạo nhà cung cấp
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Cao (RBAC)
- **Tiền điều kiện:** Phiên đăng nhập hợp lệ của `operator01`.
- **Trình tự thực hiện:** Gửi `POST /api/masterdata/suppliers` với `{"code": "SUPOP-TEST", "name": "Denied"}`.
- **Kết quả mong đợi & thực tế:** Bị từ chối với **`403 Forbidden`**. Trạng thái: **Đạt**.

#### `MD-12`: Tạo nhà cung cấp và gán phạm vi danh mục cung ứng
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Cao
- **Tiền điều kiện:** Đã có danh mục `childCatId` đang hoạt động.
- **Trình tự thực hiện:** Gửi `POST /api/masterdata/suppliers` với mã `SUP-TEST-*` và `categories = [{"id": childCatId}]`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, tạo nhà cung cấp và ghi nhận liên kết trong bảng `wms_supplier_category`. Trạng thái: **Đạt**.

#### `MD-13`: Chặn sửa mã `code` bất biến của nhà cung cấp
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Cao
- **Tiền điều kiện:** Nhà cung cấp `supId` đã được tạo với mã cố định.
- **Trình tự thực hiện:** Gửi `PUT /api/masterdata/suppliers/{supId}` với yêu cầu đổi `code` sang mã mới.
- **Kết quả mong đợi & thực tế:** Hệ thống không cho phép sửa khóa mã nghiệp vụ, trả về **`400 Bad Request`**. Trạng thái: **Đạt**.

---

### 2.2. Sản phẩm, Ràng buộc ngưỡng tồn kho, Quyền `PRICE_VIEW` và Xóa cứng (`MD-14` – `MD-23`)

#### `MD-14`: Gợi ý mã SKU và phân khu lưu trữ từ tên sản phẩm
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Trung bình
- **Tiền điều kiện:** Dịch vụ Master Data đang hoạt động.
- **Trình tự thực hiện:** Gửi `POST /api/masterdata/products/ai-suggest-sku` với `{"name": "Sữa tươi thanh trùng"}`.
- **Kết quả mong đợi & thực tế:** Trả về mã SKU chuẩn (dạng `SKU-FOOD-STT-...`) cùng phân khu `storageZone = ZONE_B`. Trạng thái: **Đạt**.

#### `MD-15`: Chặn tạo sản phẩm khi `safetyStock > reorderPoint`
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Cao (Kiểm tra biên)
- **Tiền điều kiện:** Đã có `childCatId` và `supId` hợp lệ.
- **Trình tự thực hiện:** Gửi `POST /api/masterdata/products` với `safetyStock = 50`, `reorderPoint = 20`, `maxStock = 500`.
- **Kết quả mong đợi & thực tế:** Vi phạm thứ tự ngưỡng tồn kho nên bị từ chối với **`400 Bad Request`**. Trạng thái: **Đạt**.

#### `MD-16`: Chặn tạo sản phẩm khi `reorderPoint > maxStock`
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Cao (Kiểm tra biên)
- **Tiền điều kiện:** Đã có `childCatId` và `supId` hợp lệ.
- **Trình tự thực hiện:** Gửi `POST /api/masterdata/products` với `safetyStock = 10`, `reorderPoint = 600`, `maxStock = 500`.
- **Kết quả mong đợi & thực tế:** Vi phạm trần tồn kho tối đa nên bị từ chối với **`400 Bad Request`**. Trạng thái: **Đạt**.

#### `MD-17`: Chặn tạo sản phẩm khi nhà cung cấp không cung ứng danh mục đã chọn
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Cao
- **Tiền điều kiện:** `supId` chỉ được cấp phép cho `childCatId`; chọn một danh mục hoạt động khác (`otherCat`).
- **Trình tự thực hiện:** Gửi `POST /api/masterdata/products` truyền `categoryId = otherCat.id` và `supplierId = supId`.
- **Kết quả mong đợi & thực tế:** Bị từ chối **`400 Bad Request`** do vi phạm phạm vi cung ứng `wms_supplier_category`. Trạng thái: **Đạt**.

#### `MD-18`: Tạo sản phẩm hợp lệ và tự động sinh mã vạch EAN-13
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Cao
- **Tiền điều kiện:** Không truyền `barcode`, truyền `safetyStock = 5`, `reorderPoint = 15`, `maxStock = 100`, `purchasePrice = 15000`, `sellingPrice = 22000`.
- **Trình tự thực hiện:** Gửi `POST /api/masterdata/products` với đầy đủ thông tin hợp lệ trên `childCatId` và `supId`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, hệ thống tự sinh mã vạch EAN-13 Việt Nam khớp biểu thức `^893\d{10}$` kèm chữ số kiểm tra Modulo-10 hợp lệ. Trạng thái: **Đạt**.

#### `MD-19`: Che đơn giá (`PRICE_VIEW`) khi Thủ kho tra cứu bằng Barcode hoặc SKU
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Nghiêm trọng (Bảo mật)
- **Tiền điều kiện:** Sản phẩm vừa tạo có giá nhập/bán `15,000` / `22,000`; `ROLE_OPERATOR` không được cấp quyền `PRICE_VIEW`.
- **Trình tự thực hiện:**
  1. Gọi `GET /api/masterdata/products/barcode/{barcode}` bằng tài khoản `operator01`.
  2. Gọi `GET /api/masterdata/products/sku/{sku}` bằng tài khoản `operator01`.
- **Kết quả mong đợi & thực tế:** Cả 2 API đều trả `200 OK` nhưng các trường `purchasePrice` và `sellingPrice` đều trả về `null`. Trạng thái: **Đạt**.

#### `MD-20`: Chặn Thủ kho sửa đơn giá sản phẩm qua API cập nhật sản phẩm
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Nghiêm trọng (Bảo mật)
- **Tiền điều kiện:** Đang đăng nhập dưới quyền `operator01`.
- **Trình tự thực hiện:** Gửi `PUT /api/masterdata/products/{prodId}` với `{"purchasePrice": 99999, "sellingPrice": 99999}`.
- **Kết quả mong đợi & thực tế:** Bị chặn với mã **`403 Forbidden`**. Trạng thái: **Đạt**.

#### `MD-21`: Chặn Trưởng kho gọi API xóa cứng sản phẩm (chỉ dành cho Admin)
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Nghiêm trọng (RBAC)
- **Tiền điều kiện:** Sản phẩm `prodId` chưa phát sinh giao dịch.
- **Trình tự thực hiện:** Gửi `DELETE /api/masterdata/products/{prodId}/hard` bằng tài khoản `manager01`.
- **Kết quả mong đợi & thực tế:** Bị chặn với mã **`403 Forbidden`**. Trạng thái: **Đạt**.

#### `MD-22`: Chặn Quản trị viên xóa cứng sản phẩm đã có lô và tồn kho
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** Sản phẩm `id = 1` đang có lô hàng và tồn kho thực tế.
- **Trình tự thực hiện:** Gửi `DELETE /api/masterdata/products/1/hard` bằng tài khoản `admin`.
- **Kết quả mong đợi & thực tế:** Bị từ chối **`400 Bad Request`** để bảo toàn lịch sử tồn kho. Trạng thái: **Đạt**.

#### `MD-23`: Xóa cứng thành công sản phẩm kiểm thử chưa phát sinh giao dịch
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Trung bình
- **Tiền điều kiện:** Sản phẩm kiểm thử vừa tạo chưa từng nhập/xuất hoặc phát sinh lô.
- **Trình tự thực hiện:** Gửi `DELETE /api/masterdata/products/{prodId}/hard` bằng tài khoản `admin`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, xóa sạch bản ghi kiểm thử khỏi cơ sở dữ liệu. Trạng thái: **Đạt**.

---

### 2.3. Bảo mật kho, Khóa ô kệ bảo trì, `ZONE_QUA` và Toàn vẹn vận hành (`MD-24` – `MD-35`)

#### `MD-24`: Chặn Trưởng kho khai báo kho mới hoặc thiết lập `trustedIps`
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Nghiêm trọng (Bảo mật)
- **Tiền điều kiện:** Đang đăng nhập dưới quyền Trưởng kho.
- **Trình tự thực hiện:** Gửi `POST /api/masterdata/warehouses` kèm trường `"trustedIps": "10.0.0.0/8"`.
- **Kết quả mong đợi & thực tế:** Bị chặn **`403 Forbidden`** (chỉ Quản trị viên được khai báo chi nhánh kho mới và cấu hình dải IP tin cậy). Trạng thái: **Đạt**.

#### `MD-25`: Chặn Trưởng kho chỉnh sửa `trustedIps` của kho hiện hữu
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Nghiêm trọng (Bảo mật)
- **Tiền điều kiện:** Kho `WH01` (`id = 1`) đang hoạt động.
- **Trình tự thực hiện:** Gửi `PUT /api/masterdata/warehouses/1` kèm `{"trustedIps": "10.0.0.0/8"}`.
- **Kết quả mong đợi & thực tế:** Bị chặn **`403 Forbidden`**. Trạng thái: **Đạt**.

#### `MD-26`: Chặn ngừng hoạt động kho đang còn tồn kho thực tế
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** Kho `WH01` đang có tồn kho vận hành lớn hơn 0.
- **Trình tự thực hiện:** Gửi `PATCH /api/masterdata/warehouses/1/status` với `{"isActive": false}`.
- **Kết quả mong đợi & thực tế:** Bị từ chối **`400 Bad Request`**. Trạng thái: **Đạt**.

#### `MD-27`: Trưởng kho khóa bảo trì một ô kệ đang trống (`EMPTY`)
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Cao
- **Tiền điều kiện:** Lấy một ô kệ `EMPTY` đang hoạt động thuộc `WH01` từ `GET /api/masterdata/locations/occupancy` (ví dụ `WH01-ZC-C01-R02-S01-B15`).
- **Trình tự thực hiện:** Gửi `PATCH /api/masterdata/locations/{emptyBinId}/status?isActive=false`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, ô kệ được đánh dấu tạm khóa bảo trì. Trạng thái: **Đạt**.

#### `MD-28`: Trưởng kho mở khóa lại ô kệ trống vừa bảo trì
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Cao
- **Tiền điều kiện:** Ô kệ vừa bị khóa ở bước `MD-27`.
- **Trình tự thực hiện:** Gửi `PATCH /api/masterdata/locations/{emptyBinId}/status?isActive=true`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, ô kệ hoạt động bình thường trở lại. Trạng thái: **Đạt**.

#### `MD-29`: Kiểm chứng API Occupancy cập nhật chính xác `reservedQty > 0`
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Cao
- **Tiền điều kiện:** Tạo tạm một đơn xuất kiểm thử (`SO-M2BIN-*`) số lượng `1` tại `WH01` và chạy `PUT /api/orders/outbound/{id}/allocate-fefo`.
- **Trình tự thực hiện:** Gọi `GET /api/masterdata/locations/occupancy` tìm ô kệ thuộc `WH01` vừa giữ hàng.
- **Kết quả mong đợi & thực tế:** Ô kệ giữ hàng (ví dụ `WH01-ZA-A01-R01-S01-B01`) phản ánh chính xác `reservedQty > 0`. Trạng thái: **Đạt**.

#### `MD-30`: Chặn khóa bảo trì ô kệ đang có hàng giữ chỗ (`reservedQty > 0`)
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** Ô kệ xác định ở `MD-29` đang có `reservedQty > 0` (sau đó đơn tạm được hủy trong khối dọn dẹp).
- **Trình tự thực hiện:** Gửi `PATCH /api/masterdata/locations/{reservedBinId}/status?isActive=false`.
- **Kết quả mong đợi & thực tế:** Bị từ chối **`400 Bad Request`** nhằm không làm gián đoạn đơn đang chuẩn bị xuất. Trạng thái: **Đạt**.

#### `MD-31`: Cô lập phạm vi kho — Chặn Trưởng kho `WH01` đọc danh sách ô kệ `WH02`
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Nghiêm trọng (Bảo mật)
- **Tiền điều kiện:** `manager01` chỉ được phân quyền quản lý kho `WH01` và `WH04`.
- **Trình tự thực hiện:** Gửi `GET /api/masterdata/locations?warehouseId=2` bằng tài khoản `manager01`.
- **Kết quả mong đợi & thực tế:** Bị chặn **`403 Forbidden`**. Trạng thái: **Đạt**.

#### `MD-32`: Chặn khóa bảo trì ô kệ cách ly hệ thống `ZONE_QUA`
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** Kho `WH01` có ô kệ cách ly hệ thống `WH01-ZQ-QUA-R99-S01-B99` (`zoneCode = "ZONE_QUA"`).
- **Trình tự thực hiện:** Gửi `PATCH /api/masterdata/locations/{quaBinId}/status?isActive=false`.
- **Kết quả mong đợi & thực tế:** Bị từ chối **`400 Bad Request`** nhằm bảo đảm luồng QC và chuyển hàng cách ly luôn có điểm tiếp nhận. Trạng thái: **Đạt**.

#### `MD-33`: Chặn khóa bảo trì ô kệ đang chứa tồn kho thực tế (`onHandQty > 0`)
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** Chọn một ô kệ đang chứa hàng (`onHandQty > 0`, `reservedQty = 0`) tại `WH01`.
- **Trình tự thực hiện:** Gửi `PATCH /api/masterdata/locations/{occupiedBinId}/status?isActive=false`.
- **Kết quả mong đợi & thực tế:** Bị từ chối **`400 Bad Request`** (yêu cầu chuyển hàng sang ô khác trước khi bảo trì để tránh làm biến mất tồn khả dụng ngoài ý muốn). Trạng thái: **Đạt**.

#### `MD-34`: Chặn thay đổi điều kiện bảo quản trên sản phẩm đang có tồn kho thực tế
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** Sản phẩm `id = 1` đang có tồn kho lưu trữ trên kệ (`onHandQty > 0`).
- **Trình tự thực hiện:** Gửi `PUT /api/masterdata/products/1` với `{"storageCondition": "COLD"}`.
- **Kết quả mong đợi & thực tế:** Bị từ chối **`400 Bad Request`** để bảo toàn tính nhất quán giữa điều kiện bảo quản của SKU và phân khu kệ thực tế đang lưu trữ. Trạng thái: **Đạt**.

#### `MD-35`: Chặn cấu hình `trustedIps` sai định dạng IPv4/CIDR
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Cao
- **Tiền điều kiện:** Đang đăng nhập quyền Quản trị viên.
- **Trình tự thực hiện:** Gửi `PUT /api/masterdata/warehouses/1` với `{"trustedIps": "999.999.1.0/99"}`.
- **Kết quả mong đợi & thực tế:** Trả về **`400 Bad Request`** do vi phạm cú pháp IPv4/CIDR. Trạng thái: **Đạt**.

---

## 3. Kiểm thử đơn vị Backend (`UT-MD-01` đến `UT-MD-04`)

| Mã TC | Lớp & Phương thức kiểm thử | Nội dung kiểm tra | Kết quả |
| :--- | :--- | :--- | :---: |
| `UT-MD-01` | `BusinessLogicRegressionUnitTest.storageConditionMappingMatchesSeedZones` | Ánh xạ điều kiện bảo quản (`AMBIENT`, `COOL`, `COLD`, `SECURE`, `QUARANTINE`, `EXPIRED`) sang đúng phân khu (`ZONE_A`, `ZONE_B`, `ZONE_C`, `ZONE_QUA`) và ném `BusinessException` với 3 cặp sai phân khu. | Đạt |
| `UT-MD-02` | `BusinessLogicRegressionUnitTest.locationOccupancyAggregatesMultiBatchAndProtectsZoneQua` | Cộng gộp chính xác `onHandQty` (`25`), `reservedQty` (`5`), `availableQty` (`20`), `batchCount` (`2`) và `unit` (`Thùng`) trên ô kệ chứa nhiều lô; đồng thời chặn khóa bảo trì `ZONE_QUA`. | Đạt |
| `UT-MD-03` | `BusinessLogicRegressionUnitTest.productUpdateBlocksCriticalMutationWhenActiveStockExists` | Chặn thay đổi `storageCondition`, `unit` và `sku` trên sản phẩm đang có tồn kho thực tế (`onHandQty = 20`). | Đạt |
| `UT-MD-04` | `BusinessLogicRegressionUnitTest.trustedIpValidatorRejectsMalformedCidrAndNormalizesValidEntries` | Chuẩn hóa chuỗi IPv4/CIDR hợp lệ (`"192.168.1.0/24, 10.0.0.1"`) và từ chối các địa chỉ sai (`999.168.1.0/24`, `10.0.0.1/33`, `not-an-ip`). | Đạt |

---

## 4. Tổng hợp kiểm soát nghiệp vụ chuẩn WMS doanh nghiệp

| Tiêu chí nghiệp vụ | Cơ chế kiểm soát đã cài đặt | Phương thức kiểm chứng | Kết quả |
| :--- | :--- | :--- | :---: |
| **Toàn vẹn danh mục & nhà cung cấp** (`CategoryServiceImpl`, `SupplierServiceImpl`) | Phát hiện vòng lặp bắc cầu trên cây danh mục; chặn xóa mềm danh mục còn con/sản phẩm và chặn tạm ngưng cha khi còn con hoạt động; giữ bất biến mã nhà cung cấp; kiểm tra phạm vi `wms_supplier_category` khi tạo/sửa sản phẩm và chặn gỡ danh mục còn sản phẩm hoạt động. | API E2E (`MD-03` – `MD-13`, `MD-17`) + Kiểm thử giao diện | Đạt |
| **Bảo toàn thuộc tính SKU & EAN-13** (`ProductServiceImpl`, `productService.ts`) | Tự sinh mã vạch GS1 EAN-13 (`893...`) kèm chữ số kiểm tra Modulo-10; khóa thay đổi `sku`, `storageCondition`, `unit`, `conversionRate`, `isBatchManaged`, `isExpiryManaged` khi đã phát sinh tồn kho/lô; kiểm tra tồn kho và đơn PO/SO đang mở trước khi xóa mềm/xóa cứng. | Unit Test (`UT-MD-03`) + API E2E (`MD-15` – `MD-23`, `MD-34`) | Đạt |
| **Phân quyền đơn giá & phạm vi kho** (`ProductController`, `WarehouseController`, `LocationServiceImpl`) | Che `purchasePrice`/`sellingPrice` khi thiếu quyền `PRICE_VIEW` trên mọi endpoint tra cứu; giới hạn quyền khai báo kho và `trustedIps` chỉ cho `ROLE_ADMIN`; cô lập danh sách kho/ô kệ theo từng chi nhánh được gán. | API E2E (`MD-19` – `MD-25`, `MD-31`) + Chrome UI (`10`, `17`) | Đạt |
| **An toàn ô kệ & khu cách ly `ZONE_QUA`** (`LocationServiceImpl`, `WarehouseServiceImpl`, `BinDetailPanel`) | Cộng gộp tồn kho/giữ chỗ đa lô trên cùng ô kệ trong `/locations/occupancy`; chặn khóa bảo trì `ZONE_QUA` và ô kệ đang chứa hàng/giữ chỗ; tự động tạo ô `ZONE_QUA` mặc định khi thêm kho mới và kiểm tra cú pháp IPv4/CIDR cho `trustedIps`. | Unit Test (`UT-MD-02`, `UT-MD-04`) + API E2E (`MD-27` – `MD-35`) + Chrome UI | Đạt |

---

## 5. Hình ảnh minh chứng giao diện thực tế (`1440x900`)

### 5.1. Quản lý Hàng hóa, Danh mục & Nhà cung cấp (`/products`)
| Hình 2.1: Danh mục hàng hóa & chỉ số tồn kho (`MD-01`) | Hình 2.2: Hộp thoại thêm sản phẩm & gợi ý SKU (`MD-14` – `MD-17`) | Hình 2.3: Chi tiết sản phẩm, đơn giá & mã vạch EAN-13 (`MD-18`) |
| :---: | :---: | :---: |
| ![Danh mục hàng hóa](screenshots/group02/01_products_catalog.png) | ![Thêm sản phẩm mới](screenshots/group02/02_create_product_modal.png) | ![Chi tiết sản phẩm](screenshots/group02/03_product_detail_modal.png) |

| Hình 2.4: Chỉnh sửa thông số sản phẩm (`MD-21`) | Hình 2.5: Cây danh mục phân cấp Cha–Con (`MD-03` – `MD-05`) | Hình 2.6: Quản lý nhà cung cấp & phạm vi cung ứng (`MD-12`, `MD-13`) |
| :---: | :---: | :---: |
| ![Chỉnh sửa sản phẩm](screenshots/group02/04_edit_product_modal.png) | ![Danh mục sản phẩm](screenshots/group02/05_categories_tab.png) | ![Nhà cung cấp](screenshots/group02/06_suppliers_tab.png) |

### 5.2. Mạng lưới Chi nhánh Kho & Phân quyền theo Kho (`/warehouses`)
| Hình 2.7: Toàn bộ 4 chi nhánh kho dưới quyền Admin (`MD-26`) | Hình 2.8: Chi tiết kho tổng `WH01` và danh sách phân khu (`MD-26`) |
| :---: | :---: |
| ![Mạng lưới kho Admin](screenshots/group02/07_warehouses_grid_admin.png) | ![Chi tiết kho WH01](screenshots/group02/08_warehouse_detail_modal.png) |

| Hình 2.9: Chỉnh sửa kho `WH03` & cấu hình `trustedIps` CIDR (`MD-25`, `MD-35`) | Hình 2.10: Giao diện Trưởng kho chỉ hiển thị kho được phân công (`MD-24`, `MD-31`) |
| :---: | :---: |
| ![Chỉnh sửa kho WH03](screenshots/group02/09_edit_warehouse_trusted_ips.png) | ![Phạm vi kho của Manager](screenshots/group02/10_warehouses_manager_scope.png) |

### 5.3. Sơ đồ Mặt bằng Ô kệ Digital Twin & Bảo vệ `ZONE_QUA` (`/layout`)
| Hình 2.11: Sơ đồ ô kệ thời gian thực tại `WH01` (`MD-29`) | Hình 2.12: Chặn khóa bảo trì ô kệ đang chứa hàng (`MD-33`) |
| :---: | :---: |
| ![Sơ đồ ô kệ WH01](screenshots/group02/11_layout_digital_twin.png) | ![Chặn khóa ô có tồn kho](screenshots/group02/12_layout_occupied_bin_guard.png) |

| Hình 2.13: Khóa và mở khóa bảo trì ô kệ trống (`MD-27`, `MD-28`) | Hình 2.14: Ô kệ cách ly `ZONE_QUA` được bảo vệ không cho khóa (`MD-32`) |
| :---: | :---: |
| ![Khóa bảo trì ô trống](screenshots/group02/13_layout_empty_bin_lock_unlock.png) | ![Bảo vệ ô ZONE_QUA](screenshots/group02/14_layout_zone_qua_guard.png) |

### 5.4. In tem Mã vạch / QR (`/labels`) & Che đơn giá `PRICE_VIEW` (`/operator`)
| Hình 2.15: Lọc phân khu `ZONE_A` / `ZONE_B` / `ZONE_C` / `ZONE_QUA` khi in tem ô kệ | Hình 2.16: In tem lô hàng quản lý theo hạn dùng FEFO | Hình 2.17: Giao diện Thủ kho hoàn toàn ẩn thông tin đơn giá (`MD-19`) |
| :---: | :---: | :---: |
| ![In tem ô kệ](screenshots/group02/15_labels_bin_zones.png) | ![In tem lô hàng](screenshots/group02/16_labels_batch_print.png) | ![Ẩn đơn giá với Thủ kho](screenshots/group02/17_operator_price_masking.png) |
