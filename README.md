# SGU Bus Ticket Booking — Hệ Thống Đặt Vé Xe Khách Trực Tuyến

> **Đồ án Học phần Chuyên đề J2EE** — Khoa Công nghệ Thông tin, Trường Đại học Sài Gòn  
> **Giảng viên hướng dẫn:** Thầy Nguyễn Thanh Phước | **Nhóm thực hiện:** Nhóm 8 | **Năm học:** 2026

Nền tảng web đặt vé xe khách trực tuyến và điều hành nhà xe xây dựng theo kiến trúc **Client – Server tách biệt (Decoupled 3-Tier + Hybrid API)** với **Java 25**, **Spring Boot 4**, **Spring for GraphQL**, **MySQL 8 (InnoDB)**, **VNPay 2.1.0**, **Spring AI (Google Gemini)** và **Vite Modern Light Mode** (26 màn hình). Hệ thống giải quyết khép kín trọn vòng đời tấm vé: tìm kiếm lịch trình → chọn ghế động & giữ chỗ 10 phút → thanh toán trực tuyến VNPay → xuất Boarding Pass QR & gửi Email bất đồng bộ → soát vé bằng Camera QR → hủy vé 3 mốc & duyệt hoàn tiền → thống kê Doanh thu thực chuẩn kế toán.

---

## Mục lục

1. [Thành viên và phân công đóng góp](#1-thành-viên-và-phân-công-đóng-góp)
2. [Tính năng chính theo 4 nhóm người dùng](#2-tính-năng-chính-theo-4-nhóm-người-dùng)
3. [Điểm nhấn kiến trúc và kỹ thuật J2EE](#3-điểm-nhấn-kiến-trúc-và-kỹ-thuật-j2ee)
4. [Quy tắc nghiệp vụ và công thức kế toán](#4-quy-tắc-nghiệp-vụ-và-công-thức-kế-toán)
5. [Công nghệ sử dụng](#5-công-nghệ-sử-dụng)
6. [Cơ sở dữ liệu (`bus_ticket_db`)](#6-cơ-sở-dữ-liệu-bus_ticket_db)
7. [Cấu trúc thư mục dự án](#7-cấu-trúc-thư-mục-dự-án)
8. [Hướng dẫn cài đặt và chạy dự án](#8-hướng-dẫn-cài-đặt-và-chạy-dự-án)
9. [Tài khoản demo và dữ liệu kiểm thử](#9-tài-khoản-demo-và-dữ-liệu-kiểm-thử)
10. [Kết quả kiểm thử tự động và E2E](#10-kết-quả-kiểm-thử-tự-động-và-e2e)
11. [Giới hạn hiện tại và hướng phát triển](#11-giới-hạn-hiện-tại-và-hướng-phát-triển)

---

## 1. Thành viên và phân công đóng góp

| STT | MSSV | Họ và tên | Nhiệm vụ chính phụ trách | Tỷ lệ đóng góp |
| :---: | :---: | :--- | :--- | :---: |
| 1 | `3121410418` | **Phạm Đặng Phước Sang** | Thiết kế kiến trúc Backend (Spring Boot 4, GraphQL, Security JWT), xây dựng lõi đặt vé một chiều/khứ hồi, thanh toán VNPay, hủy/hoàn tiền, phân hệ quản trị (tuyến, xe, chuyến, khuyến mãi), quầy bán vé POS, nâng cấp giao diện Light Mode và kiểm thử hệ thống. | **40%** |
| 2 | `3123410139` | **Nguyễn Quốc Hưng** | Hoàn thiện giao diện các trang nghiệp vụ, chuẩn hóa dữ liệu mẫu, kiểm thử chức năng giao diện và biên soạn tài liệu báo cáo đồ án. | **28%** |
| 3 | `3123410266` | **Dương Thạch Phú** | Chuẩn hóa và tách biệt kiến trúc Backend – Frontend, tích hợp đăng nhập Google (OAuth2) và phát triển Trợ lý ảo AI Chatbot (Spring AI – Gemini). | **32%** |
| **Tổng** | — | **3 thành viên (Nhóm 8)** | **Hoàn thành đồng bộ toàn bộ hạng mục đồ án học phần.** | **100%** |

---

## 2. Tính năng chính theo 4 nhóm người dùng

### 2.1 Khách vãng lai (Guest)
* **Tìm kiếm chuyến xe thông minh (`index.html`):** Hỗ trợ tìm một chiều và khứ hồi, nhận diện tiếng Việt không dấu và từ viết tắt phổ biến (ví dụ `tphcm` → `dalat`, `hcm` → `dl`), tự động ẩn toàn bộ chuyến xe đã quá giờ khởi hành theo múi giờ Việt Nam (`Asia/Ho_Chi_Minh`).
* **Thông tin mở bán thời gian thực:** Hiển thị giờ khởi hành, loại xe, giá vé, số ghế trống tính động trực tiếp từ giao dịch và đánh giá thực tế từ hành khách trước.
* **Trợ lý ảo AI Chatbot (`chatbot.js`):** Hỏi đáp tiếng Việt tự nhiên về lịch trình mở bán, giá vé thực từ MySQL và chính sách hoàn hủy.
* **Đăng ký & Đăng nhập (`login.html`, `register.html`, `oauth-callback.html`):** Hỗ trợ tài khoản nội bộ và đăng nhập bằng Google OAuth2.

### 2.2 Khách hàng (`CUSTOMER`)
* **Đặt vé một chiều & khứ hồi liền mạch (`seat-selection.html`):** Chọn chuyến đi và chuyến về trong một phiên thao tác duy nhất, tự kiểm tra ràng buộc giờ khởi hành chiều về phải sau giờ đến chiều đi.
* **Sơ đồ khoang xe động 4 trạng thái màu:** Tự dựng lưới ghế theo sức chứa từng loại xe (`16`, `20`, `22`, `24`, `30`, `34`, `40` chỗ), phân biệt rõ *Ghế trống*, *Đang chọn*, *Đã đặt* và *Đang giữ chỗ*.
* **Mã khuyến mãi & giữ chỗ 10 phút (`payment.html`):** Áp dụng mã ưu đãi (ví dụ `WELCOME10`), tự phân bổ mức giảm giá xuống từng ghế và khóa tạm ghế kèm suất khuyến mãi trong 10 phút.
* **Thanh toán trực tuyến VNPay 2.1.0 (`payment-result.html`):** Hỗ trợ thẻ ATM nội địa, VNPAY-QR (kèm VNPay Simulator tích hợp sẵn để kiểm thử cục bộ).
* **Quản lý vé & Boarding Pass QR (`my-tickets.html`):** Xem thẻ lên xe điện tử kèm mã QR, nhận Email vé QR nhúng ảnh trực tiếp (có nút gửi lại email kèm giới hạn chống spam 60 giây).
* **Tự hủy vé & hủy lẻ từng chiều khứ hồi:** Hiển thị bảng tính trước tỷ lệ và số tiền hoàn theo 3 mốc thời gian, nhập thông tin tài khoản ngân hàng nhận hoàn, giải phóng ghế ngay lập tức và theo dõi trạng thái hoàn tiền.
* **Đánh giá chuyến đi & Thông báo (`notifications.html`, `profile.html`):** Đánh giá 1–5 sao kèm nhận xét (ràng buộc tối đa 1 lần cho mỗi vé) và theo dõi hộp thư thông báo.

### 2.3 Nhân viên nhà xe (`EMPLOYEE`)
* **Quầy bán vé trực tiếp POS (`employee-pos.html`):** Chọn ghế, áp mã khuyến mãi, thu tiền tại quầy và xuất vé kèm gửi bản sao QR qua email; dùng chung một kho ghế thời gian thực với kênh Online để triệt tiêu tuyệt đối tình trạng bán trùng ghế.
* **Trạm soát vé bằng Camera QR (`employee-tickets.html`):** Quét mã QR trực tiếp qua Webcam/Camera điện thoại (`html5-qrcode`) có âm thanh báo hiệu hoặc tra cứu thủ công theo mã vé/SĐT, tự động phân loại 5 trạng thái:
  * `CHECKED_IN_OK` — Hợp lệ, cho phép lên xe.
  * `ALREADY_CHECKED_IN` — Đã soát trước đó (hiển thị rõ thời gian và tên nhân viên đã soát để chặn gian lận 1 vé đi 2 người).
  * `WRONG_TRIP` — Sai chuyến đang soát.
  * `CANCELLED` — Vé đã bị hủy.
  * `UNPAID` — Vé chưa thanh toán hoặc đã hết hạn.
* **Điều phối chuyến (`employee-trips.html`, `employee-trip-passengers.html`):** Xem lịch chuyến phụ trách và danh sách hành khách chi tiết trên từng chuyến.

### 2.4 Quản trị viên (`ADMIN`)
* **Dashboard Doanh thu thực (`admin-dashboard.html`):** Theo dõi 4 chỉ số kế toán (*Doanh thu gộp*, *Tiền chờ hoàn*, *Tiền đã hoàn*, *Doanh thu thực*), tình trạng vé, hạ tầng khai thác, tỷ lệ lấp đầy ghế và 2 biểu đồ Chart.js (14 ngày gần nhất & 12 tháng gần nhất).
* **Duyệt & xác nhận hoàn tiền (`refunds.html`):** Đối chiếu thông tin tài khoản nhận hoàn của khách, xác nhận chuyển khoản (`REFUND_PENDING` → `REFUNDED`) kèm lưu vết người duyệt, thời điểm và ghi chú.
* **Quản trị danh mục vận hành:**
  * **Tuyến đường (`routes.html`, `route-form.html`):** CRUD tuyến đường tích hợp bản đồ **Leaflet** và tự động đo lộ trình thực tế bằng **OSRM**.
  * **Đội xe (`buses.html`, `bus-form.html`) & Chuyến xe (`trips.html`, `trip-form.html`):** Quản lý biển số, loại xe, sức chứa, khung giờ và đơn giá.
  * **Khuyến mãi (`promotions.html`) & Toàn bộ vé (`admin-tickets.html`):** Cấu hình mã giảm giá, hạn mức sử dụng và tra cứu toàn bộ vé hệ thống.
  * **Tài khoản & Nhân sự (`admin-users.html`):** Cấp tài khoản nội bộ, phân quyền RBAC và khóa/mở khóa tài khoản có hiệu lực thu hồi quyền ngay tức thì.

---

## 3. Điểm nhấn kiến trúc và kỹ thuật J2EE

* **Kiến trúc Client – Server tách biệt & API lai (Hybrid API):**
  * Giao diện Vite (`:5173`) giao tiếp với máy chủ Spring Boot 4 (`:8080`) qua **Spring for GraphQL** (`/graphql`, schema-first) kết hợp `@BatchMapping` loại bỏ truy vấn N+1 và `GraphQlErrorResolver` chuẩn hóa mã lỗi (`UNAUTHORIZED`, `FORBIDDEN`, `BAD_REQUEST`).
  * Riêng cổng thanh toán VNPay tách `@RestController` (`GET /api/vnpay/ipn`) đọc raw query string đúng chuẩn Server-to-Server Webhook, hợp nhất với Return URL vào duy nhất `VnPayCallbackService` để xác thực chữ ký **`HMAC-SHA512`** và xử lý **Idempotent** (chốt vé đúng 1 lần dù gọi lặp).
* **Toàn vẹn giao dịch ACID & Khóa bi quan:**
  * Các điểm nóng nghiệp vụ (đặt vé khứ hồi nguyên tử, soát vé QR, hủy vé 3 mốc, duyệt hoàn tiền) được bọc `@Transactional` kết hợp khóa mức dòng **`PESSIMISTIC_WRITE`** (`SELECT ... FOR UPDATE`).
  * Cập nhật lượt dùng mã khuyến mãi (`promotions.used_count`) theo cơ chế **Atomic Update** chống vượt hạn mức.
  * Tác vụ nền **`@Scheduled`** định kỳ quét và nhả ghế quá hạn giữ chỗ 10 phút (`PENDING_PAYMENT` → hết hạn), đồng thời hoàn lại lượt khuyến mãi.
* **Bảo mật Stateless JWT & Chống IDOR:**
  * Không lưu Session phía máy chủ (`STATELESS`); `JwtAuthFilter` (tắt đăng ký tự động của Servlet Container để tránh chạy trùng 2 lần) kiểm tra trạng thái `ACTIVE`/`LOCKED` trực tiếp từ MySQL ở mỗi request nên khóa tài khoản có hiệu lực tức thì.
  * Kiểm tra quyền RBAC và quyền sở hữu đối tượng (`CurrentUser`) tại tầng Service để ngăn chặn lỗ hổng IDOR.
  * Tuân thủ nguyên tắc **Zero Hardcoded Secrets**: mật khẩu băm BCrypt; toàn bộ bí mật nạp từ tệp `.env` bên ngoài qua `spring.config.import`.
* **Xử lý sự kiện bất đồng bộ (`@EnableAsync`):**
  * Sau khi thanh toán commit thành công, hệ thống phát `TicketsPaidEvent` mang Java `record TicketEmailSnapshot` bất biến (tránh `LazyInitializationException`) sang luồng nền để **Google ZXing** vẽ ảnh PNG mã QR nhúng inline CID vào Email HTML gửi qua `JavaMailSender`.
* **Trợ lý ảo Spring AI an toàn dữ liệu (Least Privilege):**
  * Sử dụng Spring AI `ChatClient` + Google Gemini (`gemini-3.5-flash-lite`) với kỹ thuật Function Calling (`TripSearchTool`).
  * `TripSearchTool` **chỉ inject `TripSearchService`** (lịch chạy công khai) và **tuyệt đối không inject `UserRepository` hay `TicketRepository`**, cô lập hoàn toàn dữ liệu cá nhân (PII) trước kịch bản Prompt Injection và có cơ chế fallback an toàn khi thiếu khóa API.

---

## 4. Quy tắc nghiệp vụ và công thức kế toán

### Chính sách hủy vé theo 3 mốc thời gian

| Mốc thời gian trước giờ khởi hành | Cho phép hủy | Tỷ lệ hoàn tiền trên giá thực trả (`total_price`) | Xử lý hệ thống |
| :--- | :---: | :---: | :--- |
| **Từ 24 giờ trở lên** (`t >= 24h`) | Có | **100%** | Mở lại ghế trống ngay; chuyển `REFUND_PENDING` chờ Admin duyệt. |
| **Từ 4 giờ đến dưới 24 giờ** (`4h <= t < 24h`) | Có | **70%** | Mở lại ghế trống ngay; giữ lại 30% phí hủy trong doanh thu thực. |
| **Dưới 4 giờ** (`t < 4h`) hoặc đã **`CHECKED_IN`** | Không | **0%** | Chặn thao tác ngay tại tầng Server và hiển thị thông báo rõ ràng. |

### Nguyên tắc tính Doanh thu thực (`DashboardService`)

* **Doanh thu gộp (Gross Revenue):** Tổng `total_price` của các vé đã từng thanh toán thành công (`PAID`, `REFUND_PENDING`, `REFUNDED` — loại trừ vé chưa thanh toán/hết hạn).
* **Tiền chờ hoàn (Pending Refund):** Tổng `refund_amount` của các vé ở trạng thái `REFUND_PENDING`.
* **Tiền đã hoàn (Refunded Amount):** Tổng `refund_amount` của các vé ở trạng thái `REFUNDED`.
* **Doanh thu thực (Net Revenue):** `Doanh thu gộp − (Tiền chờ hoàn + Tiền đã hoàn)`. Khi Admin duyệt hoàn (`REFUND_PENDING` → `REFUNDED`), Doanh thu thực không bị trừ hai lần và 30% phí hủy ở mốc hoàn 70% được bảo toàn chính xác.

---

## 5. Công nghệ sử dụng

| Tầng hệ thống | Công nghệ & Thư viện |
| :--- | :--- |
| **Backend (J2EE)** | Java 25 (`JDK 25.0.1`), Spring Boot 4 (`4.1.1`), Spring for GraphQL, Spring Web MVC |
| **CSDL & ORM** | MySQL 8 (InnoDB, UTF-8MB4), Spring Data JPA / Hibernate |
| **Bảo mật** | Spring Security (Stateless JWT, RBAC), BCrypt, Spring OAuth2 Client (Google) |
| **Thanh toán & Bất đồng bộ** | VNPay 2.1.0 (`HMAC-SHA512`), Spring Events (`@EnableAsync`), Google ZXing, JavaMailSender |
| **Trí tuệ nhân tạo** | Spring AI (`ChatClient`), Google Gemini (`gemini-3.5-flash-lite`) với Function Calling |
| **Frontend** | Vite, Vanilla JS (ES Modules), Bootstrap 5 (Modern Light Mode), Chart.js, `html5-qrcode`, Leaflet + OSRM |
| **Kiểm thử & Đóng gói** | JUnit 5, Spring Boot Test, Vitest / Node Test, Docker Compose, GitHub Spec Kit |

---

## 6. Cơ sở dữ liệu (`bus_ticket_db`)

Thiết kế gồm **8 thực thể chuẩn hóa 3NF** trên MySQL 8 (InnoDB):

| Bảng | Vai trò chính | Ghi chú thiết kế |
| :--- | :--- | :--- |
| `routes` | Danh mục tuyến đường | Lưu điểm đi, điểm đến, khoảng cách (km), thời gian dự kiến, giá cơ bản. |
| `buses` | Quản lý đội xe | Biển số duy nhất (`UK`), loại xe, `seat_count` làm gốc dựng sơ đồ ghế động. |
| `trips` | Lịch chuyến xe mở bán | **Không lưu cột ghế trống cứng** — tính động từ `buses.seat_count` trừ vé chưa hủy trong `tickets`. |
| `promotions` | Chương trình khuyến mãi | Mã duy nhất (`UK`), cập nhật `used_count` theo cơ chế Atomic Update. |
| `users` | Tài khoản & phân quyền | Mật khẩu BCrypt, vai trò `CUSTOMER`/`EMPLOYEE`/`ADMIN`, trạng thái `ACTIVE`/`LOCKED`. |
| `tickets` | Bảng giao dịch trung tâm | Khóa bi quan `PESSIMISTIC_WRITE`; gom đơn khứ hồi theo `payment_ref` nhưng lưu riêng `discount_amount` & `total_price` từng ghế để hủy lẻ chính xác; lưu vết thanh toán, check-in và hoàn tiền. |
| `notifications` | Hộp thư thông báo | Lưu thông báo thanh toán, check-in, hủy vé và xác nhận hoàn tiền. |
| `trip_reviews` | Đánh giá chuyến đi | Khóa duy nhất (`UK`) trên `ticket_id` bảo đảm mỗi vé chỉ đánh giá 1 lần. |

Tệp sao lưu dữ liệu sạch **`bus_ticket_db_backup.sql`** (UTF-8MB4) ở thư mục gốc đã dọn sạch dữ liệu test rác, gồm dữ liệu nền chuẩn: **16 tuyến đường**, **10 xe khách**, **208 chuyến xe**, **16 tài khoản** và mã khuyến mãi **`WELCOME10`**.

---

## 7. Cấu trúc thư mục dự án

```text
bus-ticket-booking/
├── backend/                          # Spring Boot 4 (Java 25) - Port 8080
│   ├── src/main/java/com/sgu/busticket/
│   │   ├── config/                   # AiConfig, AsyncConfig, DataInitializer, TimeConfig, WebConfig
│   │   ├── controller/               # BusTicketGraphQLController, VnPayIpnController, VnPaySimulatorController
│   │   ├── entity/                   # 8 JPA Entities & Enums
│   │   ├── event/                    # TicketsPaidEvent, TicketEmailSnapshot
│   │   ├── graphql/                  # GraphQlErrorResolver & GraphQL helpers
│   │   ├── repository/               # 8 Spring Data JPA Repositories (PESSIMISTIC_WRITE)
│   │   ├── security/                 # SecurityConfig, JwtAuthFilter, JwtService, CurrentUser, OAuth2SuccessHandler
│   │   └── service/                  # TicketService, VnPayCallbackService, DashboardService, EmailService, ChatAssistantService...
│   ├── src/main/resources/           # application.properties, graphql/schema.graphqls
│   ├── src/test/                     # 103 Backend automated tests
│   ├── Dockerfile
│   └── pom.xml
├── frontend/                         # Vite + Vanilla JS (ESM) - Port 5173
│   ├── *.html                        # 26 trang nghiệp vụ (Guest, Customer, Employee, Admin)
│   ├── public/css/theme.css          # Design System Modern Light Mode
│   ├── src/js/                       # api.js, auth.js, chatbot.js, eticket-view.js, qr-checkin.js, navbar.js...
│   ├── src/js/pages/                 # Module điều khiển riêng cho từng trang HTML
│   ├── tests/                        # 42 Frontend unit tests
│   ├── Dockerfile
│   ├── package.json
│   └── vite.config.js
├── bus_ticket_db_backup.sql          # Bản sao lưu CSDL MySQL 8 sạch (UTF-8MB4)
├── docker-compose.yml                # Khởi chạy toàn hệ thống bằng Docker
├── .env.example                      # Mẫu cấu hình biến môi trường
└── README.md
```

---

## 8. Hướng dẫn cài đặt và chạy dự án

Bạn có thể chọn **Cách A (chạy trực tiếp trên máy cục bộ)** hoặc **Cách B (chạy trọn gói bằng Docker Compose — không cần cài JDK 25, Node.js hay MySQL trên máy)**.

### Yêu cầu môi trường (nếu chạy trực tiếp theo Cách A)
* **JDK 25** (khuyến nghị `OpenJDK 25.0.1` — kiểm tra bằng `java -version`, hoặc tải tự động qua IntelliJ IDEA → *Project Structure → SDK*).
* **Node.js 18+** và **npm** (kiểm tra bằng `node -v`).
* **MySQL 8.0** đang chạy ở cổng `3306`.

### Bước 1: Clone mã nguồn
```bash
git clone https://github.com/psawg/bus-ticket-booking.git
cd bus-ticket-booking
```

### Bước 2: Tạo tệp cấu hình biến môi trường `.env`
Tạo tệp `.env` ở thư mục gốc dự án (tham khảo `.env.example`; tệp `.env` đã nằm trong `.gitignore`, **không commit lên Git**):

```env
# === PHẦN BẮT BUỘC ===
# 1. MySQL 8 cục bộ (nếu MySQL root không đặt mật khẩu thì giữ nguyên DB_PASSWORD= để trống, không xóa dòng này)
DB_USERNAME=root
DB_PASSWORD=mat_khau_mysql_cua_ban

# 2. Thanh toán VNPay (SIMULATOR mặc định chạy cục bộ không cần đăng ký; đổi sang SANDBOX nếu dùng VNPay Sandbox thật)
VNPAY_MODE=SIMULATOR
VNPAY_TMN_CODE=SGUBUS01
VNPAY_HASH_SECRET=SGU_BUS_TICKET_HMAC_SHA512_SECRET_KEY_2026_DEMO

# === PHẦN TÙY CHỌN (bỏ dấu # và điền khóa thật khi cần kiểm thử tính năng mở rộng) ===
# 3. Gửi Email vé QR thật qua Gmail SMTP (bật Xác minh 2 bước và dùng App Password 16 ký tự viết liền không dấu cách)
MAIL_ENABLED=false
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
# MAIL_USERNAME=your_email@gmail.com
# MAIL_PASSWORD=your16charapppass
# MAIL_FROM=

# 4. Đăng nhập Google OAuth2 (redirect URI: http://localhost:8080/login/oauth2/code/google)
# GOOGLE_CLIENT_ID=your_google_client_id.apps.googleusercontent.com
# GOOGLE_CLIENT_SECRET=your_google_client_secret

# 5. Trợ lý ảo AI - Google Gemini (nếu để comment/trống, Chatbot tự chạy ở chế độ fallback an toàn)
# GEMINI_API_KEY=AIza...
```

### Bước 3: Nạp cơ sở dữ liệu và khởi chạy

#### Cách A: Chạy trực tiếp trên máy cục bộ

1. **Nạp tệp sao lưu cơ sở dữ liệu sạch `bus_ticket_db_backup.sql` vào MySQL 8:**
   * **Windows PowerShell:**
     ```powershell
     Get-Content .us_ticket_db_backup.sql -Raw | mysql -u root -p
     ```
   * **Windows Command Prompt (CMD) / Git Bash / macOS / Linux:**
     ```bash
     mysql -u root -p < bus_ticket_db_backup.sql
     ```
   * **Hoặc dùng MySQL Workbench:** Mở *Server → Data Import → Import from Self-Contained File* → chọn `bus_ticket_db_backup.sql` → bấm *Start Import*.
   *(Lưu ý: Nếu cơ sở dữ liệu `bus_ticket_db` trống, `DataInitializer` cũng tự động khởi tạo dữ liệu mẫu cơ bản khi Backend chạy).*

2. **Mở 2 cửa sổ Terminal chạy song song Backend và Frontend:**
   * **Terminal 1 — Backend (Spring Boot 4, cổng `8080`):**
     ```powershell
     cd backend
     # Windows PowerShell / CMD:
     .\mvnw.cmd spring-boot:run
     # macOS / Linux:
     ./mvnw spring-boot:run
     ```
     *(Hoặc mở thư mục `backend/` bằng IntelliJ IDEA và bấm **Run** tại lớp `BusTicketBookingApplication`).*
   * **Terminal 2 — Frontend (Vite, cổng `5173`):**
     ```bash
     cd frontend
     npm install
     npm run dev
     ```

#### Cách B: Chạy trọn gói bằng Docker Compose (khuyên dùng nếu máy chưa cài JDK 25 / MySQL 8)
Đảm bảo **Docker Desktop** đang bật, sau đó chạy tại thư mục gốc dự án:
```bash
docker compose up --build
```

### Bước 4: Kiểm tra khởi động thành công
* **Backend sẵn sàng:** Console Terminal 1 hiển thị `Tomcat started on port 8080` và `Started BusTicketBookingApplication` (không báo lỗi kết nối MySQL).
* **Frontend sẵn sàng:** Mở trình duyệt truy cập **`http://localhost:5173/index.html`** — danh sách chuyến xe đang mở bán hiển thị đầy đủ và không có thông báo lỗi mất kết nối máy chủ.
* **Các điểm truy cập chính:**
  * **Web Application:** `http://localhost:5173/index.html`
  * **GraphQL Endpoint:** `http://localhost:8080/graphql`
  * **VNPay IPN Webhook:** `http://localhost:8080/api/vnpay/ipn`

---

## 9. Tài khoản demo và dữ liệu kiểm thử

| Vai trò | Tên đăng nhập | Mật khẩu | Trang trọng tâm |
| :--- | :--- | :--- | :--- |
| **Quản trị viên (`ADMIN`)** | `admin` | `123456` | `admin-dashboard.html`, `refunds.html`, `routes.html`, `admin-users.html` |
| **Nhân viên (`EMPLOYEE`)** | `nhanvien` *(cùng `nhanvien2`..`nhanvien6`)* | `123456` | `employee-pos.html`, `employee-tickets.html`, `employee-trips.html` |
| **Khách hàng (`CUSTOMER`)** | `khachhang` *(cùng `khachhang2`..`khachhang9`)* | `123456` | `index.html`, `seat-selection.html`, `my-tickets.html`, `notifications.html` |

* **Mã khuyến mãi mẫu:** `WELCOME10`
* **Thẻ test VNPay Simulator:** Số thẻ `9704198526191432198`, OTP `123456` (hoặc chọn tab *Quét mã VNPAY-QR* và bấm xác nhận mô phỏng).

---

## 10. Kết quả kiểm thử tự động và E2E

Chạy lại toàn bộ bộ kiểm thử tự động:
```bash
# Kiểm thử Backend (103 tests)
cd backend && ./mvnw test        # Windows: .\mvnw.cmd test

# Kiểm thử & Build Frontend (42 tests + Vite production bundle)
cd frontend && npm test && npm run build
```

| Lớp kiểm thử | Phạm vi kiểm chứng chính | Quy mô | Kết quả |
| :--- | :--- | :---: | :---: |
| **Backend Automated Tests** (JUnit 5 / Spring Boot Test) | Đặt vé 1 chiều & khứ hồi nguyên tử, khóa đồng thời `PESSIMISTIC_WRITE`, chữ ký VNPay `HMAC-SHA512` (`RspCode 97/04/Idempotency`), bảo mật JWT & chống IDOR, hủy vé 3 mốc, Dashboard kế toán, cô lập PII ở Spring AI. | 103 ca | **103/103 PASS** |
| **Frontend Unit Tests & Build** (Vite) | Định dạng tiền tệ/thời gian, tính chính sách hoàn hủy, Boarding Pass QR, xử lý kết quả quét QR (đã sửa lỗi `ReferenceError` trong `renderScanResult`) và production build. | 42 ca + Build | **42/42 PASS, 0 lỗi** |
| **Kiểm thử tích hợp E2E** (MySQL 8 thực) | Tìm kiếm không dấu, đặt khứ hồi + `WELCOME10`, giả chữ ký VNPay, soát QR lần 1 & chặn quét trùng lần 2, hủy lẻ chiều về, duyệt hoàn đối soát Dashboard, khóa user thu hồi JWT, Prompt Injection Chatbot AI. | 9 luồng | **9/9 PASS** |

---

## 11. Giới hạn hiện tại và hướng phát triển

### Giới hạn trong phạm vi học phần
1. Mã khuyến mãi hiện kiểm soát tổng lượt dùng toàn hệ thống (`usage_limit`/`used_count`), chưa áp đặt ràng buộc mỗi tài khoản chỉ dùng 1 lần (per-user limit).
2. Hàng đợi gửi Email QR bất đồng bộ (`@EnableAsync`) nằm trong bộ nhớ JVM (in-memory), chưa có cơ chế lưu bền vững nếu máy chủ dừng đột ngột (người dùng vẫn có nút gửi lại email trên trang cá nhân).
3. VNPay 2.1.0 và Google OAuth2 hiện vận hành ở chế độ Sandbox/Simulator cục bộ.

### Hướng phát triển tiếp theo
* Bổ sung bảng `promotion_usages` (`promotion_id`, `user_id`, `payment_ref`) kèm `UNIQUE` để giới hạn lượt dùng theo từng người dùng.
* Áp dụng mẫu **Transactional Outbox** kết hợp RabbitMQ/Kafka đảm bảo chuyển phát Email *At-Least-Once Delivery*.
* Triển khai chứng thực Production cho VNPay Merchant và Google OAuth2 trên tên miền HTTPS, kết hợp kiểm thử chịu tải bằng JMeter/k6.
* Bổ sung công cụ sinh tự động lịch chuyến xe lặp lại theo ngày/tuần và phát triển ứng dụng di động (Mobile App).
