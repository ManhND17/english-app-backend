# Phạm vi và bằng chứng · Nhóm 3 NexLingo

**Đối tượng khảo sát.** Bảy nhóm nghiệp vụ, từ đăng ký gói đến trao đổi giữa Học viên và Giáo viên. UC01 chỉ khảo sát Google Play Billing trên Android và Apple In-App Purchase trên iOS. UC07 là phụ lục tùy chọn. Bằng chứng là mã nguồn đang có trên đĩa tại ngày 01/12/2026, bao gồm phần đã sửa trong cây làm việc. Kết quả phản ánh việc đối chiếu tĩnh giữa các ứng dụng.

## Ba repository

| Thành phần | Root thực tế | Branch, commit HEAD | Trạng thái trước khi viết | Quyền và nguồn đã đọc |
|---|---|---|---|---|
| Mobile | `D:/Flutter_Projects/nexlingo` | `refactor/premium-app-performance` · `ec6cafbfddfcdb7ad95ccb8f4d5d95e2922ec7ed` | 28 tệp tracked có sửa đổi chưa stage, gồm router, bootstrap và bản địa hóa | Đọc được. Đã đọc AGENTS.md, README.md, khảo sát CodeGraph, mã Flutter, test và các điểm gọi API. |
| Backend | `D:/Flutter_Projects/english-app-backend` | `dat_dev` · `73b3a85b5eed5caa1ea4fd44c7fe02210f63bc3d` | Sạch. Chưa có bộ tài liệu trong thư mục đích | Đọc và ghi được. Đã đọc README.md, mục lục docs, docs/mobile/mobile_api.md, controller, service, repository, entity, migration và test liên quan. Không có AGENTS.md tại root. |
| Web | `D:/Flutter_Projects/english-app-frontend` | `main` · `ce6d99e2a594b9ff8db491ed565aae1e5f09a8f9` | Sạch | Đọc được. Đã đọc README.md, điều kiện đăng nhập, DashboardPage, các trang/tab, component, API client và xử lý sau mutation. Không có AGENTS.md tại root. |

**Kiến trúc có liên quan.** Mobile dùng Flutter, GoRouter, Cubit/BLoC và repository gọi Backend qua Dio. Web dùng React/TypeScript. App kiểm tra phiên, DashboardPage chọn trang và các service ghép đường dẫn vào API base. Backend dùng Spring MVC, Spring Security, JPA, PostgreSQL và Flyway. Redis phục vụ nhắn tin thời gian thực. Hệ thống ngoài được tách lifeline tại bước cần phân biệt người cung cấp kết quả với NexLingo. [MOBILE:README.md:5-41 — Stack/Architecture. WEB:src/App.tsx:17-46 — App. WEB:src/lib/api.ts:1-14 — API_URL. BE:pom.xml:40-71 — các starter. BE:pom.xml:151-163 — Flyway và PostgreSQL.]

## Cách đọc

| Nhãn | Cách sử dụng trong hồ sơ |
|---|---|
| CONFIRMED | Tìm thấy mã thực thi cho hành vi đã nêu. Mức này không xác nhận kết quả chạy thật, cấu hình cửa hàng hoặc tình trạng production. |
| PARTIAL | Một phần phạm vi có mã, phần còn lại thiếu tích hợp hoặc có sai khác giữa các lớp. |
| NOT_FOUND | Không tìm thấy trong phạm vi tìm kiếm được nêu, chẳng hạn đường mua và xác minh iOS ở UC01. |
| UNVERIFIED | Chưa có bằng chứng đủ để kết luận, chẳng hạn kết quả phát thông báo tới một thiết bị thật. |
| N/A | Thành phần đứng ngoài một vai trò hoặc một kịch bản cụ thể. Dữ liệu do thành phần khác chuẩn bị được ghi riêng trong ma trận. |
| INFERRED | Diễn giải từ dấu hiệu gián tiếp. Không dùng để dựng luồng thành công. |

Tiền tố BE, MOBILE, WEB trong mục E của mỗi đặc tả là đường dẫn tương đối tính từ root ở trên. Mã bằng chứng ngắn có phạm vi **trong một file UC**. Ví dụ, UC03/B1 trỏ đến hàng B1 ở mục E của UC03. Tham số trong ngoặc nhọn đại diện định danh thực tế. Các endpoint rút gọn trong ma trận dùng tiền tố `/api/v1` trừ khi đã ghi đầy đủ. Phần A–B của mỗi UC dùng để lập bảng Word. Phần C–E dành cho người vẽ hình và người kiểm tra mã.

## Tác nhân và thuật ngữ

| Tác nhân / thuật ngữ | Vai trò trong nhóm 3 | Căn cứ |
|---|---|---|
| Học viên (HV, STUDENT) | Tác nhân chính trên Mobile khi mua, đăng ký, học, nộp, xem nhận xét và nhắn tin. | UC01/P1, UC03/M1, UC07/M1. Web từ chối phiên STUDENT ở cổng đăng nhập. WEB:src/services/authService.ts:12-40 — hasWebSession, login. |
| Giáo viên (GV, TEACHER) | Tác nhân chính trên Web khi chuẩn bị nội dung, quản lý bài tập, theo dõi, nhận xét và nhắn tin. Quyền phụ thuộc Khóa học, thao tác và trong một số trường hợp là tác giả bản ghi. | UC04–UC07, các bảng quyền và mục E. |
| Admin (AD, ADMIN) | Quyết định yêu cầu đăng ký và quản trị nội dung trong phạm vi màn hình/quyền thực có. Chức năng hiển thị cho Admin và Giáo viên khác nhau. | BE:src/main/java/com/example/english_app/controller/course/AdminEnrollmentController.java:32-72 — listRequests, approveRequest, rejectRequest. UC04 và UC06, mục B/E. |
| Google Play Billing (GP) | Tác nhân hỗ trợ UC01. Trả kết quả SDK cho Mobile và dữ liệu thuê bao để Backend xác minh. | UC01/P2, P6–P9. |
| Gemini | Tác nhân hỗ trợ khi Backend gọi nhà cung cấp để tạo nội dung nháp. Giáo viên quyết định nội dung công bố qua Web. | BE:src/main/java/com/example/english_app/service/integration/AiTextService.java:72-108 — generateFinalFeedback và lời gọi sinh nội dung. UC06, mục D/E. |
| Người dùng, Khóa học, Tuần học | Người dùng là thuật ngữ chung cho người đăng nhập. Khóa học là đối tượng course. Tên classroom/class trong client có thể dẫn tới cùng API courses. Tuần học là phần kế hoạch của một Khóa học. | MOBILE:lib/features/classroom/data/data_sources/classroom_remote_data_source.dart:37-97 — danh mục và nội dung khóa. BE:src/main/java/com/example/english_app/entity/course/CourseWeek.java:14-35 — CourseWeek. |

## Ma trận đối chiếu ba repository

| UC-ID | Vai trò | Mobile · giao diện, thao tác, API | Web · giao diện, thao tác, API | Backend · quyền, thao tác, kết quả | Phạm vi đã xác minh và bằng chứng |
|---|---|---|---|---|---|
| UC01 | HV, GP. AD ở màn hình quản trị liên quan | PremiumPage, tra sản phẩm, chọn gói, nhận sự kiện, POST /iap/google/verify rồi đọc lại /me/ai-usage | N/A với mua gói. SubscriptionManagementPage cho Admin theo dõi/quản lý qua adminSubscriptionService | Phiên xác thực, tra thuê bao Google theo token, so sản phẩm/chủ tài khoản, đồng bộ quyền | Android CONFIRMED. Apple In-App Purchase NOT_FOUND ở Mobile và Backend. [UC01, P1–P15](UC01-subscription-payment.md) |
| UC02 | HV, AD | Danh mục Khóa học, danh sách yêu cầu, POST /student/courses/{courseId}/enrollment-requests, GET /student/enrollment-requests | EnrollmentRequestsPage cho Admin tra danh sách, POST /admin/enrollment-requests/{requestId}/approve hoặc /reject | Kiểm tra điều kiện gửi, trạng thái/điều kiện quyết định, cập nhật yêu cầu và thành viên khi duyệt | Ba phía có vai trò khác nhau trong hai phiên. [UC02, mục B/D/E](UC02-course-enrollment.md) |
| UC03 | HV | Chi tiết Khóa học, GET /student/courses/{courseId}/weeks, mở học liệu, POST /student/courses/{courseId}/activities/{activityId}/join-live, xem nhận xét | N/A với phiên Học viên. Web là nguồn nội dung qua UC04/UC06. Hàm joinLiveSession trong service Web không chứng minh một giao diện học | Trả phần Tuần học đã công bố theo quyền học/đọc, kiểm tra riêng khi vào buổi trực tiếp, ghi chuyên cần rồi trả liên kết | Luồng Học viên đủ gói được xác minh. Trên Mobile, màn hình chi tiết khóa có thể chặn lối vào của cựu học viên đã hết gói dù API đọc tuần cho phép. [UC03, M1–M6/B1–B7/W1](UC03-weekly-learning.md) |
| UC04 | GV, AD | N/A với thao tác quản trị. Học viên đọc phần đã công bố qua API của UC03 | Chi tiết Khóa học, WeeklyPlanTab, tab học liệu. Các thao tác dùng /courses/{courseId}/weeks, lịch và điểm danh dùng /teacher/courses/{courseId}/… | Kiểm tra quyền với Khóa học và bản ghi theo từng thao tác, cập nhật tuần, hoạt động, học liệu và chuyên cần | Khác biệt quyền, khả năng đến giao diện đề cương và phạm vi sao chép được ghi ở UC04. [UC04, mục A/B/E](UC04-course-content-management.md) |
| UC05 | GV, HV | Mở bài được giao, xem hạn/tiến độ, gửi /submit, xin /extension, tải kết quả của mình | AssignmentManagementPage, tạo bài, chọn đối tượng, xử lý hạn riêng, chấm qua PUT …/submissions/{submissionId}/grade | Xét quyền và liên kết bài–Khóa học–người học, kiểm tra loại nộp và hạn hiệu lực, ghi bài nộp, kết quả, gia hạn | Mỗi tác nhân thực hiện phiên riêng. [UC05, mục A/B/E](UC05-assignment-grading.md) |
| UC06 | GV, HV, AD theo chức năng, Gemini | Tab nhận xét, GET /student/courses/{courseId}/reviews | Dashboard Giáo viên, hồ sơ Học viên, CourseReviewsTab, gửi yêu cầu tạo nháp, lưu chỉnh sửa, công bố | Tổng hợp chỉ báo, kiểm tra chủ thể và kỳ nhận xét, tạo nháp, công bố riêng, truy vấn nhận xét cá nhân đã công bố | Nhánh mẫu dự phòng trong Backend, giới hạn nút của Admin trong Web. [UC06, mục A/B/E](UC06-student-monitoring-feedback.md) |
| UC07 (tùy chọn) | HV, GV | ChatContactPage, ChatDetailPage, REST gửi/đọc tin và WebSocket nhận sự kiện | ChatPage, mở đoạn chat, gửi/trả lời, ghép sự kiện, đánh dấu đọc, đọc bù bằng REST | Kiểm tra cặp vai trò và gói Học viên khi gửi mới, thành viên khi đọc, khóa và lưu tin, phát sau commit | Hội thoại trực tiếp được đối chiếu cả ba phía. [UC07, M1–M4/W1–W3/B1–B10](UC07-course-messaging-optional.md) |

## Từ màn hình tới đối tượng dữ liệu

| Nhóm | Controller / service tiêu biểu | Entity hoặc bảng liên quan | Hệ thống ngoài trong phạm vi | Dấu vết để kiểm lại |
|---|---|---|---|---|
| UC01 | GooglePlayBillingController, GooglePlayBillingService, GooglePlayClient, StoreSubscriptionSync, PlanAccessService | store_subscriptions, store_orders, store_notifications và quyền gói người dùng | Google Play Billing | UC01/P5–P13 |
| UC02 | StudentCourseController, AdminEnrollmentController, EnrollmentEligibilityService, EnrollmentCommandService | enrollment_requests, course_students, courses | — | BE:src/main/java/com/example/english_app/service/course/EnrollmentEligibilityService.java:164-228 — requireEligibleForApproval, evaluate, requireEligibleForRequest. UC02/E |
| UC03 | StudentCourseWeekController, CourseWeekService, CourseLiveScheduleService, CourseReviewService | course_weeks, course_week_activities, course_live_attendances, course_reviews | Trình mở liên kết/tệp của thiết bị. Nhà cung cấp phòng họp phụ thuộc URL | UC03/B1–B7, M3–M6 |
| UC04 | CourseWeekController, CourseWeekService, CourseWeekPublishService, SyllabusService, TeachingMaterialService, CourseLiveScheduleService | course_weeks, course_week_activities, syllabus_items, teaching_materials, course_live_attendances | Cloudinary khi tải tệp học liệu (UC04.04) | UC04/E. BE:src/main/java/com/example/english_app/controller/course/CourseWeekController.java:109-178 — thao tác hoạt động, publishWeek, copyWeek. |
| UC05 | TeacherAssignmentController, StudentAssignmentController, AssignmentService, AssignmentSubmissionService, AssignmentExtensionService | assignments, assignment_submissions, assignment_extensions | — trong các SD đã chọn | UC05/E. BE:src/main/java/com/example/english_app/controller/course/StudentAssignmentController.java:60-98 — tiến độ, bài nộp, gia hạn. |
| UC06 | TeacherDashboardService, CourseReviewStatsService, AiCourseReviewService, CourseReviewService | Đăng ký học, hoạt động, bài nộp và kết quả tổng hợp theo từng chỉ báo, course_reviews cho nội dung theo kỳ | Gemini khi gọi được nhà cung cấp | UC06/E. BE:src/main/java/com/example/english_app/service/course/CourseReviewService.java:229-237 — getStudentReviews. |
| UC07 | ChatController, ChatService, ChatAccessService, ChatEventListener | chat_conversations, chat_conversation_members, chat_messages | Redis Pub/Sub trong hạ tầng Backend | UC07/B1–B10 |

## Mức phủ theo nhóm và thành phần

| Nhóm | Mobile | Backend | Web | Giới hạn áp dụng |
|---|---|---|---|---|
| UC01 | PARTIAL | PARTIAL | N/A (mua), CONFIRMED (quản trị liên quan) | Thiếu đường mua/xác minh iOS. |
| UC02 | CONFIRMED | CONFIRMED | CONFIRMED | Học viên đăng ký ở Mobile, Admin quyết định ở Web. |
| UC03 | PARTIAL | CONFIRMED | N/A | Đọc tuần và vào buổi trực tiếp được xác minh khi đủ quyền. Lối vào Mobile còn kiểm tra chi tiết Khóa học trước khi gọi API tuần. |
| UC04 | N/A | CONFIRMED | PARTIAL | Mobile chỉ tiêu thụ dữ liệu. Web có giới hạn theo tab, vai trò và đích sao chép. |
| UC05 | CONFIRMED | CONFIRMED | CONFIRMED | Xét các kịch bản giao, nộp, chấm và gia hạn mô tả trong UC05. Đối chiếu các ca khác ở mục E. |
| UC06 | PARTIAL | CONFIRMED | CONFIRMED | Trên Mobile đã xác nhận đường đọc nhận xét cho Học viên đủ điều kiện mở chi tiết Khóa học. Trường hợp cựu học viên hết gói gặp cùng rào cản đầu vào như UC03. Web được xét theo vai trò và thao tác ở mục E của UC06. |
| UC07 | CONFIRMED | CONFIRMED | CONFIRMED | Hội thoại trực tiếp trong phụ lục. Giao tin tới thiết bị thật chưa được kiểm thử. |

Bộ [dữ liệu Use Case](01-use-case-overview.md), [bàn giao sơ đồ](08-vpascode-handoff.md) và [kết quả rà soát](09-review-and-gaps.md) sử dụng cùng phạm vi.
