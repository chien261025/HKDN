# BÁO CÁO KIỂM THỬ NHÓM 04: XUẤT KHO THEO FEFO, LẤY HÀNG (PICKING), HỦY ĐƠN KHI ĐANG LẤY HÀNG VÀ TRẢ HÀNG NHÀ CUNG CẤP (RTV)

- **Kịch bản kiểm thử API tích hợp:**
  - [module3_live_orders_e2e.ps1](../../scripts/e2e/module3_live_orders_e2e.ps1) — Phần Xuất kho và RTV (bước `19` đến `28`: `10/10` trường hợp đạt yêu cầu)
  - [live_e2e.ps1](../../scripts/e2e/live_e2e.ps1) — Nhóm kiểm tra lấy hàng thiếu (`Short-Picking`) và che `unitPrice` (`4/4` trường hợp đạt yêu cầu)
- **Kiểm thử đơn vị Backend (Java):**
  - [OutboundServiceUnitTest.java](../../backend/src/test/java/com/wms/unit/OutboundServiceUnitTest.java) (`3/3` trường hợp đạt yêu cầu)
  - [OutboundStockUnitTest.java](../../backend/src/test/java/com/wms/unit/OutboundStockUnitTest.java) (`15/15` trường hợp đạt yêu cầu)
  - [WarehouseStockConsistencyUnitTest.java](../../backend/src/test/java/com/wms/unit/WarehouseStockConsistencyUnitTest.java) (`3/3` trường hợp đạt yêu cầu)
  - [BusinessLogicRegressionUnitTest.java](../../backend/src/test/java/com/wms/unit/BusinessLogicRegressionUnitTest.java) (`2/2` trường hợp đạt yêu cầu)
- **Kiểm thử giao diện trực tiếp trên trình duyệt Chrome (`1440x900`):** Xác minh đầy đủ luồng tạo SO, cấp phát giữ hàng theo FEFO, xem chi tiết phân bổ lô/bin, lấy hàng thiếu (`Short-Pick` `3/4`), xuất kho & in Phiếu Xuất Kho A4 (GIN), hủy đơn khi đang lấy hàng kèm cảnh báo `PUTBACK`, tab Xuất trả NCC (`RTV`) và cổng PDA Thủ kho (`10` ảnh chụp minh chứng tại [screenshots/group04/](./screenshots/group04/)).

---

## 1. Bảng tổng hợp kết quả kiểm thử (`14` trường hợp tích hợp, `23` kiểm thử đơn vị, `10` hình ảnh UI)

| TT | Mã TC | Nội dung kiểm thử | Vai trò thực hiện | Mức độ | Minh chứng UI | Kết quả |
| :---: | :--- | :--- | :--- | :---: | :---: | :---: |
| 1 | `OUT-01` | Tạo SO kèm `requiredDate` và cấp phát giữ hàng theo FEFO | Trưởng kho `WH01` (`manager01`) | Nghiêm trọng | [Hình 4.1](#hinh-41), [Hình 4.2](#hinh-42), [Hình 4.3](#hinh-43), [Hình 4.4](#hinh-44) | **Đạt** |
| 2 | `OUT-02` | Thủ kho xác nhận lấy hàng chuyển đơn sang `PICKING` | Thủ kho `WH01` (`operator01`) | Nghiêm trọng | [Hình 4.5](#hinh-45), [Hình 4.10](#hinh-410) | **Đạt** |
| 3 | `OUT-03` | Hủy đơn khi đang `PICKING` tự gắn cảnh báo `PUTBACK` | Trưởng kho `WH01` (`manager01`) | Nghiêm trọng | [Hình 4.8](#hinh-48) | **Đạt** |
| 4 | `OUT-04` | Xác nhận `reservedQty` giải phóng hoàn toàn về `0` sau khi hủy `PICKING` | Quản trị viên (`admin`) | Nghiêm trọng | [Hình 4.8](#hinh-48) | **Đạt** |
| 5 | `OUT-05` | Chặn tạo đơn trả nhà cung cấp (`RTV-*`) cho khách hàng (`CUST-*`) | Trưởng kho `WH01` (`manager01`) | Cao | [Hình 4.9](#hinh-49) | **Đạt** |
| 6 | `OUT-06` | Cách ly lô `AMBIENT` phục vụ trả hàng NCC (`QUARANTINE`) | Trưởng kho `WH01` (`manager01`) | Cao | Kiểm thử API | **Đạt** |
| 7 | `OUT-07` | Kiểm tra `availableQty = 0` nhưng `rtvEligibleQty = 5` | Quản trị viên (`admin`) | Nghiêm trọng | [Hình 4.9](#hinh-49) | **Đạt** |
| 8 | `OUT-08` | Tạo đơn RTV trả nhà cung cấp `SUP-*` hợp lệ | Trưởng kho `WH01` (`manager01`) | Cao | [Hình 4.9](#hinh-49) | **Đạt** |
| 9 | `OUT-09` | Xuất kho đơn RTV trừ sạch `5` đơn vị cách ly → `DISPATCHED` | Trưởng kho `WH01` (`manager01`) | Nghiêm trọng | Kiểm thử API | **Đạt** |
| 10 | `OUT-10` | Xuất kho dọn sạch `1` đơn vị `COLD` kiểm thử cuối kịch bản | Quản trị viên (`admin`) | Trung bình | Kiểm thử API | **Đạt** |
| 11 | `OUT-S01` | Cấp phát FEFO cho SO kiểm tra lấy thiếu | Trưởng kho `WH01` (`manager01`) | Cao | [Hình 4.3](#hinh-43), [Hình 4.4](#hinh-44) | **Đạt** |
| 12 | `OUT-S02` | Short-picking xác nhận lấy thiếu trên giao diện (`3/4`) → `PICKING` | Thủ kho `WH01` (`operator01`) | Nghiêm trọng | [Hình 4.5](#hinh-45) | **Đạt** |
| 13 | `OUT-S03` | Che `unitPrice` khi Thủ kho xem danh sách đơn xuất | Thủ kho `WH01` (`operator01`) | Nghiêm trọng | [Hình 4.10](#hinh-410) | **Đạt** |
| 14 | `OUT-S04` | Xuất kho đơn lấy thiếu hoàn trả phần dư về `available` & khớp GIN A4 | Thủ kho & Trưởng kho | Nghiêm trọng | [Hình 4.6](#hinh-46), [Hình 4.7](#hinh-47) | **Đạt** |

---

## 2. Đặc tả chi tiết kịch bản kiểm thử

### 2.1. Luồng Xuất kho FEFO, Hủy đơn khi đang lấy hàng và Trả hàng NCC (`OUT-01` – `OUT-10`)

#### `OUT-01`: Tạo đơn xuất (SO) với `requiredDate` và chạy cấp phát FEFO
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** Đã có `5` đơn vị `AMBIENT` (`ambProdId`) từ `INB-18` và khách hàng `CUST-*`.
- **Trình tự thực hiện:**
  1. Gửi `POST /api/orders/outbound` tạo đơn xuất (`SO-M3CXL-*`, `warehouseId = 1`, `requiredDate = "2026-12-29 10:00"`, `requestedQty = 3`).
  2. Gửi `PUT /api/orders/outbound/{soCancelId}/allocate-fefo`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, đơn chuyển sang trạng thái **`ALLOCATED`**. Trạng thái: **Đạt**.

#### `OUT-02`: Thủ kho xác nhận lấy hàng trên SO đã phân bổ
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** Đơn đang ở trạng thái `ALLOCATED`.
- **Trình tự thực hiện:** Gửi `PUT /api/orders/outbound/{soCancelId}/confirm-picking` với `pickerName = "Lê Thủ Kho"`, `pickedQty = 3`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, đơn chuyển sang trạng thái **`PICKING`**. Trạng thái: **Đạt**.

#### `OUT-03`: Hủy đơn xuất khi đang lấy hàng (`PICKING`) kèm cảnh báo `PUTBACK`
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** Nhân viên đã lấy hàng khỏi kệ (trạng thái `PICKING`).
- **Trình tự thực hiện:** Gửi `PUT /api/orders/outbound/{soCancelId}/cancel`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, đơn chuyển thành **`CANCELLED`** và `data.notes` chứa cảnh báo **`PUTBACK`** nhắc hoàn trả hàng lên kệ. Trạng thái: **Đạt**.

#### `OUT-04`: Giải phóng toàn bộ `reservedQty` về `0` sau khi hủy đơn `PICKING`
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** Vừa hủy đơn `SO-M3CXL-*` ở bước `OUT-03`.
- **Trình tự thực hiện:** Gọi `GET /api/orders/outbound/available-products?warehouseId=1` kiểm tra `ambProdId`.
- **Kết quả mong đợi & thực tế:** Hệ thống trả về `reservedQty == 0` và `availableQty == 5`. Trạng thái: **Đạt**.

#### `OUT-05`: Chặn tạo đơn trả nhà cung cấp (`RTV-*`) nếu chọn đối tác khách hàng (`CUST-*`)
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Cao
- **Tiền điều kiện:** Mã đơn bắt đầu bằng `RTV-`, nhưng truyền `partnerId = cust.id` (`CUST-*`).
- **Trình tự thực hiện:** Gửi `POST /api/orders/outbound` với `orderCode` dạng `RTV-BAD-*` và `partnerId = cust.id`.
- **Kết quả mong đợi & thực tế:** Bị từ chối với **`400 Bad Request`**. Trạng thái: **Đạt**.

#### `OUT-06`: Cách ly lô hàng `AMBIENT` lỗi vỏ sang trạng thái `QUARANTINE`
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Cao
- **Tiền điều kiện:** Toàn bộ `5` đơn vị `AMBIENT` đang không bị giữ chỗ (`reservedQty = 0`).
- **Trình tự thực hiện:** Gửi `PUT /api/inventory/batches/{ambBatchId}/quarantine` với `{"reason": "Hàng lỗi vỏ"}`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, lô chuyển sang trạng thái `QUARANTINE`. Trạng thái: **Đạt**.

#### `OUT-07`: Tách bạch `availableQty = 0` và `rtvEligibleQty = 5` đối với hàng cách ly
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** Lô `ambBatchId` (`5` đơn vị) đang ở trạng thái `QUARANTINE`.
- **Trình tự thực hiện:** Gửi `GET /api/orders/outbound/available-products?warehouseId=1&includeUnavailable=true`.
- **Kết quả mong đợi & thực tế:** `availableQty == 0` (chặn bán thương mại) nhưng **`rtvEligibleQty == 5`** (cho phép lập đơn RTV trả nhà cung cấp). Trạng thái: **Đạt**.

#### `OUT-08`: Tạo đơn xuất trả nhà cung cấp (`RTV-OK-*`) hợp lệ
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Cao
- **Tiền điều kiện:** Chọn đúng nhà cung cấp `SUP-*`, số lượng `<= rtvEligibleQty` (`5`).
- **Trình tự thực hiện:** Gửi `POST /api/orders/outbound` với `orderCode` dạng `RTV-OK-*`, `partnerId = sup.id`, `requestedQty = 5`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, tạo thành công đơn RTV (`rtvId`). Trạng thái: **Đạt**.

#### `OUT-09`: Xuất kho đơn RTV trừ sạch tồn cách ly (`DISPATCHED`)
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** Đơn `rtvId` hợp lệ với `5` đơn vị `QUARANTINE`.
- **Trình tự thực hiện:** Gửi `PUT /api/orders/outbound/{rtvId}/dispatch`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, trạng thái đơn chuyển sang **`DISPATCHED`**, trừ sạch `5` đơn vị cách ly trả về nhà cung cấp. Trạng thái: **Đạt**.

#### `OUT-10`: Xuất kho dọn sạch 1 đơn vị `COLD` kiểm thử cuối kịch bản
- **Vai trò thực hiện:** Quản trị viên (`admin`) | **Mức độ:** Trung bình
- **Trình tự thực hiện:** Tạo đơn `SO-M3CLN-*` (`1` đơn vị `COLD`) và gọi `PUT /api/orders/outbound/{coldSoId}/dispatch`.
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, đưa tồn kho kiểm thử về `0` để không tồn đọng dữ liệu thử nghiệm. Trạng thái: **Đạt**.

---

### 2.2. Lấy hàng thiếu (`Short-Picking`) và Bảo mật đơn giá trên SO (`OUT-S01` – `OUT-S04`)

#### `OUT-S01`: Tạo SO và phân bổ FEFO 6 đơn vị
- **Vai trò thực hiện:** Trưởng kho `WH01` (`manager01`) | **Mức độ:** Cao
- **Trình tự thực hiện:** Tạo SO `requestedQty = 6`, `unitPrice = 150000`, sau đó gọi `PUT /api/orders/outbound/{soId}/allocate-fefo`.
- **Kết quả mong đợi & thực tế:** Trạng thái chuyển sang **`ALLOCATED`**, giữ chỗ đúng `6` đơn vị. Trạng thái: **Đạt**.

#### `OUT-S02`: Thủ kho xác nhận lấy thiếu hàng (`4/6`)
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Nghiêm trọng
- **Trình tự thực hiện:** Gửi `PUT /api/orders/outbound/{soId}/confirm-picking` với `pickedQty = 4` (ít hơn `6`).
- **Kết quả mong đợi & thực tế:** Trả về `200 OK`, trạng thái **`PICKING`**, ghi nhận `items[0].pickedQty == 4`. Trạng thái: **Đạt**.

#### `OUT-S03`: Che `unitPrice` khi Thủ kho đọc danh sách đơn xuất
- **Vai trò thực hiện:** Thủ kho `WH01` (`operator01`) | **Mức độ:** Nghiêm trọng (Bảo mật)
- **Tiền điều kiện:** Đơn xuất có `unitPrice = 150000`; `ROLE_OPERATOR` không có quyền `PRICE_VIEW`.
- **Trình tự thực hiện:** Gửi `GET /api/orders/outbound?warehouseId=1` bằng tài khoản `operator01`.
- **Kết quả mong đợi & thực tế:** Trường `items[0].unitPrice` được ẩn (`null` hoặc `0`). Trạng thái: **Đạt**.

#### `OUT-S04`: Xuất kho đơn lấy thiếu `4/6` trừ đúng `4` và hoàn trả `2` đơn vị dư
- **Vai trò thực hiện:** Thủ kho (`operator01`) và Trưởng kho (`manager01`) | **Mức độ:** Nghiêm trọng
- **Tiền điều kiện:** Tồn ban đầu tại `binA1` là `onHand = 10`, đang giữ `6` cho SO vừa lấy thiếu `4/6`.
- **Trình tự thực hiện:**
  1. Thủ kho gọi `PUT /api/orders/outbound/{soId}/dispatch`.
  2. Trưởng kho kiểm tra lại qua `GET /api/inventory?warehouseId=1`.
- **Kết quả mong đợi & thực tế:** SO chuyển sang **`DISPATCHED`**; tại `binA1` ghi nhận chính xác **`onHandQty = 6, reservedQty = 0, availableQty = 6`**. Trạng thái: **Đạt**.

---

## 3. Kiểm thử đơn vị Backend (`23` trường hợp)

### 3.1. `OutboundServiceUnitTest` (`3` trường hợp)
- **`UT-OUT-01` (`testGenerateFefoPickList_EarliestExpiryFirst`):** Hai lô hoạt động `+10 ngày` (`BATCH-EARLY`) và `+60 ngày` (`BATCH-LATE`), xuất `5` → chọn đúng `BATCH-EARLY` và gọi `reserveStock` 1 lần (`5`). Trạng thái: **Đạt**.
- **`UT-OUT-02` (`testGenerateFefoPickList_MultiBatchAllocation`):** Lô 1 (`+10 ngày`) chỉ còn `5`, Lô 2 (`+30 ngày`) còn `20`, xuất nhiều hơn 5 → tự tách lấy hết Lô 1 rồi lấy phần bù ở Lô 2 theo đúng thứ tự FEFO. Trạng thái: **Đạt**.
- **`UT-OUT-03` (`testGenerateFefoPickList_InsufficientStock`):** Tổng tồn khả dụng các lô nhỏ hơn yêu cầu → ném `BusinessException(ErrorCode.INSUFFICIENT_STOCK)`. Trạng thái: **Đạt**.

### 3.2. `OutboundStockUnitTest` (`15` trường hợp)
- **`UT-OUT-04` (`productOptionsExcludeUnavailableBatchesAndSeparateWarehouses`):** Chỉ tính lô hoạt động của kho tương ứng (`warehouseId=1`: `onHand=120`, `available=15`), bỏ qua tồn hết hạn/cách ly và tách riêng kho `2`. Trạng thái: **Đạt**.
- **`UT-OUT-05` (`createRejectsProductWithoutWarehouseStock`):** Chặn tạo SO cho SKU `99L` không có tồn ở kho đã chọn; không gọi `orders.save()`. Trạng thái: **Đạt**.
- **`UT-OUT-06` (`partnersAreActiveAndPrioritizeCustomerCodes`):** Lọc đối tác hoạt động có mã hợp lệ và ưu tiên `CUST-*` trước `SUP-*`. Trạng thái: **Đạt**.
- **`UT-OUT-07` (`createRejectsReceiverOutsideWarehousePartnerList`):** Chặn `partnerId=99L` không nằm trong danh sách đối tác kho. Trạng thái: **Đạt**.
- **`UT-OUT-08` (`closingStockExcludesDeletedProductsWithoutInventingStockForCatalogueOnlyProducts`):** Loại bỏ sản phẩm đã xóa mềm và không tự phát sinh số dư cho sản phẩm danh mục chưa từng nhập kho. Trạng thái: **Đạt**.
- **`UT-OUT-09` (`allocationDoesNotTakeStockFromAnotherWarehouse`):** SO thuộc kho `1`, tồn nằm ở kho `2` → `allocateOutboundOrderFefo` ném `BusinessException`, không gọi `locks`. Trạng thái: **Đạt**.
- **`UT-OUT-10` (`allocationCannotReserveAgain`):** SO đã ở trạng thái `ALLOCATED` không được chạy lại `allocateOutboundOrderFefo`. Trạng thái: **Đạt**.
- **`UT-OUT-11` (`dispatchDeductsExactQuantityAcrossBatchesAndKeepsOtherReservations`):** Xuất `8` qua 2 phân bổ (`5` và `3`) → trừ chính xác `onHand` (`10 -> 5`, `20 -> 17`), bảo toàn phần giữ của đơn khác (`7 -> 2`, `6 -> 3`), ghi 2 dòng sổ cái tổng `-8`, chặn xuất kho lần 2. Trạng thái: **Đạt**.
- **`UT-OUT-12` (`directDispatchAllocatesBeforeDeductingAndDoesNotTouchOtherReservations`):** Xuất thẳng từ `PENDING` (`8` đơn vị) tự giữ trước rồi trừ vật lý (`20 -> 12`), giữ nguyên `reserved=4` của đơn khác. Trạng thái: **Đạt**.
- **`UT-OUT-13` (`createRejectsQuantityAboveAvailableAndDuplicateProducts`):** Chặn đặt `6` khi khả dụng `5` và chặn 2 dòng trùng `productId`. Trạng thái: **Đạt**.
- **`UT-OUT-14` (`createDoesNotDeductStockOrTrustClientAllocatedQuantity`):** Dù client gửi `allocatedQty=999`, SO mới tạo vẫn có `status=PENDING`, `allocatedQty=0`, không chạm tồn hay sổ cái. Trạng thái: **Đạt**.
- **`UT-OUT-15` (`dispatchRejectsIncompleteAllocation`):** Tổng `PickAllocation` chỉ có `5` trong khi đơn yêu cầu `8` → chặn `dispatch`. Trạng thái: **Đạt**.
- **`UT-OUT-16` (`dispatchRejectsInsufficientPhysicalStockInsteadOfClampingToZero`):** Khi dữ liệu có `onHand=3 < 8` → ném lỗi thay vì ép âm về `0`. Trạng thái: **Đạt**.
- **`UT-OUT-17` (`dispatchRejectsAllocationInAnotherWarehouse`):** Chặn `dispatch` nếu phân bổ trỏ vào ô kệ của kho `2` khác với kho `1` của đơn. Trạng thái: **Đạt**.
- **`UT-OUT-18` (`dispatchRejectsExpiredOrQuarantinedAllocation`):** Chặn `dispatch` nếu lô không còn trong danh sách lô hoạt động chưa hết hạn. Trạng thái: **Đạt**.

### 3.3. `WarehouseStockConsistencyUnitTest` (`3`) và `BusinessLogicRegressionUnitTest` (`2`)
- **`UT-OUT-19` (`outboundApiRequiresASelectedWarehousePartnerInsteadOfFreeText`):** Jakarta Validation bắt lỗi thiếu `partnerId` nếu chỉ gửi `customerName` dạng văn bản tự do. Trạng thái: **Đạt**.
- **`UT-OUT-20` (`catalogueClosingStockSumsLocalBinsAndExcludesOtherWarehouses`):** Tồn tổng danh mục (`520`) giữ ý nghĩa toàn hệ thống còn tồn cuối kho `1` chỉ tính tổng các ô kệ tại kho `1` (`20`). Trạng thái: **Đạt**.
- **`UT-OUT-21` (`currentBalanceAndHistoricalLedgerKeepTheirOwnMeaningAndWarehouse`):** Tách bạch `availableQty` hiện tại (`12 - 2 = 10`) và biến động lịch sử trên `StockLedger` (`0 -> 20`). Trạng thái: **Đạt**.
- **`UT-OUT-22` (`outboundRequiredDateParseAndResponseFormat`):** Phân tích và định dạng chuẩn `"2026-12-15 14:30"` cho `requiredDate`, ném `BusinessException` với chuỗi `"not-a-date"`. Trạng thái: **Đạt**.
- **`UT-OUT-23` (`inventoryLockServiceSupportsRtvQuarantinedBatchesOnly`):** `reserveStock(..., false)` chặn lô `QUARANTINE/EXPIRED`, còn `reserveStock(..., true)` (luồng RTV) cho phép giữ `3` đơn vị. Trạng thái: **Đạt**.

---

## 4. Minh chứng kiểm thử giao diện trực tiếp trên Chrome (`1440x900`)

<a id="hinh-41"></a>
**Hình 4.1.** Toàn cảnh màn hình Quản lý Đơn Xuất Kho (`/outbound`) dưới quyền Trưởng kho (`manager01`): 4 thẻ KPI trạng thái, bộ lọc chi nhánh kho và danh sách đơn SO/RTV.
![Quản lý Đơn Xuất Kho Manager](./screenshots/group04/01_outbound_dashboard_manager.png)

<a id="hinh-42"></a>
**Hình 4.2.** Hộp thoại Tạo Đơn Xuất Kho (SO) mới cho khách hàng `CUST-FPTSHOP`, chọn `SKU-MILK-100` (khả dụng `285 Hộp`) với số lượng yêu cầu `4 Hộp`.
![Tạo Đơn Xuất Kho SO](./screenshots/group04/02_create_outbound_so_modal.png)

<a id="hinh-43"></a>
**Hình 4.3.** Đơn `SO-WH01-2026-115862` sau khi chạy cấp phát tự động FEFO: chuyển sang trạng thái `ĐÃ GIỮ HÀNG` (`ALLOCATED`) với thanh tiến độ `50%`.
![Đơn xuất đã phân bổ FEFO](./screenshots/group04/03_outbound_allocated_fefo.png)

<a id="hinh-44"></a>
**Hình 4.4.** Chi tiết phân bổ lô FEFO hiển thị chính xác ô kệ `WH01-ZB-B01-R01-S02-B06`, mã lô `BATCH-MILK-26B`, `HSD: 2026-12-25 (Cận Hạn Nhất)` và badge `ĐÃ KHÓA GIỮ`.
![Chi tiết phân bổ lô FEFO](./screenshots/group04/04_outbound_detail_fefo_allocations.png)

<a id="hinh-45"></a>
**Hình 4.5.** Hộp thoại Xác nhận Lấy Hàng (`PickingExecutionModal`) thực hiện `Short-Pick` (`SL Thực Lấy = 3/4`, `75%`): nút xác nhận hoàn tất lấy hàng hoạt động bình thường, đồng thời nhả `1` đơn vị dư về tồn khả dụng.
![Xác nhận lấy hàng thiếu Short-Pick](./screenshots/group04/05_picking_short_pick_modal.png)

<a id="hinh-46"></a>
**Hình 4.6.** Đơn `SO-WH01-2026-115862` sau khi xuất kho giao xe (`DISPATCHED`): bảng trạng thái hiển thị rõ `Đã xuất 3/4 Hộp (Short-pick)` thay cho hiển thị sai `100%` trước đây.
![Đơn đã xuất kho Short-Pick](./screenshots/group04/06_outbound_dispatched_short_pick.png)

<a id="hinh-47"></a>
**Hình 4.7.** Phiếu Xuất Kho (GIN) khổ A4 của đơn `SO-WH01-2026-115862`: đối soát chính xác `SL Y/C: 4`, `SL Thực Xuất: 3`, lô `BATCH-MILK-26B`, ô kệ `WH01-ZB-B01-R01-S02-B06`, đơn giá `35.000` và tổng cộng `105.000 đ`.
![Phiếu Xuất Kho A4 GIN](./screenshots/group04/07_outbound_gin_voucher.png)

<a id="hinh-48"></a>
**Hình 4.8.** Kịch bản Hủy đơn khi đang lấy hàng (`PICKING` → `CANCELLED`): đơn `SO-WH01-2026-416590` chuyển trạng thái `ĐÃ HỦY`, giải phóng giữ chỗ và gắn cảnh báo `[YÊU CẦU TRẢ HÀNG VỀ KỆ - PUTBACK]`.
![Hủy đơn đang lấy hàng kèm cảnh báo PUTBACK](./screenshots/group04/08_outbound_cancelled_putback.png)

<a id="hinh-49"></a>
**Hình 4.9.** Tab Xuất Trả Nhà Cung Cấp (`RTV`) trong hộp thoại tạo đơn: lọc riêng đối tác Nhà cung cấp (`SUP-*`) và nguồn tồn cách ly/hết hạn hợp lệ, không phát sinh cảnh báo thiếu tồn giả.
![Tab Xuất Trả Nhà Cung Cấp RTV](./screenshots/group04/09_create_outbound_rtv_tab.png)

<a id="hinh-410"></a>
**Hình 4.10.** Cổng tác nghiệp Thủ kho PDA (`/operator`) dưới tài khoản `operator01` — Tab `Lấy Hàng Theo HSD`: hiển thị rõ nhãn `CHỜ PHÂN BỔ` / `ĐÃ PHÂN BỔ` và che toàn bộ thông tin giá bán (`PRICE_VIEW`).
![Cổng PDA Thủ kho Tab Lấy Hàng FEFO](./screenshots/group04/10_operator_pda_picking_tab.png)
