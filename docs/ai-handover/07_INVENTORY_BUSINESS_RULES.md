# 07. LOGIC QUẢN LÝ TỒN KHO VÀ QUY TẮC NGHIỆP VỤ (`07_INVENTORY_BUSINESS_RULES.md`)

> Tài liệu đặc tả sâu toán học tồn kho, thuật toán phân bổ, quy tắc kiểm soát đồng thời, ngoại lệ và giả mã khớp 1-1 với mã nguồn thực tế trong `Inventory.java`, `InboundOrderItem.java`, `WarehouseStockService.java`, `InventoryQueryServiceImpl.java`, `InventoryLockService.java`, `InboundService.java`, `OutboundService.java`, `StockTransferService.java`, `InventoryAuditServiceImpl.java`, `StorageConditionUtil.java`, `ProductBatchRepository.java` và `V2__views_triggers_and_security.sql`.

---

## 1. Biểu diễn các loại số lượng và Công thức tính tồn kho

### 1.1. Các khái niệm số lượng tồn trong hệ thống

| Loại tồn kho | Tên trường trong Entity / DTO / View | Ý nghĩa & Nguồn dữ liệu thực tế | Vị trí mã nguồn |
|---|---|---|---|
| **Tồn thực tế / Tồn vật lý** | `onHandQty` (`wms_inventory.on_hand_qty`) | Tổng số lượng hàng vật lý thực tế đang nằm tại một cặp `(location_id, product_id, batch_id)`. Tăng khi `Putaway`/`Transfer-In`/`Audit(+)`, giảm khi `Dispatch`/`Transfer-Out`/`Audit(-)`. | `Inventory.java:25`, `V1__init_schema.sql:264` |
| **Tồn đang giữ chỗ / Đã phân bổ** | `reservedQty` (`wms_inventory.reserved_qty`) | Số lượng đang bị khóa giữ chỗ bởi các đơn xuất đã phân bổ (`StockReservation`) hoặc thao tác giữ chỗ thủ công (`/inventory/reserve`). Luôn thỏa DB constraint `on_hand_qty >= reserved_qty >= 0`. | `Inventory.java:29`, `V1__init_schema.sql:271` |
| **Tồn khả dụng thương mại** | `availableQty` (`Available`) | Lượng hàng **hợp lệ để bán/xuất thương mại (`SO`) hoặc chuyển vị trí**. Phải đồng thời thỏa mãn: ô kệ `isActive = true`, `zoneCode` **không chứa** `QUA`, lô hàng `status = 'ACTIVE'` và chưa quá hạn sử dụng (`expiryDate == null || expiryDate >= today`). | `WarehouseStockService.java:92-100`, `InventoryQueryServiceImpl.java:145-157`, `V2:29-44` |
| **Tồn không khả dụng** | `unavailableQty` (`Blocked` / `Unavailable`) | Tồn vật lý đang nằm ở ô bị khóa, ô thuộc `ZONE_QUA`, hoặc lô có trạng thái khác `ACTIVE` (`QUARANTINE`, `RECALLED`, `EXPIRED`) hoặc đã hết hạn `expiryDate < today`. | `WarehouseStockService.java:101-103`, `InventoryQueryServiceImpl.java:150-152`, `V2:29-36` |
| **Tồn đủ điều kiện xuất trả NCC** | `rtvEligibleQty` (`OutboundStockResponse`) | Lượng tồn chưa giữ chỗ nằm trên ô **đang hoạt động** nhưng thuộc `ZONE_QUA` hoặc lô không phải `ACTIVE`/đã hết hạn — dùng riêng cho phiếu xuất trả `RTV-*`. | `WarehouseStockService.java:104-106`, `OutboundService.java:234` |
| **Tồn đang chờ cất kệ (Staging)** | `InboundOrderItem.getRemainingQty()` | Lượng hàng đạt kiểm định QC tại khu vực tiếp nhận chưa được đưa vào ô kệ (`wms_inventory` **chưa** ghi nhận lượng này). | `InboundOrderItem.java:60-62` |
| **Tồn cách ly** | *(Không có cột riêng)* | Biểu diễn động qua các bản ghi `wms_inventory` đặt tại ô có `zone_code` chứa `QUA` hoặc có `wms_product_batch.status != 'ACTIVE'`. | `StorageConditionUtil.java:19-21`, `V3:139-143` |

### 1.2. Các công thức tính toán thực tế

1. **Tồn khả dụng mức Entity thô** (`Inventory.getAvailableQty()`, `Inventory.java:48-50` — chỉ dùng sau khi đã lọc điều kiện ô/lô ở Service):
   $$\text{rawAvailable} = \text{onHandQty} - \text{reservedQty}$$
2. **Tồn khả dụng và không khả dụng từng dòng tồn kho (`InventoryQueryServiceImpl.getAllBalances`, `L145-157`, khớp với SQL View `v_stock_summary` `V2:29-44`):**
   - Đặt điều kiện thương mại hợp lệ:
     $$\text{eligible} \iff (\text{loc.isActive} = \text{true}) \land (\text{QUA} \notin \text{upper}(\text{loc.zoneCode})) \land (\text{batch.status} = \text{'ACTIVE'}) \land (\text{batch.expiryDate} = \text{null} \lor \text{batch.expiryDate} \ge \text{today})$$
   - Nếu $\text{eligible}$:
     $$\text{availableQty} = \max(0,\; \text{onHandQty} - \text{reservedQty}), \qquad \text{unavailableQty} = 0$$
   - Ngược lại:
     $$\text{availableQty} = 0, \qquad \text{unavailableQty} = \text{onHandQty}$$
3. **Tổng hợp tồn kho mức Sản phẩm × Kho (`WarehouseStockService.getClosingBalances`, `L96-108`):**
   Với mỗi bản ghi `inv` thuộc `(productId, warehouseId)`:
   - $\text{totalOnHand} \mathrel{+}= \text{onHand}$
   - Nếu $\text{eligible}$: $\text{totalReserved} \mathrel{+}= \text{reserved}$; $\text{totalAvailable} \mathrel{+}= \max(0, \text{onHand} - \text{reserved})$
   - Ngược lại: $\text{totalUnavailable} \mathrel{+}= \text{onHand}$; và nếu $\text{loc.isActive} \land (\text{isQuarantineZone} \lor \neg\text{isBatchEligible})$ thì:
     $$\text{rtvEligibleQty} \mathrel{+}= \max(0,\; \text{onHand} - \text{reserved})$$
   *(Chú ý: nhánh bất hợp lệ ở `WarehouseStockService` không cộng `reserved` vào `totalReserved` — xem chi tiết sai lệch ở `10_LIMITATIONS_AND_PROJECT_STATUS.md`.)*
4. **Số lượng chờ Putaway tại Staging (`InboundOrderItem.java:60-62`):**
   $$\text{remainingQty} = \text{receivedQty} - \text{rejectedQty} - \text{stockedQty}$$
5. **Giới hạn nhận vượt dung sai trên PO (`InboundService.java:247-253` & `V1:354`):**
   $$\text{netAccepted} = \text{totalReceived} - \text{totalRejected} \le \text{expectedQty} \times \left(1 + \frac{\text{overDeliveryTolerancePct}}{100.0}\right)$$
   *(Mặc định `overDeliveryTolerancePct = 10.00%`.)*
6. **Tải trọng hiện tại của ô kệ (`InboundService.java:425-433`, `StockTransferService.java:119-128`):**
   $$\text{currentWeightKg} = \sum_{\text{inv} \in \text{loc}} (\text{inv.onHandQty} \times \text{productWeightKg}), \qquad \text{currentWeightKg} + \text{qty} \times \text{weightKg} \le \text{loc.maxWeightKg}$$
7. **Tồn trước giao dịch trên Sổ cái (`InventoryQueryServiceImpl.java:295`):**
   $$\text{balanceBefore} = \text{balanceAfter} - \text{qtyChange}$$

---

## 2. Cơ chế tăng / giảm tồn, Giữ chỗ & Giải phóng tồn kho

### 2.1. Bảng tác động lên `wms_inventory` và `wms_stock_ledger`

| Thao tác nghiệp vụ | Hàm xử lý | Thay đổi `on_hand_qty` | Thay đổi `reserved_qty` | Bút toán `wms_stock_ledger` |
|---|---|---:|---:|---|
| Tiếp nhận & QC PO | `InboundService.receiveInboundOrder` | `0` | `0` | Không ghi |
| Cất hàng Putaway | `InboundService.executePutaway` | `+qty` | `0` | `INBOUND` (`+qty`) |
| Tạo đơn SO / RTV | `OutboundService.createOutboundOrder` | `0` | `0` | Không ghi |
| Phân bổ giữ chỗ FEFO/FIFO | `OutboundService.allocateOutboundOrderFefo` | `0` | `+allocatedQty` | Không ghi (ghi `wms_stock_reservation`) |
| Lấy hàng đủ / Short-pick | `OutboundService.confirmPicking` | `0` | `- (allocated - picked)` | Không ghi |
| Xuất kho Dispatch | `OutboundService.dispatchOutboundOrder` | `-deduct` | `-deduct` | `OUTBOUND` (`-deduct`) |
| Hủy đơn `ALLOCATED`/`PICKING` | `OutboundService.cancelOutboundOrder` | `0` | `-allocatedQty` | Không ghi |
| Giữ chỗ / Giải phóng thủ công | `InventoryLockService.reserveStock` / `releaseManualStock` | `0` | `+qty` / `-qty` | Không ghi |
| Điều chuyển nội bộ | `StockTransferService.executeTransfer` | Nguồn `-qty`, Đích `+qty` | `0` | 2 dòng `TRANSFER` (`-qty`, `+qty`) |
| Duyệt cân đối kiểm kê | `InventoryAuditServiceImpl.reconcileAudit` | `= countedQty` (`+diff`) | `0` (cấm `< reserved`) | `ADJUSTMENT` (`counted - system`) |

### 2.2. Bảo vệ phần giữ chỗ của đơn hàng khi giải phóng thủ công (`InventoryLockService.releaseManualStock`, `L134-169`)
- Tính tổng lượng đang giữ gắn với đơn xuất thật: `orderBoundReserved = sum(StockReservation.reservedQty where status = 'RESERVED')` trên cặp `(productId, locationId, batchId)`.
- Lượng tối đa được phép giải phóng thủ công: `manualReleasable = max(0, inv.reservedQty - orderBoundReserved)`.
- Nếu `releaseQty > manualReleasable`, ném `BusinessException(BAD_REQUEST)`, ngăn nhân viên giải phóng nhầm hàng đã khóa cho đơn `SO-*`.

---

## 3. Thuật toán lựa chọn lô (FEFO / FIFO) và Quy tắc loại trừ

- **Lựa chọn chiến lược theo sản phẩm (`Product.outboundStrategy`, mặc định `"FEFO"`):**
  - **Chiến lược `FEFO`** (`ProductBatchRepository.findActiveBatchesOrderByExpiryAsc`, `L20-24`):
    Lọc `status = 'ACTIVE' AND (expiryDate IS NULL OR expiryDate >= :today)`, sắp xếp **`expiryDate ASC NULLS LAST, createdAt ASC, id ASC`**.
  - **Chiến lược `FIFO`** (`ProductBatchRepository.findActiveBatchesOrderByFifoAsc`, `L29-33`):
    Lọc `status = 'ACTIVE' AND (expiryDate IS NULL OR expiryDate >= :today)`, sắp xếp **`manufactureDate ASC NULLS LAST, createdAt ASC, id ASC`**.
- **Điều kiện loại trừ trong xuất thương mại (`SO`):**
  1. Ô kệ ngưng hoạt động (`loc.isActive != true`) hoặc thuộc khác `warehouseId`.
  2. Ô kệ thuộc khu cách ly (`loc.zoneCode.toUpperCase().contains("QUA")`).
  3. Lô có `status != "ACTIVE"` (`QUARANTINE`, `RECALLED`, `EXPIRED`) hoặc `expiryDate < LocalDate.now()`.
- **Ngoại lệ cho Xuất trả NCC (`RTV-*`):** Lấy danh sách toàn bộ lô theo `expiryDate ASC`, mở khóa lọc `ZONE_QUA` (`allowQuarantineZone = true`), và **chỉ lấy** các dòng có `(batch.status != 'ACTIVE' || batch.expiryDate < today || isQuarantineLocation(loc))`.

---

## 4. Kiểm soát bất biến vận hành và Đồng thời (Concurrency Control)

| Rủi ro nghiệp vụ | Cơ chế kiểm soát thực tế | Bằng chứng mã nguồn |
|---|---|---|
| **Tranh chấp giữ tồn đồng thời** | Khóa bi quan `SELECT ... FOR UPDATE` (`LockModeType.PESSIMISTIC_WRITE`) trên `wms_inventory` tại `InventoryLockService.reserveStock`, `OutboundService.performFefoAllocation`, `dispatchOutboundOrder`, `StockTransferService`, `InboundService`, `InventoryAuditServiceImpl` + `@Version` trên `Inventory`. | `InventoryRepository.findByProductLocationAndBatchForUpdate`, `InventoryLockingTest` (20 luồng) |
| **Tồn kho âm / Giữ chỗ vượt tồn** | Kiểm tra `available >= qty` dưới khóa bi quan; DB check constraint `chk_inventory_qty CHECK (on_hand_qty >= reserved_qty AND reserved_qty >= 0)`. | `InventoryLockService.java:91-96`, `V1__init_schema.sql:271` |
| **Deadlock khi điều chuyển 2 vị trí** | Khóa 2 `Location` và 2 dòng `Inventory` theo **thứ tự `locationId` tăng dần** (`Math.min` -> `Math.max`). | `StockTransferService.java:60-67, 139-157` |
| **Thao tác cất hàng trùng lặp (Double Putaway)** | Truyền `expectedStockedQty` từ client và đối chiếu nghiêm ngặt `expectedStockedQty == targetItem.stockedQty` dưới khóa bi quan PO -> trả `409 CONCURRENCY_CONFLICT`. | `InboundService.java:397-399`, `WarehouseLifecycleTest` |
| **Trôi tồn trong lúc kiểm kê (Snapshot Drift)** | Khi duyệt kiểm kê có chênh lệch, đối chiếu lại `inv.onHandQty == item.systemQty` dưới khóa bi quan -> trả `409 CONCURRENCY_CONFLICT` nếu có giao dịch chen ngang; kiểm tra `after >= inv.reservedQty`. | `InventoryAuditServiceImpl.java:555-566` |
| **Nhập vượt dung sai** | Kiểm tra `(received - rejected) <= expected * (1 + tol/100)` ở cả Service và DB check `chk_inbound_item_over_delivery`. | `InboundService.java:247-253`, `V1__init_schema.sql:354` |
| **Sửa / Xóa lịch sử tồn kho** | `@Immutable`, `@PreUpdate`/`@PreRemove` trên `StockLedger` + Trigger MySQL `trg_ledger_no_update`, `trg_ledger_no_delete`. | `StockLedger.java:11,53-61`, `V2:89-99` |
| **Đặt hàng lạnh/bảo mật sai phân khu** | `StorageConditionUtil.validateBinCompatibility`: `COOL`/`COLD` chỉ vào `ZONE_B`; `SECURE` chỉ vào `ZONE_C`; thương mại cấm `ZONE_QUA`. | `StorageConditionUtil.java:34-60` |

---

## 5. Giả mã tổng hợp các thuật toán lõi (Pseudocode)

```text
// 1. Giữ chỗ tồn kho có khóa bi quan (InventoryLockService.reserveStock)
function reserveStock(productId, locationId, batchId, qty, allowRtv):
  assert qty > 0
  loc = findLocation(locationId)
  assert loc.isActive == true
  if not allowRtv:
    assert not isQuarantineZone(loc.zoneCode)
    batch = findBatch(batchId)
    assert batch.status == "ACTIVE" and (batch.expiryDate == null or batch.expiryDate >= today)

  inv = findByProductLocationAndBatchForUpdate(productId, locationId, batchId) // SELECT ... FOR UPDATE
  avail = inv.onHandQty - inv.reservedQty
  if avail < qty: throw INSUFFICIENT_STOCK
  inv.reservedQty += qty
  saveAndFlush(inv)

// 2. Phân bổ xuất kho FEFO / FIFO (OutboundService.performFefoAllocation)
function performFefoAllocation(order):
  isRtv = order.orderCode startsWithIgnoreCase "RTV-"
  for item in order.items:
    releaseOldAllocationsAndReservations(item)
    batches = getOrderedBatches(item.productId, isRtv) // FEFO or FIFO
    remaining = item.requestedQty
    for batch in batches while remaining > 0:
      for inv in findInventories(item.productId, batch.id) while remaining > 0:
        if not validBinForOrder(inv, order.warehouseId, isRtv, batch): continue
        lockedInv = lockInventory(inv)
        avail = lockedInv.onHandQty - lockedInv.reservedQty
        if avail <= 0: continue
        toTake = min(avail, remaining)
        reserveStock(item.productId, inv.locationId, batch.id, toTake, allowRtv=isRtv)
        create PickAllocation(ALLOCATED, toTake) & StockReservation(RESERVED, toTake, +24h)
        remaining -= toTake
    if remaining > 0: throw INSUFFICIENT_STOCK // Rollback toàn bộ @Transactional
```

