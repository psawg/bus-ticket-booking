# Hợp đồng Giao diện (Frontend UI Contracts): Vé Điện Tử QR & Soát Vé Camera QR

**Phạm vi**: `frontend/` (HTML5 + Bootstrap 5.3 + ES Modules + `html5-qrcode` + Vite 6; không dùng Thymeleaf)  
**Nguyên tắc UX**: Không hiển thị các chuỗi mã trạng thái kỹ thuật (`PAID`, `BOOKED`, `CHECKED_IN`, `CANCELLED`...) trong nhãn giao diện người dùng cuối — chỉ dùng tiếng Việt tự nhiên, dễ hiểu.

---

## 1. Thẻ Vé Điện Tử QR & In vé (`frontend/src/js/eticket-view.js`)

Module dùng chung cho cả `my-tickets.html` và `employee-pos.html`:
- Hàm `renderETicketCardsHtml(tickets)`: vẽ thẻ vé điện tử dạng thẻ lên xe (boarding pass) cho 1 hoặc nhiều vé:
  - Header thương hiệu **SGU BUS TICKET — Vé Điện Tử**.
  - Mã vé (font monospace nổi bật), tuyến đường, giờ khởi hành, tên xe + biển số, số ghế, tên và SĐT hành khách, giá vé, trạng thái thanh toán ("Đã thanh toán").
  - Hình ảnh mã QR (`<img src="${ticket.qrCodeDataUrl}" alt="Mã QR vé ...">`) sắc nét, căn giữa, kèm dòng mã vé bên dưới để dễ đối chiếu.
- Hàm `printETickets(tickets)`: mở cửa sổ/khung in sạch sẽ (`@media print`) chỉ chứa các thẻ vé điện tử QR (ẩn thanh điều hướng và các nút thao tác) để in vé giấy tại quầy POS hoặc khách tự in tại nhà.

---

## 2. Nâng cấp `frontend/my-tickets.html` & `frontend/src/js/pages/my-tickets.js` (`CUSTOMER`)

- Truy vấn `myTickets` mở rộng lấy thêm: `qrPayload`, `qrCodeDataUrl`, `passengerEmail` (hoặc chỉ tải `qrCodeDataUrl` cho các vé đã thanh toán — với danh sách cá nhân thường vài chục vé, trả trực tiếp cho vé hợp lệ rất nhẹ; vé `PENDING`/`CANCELLED` tự trả `null`).
- Cột thao tác:
  - Với vé hợp lệ (`status ∈ {BOOKED, CHECKED_IN}` và `paymentStatus === 'PAID'` và có `qrCodeDataUrl`): bổ sung nút **"Xem vé QR"** (icon `bi-qr-code`).
  - Với vé `PENDING_PAYMENT` hoặc `CANCELLED`: **không** hiển thị nút **"Xem vé QR"** (`FR-004`).
- Hộp thoại mới `#eTicketModal`:
  - Hiển thị thẻ vé điện tử QR (bằng `renderETicketCardsHtml([tk])`).
  - Các nút chân hộp thoại:
    - **"Gửi lại email vé"** (`#btnResendEmail`): gọi `resendTicketEmail(ticketId)`, khóa nút 60 giây kèm đếm ngược / thông báo xác nhận sau khi gửi thành công (`FR-020`).
    - **"In vé"** (`#btnPrintTicket`): gọi `printETickets([tk])`.
    - **"Đóng"**.

---

## 3. Nâng cấp `frontend/employee-pos.html` (`EMPLOYEE` & `ADMIN`)

- Cập nhật mutation `sellTicketsOffline` để lấy đầy đủ thông tin thẻ vé vừa xuất:
  `id ticketCode passengerName passengerPhone passengerEmail seatNumber totalPrice status paymentStatus qrPayload qrCodeDataUrl trip { departureTime route { departure destination } bus { busName licensePlate } }`.
- Ngay sau khi xuất vé tại quầy thành công:
  - Mở hộp thoại xác nhận xuất vé **`#posReceiptModal`** hiển thị đầy đủ thẻ vé điện tử kèm mã QR cho tất cả các ghế vừa bán (1 hoặc nhiều ghế) để khách giơ điện thoại chụp lại trực tiếp hoặc nhân viên bấm **"In tất cả vé"** (`printETickets(tickets)`).
  - Nếu có nhập email hành khách, hiển thị dòng thông báo nhẹ: *"Hệ thống đang gửi bản sao vé điện tử kèm mã QR tới email ..."*.

---

## 4. Nâng cấp `frontend/employee-tickets.html` + `frontend/src/js/pages/employee-tickets.js` (`EMPLOYEE` & `ADMIN`)

### 4.1. Khu vực Camera Quét QR (đặt ngay phía trên bảng soát vé thủ công)
- Thanh tiêu đề bổ sung nút nổi bật **"Mở Camera Quét QR"** (`#btnToggleQrScanner`) — đổi nhãn thành **"Đóng Camera"** khi đang chạy.
- Khung quét QR thu gọn/mở rộng (`#qrScannerPanel`, ẩn mặc định cho đến khi nhân viên bấm mở):
  - **Cột trái**: khung camera `#qrReader` (tích hợp `Html5Qrcode`, tự ưu tiên camera sau trên điện thoại / webcam trên laptop) + thông báo lỗi thân thiện `#qrCameraError` nếu không có camera hoặc bị từ chối quyền (`FR-016`).
  - **Cột phải**:
    - Bộ lọc tùy chọn **"Chuyến đang soát"** (`#qrTripFilter`, mặc định `""` = *"Tất cả các chuyến"*, nạp từ `allTrips`).
    - Công tắc **Tự động soát vé (Auto Check-in)** (`#autoCheckInSwitch`).
    - Công tắc **Âm thanh báo hiệu** (`#qrSoundSwitch`, bật mặc định).
    - Thẻ kết quả quét nhanh (`#qrScanResultCard`):
      - `CHECKED_IN_OK`: nền xanh lá, icon check, thông tin vé đầy đủ + *"Đã xác nhận lên xe thành công!"*.
      - `VALID`: nền xanh dương/trắng, thông tin vé đầy đủ (mã vé, hành khách, SĐT, tuyến, giờ chạy, số ghế, trạng thái vé & thanh toán) + nút lớn **"Xác nhận lên xe"**.
      - `ALREADY_CHECKED_IN`, `CANCELLED`, `UNPAID`, `WRONG_TRIP`, `NOT_FOUND`: nền cảnh báo **đỏ nổi bật**, nêu rõ lý do + chi tiết vé (nếu tìm thấy) và **không** hiển thị nút xác nhận lên xe.
- Chống quét trùng: gọi `shouldSkipDuplicateScan(code, lastScan, Date.now(), 2500)` trước khi gửi request.
- Âm thanh phản hồi: gọi `playSuccessBeep()` khi `VALID` / `CHECKED_IN_OK` / bấm xác nhận thành công; gọi `playErrorBeep()` với các trạng thái cảnh báo đỏ (khi `#qrSoundSwitch` đang bật).
- Giải phóng camera: tự động dừng camera khi bấm **"Đóng Camera"** hoặc khi rời trang (`beforeunload`).

### 4.2. Bảo toàn luồng thủ công dự phòng
- Giữ nguyên hoàn toàn ô tìm kiếm từ khóa, bộ lọc trạng thái, bảng danh sách vé, nút Check-in / Hủy / Xác nhận hoàn tiền hiện có ngay bên dưới; khi quét QR check-in thành công, tự động đồng bộ cập nhật hàng vé tương ứng trong bảng (nếu đang hiển thị).

---

## 5. Module tiện ích & kiểm thử Frontend

- `frontend/src/js/qr-checkin.js` (thuần túy, không phụ thuộc DOM):
  - `parseQrTicketCode(rawText)`
  - `shouldSkipDuplicateScan(code, lastScan, nowMs, cooldownMs = 2500)`
  - `classifyScanFeedback(scanResult)`
- `frontend/src/js/sound.js`: bộ tạo âm thanh Web Audio API (bắt lỗi an toàn nếu trình duyệt chưa cho phát âm thanh).
- `frontend/tests/qr-checkin.test.js`: unit test chạy cùng `npm test` (`node --test`).
