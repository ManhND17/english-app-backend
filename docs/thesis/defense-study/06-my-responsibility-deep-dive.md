# Phân tích sâu sáu use case phụ trách

## MUST KNOW — cách trình bày chung

Trình bày mỗi UC theo mục tiêu, quyền truy cập, điều kiện, trạng thái, giao dịch và cách phục hồi. Actor học viên, Admin, giáo viên và hệ thống cửa hàng là các phiên độc lập. Không nối tất cả thành một giao dịch duy nhất.

## UC01 — Đăng ký gói và thanh toán

### Đường triển khai

| Tầng | Thành phần và trách nhiệm |
|---|---|
| Mobile | PremiumPage hiển thị gói, BillingCubit quản lý trạng thái, GoogleBillingStore nối SDK |
| API | GooglePlayBillingController.products/verify/notifications |
| Dịch vụ | GooglePlayBillingService.verify/handlePush/reconcile, GooglePlayClient, StoreSubscriptionSync |
| Lưu trữ | SubscriptionPlanRepository, UserRepository, StoreSubscriptionRepository, UserSubscription và StoreOrder |
| Bên ngoài | Google Play Billing, Google Play Developer API, Pub/Sub RTDN |

`GET /api/v1/iap/google/products` cung cấp mapping gói. Mobile kiểm tra package, tính khả dụng của store và offer phù hợp. Checkout lấy lại điều kiện mua để tránh dùng giá hoặc base plan cũ. SDK mở màn hình mua, callback purchased/restored mới gửi `POST /api/v1/iap/google/verify` với productId và purchaseToken.

Backend đọc purchase trực tiếp từ Google, kiểm tra product, môi trường thử nghiệm và liên kết tài khoản. `applyGoogle` đồng bộ trong transaction, khóa token đã tồn tại, bảo vệ owner, xử lý linkedPurchaseToken và quyền lợi. Sau commit, service acknowledge nếu cần. `markAcknowledged` là transaction khác. Giá hiển thị store và giá cấu hình ghi trong store_orders không được mặc nhiên coi như tiền thực thu đã đối soát.

Nguồn [GooglePlayBillingService · dòng 77](../../../src/main/java/com/example/english_app/service/subscription/googleplay/GooglePlayBillingService.java#L77), [StoreSubscriptionSync · dòng 74](../../../src/main/java/com/example/english_app/service/subscription/googleplay/StoreSubscriptionSync.java#L74), [GoogleBillingStore.buy · dòng 128](../../../../nexlingo/lib/features/premium/data/google_billing_store.dart#L128), [sequence chi tiết](../sequence/01-subscription-payment.md).

### Tình huống khó

| Tình huống | Hành vi và giới hạn |
|---|---|
| SDK báo pending | Chưa đủ điều kiện cấp quyền, restore cũng phải giữ pending nếu purchase chưa thanh toán |
| Hai lần verify cùng token | Khóa bản ghi đã tồn tại và unique store/reference chống tạo hai subscription. Giao dịch mới chưa có row vẫn dựa unique như lớp bảo vệ cuối |
| Token thuộc tài khoản khác | Từ chối đổi owner, không chuyển quyền chỉ vì client gửi lại token |
| Đổi tài khoản khi callback còn chạy | Mobile có generation/epoch để bỏ kết quả phiên cũ |
| Upgrade | Cần purchase trước đã xác minh để thay thế, linked token phải cùng owner |
| Người dùng hủy gia hạn | CANCELED không luôn mất quyền ngay, còn phụ thuộc expiry và mapping entitlement |
| Refund hoặc revoke | REVOKED được giữ, có đường cập nhật đơn và quyền lợi |
| Mất kết nối sau mua | Restore, verify lại, RTDN và reconcile hỗ trợ đồng bộ |
| Acknowledge lỗi | Không rollback giao dịch DB đã commit, cần retry acknowledge |
| RTDN lặp | Có messageId dedup và cập nhật theo token, các bước không nằm trong một transaction toàn cục |
| RTDN chưa biết owner | Không tự gán token cho người tùy ý, chờ xác minh có chủ sở hữu |
| iOS | Chưa có UI checkout, verify Apple, server notification Apple hoàn chỉnh |

Nguồn [GooglePlayBillingService · dòng 105](../../../src/main/java/com/example/english_app/service/subscription/googleplay/GooglePlayBillingService.java#L105), [GooglePlayBillingService · dòng 97](../../../src/main/java/com/example/english_app/service/subscription/googleplay/GooglePlayBillingService.java#L97), [StoreSubscriptionSync · dòng 104](../../../src/main/java/com/example/english_app/service/subscription/googleplay/StoreSubscriptionSync.java#L104), [StoreSubscriptionSync · dòng 118](../../../src/main/java/com/example/english_app/service/subscription/googleplay/StoreSubscriptionSync.java#L118).

**Câu trả lời nói khoảng 30 giây.** Em tách giao dịch của cửa hàng khỏi quyền lợi trong ứng dụng. Mobile chỉ gửi bằng chứng mua. Backend xác minh với Google và kiểm tra token thuộc tài khoản nào trước khi cấp quyền. Callback, restore và tác vụ đối soát giúp phục hồi nếu mất kết nối. Phần iOS chưa có luồng Apple IAP hoàn chỉnh, nên em chỉ nhận phần Android đã triển khai.

**Tránh nói** mở màn hình mua thành công nghĩa là đã thanh toán, hoặc mọi store callback đều được xử lý đúng một lần tuyệt đối.

## UC02 — Đăng ký tham gia và duyệt

### Đường triển khai

Học viên dùng ClassroomsPage với catalog, không đồng nhất `/student/courses/catalog` với endpoint `/available`. `requestEnrollment → createRequest` khóa user để kiểm tra hạn mức và đơn đang mở. Dữ liệu mới là EnrollmentRequest PENDING. Admin dùng EnrollmentRequestsPage, EnrollmentRequestPanel và enrollmentService để gọi AdminEnrollmentController.

Approval theo thứ tự tìm courseId → khóa course → khóa request → kiểm tra lại → cập nhật membership → lưu quyết định → enqueue thông báo và audit. Học viên không được tự approve. Giáo viên nhận thông báo nhưng không thay vai trò Admin trong luồng này.

Nguồn [StudentCourseController · dòng 75](../../../src/main/java/com/example/english_app/controller/course/StudentCourseController.java#L75), [EnrollmentCommandService · dòng 45](../../../src/main/java/com/example/english_app/service/course/EnrollmentCommandService.java#L45), [EnrollmentCommandService · dòng 97](../../../src/main/java/com/example/english_app/service/course/EnrollmentCommandService.java#L97), [sequence tham gia](../sequence/02-course-enrollment-approval.md).

### Luật và trạng thái

```mermaid
stateDiagram-v2
 [*] --> PENDING
 PENDING --> APPROVED
 PENDING --> REJECTED
 PENDING --> CANCELLED
 PENDING --> WAITLISTED
 WAITLISTED --> APPROVED
 WAITLISTED --> REJECTED
 WAITLISTED --> CANCELLED
```

Các chuyển trạng thái còn phụ thuộc quyền, trạng thái hiện tại và điều kiện tại thời điểm thao tác.

| Luật | Ý nghĩa |
|---|---|
| Account STUDENT, active, chưa xóa | Chặn tài khoản không hợp lệ dù vẫn còn ID |
| Plan đáp ứng | requiredPlan null/BASIC được chuẩn hóa PREMIUM trong eligibility |
| Khóa mở, ngày đăng ký hợp lệ | ENROLLING hoặc IN_PROGRESS và các điều kiện ngày/late join |
| Còn chỗ | Đếm thành viên ACTIVE tại lúc duyệt |
| Không đã ACTIVE, không có đơn PENDING/WAITLISTED trùng | Kiểm tra service cộng partial unique |
| Hạn mức đơn mở | Tránh một học viên gửi quá nhiều đơn |
| CEFR gần khóa | Có trong discovery, không phải điều kiện bắt buộc tương đương ở mọi POST |

Dẫn chứng [EnrollmentEligibilityService · dòng 77](../../../src/main/java/com/example/english_app/service/course/EnrollmentEligibilityService.java#L77), [EnrollmentEligibilityService · dòng 164](../../../src/main/java/com/example/english_app/service/course/EnrollmentEligibilityService.java#L164), [EnrollmentEligibilityService · dòng 213](../../../src/main/java/com/example/english_app/service/course/EnrollmentEligibilityService.java#L213).

Hai Admin duyệt chỗ cuối được tuần tự hóa qua khóa course. Admin thứ hai kiểm tra sức chứa sau cập nhật thứ nhất và không được vượt capacity. Sau khi một approval làm đầy khóa, service có đường chuyển những đơn PENDING còn lại sang WAITLISTED. Một thao tác approve bị chặn vì đầy không tự bảo đảm đã chuyển đơn đó sang WAITLISTED trong cùng nhánh lỗi.

WAITLISTED chưa là thành viên, không tự động được nhận khi có chỗ. Mất plan hoặc khóa đóng có đường dọn đơn không còn hợp lệ. Từ chối cần note, hủy chỉ áp dụng đơn của học viên còn mở.

**Câu trả lời nói.** Đơn đăng ký và tư cách thành viên là hai dữ liệu khác nhau. Em kiểm tra điều kiện khi gửi để phản hồi sớm, rồi kiểm tra lại khi duyệt vì gói, số chỗ và trạng thái khóa có thể thay đổi. Khóa bản ghi course giúp hai người duyệt không cùng chiếm chỗ cuối. WAITLISTED chỉ là hàng chờ cần xử lý tiếp, không phải tự động trúng tuyển.

## UC03 — Học khóa theo tuần

### Quyền và dữ liệu học

Học viên mở khóa từ ClassroomsPage rồi xem tuần qua StudentCourseWeekController. CourseWeekService chỉ trả tuần PUBLISHED, nối hoạt động với assignment, trạng thái nộp, gia hạn và điểm danh. CourseWeek, CourseWeekActivity và Assignment có trách nhiệm khác nhau, vì MATERIAL và LIVE_SESSION không sinh bài chấm.

Nguồn [CourseWeekService · dòng 94](../../../src/main/java/com/example/english_app/service/course/CourseWeekService.java#L94), [CourseWeekPublishService · dòng 53](../../../src/main/java/com/example/english_app/service/course/CourseWeekPublishService.java#L53).

Khóa đang học yêu cầu membership ACTIVE và plan thích hợp. `requireAlumniViewer` cho học viên có membership ACTIVE đọc khóa ENDED mà không yêu cầu subscription đang hiệu lực. Tuy nhiên `getCourseForStudent` vẫn dùng guard active, nên cửa vào course detail có thể chặn dù API đọc lịch sử cho phép. Không che điểm không đồng nhất này.

Khi gói vừa hết hạn, kiểm tra canAttend có thể chặn nội dung ngay. Đối với khóa chưa ENDED thuộc phạm vi xử lý, tác vụ định kỳ giữ chỗ theo thời gian grace cấu hình (mặc định 24 giờ), sau đó có thể đổi membership ACTIVE thành INACTIVE và ghi outbox. Thời điểm xử lý phụ thuộc lịch chạy và tình trạng gia hạn mà DB nhận được. [CoursePlanExpiryService · dòng 34](../../../src/main/java/com/example/english_app/service/course/CoursePlanExpiryService.java#L34), [CourseStudentRepository · dòng 121](../../../src/main/java/com/example/english_app/repository/course/CourseStudentRepository.java#L121).

Nguồn [CourseAccessService · dòng 126](../../../src/main/java/com/example/english_app/service/course/CourseAccessService.java#L126), [CourseStudentService · dòng 293](../../../src/main/java/com/example/english_app/service/course/CourseStudentService.java#L293).

### Học trực tuyến

Join-live cần khóa PRO_MAX chưa ENDED, quyền học, tuần PUBLISHED, hoạt động LIVE_SESSION chưa CANCELLED. Cửa sổ bắt đầu trước giờ học 15 phút đến lúc kết thúc. Trước start+15 phút ghi ON_TIME, đúng hoặc sau mốc đó ghi LATE. Khóa activity và unique(activity,student) làm hai lần join không cộng thời gian hai lần.

Thời gian được cộng bằng duration dự kiến hoặc 60 phút nếu thiếu. Không có xác nhận người học thực sự ở cuộc họp đủ thời gian đó. Đây là ranh giới quan trọng giữa “đã yêu cầu vào học” và “đã tham dự được xác minh”. Nguồn [CourseLiveScheduleService · dòng 124](../../../src/main/java/com/example/english_app/service/course/CourseLiveScheduleService.java#L124).

**Câu trả lời nói.** Một tuần là cấu trúc tổ chức nội dung, còn bài tập là đơn vị thu kết quả. Học viên chỉ nhận tuần đã công bố và vẫn phải đủ quyền ở thời điểm học. Điểm danh có chống ghi trùng, nhưng hiện phản ánh thao tác tham gia, chưa chứng minh đầy đủ thời lượng hiện diện tại cuộc họp.

## UC04 — Quản lý nội dung khóa

### Chủ thể được sửa

Web WeeklyPlanTab gọi CourseWeekController, CourseWeekService, CourseActivityService và CourseWeekPublishService. Admin hoặc authority COURSE_PLAN_ANY có phạm vi rộng theo guard. Giáo viên của khóa được lập kế hoạch, nhưng `requirePlanOwner` giới hạn sửa nội dung do chính mình tạo nếu không có quyền rộng. ownerId rỗng không có nghĩa giáo viên nào cũng sửa được.

Nguồn [WeeklyPlanTab · dòng 54](../../../../english-app-frontend/src/components/courses/WeeklyPlanTab.tsx#L54), [CourseAccessService · dòng 155](../../../src/main/java/com/example/english_app/service/course/CourseAccessService.java#L155), [CourseActivityService · dòng 112](../../../src/main/java/com/example/english_app/service/course/CourseActivityService.java#L112).

### Công bố và sửa lại

Publish khóa week, chặn khóa ENDED và tuần trống. Với mỗi hoạt động có thể chấm, tạo assignment nếu chưa có. Nếu đã có, title và description theo kế hoạch. Chỉ khi chưa có submission mới đồng bộ nội dung và ngày. Thay nội dung cập nhật contentUpdatedAt để kết quả cũ không bị dùng như bài mới. Có submission thì giữ content và dates qua republish.

Thông báo tuần chỉ enqueue lần công bố đầu. publishedAt vẫn cập nhật khi publish lại. Hạn mặc định theo AssignmentDeadlines, customDeadline ưu tiên. Không lấy biến deadline tạm trong publish làm kết luận bỏ qua helper thực tế. Nguồn [CourseWeekPublishService · dòng 53](../../../src/main/java/com/example/english_app/service/course/CourseWeekPublishService.java#L53).

Ví dụ tuần bắt đầu thứ Hai. Khi thiếu hạn riêng, hoạt động thứ Hai đến thứ Năm có hạn 23:59:59 Chủ nhật cùng tuần. Hoạt động thứ Sáu đến Chủ nhật có hạn 23:59:59 Chủ nhật tuần sau. [forActivity · dòng 26](../../../src/main/java/com/example/english_app/service/course/AssignmentDeadlines.java#L26).

| Tình huống | Cách giải thích |
|---|---|
| Đổi nội dung khi đã có bài nộp | Phải xem đúng đường sửa, republish không thay nội dung/ngày của assignment đã có submission |
| Copy hoặc suggest tuần | Tạo/đề xuất cấu trúc theo service, không coi là khóa đã công bố cho học viên |
| Tạo lịch lặp trùng | Service trả kết quả áp dụng/bỏ qua, không giả vờ tất cả tuần đều đã được xếp |
| Hai người cùng thêm lịch | Query conflict chưa tương đương exclusion constraint chống mọi race |
| Upload thành công nhưng DB lỗi | Không có giao dịch chung với Cloudinary, có rủi ro tệp mồ côi |
| Xóa/sửa tài liệu | Phải qua kiểm tra khóa, actor và ownership, không chỉ dựa nút ẩn ở Web |

Nguồn [CourseLiveScheduleService · dòng 40](../../../src/main/java/com/example/english_app/service/course/CourseLiveScheduleService.java#L40), [CourseActivityService · dòng 83](../../../src/main/java/com/example/english_app/service/course/CourseActivityService.java#L83), [TeachingMaterialService · dòng 100](../../../src/main/java/com/example/english_app/service/course/TeachingMaterialService.java#L100).

**Câu trả lời nói.** Em tách bản kế hoạch khỏi bài tập đã phát sinh. Khi công bố, hệ thống tạo liên kết đến nội dung có thật và bảo toàn nội dung bài đã có người nộp. Mục đích là không đổi căn cứ chấm của một kết quả lịch sử. Còn upload tệp và dữ liệu SQL có ranh giới khác nhau nên không thể hứa rollback toàn bộ hai hệ thống.

## UC05 — Giao bài và chấm bài

### Từ giao đến nộp

TeacherAssignmentController chỉ nhận role TEACHER, sau đó AssignmentService kiểm tra giáo viên của khóa, target và danh sách từ vựng. Thông báo cho thành viên ACTIVE có quyền plan. Người chấm là giáo viên hiện tại của course, không mặc định người đã tạo assignment trước khi đổi giáo viên.

StudentAssignmentController.submitAssignment khóa assignment, kiểm tra course và quyền, thời điểm mở, kết quả hợp lệ rồi tạo/cập nhật submission duy nhất theo assignment/student.

AssignmentReferenceService kiểm tra chủ kết quả, loại/module, ref nội dung, thời điểm hoàn thành so với nội dung giao và khả năng tái sử dụng. Bài skill yêu cầu attempt phù hợp theo quy tắc lần đầu sau giao. Vocabulary dùng snapshot danh sách từ và vòng đã hoàn thành, không nhận một resultRefId tùy ý.

Nguồn [TeacherAssignmentController · dòng 44](../../../src/main/java/com/example/english_app/controller/course/TeacherAssignmentController.java#L44), [AssignmentService · dòng 69](../../../src/main/java/com/example/english_app/service/course/AssignmentService.java#L69), [AssignmentReferenceService · dòng 80](../../../src/main/java/com/example/english_app/service/course/AssignmentReferenceService.java#L80), [AssignmentSubmissionService · dòng 66](../../../src/main/java/com/example/english_app/service/course/AssignmentSubmissionService.java#L66).

### Điểm và trạng thái

| Trường hợp | Kết quả |
|---|---|
| Bài kỹ năng có kết quả phù hợp | autoScore lấy score attempt |
| Pronunciation | autoScore từ overallScore của log |
| Speaking | Trung bình task completion, fluency, intonation hiện có, làm tròn hai chữ số |
| Vocabulary | Không tự sinh autoScore |
| Có autoScore | GRADED, lưu gradedAt, tăng revision, phát sự kiện |
| Không autoScore, quá effective deadline | LATE |
| Không autoScore, chưa quá effective deadline | SUBMITTED |
| Đã GRADED | Học viên không nộp lại |
| Giáo viên sửa điểm/nhận xét thật | GRADED, tăng revision, ghi provenance và thông báo |
| Lưu cùng điểm và cùng nhận xét | Trả lại, không tăng revision |

`late` boolean còn theo quy tắc lịch dự kiến và ngày tham gia, không hoàn toàn đồng nghĩa enum LATE. Một bài GRADED vẫn có thể late=true. Nguồn [AssignmentSubmissionService · dòng 133](../../../src/main/java/com/example/english_app/service/course/AssignmentSubmissionService.java#L133), [AssignmentSubmissionService · dòng 210](../../../src/main/java/com/example/english_app/service/course/AssignmentSubmissionService.java#L210).

Manual grade kiểm tra 0–100 nếu score có giá trị. Web yêu cầu điểm, nhưng DTO/backend cho phép null ở một số đường. `unchanged` gọi compareTo(request.score) chưa chặn null, tạo rủi ro NPE khi regrade bài đã có score qua API trực tiếp. Đây là phân tích tĩnh, chưa trình bày như lỗi đã tái hiện HTTP trong lần rà soát này.

### Gia hạn và kết thúc khóa

Request phải gửi khi khóa chưa ENDED và chưa quá deadline gốc, ngày xin lớn hơn deadline gốc và không quá maxDays cấu hình. Bị từ chối có thể xin lại nếu vẫn đủ điều kiện. Duyệt khóa extension và chỉ nhận REQUESTED. Đường duyệt chưa lặp toàn bộ điều kiện ngày và membership như lúc xin.

Nộp sau khi khóa ENDED chỉ có nhánh qua nếu gia hạn APPROVED còn hiệu lực, rồi vẫn phải vượt guard alumni và các kiểm tra bài. Không tự mở lại toàn khóa. Nguồn [AssignmentExtensionService · dòng 50](../../../src/main/java/com/example/english_app/service/course/AssignmentExtensionService.java#L50), [AssignmentExtensionService · dòng 146](../../../src/main/java/com/example/english_app/service/course/AssignmentExtensionService.java#L146).

### Tác động lên cá nhân hóa

Sự kiện `ASSIGNMENT_GRADED` có sourceRef gồm submissionId và gradingRevision. ProgressSnapshotConsumer, MilestoneConsumer và TodayPlanInvalidationConsumer nhận nó. LearnerModelConsumer không nhận nó. Kết quả luyện tập gốc đã có sự kiện riêng đi vào mô hình. Không khẳng định điểm giáo viên override được dùng để tính lại Elo.

Nguồn [LearningActivityEvents · dòng 187](../../../src/main/java/com/example/english_app/service/adaptive/event/LearningActivityEvents.java#L187), [LearnerModelConsumer · dòng 15](../../../src/main/java/com/example/english_app/service/adaptive/learner/LearnerModelConsumer.java#L15), [ProgressSnapshotConsumer · dòng 25](../../../src/main/java/com/example/english_app/service/adaptive/progress/ProgressSnapshotConsumer.java#L25), [sequence chấm bài](../sequence/03-assignment-grading.md).

**Câu trả lời nói.** Em giữ riêng điểm tự động và điểm cuối cùng, lưu người sửa và revision. Giáo viên có thể điều chỉnh nhưng retry cùng dữ liệu không tạo lần chấm mới. Sự kiện chấm cập nhật báo cáo và kế hoạch, còn mô hình năng lực hiện nhận kết quả luyện tập gốc. Em chưa triển khai cơ chế hiệu chỉnh lại Elo theo mọi lần override.

## UC06 — Theo dõi học viên và nhận xét

TeacherDashboardService giới hạn scope theo khóa giáo viên phụ trách. TeacherStudentProgressService gọi requireStudentViewer trước tổng hợp dữ liệu. Dashboard nguy cơ dùng ngưỡng nghiệp vụ như không học 5 ngày, điểm trung bình dưới 50 với tối thiểu hai bài được chấm, hoặc từ hai lần trễ/thiếu trong cửa sổ. Đây là heuristic, không phải mô hình ML dự báo bỏ học.

Nguồn [TeacherDashboardService · dòng 65](../../../src/main/java/com/example/english_app/service/course/TeacherDashboardService.java#L65), [TeacherDashboardService · dòng 99](../../../src/main/java/com/example/english_app/service/course/TeacherDashboardService.java#L99), [TeacherStudentProgressService · dòng 48](../../../src/main/java/com/example/english_app/service/course/TeacherStudentProgressService.java#L48).

Scheduler sinh nhận xét theo tuần, khối bốn tuần và cuối khóa cho phạm vi PRO_MAX. CourseReviewService quản lý PENDING → DRAFT → PUBLISHED. Sinh AI chỉ là nháp, giáo viên xem lại và publish khi rating/comment hợp lệ. PUBLISHED không bị sửa như nháp và student chỉ đọc bản công bố. Đường công bố yêu cầu điểm tổng 1–5 và nhận xét có chữ. Trong biểu mẫu chỉnh sửa của Web, nút lưu và công bố gửi PUT rồi mới gọi publish. Web còn có thao tác công bố trực tiếp một bản đã đủ dữ liệu. Nếu bước công bố thất bại sau khi PUT đã thành công thì bản nháp vẫn còn. [publishReview · dòng 117](../../../src/main/java/com/example/english_app/service/course/CourseReviewService.java#L117). [Hai thao tác của biểu mẫu · dòng 446](../../../../english-app-frontend/src/components/courses/CourseReviewsTab.tsx#L446), [Công bố trực tiếp · dòng 143](../../../../english-app-frontend/src/components/courses/CourseReviewsTab.tsx#L143).

AiCourseReviewService gọi AiTextService.generateFinalFeedback, có fallback theo quy tắc khi lỗi. Tuy nhiên aiDraft vẫn true cả khi fallback, nên không dùng trường này để chứng minh model ngoài đã sinh văn bản. StatsSnapshot giữ căn cứ kỳ, không có nghĩa luôn cập nhật theo mọi thay đổi sau đó.

Nguồn [CourseReviewScheduler · dòng 53](../../../src/main/java/com/example/english_app/scheduler/CourseReviewScheduler.java#L53), [CourseReviewService · dòng 117](../../../src/main/java/com/example/english_app/service/course/CourseReviewService.java#L117), [AiCourseReviewService · dòng 38](../../../src/main/java/com/example/english_app/service/course/AiCourseReviewService.java#L38), [CourseReviewsTab · dòng 31](../../../../english-app-frontend/src/components/courses/CourseReviewsTab.tsx#L31).

Thông báo publish được enqueue cùng giao dịch. Lỗi push sau commit không rollback nhận xét. Cần phân biệt nhận xét của AI, bản đã được giáo viên duyệt và kết quả đánh giá chất lượng nhận xét bởi nghiên cứu độc lập. Loại thứ ba chưa có bằng chứng đầy đủ.

**Câu trả lời nói.** Dashboard tổng hợp bằng chứng học tập trong phạm vi giáo viên được xem. Cảnh báo nguy cơ là ngưỡng quy tắc để hỗ trợ chú ý, không phải chẩn đoán. AI có thể soạn nháp nhận xét, nhưng giáo viên quyết định công bố. Em chưa dùng nhãn aiDraft để khẳng định tất cả bản nháp đều được provider sinh vì còn đường fallback.
