# Google Play Billing — luồng và API cho mobile (Android)

Bán gói PREMIUM và PRO_MAX trong app Android qua Google Play (production, tiền thật). Có gói hay không luôn do backend quyết định sau khi hỏi Google; app không tự bật quyền lợi.

## 1. Luồng

```mermaid
sequenceDiagram
    actor U as Người dùng
    participant App as Flutter (in_app_purchase)
    participant GP as Google Play
    participant BE as Backend

    Note over App: Sau đăng nhập: lắng nghe purchaseStream, gọi restorePurchases()

    App->>BE: (1) GET /api/v1/iap/google/products
    BE-->>App: productId[], obfuscatedAccountId
    App->>GP: queryProductDetails(productId[])
    GP-->>App: giá, offer
    U->>App: Bấm mua
    App->>GP: buyNonConsumable(applicationUserName = obfuscatedAccountId)
    GP-->>U: Màn hình thanh toán Google
    GP-->>App: purchaseStream: purchased (purchaseToken)

    App->>BE: (2) POST /api/v1/iap/google/verify {productId, purchaseToken}
    BE->>GP: Kiểm tra giao dịch, acknowledge
    BE-->>App: plan, state, entitled
    alt entitled = true
        App->>GP: completePurchase()
        App->>BE: (3) GET /api/v1/me/ai-usage (tải lại gói hiện tại)
    else lỗi 7006 / mất mạng
        Note over App: Không completePurchase. Lần mở app sau, restorePurchases() trả lại giao dịch → gọi (2) lại
    end

    Note over GP,BE: Gia hạn, hủy, hoàn tiền: Google báo thẳng cho backend, app không cần làm gì
```

## 2. API

Base URL: URL backend. Mọi API của app đều cần header:

| Header | Giá trị |
|---|---|
| `Authorization` | `Bearer <accessToken>` (JWT đăng nhập) |
| `Content-Type` | `application/json` (với POST) |

Response thành công có dạng `{ "success": true, "message": "Thành công", "data": { … }, "timestamp": "…" }`. Bảng dưới chỉ mô tả phần `data`.

### (1) Lấy sản phẩm — `GET /api/v1/iap/google/products`

Gọi khi mở màn hình gói. Không có body.

```json
{
  "packageName": "com.nexlingo.app",
  "obfuscatedAccountId": "9f2c4e…",
  "products": [
    { "planId": 2, "plan": "PREMIUM", "productId": "premium", "durationDays": 30, "description": "…" },
    { "planId": 3, "plan": "PRO_MAX", "productId": "pro_max", "durationDays": 30, "description": "…" }
  ]
}
```

| Trường | Là gì | Dùng thế nào |
|---|---|---|
| `productId` | Mã subscription trên Play Console | Truyền vào `queryProductDetails`. Giá hiển thị lấy từ Google (`ProductDetails.price`), không lấy từ backend |
| `obfuscatedAccountId` | Mã ẩn danh của tài khoản NexLingo (64 ký tự hex), cố định theo tài khoản | Truyền vào `PurchaseParam.applicationUserName` khi mua. Backend dùng nó để chặn việc lấy giao dịch của tài khoản khác |
| `packageName` | applicationId của app | Ghép link quản lý gói (mục 3) |

### (2) Xác minh giao dịch — `POST /api/v1/iap/google/verify`

Gọi cho mỗi `PurchaseDetails` có status `purchased` hoặc `restored`. Gọi lặp lại với cùng token là an toàn.

```json
{
  "productId": "pro_max",
  "purchaseToken": "<PurchaseDetails.verificationData.serverVerificationData>"
}
```

| Trường body | Là gì |
|---|---|
| `productId` | `PurchaseDetails.productID` |
| `purchaseToken` | Mã giao dịch Google trả cho app; trên Android chính là `serverVerificationData` |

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

| Trường | Là gì |
|---|---|
| `entitled` | **Trường app cần đọc.** `true` = người dùng đang có gói |
| `plan` | Gói được kích hoạt: `PREMIUM` hoặc `PRO_MAX` |
| `state` | Trạng thái trên Google: `ACTIVE`, `PENDING` (chờ thanh toán), `IN_GRACE_PERIOD` (lỗi thẻ, vẫn có gói), `CANCELED` (đã tắt gia hạn, vẫn có gói tới `expiresAt`), `ON_HOLD`, `EXPIRED`, `REVOKED`, `REPLACED` |
| `expiresAt` | Hết hạn kỳ hiện tại (giờ Việt Nam) |
| `autoRenewing` | Còn tự gia hạn không |

Khi lỗi, response có HTTP status khác 2xx và body `{ "status": 409, "code": 7005, "message": "…" }`:

| `code` | HTTP | Nghĩa | App làm |
|---|---|---|---|
| 7004 `IAP_INVALID_PURCHASE` | 400 | Giao dịch không hợp lệ (sai app, sai sản phẩm, giao dịch test) | Báo lỗi, **không** `completePurchase` (Google tự hoàn tiền sau 3 ngày) |
| 7005 `IAP_PURCHASE_OWNED_BY_ANOTHER_ACCOUNT` | 409 | Giao dịch thuộc tài khoản NexLingo khác | Báo "gói thuộc tài khoản khác", **không** `completePurchase` |
| 7006 `IAP_STORE_UNAVAILABLE` | 503 | Backend chưa hỏi được Google | **Không** `completePurchase`; thử lại sau |
| 7001 `PLAN_NOT_FOUND` | 404 | `productId` chưa cấu hình ở backend | Lỗi cấu hình, báo backend |

Quy tắc gọi `completePurchase`: **chỉ khi verify thành công.** Riêng `state = PENDING` thì chưa gọi; khi người dùng trả tiền xong, Google gửi lại giao dịch qua `purchaseStream`.

### (3) Gói hiện tại — `GET /api/v1/me/ai-usage`

Đã có sẵn. Trường `data.plan` (`BASIC` / `PREMIUM` / `PRO_MAX`) cho biết gói đang dùng, bất kể mua qua kênh nào.

- `PRO_MAX`: ẩn nút mua.
- `PREMIUM`: chỉ hiện nâng cấp PRO_MAX. Nếu PREMIUM được mua qua Google Play, nâng cấp bằng `GooglePlayPurchaseParam` có `changeSubscriptionParam` (giao dịch PREMIUM cũ lấy từ `restorePurchases()`), để Google không thu tiền hai gói. Sau đó vẫn gọi (2) như thường.

## 3. Việc khác phía app

| Việc | Cách làm |
|---|---|
| Khôi phục giao dịch | Nút "Khôi phục" → `restorePurchases()`; các giao dịch trả về đi qua (2) |
| Quản lý / hủy gói | Mở `https://play.google.com/store/account/subscriptions?sku=<productId>&package=<packageName>` |
| Sau khi có PRO_MAX | Hiển thị khóa học và giáo viên qua `GET /api/v1/student/course-placement` (đang thiết kế, xem `docs/course/course_plan_tiers.md`) |
| VNPay | Không hiển thị VNPay hay link mua trên web trong app Android |
| Test | Cài app từ Google Play, mua bằng tài khoản Google thật, tiền thật. Tài khoản trong *License testing* bị backend từ chối (7004). Hoàn tiền đơn thử trong Play Console → *Order management* |
