---

description: "Danh sách tác vụ triển khai chi tiết theo thứ tự phụ thuộc cho tính năng Hủy vé và Hoàn tiền tự động"
---

# Danh sách Tác vụ: Hủy vé và Hoàn tiền tự động

**Đầu vào**: Các tài liệu thiết kế tại `specs/001-ticket-cancellation-refund/`  
**Tài liệu nền**: [plan.md](plan.md), [spec.md](spec.md), [research.md](research.md), [data-model.md](data-model.md), [contracts/graphql-api.md](contracts/graphql-api.md), [contracts/ui-contracts.md](contracts/ui-contracts.md), [quickstart.md](quickstart.md)

**Kiểm thử**: Bao gồm đầy đủ tác vụ kiểm thử tự động backend (JUnit 5 + `HttpGraphQlTester` + H2) và frontend (`node --test` + `vite build`) theo yêu cầu Nguyên tắc V của Hiến pháp dự án (`.specify/memory/constitution.md`).

**Tổ chức**: Các tác vụ được gom theo từng Kịch bản Người dùng (US1, US2, US3) theo thứ tự ưu tiên để hỗ trợ triển khai tăng dần và kiểm thử độc lập từng kịch bản.

## Quy ước định dạng: `[ID] [P?] [Story] Mô tả kèm đường dẫn tệp`

- **[P]**: Có thể thực hiện song song (tệp độc lập, không phụ thuộc tác vụ chưa hoàn thành)
- **[Story]**: Kịch bản người dùng tương ứng (`[US1]`, `[US2]`, `[US3]`)
- Mọi ràng buộc trường dữ liệu lấy từ nguồn chuẩn [data-model.md](data-model.md) bằng trích dẫn trực tiếp `Entity.field`

## Quy ước đường dẫn

- **Backend**: `backend/src/main/...`, `backend/src/test/...`
- **Frontend**: `frontend/*.html`, `frontend/src/js/...`, `frontend/tests/...`
- **SQL mẫu**: `bus_ticket_db_backup.sql` tại thư mục gốc kho mã

---

## Phase 1: Thiết lập Hạ tầng Dùng chung (Setup)

**Mục đích**: Chuẩn bị cấu hình múi giờ chuẩn, helper dùng chung phía frontend và công cụ hỗ trợ kiểm thử xác định theo mốc thời gian.

- [X] T001 Tạo cấu hình Spring Bean `Clock` cố định múi giờ `Asia/Ho_Chi_Minh` theo mục 1 của `research.md` trong `backend/src/main/java/com/sgu/busticket/config/TimeConfig.java`
- [X] T002 [P] Tạo module tiện ích thuần túy kiểm tra dữ liệu hoàn tiền và định dạng hiển thị (áp dụng quy tắc của `CancelTicketInput.refundBankName`, `CancelTicketInput.refundAccountNumber`, `CancelTicketInput.refundAccountHolder`, `CancelTicketInput.reason`, `Ticket.refundNote` theo `data-model.md` và hợp đồng `contracts/ui-contracts.md`) trong `frontend/src/js/refund-policy.js`
- [X] T003 [P] Bổ sung helper `createTripAt(LocalDateTime)` tạo chuyến xe theo mốc giờ khởi hành chỉ định để kiểm thử ổn định các mốc 24 giờ và 4 giờ trong `backend/src/test/java/com/sgu/busticket/support/GraphQlTestSupport.java`

---

## Phase 2: Nền tảng Bắt buộc (Foundational — Chặn mọi Kịch bản Người dùng)

**Mục đích**: Mở rộng lược đồ dữ liệu, đồng bộ SQL mẫu, bổ sung khóa bi quan ở tầng Repository và mở rộng hợp đồng GraphQL cộng thêm (tương thích ngược).

**⚠️ QUAN TRỌNG**: Không bắt đầu triển khai bất kỳ Kịch bản Người dùng nào trước khi hoàn tất Phase 2.

- [X] T004 Mở rộng thực thể `Ticket` bổ sung 6 cột nullable `Ticket.refundBankName`, `Ticket.refundAccountNumber`, `Ticket.refundAccountHolder`, `Ticket.refundedAt`, `Ticket.refundedBy`, `Ticket.refundNote` và bảo toàn các ràng buộc của `Ticket.status`, `Ticket.paymentStatus`, `Ticket.totalPrice`, `Ticket.refundAmount`, `Ticket.cancelReason`, `Ticket.cancelledAt`, `Ticket.paidAt`, `Ticket.seatLockKey` theo `data-model.md` trong `backend/src/main/java/com/sgu/busticket/entity/Ticket.java`
- [X] T005 [P] Đồng bộ 6 cột mới (`refund_bank_name`, `refund_account_number`, `refund_account_holder`, `refunded_at`, `refunded_by`, `refund_note`) vào `CREATE TABLE tickets` và bổ sung giá trị mẫu hợp lệ cho các dòng `INSERT INTO tickets` theo mục 4 của `data-model.md` trong `bus_ticket_db_backup.sql`
- [X] T006 [P] Bổ sung phương thức khóa bi quan `findByIdForUpdate(Long id)` (`@Lock(LockModeType.PESSIMISTIC_WRITE)`) và truy vấn danh sách vé hoàn tiền theo `Ticket.paymentStatus` (`data-model.md`) trong `backend/src/main/java/com/sgu/busticket/repository/TicketRepository.java`
- [X] T007 Mở rộng tương thích ngược lược đồ GraphQL (mở rộng `Ticket` và `Dashboard`; thêm `CancelPreview`, `CancelTicketInput`, truy vấn `previewCancelTicket`, `refundTickets`; thêm tham số tùy chọn cho `cancelMyTicket`, `cancelTicket`, `confirmRefund`) theo `contracts/graphql-api.md` trong `backend/src/main/resources/graphql/schema.graphqls`

**Điểm kiểm tra (Checkpoint)**: Nền tảng dữ liệu, khóa đồng thời và schema GraphQL đã sẵn sàng — có thể triển khai độc lập US1, US2 và US3.

---

## Phase 3: Kịch bản Người dùng 1 — Khách hàng tự hủy vé theo chính sách thời gian và nhận mức hoàn dự kiến (Ưu tiên: P1) 🎯 MVP

**Mục tiêu**: Cho phép `CUSTOMER` xem trước mức hoàn dự kiến theo mốc giờ Việt Nam (≥ 24h hoàn 100%; 4h–<24h hoàn 70%; < 4h hoặc `CHECKED_IN` bị chặn), nhập lý do hủy và 3 trường tài khoản ngân hàng bắt buộc với vé `PAID` (hoặc hủy vé `PENDING` mức hoàn 0đ), nhả ghế ngay lập tức và chuyển sang `CANCELLED` + `REFUND_PENDING`.

**Kiểm thử độc lập**: Dùng tài khoản `CUSTOMER` sở hữu các vé `PAID`, `PENDING`, `CHECKED_IN` ở các mốc ≥ 24h, 4h–<24h và < 4h; kiểm chứng `previewCancelTicket`, hộp thoại xác nhận trên `my-tickets.html`, kiểm tra validate 3 trường ngân hàng, phát hiện đổi bậc hoàn, nhả ghế tức thì và trạng thái sau hủy.

### Triển khai Backend & Frontend cho Kịch bản 1

- [X] T008 [US1] Triển khai chính sách hủy 3 mốc thời gian (dùng `Clock` UTC+7), record `CancelPreview` (`CancelPreview.ticketId`, `CancelPreview.ticketCode`, `CancelPreview.canCancel`, `CancelPreview.blockReason`, `CancelPreview.paymentStatus`, `CancelPreview.hoursBeforeDeparture`, `CancelPreview.originalPrice`, `CancelPreview.refundPercentage`, `CancelPreview.feePercentage`, `CancelPreview.refundAmount`, `CancelPreview.feeAmount`, `CancelPreview.requiresRefundAccount`, `CancelPreview.policySummary`), phương thức `previewCancelTicketByCustomer` và cập nhật `cancelTicketByCustomer` (`@Transactional`, khóa `findByIdForUpdate`, validate `CancelTicketInput.reason`, `CancelTicketInput.refundBankName`, `CancelTicketInput.refundAccountNumber`, `CancelTicketInput.refundAccountHolder`, `CancelTicketInput.expectedRefundPercentage`, cập nhật `Ticket.status`, `Ticket.paymentStatus`, `Ticket.refundAmount`, `Ticket.cancelReason`, `Ticket.cancelledAt`, `Ticket.refundBankName`, `Ticket.refundAccountNumber`, `Ticket.refundAccountHolder`, `Ticket.seatLockKey` theo `data-model.md`) trong `backend/src/main/java/com/sgu/busticket/service/TicketService.java`
- [X] T009 [US1] Bổ sung `@QueryMapping previewCancelTicket`, record `CancelTicketInput` và cập nhật `@MutationMapping cancelMyTicket` (kiểm tra JWT + quyền sở hữu qua `currentUser.requireLogin()`, ánh xạ lỗi chuẩn qua `GraphQlErrorResolver`) theo `contracts/graphql-api.md` trong `backend/src/main/java/com/sgu/busticket/graphql/BookingGraphQlController.java`
- [X] T010 [P] [US1] Nâng cấp cấu trúc hộp thoại `#cancelModal` (bảng tóm tắt số tiền dự kiến hoàn/phí hủy, khối cảnh báo khi bị chặn hủy, 3 ô nhập ngân hàng `refundBankName`/`refundAccountNumber`/`refundAccountHolder` và ô `cancelReason`) theo mục 1 của `contracts/ui-contracts.md` trong `frontend/my-tickets.html`
- [X] T011 [US1] Cập nhật luồng xem trước, validate, gửi `cancelMyTicket(ticketId, input)` (kèm `expectedRefundPercentage` và xử lý thông báo đổi bậc hoàn), hỗ trợ hủy vé `PENDING` mức hoàn 0đ và hiển thị chi tiết sau hủy trên danh sách vé theo mục 1 của `contracts/ui-contracts.md` trong `frontend/src/js/pages/my-tickets.js`

### Kiểm thử cho Kịch bản 1

- [X] T012 [P] [US1] Cập nhật bài test hiện có và bổ sung test tích hợp GraphQL cho `previewCancelTicket` & `cancelMyTicket` (mốc ≥ 24h, 4h–<24h, < 4h, chuyến đã khởi hành, `CHECKED_IN`, `PENDING`, thiếu/sai 3 trường ngân hàng, lệch bậc hoàn, vé của khách khác, nhả ghế tức thì) trong `backend/src/test/java/com/sgu/busticket/graphql/BookingGraphQlTest.java`
- [X] T013 [P] [US1] Viết unit test JS kiểm chứng `validateRefundBankInput`, `validateRefundNote`, `formatRefundBankSummary` và `calculateRefundPercentLabel` trong `frontend/tests/refund-policy.test.js`

**Điểm kiểm tra (Checkpoint)**: Kịch bản 1 (MVP) hoạt động hoàn chỉnh và kiểm thử độc lập thành công.

---

## Phase 4: Kịch bản Người dùng 2 — Nhân viên và Quản trị viên duyệt xác nhận hoàn tiền (Ưu tiên: P2)

**Mục tiêu**: Cung cấp màn hình duyệt hoàn tiền chuyên biệt cho `EMPLOYEE` và `ADMIN` để xem, tìm kiếm/lọc danh sách vé `REFUND_PENDING`/`REFUNDED`, xem đủ 3 trường ngân hàng và lý do hủy, xác nhận đã hoàn tiền (`REFUNDED`) kèm ghi chú/mã giao dịch tùy chọn, đồng thời đồng bộ quy tắc hủy vé vận hành `FR-017` và chống duyệt trùng.

**Kiểm thử độc lập**: Đăng nhập bằng `EMPLOYEE`, `ADMIN` và `CUSTOMER`; kiểm chứng `refundTickets`, `confirmRefund` (ghi chú tùy chọn, lưu `refundedAt`/`refundedBy`, chống duyệt trùng, chặn `CUSTOMER`), `cancelTicket` (`FR-017`) và giao diện `refunds.html`.

### Triển khai Backend & Frontend cho Kịch bản 2

- [X] T014 [US2] Triển khai `searchRefundTickets(keyword, paymentStatus)`, cập nhật `confirmRefund(ticketId, staffName, refundNote)` (`@Transactional` + khóa `findByIdForUpdate`, kiểm tra `Ticket.paymentStatus` là `REFUND_PENDING`, lưu `Ticket.refundedAt`, `Ticket.refundedBy`, `Ticket.refundNote` theo `data-model.md`) và cập nhật `cancelTicket(ticketId, reason)` áp dụng chính sách vận hành `FR-017` (chặn `CHECKED_IN`; ≥ 24h hoàn 100%, 4h–<24h hoàn 70%, < 4h hoàn 0đ giữ `PAID` không `REFUND_PENDING`) trong `backend/src/main/java/com/sgu/busticket/service/TicketService.java`
- [X] T015 [US2] Bổ sung `@QueryMapping refundTickets` và cập nhật `@MutationMapping cancelTicket`, `@MutationMapping confirmRefund` với kiểm tra JWT `currentUser.requireRole("EMPLOYEE", "ADMIN")` và truyền định danh người duyệt theo `contracts/graphql-api.md` trong `backend/src/main/java/com/sgu/busticket/controller/BusTicketGraphQLController.java`
- [X] T016 [P] [US2] Tạo màn hình duyệt hoàn tiền mới (thẻ tổng quan chờ hoàn/đã hoàn, bộ lọc `REFUND_PENDING`/`REFUNDED`/`ALL`, bảng đối soát 8 cột và hộp thoại `#confirmRefundModal` có ô `refundNote` tùy chọn) theo mục 2 của `contracts/ui-contracts.md` trong `frontend/refunds.html`
- [X] T017 [US2] Tạo module xử lý màn hình duyệt hoàn tiền (`requireRole('EMPLOYEE', 'ADMIN')`, tải/lọc `refundTickets`, nút sao chép nhanh số tài khoản, gửi `confirmRefund(ticketId, refundNote)` chống bấm đúp) theo mục 2 của `contracts/ui-contracts.md` trong `frontend/src/js/pages/refunds.js`
- [X] T018 [P] [US2] Thêm mục điều hướng **Duyệt hoàn tiền** (`refunds.html`, key `'refunds'`) cho cả vai trò `EMPLOYEE` và `ADMIN` theo mục 2.1 của `contracts/ui-contracts.md` trong `frontend/src/js/navbar.js`
- [X] T019 [P] [US2] Cập nhật modal xác nhận hoàn tiền (hiển thị số tiền hoàn, 3 trường ngân hàng và ô `refundNote` tùy chọn) cùng thông báo hủy vé vận hành `FR-017` theo mục 4 của `contracts/ui-contracts.md` trong `frontend/employee-tickets.html`
- [X] T020 [P] [US2] Cập nhật modal xác nhận hoàn tiền (hiển thị số tiền hoàn, 3 trường ngân hàng và ô `refundNote` tùy chọn) cùng modal hủy vé vận hành `FR-017` theo mục 4 của `contracts/ui-contracts.md` trong `frontend/admin-tickets.html`

### Kiểm thử cho Kịch bản 2

- [X] T021 [P] [US2] Bổ sung test tích hợp GraphQL cho `refundTickets`, `confirmRefund` (lưu `refundedAt`/`refundedBy`/`refundNote` tùy chọn, từ chối duyệt lặp khi đã `REFUNDED`, chặn `CUSTOMER` và ẩn danh) và `cancelTicket` vận hành (`FR-017` tại 3 mốc thời gian và chặn `CHECKED_IN`) trong `backend/src/test/java/com/sgu/busticket/graphql/StaffOperationsTest.java`

**Điểm kiểm tra (Checkpoint)**: Kịch bản 1 và Kịch bản 2 đều hoạt động hoàn chỉnh và kiểm thử độc lập thành công.

---

## Phase 5: Kịch bản Người dùng 3 — Quản trị viên theo dõi Doanh thu thực trên Admin Dashboard (Ưu tiên: P3)

**Mục tiêu**: Cập nhật công thức **Doanh thu thực** trên Admin Dashboard bằng `Tổng tiền vé đã thanh toán − Tổng số tiền hoàn trả` (gộp `REFUND_PENDING` + `REFUNDED`, loại trừ vé chưa thanh toán) cùng các chỉ số đối soát và áp dụng nhất quán cho doanh thu theo tuyến, chuyến, ngày và tháng.

**Kiểm thử độc lập**: Tạo tập vé mẫu gồm `PAID` chưa hủy, `PENDING` chưa thanh toán, `PAID` hủy hoàn 100% và `PAID` hủy hoàn 70% (`REFUND_PENDING`/`REFUNDED`), kiểm chứng `dashboard` trên backend và giao diện `admin-dashboard.html`.

### Triển khai Backend & Frontend cho Kịch bản 3

- [X] T022 [US3] Cập nhật `DashboardService.build()` và mở rộng record `DashboardData` (`DashboardData.totalRevenue`, `DashboardData.grossPaidRevenue`, `DashboardData.totalRefundAmount`, `DashboardData.pendingRefundAmount`, `DashboardData.completedRefundAmount`, `DashboardData.pendingRefundCount` theo `data-model.md`) dùng `Clock` UTC+7, tính Doanh thu thực từ tập vé đã thanh toán (`Ticket.paymentStatus` thuộc `PAID`/`REFUND_PENDING`/`REFUNDED`) trừ `Ticket.refundAmount` (áp dụng nhất quán cho `routeStats`, `tripStats`, `dailyRevenue`, `monthlyRevenue` theo `Ticket.paidAt` fallback `Ticket.bookingTime`) trong `backend/src/main/java/com/sgu/busticket/service/DashboardService.java`
- [X] T023 [US3] Cập nhật truy vấn `dashboard` và giao diện Admin Dashboard hiển thị **Doanh Thu Thực**, hàng thẻ đối soát (`grossPaidRevenue`, `totalRefundAmount`, `pendingRefundAmount`/`pendingRefundCount`, `completedRefundAmount`), nút dẫn nhanh tới `refunds.html` và nhãn doanh thu thực cho bảng/biểu đồ theo mục 3 của `contracts/ui-contracts.md` trong `frontend/admin-dashboard.html`

### Kiểm thử cho Kịch bản 3

- [X] T024 [P] [US3] Cập nhật bài test hiện có và bổ sung test tích hợp GraphQL cho `dashboard` xác minh Doanh thu thực (vé `PAID`, vé `PENDING` = 0, vé hủy hoàn 100% = 0, vé hủy hoàn 70% giữ 30% phí, vé `REFUND_PENDING` & `REFUNDED`, `routeStats`, `tripStats`, `dailyRevenue`, `monthlyRevenue` và phân quyền chỉ `ADMIN`) trong `backend/src/test/java/com/sgu/busticket/graphql/AdminGraphQlTest.java`

**Điểm kiểm tra (Checkpoint)**: Toàn bộ 3 Kịch bản Người dùng (US1, US2, US3) đều hoàn thiện và kiểm thử độc lập thành công.

---

## Phase 6: Hoàn thiện & Kiểm định Cổng Chất lượng (Polish & Cross-Cutting Concerns)

**Mục đích**: Rà soát tính nhất quán xuyên suốt `backend/`, `frontend/`, SQL mẫu và xác minh toàn bộ cổng chất lượng tự động.

- [X] T025 [P] Rà soát và tinh chỉnh hiển thị trạng thái vé/hoàn tiền dùng chung (nếu cần đồng bộ nhãn badge `REFUND_PENDING`/`REFUNDED`) trong `frontend/src/js/format.js`
- [X] T026 Chạy toàn bộ bộ test tự động backend (`cd backend && .\mvnw.cmd test`) và xác minh 100% pass không có lỗi hồi quy tại thư mục `backend/`
- [X] T027 [P] Chạy toàn bộ unit test và build kiểm tra đóng gói Vite (`cd frontend && npm test && npm run build`) xác nhận trang mới `refunds.html` và toàn bộ giao diện build thành công tại thư mục `frontend/`
- [X] T028 Rà soát cuối cùng theo các kịch bản E2E trong `specs/001-ticket-cancellation-refund/quickstart.md` và đối chiếu cột bảng `tickets` giữa `backend/src/main/java/com/sgu/busticket/entity/Ticket.java` và `bus_ticket_db_backup.sql`

---

## Phụ thuộc & Thứ tự Thực thi

### Phụ thuộc giữa các Giai đoạn (Phase)

- **Phase 1 (Setup)**: Không có phụ thuộc — có thể bắt đầu ngay.
- **Phase 2 (Foundational)**: Phụ thuộc hoàn tất `T001` (nếu cần) — **CHẶN** toàn bộ các Kịch bản Người dùng (Phase 3–5).
- **Phase 3 (US1 — P1)**, **Phase 4 (US2 — P2)**, **Phase 5 (US3 — P3)**:
  - Đều phụ thuộc hoàn tất Phase 2 (`T004`–`T007`).
  - Lưu ý cùng sửa `TicketService.java` giữa `T008` (US1) và `T014` (US2): nếu làm tuần tự theo ưu tiên `P1 → P2 → P3` thì `T014` chạy sau `T008`; trong khi đó US3 (`T022` trên `DashboardService.java`) hoàn toàn độc lập với US1/US2 ở tầng mã nguồn.
- **Phase 6 (Polish)**: Phụ thuộc hoàn tất tất cả các Kịch bản Người dùng đã chọn.

### Thứ tự nội bộ trong từng Kịch bản

1. Service / nghiệp vụ cốt lõi (`TicketService`, `DashboardService`) → GraphQL Controller (`BookingGraphQlController`, `BusTicketGraphQLController`).
2. Giao diện HTML (`my-tickets.html`, `refunds.html`, `admin-dashboard.html`) → Module JS trang (`my-tickets.js`, `refunds.js`) và đồng bộ thanh điều hướng/trang phụ (`navbar.js`, `employee-tickets.html`, `admin-tickets.html`).
3. Kiểm thử tích hợp GraphQL và unit test JS xác nhận đạt toàn bộ tiêu chí nghiệm thu của kịch bản.

### Cơ hội Thực thi Song song (Parallel Opportunities)

- **Phase 1**: `T001`, `T002`, `T003` hoàn toàn độc lập, chạy song song được.
- **Phase 2**: Sau khi chốt danh sách 6 cột trong `T004`, có thể chạy song song `T005` (`bus_ticket_db_backup.sql`), `T006` (`TicketRepository.java`) và `T007` (`schema.graphqls`).
- **Phase 3 (US1)**: `T010` (`my-tickets.html`) và `T013` (`refund-policy.test.js`) có thể chạy song song với `T008`–`T009` (backend); `T012` và `T013` chạy song song sau khi hoàn tất code.
- **Phase 4 (US2)**: `T016` (`refunds.html`), `T018` (`navbar.js`), `T019` (`employee-tickets.html`), `T020` (`admin-tickets.html`) có thể làm song song với `T014`–`T015` (backend).
- **Phase 5 (US3)**: Có thể triển khai song song với Phase 4 vì chạm các tệp hoàn toàn khác (`DashboardService.java`, `admin-dashboard.html`, `AdminGraphQlTest.java`).
- **Phase 6**: `T026` (test backend) và `T027` (test + build frontend) chạy song song được.

---

## Ví dụ Thực thi Song song

### Kịch bản 1 (US1)
```text
# Sau khi xong Phase 2, chạy song song các tệp không trùng nhau:
- T008: Chính sách hủy 3 mốc & preview/cancel trong backend/src/main/java/com/sgu/busticket/service/TicketService.java
- T010: Nâng cấp modal #cancelModal trong frontend/my-tickets.html
- T013: Unit test helper validate trong frontend/tests/refund-policy.test.js

# Tiếp theo:
- T009 (BookingGraphQlController.java) + T011 (my-tickets.js) → T012 (BookingGraphQlTest.java)
```

### Kịch bản 2 (US2)
```text
# Chạy song song backend và các trang frontend độc lập:
- T014 → T015: TicketService.java & BusTicketGraphQLController.java
- T016: frontend/refunds.html
- T018: frontend/src/js/navbar.js
- T019: frontend/employee-tickets.html
- T020: frontend/admin-tickets.html

# Tiếp theo:
- T017 (frontend/src/js/pages/refunds.js) + T021 (StaffOperationsTest.java)
```

---

## Chiến lược Triển khai

### Ưu tiên MVP (Chỉ Kịch bản 1 trước)
1. Hoàn tất **Phase 1 (Setup)** và **Phase 2 (Foundational)**.
2. Hoàn tất **Phase 3 (US1 — P1)** gồm `T008`–`T013`.
3. **Dừng và xác minh độc lập**: chạy `BookingGraphQlTest` + `npm test` + kiểm thử giao diện `my-tickets.html`. Lúc này hệ thống đã có giá trị MVP hoàn chỉnh cho khách hàng tự hủy vé minh bạch và nhả ghế tức thì.

### Giao hàng Tăng dần (Incremental Delivery)
1. Setup + Foundational (`T001`–`T007`) → Nền tảng sẵn sàng.
2. Thêm **US1** (`T008`–`T013`) → Kiểm thử độc lập → MVP hoàn chỉnh.
3. Thêm **US2** (`T014`–`T021`) → Kiểm thử độc lập → Khép kín quy trình duyệt hoàn tiền cho `EMPLOYEE`/`ADMIN`.
4. Thêm **US3** (`T022`–`T024`) → Kiểm thử độc lập → Hoàn thiện báo cáo Doanh thu thực cho `ADMIN`.
5. Chạy **Phase 6** (`T025`–`T028`) → Xác minh xanh 100% cổng kiểm thử backend, frontend và đồng bộ SQL mẫu.

---

## Lưu ý

- Mọi tác vụ đánh dấu `[P]` thao tác trên tệp riêng biệt, không xung đột chỉnh sửa đồng thời.
- Giữ nguyên tương thích ngược cho các luồng đặt vé online, thanh toán VNPay giả lập, Google OAuth2 và bán vé tại quầy hiện có.
- Không thêm bất kỳ tệp Thymeleaf nào vào `backend/`; toàn bộ giao diện mới và cập nhật nằm trong `frontend/`.
- Không hardcode bí mật hay biến môi trường mới; không thay đổi cấu hình bảo mật ngoài phạm vi tính năng.
