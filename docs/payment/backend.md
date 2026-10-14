# Google Play Billing — backend

Phần Google Play của thiết kế thanh toán ([README.md](README.md)) đã được hiện thực. Apple IAP chưa làm.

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
  "environment": "PRODUCTION"
}
```

- Gọi cho mọi `PurchaseDetails` ở trạng thái `purchased` **và** `restored`. Gọi lặp lại với cùng token là an toàn.
- **Chỉ gọi `completePurchase` khi API trả thành công.** Backend tự acknowledge với Google; nếu acknowledge lỗi, backend tự thử lại sau.
- `entitled` cho biết người dùng có gói ngay lúc này. `state = PENDING` (thanh toán chờ, ví dụ trả tiền mặt) thì hiển thị "Đang chờ thanh toán"; backend tự kích hoạt khi Google báo đã trả.
- Sau khi thành công, tải lại các màn hình phụ thuộc gói (ví dụ `/me/ai-usage`).

| Lỗi | HTTP | Ý nghĩa | App làm gì |
|---|---|---|---|
| `IAP_INVALID_PURCHASE` (7004) | 400 | Token không tồn tại, sai app, sai sản phẩm, hoặc là giao dịch test của tài khoản license tester (production không nhận) | Báo lỗi, **không** `completePurchase`: giao dịch không được acknowledge thì Google tự hoàn tiền sau 3 ngày |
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

## 4. Cấu hình và deploy

Xem [setup.md](setup.md).

## 5. Mobile

Xem [mobile.md](mobile.md).
