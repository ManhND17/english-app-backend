# Thanh toán

Tổng quan cách NexLingo bán gói PREMIUM và PRO_MAX.

| Tài liệu | Nội dung |
|---|---|
| [backend.md](backend.md) | Google Play: API backend, trạng thái gói |
| [setup.md](setup.md) | Google Play: cấu hình Play Console, Google Cloud, Azure và deploy |
| [mobile.md](mobile.md) | Google Play: luồng và API cho mobile |
| [app-store.md](app-store.md) | App Store: API backend, cấu hình App Store Connect và luồng iOS |

## 1. Kênh bán

| Kênh | Cổng thanh toán | Trạng thái |
|---|---|---|
| App Android | Google Play Billing | Đã làm (backend) |
| App iOS | Apple In-App Purchase | Đã làm (backend) |
| Web | VNPay | Đã có |

Google Play và Apple **bắt buộc** bán gói đăng ký nội dung số trong app qua cổng của họ; dùng VNPay trong app thì app bị từ chối hoặc gỡ. Vì vậy:

- Trong app: chỉ bán qua store. Không có màn VNPay, không có link hay lời nhắc mua trên web.
- Trên web: giữ VNPay. Gói mua trên web vẫn dùng được trong app (cả hai store đều cho phép, miễn app không dẫn người dùng ra web để mua).

## 2. Kiến trúc

```text
App ── mua ──► Google Play / App Store
 │ purchaseToken
 ▼
Backend: hỏi lại store → ghi store_subscriptions → cập nhật user_subscriptions → acknowledge
 ▲
Store ── thông báo gia hạn / hủy / hoàn tiền (Pub/Sub, Server Notifications) ──┘
Job đối soát hằng ngày bù cho thông báo bị mất.
```

Nguyên tắc:

- **Không tin dữ liệu app gửi lên.** App chỉ gửi mã giao dịch; trạng thái gói luôn lấy từ store.
- **`user_subscriptions` là nguồn duy nhất xét quyền lợi.** VNPay, Google Play, Apple đều ghi vào đây, nên giới hạn AI và quyền vào khóa học PRO MAX không phụ thuộc kênh mua.
- **Gói gắn với tài khoản NexLingo, không gắn với thiết bị.** Mỗi giao dịch store chỉ gắn với một tài khoản (`obfuscatedAccountId` trên Google, `appAccountToken` trên Apple).

## 3. Phí và thủ tục

| | Google Play | Apple |
|---|---|---|
| Phí tài khoản | 25 USD một lần | 99 USD/năm |
| Phí trên gói đăng ký | 15% | 15% nếu tham gia Small Business Program (doanh thu < 1 triệu USD/năm) |
| Cần làm trước | Tài khoản thanh toán, tài khoản ngân hàng | Paid Apps Agreement, thuế, ngân hàng, đăng ký Small Business Program |

Thủ tục tài khoản có thể mất vài ngày tới vài tuần, nên làm song song với code.

## 4. Còn lại

| Việc | Ghi chú |
|---|---|
| Cấu hình Google Play và deploy | Theo `setup.md` |
| Tích hợp mobile Android | Theo `mobile.md` |
| Apple In-App Purchase | Backend đã xong (`app-store.md`); còn cấu hình App Store Connect và tích hợp app iOS |
| Chốt giá trên store | Giá trên store đặt riêng trong Play Console / App Store Connect, không lấy từ `subscription_plans.price` |

## Nguồn

- [Google Play – Payments policy](https://support.google.com/googleplay/android-developer/answer/10281818)
- [Google Play – Service fees](https://support.google.com/googleplay/android-developer/answer/112622)
- [Google Play Developer API – purchases.subscriptionsv2](https://developers.google.com/android-publisher/api-ref/rest/v3/purchases.subscriptionsv2)
- [Android – Real-time developer notifications](https://developer.android.com/google/play/billing/rtdn-reference)
- [Apple – App Review Guidelines 3.1](https://developer.apple.com/app-store/review/guidelines/)
- [Apple – App Store Server API](https://developer.apple.com/documentation/appstoreserverapi)
