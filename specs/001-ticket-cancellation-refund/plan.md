# Kế hoạch Triển khai: Hủy vé và Hoàn tiền tự động

**Nhánh**: `001-ticket-cancellation-refund` | **Ngày**: 2026-11-28 | **Đặc tả**: [spec.md](spec.md)

**Đầu vào**: Đặc tả tính năng tại [specs/001-ticket-cancellation-refund/spec.md](spec.md) cùng các quyết định đã chốt trong phiên `/speckit-clarify` (2026-11-28) và yêu cầu kiến trúc bám sát codebase hiện có (`backend/`, `frontend/`, `bus_ticket_db_backup.sql`).

## Tóm tắt

Xây dựng hoàn chỉnh luồng **Hủy vé theo chính sách thời gian và Duyệt hoàn tiền** cho hệ thống Bus Ticket Booking:
- **Backend (`backend/`)**: Mở rộng thực thể `Ticket` (thêm 6 cột lưu 3 trường tài khoản nhận hoàn tiền và dấu vết duyệt hoàn), bổ sung truy vấn khóa bi quan trong `TicketRepository`, triển khai chính sách hủy vé theo 3 mốc thời gian chuẩn múi giờ Việt Nam (`Asia/Ho_Chi_Minh`) và kiểm tra đổi bậc hoàn trong `TicketService`, cập nhật công thức **Doanh thu thực** (`Tổng tiền vé đã thanh toán − Tổng số tiền hoàn trả`, gộp cả `REFUND_PENDING` và `REFUNDED`) trong `DashboardService`, và mở rộng tương thích ngược `schema.graphqls` cùng các GraphQL Controller với kiểm tra JWT/RBAC chặt chẽ ở tầng server.
- **Frontend (`frontend/`)**: Nâng cấp hộp thoại hủy vé trên `my-tickets.html` (xem trước số tiền dự kiến hoàn từ backend, nhập lý do hủy và 3 trường ngân hàng bắt buộc cho vé `PAID`, xác nhận hoàn 0đ cho vé `PENDING`), bổ sung màn hình duyệt hoàn tiền chuyên biệt `refunds.html` + `src/js/pages/refunds.js` cho `EMPLOYEE` và `ADMIN` (hỗ trợ lọc/tìm kiếm và nhập mã giao dịch/ghi chú tùy chọn khi xác nhận `REFUNDED`), cập nhật `admin-dashboard.html` hiển thị **Doanh thu thực** và các chỉ số đối soát, đồng bộ điều hướng (`navbar.js`) và các màn hình quản lý vé hiện có (`employee-tickets.html`, `admin-tickets.html`) — tuyệt đối không dùng Thymeleaf.
- **CSDL mẫu**: Đồng bộ 6 cột mới và dữ liệu mẫu vào `bus_ticket_db_backup.sql`.

## Ngữ cảnh Kỹ thuật

**Ngôn ngữ / Phiên bản**: Java 25 (backend), JavaScript ES Modules / HTML5 / CSS3 (frontend)

**Thư viện & Framework chính**:
- Backend: Spring Boot 4.1.1, Spring for GraphQL (`POST /graphql`), Spring Data JPA (Hibernate), Spring Security + JWT (`jjwt 0.12.6`), Spring Boot Validation, Lombok
- Frontend: Vite 6 (Multi-Page App tự quét `.html`), Bootstrap 5.3, Bootstrap Icons, Chart.js 4.4

**Lưu trữ**: MySQL 8.0 (`utf8mb4`, `ddl-auto=update`), đồng bộ script khởi tạo `bus_ticket_db_backup.sql`; H2 in-memory cho bộ test tích hợp backend

**Kiểm thử**:
- Backend: JUnit 5 + `HttpGraphQlTester` + H2 (`cd backend && .\mvnw.cmd test`)
- Frontend: `node --test` + kiểm tra đóng gói Vite (`cd frontend && npm test && npm run build`)

**Nền tảng đích**: Web Application (Docker Compose / Windows & Linux server), múi giờ chuẩn `Asia/Ho_Chi_Minh` (UTC+7)

**Loại dự án**: Ứng dụng Web tách biệt 2 dự án độc lập (`backend/` + `frontend/`)

**Mục tiêu Hiệu năng**: Xem trước & hủy vé hoàn tất dưới 1 phút trải nghiệm người dùng (`SC-002`); nhả ghế tức thì trong cùng giao dịch (`SC-003`); tra cứu & xác nhận hoàn tiền dưới 30 giây (`SC-004`)

**Ràng buộc**:
- Phân quyền JWT + trạng thái `ACTIVE` bắt buộc ở tầng server cho mọi resolver (`CUSTOMER`, `EMPLOYEE`, `ADMIN`)
- Không hardcode bí mật; không thêm biến môi trường nhạy cảm mới
- Không dùng Thymeleaf cho giao diện mới; không phá vỡ hợp đồng `schema.graphqls` hoặc luồng VNPay/OAuth2 hiện có
- Chống race condition khi bấm đúp hủy vé hoặc hai nhân viên xác nhận hoàn tiền đồng thời

**Quy mô / Phạm vi**: 17 yêu cầu chức năng (`FR-001`–`FR-017`), mở rộng 1 bảng (`tickets`), thêm 2 GraphQL Query + 1 GraphQL Type + 1 Input, mở rộng 3 Mutation + 2 Type, thêm 1 trang HTML mới (`refunds.html`) và cập nhật 4 trang HTML hiện có

## Kiểm tra Tuân thủ Hiến pháp (Constitution Check)

*CỔNG BẮT BUỘC: Đạt trước Phase 0 và xác minh lại sau Phase 1.*

| Nguyên tắc Hiến pháp | Kiểm tra trước thiết kế | Kiểm tra sau thiết kế Phase 1 | Ghi chú |
| --- | --- | --- | --- |
| **I. Kiến trúc tách biệt `backend/` & `frontend/`** | ĐẠT | ĐẠT | Backend tuân thủ `GraphQL Controller → Service → Repository → Entity` trong `com.sgu.busticket`; giao diện mới (`refunds.html`) đặt hoàn toàn trong `frontend/` (Vite + Bootstrap 5), không thêm Thymeleaf vào `backend/` |
| **II. Phân quyền chặt chẽ 3 vai trò (RBAC)** | ĐẠT | ĐẠT | Mọi resolver đều kiểm tra JWT & vai trò qua `CurrentUser`: `previewCancelTicket`/`cancelMyTicket` kiểm tra đăng nhập + sở hữu vé; `refundTickets`/`cancelTicket`/`confirmRefund` kiểm tra `EMPLOYEE`/`ADMIN`; `dashboard` kiểm tra `ADMIN` |
| **III. Cấu hình qua biến môi trường & Không hardcode bí mật** | ĐẠT | ĐẠT | Không bổ sung khóa bí mật hay biến môi trường nhạy cảm mới; giữ nguyên cấu hình `.env` hiện hành |
| **IV. Validate dữ liệu chặt chẽ & Toàn vẹn nghiệp vụ** | ĐẠT | ĐẠT | Validate đầy đủ ở tầng Service (3 trường ngân hàng bắt buộc với vé `PAID`, regex số tài khoản, giới hạn 255 ký tự, mốc 24h/4h theo `Asia/Ho_Chi_Minh`, chống lệch bậc hoàn, khóa bi quan `FOR UPDATE` chống duyệt trùng) và trả lỗi chuẩn qua `GraphQlErrorResolver` không lộ stack trace |
| **V. Tương thích ngược & Kỷ luật kiểm thử** | ĐẠT | ĐẠT | Schema GraphQL mở rộng cộng thêm, 6 cột DB mới đều nullable, đồng bộ `bus_ticket_db_backup.sql`; có kế hoạch cập nhật bài test `BookingGraphQlTest.cancelMyTicket_paidTicket_setsRefundPending` do thay đổi nghiệp vụ bắt buộc nhập tài khoản ngân hàng khi hủy vé `PAID`, kèm bổ sung đầy đủ test backend (H2) và frontend (`node --test` + `vite build`) |

**Kết luận Cổng Hiến pháp**: **ĐẠT 5/5 nguyên tắc** — không có vi phạm cần ngoại lệ.

## Cấu trúc Dự án

### Tài liệu thiết kế (tính năng này)

```text
specs/001-ticket-cancellation-refund/
├── spec.md                    # Đặc tả tính năng đã qua /speckit-clarify
├── plan.md                    # Kế hoạch triển khai này (/speckit-plan)
├── research.md                # Kết quả nghiên cứu kỹ thuật (Phase 0)
├── data-model.md              # Mô hình dữ liệu & máy trạng thái (Phase 1)
├── quickstart.md              # Hướng dẫn kiểm chứng nhanh E2E (Phase 1)
├── contracts/
│   ├── graphql-api.md         # Hợp đồng GraphQL schema, RBAC & lỗi (Phase 1)
│   └── ui-contracts.md        # Hợp đồng giao diện các trang frontend/ (Phase 1)
├── checklists/
│   └── requirements.md        # Danh mục kiểm tra chất lượng đặc tả (16/16 đạt)
└── tasks.md                   # Danh sách tác vụ (/speckit-tasks — chưa tạo ở bước này)
```

### Mã nguồn ảnh hưởng (từ thư mục gốc kho mã)

```text
bus_ticket_db_backup.sql                                         # Đồng bộ 6 cột mới của bảng tickets + dữ liệu mẫu

backend/
├── src/main/resources/graphql/
│   └── schema.graphqls                                          # Mở rộng Ticket, Dashboard; thêm CancelPreview, CancelTicketInput, previewCancelTicket, refundTickets; cập nhật tham số optional cho cancelMyTicket, cancelTicket, confirmRefund
├── src/main/java/com/sgu/busticket/
│   ├── config/
│   │   └── TimeConfig.java                                      # [MỚI] Khai báo Bean Clock chuẩn múi giờ Asia/Ho_Chi_Minh
│   ├── entity/
│   │   └── Ticket.java                                          # Bổ sung 6 cột hoàn tiền (ngân hàng 3 trường, refundedAt, refundedBy, refundNote)
│   ├── repository/
│   │   └── TicketRepository.java                                # Bổ sung findByIdForUpdate (@Lock PESSIMISTIC_WRITE) & truy vấn danh sách hoàn tiền
│   ├── service/
│   │   ├── TicketService.java                                   # Chính sách hủy 24h/4h UTC+7, previewCancelTicket, validate 3 trường NH, chống lệch bậc hoàn, FR-017 cho NV/Admin, confirmRefund có refundNote + khóa đồng thời, searchRefundTickets
│   │   └── DashboardService.java                                # Công thức Doanh thu thực (grossPaidRevenue - totalRefundAmount), chỉ số chờ hoàn/đã hoàn, áp dụng đồng nhất cho routeStats/tripStats/dailyRevenue/monthlyRevenue
│   ├── controller/
│   │   └── BusTicketGraphQLController.java                      # Thêm Query refundTickets; cập nhật cancelTicket(ticketId, reason) & confirmRefund(ticketId, refundNote) kèm kiểm tra JWT EMPLOYEE/ADMIN
│   └── graphql/
│       └── BookingGraphQlController.java                        # Thêm Query previewCancelTicket; cập nhật cancelMyTicket(ticketId, input)
└── src/test/java/com/sgu/busticket/
    ├── support/
    │   └── GraphQlTestSupport.java                              # Bổ sung helper createTripAt(LocalDateTime) để kiểm thử xác định các mốc 24h/4h
    └── graphql/
        ├── BookingGraphQlTest.java                              # Cập nhật & mở rộng test hủy vé khách hàng (PAID/PENDING, 24h/4h/<4h, CHECKED_IN, validate NH, lệch bậc hoàn)
        ├── StaffOperationsTest.java                             # Mở rộng test refundTickets, confirmRefund (ghi chú tùy chọn, duyệt trùng, phân quyền) & cancelTicket vận hành (FR-017)
        └── AdminGraphQlTest.java                                # Mở rộng test Doanh thu thực trên Dashboard (100%, 70%, PENDING, REFUND_PENDING, REFUNDED)

frontend/
├── refunds.html                                                 # [MỚI] Màn hình duyệt hoàn tiền chuyên biệt cho EMPLOYEE & ADMIN
├── my-tickets.html                                              # Nâng cấp modal hủy vé (dự kiến hoàn, lý do, 3 trường NH) & chi tiết hoàn tiền
├── admin-dashboard.html                                         # Hiển thị Doanh thu thực, đối soát Thu/Hoàn/Chờ hoàn/Đã hoàn & liên kết duyệt hoàn tiền
├── employee-tickets.html                                        # Đồng bộ modal xác nhận hoàn tiền (3 trường NH + refundNote tùy chọn) & hủy vé vận hành
├── admin-tickets.html                                           # Đồng bộ modal xác nhận hoàn tiền (3 trường NH + refundNote tùy chọn) & hủy vé vận hành
├── src/js/
│   ├── navbar.js                                                # Thêm liên kết "Duyệt hoàn tiền" cho EMPLOYEE & ADMIN
│   ├── refund-policy.js                                         # [MỚI] Helper thuần túy validate 3 trường NH, refundNote và định dạng thông tin hoàn tiền
│   └── pages/
│       ├── my-tickets.js                                        # Tích hợp previewCancelTicket, gửi CancelTicketInput, xử lý đổi bậc hoàn & hiển thị lịch sử hoàn
│       └── refunds.js                                           # [MỚI] Logic tải/lọc/tìm kiếm danh sách REFUND_PENDING/REFUNDED, copy STK và xác nhận hoàn tiền
└── tests/
    └── refund-policy.test.js                                    # [MỚI] Unit test JS cho module refund-policy.js
```

**Quyết định Cấu trúc**: Giữ nguyên kiến trúc 2 thư mục `backend/` và `frontend/` hiện có của dự án. Trang `refunds.html` đặt tại thư mục gốc `frontend/` để `frontend/vite.config.js` tự động nhận diện vào cấu hình multi-page build; toàn bộ mã nguồn nghiệp vụ backend nằm gọn trong các tầng `entity`, `repository`, `service`, `controller`/`graphql` của `com.sgu.busticket`.

## Theo dõi Độ phức tạp (Complexity Tracking)

Không có vi phạm Hiến pháp nào cần biện minh.
