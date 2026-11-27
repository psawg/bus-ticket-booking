<!--
Sync Impact Report
- Version change: template (unratified) -> 1.0.0
- Modified principles:
  - Template Principle 1 -> I. Kiến trúc tách biệt 2 thư mục (backend/ & frontend/)
  - Template Principle 2 -> II. Phân quyền chặt chẽ theo 3 vai trò (RBAC)
  - Template Principle 3 -> III. Cấu hình qua biến môi trường & Không hardcode bí mật (NON-NEGOTIABLE)
  - Template Principle 4 -> IV. Validate dữ liệu chặt chẽ & Toàn vẹn nghiệp vụ
  - Template Principle 5 -> V. Tương thích ngược với Codebase hiện có & Kỷ luật kiểm thử
- Added sections:
  - Technology Stack & Architectural Constraints
  - Development Workflow & Quality Gates
- Removed sections: None
- Follow-up TODOs:
  - None (toàn bộ placeholder đã được điền đầy đủ).
  - Lưu ý rà soát kỹ thuật ngoài phạm vi hiến pháp (không sửa trong lệnh này): cân nhắc chuyển mật khẩu dev `root` trong `docker-compose.yml` sang đọc từ biến môi trường/.env để đồng nhất hoàn toàn với Nguyên tắc III.
-->
# Bus Ticket Booking Constitution

## Core Principles

### I. Kiến trúc tách biệt 2 thư mục (`backend/` & `frontend/`)
Hệ thống Đồ án môn J2EE — Website Đặt Vé Xe Đường Dài (**Bus Ticket Booking**) **BẮT BUỘC (MUST)** duy trì kiến trúc tách biệt rõ ràng giữa hai dự án độc lập: `backend/` và `frontend/`.
- `backend/` **BẮT BUỘC (MUST)** tổ chức theo kiến trúc phân lớp chuẩn `GraphQL Controller → Service → Repository → Entity` trong package `com.sgu.busticket`, cung cấp API chính qua **Spring for GraphQL** (`POST /graphql`) cùng các luồng tích hợp xác thực OAuth2 và cổng thanh toán giả lập hiện có.
- `frontend/` **BẮT BUỘC (MUST)** là ứng dụng giao diện độc lập (Vite + HTML/CSS/ES Modules + Bootstrap 5), chỉ giao tiếp với `backend/` thông qua GraphQL API kèm JWT (`Authorization: Bearer <JWT>`) và các luồng chuyển hướng OAuth2/VNPay đã định nghĩa.
- **TUYỆT ĐỐI KHÔNG (MUST NOT)** nhúng logic nghiệp vụ phía server vào `frontend/`, không truy cập trực tiếp cơ sở dữ liệu từ `frontend/`, và không bổ sung giao diện render phía server (Thymeleaf) mới vào `backend/` ngoại trừ trang cổng thanh toán giả lập hiện có (`templates/payment/vnpay-sim.html`).

*Lý do*: Giữ ranh giới rõ ràng giữa tầng API/nghiệp vụ và tầng trình bày giúp phát triển, kiểm thử, đóng gói Docker và bảo trì độc lập hai dự án.

### II. Phân quyền chặt chẽ theo 3 vai trò (RBAC)
Mọi chức năng được bảo vệ trong hệ thống **BẮT BUỘC (MUST)** phân quyền rõ ràng theo đúng 3 vai trò: **`CUSTOMER`**, **`EMPLOYEE`** và **`ADMIN`** (bên cạnh các truy vấn công khai như tìm chuyến, đăng nhập, đăng ký và khởi tạo Google OAuth2).
- Mọi GraphQL resolver (Query/Mutation) yêu cầu xác thực hoặc phân quyền **BẮT BUỘC (MUST)** kiểm tra danh tính JWT, trạng thái tài khoản (`ACTIVE`, từ chối `LOCKED`) và vai trò ở phía server thông qua Spring Security và `CurrentUser.requireRole(...)`.
- Kiểm tra vai trò ở `frontend/` (`requireRole(...)`) chỉ phục vụ trải nghiệm người dùng (điều hướng giao diện) và **TUYỆT ĐỐI KHÔNG (MUST NOT)** được coi là cơ chế bảo mật thay thế cho kiểm tra phía server.
- Ranh giới quyền giữa các vai trò **BẮT BUỘC (MUST)** được tuân thủ nghiêm ngặt:
  - `CUSTOMER`: tìm chuyến, đặt vé, thanh toán, xem/hủy/đánh giá **chỉ các vé thuộc sở hữu của chính mình**, quản lý hồ sơ cá nhân. Tài khoản mới tạo qua đăng ký hoặc Google OAuth2 **BẮT BUỘC (MUST)** mặc định có vai trò `CUSTOMER`.
  - `EMPLOYEE`: điều hành chuyến, xem danh sách hành khách, check-in/soát vé, bán vé tại quầy (POS), hủy vé và xác nhận hoàn tiền theo nghiệp vụ vận hành.
  - `ADMIN`: toàn quyền quản trị người dùng (tạo, phân quyền, khóa/mở khóa, xóa), quản trị danh mục xe/tuyến/chuyến, quản lý vé và xem thống kê doanh thu.

*Lý do*: Ngăn chặn leo thang đặc quyền và truy cập trái phép dữ liệu nhạy cảm ngay cả khi client gửi request GraphQL trực tiếp.

### III. Cấu hình qua biến môi trường & Không hardcode bí mật (NON-NEGOTIABLE)
Toàn bộ thông tin kết nối cơ sở dữ liệu và khóa bí mật **BẮT BUỘC (MUST)** được đọc từ biến môi trường hệ thống hoặc tệp `.env` cục bộ.
- Các tham số nhạy cảm bao gồm thông tin DB (`SPRING_DATASOURCE_URL`, `DB_USERNAME`, `DB_PASSWORD`), khóa ký JWT (`JWT_SECRET`), thông tin Google OAuth2 (`GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`), khóa thanh toán (`VNPAY_HASH_SECRET`) và địa chỉ dịch vụ (`FRONTEND_URL`, `BACKEND_URL`, `VITE_API_URL`) **BẮT BUỘC (MUST)** được nạp qua cơ chế biến môi trường/`.env`.
- **TUYỆT ĐỐI KHÔNG (MUST NOT)** hardcode mật khẩu DB, khóa bí mật thật, OAuth Client Secret hay thông tin xác thực nhạy cảm vào mã nguồn Java/JS, tệp cấu hình được commit, hay bundle frontend.
- Tệp `.env` chứa giá trị thật **BẮT BUỘC (MUST)** nằm trong `.gitignore` và không bao giờ được commit lên Git. Mọi biến môi trường mới **BẮT BUỘC (MUST)** được khai báo mẫu (giá trị giả lập) trong `.env.example` (hoặc `frontend/.env.example`) kèm mô tả rõ ràng.
- Mật khẩu người dùng **BẮT BUỘC (MUST)** được băm bằng thuật toán một chiều an toàn (BCrypt qua `spring-security-crypto`), **TUYỆT ĐỐI KHÔNG (MUST NOT)** lưu trữ, ghi log hoặc trả về mật khẩu dạng rõ trong bất kỳ phản hồi GraphQL nào.

*Lý do*: Bảo vệ hệ thống trước rò rỉ thông tin xác thực trên kho mã nguồn và bảo đảm tính di động giữa môi trường phát triển cục bộ, Docker và triển khai thực tế.

### IV. Validate dữ liệu chặt chẽ & Toàn vẹn nghiệp vụ
Mọi dữ liệu đầu vào từ client **BẮT BUỘC (MUST)** được kiểm tra hợp lệ chặt chẽ trước khi thực thi nghiệp vụ hoặc ghi xuống MySQL.
- `backend/` **BẮT BUỘC (MUST)** validate dữ liệu ở cả tầng biên GraphQL/DTO (`spring-boot-starter-validation` / Jakarta Bean Validation, kiểm tra định dạng, độ dài, miền giá trị, null/blank) và tầng Service cho các quy tắc nghiệp vụ.
- Các bất biến nghiệp vụ **BẮT BUỘC (MUST)** được bảo đảm nhất quán ở tầng Service và cơ sở dữ liệu: không trùng tên đăng nhập/email/biển số xe, không trùng lịch chạy của cùng một xe, không đặt trùng ghế (tránh double-booking), chuyển trạng thái vé (`BOOKED`, `CHECKED_IN`, `CANCELLED`) và thanh toán (`PENDING`, `PAID`, `REFUND_PENDING`, `REFUNDED`) đúng luồng, kiểm tra ràng buộc khóa ngoại trước khi xóa, và áp dụng thống nhất múi giờ Việt Nam (`Asia/Ho_Chi_Minh`) cho các quy tắc theo thời gian.
- Lỗi validate và lỗi nghiệp vụ **BẮT BUỘC (MUST)** được chuyển đổi thành thông điệp GraphQL rõ ràng, nhất quán và **TUYỆT ĐỐI KHÔNG (MUST NOT)** làm lộ stack trace, câu lệnh SQL nội bộ hoặc chi tiết hạ tầng.

*Lý do*: Ngăn ngừa dữ liệu sai lệch, xung đột đặt chỗ và lỗi hệ thống khó chẩn đoán trong vận hành bán vé thực tế.

### V. Tương thích ngược với Codebase hiện có & Kỷ luật kiểm thử
Mọi thay đổi, mở rộng tính năng hoặc tái cấu trúc **BẮT BUỘC (MUST)** giữ tương thích với codebase, hợp đồng API và dữ liệu hiện có của dự án.
- **BẮT BUỘC (MUST)** duy trì tương thích ngược với schema GraphQL hiện hành (`backend/src/main/resources/graphql/schema.graphqls`), cấu trúc bảng và dữ liệu mẫu MySQL (`bus_ticket_db_backup.sql`), luồng trả token Google OAuth2 (`oauth-callback.html#token=...`), luồng phản hồi VNPay giả lập (`payment-result.html`) và các trang HTML hiện có trong `frontend/`.
- Mọi thay đổi phá vỡ tương thích (breaking change) về GraphQL schema, lược đồ DB hoặc luồng xác thực **BẮT BUỘC (MUST)** được thuyết minh rõ lý do, có kế hoạch chuyển đổi dữ liệu/mã nguồn và cập nhật đồng bộ cả `backend/` lẫn `frontend/`.
- Mọi thay đổi hành vi **BẮT BUỘC (MUST)** giữ xanh toàn bộ bộ test tự động hiện có và bổ sung kiểm thử cho logic mới hoặc lỗi vừa sửa: test tích hợp GraphQL trên H2 ở backend (`mvnw test` / `mvnw.cmd test`) và unit test JS + build kiểm tra ở frontend (`npm test`, `npm run build`).

*Lý do*: Tránh làm hỏng các tính năng đang hoạt động ổn định trong đồ án và bảo đảm mỗi lần nâng cấp đều có bằng chứng kiểm chứng tự động.

## Technology Stack & Architectural Constraints

Các thành phần công nghệ cốt lõi sau **BẮT BUỘC (MUST)** được duy trì thống nhất trừ khi có bản tu chính hiến pháp chính thức:

- **Backend (`backend/`)**: Java 25, Spring Boot 4.1.1, Spring Data JPA (Hibernate), MySQL 8.0 (`utf8mb4` / `utf8mb4_unicode_ci`), Spring for GraphQL (`POST /graphql`), Spring Security + JWT (`jjwt 0.12.6`) + Google OAuth2 Client, Spring Boot Validation, Lombok, Maven (`mvnw`).
- **Frontend (`frontend/`)**: HTML5, CSS3, JavaScript thuần (ES Modules), Bootstrap 5.3, Bootstrap Icons, Chart.js, Leaflet, Vite 6.
- **Kiểm thử & Đóng gói**: JUnit 5 + `HttpGraphQlTester` + H2 (chạy test backend độc lập không cần MySQL), `node --test` (unit test frontend), Docker và Docker Compose (`docker-compose.yml`).
- **Chuẩn mã hóa & Thời gian**: UTF-8 xuyên suốt cơ sở dữ liệu, API và giao diện; múi giờ chuẩn `Asia/Ho_Chi_Minh` cho lịch trình chuyến xe, giữ ghế, hủy vé và thống kê.
- **Cơ chế CORS & Phiên**: Cấu hình CORS phía backend chỉ cho phép origin frontend được cấu hình qua `FRONTEND_URL`; cookie phiên (nếu dùng trong luồng OAuth2) duy trì `SameSite=Lax`.

## Development Workflow & Quality Gates

Trước khi hoàn tất hoặc hợp nhất (merge) bất kỳ thay đổi mã nguồn nào, lập trình viên và công cụ hỗ trợ **BẮT BUỘC (MUST)** xác minh đầy đủ các cổng chất lượng sau:

1. **Cổng Kiến trúc & Tương thích**: Thay đổi đặt đúng thư mục `backend/` hoặc `frontend/`, tuân thủ phân lớp `Controller → Service → Repository → Entity`, không phá vỡ hợp đồng `schema.graphqls` hoặc dữ liệu `bus_ticket_db_backup.sql` nếu chưa có kế hoạch di chuyển.
2. **Cổng Bảo mật & Bí mật**: Không có mật khẩu, khóa JWT, khóa OAuth2 hay secret nào bị hardcode; mọi biến môi trường mới đã cập nhật trong `.env.example`; toàn bộ resolver mới/sửa đều kiểm tra vai trò hợp lệ cho `CUSTOMER` / `EMPLOYEE` / `ADMIN`.
3. **Cổng Validate Dữ liệu**: Đầu vào mới/sửa có kiểm tra hợp lệ đầy đủ ở backend (và hỗ trợ phản hồi thân thiện ở frontend), bảo toàn ràng buộc nghiệp vụ và trả lỗi có cấu trúc.
4. **Cổng Kiểm thử Tự động**:
   - Backend: `cd backend && ./mvnw test` (Windows: `mvnw.cmd test`) đạt 100% pass.
   - Frontend: `cd frontend && npm test && npm run build` đạt 100% pass và build thành công không lỗi.

## Governance

Bản hiến pháp này có hiệu lực cao nhất đối với mọi quy trình đặc tả, lập kế hoạch, triển khai và đánh giá mã nguồn trong dự án **Bus Ticket Booking**; mọi tài liệu spec, plan, task và pull request **BẮT BUỘC (MUST)** tuân thủ đầy đủ các nguyên tắc đã nêu.

- **Quy trình tu chính (Amendment Procedure)**: Mọi đề xuất sửa đổi hiến pháp **BẮT BUỘC (MUST)** nêu rõ lý do thay đổi, phạm vi nguyên tắc bị ảnh hưởng, đánh giá tác động tương thích đối với codebase hiện có (`backend/`, `frontend/`, `schema.graphqls`, DB) và cập nhật ngày `Last Amended` cùng số phiên bản mới.
- **Chính sách đánh phiên bản (Semantic Versioning)**:
  - **MAJOR (`X.0.0`)**: Loại bỏ hoặc thay đổi định nghĩa nguyên tắc theo hướng không tương thích ngược (ví dụ thay đổi kiến trúc 2 thư mục, thay đổi mô hình 3 vai trò hoặc công nghệ nền tảng cốt lõi).
  - **MINOR (`x.Y.0`)**: Bổ sung nguyên tắc/mục mới hoặc mở rộng đáng kể quy định quản trị và ràng buộc kỹ thuật.
  - **PATCH (`x.y.Z`)**: Làm rõ câu chữ, sửa lỗi chính tả hoặc tinh chỉnh diễn đạt không làm thay đổi ngữ nghĩa quy tắc.
- **Kiểm tra tuân thủ (Compliance Review)**: Tính tuân thủ hiến pháp được kiểm tra tại bước lập kế hoạch (`/speckit-plan`), bước phân tích (`/speckit-analyze`) và trong mỗi lượt review mã nguồn. Bất kỳ ngoại lệ tạm thời nào **BẮT BUỘC (MUST)** được ghi nhận rõ lý do kỹ thuật và phạm vi ảnh hưởng trước khi chấp thuận.

**Version**: 1.0.0 | **Ratified**: 2026-11-27 | **Last Amended**: 2026-11-27
