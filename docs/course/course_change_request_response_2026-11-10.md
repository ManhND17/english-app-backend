# Phản hồi Backend cho "Course Change Request" (09/11/2026) — cập nhật 10/11/2026

Đối chiếu với **mã nguồn thật** (không chỉ OpenAPI). Nhánh `son-dev`. Test: `./mvnw test` toàn bộ pass (xem mục "Test results").

```text
BE-01: FIXED (quy tắc: phương án A)
Quy tắc full + waitlist: đầy chỗ => canRequest=false, POST trả 9409 và KHÔNG tạo yêu cầu. Học viên không tự vào danh sách chờ.
  WAITLISTED do hệ thống gán cho yêu cầu PENDING đã gửi khi khóa học vừa đầy (và job dọn dẹp hằng ngày). Admin duyệt thủ công;
  KHÔNG có tự động đẩy hàng chờ lên khi có chỗ, không có thứ tự ưu tiên ngoài thời gian tạo.
Bug đã sửa: canRequest vẫn true khi requestStatus=WAITLISTED (bấm ra 9411) và không xét giới hạn 9413. Nay /available, /catalog và POST dùng chung EnrollmentEligibilityService.evaluate().
Ví dụ GET available khi full: full=true, seatsLeft=0, canRequest=false, badgeLabel="Hết chỗ"
Ví dụ POST khi full: HTTP 409, body {"timestamp":"...","status":409,"error":"Conflict","code":9409,"message":"Khóa học đã đủ sĩ số tối đa","path":"/api/v1/student/courses/{id}/enrollment-requests"} (đo trên runtime)
Hủy WAITLISTED: YES (và PENDING), chính chủ; người khác 403
Mã 9409 dùng cho: từ chối tạo yêu cầu (không bao giờ vừa tạo vừa lỗi)
CEFR không kiểm tra ở POST (quyết định: chỉ để gợi ý). Đã chạy 6 POST song song cùng học viên trên Postgres thật: 1 thành công, 5 lỗi 409, DB chỉ có 1 yêu cầu mở.

BE-02: FIXED
Phát hiện quan trọng: GET /courses/{id}/weeks* là TEACHER/ADMIN-only (class-level @PreAuthorize), học viên nhận 403.
  Tài liệu 07–08/11 chỉ cho mobile dùng route này => mobile chưa từng gọi được. Không có endpoint tuần nào cho STUDENT.
Đã thêm: GET /student/courses/{courseId}/weeks (PUBLISHED-only, liveMeetingUrl luôn null, một request cho cả lộ trình).
CourseWeekResponse field chính thức: id, courseId, weekNumber, startDate, title, goal, status, publishedAt, createdBy, activityCount, createdAt, updatedAt. (focusArea/endDate trong MD cũ KHÔNG tồn tại; goal là tên thật. Field khóa học từng tên `classId`, nay là `courseId`.)
CourseWeekActivityResponse: như cũ + hasAssignment, effectiveDeadlineAt (additive, nullable). description trong MD cũ = note.
Cách xác định hasAssignment: activity.assignment != null (quan hệ trực tiếp, không suy từ assignmentId vì assignmentId bị ẩn khi bài chưa mở).
Nguồn effectiveDeadlineAt theo user: gia hạn APPROVED của học viên, ngược lại assignment.deadlineAt; tính theo lô (3 truy vấn cho cả lộ trình).
  Cùng quy tắc với AssignmentResponse.effectiveDeadlineAt (đã được điền ở GET /student/assignments, xác nhận bằng code) và với kiểm tra khi nộp bài.
GET weeks/details student-safe: NO cho route cũ (không mở cho student); dùng endpoint student mới.
Lưu ý còn tồn: CourseWeekService.shouldMaskLiveMeetingUrl trả URL cho học viên ACTIVE. Hiện không lộ vì controller chặn student;
  nếu sau này mở route teacher cho student thì phải sửa. activity.userAttended nay được điền ở API học viên cho LIVE_SESSION (một truy vấn theo lô); attendanceCount vẫn không điền.

BE-03: FIXED (tài liệu); enum runtime đã đúng
Review period enum: WEEK | BLOCK | FINAL   (MD cũ ghi WEEKLY: sai)
Extension status enum: REQUESTED | APPROVED | REJECTED   (MD cũ ghi PENDING: sai)
Attendance status enum: ON_TIME | LATE | ABSENT | EXCUSED   (MD cũ ghi ATTENDED: sai)
EnrollmentRequest status: PENDING | WAITLISTED | APPROVED | REJECTED | CANCELLED
Đã sửa tài liệu mobile_changes_2026-11-07_to_11-08_classroom_full.md. Code không đổi enum.
DELETE enrollment response: đã đo thực tế: HTTP 200, data là EnrollmentRequestResponse đầy đủ (id, courseId, courseName, status...), không phải data:null.
ErrorResponse (đo thực tế, có test ErrorResponseContractTest): {timestamp, status, error, code, message, path}, ví dụ 403/9007 và 409/9409; mã lỗi đã đối chiếu với ErrorCode: 9001 NOT_FOUND 404, 9007 403, 9008 403, 9013 409, 9407 409, 9409 409, 9410 409, 9411 409, 9413 409, 9414 409, 9415 404, 9416 409.

BE-04: FIXED (rà đủ các điểm vào của nội dung COURSE scope)
Lỗi bảo mật đã sửa (CourseContentAccess.usable): nhánh "hoạt động trong tuần đã xuất bản" so refId với MỌI loại hoạt động (kể cả grammarPointId),
  và nhánh "tài liệu" coi refId của topic/scenario/exercise/word là id của teaching material. Id là số nhỏ tự tăng (Topic dùng Short) nên rất dễ trùng:
  học viên có hoạt động VOCABULARY refId=5 hoặc một tài liệu id=5 sẽ mở được topic/scenario/bài tập/từ phát âm COURSE id=5 của khóa khác.
  Nay: kiểm tra theo đúng loại (activityType = moduleType, refId), chỉ tuần PUBLISHED (bỏ ngoại lệ "khóa ENDED thấy cả tuần DRAFT"), chỉ khóa đang is_active; bỏ nhánh tài liệu.
Lỗi chức năng đã sửa: bài tập kỹ năng (READING/LISTENING/GRAMMAR) COURSE chỉ mở được qua assignment nên hoạt động tự học trong tuần xuất bản (không có assignment) không làm được. Nay mở được qua hoạt động tuần đúng loại.
Đã rà, đạt (ALREADY_SUPPORTED): topic detail, vocabulary detail, speaking scenario detail và bắt đầu phiên, IPA pronunciation assess đều đi qua usable(); danh sách topic/exercise/vocabulary cho học viên chỉ lấy SYSTEM scope (COURSE không lọt vào thư viện chung);
  materials (/courses/{courseId}/materials, view, download): kiểm tra thành viên ACTIVE hoặc alumni và material thuộc đúng courseId (không IDOR theo materialId).
Hạn chế còn lại (an toàn nhưng chặt hơn spec): IPA phoneme detail không bao giờ trả example word COURSE cho học viên, kể cả từ được giao (muốn luyện phải gọi assess theo id).
Quyền truy cập học liệu khác quyền nộp bài: nộp bài vẫn đi qua AssignmentSubmissionService (ACTIVE + ENDED/gia hạn), không đổi.
Đã kiểm chứng trên Postgres 15 thật (10/11/2026): JPQL mới chạy đúng. Học viên của khóa có hoạt động VOCABULARY refId=900 mở được topic COURSE 900; topic COURSE 901 (chỉ có hoạt động PRONUNCIATION refId=901 và hoạt động ở tuần DRAFT) trả 404; người ngoài khóa nhận 404.

BE-05: FIXED
ENDED chỉ cho nộp khi có extension APPROVED còn hạn (3 test). Hạn áp dụng cho học viên nay có một nguồn duy nhất, AssignmentDeadlines.effective, dùng chung cho danh sách bài tập, lộ trình tuần và kiểm tra khi nộp.
Cờ trễ tách thành AssignmentDeadlines.isLate (hàm thuần) với test ngày cố định: quá hạn hiệu lực thì trễ; bài mở trước ngày vào khóa là ôn tập; vào Thứ 6–CN được 7 ngày ân hạn (biên 7 ngày); vào giữa tuần không có ân hạn.
Quyền cựu học viên: mọi endpoint theo khóa (assignments, my-submission, vocabulary-progress, leaderboard, reviews, weeks, materials) đi qua requireAlumniViewer/requireCourseViewer, đọc được sau ENDED dù hết gói, không nộp mới ngoài ngoại lệ gia hạn.
Đã sửa 3 lỗi: (1) GET /student/assignments ẩn khóa ENDED của cựu học viên hết gói, nay luôn hiện khóa ENDED; (2) bảng xếp hạng coi bài đã nộp chưa chấm là 0 điểm, nay averageScore chỉ tính bài có điểm; (3) học viên xếp hạng được tuần DRAFT qua weekId, nay trả weekId null.
Đã kiểm chứng trên Postgres thật (cựu học viên không có gói thấy bài của khóa ENDED và không thấy khóa đang chạy; leaderboard tuần nháp trả weekId null).
Đã rà thêm sau review cuối: job hết hạn gói hằng đêm đưa học viên của khóa ENDED sang INACTIVE nên cựu học viên mất quyền xem lại; nay loại khóa ENDED khỏi hai truy vấn hết hạn (có test tích hợp Postgres). Bảng xếp hạng WEEK chỉ tính bài mở sau ngày học viên vào. Hạn nộp mặc định của hoạt động (Thứ 6–CN đến Chủ nhật tuần sau, hạn riêng) dùng chung một hàm cho xuất bản tuần và kéo hoạt động sang ngày khác. Tiến độ tuần của giáo viên dùng cờ late đã lưu lúc nộp (tính cả gia hạn). Xếp hạng không dùng cờ late nên không bị phạt trễ.

BE-06: FIXED
Idempotent tuần tự: đã có (tìm attendance theo activity+student, ràng buộc unique uq_activity_student_attendance).
Race song song: trước đây hai request đầu tiên đồng thời có thể làm request sau lỗi 500 do vi phạm unique. Nay khóa dòng activity (PESSIMISTIC_WRITE) khi join, request sau thấy attendance của request đầu và trả lại, không cộng phút lần hai. Có test idempotency (tuần tự); test song song thực sự cần DB.
studyMinutes: tổng phút của buổi (thời lượng buổi, mặc định 60), không phải phút cộng thêm. Mobile không tự cộng.
attendanceStatus thực tế: ON_TIME | LATE (trong 15 phút kể từ giờ bắt đầu là ON_TIME).
Rủi ro còn: studyMinutes cộng theo thời lượng dự kiến ngay khi bấm vào, không đo thời gian ở lại thực tế.

BE-07: IMPLEMENTED
Endpoint: GET /api/v1/student/courses/catalog (không phải /courses/catalog: đặt dưới /student để có CTA theo người dùng, không đổi SecurityConfig). Schema: xem mobile_changes_2026-11-10_course_catalog.md.
Admin curation (Phase 2): shortDescription, thumbnailUrl, isFeatured, featuredOrder, migration V117.

BE-08: PARTIAL
Docs: sửa mobile_changes_2026-11-07_to_11-08_classroom_full.md (waitlist, enum, route tuần); thêm 3 file mobile_changes_2026-11-10_*.md và file này.
Contract/unit test: catalog (BASIC, PREMIUM, PRO_MAX, waitlisted/pending, đầy, đóng, nháp, phân trang), roadmap học viên, BE-04, BE-05, join-live.
OpenAPI: springdoc sinh tự động tại /v3/api-docs khi chạy app (chưa lưu file vào repo; xuất lại khi bàn giao cho mobile). Chưa thêm @ApiResponse/@ExampleObject cho ErrorResponse.

Test results: ./mvnw test => 1383 test chạy, 0 lỗi, 91 skipped (10/11/2026; 5 test tích hợp Postgres mới nằm trong số skipped khi không đặt ONBOARDING_TEST_JDBC_URL, đã chạy riêng và đạt 5/5).
Remaining blockers:
 1. Production: kiểm tra flyway_schema_history trước khi deploy (xem mục "Phát hiện khi chạy thật", V112/V118).
 2. Bản phản hồi chưa có file OpenAPI xuất ra và chưa có @ExampleObject cho ErrorResponse.
 3. CourseContentAccess.usable() không kiểm tra gói hiện tại của học viên: học liệu COURSE vẫn mở được đến khi job hết hạn gói chạy lúc nửa đêm (đã bàn, mức thấp, giữ nguyên vì usable() được gọi ở nhiều nơi).
 4. Cần chạy giao diện admin trên trình duyệt (mới build thành công).
```

## Kiểm chứng runtime (Postgres 15, app profile local, 10/11/2026)
Flyway áp dụng V102→V117 thành công, Hibernate `validate` đạt với 4 cột mới. Dữ liệu QA đã dọn sạch sau khi test.
- GET /student/courses/catalog: BASIC thấy khóa PRO_MAX/PREMIUM với `UPGRADE_PLAN`; không có khóa DRAFT; teacher chỉ gồm id, fullName, avatarUrl; `size=500` bị cắt về 20; `/available` của BASIC vẫn `[]`.
- PREMIUM: khóa còn chỗ `REQUEST_ENROLLMENT`; khóa PRO_MAX `UPGRADE_PLAN`; khóa đầy `NOT_AVAILABLE`; POST khóa đầy 409/9409, POST khóa PRO_MAX 409/9407, POST trùng 409/9411; sau khi gửi đơn catalog trả `VIEW_REQUEST`; đơn `WAITLISTED` thì `canRequest=false` ở /available và `VIEW_REQUEST` ở catalog; hủy WAITLISTED 200.
- 6 POST song song cùng học viên: 1 thành công (200), 5 lỗi 409, DB chỉ có 1 yêu cầu mở.
- GET /student/courses/{id}/weeks: chỉ tuần PUBLISHED, `liveMeetingUrl` null, người ngoài khóa 403/9007, gói không đủ 409/9013; route cũ /courses/{id}/weeks với STUDENT: 403.
- Admin: PUT với isFeatured/featuredOrder/shortDescription/thumbnailUrl lưu đúng; thumbnailUrl không phải https bị 400; tắt nổi bật + chuỗi rỗng xoá các field.

## Phát hiện khi chạy thật (không thuộc các thay đổi trên) và cách đã xử lý
1. **Hai migration cùng version 112** làm app không khởi động được trên main ("Found more than one migration with version 112").
   Đã sửa: giữ `V112__teacher_student_chat.sql` (vào main trước, ngày 09/11), đổi `V112__daily_xp_and_scheduler_locks.sql` thành `V118__daily_xp_and_scheduler_locks.sql` và làm idempotent (IF NOT EXISTS).
   Không migration V113..V117 phụ thuộc cứng vào hai file này. Đã chạy chuỗi V1..V118 trên DB rỗng: 113 migration thành công, app khởi động, Hibernate validate đạt.
   **DB đã chạy file XP dưới số 112 (thường là DB dev nhánh son-dev, chưa từng chạy file chat):** `FlywayConfig` tự `repair` khi khởi động nên checksum 112 bị ghi đè thành của file chat và Flyway coi như chat đã chạy, trong khi bảng `chat_*` chưa được tạo.
   Hãy chạy tay file `V112__teacher_student_chat.sql` (idempotent) rồi khởi động lại; V118 sẽ tự chạy lại an toàn. DB nào đã chạy cả hai (như DB local đã dùng `V112_1`) thì chỉ cần sửa lịch sử:
   `UPDATE flyway_schema_history SET version='118', script='V118__daily_xp_and_scheduler_locks.sql' WHERE version='112' AND description LIKE 'daily xp%';` rồi
   `UPDATE flyway_schema_history SET version='112', script='V112__teacher_student_chat.sql' WHERE version='112.1';` (chạy đúng thứ tự này).
   Production: cần kiểm tra `flyway_schema_history` trước khi deploy. Nếu prod chỉ có chat ở 112 thì không cần làm gì thêm, V118 sẽ chạy mới.
2. **Thiếu bean `applicationTaskExecutor`**: Boot không tạo vì repo có `ScheduledThreadPoolExecutor` (cũng là `Executor`), nhưng `AdminLeaderboardService` và `AdminLeagueService` inject theo tên bean này. Đã sửa bằng `ApplicationTaskExecutorConfiguration` (cùng builder của Boot).
3. `CourseRequest` có mặc định `maxStudents=30`, `isActive=true` nên PUT /admin/courses/{id} thiếu hai field này đặt lại sức chứa về 30 và bật lại khóa. Đã sửa: bỏ mặc định ở DTO, null nghĩa là giữ nguyên khi sửa; khi tạo vẫn dùng `course.default-max-students` và khóa mới hoạt động (có test).

## Review cuối (workflow nhiều tác tử, 10/11/2026)
8 reviewer song song (đồng thời, bảo mật, hợp đồng và đối chiếu tài liệu, persistence, quy tắc nghiệp vụ, chất lượng test, frontend, quy ước) tìm 32 ứng viên; mỗi ứng viên được 3 người phản biện độc lập kiểm chứng: 25 được xác nhận, 7 bị bác. Thêm một bước tìm khoảng trống so với yêu cầu gốc (BE-01..BE-08, T01..T16).
Đã xử lý:
- join-live: nay đi qua `requireActiveStudent` (khóa đang hoạt động, gói còn hiệu lực, đúng thứ tự trước khi đọc link), từ chối tuần chưa xuất bản và buổi đã hủy (9424). Kiểm chứng trên Postgres: 6 join song song cho 6 kết quả 200 giống nhau, 1 dòng điểm danh, phút học cộng đúng 1 lần (3600 giây, activity_count 1).
- Va chạm GRAMMAR: hoạt động gợi ý tự động lưu id điểm ngữ pháp vào refId; truy vấn `existsInPublishedWeeksForStudent` bỏ qua dòng có `refId = grammarPointId` (an toàn theo hướng từ chối).
- `ATTENDABLE_SCOPE` làm bài của khóa ENDED lọt vào danh sách "việc cần làm" và "quá hạn" dù không nộp được: tách `READABLE_SCOPE` chỉ cho danh sách Tất cả/Đã nộp/Đã chấm.
- Job hết hạn gói không còn đưa cựu học viên của khóa ENDED ra khỏi khóa (khoảng trống lớn nhất so với T11).
- Bảng xếp hạng tuần cho học viên vào muộn; tiến độ tuần của giáo viên dùng cờ late đã lưu; hạn nộp mặc định của hoạt động dùng một hàm chung; `userAttended` cho học viên.
- Dọn mã: xóa `TeachingMaterialRepository.existsForStudent` và import thừa.
- Frontend: thứ tự nổi bật để trống gửi 999 (thay được giá trị cũ), nút tải ảnh dùng được bằng bàn phím, class riêng cho khu vực tải ảnh, chặn lưu khi đang tải ảnh.
- Tài liệu: sửa 10 chỗ lệch giữa tài liệu và code (mẫu DELETE, mẫu `/available`, mẫu tuần/hoạt động, mẫu gia hạn, bảng mã lỗi 9008/8112, mục 2.10, tuyên bố `weekId`, thứ tự ưu tiên CTA, thứ tự mã lỗi POST, mã 9008 cho API tuần).
- Test: 5 test tích hợp Postgres cho truy vấn JPQL (chạy với `ONBOARDING_TEST_JDBC_URL=jdbc:postgresql://127.0.0.1:55440/postgres`), join-live (đủ các nhánh từ chối), hủy yêu cầu `WAITLISTED`, validation `CourseRequest`, quyền cựu học viên với `CourseAccessService`, hình dạng JSON lỗi.
- Đo N+1: roadmap 10 tuần, 52 hoạt động, 20 bài tập tốn 9 câu SQL (cố định).
Không xử lý (có lý do): quyền theo gói trong `CourseContentAccess.usable()` (mức thấp, xem Remaining); các ứng viên bị bác như "khóa sắp mở không thể tới được qua vòng đời tự động" (0/3) và "cấu hình kích thước trang catalog" (0/3).
