# 🚌 BUS TICKET BOOKING — Website Đặt Vé Xe Đường Dài

Đồ án môn học **J2EE** (Trường Đại học Sài Gòn — SGU): hệ thống quản lý và đặt vé xe khách liên tỉnh, tổ chức thành **2 dự án riêng**:

* **`backend/`** — Spring Boot cung cấp **API GraphQL** (`POST /graphql`), xác thực **JWT**, **đăng nhập Gmail (Google OAuth2)** và cổng thanh toán **VNPay giả lập**.
* **`frontend/`** — giao diện HTML/CSS/JavaScript thuần (Bootstrap 5) chạy bằng **Vite**, gọi backend qua GraphQL.

---

## 1. Công nghệ sử dụng

| Phần | Công nghệ |
| :--- | :--- |
| Backend | Java 25, Spring Boot 4.1.1, Spring for GraphQL, Spring Data JPA (Hibernate), Spring Security (JWT + OAuth2 Client), Lombok |
| Frontend | HTML, CSS, JavaScript (ES modules), Bootstrap 5.3, Bootstrap Icons, Chart.js, Leaflet (bản đồ tuyến), Vite |
| Database | MySQL 8.0 |
| Kiểm thử | JUnit 5 + HttpGraphQlTester + H2 (backend), `node --test` (frontend) |
| DevOps | Docker, Docker Compose, Maven |

---

## 2. Kiến trúc

```text
 Trình duyệt ──► frontend (Vite, :5173)  ── fetch POST /graphql + "Authorization: Bearer <JWT>" ──►  backend (Spring Boot, :8080) ──► MySQL
                    ▲                                                                                   │
                    └──── oauth-callback.html#token=...  ◄── Google OAuth2 (/oauth2/authorization/google) ┘
                    └──── payment-result.html?vnp_...    ◄── Cổng VNPay giả lập (/vnpay-sim/checkout)
```

Backend tổ chức theo lớp `GraphQL Controller → Service → Repository → Entity` với các thực thể chính:

```text
User (1) ──< Ticket >── (1) Trip ──< TripReview
                             │
               ┌─────────────┴─────────────┐
               ▼                           ▼
            Bus (1)                    Route (1)
```

* **`User`:** tài khoản, hồ sơ, thông tin công tác nhân viên, trạng thái `ACTIVE`/`LOCKED`, vai trò `ADMIN`/`EMPLOYEE`/`CUSTOMER`.
* **`Bus`**, **`Route`**, **`Trip`:** xe, tuyến đường, lịch chạy (giá vé, giờ đi/đến).
* **`Ticket`:** vé (mã `SGU-XXXX`, ghế, trạng thái `BOOKED`/`CHECKED_IN`/`CANCELLED`, thanh toán `PENDING`/`PAID`/`REFUND_PENDING`/`REFUNDED`).
* **`TripReview`:** đánh giá chuyến đi sau khi hoàn thành.

Phân quyền: mỗi resolver GraphQL kiểm tra vai trò từ JWT (`CurrentUser.requireRole(...)`); trang frontend gọi `requireRole(...)` để chuyển hướng khi không đủ quyền.

---

## 3. Chức năng theo vai trò

### 👤 Khách hàng (`CUSTOMER`) — không cần đăng nhập để tìm chuyến
* **Trang chủ (`index.html`):** tìm chuyến theo điểm đi/đến (hỗ trợ viết tắt, không dấu), ngày, loại xe, khung giờ; sắp xếp; đánh giá trung bình theo tuyến; vé khứ hồi.
* **Chọn ghế (`seat-selection.html`)** → **Thanh toán (`payment.html`)** qua VNPay giả lập → **Kết quả (`payment-result.html`)**.
* Nhập **mã khuyến mãi** khi đặt vé; hệ thống kiểm tra thời hạn, giá trị đơn tối thiểu, hạn mức và phân bổ mức giảm vào từng vé.
* **Vé của tôi (`my-tickets.html`):** xem vé, hủy vé (vé đã thanh toán chuyển sang chờ hoàn tiền), đánh giá chuyến đã đi.
* **Thông báo (`notifications.html`):** nhận cập nhật đặt vé, hủy/hoàn tiền và nhắc lịch khởi hành trước khoảng 24 giờ.
* **Tài khoản:** đăng ký, đăng nhập bằng mật khẩu hoặc **Gmail**, cập nhật hồ sơ, đổi mật khẩu (`profile.html`).

### 🪪 Nhân viên (`EMPLOYEE`)
* **Điều hành chuyến (`employee-trips.html`)** và **danh sách hành khách / check-in (`employee-trip-passengers.html`)**.
* **Bán vé tại quầy (`employee-pos.html`)**.
* **Soát vé & check-in (`employee-tickets.html`)**: tra cứu theo mã vé/SĐT/tên, hủy vé, xác nhận hoàn tiền.

### 🛠️ Quản trị viên (`ADMIN`)
* **Thống kê (`admin-dashboard.html`):** KPI, biểu đồ doanh thu 14 ngày / 12 tháng (Chart.js), doanh thu theo tuyến, tỷ lệ lấp đầy chuyến.
* **Người dùng (`admin-users.html`):** cấp tài khoản, phân quyền, khóa/mở khóa, xóa; phân trang.
* **Vé (`admin-tickets.html`):** tra cứu, phân trang, hủy vé, xác nhận hoàn tiền.
* **Danh mục:** Xe (`buses.html`), Tuyến (`routes.html`, chọn điểm trên bản đồ + tự đo km), Chuyến (`trips.html`) — kiểm tra trùng biển số, trùng lịch chạy xe, ràng buộc khóa ngoại.
* **Khuyến mãi (`promotions.html`):** tạo, sửa, bật/tắt và giới hạn lượt dùng coupon phần trăm hoặc số tiền.

### ⚡ API GraphQL
* Endpoint: `POST http://localhost:8080/graphql` — schema tại `backend/src/main/resources/graphql/schema.graphqls`.
* GraphiQL IDE: `http://localhost:8080/graphiql`.

---

## 4. Tài khoản demo

Dữ liệu mẫu (`bus_ticket_db_backup.sql`) có sẵn 3 tài khoản, mật khẩu chung **`123456`**:

| Vai trò | Tên đăng nhập | Mô tả |
| :--- | :--- | :--- |
| **Admin** | `admin` | Toàn quyền quản trị & thống kê |
| **Employee** | `nhanvien` | Điều hành chuyến, bán vé tại quầy, soát vé |
| **Customer** | `khachhang` | Tìm chuyến, đặt vé, quản lý vé cá nhân |

Thẻ test cổng VNPay giả lập: số thẻ `9704198526191432198`, OTP `123456`.

---

## 5. Cấu trúc thư mục

```text
bus-ticket-booking
├── backend                       # Dự án Spring Boot (API)
│   ├── src/main/java/com/sgu/busticket
│   │   ├── config                # DataInitializer, WebConfig, ImageHelper
│   │   ├── controller            # BusTicketGraphQLController, VnPaySimulatorController (cổng giả lập)
│   │   ├── graphql               # Auth / Booking / Staff / Admin GraphQL controllers, xử lý lỗi
│   │   ├── security              # JWT, SecurityConfig (CORS), Google OAuth2, CurrentUser
│   │   ├── entity, repository, service
│   ├── src/main/resources
│   │   ├── graphql/schema.graphqls
│   │   ├── templates/payment/vnpay-sim.html   # Trang cổng thanh toán giả lập (duy nhất còn ở backend)
│   │   └── application.properties
│   ├── src/test                  # Test tích hợp GraphQL (H2)
│   ├── Dockerfile, pom.xml, mvnw
├── frontend                      # Dự án giao diện (Vite)
│   ├── *.html                    # Mỗi trang một file
│   ├── src/js                    # api.js (gql), auth.js (JWT), navbar.js, format.js, flash.js, pages/*.js
│   ├── public                    # css/theme.css, images, favicon
│   ├── tests                     # Unit test JS (node --test)
│   ├── vite.config.js, package.json, .env.example
├── docs/google-oauth-setup.md    # Hướng dẫn tạo Google OAuth Client ID
├── bus_ticket_db_backup.sql      # Dữ liệu mẫu MySQL
├── docker-compose.yml            # MySQL + backend + frontend
└── .env.example                  # Mẫu file .env cho Docker (Google Client ID/Secret)
```

---

## 6. Cài đặt & chạy

### Cách 1: Docker Compose (khuyên dùng, giống cách chạy ban đầu)
Yêu cầu: **Docker Desktop** đang chạy. Không cần cài JDK, Node hay MySQL.

1. (Tùy chọn, để dùng đăng nhập Gmail) Sao chép `.env.example` thành `.env` và điền `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` (xem [docs/google-oauth-setup.md](docs/google-oauth-setup.md)). File `.env` đã được git-ignore.
2. Chạy:
   ```bash
   docker compose up --build -d
   ```
3. Mở **http://localhost:3000** (frontend). Backend ở `http://localhost:8080`, MySQL ở cổng `3307` (root / root).
4. Lần chạy đầu MySQL tự nạp `bus_ticket_db_backup.sql`. Muốn xóa dữ liệu và nạp lại từ đầu: `docker compose down -v` rồi chạy lại bước 2.
5. Dừng hệ thống: `docker compose down`.

### Cách 2: Chạy trực tiếp (để phát triển)

#### Yêu cầu
* JDK 25, Node.js 18+ (khuyên dùng 20+), MySQL 8.0 (hoặc Docker Desktop).
* Nạp dữ liệu mẫu: tạo database `bus_ticket_db` rồi import `bus_ticket_db_backup.sql` (MySQL Workbench → **Server → Data Import**).

#### Biến môi trường backend

| Biến | Bắt buộc | Mặc định | Ý nghĩa |
| :--- | :--- | :--- | :--- |
| `DB_USERNAME` / `DB_PASSWORD` | có | `root` / — | Tài khoản MySQL |
| `JWT_SECRET` | nên đặt | khóa dev | Khóa ký JWT (≥ 32 ký tự) |
| `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET` | để dùng đăng nhập Gmail | `*-not-set` | Xem [docs/google-oauth-setup.md](docs/google-oauth-setup.md) |
| `VNPAY_HASH_SECRET` | không | khóa demo | Khóa ký của cổng VNPay giả lập |
| `FRONTEND_URL` | không | `http://localhost:5173` | Địa chỉ frontend (CORS, chuyển hướng OAuth/VNPay) |
| `BACKEND_URL` | không | `http://localhost:8080` | Địa chỉ backend (link cổng giả lập) |

> Không commit các khóa bí mật vào Git — chỉ đặt qua biến môi trường.

#### Chạy backend (cổng 8080)
```bash
cd backend
./mvnw spring-boot:run          # Windows: mvnw.cmd spring-boot:run
```
Có thể chỉ chạy MySQL bằng Docker: `docker compose up -d mysql-db` (cổng `3307`), khi đó đặt `SPRING_DATASOURCE_URL=jdbc:mysql://localhost:3307/bus_ticket_db` và `DB_PASSWORD=root`.

#### Chạy frontend (cổng 5173)
```bash
cd frontend
npm install
npm run dev
```
Mở `http://localhost:5173/`. Nếu backend không chạy ở `http://localhost:8080`, tạo file `frontend/.env` từ `.env.example` và sửa `VITE_API_URL`.

Build bản tĩnh để triển khai: `npm run build` (kết quả ở `frontend/dist/`).

### Đăng nhập bằng Gmail
1. Làm theo [docs/google-oauth-setup.md](docs/google-oauth-setup.md) để lấy Client ID/Secret (redirect URI: `http://localhost:8080/login/oauth2/code/google`).
2. Đặt `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` rồi khởi động lại backend.
3. Bấm **Đăng nhập bằng Google** ở `login.html` — tài khoản Gmail mới tự tạo với vai trò `CUSTOMER`.

### Chạy test
```bash
cd backend && ./mvnw test       # test tích hợp GraphQL trên H2, không cần MySQL
cd frontend && npm test         # unit test JS
```
