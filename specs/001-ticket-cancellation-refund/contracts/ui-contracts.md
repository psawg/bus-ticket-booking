# Hợp đồng Giao diện (Frontend UI Contracts): Hủy vé và Hoàn tiền tự động

**Phạm vi**: `frontend/` (HTML5 + Bootstrap 5.3 + ES Modules + Chart.js + Vite 6; không sử dụng Thymeleaf)  
**Tương tác backend**: Duy nhất qua `frontend/src/js/api.js` (`gql(...)`) kèm JWT từ `localStorage`.

---

## 1. Màn hình `frontend/my-tickets.html` + `frontend/src/js/pages/my-tickets.js` (`CUSTOMER`)

### 1.1. Danh sách vé & trạng thái nút hủy
- Mở rộng truy vấn `myTickets` để lấy thêm: `refundAmount`, `cancelReason`, `cancelledAt`, `refundBankName`, `refundAccountNumber`, `refundAccountHolder`, `refundedAt`, `refundNote`.
- Hiển thị thông tin chi tiết sau hủy ngay dưới badge trạng thái của vé `CANCELLED`:
  - Số tiền hoàn (`refundAmount`), lý do hủy (`cancelReason`), thời điểm hủy (`cancelledAt`).
  - Nếu có thông tin ngân hàng: hiển thị tóm tắt `Ngân hàng · Số TK · Chủ TK`.
  - Nếu đã `REFUNDED`: hiển thị thời điểm hoàn tiền (`refundedAt`) và mã giao dịch/ghi chú (`refundNote` nếu có).
- Thao tác trên từng vé:
  - `BOOKED` (`PAID`): hiển thị nút **"Hủy vé"** (khi bấm sẽ gọi `previewCancelTicket(ticketId)` để kiểm tra điều kiện chuẩn từ server; nếu không đủ điều kiện `< 4h` thì hiển thị cảnh báo rõ ràng ngay trong modal/alert mà không cho xác nhận).
  - `PENDING_PAYMENT` (`PENDING`): giữ nút **"Thanh toán tiếp"** và **"Hủy vé"** (cho phép hủy từng vé qua hộp thoại xác nhận hiển thị mức hoàn `0 đ`, không bắt buộc nhập ngân hàng; vẫn giữ tùy chọn hủy cả đơn chờ thanh toán nếu cần).
  - `CHECKED_IN`: không hiển thị nút hủy vé (hiển thị đánh giá chuyến đi như hiện hành).

### 1.2. Hộp thoại xác nhận hủy vé (`#cancelModal`)
- Khi mở modal cho vé được chọn, gọi `previewCancelTicket(ticketId)` (có trạng thái loading):
  - **Nếu `canCancel = false`**: hiển thị hộp cảnh báo đỏ với `blockReason` từ server, ẩn biểu mẫu nhập liệu và vô hiệu hóa nút xác nhận hủy.
  - **Nếu `canCancel = true` và `requiresRefundAccount = true` (vé `PAID`)**:
    - Bảng tóm tắt tài chính: Tuyến đường, giờ khởi hành, số ghế, giá vé gốc, thời gian còn lại trước giờ chạy, mốc chính sách (`100%` hoặc `70%` — phí hủy `0%` hoặc `30%`), **Số tiền dự kiến hoàn** nổi bật.
    - Biểu mẫu nhập liệu:
      - `Tên ngân hàng` (`#refundBankName`, bắt buộc, 2–100 ký tự).
      - `Số tài khoản` (`#refundAccountNumber`, bắt buộc, 6–30 ký tự chữ/số).
      - `Tên chủ tài khoản` (`#refundAccountHolder`, bắt buộc, 2–100 ký tự).
      - `Lý do hủy vé` (`#cancelReason`, tùy chọn, tối đa 255 ký tự).
    - Nút **"Xác nhận hủy vé"**: kiểm tra nhanh ở client (bằng helper trong `refund-policy.js`), gửi `cancelMyTicket(ticketId, input)` kèm `expectedRefundPercentage` từ kết quả preview.
    - Nếu backend trả lỗi đổi mốc hoàn (`FR-008`): hiển thị thông báo rõ trong modal và tự gọi lại `previewCancelTicket(ticketId)` để cập nhật số tiền hoàn mới cho khách xác nhận lại.
  - **Nếu `canCancel = true` và `requiresRefundAccount = false` (vé `PENDING`)**:
    - Hiển thị rõ **Số tiền hoàn: 0 đ** (vé chưa thanh toán, ghế sẽ được mở lại ngay lập tức).
    - Ẩn 3 trường tài khoản ngân hàng; hiển thị ô `Lý do hủy vé` (tùy chọn, tối đa 255 ký tự).

---

## 2. Màn hình mới `frontend/refunds.html` + `frontend/src/js/pages/refunds.js` (`EMPLOYEE` & `ADMIN`)

### 2.1. Kiểm soát truy cập & Điều hướng
- Gọi `requireRole('EMPLOYEE', 'ADMIN')` và `renderNavbar('refunds')`.
- Cập nhật `frontend/src/js/navbar.js`:
  - Với `EMPLOYEE`: thêm mục **"Duyệt hoàn tiền"** (`refunds.html`, key `refunds`) trên thanh điều hướng chính.
  - Với `ADMIN`: thêm mục **"Duyệt hoàn tiền"** (`refunds.html`, key `refunds`) vào dropdown **"Quản lý hệ thống"** (cập nhật mảng `manageActive` có `'refunds'`).

### 2.2. Bố cục màn hình
- **Thanh tổng quan nhanh (KPI mini)**: Số vé chờ hoàn (`REFUND_PENDING`), Tổng tiền chờ hoàn, Số vé đã hoàn (`REFUNDED`), Tổng tiền đã hoàn (tính từ danh sách `ALL` hoặc truy vấn song song để nhân viên thấy ngay khối lượng cần xử lý).
- **Thanh lọc & tìm kiếm**:
  - Ô tìm kiếm từ khóa (mã vé, tên hoặc SĐT hành khách).
  - Bộ lọc trạng thái hoàn tiền: `Chờ hoàn tiền (REFUND_PENDING)` *(mặc định)*, `Đã hoàn tiền (REFUNDED)`, `Tất cả`.
  - Nút **Tra cứu** và **Làm mới**.
- **Bảng danh sách yêu cầu hoàn tiền** (các cột đáp ứng `FR-011`):
  1. `Mã vé` (`ticketCode`, kèm thời điểm hủy `cancelledAt`).
  2. `Hành khách` (tên + SĐT).
  3. `Chuyến xe & Ghế` (tuyến đường, giờ khởi hành, số ghế).
  4. `Số tiền hoàn` (số tiền hoàn nổi bật + giá vé gốc + % hoàn).
  5. `Lý do hủy` (`cancelReason`).
  6. `Tài khoản nhận hoàn` (hiển thị tách biệt 3 dòng: Ngân hàng, Số TK kèm nút sao chép nhanh, Chủ TK; nếu vé hủy bởi vận hành chưa có TK ngân hàng thì hiển thị `"Chưa cung cấp / Hoàn trực tiếp tại quầy"`).
  7. `Trạng thái & Duyệt hoàn` (badge `Chờ hoàn tiền` hoặc `Đã hoàn tiền` kèm `refundedBy`, `refundedAt`, `refundNote`).
  8. `Thao tác`: nút **"Xác nhận đã hoàn tiền"** (chỉ hiện với `REFUND_PENDING`).

### 2.3. Hộp thoại xác nhận đã hoàn tiền (`#confirmRefundModal`)
- Hiển thị đối chiếu: Mã vé, Hành khách, Số tiền cần hoàn nổi bật, Thông tin tài khoản nhận hoàn (3 trường).
- Ô nhập `Mã giao dịch chuyển khoản / Ghi chú hoàn tiền` (`#refundNoteInput`, tùy chọn, tối đa 255 ký tự).
- Nút **"Xác nhận đã hoàn tiền"**: khóa nút trong lúc gửi để tránh bấm đúp, gọi `confirmRefund(ticketId, refundNote)`, hiển thị thông báo thành công và tải lại danh sách + số liệu tổng quan.

---

## 3. Cập nhật `frontend/admin-dashboard.html` (`ADMIN`)

- Mở rộng truy vấn `dashboard` để lấy thêm: `grossPaidRevenue`, `totalRefundAmount`, `pendingRefundAmount`, `completedRefundAmount`, `pendingRefundCount`.
- Cập nhật thẻ KPI 1:
  - Tiêu đề: **Doanh Thu Thực** (`totalRevenue`).
  - Dòng phụ đối soát: `Thu vé: <grossPaidRevenue> • Hoàn trả: <totalRefundAmount>`.
- Bổ sung hàng thẻ đối soát tài chính gọn gàng ngay dưới KPI chính:
  - **Tổng tiền vé đã thanh toán** (`grossPaidRevenue`).
  - **Tổng số tiền hoàn trả** (`totalRefundAmount`).
  - **Đang chờ hoàn tiền** (`pendingRefundAmount`, `pendingRefundCount` vé + nút dẫn nhanh tới `refunds.html`).
  - **Đã hoàn trả** (`completedRefundAmount`).
- Thêm nút truy cập nhanh **"Duyệt hoàn tiền"** trên thanh tiêu đề trang cạnh nút "Quản lý Vé".
- Giữ nguyên cấu trúc 2 biểu đồ (`dailyRevenueChart`, `monthlyRevenueChart`) và 2 bảng (`routeStatsBody`, `tripStatsBody`), cập nhật nhãn mô tả thể hiện **Doanh thu thực**.

---

## 4. Cập nhật đồng bộ `frontend/employee-tickets.html` & `frontend/admin-tickets.html`

- Bổ sung lấy thêm các trường hoàn tiền (`refundAmount`, `cancelReason`, `refundBankName`, `refundAccountNumber`, `refundAccountHolder`, `refundedAt`, `refundedBy`, `refundNote`) trong truy vấn `searchTickets` và `adminTickets`.
- Trong hộp thoại xác nhận hoàn tiền của cả 2 trang: hiển thị đầy đủ số tiền hoàn, thông tin ngân hàng 3 trường (nếu có) và ô nhập `refundNote` tùy chọn (tối đa 255 ký tự), truyền `refundNote` vào `confirmRefund(ticketId, refundNote)`.
- Trong hộp thoại hủy vé của `admin-tickets.html` và thông báo hủy vé của `employee-tickets.html`: cập nhật thông điệp giải thích rõ chính sách hoàn theo thời gian (`≥ 24h`: 100%, `4–<24h`: 70%, `< 4h`: 0% không hoàn) và hiển thị đúng kết quả sau khi gọi `cancelTicket`.

---

## 5. Module tiện ích dùng chung & kiểm thử frontend

- Tạo `frontend/src/js/refund-policy.js` chứa các hàm thuần túy không phụ thuộc DOM:
  - `validateRefundBankInput({ refundBankName, refundAccountNumber, refundAccountHolder, reason })` → trả về danh sách/thông báo lỗi hợp lệ nhất quán với `FR-005`.
  - `validateRefundNote(note)` → kiểm tra tối đa 255 ký tự.
  - `formatRefundBankSummary(ticket)` → định dạng hiển thị 3 trường ngân hàng an toàn (escape HTML ở tầng render).
  - `calculateRefundPercentLabel(ticket)` → hiển thị tỷ lệ hoàn tương ứng với `refundAmount / totalPrice`.
- Tạo `frontend/tests/refund-policy.test.js` chạy cùng `npm test` (`node --test`).
