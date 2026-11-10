# Phản hồi Backend cho "Course Change Request" (09/11/2026) — cập nhật 10/11/2026

Đối chiếu với **mã nguồn thật** (không chỉ OpenAPI). Nhánh `son-dev`. Test: `./mvnw test` toàn bộ pass (xem mục "Test results").

```text
BE-01: FIXED (quy tắc: phương án A)
Quy tắc full + waitlist: đầy chỗ => canRequest=false, POST trả 9409 và KHÔNG tạo yêu cầu. Học viên không tự vào danh sách chờ.
  WAITLISTED do hệ thống gán cho yêu cầu PENDING đã gửi khi lớp vừa đầy (và job dọn dẹp hằng ngày). Admin duyệt thủ công;
  KHÔNG có tự động đẩy hàng chờ lên khi có chỗ, không có thứ tự ưu tiên ngoài thời gian tạo.
Bug đã sửa: canRequest vẫn true khi requestStatus=WAITLISTED (bấm ra 9411) và không xét giới hạn 9413. Nay /available, /catalog và POST dùng chung EnrollmentEligibilityService.evaluate().
Ví dụ GET available khi full: full=true, seatsLeft=0, canRequest=false, badgeLabel="Hết chỗ"
Ví dụ POST khi full: HTTP 409, mã lỗi 9409, message "Lớp học đã đủ sĩ số tối đa" (dạng JSON lỗi đầy đủ chưa đo trên runtime, xem Remaining)
Hủy WAITLISTED: YES (và PENDING), chính chủ; người khác 403
Mã 9409 dùng cho: từ chối tạo yêu cầu (không bao giờ vừa tạo vừa lỗi)
Còn lại: CEFR không kiểm tra ở POST (quyết định: chỉ để gợi ý). Test đồng thời cho POST chưa viết (đang dựa vào khóa dòng student, xem Remaining).

BE-02: FIXED
Phát hiện quan trọng: GET /courses/{id}/weeks* là TEACHER/ADMIN-only (class-level @PreAuthorize), học viên nhận 403.
  Tài liệu 07–08/11 chỉ cho mobile dùng route này => mobile chưa từng gọi được. Không có endpoint tuần nào cho STUDENT.
Đã thêm: GET /student/courses/{courseId}/weeks (PUBLISHED-only, liveMeetingUrl luôn null, một request cho cả lộ trình).
CourseWeekResponse field chính thức: id, classId, weekNumber, startDate, title, goal, status, publishedAt, createdBy, activityCount, createdAt, updatedAt. (courseId/focusArea/endDate trong MD cũ KHÔNG tồn tại; classId, goal là tên thật.)
CourseWeekActivityResponse: như cũ + hasAssignment, effectiveDeadlineAt (additive, nullable). description trong MD cũ = note.
Cách xác định hasAssignment: activity.assignment != null (quan hệ trực tiếp, không suy từ assignmentId vì assignmentId bị ẩn khi bài chưa mở).
Nguồn effectiveDeadlineAt theo user: gia hạn APPROVED của học viên, ngược lại assignment.deadlineAt; tính theo lô (3 truy vấn cho cả lộ trình).
  Cùng quy tắc với AssignmentResponse.effectiveDeadlineAt (đã được điền ở GET /student/assignments, xác nhận bằng code) và với kiểm tra khi nộp bài.
GET weeks/details student-safe: NO cho route cũ (không mở cho student); dùng endpoint student mới.
Lưu ý còn tồn: CourseWeekService.shouldMaskLiveMeetingUrl trả URL cho học viên ACTIVE. Hiện không lộ vì controller chặn student;
  nếu sau này mở route teacher cho student thì phải sửa. activity.attendanceCount/userAttended khai báo trong DTO nhưng chưa được điền.

BE-03: FIXED (tài liệu); enum runtime đã đúng
Review period enum: WEEK | BLOCK | FINAL   (MD cũ ghi WEEKLY: sai)
Extension status enum: REQUESTED | APPROVED | REJECTED   (MD cũ ghi PENDING: sai)
Attendance status enum: ON_TIME | LATE | ABSENT | EXCUSED   (MD cũ ghi ATTENDED: sai)
EnrollmentRequest status: PENDING | WAITLISTED | APPROVED | REJECTED | CANCELLED
Đã sửa tài liệu mobile_changes_2026-11-07_to_11-08_classroom_full.md. Code không đổi enum.
DELETE enrollment response: chưa đối chiếu lại trong đợt này (OpenAPI: EnrollmentRequestResponse). Còn mở.
ErrorResponse example: chưa đo thêm 403/409 thực tế; mã lỗi đã đối chiếu với ErrorCode: 9001 NOT_FOUND 404, 9007 403, 9008 403, 9013 409, 9407 409, 9409 409, 9410 409, 9411 409, 9413 409, 9414 409, 9415 404, 9416 409.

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
Chưa kiểm chứng: JPQL mới của CourseWeekActivityRepository chưa được chạy với DB thật (bộ test hiện không validate truy vấn JPA); test tích hợp Postgres đang bị skip.

BE-05: ALREADY_SUPPORTED (nay có test)
ENDED chỉ cho nộp khi có extension APPROVED còn hạn (đúng như mô tả), thêm 3 test: không gia hạn => 9410; gia hạn hết hạn => 9410; gia hạn còn hạn => nộp được và không bị tính trễ dù hạn gốc đã qua.
Late-joiner: logic có sẵn trong AssignmentSubmissionService (bài trước ngày vào không trễ, ân hạn 7 ngày Thứ 6–CN). Chưa viết test riêng, chưa kiểm leaderboard (late/GRADED).
Quyền alumni: requireAlumniViewer cho đọc sau ENDED nếu từng ACTIVE (không đòi gói). Chưa rà từng endpoint GET (leaderboard, reviews, materials).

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
Docs: mobile_changes_2026-11-07_to_11-08_classroom_full.md đã sửa (waitlist, enum, route tuần). Thêm 3 file mobile_changes_2026-11-10_*.md và file này.
OpenAPI: sinh tự động từ springdoc, sẽ tự cập nhật khi chạy (chưa xuất file api-docs mới). Contract test cho BASIC/PREMIUM/PRO_MAX/alumni/expired plan: mới có cho catalog và week student-view.

Test results: ./mvnw test => 1372 test chạy, 0 lỗi, 86 skipped (10/11/2026). Migration V117 chưa chạy trên Postgres thật.
Remaining blockers:
 1. Chạy migration V117 và khởi động app trên DB thật (Flyway + validate + JPQL mới của BE-04); Docker chưa chạy khi làm.
 3. BE-05: rà quyền alumni từng endpoint GET; test late-joiner/leaderboard.
 4. DELETE enrollment response và ví dụ ErrorResponse thực tế.
 5. Test đồng thời thật sự (POST enrollment, join-live) cần DB tích hợp.
```
