# Thay đổi API cho Mobile — Mua gói qua App Store (05/12/2026)

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Mọi response bọc trong `ApiResponse<T>` (`success`, `message`, `data`, `timestamp`).

## Tóm tắt
| Loại | Endpoint | Ghi chú |
|---|---|---|
| MỚI | `GET /iap/apple/products` | Sản phẩm App Store và `appAccountToken` của người dùng |
| MỚI | `POST /iap/apple/verify` | Gửi giao dịch StoreKit 2 đã ký để kích hoạt gói |
| THÊM FIELD | `GET/PUT` gói cước (admin) | `appleProductId` |

Không đổi endpoint Google Play; không breaking. Chỉ dùng khi backend bật `APP_STORE_ENABLED`, nếu không các API trên trả `IAP_STORE_UNAVAILABLE` (503).

## 1. `GET /iap/apple/products`
```json
{ "bundleId": "com.nexlingo.app", "appAccountToken": "3f0c2a5e-9b1d-8c4e-a2f1-6d7e8f9a0b1c",
  "products": [ { "planId": 3, "plan": "PRO_MAX", "productId": "pro_max", "durationDays": 30, "description": "..." } ] }
```
- Truyền `appAccountToken` khi mua (`applicationUserName` trong `in_app_purchase`). Thiếu thì backend từ chối giao dịch production.

## 2. `POST /iap/apple/verify`
```json
{ "productId": "pro_max", "signedTransaction": "<JWS từ PurchaseDetails.verificationData.serverVerificationData>" }
```
Response giống `POST /iap/google/verify`, với `store = "APPLE"`. Lỗi: `7004` giao dịch không hợp lệ, `7005` giao dịch của tài khoản khác.

## Hành động cần làm phía mobile
- [ ] Thêm `AppleBillingStore` cho iOS theo `docs/payment/app-store.md` mục 4.
- [ ] Chỉ `completePurchase` khi `/iap/apple/verify` trả thành công.
- [ ] Thêm nút Khôi phục giao dịch, liên kết quản lý gói, Điều khoản và Chính sách trên màn Premium (iOS).
