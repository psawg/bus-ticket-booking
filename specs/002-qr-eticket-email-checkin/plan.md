# Kế hoạch Triển khai: Gửi Email Vé Điện Tử kèm Mã QR và Soát Vé bằng Camera QR

**Nhánh**: `002-qr-eticket-email-checkin` | **Ngày**: 2026-11-28 | **Đặc tả**: [spec.md](spec.md)

**Đầu vào**: Đặc tả tính năng tại [specs/002-qr-eticket-email-checkin/spec.md](spec.md), 4 quyết định đã chốt trong phiên `/speckit-clarify` (2026-11-28) và yêu cầu kiến trúc bám sát `backend/` + `frontend/` (không dùng Thymeleaf).

## Tóm tắt

Bổ sung hoàn chỉnh hệ thống **Vé điện tử QR, Email thông báo tự động bất đồng bộ và Soát vé bằng Camera QR**:
- **Backend (`backend/`)**: Thêm `spring-boot-starter-mail` và ZXing (`core` + `javase`) vào `pom.xml`; xây dựng `QrCodeService` (sinh chuỗi `"SGU-TICKET|<mã vé>"`, ảnh PNG, Data URL và trích xuất mã vé từ cả 2 định dạng); bật `@EnableAsync` (`AsyncConfig`) + mô hình sự kiện sau commit (`@TransactionalEventListener(AFTER_COMMIT)`) cho `EmailService` + `EmailTemplateBuilder` gửi bất đồng bộ 3 loại email HTML nhúng ảnh QR trực tiếp (`cid:qrCode`, gộp 1 email cho đơn nhiều ghế, không gửi email hủy cho đơn tự hết hạn `EXPIRED`, cô lập lỗi SMTP tuyệt đối); nạp cấu hình SMTP hoàn toàn từ biến môi trường và mặc định tắt gửi thật khi chạy test; mở rộng cộng thêm `schema.graphqls` với `Ticket.qrPayload`, `Ticket.qrCodeDataUrl`, `QrScanResult`, `ticketByQr`, `scanAndCheckInQr` và `resendTicketEmail` (chống spam 60 giây) kèm kiểm tra JWT/RBAC chặt chẽ ở tầng server.
- **Frontend (`frontend/`, không dùng Thymeleaf)**: Cài đặt `html5-qrcode` vào `frontend/package.json`; tách module thẻ vé QR & in vé dùng chung (`eticket-view.js`), helper giải mã/chống quét lặp (`qr-checkin.js`), âm thanh Web Audio API (`sound.js`); nâng cấp `my-tickets.html` (xem thẻ vé QR, in vé, gửi lại email vé), `employee-pos.html` (hộp thoại thẻ vé QR ngay sau xuất vé tại quầy kèm in vé) và `employee-tickets.html` (nút **Mở Camera Quét QR**, bộ lọc **Chuyến đang soát**, công tắc **Auto Check-in** & âm thanh, thẻ cảnh báo đỏ cho các trường hợp không hợp lệ, giữ nguyên tra cứu thủ công dự phòng).

## Ngữ cảnh Kỹ thuật

**Ngôn ngữ / Phiên bản**: Java 25 (backend), JavaScript ES Modules / HTML5 / CSS3 (frontend)

**Thư viện & Framework chính**:
- Backend: Spring Boot 4.1.1, Spring for GraphQL, Spring Data JPA, Spring Security + JWT, **Spring Boot Starter Mail** *(mới)*, **ZXing `core` & `javase` 3.5.3** *(mới)*, Lombok
- Frontend: Vite 6, Bootstrap 5.3, Bootstrap Icons, **`html5-qrcode`** *(mới)*, Web Audio API chuẩn trình duyệt

**Lưu trữ**: Không thay đổi lược đồ MySQL (0 cột/bảng mới, tương thích 100% với `bus_ticket_db_backup.sql`)

**Kiểm thử**:
- Backend: JUnit 5 + `HttpGraphQlTester` + H2 + `@MockitoBean JavaMailSender` (`cd backend && .\mvnw.cmd test`, đảm bảo `app.mail.enabled=false` trong `application-test.properties`)
- Frontend: `node --test` + `vite build` (`cd frontend && npm test && npm run build`)

**Nền tảng đích**: Web Application trên trình duyệt máy tính (webcam) và điện thoại (camera sau), múi giờ chuẩn `Asia/Ho_Chi_Minh` (UTC+7)

**Loại dự án**: Ứng dụng Web tách biệt 2 dự án độc lập (`backend/` + `frontend/`)

**Mục tiêu Hiệu năng**: Soát vé bằng Camera QR dưới 5 giây (dưới 2 giây với Auto Check-in — `SC-002`); gửi email bất đồng bộ không làm tăng độ trễ giao dịch chính (`SC-003`)

**Ràng buộc**:
- Không hardcode tài khoản/mật khẩu SMTP; nạp toàn bộ từ biến môi trường và khai báo mẫu trong `.env.example` + `docker-compose.yml`
- Không gửi email thật khi chạy bộ test tự động (`mvnw test`)
- Không dùng Thymeleaf cho giao diện mới hoặc mẫu email mới
- Kiểm tra phân quyền JWT (`CUSTOMER`, `EMPLOYEE`, `ADMIN`) ở phía server cho mọi resolver mới

**Quy mô / Phạm vi**: 20 yêu cầu chức năng (`FR-001`–`FR-020`), 0 thay đổi bảng DB, 1 kiểu GraphQL mới (`QrScanResult`), 2 trường tính toán trên `Ticket`, 1 Query mới (`ticketByQr`), 2 Mutation mới (`scanAndCheckInQr`, `resendTicketEmail`), nâng cấp 3 trang frontend (`my-tickets.html`, `employee-pos.html`, `employee-tickets.html`)

## Kiểm tra Tuân thủ Hiến pháp (Constitution Check)

*CỔNG BẮT BUỘC: Đạt trước Phase 0 và xác minh lại sau Phase 1.*

| Nguyên tắc Hiến pháp | Kiểm tra trước thiết kế | Kiểm tra sau thiết kế Phase 1 | Ghi chú |
| --- | --- | --- | --- |
| **I. Kiến trúc tách biệt `backend/` & `frontend/`** | ĐẠT | ĐẠT | Backend tuân thủ `GraphQL Controller → Service → Event/Mail → Repository → Entity`; toàn bộ giao diện QR và camera đặt trong `frontend/` (Vite + `html5-qrcode`), không thêm bất kỳ template Thymeleaf nào vào `backend/` |
| **II. Phân quyền chặt chẽ 3 vai trò (RBAC)** | ĐẠT | ĐẠT | `ticketByQr` & `scanAndCheckInQr` yêu cầu `CurrentUser.requireRole("EMPLOYEE", "ADMIN")`; `resendTicketEmail` kiểm tra chủ sở hữu `CUSTOMER` hoặc `EMPLOYEE`/`ADMIN`; `myTickets` chỉ trả vé của chính người đăng nhập |
| **III. Cấu hình qua biến môi trường & Không hardcode bí mật** | ĐẠT | ĐẠT | Toàn bộ `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`, `MAIL_ENABLED` nạp qua biến môi trường, khai báo mẫu an toàn trong `.env.example` & `docker-compose.yml`, mặc định tắt trong `application-test.properties` |
| **IV. Validate dữ liệu chặt chẽ & Toàn vẹn nghiệp vụ** | ĐẠT | ĐẠT | Chặn cấp QR cho vé `PENDING`/`CANCELLED`; validate định dạng email & escape HTML chống XSS trong email; khóa dòng vé (`findByIdForUpdate`) khi Auto Check-in tránh check-in trùng; chống spam gửi lại email 60 giây; múi giờ thống nhất `Asia/Ho_Chi_Minh` |
| **V. Tương thích ngược & Kỷ luật kiểm thử** | ĐẠT | ĐẠT | Schema GraphQL mở rộng cộng thêm, không sửa bảng DB hay `bus_ticket_db_backup.sql`, giữ nguyên ô tra cứu thủ công trên `employee-tickets.html`; bổ sung đầy đủ test backend (mock `JavaMailSender`) và unit test + build frontend |

**Kết luận Cổng Hiến pháp**: **ĐẠT 5/5 nguyên tắc** — không có vi phạm cần ngoại lệ.

## Cấu trúc Dự án

### Tài liệu thiết kế (tính năng này)

```text
specs/002-qr-eticket-email-checkin/
├── spec.md                    # Đặc tả tính năng đã qua /speckit-clarify
├── plan.md                    # Kế hoạch triển khai này (/speckit-plan)
├── research.md                # Nghiên cứu kỹ thuật & quyết định kiến trúc (Phase 0)
├── data-model.md              # Mô hình DTO, sự kiện email & luồng trạng thái QR (Phase 1)
├── quickstart.md              # Hướng dẫn cấu hình SMTP & kiểm chứng E2E (Phase 1)
├── contracts/
│   ├── graphql-api.md         # Hợp đồng GraphQL (Ticket QR, QrScanResult, resendTicketEmail)
│   └── ui-contracts.md        # Hợp đồng giao diện (my-tickets, POS, employee-tickets camera)
├── checklists/
│   └── requirements.md        # Danh mục kiểm tra chất lượng đặc tả (16/16 đạt)
└── tasks.md                   # Danh sách tác vụ (/speckit-tasks — chưa tạo ở bước này)
```

### Mã nguồn ảnh hưởng (từ thư mục gốc kho mã)

```text
.env.example                                                     # Bổ sung biến mẫu MAIL_ENABLED, MAIL_HOST, MAIL_PORT, MAIL_USERNAME, MAIL_PASSWORD, MAIL_FROM
docker-compose.yml                                               # Truyền các biến môi trường MAIL_* vào container bus-ticket-app

backend/
├── pom.xml                                                      # Thêm spring-boot-starter-mail, com.google.zxing:core & javase (3.5.3)
├── src/main/resources/
│   ├── application.properties                                   # Cấu hình spring.mail.* & app.mail.* đọc từ biến môi trường (mặc định MAIL_ENABLED=false)
│   └── graphql/
│       └── schema.graphqls                                      # Mở rộng Ticket (qrPayload, qrCodeDataUrl); thêm QrScanResult, ticketByQr, scanAndCheckInQr, resendTicketEmail
├── src/main/java/com/sgu/busticket/
│   ├── config/
│   │   └── AsyncConfig.java                                     # [MỚI] @EnableAsync & ThreadPoolTaskExecutor riêng cho emailTaskExecutor
│   ├── event/
│   │   ├── TicketEmailEvents.java                               # [MỚI] Snapshot DTO & 3 sự kiện TicketsPaidEvent, TicketCancelledEvent, TicketRefundedEvent
│   │   └── TicketEmailListener.java                             # [MỚI] @Async + @TransactionalEventListener(AFTER_COMMIT) gọi EmailService, cô lập lỗi
│   ├── service/
│   │   ├── QrCodeService.java                                   # [MỚI] Định dạng SGU-TICKET|<code>, sinh PNG/Data URL bằng ZXing, trích xuất mã vé & kiểm tra điều kiện cấp QR
│   │   ├── EmailTemplateBuilder.java                            # [MỚI] Xây dựng 3 mẫu email HTML dạng thẻ vé/hủy/hoàn (escape HTML đầy đủ, nhúng cid:qrCode)
│   │   ├── EmailService.java                                    # [MỚI] Gửi MimeMessage kèm ảnh QR inline, tôn trọng app.mail.enabled, chống spam gửi lại 60s
│   │   └── TicketService.java                                   # Phát sự kiện email sau commit (đặt vé PAID, bán POS, hủy chủ động, hoàn tiền), xử lý tra cứu & Auto Check-in QR, resendTicketEmail
│   ├── controller/
│   │   └── BusTicketGraphQLController.java                      # Thêm @SchemaMapping qrPayload & qrCodeDataUrl, @QueryMapping ticketByQr, @MutationMapping scanAndCheckInQr (RBAC EMPLOYEE/ADMIN)
│   └── graphql/
│       └── BookingGraphQlController.java                        # Thêm @MutationMapping resendTicketEmail (RBAC chủ sở hữu hoặc EMPLOYEE/ADMIN)
└── src/test/
    ├── resources/
    │   └── application-test.properties                          # Đặt app.mail.enabled=false đảm bảo không gửi mail thật khi test
    └── java/com/sgu/busticket/
        ├── service/
        │   ├── QrCodeServiceTest.java                           # [MỚI] Unit test QrCodeService (định dạng, PNG, trích xuất 2 định dạng, điều kiện cấp QR)
        │   └── EmailServiceTest.java                            # [MỚI] Unit/Integration test EmailService với mock JavaMailSender (3 loại email, cid:qrCode, cô lập lỗi, tắt mail khi disabled)
        └── graphql/
            └── QrCheckInGraphQlTest.java                        # [MỚI] Test tích hợp GraphQL cho qrCodeDataUrl, ticketByQr, scanAndCheckInQr (6 trạng thái + lọc chuyến + Auto Check-in), resendTicketEmail (60s + RBAC)

frontend/
├── package.json                                                 # Thêm dependency html5-qrcode
├── my-tickets.html                                              # Bổ sung modal #eTicketModal (xem QR, in vé, gửi lại email vé)
├── employee-pos.html                                            # Bổ sung modal #posReceiptModal hiển thị thẻ vé QR ngay sau xuất vé + nút in vé
├── employee-tickets.html                                        # Bổ sung nút "Mở Camera Quét QR", khung quét camera, bộ lọc chuyến, Auto Check-in, thẻ kết quả & âm thanh (tách logic sang pages/employee-tickets.js)
├── src/js/
│   ├── eticket-view.js                                          # [MỚI] Render thẻ vé điện tử QR & tiện ích in vé (@media print) dùng chung cho my-tickets & POS
│   ├── qr-checkin.js                                            # [MỚI] Hàm thuần túy parseQrTicketCode, shouldSkipDuplicateScan (2.5s), classifyScanFeedback
│   ├── sound.js                                                 # [MỚI] Web Audio API tạo âm thanh báo thành công / cảnh báo lỗi
│   └── pages/
│       ├── my-tickets.js                                        # Tích hợp mở modal thẻ vé QR, in vé & nút gửi lại email vé
│       └── employee-tickets.js                                  # [MỚI] Tách logic trang soát vé + tích hợp Html5Qrcode, lọc chuyến, Auto Check-in, âm thanh & đồng bộ bảng thủ công
└── tests/
    └── qr-checkin.test.js                                       # [MỚI] Unit test JS cho qr-checkin.js
```

**Quyết định Cấu trúc**: Giữ nguyên kiến trúc 2 thư mục `backend/` và `frontend/`. Tách script trang `employee-tickets.html` sang `frontend/src/js/pages/employee-tickets.js` để import sạch `html5-qrcode`, `qr-checkin.js`, `sound.js` qua Vite ES Modules giống `my-tickets.js` và `refunds.js`.

## Theo dõi Độ phức tạp (Complexity Tracking)

Không có vi phạm Hiến pháp nào cần biện minh.
