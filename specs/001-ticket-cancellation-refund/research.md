# Nghiên cứu Kỹ thuật: Hủy vé và Hoàn tiền tự động

**Tính năng**: `001-ticket-cancellation-refund`  
**Ngày tạo**: 2026-11-28  
**Tham chiếu**: [spec.md](spec.md)

Tài liệu này tổng hợp các quyết định kỹ thuật quan trọng dựa trên phân tích codebase hiện có (`backend/`, `frontend/`, `bus_ticket_db_backup.sql`) và Hiến pháp dự án (`.specify/memory/constitution.md`) nhằm bảo đảm toàn vẹn dữ liệu, tương thích ngược và tuân thủ phân quyền 3 vai trò.

---

## 1. Quản lý thời gian, múi giờ Việt Nam và chống lệch mốc khi mở hộp thoại

- **Quyết định**:
  - Chuẩn hóa toàn bộ phép tính thời gian trong `TicketService` và `DashboardService` theo múi giờ cố định `ZoneId.of("Asia/Ho_Chi_Minh")` (UTC+7), thông qua `Clock` có thể inject (mặc định `Clock.system(ZoneId.of("Asia/Ho_Chi_Minh"))`).
  - Tính khoảng thời gian còn lại trước giờ khởi hành bằng `Duration.between(nowVn, trip.getDepartureTime())` ở độ chính xác giây (`seconds >= 86400` cho mốc `≥ 24 giờ`; `14400 <= seconds < 86400` cho mốc `4 giờ đến < 24 giờ`; `seconds < 14400` cho mốc `< 4 giờ`).
  - Quy tắc làm tròn số tiền hoàn 70%: `totalPrice.multiply(BigDecimal.valueOf(70)).divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)` (đơn vị VNĐ nguyên, quy đổi `scale(2)` tương thích cột `DECIMAL(12,2)`).
  - Chống lệch bậc hoàn giữa lúc mở hộp thoại xác nhận và lúc bấm gửi (`FR-008`): cung cấp Query `previewCancelTicket(ticketId)` để frontend nhận kết quả tính toán chuẩn từ backend; khi gọi `cancelMyTicket(ticketId, input)`, frontend gửi kèm `expectedRefundPercentage` (tùy chọn). Nếu bậc hoàn tại thời điểm thực thi ở backend giảm so với `expectedRefundPercentage` (ví dụ từ `100` xuống `70`), backend từ chối với lỗi nghiệp vụ rõ ràng để giao diện tự tải lại preview mới và yêu cầu khách xác nhận lại.
- **Lý do**:
  - Đáp ứng Hiến pháp Nguyên tắc IV (múi giờ thống nhất `Asia/Ho_Chi_Minh`, không phụ thuộc đồng hồ máy khách) và giúp kiểm thử tự động trong `GraphQlTestSupport` hoàn toàn xác định (không bị lỗi theo giờ chạy test, khắc phục điểm dễ lệch của `createTrip()` dùng `LocalDate.now().plusDays(1).atTime(8, 0)`).
  - Bảo vệ quyền lợi khách hàng tại ranh giới 24 giờ và 4 giờ theo đúng `FR-008`.
- **Phương án thay thế đã cân nhắc**:
  - *Tính mốc hoàn ở frontend rồi gửi số tiền lên backend*: Bị loại vì mất an toàn (client có thể sửa giờ máy hoặc gửi giả mạo số tiền hoàn).
  - *Chỉ kiểm tra lại ở backend mà không báo đổi bậc hoàn*: Bị loại vì không thỏa `FR-008` (khách thấy hoàn 100% nhưng thực tế chỉ nhận 70% mà không được xác nhận lại).

---

## 2. Chống xung đột đồng thời khi hủy vé và xác nhận hoàn tiền

- **Quyết định**:
  - Bổ sung phương thức khóa bi quan `@Lock(LockModeType.PESSIMISTIC_WRITE)` trên `TicketRepository.findByIdForUpdate(Long id)` (`SELECT ... FOR UPDATE`) và gắn `@Transactional` cho các thao tác ghi trạng thái: `cancelTicketByCustomer`, `cancelTicket`, `confirmRefund`.
  - Việc giải phóng ghế tiếp tục tận dụng cơ chế sẵn có trên `Ticket.@PreUpdate`: khi `status` chuyển thành `CANCELLED`, `seatLockKey` tự động chuyển thành `null` (MySQL/H2 cho phép nhiều `NULL` trong unique index) và `countBookedSeats` / `bookedSeats` tự động loại trừ vé `CANCELLED`, nhả ghế ngay trong cùng transaction.
- **Lý do**:
  - Đảm bảo hai nhân viên bấm `confirmRefund` cùng lúc hoặc khách bấm đúp `cancelMyTicket` không bao giờ gây duyệt trùng hoặc ghi đè dữ liệu (`FR-013`, Trường hợp biên).
  - Hoạt động đồng nhất trên cả MySQL 8 (InnoDB) lẫn H2 trong bộ test tích hợp mà không cần thêm hạ tầng khóa phân tán ngoài.
- **Phương án thay thế đã cân nhắc**:
  - *Optimistic locking (`@Version`)*: Phải thêm cột `version` vào bảng `tickets` và xử lý retry/ánh xạ `ObjectOptimisticLockingFailureException` cho mọi mutation khác chạm vào `Ticket` (check-in, payment, scheduler). Khóa bi quan theo dòng `id` đơn giản hơn, không đụng cấu trúc khóa của các luồng cũ và an toàn tuyệt đối cho các thao tác đơn lẻ theo `ticketId`.

---

## 3. Tương thích ngược GraphQL Schema và chiến lược mở rộng

- **Quyết định**:
  - Giữ nguyên toàn bộ tên Query/Mutation/Field hiện có trong `backend/src/main/resources/graphql/schema.graphqls` và chỉ mở rộng theo hướng cộng thêm (additive):
    - `Ticket`: thêm các trường nullable (`cancelReason`, `cancelledAt`, `refundBankName`, `refundAccountNumber`, `refundAccountHolder`, `refundedAt`, `refundedBy`, `refundNote`, `paidAt`).
    - `Dashboard`: giữ nguyên `totalRevenue` (nay mang giá trị Doanh thu thực) cùng tất cả trường cũ; bổ sung `grossPaidRevenue`, `totalRefundAmount`, `pendingRefundAmount`, `completedRefundAmount`, `pendingRefundCount`.
    - `cancelMyTicket(ticketId: ID!, input: CancelTicketInput): Ticket!`: tham số `input` là optional ở mức chữ ký GraphQL (không gây lỗi parse cho query cũ), nhưng tầng Service bắt buộc nhập đủ 3 trường ngân hàng khi vé là `PAID` có tiền hoàn > 0 (`FR-005`).
    - `confirmRefund(ticketId: ID!, refundNote: String): Ticket`: `refundNote` là optional, tương thích 100% với lời gọi cũ `confirmRefund(ticketId: $id)`.
    - `cancelTicket(ticketId: ID!, reason: String): Ticket`: `reason` là optional, tương thích 100% với lời gọi cũ.
    - Bổ sung mới: `previewCancelTicket(ticketId: ID!): CancelPreview!` và `refundTickets(keyword: String, paymentStatus: String): [Ticket!]!`.
- **Lý do**:
  - Tuân thủ Hiến pháp Nguyên tắc V (duy trì tương thích ngược với `schema.graphqls` và các trang hiện có như `employee-tickets.html`, `admin-tickets.html`).
  - Lưu ý chuyển đổi test hiện có: bài test `BookingGraphQlTest.cancelMyTicket_paidTicket_setsRefundPending` đang gọi `cancelMyTicket` cho vé `PAID` không truyền thông tin ngân hàng — cần cập nhật bài test này để truyền `CancelTicketInput` hợp lệ (phù hợp với quy định mới `FR-005`) và bổ sung test kiểm chứng từ chối khi thiếu thông tin ngân hàng.
- **Phương án thay thế đã cân nhắc**:
  - *Tạo mutation mới `cancelMyTicketWithRefund` và giữ nguyên hành vi cũ của `cancelMyTicket`*: Bị loại vì để lại lỗ hổng cho phép client gọi mutation cũ để lách chính sách 4 giờ và lách nhập tài khoản ngân hàng.

---

## 4. Công thức Doanh thu thực trên Admin Dashboard

- **Quyết định**:
  - Định nghĩa tập vé đã hoàn tất thanh toán (`isPaidLifecycle`): `paymentStatus` thuộc `{"PAID", "REFUND_PENDING", "REFUNDED"}` và `totalPrice != null`.
  - Định nghĩa số tiền hoàn trả của một vé (`effectiveRefundAmount`): nếu `paymentStatus` thuộc `{"REFUND_PENDING", "REFUNDED"}` và `refundAmount != null` thì lấy `refundAmount`, ngược lại bằng `0`.
  - Định nghĩa doanh thu thực của từng vé (`netTicketRevenue`): `max(0, totalPrice - effectiveRefundAmount)`.
  - Các chỉ số tổng hợp trên `Dashboard`:
    - `grossPaidRevenue` = tổng `totalPrice` của các vé thuộc `isPaidLifecycle`.
    - `pendingRefundAmount` = tổng `effectiveRefundAmount` của vé `REFUND_PENDING`.
    - `completedRefundAmount` = tổng `effectiveRefundAmount` của vé `REFUNDED`.
    - `totalRefundAmount` = `pendingRefundAmount + completedRefundAmount`.
    - `totalRevenue` (Doanh thu thực) = `max(0, grossPaidRevenue - totalRefundAmount)`.
    - `pendingRefundCount` = số lượng vé `REFUND_PENDING`.
  - Áp dụng thống nhất `netTicketRevenue` cho `routeStats.revenue`, `tripStats.revenue`, `dailyRevenue` (14 ngày gần nhất theo `paidAt != null ? paidAt : bookingTime` theo múi giờ VN) và `monthlyRevenue` (12 tháng gần nhất). Riêng `tripStats.sold` và `fillRate` vẫn tính theo số ghế đang giữ/đặt (`status != CANCELLED`) để phản ánh chính xác tỷ lệ lấp đầy ghế trên xe.
- **Lý do**:
  - Khớp tuyệt đối công thức `FR-014`, `FR-015` và quyết định Q1 (gộp `REFUND_PENDING` + `REFUNDED`).
  - Khắc phục lỗi cũ của `DashboardService` (trước đây cộng cả vé `PENDING` chưa thanh toán và tính `tripStats.revenue = price * sold`, bỏ sót 30% phí hủy giữ lại).
  - Gắn `netTicketRevenue` vào ngày thanh toán/đặt vé đảm bảo biểu đồ ngày/tháng không bao giờ xuất hiện giá trị âm bất thường.
- **Phương án thay thế đã cân nhắc**:
  - *Trừ tiền hoàn vào ngày `cancelledAt` trên biểu đồ ngày*: Bị loại vì có thể tạo cột doanh thu âm trong những ngày không bán được vé mới, gây khó hiểu trên biểu đồ đường/cột có trục `beginAtZero: true`.

---

## 5. Tổ chức màn hình duyệt hoàn tiền và giao diện Frontend

- **Quyết định**:
  - Tuân thủ kiến trúc Multi-Page App thuần (Vite + HTML5 + ES Modules + Bootstrap 5) của `frontend/`, không thêm bất kỳ file Thymeleaf nào vào `backend/`.
  - Tạo trang chuyên biệt `frontend/refunds.html` + `frontend/src/js/pages/refunds.js` (tự động được `frontend/vite.config.js` gom vào bundle khi build).
  - Cấp quyền giao diện `requireRole('EMPLOYEE', 'ADMIN')` kết hợp kiểm tra JWT ở backend (`currentUser.requireRole("EMPLOYEE", "ADMIN")`).
  - Gắn liên kết điều hướng **Duyệt hoàn tiền** (`refunds.html`) trong `frontend/src/js/navbar.js` cho cả `EMPLOYEE` (trên thanh menu chính) và `ADMIN` (trong menu "Quản lý hệ thống" và nút truy cập nhanh trên `admin-dashboard.html`).
  - Cập nhật đồng bộ các trang hiện có:
    - `frontend/my-tickets.html` & `frontend/src/js/pages/my-tickets.js`: tích hợp `previewCancelTicket`, hộp thoại hủy vé mới (hiển thị chính sách, số tiền dự kiến hoàn, lý do hủy, 3 trường ngân hàng cho vé `PAID`; xác nhận hoàn 0đ cho vé `PENDING`; hiển thị chặn/thông báo cho vé `< 4h` hoặc `CHECKED_IN`; hiển thị chi tiết hoàn tiền trên vé đã hủy).
    - `frontend/admin-dashboard.html`: hiển thị **Doanh thu thực**, đối soát Tổng thu/Tổng hoàn/Chờ hoàn/Đã hoàn và liên kết nhanh sang `refunds.html`.
    - `frontend/employee-tickets.html` & `frontend/admin-tickets.html`: cập nhật modal xác nhận hoàn tiền (hiển thị thông tin ngân hàng + ô `refundNote` tùy chọn) và modal hủy vé vận hành phù hợp `FR-017`.
  - Tách các hàm thuần túy xử lý hiển thị/validate phía client (ví dụ kiểm tra 3 trường ngân hàng, định dạng thông tin chính sách hủy) vào module `frontend/src/js/refund-policy.js` để dễ viết unit test với `node --test`.
- **Lý do**:
  - Giữ đúng phong cách, cấu trúc file và quy trình build/test của codebase `frontend/` hiện có (Hiến pháp Nguyên tắc I & V).
- **Phương án thay thế đã cân nhắc**:
  - *Chỉ thêm bộ lọc `REFUND_PENDING` vào `employee-tickets.html` mà không tạo trang riêng*: Bị loại vì không đáp ứng yêu cầu bổ sung màn hình duyệt hoàn tiền riêng biệt cho cả `EMPLOYEE` và `ADMIN` với bảng đối soát chuyên sâu (tài khoản ngân hàng, lý do hủy, lịch sử duyệt).

---

## 6. Đồng bộ lược đồ CSDL và file SQL mẫu (`bus_ticket_db_backup.sql`)

- **Quyết định**:
  - Bổ sung 6 cột nullable mới vào thực thể `Ticket` (`backend/src/main/java/com/sgu/busticket/entity/Ticket.java`) và cập nhật đồng bộ `CREATE TABLE tickets` + dữ liệu `INSERT INTO tickets` trong `bus_ticket_db_backup.sql`:
    - `refund_bank_name` (`varchar(100) DEFAULT NULL`)
    - `refund_account_number` (`varchar(30) DEFAULT NULL`)
    - `refund_account_holder` (`varchar(100) DEFAULT NULL`)
    - `refunded_at` (`datetime(6) DEFAULT NULL`)
    - `refunded_by` (`varchar(100) DEFAULT NULL`)
    - `refund_note` (`varchar(255) DEFAULT NULL`)
  - Cập nhật 2 bản ghi mẫu `REFUND_PENDING` hiện có trong `bus_ticket_db_backup.sql` có đầy đủ thông tin tài khoản nhận hoàn mẫu hợp lệ để màn hình duyệt hoàn tiền hiển thị dữ liệu trực quan ngay khi khởi chạy Docker mới.
- **Lý do**:
  - Đáp ứng yêu cầu người dùng ("đồng bộ cả file SQL mẫu nếu thêm cột mới") và Hiến pháp Nguyên tắc V.
  - Vì tất cả cột mới đều nullable và ứng dụng dùng `spring.jpa.hibernate.ddl-auto=update`, các môi trường MySQL đã chạy từ trước tự nâng cấp schema an toàn không mất dữ liệu cũ.
