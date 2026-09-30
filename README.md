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
- Thymeleaf
- MySQL 8
- Lombok
- Maven
- IntelliJ IDEA

---

# 2. Yêu cầu đồ án

Hệ thống hướng tới đáp ứng yêu cầu môn J2EE:

- Web Application có tính ứng dụng thực tế
- Có cơ sở dữ liệu
- Có ít nhất 3 nhóm người dùng
- Mỗi nhóm có ít nhất 3 page
- Có ít nhất 3 Entity
- Có đăng nhập / đăng xuất
- Có phân quyền
- Có CRUD
- Có tìm kiếm / lọc dữ liệu
- Có xử lý nghiệp vụ đặt vé

Các chức năng nâng cao dự kiến:

- Spring AI
- Docker
- Deploy thực tế
- Có thể mở rộng Microservice nếu còn thời gian

---

# 3. Các nhóm người dùng dự kiến

## Customer - Khách hàng

Các chức năng dự kiến:

- Đăng ký
- Đăng nhập
- Tìm chuyến xe
- Xem chuyến xe
- Chọn ghế
- Đặt vé
- Xem vé đã đặt
- Hủy vé
- Quản lý thông tin cá nhân

## Employee - Nhân viên

Các chức năng dự kiến:

- Xem danh sách chuyến
- Xem danh sách hành khách
- Quản lý / xác nhận vé
- Check-in khách
- Hỗ trợ đặt vé

## Admin

Các chức năng dự kiến:

- Dashboard
- Quản lý người dùng
- Quản lý nhân viên
- Quản lý xe
- Quản lý tuyến đường
- Quản lý chuyến xe
- Quản lý vé
- Thống kê

---

# 4. Chức năng hiện tại

## Bus - Quản lý xe

Đã có CRUD:

- ✅ Xem danh sách xe
- ✅ Thêm xe
- ✅ Sửa xe
- ✅ Xóa xe

URL:

```text
http://localhost:8080/buses
```

---

## Route - Quản lý tuyến đường

Đã có CRUD:

- ✅ Xem danh sách tuyến
- ✅ Thêm tuyến
- ✅ Sửa tuyến
- ✅ Xóa tuyến

URL:

```text
http://localhost:8080/routes
```

---

## Trip - Chuyến xe

Đã tạo:

- Entity Trip
- TripRepository
- TripService
- TripController

Trip có quan hệ với:

```text
Bus
Route
```

Các chức năng Trip sẽ tiếp tục được phát triển.

---

# 5. Các Entity hiện tại

Hiện tại project có:

```text
Bus
Route
Trip
```

## Bus

Thông tin xe:

```text
id
licensePlate
busName
seatCount
```

## Route

Thông tin tuyến:

```text
id
departure
destination
distanceKm
```

## Trip

Thông tin chuyến:

```text
id
departureTime
arrivalTime
price
bus
route
```

Quan hệ:

```text
Bus
 │
 │ 1
 │
 │ N
Trip
 │
 │ N
 │
 │ 1
Route
```

Hay hiểu đơn giản:

```text
Một Bus có thể chạy nhiều Trip.

Một Route có thể có nhiều Trip.

Một Trip thuộc một Bus và một Route.
```

---

# 6. Cấu trúc project

```text
bus-ticket-booking
│
├── src
│   ├── main
│   │
│   │   ├── java
│   │   │   └── com.sgu.busticket
│   │   │       │
│   │   │       ├── controller
│   │   │       │   ├── HomeController.java
│   │   │       │   ├── BusController.java
│   │   │       │   ├── RouteController.java
│   │   │       │   └── TripController.java
│   │   │       │
│   │   │       ├── entity
│   │   │       │   ├── Bus.java
│   │   │       │   ├── Route.java
│   │   │       │   └── Trip.java
│   │   │       │
│   │   │       ├── repository
│   │   │       │   ├── BusRepository.java
│   │   │       │   ├── RouteRepository.java
│   │   │       │   └── TripRepository.java
│   │   │       │
│   │   │       ├── service
│   │   │       │   ├── BusService.java
│   │   │       │   ├── RouteService.java
│   │   │       │   └── TripService.java
│   │   │       │
│   │   │       └── BusTicketBookingApplication.java
│   │   │
│   │   └── resources
│   │       │
│   │       ├── static
│   │       │
│   │       ├── templates
│   │       │   ├── bus
│   │       │   │   ├── form.html
│   │       │   │   └── list.html
│   │       │   │
│   │       │   ├── route
│   │       │   │   ├── form.html
│   │       │   │   └── list.html
│   │       │   │
│   │       │   └── Home.html
│   │       │
│   │       └── application.properties
│   │
│   └── test
│
├── .mvn
├── .gitignore
├── mvnw
├── mvnw.cmd
├── pom.xml
└── README.md
```

---

# 7. Yêu cầu trước khi chạy project

Máy cần có:

```text
Java 25
MySQL Server 8.x
MySQL Workbench
IntelliJ IDEA
Git
```

Project sử dụng Maven Wrapper nên không bắt buộc phải cài Maven riêng.

---

# 8. Kiểm tra Java

Mở Terminal / CMD:

```bash
java -version
```

Project hiện đang sử dụng:

```text
Java 25
```

Nếu IntelliJ chưa nhận JDK:

```text
File
→ Project Structure
→ Project SDK
→ chọn JDK 25
```

---

# 9. Clone project từ GitHub

Có thể clone bằng Git:

```bash
git clone LINK_GITHUB_CUA_PROJECT
```

Sau đó:

```bash
cd bus-ticket-booking
```

Hoặc clone trực tiếp bằng IntelliJ:

```text
File
→ New
→ Project from Version Control
```

Chọn:

```text
Git
```

Dán URL GitHub của project rồi chọn:

```text
Clone
```

Sau khi clone xong:

```text
Chờ IntelliJ load project
        ↓
Chờ Maven tải dependencies
        ↓
Kiểm tra JDK
        ↓
Cấu hình MySQL
        ↓
Run
```

---

# 10. Cài đặt MySQL

Khuyến nghị:

```text
MySQL Server 8.x
MySQL Workbench
```

Thông số mặc định của project:

```text
Host: localhost
Port: 3306
Database: bus_ticket_db
Username: root
```

Mật khẩu MySQL tùy theo máy của từng thành viên.

---

# 11. Kiểm tra MySQL Server

MySQL Server phải đang chạy.

Trên Windows:

```text
Win + R
```

nhập:

```text
services.msc
```

Tìm:

```text
MySQL80
```

Trạng thái phải là:

```text
Running
```

Nếu đang:

```text
Stopped
```

thì:

```text
Chuột phải
→ Start
```

Nên để:

```text
Startup type: Automatic
```

---

# 12. Tạo database

Mở MySQL Workbench.

Kết nối:

```text
Local instance MySQL80
```

Sau đó chạy:

```sql
CREATE DATABASE bus_ticket_db;
```

Kiểm tra:

```sql
SHOW DATABASES;
```

Nếu thấy:

```text
bus_ticket_db
```

là thành công.

---

# 13. Không cần tạo bảng bằng tay

Không cần chạy:

```sql
CREATE TABLE ...
```

Project sử dụng:

```properties
spring.jpa.hibernate.ddl-auto=update
```

Hibernate sẽ đọc các Entity Java và tự tạo bảng.

Ví dụ:

```java
@Entity
@Table(name = "buses")
public class Bus {
}
```

Spring/Hibernate sẽ tự tạo:

```text
buses
```

Tương tự:

```text
routes
trips
```

---

# 14. Cấu hình application.properties

File:

```text
src/main/resources/application.properties
```

Nội dung hiện tại:

```properties
spring.application.name=bus-ticket-booking

spring.datasource.url=jdbc:mysql://localhost:3306/bus_ticket_db
spring.datasource.username=${DB_USERNAME:root}
spring.datasource.password=${DB_PASSWORD}

spring.jpa.hibernate.ddl-auto=update
spring.jpa.show-sql=true

server.port=8080
```

---

# 15. Tại sao không ghi password MySQL trực tiếp?

Không được viết:

```properties
spring.datasource.password=12345678
```

vì file này được push lên GitHub.

Nếu để password thật:

```text
GitHub
→ người khác có thể nhìn thấy password
```

Vì vậy project sử dụng:

```properties
spring.datasource.password=${DB_PASSWORD}
```

Mật khẩu thật được lưu riêng trên máy từng thành viên.

---

# 16. Cấu hình DB_USERNAME và DB_PASSWORD trong IntelliJ

Mỗi thành viên phải thực hiện bước này sau khi clone project.

Trong IntelliJ:

```text
Run
→ Edit Configurations
```

Chọn:

```text
BusTicketBookingApplication
```

Bấm:

```text
Modify options
```

Chọn:

```text
Environment variables
```

Sau đó bấm:

```text
Edit environment variables
```

Thêm:

```text
DB_USERNAME
```

Value:

```text
root
```

Tiếp tục thêm:

```text
DB_PASSWORD
```

Value:

```text
MẬT KHẨU MYSQL TRÊN MÁY CỦA BẠN
```

Ví dụ:

```text
DB_USERNAME=root
DB_PASSWORD=12345678
```

Lưu ý:

```text
Password của mỗi máy có thể khác nhau.
```

Ví dụ:

```text
Máy A:
DB_PASSWORD=123456

Máy B:
DB_PASSWORD=mysql123

Máy C:
DB_PASSWORD=abcdef
```

Nhưng tất cả vẫn chạy cùng source code.

Sau khi nhập:

```text
Apply
→ OK
```

---

# 17. Không chia sẻ password MySQL

Không được commit các thông tin sau:

```text
Password MySQL
API Key
Secret Key
Access Token
Private Key
```

Nếu sau này tích hợp AI:

```text
OPENAI_API_KEY
GEMINI_API_KEY
```

cũng phải lưu bằng Environment Variables.

---

# 18. Chạy project

Mở file:

```text
src/main/java/com/sgu/busticket/BusTicketBookingApplication.java
```

Sau đó:

```text
Run
```

Hoặc nhấn nút:

```text
▶
```

Nếu project chạy thành công, Console sẽ xuất hiện thông báo tương tự:

```text
Started BusTicketBookingApplication
Tomcat started on port 8080
```

---

# 19. Chạy bằng Maven Wrapper

Ngoài IntelliJ có thể chạy bằng Terminal.

Windows:

```bash
mvnw.cmd spring-boot:run
```

Linux / macOS:

```bash
./mvnw spring-boot:run
```

Lưu ý vẫn phải cung cấp:

```text
DB_PASSWORD
```

cho môi trường chạy.

---

# 20. URL hiện tại

Trang chủ:

```text
http://localhost:8080/
```

Quản lý xe:

```text
http://localhost:8080/buses
```

Quản lý tuyến đường:

```text
http://localhost:8080/routes
```

Chuyến xe:

```text
http://localhost:8080/trips
```

---

# 21. Kiểm tra database

Sau khi project chạy:

Mở MySQL Workbench:

```text
bus_ticket_db
→ Tables
```

Sẽ có các bảng:

```text
buses
routes
trips
```

Có thể kiểm tra:

```sql
USE bus_ticket_db;

SHOW TABLES;
```

---

# 22. Xem dữ liệu Bus

```sql
SELECT * FROM buses;
```

---

# 23. Xem dữ liệu Route

```sql
SELECT * FROM routes;
```

---

# 24. Xem dữ liệu Trip

```sql
SELECT * FROM trips;
```

---

# 25. Lưu ý về dữ liệu database

GitHub chỉ đồng bộ:

```text
Source Code
```

GitHub không tự đồng bộ:

```text
MySQL Database trên máy từng thành viên
```

Ví dụ máy một thành viên có:

```text
buses:
id = 1
id = 2
id = 3
```

không có nghĩa máy thành viên khác cũng có dữ liệu đó.

Hibernate chỉ tự tạo:

```text
Cấu trúc bảng
```

chứ không tự copy dữ liệu giữa các máy.

Sau này project có thể tạo:

```text
database/sample-data.sql
```

để cả nhóm dùng chung dữ liệu mẫu.

---

# 26. Kiến trúc project

Project sử dụng mô hình:

```text
Browser
   ↓
Controller
   ↓
Service
   ↓
Repository
   ↓
MySQL
```

Ví dụ:

```text
/buses
   ↓
BusController
   ↓
BusService
   ↓
BusRepository
   ↓
buses
```

---

# 27. Ý nghĩa các package

## entity

Chứa các Entity tương ứng với bảng database.

Ví dụ:

```text
Bus
Route
Trip
```

---

## repository

Chứa các Repository dùng để truy cập database.

Ví dụ:

```java
public interface BusRepository
        extends JpaRepository<Bus, Long> {
}
```

JpaRepository hỗ trợ sẵn:

```text
findAll()
findById()
save()
deleteById()
```

---

## service

Xử lý logic nghiệp vụ.

Ví dụ:

```text
BusService
RouteService
TripService
```

---

## controller

Nhận request từ trình duyệt và trả về giao diện.

Ví dụ:

```text
/buses
/routes
/trips
```

---

## templates

Chứa giao diện Thymeleaf:

```text
HTML
```

---

## static

Sau này chứa:

```text
CSS
JavaScript
Images
```

---

# 28. Quy tắc làm việc với Git

Không nên để tất cả thành viên cùng code trực tiếp trên:

```text
main
```

Branch:

```text
main
```

chỉ nên chứa phiên bản tương đối ổn định.

Mỗi chức năng nên tạo một branch riêng.

Ví dụ:

```text
feature/auth
feature/booking
feature/customer
feature/admin
feature/trip
feature/payment
```

---

# 29. Tạo branch mới

Trước tiên cập nhật main:

```bash
git checkout main
```

```bash
git pull origin main
```

Sau đó tạo branch:

```bash
git checkout -b feature/ten-chuc-nang
```

Ví dụ:

```bash
git checkout -b feature/auth
```

---

# 30. Commit code

Kiểm tra:

```bash
git status
```

Thêm file:

```bash
git add .
```

Commit:

```bash
git commit -m "Add login feature"
```

Push:

```bash
git push origin feature/auth
```

Sau đó lên GitHub tạo:

```text
Pull Request
```

để merge vào:

```text
main
```

---

# 31. Trước khi code mỗi ngày

Nên thực hiện:

```bash
git checkout main
```

```bash
git pull origin main
```

Sau đó chuyển sang branch đang làm:

```bash
git checkout feature/ten-branch
```

Nếu branch cần code mới từ main:

```bash
git merge main
```

Nếu có conflict thì xử lý conflict trước khi tiếp tục code.

---

# 32. Không push các file không cần thiết

Không commit:

```text
.idea/
target/
*.iml
```

File `.gitignore` phải loại các file này.

Ví dụ:

```gitignore
HELP.md
target/

### IntelliJ IDEA ###
.idea/
*.iws
*.iml
*.ipr
```

---

# 33. File cần push lên GitHub

Các file quan trọng phải có:

```text
src/
.mvn/
pom.xml
mvnw
mvnw.cmd
.gitignore
README.md
```

---

# 34. Setup nhanh cho thành viên mới

Quy trình:

```text
1. Clone repository
        ↓
2. Mở bằng IntelliJ
        ↓
3. Chờ Maven load dependency
        ↓
4. Kiểm tra Java 25
        ↓
5. Khởi động MySQL Server
        ↓
6. Tạo database bus_ticket_db
        ↓
7. Run → Edit Configurations
        ↓
8. Thêm:
   DB_USERNAME=root
   DB_PASSWORD=password MySQL
        ↓
9. Run BusTicketBookingApplication
        ↓
10. Mở localhost:8080
```

---

# 35. Nếu lỗi kết nối MySQL

## Lỗi

```text
Communications link failure
```

Kiểm tra MySQL Server có đang chạy hay không:

```text
services.msc
→ MySQL80
→ Start
```

---

## Lỗi

```text
Access denied for user 'root'
```

Kiểm tra:

```text
DB_USERNAME
DB_PASSWORD
```

Password phải đúng với MySQL trên máy.

---

## Lỗi

```text
Unknown database 'bus_ticket_db'
```

Chạy:

```sql
CREATE DATABASE bus_ticket_db;
```

---

## Lỗi

```text
Could not resolve placeholder 'DB_PASSWORD'
```

Chưa khai báo Environment Variable.

Vào:

```text
Run
→ Edit Configurations
→ Environment variables
```

thêm:

```text
DB_PASSWORD
```

---

# 36. Kiểm tra project đã chạy thành công

Nếu Console xuất hiện:

```text
Started BusTicketBookingApplication
```

và truy cập được:

```text
http://localhost:8080/
```

thì project đã setup thành công.

---

# 37. Hướng phát triển tiếp theo

Project sẽ tiếp tục bổ sung:

```text
User
Role
Seat
Booking
Payment
```

Dự kiến Entity:

```text
User
Bus
Route
Trip
Seat
Booking
Payment
```

---

# 38. Nghiệp vụ đặt vé dự kiến

```text
Khách hàng
    ↓
Chọn nơi đi
    ↓
Chọn nơi đến
    ↓
Chọn ngày
    ↓
Tìm chuyến
    ↓
Chọn Trip
    ↓
Chọn ghế
    ↓
Đặt vé
    ↓
Thanh toán
    ↓
Nhận mã vé
```

---

# 39. Spring Security

Sau khi hoàn thiện các chức năng chính sẽ tích hợp:

```text
Spring Security
```

Phân quyền:

```text
ROLE_CUSTOMER
ROLE_EMPLOYEE
ROLE_ADMIN
```

---

# 40. Spring AI

Dự kiến tích hợp Spring AI để phục vụ Seminar và điểm cộng đồ án.

Ví dụ khách nhập:

```text
Tôi muốn đi từ TP.HCM đến Đà Lạt tối mai
giá dưới 400 nghìn.
```

AI hỗ trợ phân tích:

```text
departure = TP.HCM
destination = Đà Lạt
time = tối mai
maxPrice = 400000
```

Sau đó hệ thống tìm chuyến phù hợp trong database.

---

# 41. Docker

Sau khi project ổn định có thể đóng gói:

```text
Spring Boot
+
MySQL
```

bằng:

```text
Docker
Docker Compose
```

---

# 42. Giao diện

Hiện tại ưu tiên:

```text
Backend
Database
Nghiệp vụ
```

Giao diện đang ở mức cơ bản.

Sau khi hoàn thiện chức năng sẽ làm lại UI bằng:

```text
Thymeleaf
Bootstrap
CSS
JavaScript
```

---

# 43. Tên đề tài

```text
XÂY DỰNG WEBSITE ĐẶT VÉ XE ĐƯỜNG DÀI
```

---

# 44. Môn học

```text
J2EE
```

---

# 45. Trạng thái project

Hiện tại:

```text
Spring Boot setup      ✅
MySQL connection       ✅

Bus Entity             ✅
Bus CRUD               ✅

Route Entity           ✅
Route CRUD             ✅

Trip Entity            ✅
Trip Repository        ✅
Trip Service           ✅
Trip Controller        ✅

User                   ⏳
Seat                   ⏳
Booking                ⏳
Payment                ⏳

Login                  ⏳
Spring Security        ⏳
Phân quyền             ⏳
Đặt vé                 ⏳
Spring AI              ⏳
Docker                 ⏳
Deploy                 ⏳
```

---

# 46. Lưu ý cho thành viên nhóm

Trước khi sửa code:

```text
Kiểm tra branch đang đứng.
```

Không sửa trực tiếp vào:

```text
main
```

nếu chưa thống nhất với nhóm.

Mỗi chức năng:

```text
1 branch
→ code
→ test
→ commit
→ push
→ Pull Request
→ merge main
```

Nếu có thay đổi database hoặc Entity quan trọng, cần thông báo cho cả nhóm.

---

# BUS TICKET BOOKING TEAM

**J2EE - Spring Boot Project**

```text
Website đặt vé xe đường dài
```