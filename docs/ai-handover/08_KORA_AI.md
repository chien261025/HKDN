# 08. KIẾN TRÚC VÀ CHỨC NĂNG TRỢ LÝ KORA AI (`08_KORA_AI.md`)

> Phân tích dựa hoàn toàn trên mã nguồn thực tế trong `backend/src/main/java/com/wms/module/smartquery/`, `V2__views_triggers_and_security.sql`, `application*.yml`, `docker-compose.yml` và `frontend/src/features/smartquery/`. Kora AI chỉ hoạt động ở chế độ **chỉ đọc & chẩn đoán** — không có khả năng tự động tạo/sửa/xóa đơn hàng, tồn kho hay cấu hình trên hệ thống.

---

## 1. Mục đích, Mô hình & Cấu hình tích hợp AI

- **Mục đích tích hợp:** Hỗ trợ người dùng quản lý (`ROLE_ADMIN`, `ROLE_WAREHOUSE_MANAGER`) hỏi đáp số liệu tồn kho/hạn dùng bằng tiếng Việt tự nhiên (Text-to-SQL) và chẩn đoán nguyên nhân thiếu hàng, kẹt lô cách ly, đơn xuất `SO-*` không phân bổ được hoặc tắc nghẽn tại kho thông qua Function Calling.
- **Nhà cung cấp & Giao thức:** Google Gemini REST API (`POST {baseUrl}/models/{model}:generateContent`, header `x-goog-api-key`), thực thi qua Spring `RestClient` với `SimpleClientHttpRequestFactory` (`GeminiClient.java:211-220`).
- **Thông số cấu hình (`AiLlmProperties.java:11-20`):**
  - `ai.llm.enabled`: `true` (`AI_ENABLED`)
  - `ai.llm.api-key`: `[REDACTED]` (`GEMINI_API_KEY`)
  - `ai.llm.base-url`: `https://generativelanguage.googleapis.com/v1beta` (`GEMINI_BASE_URL`)
  - `ai.llm.model`: Giá trị mặc định khác nhau theo lớp/file: class Java mặc định `gemini-3.8-flash`; `application-dev.yml:70` & `application-prod.yml:68` đặt `gemini-1.5-flash`; `docker-compose.yml:97` đặt `gemini-flash-lite-latest`.
  - `ai.llm.max-tokens`: `1000` (`GEMINI_MAX_TOKENS`)
  - `ai.llm.temperature`: `0.1` (`GEMINI_TEMPERATURE`)
  - `ai.llm.timeout-ms`: `30000` (`GEMINI_TIMEOUT_MS`)
- **Cơ chế Fallback Model (`GeminiClient.java:21-26, 175-209`):** Thử model cấu hình trước, sau đó thử lần lượt `RESILIENT_MODELS`: `["gemini-3-flash-preview", "gemini-flash-lite-latest", "gemini-3.1-flash-lite", "gemini-3.8-flash"]`. Dừng ngay nếu gặp `400`/`401`/`403`; chuyển model tiếp theo nếu gặp `404`/`429`/`5xx` hoặc lỗi mạng.
- **Hành vi khi thiếu `GEMINI_API_KEY` hoặc tắt `AI_ENABLED`:** **Không có offline/rule-based fallback cho `/smartquery/*`** (`AiChatService.java:122-125` và `GeminiDiagnosticService.java:69-72` đều ném `BusinessException(BAD_REQUEST)`). *(Riêng tính năng gợi ý SKU khi tạo sản phẩm `/masterdata/products/ai-suggest-sku` ở `AiSkuService` mới có fallback Regex 8 nhóm hàng hóa khi không có key Gemini.)*

---

## 2. Kiến trúc & Quy trình xử lý câu hỏi

```mermaid
flowchart TD
    Q["POST /api/v1/smartquery/chat<br/>(question, warehouseCode, history)"] --> Hint["resolveEffectiveWarehouseHint()<br/>Khớp tên/mã kho trong câu hỏi"]
    Hint --> DiagCheck{"isDiagnosticIntent(question)?"}
    DiagCheck -->|Có: từ khóa thiếu tồn, SO-, vì sao...| DiagSvc["GeminiDiagnosticService.diagnose()"]
    DiagSvc --> Loop["Gemini Function Calling (tối đa 4 vòng)<br/>4 Tools chỉ đọc trong WmsDiagnosticTools"]

    DiagCheck -->|Không| Guard["WmsWarehouseAccessGuard<br/>+ Kiểm tra từ khóa nhạy cảm / tấn công SQL"]
    Guard -->|Vi phạm bảo mật / ngoài phạm vi| Rej["Trả astStatus = REJECTED<br/>(không gọi Gemini)"]
    Guard -->|Hợp lệ| KeyCheck{"GEMINI_API_KEY khả dụng?"}
    KeyCheck -->|Không| Err["400 BAD_REQUEST"]
    KeyCheck -->|Có| Planner["GeminiClient (SQL_SYSTEM, jsonMode=true)<br/>Sinh SqlPlan{inScope, sql, directReply}"]
    Planner -->|inScope=false hoặc sql rỗng| Conv["GeminiClient (CONVERSATIONAL_SYSTEM)<br/>Hỏi đáp chung có ngày giờ & kho"]
    Planner -->|inScope=true| Ast["AiSqlGuard + SqlAstSanitizer (JSqlParser 4.9)<br/>Chỉ SELECT trên 2 View, LIMIT<=100, tiêm warehouse_code"]
    Ast -->|Hợp lệ| Jdbc["JdbcTemplate.query(safeSql)<br/>(trên datasource mặc định)"]
    Jdbc --> Ans["GeminiClient (ANSWER_SYSTEM)<br/>Tóm tắt bảng dữ liệu trả về UI"]
```

---

## 3. System Prompts và Ngữ cảnh cung cấp cho Gemini

1. **`SQL_SYSTEM` (`AiChatService.java:38-52`):** Ép trả về JSON `{"inScope": true|false, "sql": "...", "directReply": "..."}`. Cung cấp cấu trúc đúng 2 khung nhìn `v_stock_summary` và `v_expiring_batches` (lưu ý dùng `bin_barcode`, `total_on_hand`, `zone_code` chuẩn hóa `ZONE_A`/`ZONE_B`/`ZONE_C`/`ZONE_QUA`), quy tắc `GROUP BY sku, product_name, unit` trừ khi hỏi ô kệ hoặc lô, `LIMIT <= 50`. User prompt gắn thêm điều kiện phạm vi kho `warehouse_code='<code>'`.
2. **`ANSWER_SYSTEM` (`AiChatService.java:53-62`):** Quy định tóm tắt kết quả `rows` bằng tiếng Việt không bịa số; nếu `> 5` dòng chỉ nêu tổng quan và 3–5 điểm nổi bật (`reserved`, `blocked`, sắp hết) rồi hướng dẫn xem bảng; nếu `1–5` dòng liệt kê từng dòng kèm SKU, số lượng, đơn vị.
3. **`CONVERSATIONAL_SYSTEM` (`AiChatService.java:63-72, 248-254`):** Hỗ trợ giải thích khái niệm WMS, cấm bịa số liệu tồn/đơn hàng và cấm dùng LaTeX (`$...$`). Tiêm động `[Thời gian thực tế]` (`Asia/Ho_Chi_Minh`), `[Kho đang làm việc]` và ngữ cảnh hội thoại gần nhất.
4. **`GEMINI_SYSTEM_PROMPT` (`GeminiDiagnosticService.java:46-59`):** Chỉ đạo bắt buộc gọi công cụ chỉ đọc trước khi trả lời chẩn đoán, giải thích đủ 4 phần tồn kho (`Vật lý = Giữ chỗ + Khóa + Khả dụng`), liệt kê đủ các dòng của đơn hàng, cấm dùng tên biến camelCase hoặc LaTeX, và ưu tiên gọi `getOutboundOrderDiagnosis` cho đơn `SO-*` / `getIncomingPipeline` cho hàng chờ `PO-*`. Ngữ cảnh truyền vào gồm lịch sử hội thoại, câu hỏi hiện tại và `[Ngữ cảnh hệ thống]` (`warehouseCode`, `orderCode`, `sku`, `requestedQty`).

---

## 4. Các công cụ truy cập dữ liệu & Lớp kiểm soát SQL AST

### 4.1. Bốn công cụ chẩn đoán chỉ đọc (`WmsDiagnosticTools.java`)
Mọi công cụ đều chạy `@Transactional(readOnly = true)` và đi qua `WmsWarehouseAccessGuard`:

1. **`getOutboundOrderDiagnosis(orderCode)` (`L69-177`):** Tra cứu đơn xuất `wms_outbound_order` (`SO-*`/`RTV-*`), liệt kê đầy đủ `orderLineItems` kèm tồn khả dụng tại kho của đơn, sau đó gọi chi tiết `getSkuStockBreakdown` cho dòng đầu tiên bị thiếu phân bổ (hoặc dòng đầu tiên).
2. **`getSkuStockBreakdown(warehouseHint, skuOrName, requestedQty)` (`L183-407`):** Bóc tách 4 phần tồn kho (`onHandQty`, `reservedQty`, `unavailableQty` tách rõ `expiredQty`/`quarantineQty`/`lockedBinQty`, `availableQty`), kiểm tra tính nhất quán (`consistent`), tìm các đơn `SO-*` đang giữ hàng (`StockReservation`/`PickAllocation`) kể cả cảnh báo giữ chỗ kẹt ở ô khóa/hết hạn, gọi `getIncomingPipeline` tìm hàng sắp về, và kiểm tra tồn khả dụng ở các kho khác mà user có quyền xem.
3. **`getIncomingPipeline(warehouseHint, skuOrName)` (`L414-513`):** Đọc các đơn nhập `wms_inbound_order` chưa đóng (loại trừ `STOCKED`, `CANCELLED`, `CLOSED_NO_STOCK`, `SHORT_CLOSED`), phân loại `CHO_PUTAWAY` vs `DANG_VE_KHO` (tối đa 30 dòng).
4. **`getWarehouseExceptions(warehouseHint)` (`L519-713`):** Quét tình trạng toàn kho: ô quá tải (`currentWeight > maxWeightKg`), ô bị khóa, lô cận hạn/hết hạn (`<= 30 ngày`), đơn xuất đang chờ (`pendingOrderCodes`, tối đa 15), và tổng quan `onHand`/`reserved`/`blocked`/`available` + top 10 SKU đang bị khóa/giữ nhiều.

### 4.2. Hàng rào bảo vệ Text-to-SQL (`AiSqlGuard.java` & `SqlAstSanitizer.java`)
1. **`AiSqlGuard`:** Regex chặn `UNION`, `SLEEP`, `BENCHMARK`, `LOAD_FILE`, `INTO OUTFILE`, `FOR UPDATE`, `INFORMATION_SCHEMA`, `MYSQL.`, `SYS.`; bắt buộc `FROM`/`JOIN` tới `v_stock_summary` hoặc `v_expiring_batches`.
2. **`SqlAstSanitizer` (JSqlParser `4.9`):**
   - Regex chặn `DROP`, `DELETE`, `UPDATE`, `INSERT`, `TRUNCATE`, `ALTER`, `GRANT`, `REVOKE`, `EXEC`, `CREATE`.
   - Phân tích cây AST `CCJSqlParserUtil.parse(rawSql)`: bắt buộc câu lệnh gốc là `Select` với thân `PlainSelect` (chặn thao tác tập hợp `UNION`/`INTERSECT`).
   - Dùng `TablesNamesFinder` đối chiếu toàn bộ bảng tham chiếu (trừ alias CTE trong `WITH`) chỉ được nằm trong `{"v_stock_summary", "v_expiring_batches"}`.
   - Bổ sung `LIMIT 50` nếu thiếu, hoặc hạ xuống tối đa `MAX_LIMIT = 100`.
   - `enforceWarehouseScope(safeSql, warehouseCode)` đệ quy qua CTE, subquery trong `SELECT`/`WHERE`/`FROM`/`JOIN` để bọc điều kiện hiện tại trong ngoặc `(existing) AND [alias.]warehouse_code = '...'` chống vượt lọc bằng toán tử `OR`.

---

## 5. Giao diện Chatbot & Quản lý lịch sử hội thoại (`frontend/src/features/smartquery/`)

- **3 bề mặt giao diện:**
  1. `SmartAssistantPage.tsx` (`/smartquery`): Toàn màn hình chat, bảng kết quả SQL có header tiếng Việt + xuất CSV UTF-8 BOM + liên kết điều hướng trực tiếp tới `/outbound`, `/inbound`, `/inventory`, `/layout`.
  2. `FloatingGeminiWidget.tsx`: Widget nổi góc dưới phải trên các trang quản trị (gửi kèm ngữ cảnh màn hình hiện tại).
  3. `GeminiAssistantDrawer.tsx`: Ngăn kéo chẩn đoán (`/smartquery/diagnose`) gọi từ `OutboundOrdersPage`, `CreateOutboundModal` (khi nhập quá tồn khả dụng hoặc gặp lỗi thiếu tồn) và `InventoryBalancePage`.
- **Quản lý lịch sử hội thoại:**
  - Backend **stateless** (không lưu lịch sử chat vào DB). Client gửi mảng `history` lên mỗi request; Backend chỉ giữ tối đa **4 lượt gần nhất**, cắt mỗi lượt tối đa **300 ký tự** (`AiChatService.java:172-186`).
  - Frontend lưu tối đa **15 phiên** (mỗi phiên tối đa **20 tin nhắn**) theo từng `username` vào `localStorage` (`kora_ai_chat_sessions_v1_<username>`), và hỗ trợ chuyển phiên từ Widget/Drawer sang trang toàn màn hình qua `sessionStorage` (`kora_ai_handoff_session_v1`).
- **Lưu ý hiển thị UI:** Trường `sqlQuery` có lưu trong state tin nhắn ở Frontend nhưng **không hiển thị câu SQL cho người dùng cuối**; endpoint `POST /smartquery/sanitize-sql` cũng không có nút gọi riêng trên UI (chỉ dùng cho kiểm thử tự động/API).

---

## 6. Kiểm soát quyền truy cập & Giới hạn thực tế của Kora AI

- **Phân quyền:** Toàn bộ `SmartQueryController` chặn `ROLE_OPERATOR` bằng `@PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")`. `WmsWarehouseAccessGuard` kiểm tra phạm vi kho được gán trước khi chạy SQL hoặc gọi Tool.
- **Các giới hạn và rủi ro đã xác minh trong mã nguồn:**
  1. **User `ai_readonly` trong MySQL (`V2:102-104`) chưa được Java sử dụng:** `AiChatService.java:148` chạy truy vấn Text-to-SQL bằng `JdbcTemplate` mặc định (quyền `root`), chưa cấu hình secondary `DataSource` cho `ai_readonly`.
  2. **`Admin` chọn `ALL` kho bị lệch prompt vs AST:** `AiChatService.java:128` nhắc Gemini lọc theo kho chính ngay cả khi Admin chọn `ALL`, trong khi `enforceWarehouseScope` được bỏ qua với Admin khi không chỉ định 1 kho.
  3. **Trường `SqlPlan.directReply` bị bỏ phí & `SQL_SYSTEM` thiếu lịch sử:** Khi `inScope = false`, `AiChatService` bỏ qua `directReply` từ Gemini và gọi thêm 1 request Gemini khác; ngoài ra `SQL_SYSTEM` không nhận `history` nên câu hỏi nối tiếp dạng bảng dễ mất ngữ cảnh.
  4. **Thứ tự kiểm tra trong `diagnose()`:** `GeminiDiagnosticService.diagnose()` kiểm tra `geminiClient.isAvailable()` trước `accessGuard`, khiến user không hợp lệ nhận `400` thay vì `403` nếu hệ thống chưa cấu hình `GEMINI_API_KEY`.
  5. **Hiệu năng `WmsDiagnosticTools.getWarehouseExceptions`:** Truy vấn N+1 gọi `inventoryRepository.findByLocationId` trong vòng lặp các ô kệ tới **2 lần** và tải toàn bộ bảng `product`, `productBatch`, `outboundOrder` vào RAM (`findAll()`).
  6. **Chẩn đoán đơn nhiều dòng (`getOutboundOrderDiagnosis`):** Khối `DiagnosisBreakdown` chỉ bóc tách sâu cho dòng hàng đầu tiên chưa đủ phân bổ (dù `orderLineItems` liệt kê đủ tất cả dòng cho Gemini).
  7. **Phạm vi truy vấn AST `HAVING`/`ORDER BY`:** `SqlAstSanitizer.scopeExpressionSubqueries` chưa duyệt các subquery nằm trong mệnh đề `HAVING` hoặc `ORDER BY`.
  8. **Mâu thuẫn tên model mặc định:** Java `AiLlmProperties` mặc định `"gemini-3.8-flash"`, YAML mặc định `"gemini-1.5-flash"`, còn `docker-compose.yml` dùng `"gemini-flash-lite-latest"`.

