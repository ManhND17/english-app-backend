# Cấu hình Google Play Billing

Các bước cấu hình Google Play, Google Cloud và Azure để chạy Google Play Billing ở production. API và trạng thái gói xem [backend.md](backend.md); phía app xem [mobile.md](mobile.md).

Làm theo thứ tự. Bước 1–4 làm trên Google, mất từ vài giờ tới 1–2 ngày (chờ quyền có hiệu lực, chờ Google duyệt bản phát hành), nên làm sớm. Backend chạy trên Azure Web App `english-app-backend` (`.github/workflows/deploy.yml`). Dưới đây `<BACKEND>` là URL HTTPS công khai của Web App này.

## Bước 1 — Play Console: app và sản phẩm

1. App phải đã có trên Play Console, với package name trùng `GOOGLE_PLAY_PACKAGE_NAME`.
2. **Phát hành bản AAB đã tích hợp Billing** ([mobile.md](mobile.md)) lên track **Production** và chờ Google duyệt. Play Console chỉ cho tạo sản phẩm sau khi đã có bản build chứa quyền `com.android.vending.BILLING`; thư viện Billing tự thêm quyền này.
   - Tài khoản developer **cá nhân** tạo sau 13/11/2023 phải chạy *Closed testing* với ít nhất 12 người tham gia liên tục 14 ngày thì mới được mở Production. Nếu tài khoản thuộc diện này, tính thời gian này vào kế hoạch.
3. **Monetize → Products → Subscriptions:** tạo 2 subscription:
   - Product ID `premium` và `pro_max`. Phải khớp `subscription_plans.google_product_id`, và **không đổi được** sau khi tạo.
   - Mỗi subscription có một base plan *Auto-renewing*, kỳ hạn *Monthly*. Đặt giá VND, bật *Grace period*, rồi **Activate**.
4. **Không** thêm tài khoản dùng để mua vào *Setup → License testing*. Giao dịch của license tester là giao dịch test (không trừ tiền), và backend production từ chối với `IAP_INVALID_PURCHASE`.

## Bước 2 — Google Cloud: service account để backend gọi Google

1. Tạo (hoặc chọn) một Google Cloud project. **APIs & Services → Library:** bật **Google Play Android Developer API**.
2. **IAM & Admin → Service Accounts:** tạo service account, ví dụ `play-billing@<project>.iam.gserviceaccount.com`. Vào **Keys → Add key → JSON** và tải file key về. Không commit file này.
3. **Play Console → Users and permissions → Invite new users:** nhập email service account. Ở mục *App permissions*, chọn app và tick:
   - **View financial data**;
   - **Manage orders and subscriptions**.
4. Quyền có thể mất **tới 24 giờ** mới có hiệu lực. Trong thời gian này, backend gọi Google sẽ nhận 401/403 và trả `IAP_STORE_UNAVAILABLE`.

## Bước 3 — Cloud Pub/Sub: nhận thông báo gia hạn, hủy, hoàn tiền

1. **Pub/Sub → Topics → Create topic**, ví dụ `play-billing-rtdn`. Ở topic vừa tạo, vào **Permissions → Add principal**: `google-play-developer-notifications@system.gserviceaccount.com`, role **Pub/Sub Publisher**.
2. Tạo service account thứ hai cho push, ví dụ `pubsub-push@<project>.iam.gserviceaccount.com`. Không cần role nào.
3. **Subscriptions → Create subscription** cho topic:
   - Delivery type: **Push**;
   - Endpoint URL: `<BACKEND>/api/v1/iap/google/notifications`;
   - Tick **Enable authentication**, chọn service account push ở bước 2. Audience để trống, khi đó audience mặc định chính là Endpoint URL;
   - Retry policy: *Exponential backoff*.
4. Project tạo trước 08/04/2021 thì phải cấp thêm role **Service Account Token Creator** cho Pub/Sub service agent (`service-<project-number>@gcp-sa-pubsub.iam.gserviceaccount.com`). Project mới không cần.
5. **Play Console → Monetize → Monetization setup → Real-time developer notifications:** nhập topic `projects/<project-id>/topics/play-billing-rtdn`, rồi lưu.

## Bước 4 — Azure: biến môi trường cho backend

**Azure Portal → Web App `english-app-backend` → Settings → Environment variables → App settings:** thêm các biến dưới đây, rồi **Apply** (Web App tự khởi động lại).

| Biến | Giá trị |
|---|---|
| `GOOGLE_PLAY_ENABLED` | `true` |
| `GOOGLE_PLAY_PACKAGE_NAME` | applicationId của app, ví dụ `com.nexlingo.app` |
| `GOOGLE_PLAY_CREDENTIALS` | Toàn bộ nội dung file JSON key ở bước 2, **gộp thành một dòng** (xem bên dưới) |
| `GOOGLE_PLAY_ACCOUNT_ID_SALT` | Chuỗi ngẫu nhiên dài, ví dụ tạo bằng `openssl rand -hex 32`. **Không đổi sau khi đã bán**: đổi thì mọi giao dịch cũ bị coi là của tài khoản khác |
| `GOOGLE_PLAY_PUBSUB_AUDIENCE` | `<BACKEND>/api/v1/iap/google/notifications`, **trùng từng ký tự** với Endpoint URL ở bước 3 |
| `GOOGLE_PLAY_PUBSUB_SERVICE_ACCOUNT` | Email service account push ở bước 3 |
| `GOOGLE_PLAY_ALLOW_TEST_PURCHASES` | `false` (mặc định). Chỉ nhận giao dịch thật |
| `GOOGLE_PLAY_PUBSUB_VERIFY_TOKEN` | Không đặt (mặc định `true`). Chỉ đặt `false` khi test local |

Gộp file key thành một dòng (PowerShell):

```powershell
(Get-Content play-billing-key.json -Raw | ConvertFrom-Json | ConvertTo-Json -Compress -Depth 10) | Set-Clipboard
```

Nếu sửa bằng *Advanced edit* (JSON), dùng đúng định dạng `{ "name": …, "value": …, "slotSetting": false }` như file `.env.azure.json` local. File này đã được gitignore.

## Bước 5 — Deploy và kiểm tra

1. Merge code vào nhánh deploy. Workflow build và đẩy lên Azure; Flyway chạy migration V79 khi khởi động.
2. Kiểm tra DB: `SELECT name, price, google_product_id FROM subscription_plans;` phải có 3 gói, trong đó `premium` và `pro_max` có product id.
3. Play Console → Real-time developer notifications → **Send test notification**. Log Azure (*Log stream*) phải có `RTDN test notification received`.
   - Log có `RTDN push token rejected` hoặc `signed by unexpected account`: kiểm tra lại `GOOGLE_PLAY_PUBSUB_AUDIENCE` và `GOOGLE_PLAY_PUBSUB_SERVICE_ACCOUNT`.
   - Không có log nào: kiểm tra Endpoint URL và quyền Publisher của topic.
4. Gọi `GET <BACKEND>/api/v1/iap/google/products` với JWT của một học viên: phải trả 2 sản phẩm và `obfuscatedAccountId`. Nếu trả `IAP_STORE_UNAVAILABLE` thì `GOOGLE_PLAY_ENABLED` chưa phải `true`.
5. Dùng một tài khoản Google **thật** (không phải license tester), cài app từ Google Play và mua `pro_max`. Giao dịch trừ tiền thật:
   - `verify` trả `entitled: true`, `environment: PRODUCTION`;
   - log có `Google Play subscription synced` và không có `Acknowledging … failed`;
   - Play Console → *Order management* có đơn của giao dịch này.
   - Nếu `verify` trả `IAP_STORE_UNAVAILABLE` và log có `Google Play Developer API call failed: 401/403`: quyền service account chưa có hiệu lực (bước 2.4) hoặc sai package name.
6. Trên máy đã mua, hủy gói trong Google Play (Payments & subscriptions). Gói phải chuyển `CANCELED` và vẫn có quyền tới `expiresAt`.
7. Hoàn tiền đơn thử: Play Console → *Order management* → chọn đơn → *Refund*, tick *Revoke*. Tiền được trả lại; gói phải chuyển `REVOKED` và `user_subscriptions` chuyển `CANCELLED` ngay.
8. Gia hạn thật diễn ra sau 1 tháng. Không chờ được thì dựa vào log của RTDN ở bước 3 và job đối soát để kiểm tra.

## Ai làm gì

| Việc | Người làm |
|---|---|
| Bước 1 (phát hành app, tạo sản phẩm) | Chủ tài khoản Play Console |
| Bước 2–3 (Google Cloud) | Người có quyền Owner trên Cloud project |
| Bước 4–5 (Azure, kiểm tra) | Backend |
| Bản AAB có tích hợp Billing ([mobile.md](mobile.md)) | Mobile |

## Chạy thử local

- Đặt các biến như bước 4 trong `application-dev.yaml` hoặc biến môi trường; `GOOGLE_PLAY_CREDENTIALS_PATH` có thể trỏ thẳng tới file key.
- Google không gửi được Pub/Sub tới `localhost`. Muốn thử endpoint thông báo, đặt `GOOGLE_PLAY_PUBSUB_VERIFY_TOKEN=false` rồi tự gửi request:

```bash
DATA=$(printf '{"packageName":"com.nexlingo.app","testNotification":{"version":"1.0"}}' | base64 -w0)
curl -X POST http://localhost:8080/api/v1/iap/google/notifications \
  -H 'Content-Type: application/json' \
  -d "{\"message\":{\"data\":\"$DATA\",\"messageId\":\"local-1\"}}"
```
