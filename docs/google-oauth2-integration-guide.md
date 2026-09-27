# Hướng dẫn tích hợp Google OAuth2 cho Flutter

Tài liệu kiến trúc và cấu hình chuẩn nằm tại [auth/google-oauth.md](auth/google-oauth.md).

## Contract dành cho Flutter

Flutter không dùng native Google Sign-In SDK trong kiến trúc hiện tại. App mở system browser (`ASWebAuthenticationSession` trên iOS hoặc Chrome Custom Tabs trên Android) đến:

```text
{PUBLIC_AUTH_BASE_URL}/oauth2/authorization/google-flutter
```

Không mở luồng Google trong WebView nhúng.

Sau khi nhận deep link:

```text
englishapp://oauth2/redirect?code={ONE_TIME_CODE}
```

Flutter gửi:

```http
POST {API_BASE_URL}/api/v1/auth/oauth2/exchange
Content-Type: application/json

{"code":"{ONE_TIME_CODE}"}
```

Request không còn field `client`. Response thành công chứa JWT, thông tin user và cờ `onboardingCompleted`. Flutter lưu token trong Keychain/Keystore:

- Nếu `onboardingCompleted=true`, điều hướng thẳng vào Home.
- Nếu `onboardingCompleted=false`, gọi `GET /api/v1/onboarding/status` để lấy `nextStep` và tiếp tục đúng bước.

Nếu deep link có `error`, app kết thúc phiên browser và hiển thị thông báo phù hợp. Nếu exchange trả `INVALID_OAUTH2_CODE`, app phải bắt đầu lại luồng đăng nhập; không retry cùng code.

## Contract dành cho web quản trị

Web quản trị không gọi endpoint Google OAuth. `ADMIN` và `TEACHER` dùng:

```http
POST /api/v1/auth/login
Content-Type: application/json

{"email":"...","password":"..."}
```

Các tài khoản này phải được provision với provider `LOCAL` và mật khẩu đã mã hóa. Không hiển thị nút Google Login trên trang quản trị.
