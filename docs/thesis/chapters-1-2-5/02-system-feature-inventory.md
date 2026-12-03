# Ma trận chức năng NexLingo

Snapshot ngày 02/12/2026 gồm Mobile ec6cafb với thay đổi working tree, Backend ae35c4c và Web ce6d99e. Các kết luận dưới đây dựa trên source hiện tại. Mã evidence được đăng ký đầy đủ trong [01-evidence-index.md](01-evidence-index.md).

| Module | Actor/platform | Route | Hành vi xác nhận trong mã | Trạng thái | Evidence | Chương |
|---|---|---|---|---|---|---|
| Onboarding, xác thực | Học viên / Mobile | /login, /register, /forgot-password, /onboarding | OTP đăng ký, login/refresh, khảo sát mục tiêu và placement theo session. | CONFIRMED_CODE; mail/OAuth2 CONFIG_DEPENDENT | E-M-401, E-B-403, E-QA-007, E-QA-008 | 1/2/5 |
| Home và today plan | Học viên / Mobile | /home, /today-plan | Lấy plan theo budget, hiển thị hoạt động và cập nhật trạng thái learner. | CONFIRMED_CODE | E-M-401, E-M-405, E-B-401, E-B-402, E-B-119 | 1/2/5 |
| Roadmap | Học viên / Mobile | /roadmap, /roadmap/history | Tạo roadmap theo level/goal, xem tuần và lịch sử version. | CONFIRMED_CODE | E-M-401, E-B-116, E-B-117 | 1/5 |
| Luyện grammar/reading/listening | Học viên / Mobile | /practice/exercises/{skill}, /practice/exercises/start/{id} | Catalog, attempt, submit, history và result. Elo cập nhật từ câu đã chấm. | CONFIRMED_CODE | E-M-404, E-B-413, E-B-108, E-QA-028 | 1/5 |
| Từ vựng, flashcard, review và game | Học viên / Mobile | /learning/vocabulary, /learning/vocabulary/review | Tra topic/từ, ôn theo session, hint, typed answer, known check, FSRS và history. | CONFIRMED_CODE | E-M-401, E-B-414, E-B-111, E-B-113, E-QA-010 | 1/5 |
| Pronunciation và IPA | Học viên / Mobile | /practice/pronunciation/ipa, /practice/pronunciation/minimal-pairs | Library/rule/bookmark/mastery, ghi âm theo example, điểm/phoneme từ Azure. | CONFIG_DEPENDENT | E-M-401, E-B-105, E-B-222, E-QA-012 | 1/2/5 |
| Speaking | Học viên / Mobile | /practice/speaking, /practice/speaking/history/{sessionId} | Scenario hệ thống/cá nhân, STT, hội thoại, kiểm evidence và báo cáo. | CONFIG_DEPENDENT | E-M-401, E-B-131, E-B-132, E-B-134, E-QA-013 | 1/2/5 |
| AI tutor | Học viên / Mobile | /ai-tutor, /ai-tutor/new, /ai-tutor/{id} | Hỏi đáp với retrieval, citation/action và điều hướng học liệu có quyền. | CONFIG_DEPENDENT | E-M-403, E-B-123, E-B-127, E-B-128, E-B-129 | 1/2/5 |
| Progress, league và notification | Học viên / Mobile | /progress, /progress/league, /notifications | Mastery, hoạt động, milestones, bảng xếp hạng và thông báo. | CONFIRMED_CODE; push CONFIG_DEPENDENT | E-M-401, E-B-401, E-M-217, E-QA-022, E-QA-025 | 1/5 |
| Học trong course | Học viên / Mobile | /classrooms/{courseId} | Tuần đã công bố, tài liệu, assignment, join-live, reviews, leaderboard và xin gia hạn. | CONFIRMED_CODE; media/live CONFIG_DEPENDENT | E-M-402, E-M-406, E-QA-018, E-QA-019, E-QA-020, E-QA-026 | 5 |
| Google Play Billing | Học viên / Android | /premium | Query/buy/restore, client verify, đối chiếu product/account, entitlement, RTDN và acknowledge. | CONFIG_DEPENDENT; store run NOT_VERIFIED | E-M-219, E-M-407, E-B-411, E-B-412, E-QA-015, E-QA-016 | 2/5 |
| Web login | Admin, Teacher / Web | login shell và /dashboard | Chấp nhận ADMIN/TEACHER, khôi phục phiên và refresh. Student session bị từ chối. | CONFIRMED_CODE | E-W-204, E-W-203, E-W-401 | 2/5 |
| Admin dashboard | Admin / Web | /dashboard | Users/course/subscription/content KPI, cảnh báo và tutor usage. | CONFIRMED_CODE | E-W-403, E-W-401 | 5 |
| Quản trị course | Admin / Web | /courses, /courses/{id}/students, /courses/{id}/syllabus | Tạo/sửa course, membership, tuần/tài liệu, leaderboard. Reviews xuất hiện với PRO_MAX. | CONFIRMED_CODE | E-W-402, E-W-404, E-B-406, E-B-407, E-B-408 | 5 |
| Course của Teacher và grading | Teacher / Web | /my_courses, /courses/{id}/assignments, /courses/{id}/grading | Course được phân công, giao bài, đọc bài nộp, chấm và xử lý extension. | CONFIRMED_CODE | E-W-402, E-W-405, E-B-406, E-B-409, E-QA-019, E-QA-026 | 5 |
| Nội dung học | Admin, Teacher / Web | /topics, /vocabularies, /questions, /skill-exercises, /ipa, /speaking | Admin quản lý topic/IPA/question bank. Teacher có menu topic/IPA dạng xem, từ vựng/scenario có thao tác theo quyền. | CONFIRMED_CODE | E-W-401 | 2/5 |
| Tutor Web | Admin, Teacher / Web | /tutor | Conversation, citation và tài liệu theo quyền, tích hợp Backend RAG. | CONFIG_DEPENDENT | E-W-401, E-B-128, E-B-129, E-QA-014 | 1/2/5 |
| Kiểm chứng adaptive | Admin / Web | /settings → tab Kiểm chứng mô hình | Sáu panel Elo, Kalman, review, recommendation, CAT và AHP. | CONFIRMED_CODE; kết quả TO_MEASURE | E-W-301, E-W-302, E-W-303, E-B-301 | 1/5 |
| Chat và speaking reports | Admin, Teacher / Web | /chat, /speaking | Chat realtime/polling, scenario và báo cáo phiên luyện nói. | CONFIG_DEPENDENT | E-W-411, E-W-401, E-W-208, E-W-209, E-W-407, E-B-132, E-QA-021 | 2/5 |
| Users/subscription/audit | Admin / Web | /users, /subscriptions, /audit-logs | Trang quản trị tài khoản, gói và nhật ký. Quyền server cần đối chiếu riêng từng thao tác. | CONFIRMED_CODE ở menu/component | E-W-401 | 2/5 |
| Đánh giá cuối roadmap | Học viên / Mobile | /final-assessment, /final-assessment/report/{id} | Eligibility, phiên cuối, report AI/template và tạo roadmap tiếp theo. | CONFIRMED_CODE; feedback AI CONFIG_DEPENDENT | E-M-408, E-M-409, E-B-103, E-B-136, E-QA-023 | 1/5 |
| Enrollment | Học viên Mobile, Admin Web | /classrooms?view=catalog, /classrooms?view=requests; Web /enrollment-requests | Học viên gửi/hủy yêu cầu. Admin approve/reject, membership được xử lý ở Backend. | CONFIRMED_CODE | E-M-406, E-W-406, E-B-404, E-B-405, E-QA-017 | 5 |
| Theo dõi và feedback | Teacher / Web, Học viên / Mobile | /students/{courseId}/{studentId}, /courses/{id}/reviews | Theo dõi vocabulary/pronunciation/speaking/skill/roadmap/test, AI draft và publish review theo course. | CONFIRMED_CODE; AI CONFIG_DEPENDENT | E-W-410, E-W-401, E-W-407, E-W-404, E-W-409, E-B-410, E-B-137, E-QA-020 | 1/5 |
| Profile, settings, announcement | Học viên Mobile; Admin, Teacher Web | Mobile /profile/information, /profile/settings; Web /profile, /announcements | Thông tin cá nhân, theme/language/password, thông báo và nhắc assignment theo role. | CONFIRMED_CODE; delivery CONFIG_DEPENDENT | E-M-401, E-W-401, E-W-408, E-B-403 | 2/5 |

Apple In-App Purchase được khảo sát độc lập. Lockfile có in_app_purchase_storekit, nhưng GoogleBillingStore kiểm Android và client gọi iap/google. Chưa tìm thấy chuỗi StoreKit transaction → Backend verification trong phạm vi adapter premium/controller billing. Trạng thái NOT_FOUND/NOT_VERIFIED, E-M-204, E-M-219, E-M-407, E-B-412.

## Đối chiếu UI → API → service → persistence/provider

| Luồng | Client | API/Backend | Dữ liệu/provider | Evidence |
|---|---|---|---|---|
| Today plan | TodayPlanPage → AdaptiveLearningApi.today | AdaptiveLearningController → TodayPlanService → RecommendationScorer | TodayPlanRepository, TodayPlanItemRepository và learner state | E-M-401, E-M-405, E-B-401, E-B-402, E-B-119 |
| Learning update | Skill exercise attempt/submit | SkillExerciseController → SkillExerciseService → SkillMasteryModels | KnowledgeState/ItemDifficulty repositories, mastery | E-M-404, E-B-413, E-B-108 |
| Enrollment | ClassroomRemoteDataSource → Web enrollmentService | StudentCourseController/AdminEnrollmentController → EnrollmentCommandService | Course/member/request state theo test fixture | E-M-406, E-W-406, E-B-404, E-B-405, E-QA-017 |
| Giao/chấm bài | Web assignmentService → Mobile classroom | TeacherAssignmentController → AssignmentService/AssignmentSubmissionService | Submission, deadline/extension và kết quả | E-W-405, E-M-406, E-B-409, E-QA-026 |
| Nhận xét | Web courseReviewService → Mobile reviews | TeacherCourseReviewController → CourseReviewService → AiCourseReviewService khi tạo draft | Review draft/published, Gemini hoặc template | E-W-409, E-M-406, E-B-410, E-B-137, E-QA-020 |
| Android purchase | GoogleBillingStore → BillingRepositoryImpl.verify | GooglePlayBillingController → GooglePlayBillingService → StoreSubscriptionSync | Google Play Developer API, store subscription/plan repositories | E-M-219, E-M-407, E-B-412, E-B-411, E-B-230 |
| Tutor | Mobile /ai-tutor và Web /tutor | TutorOrchestrator → KnowledgeRetriever → TutorLlmClient → TutorAnswerVerifier | KB pgvector/keyword, embedding và LLM provider | E-M-403, E-W-401, E-B-123–130 |
| Speaking | Mobile scenario/report và Web speaking | SpeakingTranscriber/SpeakingAiClient | Azure STT/pronunciation/TTS hoặc provider được cấu hình | E-M-401, E-W-407, E-B-131–135 |

## Ranh giới actor và đóng góp

Admin tạo course, quản lý membership và xét enrollment. Teacher làm việc trong course được phân công và có đường grading riêng. Topic/IPA hiển thị cho Teacher với canManage=false. Ngân hàng câu hỏi chỉ nằm ở menu Admin. Các guard TEACHER ở TeacherAssignmentController và ADMIN ở thao tác membership phải được giữ khi viết luận văn. E-W-401, E-W-402, E-B-405, E-B-406, E-B-409.

Logic CAT, learner-state update, ranking và roadmap nằm ở Backend. Mobile/Web thể hiện đầu vào/đầu ra, gọi API và quản lý trạng thái client. AI provider và store cần cấu hình bên ngoài. Các phép đo hiệu quả nằm trong [CH05-04](CH05-04-thuc-nghiem-danh-gia-AI.md), hiện mang TO_MEASURE. E-B-101–137, E-B-301–320.

Danh sách ảnh tương ứng ở [CH05-05](CH05-05-danh-muc-anh-can-bo-sung.md). Bảng kết quả chức năng tách điều mong đợi và quan sát ở [CH05-02](CH05-02-ket-qua-xay-dung-chuc-nang.md).
