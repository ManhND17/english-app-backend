# Thay đổi API cho mobile · đăng ký xác minh email bằng mã OTP (28/10/2026)

> Quy ước chung (base path `/api/v1`, body lỗi `ErrorResponse`) như [mobile_api.md](../mobile_api.md).
> Cả 3 API dưới đây **không cần** `Authorization`. Mã OTP dùng chung quy tắc và mã lỗi với quên mật khẩu
> ([mobile_changes_2026-10-27.md](mobile_changes_2026-10-27.md)).

## 1. Tóm tắt

Đăng ký bằng email giờ **chưa tạo tài khoản ngay**: backend gửi mã 6 số tới email, tài khoản chỉ được tạo khi
người dùng nhập đúng mã. Nhập đúng mã thì được đăng nhập luôn (trả token như `/auth/login`).

| Ưu tiên | Việc |
|---|---|
| **Bắt buộc** | `POST /auth/register` **đổi response**: không còn trả thông tin người dùng, chỉ báo đã gửi mã |
| **Bắt buộc** | Thêm màn nhập mã: gọi `POST /auth/register/verify`, lưu token trả về rồi vào app như sau khi đăng nhập |
| **Bắt buộc** | Nút "Gửi lại mã": `POST /auth/register/resend-otp?email=` |
| Lưu ý | Phát hành bản app mới **trước hoặc cùng lúc** backend lên production: bản cũ sẽ không đăng ký được |
| Không đổi | Đăng nhập Google; tài khoản do admin tạo |

```
[Form đăng ký] --POST /auth/register--> [Nhập mã 6 số] --POST /auth/register/verify--> token --> vào app
                                              |
                                              +-- "Gửi lại mã": POST /auth/register/resend-otp?email=
```

## 2. API

### 2.1. Bước 1 · Đăng ký — `POST /auth/register` (body không đổi, **response đổi**)

```http
POST /api/v1/auth/register
Content-Type: application/json

{ "email": "lan@example.com", "fullName": "Nguyễn Lan", "password": "Moi@12345", "phone": "0912345678" }
```

```json
{
  "success": true,
  "message": "Mã OTP xác minh email đã được gửi",
  "data": { "email": "lan@example.com", "expiresInSeconds": 600, "resendAfterSeconds": 60 }
}
```

- Kiểm tra như trước: định dạng, email đã dùng (`EMAIL_ALREADY_EXISTS` 2002); thêm kiểm tra số điện thoại đã dùng
  (`PHONE_ALREADY_EXISTS` 2003).
- Thông tin đăng ký được giữ **10 phút** chờ mã (`expiresInSeconds`). Đăng ký lại cùng email trong lúc chờ thì
  thông tin mới thay thông tin cũ và gửi mã mới (vẫn theo giới hạn gửi lại 60 giây).
- `data.email` là email đã chuẩn hóa (chữ thường, bỏ khoảng trắng): dùng giá trị này cho 2 API sau.

### 2.2. Bước 2 · Xác minh mã — `POST /auth/register/verify` (MỚI)

```http
POST /api/v1/auth/register/verify
Content-Type: application/json

{ "email": "lan@example.com", "otp": "731204" }
```

Thành công: tài khoản học viên được tạo, `data` **giống hệt response của `/auth/login`** (accessToken,
refreshToken, role, onboardingCompleted, ...). Lưu token và chuyển vào app như sau khi đăng nhập (học viên mới nên
`onboardingCompleted = false` → vào luồng onboarding). Email chào mừng được gửi sau bước này.

### 2.3. Gửi lại mã — `POST /auth/register/resend-otp?email=...` (MỚI)

```http
POST /api/v1/auth/register/resend-otp?email=lan@example.com
```

Response giống bước 1. Mã mới thay mã cũ, số lần nhập sai và thời hạn 10 phút tính lại từ đầu; thông tin đăng ký
giữ nguyên. Không còn lượt đăng ký nào đang chờ (quá 10 phút, sai quá 5 lần, hoặc chưa đăng ký) →
`REGISTRATION_EXPIRED` (1017).

## 3. Mã lỗi

| HTTP | `code` | Tên | Khi nào | App nên làm |
|---|---|---|---|---|
| 400 | 2002 | `EMAIL_ALREADY_EXISTS` | Bước 1, hoặc bước 2 nếu email vừa được đăng ký ở nơi khác (vd. Google) | Hiện `message`, gợi ý đăng nhập |
| 400 | 2003 | `PHONE_ALREADY_EXISTS` | Bước 1: số điện thoại đã dùng | Hiện lỗi ở ô số điện thoại |
| 400 | 1012 | `INVALID_OTP` | Mã sai; `data.remainingAttempts` | Hiện `message`, cho nhập lại |
| 400 | 1013 | `OTP_EXPIRED` | Bước 2: không còn mã chờ (hết 10 phút / đã dùng) | Quay lại form đăng ký |
| 400 | 1014 | `OTP_TOO_MANY_ATTEMPTS` | Sai quá 5 lần: lượt đăng ký bị hủy | Quay lại form đăng ký |
| 429 | 1015 | `OTP_RESEND_TOO_SOON` | Gửi lại / đăng ký lại chưa đủ 60 giây; `data.retryAfterSeconds` | Đếm ngược theo `retryAfterSeconds` |
| 429 | 1016 | `OTP_SEND_LIMIT_REACHED` | Quá 5 mã / giờ cho email; `data.retryAfterSeconds` | Hiện `message`, khóa nút gửi lại |
| 400 | 1017 | `REGISTRATION_EXPIRED` | Gửi lại mã khi không còn lượt đăng ký chờ | Quay lại form đăng ký |

## 4. Gợi ý giao diện (Flutter)

- Sau bước 1, chuyển sang màn nhập mã, hiện email đã gửi tới; giữ dữ liệu form để "Sửa thông tin" quay lại không
  phải gõ lại.
- Ô mã: `keyboardType: TextInputType.number`, `autofillHints: [AutofillHints.oneTimeCode]`, cho dán 6 số, tự gửi khi
  đủ 6 số. Nút "Gửi lại mã" đếm ngược `resendAfterSeconds`.
- Có thể dùng chung widget nhập mã với màn quên mật khẩu.
- Không log mã OTP.
