# Google Play Billing — backend đã làm và hợp đồng cho Flutter

Phần Google Play trong thiết kế `in_app_purchase_research.md` đã được hiện thực. Apple IAP chưa làm.

## 1. Sản phẩm

| Gói | `google_product_id` | Ghi chú |
|---|---|---|
| PREMIUM | `premium` | Subscription, base plan tháng; 500 đ |
| PRO_MAX | `pro_max` | Subscription, base plan tháng; 1.000 đ |

Giá trong `subscription_plans.price` chỉ dùng cho VNPay trên web. Giá bán trên app do Google Play quyết định: phải đặt riêng cho từng base plan trong Play Console, và app luôn hiển thị giá lấy từ Google.

Mã sản phẩm lưu ở cột `subscription_plans.google_product_id` (migration V79). Đổi mã trên Play Console thì cập nhật cột này, không cần sửa code.

## 2. API

Mọi response bọc trong `ApiResponse` (`success`, `message`, `data`).

### `GET /api/v1/iap/google/products` (đăng nhập)

```json
{
  "packageName": "com.nexlingo.app",
  "obfuscatedAccountId": "9f2c…(64 ký tự hex)",
  "products": [
    { "planId": 2, "plan": "PREMIUM", "productId": "premium", "durationDays": 30, "description": "…" },
    { "planId": 3, "plan": "PRO_MAX", "productId": "pro_max", "durationDays": 30, "description": "…" }
  ]
}
```

- Giá **lấy từ Google Play** (`queryProductDetails`), không lấy từ backend.
- `obfuscatedAccountId` cố định theo tài khoản. Truyền vào `PurchaseParam(applicationUserName: …)` khi mua, plugin chuyển thành `obfuscatedAccountId`. Backend dùng nó để chặn việc dùng token của tài khoản khác.

### `POST /api/v1/iap/google/verify` (đăng nhập)

```json
{ "productId": "pro_max", "purchaseToken": "<verificationData.serverVerificationData>" }
```

Response:

```json
{
  "plan": "PRO_MAX",
  "store": "GOOGLE",
  "productId": "pro_max",
  "state": "ACTIVE",
  "entitled": true,
  "expiresAt": "2026-11-14T10:00:00",
  "autoRenewing": true,
  "environment": "SANDBOX"
}
```

- Gọi cho mọi `PurchaseDetails` ở trạng thái `purchased` **và** `restored`. Gọi lặp lại với cùng token là an toàn.
- **Chỉ gọi `completePurchase` khi API trả thành công.** Backend tự acknowledge với Google; nếu acknowledge lỗi, backend tự thử lại sau.
- `entitled` cho biết người dùng có gói ngay lúc này. `state = PENDING` (thanh toán chờ, ví dụ trả tiền mặt) thì hiển thị "Đang chờ thanh toán"; backend tự kích hoạt khi Google báo đã trả.
- Sau khi thành công, tải lại các màn hình phụ thuộc gói (ví dụ `/me/ai-usage`).

| Lỗi | HTTP | Ý nghĩa | App làm gì |
|---|---|---|---|
| `IAP_INVALID_PURCHASE` (7004) | 400 | Token không tồn tại, sai app, sai sản phẩm, hoặc là giao dịch test khi đã tắt nhận test | Báo lỗi, **không** `completePurchase`: giao dịch không được acknowledge thì Google tự hoàn tiền sau 3 ngày |
| `IAP_PURCHASE_OWNED_BY_ANOTHER_ACCOUNT` (7005) | 409 | Token đã gắn với tài khoản khác | Báo "Gói này thuộc tài khoản khác" |
| `IAP_STORE_UNAVAILABLE` (7006) | 503 | Không gọi được Google, hoặc server chưa bật Google Play | **Không** `completePurchase`; thử lại sau (lần mở app tiếp theo) |
| `PLAN_NOT_FOUND` (7001) | 404 | `productId` chưa gắn với gói nào | Lỗi cấu hình, báo admin |

### `POST /api/v1/iap/google/notifications` (chỉ Google Pub/Sub)

Nhận Real-time developer notifications. Không dùng JWT người dùng; xác thực bằng OIDC token của push subscription. Trả `204` khi đã xử lý; trả lỗi (Pub/Sub sẽ gửi lại) khi không gọi được Google.

## 3. Trạng thái và quyền lợi

Trạng thái lưu ở `store_subscriptions.state`; quyền lợi ghi vào `user_subscriptions` (nơi `AiPlanLimits` và các kiểm tra khác đọc).

| `state` | `user_subscriptions` |
|---|---|
| `ACTIVE`, `IN_GRACE_PERIOD`, `CANCELED` (chưa tới hạn) | `ACTIVE`, `end_date` = ngày hết hạn Google trả |
| `PENDING` | `PENDING_PAYMENT` |
| `ON_HOLD`, `PAUSED`, `EXPIRED` | `EXPIRED` |
| `REVOKED` (hoàn tiền), `REPLACED` (đã đổi gói) | `CANCELLED`, kết thúc ngay |

- Mỗi purchase token có một dòng `user_subscriptions`, được cập nhật tại chỗ mỗi kỳ gia hạn.
- Đổi gói PREMIUM ↔ PRO_MAX trên Google Play tạo token mới (`linkedPurchaseToken`). Token cũ chuyển `REPLACED`.
- Tài khoản đã xóa không bao giờ được kích hoạt lại, kể cả khi Google còn gửi thông báo gia hạn.
- Job `StoreSubscriptionReconcileJob` (03:30 hằng ngày) hỏi lại Google về các gói sắp hết hạn trong 48 giờ hoặc chưa acknowledge, phòng mất thông báo.

## 4. Cấu hình server

| Biến môi trường | Ý nghĩa |
|---|---|
| `GOOGLE_PLAY_ENABLED` | `true` để bật. Mặc định `false`: API trả `IAP_STORE_UNAVAILABLE`, job đối soát không chạy |
| `GOOGLE_PLAY_PACKAGE_NAME` | applicationId của app Android |
| `GOOGLE_PLAY_CREDENTIALS` | Nội dung JSON key của service account (hoặc `GOOGLE_PLAY_CREDENTIALS_PATH` trỏ tới file) |
| `GOOGLE_PLAY_ACCOUNT_ID_SALT` | Chuỗi bí mật bất kỳ, **không đổi sau khi đã bán**, vì đổi thì `obfuscatedAccountId` của mọi người dùng thay đổi |
| `GOOGLE_PLAY_ALLOW_TEST_PURCHASES` | Mặc định `true` để license tester mua thử; đặt `false` nếu chỉ tính giao dịch thật |
| `GOOGLE_PLAY_PUBSUB_AUDIENCE` | Audience đặt trên push subscription (thường là URL endpoint) |
| `GOOGLE_PLAY_PUBSUB_SERVICE_ACCOUNT` | Email service account mà push subscription dùng để ký token |
| `GOOGLE_PLAY_PUBSUB_VERIFY_TOKEN` | Mặc định `true`. Chỉ tắt khi test local |

## 5. Các bước cài đặt trên Google

1. Play Console → Monetize → Subscriptions: tạo `premium` và `pro_max`, mỗi cái một base plan tự gia hạn hằng tháng; bật grace period.
2. Google Cloud: tạo service account, tải JSON key. Play Console → Users and permissions: mời email service account, cấp quyền **View financial data** và **Manage orders and subscriptions**.
3. Cloud Pub/Sub:
   - tạo topic, cấp quyền **Pub/Sub Publisher** cho `google-play-developer-notifications@system.gserviceaccount.com`;
   - tạo push subscription trỏ tới `https://<backend>/api/v1/iap/google/notifications`, bật **authentication** với một service account; audience để mặc định (URL endpoint).
4. Play Console → Monetization setup → Real-time developer notifications: nhập tên topic, bấm **Send test notification**. Log backend hiện `RTDN test notification received`.
5. Play Console → License testing: thêm tài khoản test. Giao dịch của họ có `environment = SANDBOX`, kỳ gia hạn rút ngắn còn vài phút.

## 6. Flutter — tóm tắt luồng

1. Lắng nghe `InAppPurchase.instance.purchaseStream` ngay khi app khởi động.
2. Màn hình gói: gọi `GET /iap/google/products` → `queryProductDetails({'premium','pro_max'})` để lấy giá.
3. Mua: `buyNonConsumable(PurchaseParam(productDetails: …, applicationUserName: obfuscatedAccountId))`.
4. `purchased`/`restored` → `POST /iap/google/verify` → thành công thì `completePurchase`.
5. Nút "Khôi phục giao dịch" → `restorePurchases()`, các giao dịch trả về đi qua bước 4.
6. Hủy gói: mở `https://play.google.com/store/account/subscriptions?sku=<productId>&package=<packageName>`.
7. Trong app Android không hiển thị VNPay hay link mua trên web.
