# TÀI LIỆU ĐẶC TẢ LUỒNG DỮ LIỆU & QUY TẮC BẤT BIẾN NGHIỆP VỤ (SMART WMS)

> **Hệ thống:** Hệ Thống Quản Lý Kho Hàng Thông Minh (**Modular Monolith** trên Spring Boot 3.5.0 & React 18)  
> **Mục tiêu:** Đặc tả chuẩn xác luồng dữ liệu thực tế đang vận hành, các quy tắc bất biến kỹ thuật (Invariants), máy trạng thái đơn từ (State Machine) và phân định rõ phạm vi đã triển khai so với phần dự kiến mở rộng.

---

## MỤC LỤC
1. [SƠ ĐỒ KIẾN TRÚC LUỒNG DỮ LIỆU ĐANG VẬN HÀNH](#1-sơ-đồ-kiến-trúc-luồng-dữ-liệu-đang-vận-hành)
2. [CHI TIẾT LUỒNG DỮ LIỆU TỪNG CHẶNG (DATA FLOW PIPELINE)](#2-chi-tiết-luồng-dữ-liệu-từng-chặng-data-flow-pipeline)
   - [2.1. Dòng Nhập Kho & Cất Kệ (Inbound QC & Put-away)](#21-dòng-nhập-kho--cất-kệ-inbound-qc--put-away)
   - [2.2. Lõi Tồn Kho & Các Nghiệp Vụ Song Song](#22-lõi-tồn-kho--các-nghiệp-vụ-song-song)
   - [2.3. Dòng Xuất Kho FEFO & Xuất Trả Nhà Cung Cấp (Outbound & RTV)](#23-dòng-xuất-kho-fefo--xuất-trả-nhà-cung-cấp-outbound--rtv)
   - [2.4. Phân Hệ Quản Trị, Báo Cáo Bất Đồng Bộ & Kora AI](#24-phân-hệ-quản-trị-báo-cáo-bất-đồng-bộ--kora-ai)
3. [6 NGUYÊN TẮC CỐT TỬ & BẤT BIẾN KỸ THUẬT (CRITICAL INVARIANTS)](#3-6-nguyên-tắc-cốt-tử--bất-biến-kỹ-thuật-critical-invariants)
4. [BẢN ĐỒ STATE MACHINE (MÁY TRẠNG THÁI THỰC TẾ)](#4-bản-đồ-state-machine-máy-trạng-thái-thực-tế)
5. [PHÂN ĐỊNH TRẠNG THÁI TRIỂN KHAI & HƯỚNG PHÁT TRIỂN](#5-phân-định-trạng-thái-triển-khai--hướng-phát-triển)

---

## 1. SƠ ĐỒ KIẾN TRÚC LUỒNG DỮ LIỆU ĐANG VẬN HÀNH

```mermaid
flowchart TD
    subgraph INBOUND ["1. DÒNG NHẬP KHO (INBOUND & PUTAWAY)"]
        SUP["🏢 wms_supplier<br/>(Nhà cung cấp & Ngành hàng)"] --> INB["📋 wms_inbound_order<br/>(Đơn nhập PO + chi tiết item)"]
        INB --> RCV["📦 Receive & QC Gate<br/>(Kiểm đếm, tách hàng lỗi, tạo Batch)"]
        RCV --> PUT["🎯 Putaway Engine<br/>(Gợi ý Zone A/B/C, tầng S01, maxWeightKg)"]
    end

    subgraph CORE ["2. LÕI TỒN KHO & NGHIỆP VỤ SONG SONG"]
        INV["📊 wms_inventory<br/>(on_hand_qty, reserved_qty)"]
        LEDGER["📒 wms_stock_ledger<br/>(Sổ cái bất biến Append-Only)"]
        TRF["🔄 wms_stock_transfer<br/>(Điều chuyển nội bộ & ZONE_QUA)"]
        AUDIT["🔍 wms_inventory_audit<br/>(Kiểm kê mù 2 vòng & SoD)"]
        FEFO["⏳ wms_product_batch<br/>(ACTIVE / QUARANTINE / EXPIRED)"]
        ADJ["⚖️ wms_stock_adjustment<br/>(Cân chỉnh tồn kho ADJ-AUD-*)"]

        INV --- LEDGER
        INV --- TRF
        INV --- AUDIT
        INV --- FEFO
        INV --- ADJ
    end

    subgraph OUTBOUND ["3. DÒNG XUẤT KHO (OUTBOUND FEFO & RTV)"]
        OUTB["📑 wms_outbound_order<br/>(Đơn xuất SO-* hoặc trả NCC RTV-*)"] --> RES["🔒 wms_stock_reservation<br/>(Pessimistic Lock + Giữ chỗ)"]
        RES --> PICK["🛒 wms_pick_allocation<br/>(Lộ trình nhặt FEFO & 2D)"]
        PICK --> DISP["🚚 Dispatch<br/>(Trừ on_hand, giải phóng reserved, ghi Sổ cái)"]
    end

    subgraph GOV ["4. QUẢN TRỊ, THÔNG BÁO & SMARTQUERY"]
        RBAC["👥 RBAC & Kho<br/>(User - Role - Permission - Warehouse)"]
        AUDIT_TRAIL["🛡️ wms_audit_log & UserSession<br/>(Truy vết & FIFO 2 thiết bị)"]
        RPT["📬 RabbitMQ Reporting<br/>(wms.report.task.queue + ReportJob)"]
        KORA["🤖 Kora AI (SmartQuery)<br/>(Diagnostic Tools + JSqlParser AST)"]
    end

    PUT --> INV
    INV --> RES
    DISP --> LEDGER
```

---

## 2. CHI TIẾT LUỒNG DỮ LIỆU TỪNG CHẶNG (DATA FLOW PIPELINE)

### 2.1. Dòng Nhập Kho & Cất Kệ (Inbound QC & Put-away)

```text
Supplier ──► wms_inbound_order (PO) ──► Receive & QC (Batch) ──► Put-away ──► wms_inventory ──► wms_stock_ledger
```

1. **Nhà cung cấp & Ngành hàng cung ứng (`wms_supplier`, `wms_supplier_category`, `wms_product`):**
   - Mỗi nhà cung cấp có mã duy nhất (`SUP-*`) và liên kết danh mục ngành hàng được phép cung ứng qua bảng trung gian `wms_supplier_category`.
   - Sản phẩm (`wms_product`) gắn trực tiếp `supplier_id`, `category_id`, điều kiện bảo quản (`storage_condition`: `AMBIENT`, `COOL`, `COLD`, `SECURE`) và ngưỡng tồn kho.
2. **Khởi tạo Đơn nhập (`wms_inbound_order`, `wms_inbound_order_item`):**
   - Trưởng kho (`ROLE_WAREHOUSE_MANAGER`) hoặc Quản trị viên (`ROLE_ADMIN`) tạo đơn PO với trạng thái `PENDING`.
   - Mỗi dòng đơn lưu `product_id`, `expected_qty`, `received_qty`, `rejected_qty`, `stocked_qty`, `unit_price`.
3. **Tiếp nhận hàng & Kiểm định QC (`InboundService.receiveInboundOrder`):**
   - Thủ kho thực hiện kiểm nhận tại cổng Staging, ghi nhận `received_qty` (tổng số lượng kiểm nhận `>= rejected_qty`) và `rejected_qty` (hàng lỗi); số lượng đạt QC thực tế là `netAccepted = received_qty - rejected_qty`.
   - Hệ thống kiểm tra dung sai vượt giao tối đa **+10%** trên `netAccepted` (phần đạt chuẩn cộng dồn) và **từ chối lô đã hết hạn** (`expiryDate < LocalDate.now()`).
   - Nếu sản phẩm quản lý lô (`is_batch_managed`), hệ thống tạo hoặc ánh xạ bản ghi `wms_product_batch` (`batch_number`, `manufacture_date`, `expiry_date`, `status = 'ACTIVE'`).
   - Nếu toàn bộ hàng bị từ chối (`received_qty > 0`, `rejected_qty == received_qty`, tức `netAccepted = 0`), đơn chuyển thẳng sang `CLOSED_NO_STOCK` và không sinh tồn kho khả dụng.
4. **Cất kệ Put-away (`InboundService.suggestOptimalPutAwayLocation` & `executePutaway`):**
   - Quy tắc ánh xạ phân khu (`StorageConditionUtil`):
     - `AMBIENT` → `ZONE_A` (Kho khô)
     - `COOL` / `COLD` → `ZONE_B` (Kho mát/lạnh `2°C - 8°C`)
     - `SECURE` → `ZONE_C` (Khu an ninh cao)
     - Hàng thương mại đạt QC **bị cấm** cất vào `ZONE_QUA` (Khu cách ly).
   - Kiểm tra tải trọng khả dụng của ô đích (`location.max_weight_kg >= currentWeight + itemWeight`). Hàng nặng (`> 100kg` theo trọng lượng đơn vị/kiện cấu hình) ưu tiên gợi ý tầng trệt (`S01`).
   - Khi hoàn tất hoặc cất từng phần, hệ thống kiểm tra khóa lạc quan bằng `expectedStockedQty` (trả `409 CONCURRENCY_CONFLICT` nếu bị cất trùng), cộng `wms_inventory.on_hand_qty` và ghi `wms_stock_ledger` (`transaction_type = 'INBOUND'`). Đơn chuyển sang `PARTIALLY_STOCKED` hoặc `STOCKED`; Trưởng kho có thể chốt thiếu sang `SHORT_CLOSED` khi khu đệm Staging đã trống.

---

### 2.2. Lõi Tồn Kho & Các Nghiệp Vụ Song Song

#### A. Bộ 3 chỉ số tồn kho (`wms_inventory`)
- `on_hand_qty`: Tồn kho vật lý thực tế trong ô kệ.
- `reserved_qty`: Số lượng đang bị giữ chỗ (bởi đơn xuất `ALLOCATED`/`PICKING` hoặc giữ chỗ thủ công).
- `available_qty`: Tồn kho khả dụng = `on_hand_qty - reserved_qty`, được tính trong Java Entity và View `v_stock_summary` (loại trừ `ZONE_QUA` và lô không `ACTIVE`/đã hết hạn).
- **Ràng buộc MySQL 8.0 thực tế (`V1__init_schema.sql`):**
  ```sql
  CONSTRAINT chk_inventory_qty CHECK (((on_hand_qty >= reserved_qty) and (reserved_qty >= 0)))
  ```

#### B. Sổ cái thẻ kho bất biến (`wms_stock_ledger`)
- Mọi biến động tăng/giảm tồn kho (`INBOUND`, `OUTBOUND`, `TRANSFER`, `ADJUSTMENT`) đều ghi bút toán mới vào `wms_stock_ledger` kèm `balance_after` và `unit` thực của sản phẩm.
- Hai Trigger MySQL trong `V2__views_triggers_and_security.sql` là `trg_ledger_no_update` và `trg_ledger_no_delete` chặn 100% thao tác `UPDATE` và `DELETE` (`SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Stock ledger is append-only'`).

#### C. Điều chuyển nội bộ & Cách ly (`wms_stock_transfer`, `StockTransferService`)
- Cho phép chuyển hàng giữa hai ô thuộc **cùng một chi nhánh kho** (kiểm tra ở tầng Service `StockTransferService` và khóa theo thứ tự `location_id` tăng dần).
- Chặn chuyển vào ô bảo trì (`is_active = false`), chặn vượt tải trọng `max_weight_kg` của ô đích, và bắt buộc lô `QUARANTINE`/`EXPIRED` chỉ được chuyển vào `ZONE_QUA` (ngược lại hàng `ACTIVE` thương mại không được chuyển vào `ZONE_QUA` nếu chưa cách ly lô).
- Ghi nhận 2 bút toán đối ứng (`-qty` tại ô nguồn, `+qty` tại ô đích) trong `wms_stock_ledger`.

#### D. Kiểm kê mù 2 vòng & Phân tách nhiệm vụ SoD (`wms_inventory_audit`, `wms_inventory_audit_item`, `wms_stock_adjustment`)
- **Khởi tạo (`IN_PROGRESS`):** Chốt snapshot `system_qty` tại thời điểm tạo phiếu. Chỉ mục `fk_audit_item_inventory` là `KEY` (không phải Foreign Key cứng) để hỗ trợ ghi nhận hàng phát sinh ngoài sổ sách (`Unexpected Stock`).
- **Kiểm kê mù (Blind Count):** API ẩn hoàn toàn `system_qty`, `difference_qty` và `discrepancies_count` đối với `ROLE_OPERATOR` cho đến khi phiếu đạt trạng thái `APPROVED`.
- **Đếm lại Vòng 2 (`recount`):** Khi phát hiện chênh lệch lớn hoặc cần xác minh, hệ thống yêu cầu đếm lại bởi nhân sự **khác với người đã đếm Vòng 1**.
- **Phê duyệt & Cân đối SoD (`reconcile`):** Người tạo phiếu, người đếm Vòng 1 và người đếm lại Vòng 2 **bị chặn tự phê duyệt cân đối**. Khi Trưởng kho/Admin độc lập phê duyệt (`APPROVED`), hệ thống tạo chứng từ `wms_stock_adjustment` (`ADJ-AUD-...`), gán `on_hand_qty = counted_qty` và ghi bút toán `ADJUSTMENT` vào `wms_stock_ledger`.

#### E. Quản lý lô & Hạn dùng FEFO (`wms_product_batch`)
- Trạng thái lô: `ACTIVE`, `QUARANTINE`, `EXPIRED`, `RECALLED`.
- Chỉ mục composite `idx_batch_fefo_active (product_id, expiry_date, status)` trên MySQL 8.0 tối ưu truy vấn cấp phát theo hạn dùng sớm nhất (`FEFO`).

---

### 2.3. Dòng Xuất Kho FEFO & Xuất Trả Nhà Cung Cấp (Outbound & RTV)

```text
wms_outbound_order (SO / RTV) ──► allocateOutboundOrderFefo (Lock & Reservation) ──► confirmPicking (PICKING) ──► dispatchOutboundOrder ──► wms_stock_ledger
```

1. **Tạo đơn xuất (`wms_outbound_order`, `wms_outbound_order_item`):**
   - Hỗ trợ 2 loại đơn: xuất bán/giao khách (`SO-*`, đối tác `CUST-*`) và xuất trả nhà cung cấp (`RTV-*`, đối tác `SUP-*`), khởi tạo ở trạng thái `PENDING`.
2. **Cấp phát FEFO & Giữ chỗ (`OutboundService.allocateOutboundOrderFefo`):**
   - Dùng `@Lock(LockModeType.PESSIMISTIC_WRITE)` (`SELECT ... FOR UPDATE`) trên `wms_inventory` để chống bán lố (Overselling).
   - Đơn `SO-*` chỉ lấy từ lô `ACTIVE` chưa hết hạn tại các phân khu thương mại (loại trừ `ZONE_QUA`), sắp xếp theo **`expiry_date ASC`** (`idx_batch_fefo_active`). Đơn `RTV-*` cho phép lấy từ lô `QUARANTINE`/`EXPIRED` (kể cả tại `ZONE_QUA`) để trả về nhà cung cấp.
   - Sinh bản ghi `wms_stock_reservation` (`status = 'RESERVED'`) và `wms_pick_allocation` (`status = 'ALLOCATED'`), tăng `wms_inventory.reserved_qty`, chuyển đơn sang `ALLOCATED`.
3. **Tối ưu Lộ trình Nhặt hàng 2D & Xác nhận Lấy hàng (`warehouseRoutingEngine.ts`, `OutboundService.confirmPicking` — `PICKING`):**
   - **Tối ưu lộ trình (Picking Path Optimization — tách biệt với bước cấp phát FEFO):** Từ danh sách ô kệ đã cấp phát, Frontend mô hình hóa sơ đồ kho thành đồ thị lưới trực giao (hành lang chính `Y=450`, hành lang trên `Y=55`, các dãy `A01, A02, B01, B02`) và tính lộ trình di chuyển bằng **Dijkstra Shortest Path** (`calculateDijkstraShortestRoute`) hoặc **S-Shape Heuristic** (`calculateSShapeHeuristicRoute`).
   - Thủ kho thực hiện lấy hàng và xác nhận (hỗ trợ lấy thiếu `Short-Pick`: `pickedQty <= allocatedQty`).
   - Nếu hủy đơn khi đang `ALLOCATED` hoặc `PICKING` (`cancelOutboundOrder`), hệ thống giải phóng toàn bộ `reserved_qty` về `available_qty` và ghi cảnh báo `PUTBACK` nếu hàng đã rời kệ.
4. **Xuất kho (`OutboundService.dispatchOutboundOrder` — `DISPATCHED`):**
   - Trừ `on_hand_qty` và `reserved_qty` theo số lượng thực xuất, chuyển `wms_stock_reservation` sang `RELEASED`, `wms_pick_allocation` sang `PICKED`, `wms_outbound_order_item` sang `SHIPPED`, `wms_outbound_order` sang `DISPATCHED` và ghi bút toán `OUTBOUND` vào `wms_stock_ledger`.

---

### 2.4. Phân Hệ Quản Trị, Báo Cáo Bất Đồng Bộ & Kora AI

1. **Quản trị RBAC, Cô lập Kho & Phiên đăng nhập:**
   - Phân quyền động nhiều-nhiều qua `wms_user_role` và `wms_role_permission`, kết hợp cô lập phạm vi kho qua `wms_user_warehouse_access` (`WarehouseAccessService`) và ẩn giá vốn/giá bán (`PRICE_VIEW`) với Thủ kho.
   - Nhật ký an ninh (`wms_audit_log`) và quản lý phiên (`wms_user_session`) giới hạn tối đa **2 thiết bị đồng thời theo FIFO**, khóa Brute-Force lũy tiến trên Redis.
2. **Báo cáo Excel bất đồng bộ (`ReportJobController`, `ReportTaskProducer`, `ReportTaskConsumer`, `ExcelStreamingWorker`):**
   - Tạo bản ghi `wms_report_job` (`QUEUED`, lưu `report_month`, `warehouse_id`, `created_by`), đẩy `ReportTaskMessage` (kèm cờ `includePrices`) vào RabbitMQ (`wms.report.task.queue`). Có cơ chế fallback đồng bộ nếu broker chưa bật (`auto-startup=false`).
   - `ReportTaskConsumer` gọi `ExcelStreamingWorker` (`SXSSFWorkbook`) sinh file tạm kiểm tra thành công, cập nhật `COMPLETED` rồi xóa tệp tạm trong `finally`. Khi người dùng tải qua `GET /reports/jobs/{id}/download`, hệ thống kiểm tra quyền sở hữu và sinh lại file Excel on-the-fly (`ByteArrayResource`).
3. **Thông báo thời gian thực SSE (`NotificationController`, `NotificationService`):**
   - Duy trì kết nối SSE `/notifications/stream`, lọc thông báo `blindProtected = true` khỏi `ROLE_OPERATOR` và cô lập theo `warehouseId`.
4. **Trợ lý Kora AI (`SmartQueryController`, `AiChatService`, `GeminiDiagnosticService`, `SqlAstSanitizer`):**
   - Nhánh Function Calling (`WmsDiagnosticTools`) thực thi 4 công cụ Read-Only; nhánh Text-to-SQL qua `SqlAstSanitizer` (`JSqlParser 4.9`) chỉ cho phép `SELECT` từ `v_stock_summary` và `v_expiring_batches`, tự động tiêm `warehouse_code` vào cả CTE/subquery và ép `LIMIT` (mặc định `50`, tối đa `100`).

---

## 3. 6 NGUYÊN TẮC CỐT TỬ & BẤT BIẾN KỸ THUẬT (CRITICAL INVARIANTS)

### Nguyên tắc 1: Thứ tự cập nhật Tồn kho & Sổ cái (Ledger Protocol)
1. Cập nhật `wms_inventory` (`on_hand_qty`, `reserved_qty`) trong transaction trước.
2. Chèn bút toán mới vào `wms_stock_ledger` với `balance_after` khớp số dư `on_hand_qty` sau cập nhật và đúng `unit` của sản phẩm.

### Nguyên tắc 2: Khóa bi quan & Thứ tự khóa chống Deadlock
- Mọi thao tác giữ hàng/trừ hàng (`InventoryLockService`, `OutboundService`) phải dùng `SELECT ... FOR UPDATE` (`PESSIMISTIC_WRITE`) trên `wms_inventory`.
- Khi điều chuyển giữa hai ô kệ (`StockTransferService`), luôn khóa theo thứ tự **`location_id` tăng dần** (`Math.min(fromId, toId)` trước, `Math.max(fromId, toId)` sau) để triệt tiêu nguy cơ Deadlock vòng tròn.

### Nguyên tắc 3: Tính bất biến của Sổ cái (`Append-Only`)
- Không thực hiện `UPDATE` hoặc `DELETE` trên `wms_stock_ledger` (bị chặn bởi Trigger `trg_ledger_no_update` và `trg_ledger_no_delete`). Mọi sai lệch đều xử lý bằng bút toán bù trừ `ADJUSTMENT` mới.

### Nguyên tắc 4: Cô lập phạm vi Kho & Bảo vệ Khu Cách Ly (`ZONE_QUA`)
- Mọi lệnh nhập, xuất, chuyển kho, kiểm kê và báo cáo/AI đều phải kiểm tra `WarehouseAccessService` để chặn truy cập chéo kho trái phép.
- Hàng thương mại không được cất vào `ZONE_QUA`; hàng trong `ZONE_QUA` bị loại khỏi `available_qty` thương mại và chỉ xuất qua luồng `RTV-*`.

### Nguyên tắc 5: Toàn vẹn phân bổ & Phân tách nhiệm vụ (SoD)
- `wms_pick_allocation` liên kết chặt 3 chiều (`outbound_order_item`, `product_batch`, `wms_inventory`) cùng `product_id`.
- Kiểm kê mù (`Blind Count`) ẩn tồn hệ thống với Thủ kho, tách riêng người đếm Vòng 1 vs Vòng 2, và chặn người tạo/đếm tự phê duyệt cân đối.

### Nguyên tắc 6: Chuẩn xác khi thuyết minh kỹ thuật
- Thuật toán FEFO dùng composite index `idx_batch_fefo_active (product_id, expiry_date, status)` trên MySQL 8.0 InnoDB (không mô tả nhầm thành Partial Index hay cú pháp `TIMESTAMPTZ` của PostgreSQL).

---

## 4. BẢN ĐỒ STATE MACHINE (MÁY TRẠNG THÁI THỰC TẾ)

### 4.1. Inbound Order (`wms_inbound_order.status`)
```mermaid
stateDiagram-v2
    [*] --> PENDING: Khởi tạo PO
    PENDING --> RECEIVED: Kiểm nhận QC đạt 1 phần / toàn bộ
    PENDING --> CLOSED_NO_STOCK: Từ chối QC 100% (rejectedQty == receivedQty > 0)
    PENDING --> CANCELLED: Hủy đơn trước khi nhận
    RECEIVED --> PARTIALLY_STOCKED: Cất kệ một phần từ Staging
    RECEIVED --> STOCKED: Cất kệ đủ toàn bộ hàng đạt QC
    PARTIALLY_STOCKED --> RECEIVED: Nhận bổ sung đợt giao tiếp theo
    PARTIALLY_STOCKED --> STOCKED: Cất kệ hết phần còn lại
    PARTIALLY_STOCKED --> SHORT_CLOSED: Chốt thiếu (khi Staging = 0)
```

### 4.2. Outbound Order (`wms_outbound_order.status`)
```mermaid
stateDiagram-v2
    [*] --> PENDING: Tạo đơn SO-* hoặc RTV-*
    PENDING --> ALLOCATED: Cấp phát FEFO & Giữ chỗ (Pessimistic Lock)
    PENDING --> CANCELLED: Hủy đơn chờ
    ALLOCATED --> PICKING: Thủ kho xác nhận lấy hàng (đủ hoặc Short-Pick)
    ALLOCATED --> CANCELLED: Hủy đơn & giải phóng reserved_qty
    PICKING --> DISPATCHED: Xuất kho thực tế, trừ tồn & ghi Sổ cái
    PICKING --> CANCELLED: Hủy khi đang lấy (cảnh báo PUTBACK + giải phóng reserved_qty)
```

### 4.3. Inventory Audit (`wms_inventory_audit.status`)
```mermaid
stateDiagram-v2
    [*] --> IN_PROGRESS: Khởi tạo phiếu & chốt snapshot system_qty
    IN_PROGRESS --> COMPLETED: Hoàn tất ghi nhận đếm mù (Vòng 1)
    COMPLETED --> COMPLETED: Đếm lại Vòng 2 (khác người đếm Vòng 1)
    COMPLETED --> APPROVED: Trưởng kho/Admin độc lập phê duyệt & cân đối SoD
    COMPLETED --> CANCELLED: Hủy phiếu khi chưa phê duyệt
    IN_PROGRESS --> CANCELLED: Hủy phiếu kiểm kê
```

---

## 5. PHÂN ĐỊNH TRẠNG THÁI TRIỂN KHAI & HƯỚNG PHÁT TRIỂN

- **Đã triển khai hoàn chỉnh:** Toàn bộ luồng Inbound QC/Put-away, Outbound FEFO/Short-Pick/RTV, Stock Transfer, Blind Count 2 vòng + SoD, Immutable Stock Ledger (`trg_ledger_no_update`, `trg_ledger_no_delete`), RabbitMQ Reporting (`wms.report.task.queue`), SSE Notifications và Kora AI (`WmsDiagnosticTools` + `SqlAstSanitizer`).
- **Chưa triển khai hoàn thiện (mới có hạ tầng/schema dự phòng):**
  - `wms_outbox_event` mới tạo bảng và Entity dự phòng, chưa có Outbox Scheduler/Poller.
- **Hướng phát triển tương lai:** Bổ sung Outbox Poller cho các sự kiện kho vận liên phân hệ để tăng cường độ tin cậy phân phối sự kiện bất đồng bộ.
