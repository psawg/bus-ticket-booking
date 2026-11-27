# Hợp đồng GraphQL API: Hủy vé và Hoàn tiền tự động

**Endpoint**: `POST /graphql` (Spring for GraphQL, xác thực bằng `Authorization: Bearer <JWT>`)  
**Tệp schema**: `backend/src/main/resources/graphql/schema.graphqls`  
**Tính tương thích**: Mở rộng cộng thêm (additive), không phá vỡ các Query/Mutation/Field hiện hữu.

---

## 1. Kiểu dữ liệu (Types & Inputs) bổ sung / mở rộng

```graphql
type Ticket {
    # --- Các trường hiện có (giữ nguyên) ---
    id: ID!
    ticketCode: String
    passengerName: String
    passengerPhone: String
    passengerEmail: String
    seatNumber: String
    totalPrice: Float
    status: String
    paymentStatus: String
    paymentRef: String
    paymentExpiresAt: String
    refundAmount: Float
    bookingTime: String
    checkedInBy: String
    trip: Trip
    review: TripReview

    # --- Các trường mới bổ sung (nullable, tương thích ngược) ---
    paidAt: String
    cancelReason: String
    cancelledAt: String
    refundBankName: String
    refundAccountNumber: String
    refundAccountHolder: String
    refundedAt: String
    refundedBy: String
    refundNote: String
}

type CancelPreview {
    ticketId: ID!
    ticketCode: String!
    canCancel: Boolean!
    blockReason: String
    paymentStatus: String!
    hoursBeforeDeparture: Float!
    originalPrice: Float!
    refundPercentage: Int!
    feePercentage: Int!
    refundAmount: Float!
    feeAmount: Float!
    requiresRefundAccount: Boolean!
    policySummary: String!
}

input CancelTicketInput {
    reason: String
    refundBankName: String
    refundAccountNumber: String
    refundAccountHolder: String
    expectedRefundPercentage: Int
}

type Dashboard {
    # --- totalRevenue nay là Doanh thu thực = grossPaidRevenue - totalRefundAmount ---
    totalRevenue: Float!
    grossPaidRevenue: Float!
    totalRefundAmount: Float!
    pendingRefundAmount: Float!
    completedRefundAmount: Float!
    pendingRefundCount: Int!

    # --- Các trường hiện có (giữ nguyên, revenue trong routeStats/tripStats/dailyRevenue/monthlyRevenue áp dụng Doanh thu thực) ---
    validTicketCount: Int!
    checkedInCount: Int!
    bookedCount: Int!
    cancelledCount: Int!
    totalBuses: Int!
    totalRoutes: Int!
    totalTrips: Int!
    customerCount: Int!
    employeeCount: Int!
    routeStats: [RouteStat!]!
    tripStats: [TripStat!]!
    dailyRevenue: [ChartPoint!]!
    monthlyRevenue: [ChartPoint!]!
}
```

---

## 2. Danh sách Queries

### 2.1. `previewCancelTicket(ticketId: ID!): CancelPreview!` *(Mới)*
- **Controller**: `BookingGraphQlController`
- **Phân quyền (Server JWT)**: `currentUser.requireLogin()` + xác minh `ticket.user.id == currentUser.id`.
- **Hành vi**:
  - Tính `hoursBeforeDeparture` theo múi giờ `Asia/Ho_Chi_Minh`.
  - Nếu vé `CHECKED_IN`, `CANCELLED`, đã khởi hành hoặc `< 4 giờ`: trả về `canCancel = false` kèm `blockReason` rõ ràng (`refundPercentage = 0`, `refundAmount = 0`).
  - Nếu vé `PAID` và `≥ 24 giờ`: `canCancel = true`, `refundPercentage = 100`, `feePercentage = 0`, `refundAmount = totalPrice`, `requiresRefundAccount = true`.
  - Nếu vé `PAID` và `4 giờ ≤ Δt < 24 giờ`: `canCancel = true`, `refundPercentage = 70`, `feePercentage = 30`, `refundAmount = round(0.7 * totalPrice)`, `feeAmount = totalPrice - refundAmount`, `requiresRefundAccount = true`.
  - Nếu vé `PENDING` và `≥ 4 giờ`: `canCancel = true`, `refundPercentage = 0`, `feePercentage = 0`, `refundAmount = 0`, `feeAmount = 0`, `requiresRefundAccount = false`.
- **Lỗi**:
  - Chưa đăng nhập / token hết hạn / tài khoản `LOCKED` → `UNAUTHORIZED`.
  - Không tìm thấy vé hoặc vé không thuộc sở hữu người dùng hiện tại → `BAD_REQUEST` (`"Không tìm thấy vé hợp lệ thuộc tài khoản của bạn!"`).

### 2.2. `refundTickets(keyword: String, paymentStatus: String): [Ticket!]!` *(Mới)*
- **Controller**: `BusTicketGraphQLController` (hoặc `StaffGraphQlController` — khuyến nghị đặt trong `StaffGraphQlController` để gom nhóm nghiệp vụ nhân viên/hoàn tiền hoặc ngay cạnh `confirmRefund` trong `BusTicketGraphQLController`; dự án đang đặt `searchTickets`/`cancelTicket`/`confirmRefund` tại `BusTicketGraphQLController` nên đặt tại `BusTicketGraphQLController` giữ đồng nhất).
- **Phân quyền (Server JWT)**: `currentUser.requireRole("EMPLOYEE", "ADMIN")`.
- **Tham số**:
  - `keyword` (tùy chọn): tìm kiếm không phân biệt hoa thường theo mã vé (`ticketCode`), tên hành khách (`passengerName`) hoặc số điện thoại (`passengerPhone`).
  - `paymentStatus` (tùy chọn, mặc định `"REFUND_PENDING"`):
    - `"REFUND_PENDING"`: danh sách vé đang chờ hoàn tiền (sắp xếp theo `cancelledAt DESC`, null cuối).
    - `"REFUNDED"`: danh sách vé đã hoàn tiền (sắp xếp theo `refundedAt DESC`, fallback `cancelledAt DESC`).
    - `"ALL"`: toàn bộ vé thuộc luồng hoàn tiền (`REFUND_PENDING` và `REFUNDED`).
- **Lỗi**:
  - Chưa đăng nhập → `UNAUTHORIZED`.
  - Vai trò `CUSTOMER` → `FORBIDDEN`.
  - Giá trị `paymentStatus` ngoài `{REFUND_PENDING, REFUNDED, ALL}` → `BAD_REQUEST`.

### 2.3. `dashboard: Dashboard!` *(Cập nhật công thức & mở rộng trường)*
- **Controller**: `AdminGraphQlController`
- **Phân quyền (Server JWT)**: `currentUser.requireRole("ADMIN")`.
- **Hành vi**: Trả về `totalRevenue` (Doanh thu thực) cùng `grossPaidRevenue`, `totalRefundAmount`, `pendingRefundAmount`, `completedRefundAmount`, `pendingRefundCount`, và áp dụng công thức doanh thu thực cho `routeStats`, `tripStats`, `dailyRevenue`, `monthlyRevenue`.

---

## 3. Danh sách Mutations

### 3.1. `cancelMyTicket(ticketId: ID!, input: CancelTicketInput): Ticket!` *(Cập nhật)*
- **Controller**: `BookingGraphQlController`
- **Phân quyền (Server JWT)**: `currentUser.requireLogin()` + xác minh quyền sở hữu vé (`ticket.user.id == currentUser.id`).
- **Hành vi & Validate**:
  1. Khóa dòng vé (`findByIdForUpdate`) trong `@Transactional`.
  2. Kiểm tra chủ sở hữu, trạng thái không phải `CHECKED_IN` / `CANCELLED`, và `Δt ≥ 4 giờ` theo UTC+7.
  3. Tính lại chính sách hoàn tiền tại thời điểm thực thi:
     - Nếu `input.expectedRefundPercentage != null` và khác với `actualRefundPercentage` (ví dụ giảm từ `100` xuống `70`): ném `IllegalStateException` với thông báo nêu rõ mức hoàn đã thay đổi sang 70% để khách xác nhận lại (`FR-008`).
  4. Với vé `PAID` (`refundAmount > 0`):
     - Bắt buộc `input != null` và đủ 3 trường: `refundBankName` (2–100 ký tự), `refundAccountNumber` (6–30 ký tự chữ/số sau khi bỏ khoảng trắng), `refundAccountHolder` (2–100 ký tự).
     - `reason` (nếu có): tối đa 255 ký tự; nếu trống mặc định `"Khách hàng chủ động hủy vé"`.
     - Cập nhật `status = "CANCELLED"`, `paymentStatus = "REFUND_PENDING"`, `refundAmount`, `cancelReason`, `cancelledAt = nowVn`, `refundBankName`, `refundAccountNumber`, `refundAccountHolder` và nhả ghế (`seatLockKey = null`).
  5. Với vé `PENDING`:
     - Không yêu cầu 3 trường ngân hàng; `reason` tối đa 255 ký tự.
     - Cập nhật `status = "CANCELLED"`, `refundAmount = BigDecimal.ZERO`, `cancelReason`, `cancelledAt = nowVn`, không chuyển `paymentStatus` sang `REFUND_PENDING`, nhả ghế (`seatLockKey = null`).
- **Lỗi trả về (qua `GraphQlErrorResolver`, không lộ stack trace)**:
  - Chưa đăng nhập → `UNAUTHORIZED`.
  - Vé không tồn tại hoặc không thuộc người dùng → `BAD_REQUEST`.
  - Vé đã `CHECKED_IN` / đã `CANCELLED` / `< 4 giờ` / đã khởi hành / lệch bậc hoàn / thiếu hoặc sai định dạng thông tin ngân hàng / lý do > 255 ký tự → `BAD_REQUEST` kèm thông báo tiếng Việt rõ ràng.

### 3.2. `cancelTicket(ticketId: ID!, reason: String): Ticket` *(Cập nhật cho `EMPLOYEE`/`ADMIN`)*
- **Controller**: `BusTicketGraphQLController`
- **Phân quyền (Server JWT)**: `currentUser.requireRole("EMPLOYEE", "ADMIN")`.
- **Hành vi (`FR-017`)**:
  - Khóa dòng vé trong `@Transactional`.
  - Chặn nếu vé đã `CHECKED_IN` hoặc đã `CANCELLED`.
  - Cho phép hủy ở mọi mốc thời gian với vé chưa `CHECKED_IN`:
    - Vé `PAID` & `Δt ≥ 24h` → `refundAmount = 100%`, `paymentStatus = REFUND_PENDING`.
    - Vé `PAID` & `4h ≤ Δt < 24h` → `refundAmount = round(70%)`, `paymentStatus = REFUND_PENDING`.
    - Vé `PAID` & `Δt < 4h` → `refundAmount = 0`, giữ `paymentStatus = PAID` (không tạo `REFUND_PENDING`).
    - Vé `PENDING` → `refundAmount = 0`, không tạo `REFUND_PENDING`.
  - `reason` (tùy chọn, tối đa 255 ký tự; mặc định `"Nhân viên/Admin hủy vé"`), nhả ghế tức thì.

### 3.3. `confirmRefund(ticketId: ID!, refundNote: String): Ticket` *(Cập nhật)*
- **Controller**: `BusTicketGraphQLController`
- **Phân quyền (Server JWT)**: `currentUser.requireRole("EMPLOYEE", "ADMIN")`.
- **Hành vi**:
  - Khóa dòng vé (`findByIdForUpdate`) trong `@Transactional` để chống duyệt trùng đồng thời.
  - Kiểm tra `paymentStatus == "REFUND_PENDING"`; nếu không (ví dụ đã `REFUNDED` hoặc chưa hủy) → ném `IllegalStateException`.
  - Kiểm tra `refundNote` (nếu có): sau `trim` tối đa 255 ký tự.
  - Cập nhật `paymentStatus = "REFUNDED"`, `refundedAt = nowVn`, `refundedBy = resolvedStaffFullNameOrUsername`, `refundNote` (nếu không rỗng).
- **Lỗi**:
  - Chưa đăng nhập → `UNAUTHORIZED`.
  - Vai trò `CUSTOMER` → `FORBIDDEN`.
  - Vé không tồn tại / không ở trạng thái `REFUND_PENDING` / `refundNote` > 255 ký tự → `BAD_REQUEST`.
