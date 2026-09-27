# Google OAuth cho Admin Web và Flutter

Backend dùng **Google Web-server OAuth flow** cho cả hai client. Flutter mở browser đến backend; Flutter không cần Android/iOS OAuth client và không gọi native Google Sign-In SDK trong flow này.

## Endpoint theo client

| Client | Bắt đầu đăng nhập | Callback đăng ký tại Google | Redirect cuối |
|---|---|---|---|
| Admin web | `GET /oauth2/authorization/google-admin` | `{BACKEND_BASE_URL}/login/oauth2/code/google-admin` | `OAUTH2_ADMIN_POST_LOGIN_URI` |
| Flutter | `GET /oauth2/authorization/google-flutter` | `{BACKEND_BASE_URL}/login/oauth2/code/google-flutter` | `englishapp://oauth2/redirect` hoặc universal/app link đã cấu hình |
| Legacy (tạm thời) | `GET /oauth2/authorization/google` | `{BACKEND_BASE_URL}/login/oauth2/code/google` | `SPRING_SECURITY_OAUTH2_REDIRECT_URI` |

Ba registration dùng chung một Google OAuth client loại **Web application** (`GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`). Không truyền redirect URI từ client vào backend; các đích redirect là allowlist cấu hình tĩnh.

## Luồng thành công

1. Client mở URL bắt đầu đăng nhập tương ứng trong browser.
2. Google callback về backend. OAuth authorization request được lưu bằng Spring Session Redis nên hoạt động khi backend chạy nhiều instance.
3. Backend kiểm tra email Google đã verify, account đang active, provider identity và role phù hợp.
4. Backend tạo one-time code TTL 2 phút rồi redirect:
   - Admin: `https://admin.example.com/oauth2/redirect?code=...`
   - Flutter: `englishapp://oauth2/redirect?code=...`
5. Client exchange code đúng một lần:

```http
POST /api/v1/auth/oauth2/exchange
Content-Type: application/json

{
  "code": "one-time-code",
  "client": "FLUTTER"
}
```

Admin gửi `"client": "ADMIN_WEB"`. Ticket Redis được consume atomic; code hết hạn hoặc dùng lại trả lỗi `INVALID_TOKEN`. Response có `Cache-Control: no-store`.

Endpoint query-param cũ `POST /api/v1/auth/oauth2/exchange?code=...` chỉ được giữ trong thời gian migration, chỉ nhận ticket từ registration `google` legacy; không dùng cho tích hợp mới.

## Chính sách account

- `google-admin`: chỉ account `ADMIN` đã tồn tại và active; không tự tạo admin.
- `google-flutter`: chỉ account `STUDENT`; account mới được tạo với role `STUDENT`.
- Email chưa verify, account bị khóa hoặc Google `sub` không khớp `providerId` đều bị từ chối.
- Registration `google` giữ hành vi tương thích trong rollout, sau đó cần xóa khi cả hai client đã migration.

## Source of truth cho onboarding

Sau khi exchange thành công, Flutter phải gọi:

```http
GET /api/v1/onboarding/status
Authorization: Bearer {accessToken}
```

`nextStep` và `onboardingCompleted` trong `AuthResponse` chỉ là snapshot deprecated để tương thích. Không điều hướng từ các field này. `/onboarding/status` là nguồn duy nhất để resume và điều hướng onboarding; response cũng có `Cache-Control: no-store`.

## Lỗi redirect

Backend chỉ trả error code đã chuẩn hóa, ví dụ:

```text
englishapp://oauth2/redirect?error=student_role_required
```

Các code công khai: `account_locked`, `email_not_verified`, `admin_account_not_provisioned`, `admin_role_required`, `student_role_required`, `provider_identity_mismatch`, `invalid_google_profile`, `exchange_ticket_unavailable`, `oauth2_authentication_failed`.

## Biến môi trường production

```text
GOOGLE_CLIENT_ID=...
GOOGLE_CLIENT_SECRET=...
OAUTH2_ADMIN_POST_LOGIN_URI=https://admin.example.com/oauth2/redirect
OAUTH2_FLUTTER_POST_LOGIN_URI=englishapp://oauth2/redirect
OAUTH2_EXCHANGE_CODE_TTL=2m
OAUTH2_SESSION_TIMEOUT=10m
SESSION_COOKIE_SECURE=true
CORS_ALLOWED_ORIGINS=https://admin.example.com
```

Khi đi qua reverse proxy/load balancer, phải forward đúng `X-Forwarded-Proto` và `X-Forwarded-Host` để `{baseUrl}` sinh callback HTTPS chính xác.

## Checklist rollout

1. Thêm đủ ba callback backend vào Google Cloud Console trước khi deploy.
2. Deploy backend và kiểm tra Redis dùng chung giữa mọi instance.
3. Chuyển Admin sang `google-admin`, exchange JSON với `ADMIN_WEB`.
4. Chuyển Flutter sang `google-flutter`, exchange JSON với `FLUTTER`, rồi luôn gọi `/onboarding/status`.
5. Theo dõi lỗi OAuth và exchange/replay trong giai đoạn rollout.
6. Khi không còn traffic legacy, xóa registration `google`, query-param exchange cũ và hai field onboarding deprecated trong một breaking release.
