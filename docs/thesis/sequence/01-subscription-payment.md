# Đăng ký gói và thanh toán

Người học dùng `PremiumPage`. Android mở giao diện mua của Google Play. Backend xác minh với Google Play Developer API trước khi đồng bộ quyền sử dụng. Web có `SubscriptionManagementPage` cho quản trị viên, ngoài phiên mua của người học. Các bước HTTP dưới đây chờ phản hồi. Kết quả mua trên thiết bị, thông báo từ Google và tác vụ đối soát có thời điểm kích hoạt riêng. [M1] [M3] [W1] [B1]

Đối chiếu mã nguồn tại Backend `009d4e95`, Mobile `705b2b8e` và Web `ce6d99e2`. Ký hiệu `alt` chỉ nhánh thay thế, `opt` chỉ bước có điều kiện và `loop` chỉ bước lặp. Mã nguồn của từng thông điệp được liên kết ngay trong bảng.

## Android · chuẩn bị và mở giao dịch

| Step | Sender | Receiver | Method/Message | Return value | Condition |
|---|---|---|---|---|---|
| A1 | Phiên người dùng Mobile | BillingScope → BillingCubit | `setAccount(user?.id.toString())`, `_activate(epoch, previous)` hủy listener cũ, kiểm tra nền tảng và package, đăng ký `purchases.listen`, gọi `_restore(epoch, silent: true)` [M0] [M2] [M3] | Listener gắn với tài khoản, giao dịch khôi phục đi vào C1 | opt · Android, có tài khoản, package ngoài .dev/.staging |
| A2 | Người học → PremiumPage | BillingCubit → BillingRepositoryImpl | Mở trang, `load()` chờ kích hoạt, `_refreshPlan(epoch)` gọi `currentPlan()` qua GET `/api/v1/me/ai-usage` [M1] [M2] [M4] | `Result<BillingPlan>` từ trường plan | Có phiên hiện hành |
| A3 | MySpeakingScenarioController | CustomScenarioService → PlanUsageService | `aiUsage() → usage() → usage(access.user())`. `AiPlanLimits.of(user)` tra `PlanAccessService.currentPlan(userId) → UserSubscriptionRepository.findActivePlanNames(userId, ACTIVE, now)` và lấy bậc gói cao nhất, mặc định BASIC [B2] [B3] [B4] [B5] [B16] | HTTP 200, `ApiResponse<AiUsageResponse>` | Tài khoản hiện tại |
| A4 | BillingRepositoryImpl | GooglePlayBillingController → UserRepository | `products()` gửi GET `/api/v1/iap/google/products`. `currentUser(authentication)` gọi `findByEmail(authentication.getName())` [M2] [M4] [B1] | Người dùng, userId | Android. API yêu cầu đăng nhập |
| A5 | GooglePlayBillingController | GooglePlayBillingService → SubscriptionPlanRepository | `products(userId)` gọi `findAllByGoogleProductIdIsNotNullOrderByPriceAsc()`. Tạo `obfuscatedAccountId(userId)` [B1] [B6] | HTTP 200, packageName, obfuscatedAccountId, products gồm planId, plan, productId, durationDays, description | alt · tích hợp tắt → IAP_STORE_UNAVAILABLE |
| A6 | BillingCubit | GoogleBillingStore → InAppPurchase | `packageName()`, `available()`, `query(products) → queryProductDetails(productIds)` [M2] [M3] | Danh sách StoreOffer với giá hiển thị, chu kỳ và basePlanId | loop · từng sản phẩm có đúng một gói cơ sở với token hợp lệ, không có offerId/trả góp, một kỳ giá lặp vô hạn. Package .dev/.staging phù hợp → chỉ xem, package sai khác → lỗi cấu hình |
| A7 | Người học → PremiumPage | BillingCubit | `_checkout(product) → checkout(product)`. Có thể gọi lại `load()`, `_restore(..., silent: true)`, sau đó `buy(product)` [M1] [M2] | Chuẩn bị mua hoặc thông báo nguyên nhân dừng | canRequest yêu cầu bậc gói cao hơn, không bận/đang tải/chờ thanh toán. CanBuy yêu cầu ready, có offer, không cần phục hồi |
| A8 | BillingCubit | GoogleBillingStore | `query(state.catalog!.products)` ngay trước khi mua. Đối chiếu giá, chu kỳ, basePlanId với gói người học vừa chọn [M2] [M3] | Offer mới hoặc lỗi unavailable/offerChanged | opt · nâng từ Premium có thuê bao đã xác minh thì lấy giao dịch trước. Thiếu giao dịch tương ứng → yêu cầu khôi phục |
| A9 | GoogleBillingStore | InAppPurchase → Google Play | `buy(fresh, accountId, replacing: previous) → buyNonConsumable(purchaseParam: GooglePlayPurchaseParam(...))`. Truyền productDetails, applicationUserName, offerToken và tùy trường hợp ChangeSubscriptionParam [M2] [M3] | `Future<bool>`. True → BillingAction.waiting nếu chưa nhận callback, false/lỗi → thông báo | Người học xác nhận hoặc hủy trên giao diện cửa hàng. Quyền gói được xử lý ở C1–C9 |

## Android · nhận kết quả và cấp quyền

| Step | Sender | Receiver | Method/Message | Return value | Condition |
|---|---|---|---|---|---|
| C1 | Google Play → InAppPurchase | GoogleBillingStore → BillingCubit | `purchaseStream` ánh xạ productID, verificationData.serverVerificationData, trạng thái và pendingCompletePurchase. `_enqueue(items, epoch) → _process(purchase, epoch)` [M2] [M3] | Từng StorePurchase được xử lý tuần tự | callback bất đồng bộ. Loop từng phần tử. Bỏ thông báo thuộc phiên cũ và khóa đang nằm trong hàng đợi |
| C2 | BillingCubit | PremiumPage hoặc BillingRepositoryImpl | `_process` phát pending/canceled/error. Với purchased/restored và token khác rỗng gọi `verify(purchase)` [M1] [M2] [M3] [M4] | Thông báo UI hoặc bắt đầu xác minh | alt · đã sở hữu có thể cần restore. Giao dịch pending do Play trả vẫn giữ pending kể cả khi khôi phục |
| C3 | BillingRepositoryImpl | GooglePlayBillingController → GooglePlayBillingService | POST `/api/v1/iap/google/verify` với productId, purchaseToken. `verify(request, authentication)` tra chủ thể qua UserRepository rồi gọi `verify(userId, request)` [M4] [B1] [B6] [B7] | Chờ StoreSubscriptionResponse | DTO yêu cầu hai chuỗi không trắng, tối đa 100 và 500 ký tự. Cùng token có thể xác minh lại |
| C4 | GooglePlayBillingService | GooglePlayClient → Google Play Developer API | `getSubscription(purchaseToken)` gọi GET `/androidpublisher/v3/applications/{packageName}/purchases/subscriptionsv2/tokens/{token}`. Kiểm tra sản phẩm, môi trường thử và obfuscatedAccountId [B6] [B8] | GooglePlaySubscription hoặc lỗi IAP_INVALID_PURCHASE, IAP_STORE_UNAVAILABLE, IAP_PURCHASE_OWNED_BY_ANOTHER_ACCOUNT | alt · mua thử phải được cấu hình cho phép. Chỉ giao dịch thử được thiếu accountId |
| C5 | GooglePlayBillingService | StoreSubscriptionSync → SubscriptionPlanRepository, UserRepository, StoreSubscriptionRepository | `applyGoogle(userId, purchaseToken, purchase, false)`: `findByGoogleProductId(item.productId())`, `findById(userId)`, `findByStoreAndStoreReferenceForUpdate(GOOGLE, purchaseToken)` [B9] | Gói, người dùng, bản ghi token đã khóa hoặc tạo mới | Bắt đầu giao dịch CSDL. Thiếu line item/gói/người dùng hoặc token hiện tại thuộc tài khoản khác → lỗi |
| C6 | StoreSubscriptionSync | StoreSubscriptionRepository, UserSubscriptionRepository | `replaceLinkedToken(userId, linkedPurchaseToken)`. `syncEntitlement(subscription, startedAt)` gọi `save(entitlement)`. Tiếp theo `save(subscription)` [B9] [B10] | UserSubscription và StoreSubscription đã đồng bộ | opt · token cũ cùng chủ → REPLACED. Token cũ khác chủ được giữ nguyên. REVOKED hiện có được bảo toàn |
| C7 | StoreSubscriptionSync | StoreOrderRepository, NotificationOutboxService, EnrollmentLifecycleService | `recordOrder` tra `existsByOrderId` rồi save. `markLatestOrderRefunded` khi thu hồi. `enqueue`, `notifyAdminsPlanActivated` hoặc `cancelIneligiblePendingForStudent` theo thay đổi quyền [B9] | StoreSubscriptionSnapshot trả sau giao dịch applyGoogle | opt · có orderId mới và khác PENDING/REVOKED mới ghi đơn. Thông báo người dùng khi chuyển sang ACTIVE |
| C8 | GooglePlayBillingService | GooglePlayClient → Google Play. StoreSubscriptionSync | `acknowledgeIfNeeded(snapshot)` gọi `acknowledge(productId, storeReference)`, sau đó `markAcknowledged(snapshot.id())`. `toResponse(snapshot)` trả về controller [B1] [B6] [B8] [B9] [B11] | HTTP 200, plan, store, productId, state, entitled, expiresAt, autoRenewing, environment | opt · chưa acknowledged và state.grantsAccess(). Cuộc gọi Google nằm sau commit. Đánh dấu trong giao dịch riêng, lỗi xác nhận được thử lại |
| C9 | BillingRepositoryImpl → BillingCubit | GoogleBillingStore → InAppPurchase. PremiumPage | Kiểm tra store GOOGLE và productId. Nếu `entitlement.canComplete` và needsCompletion, `complete(purchase) → completePurchase(details)`. `_refreshPlan(epoch)` rồi phát success [M1] [M2] [M3] [M4] [M5] | Gói đọc lại từ Backend và thông báo tương ứng | alt · PENDING → chờ. Hết quyền → tải lại gói, báo inactive. Verify/complete lỗi → bật recoveryRequired. Phiên thay đổi → bỏ kết quả |
| C10 | Người học → PremiumPage | BillingCubit → Google Play | `manage(widget.openLink)` mở `play.google.com/store/account/subscriptions` với sku và package. [M1] [M2] | Mở trang quản lý thuê bao hoặc báo lỗi mở liên kết | opt · đã nhận diện thuê bao. Nút gia hạn hoặc chọn gói thấp hơn có thể dẫn tới cùng trang này khi đủ điều kiện. |

## Phiên máy chủ độc lập và nhánh iOS

| Step | Sender | Receiver | Method/Message | Return value | Condition |
|---|---|---|---|---|---|
| D1 | Google Cloud Pub/Sub | GooglePlayBillingController → GooglePlayBillingService | POST `/api/v1/iap/google/notifications`. `notifications(authorization, request) → handlePush(...)`. `GooglePlayPushVerifier.verify(authorization)` [B1] [B6] [B12] | Tiếp tục hoặc lỗi xác thực | callback độc lập với thiết bị. Khi verifyToken bật, kiểm tra chữ ký, audience, email tài khoản dịch vụ và email_verified |
| D2 | GooglePlayBillingService | StoreSubscriptionSync → StoreNotificationRepository | `isNotificationProcessed(GOOGLE, messageId)`. Giải mã data, đối chiếu package và loại thông báo [B6] [B9] | Đã xử lý → kết thúc. Dữ liệu thiếu/không đọc được → bỏ qua | alt · chống lặp theo messageId. Nhánh test hoặc package khác không cập nhật thuê bao |
| D3 | GooglePlayBillingService | GooglePlayClient, StoreSubscriptionSync | `onSubscriptionNotification(type, token)` đọc lại Google, `findGoogleOwner`, `applyGoogle(..., type == 12)`, `acknowledgeIfNeeded`. Với thông báo voided thuê bao, `onVoidedPurchase(token) → revokeGoogle(token)` [B1] [B6] [B9] | Cập nhật quyền hoặc bỏ qua token chưa biết. Sau xử lý, `recordNotification(GOOGLE, messageId)`. HTTP 204 khi controller nhận kết quả bình thường | alt · thu hồi loại 12 hoặc hoàn giao dịch. Lỗi dịch vụ chưa xử lý → phản hồi lỗi, Pub/Sub có thể gửi lại |
| D4 | StoreSubscriptionReconcileJob | GooglePlayBillingService → StoreSubscriptionRepository, GooglePlayClient, StoreSubscriptionSync | `reconcile() → findForReconcile(GOOGLE, RECONCILE_STATES, horizon)`. Từng dòng gọi getSubscription, applyGoogle và acknowledgeIfNeeded [B6] [B13] | Số mục đồng bộ thành công ở service | loop · tác vụ định kỳ. Lỗi một mục được ghi nhận rồi xử lý mục tiếp theo |
| I1 | Người học iOS → PremiumPage | BillingCubit → GoogleBillingStore | `setAccount → _activate` đọc `supported`. Biểu thức yêu cầu Android và ngoài Web [M0] [M1] [M2] [M3] | BillingLoad.unsupported, purchaseSupported=false. Không gắn listener cửa hàng | alt · iOS |
| I2 | PremiumPage trên iOS | BillingCubit → BillingRepositoryImpl | `load() → _refreshPlan(epoch) → currentPlan()`. Kết thúc tại nhánh nền tảng, canRequest/canRestore bị chặn [M2] [M3] [M4] [B1] | Gói hiện tại từ GET /api/v1/me/ai-usage. Không phát sinh giao dịch Apple | iOS. Danh mục mua, checkout, receipt và callback Apple không có đường gọi được triển khai trong ba kho đã xét |

**Khôi phục và hiển thị kết quả.** Ứng dụng khởi tạo `BillingCubit` với `GoogleBillingStore`. Việc khôi phục diễn ra tự động khi gắn tài khoản hoặc trước khi mua nếu cần. `PremiumPage` chưa có nút gọi `BillingCubit.restore()`. Màn hình phản ánh trạng thái từ Cubit, còn `BillingFeedback` nhận thông báo qua listener ở cấp ứng dụng. [M0] [M1] [M2] [M7] [M8]

**Quy tắc cấp quyền.** Với tài khoản chưa xóa, `ACTIVE`, `IN_GRACE_PERIOD` và `CANCELED` còn hạn cho quyền đến `expiresAt`. Vì vậy thao tác tắt gia hạn có thể vẫn để người học dùng gói đến cuối kỳ. `PENDING` ánh xạ thành `PENDING_PAYMENT`. Tài khoản bị xóa hoặc token `REVOKED/REPLACED` cho kết quả `CANCELLED`. Các trường hợp còn lại cho kết quả `EXPIRED`. Trường `entitled` trong phản hồi được tính từ trạng thái cửa hàng và hạn dùng. Mobile tiếp tục đọc lại gói hiệu lực của tài khoản. [B6] [B9] [B10] [M2]

**Dữ liệu.** `User/users`, `SubscriptionPlan/subscription_plans`, `StoreSubscription/store_subscriptions`, `UserSubscription/user_subscriptions`, `StoreOrder/store_orders`, `StoreNotification/store_notifications` và `NotificationOutboxEvent/notification_outbox`. Giá hiển thị lấy từ Play. Giá ghi trên StoreOrder lấy từ SubscriptionPlan. Việc phát thông báo cho người dùng thực hiện qua outbox sau commit hoặc khi tác vụ quét lại. [E1] [E2] [E3] [E4] [E5] [E6] [E7] [B9] [B14]

**Bằng chứng về Apple IAP.** `in_app_purchase_storekit` xuất hiện trong tệp khóa phụ thuộc và `APPLE` trong enum Backend. Cổng nền tảng tại I1, lớp HTTP Mobile và các endpoint xác minh hiện hành cho thấy phạm vi triển khai nghiệp vụ là Google Play. Chưa có đường mua, xác minh hoặc gia hạn Apple để mô tả tiếp sau I2. [M3] [M4] [M6] [B1] [B15]

[M0]: ../../../../nexlingo/lib/app/billing_scope.dart
[M1]: ../../../../nexlingo/lib/features/premium/presentation/premium_page.dart
[M2]: ../../../../nexlingo/lib/features/premium/presentation/billing_cubit.dart
[M3]: ../../../../nexlingo/lib/features/premium/data/google_billing_store.dart
[M4]: ../../../../nexlingo/lib/features/premium/data/billing_repository_impl.dart
[M5]: ../../../../nexlingo/lib/features/premium/domain/billing_models.dart
[M6]: ../../../../nexlingo/pubspec.lock#L896
[W1]: ../../../../english-app-frontend/src/pages/SubscriptionManagementPage.tsx
[B1]: ../../../src/main/java/com/example/english_app/controller/subscription/GooglePlayBillingController.java
[B2]: ../../../src/main/java/com/example/english_app/controller/speaking/MySpeakingScenarioController.java#L78
[B3]: ../../../src/main/java/com/example/english_app/service/speaking/CustomScenarioService.java#L163
[B4]: ../../../src/main/java/com/example/english_app/service/subscription/PlanUsageService.java#L30
[B5]: ../../../src/main/java/com/example/english_app/service/subscription/AiPlanLimits.java
[B6]: ../../../src/main/java/com/example/english_app/service/subscription/googleplay/GooglePlayBillingService.java
[B7]: ../../../src/main/java/com/example/english_app/dto/request/billing/GooglePlayVerifyRequest.java
[B8]: ../../../src/main/java/com/example/english_app/service/subscription/googleplay/GooglePlayClient.java
[B9]: ../../../src/main/java/com/example/english_app/service/subscription/googleplay/StoreSubscriptionSync.java
[B10]: ../../../src/main/java/com/example/english_app/entity/enums/StoreSubscriptionState.java
[B11]: ../../../src/main/java/com/example/english_app/service/subscription/googleplay/StoreSubscriptionSnapshot.java
[B12]: ../../../src/main/java/com/example/english_app/service/subscription/googleplay/GooglePlayPushVerifier.java
[B13]: ../../../src/main/java/com/example/english_app/scheduler/StoreSubscriptionReconcileJob.java
[B14]: ../../../src/main/java/com/example/english_app/scheduler/NotificationOutboxScheduler.java
[B15]: ../../../src/main/java/com/example/english_app/entity/enums/BillingStore.java
[E1]: ../../../src/main/java/com/example/english_app/entity/user/User.java
[E2]: ../../../src/main/java/com/example/english_app/entity/subscription/SubscriptionPlan.java
[E3]: ../../../src/main/java/com/example/english_app/entity/subscription/StoreSubscription.java
[E4]: ../../../src/main/java/com/example/english_app/entity/subscription/UserSubscription.java
[E5]: ../../../src/main/java/com/example/english_app/entity/subscription/StoreOrder.java
[E6]: ../../../src/main/java/com/example/english_app/entity/subscription/StoreNotification.java
[E7]: ../../../src/main/java/com/example/english_app/entity/notification/NotificationOutboxEvent.java
[M7]: ../../../../nexlingo/lib/bootstrap.dart#L189
[M8]: ../../../../nexlingo/lib/features/premium/presentation/billing_copy.dart#L35
[B16]: ../../../src/main/java/com/example/english_app/service/subscription/PlanAccessService.java
