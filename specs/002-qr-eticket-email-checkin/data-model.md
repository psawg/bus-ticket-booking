# Mô hình Dữ liệu: Gửi Email Vé Điện Tử kèm Mã QR và Soát Vé bằng Camera QR

**Tính năng**: `002-qr-eticket-email-checkin`  
**Ngày tạo**: 2026-11-28  
**Tham chiếu**: [spec.md](spec.md) | [research.md](research.md)

---

## 1. Tác động lên Lược đồ Cơ sở Dữ liệu (`tickets`)

Tính năng này **KHÔNG yêu cầu thêm bảng hay cột mới vào MySQL** — giữ tương thích ngược 100% với cấu trúc bảng `tickets` hiện tại (30 cột) và tệp `bus_ticket_db_backup.sql`.

Mọi thông tin phục vụ mã QR và email đều được suy xuất nhất quán từ thực thể `Ticket` hiện có:

| Trường hiện có trên `Ticket` | Vai trò & Ràng buộc nghiệp vụ trong tính năng 002 |
| --- | --- |
| `Ticket.ticketCode` (`VARCHAR(30)`, `NOT NULL`, `UNIQUE`) | Khóa định danh nhúng vào chuỗi QR chuẩn `"SGU-TICKET|<ticketCode>"` (`FR-001`) |
| `Ticket.status` (`VARCHAR(25)`, `NOT NULL`) | Điều kiện cấp QR (`status ∈ {BOOKED, CHECKED_IN}`) và điều kiện check-in QR (`BOOKED` → `CHECKED_IN`) |
| `Ticket.paymentStatus` (`VARCHAR(25)`) | Điều kiện bắt buộc để cấp QR và check-in (`paymentStatus == PAID`); kích hoạt email hoàn tiền khi `REFUNDED` |
| `Ticket.passengerEmail` (`VARCHAR(120)`, nullable) | Địa chỉ email ưu tiên nhận vé/hủy/hoàn; nếu null/blank với vé online thì fallback sang `Ticket.user.email`; validate định dạng email trước khi gửi (`FR-009`) |
| `Ticket.passengerName`, `Ticket.passengerPhone`, `Ticket.seatNumber`, `Ticket.totalPrice` | Thông tin hiển thị trên thẻ vé điện tử QR, email và thẻ kết quả quét camera |
| `Ticket.trip` (`N:1`, `NOT NULL`) | Cung cấp `route` (điểm đi/đến), `departureTime` (UTC+7), `bus` (tên xe, biển số) và `trip.id` dùng kiểm tra bộ lọc **"Chuyến đang soát"** (`FR-015`) |
| `Ticket.checkedInBy` (`VARCHAR(100)`, nullable) | Ghi nhận tên nhân sự khi check-in bằng QR; hiển thị trong cảnh báo đỏ khi vé đã check-in trước đó |
| `Ticket.cancelReason`, `Ticket.refundAmount`, `Ticket.refundBankName`, `Ticket.refundAccountNumber`, `Ticket.refundAccountHolder`, `Ticket.refundedAt`, `Ticket.refundNote` | Nguồn dữ liệu đầy đủ cho email thông báo hủy vé (`FR-007`) và email xác nhận hoàn tiền (`FR-008`) |

---

## 2. Các Trường Tính toán & DTO Nghiệp vụ (Không lưu bảng riêng)

### 2.1. Trường mở rộng tính toán trên GraphQL `Ticket`

| Trường | Kiểu | Ràng buộc & Quy tắc tính |
| --- | --- | --- |
| `Ticket.qrPayload` | `String` (nullable) | Trả về `"SGU-TICKET|" + ticketCode.toUpperCase()` **chỉ khi** `paymentStatus == PAID` và `status ∈ {BOOKED, CHECKED_IN}`; trả về `null` với vé `PENDING`, `PENDING_PAYMENT`, `CANCELLED` hoặc `EXPIRED` (`FR-001`, `FR-004`) |
| `Ticket.qrCodeDataUrl` | `String` (nullable) | Trả về chuỗi `"data:image/png;base64,..."` sinh bằng ZXing (260×260px) **chỉ khi** `Ticket.qrPayload != null`; trả về `null` nếu không đủ điều kiện (`FR-002`, `FR-003`, `FR-004`) |

### 2.2. Kết quả Soát vé QR — `QrScanResult`

| Trường | Kiểu | Ràng buộc & Giá trị hợp lệ |
| --- | --- | --- |
| `QrScanResult.valid` | `boolean` | `true` khi `code ∈ {VALID, CHECKED_IN_OK}`; `false` với mọi trạng thái cảnh báo đỏ |
| `QrScanResult.code` | `String` (`NOT NULL`) | Enum chuẩn gồm đúng 7 mã: `VALID`, `CHECKED_IN_OK`, `ALREADY_CHECKED_IN`, `CANCELLED`, `UNPAID`, `WRONG_TRIP`, `NOT_FOUND` |
| `QrScanResult.message` | `String` (`NOT NULL`) | Thông điệp tiếng Việt thân thiện, không chứa mã kỹ thuật thô cho người dùng cuối |
| `QrScanResult.autoCheckedIn` | `boolean` | `true` chỉ khi phiên quét đã tự động chuyển vé từ `BOOKED` sang `CHECKED_IN` |
| `QrScanResult.ticket` | `Ticket` (nullable) | Thông tin đầy đủ của vé nếu tìm thấy (`null` khi `code == NOT_FOUND`) |

### 2.3. Snapshot Dữ liệu Sự kiện Email — `TicketEmailSnapshot` (tránh `LazyInitializationException`)

| Trường | Kiểu | Mục đích |
| --- | --- | --- |
| `TicketEmailSnapshot.ticketId` | `Long` | Định danh vé (dùng ghi log & chống gửi lặp 60s) |
| `TicketEmailSnapshot.ticketCode` | `String` (`NOT NULL`) | Mã vé và đầu vào sinh ảnh QR `cid` |
| `TicketEmailSnapshot.passengerName` | `String` | Tên hành khách hiển thị trong thư (được escape HTML) |
| `TicketEmailSnapshot.passengerPhone` | `String` | SĐT hành khách |
| `TicketEmailSnapshot.routeLabel` | `String` | Chuỗi `"Điểm đi → Điểm đến"` |
| `TicketEmailSnapshot.departureTime` | `LocalDateTime` | Giờ khởi hành chuẩn UTC+7 |
| `TicketEmailSnapshot.busName` | `String` | Tên nhà xe/loại xe |
| `TicketEmailSnapshot.licensePlate` | `String` | Biển số xe |
| `TicketEmailSnapshot.seatNumber` | `String` | Số ghế |
| `TicketEmailSnapshot.totalPrice` | `BigDecimal` | Giá vé gốc |
| `TicketEmailSnapshot.paymentStatus` | `String` | Trạng thái thanh toán để hiển thị nhãn tiếng Việt trong email |
| `TicketEmailSnapshot.cancelReason` | `String` (nullable) | Lý do hủy (dùng cho email hủy vé `FR-007`) |
| `TicketEmailSnapshot.refundAmount` | `BigDecimal` (nullable) | Số tiền dự kiến/đã hoàn (dùng cho `FR-007`, `FR-008`) |
| `TicketEmailSnapshot.refundBankSummary` | `String` (nullable) | Chuỗi tóm tắt 3 trường ngân hàng nhận hoàn (`FR-007`) |
| `TicketEmailSnapshot.refundedAt` | `LocalDateTime` (nullable) | Thời điểm xác nhận hoàn tiền (`FR-008`) |
| `TicketEmailSnapshot.refundNote` | `String` (nullable) | Ghi chú/mã giao dịch chuyển khoản tùy chọn (`FR-008`) |

### 2.4. Sự kiện Email Miền (`TicketEmailEvents`)

- `TicketsPaidEvent(String recipientEmail, String paymentRef, List<TicketEmailSnapshot> tickets)` — luôn gửi **1 email gộp** cho danh sách `tickets` trong cùng đơn (`FR-006`, Q1).
- `TicketCancelledEvent(String recipientEmail, TicketEmailSnapshot ticket)` — chỉ phát khi khách hàng hoặc `EMPLOYEE`/`ADMIN` chủ động hủy vé, không phát khi hết hạn 10 phút (`FR-007`, Q4).
- `TicketRefundedEvent(String recipientEmail, TicketEmailSnapshot ticket)` — phát ngay sau khi `confirmRefund` commit thành công (`FR-008`).

### 2.5. Cấu hình Dịch vụ Email (`MailProperties`)

| Biến môi trường | Thuộc tính Spring | Giá trị mặc định an toàn | Ghi chú |
| --- | --- | --- | --- |
| `MAIL_ENABLED` | `app.mail.enabled` | `false` (`false` trong test) | Cờ bật/tắt gửi email thật (`FR-018`, `FR-019`) |
| `MAIL_HOST` | `spring.mail.host` | `smtp.gmail.com` | Máy chủ SMTP |
| `MAIL_PORT` | `spring.mail.port` | `587` | Cổng TLS SMTP |
| `MAIL_USERNAME` | `spring.mail.username` | *(rỗng)* | Tài khoản SMTP |
| `MAIL_PASSWORD` | `spring.mail.password` | *(rỗng)* | Mật khẩu ứng dụng (App Password), tuyệt đối không hardcode |
| `MAIL_FROM` | `app.mail.from` | `${MAIL_USERNAME}` hoặc `no-reply@sgubusticket.local` | Địa chỉ người gửi hiển thị |

---

## 3. Luồng Trạng thái Soát vé QR (`QrScanResult.code`)

```mermaid
flowchart TD
    A["Quét mã QR / Nhập mã"] --> B["Trích xuất mã vé (bỏ tiền tố SGU-TICKET| nếu có)"]
    B --> C{"Tìm thấy vé trong DB?"}
    C -- Không --> D["NOT_FOUND (Cảnh báo đỏ: Không tìm thấy vé)"]
    C -- Có --> E{"Trạng thái vé?"}
    E -- CANCELLED --> F["CANCELLED (Cảnh báo đỏ: Vé đã bị hủy)"]
    E -- CHECKED_IN --> G["ALREADY_CHECKED_IN (Cảnh báo đỏ: Vé đã lên xe trước đó)"]
    E -- "PENDING_PAYMENT hoặc paymentStatus != PAID" --> H["UNPAID (Cảnh báo đỏ: Vé chưa thanh toán)"]
    E -- "BOOKED & PAID" --> I{"Có lọc expectedTripId và khác trip.id?"}
    I -- Có --> J["WRONG_TRIP (Cảnh báo đỏ: Vé thuộc chuyến khác)"]
    I -- Không --> K{"Bật Auto Check-in?"}
    K -- Không --> L["VALID (Thẻ xanh dương + nút Xác nhận lên xe)"]
    K -- Có --> M["Khóa dòng vé & chuyển CHECKED_IN → CHECKED_IN_OK (Thẻ xanh lá + âm báo)"]
```
