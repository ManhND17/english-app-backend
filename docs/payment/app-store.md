# App Store (iOS) — backend, cấu hình và luồng cho mobile

Bán gói PREMIUM và PRO_MAX trong app iOS bằng gói đăng ký tự gia hạn (auto-renewable subscription) của App Store, dùng StoreKit 2. Backend dùng chung bảng `store_subscriptions` và `user_subscriptions` với Google Play (`store = APPLE`).

## 1. Sản phẩm

| Gói | `subscription_plans.apple_product_id` |
|---|---|
| PREMIUM | `premium` |
| PRO_MAX | `pro_max` |

Migration `V159` đặt mã App Store bằng mã Google Play; admin đổi được qua trường `appleProductId` của API sửa gói. Hai sản phẩm phải nằm trong **cùng một subscription group** trên App Store Connect để Apple xử lý nâng/hạ gói. Giá đặt trên App Store Connect, không lấy từ `subscription_plans.price`.

## 2. API

| Method | Path | Quyền | Mô tả |
|---|---|---|---|
| GET | `/api/v1/iap/apple/products` | Đăng nhập | Danh sách sản phẩm, `bundleId`, `appAccountToken` của người dùng |
| POST | `/api/v1/iap/apple/verify` | Đăng nhập | Xác minh giao dịch đã ký, kích hoạt gói |
| POST | `/api/v1/iap/apple/notifications` | Công khai (chỉ Apple) | Nhận App Store Server Notifications V2 |

### Request `POST /verify`

| Trường | Kiểu | Ràng buộc | Giải thích |
|---|---|---|---|
| `productId` | string | bắt buộc, ≤ 100 | Mã sản phẩm vừa mua |
| `signedTransaction` | string | bắt buộc, ≤ 20000 | `Transaction.jwsRepresentation` (StoreKit 2) |

Response giống Google Play (`StoreSubscriptionResponse`): `plan`, `store = APPLE`, `productId`, `state`, `entitled`, `expiresAt`, `autoRenewing`, `environment`. Gọi lặp lại với cùng giao dịch là an toàn.

### Quy tắc xử lý

| Quy tắc | Chi tiết |
|---|---|
| Chữ ký | JWS phải ký bằng ES256, chuỗi `x5c` gồm leaf, intermediate, root; root khớp chứng chỉ Apple đã cấu hình, leaf và intermediate có extension đánh dấu của Apple; chuỗi hợp lệ tại thời điểm `signedDate` |
| Đúng app | `bundleId` khớp cấu hình; `type` là `Auto-Renewable Subscription`; `productId` khớp request |
| Môi trường | `Production` luôn nhận; `Sandbox` chỉ khi `APP_STORE_ALLOW_SANDBOX=true`; `Xcode`, `LocalTesting` luôn từ chối |
| Chủ giao dịch | `appAccountToken` phải bằng token của người gọi (lấy từ `/products`); thiếu token chỉ chấp nhận ở Sandbox |
| Một giao dịch, một tài khoản | `originalTransactionId` đã gắn với tài khoản khác → `IAP_PURCHASE_OWNED_BY_ANOTHER_ACCOUNT` |
| Khôi phục giao dịch cũ | Giao dịch có hạn sớm hơn bản đã lưu không ghi đè trạng thái mới hơn |
| Nâng/hạ gói | Cùng `originalTransactionId`, đổi `productId`; ghi đơn `UPGRADE`/`DOWNGRADE` theo giá |

### Trạng thái từ thông báo

| `data.status` / loại thông báo | `store_subscriptions.state` | Có quyền lợi |
|---|---|---|
| 1 (active), tự gia hạn bật | `ACTIVE` | Có |
| 1, tự gia hạn tắt | `CANCELED` | Có, đến `expires_at` |
| 4 (grace period) | `IN_GRACE_PERIOD`, `expires_at` = hết grace | Có |
| 3 (billing retry) | `ON_HOLD` | Không |
| 2 (expired) | `EXPIRED` | Không |
| 5, `REFUND`, `REVOKE`, hoặc có `revocationDate` | `REVOKED` (đơn gần nhất đánh dấu hoàn tiền) | Không |

Thông báo trùng `notificationUUID` bị bỏ qua. Thông báo cho giao dịch app chưa gọi `/verify` được ghi nhận và bỏ qua: gói chỉ gắn với tài khoản qua `/verify`. Payload giả (sai chữ ký) trả 400.

### Mã lỗi

| Mã | HTTP | Khi nào |
|---|---|---|
| `IAP_STORE_UNAVAILABLE` (7006) | 503 | `APP_STORE_ENABLED=false` |
| `IAP_INVALID_PURCHASE` (7004) | 400 | Sai chữ ký, sai app, sai sản phẩm, sai môi trường, thiếu `appAccountToken` |
| `IAP_PURCHASE_OWNED_BY_ANOTHER_ACCOUNT` (7005) | 409 | Giao dịch của tài khoản khác |
| `PLAN_NOT_FOUND` | 404 | `productId` chưa gắn với gói nào |

### Thay đổi trên API admin

| API | Thay đổi |
|---|---|
| Sửa gói cước | Thêm trường tùy chọn `appleProductId` (bỏ trống = không bán trên App Store) |
| Danh sách gói của học viên | `source` có thêm giá trị `APPLE`; admin không kết thúc được gói mua qua App Store (`SUBSCRIPTION_MANAGED_BY_STORE`) |

## 3. Cấu hình

### App Store Connect (người có tài khoản Apple Developer)

1. Ký **Paid Apps Agreement**, khai báo thuế và ngân hàng.
2. Tạo app với bundle id thật (không dùng `com.example.*`).
3. Tạo một subscription group, thêm hai sản phẩm `premium` và `pro_max`, đặt giá.
4. App Information → **App Store Server Notifications**: Version 2, URL production và sandbox là `https://<backend>/api/v1/iap/apple/notifications`.
5. Ghi lại **Apple ID** của app (số) cho `APP_STORE_APP_APPLE_ID`.
6. Tạo tài khoản Sandbox tester để thử.

### Biến môi trường backend

| Biến | Bắt buộc | Giải thích |
|---|---|---|
| `APP_STORE_ENABLED` | Có | `true` để bật |
| `APP_STORE_BUNDLE_ID` | Có | Bundle id của app iOS |
| `APP_STORE_ROOT_CERTIFICATES` hoặc `APP_STORE_ROOT_CERTIFICATE_PATHS` | Có | **Apple Root CA - G3** tải từ https://www.apple.com/certificateauthority/ (PEM, base64 DER, hoặc đường dẫn file `.cer`). Thiếu thì backend không khởi động khi đã bật |
| `APP_STORE_ACCOUNT_TOKEN_SALT` | Nên có | Chuỗi bí mật ngẫu nhiên; **không đổi** sau khi đã bán, vì đổi thì token cũ không còn khớp |
| `APP_STORE_APP_APPLE_ID` | Nên có | Kiểm tra thông báo production đúng app |
| `APP_STORE_ALLOW_SANDBOX` | Không | `true` khi thử bằng TestFlight/Sandbox; production để `false` |

## 4. Luồng cho mobile (iOS)

1. Gọi `GET /iap/apple/products`; tải giá từ App Store bằng các `productId`.
2. Khi mua, truyền `appAccountToken` (trong `in_app_purchase`: `applicationUserName`).
3. Mỗi giao dịch `purchased`/`restored`: gửi `POST /iap/apple/verify` với `productId` và `serverVerificationData` (JWS của StoreKit 2). Chỉ `completePurchase`/`finishTransaction` khi API trả thành công; lỗi mạng thì giữ giao dịch để gửi lại.
4. Lấy gói hiện tại qua `GET /me/ai-usage` như Android.
5. App Review yêu cầu: nút **Khôi phục giao dịch**, liên kết quản lý gói, Điều khoản sử dụng và Chính sách quyền riêng tư trên màn mua; không dẫn ra web hay VNPay để mua.

## 5. Còn mở

| Việc | Ghi chú |
|---|---|
| Đối soát định kỳ | Chưa có job như Google Play. Apple gửi lại thông báo lỗi trong 3 ngày; nếu cần, thêm job gọi App Store Server API (`Get All Subscription Statuses`) với khóa `.p8` |
| Kiểm tra thu hồi chứng chỉ (OCSP) | Chưa bật; chuỗi được kiểm tra offline tại thời điểm ký, giống chế độ offline của thư viện Apple |
| Mobile iOS | Chưa làm: `AppleBillingStore` trong app Flutter |
