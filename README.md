# 🚌 BUS TICKET BOOKING — Website Đặt Vé Xe Đường Dài

Đồ án môn học **J2EE** (Trường Đại học Sài Gòn — SGU) xây dựng hệ thống quản lý và đặt vé xe khách liên tỉnh theo kiến trúc phân tầng **Spring Boot MVC**, tích hợp phân quyền 3 nhóm người dùng, sơ đồ chọn ghế thời gian thực, **Spring for GraphQL** và đóng gói triển khai qua **Docker Compose**.

---

## 1. Công nghệ sử dụng

* **Backend:** Java 25, Spring Boot 4.1.1, Spring Web MVC, Spring Data JPA (Hibernate)
* **API & Query:** Spring for GraphQL (`/graphql`, GraphiQL UI)
* **Frontend:** Thymeleaf, Bootstrap 5.3, Bootstrap Icons, JavaScript (Fetch API)
* **Database:** MySQL 8.0
* **DevOps & Tools:** Docker, Docker Compose, Maven, Lombok, IntelliJ IDEA

---

## 2. Kiến trúc hệ thống & Mô hình dữ liệu (5 Entities)

Hệ thống được tổ chức theo mô hình 4 lớp (`Controller` $\rightarrow$ `Service` $\rightarrow$ `Repository` $\rightarrow$ `Entity` / MySQL) với 5 thực thể chính:

```text
User (1) ──< Ticket >── (1) Trip
                             │
               ┌─────────────┴─────────────┐
               ▼                           ▼
            Bus (1)                    Route (1)
```

* **`User`:** Quản lý thông tin tài khoản, hồ sơ cá nhân, thông tin công tác nhân viên, trạng thái (`ACTIVE` / `LOCKED`) và vai trò (`ADMIN`, `EMPLOYEE`, `CUSTOMER`).
* **`Bus`:** Quản lý danh sách xe khách (biển số, tên nhà xe/dòng xe, tổng số ghế).
* **`Route`:** Quản lý tuyến đường (điểm khởi hành, điểm đến, khoảng cách km).
* **`Trip`:** Quản lý lịch chạy chuyến xe (liên kết `Bus` và `Route`, thời gian khởi hành/đến nơi, giá vé).
* **`Ticket`:** Quản lý vé đặt của khách hàng (mã vé `SGU-XXXX`, số ghế, tổng tiền, trạng thái `BOOKED` / `CHECKED_IN` / `CANCELLED`, người soát vé).

---

## 3. Các nhóm người dùng & Chức năng chính

### 👤 Khách hàng (`CUSTOMER`)
* **Trang chủ & Tìm kiếm (`/`):** Lọc chuyến xe theo điểm đi, điểm đến, ngày khởi hành; sắp xếp theo giờ chạy hoặc giá vé; hiển thị số ghế trống theo thời gian thực.
* **Sơ đồ chọn ghế & Đặt vé (`/booking/{tripId}`):** Hiển thị trực quan dãy ghế A/B, tự động khóa ghế đã có người đặt và xử lý đồng bộ chống đặt trùng ghế đồng thời.
* **Vé của tôi (`/my-tickets`):** Xem lịch sử đặt vé, mã vé và tự hủy vé khi chưa check-in.
* **Tài khoản & Hồ sơ (`/login`, `/register`, `/profile`):** Đăng ký, đăng nhập, cập nhật thông tin cá nhân và đổi mật khẩu.

### 🪪 Nhân viên điều hành (`EMPLOYEE`)
* **Lịch chuyến điều hành (`/employee/trips`):** Theo dõi danh sách chuyến xe phụ trách và tỷ lệ lấp đầy ghế.
* **Danh sách hành khách theo chuyến (`/employee/trips/{id}/passengers`):** Xem danh sách khách lên xe và thực hiện check-in tại cổng.
* **Soát vé & Tra cứu nhanh (`/employee/tickets`):** Tìm kiếm vé theo mã vé, họ tên hoặc số điện thoại để xác nhận lên xe (`CHECKED_IN`) hoặc hủy vé.

### 🛠️ Quản trị viên (`ADMIN`)
* **Dashboard thống kê (`/admin/dashboard`):** Thống kê tổng doanh thu, số lượng vé theo trạng thái, doanh thu theo từng tuyến đường và tỷ lệ lấp đầy từng chuyến xe.
* **Quản lý người dùng & nhân viên (`/admin/users`):** Lọc tài khoản theo vai trò, cấp tài khoản nhân viên/quản trị mới, phân quyền, khóa/mở khóa tài khoản.
* **Quản lý toàn bộ vé (`/admin/tickets`):** Tra cứu và xử lý vé trên toàn hệ thống.
* **Quản lý danh mục vận hành (`/buses`, `/routes`, `/trips`):** Thêm, sửa, xóa Xe, Tuyến đường và Chuyến xe kèm ràng buộc kiểm tra trùng biển số, trùng lịch chạy xe và khóa ngoại.

### ⚡ Tích hợp Spring for GraphQL
* **Endpoint GraphQL:** `POST /graphql`
* **Trang Demo trực quan:** `/demo-graphql` (Frontend gọi trực tiếp GraphQL API để truy vấn lồng nhau `Trip` $\rightarrow$ `Bus` + `Route`).
* **GraphiQL IDE:** `/graphiql`

---

## 4. Tài khoản kiểm thử nhanh (Demo Accounts)

Cơ sở dữ liệu mẫu (`bus_ticket_db_backup.sql`) đã tạo sẵn các tài khoản cho cả 3 vai trò (mật khẩu chung: **`123456`**):

| Vai trò | Tên đăng nhập | Mật khẩu | Mô tả |
| :--- | :--- | :--- | :--- |
| **Admin** | `admin` | `123456` | Toàn quyền quản trị hệ thống & xem thống kê |
| **Employee** | `nhanvien` | `123456` | Điều hành chuyến xe, soát vé & check-in hành khách |
| **Customer** | `khachhang` | `123456` | Tìm chuyến, chọn ghế đặt vé & quản lý vé cá nhân |

---

## 5. Cấu trúc thư mục dự án

```text
bus-ticket-booking
├── src/main/java/com/sgu/busticket
│   ├── config           # AuthInterceptor, WebConfig (Phân quyền theo Session)
│   ├── controller       # Home, Auth, Profile, Booking, Employee, Admin, Bus, Route, Trip, GraphQL
│   ├── entity           # User, Bus, Route, Trip, Ticket
│   ├── repository       # Spring Data JPA Repositories
│   ├── service          # Xử lý nghiệp vụ & khóa đồng bộ đặt ghế
│   └── BusTicketBookingApplication.java
├── src/main/resources
│   ├── graphql          # schema.graphqls
│   ├── templates        # Giao diện Thymeleaf + Bootstrap 5 (admin, auth, booking, bus, employee, profile, route, trip, fragments)
│   └── application.properties
├── bus_ticket_db_backup.sql   # File backup cấu trúc & dữ liệu mẫu MySQL
├── Dockerfile                 # Multi-stage build Java 25
├── docker-compose.yml         # Khởi chạy đồng bộ App + MySQL 8.0
└── pom.xml
```

---

## 6. Hướng dẫn cài đặt & Chạy dự án

### Cách 1: Chạy nhanh bằng Docker Compose (Khuyên dùng)
Yêu cầu máy đã cài **Docker Desktop**.

1. Clone repository về máy:
   ```bash
   git clone [https://github.com/](https://github.com/)<TEN_TAI_KHOAN>/bus-ticket-booking.git
   cd bus-ticket-booking
   ```
2. Khởi chạy toàn bộ ứng dụng và MySQL (tự động nạp dữ liệu mẫu từ `bus_ticket_db_backup.sql`):
   ```bash
   docker compose up --build -d
   ```
3. Truy cập trình duyệt tại `http://localhost:8080/` (MySQL container map ra cổng `3307`).
4. Dừng hệ thống khi không sử dụng:
   ```bash
   docker compose down
   ```

### Cách 2: Chạy trực tiếp trên IntelliJ IDEA
1. Mở **MySQL Workbench**, tạo database `bus_ticket_db` và chọn **Server $\rightarrow$ Data Import** để nạp file `bus_ticket_db_backup.sql`.
2. Mở dự án bằng **IntelliJ IDEA**, vào **Run $\rightarrow$ Edit Configurations** và thêm biến môi trường:
   ```text
   DB_USERNAME=root
   DB_PASSWORD=<mat_khau_mysql_cua_ban>
   ```
3. Chạy file `BusTicketBookingApplication.java` và truy cập `http://localhost:8080/`.