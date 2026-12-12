# 21. BỘ CÂU HỎI VÀ TRẢ LỜI PHẢN BIỆN HỘI ĐỒNG (20 CHỦ ĐỀ)

> Bộ câu hỏi–đáp dưới đây được biên soạn sát **mã nguồn thực tế** của SMART WMS (`D:\Project-Tot-Nghiep\smart-wms`), giúp thí sinh trả lời tự nhiên theo ngôi **"em"**, trung thực về giới hạn hệ thống và biết chính xác **file / class** cần mở ngay nếu thầy cô yêu cầu chứng minh trực tiếp.

---

## 1. Tổng quan đề tài

**Câu 1.1: Tại sao nhóm lại chọn đề tài Quản lý kho thông minh (WMS)? Bài toán thực tế nào thúc đẩy đề tài này?**
- **Trả lời mẫu:** *"Thưa thầy/cô, trong vận hành doanh nghiệp phân phối nhiều chi nhánh và hàng hóa có hạn sử dụng, bài toán khó nhất không phải là 'nhập vào cộng, xuất ra trừ' mà là tình trạng lệch tồn sổ sách, giao nhầm lô sắp hết hạn gây hư hỏng, nhân viên đi tìm hàng không biết nằm kệ nào và nhiều người cùng xuất chung một mặt hàng dẫn đến âm kho. Em chọn đề tài SMART WMS để giải quyết trọn vẹn quy trình chuẩn từ tiếp nhận kiểm định qua khu đệm, cất kệ theo ràng buộc tải trọng–nhiệt độ, xuất kho theo FEFO, kiểm kê mù cho đến truy vết sổ cái và chẩn đoán tồn kho bằng AI."*
- **File đối chứng:** `docs/ai-handover/00_PROJECT_OVERVIEW.md`.

**Câu 1.2: SMART WMS của em khác gì so với một phần mềm quản lý kho thông thường?**
- **Trả lời mẫu:** *"Phần mềm quản lý kho thông thường chỉ quản lý tổng số lượng theo Sản phẩm × Kho (ví dụ: Kho A còn 100 hộp sữa). SMART WMS đi sâu đến **4 chiều: Sản phẩm × Kho × Vị trí 6 cấp (`WH → Zone → Aisle → Rack → Shelf → Bin`) × Lô/Hạn sử dụng**, đồng thời tách bạch tồn vật lý (`OnHand`), giữ chỗ (`Reserved`), khả dụng (`Available`) và cách ly/hết hạn (`Unavailable`), có luồng Staging–Putaway 2 bước và giao diện hiện trường PDA `/operator`."*

---

## 2. Kiến trúc phần mềm

**Câu 2.1: Vì sao nhóm chọn kiến trúc Modular Monolith mà không tách thành Microservices?**
- **Trả lời mẫu:** *"Thưa thầy/cô, nghiệp vụ kho vận đòi hỏi **ACID Transaction chặt chẽ** giữa các phân hệ: ví dụ khi `Dispatch` đơn xuất hay `Putaway`, hệ thống phải khóa tồn kho, trừ/cộng số lượng, giải phóng giữ chỗ và ghi sổ cái trong cùng một giao dịch Database. Nếu tách Microservices ngay với quy mô nhóm 2 người, việc đảm bảo giao dịch phân tán (Saga/2PC) sẽ làm tăng độ phức tạp hạ tầng, tăng độ trễ và dễ phát sinh lỗi nhất quán dữ liệu. Modular Monolith giúp phân tách code rõ ràng theo từng package nghiệp vụ (`auth`, `users`, `masterdata`, `orders`, `inventory`, `reporting`, `notifications`, `smartquery`), nhưng vẫn giữ ranh giới `@Transactional` đồng nhất trên một cơ sở dữ liệu MySQL."*

**Câu 2.2: Frontend giao tiếp với Backend qua những cơ chế nào?**
- **Trả lời mẫu:** *"Chủ yếu qua REST API JSON chuẩn HTTP (Axios client kèm interceptor tự gắn JWT và xử lý lỗi), ngoại trừ kênh thông báo thời gian thực dùng **Server-Sent Events (`SSE` — `GET /api/v1/notifications/stream`)** để đẩy sự kiện một chiều từ server xuống trình duyệt."*

---

## 3. Java và Spring Boot

**Câu 3.1: Cấu trúc các tầng xử lý ở Backend như thế nào?**
- **Trả lời mẫu:** *"Backend dùng Spring Boot (Java) chia rõ: `Security Filter` (JWT + Blacklist Redis + Rate Limit) → `Controller` (nhận request, validate DTO, kiểm tra `@PreAuthorize`) → `Service` (nghiệp vụ lõi, `@Transactional`, kiểm tra phạm vi kho `warehouseId`) → `Repository` (Spring Data JPA + query khóa bi quan `@Lock`) → MySQL 8.0. Ngoài ra có tầng `Exception Handler` toàn cục (`GlobalExceptionHandler`) chuẩn hóa phản hồi JSON `ApiResponse`."*
- **File đối chứng:** `OrderController.java`, `InventoryController.java`, `OutboundService.java`, `InboundService.java`.

---

## 4. React và TypeScript

**Câu 4.1: Frontend được tổ chức ra sao và quản lý trạng thái bằng gì?**
- **Trả lời mẫu:** *"Frontend dùng React, TypeScript, Vite và Tailwind CSS, chia theo từng feature module (`auth`, `users`, `masterdata`, `products`, `inbound`, `outbound`, `inventory`, `audit`, `operator`, `dashboard`, `reporting`, `notifications`, `smartquery`, `labels`). Trạng thái xác thực và thông tin người dùng được quản lý tập trung qua Context/Storage; dữ liệu nghiệp vụ quản lý theo state từng phân hệ và đồng bộ qua Axios instance dùng chung."*

**Câu 4.2: Tại sao trên cùng một trình duyệt không nên đăng nhập `manager01` và `operator01` ở 2 tab thường?**
- **Trả lời mẫu:** *"Vì Frontend hiện lưu JWT và thông tin phiên trong `localStorage` dùng chung theo Origin. Khi mở tab thứ hai cùng trình duyệt thường và đăng nhập tài khoản khác, token mới sẽ ghi đè token cũ. Vì vậy khi demo song song 2 vai trò trên 1 máy tính, em dùng Chrome thường cho Quản lý và Chrome Ẩn danh (hoặc điện thoại thật) cho Thủ kho."*

---

## 5. Database và ERD

**Câu 5.1: Cơ sở dữ liệu có bao nhiêu bảng và công cụ nào quản lý phiên bản lược đồ?**
- **Trả lời mẫu:** *"Cơ sở dữ liệu MySQL 8.0 gồm **32 bảng** và **2 database view** (`v_stock_summary`, `v_expiring_batches`), được quản lý di trú phiên bản hoàn toàn bằng **Flyway** từ `V1` đến `V6`: `V1` dựng cấu trúc 31 bảng và triggers, `V2` tạo view và user `ai_readonly`, `V3` nạp RBAC/user mẫu, `V4` nạp dữ liệu demo kho vận, `V5` bổ sung bảng `wms_supplier_warehouse`, và `V6` đồng bộ quy tắc ma trận phân quyền RBAC giữa Backend, PDA và DB."*

**Câu 5.2: Khóa ngoại và toàn vẹn dữ liệu tồn kho được tổ chức như thế nào ở mức bảng?**
- **Trả lời mẫu:** *"Tồn kho chi tiết nằm ở bảng `wms_inventory` gắn với `warehouse_id`, `location_id`, `product_id`, `batch_id`, có các ràng buộc `CHECK` không cho `quantity < 0`, `reserved_qty < 0` hay `reserved_qty > quantity`. Khóa giữ chỗ theo đơn nằm ở `wms_stock_reservations`, lịch sử bất biến nằm ở `wms_stock_ledger`."*

---

## 6. REST API

**Câu 6.1: Cách thiết kế REST API và xử lý lỗi nhất quán của nhóm?**
- **Trả lời mẫu:** *"Tất cả endpoint đều đặt dưới prefix `/api/v1/...` và trả về cấu trúc bọc chuẩn `ApiResponse`. Các thao tác chuyển trạng thái đơn hàng dùng hành động rõ ràng theo tài nguyên như `PUT /api/v1/orders/inbound/{id}/receive`, `POST /api/v1/orders/inbound/putaway`, `PUT /api/v1/orders/outbound/{id}/allocate-fefo`, `PUT /api/v1/orders/outbound/{id}/dispatch` và phân quyền tường minh qua `@PreAuthorize`."*
- **File đối chứng:** `OrderController.java`, `InventoryController.java`.

---

## 7. Authentication và Authorization

**Câu 7.1: `ROLE_ADMIN` khác `ROLE_WAREHOUSE_MANAGER` ở điểm nào? Phân quyền dữ liệu kho chạy ở UI hay Backend?**
- **Trả lời mẫu:** *"Khác biệt cốt lõi là phạm vi nghiệp vụ và phạm vi dữ liệu: `ADMIN` quản trị người dùng, tạo/cấu hình chi nhánh kho mới, quản lý mạng IP tin cậy và thấy toàn bộ kho; trong khi `WAREHOUSE_MANAGER` điều hành toàn bộ nghiệp vụ kho nhưng **bị giới hạn chặt theo danh sách `warehouse_id` được cấp**. Việc kiểm tra phân quyền thực thi **ở cả hai phía**: Frontend ẩn menu, còn Backend bắt buộc kiểm tra `@PreAuthorize` và kiểm tra quyền truy cập từng kho trong Service để chống gọi API chéo kho trái phép."*

**Câu 7.2: Hệ thống xử lý giới hạn 2 thiết bị và đăng xuất ra sao?**
- **Trả lời mẫu:** *"Mỗi token đăng nhập mang một `jti` lưu phiên trong hệ thống; khi người dùng đăng nhập thiết bị thứ 3, hệ thống thu hồi phiên cũ nhất theo **FIFO** và đưa `jti` cũ vào Redis Blacklist. Khi đăng xuất, `jti` hiện tại cũng được đưa vào Blacklist theo đúng thời gian sống còn lại của token nên token cũ không thể dùng lại được nữa."*

---

## 8. Redis

**Câu 8.1: Redis đóng vai trò gì trong SMART WMS? Nếu Redis sập thì sao?**
- **Trả lời mẫu:** *"Redis đảm nhiệm 3 tác vụ bảo mật tốc độ cao: (1) **JWT Blacklist** thu hồi token khi logout/force-logout/FIFO 2 phiên, (2) **Brute-force Lockout** trong `LoginAttemptService` khóa lũy tiến khi nhập sai mật khẩu liên tiếp, và (3) **Rate Limiting** giới hạn tần suất gọi API. Nếu Redis tạm gián đoạn, các bộ lọc bảo mật cần xử lý kết nối cẩn thận vì trạng thái blacklist/đếm lỗi lưu trực tiếp trên Redis."*
- **File đối chứng:** `LoginAttemptService.java`, `JwtAuthenticationFilter.java`.

---

## 9. RabbitMQ

**Câu 9.1: Tại sao xuất báo cáo Excel lại cần RabbitMQ mà không trả file ngay trong Request?**
- **Trả lời mẫu:** *"Hệ thống cung cấp cả 2 chế độ: `Xuất Báo Cáo` đồng bộ cho file nhỏ xem ngay, và **`Xuất Ngầm`** qua RabbitMQ (`wms.report.exchange` → `wms.report.task.queue` → `ReportTaskConsumer`) cho sổ cái/tồn kho dài hàng chục nghìn dòng. Đẩy sang RabbitMQ giúp HTTP Request trả về ngay lập tức để người dùng làm việc khác, kết hợp Apache POI **`SXSSFWorkbook(100)`** streaming chống tràn Heap RAM, rồi đẩy thông báo **SSE** khi file sẵn sàng tải về."*
- **File đối chứng:** `ReportJobController.java`, `ReportTaskConsumer.java`.

---

## 10. Transaction

**Câu 10.1: Khi vừa cập nhật tồn kho vừa ghi sổ cái hoặc tạo phiếu, làm sao tránh tình trạng cập nhật nửa vời khi lỗi?**
- **Trả lời mẫu:** *"Toàn bộ nghiệp vụ thay đổi tồn kho như `Putaway`, `Allocate`, `Dispatch`, `Transfer`, `Reconcile` đều được bọc trong `@Transactional` của Spring. Khi có bất kỳ ngoại lệ nào xảy ra (như vượt tồn, quá tải trọng, hoặc vi phạm constraint MySQL), Spring tự động Rollback toàn bộ giao dịch DB trong phạm vi hàm đó."*

---

## 11. Concurrency (Đồng thời)

**Câu 11.1: Hai nhân viên cùng bấm xuất hoặc phân bổ một sản phẩm trong cùng khoảnh khắc thì hệ thống xử lý thế nào?**
- **Trả lời mẫu:** *"Hệ thống dùng **Pessimistic Locking (`@Lock(LockModeType.PESSIMISTIC_WRITE)` — sinh câu SQL `SELECT ... FOR UPDATE`)** trên các dòng `wms_inventory` được chọn. Luồng đến trước giữ khóa hàng trên InnoDB, luồng thứ hai phải chờ luồng một commit xong rồi đọc lại số liệu mới nhất (`availableQty`), nên không bao giờ giữ chỗ vượt tồn. Ngoài ra ở Putaway còn kiểm tra chống trùng và trả về HTTP **`409 CONCURRENCY_CONFLICT`** nếu kiện staging vừa bị người khác cất trước."*
- **File đối chứng:** `InventoryLockingTest.java`, `WarehouseLifecycleTest.java`.

---

## 12. FEFO / FIFO

**Câu 12.1: Thuật toán FEFO và FIFO khác nhau ra sao trong hệ thống của em?**
- **Trả lời mẫu:** *"Mỗi sản phẩm có cấu hình `outbound_strategy` là `FEFO` hoặc `FIFO`. Với **FEFO (First Expired, First Out)**, hệ thống ưu tiên lấy từ lô hợp lệ có **hạn sử dụng gần nhất trước** (ví dụ xuất 60 hộp sẽ lấy hết 20 hộp lô +10 ngày rồi lấy tiếp 40 hộp lô +40 ngày). Với **FIFO (First In, First Out)** — phù hợp hàng ít phụ thuộc HSD hoặc quản lý theo tuổi nhập — hệ thống ưu tiên lô có ngày nhập/ngày sản xuất cũ hơn trước. Cả hai chiến lược đều tự động loại trừ lô đã hết hạn, lô `QUARANTINE` và ô kệ đang bị khóa."*

---

## 13. Inbound / Outbound

**Câu 13.1: Tại sao khi tiếp nhận hàng (`Receiving`) xong mà tồn kho vẫn không tăng, phải đến `Putaway` mới tăng?**
- **Trả lời mẫu:** *"Đây là quy tắc kiểm soát chất lượng chuẩn WMS. Ở bước `Receiving`, hàng chỉ mới xuống xe vào khu vực đệm (`Staging`) để kiểm đếm và QC (chặn nhận vượt quá 110% đơn đặt, loại hàng lỗi từ chối). Nếu cộng ngay vào tồn bán được thì rất dễ bán nhầm hàng chưa xếp lên kệ hoặc hàng chưa đạt chuẩn. Chỉ khi thủ kho cất hàng lên ô kệ hợp lệ ở bước `Putaway` (kiểm tra nhiệt độ, tải trọng, khóa ô), số lượng mới chính thức cộng vào `OnHand` và ghi sổ cái `INBOUND`."*

**Câu 13.2: Nếu đơn xuất đang ở trạng thái `PICKING` (đã lấy một phần hàng ra khỏi kệ) mà khách báo hủy thì xử lý thế nào?**
- **Trả lời mẫu:** *"Khi hủy đơn ở trạng thái `PENDING` hoặc `ALLOCATED`, hàng vẫn đang nằm trên kệ nên hệ thống chỉ cần giải phóng giữ chỗ (`Reserved → Available`). Nhưng nếu hủy đơn đang ở trạng thái **`PICKING`**, hệ thống vẫn giải phóng giữ chỗ trên phần mềm đồng thời **phát cảnh báo `PUTBACK`** nhắc quản lý và thủ kho đưa số hàng đã lấy dở trên xe đẩy trả về đúng ô kệ thực tế. Hiện tại chức năng này dừng ở mức phát cảnh báo và ghi nhận trạng thái, chưa có chứng từ Putback cất lại tự động."*

---

## 14. Inventory

**Câu 14.1: Vì sao trong kho báo vẫn còn `OnHand = 50` nhưng hệ thống lại không cho tạo đơn xuất (`Available = 0`)?**
- **Trả lời mẫu:** *"Bởi vì công thức tồn khả dụng của hệ thống là: `Available = Tổng tồn hợp lệ - Reserved (đang giữ chỗ cho đơn khác)`. Trong kịch bản demo `SKU-DEMO-LOCK`: tổng 50 hộp nhưng 20 hộp đang giữ cho đơn `SO-DEMO-HOLD`, 20 hộp đã hết hạn sử dụng và 10 hộp đang nằm trong khu cách ly `ZONE_QUA` (chỉ được xuất trả nhà cung cấp `RTV` chứ không bán thương mại). Cộng lại phần khả dụng hợp lệ bằng đúng `0`."*

---

## 15. Blind Count và SoD

**Câu 15.1: Tại sao kiểm kê phải là "Kiểm kê mù" (Blind Count) và bắt buộc Separation of Duties (SoD)?**
- **Trả lời mẫu:** *"**Blind Count** giấu hoàn toàn cột `systemQty` (tồn sổ sách) trên giao diện PDA của thủ kho khi đi đếm (`BlindAuditItemView`), buộc nhân viên phải đếm thật ngoài kệ thay vì nhìn số trên máy rồi điền cho khớp. Còn **Separation of Duties (SoD)** ngăn người thực hiện đếm/nhập liệu tự bấm phê duyệt điều chỉnh tồn kho cho chính mình — đảm bảo kiểm soát chéo chống gian lận nội bộ."*

---

## 16. Stock Ledger

**Câu 16.1: Vì sao không sửa thẳng số tồn khi nhầm mà phải ghi qua Stock Ledger bất biến (`append-only`)?**
- **Trả lời mẫu:** *"Trong kho vận cũng như kế toán, mọi sự thay đổi số dư đều phải để lại dấu vết kiểm toán (Audit Trail): ai làm, lúc nào, chứng từ nào, trước và sau khi biến động bao nhiêu. Nếu cho sửa thẳng hoặc xóa lịch sử, khi mất hàng sẽ không thể truy vết nguyên nhân. Vì vậy bảng `wms_stock_ledger` chỉ cho phép `INSERT` (`append-only`), kèm **2 MySQL Triggers** (`trg_ledger_no_update`, `trg_ledger_no_delete`) chặn tuyệt đối lệnh `UPDATE`/`DELETE` dù thao tác trực tiếp dưới Database."*
- **File đối chứng:** `V1__init_schema.sql`, `WarehouseLifecycleTest.java`.

---

## 17. Kora AI

**Câu 17.1: Kora AI có được phép sửa/xóa dữ liệu kho không? Nếu người dùng Prompt Injection để AI sinh SQL độc hại thì sao?**
- **Trả lời mẫu:** *"Dạ **tuyệt đối không** — Kora AI được thiết kế 100% **Chỉ đọc & Chẩn đoán**. Nếu người dùng ép AI sinh lệnh `UPDATE`/`DELETE`/`UNION` hay truy vấn bảng `users`, Backend dùng thư viện **JSqlParser** phân tích cây cú pháp **SQL AST** (`SqlAstSanitizer.java`): chỉ chấp nhận duy nhất `PlainSelect`, chỉ đọc trên 2 view an toàn (`v_stock_summary`, `v_expiring_batches`), tự động chèn điều kiện `WHERE warehouse_id IN (...)` theo phạm vi kho của người đang đăng nhập và khóa `MAX_LIMIT = 100`. Nếu vi phạm, câu lệnh bị chặn ngay trước khi gửi xuống MySQL."*
- **File đối chứng:** `SqlAstSanitizer.java`, `AiSqlGuard.java`, `WmsDiagnosticTools.java`, `SqlAstSanitizerUnitTest.java`.

**Câu 17.2: Hiện tại kiến trúc Kora AI có giới hạn thực tế nào?**
- **Trả lời mẫu:** *"Em xin trình bày trung thực 3 giới hạn đã kiểm chứng từ mã nguồn: (1) Phụ thuộc kết nối Internet và `GEMINI_API_KEY` (nếu thiếu khóa trả HTTP `400`), (2) User DB `ai_readonly` đã khai báo ở migration `V2` nhưng Java `JdbcTemplate` hiện dùng chung pool kết nối ứng dụng và bảo vệ bằng tầng AST Guard trước khi query, (3) Lịch sử chat trên UI lưu phía trình duyệt/phiên chưa lưu thành bảng riêng trong DB."*

---

## 18. Kiểm thử

**Câu 18.1: Nhóm đã kiểm thử hệ thống bằng những phương pháp nào và kết quả hiện tại ra sao?**
- **Trả lời mẫu:** *"Nhóm kết hợp 4 lớp kiểm thử: Unit Test (JUnit 5 + Mockito), Integration Test với MySQL 8.0 thật (`@SpringBootTest`, MockMvc), Concurrency Test (20 luồng đồng thời `InventoryLockingTest`), và 7 kịch bản E2E PowerShell (`scripts/e2e/`). Trên mã nguồn hoàn chỉnh cuối cùng chạy qua `compose.test.yml`, toàn bộ **65/65 bài kiểm thử Backend (thuộc 10 lớp kiểm thử)** đều đạt `0` lỗi, `0` bỏ qua."*

---

## 19. Triển khai

**Câu 19.1: Hệ thống đóng gói triển khai gồm những thành phần nào?**
- **Trả lời mẫu:** *"Hệ thống được container hóa bằng Docker Compose với 5 thành phần chính: **MySQL 8.0** (CSDL chính + Flyway migration), **Redis** (Blacklist JWT, Lockout, Rate Limit), **RabbitMQ** (hàng đợi xuất báo cáo Excel), **Spring Boot Backend** (API + Worker + SSE) và **Nginx/Frontend** (phục vụ SPA React và reverse proxy `/api/` về Backend)."*

---

## 20. Hạn chế và hướng phát triển

**Câu 20.1: Nhược điểm hiện tại của hệ thống là gì và có thể triển khai thực tế ngay được không?**
- **Trả lời mẫu:** *"Hiện hệ thống đã hoàn thiện tốt luồng vận hành nội bộ từng kho, nhưng còn các giới hạn trung thực cần hoàn thiện trước khi đưa vào vận hành thương mại quy mô lớn: (1) **Chưa hỗ trợ điều chuyển hàng liên kho (`Inter-Warehouse Transfer`)** — mới chuyển giữa các ô kệ trong cùng 1 kho, (2) Hủy đơn `PICKING` mới phát cảnh báo `PUTBACK` chứ chưa có phiếu Putback hoàn hàng có quét xác nhận ô kệ, (3) Một số chi tiết kỹ thuật như tách `DataSource` `ai_readonly` riêng trong Java, lưu thông báo SSE vào DB/Redis thay vì in-memory, lập lịch tự dọn `StockReservation.expiresAt`, và cấu hình sao lưu `mysqldump` định kỳ ngoài host cùng kiểm thử tải (Load Test)."*
- **Câu hỏi mở rộng hay gặp: "Vậy bảng `wms_supplier_warehouse` mới thêm ở V5 đang dùng tới đâu?"**
  *"Thưa thầy/cô, `V5__partner_warehouse_cooperation.sql` tạo bảng liên kết nhà cung cấp–chi nhánh kho để chuẩn bị mở rộng quản lý đối tác theo từng kho, tuy nhiên phần giao diện và luồng xử lý chính hiện tại vẫn đang chạy ổn định trên cấu trúc đối tác chung, chưa ràng buộc chặn tạo đơn theo bảng V5."*

