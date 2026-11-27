# Hợp đồng GraphQL API: Vé Điện Tử QR, Email & Soát Vé Camera QR

**Endpoint**: `POST /graphql` (Spring for GraphQL, xác thực bằng `Authorization: Bearer <JWT>`)  
**Tệp schema**: `backend/src/main/resources/graphql/schema.graphqls`  
**Tính tương thích**: Hoàn toàn cộng thêm (additive), không phá vỡ bất kỳ truy vấn/mutation hiện hữu nào.

---

## 1. Kiểu dữ liệu & Trường mở rộng

```graphql
type Ticket {
    # --- Toàn bộ trường hiện có giữ nguyên ---
    # ...
    # --- Trường tính toán mới (nullable, sinh theo yêu cầu truy vấn) ---
    qrPayload: String
    qrCodeDataUrl: String
}

type QrScanResult {
    valid: Boolean!
    code: String!
    message: String!
    autoCheckedIn: Boolean!
    ticket: Ticket
}
```

### Quy ước giá trị `QrScanResult.code`

| `code` | `valid` | `autoCheckedIn` | Ý nghĩa & Thông điệp mẫu |
| --- | :---: | :---: | --- |
| `VALID` | `true` | `false` | Vé hợp lệ, sẵn sàng xác nhận lên xe |
| `CHECKED_IN_OK` | `true` | `true` | Đã tự động xác nhận lên xe thành công |
| `ALREADY_CHECKED_IN` | `false` | `false` | Vé đã được soát/lên xe trước đó (kèm tên nhân viên đã soát) |
| `CANCELLED` | `false` | `false` | Vé đã bị hủy, không thể lên xe |
| `UNPAID` | `false` | `false` | Vé chưa thanh toán, không thể lên xe |
| `WRONG_TRIP` | `false` | `false` | Vé hợp lệ nhưng thuộc chuyến xe khác với chuyến đang chọn soát |
| `NOT_FOUND` | `false` | `false` | Không tìm thấy vé tương ứng với mã vừa quét |

---

## 2. Truy vấn (Query) bổ sung

### 2.1. `ticketByQr(qrContent: String!, expectedTripId: ID): QrScanResult!`
- **Controller**: `BusTicketGraphQLController`
- **Phân quyền (Server JWT)**: `currentUser.requireRole("EMPLOYEE", "ADMIN")`.
- **Hành vi**:
  - Gọi `qrCodeService.extractTicketCode(qrContent)` (chấp nhận `"SGU-TICKET|<mã vé>"` hoặc `"<mã vé>"`, không phân biệt hoa thường, bỏ khoảng trắng thừa).
  - Tra cứu vé bằng `ticketRepository.findByTicketCodeIgnoreCase(code)`.
  - Phân loại kết quả theo đúng thứ tự: `NOT_FOUND` → `CANCELLED` → `ALREADY_CHECKED_IN` → `UNPAID` → `WRONG_TRIP` (nếu có `expectedTripId` và khác `ticket.trip.id`) → `VALID`.
- **Lỗi**:
  - Chưa đăng nhập → `UNAUTHORIZED`.
  - Vai trò `CUSTOMER` → `FORBIDDEN`.

---

## 3. Biến đổi (Mutation) bổ sung

### 3.1. `scanAndCheckInQr(qrContent: String!, expectedTripId: ID, autoCheckIn: Boolean): QrScanResult!`
- **Controller**: `BusTicketGraphQLController`
- **Phân quyền (Server JWT)**: `currentUser.requireRole("EMPLOYEE", "ADMIN")`.
- **Hành vi**:
  - Giải mã `qrContent` và kiểm tra tính hợp lệ trong giao dịch `@Transactional` (khóa dòng vé bằng `findByIdForUpdate` khi cần chuyển trạng thái để chống check-in trùng đồng thời).
  - Nếu không hợp lệ (`NOT_FOUND`, `CANCELLED`, `ALREADY_CHECKED_IN`, `UNPAID`, `WRONG_TRIP`): trả về `QrScanResult` với `valid = false` và đúng `code`/`message` (không ném lỗi hệ thống để giao diện hiển thị thẻ cảnh báo đỏ kèm thông tin vé đầy đủ).
  - Nếu hợp lệ và `autoCheckIn == true`: cập nhật `status = "CHECKED_IN"`, `checkedInBy = resolvedStaffName`, lưu DB và trả về `valid = true`, `code = "CHECKED_IN_OK"`, `autoCheckedIn = true`, kèm `ticket` đã cập nhật.
  - Nếu hợp lệ và `autoCheckIn != true`: trả về `valid = true`, `code = "VALID"`, `autoCheckedIn = false`, kèm `ticket` để nhân viên bấm xác nhận thủ công (qua `checkInTicket`).
- **Lỗi**:
  - Chưa đăng nhập → `UNAUTHORIZED`.
  - Vai trò `CUSTOMER` → `FORBIDDEN`.

### 3.2. `resendTicketEmail(ticketId: ID!): Boolean!`
- **Controller**: `BookingGraphQlController`
- **Phân quyền (Server JWT)**: `currentUser.requireLogin()` — cho phép chủ sở hữu vé (`ticket.user.id == currentUser.id`) **hoặc** vai trò `EMPLOYEE` / `ADMIN` (`FR-020`).
- **Hành vi & Validate**:
  1. Tìm vé theo `ticketId`; nếu không tồn tại hoặc không đủ quyền → ném `IllegalArgumentException` (`BAD_REQUEST`) / `SecurityException` (`FORBIDDEN`).
  2. Kiểm tra `qrCodeService.isQrEligible(ticket)` (vé phải đã `PAID` và chưa `CANCELLED`) → nếu không, ném `IllegalStateException("Chỉ có thể gửi lại email cho vé đã thanh toán và còn hiệu lực!")`.
  3. Xác định email người nhận (`passengerEmail` ưu tiên, fallback `user.email`) và validate định dạng email → nếu không có, ném `IllegalArgumentException("Vé này chưa có địa chỉ email hợp lệ để gửi!")`.
  4. Kiểm tra giới hạn chống gửi lặp 60 giây theo `ticketId` (dùng `Clock` chuẩn) → nếu chưa đủ 60 giây, ném `IllegalStateException("Bạn vừa gửi lại email cho vé này. Vui lòng đợi <N> giây trước khi gửi lại!")`.
  5. Kích hoạt gửi email vé điện tử bất đồng bộ (kèm ảnh QR nhúng `cid:qrCode`) và trả về `true`.
- **Lỗi**:
  - Chưa đăng nhập → `UNAUTHORIZED`.
  - Khách hàng gửi lại vé không phải của mình → `FORBIDDEN`.
  - Vé chưa thanh toán / đã hủy / thiếu email / chưa hết 60 giây chờ → `BAD_REQUEST` kèm thông báo tiếng Việt rõ ràng.
