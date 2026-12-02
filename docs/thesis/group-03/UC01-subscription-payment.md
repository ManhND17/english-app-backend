# UC01 · Đăng ký gói và thanh toán

| Kênh trong phạm vi | Mobile | Backend | Web | Quyết định mô hình hóa |
|---|---|---|---|---|
| Google Play Billing (Android) | CONFIRMED | CONFIRMED khi bật tích hợp và có cấu hình Google | N/A đối với thao tác mua | Đặc tả UC01.01 và SD01.01 từ mã nguồn. |
| Apple In-App Purchase (iOS) | NOT_FOUND cho thao tác mua. Khi mở màn hình, ứng dụng có thể đọc gói hiện tại. | NOT_FOUND cho xác minh giao dịch Apple | N/A đối với thao tác mua | Không có UC con, tác nhân ngoài hay SD mua thành công trên iOS. Phạm vi tìm kiếm ở mục E. |

### A. Đặc tả Use Case

| Trường | Nội dung |
|---|---|
| Mã Use Case | UC01.01, thuộc nhóm UC01. |
| Tên Use Case | Mua gói qua Google Play Billing |
| Mục tiêu/Mô tả | Học viên mua mức gói cao hơn và thấy gói có hiệu lực sau khi hệ thống đối chiếu giao dịch với cửa hàng. |
| Tác nhân chính/phụ | Học viên khởi phát trên Mobile. Google Play Billing cung cấp sản phẩm, giao dịch và trạng thái đã mua. Backend lấy chủ tài khoản từ phiên xác thực. |
| Kích hoạt | Học viên mở màn hình gói, chọn mức muốn mua. |
| Tiền điều kiện | Đã đăng nhập, Android có cửa hàng khả dụng, tên gói cài đặt khớp danh mục, có sản phẩm phù hợp. Backend bật tích hợp và có thể truy vấn Google. Mobile hoàn tất lần khôi phục cần thiết trước checkout. P1–P6, P12. |
| Hậu điều kiện thành công | Backend ghi trạng thái thuê bao cửa hàng và quyền gói có hạn. Mobile kiểm tra phản hồi, hoàn tất giao dịch nếu SDK yêu cầu rồi đọc lại gói. Quyền đăng ký/vào từng Khóa học được xét riêng trong UC02/UC03. P5–P10. |
| Hậu điều kiện thất bại | Khi chưa xác minh được, Mobile không tự nâng gói. Nếu lỗi hoàn tất SDK hoặc đọc lại gói xảy ra sau khi Backend đã ghi quyền, quyền đã ghi có thể vẫn còn. Lỗi xác nhận với Google ở phía Backend được giữ để thử lại. P3, P7–P9. |
| Quy tắc nghiệp vụ | BR01-1 đến BR01-6 dưới đây. |

| Mã | Quy tắc | Bằng chứng |
|---|---|---|
| BR01-1 | Gói hiện tại là gói cao nhất còn hiệu lực, mặc định BASIC. Migration ánh xạ PREMIUM ↔ `premium`, PRO_MAX ↔ `pro_max`. Danh mục runtime lấy các gói có `googleProductId` trong CSDL. Giá hiển thị lấy từ cửa hàng. BASIC không có sản phẩm mua trong ánh xạ này. | P2, P6, P10, P11 |
| BR01-2 | Mobile chỉ mở mua cho gói cao hơn gói hiện tại. Ngay trước khi mở cửa hàng, Mobile truy vấn lại ưu đãi, so giá, kỳ và `basePlanId`. Khi nâng từ PREMIUM có thuê bao cửa hàng, Mobile cần đối tượng giao dịch cũ đã xác minh để thay thế. | P2–P4 |
| BR01-3 | Backend chỉ nhận `productId` và `purchaseToken`; cả hai bắt buộc. Backend hỏi Google theo package đã cấu hình, kiểm tra sản phẩm, quyền nhận giao dịch thử và mã tài khoản ẩn. Chỉ giao dịch thử được phép thiếu mã tài khoản. Tài khoản của bản ghi token đang tồn tại cũng phải trùng. | P5–P8 |
| BR01-4 | Backend đối chiếu token trong giao dịch CSDL, khóa bản ghi đã có; một thuê bao trên mỗi cặp store/token, một đơn cho mỗi mã đơn Google. Giao dịch được xử lý lại khi restore/thông báo/đối soát. Trùng callback trong cùng hàng đợi Mobile được gộp theo sản phẩm, token và trạng thái chờ/cuối. | P3, P8, P11 |
| BR01-5 | `ACTIVE`, `IN_GRACE_PERIOD`, `CANCELED` của store cho quyền nếu còn hạn và tài khoản chưa bị xóa. `PENDING` ánh xạ thành `PENDING_PAYMENT` cho tài khoản hiện hữu; `REVOKED`/`REPLACED` thành `CANCELLED`; các trạng thái hết quyền khác thành `EXPIRED`. Tắt tự gia hạn có thể giữ quyền đến hết kỳ. | P8, P9 |
| BR01-6 | Backend cấp quyền trước khi thử acknowledge; lỗi acknowledge được dung nạp để lần verify, thông báo hoặc đối soát sau thử lại. Mobile chỉ gọi `completePurchase` khi `entitled`, trạng thái khác `PENDING` và giao dịch cần hoàn tất. Adapter dùng `buyNonConsumable`; không thấy thao tác consume trong đường mua thuê bao. | P2, P3, P7–P9 |

### B. Kịch bản UC01.01

| Bước | Tác nhân | Hệ thống |
|---|---|---|
| 1 | Học viên mở màn hình gói trên Android. | Mobile đọc gói hiện tại, danh mục từ Backend rồi lấy ưu đãi/giá theo mã sản phẩm từ Google Play Billing. |
| 2 | Học viên chọn gói cao hơn và xác nhận mua. | Mobile kiểm tra ưu đãi hiện hành, khởi chạy mua với mã tài khoản ẩn từ danh mục. |
| 3 | Học viên thực hiện giao dịch tại cửa hàng. | Mobile nhận sự kiện đã mua, gửi mã sản phẩm và dữ liệu xác minh từ SDK cho Backend. |
| 4 | Google Play Billing trả trạng thái thuê bao khi Backend tra cứu. | Backend kiểm tra bằng chứng và tài khoản, ghi thuê bao, quyền gói, đơn hàng nếu có mã đơn mới; thử acknowledge khi cần. |
| 5 | Học viên xem kết quả. | Backend trả quyền và thời hạn. Mobile xử lý hoàn tất nếu cần, đọc lại gói và hiển thị kết quả. |

**Luồng thay thế**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/kết thúc | Kết quả |
|---|---|---|---|---|---|
| A01-1 | 3 | SDK phát `pending` | Mobile hiển thị đang chờ; khi SDK phát `purchased` mới chuyển sang xác minh. | Kết thúc sự kiện chờ; sự kiện sau tiếp tục bước 3 | Chưa cấp quyền theo sự kiện chờ. P2, P3. |
| A01-2 | 2–3 | Khôi phục giao dịch | Với Android hỗ trợ, Mobile gắn listener theo phiên và gọi restore khi kích hoạt tài khoản; có thể khôi phục lại trước checkout nếu cần. Sự kiện `restored` đi qua cùng đường verify, kể cả kiểm tra trạng thái chờ của giao dịch Android. | Tiếp tục bước 3 nếu có giao dịch phù hợp | Backend đồng bộ theo cùng token. P2–P4. |
| A01-3 | 3 | Người mua hủy tại cửa hàng | SDK phát trạng thái hủy, Mobile thông báo. | Kết thúc | Không gửi lệnh xác minh cho sự kiện hủy này. P2, P3. |
| A01-4 | 5 | Backend trả kết quả hợp lệ nhưng chưa có quyền | Với `PENDING`, Mobile hiển thị chờ. Với trạng thái hết quyền, Mobile đọc lại gói và báo thuê bao không hoạt động. | Kết thúc | Không hoàn tất SDK ở nhánh này. P3, P9. |

**Luồng ngoại lệ**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/kết thúc | Kết quả |
|---|---|---|---|---|---|
| E01-1 | 1–2 | Bản .dev/.staging, package không phù hợp, offer biến mất/đổi hoặc store không sẵn sàng | Mobile dùng chế độ xem thử cho bản tương ứng hoặc báo không thể mua; ưu đãi đổi thì dừng trước khi khởi chạy. | Kết thúc lần mua | Chưa mở giao dịch mới. P2–P4. |
| E01-2 | 3–4 | SDK báo lỗi, token rỗng, Google không nhận token, sản phẩm/tài khoản sai, giao dịch thử không được phép hoặc tích hợp tắt | Mobile xử lý lỗi SDK hoặc Backend từ chối; Mobile không hoàn tất giao dịch dựa trên lỗi. | Kết thúc lần xử lý | Không tự cấp gói; có thể yêu cầu khôi phục khi đã sở hữu sản phẩm. P2, P3, P6, P7, P12. |
| E01-3 | 4–5 | Acknowledge phía Backend, complete phía Mobile hoặc lần đọc gói cuối gặp lỗi | Backend dung nạp riêng lỗi acknowledge; Mobile báo lỗi khi complete/đọc lại thất bại. | Kết thúc lần xử lý | Quyền đã ghi trong giao dịch trước vẫn cần được đọc/đối soát lại. P3, P7–P9. |

**Đối chiếu kịch bản**

| Bước/nhánh/BR | API hoặc event | Symbol/file | Trạng thái và thay đổi dữ liệu | Evidence |
|---|---|---|---|---|
| 1, BR01-1 | GET `/api/v1/me/ai-usage`; GET `/api/v1/iap/google/products`; queryProductDetails | BillingCubit.load, GooglePlayBillingService.products | Đọc plan; danh mục gồm package, obfuscatedAccountId và products | P2–P6, P10, P11 |
| 2, E01-1, BR01-2 | checkout → buyNonConsumable | BillingCubit.buy, GoogleBillingStore.buy | Giữ khóa thao tác, đối chiếu giá/kỳ và gửi tham số cho cửa hàng | P1–P4 |
| 3, A01-1/2/3, E01-2 | purchaseStream, restorePurchases, POST `/api/v1/iap/google/verify` | GoogleBillingStore.purchases, BillingRepositoryImpl.verify | Mobile lấy token từ `verificationData.serverVerificationData`; chưa phát sinh quyền tại client | P2–P5 |
| 4, BR01-3/4/5 | purchases.subscriptionsv2.get, acknowledge | GooglePlayBillingService.verify, StoreSubscriptionSync.applyGoogle | Ghi store_subscriptions và user_subscriptions; ghi store_orders khi có đơn đủ điều kiện; enqueue thông báo khi kích hoạt theo điều kiện | P6–P11 |
| 5, A01-4, E01-3, BR01-6 | completePurchase, GET `/api/v1/me/ai-usage` | BillingCubit._process, BillingRepositoryImpl.currentPlan | Phản hồi store/plan/productId/state/entitled/expiresAt/autoRenewing/environment; kiểm tra store và productId ở client | P2–P5, P7, P10 |

### C. Dữ liệu sinh sơ đồ Use Case

| ID | Nhãn tiếng Việt | Kiểu | Biên hệ thống | Vai trò/vị trí |
|---|---|---|---|---|
| HV | Học viên | actor | Ngoài NexLingo | Trái |
| GP | Google Play Billing | actor | Ngoài NexLingo | Phải |
| UC01.01 | Mua gói qua Google Play Billing | usecase | NexLingo | Trung tâm |

| Từ ID | Đến ID | Loại | Điều kiện hoặc extension point | Lý do | Bằng chứng |
|---|---|---|---|---|---|
| HV | UC01.01 | Association | Android, Học viên chọn gói | Khởi phát mua | P1–P4 |
| GP | UC01.01 | Association | Giao dịch trên Android | Cung cấp kết quả SDK và trả trạng thái khi Backend đối chiếu | P2, P6, P7 |

### D. Dữ liệu sinh sơ đồ tuần tự

| SD-ID | Tên sơ đồ | UC-ID | Kịch bản/bước | Mục tiêu |
|---|---|---|---|---|
| SD01.01 | Mua và xác minh gói trên Android | UC01.01 | 1–5, A01-1, A01-3, E01-2 | Phân biệt callback cửa hàng, ghi quyền ở Backend và cập nhật Mobile. |

| Alias | Nhãn hiển thị | Kiểu | Thành phần thật |
|---|---|---|---|
| HV | Học viên | actor | Người mở PremiumPage |
| M | Mobile | boundary | PremiumPage, BillingCubit, GoogleBillingStore |
| B | Backend | control | GooglePlayBillingController, GooglePlayBillingService, StoreSubscriptionSync |
| GP | Google Play Billing | participant | SDK Android và Google Play Developer API |

| STT | Từ alias | Đến alias | Nhãn message | Loại | Frame/nhánh | Guard | Kết quả | Bước UC | Evidence |
|---|---|---|---|---|---|---|---|---|---|
| 1 | HV | M | Mở màn hình gói | sync | Chính | Android hỗ trợ | Đọc thông tin | 1 | P1, P3 |
| 2 | M | B | Đọc gói hiện tại | sync | Chính | Phiên hợp lệ | Truy vấn quyền | 1 | P5, P10 |
| 3 | B | M | Trả mức gói | return | Chính | — | Biết gói đang dùng | 1 | P5, P10 |
| 4 | M | B | Lấy danh mục sản phẩm | sync | Chính | — | Tra gói đã ánh xạ | 1 | P5, P6 |
| 5 | B | M | Trả danh mục và mã tài khoản ẩn | return | Chính | — | Có productId | 1 | P6 |
| 6 | M | GP | Tra ưu đãi và giá | sync | Chính | Đúng package | Đọc sản phẩm | 1 | P2, P3 |
| 7 | GP | M | Trả thông tin ưu đãi | return | Chính | Có offer phù hợp | Hiện giá/kỳ | 1 | P2–P4 |
| 8 | HV | M | Chọn gói và xác nhận | sync | Chính | Đủ điều kiện mua | Chuẩn bị checkout | 2 | P1, P3 |
| 9 | M | GP | Tải lại ưu đãi | sync | Chính | — | Kiểm tra điều kiện mới nhất | 2 | P4 |
| 10 | GP | M | Trả ưu đãi hiện hành | return | Chính | Giá/kỳ/base plan khớp | Được mở cửa hàng | 2 | P4 |
| 11 | M | GP | Khởi chạy mua | sync | Chính | — | Gửi offer, mã tài khoản | 2 | P2, P4 |
| 12 | GP | M | Báo đã khởi chạy | return | Chính | SDK nhận yêu cầu | Chờ sự kiện | 2 | P4 |
| 13 | GP | M | Phát trạng thái giao dịch | async | Chính | purchaseStream | Phân loại sự kiện | 3 | P2, P3 |
| 14 | M | HV | Hiển thị chờ/hủy/lỗi | return | alt a | pending/canceled/error | Kết thúc xử lý sự kiện | 3 | P3 |
| 15 | M | B | Gửi token và mã sản phẩm | sync | alt b | purchased/restored, token khác rỗng | Bắt đầu verify | 3 | P3, P5, P6 |
| 16 | B | GP | Tra thuê bao bằng token | sync | alt b | Tích hợp bật | Tra theo package đã cấu hình | 4 | P6, P7 |
| 17 | GP | B | Trả dữ liệu thuê bao | return | alt b | Google nhận token | Có căn cứ đối chiếu | 4 | P6, P7 |
| 18 | B | M | Trả lỗi xác minh | return | alt b / alt b1 | Sản phẩm hoặc chủ tài khoản không khớp | Dừng trước ghi quyền | 4 | P6 |
| 19 | B | B | Ghi thuê bao, quyền và đơn | sync | alt b / alt b2 | Giao dịch hợp lệ và còn quyền | Kết thúc giao dịch CSDL | 4 | P8, P9 |
| 20 | B | GP | Xác nhận giao dịch | sync | b2 / opt | Chưa acknowledge, trạng thái cho quyền | Thử acknowledge | 4 | P7, P9 |
| 21 | GP | B | Trả kết quả xác nhận | return | b2 / opt | — | Ghi cờ nếu thành công; lỗi được dung nạp | 4 | P7, P9 |
| 22 | B | M | Trả kết quả quyền và thời hạn | return | b2 | — | Kiểm tra dữ liệu phía Mobile | 5 | P5, P7 |
| 23 | M | GP | Hoàn tất giao dịch SDK | sync | b2 / opt | canComplete và needsCompletion | completePurchase; chờ hoàn tất | 5 | P2, P3, P9 |
| 24 | M | B | Đọc lại gói hiện tại | sync | b2 | Sau xử lý complete | Lấy mức gói | 5 | P3, P5 |
| 25 | B | M | Trả gói hiện tại | return | b2 | — | Cập nhật màn hình, thông báo thành công | 5 | P1, P3, P10 |

Khung ngoài 14–25: nhánh a kết thúc tại 14, nhánh b từ 15. Trong b, khung 18–25 rẽ b1 (18) hoặc b2 (19–25); b2 biểu diễn trường hợp còn quyền. Hai opt của b2 lần lượt 20–21 và 23. Ở 23, vẽ trả điều khiển ngầm trước 24. Mobile kết thúc lần khởi chạy tại 12, mở activation xử lý mới khi nhận callback 13. Backend kích hoạt theo từng request; ở 15–22, giao dịch CSDL của bước 19 đã kết thúc trước 20. Phiên xử lý thông báo nền độc lập, không nối activation sau 25.

### E. Bằng chứng và giới hạn

Các mã P là tham chiếu cục bộ dùng cho các bảng trên.

| Mã | Vị trí kiểm chứng |
|---|---|
| P1 | MOBILE:lib/app/router/app_router.dart:359-361 — AppRoutes.premium; MOBILE:lib/features/premium/presentation/premium_page.dart:36-66 — _PremiumPageState._checkout/initState; MOBILE:lib/features/premium/presentation/premium_page.dart:411-429 — hành động checkout; MOBILE:lib/bootstrap.dart:189-193 — khởi tạo BillingCubit với GoogleBillingStore |
| P2 | MOBILE:lib/features/premium/data/google_billing_store.dart:24-69 — GoogleBillingStore.supported/purchases; MOBILE:lib/features/premium/data/google_billing_store.dart:72-125 — query; MOBILE:lib/features/premium/data/google_billing_store.dart:127-164 — buy/restore/complete |
| P3 | MOBILE:lib/features/premium/presentation/billing_cubit.dart:51-81 — BillingState.canBuy; MOBILE:lib/features/premium/presentation/billing_cubit.dart:136-203 — setAccount/_activate/_enqueue; MOBILE:lib/features/premium/presentation/billing_cubit.dart:205-279 — _process; MOBILE:lib/features/premium/presentation/billing_cubit.dart:281-345 — load/_refreshPlan |
| P4 | MOBILE:lib/features/premium/presentation/billing_cubit.dart:347-412 — restore/_restore/checkout; MOBILE:lib/features/premium/presentation/billing_cubit.dart:415-467 — buy |
| P5 | MOBILE:lib/features/premium/data/billing_repository_impl.dart:22-68 — BillingRepositoryImpl._call; MOBILE:lib/features/premium/data/billing_repository_impl.dart:102-178 — products/verify/currentPlan; BE:src/main/java/com/example/english_app/dto/request/billing/GooglePlayVerifyRequest.java:14-24 — GooglePlayVerifyRequest |
| P6 | BE:src/main/java/com/example/english_app/controller/subscription/GooglePlayBillingController.java:24-65 — products/verify/notifications/currentUser; BE:src/main/java/com/example/english_app/service/subscription/googleplay/GooglePlayBillingService.java:57-99 — products/verify; BE:src/main/java/com/example/english_app/service/subscription/googleplay/GooglePlaySubscription.java:36-74 — from/lineItem/hasProduct |
| P7 | BE:src/main/java/com/example/english_app/service/subscription/googleplay/GooglePlayClient.java:40-83 — getSubscription/acknowledge; BE:src/main/java/com/example/english_app/service/subscription/googleplay/GooglePlayBillingService.java:204-235 — acknowledgeIfNeeded/toResponse |
| P8 | BE:src/main/java/com/example/english_app/service/subscription/googleplay/StoreSubscriptionSync.java:70-141 — applyGoogle; BE:src/main/java/com/example/english_app/service/subscription/googleplay/StoreSubscriptionSync.java:143-175 — revokeGoogle/markAcknowledged/recordNotification; BE:src/main/java/com/example/english_app/service/subscription/googleplay/StoreSubscriptionSync.java:177-239 — replaceLinkedToken/recordOrder/markLatestOrderRefunded; BE:src/main/java/com/example/english_app/service/subscription/googleplay/StoreSubscriptionSync.java:241-295 — syncEntitlement/googleState |
| P9 | BE:src/main/java/com/example/english_app/entity/enums/StoreSubscriptionState.java:4-23 — grantsAccess; BE:src/main/java/com/example/english_app/service/subscription/googleplay/StoreSubscriptionSnapshot.java:39-41 — needsAcknowledgement; MOBILE:lib/features/premium/domain/billing_models.dart:86-100 — BillingEntitlement.canComplete |
| P10 | BE:src/main/java/com/example/english_app/service/subscription/PlanAccessService.java:30-47 — currentPlan/canAttend; BE:src/main/java/com/example/english_app/entity/enums/PlanName.java:4-12 — covers; BE:src/main/java/com/example/english_app/controller/speaking/MySpeakingScenarioController.java:77-81 — aiUsage; BE:src/main/java/com/example/english_app/service/course/CourseAccessService.java:76-90 — requireActiveStudent |
| P11 | BE:src/main/resources/db/migration/V79__pro_max_plan_and_google_play_billing.sql:5-54 — google_product_id, store_subscriptions, store_notifications; BE:src/main/resources/db/migration/V126__store_orders_and_ai_limit_hits.sql:3-19 — store_orders |
| P12 | BE:src/main/java/com/example/english_app/config/GooglePlayProperties.java:17-45 — enabled, allowTestPurchases, apiBaseUrl, PubSub.verifyToken; BE:src/main/resources/application.yaml:246-255 — giá trị mặc định của cấu hình Google Play |
| P13 | BE:src/main/java/com/example/english_app/service/subscription/googleplay/GooglePlayPushVerifier.java:25-51 — verify; BE:src/main/java/com/example/english_app/service/subscription/googleplay/GooglePlayBillingService.java:105-160 — handlePush/reconcile; BE:src/main/java/com/example/english_app/service/subscription/googleplay/GooglePlayBillingService.java:173-201 — onSubscriptionNotification/onVoidedPurchase; BE:src/main/java/com/example/english_app/scheduler/StoreSubscriptionReconcileJob.java:21-26 — reconcile |
| P14 | WEB:src/pages/DashboardPage.tsx:375-384 — DashboardPage, điều kiện ADMIN; WEB:src/pages/SubscriptionManagementPage.tsx:71-157 — SubscriptionManagementPage; WEB:src/services/subscriptionPlanService.ts:14-64 — subscriptionPlanService/adminSubscriptionService; BE:src/main/java/com/example/english_app/controller/subscription/AdminSubscriptionController.java:31-85 — list/insights/summary/grant/cancel |
| P15 | MOBILE:pubspec.lock:896-901 — in_app_purchase_storekit (phụ thuộc gián tiếp); BE:src/main/java/com/example/english_app/entity/enums/BillingStore.java:3-7 — BillingStore.APPLE; MOBILE:test/features/premium/billing_cubit_test.dart:250-285 — trình tự xác minh/hoàn tất; BE:src/test/java/com/example/english_app/service/subscription/googleplay/GooglePlayBillingServiceTest.java:86-149 — verify và các nhánh từ chối |

- **Android, CONFIRMED theo mã.** Backend dùng Google Play Developer API thực với thông tin xác thực dịch vụ; mặc định tích hợp tắt, mặc định không nhận giao dịch thử. Máy chủ vẫn hỏi Google khi cho phép giao dịch thử. Mobile dùng adapter Google trong bootstrap; các cấu hình môi trường đang triển khai và một lần mua trên thiết bị thật là UNVERIFIED. P1, P6, P7, P12.
- **Đồng bộ ngoài phiên mua, CONFIRMED theo mã.** POST `/api/v1/iap/google/notifications` xử lý RTDN qua Pub/Sub, kiểm tra OIDC (có cờ cấu hình, mặc định kiểm tra), loại thông báo trùng theo store/messageId, kiểm tra package. Với thông báo thuê bao, Backend hỏi lại Google rồi đối chiếu token hoặc token liên kết với chủ đã biết. Thu hồi/void của thuê bao đã biết cập nhật quyền và dấu hoàn tiền; đơn có order ID mới có thể là gia hạn. Tác vụ định kỳ đối soát các thuê bao gần hết hạn/chưa acknowledge, trừ khi tích hợp tắt. Việc cấu hình gửi thông báo thật tại Google là UNVERIFIED. P6–P9, P12, P13.
- **iOS, NOT_FOUND cho đường mua.** Khảo sát wiring `bootstrap.dart`, `lib/features/premium`, mã `ios/Runner`, dependencies; phía Backend xem controller/DTO/service subscription và enum store; phía Web xem routes/pages/services. Có tên thư viện StoreKit và giá trị `APPLE`. Adapter đang gắn chỉ nhận Android. Ở iOS, cubit đánh dấu không hỗ trợ và nhánh load chỉ thử đọc gói hiện tại. Chưa tìm thấy ánh xạ mã sản phẩm iOS, khởi mua/khôi phục, gửi transaction ID/receipt/JWS, Backend đối chiếu Apple, finish transaction hay nhận App Store Server Notifications. P1–P3, P5, P15.
- **Web, N/A cho mua.** Admin có trang quản lý gói/thuê bao, số liệu Google Play, cấp/hủy theo API quản trị. Web gọi API quản trị, không thấy caller mua/xác minh Android hoặc iOS. Vai trò Giáo viên không vào trang quản trị gói qua nhánh điều hướng này. P14.
- **Giao dịch chứa nhiều mục sản phẩm.** Backend kiểm tra mã gửi lên có xuất hiện trong danh sách Google trả về, nhưng chọn mục đầu tiên để tra gói và đồng bộ quyền. Mobile kiểm tra mã sản phẩm trong phản hồi phải khớp mã đã gửi. INFERRED: nếu hai mã khác nhau, Mobile có thể báo lỗi dữ liệu sau khi Backend đã đồng bộ. Chưa kiểm tra trường hợp này bằng giao dịch thật. P5, P6, P8.
