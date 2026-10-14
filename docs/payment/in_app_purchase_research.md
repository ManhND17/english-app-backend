# Thanh toán trong app: Google Play Billing và Apple In-App Purchase

Nghiên cứu và thiết kế tích hợp mua gói Premium trong app mobile (Flutter) qua Google Play Billing (Android) và Apple In-App Purchase (iOS), thay cho VNPay trong app.

Tra cứu ngày 12/10/2026 từ tài liệu chính thức của Google và Apple (nguồn ở cuối). Những chỗ ghi **⚠ cần kiểm chứng** là chưa đọc được trang gốc, phải xác nhận lại trước khi làm.

---

## 1. Vì sao không dùng VNPay trong app

| | Google Play | Apple App Store |
|---|---|---|
| Quy định | Bán **nội dung số / gói đăng ký** trong app phân phối qua Play **bắt buộc** dùng Google Play Billing. Trang chính sách liệt kê rõ "Subscription services (such as … **education** …)" | Guideline 3.1.1: mở khoá tính năng hoặc nội dung (gói đăng ký, nội dung premium) **bắt buộc** dùng In-App Purchase |
| Gói Premium của app (AI không giới hạn, kịch bản tự tạo…) | Thuộc diện bắt buộc | Thuộc diện bắt buộc |
| Hậu quả nếu dùng VNPay trong app | App bị từ chối hoặc gỡ khỏi Play | App bị từ chối khi review |
| Trường hợp được miễn có liên quan | Lớp học trực tiếp **1 kèm 1** không xem lại được; app chỉ để dùng nội dung đã mua ở nơi khác (không có nút mua) | 3.1.3(b) Multiplatform: được dùng nội dung **đã mua ở web**, miễn là app cũng bán qua IAP. 3.1.3(c): bán trực tiếp cho **trường/tổ chức** cho học viên của họ. 3.1.3(d): dạy kèm **1–1 trực tiếp** |
| Thanh toán ngoài store (alternative billing) | Chỉ có ở Ấn Độ, Hàn Quốc, EEA, Mỹ. **Không thấy Việt Nam** trong danh sách | Chỉ storefront Mỹ được đặt link/nút mua ngoài. Các nước khác **cấm** nút, link hay lời kêu gọi mua bằng cách khác |

**Kết luận:**
1. **Trong app mobile:** gói Premium chỉ được bán qua Google Play Billing và Apple IAP. Bỏ màn hình VNPay khỏi app.
2. **Trên web** (trang người dùng / admin): **được giữ VNPay**. Ai đã mua Premium trên web thì vẫn dùng được Premium trong app (Apple 3.1.3(b), Google "consumption-only"). Điều kiện: app **không** có nút, link hay lời nhắc "mua rẻ hơn trên web".
3. **Lớp học của giáo viên (Module 4):** nếu bán cho trường hoặc trung tâm theo hợp đồng thì không thuộc diện bắt buộc dùng IAP (Apple 3.1.3(c)). Học viên cá nhân tự mua thì vẫn phải dùng IAP.

---

## 2. Phí và điều kiện

| Khoản | Google Play | Apple |
|---|---|---|
| Phí tài khoản nhà phát triển | 25 USD, trả một lần | 99 USD/năm |
| Phí trên gói đăng ký tự gia hạn | **15%** (mọi mức doanh thu, các thị trường còn lại ngoài AU/EEA/JP/UK/US) | Small Business Program: **15%** nếu doanh thu dưới 1 triệu USD/năm, phải đăng ký tham gia. Mức chuẩn: 30% năm đầu, 15% từ năm thứ 2 (⚠ cần kiểm chứng trên trang Apple) |
| Nhận tiền về Việt Nam | Tài khoản thanh toán Google Payments, ngân hàng Việt Nam | Ký Paid Applications Agreement trên App Store Connect, khai thuế và tài khoản ngân hàng |
| Giá bán | Đặt giá theo VND trong Play Console | Chọn bậc giá (price point) theo VND trên App Store Connect |

**Việc cần làm sớm, vì có thể mất vài ngày đến vài tuần:**
- tạo tài khoản nhà phát triển;
- ký thoả thuận thanh toán (Apple: Paid Apps Agreement);
- đăng ký Apple Small Business Program;
- khai tài khoản ngân hàng.

---

## 3. Kiến trúc tổng thể

```
 Flutter app ── in_app_purchase ──► Google Play / App Store (người dùng trả tiền)
      │ purchaseToken (Android) / transactionId (iOS)
      ▼
 Backend  POST /api/v1/iap/{google|apple}/verify
      │ 1. hỏi lại store: giao dịch có thật, của app này, của user này, còn hạn tới khi nào
      │ 2. ghi store_subscriptions + cập nhật user_subscriptions (ACTIVE, end_date = ngày hết hạn trên store)
      │ 3. Google: acknowledge trong 3 ngày
      ▼
 App gọi completePurchase(), tải lại /me/ai-usage để thấy Premium

 Gia hạn / huỷ / hoàn tiền (không qua app):
 Google ── RTDN qua Cloud Pub/Sub (push) ──► POST /api/v1/iap/google/notifications
 Apple  ── App Store Server Notifications V2 ──► POST /api/v1/iap/apple/notifications
      └► backend hỏi lại store trạng thái mới nhất → cập nhật end_date / status
```

**Nguyên tắc:**
- **Không tin dữ liệu app gửi lên.** App chỉ gửi mã giao dịch; mọi trạng thái (còn hạn, bị hoàn tiền) đều do backend hỏi trực tiếp Google/Apple.
- **Giữ nguyên cơ chế kiểm tra Premium:** hệ thống hiện xét Premium bằng `user_subscriptions` (`ACTIVE` và `end_date` còn hạn), qua `AiPlanLimits`. IAP chỉ cần ghi đúng `end_date` theo store, nên giới hạn AI, kịch bản tự tạo… không phải sửa.
- **Premium gắn với tài khoản**, không gắn với thiết bị: mua trên iPhone thì đăng nhập Android vẫn là Premium.
- **Gắn giao dịch với người dùng ngay lúc mua:**
  - Google: truyền `obfuscatedAccountId`;
  - Apple: truyền `appAccountToken` (UUID).

  Backend kiểm tra giá trị này khớp với người đang đăng nhập, để chặn việc dùng lại mã giao dịch của người khác.

---

## 4. Cấu hình sản phẩm trên store

| | Google Play Console | App Store Connect |
|---|---|---|
| Loại sản phẩm | Subscription `premium` với base plan `monthly` (tự gia hạn 1 tháng) | Subscription Group "Premium", sản phẩm `premium.monthly` (auto-renewable, 1 tháng) |
| Mã sản phẩm dùng trong code | `premium` + base plan `monthly` | `premium.monthly` |
| Grace period (gia hạn lỗi thẻ) | Bật, 7 ngày | Bật Billing Grace Period |
| Thông báo server | Real-time developer notifications: tạo Pub/Sub topic, cấp quyền publish cho `google-play-developer-notifications@system.gserviceaccount.com`, tạo push subscription trỏ về backend | App Store Server Notifications **V2**: URL production và sandbox trỏ về backend |
| Khoá cho backend | Service account trên Google Cloud, cấp quyền "View financial data, manage orders and subscriptions" trong Play Console, tải file JSON key | In-App Purchase key (`.p8`), Key ID, Issuer ID, Bundle ID |
| Tài khoản test | License testers (thời gian gia hạn rút ngắn, không trừ tiền) | Sandbox testers |

Liên kết với dữ liệu hiện có: thêm 2 cột vào `subscription_plans`, là `google_product_id` và `apple_product_id`, để biết sản phẩm nào trên store tương ứng gói nào.

---

## 5. Thiết kế backend

### 5.1 Dữ liệu – migration `V78__store_subscriptions.sql`

> Số migration lấy số trống tiếp theo khi làm; F7 trong Module 5 cũng đang dự kiến dùng V78, phải thống nhất trước.

```sql
ALTER TABLE subscription_plans
    ADD COLUMN google_product_id VARCHAR(100),
    ADD COLUMN apple_product_id  VARCHAR(100);

CREATE TABLE store_subscriptions (
    id                      BIGSERIAL PRIMARY KEY,
    user_id                 BIGINT       NOT NULL REFERENCES users(id),
    plan_id                 BIGINT       NOT NULL REFERENCES subscription_plans(id),
    user_subscription_id    BIGINT       REFERENCES user_subscriptions(id),
    store                   VARCHAR(10)  NOT NULL,          -- GOOGLE | APPLE
    product_id              VARCHAR(100) NOT NULL,
    -- Google: purchaseToken (đổi khi nâng/hạ gói, cũ nằm ở linkedPurchaseToken)
    -- Apple: originalTransactionId (giữ nguyên qua các lần gia hạn)
    store_reference         VARCHAR(500) NOT NULL,
    latest_order_id         VARCHAR(100),                   -- Google orderId / Apple transactionId mới nhất
    state                   VARCHAR(30)  NOT NULL,          -- ACTIVE, IN_GRACE_PERIOD, ON_HOLD, CANCELED, EXPIRED, REVOKED, PENDING
    auto_renewing           BOOLEAN      NOT NULL DEFAULT TRUE,
    expires_at              TIMESTAMP    NOT NULL,
    environment             VARCHAR(10)  NOT NULL,          -- PRODUCTION | SANDBOX
    acknowledged            BOOLEAN      NOT NULL DEFAULT FALSE,
    raw_payload             JSONB,                          -- phản hồi gần nhất của store, để tra soát
    created_at              TIMESTAMP    NOT NULL,
    updated_at              TIMESTAMP    NOT NULL,
    CONSTRAINT uk_store_subscription UNIQUE (store, store_reference)
);
CREATE INDEX idx_store_subscription_user ON store_subscriptions (user_id);

CREATE TABLE store_notifications (            -- chống xử lý trùng thông báo
    id           BIGSERIAL PRIMARY KEY,
    store        VARCHAR(10)  NOT NULL,
    message_id   VARCHAR(200) NOT NULL,       -- Google Pub/Sub messageId / Apple notificationUUID
    received_at  TIMESTAMP    NOT NULL,
    CONSTRAINT uk_store_notification UNIQUE (store, message_id)
);
```

- `UNIQUE (store, store_reference)` đảm bảo một giao dịch trên store chỉ gắn với **một** tài khoản.
- Truy cập qua entity và repository JPA, theo quy ước dự án.

### 5.2 API

| Method | Đường dẫn | Ai gọi | Việc làm |
|---|---|---|---|
| `GET` | `/api/v1/iap/products` | App | Danh sách mã sản phẩm theo store (`google_product_id`, `apple_product_id`) để app tải giá từ store |
| `POST` | `/api/v1/iap/google/verify` | App, sau khi mua | Body `{ "productId", "purchaseToken" }`. Kiểm tra với Google, kích hoạt Premium, acknowledge |
| `POST` | `/api/v1/iap/apple/verify` | App, sau khi mua | Body `{ "transactionId" }`. Kiểm tra với Apple, kích hoạt Premium |
| `POST` | `/api/v1/iap/restore` | App, nút "Khôi phục giao dịch" | Body gồm danh sách giao dịch store đang có trên máy; chạy lại bước verify cho từng cái |
| `POST` | `/api/v1/iap/google/notifications` | Google Pub/Sub | Nhận RTDN, không cần JWT người dùng; xác thực bằng OIDC token của Pub/Sub |
| `POST` | `/api/v1/iap/apple/notifications` | Apple | Nhận `signedPayload` (JWS), xác thực chữ ký theo chuỗi chứng chỉ Apple |

Response của `verify` và `restore`:

```json
{
  "success": true,
  "data": {
    "plan": "PREMIUM",
    "store": "GOOGLE",
    "state": "ACTIVE",
    "expiresAt": "2026-11-12T10:00:00",
    "autoRenewing": true
  }
}
```

Lỗi mới:

| Mã | Khi nào |
|---|---|
| `IAP_INVALID_PURCHASE` | Store báo giao dịch không tồn tại, sai app, hoặc đã hết hạn/hoàn tiền |
| `IAP_PURCHASE_OWNED_BY_ANOTHER_ACCOUNT` | Giao dịch đã gắn với tài khoản khác, hoặc `obfuscatedAccountId`/`appAccountToken` không khớp |
| `IAP_STORE_UNAVAILABLE` | Không gọi được Google/Apple; app thử lại sau, không mất giao dịch vì store vẫn giữ |

### 5.3 Google: kiểm tra giao dịch

1. Gọi `GET https://androidpublisher.googleapis.com/androidpublisher/v3/applications/{packageName}/purchases/subscriptionsv2/tokens/{purchaseToken}`, xác thực bằng service account (thư viện `google-api-services-androidpublisher`).
2. Kiểm tra:
   - `lineItems[0].productId` khớp gói;
   - `externalAccountIdentifiers.obfuscatedExternalAccountId` = mã băm id người dùng hiện tại;
   - `subscriptionState`: `ACTIVE` hoặc `IN_GRACE_PERIOD` thì có Premium; `PENDING` thì chưa cấp, chờ thông báo.
3. `expires_at = lineItems[0].expiryTime`. Có `linkedPurchaseToken` (nâng/hạ gói, mua lại) thì đánh dấu bản ghi của token cũ là đã thay thế.
4. Nếu `acknowledgementState = ACKNOWLEDGEMENT_STATE_PENDING`: gọi `purchases.subscriptions.acknowledge`. **Phải acknowledge trong 3 ngày**, nếu không Google tự hoàn tiền và thu hồi. Chỉ lần mua đầu cần acknowledge, các lần gia hạn thì không.
5. `testPurchase` có mặt thì `environment = SANDBOX`. Production chỉ tính Premium cho giao dịch thật, trừ tài khoản test nội bộ.

**RTDN:**
- Pub/Sub push gửi `message.data` dạng base64. Giải mã ra `subscriptionNotification` gồm `notificationType` và `purchaseToken`.
- Thông báo **chỉ báo là có thay đổi**: backend luôn gọi lại `subscriptionsv2.get` rồi cập nhật theo kết quả.
- Chống trùng bằng `messageId`.
- Các loại cần xử lý:

  | Mã | Loại | Việc làm |
  |---|---|---|
  | 4 | `SUBSCRIPTION_PURCHASED` | Phòng khi app chưa kịp gọi `verify` |
  | 2 | `SUBSCRIPTION_RENEWED` | Gia hạn |
  | 1 | `SUBSCRIPTION_RECOVERED` | Hồi phục sau lỗi thẻ |
  | 6 | `SUBSCRIPTION_IN_GRACE_PERIOD` | Lỗi thẻ, vẫn giữ quyền |
  | 5 | `SUBSCRIPTION_ON_HOLD` | Mất quyền tạm thời |
  | 3 | `SUBSCRIPTION_CANCELED` | Tắt tự gia hạn, vẫn dùng tới hết hạn |
  | 12 | `SUBSCRIPTION_REVOKED` | Mất quyền ngay |
  | 13 | `SUBSCRIPTION_EXPIRED` | Hết hạn |
  | 20 | `SUBSCRIPTION_PENDING_PURCHASE_CANCELED` | Huỷ giao dịch đang chờ |

  Ngoài ra có `voidedPurchaseNotification` (hoàn tiền / chargeback): thu hồi Premium.

### 5.4 Apple: kiểm tra giao dịch

1. Dùng **App Store Server Library for Java** (`apple/app-store-server-library-java`). Thư viện tự tạo JWT ES256 từ khoá `.p8` và kiểm tra chữ ký JWS.
2. Gọi **Get Transaction Info** (`GET /inApps/v1/transactions/{transactionId}`). Production: `api.storekit.itunes.apple.com`; sandbox: `api.storekit-sandbox.itunes.apple.com` (⚠ cần kiểm chứng đường dẫn trên trang Apple). Production trả "không tìm thấy" thì thử sandbox, vì bản TestFlight và review của Apple dùng sandbox.
3. Giải mã `signedTransactionInfo` rồi kiểm tra:
   - `bundleId`;
   - `productId`;
   - `appAccountToken` = UUID gắn với người dùng hiện tại;
   - `revocationDate` trống;
   - `expiresDate` còn hạn.

   `store_reference = originalTransactionId`, `expires_at = expiresDate`.
4. Không cần acknowledge. App gọi `completePurchase` sau khi backend trả thành công.

**App Store Server Notifications V2:**
- Body là `signedPayload` (JWS). Thư viện kiểm tra chữ ký rồi giải mã ra `notificationType`, `subtype`, `signedTransactionInfo`, `signedRenewalInfo`.
- Chống trùng bằng `notificationUUID`.
- Các loại cần xử lý (⚠ cần kiểm chứng danh sách trên trang Apple):

  | Loại | Việc làm |
  |---|---|
  | `SUBSCRIBED`, `DID_RENEW` | Gia hạn `expires_at` |
  | `DID_FAIL_TO_RENEW` (subtype `GRACE_PERIOD`) | Vẫn giữ quyền tới hết grace period |
  | `GRACE_PERIOD_EXPIRED`, `EXPIRED` | Hết quyền |
  | `DID_CHANGE_RENEWAL_STATUS` | Chỉ cập nhật `auto_renewing` |
  | `REFUND`, `REVOKE` | Thu hồi ngay |

- **Lưu ý `appAccountToken`:** diễn đàn Apple có báo token có thể bị thay khi người dùng đổi gói trong cùng group. Vì vậy gắn người dùng theo `originalTransactionId` đã lưu ở lần `verify` đầu, chỉ dùng `appAccountToken` để kiểm tra ở lần đầu.

### 5.5 Đồng bộ với `user_subscriptions`

`StoreSubscriptionSync.apply(storeSubscription)` chạy sau mỗi lần verify hoặc nhận thông báo:

| Trạng thái store | `user_subscriptions` |
|---|---|
| `ACTIVE`, `IN_GRACE_PERIOD`, `CANCELED` nhưng chưa tới hạn | `ACTIVE`, `end_date = expires_at` |
| `ON_HOLD`, `EXPIRED` | `EXPIRED` |
| `REVOKED` (hoàn tiền) | `CANCELLED`, `end_date = now` |

- **Mỗi gói store một dòng `user_subscriptions`**, cập nhật tại chỗ, không tạo dòng mới mỗi kỳ gia hạn. Liên kết qua `store_subscriptions.user_subscription_id`.
- **Bảng `payment_transactions` (VNPay) giữ nguyên** cho web. Thanh toán trên store không ghi vào bảng này, vì tiền do Google/Apple thu.
- **Người dùng đã có Premium từ VNPay mà mua thêm trên store:** cho phép, hai dòng cùng `ACTIVE`; `AiPlanLimits` lấy dòng có `end_date` xa nhất (đã làm như vậy). App nên ẩn nút mua khi còn Premium từ web, để tránh trả tiền hai lần.

### 5.6 Bảo mật và vận hành

- Khoá service account Google (JSON) và khoá Apple (`.p8`) đặt trong biến môi trường hoặc Key Vault trên Azure, giống các secret hiện có. Không commit.
- Endpoint nhận thông báo là public, nhưng **luôn** kiểm tra:
  - Google: OIDC token của Pub/Sub (`aud` = URL endpoint, email = service account cấu hình cho push subscription);
  - Apple: chữ ký JWS theo chuỗi chứng chỉ của Apple.
- **Job đối soát hằng ngày:** với các gói sắp hết hạn trong 2 ngày hoặc đang `IN_GRACE_PERIOD`, hỏi lại store. Phòng trường hợp mất thông báo, vì backend trên Azure có lúc lỗi.
- Ghi log mọi thay đổi trạng thái kèm `store_reference` để tra soát khi người dùng khiếu nại.
- **Xoá tài khoản:** xoá `store_subscriptions`, `store_notifications` liên quan. Gói trên store **không tự huỷ**, nên app phải hướng dẫn người dùng huỷ trong cài đặt store trước khi xoá tài khoản (Apple và Google đều yêu cầu thông tin này).

---

## 6. Thiết kế app Flutter

Dùng plugin chính thức **`in_app_purchase`** (bản 3.3.1). Trên iOS plugin dùng StoreKit 2 mặc định. Theo Google, từ **31/08/2026** app mới và bản cập nhật phải dùng Play Billing Library **từ bản 8** trở lên; khi build cần kiểm tra plugin đang dùng bản nào.

1. Khi mở màn hình Premium:
   - gọi `GET /iap/products` để lấy mã sản phẩm;
   - gọi `InAppPurchase.instance.queryProductDetails(...)` để lấy **giá do store trả về**. Không hard-code giá, vì giá phụ thuộc quốc gia và thuế.
2. Bấm mua thì gọi `buyNonConsumable(PurchaseParam(productDetails, applicationUserName: <mã gắn với user>))`:
   - Android: dùng mã băm id người dùng (SHA-256 của `userId` + salt), plugin truyền vào `obfuscatedAccountId`;
   - iOS: `appAccountToken` phải là UUID. Backend cấp sẵn UUID cố định cho mỗi người dùng qua `GET /iap/products`.

   ⚠ Cần kiểm chứng cách plugin chuyển `applicationUserName` sang hai trường này trên từng nền tảng.
3. Nghe `purchaseStream`:
   - `pending`: hiện "Đang chờ thanh toán";
   - `purchased` / `restored`: gửi `verificationData.serverVerificationData` lên `/iap/{store}/verify` (Android là purchaseToken; iOS lấy transactionId);
   - backend trả thành công thì gọi **`completePurchase`**. Android không hoàn tất trong 3 ngày thì bị hoàn tiền; iOS chưa hoàn tất thì giao dịch được gửi lại mỗi lần mở app.
   - `error` / `canceled`: hiện thông báo, không gọi backend.
4. Nghe `purchaseStream` từ lúc mở app (không chỉ ở màn hình Premium), để xử lý giao dịch hoàn tất khi app đang tắt.
5. **Nút "Khôi phục giao dịch"** (Apple bắt buộc): `InAppPurchase.instance.restorePurchases()`.
6. **Hướng dẫn huỷ gói:**
   - Android: mở `https://play.google.com/store/account/subscriptions?sku=premium&package=<package>`;
   - iOS: mở trang quản lý đăng ký của App Store.

   Đây là trang quản lý của store, không phải link mua ngoài, nên được phép.
7. **Gỡ khỏi app:** màn hình VNPay, và mọi chữ hay link kiểu "mua trên web rẻ hơn".

---

## 7. Các bước thực hiện

| # | Việc | Ai | Ước lượng |
|---|---|---|---|
| 1 | Tài khoản developer, ký thoả thuận thanh toán, ngân hàng, thuế; Apple Small Business Program | Chủ app | 1–2 tuần, làm song song |
| 2 | Tạo sản phẩm Premium trên 2 store, bật grace period; tạo service account + Pub/Sub (Google), khoá `.p8` (Apple); tài khoản test | Chủ app + dev | 1 ngày |
| 3 | Backend: migration, entity, repository; `GoogleStoreClient`, `AppleStoreClient`; API `verify`/`restore`; `StoreSubscriptionSync` | Backend | 3–4 ngày |
| 4 | Backend: 2 endpoint thông báo (xác thực OIDC/JWS, chống trùng), job đối soát | Backend | 2 ngày |
| 5 | Flutter: màn hình Premium, luồng mua, khôi phục, huỷ; bỏ VNPay khỏi app | Mobile | 3 ngày |
| 6 | Test (mục 8) trên license tester và sandbox | Cả nhóm | 2 ngày |
| 7 | Gửi review: ghi chú cho reviewer (tài khoản demo, cách mua thử) | Chủ app | Apple thường 1–3 ngày |

**Tổng cộng khoảng 2 tuần code**, chưa kể thời gian chờ thủ tục tài khoản và review.

---

## 8. Kịch bản test

| Kịch bản | Kết quả mong đợi |
|---|---|
| Mua lần đầu | Premium ngay; Google: giao dịch được acknowledge |
| Tắt mạng sau khi trả tiền, mở lại app | Giao dịch được gửi lại, Premium được cấp |
| Gia hạn tự động (license tester: 1 tháng ≈ 5 phút; sandbox: rút ngắn tương tự) | `expires_at` dời sau mỗi kỳ, nhận đúng thông báo |
| Lỗi thẻ → grace period → thanh toán lại | Giữ Premium trong grace period, hồi phục đúng |
| Huỷ tự gia hạn | Vẫn Premium tới hết hạn, sau đó hết |
| Hoàn tiền | Mất Premium ngay |
| Gửi `purchaseToken` của người khác | `IAP_PURCHASE_OWNED_BY_ANOTHER_ACCOUNT` |
| Mua trên iOS, đăng nhập Android | Vẫn Premium |
| Khôi phục giao dịch trên máy mới | Premium trở lại |
| Thông báo bị gửi lặp | Chỉ xử lý một lần |
| Thông báo giả (sai chữ ký / không có OIDC token) | Bị từ chối |

---

## 9. Câu hỏi cần chốt

| # | Câu hỏi | Đề xuất |
|---|---|---|
| 1 | Bán những gói nào trên store: chỉ tháng, hay thêm năm? | Bắt đầu với gói tháng; thêm gói năm sau khi chạy ổn |
| 2 | Giá trong app có bằng giá VNPay (99.000 đ) không? | Chọn bậc giá store gần 99.000 đ. Phí store 15% nên doanh thu thực thấp hơn web |
| 3 | Có dùng dịch vụ trung gian (RevenueCat…) thay vì tự làm backend không? | Tự làm theo thiết kế trên vì quy mô nhỏ và đã có backend. Trung gian rút ngắn khoảng 1 tuần nhưng thêm phụ thuộc và phí khi doanh thu tăng |
| 4 | Giữ VNPay trên web không? | Giữ, cho người dùng web; app không được nhắc tới |
| 5 | Có bán gói cho trường/trung tâm (Module 4) không? | Nếu có thì ký hợp đồng và thanh toán ngoài app (Apple 3.1.3(c)), cấp quyền qua admin |

---

## Nguồn

- [Google Play – Understanding Google Play's Payments policy](https://support.google.com/googleplay/android-developer/answer/10281818?hl=en)
- [Google Play – Service fees](https://support.google.com/googleplay/android-developer/answer/112622?hl=en)
- [Google Play – US policy update (alternative billing)](https://support.google.com/googleplay/android-developer/answer/15582165?hl=en)
- [Android Developers – Integrate the Google Play Billing Library](https://developer.android.com/google/play/billing/integrate)
- [Android Developers – Real-time developer notifications reference](https://developer.android.com/google/play/billing/rtdn-reference)
- [Google Play Developer API – purchases.subscriptionsv2](https://developers.google.com/android-publisher/api-ref/rest/v3/purchases.subscriptionsv2)
- [Google Play Developer API – purchases.subscriptions.acknowledge](https://developers.google.com/android-publisher/api-ref/rest/v3/purchases.subscriptions/acknowledge)
- [Apple – App Review Guidelines (3.1.1, 3.1.3)](https://developer.apple.com/app-store/review/guidelines/)
- [Apple – App Store Small Business Program](https://developer.apple.com/app-store/small-business-program/)
- [Apple – App Store Server API](https://developer.apple.com/documentation/appstoreserverapi)
- [Apple – App Store Server Notifications: notificationType](https://developer.apple.com/documentation/appstoreservernotifications/notificationtype)
- [pub.dev – in_app_purchase](https://pub.dev/packages/in_app_purchase)
- [Google Play – Accepted payment methods (Vietnam)](https://support.google.com/googleplay/answer/2651410?hl=en&co=GENIE.CountryCode%3DVN)
- [Help Net Security – Google Play changes after Epic settlement (03/2026)](https://www.helpnetsecurity.com/2026/03/05/google-play-store-changes-android-app-distribution/)
- Tham khảo thêm (nguồn thứ cấp): [RevenueCat – Backend architecture for Google Play Billing](https://www.revenuecat.com/guides/google-play-billing/backend-architecture-for-billing), [RevenueCat – StoreKit 2 overview](https://www.revenuecat.com/blog/engineering/storekit-2-overview/), [Apphud – App Store Server API](https://docs.apphud.com/docs/app-store-server-api-storekit-2)
