# 🚌 BUS TICKET BOOKING

## Website đặt vé xe đường dài - Đồ án môn J2EE

Đây là project đồ án môn **J2EE** xây dựng hệ thống **Website đặt vé xe đường dài** bằng Spring Boot.

Project hiện đang được phát triển theo kiến trúc:

```text
Controller
    ↓
Service
    ↓
Repository
    ↓
MySQL
```

---

# 1. Công nghệ sử dụng

Project hiện sử dụng:

- Java 25
- Spring Boot 4.1.1
- Spring MVC
- Spring Data JPA
- Hibernate
- Thymeleaf & Bootstrap 5 (Giao diện Frontend hiện đại)
- Spring for GraphQL (API nâng cao / Báo cáo Seminar)
- MySQL 8
- Lombok
- Maven
- IntelliJ IDEA

---

# 2. Yêu cầu đồ án

Hệ thống hướng tới đáp ứng yêu cầu môn J2EE:

- Web Application có tính ứng dụng thực tế
- Có cơ sở dữ liệu (Hỗ trợ file backup `.sql` tiện lợi)
- Có ít nhất 3 nhóm người dùng
- Mỗi nhóm có ít nhất 3 page
- Có ít nhất 3 Entity
- Có đăng nhập / đăng xuất
- Có phân quyền
- Có CRUD
- Có tìm kiếm / lọc dữ liệu
- Có xử lý nghiệp vụ đặt vé

---

# 3. Các nhóm người dùng dự kiến

## Customer - Khách hàng
- Đăng ký, Đăng nhập, Tìm chuyến xe, Xem chuyến xe, Chọn ghế, Đặt vé, Xem vé đã đặt, Hủy vé, Quản lý thông tin cá nhân.

## Employee - Nhân viên
- Xem danh sách chuyến, Xem danh sách hành khách, Quản lý / xác nhận vé, Check-in khách, Hỗ trợ đặt vé.

## Admin
- Dashboard, Quản lý người dùng, Quản lý nhân viên, Quản lý xe, Quản lý tuyến đường, Quản lý chuyến xe, Quản lý vé, Thống kê.

---

# 4. Chức năng đã hoàn thiện

## 🚌 Bus - Quản lý xe
- ✅ Xem danh sách xe (Giao diện Bootstrap 5)
- ✅ Thêm / Sửa / Xóa xe (`/buses`)

## 🛣️ Route - Quản lý tuyến đường
- ✅ Xem danh sách tuyến đường (Giao diện Bootstrap 5)
- ✅ Thêm / Sửa / Xóa tuyến đường (`/routes`)

## 🎫 Trip - Quản lý chuyến xe
- ✅ Xem danh sách chuyến xe (Giao diện Bootstrap 5, tích hợp hiển thị tuyến và xe phụ trách)
- ✅ Thêm / Xóa chuyến xe (`/trips`)

## 🌐 GraphQL Demo
- ✅ Tích hợp Spring for GraphQL (`/demo-graphql`)

---

# 5. Các Entity hiện tại & Mô hình quan hệ

Project gồm 3 Entity chính: **Bus**, **Route**, **Trip**.

```text
Bus (1) ──< Trip >── (1) Route
```
- Một Bus có thể chạy nhiều Trip.
- Một Route có thể có nhiều Trip.
- Một Trip thuộc về một Bus và một Route nhất định.

---

# 6. Cấu trúc project

```text
bus-ticket-booking
│
├── src/main/java/com/sgu/busticket
│   ├── controller     (HomeController, BusController, RouteController, TripController)
│   ├── entity         (Bus, Route, Trip)
│   ├── repository     (BusRepository, RouteRepository, TripRepository)
│   ├── service        (BusService, RouteService, TripService)
│   └── BusTicketBookingApplication.java
│
├── src/main/resources
│   ├── static
│   ├── templates
│   │   ├── bus        (form.html, list.html)
│   │   ├── route      (form.html, list.html)
│   │   ├── trip       (form.html, list.html)
│   │   └── Home.html
│   └── application.properties
│
├── bus_ticket_db_backup.sql  (File backup cơ sở dữ liệu mẫu)
├── pom.xml
└── README.md
```

---

# 7. Hướng dẫn cài đặt & Chạy dự án (Dành cho thành viên nhóm / Giảng viên)

### Bước 1: Clone project từ GitHub
```bash
git clone https://github.com/TEN_TAI_KHOAN/bus-ticket-booking.git
cd bus-ticket-booking
```

### Bước 2: Khôi phục cơ sở dữ liệu từ file backup `.sql`
1. Mở **MySQL Workbench**.
2. Trên thanh menu, chọn **Server** ➔ **Data Import**.
3. Chọn mục **Import from Self-Contained File**, sau đó trỏ tới file **`bus_ticket_db_backup.sql`** nằm ngay trong thư mục gốc của project.
4. Chọn Default Target Schema là `bus_ticket_db` (nếu chưa có, hãy tạo trước bằng lệnh `CREATE DATABASE bus_ticket_db;`).
5. Bấm **Start Import** để nạp toàn bộ dữ liệu mẫu vào máy.

### Bước 3: Cấu hình biến môi trường (Environment Variables) trong IntelliJ
Để bảo mật mật khẩu database trên GitHub, project sử dụng biến môi trường:
1. Vào **Run** ➔ **Edit Configurations** chọn `BusTicketBookingApplication`.
2. Thêm **Environment variables**:
   - `DB_USERNAME` = `root`
   - `DB_PASSWORD` = `<Mật khẩu MySQL của bạn>`

### Bước 4: Chạy ứng dụng
Mở file `BusTicketBookingApplication.java` và bấm nút **Run (▶)**, sau đó truy cập trình duyệt:
- **Trang chủ:** `http://localhost:8080/`
- **Quản lý Xe:** `http://localhost:8080/buses`
- **Quản lý Tuyến:** `http://localhost:8080/routes`
- **Quản lý Chuyến:** `http://localhost:8080/trips`

---

### BUS TICKET BOOKING TEAM — J2EE SPRING BOOT PROJECT
```text
Website đặt vé xe đường dài SGU
```