# Nghiên cứu Kỹ thuật: Gửi Email Vé Điện Tử kèm Mã QR và Soát Vé bằng Camera QR

**Tính năng**: `002-qr-eticket-email-checkin`  
**Ngày tạo**: 2026-11-28  
**Tham chiếu**: [spec.md](spec.md)

Tài liệu này chốt các quyết định kỹ thuật bám sát kiến trúc `backend/` (Spring Boot 4.1.1 + Spring for GraphQL + Java 25) và `frontend/` (Vite 6 + Bootstrap 5 + ES Modules, không dùng Thymeleaf mới) cùng Hiến pháp dự án (`.specify/memory/constitution.md`).

---

## 1. Sinh mã QR phía Backend bằng ZXing và phân phối qua GraphQL

- **Quyết định**:
  - Bổ sung `com.google.zxing:core:3.5.3` và `com.google.zxing:javase:3.5.3` vào `backend/pom.xml`.
  - Tạo `QrCodeService` chịu trách nhiệm:
    - Tạo chuỗi chuẩn `"SGU-TICKET|" + ticketCode.toUpperCase()`.
    - Kiểm tra điều kiện cấp mã QR (`isQrEligible`): chỉ hợp lệ khi `paymentStatus == PAID` và `status != CANCELLED` và `status != PENDING_PAYMENT` (`FR-001`, `FR-004`).
    - Sinh ảnh PNG 260×260px (`ErrorCorrectionLevel.M`, `UTF-8`, margin=1) dùng chung cho cả email (dưới dạng `byte[]` nhúng `cid`) và giao diện frontend (dưới dạng `data:image/png;base64,...`).
    - Trích xuất mã vé chuẩn từ chuỗi quét (`extractTicketCode`): chấp nhận cả `"SGU-TICKET|<mã vé>"` (không phân biệt hoa/thường, bỏ khoảng trắng thừa) lẫn mã vé thuần.
  - Phơi bày 2 trường cộng thêm trên GraphQL `Ticket` (`qrPayload: String`, `qrCodeDataUrl: String`) qua `@SchemaMapping`: chỉ sinh PNG Base64 khi truy vấn GraphQL thực sự yêu cầu trường `qrCodeDataUrl` (không lưu ảnh vào MySQL, không phát sinh chi phí cho các truy vấn danh sách lớn).
- **Lý do**:
  - Giữ một nguồn chân lý duy nhất (Single Source of Truth) về định dạng và quyền cấp mã QR ở phía server (đáp ứng `FR-004` và `FR-017`).
  - Không phải thêm cột BLOB/TEXT lớn vào bảng `tickets`, giữ tương thích 100% với `bus_ticket_db_backup.sql`.
- **Phương án thay thế đã cân nhắc**:
  - *Sinh mã QR ở phía frontend bằng thư viện JS riêng*: Bị loại vì trùng lặp logic giữa frontend và backend (email vẫn bắt buộc sinh ảnh PNG ở backend để nhúng CID) và dễ lộ quy tắc sinh QR cho vé chưa hợp lệ.
  - *Tạo REST endpoint `/api/tickets/{id}/qr.png`*: Khó xác thực bằng thẻ `<img src>` vì trình duyệt không tự gắn header `Authorization: Bearer <JWT>` cho thẻ `<img>` (dễ dẫn tới truyền JWT qua query param kém an toàn). Dùng trường GraphQL `qrCodeDataUrl` đi qua đúng đường ống `POST /graphql` + JWT hiện có, an toàn tuyệt đối.

---

## 2. Gửi Email tự động bất đồng bộ sau khi Transaction Commit

- **Quyết định**:
  - Bổ sung `org.springframework.boot:spring-boot-starter-mail` vào `backend/pom.xml`.
  - Tạo `AsyncConfig` bật `@EnableAsync` với `ThreadPoolTaskExecutor` riêng (`emailTaskExecutor`, core=2, max=4, queue=100) để không ảnh hưởng luồng xử lý HTTP/GraphQL chính.
  - Định nghĩa các sự kiện miền bất biến (snapshot DTO không giữ tham chiếu lazy entity JPA) trong `com.sgu.busticket.event.TicketEmailEvents`:
    - `TicketsPaidEvent` (gồm danh sách tất cả vé trong cùng 1 đơn thanh toán để gửi **1 email gộp** theo quyết định Q1, kèm ảnh QR nhúng riêng cho từng ghế).
    - `TicketCancelledEvent` (chỉ phát khi khách hàng hoặc nhân viên/quản trị viên **chủ động hủy**, không phát khi hết hạn giữ ghế 10 phút `EXPIRED` theo quyết định Q4).
    - `TicketRefundedEvent` (phát sau `confirmRefund`).
  - Lắng nghe sự kiện bằng `@Async("emailTaskExecutor")` kết hợp `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)` trong `TicketEmailListener`:
    - Chỉ gửi thư khi transaction DB đã commit thành công (không gửi nhầm email nếu giao dịch bị rollback).
    - Bọc `try/catch (Exception)` toàn bộ quá trình tạo và gửi thư, chỉ ghi log cảnh báo nếu lỗi SMTP (`FR-005`).
- **Lý do**:
  - Tránh hoàn toàn `LazyInitializationException` trên thread bất đồng bộ nhờ truyền snapshot DTO thay vì Entity JPA.
  - Cô lập tuyệt đối lỗi mạng/SMTP khỏi luồng đặt vé, hủy vé và hoàn tiền (`SC-003`).
- **Phương án thay thế đã cân nhắc**:
  - *Gọi `javaMailSender.send(...)` đồng bộ trực tiếp trong `TicketService`*: Bị loại vì làm chậm request 2–5 giây và có thể gây lỗi giao dịch chính khi SMTP timeout.
  - *Dùng Thymeleaf để render email HTML*: Bị loại theo định hướng người dùng không mở rộng phụ thuộc Thymeleaf; thay bằng `EmailTemplateBuilder` thuần Java có `HtmlUtils.htmlEscape(...)` đầy đủ chống XSS/HTML injection, tốc độ cao và dễ viết unit test.

---

## 3. Nhúng ảnh QR trực tiếp trong Email (`cid:qrCode`)

- **Quyết định**:
  - Với đơn 1 vé (và trường hợp gửi lại vé đơn lẻ): nhúng ảnh bằng Content-ID chính xác là `qrCode` (`<img src="cid:qrCode" ...>`).
  - Với đơn nhiều ghế (1 email gộp theo Q1): vé đầu tiên dùng `cid:qrCode` (hoặc `cid:qrCode-1`), các vé tiếp theo dùng `cid:qrCode-2`, `cid:qrCode-3`...; mỗi vé gắn ảnh PNG qua `MimeMessageHelper.addInline(cid, new ByteArrayResource(pngBytes), "image/png")`.
  - Tạo `MimeMessageHelper(mimeMessage, MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED, "UTF-8")` để tương thích tốt nhất với Gmail, Outlook và Apple Mail.
- **Lý do**:
  - Ảnh hiển thị trực tiếp bên trong nội dung email không bị chặn tải ảnh ngoài, đáp ứng chính xác yêu cầu `cid:qrCode` và trường hợp hành khách mở email ở nơi sóng yếu.

---

## 4. Cấu hình SMTP bảo mật và chế độ an toàn khi chạy kiểm thử

- **Quyết định**:
  - Toàn bộ cấu hình email trong `backend/src/main/resources/application.properties` đọc từ biến môi trường:
    - `app.mail.enabled=${MAIL_ENABLED:false}` (mặc định `false` để chạy cục bộ không bị lỗi nếu chưa điền App Password; chỉ bật khi đặt `MAIL_ENABLED=true`).
    - `app.mail.from=${MAIL_FROM:${MAIL_USERNAME:no-reply@sgubusticket.local}}`
    - `spring.mail.host=${MAIL_HOST:smtp.gmail.com}`
    - `spring.mail.port=${MAIL_PORT:587}`
    - `spring.mail.username=${MAIL_USERNAME:}`
    - `spring.mail.password=${MAIL_PASSWORD:}`
    - Timeout kết nối/đọc/ghi 5 giây (`5000ms`), `auth=true`, `starttls.enable=true`.
  - Khai báo mẫu đầy đủ trong `.env.example` và truyền qua `docker-compose.yml`.
  - Trong `backend/src/test/resources/application-test.properties` đặt cứng `app.mail.enabled=false` và kiểm thử `EmailService` bằng mock `JavaMailSender` (`@MockitoBean`) — đảm bảo **0 email thật** được gửi ra ngoài khi chạy `mvnw test`.
- **Lý do**:
  - Tuân thủ tuyệt đối Nguyên tắc III của Hiến pháp (không hardcode bí mật, khai báo `.env.example`) và `FR-018`/`FR-019`.

---

## 5. Gửi lại email vé điện tử & Chống spam 60 giây (`FR-020`)

- **Quyết định**:
  - Thêm mutation `resendTicketEmail(ticketId: ID!): Boolean!` trong `BookingGraphQlController`:
    - Yêu cầu đăng nhập JWT (`currentUser.requireLogin()`).
    - Kiểm tra quyền: chỉ chủ sở hữu vé (`CUSTOMER`) hoặc nhân sự (`EMPLOYEE`, `ADMIN`) mới được gọi.
    - Kiểm tra vé phải ở trạng thái hợp lệ (`PAID` và chưa `CANCELLED`) và có địa chỉ email hợp lệ (ưu tiên `passengerEmail`, fallback `user.email`).
    - Chống gửi lặp 60 giây theo `ticketId` bằng `ConcurrentHashMap<Long, Instant>` dựa trên `Clock` chuẩn đã inject (nếu chưa đủ 60 giây thì trả lỗi rõ ràng kèm số giây còn lại).
    - Gọi `EmailService.sendBookingConfirmationAsync(...)` bất đồng bộ (hoặc phát sự kiện tương ứng).
- **Lý do**:
  - Không cần thêm cột DB riêng cho trạng thái rate-limit tạm thời 60 giây; dùng `Clock` giúp kiểm thử đơn vị/tích hợp hoàn toàn xác định.

---

## 6. Tích hợp Camera Quét QR trên Frontend bằng `html5-qrcode`

- **Quyết định**:
  - Cài đặt gói `html5-qrcode` vào `frontend/package.json` (`dependencies`) để Vite đóng gói trực tiếp vào bundle (không phụ thuộc CDN bên thứ ba có thể bị chậm/chặn khi chấm đồ án).
  - Tích hợp khu vực quét Camera QR ngay vào trang soát vé hiện có `frontend/employee-tickets.html` (chuyển logic sang module `frontend/src/js/pages/employee-tickets.js` cho gọn sạch và dễ bảo trì):
    - Nút **"Mở Camera Quét QR"** / **"Đóng Camera"** dùng `Html5Qrcode`: ưu tiên camera sau (`facingMode: "environment"`) trên điện thoại và tự động fallback sang webcam laptop.
    - Khi rời trang hoặc bấm đóng camera, gọi `scanner.stop()` và `scanner.clear()` để giải phóng phần cứng camera.
    - Bổ sung bộ lọc tùy chọn **"Chuyến đang soát"** (nạp danh sách chuyến từ `allTrips`, mặc định *Tất cả các chuyến* theo Q2), công tắc **Tự động soát vé (Auto Check-in)** và công tắc **Âm thanh báo hiệu** (dùng Web Audio API thuần trong `frontend/src/js/sound.js`, không cần file mp3).
    - Tách logic thuần túy (`parseQrTicketCode`, `shouldSkipDuplicateScan` với ngưỡng 2,5 giây, `classifyScanFeedback`) vào `frontend/src/js/qr-checkin.js` để viết unit test `node --test`.
    - Giữ nguyên thanh tìm kiếm và bảng soát vé thủ công ngay bên dưới để dự phòng khi không có camera (`FR-016`).
- **Lý do**:
  - Đáp ứng trọn vẹn `FR-010`–`FR-016`, tối ưu độ tin cậy khi demo trên cả laptop lẫn điện thoại, giữ đúng kiến trúc ES Modules + Vite thuần của `frontend/`.
