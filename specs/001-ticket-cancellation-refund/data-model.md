# Mô hình Dữ liệu: Hủy vé và Hoàn tiền tự động

**Tính năng**: `001-ticket-cancellation-refund`  
**Ngày tạo**: 2026-11-28  
**Tham chiếu**: [spec.md](spec.md) | [research.md](research.md)

---

## 1. Mở rộng Thực thể `Ticket` (bảng `tickets`)

Thực thể `com.sgu.busticket.entity.Ticket` giữ nguyên toàn bộ 22 cột hiện có và bổ sung 6 cột nullable phục vụ lưu trữ thông tin tài khoản nhận hoàn và dấu vết duyệt hoàn tiền:

| Thuộc tính Java | Cột MySQL | Kiểu dữ liệu | Bắt buộc | Mô tả & Quy tắc |
| --- | --- | --- | --- | --- |
| `refundBankName` | `refund_bank_name` | `VARCHAR(100)` | Nullable | Tên ngân hàng nhận hoàn tiền do khách cung cấp khi hủy vé `PAID` (khi nhập: 2–100 ký tự sau `trim`) |
| `refundAccountNumber` | `refund_account_number` | `VARCHAR(30)` | Nullable | Số tài khoản ngân hàng nhận hoàn tiền (khi nhập: 6–30 ký tự chỉ gồm chữ/số, không chứa khoảng trắng) |
| `refundAccountHolder` | `refund_account_holder` | `VARCHAR(100)` | Nullable | Tên chủ tài khoản nhận hoàn tiền (khi nhập: 2–100 ký tự sau `trim`) |
| `refundedAt` | `refunded_at` | `DATETIME(6)` | Nullable | Thời điểm nhân viên/quản trị viên xác nhận hoàn tiền (`Asia/Ho_Chi_Minh`) |
| `refundedBy` | `refunded_by` | `VARCHAR(100)` | Nullable | Họ tên / tên đăng nhập của `EMPLOYEE` hoặc `ADMIN` đã xác nhận hoàn tiền |
| `refundNote` | `refund_note` | `VARCHAR(255)` | Nullable | Mã giao dịch chuyển khoản hoặc ghi chú hoàn tiền tùy chọn (tối đa 255 ký tự sau `trim`) |

### Các cột hiện có liên quan trực tiếp (giữ nguyên tên & kiểu)

| Thuộc tính Java | Cột MySQL | Vai trò trong tính năng |
| --- | --- | --- |
| `status` | `status` (`VARCHAR(25)`) | `PENDING_PAYMENT`, `BOOKED`, `CHECKED_IN`, `CANCELLED` |
| `paymentStatus` | `payment_status` (`VARCHAR(25)`) | `PENDING`, `PAID`, `EXPIRED`, `REFUND_PENDING`, `REFUNDED` |
| `totalPrice` | `total_price` (`DECIMAL(12,2)`) | Giá vé gốc làm cơ sở tính mức hoàn (100% / 70%) và Tổng tiền vé đã thanh toán |
| `refundAmount` | `refund_amount` (`DECIMAL(12,2)`) | Số tiền hoàn được tính tự động (0 với vé `PENDING` hoặc hủy vận hành `< 4h`; 100% hoặc 70% với vé `PAID`) |
| `cancelReason` | `cancel_reason` (`VARCHAR(255)`) | Lý do hủy vé (tối đa 255 ký tự; mặc định `"Khách hàng chủ động hủy vé"` hoặc `"Nhân viên/Admin hủy vé"` nếu bỏ trống) |
| `cancelledAt` | `cancelled_at` (`DATETIME(6)`) | Thời điểm hủy vé chuẩn theo múi giờ `Asia/Ho_Chi_Minh` |
| `paidAt` | `paid_at` (`DATETIME(6)`) | Thời điểm hoàn tất thanh toán (dùng ưu tiên cho trục thời gian biểu đồ Doanh thu thực, fallback `bookingTime`) |
| `seatLockKey` | `seat_lock_key` (`VARCHAR(50) UNIQUE`) | Tự động đặt về `NULL` tại `@PreUpdate` khi `status = CANCELLED`, giúp nhả ghế tức thì và an toàn tuyệt đối |

### Quan hệ thực thể
- `Ticket` `N:1` `Trip` (`trip_id`, `NOT NULL`) — cung cấp `departureTime` để tính khoảng thời gian còn lại trước khởi hành và tập ghế trống của chuyến.
- `Ticket` `N:1` `User` (`user_id`, nullable với vé bán tại quầy `OFFLINE`) — dùng xác minh quyền sở hữu khi `CUSTOMER` gọi `previewCancelTicket` và `cancelMyTicket`.

---

## 2. Các đối tượng giá trị (DTO / Record) không lưu bảng riêng

### 2.1. `CancelPreview` (kết quả xem trước chính sách hủy vé)

| Trường | Kiểu | Mô tả |
| --- | --- | --- |
| `ticketId` | `Long` | ID vé được kiểm tra |
| `ticketCode` | `String` | Mã vé |
| `canCancel` | `boolean` | `true` nếu khách được phép tự hủy tại thời điểm hiện tại |
| `blockReason` | `String` (nullable) | Lý do chặn nếu `canCancel = false` (ví dụ dưới 4 giờ, đã khởi hành, đã `CHECKED_IN`, đã `CANCELLED`) |
| `paymentStatus` | `String` | Trạng thái thanh toán hiện tại (`PAID`, `PENDING`, ...) |
| `hoursBeforeDeparture` | `double` | Số giờ còn lại trước giờ khởi hành theo giờ Việt Nam (làm tròn 2 chữ số thập phân để hiển thị) |
| `originalPrice` | `BigDecimal` | Giá vé gốc |
| `refundPercentage` | `int` | Tỷ lệ hoàn tiền áp dụng: `100`, `70`, hoặc `0` |
| `feePercentage` | `int` | Tỷ lệ phí hủy áp dụng: `0`, `30`, hoặc `0` (khi vé `PENDING` chưa thanh toán) |
| `refundAmount` | `BigDecimal` | Số tiền dự kiến hoàn (làm tròn nguyên VNĐ) |
| `feeAmount` | `BigDecimal` | Số tiền phí hủy (chỉ tính với vé `PAID`: `originalPrice - refundAmount`; bằng `0` với vé `PENDING`) |
| `requiresRefundAccount` | `boolean` | `true` khi vé là `PAID` và `refundAmount > 0` |
| `policySummary` | `String` | Mô tả dễ hiểu về mức chính sách đang áp dụng |

### 2.2. `CancelTicketInput` (dữ liệu khách gửi khi xác nhận hủy vé)

| Trường | Kiểu | Quy tắc validate (Backend) |
| --- | --- | --- |
| `reason` | `String` (optional) | Sau `trim`: tối đa 255 ký tự; nếu rỗng/null dùng mặc định `"Khách hàng chủ động hủy vé"` |
| `refundBankName` | `String` (conditional) | Bắt buộc khi `PAID` & `refundAmount > 0`; sau `trim` dài 2–100 ký tự |
| `refundAccountNumber` | `String` (conditional) | Bắt buộc khi `PAID` & `refundAmount > 0`; sau `trim` bỏ dấu cách kiểm tra regex `^[A-Za-z0-9]{6,30}$` |
| `refundAccountHolder` | `String` (conditional) | Bắt buộc khi `PAID` & `refundAmount > 0`; sau `trim` dài 2–100 ký tự |
| `expectedRefundPercentage` | `Integer` (optional) | Nếu truyền lên và lớn hơn tỷ lệ hoàn thực tế tại thời điểm xử lý → từ chối kèm thông báo bậc hoàn đã thay đổi (`FR-008`) |

### 2.3. Mở rộng `DashboardService.DashboardData`

Giữ nguyên toàn bộ trường hiện có và bổ sung 5 trường tài chính đối soát:

| Trường | Kiểu | Công thức tính |
| --- | --- | --- |
| `totalRevenue` *(đã có — cập nhật công thức)* | `BigDecimal` | `max(0, grossPaidRevenue - totalRefundAmount)` (**Doanh thu thực**) |
| `grossPaidRevenue` *(mới)* | `BigDecimal` | Tổng `totalPrice` của mọi vé có `paymentStatus ∈ {PAID, REFUND_PENDING, REFUNDED}` |
| `totalRefundAmount` *(mới)* | `BigDecimal` | `pendingRefundAmount + completedRefundAmount` |
| `pendingRefundAmount` *(mới)* | `BigDecimal` | Tổng `refundAmount` của các vé có `paymentStatus = REFUND_PENDING` |
| `completedRefundAmount` *(mới)* | `BigDecimal` | Tổng `refundAmount` của các vé có `paymentStatus = REFUNDED` |
| `pendingRefundCount` *(mới)* | `long` | Số lượng vé có `paymentStatus = REFUND_PENDING` |

---

## 3. Sơ đồ chuyển đổi trạng thái Vé & Thanh toán

```mermaid
stateDiagram-v2
    [*] --> PENDING_PAYMENT_PENDING: Đặt vé online (giữ ghế 10 phút)
    [*] --> BOOKED_PAID: Bán vé tại quầy (POS)

    PENDING_PAYMENT_PENDING --> BOOKED_PAID: Thanh toán thành công (VNPay)
    PENDING_PAYMENT_PENDING --> CANCELLED_EXPIRED: Hết hạn 10 phút / Hủy đơn chờ thanh toán
    PENDING_PAYMENT_PENDING --> CANCELLED_PENDING: Khách/NV hủy 1 vé chưa thanh toán (refund = 0, nhả ghế)

    BOOKED_PAID --> CHECKED_IN_PAID: Nhân viên soát vé (Check-in)
    BOOKED_PAID --> CANCELLED_REFUND_PENDING: Hủy trước >= 24h (hoàn 100%) hoặc 4h..<24h (hoàn 70%)\nNhả ghế ngay + lưu 3 trường ngân hàng (nếu khách hủy)
    BOOKED_PAID --> CANCELLED_PAID_NO_REFUND: Chỉ EMPLOYEE/ADMIN hủy khi < 4h\n(refund = 0, nhả ghế ngay, không REFUND_PENDING)

    CANCELLED_REFUND_PENDING --> CANCELLED_REFUNDED: EMPLOYEE/ADMIN xác nhận đã hoàn tiền\n(lưu refundedAt, refundedBy, refundNote tùy chọn)

    CHECKED_IN_PAID --> CHECKED_IN_PAID: Chặn mọi yêu cầu hủy (Khách & NV/Admin)
```

### Bảng ma trận quy tắc chuyển trạng thái khi hủy vé

| Vai trò thực hiện | Trạng thái vé & thanh toán hiện tại | Thời gian còn lại (`Δt` theo UTC+7) | Kết quả | `status` sau | `paymentStatus` sau | `refundAmount` | Nhả ghế |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `CUSTOMER` | `CHECKED_IN` / `CANCELLED` | Bất kỳ | **Chặn** (`BAD_REQUEST`) | Không đổi | Không đổi | Không đổi | Không |
| `CUSTOMER` | `BOOKED` + `PAID` | `Δt < 4 giờ` (hoặc đã chạy) | **Chặn** (`BAD_REQUEST`) | Không đổi | Không đổi | Không đổi | Không |
| `CUSTOMER` | `BOOKED` + `PAID` | `4h ≤ Δt < 24h` | **Cho phép** (bắt buộc 3 trường NH) | `CANCELLED` | `REFUND_PENDING` | `round(70% × totalPrice)` | Có (ngay) |
| `CUSTOMER` | `BOOKED` + `PAID` | `Δt ≥ 24h` | **Cho phép** (bắt buộc 3 trường NH) | `CANCELLED` | `REFUND_PENDING` | `100% × totalPrice` | Có (ngay) |
| `CUSTOMER` | `PENDING_PAYMENT` / `PENDING` | `Δt < 4 giờ` | **Chặn** (`BAD_REQUEST`) | Không đổi | Không đổi | Không đổi | Không |
| `CUSTOMER` | `PENDING_PAYMENT` / `PENDING` | `Δt ≥ 4h` | **Cho phép** (không bắt buộc NH) | `CANCELLED` | Giữ `PENDING` (không `REFUND_PENDING`) | `0` | Có (ngay) |
| `EMPLOYEE` / `ADMIN` | `CHECKED_IN` | Bất kỳ | **Chặn** (`BAD_REQUEST`) | Không đổi | Không đổi | Không đổi | Không |
| `EMPLOYEE` / `ADMIN` | `BOOKED` + `PAID` | `Δt ≥ 24h` | **Cho phép** | `CANCELLED` | `REFUND_PENDING` | `100% × totalPrice` | Có (ngay) |
| `EMPLOYEE` / `ADMIN` | `BOOKED` + `PAID` | `4h ≤ Δt < 24h` | **Cho phép** | `CANCELLED` | `REFUND_PENDING` | `round(70% × totalPrice)` | Có (ngay) |
| `EMPLOYEE` / `ADMIN` | `BOOKED` + `PAID` | `Δt < 4h` | **Cho phép** (`FR-017`) | `CANCELLED` | Giữ `PAID` (không `REFUND_PENDING`) | `0` | Có (ngay) |
| `EMPLOYEE` / `ADMIN` | `PENDING_PAYMENT` / `PENDING` | Bất kỳ | **Cho phép** | `CANCELLED` | Giữ `PENDING` | `0` | Có (ngay) |

---

## 4. Đồng bộ tệp SQL mẫu (`bus_ticket_db_backup.sql`)

Cập nhật bảng `tickets` trong `bus_ticket_db_backup.sql`:
1. Bổ sung 6 cột sau vào câu lệnh `CREATE TABLE tickets`:
   - `refund_bank_name varchar(100) DEFAULT NULL`
   - `refund_account_number varchar(30) DEFAULT NULL`
   - `refund_account_holder varchar(100) DEFAULT NULL`
   - `refunded_at datetime(6) DEFAULT NULL`
   - `refunded_by varchar(100) DEFAULT NULL`
   - `refund_note varchar(255) DEFAULT NULL`
2. Bổ sung giá trị tương ứng cho 3 bản ghi `INSERT INTO tickets` hiện có (2 bản ghi `REFUND_PENDING` điền sẵn thông tin ngân hàng mẫu hợp lệ như Vietcombank / MB Bank, `refunded_at = NULL`, `refunded_by = NULL`, `refund_note = NULL`; bản ghi `CHECKED_IN` điền `NULL` cho 6 cột mới) để đảm bảo file SQL import thành công 100% trên MySQL 8.0.
