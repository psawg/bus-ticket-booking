# Hướng dẫn Kiểm chứng Nhanh (Quickstart): Email Vé Điện Tử QR & Soát Vé Camera QR

**Tính năng**: `002-qr-eticket-email-checkin`  
**Tham chiếu**: [spec.md](spec.md) | [data-model.md](data-model.md) | [graphql-api.md](contracts/graphql-api.md) | [ui-contracts.md](contracts/ui-contracts.md)

---

## 1. Cấu hình biến môi trường SMTP (tùy chọn để test gửi Gmail thật)

Mặc định `MAIL_ENABLED=false` (an toàn khi phát triển cục bộ và chạy test). Khi muốn kiểm thử gửi email thật qua Gmail:
1. Bật xác minh 2 bước trên tài khoản Gmail và tạo **App Password** (16 ký tự).
2. Khai báo trong tệp `.env` (tham khảo `.env.example`, **không commit `.env`**) hoặc Environment variables của IntelliJ / PowerShell:
   ```text
   MAIL_ENABLED=true
   MAIL_HOST=smtp.gmail.com
   MAIL_PORT=587
   MAIL_USERNAME=your-email@gmail.com
   MAIL_PASSWORD=xxxx-xxxx-xxxx-xxxx
   MAIL_FROM=your-email@gmail.com
   ```

---

## 2. Chạy bộ kiểm thử tự động (Cổng chất lượng bắt buộc)

### 2.1. Backend (`mvnw.cmd test` — KHÔNG gửi email thật, mock `JavaMailSender`)
```powershell
$env:JAVA_HOME = "C:\Users\psgex\.jdks\openjdk-25.0.1"
cd backend
.\mvnw.cmd test
```
**Kỳ vọng**: 100% pass, bao gồm các ca test mới:
- `QrCodeServiceTest`: sinh chuỗi `"SGU-TICKET|<code>"`, sinh PNG hợp lệ, trích xuất mã vé từ cả 2 định dạng, chặn vé chưa thanh toán/đã hủy.
- `EmailServiceTest` (mock `JavaMailSender`): kiểm chứng 3 loại email (đặt vé gộp nhiều ghế + ảnh `cid:qrCode`, hủy vé `PAID`/`PENDING`, hoàn tiền `REFUNDED`), cô lập lỗi khi `JavaMailSender` ném ngoại lệ, và bỏ qua khi `app.mail.enabled=false` hoặc thiếu email.
- `QrCheckInGraphQlTest`: kiểm chứng `ticketByQr`, `scanAndCheckInQr` (thủ công + Auto Check-in + lọc chuyến `WRONG_TRIP` + 4 lỗi `ALREADY_CHECKED_IN`/`CANCELLED`/`UNPAID`/`NOT_FOUND`), `resendTicketEmail` (giới hạn 60 giây + RBAC), và `qrCodeDataUrl` trên `myTickets` / `sellTicketsOffline`.

### 2.2. Frontend (`npm test` + `npm run build`)
```powershell
cd frontend
npm test
npm run build
```
**Kỳ vọng**: 100% unit test JS pass (bao gồm `tests/qr-checkin.test.js`) và `vite build` đóng gói sạch `html5-qrcode` cùng toàn bộ 24 trang HTML.

---

## 3. Kịch bản kiểm chứng đầu-cuối (E2E)

| # | Kịch bản | Thao tác | Kết quả kỳ vọng |
| --- | --- | --- | --- |
| 1 | **Xem & in vé QR (`CUSTOMER`)** | Đăng nhập `khachhang` → vào `my-tickets.html` → bấm **Xem vé QR** ở 1 vé đã thanh toán | Hiện thẻ vé điện tử kèm mã QR rõ nét, có nút **In vé** và **Gửi lại email vé**; vé chờ thanh toán hoặc đã hủy không có nút xem QR |
| 2 | **Bán vé POS hiện ngay QR (`EMPLOYEE`)** | Đăng nhập `nhanvien` → vào `employee-pos.html` → chọn 2 ghế, nhập email hành khách (và thử 1 lần không nhập email) → bấm xuất vé | Hộp thoại xác nhận mở ngay với 2 thẻ vé QR riêng biệt kèm nút **In tất cả vé**; nếu có email và `MAIL_ENABLED=true`, hộp thư nhận 1 email gộp chứa 2 thẻ vé + 2 ảnh QR hiển thị trực tiếp |
| 3 | **Email hủy vé & hoàn tiền** | Hủy 1 vé `PAID` trên `my-tickets.html` → vào `refunds.html` xác nhận đã hoàn tiền | Nhận đủ 2 email (1 email báo hủy kèm lý do/số tiền hoàn/tài khoản ngân hàng; 1 email xác nhận đã hoàn tiền kèm ghi chú/mã giao dịch); giao dịch phản hồi ngay không bị chậm |
| 4 | **Gửi lại email vé & chống spam 60s** | Trong modal Xem vé QR bấm **Gửi lại email vé** 2 lần liên tiếp | Lần 1 thành công; lần 2 trong vòng 60 giây báo lỗi nhắc đợi đủ 60 giây |
| 5 | **Soát vé Camera QR + Auto Check-in** | Đăng nhập `nhanvien` → vào `employee-tickets.html` → bấm **Mở Camera Quét QR** → quét mã QR vé `BOOKED + PAID` ở chế độ thường rồi thử bật **Auto Check-in** | Hiện thẻ thông tin vé đầy đủ, âm báo thành công, tự chuyển sang `Đã lên xe` khi bật Auto Check-in; quét lại lần nữa sau 3 giây hiện thẻ cảnh báo đỏ *"đã lên xe trước đó"* |
| 6 | **Cảnh báo nhầm chuyến & lỗi camera** | Chọn 1 chuyến cụ thể ở mục **"Chuyến đang soát"** rồi quét vé của chuyến khác; thử chặn quyền camera | Hiện cảnh báo đỏ *"Vé thuộc chuyến khác"* và không tự check-in; khi chặn camera hiện thông báo hướng dẫn và vẫn tra cứu thủ công bình thường |
