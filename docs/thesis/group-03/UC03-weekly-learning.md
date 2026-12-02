# UC03 · Học khóa học theo tuần

UC03 có hai mục tiêu độc lập của Học viên. UC03.01 là phiên đọc nội dung. UC03.02 cấp liên kết buổi học đồng thời ghi nhận chuyên cần. Web chuẩn bị dữ liệu trong UC04 và UC06. Các đường dẫn API trong bảng có tiền tố `/api/v1`. Mã chứng cứ trong các bảng tra tại mục E.

## A. Đặc tả Use Case

| Trường | UC03.01 | UC03.02 |
|---|---|---|
| Mã Use Case | UC03.01 | UC03.02 |
| Tên Use Case | Xem nội dung tuần học | Tham gia buổi học trực tiếp |
| Mục tiêu/Mô tả | Đọc hoạt động trong tuần đã công bố, tìm học liệu hoặc nhận xét cá nhân của khóa học. | Lấy liên kết vào phòng đúng buổi và ghi nhận điểm danh của mình. |
| Tác nhân chính/phụ | Học viên trên Mobile. | Học viên trên Mobile. |
| Kích hoạt | Mở chi tiết khóa học, chọn lộ trình hoặc làm mới. | Nhấn nút vào học tại buổi trực tiếp. |
| Tiền điều kiện | Phiên STUDENT. Lối vào Mobile phải tải thành công chi tiết khóa, yêu cầu khóa còn hoạt động, ghi danh ACTIVE và gói đủ quyền. Sau đó, API đọc tuần áp dụng quy tắc cựu học viên riêng cho khóa ENDED [B0–B3,M4]. | Khóa PRO_MAX chưa ENDED, còn hoạt động, ghi danh ACTIVE, gói đủ quyền. Hoạt động LIVE_SESSION thuộc tuần PUBLISHED của đúng khóa, chưa CANCELLED. Mobile bật nút khi trạng thái là LIVE_NOW, khóa chưa kết thúc. [B1,B3,B5,M3] |
| Hậu điều kiện thành công | Mobile hiển thị dữ liệu theo truy vấn và tài khoản. Đọc tuần không tạo bài nộp, bản ghi điểm danh hoặc đánh dấu hoàn thành. [B2,M2,M4] | Backend trả liên kết và trạng thái điểm danh. Lần đầu tự ghi nhận giờ vào, phút và trạng thái. Mobile yêu cầu hệ điều hành mở liên kết HTTP(S) có host và tải lại tuần. [B5,M3] |
| Hậu điều kiện thất bại | Khi mất quyền, Mobile xóa dữ liệu tuần đang giữ và chuyển sang trạng thái khóa học không khả dụng. Nếu lỗi đọc tuần, có thao tác thử lại. [M2,M4] | Backend từ chối trước khi lưu điểm danh ở các nhánh điều kiện bị vi phạm. Nếu đã ghi thành công nhưng không mở được ứng dụng ngoài, không có thao tác hoàn tác ở Mobile. [B5,M3] |
| Quy tắc nghiệp vụ | BR03.1 Quyền đọc tuần có ngoại lệ cựu học viên, còn quyền mở chi tiết khóa ở đầu phiên Mobile dùng requireActiveStudent [B0,B1,M4]. BR03.2 Chỉ tuần PUBLISHED, ẩn liên kết họp và ẩn ID bài chưa mở, giữ cờ có bài; bài mở dùng hạn hiệu lực của cá nhân [B2,B3]. BR03.3 Chỉ nhận xét PUBLISHED của chính người gọi được trả về, mới trước [B6]. BR03.4 Học liệu kiểm tra đúng khóa và quyền đọc ở lần lấy tệp [B7,M5]. | BR03.5 Cửa sổ theo đồng hồ máy chủ, sớm nhất 15 phút trước giờ bắt đầu, muộn nhất đúng giờ kết thúc khi có mốc giờ [B3,B5]. BR03.6 Khóa ghi trên hoạt động, dùng lại bản điểm danh hiện có; lần đầu trước mốc bắt đầu +15 phút là ON_TIME, từ mốc đó là LATE. Phút học lấy thời lượng đã xếp lịch, mặc định 60 khi thiếu [B5]. |

## B. Kịch bản Use Case

### UC03.01 · Xem nội dung tuần học

| Bước | Tác nhân | Hệ thống |
|---|---|---|
| 1 | Học viên mở khóa học đã tham gia. | Mobile tải chi tiết khóa và chỉ bắt đầu tải các thẻ nội dung khi đã nhận được khóa. |
| 2 | Chọn lộ trình. | Backend kiểm tra quyền, lọc tuần đã công bố theo số tuần, lấy hoạt động theo ngày, thứ tự và ID. Mỗi hoạt động được ánh xạ theo dữ liệu của người gọi. |
| 3 | Mở tuần để xem từng hoạt động. | Mobile tách buổi trực tiếp sang mục riêng. Thẻ hoạt động có bài đã mở dẫn tới đúng ID bài; bài chưa mở hiện thông báo sắp có. |
| 4 | Đọc kế hoạch hoặc kéo để tải lại. | Mobile hiển thị danh sách nhận được. Một lượt làm mới đọc lại dữ liệu ở Backend. |

**Luồng thay thế**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/Kết thúc | Kết quả |
|---|---|---|---|---|---|
| A03.01a | 2 | Yêu cầu đọc tuần tới Backend cho khóa ENDED, ghi danh vẫn ACTIVE | API tuần cho phép xem lại mà không gọi kiểm tra gói ở nhánh này. Trên Mobile, bước 1 vẫn phải thành công. | 3 khi bước 1 đã qua, nếu không kết thúc ở E03.01a | Xác minh được quyền đọc lại tại API tuần. Gói đã hết hạn có thể chặn ngay ở màn hình chi tiết. |
| A03.01b | 3 | Có ID tệp đính kèm hoặc mở tab tài liệu | Mobile chọn tab tài liệu, tải danh mục nếu cần. Học viên chọn mở tệp; Backend kiểm tra quyền, trả nội dung, Mobile mở bản tạm bằng trình xem trên thiết bị. | Kết thúc | Xem được tệp nếu có ứng dụng hỗ trợ. |
| A03.01c | 3 | Học viên chọn tab nhận xét trong chi tiết khóa | Mobile đọc nhận xét của tài khoản ở khóa. Backend lọc PUBLISHED. Mobile hiển thị danh sách hoặc trạng thái rỗng. | Kết thúc | Học viên thấy nhận xét đã công bố tại lần tải hoặc làm mới. |
| A03.01d | 2 | Không có tuần PUBLISHED hoặc không có hoạt động ngoài buổi trực tiếp | Backend có thể trả danh sách rỗng; Mobile không tạo nội dung giả cho lộ trình. | Kết thúc | Hiện trạng thái chưa có nội dung trong lộ trình. |

**Luồng ngoại lệ**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/Kết thúc | Kết quả |
|---|---|---|---|---|---|
| E03.01a | 1–2 | Khóa hoặc ghi danh không đủ điều kiện, gói không đáp ứng | Backend từ chối. Mobile xử lý lỗi mất quyền, cho thử đọc lại khóa; mã 9013 có lối tới nâng gói. | Kết thúc hoặc 1 | Nội dung bị ẩn. |
| E03.01b | 2 | Lỗi tải danh sách tuần | Mobile hiển thị lỗi và hành động thử lại nếu chưa có dữ liệu để hiện. | 2 hoặc kết thúc | Không xác nhận tuần rỗng là kết quả đọc thành công. |
| E03.01c | A03.01b | Loại tệp không được hỗ trợ, tệp rỗng hoặc thiết bị không mở được | Trình tải/trình mở tệp trả lỗi. | Kết thúc | Không xác nhận xem tệp thành công. |

| Bước/nhánh/BR | API hoặc event | Symbol/file | Trạng thái và thay đổi dữ liệu | Evidence |
|---|---|---|---|---|
| 1–2, A03.01a, E03.01a, BR03.1 | GET /student/courses/{courseId}, GET /student/courses/{courseId}/weeks | ClassroomDetailCubit.load, StudentCourseWeekController.getWeeks, requireAlumniViewer | Đọc khóa và tư cách hiện tại, xóa trạng thái cục bộ khi mất quyền. | M1,M2,M4,B0,B1,B2 |
| 2–4, A03.01d, E03.01b, BR03.2 | getWeekDetails, kéo làm mới | getPublishedWeekDetailsForStudent, toStudentActivity, CourseCurriculumWeek | Danh sách CourseWeekDetailResponse gồm week, activities; bài có thể thiếu assignmentId, hạn dùng effectiveDeadlineAt. | B2,B3,M2,M4 |
| A03.01b, E03.01c, BR03.4 | GET /courses/{courseId}/materials, GET /courses/{courseId}/materials/{materialId}/view | getMaterialsByCourse, getMaterialContent, ClassroomMaterialFiles.open | Trả danh mục rồi trả byte; dùng tệp tạm cho phiên hiện tại. | M1,M5,B7 |
| A03.01c, BR03.3 | GET /student/courses/{courseId}/reviews | getMyReviews, getStudentReviews, _loadReviews | Lọc courseId, studentId và PUBLISHED, sắp publishedAt giảm dần. | B6,M1,M6 |

### UC03.02 · Tham gia buổi học trực tiếp

| Bước | Tác nhân | Hệ thống |
|---|---|---|
| 1 | Học viên mở danh sách buổi học của khóa. | Mobile hiển thị buổi trực tiếp trong các tuần đã công bố và trạng thái do Backend trả. |
| 2 | Nhấn vào buổi đang cho phép tham gia. | Mobile chặn nhấn lặp trong lúc gửi. Backend kiểm tra lại khóa, gói, thành viên và buổi học. |
| 3 | Chờ nhận kết quả vào học. | Backend khóa hoạt động, kiểm tra thời gian, tạo bản ghi điểm danh đầu tiên và cộng thời lượng được xếp lịch vào hoạt động học trong ngày. |
| 4 | Chuyển tới ứng dụng mở liên kết. | Backend trả liên kết, giờ và trạng thái. Mobile giữ kết quả điểm danh, thử mở liên kết hợp lệ, đọc lại tuần. |

**Luồng thay thế**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/Kết thúc | Kết quả |
|---|---|---|---|---|---|
| A03.02a | 3 | Đã có điểm danh của Học viên cho hoạt động | Backend dùng bản ghi hiện có cả khi được tạo thủ công; trả trạng thái đã lưu. | 4 | Không cộng phút lần nữa. |
| A03.02b | 3 | Lần đầu và đã đến mốc bắt đầu +15 phút, vẫn trong buổi | Backend lưu LATE thay cho ON_TIME. | 4 | Có ghi nhận đến muộn. |

**Luồng ngoại lệ**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/Kết thúc | Kết quả |
|---|---|---|---|---|---|
| E03.02a | 2 | Khóa đã kết thúc, không thuộc PRO_MAX, sai quyền, sai buổi/tuần, hoặc đã hủy | Backend từ chối theo điều kiện tương ứng. | Kết thúc | Không cấp liên kết mới. |
| E03.02b | 3 | Yêu cầu đến ngoài cửa sổ cho phép | Backend trả LIVE_SESSION_NOT_STARTED hoặc LIVE_SESSION_ENDED. Mobile hiện lỗi. | Kết thúc | Không tạo điểm danh. |
| E03.02c | 4 | URI thiếu host/sai scheme hoặc hệ điều hành không mở được | Mobile không mở URI không hợp lệ; khi trình mở ném lỗi, hàm bắt lỗi, sau đó tải lại tuần nếu màn hình còn hoạt động. | Kết thúc | Trạng thái điểm danh phía máy chủ vẫn đã được xác lập. |

| Bước/nhánh/BR | API hoặc event | Symbol/file | Trạng thái và thay đổi dữ liệu | Evidence |
|---|---|---|---|---|
| 1–2, E03.02a, BR03.5 | GET /student/courses/{courseId}/weeks, nhấn nút vào học | mapActivityToResponse, _joinLive | Phản hồi tuần che liveMeetingUrl. Trạng thái LIVE_NOW được tính khi có đủ mốc giờ và buổi chưa hủy. | B2,B3,M3 |
| 2–4, A03.02a–b, E03.02b, BR03.5–6 | POST /student/courses/{courseId}/activities/{activityId}/join-live | StudentLiveSessionController.joinLiveSession, CourseLiveScheduleService.joinLiveSession | Giao dịch có khóa ghi, tìm theo activityId và studentId. Lần đầu lưu CourseLiveAttendance và cộng studyMinutes × 60 giây vào hoạt động ngày. | B4,B5,T1 |
| 4, E03.02c | LiveSessionJoinResponse, launchUrl, getWeekDetails | _joinLive, _openExternalLink | Mobile kiểm tra ID của phản hồi, giữ kết quả tại màn hình, đọc lại tuần; không xác minh sự hiện diện trong phần mềm họp. | M2,M3 |

## C. Dữ liệu để sinh sơ đồ Use Case

| ID | Nhãn tiếng Việt | Kiểu | Biên hệ thống | Vai trò/vị trí |
|---|---|---|---|---|
| HV | Học viên | actor | Ngoài NexLingo | Bên trái |
| UC03.01 | Xem nội dung tuần học | usecase | NexLingo | Trên |
| UC03.02 | Tham gia buổi học trực tiếp | usecase | NexLingo | Dưới |

| Từ ID | Đến ID | Quan hệ | Điều kiện hoặc extension point | Lý do | Bằng chứng |
|---|---|---|---|---|---|
| HV | UC03.01 | Association | Có quyền đọc | Học viên tự mở lộ trình. | B1,B2,M2,M4 |
| HV | UC03.02 | Association | Buổi đủ điều kiện tham gia | Học viên chủ động yêu cầu vào phòng; ghi điểm danh thuộc xử lý của yêu cầu đó. | B4,B5,M3 |

## D. Dữ liệu để sinh sơ đồ tuần tự

| SD-ID | Tên sơ đồ | UC-ID | Kịch bản/bước | Mục tiêu |
|---|---|---|---|---|
| SD03.01 | Đọc kế hoạch tuần đã công bố | UC03.01 | 1–4, E03.01a | Giải thích quyền đọc và dữ liệu riêng của người học. |
| SD03.02 | Vào buổi học và ghi nhận điểm danh | UC03.02 | 1–4, A03.02a, E03.02b | Phân biệt kiểm tra quyền, ghi chuyên cần và thao tác mở phòng. |

Lifeline dùng cho từng sơ đồ theo thứ tự trái sang phải.

| Alias | Nhãn hiển thị | Kiểu | Thành phần thật |
|---|---|---|---|
| HV | Học viên | actor | Người dùng phiên STUDENT |
| M | Mobile | boundary | ClassroomDetailPage, ClassroomRepositoryImpl |
| B | Backend | control | StudentCourseWeekController hoặc StudentLiveSessionController cùng service tương ứng |

### SD03.01 · Đọc kế hoạch tuần đã công bố

| STT | Từ alias | Đến alias | Nhãn message | Loại | Frame/nhánh | Guard | Kết quả | Bước UC | Evidence |
|---|---|---|---|---|---|---|---|---|---|
| 1 | HV | M | Mở chi tiết khóa | sync | Chung | ID hợp lệ | Mở màn hình | 1 | M1 |
| 2 | M | B | Đọc khóa của tôi | sync | Chung | Phiên hiện tại | Kiểm tra requireActiveStudent | 1 | M1,B0,B1 |
| 3 | B | M | Trả chi tiết khóa | return | Chung | Đọc thành công | Bắt đầu tải nội dung | 1 | M1,M2,M4,B0 |
| 4 | M | B | Lấy tuần của khóa | sync | Chung | Đã có khóa | Bắt đầu truy vấn riêng | 2 | M1,B2 |
| 5 | B | B | Xét quyền đọc đang học/cựu học viên | sync | Chung | Theo trạng thái khóa | Quyết định quyền | 2 | B1,B2 |
| 6 | B | B | Lọc tuần, chiếu hoạt động cho người học | sync | alt 1 | Được đọc | Chỉ PUBLISHED, ẩn liên kết, trả hạn hiệu lực | 2 | B2,B3 |
| 7 | B | M | Trả danh sách tuần | return | alt 1 | Được đọc | Danh sách kể cả rỗng | 2 | B2,M2 |
| 8 | M | HV | Hiện lộ trình | return | alt 1 | Được đọc | Mở tuần và đọc hoạt động | 3–4 | M4 |
| 9 | B | M | Báo mất quyền đọc | return | alt 2 | Mất quyền tại lần tải tuần | Có lỗi nghiệp vụ | E03.01a | B1,M2 |
| 10 | M | HV | Hiện khóa không khả dụng | return | alt 2 | Lỗi thuộc nhóm mất quyền | Có thể thử lại | E03.01a | M4 |

Frame alt từ 6 đến 10 có hai nhánh 6–8 và 9–10. Backend hoạt động trong từng cặp yêu cầu/phản hồi 2–3 và 4–7/9. Lần kéo làm mới tạo một yêu cầu mới. Phiên này chỉ đọc dữ liệu.

### SD03.02 · Vào buổi học và ghi nhận điểm danh

| STT | Từ alias | Đến alias | Nhãn message | Loại | Frame/nhánh | Guard | Kết quả | Bước UC | Evidence |
|---|---|---|---|---|---|---|---|---|---|
| 1 | HV | M | Chọn vào học | sync | Chung | LIVE_NOW và nút khả dụng | Khóa nút đang gửi | 1–2 | M3 |
| 2 | M | B | Yêu cầu vào buổi học | sync | Chung | courseId, activityId | Bắt đầu giao dịch | 2 | M1,B4,B5 |
| 3 | B | B | Kiểm tra quyền, khóa hoạt động và đối chiếu lịch | sync | Chung | Sau kiểm tra khóa và thành viên | Xác định khả năng vào học | 2–3 | B5 |
| 4 | B | M | Từ chối vào ngoài giờ | return | alt ngoài giờ | Sớm hoặc muộn hơn cửa sổ | Không tạo điểm danh | E03.02b | B5 |
| 5 | M | HV | Báo lỗi | return | alt ngoài giờ | Backend từ chối | Kết thúc | E03.02b | M3 |
| 6 | B | B | Tìm điểm danh của người gọi | sync | alt đúng giờ | Trong cửa sổ | Đọc bản ghi hiện có | 3 | B5 |
| 7 | B | B | Ghi giờ vào, trạng thái và cộng phút | sync | opt lần đầu | Chưa có bản ghi | ON_TIME hoặc LATE | 3 | B5 |
| 8 | B | M | Trả liên kết cùng điểm danh | return | alt đúng giờ | Bản ghi mới hoặc cũ | Kết thúc giao dịch ở Backend | 4/A03.02a | B5 |
| 9 | M | M | Yêu cầu mở liên kết ngoài | sync | opt có liên kết | URI HTTP(S) có host | Bàn giao cho hệ điều hành | 4 | M3 |
| 10 | M | B | Đọc lại các tuần | sync | alt đúng giờ | Màn hình còn hoạt động | Cập nhật trạng thái người học | 4 | M3,B2 |
| 11 | B | M | Trả tuần và cờ đã tham gia | return | alt đúng giờ | Có quyền đọc | Hiện theo kết quả mới | 4 | B2,M3 |

Frame alt 4–11, hai nhánh 4–5 và 6–11. Hai opt tại 7 và 9 độc lập. Activation Backend 2–4/8 bao gồm giao dịch ghi, rồi 10–11 là một truy vấn mới. Có bằng chứng về yêu cầu mở URI, chưa có callback từ nhà cung cấp cuộc họp xác nhận Học viên thực sự vào phòng.

## E. Bằng chứng và giới hạn

| Mã | Tham chiếu mã nguồn | Điểm đối chiếu |
|---|---|---|
| M1 | MOBILE:lib/app/router/classroom_routes.dart:32-69 — classroomRoutes; MOBILE:lib/features/classroom/data/data_sources/classroom_remote_data_source.dart:37-49 — course, syllabus, materials; MOBILE:lib/features/classroom/data/data_sources/classroom_remote_data_source.dart:81-97 — weekDetails, joinLiveSession, reviews | Điều hướng và URI của người học. |
| M2 | MOBILE:lib/features/classroom/presentation/pages/classroom_pages.dart:887-915 — _loadTab, _loadWeeks; MOBILE:lib/features/classroom/data/repositories/classroom_repository_impl.dart:210-233 — weekDetails, joinLiveSession; MOBILE:lib/features/classroom/presentation/bloc/classroom_cubit.dart:133-159 — ClassroomDetailCubit.load | Thời điểm tải, kiểm tra ID, trạng thái. |
| M3 | MOBILE:lib/features/classroom/presentation/pages/classroom_pages.dart:917-953 — _joinLive, _openExternalLink; MOBILE:lib/features/classroom/presentation/pages/classroom_pages.dart:1592-1599 — _WeekActivityCard.build; MOBILE:lib/features/classroom/presentation/pages/classroom_pages.dart:1669-1714 — _WeekActivityCard.build | Nút, mở liên kết, thông báo lỗi, tải lại. |
| M4 | MOBILE:lib/features/classroom/presentation/pages/classroom_pages.dart:996-1011 — _material, _checkAccess; MOBILE:lib/features/classroom/presentation/pages/classroom_pages.dart:1052-1099 — _ClassroomDetailPageState.build; MOBILE:lib/features/classroom/presentation/pages/classroom_pages.dart:1167-1235 — danh sách buổi trực tiếp; MOBILE:lib/features/classroom/presentation/pages/classroom_pages.dart:1242-1308 — _buildRoadmapOrSyllabus; MOBILE:lib/features/classroom/presentation/widgets/course_curriculum_week.dart:189-199 — _CurriculumActivity.build; MOBILE:lib/features/classroom/presentation/widgets/course_curriculum_week.dart:278-309 — thao tác theo ID | Mất quyền, trạng thái rỗng, lộ trình, tệp đính kèm và bài tập. |
| M5 | MOBILE:lib/features/classroom/data/data_sources/classroom_material_files.dart:19-65 — ClassroomMaterialFiles.open; MOBILE:lib/features/classroom/data/repositories/classroom_repository_impl.dart:125-159 — materials, openMaterial | Kiểm tra khóa và phiên, tệp tạm, trình mở ngoài. |
| M6 | MOBILE:lib/features/classroom/presentation/pages/classroom_pages.dart:980-994 — _loadReviews; MOBILE:lib/features/classroom/presentation/pages/classroom_pages.dart:1375-1508 — _buildReviewsTab | Tải, làm mới và hiển thị nhận xét. |
| B0 | BE:src/main/java/com/example/english_app/controller/course/StudentCourseController.java:95-101 — getMyCourse; BE:src/main/java/com/example/english_app/service/course/CourseStudentService.java:293-298 — getCourseForStudent | Endpoint chi tiết khóa kiểm tra requireActiveStudent, kể cả khi Course.status là ENDED. |
| B1 | BE:src/main/java/com/example/english_app/service/course/CourseAccessService.java:76-90 — requireActiveStudent; BE:src/main/java/com/example/english_app/service/course/CourseAccessService.java:175-191 — requireAlumniViewer | Khóa đang học và ngoại lệ khóa ENDED. |
| B2 | BE:src/main/java/com/example/english_app/controller/course/StudentCourseWeekController.java:23-48 — getWeeks; BE:src/main/java/com/example/english_app/service/course/CourseWeekService.java:94-161 — getPublishedWeekDetailsForStudent, toStudentActivity | Danh sách tuần, hạn cá nhân, trạng thái điểm danh. |
| B3 | BE:src/main/java/com/example/english_app/service/course/CourseWeekService.java:665-707 — mapActivityToResponse; BE:src/main/java/com/example/english_app/entity/enums/CourseActivityType.java:3-12 — CourseActivityType | Loại VOCABULARY, GRAMMAR, SPEAKING, PRONUNCIATION, READING, LISTENING, MATERIAL, LIVE_SESSION; liên kết họp bị che. |
| B4 | BE:src/main/java/com/example/english_app/controller/course/StudentLiveSessionController.java:20-46 — joinLiveSession | POST riêng cho STUDENT. |
| B5 | BE:src/main/java/com/example/english_app/service/course/CourseLiveScheduleService.java:123-207 — joinLiveSession | Kiểm tra khóa, thành viên, tuần, thời điểm; khóa ghi, điểm danh và thời gian học. |
| B6 | BE:src/main/java/com/example/english_app/controller/course/StudentCourseReviewController.java:22-45 — getMyReviews; BE:src/main/java/com/example/english_app/service/course/CourseReviewService.java:229-237 — getStudentReviews | Quyền xem, phạm vi cá nhân và trạng thái nhận xét. |
| B7 | BE:src/main/java/com/example/english_app/controller/course/TeachingMaterialController.java:49-70 — getMaterials, viewMaterial; BE:src/main/java/com/example/english_app/service/course/TeachingMaterialService.java:151-159 — getMaterialsByCourse; BE:src/main/java/com/example/english_app/service/course/TeachingMaterialService.java:287-296 — getMaterialContent | Danh mục và nội dung theo khóa. |
| W1 | WEB:src/pages/CourseDetailPage.tsx:25-48 — TABS; WEB:src/pages/CourseDetailPage.tsx:197-205 — CourseDetailPage; WEB:src/services/liveSessionService.ts:11-24 — liveSessionService | Giao diện chuẩn bị dữ liệu của Admin/Giáo viên, hàm joinLiveSession phía Web. |
| T1 | BE:src/test/java/com/example/english_app/service/course/CourseWeekStudentViewTest.java:72-150 — các tình huống lịch, liên kết, hạn và quyền; BE:src/main/resources/db/migration/V108__live_session_schedule_and_attendance.sql:1-25 — cấu trúc lịch và điểm danh; MOBILE:test/features/classroom/course_live_sessions_test.dart:306-349 — trạng thái nút và mất quyền | Đã đọc mã kiểm thử và migration. |

| Thành phần | Mức phủ UC03 | Giới hạn khi đưa vào đồ án |
|---|---|---|
| Mobile | PARTIAL | Luồng Học viên đủ quyền, gồm tuần, nút vào học, tài liệu và nhận xét, đã đối chiếu tới API. Đường vào chi tiết dùng requireActiveStudent trước khi cho tải tuần hoặc nhận xét; chưa thể coi quyền đọc lại khóa ENDED khi gói hết hạn là luồng Mobile thành công [B0,B1,B6,M4]. Trong lộ trình, nút mở tệp duyệt materialIds; một hoạt động MATERIAL chỉ có refId không mặc nhiên có nút mở tệp ở thẻ tuần [M4]. |
| Web | N/A | Thuộc phiên quản lý dữ liệu ở UC04/UC06. Trong src/pages, src/components và src/services chỉ thấy khai báo/xuất hàm joinLiveSession, không tìm thấy điểm gọi từ màn hình Học viên [W1]. |
| Backend | CONFIRMED | Quyền và biến đổi dữ liệu xác minh tĩnh. Điểm danh/phút ở đây là kết quả phát liên kết theo lịch; thời gian kết nối thực trong cuộc họp là UNVERIFIED [B5]. |

Đề cương phân trang và kế hoạch tuần là hai nguồn khác nhau. Mobile còn có nhánh ClassroomListView cho syllabus; khi danh sách tuần đang tải hoặc đã tải, kể cả rỗng, màn hình chọn nhánh tuần. Không khẳng định rằng cứ không có tuần thì Mobile tự hiển thị đề cương cũ [M1,M4]. Việc chuẩn bị nội dung trước phiên đọc được mô tả ở [UC04](UC04-course-content-management.md), việc công bố nhận xét ở [UC06](UC06-student-monitoring-feedback.md).
