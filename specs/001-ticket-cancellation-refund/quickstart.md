# Hướng dẫn Kiểm chứng Nhanh (Quickstart): Hủy vé và Hoàn tiền tự động

**Tính năng**: `001-ticket-cancellation-refund`  
**Tham chiếu**: [spec.md](spec.md) | [data-model.md](data-model.md) | [graphql-api.md](contracts/graphql-api.md) | [ui-contracts.md](contracts/ui-contracts.md)

Tài liệu này mô tả cách thiết lập môi trường, chạy bộ kiểm thử tự động và thực hiện các kịch bản kiểm chứng đầu-cuối (end-to-end) sau khi hoàn tất triển khai.

---

## 1. Điều kiện tiên quyết & Biến môi trường

- Java 25, Maven Wrapper (`backend/mvnw.cmd` trên Windows hoặc `backend/mvnw` trên Linux/macOS).
- Node.js 20+ và npm cho `frontend/`.
- MySQL 8.0 (cục bộ hoặc qua `docker compose up -d`).
- Đảm bảo `.env` (hoặc biến môi trường hệ thống) đã khai báo `DB_PASSWORD` (và các biến theo `.env.example`) — không có biến môi trường mới nào cần bổ sung cho tính năng này.

---

## 2. Chạy kiểm thử tự động (Cổng chất lượng bắt buộc)

### 2.1. Kiểm thử Backend (JUnit 5 + `HttpGraphQlTester` + H2)
```powershell
cd backend
.\mvnw.cmd test
```
**Kết quả mong đợi**: 100% test pass, bao gồm các ca kiểm thử tích hợp mới cho:
- `previewCancelTicket` và `cancelMyTicket` ở đầy đủ các mốc (`≥ 24h`, `4h–<24h`, `< 4h`, đã khởi hành, `CHECKED_IN`, `PENDING`, lệch bậc hoàn, thiếu/sai định dạng 3 trường ngân hàng, khách khác hủy vé).
- `cancelTicket` bởi `EMPLOYEE`/`ADMIN` ở 3 mốc thời gian (`FR-017`) và chặn `CHECKED_IN`.
- `refundTickets` và `confirmRefund` (lọc theo trạng thái/từ khóa, lưu `refundNote` tùy chọn + `refundedAt` + `refundedBy`, chống duyệt trùng, chặn `CUSTOMER`).
- `dashboard` kiểm chứng công thức Doanh thu thực (`grossPaidRevenue - totalRefundAmount`) cùng `routeStats`, `tripStats`, `dailyRevenue`, `monthlyRevenue`.

### 2.2. Kiểm thử & Build Frontend (`node --test` + Vite)
```powershell
cd frontend
npm test
npm run build
```
**Kết quả mong đợi**:
- Toàn bộ unit test JS (bao gồm `tests/refund-policy.test.js`) đạt 100% pass.
- `vite build` đóng gói thành công tất cả các trang HTML bao gồm trang mới `refunds.html` không có lỗi hay cảnh báo vỡ import.

---

## 3. Khởi chạy cục bộ để kiểm chứng đầu-cuối

1. **Nạp dữ liệu mẫu (nếu dùng DB sạch)**: nạp `bus_ticket_db_backup.sql` vào MySQL `bus_ticket_db` (đã đồng bộ 6 cột mới của bảng `tickets`).
2. **Chạy Backend** (cổng `8080`):
   ```powershell
   cd backend
   .\mvnw.cmd spring-boot:run
   ```
3. **Chạy Frontend** (cổng `5173`):
   ```powershell
   cd frontend
   npm run dev
   ```
4. **Tài khoản mẫu mặc định** (từ `bus_ticket_db_backup.sql`):
   - Khách hàng (`CUSTOMER`): `khachhang` / `123456`
   - Nhân viên (`EMPLOYEE`): `nhanvien` / `123456`
   - Quản trị viên (`ADMIN`): `admin` / `123456`

---

## 4. Kịch bản kiểm chứng đầu-cuối (E2E)

| # | Kịch bản | Thao tác kiểm chứng | Kết quả kỳ vọng |
| --- | --- | --- | --- |
| 1 | **Hủy vé `PAID` trước `≥ 24 giờ`** | Đăng nhập `khachhang`, đặt và thanh toán vé cho chuyến khởi hành sau > 24 giờ → vào `my-tickets.html` bấm **Hủy vé** → kiểm tra hộp thoại hiển thị hoàn **100%** (phí 0%) → thử để trống ngân hàng (phải bị chặn) → nhập đủ Tên ngân hàng, Số TK, Chủ TK và lý do → bấm **Xác nhận hủy vé** | Ghế trống lại ngay trên `seat-selection.html`; vé thành `CANCELLED` + `REFUND_PENDING`; `refundAmount = 100%` giá vé; chi tiết ngân hàng & lý do hiển thị trên `my-tickets.html` |
| 2 | **Hủy vé `PAID` trong khoảng `4 đến < 24 giờ`** | Tương tự với chuyến khởi hành còn từ 4 đến dưới 24 giờ | Hộp thoại hiển thị hoàn **70%** (phí hủy **30%**); sau xác nhận ghế trống ngay, vé thành `CANCELLED` + `REFUND_PENDING`, `refundAmount = round(70% × giá vé)` |
| 3 | **Chặn khách hủy `< 4 giờ` hoặc `CHECKED_IN`** | Tạo vé cho chuyến còn < 4 giờ và 1 vé đã `CHECKED_IN` → kiểm tra trên `my-tickets.html` (và thử gọi trực tiếp GraphQL `cancelMyTicket`) | Giao diện và backend đều chặn, trả thông báo lý do rõ ràng, ghế và trạng thái vé giữ nguyên |
| 4 | **Hủy vé chưa thanh toán (`PENDING`)** | Đặt vé online chưa thanh toán (chuyến `≥ 4h`) → bấm **Hủy vé** | Hộp thoại báo hoàn **0 đ**, không bắt buộc nhập ngân hàng; sau xác nhận ghế trống ngay, vé `CANCELLED`, `refundAmount = 0`, không xuất hiện ở màn hình duyệt hoàn tiền |
| 5 | **Duyệt hoàn tiền (`EMPLOYEE` & `ADMIN`)** | Đăng nhập `nhanvien` (sau đó thử `admin`) → mở `refunds.html` từ thanh điều hướng → tìm vé vừa hủy ở bước 1 & 2 → kiểm tra đủ 3 trường ngân hàng, lý do hủy, số tiền hoàn → bấm **Xác nhận đã hoàn tiền**, nhập ghi chú/mã giao dịch tùy chọn → xác nhận | Vé chuyển sang `REFUNDED`, biến mất khỏi bộ lọc `REFUND_PENDING` và xuất hiện ở bộ lọc `REFUNDED` kèm người duyệt, thời điểm hoàn và mã giao dịch; đăng nhập lại `khachhang` thấy trạng thái `Đã hoàn tiền` |
| 6 | **Phân quyền bảo mật** | Đăng nhập `khachhang` truy cập trực tiếp `refunds.html` và gửi query `refundTickets` / mutation `confirmRefund` kèm JWT khách hàng | Giao diện chuyển hướng từ chối truy cập; GraphQL trả lỗi `FORBIDDEN` |
| 7 | **Doanh thu thực trên Admin Dashboard** | Đăng nhập `admin` → mở `admin-dashboard.html` trước và sau khi thực hiện các kịch bản 1, 2, 4, 5 | `Doanh thu thực = Tổng tiền vé đã thanh toán − Tổng số tiền hoàn trả` (vé hoàn 100% đóng góp 0đ, vé hoàn 70% đóng góp đúng 30% phí hủy, vé `PENDING` đóng góp 0đ); các số liệu chờ hoàn/đã hoàn, doanh thu theo tuyến/chuyến/ngày/tháng khớp hoàn toàn |
