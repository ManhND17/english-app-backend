# Google OAuth cho Flutter Student

## Quyết định kiến trúc

- Chỉ ứng dụng Flutter dành cho `STUDENT` được đăng nhập bằng Google.
- Flutter dùng web-server OAuth flow: mở system browser đến backend, không dùng native Google Sign-In SDK và không dùng WebView nhúng.
- `ADMIN` và `TEACHER` chỉ đăng nhập bằng email/mật khẩu của tài khoản do hệ thống cấp.
- Backend không nhận role, client type hoặc redirect URI từ Flutter.

## Luồng đăng nhập

1. Flutter mở system browser tại:

   ```text
   GET {PUBLIC_AUTH_BASE_URL}/oauth2/authorization/google-flutter
   ```

2. Google callback về URL đã đăng ký trong Google Cloud Console:

   ```text
   {PUBLIC_AUTH_BASE_URL}/login/oauth2/code/google-flutter
   ```

3. Backend xác minh Google profile và chỉ chấp nhận user có role `STUDENT`. User mới luôn được tạo với role `STUDENT`.
4. Backend tạo one-time code trong Redis rồi redirect về deep link cố định:

   ```text
   englishapp://oauth2/redirect?code={ONE_TIME_CODE}
   ```

5. Flutter đổi code lấy JWT:

   ```http
   POST /api/v1/auth/oauth2/exchange
   Content-Type: application/json

   {"code":"{ONE_TIME_CODE}"}
   ```

6. Response exchange trả thêm `onboardingCompleted` đọc trực tiếp từ bảng `users`:

   - `true`: onboarding đã hoàn tất, Flutter có thể vào Home ngay.
   - `false`: Flutter gọi API status để biết bước cần tiếp tục:

   ```text
   GET /api/v1/onboarding/status
   ```

   `users.onboarding_completed` là cờ đọc nhanh cho auth; `student_onboarding` vẫn lưu tiến trình chi tiết. Backend cập nhật hai giá trị trong cùng transaction khi complete/reset.

## Các invariant bảo mật

- Exchange ticket chỉ lưu `userId`, loại client nội bộ và thời điểm phát hành; không chứa access token, refresh token hoặc email.
- Ticket có TTL ngắn, mặc định 2 phút, và được consume bằng thao tác Redis `GETDEL`; retry hoặc replay sẽ thất bại với `INVALID_OAUTH2_CODE`.
- Backend kiểm tra lại trạng thái active và role `STUDENT` ngay trước khi phát JWT.
- Tài khoản `ADMIN` hoặc `TEACHER` trùng email Google vẫn bị từ chối với `student_role_required`.
- Redirect sau đăng nhập lấy từ cấu hình backend; request không được phép truyền redirect URI.
- OAuth session phía server bị hủy sau khi phát ticket.
- Response exchange có `Cache-Control: no-store`.

## Contract lỗi redirect

Backend chỉ công khai các mã lỗi ổn định:

- `account_locked`
- `email_not_verified`
- `student_role_required`
- `provider_identity_mismatch`
- `invalid_google_profile`
- `exchange_ticket_unavailable`
- `oauth2_authentication_failed`

Ví dụ:

```text
englishapp://oauth2/redirect?error=student_role_required
```

## Cấu hình production

```text
GOOGLE_CLIENT_ID=...
GOOGLE_CLIENT_SECRET=...
OAUTH2_FLUTTER_POST_LOGIN_URI=englishapp://oauth2/redirect
OAUTH2_EXCHANGE_CODE_TTL=2m
OAUTH2_SESSION_TIMEOUT=10m
SESSION_COOKIE_SECURE=true
```

Không còn sử dụng `OAUTH2_ADMIN_POST_LOGIN_URI` hoặc `SPRING_SECURITY_OAUTH2_REDIRECT_URI`.

Nếu callback đi qua Vercel/reverse proxy, Flutter phải bắt đầu login bằng cùng public host và proxy phải forward chính xác `X-Forwarded-Proto` cùng `X-Forwarded-Host`. URI trong Google Cloud Console phải khớp tuyệt đối URI callback mà Spring tạo ra, bao gồm scheme, host và path.

## Checklist rollout

1. Đăng ký đúng một callback `.../login/oauth2/code/google-flutter` trong Google Cloud Console.
2. Deploy backend với Redis dùng chung giữa các instance.
3. Xóa biến môi trường dành cho `google-admin` và legacy redirect.
4. Flutter đổi request exchange thành JSON chỉ có field `code`.
5. Gỡ nút Google Login khỏi trang quản trị.
6. Kiểm tra Student login thành công; Admin/Teacher Google login bị từ chối; code không thể dùng lần hai.
