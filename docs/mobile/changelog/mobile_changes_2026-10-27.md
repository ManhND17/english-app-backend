# Thay đổi API cho mobile · quên mật khẩu bằng mã OTP (27/10/2026)

> Quy ước chung (base path `/api/v1`, body lỗi `ErrorResponse`) như [mobile_api.md](../mobile_api.md).
> Cả 3 API dưới đây **không cần** `Authorization`.

## 1. Tóm tắt

Email quên mật khẩu **không còn link** đặt lại mật khẩu (trang `/legal/reset-password.html` đã bị gỡ). Thay vào đó,
email chứa **mã 6 số**; người dùng nhập mã ngay trong app. Không dùng deep link, không cần cấu hình App Links /
Universal Links.

| Ưu tiên | Việc |
|---|---|
| **Bắt buộc** | Làm luồng 3 màn: nhập email → nhập mã 6 số → đặt mật khẩu mới |
| **Bắt buộc** | Gọi API mới `POST /auth/verify-reset-otp` |
| **Bắt buộc** | Xử lý các mã lỗi mới 1012–1016 |
| Lưu ý | Phát hành bản app mới **trước hoặc cùng lúc** backend lên production: bản cũ không có chỗ nhập mã |

```
[Nhập email] --POST /auth/forgot-password--> [Nhập mã 6 số] --POST /auth/verify-reset-otp--> resetToken
                                                                                                  |
[Đăng nhập] <--------------------- POST /auth/reset-password {token, newPassword} -------- [Mật khẩu mới]
```

## 2. API

### 2.1. Bước 1 · Gửi mã — `POST /auth/forgot-password?email=...` (không đổi cách gọi)

```http
POST /api/v1/auth/forgot-password?email=lan@example.com
```

```json
{ "success": true, "message": "Nếu email đã đăng ký, mã OTP đặt lại mật khẩu đã được gửi tới email đó", "data": null }
```

- Luôn trả 200 dù email chưa đăng ký hoặc là tài khoản Google (chống dò email). Chỉ tài khoản đăng ký bằng email nhận
  được mã.
- Mã có hiệu lực **10 phút**. Gửi mã mới thì mã cũ hết hiệu lực.
- Giới hạn: phải chờ **60 giây** giữa hai lần gửi, tối đa **5 mã / giờ** cho một email. Vượt giới hạn → **429**
  (mục 3), `data.retryAfterSeconds` cho biết số giây phải chờ.

### 2.2. Bước 2 · Xác minh mã — `POST /auth/verify-reset-otp` (MỚI)

```http
POST /api/v1/auth/verify-reset-otp
Content-Type: application/json

{ "email": "lan@example.com", "otp": "042917" }
```

```json
{
  "success": true,
  "message": "Mã OTP hợp lệ",
  "data": { "resetToken": "5b0e1c8e-6a0f-4c1e-9a43-2f1d8d7b2a10", "expiresInSeconds": 600 }
}
```

- `otp`: đúng 6 chữ số (sai định dạng → 400 `VALIDATION_FAILED`).
- Mỗi mã được nhập sai tối đa **5 lần**; lần sai thứ 5 hủy mã, phải gửi mã mới.
- Mã đúng chỉ dùng được một lần. `resetToken` dùng cho bước 3 trong `expiresInSeconds` giây (10 phút).

### 2.3. Bước 3 · Đặt mật khẩu mới — `POST /auth/reset-password` (không đổi cách gọi)

```http
POST /api/v1/auth/reset-password
Content-Type: application/json

{ "token": "<resetToken ở bước 2>", "newPassword": "Moi@12345" }
```

- `newPassword`: 8–72 ký tự, không khoảng trắng, có chữ hoa, chữ thường, số và một ký tự trong `@#$%^&+=!`.
- Thành công: mọi phiên đăng nhập cũ (mọi thiết bị) bị thu hồi. Đưa người dùng về màn đăng nhập, điền sẵn email.

## 3. Mã lỗi

| HTTP | `code` | Tên | Khi nào | App nên làm |
|---|---|---|---|---|
| 400 | 1012 | `INVALID_OTP` | Mã sai. `message` dạng "Mã OTP không đúng. Còn 3 lần thử.", `data.remainingAttempts` | Hiện `message`, xóa ô mã cho nhập lại |
| 400 | 1013 | `OTP_EXPIRED` | Mã hết hạn / đã dùng / chưa gửi | Hiện `message`, gợi ý "Gửi lại mã" |
| 400 | 1014 | `OTP_TOO_MANY_ATTEMPTS` | Sai quá 5 lần, mã đã bị hủy | Hiện `message`, gợi ý "Gửi lại mã" |
| 429 | 1015 | `OTP_RESEND_TOO_SOON` | Gửi lại chưa đủ 60 giây. `data.retryAfterSeconds` | Đếm ngược theo `retryAfterSeconds` trên nút "Gửi lại mã" |
| 429 | 1016 | `OTP_SEND_LIMIT_REACHED` | Quá 5 mã / giờ. `data.retryAfterSeconds` | Hiện `message`, khóa nút gửi lại tới hết thời gian chờ |
| 400 | 1006 | `INVALID_RESET_LINK` | Bước 3: `resetToken` hết hạn / không đúng. Câu báo lỗi đổi thành "Phiên đặt lại mật khẩu đã hết hạn, vui lòng làm lại từ đầu" | Quay lại bước 1 |

Ví dụ body lỗi:

```json
{ "status": 400, "code": 1012, "message": "Mã OTP không đúng. Còn 3 lần thử.", "data": { "remainingAttempts": 3 }, "path": "/api/v1/auth/verify-reset-otp" }
```