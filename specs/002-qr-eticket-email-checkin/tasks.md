---

description: "Danh sách tác vụ triển khai theo thứ tự phụ thuộc cho tính năng Gửi Email Vé Điện Tử kèm Mã QR và Soát Vé bằng Camera QR"
---

# Danh sách Tác vụ: Gửi Email Vé Điện Tử kèm Mã QR và Soát Vé bằng Camera QR

**Đầu vào**: Các tài liệu thiết kế tại `specs/002-qr-eticket-email-checkin/`  
**Tài liệu nền**: [plan.md](plan.md), [spec.md](spec.md), [research.md](research.md), [data-model.md](data-model.md), [contracts/graphql-api.md](contracts/graphql-api.md), [contracts/ui-contracts.md](contracts/ui-contracts.md), [quickstart.md](quickstart.md)

**Kiểm thử**: Bao gồm đầy đủ kiểm thử tự động backend (JUnit 5 + `HttpGraphQlTester` + H2 + mock `JavaMailSender`) và frontend (`node --test` + `vite build`) theo Nguyên tắc V của Hiến pháp dự án (`.specify/memory/constitution.md`).

**Tổ chức**: Các tác vụ được gom theo từng Kịch bản Người dùng (`[US1]`, `[US2]`, `[US3]`) theo thứ tự ưu tiên để triển khai tăng dần và kiểm thử độc lập từng phần.

## Quy ước định dạng: `[ID] [P?] [Story] Mô tả kèm đường dẫn tệp`

- **[P]**: Có thể thực hiện song song (tệp độc lập, không phụ thuộc tác vụ chưa hoàn thành)
- **[Story]**: Kịch bản người dùng tương ứng (`[US1]`, `[US2]`, `[US3]`)
- Mọi ràng buộc trường dữ liệu trích dẫn trực tiếp nguồn chuẩn [data-model.md](data-model.md) theo đúng tên `Entity.field`

## Quy ước đường dẫn

- **Backend**: `backend/pom.xml`, `backend/src/main/...`, `backend/src/test/...`
- **Frontend**: `frontend/package.json`, `frontend/*.html`, `frontend/src/js/...`, `frontend/tests/...`
- **Cấu hình môi trường**: `.env.example`, `docker-compose.yml` tại thư mục gốc kho mã

---

## Phase 1: Thiết lập Phụ thuộc & Cấu hình Hạ tầng (Setup)

**Mục đích**: Bổ sung thư viện mail/QR ở backend, cài `html5-qrcode` ở frontend và cấu hình thông số SMTP an toàn qua biến môi trường.

- [X] T001 Thêm phụ thuộc `spring-boot-starter-mail`, `com.google.zxing:core:3.5.3` và `com.google.zxing:javase:3.5.3` vào `backend/pom.xml`
- [X] T002 [P] Cài đặt gói `html5-qrcode` vào `frontend/package.json` (`npm install html5-qrcode` trong `frontend/`)
- [X] T003 [P] Cấu hình `spring.mail.*` (`host`, `port`, `username`, `password`, `starttls`, timeout) và `app.mail.enabled`/`app.mail.from` đọc hoàn toàn từ biến môi trường (`MAIL_ENABLED`, `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` theo mục 2.5 của `data-model.md`) trong `backend/src/main/resources/application.properties`
- [X] T004 [P] Khai báo biến môi trường mẫu an toàn `MAIL_ENABLED`, `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` trong `.env.example`
- [X] T005 [P] Truyền các biến môi trường `MAIL_ENABLED`, `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` vào dịch vụ `bus-ticket-app` trong `docker-compose.yml`
- [X] T006 [P] Bổ sung `app.mail.enabled=false` đảm bảo tuyệt đối không gửi email thật khi chạy kiểm thử tự động trong `backend/src/test/resources/application-test.properties`

---

## Phase 2: Nền tảng Bắt buộc (Foundational — Chặn mọi Kịch bản Người dùng)

**Mục đích**: Xây dựng dịch vụ sinh/giải mã QR dùng chung, cấu hình `@EnableAsync` cho luồng email nền và mở rộng cộng thêm hợp đồng GraphQL.

**⚠️ QUAN TRỌNG**: Không bắt đầu các Kịch bản Người dùng trước khi hoàn tất Phase 2.

- [X] T007 Tạo cấu hình `@EnableAsync` và `ThreadPoolTaskExecutor` mang tên `emailTaskExecutor` theo mục 2 của `research.md` trong `backend/src/main/java/com/sgu/busticket/config/AsyncConfig.java`
- [X] T008 [P] Tạo `QrCodeService` (định dạng `Ticket.qrPayload` từ `Ticket.ticketCode`, kiểm tra điều kiện cấp QR theo `Ticket.paymentStatus` và `Ticket.status`, sinh ảnh PNG & `Ticket.qrCodeDataUrl` bằng ZXing, trích xuất mã vé từ cả `"SGU-TICKET|<code>"` và mã vé thuần theo `data-model.md`) trong `backend/src/main/java/com/sgu/busticket/service/QrCodeService.java`
- [X] T009 Mở rộng cộng thêm (tương thích ngược) lược đồ GraphQL bổ sung `Ticket.qrPayload`, `Ticket.qrCodeDataUrl`, kiểu `QrScanResult` (`QrScanResult.valid`, `QrScanResult.code`, `QrScanResult.message`, `QrScanResult.autoCheckedIn`, `QrScanResult.ticket`), truy vấn `ticketByQr` và biến đổi `scanAndCheckInQr`, `resendTicketEmail` theo `contracts/graphql-api.md` trong `backend/src/main/resources/graphql/schema.graphqls`

**Điểm kiểm tra (Checkpoint)**: Nền tảng QR, Async và GraphQL schema đã sẵn sàng — có thể triển khai độc lập US1, US2 và US3.

---

## Phase 3: Kịch bản Người dùng 1 — Xem, chụp và in vé điện tử kèm mã QR cho Khách hàng và Quầy POS (Ưu tiên: P1) 🎯 MVP

**Mục tiêu**: Cấp mã QR chuẩn `"SGU-TICKET|<mã vé>"` cho các vé `PAID` chưa bị hủy (chặn cấp cho `PENDING`/`CANCELLED`), cho phép khách hàng xem/in thẻ vé QR trên `my-tickets.html` và nhân viên hiển thị/in ngay thẻ vé QR sau khi xuất vé tại quầy POS (`employee-pos.html`).

**Kiểm thử độc lập**: Kiểm chứng `QrCodeServiceTest` + truy vấn GraphQL `myTickets` và `sellTicketsOffline` trả đúng `qrPayload`/`qrCodeDataUrl` cho vé `PAID` và `null` cho vé `PENDING`/`CANCELLED`; kiểm chứng hiển thị & in thẻ vé trên `my-tickets.html` và `employee-pos.html`.

### Triển khai Backend & Frontend cho Kịch bản 1

- [X] T010 [US1] Bổ sung `@SchemaMapping(typeName = "Ticket", field = "qrPayload")` và `@SchemaMapping(typeName = "Ticket", field = "qrCodeDataUrl")` (áp dụng điều kiện `Ticket.qrPayload` và `Ticket.qrCodeDataUrl` tại `data-model.md` qua `QrCodeService`) trong `backend/src/main/java/com/sgu/busticket/controller/BusTicketGraphQLController.java`
- [X] T011 [P] [US1] Tạo module dựng thẻ vé điện tử QR và tiện ích in vé (`renderETicketCardsHtml`, `printETickets`, hiển thị đầy đủ `Ticket.ticketCode`, `Ticket.passengerName`, `Ticket.passengerPhone`, `Ticket.seatNumber`, `Ticket.totalPrice`, `Ticket.trip`, `Ticket.qrCodeDataUrl` theo `data-model.md` và mục 1 của `contracts/ui-contracts.md`) trong `frontend/src/js/eticket-view.js`
- [X] T012 [P] [US1] Bổ sung hộp thoại `#eTicketModal` (khung thẻ vé QR, nút **In vé** và nút **Gửi lại email vé**) theo mục 2 của `contracts/ui-contracts.md` trong `frontend/my-tickets.html`
- [X] T013 [US1] Cập nhật `frontend/src/js/pages/my-tickets.js` tải `qrPayload`/`qrCodeDataUrl`, hiển thị nút **Xem vé QR** chỉ cho vé `PAID` chưa bị hủy, tích hợp mở `#eTicketModal`, in vé bằng `eticket-view.js` và gắn xử lý nút **Gửi lại email vé** (gọi `resendTicketEmail` kèm đếm ngược 60 giây)
- [X] T014 [P] [US1] Nâng cấp `frontend/employee-pos.html` mở rộng truy vấn `sellTicketsOffline` lấy `qrPayload`, `qrCodeDataUrl`, `trip`, `passengerName`, `passengerPhone`, `seatNumber`, `totalPrice`, `paymentStatus` và bổ sung hộp thoại xác nhận xuất vé `#posReceiptModal` hiển thị thẻ vé QR cho tất cả ghế vừa bán kèm nút **In tất cả vé** theo mục 3 của `contracts/ui-contracts.md`

### Kiểm thử cho Kịch bản 1

- [X] T015 [P] [US1] Viết unit test kiểm chứng `QrCodeService` (chuỗi `"SGU-TICKET|<code>"`, sinh ảnh PNG hợp lệ, trích xuất mã vé từ 2 định dạng có khoảng trắng/chữ thường, từ chối vé `PENDING` và `CANCELLED`) trong `backend/src/test/java/com/sgu/busticket/service/QrCodeServiceTest.java`

**Điểm kiểm tra (Checkpoint)**: Kịch bản 1 (MVP) hoạt động hoàn chỉnh — hành khách và quầy POS đều có vé điện tử QR chuẩn hóa để xem, chụp và in.

---

## Phase 4: Kịch bản Người dùng 2 — Nhân viên và Quản trị viên soát vé nhanh bằng Camera quét mã QR (Ưu tiên: P2)

**Mục tiêu**: Nâng cấp `employee-tickets.html` với nút **"Mở Camera Quét QR"** (`html5-qrcode`), bộ lọc tùy chọn **"Chuyến đang soát"**, công tắc **Auto Check-in**, âm thanh phản hồi phân biệt thành công/lỗi, chống quét trùng 2,5 giây, thẻ cảnh báo đỏ cho 5 trường hợp không hợp lệ và bảo toàn hoàn toàn luồng tra cứu thủ công dự phòng.

**Kiểm thử độc lập**: Kiểm chứng `QrCheckInGraphQlTest` (RBAC `EMPLOYEE`/`ADMIN` vs `CUSTOMER`, tra cứu 2 định dạng QR, Auto Check-in khóa dòng vé, lọc chuyến `WRONG_TRIP`, 4 trạng thái lỗi `ALREADY_CHECKED_IN`/`CANCELLED`/`UNPAID`/`NOT_FOUND`) và unit test `frontend/tests/qr-checkin.test.js`.

### Triển khai Backend & Frontend cho Kịch bản 2

- [X] T016 [US2] Triển khai record `QrScanResult` (`QrScanResult.valid`, `QrScanResult.code`, `QrScanResult.message`, `QrScanResult.autoCheckedIn`, `QrScanResult.ticket` theo `data-model.md`), phương thức `lookupTicketByQr(qrContent, expectedTripId)` và `scanAndCheckInByQr(qrContent, expectedTripId, autoCheckIn, staffName)` (`@Transactional`, khóa `findByIdForUpdate` khi tự động cập nhật `Ticket.status` và `Ticket.checkedInBy` theo `data-model.md`) trong `backend/src/main/java/com/sgu/busticket/service/TicketService.java`
- [X] T017 [US2] Bổ sung `@QueryMapping ticketByQr` và `@MutationMapping scanAndCheckInQr` (kiểm tra JWT `currentUser.requireRole("EMPLOYEE", "ADMIN")`, truyền tên nhân sự đang đăng nhập) theo `contracts/graphql-api.md` trong `backend/src/main/java/com/sgu/busticket/controller/BusTicketGraphQLController.java`
- [X] T018 [P] [US2] Tạo module tiện ích thuần túy `parseQrTicketCode`, `shouldSkipDuplicateScan` (ngưỡng 2,5 giây) và `classifyScanFeedback` (ánh xạ 7 mã `QrScanResult.code` tại `data-model.md` sang trạng thái tiếng Việt không lộ mã kỹ thuật) theo mục 5 của `contracts/ui-contracts.md` trong `frontend/src/js/qr-checkin.js`
- [X] T019 [P] [US2] Tạo module phát âm thanh báo hiệu Web Audio API (`playSuccessBeep`, `playErrorBeep`) theo mục 5 của `contracts/ui-contracts.md` trong `frontend/src/js/sound.js`
- [X] T020 [P] [US2] Nâng cấp giao diện `frontend/employee-tickets.html` thêm nút **Mở Camera Quét QR**, khung `#qrScannerPanel` (vùng camera `#qrReader`, cảnh báo lỗi camera `#qrCameraError`, bộ lọc **Chuyến đang soát** `#qrTripFilter`, công tắc **Auto Check-in**, công tắc âm thanh, thẻ kết quả `#qrScanResultCard`), giữ nguyên form tra cứu và bảng soát vé thủ công, chuyển script sang `/src/js/pages/employee-tickets.js`
- [X] T021 [US2] Tạo module xử lý trang soát vé tích hợp `Html5Qrcode` (ưu tiên camera sau / fallback webcam, giải phóng camera khi đóng hoặc rời trang), chống quét trùng 2,5 giây, lọc chuyến, Auto Check-in, âm thanh phản hồi, xác nhận lên xe thủ công và đồng bộ cập nhật bảng vé trong `frontend/src/js/pages/employee-tickets.js`

### Kiểm thử cho Kịch bản 2

- [X] T022 [P] [US2] Viết unit test JS kiểm chứng `parseQrTicketCode`, `shouldSkipDuplicateScan` và `classifyScanFeedback` trong `frontend/tests/qr-checkin.test.js`

**Điểm kiểm tra (Checkpoint)**: Kịch bản 1 và Kịch bản 2 hoạt động độc lập, quét camera QR và đối soát vé chạy mượt song song với tra cứu thủ công.

---

## Phase 5: Kịch bản Người dùng 3 — Gửi Email tự động bất đồng bộ cho đặt vé, hủy vé, hoàn tiền và gửi lại email (Ưu tiên: P3)

**Mục tiêu**: Tự động gửi email HTML trình bày dạng thẻ (kèm ảnh QR nhúng trực tiếp `cid:qrCode`, gộp 1 thư cho đơn nhiều ghế) bất đồng bộ sau commit cho 3 sự kiện (*Đặt vé `PAID`* online & POS có email, *Chủ động hủy vé* — không gửi khi `EXPIRED`, *Xác nhận hoàn tiền `REFUNDED`*), bổ sung thao tác **Gửi lại email vé** (giới hạn 60 giây), cô lập tuyệt đối lỗi SMTP và bảo đảm không gửi thư thật khi test.

**Kiểm thử độc lập**: Kiểm chứng `EmailServiceTest` (mock `JavaMailSender`, kiểm tra nội dung HTML & `cid:qrCode` cho 3 kịch bản, cô lập lỗi `MailSendException`, tắt gửi khi `app.mail.enabled=false`) và `QrCheckInGraphQlTest` (kiểm tra `resendTicketEmail` giới hạn 60s + RBAC + sự kiện email kích hoạt sau commit).

### Triển khai Backend cho Kịch bản 3

- [X] T023 [P] [US3] Tạo các bản ghi sự kiện miền và snapshot dữ liệu bất biến `TicketEmailSnapshot` (`TicketEmailSnapshot.ticketId`, `TicketEmailSnapshot.ticketCode`, `TicketEmailSnapshot.passengerName`, `TicketEmailSnapshot.passengerPhone`, `TicketEmailSnapshot.routeLabel`, `TicketEmailSnapshot.departureTime`, `TicketEmailSnapshot.busName`, `TicketEmailSnapshot.licensePlate`, `TicketEmailSnapshot.seatNumber`, `TicketEmailSnapshot.totalPrice`, `TicketEmailSnapshot.paymentStatus`, `TicketEmailSnapshot.cancelReason`, `TicketEmailSnapshot.refundAmount`, `TicketEmailSnapshot.refundBankSummary`, `TicketEmailSnapshot.refundedAt`, `TicketEmailSnapshot.refundNote` theo `data-model.md`) cùng `TicketsPaidEvent`, `TicketCancelledEvent`, `TicketRefundedEvent` trong `backend/src/main/java/com/sgu/busticket/event/TicketEmailEvents.java`
- [X] T024 [P] [US3] Tạo `EmailTemplateBuilder` thuần Java (không dùng Thymeleaf) dựng 3 mẫu email HTML tiếng Việt có escape HTML an toàn: email xác nhận đặt vé gộp nhiều ghế nhúng `cid:qrCode` (và `cid:qrCode-2`, ...), email thông báo hủy vé (kèm lý do, số tiền dự kiến hoàn & 3 trường ngân hàng nếu `PAID`) và email xác nhận đã hoàn tiền (`REFUNDED`) trong `backend/src/main/java/com/sgu/busticket/service/EmailTemplateBuilder.java`
- [X] T025 [US3] Tạo `EmailService` sử dụng `JavaMailSender`, `QrCodeService` và `EmailTemplateBuilder` để tạo `MimeMessage` kèm ảnh PNG QR nhúng inline (`cid:qrCode`), kiểm tra `app.mail.enabled` và validate định dạng email (`Ticket.passengerEmail` / email tài khoản theo `data-model.md`), bọc bắt lỗi cô lập tuyệt đối và cung cấp bộ chống gửi lặp 60 giây dùng `Clock` trong `backend/src/main/java/com/sgu/busticket/service/EmailService.java`
- [X] T026 [US3] Tạo `TicketEmailListener` lắng nghe `TicketsPaidEvent`, `TicketCancelledEvent`, `TicketRefundedEvent` bằng `@Async("emailTaskExecutor")` + `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)` gọi `EmailService` và ghi log an toàn trong `backend/src/main/java/com/sgu/busticket/event/TicketEmailListener.java`
- [X] T027 [US3] Tích hợp `ApplicationEventPublisher` vào `TicketService` để phát `TicketsPaidEvent` (trong `confirmOnlinePayment` và `bookSeatsOffline`), `TicketCancelledEvent` (trong `cancelTicketByCustomer` và `cancelTicket`, **không** phát trong `releaseExpiredPendingTickets`/`cancelPendingPayment`), `TicketRefundedEvent` (trong `confirmRefund`), đồng thời triển khai `resendTicketEmail(ticketId, requester)` (kiểm tra quyền chủ vé hoặc `EMPLOYEE`/`ADMIN`, vé `PAID` chưa hủy, email hợp lệ và giới hạn 60s) trong `backend/src/main/java/com/sgu/busticket/service/TicketService.java`
- [X] T028 [US3] Bổ sung `@MutationMapping resendTicketEmail` (kiểm tra JWT qua `currentUser.requireLogin()`) theo `contracts/graphql-api.md` trong `backend/src/main/java/com/sgu/busticket/graphql/BookingGraphQlController.java`

### Kiểm thử cho Kịch bản 3 & Tích hợp GraphQL

- [X] T029 [P] [US3] Viết unit test cho `EmailService` & `EmailTemplateBuilder` dùng mock `JavaMailSender` (xác minh 3 loại email, đơn nhiều ghế gộp 1 thư kèm ảnh `cid:qrCode`, cô lập ngoại lệ `MailSendException`, không gửi khi `app.mail.enabled=false` hoặc email trống/sai định dạng) trong `backend/src/test/java/com/sgu/busticket/service/EmailServiceTest.java`
- [X] T030 [P] [US3] Viết test tích hợp GraphQL bao phủ `qrPayload`/`qrCodeDataUrl` trên `myTickets` và `sellTicketsOffline`, `ticketByQr`, `scanAndCheckInQr` (đủ 7 mã `QrScanResult.code`, lọc chuyến, Auto Check-in, RBAC chặn `CUSTOMER`) và `resendTicketEmail` (thành công, chặn gửi lặp trong 60s, chặn khách khác, chặn vé chưa thanh toán) với `@MockitoBean JavaMailSender` trong `backend/src/test/java/com/sgu/busticket/graphql/QrCheckInGraphQlTest.java`

**Điểm kiểm tra (Checkpoint)**: Toàn bộ 3 Kịch bản Người dùng (US1, US2, US3) hoàn chỉnh và kiểm thử độc lập thành công.

---

## Phase 6: Hoàn thiện & Kiểm định Cổng Chất lượng (Polish & Cross-Cutting Concerns)

**Mục đích**: Xác minh xanh 100% toàn bộ bộ test backend + frontend, kiểm tra đóng gói Vite kèm `html5-qrcode` và đối chiếu không lộ bí mật SMTP.

- [X] T031 Chạy toàn bộ bộ test tự động backend (`cd backend && .\mvnw.cmd test`) và xác minh 100% pass, 0 email thật được gửi ra ngoài trong thư mục `backend/`
- [X] T032 [P] Chạy toàn bộ unit test và đóng gói build kiểm tra frontend (`cd frontend && npm test && npm run build`) xác nhận `html5-qrcode` và tất cả các trang HTML build sạch không lỗi trong thư mục `frontend/`
- [X] T033 Rà soát bảo mật cấu hình (đảm bảo không có mật khẩu SMTP nào bị hardcode, `.env.example` và `docker-compose.yml` đồng bộ) và đối chiếu các kịch bản E2E trong `specs/002-qr-eticket-email-checkin/quickstart.md`

---

## Phụ thuộc & Thứ tự Thực thi

### Phụ thuộc giữa các Giai đoạn (Phase)

- **Phase 1 (Setup)**: Bắt đầu ngay; `T001` (Maven dependencies) và `T002` (`npm install html5-qrcode`) chạy song song với các tệp cấu hình `T003`–`T006`.
- **Phase 2 (Foundational)**: Phụ thuộc `T001` — **CHẶN** toàn bộ Phase 3, 4, 5.
- **Phase 3 (US1 — P1)**, **Phase 4 (US2 — P2)**, **Phase 5 (US3 — P3)**:
  - Đều phụ thuộc hoàn tất Phase 2 (`T007`–`T009`).
  - Lưu ý cùng sửa `TicketService.java` giữa `T016` (US2) và `T027` (US3) và cùng sửa `BusTicketGraphQLController.java` giữa `T010` (US1) và `T017` (US2): nên triển khai theo thứ tự ưu tiên `US1 → US2 → US3`, trong khi các tệp độc lập trong từng phase chạy song song.
- **Phase 6 (Polish)**: Phụ thuộc hoàn tất US1, US2 và US3.

### Cơ hội Thực thi Song song (Parallel Opportunities)

- **Phase 1**: `T001`, `T002`, `T003`, `T004`, `T005`, `T006` chạy song song toàn bộ.
- **Phase 2**: `T007` (`AsyncConfig.java`), `T008` (`QrCodeService.java`), `T009` (`schema.graphqls`) chạy song song toàn bộ.
- **Phase 3 (US1)**: `T010`, `T011`, `T012`, `T014`, `T015` thao tác tệp khác nhau, chạy song song được (chỉ `T013` phụ thuộc `T011`/`T012`).
- **Phase 4 (US2)**: `T018`, `T019`, `T020`, `T022` chạy song song với `T016` → `T017`, sau đó hoàn thiện `T021`.
- **Phase 5 (US3)**: `T023` và `T024` chạy song song → `T025` → `T026`/`T027`/`T028` → `T029` và `T030` chạy song song.
- **Phase 6**: `T031` (backend test) và `T032` (frontend test + build) chạy song song.

---

## Ví dụ Thực thi Song song

### Kịch bản 1 (US1)
```text
# Sau Phase 2, thực thi song song các tệp độc lập:
- T010: BusTicketGraphQLController.java (@SchemaMapping qrPayload & qrCodeDataUrl)
- T011: frontend/src/js/eticket-view.js (render thẻ vé QR & in vé)
- T012: frontend/my-tickets.html (modal #eTicketModal)
- T014: frontend/employee-pos.html (modal #posReceiptModal)
- T015: backend/src/test/java/com/sgu/busticket/service/QrCodeServiceTest.java
```

### Kịch bản 2 (US2)
```text
# Thực thi song song backend và helper/HTML frontend:
- T016 → T017: TicketService.java & BusTicketGraphQLController.java
- T018: frontend/src/js/qr-checkin.js
- T019: frontend/src/js/sound.js
- T020: frontend/employee-tickets.html
- T022: frontend/tests/qr-checkin.test.js
```

---

## Chiến lược Triển khai

### Ưu tiên MVP (Kịch bản 1 trước)
1. Hoàn tất **Phase 1 (Setup)** và **Phase 2 (Foundational)** (`T001`–`T009`).
2. Hoàn tất **Phase 3 (US1 — P1)** (`T010`–`T015`).
3. **Dừng kiểm chứng độc lập**: hành khách xem/in được vé QR trên `my-tickets.html` và quầy POS xuất ngay vé QR để chụp/in.

### Giao hàng Tăng dần (Incremental Delivery)
1. Setup + Foundational (`T001`–`T009`) → Nền tảng QR + Async + GraphQL sẵn sàng.
2. **US1** (`T010`–`T015`) → Vé điện tử QR & in vé (MVP!).
3. **US2** (`T016`–`T022`) → Soát vé bằng Camera QR + Auto Check-in + lọc chuyến + âm thanh.
4. **US3** (`T023`–`T030`) → Email bất đồng bộ sau commit cho 3 kịch bản + nút gửi lại 60s + bảo mật SMTP.
5. **Phase 6** (`T031`–`T033`) → Xác minh xanh 100% test backend (mock `JavaMailSender`), test & build frontend và kiểm tra bảo mật `.env`.

---

## Lưu ý

- Không sử dụng Thymeleaf cho giao diện mới hoặc mẫu email mới; toàn bộ giao diện đặt tại `frontend/` và mẫu email dựng trực tiếp trong `EmailTemplateBuilder.java`.
- Không hiển thị các mã trạng thái kỹ thuật thô (`PAID`, `BOOKED`, `CHECKED_IN`, `CANCELLED`...) trên nhãn giao diện người dùng cuối.
- Tuyệt đối không commit tệp `.env` chứa App Password thật lên Git; luôn giữ `app.mail.enabled=false` trong `application-test.properties`.
