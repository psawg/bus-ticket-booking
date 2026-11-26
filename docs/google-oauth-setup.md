# Cấu hình đăng nhập bằng Google

Backend dùng Spring Security OAuth2 Client. Cần tạo **OAuth Client ID** trên Google Cloud (miễn phí) rồi đưa vào biến môi trường.

## 1. Tạo OAuth Client ID

1. Vào <https://console.cloud.google.com/> → tạo project mới (ví dụ `sgu-bus-ticket`).
2. **APIs & Services → OAuth consent screen**:
   - User type: **External** → Create.
   - Điền App name, User support email, Developer contact email → Save.
   - Mục **Test users**: thêm các Gmail sẽ dùng để demo (khi app ở chế độ Testing chỉ những email này đăng nhập được).
3. **APIs & Services → Credentials → Create credentials → OAuth client ID**:
   - Application type: **Web application**.
   - **Authorized redirect URIs**: thêm đúng dòng sau
     ```
     http://localhost:8080/login/oauth2/code/google
     ```
   - Create → sao chép **Client ID** và **Client secret**.

## 2. Đặt biến môi trường trước khi chạy backend

PowerShell:

```powershell
$env:GOOGLE_CLIENT_ID="xxxx.apps.googleusercontent.com"
$env:GOOGLE_CLIENT_SECRET="GOCSPX-xxxx"
cd backend
.\mvnw.cmd spring-boot:run
```

Bash:

```bash
export GOOGLE_CLIENT_ID="xxxx.apps.googleusercontent.com"
export GOOGLE_CLIENT_SECRET="GOCSPX-xxxx"
cd backend && ./mvnw spring-boot:run
```

> Không ghi Client secret vào `application.properties` hay commit lên git.

## 3. Luồng hoạt động

1. Trang `login.html` (frontend) có nút **Đăng nhập bằng Google** → `http://localhost:8080/oauth2/authorization/google`.
2. Google xác thực xong gọi lại `http://localhost:8080/login/oauth2/code/google`.
3. Backend tìm tài khoản đã gắn với đúng tài khoản Google đó (cột `google_id` = mã `sub` của Google); lần đầu đăng nhập thì tạo mới tài khoản `CUSTOMER`. Tài khoản đăng ký bằng mật khẩu **không** tự liên kết theo email (email đó chưa được xác minh, liên kết sẽ cho phép chiếm tài khoản). Sau đó backend cấp JWT và chuyển về `http://localhost:5173/oauth-callback.html#token=...`.
4. Frontend lưu token, gọi `me` rồi chuyển vào trang chủ.

Tài khoản bị khóa sẽ được đưa về `login.html` kèm thông báo lỗi.

## Lỗi thường gặp

| Lỗi | Cách xử lý |
|-----|-----------|
| `invalid_client` | Chưa đặt `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET` hoặc sai giá trị |
| `redirect_uri_mismatch` | Redirect URI trên Google Cloud phải đúng `http://localhost:8080/login/oauth2/code/google` |
| `access_denied` / "app not verified" | Thêm Gmail vào **Test users** của OAuth consent screen |
