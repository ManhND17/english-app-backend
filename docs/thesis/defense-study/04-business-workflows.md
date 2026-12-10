# Các luồng nghiệp vụ chính

## Cách đọc

**MUST KNOW** cho các luồng 1–6 và 10–18. **SHOULD KNOW** cho 7–9. Mỗi mục nêu mục tiêu, vai trò, điều kiện, đường thực thi, dữ liệu và phục hồi. API có tiền tố `/api/v1` trừ khi ghi đủ. Các actor thực hiện ở phiên riêng, đặc biệt học viên gửi đơn và Admin duyệt không cùng request.

## 1. Đăng ký, đăng nhập và phân quyền

Học viên tạo tài khoản để có trạng thái cá nhân. Màn hình xác thực Mobile gọi `AuthController → AuthService → UserRepository`, cùng OtpService, PasswordEncoder và Redis. Đăng ký tạo yêu cầu OTP, xác minh mới hoàn tất tài khoản. Login kiểm tra mật khẩu và trạng thái rồi cấp access/refresh token. Đổi mật khẩu tăng token version. OAuth2 dùng code trao đổi một lần.

Trước khi dùng chức năng, tài khoản phải hợp lệ. Sau login, request dùng bearer access token và bị kiểm tra vai trò cùng quyền trên đối tượng. OTP sai, hết hạn, tài khoản vô hiệu hoặc token không phù hợp bị từ chối. Không xem giao dịch DB và Redis/email là một giao dịch nguyên tử. Logout xóa refresh binding, không lập tức xóa hiệu lực mọi access token. Câu hỏi thường gặp là tại sao phải kiểm tra account sau khi JWT đã hợp lệ. Trả lời vì trạng thái người dùng có thể đổi sau lúc cấp token. Nguồn [AuthController · dòng 31](../../../src/main/java/com/example/english_app/controller/auth/AuthController.java#L31), [AuthService · dòng 46](../../../src/main/java/com/example/english_app/service/auth/AuthService.java#L46), [ActiveAccountFilter · dòng 28](../../../src/main/java/com/example/english_app/security/filter/ActiveAccountFilter.java#L28).

## 2. Khảo sát và đánh giá đầu vào

Học viên ở PlacementTestView thực hiện `OnboardingController → PlacementTestService → CatSessionService → PlacementTestSessionRepository`. Các API `/onboarding/placement-test/start`, `submit-answer`, `next-question`, `complete` quản lý phiên thuộc người gọi. Hệ thống chọn câu tiếp theo từ lịch sử, lưu câu trả lời rồi hoàn tất kết quả và đưa yêu cầu tạo lộ trình vào hàng đợi.

Tiền điều kiện là người dùng STUDENT và phiên hợp lệ. Hậu điều kiện là kết quả gắn tài khoản, không phải chứng chỉ CEFR. Nhánh skip sau khảo sát đặt A1, điểm nền 20 cho năm kỹ năng, ghi isPlacementSkipped=true rồi đưa việc sinh roadmap vào hàng đợi. [skipTest · dòng 111](../../../src/main/java/com/example/english_app/service/onboarding/PlacementTestService.java#L111). Phát âm dùng đường gửi audio riêng, có claim trước gọi provider và ghi kết quả sau. Retry không được thay đổi chủ phiên. Câu hỏi khó là tại sao điểm trong lúc thi khác kết quả cuối. Vì EAP band và band có khối lượng hậu nghiệm lớn nhất là hai phép tổng hợp khác nhau. Nguồn [PlacementTestService · dòng 72](../../../src/main/java/com/example/english_app/service/onboarding/PlacementTestService.java#L72), [CatSessionService · dòng 47](../../../src/main/java/com/example/english_app/service/assessment/CatSessionService.java#L47), [PronunciationService · dòng 21](../../../src/main/java/com/example/english_app/service/onboarding/PronunciationService.java#L21), [CatScoreCalculator · dòng 25](../../../src/main/java/com/example/english_app/service/assessment/CatScoreCalculator.java#L25).

## 3. Hồ sơ và ước lượng kỹ năng

Màn hình tiến độ gọi `AdaptiveLearningController.profile → LearnerProfileService.getProfile`. Hồ sơ được tạo khi cần qua `ensureProfile`. Sau hoạt động, `LearningEventProcessor → LearnerModelConsumer → LearnerProfileService → SkillMasteryModels` cập nhật learner_profiles, learner_skill_states, knowledge_states hoặc item_difficulties.

Chỉ sự kiện được hỗ trợ mới làm đổi năng lực. Placement khởi tạo, bài nhị phân dùng Elo, điểm nói/phát âm dùng Kalman, từ vựng dùng recall FSRS. Consumer chạy trong transaction xử lý sự kiện, có version và retry thay vì giả định cập nhật tức thời. Khi chưa có dữ liệu, giá trị khởi tạo phải được phân biệt với quan sát. Câu hỏi “sửa điểm có cập nhật lại năng lực không” được trả lời là không qua consumer hiện tại. Nguồn [LearnerProfileService · dòng 48](../../../src/main/java/com/example/english_app/service/adaptive/learner/LearnerProfileService.java#L48), [LearnerModelConsumer · dòng 15](../../../src/main/java/com/example/english_app/service/adaptive/learner/LearnerModelConsumer.java#L15), [SkillMasteryModels · dòng 41](../../../src/main/java/com/example/english_app/service/adaptive/learner/SkillMasteryModels.java#L41).

## 4. Lộ trình cá nhân

RoadmapPage gọi `OnboardingController.getRoadmap/getRoadmapStatus`. Khi có kết quả thích hợp, `RoadmapJobService.requestNewVersion → RoadmapGenerationJobRepository`; worker sử dụng `RoadmapGenerationService`, lưu phiên bản và snapshot qua `markReady`.

Đầu vào gồm CEFR, mục tiêu, focus và thư viện nội dung. Lộ trình đang tạo chưa phải lộ trình sẵn sàng. Thiếu nội dung có fallback hoặc bỏ module, không bịa bài mới. Job lỗi lưu trạng thái để retry. Phiên bản cũ được phân biệt với phiên bản hiện hành. Không có cập nhật tuần sau mọi bài luyện. Câu hỏi vì sao không dùng LLM để quyết định toàn bộ có thể trả lời rằng quy tắc hiện tại cho kết quả kiểm tra được và dùng nội dung tồn tại. Đây là diễn giải kỹ thuật. Nguồn [RoadmapJobService · dòng 59](../../../src/main/java/com/example/english_app/service/onboarding/RoadmapJobService.java#L59), [RoadmapGenerationService · dòng 35](../../../src/main/java/com/example/english_app/service/onboarding/RoadmapGenerationService.java#L35).

## 5. Kế hoạch ngày

`TodayPlanPage → TodayPlanCubit → API → AdaptiveLearningController.today → TodayPlanService.getTodayPlan → TodayPlanRepository/TodayPlanItemRepository`. Service lấy candidate từ các TodayPlanCandidateSource, chấm qua RecommendationScorer và lưu kế hoạch theo ngày.

Người học phải có quyền với nội dung. Ngân sách được chuẩn hóa, hồ sơ và lộ trình tác động lựa chọn. Mục đã hoàn tất hoặc đang làm được bảo toàn khi refresh phù hợp. Input hash, freshness và sự kiện làm cũ kế hoạch quyết định tính lại. Đường tính lại khóa user rồi lấy plan theo ngày/múi giờ để cập nhật. @Retryable cho phép tối đa hai lần thử đối với hai loại lỗi optimistic được khai báo. Ngân sách ngoài 5–120 phút trả INVALID_REQUEST. Candidate thiếu navigation hoặc không còn việc phải làm bị loại. P0/P1 có thể vượt budget. Câu hỏi “có bảo đảm tối ưu không” phải trả lời là lựa chọn tham lam có ràng buộc, không phải nghiệm tối ưu toàn cục. Nguồn [TodayPlanPage._open · dòng 51](../../../../nexlingo/lib/features/adaptive_learning/presentation/pages/today_plan_page.dart#L51), [TodayPlanService · dòng 90](../../../src/main/java/com/example/english_app/service/adaptive/recommendation/TodayPlanService.java#L90), [RecommendationScorer · dòng 117](../../../src/main/java/com/example/english_app/service/adaptive/recommendation/RecommendationScorer.java#L117).

## 6. Luyện tập kỹ năng và đánh giá cuối

Màn hình bài kỹ năng gọi `SkillExerciseController → SkillExerciseService.start/submit → SkillExerciseAttemptRepository/SkillExerciseAttemptAnswerRepository`. Người gọi phải được quyền học nội dung. Start tạo attempt, submit kiểm tra đáp án và quyền sở hữu, lưu kết quả rồi phát sự kiện. Một attempt đã nộp không được coi là bài mới qua retry.

Đánh giá cuối dùng `FinalTestController → FinalTestService.eligibility/start/complete`, tái sử dụng CatSessionService và ghi CourseAssessment. Điều kiện đủ khác placement đầu vào. Không gọi final test là khảo sát ngẫu nhiên độc lập nếu chưa có thiết kế nghiên cứu. Lỗi nội dung hoặc phiên không hợp lệ trả lỗi, người dùng đọc lại kết quả đã ghi trước khi gửi lại. Nguồn [SkillExerciseService · dòng 151](../../../src/main/java/com/example/english_app/service/practice/SkillExerciseService.java#L151), [FinalTestService · dòng 70](../../../src/main/java/com/example/english_app/service/assessment/FinalTestService.java#L70).

## 7. Từ vựng và ôn cách quãng

RoundWordsPage phục vụ luyện từ theo vòng. Luồng ôn mới dùng `VocabularyReviewController → VocabularyReviewService.start/answer/complete → các repository review và StudentVocabularyProgress`. Mỗi từ kết thúc qua `finishWord → WordMemory.review → Fsrs`. Tiền điều kiện gồm quyền sở hữu phiên, phiên chưa hết hạn, vị trí câu phù hợp.

Phiên chuyển IN_PROGRESS sang COMPLETED hoặc EXPIRED. Lưu đáp án, hint, rating, stability, difficulty, bằng chứng gõ/sử dụng và lịch ôn. Trả lời đúng có gợi ý không mặc nhiên tăng bằng chứng tự gõ. Nhấn lặp không được tạo bằng chứng mới ngoài quy tắc thời gian. Thành thạo cần S đủ lớn cùng bằng chứng, không chỉ số lần học. Nguồn [VocabularyReviewService · dòng 248](../../../src/main/java/com/example/english_app/service/vocabulary/review/VocabularyReviewService.java#L248), [WordMemory · dòng 54](../../../src/main/java/com/example/english_app/service/adaptive/model/WordMemory.java#L54) và [giải thích thuật toán](05-adaptive-learning-and-ai.md).

## 8. Tutor và RAG

`TutorChatPage → TutorController.sendMessage → TutorChatService.send → TutorOrchestrator.start` cùng các store hội thoại và `KnowledgeRetriever → KbChunkStore`. Người dùng cần quyền/quota, hội thoại thuộc mình. Hệ thống lưu yêu cầu, truy xuất nguồn hợp lệ, gọi LLM, kiểm tra cấu trúc/trích dẫn rồi lưu đầu ra. Service trả ID hai tin cùng trạng thái STREAMING sau khi lưu cặp tin trong transaction. Cùng clientMessageId trả lại cặp đã tạo. [send · dòng 137](../../../src/main/java/com/example/english_app/service/tutor/TutorChatService.java#L137).

AiMessage có STREAMING, COMPLETED, CANCELLED, FAILED. Client message ID chống tạo tin trùng. Redis lock và giới hạn hoạt động tránh gửi đồng thời vượt quy tắc. Khi embedding lỗi có nhánh truy xuất keyword, nhưng provider trả lời vẫn có thể lỗi. Mất realtime có thể đọc lại tin. Một citation hợp lệ không chứng minh mọi phát biểu được nguồn hỗ trợ. Nguồn [TutorController · dòng 105](../../../src/main/java/com/example/english_app/controller/tutor/TutorController.java#L105), [TutorOrchestrator · dòng 43](../../../src/main/java/com/example/english_app/service/tutor/TutorOrchestrator.java#L43), [KnowledgeRetriever · dòng 22](../../../src/main/java/com/example/english_app/service/tutor/KnowledgeRetriever.java#L22), [TutorAnswerVerifier · dòng 22](../../../src/main/java/com/example/english_app/service/tutor/TutorAnswerVerifier.java#L22).

## 9. Hội thoại nói và phát âm

SpeakingPage gọi `SpeakingSessionController.start/audio/end/report`. SpeakingWorker xử lý job, SpeakingTranscriber lấy transcript, SpeakingAiClient sinh phản hồi và đánh giá, TTS tạo âm thanh. AudioMetricsService bổ sung đặc trưng tín hiệu. Mỗi phiên và lượt phải thuộc người dùng, retry dùng định danh và trạng thái job. Khi nhận audio, controller trả HTTP 202. SpeakingSessionService.processUserAudio kiểm owner, kích thước và Idempotency-Key, rồi SpeakingStore.submit ghi lượt. Tệp nguồn trong DB cho phép worker tiếp tục khi upload bản sao Cloudinary lỗi. [processUserAudio · dòng 66](../../../src/main/java/com/example/english_app/service/speaking/SpeakingSessionService.java#L66).

Luồng API có audio-input, text-input, SSE và retry. Azure STT được ưu tiên khi cấu hình/audio phù hợp, Gemini có nhánh fallback. Không có lời hứa mọi audio đều thành công. Báo cáo chỉ sẵn sau xử lý, lỗi cần giữ trạng thái thật thay vì phát điểm giả. Phát âm placement dùng PronunciationService và kết quả provider riêng. Câu hỏi “điểm nói là khách quan tuyệt đối không” được trả lời là ước lượng phụ thuộc rubric, transcript và model. Nguồn [SpeakingSessionController · dòng 67](../../../src/main/java/com/example/english_app/controller/speaking/SpeakingSessionController.java#L67), [SpeakingWorker · dòng 31](../../../src/main/java/com/example/english_app/service/speaking/SpeakingWorker.java#L31), [SpeakingTranscriber · dòng 28](../../../src/main/java/com/example/english_app/service/speaking/SpeakingTranscriber.java#L28).

Bài luyện một từ IPA đi qua IpaController.practice(exampleWordId, audio) → IpaPronunciationServiceImpl.assess → IpaExampleWordRepository và AudioAssessmentPort. Khi có kết quả hợp lệ, IpaPronunciationStore.recordAssessmentResult lưu log và phát sự kiện phát âm. Thiếu tiếng nói hoặc provider không chấm được dẫn đến lỗi riêng. [practice · dòng 146](../../../src/main/java/com/example/english_app/controller/ipa/IpaController.java#L146), [assess · dòng 58](../../../src/main/java/com/example/english_app/service/ipa/IpaPronunciationServiceImpl.java#L58), [IpaPronunciationStore · dòng 72](../../../src/main/java/com/example/english_app/service/ipa/IpaPronunciationStore.java#L72).

## 10. Mua gói

`PremiumPage → BillingCubit → GoogleBillingStore` mở Play, nhận callback, gọi `GooglePlayBillingController.verify → GooglePlayBillingService.verify → GooglePlayClient → StoreSubscriptionSync.applyGoogle`. Lưu store_subscriptions, user_subscriptions và store_orders khi đủ điều kiện.

Mua thành công ở SDK chưa đủ cấp quyền. Token được xác minh, đối chiếu owner/product và trạng thái. Đồng bộ DB ở transaction riêng, acknowledge sau đó. Callback Pub/Sub là phiên độc lập với UI, có xác thực và chống lặp. Restore và reconcile phục hồi khi mất callback. iOS chưa có đường tương ứng hoàn chỉnh. Nguồn [GooglePlayBillingService · dòng 77](../../../src/main/java/com/example/english_app/service/subscription/googleplay/GooglePlayBillingService.java#L77), [StoreSubscriptionSync · dòng 74](../../../src/main/java/com/example/english_app/service/subscription/googleplay/StoreSubscriptionSync.java#L74) và [sequence thanh toán](../sequence/01-subscription-payment.md).

## 11. Gửi và duyệt tham gia

`ClassroomsPage → ClassroomRemoteDataSource → StudentCourseController.requestEnrollment → EnrollmentCommandService.createRequest` ghi PENDING. Admin Web qua EnrollmentRequestsPage/EnrollmentRequestPanel gửi approve đến AdminEnrollmentController và `approveRequest`.

Student cần account, plan, course, thời gian và hạn mức yêu cầu hợp lệ. Approval kiểm tra lại rồi cập nhật course_students ACTIVE và request APPROVED trong cùng transaction. Reject cần lý do, hủy chỉ request của mình còn mở. Khóa course rồi request bảo vệ chỗ cuối. WAITLISTED chưa được tự nhận vào khóa. Nguồn [EnrollmentCommandService · dòng 45](../../../src/main/java/com/example/english_app/service/course/EnrollmentCommandService.java#L45), [EnrollmentCommandService · dòng 97](../../../src/main/java/com/example/english_app/service/course/EnrollmentCommandService.java#L97), [sequence tham gia](../sequence/02-course-enrollment-approval.md).

## 12. Học khóa theo tuần

ClassroomsPage mở phần tuần, gọi `StudentCourseWeekController → CourseWeekService.getPublishedWeekDetailsForStudent → CourseWeekRepository/CourseWeekActivityRepository`. Học viên đọc tuần PUBLISHED, mở nội dung, bài liên kết, tài liệu hoặc join-live.

Service kiểm tra viewer/alumni theo trạng thái khóa. URL họp không được phát ra vô điều kiện qua nội dung tuần. Tuần DRAFT không thành nội dung học viên. Số liệu hoàn thành lấy từ bài nộp/điểm danh phù hợp, không chỉ từ click mở trang. Ranh giới truy cập khóa ENDED chưa hoàn toàn đồng nhất với API course detail, cần trình bày như hạn chế UX. Nguồn [CourseWeekService · dòng 94](../../../src/main/java/com/example/english_app/service/course/CourseWeekService.java#L94), [CourseStudentService · dòng 293](../../../src/main/java/com/example/english_app/service/course/CourseStudentService.java#L293).

## 13. Soạn và công bố nội dung

Web WeeklyPlanTab gọi `CourseWeekController → CourseWeekService/CourseActivityService → repository tuần/hoạt động`. Upload tài liệu qua `TeachingMaterialController → TeachingMaterialService → CloudinaryService + TeachingMaterialRepository`. Actor phải đúng vai trò và chủ thể được phép quản lý.

Publish qua CourseWeekPublishService khóa tuần, kiểm tra khóa chưa ENDED, có nội dung, tạo hoặc nối assignment cho hoạt động có thể chấm. Bài đã có submission không bị thay nội dung và thời hạn qua republish. Upload tệp và DB không có rollback chung. Câu hỏi “đổi bài sau khi học viên nộp có làm mất lịch sử không” cần trả lời theo đường sửa cụ thể. Nguồn [WeeklyPlanTab · dòng 54](../../../../english-app-frontend/src/components/courses/WeeklyPlanTab.tsx#L54), [CourseWeekPublishService · dòng 53](../../../src/main/java/com/example/english_app/service/course/CourseWeekPublishService.java#L53), [TeachingMaterialService · dòng 100](../../../src/main/java/com/example/english_app/service/course/TeachingMaterialService.java#L100).

## 14. Giao, nộp và chấm bài

Web AssignmentFormModal gọi TeacherAssignmentController và AssignmentService. Mobile hoàn tất hoạt động rồi gọi StudentAssignmentController và `AssignmentSubmissionService.submitAssignment`. Giáo viên dùng SubmissionGradingPage/GradeSubmissionModal để `gradeSubmission`.

Bài nộp phải đúng người, đúng nội dung, thời điểm và result chưa dùng sai phạm vi. Có autoScore cho module phù hợp, vocabulary không tự suy ra điểm số. GRADED không cho học viên nộp lại. Chấm thật tăng revision và phát sự kiện, chấm y hệt không tăng. Khóa assignment rồi submission bảo vệ đồng thời. Nguồn [AssignmentReferenceService · dòng 80](../../../src/main/java/com/example/english_app/service/course/AssignmentReferenceService.java#L80), [AssignmentSubmissionService · dòng 210](../../../src/main/java/com/example/english_app/service/course/AssignmentSubmissionService.java#L210), [sequence bài tập](../sequence/03-assignment-grading.md).

## 15. Xin gia hạn

Mobile gửi `StudentAssignmentController.requestExtension → AssignmentExtensionService.requestExtension → AssignmentExtensionRepository`. Giáo viên duyệt hoặc từ chối qua TeacherAssignmentExtensionController. Chỉ thành viên đang đủ quyền, khóa chưa kết thúc, có deadline gốc, gửi trước khi quá deadline gốc và ngày xin nằm trong giới hạn mới được yêu cầu.

REQUESTED chuyển APPROVED hoặc REJECTED. REJECTED có thể xin lại nếu vẫn đủ điều kiện, APPROVED/REQUESTED không tạo thêm yêu cầu. Duyệt khóa bản ghi gia hạn. Service duyệt kiểm tra quyền/trạng thái nhưng không lặp đầy đủ kiểm tra thời gian lúc xin. Khóa kết thúc vẫn có nhánh nộp với gia hạn đã duyệt còn hiệu lực, không đồng nghĩa được xin gia hạn mới sau kết thúc. Nguồn [AssignmentExtensionService · dòng 50](../../../src/main/java/com/example/english_app/service/course/AssignmentExtensionService.java#L50), [AssignmentExtensionService · dòng 146](../../../src/main/java/com/example/english_app/service/course/AssignmentExtensionService.java#L146).

## 16. Theo dõi và nhận xét

Web StudentDetailPage và dashboard gọi `TeacherStudentController → TeacherStudentProgressService.getProgress`, `TeacherDashboardController → TeacherDashboardService`. Giáo viên chỉ xem học viên thuộc phạm vi, admin theo guard được phép. Dữ liệu từ hồ sơ, kết quả, hoạt động ngày và lịch sử, thiếu dữ liệu được phân biệt với điểm 0.

CourseReviewScheduler sinh kỳ PENDING. CourseReviewsTab gọi CourseReviewService để tạo nháp AI, sửa và publish. PUBLISHED cần rating/comment hợp lệ và học viên chỉ đọc bản công bố. AI lỗi có fallback theo quy tắc, giáo viên vẫn chịu trách nhiệm. Publish lưu và enqueue notification, gửi thất bại không làm nhận xét biến mất. Nguồn [StudentDetailPage · dòng 51](../../../../english-app-frontend/src/pages/StudentDetailPage.tsx#L51), [TeacherStudentProgressService · dòng 48](../../../src/main/java/com/example/english_app/service/course/TeacherStudentProgressService.java#L48), [CourseReviewService · dòng 117](../../../src/main/java/com/example/english_app/service/course/CourseReviewService.java#L117).

## 17. Lịch live và điểm danh

Web tạo lịch qua `TeacherLiveSessionController → CourseLiveScheduleService.applyRecurringSchedule`. Service kiểm tra plan PRO_MAX, quyền lập lịch và xung đột khóa/giáo viên, trả danh sách áp dụng hoặc bỏ qua. Việc kiểm tra bằng truy vấn không phải bằng chứng loại mọi race tạo lịch đồng thời.

Mobile join qua `StudentLiveSessionController → joinLiveSession → CourseWeekActivityRepository/CourseLiveAttendanceRepository`. Cần tuần công bố, buổi chưa hủy, quyền học còn hiệu lực và trong cửa sổ thời gian. Khóa hoạt động, unique theo cặp chống điểm danh trùng. Nhấn lại trả bản đã ghi. Câu hỏi “biết học viên học đủ giờ không” phải trả lời chưa, thời gian đang dựa trên lịch. Nguồn [CourseLiveScheduleService · dòng 40](../../../src/main/java/com/example/english_app/service/course/CourseLiveScheduleService.java#L40), [CourseLiveScheduleService · dòng 124](../../../src/main/java/com/example/english_app/service/course/CourseLiveScheduleService.java#L124).

## 18. Thông báo và tiến độ

Sau nghiệp vụ, NotificationOutboxService ghi ý định gửi. Worker chuyển thành thông báo và truyền realtime/push theo đường đã triển khai. Với học tập, LearningEventOutboxService → LearningEventProcessor → ProgressSnapshotConsumer/MilestoneConsumer/TodayPlanInvalidationConsumer cập nhật dữ liệu dẫn xuất.

Tiền điều kiện là nghiệp vụ chính đã hợp lệ. Hậu điều kiện của commit là dữ liệu chính và ý định xử lý được ghi, không phải thiết bị đã nhận push. Lỗi gửi được xử lý sau, người dùng đọc lại trạng thái qua API. Progress có thể trễ so với hoạt động vừa hoàn tất. Câu hỏi “mất push có mất bài nộp không” được trả lời là không vì hai ranh giới xử lý tách nhau. Nguồn [NotificationOutboxService · dòng 21](../../../src/main/java/com/example/english_app/service/notification/NotificationOutboxService.java#L21), [ProgressSnapshotConsumer · dòng 15](../../../src/main/java/com/example/english_app/service/adaptive/progress/ProgressSnapshotConsumer.java#L15), [LearningEventProcessor · dòng 18](../../../src/main/java/com/example/english_app/service/adaptive/event/LearningEventProcessor.java#L18).

Khi tải hộp thông báo, NotificationController gọi NotificationService, repository phân trang theo người nhận và thời điểm tạo giảm dần. Khi đánh dấu đã đọc, lệnh cập nhật dùng cả ID thông báo và ID người dùng. [NotificationController · dòng 55](../../../src/main/java/com/example/english_app/controller/notification/NotificationController.java#L55), [NotificationService · dòng 70](../../../src/main/java/com/example/english_app/service/notification/NotificationService.java#L70).
