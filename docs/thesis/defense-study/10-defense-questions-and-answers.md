# Bộ 120 câu hỏi bảo vệ chung

Các câu được xếp từ cơ bản đến phản biện khó. Câu trả lời ngắn dùng để nhớ ý, các mẫu nói mở rộng ở cuối phục vụ trả lời khoảng 20–40 giây. Mỗi câu có nguồn để đối chiếu, không cần đọc tên lớp dài khi nói.

## Cơ bản — MUST KNOW — Hiểu hệ thống

| Mã | Câu hỏi | Ý trả lời | Chứng cứ |
|---|---|---|---|
| Q001 | NexLingo giải quyết vấn đề gì? | Kết nối đánh giá đầu vào, luyện tập cá nhân và quản lý học theo khóa. Chức năng cho thấy mục tiêu này, nhưng chưa có số liệu khảo sát để nói mức độ phổ biến của vấn đề. | [Tổng quan và phạm vi](01-system-overview.md) |
| Q002 | Đối tượng chính là ai? | Học viên dùng Mobile, giáo viên và Admin dùng Web theo phạm vi vai trò. Backend thực thi quyền và trạng thái chung. | [Tổng quan và phạm vi](01-system-overview.md) |
| Q003 | Đóng góp cốt lõi của đồ án là gì? | Vòng phản hồi từ kết quả học đến trạng thái và gợi ý, kết hợp học tự chủ với khóa do giáo viên quản lý. Không nhận các thuật toán kinh điển là phát minh của nhóm. | [LearnerModelConsumer · dòng 15](../../../src/main/java/com/example/english_app/service/adaptive/learner/LearnerModelConsumer.java#L15) |
| Q004 | Tại sao không gọi đây chỉ là ứng dụng quản lý lớp? | Ngoài membership và bài tập, hệ thống có CAT, mô hình kỹ năng, FSRS, gợi ý ngày và tutor có retrieval. Các thành phần này trực tiếp ảnh hưởng hoạt động học tiếp theo. | [RecommendationScorer · dòng 117](../../../src/main/java/com/example/english_app/service/adaptive/recommendation/RecommendationScorer.java#L117) |
| Q005 | Phần nào là AI sinh nội dung? | Tutor, hội thoại, đánh giá ngôn ngữ và nháp nhận xét có lời gọi model. Xếp lịch tuần và duyệt tham gia không tự trở thành AI vì nằm cùng ứng dụng. | [SpeakingAiClient · dòng 522](../../../src/main/java/com/example/english_app/service/speaking/SpeakingAiClient.java#L522) |
| Q006 | Elo có phải deep learning không? | Không. Đây là cập nhật rating theo sai số dự đoán đúng/sai, không có mạng nơ-ron được huấn luyện trong lớp Elo. | [Elo · dòng 22](../../../src/main/java/com/example/english_app/service/adaptive/model/Elo.java#L22) |
| Q007 | CEFR của ứng dụng có phải chứng chỉ? | Không. Đó là phân loại nội bộ từ ngân hàng và quy tắc đánh giá hiện có, chưa thay bài thi được thẩm định độc lập. | [PlacementResultFactory · dòng 85](../../../src/main/java/com/example/english_app/service/onboarding/PlacementResultFactory.java#L85) |
| Q008 | Hai học viên cùng CEFR có khác gợi ý không? | Có thể khác vì từng kỹ năng, mục tiêu, từ đến hạn, roadmap, hạn bài và ngân sách. CEFR chỉ là một biến trong hồ sơ. | [RecommendationScorer · dòng 117](../../../src/main/java/com/example/english_app/service/adaptive/recommendation/RecommendationScorer.java#L117) |
| Q009 | Lộ trình tuần và kế hoạch ngày khác nhau thế nào? | Lộ trình tổ chức nội dung theo phiên bản và mục tiêu. Kế hoạch ngày chọn việc nên làm dựa hồ sơ mới, thời gian và ưu tiên. | [RoadmapGenerationService · dòng 35](../../../src/main/java/com/example/english_app/service/onboarding/RoadmapGenerationService.java#L35) |
| Q010 | Hệ thống có tự huấn luyện LLM không? | Không tìm thấy bằng chứng đào tạo LLM riêng. Có tích hợp provider, xây ngữ cảnh, kiểm tra đầu ra và thực nghiệm model local. | [SpeakingAiClient · dòng 522](../../../src/main/java/com/example/english_app/service/speaking/SpeakingAiClient.java#L522) |
| Q011 | Chức năng nào chưa hoàn chỉnh đáng nói ngay? | Apple IAP chưa có đường mua và xác minh hoàn chỉnh trong phiên bản được đọc. Không dùng dependency để chứng minh chức năng. | [GoogleBillingStore.supported](../../../../nexlingo/lib/features/premium/data/google_billing_store.dart#L25) |
| Q012 | Kết quả đã chứng minh học tốt hơn chưa? | Chưa có đối chứng người học dài hạn. Hiện có kiểm thử phần mềm và thực nghiệm dự đoán/hành vi trên dữ liệu chủ yếu tổng hợp. | [Kết quả thực tế và nguồn gốc](09-testing-and-experiments.md) |

## Cơ bản đến trung bình — MUST KNOW — Nghiệp vụ

| Mã | Câu hỏi | Ý trả lời | Chứng cứ |
|---|---|---|---|
| Q013 | Mua gói có tự động vào khóa không? | Không. Quyền lợi plan là điều kiện tham gia, còn membership cần yêu cầu và quyết định duyệt theo luật. | [EnrollmentCommandService · dòng 97](../../../src/main/java/com/example/english_app/service/course/EnrollmentCommandService.java#L97) |
| Q014 | Tại sao phải xác minh purchase token ở server? | Client không là nguồn có thẩm quyền về thanh toán. Backend đọc purchase từ Google, đối chiếu product, owner và trạng thái trước đồng bộ quyền. | [GooglePlayBillingService · dòng 77](../../../src/main/java/com/example/english_app/service/subscription/googleplay/GooglePlayBillingService.java#L77) |
| Q015 | Hủy gia hạn có mất quyền ngay không? | Không luôn luôn. CANCELED còn phụ thuộc ngày hết hạn và trạng thái entitlement, phải đọc mapping hiện tại. | [StoreSubscriptionSync · dòng 255](../../../src/main/java/com/example/english_app/service/subscription/googleplay/StoreSubscriptionSync.java#L255) |
| Q016 | Ai duyệt đăng ký khóa? | Admin qua AdminEnrollmentController. Giáo viên có thể nhận thông báo, nhưng không thay Admin trong luồng duyệt này. | [AdminEnrollmentController · dòng 34](../../../src/main/java/com/example/english_app/controller/course/AdminEnrollmentController.java#L34) |
| Q017 | Tại sao kiểm tra điều kiện lần nữa khi approve? | Trong thời gian chờ, plan, số chỗ, tài khoản và trạng thái khóa có thể thay đổi. Quyết định phải dùng dữ liệu hiện tại. | [EnrollmentCommandService · dòng 97](../../../src/main/java/com/example/english_app/service/course/EnrollmentCommandService.java#L97) |
| Q018 | WAITLISTED có được học chưa? | Chưa. Nó là yêu cầu chờ, khác membership ACTIVE. Không có cam kết tự động vào khi trống chỗ. | [EnrollmentCommandService · dòng 97](../../../src/main/java/com/example/english_app/service/course/EnrollmentCommandService.java#L97) |
| Q019 | Tuần DRAFT có xuất hiện cho học viên không? | Đường student chỉ trả tuần PUBLISHED và còn kiểm tra quyền xem khóa. | [CourseWeekService · dòng 94](../../../src/main/java/com/example/english_app/service/course/CourseWeekService.java#L94) |
| Q020 | Mọi hoạt động tuần đều sinh bài tập không? | Không. MATERIAL và LIVE_SESSION được bỏ qua khi sinh assignment vì không dùng cùng luồng chấm bài. | [CourseWeekPublishService · dòng 53](../../../src/main/java/com/example/english_app/service/course/CourseWeekPublishService.java#L53) |
| Q021 | Bài quá hạn có luôn bị cấm nộp không? | Không thể kết luận vậy. Service xác định deadline, late và trạng thái theo loại bài. Khóa ENDED có điều kiện riêng về gia hạn còn hiệu lực. | [AssignmentSubmissionService · dòng 118](../../../src/main/java/com/example/english_app/service/course/AssignmentSubmissionService.java#L118) |
| Q022 | Tự chấm và giáo viên chấm có ghi đè lẫn nhau không? | Hệ thống giữ autoScore, score và provenance. Giáo viên có thể override điểm cuối, còn điểm nguồn được phân biệt. | [AssignmentSubmissionService · dòng 210](../../../src/main/java/com/example/english_app/service/course/AssignmentSubmissionService.java#L210) |
| Q023 | AI có tự công bố nhận xét cho học viên không? | Không trong luồng đã đọc. AI tạo nháp, giáo viên cần kiểm tra và publish với dữ liệu hợp lệ. | [CourseReviewService · dòng 117](../../../src/main/java/com/example/english_app/service/course/CourseReviewService.java#L117) |
| Q024 | Click tham gia live chứng minh học đủ buổi không? | Không. Nó tạo điểm danh và cộng thời lượng dự kiến. Chưa có bằng chứng xác minh thời gian hiện diện từ nhà cung cấp cuộc họp. | [CourseLiveScheduleService · dòng 174](../../../src/main/java/com/example/english_app/service/course/CourseLiveScheduleService.java#L174) |

## Trung bình — SHOULD KNOW — Kiến trúc

| Mã | Câu hỏi | Ý trả lời | Chứng cứ |
|---|---|---|---|
| Q025 | Backend là monolith hay microservice? | Các miền nằm trong một Spring Boot application và cùng DB, phù hợp modular monolith. Package riêng không đồng nghĩa dịch vụ độc lập. | [Các lớp và biên triển khai](02-system-architecture-and-design.md) |
| Q026 | Controller có nên chứa luật duyệt ghế cuối không? | Hiện luật ở EnrollmentCommandService để gắn kiểm tra và transaction. Controller nhận HTTP và principal, không giữ trạng thái ghế trong UI. | [EnrollmentCommandService · dòng 97](../../../src/main/java/com/example/english_app/service/course/EnrollmentCommandService.java#L97) |
| Q027 | Tại sao cần DTO ngoài Entity? | DTO giới hạn hợp đồng trả về và validation, tránh xem mô hình persistence là toàn bộ dữ liệu được phép công khai. Mapper chuyển theo trường hợp sử dụng. | [GradeSubmissionRequest · dòng 21](../../../src/main/java/com/example/english_app/dto/request/course/GradeSubmissionRequest.java#L21) |
| Q028 | Repository khác Service thế nào trong đồ án? | Repository truy xuất hoặc khóa dữ liệu. Service kết hợp quyền, trạng thái, điều kiện và thao tác nhiều repository trong transaction. | [EnrollmentCommandService · dòng 97](../../../src/main/java/com/example/english_app/service/course/EnrollmentCommandService.java#L97) |
| Q029 | Mobile quản lý trạng thái bằng gì? | Bloc/Cubit theo tính năng, repository và data source cho API. Ví dụ BillingCubit còn nhận stream SDK nên luồng không chỉ là fetch rồi render. | [TodayPlanPage và BlocBuilder](../../../../nexlingo/lib/features/adaptive_learning/presentation/pages/today_plan_page.dart#L132) |
| Q030 | GetIt và Injectable có vai trò gì? | Nối implementation với phụ thuộc cần dùng, giúp các lớp nhận repository/service thay vì tự tạo toàn bộ phụ thuộc. Đây không phải mô hình học máy. | [GetIt](../../../../nexlingo/lib/app/di/injection.dart#L6), [AppDependencies](../../../../nexlingo/lib/app/app_dependencies.dart#L24) |
| Q031 | Web có backend nghiệp vụ riêng không? | Kho Web là React client gọi Backend qua service và api.ts. Quyết định cấp quyền không nằm ở component hoặc role hiển thị. | [Web API · dòng 6](../../../../english-app-frontend/src/lib/api.ts#L6) |
| Q032 | Vì sao vừa JPA vừa JDBC? | JPA xử lý thực thể nghiệp vụ, KbChunkStore dùng SQL cho vector và full text, queue dùng truy vấn claim chuyên biệt. Lợi ích này là diễn giải từ mã. | [KbChunkStore · dòng 143](../../../src/main/java/com/example/english_app/repository/tutor/KbChunkStore.java#L143) |
| Q033 | WebSocket có thay REST không? | Không. Realtime giúp nhận cập nhật, REST vẫn tạo lệnh và đọc lại trạng thái. Mất kết nối không nên làm mất dữ liệu nghiệp vụ đã commit. | [RealtimeTicketService · dòng 36](../../../src/main/java/com/example/english_app/realtime/RealtimeTicketService.java#L36) |
| Q034 | SSE dùng ở đâu? | SpeakingSessionController có stream-response. Không gọi mọi kênh cập nhật của hệ thống đều là WebSocket. | [SpeakingSessionController · dòng 101](../../../src/main/java/com/example/english_app/controller/speaking/SpeakingSessionController.java#L101) |
| Q035 | Outbox giải quyết vấn đề gì? | Ghi ý định xử lý cùng transaction với nghiệp vụ, rồi worker xử lý sau. Tránh commit dữ liệu chính nhưng quên hoàn toàn việc cần làm tiếp. | [LearningEventOutboxService · dòng 32](../../../src/main/java/com/example/english_app/service/adaptive/event/LearningEventOutboxService.java#L32) |
| Q036 | Tách microservice ngay có chắc tốt hơn không? | Không có benchmark chứng minh điều đó. Nó có thể tăng tính độc lập nhưng kéo theo giao dịch phân tán và vận hành phức tạp. Cần nhu cầu tải cụ thể. | [Các phát hiện đối chiếu](12-critical-review-and-limitations.md) |

## Trung bình đến nâng cao — SHOULD KNOW — Dữ liệu

| Mã | Câu hỏi | Ý trả lời | Chứng cứ |
|---|---|---|---|
| Q037 | Vì sao có cả enrollment_requests và course_students? | Một bảng giữ quá trình xin học, bảng kia giữ tư cách thành viên. Gộp sẽ làm khó phân biệt chờ, bị từ chối và đang học. | [EnrollmentCommandService · dòng 97](../../../src/main/java/com/example/english_app/service/course/EnrollmentCommandService.java#L97) |
| Q038 | Quan hệ nhiều-nhiều học viên–khóa ở đâu? | Qua course_students, có unique course_id/student_id và dữ liệu trạng thái, joinedAt. Đây là entity liên kết có nghiệp vụ. | [CourseStudent · dòng 14](../../../src/main/java/com/example/english_app/entity/course/CourseStudent.java#L14) |
| Q039 | Tại sao migration cũ dùng classes? | V142 đổi sang courses và các cột liên quan. Cần đọc toàn chuỗi migration, không vẽ schema cuối từ một migration cũ. | [V142__rename_classes_to_courses.sql · dòng 3](../../../src/main/resources/db/migration/V142__rename_classes_to_courses.sql#L3) |
| Q040 | Unique có đủ để không vượt số chỗ không? | Không. Unique chặn thành viên trùng, còn capacity là điều kiện tổng hợp. Approval khóa course và đếm lại trước ghi. | [EnrollmentCommandService · dòng 97](../../../src/main/java/com/example/english_app/service/course/EnrollmentCommandService.java#L97) |
| Q041 | Khóa bi quan được dùng ở đâu? | Approval khóa course/request, submit và grade khóa assignment/submission, join-live khóa activity. Mỗi khóa bảo vệ một bất biến cụ thể. | [AssignmentSubmissionService · dòng 210](../../../src/main/java/com/example/english_app/service/course/AssignmentSubmissionService.java#L210) |
| Q042 | Khóa lạc quan ở đâu? | LearnerProfile, LearnerSkillState và TodayPlan có version. TodayPlanService có cơ chế retry xung đột, không thể suy rộng cho mọi bảng. | [TodayPlan · dòng 92](../../../src/main/java/com/example/english_app/entity/adaptive/TodayPlan.java#L92), [TodayPlanService · dòng 81](../../../src/main/java/com/example/english_app/service/adaptive/recommendation/TodayPlanService.java#L81) |
| Q043 | Snapshot có làm dữ liệu dư thừa không? | Có sao chép có chủ đích để giữ căn cứ lịch sử như từ đã giao và thống kê nhận xét. Đánh đổi là dung lượng và quản lý phiên bản. | [AssignmentSubmissionService · dòng 108](../../../src/main/java/com/example/english_app/service/course/AssignmentSubmissionService.java#L108) |
| Q044 | Vì sao giữ autoScore lẫn score? | Để phân biệt kết quả máy với quyết định cuối của giáo viên và phục vụ truy vết override. Gộp sẽ làm mất nguồn gốc. | [AssignmentSubmissionService · dòng 210](../../../src/main/java/com/example/english_app/service/course/AssignmentSubmissionService.java#L210) |
| Q045 | Có chống hai bài nộp của cùng người không? | Có unique assignment/student và khóa service. Các lần cập nhật được xử lý theo trạng thái, đặc biệt GRADED không cho nộp lại. | [AssignmentSubmission · dòng 16](../../../src/main/java/com/example/english_app/entity/course/AssignmentSubmission.java#L16) |
| Q046 | Có thể rollback một tệp Cloudinary bằng SQL rollback không? | Không. Tệp và DB nằm ở hai hệ thống. Cần xử lý bù hoặc dọn tệp nếu muốn giảm nguy cơ mồ côi, chưa mặc nhiên có transaction phân tán. | [TeachingMaterialService · dòng 100](../../../src/main/java/com/example/english_app/service/course/TeachingMaterialService.java#L100) |
| Q047 | Vì sao index vector chưa đủ bảo vệ dữ liệu riêng tư? | Index chỉ phục vụ tìm kiếm. Query vẫn cần scope, owner và quyền khóa để không lấy tài liệu ngoài phạm vi. | [KnowledgeRetriever · dòng 22](../../../src/main/java/com/example/english_app/service/tutor/KnowledgeRetriever.java#L22) |
| Q048 | Scheduler và DB phối hợp chống hai nhận xét cuối khóa thế nào? | Scheduler tra kỳ FINAL chỉ số 1 trước khi tạo. period_index là NOT NULL. Khóa duy nhất bảo vệ cùng cặp khóa–học viên và cùng loại kỳ–chỉ số kỳ kể cả khi hai tiến trình cùng tra trước. | [CourseReviewScheduler · dòng 150](../../../src/main/java/com/example/english_app/scheduler/CourseReviewScheduler.java#L150), [V107__course_reviews.sql · dòng 23](../../../src/main/resources/db/migration/V107__course_reviews.sql#L23) |

## Trung bình đến nâng cao — MUST KNOW — Bảo mật

| Mã | Câu hỏi | Ý trả lời | Chứng cứ |
|---|---|---|---|
| Q049 | JWT hợp lệ có đủ được chấm bài khóa bất kỳ không? | Không. Còn role TEACHER và requireCourseTeacher, kiểm tra submission thuộc đúng assignment/course. | [CourseAccessService · dòng 21](../../../src/main/java/com/example/english_app/service/course/CourseAccessService.java#L21) |
| Q050 | Vì sao cần token version? | Cho phép vô hiệu phiên bản token cũ khi nghiệp vụ thay đổi thông tin bảo mật. Bộ lọc đối chiếu version với user. | [User · dòng 89](../../../src/main/java/com/example/english_app/entity/user/User.java#L89) |
| Q051 | Refresh token có xoay sau mọi lần refresh không? | Đường hiện tại trả access mới và dùng lại refresh hiện tại khi binding/version hợp lệ. Không mô tả thành rotation một lần sử dụng. | [AuthService · dòng 215](../../../src/main/java/com/example/english_app/service/auth/AuthService.java#L215) |
| Q052 | Logout có vô hiệu access token ngay không? | Logout xóa refresh binding. Access token đã cấp còn phụ thuộc expiry, account và version, nên không hứa tất cả access chết ngay. | [AuthService · dòng 254](../../../src/main/java/com/example/english_app/service/auth/AuthService.java#L254) |
| Q053 | Web lưu token ở đâu và đánh đổi là gì? | api.ts dùng localStorage. Thuận tiện cho client nhưng XSS có thể đọc token. Chưa có kết quả pentest để tuyên bố an toàn tuyệt đối. | [Web API · dòng 6](../../../../english-app-frontend/src/lib/api.ts#L6) |
| Q054 | Ẩn nút theo vai trò có đủ không? | Không. Client có thể bị bỏ qua bằng request trực tiếp. Controller và service mới là nơi quyết định quyền. | [SecurityConfig · dòng 52](../../../src/main/java/com/example/english_app/security/config/SecurityConfig.java#L52) |
| Q055 | OAuth2 có đưa token dài hạn qua callback URL không? | Đường hiện có dùng code trao đổi Redis ngắn hạn một lần. Cần phân biệt code đó với access token. | [OAuth2ExchangeCodeService · dòng 29](../../../src/main/java/com/example/english_app/security/oauth2/OAuth2ExchangeCodeService.java#L29) |
| Q056 | Teacher có xem học viên ngoài khóa được không? | Đường theo dõi phải qua requireStudentViewer hoặc scope khóa giáo viên. Không tin studentId client tự gửi. | [CourseAccessService · dòng 101](../../../src/main/java/com/example/english_app/service/course/CourseAccessService.java#L101) |
| Q057 | Tại sao token mua cần gắn owner? | Nếu chỉ biết token mà không kiểm tra owner, có thể gán quyền mua của người khác. StoreSubscriptionSync từ chối owner không khớp. | [StoreSubscriptionSync · dòng 74](../../../src/main/java/com/example/english_app/service/subscription/googleplay/StoreSubscriptionSync.java#L74) |
| Q058 | Pub/Sub dùng JWT người học để xác thực không? | Không. Đây là phiên provider độc lập, có đường OIDC theo cấu hình billing. Không dùng principal của Mobile cho callback. | [GooglePlayBillingService · dòng 105](../../../src/main/java/com/example/english_app/service/subscription/googleplay/GooglePlayBillingService.java#L105) |
| Q059 | Citation hợp lệ có loại được prompt injection không? | Không. Verifier chỉ kiểm tra các điều kiện cấu trúc/source/action cụ thể. Không có bằng chứng chống mọi instruction độc hại trong dữ liệu. | [TutorAnswerVerifier · dòng 22](../../../src/main/java/com/example/english_app/service/tutor/TutorAnswerVerifier.java#L22) |
| Q060 | Có được nói hệ thống đạt chuẩn bảo mật toàn diện không? | Không chỉ từ code và tests hiện có. Cần audit cấu hình runtime, kiểm thử xâm nhập và quản trị dữ liệu trước kết luận rộng. | [Các phát hiện đối chiếu](12-critical-review-and-limitations.md) |

## Nâng cao — MUST KNOW — Thuật toán thích nghi

| Mã | Câu hỏi | Ý trả lời | Chứng cứ |
|---|---|---|---|
| Q061 | IRT 1PL hiện tại tính xác suất ra sao? | p=1/[1+10^((b−θ)/400)]. Chỉ độ khó biến thiên ở phía câu, không có tham số guessing riêng. | [BayesCat · dòng 46](../../../src/main/java/com/example/english_app/service/assessment/cat/BayesCat.java#L46) |
| Q062 | EAP có nghĩa gì? | Là trung bình θ có trọng số posterior trên lưới. Nó khác mức θ có xác suất lớn nhất và khác tỷ lệ câu đúng. | [BayesCat · dòng 75](../../../src/main/java/com/example/english_app/service/assessment/cat/BayesCat.java#L75) |
| Q063 | MEPV chọn câu khó nhất phải không? | Không. Nó chọn câu tối thiểu hóa phương sai hậu nghiệm kỳ vọng trên cả nhánh đúng và sai. | [BayesCat · dòng 85](../../../src/main/java/com/example/english_app/service/assessment/cat/BayesCat.java#L85) |
| Q064 | Prior tác động thế nào khi ít câu? | Prior có ảnh hưởng lớn khi quan sát ít. Trong thí nghiệm prior và generator có cùng trung bình, cần công khai lợi thế phù hợp giả định. | [BayesCat · dòng 14](../../../src/main/java/com/example/english_app/service/assessment/cat/BayesCat.java#L14) |
| Q065 | Staircase trong đồ án là gì? | Baseline tăng hoặc giảm mức câu theo câu trước, dùng để so với Bayesian CAT. Nó đơn giản hơn việc duy trì toàn bộ posterior. | [Mô phỏng và baseline Staircase](../experiments/01-cat.md) |
| Q066 | Elo cập nhật cả người và câu để làm gì? | Sai số y−p tăng năng lực khi đúng ngoài dự kiến và giảm độ khó câu tương ứng. Hai phía có bước cập nhật khác nhau. | [Elo · dòng 22](../../../src/main/java/com/example/english_app/service/adaptive/model/Elo.java#L22) |
| Q067 | K giảm theo số lần làm có bất lợi gì? | Ổn định hơn nhưng có thể phản ứng chậm khi năng lực thật thay đổi. α và β cần đánh giá trên dữ liệu khác phần tuning. | [Elo · dòng 22](../../../src/main/java/com/example/english_app/service/adaptive/model/Elo.java#L22) |
| Q068 | Kalman có làm mean giảm khi nghỉ học không? | Bước predict hiện tăng variance theo số ngày, không giảm mean. Không gọi đây là decay điểm năng lực theo thời gian. | [Kalman · dòng 15](../../../src/main/java/com/example/english_app/service/adaptive/model/Kalman.java#L15) |
| Q069 | R trong Kalman là gì? | Phương sai nhiễu quan sát. Mặc định pronunciation100, speaking144, không phải SD100 và144. | [AdaptiveKalmanProperties · dòng 25](../../../src/main/java/com/example/english_app/config/AdaptiveKalmanProperties.java#L25) |
| Q070 | FSRS stability nghĩa là gì? | Với công thức hiện tại, sau S ngày recall dự đoán bằng 0,9. S không phải số lượt học hoặc thời gian đã học. | [Fsrs · dòng 12](../../../src/main/java/com/example/english_app/service/adaptive/model/Fsrs.java#L12) |
| Q071 | Cần gì để một từ PROFICIENT? | S≥90, typedCorrect≥2 và usageCorrect≥2 sau các điều kiện xét trước. Bằng chứng gõ cách ít nhất 7 ngày, usage tối đa một lần/ngày. | [WordMemory · dòng 78](../../../src/main/java/com/example/english_app/service/adaptive/model/WordMemory.java#L78) |
| Q072 | AHP CR thấp chứng minh trọng số tốt cho học tập chưa? | Chưa. Nó chứng minh mức nhất quán nội bộ của so sánh cặp. Cần đánh giá đầu ra và người học để chứng minh hữu ích. | [AdaptiveEvaluationService · dòng 227](../../../src/main/java/com/example/english_app/service/adaptive/evaluation/AdaptiveEvaluationService.java#L227) |

## Nâng cao — MUST KNOW — Cá nhân hóa và AI

| Mã | Câu hỏi | Ý trả lời | Chứng cứ |
|---|---|---|---|
| Q073 | Điểm RecommendationScorer gồm gì? | Need nhân fit, effect, spacing và priority, rồi chia số phút. Ưu tiên goal, roadmap và deadline nằm trong priority. | [RecommendationScorer · dòng 117](../../../src/main/java/com/example/english_app/service/adaptive/recommendation/RecommendationScorer.java#L117) |
| Q074 | Tại sao targetCorrect là 0,85? | Đó là tham số thiết kế mặc định hiện có. Chưa có bằng chứng trong hồ sơ chứng minh 0,85 tối ưu cho toàn bộ học viên. | [AdaptiveRecommendationProperties · dòng 63](../../../src/main/java/com/example/english_app/config/AdaptiveRecommendationProperties.java#L63) |
| Q075 | Greedy có tối ưu thời gian tuyệt đối không? | Không. Nó chọn theo density và đa dạng, có giới hạn loại/kỹ năng. P0/P1 còn có thể vượt budget. | [RecommendationScorer · dòng 27](../../../src/main/java/com/example/english_app/service/adaptive/recommendation/RecommendationScorer.java#L27) |
| Q076 | Roadmap có dùng daily budget trực tiếp không? | Service lắp tuần hiện chưa dùng budget như TodayPlanService. Không nói mọi cá nhân hóa tuần đều đã tối ưu theo phút. | [RoadmapGenerationService · dòng 35](../../../src/main/java/com/example/english_app/service/onboarding/RoadmapGenerationService.java#L35) |
| Q077 | AHP có tự đổi production config không? | Không. Endpoint trả trọng số, CR và cấu hình đề xuất khi nhất quán. Cần bước áp dụng cấu hình riêng. | [AdaptiveEvaluationService · dòng 227](../../../src/main/java/com/example/english_app/service/adaptive/evaluation/AdaptiveEvaluationService.java#L227) |
| Q078 | Hybrid retrieval kết hợp gì? | Vector và full text được trộn bằng RRF, thêm điều chỉnh/profile/quan hệ theo tùy chọn. ACL vẫn là điều kiện bắt buộc. | [KnowledgeRetriever · dòng 22](../../../src/main/java/com/example/english_app/service/tutor/KnowledgeRetriever.java#L22) |
| Q079 | RRF có phải xác suất liên quan không? | Không. Nó cộng nghịch đảo thứ hạng với hằng 60, tạo điểm xếp hạng không được hiệu chuẩn xác suất. | [KbChunkStore · dòng 169](../../../src/main/java/com/example/english_app/repository/tutor/KbChunkStore.java#L169) |
| Q080 | Tại sao phải lưu embeddingModelId? | Hai vector cùng dimension vẫn có thể thuộc không gian khác. ID mô hình ngăn so sánh sai phiên bản/provider. | [TutorProperties · dòng 138](../../../src/main/java/com/example/english_app/config/TutorProperties.java#L138) |
| Q081 | RAG có bảo đảm không hallucination không? | Không. Có nguồn và verifier giúp kiểm soát nhưng citation đúng ID chưa chứng minh từng mệnh đề đúng nguồn. | [TutorAnswerVerifier · dòng 22](../../../src/main/java/com/example/english_app/service/tutor/TutorAnswerVerifier.java#L22) |
| Q082 | Speaking score là điểm phát âm thuần túy không? | Không. Hội thoại có đánh giá mục tiêu, fluency, intonation và transcript, khác đánh giá phát âm ở bài IPA/placement. | [AssignmentSubmissionService · dòng 182](../../../src/main/java/com/example/english_app/service/course/AssignmentSubmissionService.java#L182) |
| Q083 | Mô hình local thực nghiệm có phải model production không? | Không. Hồ sơ dùng Qwen nhỏ và Whisper tiny.en cho phép chạy offline. Không lấy chất lượng đó gán cho provider đang khai báo. | [Kết quả thực tế và nguồn gốc](09-testing-and-experiments.md) |
| Q084 | Nếu không có dữ liệu thì hệ thống làm gì? | Dùng khởi tạo, default và fallback theo từng module. Phải biểu diễn thiếu bằng chứng, không coi default như quan sát thật. | [LearnerModelConsumer · dòng 15](../../../src/main/java/com/example/english_app/service/adaptive/learner/LearnerModelConsumer.java#L15) |

## Nâng cao — MUST KNOW — Kiểm thử và thực nghiệm

| Mã | Câu hỏi | Ý trả lời | Chứng cứ |
|---|---|---|---|
| Q085 | Backend có bao nhiêu ca đạt cuối cùng? | 1.792/1.801 ca định danh, 9 không đạt, không còn skipped sau chạy bổ sung. Không bỏ lỗi setup khỏi thống kê. | [Nhật ký các lượt kiểm thử](../testing/CH05-ket-qua-kiem-thu.md) |
| Q086 | Mobile đạt ngay lần đầu không? | Không. Lần đầu có lỗi Rive DLL, sau xử lý môi trường riêng và chạy lại đầy đủ mới đạt 3.654/3.654. | [Hai lượt chạy Flutter](../testing/CH05-ket-qua-kiem-thu.md) |
| Q087 | Lint và build Web có phải E2E không? | Không. Chúng kiểm tra quy tắc, kiểu và đóng gói. Chưa chứng minh luồng người dùng qua nhiều hệ thống. | [Kết quả thực tế và nguồn gốc](09-testing-and-experiments.md) |
| Q088 | RMSE và MAE khác gì trong đồ án? | RMSE nhạy với sai số lớn hơn. Chỉ so trong cùng biến/thang, không so RMSE rating CAT với RMSE xác suất Elo như cùng đơn vị. | [Kết quả thực tế và nguồn gốc](09-testing-and-experiments.md) |
| Q089 | AUC cao có đủ nói xác suất chính xác không? | Không. AUC đo thứ tự phân biệt. Log loss, Brier và calibration mới cho thêm thông tin về xác suất. | [Kết quả thực tế và nguồn gốc](09-testing-and-experiments.md) |
| Q090 | Bayesian CAT thắng trong mọi kịch bản chưa? | Mean RMSE tốt hơn trong các báo cáo nhưng mức lợi ích và biến thiên thay đổi. Kịch bản nhiễu kết hợp có lợi ích nhỏ và coverage thấp. | [Bốn kịch bản CAT](../experiments/01-cat.md) |
| Q091 | Kalman có thắng EWMA rõ không? | Không. Khi tuning cân bằng và seed độc lập, chênh rất nhỏ và tùy kỹ năng. Kết luận đúng là cả hai làm trơn hữu ích trong generator. | [Kalman và EWMA](../experiments/02-elo-kalman.md) |
| Q092 | FSRS tốt hơn Fixed7 ở recall cuối kỳ không? | Không trong phép đo đã lưu. FSRS dùng ít lượt hơn nhưng recall cuối kỳ thấp hơn, nên cần trình bày trade-off. | [Lịch ôn và xác suất nhớ](../experiments/03-fsrs.md) |
| Q093 | 100% chọn kỹ năng yếu có phải hiệu quả học 100% không? | Không. Đó là metric hành vi trong fixture bốn candidate, không phải tỷ lệ học viên tiến bộ. | [Thiết kế các tình huống gợi ý](../experiments/04-roadmap-recommendation.md) |
| Q094 | Tại sao tách tuning khỏi test? | Nếu chọn tham số trên cùng dữ liệu báo kết quả sẽ thiên lệch. Hồ sơ có seed phát triển và seed final riêng theo thí nghiệm. | [Kết quả thực tế và nguồn gốc](09-testing-and-experiments.md) |
| Q095 | Có bao nhiêu người chấm speaking và RAG? | Chưa có bộ đánh giá người chấm hoàn tất trong hồ sơ. Manual sheet là mẫu trống, không được biến thành kết quả. | [Bảng chấm mù RAG](../experiments/raw/manual/rag.csv), [Bảng chấm speaking](../experiments/raw/manual/speaking.csv) |
| Q096 | Độ lệch chuẩn qua seed có phải khoảng tin cậy không? | Không. SD mô tả biến thiên lần chạy. CI cần phương pháp ước lượng cụ thể và đơn vị lấy mẫu phù hợp. | [Kết quả thực tế và nguồn gốc](09-testing-and-experiments.md) |

## Nâng cao — SHOULD KNOW — Triển khai và mở rộng

| Mã | Câu hỏi | Ý trả lời | Chứng cứ |
|---|---|---|---|
| Q097 | Backend CI chạy gì? | Workflow dùng Java21, PostgreSQL thử nghiệm và mvn verify. Nó bao gồm bước kiểm thử/kiểm tra được cấu hình trong Maven. | [Backend CI · dòng 43](../../../.github/workflows/ci.yml#L43) |
| Q098 | Tại sao deploy package lại skipTests? | Job test đã là điều kiện trước job build/deploy. Bước đóng gói không chạy lại không đồng nghĩa pipeline không kiểm thử. | [Quan hệ giữa hai job · dòng 46](../../../.github/workflows/deploy.yml#L46) |
| Q099 | Backend triển khai Docker image trong workflow này không? | Không. Đường được đọc deploy JAR lên Azure Web App. Có Dockerfile không chứng minh workflow dùng image. | [Artefact triển khai · dòng 67](../../../.github/workflows/deploy.yml#L67) |
| Q100 | Web có GitHub Actions deploy chưa? | Không tìm thấy workflow đó trong kho. vercel.json chỉ chứng minh rewrite SPA, cần dashboard hoặc log để xác minh deployment Vercel. | [Rewrite của Web](../../../../english-app-frontend/vercel.json), [Script build](../../../../english-app-frontend/package.json#L8) |
| Q101 | Mobile production workflow có publish thật không? | Không. Nó là preflight kiểm tra CI đúng main SHA, chưa build hoặc phát hành public trong Phase1. | [Mobile gate · dòng 20](../../../../nexlingo/.github/workflows/cd-production.yml#L20) |
| Q102 | Closed Testing đã công khai cho mọi người chưa? | Không. Upload AAB ở trạng thái draft trong đường closed testing không tương đương production release. | [Trạng thái bản Closed Testing · dòng 288](../../../../nexlingo/.github/workflows/cd-closed-testing.yml#L288) |
| Q103 | PostgreSQL ở mọi môi trường giống nhau không? | Không. Compose dùng PostgreSQL 15, CI dùng 17, hồ sơ thử nghiệm ghi 16.14. Phải ghi nguồn từng version. | [Kết quả thực tế và nguồn gốc](09-testing-and-experiments.md) |
| Q104 | Nếu chạy nhiều Backend thì AtomicBoolean có đủ khóa worker không? | Không. Nó chỉ có hiệu lực trong một tiến trình. Queue DB claim mới tham gia phối hợp liên tiến trình. | [LearningEventQueueStore · dòng 18](../../../src/main/java/com/example/english_app/repository/adaptive/LearningEventQueueStore.java#L18) |
| Q105 | Redis khóa tutor có giải quyết toàn bộ giới hạn provider không? | Không. Còn quota và concurrency theo instance, timeout và giới hạn provider. Cần đo và phối hợp toàn cụm. | [TutorProperties · dòng 53](../../../src/main/java/com/example/english_app/config/TutorProperties.java#L53) |
| Q106 | Nút thắt nào đáng chú ý? | Khóa assignment, quét scheduler, gọi AI trong transaction và truy vấn vector/ACL. Đây là phân tích tĩnh, chưa có load test xác nhận ngưỡng. | [Các phát hiện đối chiếu](12-critical-review-and-limitations.md) |
| Q107 | Có số liệu uptime hay SLA không? | Chưa có bằng chứng tương ứng trong hồ sơ được đọc. Không dùng file CI để suy ra uptime production. | [Kết quả thực tế và nguồn gốc](09-testing-and-experiments.md) |
| Q108 | Cần gì để tuyên bố triển khai thành công? | Log deployment đúng commit, health check, smoke test các luồng và kiểm tra môi trường. Cấu hình workflow chỉ là một phần chứng cứ. | [Backend deploy · dòng 43](../../../.github/workflows/deploy.yml#L43) |

## Phản biện khó — ADVANCED — Trả lời trung thực

| Mã | Câu hỏi | Ý trả lời | Chứng cứ |
|---|---|---|---|
| Q109 | Nếu hội đồng nói đây chỉ là gọi API thì sao? | Thừa nhận phần sinh ngôn ngữ dùng model ngoài, rồi chỉ rõ trạng thái người học, thuật toán chọn bài, retrieval, kiểm soát dữ liệu và thực nghiệm do nhóm tích hợp. | [Tổng quan và phạm vi](01-system-overview.md) |
| Q110 | Vì sao không train deep learning riêng? | Dữ liệu và mục tiêu giải thích phù hợp mô hình online nhỏ. Đây là lựa chọn phạm vi, không phải bằng chứng deep learning luôn kém hơn. | [LearnerModelConsumer · dòng 15](../../../src/main/java/com/example/english_app/service/adaptive/learner/LearnerModelConsumer.java#L15) |
| Q111 | Điểm đóng góp mới nằm ở đâu nếu thuật toán có sẵn? | Ở thiết kế tích hợp, luồng dữ liệu, liên kết nghiệp vụ và đánh giá có baseline cho hệ thống cụ thể. Không nhận phát minh lý thuyết mới. | [Tổng quan và phạm vi](01-system-overview.md) |
| Q112 | Nếu số liệu mô phỏng đẹp vì generator ưu ái model thì sao? | Công khai giả định, thêm nhiễu và baseline, tách seed và chạy nhạy. Vẫn cần dữ liệu thật để kết luận rộng. | [Kết quả thực tế và nguồn gốc](09-testing-and-experiments.md) |
| Q113 | Tại sao AHP chưa có chuyên gia thật vẫn dùng được? | Có thể kiểm tra correctness và sensitivity bằng ma trận tổng hợp. Không được gọi trọng số đó là đồng thuận chuyên gia PTIT. | [AdaptiveEvaluationService · dòng 227](../../../src/main/java/com/example/english_app/service/adaptive/evaluation/AdaptiveEvaluationService.java#L227) |
| Q114 | Sửa điểm không cập nhật Elo có phải vòng thích nghi bị đứt không? | Vòng vẫn nhận sự kiện luyện tập gốc. Nhưng phản hồi giáo viên chưa hiệu chỉnh trực tiếp mô hình, đây là giới hạn phải nêu. | [LearnerModelConsumer · dòng 32](../../../src/main/java/com/example/english_app/service/adaptive/learner/LearnerModelConsumer.java#L32) |
| Q115 | Một learner tăng điểm có chắc nhờ gợi ý không? | Không. Có luyện thêm, độ khó bài và nhiều yếu tố khác. Cần nhóm đối chứng hoặc thiết kế nhân quả phù hợp. | [Kết quả thực tế và nguồn gốc](09-testing-and-experiments.md) |
| Q116 | Tại sao từ thành thạo vẫn có thể quên? | PROFICIENT là quyết định mô hình tại thời điểm review. Trí nhớ có bất định, stability có thể giảm và trạng thái có thể hạ. | [WordMemory · dòng 56](../../../src/main/java/com/example/english_app/service/adaptive/model/WordMemory.java#L56) |
| Q117 | Có nên bỏ 9 lỗi test vì chỉ là môi trường không? | Không. Phân loại nguyên nhân nhưng vẫn báo không đạt và giữ log, vì chúng giới hạn độ tin cậy của harness hiện tại. | [Kết quả thực tế và nguồn gốc](09-testing-and-experiments.md) |
| Q118 | Kết quả speaking local rất yếu thì bảo vệ thế nào? | Nêu đúng cấu hình nhỏ, failure rate và giới hạn suy rộng. Dùng nó làm bằng chứng cần validator/người chấm, không đổi số hoặc che mẫu lỗi. | [Kết quả speaking và feedback](../experiments/07-speaking-feedback.md) |
| Q119 | Nếu phát hiện bug null score lúc bảo vệ thì sao? | Chỉ rõ điều kiện ở API regrade, tác động và hướng sửa. Không khẳng định Web chắc tái hiện hoặc mọi đường chấm đều sai. | [AssignmentSubmissionService · dòng 270](../../../src/main/java/com/example/english_app/service/course/AssignmentSubmissionService.java#L270) |
| Q120 | Kết luận mạnh nhất hiện được phép là gì? | Hệ thống đã triển khai vòng thích nghi có thể truy vết và phản ứng đúng nhiều điều kiện thử nghiệm, với kết quả so baseline có cả ưu/nhược. Hiệu quả học tập thực địa còn cần kiểm chứng. | [Kết quả thực tế và nguồn gốc](09-testing-and-experiments.md) |

## MUST KNOW — mẫu nói và câu hỏi nối tiếp

### Q003 và Q109 — đóng góp của nhóm

**Nói khoảng 30 giây.** Hệ thống của em không chỉ tạo câu trả lời bằng mô hình ngoài. Nhóm tổ chức kết quả học thành hồ sơ, dùng CAT để đánh giá đầu vào, Elo và Kalman để cập nhật kỹ năng, FSRS cho trí nhớ từ và bộ chọn hoạt động theo thời gian. Nhóm còn nối các kết quả với khóa, bài tập và báo cáo. Đóng góp là tích hợp có kiểm soát và đánh giá, không phải phát minh lại những thuật toán đó.

**Kỹ thuật.** LearningEventProcessor chạy consumer theo loại sự kiện, RecommendationScorer quyết định lựa chọn. **Nguồn** [LearningEventProcessor · dòng 18](../../../src/main/java/com/example/english_app/service/adaptive/event/LearningEventProcessor.java#L18), [RecommendationScorer · dòng 117](../../../src/main/java/com/example/english_app/service/adaptive/recommendation/RecommendationScorer.java#L117). **Hỏi tiếp** một sự kiện cụ thể cập nhật bảng nào. **Tránh** gọi mọi service là AI hoặc nói đã tự train LLM.

### Q017 — kiểm tra lại lúc duyệt

**Nói khoảng 25 giây.** Điều kiện ở lúc gửi đơn chỉ phản ánh thời điểm đó. Đến lúc Admin duyệt, gói có thể hết hạn và người khác có thể chiếm chỗ cuối. Vì vậy service khóa khóa học, khóa yêu cầu và kiểm tra lại trước khi tạo tư cách thành viên. UI không giữ chỗ cho người học và thao tác duyệt không dựa vào số đếm cũ.

**Kỹ thuật.** EnrollmentCommandService.approveRequest đặt khóa course trước request và ghi membership cùng quyết định. **Nguồn** [EnrollmentCommandService · dòng 97](../../../src/main/java/com/example/english_app/service/course/EnrollmentCommandService.java#L97). **Hỏi tiếp** tại sao khóa request riêng chưa đủ. **Tránh** nói một unique membership là đủ chống vượt capacity.

### Q025 — monolith theo miền

**Nói khoảng 25 giây.** Backend hiện là một Spring Boot application chia lớp và miền. Cách này giúp các bước như duyệt tham gia và ghi outbox dùng chung giao dịch. Em mô tả nó là modular monolith, không phải microservice. Khi tăng tải, có thể tách worker hoặc miền có nhu cầu độc lập, nhưng phải giải quyết đồng bộ dữ liệu và vận hành trước.

**Kỹ thuật.** Worker, controller và service cùng kho, dùng transaction/DB chung. **Nguồn** [LearningEventProcessor · dòng 18](../../../src/main/java/com/example/english_app/service/adaptive/event/LearningEventProcessor.java#L18). **Hỏi tiếp** miền nào nên tách đầu tiên và bằng chứng tải. **Tránh** bịa lịch sử rằng nhóm đã benchmark rồi loại microservice.

### Q049 và Q052 — xác thực không phải toàn bộ quyền

**Nói khoảng 30 giây.** JWT chỉ là một phần quyết định. Backend còn kiểm tra tài khoản và token version, vai trò ở controller, rồi quyền với khóa hoặc bài nộp ở service. Vì vậy có token hợp lệ không cho phép giáo viên chấm bài của khóa khác. Logout hiện xóa refresh binding, em không khẳng định mọi access token đã cấp đều mất hiệu lực ngay lập tức.

**Kỹ thuật.** SecurityConfig, ActiveAccountFilter, CourseAccessService và refresh/logout phối hợp. **Nguồn** [SecurityConfig · dòng 52](../../../src/main/java/com/example/english_app/security/config/SecurityConfig.java#L52), [CourseAccessService · dòng 21](../../../src/main/java/com/example/english_app/service/course/CourseAccessService.java#L21), [AuthService · dòng 215](../../../src/main/java/com/example/english_app/service/auth/AuthService.java#L215). **Hỏi tiếp** bị khóa tài khoản khi access còn hạn. **Tránh** nói JWT có chữ ký là đủ phân quyền.

### Q063 — lý do chọn câu theo MEPV

**Nói khoảng 30 giây.** CAT không luôn đưa câu khó hơn sau một câu đúng. Nó duy trì phân bố năng lực rồi thử hai khả năng đúng và sai cho từng candidate. Mỗi nhánh có một phương sai posterior. Thuật toán chọn câu làm phương sai kỳ vọng nhỏ nhất, nên mục tiêu là giảm bất định. Với ngân hàng ít hoặc giả định sai, hiệu quả này vẫn có giới hạn.

**Kỹ thuật.** J=qVđúng+(1−q)Vsai, EAP là trung bình posterior. **Nguồn** [BayesCat · dòng 14](../../../src/main/java/com/example/english_app/service/assessment/cat/BayesCat.java#L14). **Hỏi tiếp** vai trò prior và coverage. **Tránh** đồng nhất MEPV với lấy câu khó nhất.

### Q071 — thành thạo từ vựng

**Nói khoảng 25 giây.** Một từ không thành thạo chỉ vì em bấm nhớ nhiều lần. WordMemory dùng stability cùng bằng chứng tự gõ và dùng từ trong ngữ cảnh. PROFICIENT cần stability ít nhất 90 ngày, hai bằng chứng gõ và hai bằng chứng sử dụng, với giới hạn thời gian để giảm lặp dồn. Đây là trạng thái do mô hình ước lượng và vẫn có thể hạ khi người học quên.

**Kỹ thuật.** level xét LEARNING, REVIEWING trước rồi mới PROFICIENT/MASTERED. **Nguồn** [WordMemory · dòng 56](../../../src/main/java/com/example/english_app/service/adaptive/model/WordMemory.java#L56). **Hỏi tiếp** hint có được tính không. **Tránh** gọi S=90 là đã học 90 ngày.

### Q075 — ngân sách và tối ưu

**Nói khoảng 25 giây.** Bộ gợi ý chấm giá trị theo nhu cầu, độ phù hợp, khoảng cách luyện và ưu tiên, rồi chia thời gian. Nó chọn tham lam và bổ sung đa dạng kỹ năng. Mục khẩn P0/P1 được lấy trước nên có thể vượt ngân sách. Vì vậy em gọi đây là heuristic có ràng buộc, không khẳng định tìm nghiệm tối ưu toán học cho mọi tập hoạt động.

**Kỹ thuật.** breakdown, score, diversified và canAdd là các bước khác nhau. **Nguồn** [RecommendationScorer · dòng 117](../../../src/main/java/com/example/english_app/service/adaptive/recommendation/RecommendationScorer.java#L117). **Hỏi tiếp** vì sao hai mục ngắn có thể tốt hơn một mục dài. **Tránh** nói mọi kế hoạch luôn đúng số phút người dùng nhập.

### Q081 — RAG và độ đúng

**Nói khoảng 30 giây.** RAG tìm nguồn liên quan rồi đưa vào ngữ cảnh để model trả lời có căn cứ hơn. Hệ thống kiểm tra quyền nguồn và source index trong đầu ra. Nhưng trích dẫn một nguồn hợp lệ không bảo đảm câu trả lời diễn giải đúng nguồn đó. Vì vậy em báo riêng retrieval, citation matching và chất lượng phản hồi, còn đánh giá entailment và chuyên gia là phần cần bổ sung.

**Kỹ thuật.** KnowledgeRetriever khác TutorAnswerVerifier, gold-source matching khác entailment. **Nguồn** [KnowledgeRetriever · dòng 22](../../../src/main/java/com/example/english_app/service/tutor/KnowledgeRetriever.java#L22), [TutorAnswerVerifier · dòng 22](../../../src/main/java/com/example/english_app/service/tutor/TutorAnswerVerifier.java#L22). **Hỏi tiếp** một câu trả lời đúng nhưng citation sai chấm thế nào. **Tránh** nói có RAG thì hết hallucination.

### Q091 và Q092 — đọc kết quả bất lợi

**Nói khoảng 30 giây.** Em giữ cả kết quả không ủng hộ thuật toán. Kalman gần tương đương EWMA khi tuning công bằng. FSRS dùng ít lượt ôn hơn nhưng recall cuối kỳ thấp hơn Fixed7 trong generator đã dùng. Những kết quả này giúp xác định điều kiện phù hợp và việc cần hiệu chuẩn, thay vì chọn một chỉ số có lợi rồi kết luận thuật toán luôn tốt hơn.

**Kỹ thuật.** So cùng lịch sử, tách seed và báo SD/CI đúng loại. **Nguồn** [Kết quả thực tế và nguồn gốc](09-testing-and-experiments.md). **Hỏi tiếp** so FSRS ở cùng số lượt và cùng lịch thời gian ra sao. **Tránh** thay tiết kiệm lượt bằng chứng hiệu quả học tập.

### Q114 — grade override và năng lực

**Nói khoảng 25 giây.** Hệ thống ghi revision và sự kiện khi giáo viên thay điểm, nhưng consumer năng lực hiện không nhận ASSIGNMENT_GRADED. Báo cáo và kế hoạch ngày có nhận sự kiện đó. Năng lực vẫn cập nhật từ hoạt động luyện tập gốc. Do vậy em thừa nhận chưa có cơ chế hiệu chỉnh lại mô hình theo toàn bộ lịch sử giáo viên override.

**Kỹ thuật.** So danh sách supports của LearnerModelConsumer với ProgressSnapshotConsumer và TodayPlanInvalidationConsumer. **Nguồn** [LearnerModelConsumer · dòng 15](../../../src/main/java/com/example/english_app/service/adaptive/learner/LearnerModelConsumer.java#L15), [AssignmentSubmissionService · dòng 210](../../../src/main/java/com/example/english_app/service/course/AssignmentSubmissionService.java#L210). **Hỏi tiếp** làm replay có tránh tính đôi không. **Tránh** nói tăng revision đồng nghĩa cập nhật Elo.

### Q117 và Q118 — công bố lỗi

**Nói khoảng 30 giây.** Bộ Backend cuối có 1.792 ca đạt và 9 ca không đạt trên 1.801. Một số lỗi do schema kiểm thử, một assertion do nội dung kỳ vọng, nhưng em vẫn giữ trong thống kê. Speaking local cũng có nhiều đầu ra không đạt validator. Em dùng log để giới hạn kết luận và xác định việc cần làm tiếp, không che lỗi để đạt tỷ lệ đẹp.

**Kỹ thuật.** Hợp nhất theo ca định danh, rerun không tăng mẫu số. **Nguồn** [Kết quả thực tế và nguồn gốc](09-testing-and-experiments.md). **Hỏi tiếp** commit và môi trường của lần chạy. **Tránh** nói suite hiện tại vừa được chạy lại trong nhiệm vụ viết tài liệu.

### Q120 — kết luận đồ án

**Nói khoảng 30 giây.** Kết quả cho thấy hệ thống đã có vòng thích nghi chạy được và có thể truy vết, cùng các thực nghiệm baseline chỉ ra ưu điểm và giới hạn theo điều kiện. Em chưa kết luận học viên tăng trình độ nhờ hệ thống vì chưa có nghiên cứu đối chứng thực địa. Hướng tiếp theo là hiệu chuẩn dữ liệu thật và đo kết quả học tập với thiết kế đánh giá phù hợp.

**Kỹ thuật.** Tách implementation validity, predictive validity và educational effectiveness. **Nguồn** [Kết quả thực tế và nguồn gốc](09-testing-and-experiments.md), [Các phát hiện đối chiếu](12-critical-review-and-limitations.md). **Hỏi tiếp** thiết kế nhóm đối chứng và endpoint chính. **Tránh** đưa learning gain chưa đo vào kết luận.
