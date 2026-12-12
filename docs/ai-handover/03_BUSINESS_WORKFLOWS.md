# 03. LUỒNG NGHIỆP VỤ CỐT LÕI VÀ TRẠNG THÁI HỆ THỐNG (`03_BUSINESS_WORKFLOWS.md`)

> Bao phủ đầy đủ **Mục 3.7 (Các luồng nghiệp vụ cốt lõi A–F)** và **Mục 3.9 (Phân tích trạng thái nghiệp vụ & Enum)** đối chiếu trực tiếp trên `InboundService.java`, `OutboundService.java`, `InventoryAuditServiceImpl.java`, `StockTransferService.java`, `InventoryQueryServiceImpl.java`, `WarehouseStockService.java`, `StorageConditionUtil.java`, `OrderController.java`, `InventoryController.java` và `ErrorCode.java`.

---

## PHẦN I. CÁC LUỒNG NGHIỆP VỤ CỐT LÕI (A–F)

### A. Quy trình Nhập kho (Inbound -> QC Receiving -> Putaway)

#### 1. Tóm tắt thông số quy trình
- **Tác nhân:** `ROLE_ADMIN`, `ROLE_WAREHOUSE_MANAGER` (tạo PO, đóng PO); `ROLE_ADMIN`, `ROLE_WAREHOUSE_MANAGER`, `ROLE_OPERATOR` (tiếp nhận/QC tại Staging, gợi ý vị trí, cất hàng Putaway).
- **Điều kiện bắt đầu:** Kho đích đang hoạt động (`isActive = true`), người dùng được phân quyền kho, nhà cung cấp đang hoạt động (`code` không bắt đầu bằng `CUST-`), các sản phẩm ở trạng thái hoạt động (không `DISCONTINUED`, không `SUSPENDED`, không bị soft-delete) và có liên kết hợp lệ với nhà cung cấp.
- **Lưu ý thực tế:** Hệ thống **không có bước "Xác nhận/Duyệt PO" riêng** — PO vừa tạo ở trạng thái `PENDING` là có thể tiếp nhận hàng ngay (`InboundService.java:110, 217`).

#### 2. Các bước xử lý chi tiết & Trạng thái

| Bước | Hành động & API | Tác nhân | Đầu vào chính | Trạng thái trước -> sau | Thay đổi DB & Kiểm tra chính | Ngoại lệ chính |
|---:|---|---|---|---|---|---|
| **1** | **Khởi tạo đơn nhập**<br>`POST /api/v1/orders/inbound` | `ADMIN`, `WAREHOUSE_MANAGER` | `warehouseId`, `supplierId`, `expectedDate`, `notes`, `items[{productId, expectedQty, batchNumber, manufactureDate, expiryDate, overDeliveryTolerancePct, unitPrice}]` | *(Chưa tồn tại)* -> PO: `PENDING`; Item: `PENDING` | Ghi `wms_inbound_order`, `wms_inbound_order_item`. Sinh mã `PO-{ms % 1e6}` nếu trống. Kiểm tra `PRICE_VIEW` nếu sửa `unitPrice`. Tính cảnh báo tải trọng Zone (chỉ log `WARN`, không chặn). | `400` nếu SP ngưng KD/tạm ngưng hoặc khác NCC; `403` nếu sai quyền kho hoặc thiếu `PRICE_VIEW`. |
| **2** | **Tiếp nhận & Kiểm định QC**<br>`PUT /api/v1/orders/inbound/{id}/receive` | `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` | `items[{inboundOrderItemId, receivedQty, rejectedQty, batchNumber, manufactureDate, expiryDate}]` | PO: `PENDING` / `PARTIALLY_STOCKED` -> `RECEIVED` (nếu còn hàng đạt chờ cất) hoặc `CLOSED_NO_STOCK` (nếu từ chối 100% và chưa từng cất). Item -> `RECEIVED`/`PARTIAL`/`COMPLETED` | Khóa bi quan `InboundOrder`. Bắt buộc gửi đủ mọi dòng PO. `sum(receivedQty) > 0`; `rejectedQty <= receivedQty`. Kiểm tra dung sai: `netAccepted <= expectedQty * (1 + tol/100)`. Nếu SP quản lý HSD: bắt buộc `expiryDate >= today`. Cập nhật `received_qty`, `rejected_qty`, `batch_number`, `expiry_date`. *(Chưa tạo `wms_inventory` hay `wms_stock_ledger`.)* | `400` vượt dung sai (`> 110%`), hết hạn, lô trùng đã khóa (`!= ACTIVE`) hoặc lệch `expiryDate`. |
| **3** | **Gợi ý vị trí cất hàng**<br>`POST /api/v1/orders/inbound/suggest-location` | `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` | `warehouseId`, `productId`, `quantity`, `excludeLocationIds` | Không đổi DB | Loại bỏ `ZONE_QUA`, ô ngưng hoạt động, ô đã loại trừ và ô vượt `maxWeightKg`. Khớp `StorageConditionUtil.validateBinCompatibility`. Nếu tổng nặng `> 100 kg` ưu tiên kệ tầng thấp `shelf == "S01"`, sắp xếp `aisle`, `shelf`. | `400` nếu không còn ô đạt chuẩn bảo quản hoặc quá tải trọng. |
| **4** | **Cất hàng vào ô kệ (Putaway)**<br>`POST /api/v1/orders/inbound/putaway` | `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` | `orderId`, `orderItemId`, `productId`, `locationId`, `quantity`, `expectedStockedQty` | PO: `RECEIVED` / `PARTIALLY_STOCKED` -> `STOCKED` (đủ `expectedQty`), hoặc `PARTIALLY_STOCKED` (cất xong hàng đạt nhưng thiếu so với `expectedQty`). Item -> `PARTIAL` / `COMPLETED` | Khóa PO & `Location`. Chặn nếu `expectedStockedQty != stockedQty` (`409 CONCURRENCY_CONFLICT`). Kiểm tra `0 < qty <= remainingQty`, `StorageConditionUtil`, `maxWeightKg`. Tìm/tạo `wms_product_batch` (`ACTIVE`). Khóa `wms_inventory`, tăng `on_hand_qty += qty`. Ghi `wms_stock_ledger` (`INBOUND`, `+qty`). Cộng `stocked_qty`. Phát SSE `INBOUND_ORDER_STOCKED` khi toàn bộ dòng hết hàng chờ. | `409` thao tác cất trùng; `400` sai điều kiện bảo quản hoặc quá tải ô kệ. |
| **5** | **Đóng sớm / Hủy PO**<br>`PUT /api/v1/orders/inbound/{id}/close?reason=...` | `ADMIN`, `WAREHOUSE_MANAGER` | `id`, `reason` | PO: `PENDING` / `RECEIVED` / `PARTIALLY_STOCKED` -> `SHORT_CLOSED` (nếu đã cất `> 0`) hoặc `CANCELLED` (nếu chưa cất) | Khóa PO. Cấm đóng nếu còn hàng đạt chưa cất (`remainingQty > 0` tại Staging) hoặc đã ở trạng thái kết thúc. Chuyển tất cả item còn lại sang `COMPLETED`. | `400` nếu còn hàng ở Staging chưa Putaway hoặc đơn đã kết thúc. |

```mermaid
flowchart TD
    Start([Bắt đầu: Tạo PO<br/>POST /orders/inbound]) --> PENDING[PO: PENDING]
    PENDING -->|PUT /receive<br/>Có hàng đạt QC| RECEIVED[PO: RECEIVED<br/>Hàng đạt nằm ở Staging]
    PENDING -->|PUT /receive<br/>Từ chối QC 100%| CLOSED_NO[PO: CLOSED_NO_STOCK<br/>0 tồn, 0 sổ cái]
    PENDING -->|PUT /close<br/>Chưa nhận hàng| CANCELLED[PO: CANCELLED]
    RECEIVED -->|POST /putaway<br/>Còn dòng khác ở Staging| PARTIAL[PO: PARTIALLY_STOCKED]
    PARTIAL -->|PUT /receive đợt tiếp| RECEIVED
    RECEIVED -->|POST /putaway xong hết<br/>Tổng cất+lỗi >= dự kiến| STOCKED[PO: STOCKED]
    RECEIVED -->|POST /putaway xong hết<br/>Nhưng thiếu so với dự kiến| PARTIAL
    PARTIAL -->|PUT /close<br/>Staging = 0, đã cất > 0| SHORT_CLOSED[PO: SHORT_CLOSED]
```

---

### B. Quy trình Xuất kho (Outbound SO -> FEFO Allocate -> Picking/Short-pick -> Dispatch / Cancel & Putback)

#### 1. Tóm tắt thông số quy trình
- **Tác nhân:** `ROLE_ADMIN`, `ROLE_WAREHOUSE_MANAGER` (tạo SO, phân bổ giữ chỗ FEFO, hủy đơn); `ROLE_ADMIN`, `ROLE_WAREHOUSE_MANAGER`, `ROLE_OPERATOR` (lấy hàng Picking, xuất kho Dispatch).
- **Điều kiện bắt đầu:** Kho đang hoạt động, sản phẩm đang hoạt động (không bị soft-delete và không `DISCONTINUED`; cho phép `SUSPENDED` bán nốt tồn kho), `requestedQty <= availableQty` tại kho xuất.

#### 2. Các bước xử lý chi tiết

| Bước | Hành động & API | Tác nhân | Đầu vào chính | Trạng thái trước -> sau | Thay đổi DB & Logic nghiệp vụ | Ngoại lệ chính |
|---:|---|---|---|---|---|---|
| **1** | **Khởi tạo đơn xuất SO**<br>`POST /api/v1/orders/outbound` | `ADMIN`, `WAREHOUSE_MANAGER` | `warehouseId`, `partnerId` (tuỳ chọn) hoặc `customerName` (2–100 ký tự), `requiredDate`, `notes`, `items[{productId, requestedQty, unitPrice}]` | *(Chưa có)* -> Order: `PENDING`; Item: `PENDING` | Kiểm tra không trùng `productId`. Nếu có `partnerId`, xác thực đối tác đang hoạt động và ghi đè `customerName = partner.name`. Kiểm tra tồn khả dụng tổng hợp của kho (`WarehouseStockService`). Lưu `wms_outbound_order` + `wms_outbound_order_item`. *(Chưa trừ tồn, chưa giữ chỗ.)* | `400` nếu thiếu đối tác & tên khách hàng, hoặc vượt `availableQty`. |
| **2** | **Phân bổ & Giữ chỗ lô hàng**<br>`PUT /api/v1/orders/outbound/{id}/allocate-fefo` | `ADMIN`, `WAREHOUSE_MANAGER` | `id` | Order: `PENDING` -> `ALLOCATED`; Item -> `ALLOCATED`; `PickAllocation` -> `ALLOCATED`; `StockReservation` -> `RESERVED` | Khóa bi quan SO. Giải phóng giữ chỗ cũ (nếu có). Chọn chiến lược `FIFO` hoặc `FEFO` (`Product.outboundStrategy`). Lọc lô `ACTIVE` còn hạn, ô kệ active, ngoài `ZONE_QUA`. Khóa từng dòng `wms_inventory`, tăng `reserved_qty`, tạo `wms_pick_allocation` và `wms_stock_reservation` (`expiresAt = +24h`). Phát SSE `OUTBOUND_ORDER_ALLOCATED`. | `409 INSUFFICIENT_STOCK` nếu tại thời điểm khóa không đủ tồn khả dụng -> rollback toàn bộ. |
| **3** | **Lấy hàng & Short-pick**<br>`PUT /api/v1/orders/outbound/{id}/confirm-picking` (`/start-picking`) | `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` | `ConfirmPickingRequest{pickerName, notes, items[{pickAllocationId / orderItemId, pickedQty}]}` (tuỳ chọn) | Order: `ALLOCATED`/`PICKING` -> `PICKING`; Item -> `PICKING` (hoặc `CANCELLED` nếu pick=0); `PickAllocation` -> `PICKING`/`CANCELLED` | Khóa SO. Nếu `request == null/rỗng`, mặc định pick 100% `allocatedQty`. Nếu **Short-pick** (`pickedQty < allocatedQty`): gọi `InventoryLockService.releaseStock` trả chênh lệch vào `availableQty`, cập nhật `StockReservation` (`reserved_qty = pickedQty` hoặc `RELEASED` nếu `pickedQty == 0`). Nếu `pickedQty == 0`, đặt `PickAllocation.status = CANCELLED` nhưng giữ `allocated_qty > 0` vì ràng buộc DB CHECK. Yêu cầu tổng pick cả đơn `> 0`. Phát SSE `OUTBOUND_ORDER_PICKING`. | `400` nếu picked > allocated hoặc tổng pick toàn đơn = 0. |
| **4** | **Xuất kho (Dispatch)**<br>`PUT /api/v1/orders/outbound/{id}/dispatch` | `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` | `id` | Order: `PENDING`/`ALLOCATED`/`PICKING` -> `DISPATCHED`; Item -> `SHIPPED`; `PickAllocation` & `StockReservation` -> `PICKED` | Khóa SO. Nếu đơn đang `PENDING` (xuất thẳng), tự chạy `performFefoAllocation` trước. Lặp từng `PickAllocation` chưa hủy: `deduct = pickedQty > 0 ? pickedQty : allocatedQty`. Khóa `wms_inventory`, kiểm tra lại ô active, không `QUA`, lô hợp lệ, `onHandQty >= deduct`, `reservedQty >= deduct`. Trừ đồng thời `onHandQty -= deduct` và `reservedQty -= deduct`. Ghi `wms_stock_ledger` (`OUTBOUND`, `-deduct`). Phát SSE `OUTBOUND_ORDER_DISPATCHED`. | `409` thiếu tồn thực/giữ chỗ; `400` nếu lô vừa bị phong tỏa/hết hạn trước khi dispatch. |
| **5** | **Hủy đơn & Hoàn hàng (Putback)**<br>`PUT /api/v1/orders/outbound/{id}/cancel` | `ADMIN`, `WAREHOUSE_MANAGER` | `id` | Order: `PENDING`/`ALLOCATED`/`PICKING` -> `CANCELLED`; `PickAllocation` -> `CANCELLED`; `StockReservation` -> `RELEASED` | Cấm hủy đơn `DISPATCHED` hoặc `CANCELLED`. Giải phóng toàn bộ giữ chỗ qua `releaseStock`. Nếu trước đó đơn ở trạng thái **`PICKING`**, nối vào `order.notes` cảnh báo `[YÊU CẦU TRẢ HÀNG VỀ KỆ - PUTBACK]` và phát thông báo mức `ERROR`. *(Chưa có bước/API xác nhận thủ kho đã đặt hàng lại lên kệ.)* | `400` nếu đơn đã `DISPATCHED` hoặc `CANCELLED`. |

---

### C. Quy trình Kiểm kê và Điều chỉnh tồn kho (Cycle Count / Blind Audit -> Recount -> Reconcile)

- **Tác nhân:** `ADMIN`, `WAREHOUSE_MANAGER` (xem trước phạm vi, tạo đợt kiểm kê, hủy, duyệt cân đối); `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` (nhập số đếm vòng 1 & phúc tra).
- **Quy trình 4 bước:**
  1. **Xem trước & Tạo đợt kiểm kê** (`POST /inventory/audit/preview`, `POST /inventory/audit`): Chụp snapshot các dòng `wms_inventory` có `on_hand_qty > 0` tại kho (lọc theo `ALL`, `ZONE`, `BIN`, `SKU` phân tách dấu phẩy; tham số `includeEmptyBins` chưa có tác dụng thực tế). Tạo `InventoryAudit` (`IN_PROGRESS`), `InventoryAuditItem` (`PENDING`), phát `AUDIT_CREATED`.
  2. **Kiểm đếm (Blind Count)** (`POST /inventory/audit/{id}/count`): Yêu cầu `IN_PROGRESS`. Nếu `isBlindCount = true`, `ROLE_OPERATOR` không thấy `systemQty` trên API `GET /audit*`. Nhập số đếm (`countedQty` hoặc `actualQuantity`); hệ thống tính `MATCHED` (`== systemQty`) hoặc `DISCREPANCY` (`!= systemQty`), phát `AUDIT_DISCREPANCY` (gắn `blindProtected = true` ẩn với Operator). Khi đủ tất cả dòng, tự chuyển `audit.status = COMPLETED` (nhưng chưa gán `completedAt`).
  3. **Phúc tra độc lập (Recount)** (`POST /inventory/audit/{id}/recount`): Bắt buộc **SoD** (`recountedBy != item.countedBy`), ghi `secondCountQty`, đánh dấu `isVerified = true`. *(Lưu ý: `reconcileAudit` chưa bắt buộc phải có bước này dù cờ `isIndependentVerificationRequired = true`.)*
  4. **Duyệt cân đối kho (Reconcile)** (`PUT /inventory/audit/{id}/reconcile`): Kiểm tra 0 dòng chưa đếm và kiểm tra **SoD** (`currentUserId` không được trùng `assignedOperatorId/createdBy`, `countedBy`, `recountedBy`). Nếu có lệch: tạo `StockAdjustment` (`ADJ-{auditCode}`, trạng thái `APPROVED` ngay), khóa `Inventory`, kiểm tra chống trôi tồn (`inv.onHandQty == item.systemQty`, lệch báo `409 CONCURRENCY_CONFLICT`), kiểm tra `after >= reservedQty`, cập nhật `onHandQty = countedQty` và ghi `wms_stock_ledger` (`ADJUSTMENT`, `diff = countedQty - systemQty`). Chuyển audit sang `APPROVED`.

---

### D. Quy trình Chuyển kho và Chuyển vị trí nội bộ (Stock Transfer)

- **Phạm vi thực tế:** **Chỉ hỗ trợ chuyển vị trí trong cùng một kho (`fromLoc.warehouseId == toLoc.warehouseId`)** — chuyển hàng liên kho giữa 2 chi nhánh **chưa triển khai**.
- **Tác nhân & API:** `ADMIN`, `WAREHOUSE_MANAGER`, `OPERATOR` via `POST /api/v1/inventory/transfers` (`StockTransferService.executeTransfer`).
- **Luồng xử lý:**
  1. Kiểm tra `fromLocationId != toLocationId`; khóa 2 `Location` theo thứ tự ID tăng dần để tránh deadlock.
  2. Kiểm tra cùng `warehouseId`, cả 2 ô đang active, và quyền truy cập kho.
  3. Kiểm tra quy tắc cách ly & bảo quản: nếu lô bị khóa/hết hạn (`status != ACTIVE` hoặc `expiryDate < today`) thì ô đích **bắt buộc** phải là khu cách ly; nếu ô đích là khu thường thì kiểm tra `StorageConditionUtil.validateBinCompatibility` và tải trọng `maxWeightKg`.
  4. Khóa 2 bản ghi `Inventory` theo `locationId` tăng dần; kiểm tra `sourceInv.availableQty >= quantity`.
  5. Trừ `sourceInv.onHandQty -= quantity`, cộng `targetInv.onHandQty += quantity` (tạo mới nếu chưa có).
  6. Lưu `StockTransfer` thẳng ở trạng thái `COMPLETED`, ghi **2 bút toán đối ứng** trên `wms_stock_ledger` (`TRANSFER`: `-quantity` ở nguồn và `+quantity` ở đích với cùng `transferCode`), phát SSE `STOCK_TRANSFER`.

---

### E. Quy trình Trả hàng Nhà cung cấp (Return to Vendor — RTV)

- **Cách nhận diện:** Dùng chung luồng `OutboundService` và bảng `wms_outbound_order` khi `orderCode` bắt đầu bằng **`RTV-`** (không phân biệt hoa thường).
- **Quy tắc đặc thù (`OutboundService.java:195-198, 207-244, 345-408`):**
  1. **Tạo phiếu RTV (`POST /orders/outbound`):** Đối tác bắt buộc phải là nhà cung cấp hợp lệ (cấm đối tác có mã `CUST-*` và cấm không chọn `partnerId` đối với mã `RTV-`). Kiểm tra hạn mức `requestedQty <= rtvEligibleQty` (tổng `onHand - reserved` nằm ở ô đang active thuộc `ZONE_QUA` hoặc thuộc lô không phải `ACTIVE`/đã hết hạn).
  2. **Phân bổ & Xuất RTV (`allocate-fefo` -> `confirm-picking` -> `dispatch`):** Cho phép lấy từ `ZONE_QUA` (`allowQuarantineZone = true`), bắt buộc điều kiện `(batchBlockedOrExpired || isQuarantineLocation)`, và gọi `InventoryLockService.reserveStock(..., true)` để bỏ qua ràng buộc chỉ xuất hàng thương mại. Khi `dispatch`, trừ `onHandQty` & `reservedQty`, ghi sổ cái `OUTBOUND` với `orderCode = RTV-...`.

---

### F. Quy trình Quản lý Chất lượng & Cách ly hàng hóa (QC & Quarantine)

1. **Cách ly ở đầu vào (PO QC):** Khi gọi `PUT /orders/inbound/{id}/receive`, thủ kho nhập `rejectedQty`. Số lượng này bị trừ khỏi phần chờ cất (`remainingQty`) nên không thể đưa lên kệ thương mại. *(Hạn chế: `rejectedQty` không tạo bản ghi tồn trong `ZONE_QUA` hay `StockLedger`.)*
2. **Khu vực biệt trữ `ZONE_QUA`:** Mỗi kho có sẵn 1 ô cách ly (`{WH}-ZQ-QUA-R99-S01-B99`, tự tạo khi lập kho mới tại `WarehouseServiceImpl:86-99`). Ô `ZONE_QUA` bị cấm vô hiệu hóa (`LocationServiceImpl:88-93`), bị loại khỏi gợi ý Putaway thương mại và khỏi tồn `availableQty`.
3. **Phong tỏa lô hàng đang lưu kho:** `ADMIN` hoặc `WAREHOUSE_MANAGER` gọi `PUT /api/v1/inventory/batches/{id}/quarantine?reason=...` (`InventoryQueryServiceImpl:704-740`). Hệ thống khóa `ProductBatch` và toàn bộ `Inventory` còn tồn, từ chối nếu đang có bất kỳ `reservedQty > 0`, rồi chuyển `ProductBatch.status = "QUARANTINE"` (ghi chú lý do vào `batch.notes`). Ngay lập tức tồn khả dụng thương mại của lô về `0` và chuyển sang `rtvEligibleQty`.
4. **Điều chuyển vào khu cách ly:** Sử dụng `POST /inventory/transfers` chuyển từ kệ thường sang `ZONE_QUA` để gom hàng lỗi/cận hết hạn chờ xuất trả RTV.

---

## PHẦN II. PHÂN TÍCH TRẠNG THÁI NGHIỆP VỤ VÀ ENUM (Mục 3.9)

### 1. Java Enum duy nhất trong Backend: `ErrorCode` (`com/wms/common/exception/ErrorCode.java`)
| Giá trị Enum | HttpStatus | Ý nghĩa |
|---|---|---|
| `INTERNAL_SERVER_ERROR` | `500` | Lỗi hệ thống nội bộ chưa xác định |
| `BAD_REQUEST` | `400` | Dữ liệu/trạng thái nghiệp vụ không hợp lệ |
| `UNAUTHORIZED` | `401` | Chưa xác thực, JWT hết hạn hoặc bị thu hồi |
| `FORBIDDEN` | `403` | Không đủ vai trò/quyền hoặc vi phạm phạm vi kho |
| `NOT_FOUND` | `404` | Không tìm thấy bản ghi theo ID/mã |
| `INSUFFICIENT_STOCK` | `409` | Tồn kho khả dụng không đủ để phân bổ/giữ chỗ |
| `CONCURRENCY_CONFLICT` | `409` | Xung đột đồng thời (`expectedStockedQty`, snapshot kiểm kê, optimistic lock) |
| `LOCATION_FULL` | `400` | Ô kệ vượt tải trọng tối đa |
| `INVALID_BARCODE` | `400` | Mã vạch không hợp lệ |
| `BATCH_EXPIRED` | `400` | Lô hàng đã hết hạn sử dụng |

*(Toàn bộ 11 đối tượng trạng thái nghiệp vụ còn lại đều lưu kiểu `String`, không dùng Java `enum` / `@Enumerated`.)*

### 2. Tổng hợp 11 bảng/nhóm trạng thái nghiệp vụ thực tế

1. **`InboundOrder.status`:** `PENDING`, `RECEIVED`, `PARTIALLY_STOCKED`, `STOCKED` *(cuối)*, `CLOSED_NO_STOCK` *(cuối)*, `SHORT_CLOSED` *(cuối)*, `CANCELLED` *(cuối)*.
2. **`InboundOrderItem.status`:** `PENDING`, `RECEIVED`, `PARTIAL`, `COMPLETED` *(cuối)*.
3. **`OutboundOrder.status`:** `PENDING`, `ALLOCATED`, `PICKING`, `DISPATCHED` *(cuối)*, `CANCELLED` *(cuối)*. *(Lưu ý comment ở `OutboundOrder.java:36` ghi nhầm `PICKED`, thực tế code dùng `PICKING`.)*
4. **`OutboundOrderItem.status`:** `PENDING`, `ALLOCATED`, `PICKING`, `SHIPPED` *(cuối)*, `CANCELLED` *(cuối)*.
5. **`PickAllocation.status`:** `ALLOCATED`, `PICKING`, `PICKED` *(cuối)*, `CANCELLED` *(cuối)*.
6. **`StockReservation.status`:** `RESERVED`, `PICKED` *(cuối)*, `RELEASED` *(cuối)*.
7. **`ProductBatch.status`:** `ACTIVE`, `QUARANTINE` (đặt qua API quarantine), `RECALLED` / `EXPIRED` (khai báo ở comment/kiểm tra `!= ACTIVE`, chưa có API ghi trực tiếp).
8. **`StockTransfer.status`:** Khai báo `PENDING`, `IN_TRANSIT`, `COMPLETED`, `CANCELLED` — thực tế `StockTransferService` ghi thẳng `COMPLETED` ngay khi tạo.
9. **`InventoryAudit.status`:** `IN_PROGRESS`, `COMPLETED`, `APPROVED` *(cuối)*, `CANCELLED` *(cuối)*, `REJECTED` *(khai báo ở kiểm tra, chưa có luồng gán)*.
10. **`InventoryAuditItem.status`:** `PENDING`, `MATCHED`, `DISCREPANCY`, `ADJUSTED` *(cuối)*; giá trị ảo trên DTO khi Blind Count chưa duyệt: `COUNTED`.
11. **`StockAdjustment.status` & `ReportJob.status` & `Product.businessStatus`:**
    - `StockAdjustment.status`: Khai báo `PENDING`, `APPROVED`, `REJECTED` — thực tế sinh từ kiểm kê trực tiếp ở `APPROVED`.
    - `ReportJob.status`: `PENDING` (default schema), `QUEUED`, `PROCESSING`, `COMPLETED`, `FAILED`.
    - `Product.businessStatus`: `ACTIVE`, `SUSPENDED` (cấm tạo PO mới, vẫn cho xuất bán tồn), `DISCONTINUED` (cấm cả PO và SO mới).

### 3. Sơ đồ State Diagram cho các đối tượng nghiệp vụ chính (Mermaid)

```mermaid
stateDiagram-v2
    direction LR
    state "InboundOrder (PO)" as PO {
        [*] --> PENDING : Tạo PO (ADMIN/MGR)
        PENDING --> RECEIVED : receive() có hàng đạt QC
        PENDING --> CLOSED_NO_STOCK : receive() từ chối 100%
        PENDING --> CANCELLED : close() chưa có hàng cất
        RECEIVED --> PARTIALLY_STOCKED : putaway() còn dòng ở Staging\nhoặc thiếu so với expectedQty
        PARTIALLY_STOCKED --> RECEIVED : receive() đợt giao bổ sung
        RECEIVED --> STOCKED : putaway() đủ 100%
        PARTIALLY_STOCKED --> STOCKED : putaway() đủ sau đợt bổ sung
        PARTIALLY_STOCKED --> SHORT_CLOSED : close() khi Staging = 0
        RECEIVED --> CANCELLED : close() khi Staging = 0 & chưa cất
    }
```

```mermaid
stateDiagram-v2
    direction LR
    state "OutboundOrder (SO / RTV)" as SO {
        [*] --> PENDING : Tạo SO/RTV (ADMIN/MGR)
        PENDING --> ALLOCATED : allocate-fefo() (ADMIN/MGR)
        PENDING --> DISPATCHED : dispatch() trực tiếp (tự allocate trước)
        ALLOCATED --> PICKING : confirm-picking() (ALL ROLES)
        PICKING --> PICKING : confirm-picking() cập nhật lại
        ALLOCATED --> DISPATCHED : dispatch() (ALL ROLES)
        PICKING --> DISPATCHED : dispatch() (ALL ROLES)
        PENDING --> CANCELLED : cancel() (ADMIN/MGR)
        ALLOCATED --> CANCELLED : cancel() + releaseStock
        PICKING --> CANCELLED : cancel() + releaseStock + note PUTBACK
    }
```

```mermaid
stateDiagram-v2
    direction LR
    state "InventoryAudit (Kiểm kê)" as AUD {
        [*] --> IN_PROGRESS : createAudit() snapshot tồn
        IN_PROGRESS --> COMPLETED : recordCount()/recountItem()\nkhi 100% dòng đã có countedQty
        IN_PROGRESS --> APPROVED : reconcileAudit() (nếu mọi dòng đã đếm & đạt SoD)
        COMPLETED --> APPROVED : reconcileAudit() -> tạo StockAdjustment APPROVED
        IN_PROGRESS --> CANCELLED : cancelAudit() (ADMIN/MGR)
        COMPLETED --> CANCELLED : cancelAudit() (ADMIN/MGR)
    }
```

