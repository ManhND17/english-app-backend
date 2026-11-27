# Kế Hoạch Thực Hiện & Checklist Nghiệm Thu: Quản Lý Khóa Học Theo Tuần (Module 4)

> **Tài liệu Kế hoạch Kỹ thuật & Tiêu chí Nghiệm thu Backend**
> **Ngày lập:** 07/11/2026 | **Phiên bản:** 1.0
> **Tài liệu thiết kế gốc:** [weekly_course_design.md](weekly_course_design.md)
> **Tài liệu phối hợp:**
> - [../../permissions/role_permission_design.md](../../permissions/role_permission_design.md): Phân quyền chi tiết, hai kho học liệu (`SYSTEM` vs `COURSE`).
> - [course_management_plan.md](../course_management_plan.md): Tái cấu trúc trang chi tiết khóa học.
> - [../../chat/teacher_student_chat_design.md](../../chat/teacher_student_chat_design.md): Hệ thống chat khóa học Pro Max.

---

## 1. Mục Tiêu & Phạm Vi Triển Khai

Chuyển đổi toàn diện hệ thống quản lý đào tạo từ mô hình tĩnh (`syllabus_items` cũ) sang **Khóa học theo tuần (Weekly Course Management)**:
1. **Chuẩn hóa khóa học:** 2 loại khóa học (`PREMIUM`, `PRO_MAX`), cấu hình sĩ số tối đa, tự động chuyển trạng thái vòng đời (`DRAFT` ➔ `ENROLLING` ➔ `IN_PROGRESS` ➔ `ENDED`).
2. **Hai kho học liệu độc lập:** Kho dùng chung toàn hệ thống (`content_scope = 'SYSTEM'`) và kho khóa học (`content_scope = 'COURSE'`).
3. **Lộ trình Tuần ➔ Ngày ➔ Hoạt động:** Xuất bản tuần tự động sinh bài tập hàng ngày (`assignments`) kèm cơ chế khóa idempotent.
4. **Quy trình Vào khóa học & Tuyển sinh:** Lọc khóa phù hợp (gói, CEFR ±1 bậc, sĩ số), học viên xin vào khóa học, Admin xét duyệt khóa hàng (pessimistic lock).
5. **Chấm điểm, Cho lại điểm & Gia hạn cá nhân:** Tự động chấm (`auto_score`), giáo viên cho lại điểm (`score`), học viên xin gia hạn cá nhân tối đa 7 ngày.
6. **Nhận xét định kỳ 3 cấp độ (Khóa học Pro Max):** Nhận xét Tuần, Khối 4 tuần và Cuối khóa; Azure OpenAI soạn nháp; Job kiểm tra và gửi cảnh báo quá hạn 3 ngày.
7. **Buổi học trực tuyến (`LIVE_SESSION`) & Bảng xếp hạng:** Nhắc trước 15 phút, tính điểm xếp hạng tuần/khóa, chế độ cựu học viên (`Alumni Viewer`).

---

## 2. Kế Hoạch Phân Kỳ Triển Khai (5 Giai Đoạn)

```
┌────────────────────────────────────────────────────────────────────────┐
│ GIAI ĐOẠN 1: Nền tảng Khóa học, Hai kho học liệu & Lộ trình tuần      │
│ - Migration V104: courses, course_weeks, course_week_activities        │
│ - Content scope trên các bảng học liệu                                │
│ - CRUD lộ trình tuần & Hoạt động ngày                                 │
│ - Transaction xuất bản tuần (Publish) sinh bài tập tự động             │
└──────────────────────────────────┬─────────────────────────────────────┘
                                   │
                                   ▼
┌────────────────────────────────────────────────────────────────────────┐
│ GIAI ĐOẠN 2: Tuyển sinh & Xét duyệt vào khóa học (Enrollment)               │
│ - Bảng enrollment_requests                                             │
│ - Thuật toán lọc khóa học phù hợp theo gói và CEFR                     │
│ - Luồng học viên xin vào khóa học & Admin duyệt có khóa chống vượt sĩ số    │
│ - Bắn thông báo gợi ý khóa khi học viên nâng gói                       │
└──────────────────────────────────┬─────────────────────────────────────┘
                                   │
                                   ▼
┌────────────────────────────────────────────────────────────────────────┐
│ GIAI ĐOẠN 3: Chấm điểm, Cho lại điểm & Gia hạn nộp bài cá nhân         │
│ - Cập nhật assignments & assignment_submissions                        │
│ - Bảng assignment_extensions                                           │
│ - Giáo viên cho lại điểm (Override score) & Nhận xét audio/text        │
│ - Học viên xin gia hạn & Giáo viên duyệt / chủ động gia hạn            │
│ - Mobile API hiển thị bài tập theo deadline hiệu lực                   │
└──────────────────────────────────┬─────────────────────────────────────┘
                                   │
                                   ▼
┌────────────────────────────────────────────────────────────────────────┐
│ GIAI ĐOẠN 4: Nhận xét định kỳ Pro Max, AI nháp & Buổi học trực tuyến   │
│ - Bảng course_reviews & Job kiểm tra hạn 3 ngày (08:00 hàng ngày)      │
│ - Azure OpenAI tích hợp viết nháp nhận xét tiếng Việt                  │
│ - Hoạt động LIVE_SESSION: ràng buộc khóa học Pro Max, nhắc trước 15 phút    │
│ - Giám sát trễ hạn nhận xét cho Admin                                 │
└──────────────────────────────────┬─────────────────────────────────────┘
                                   │
                                   ▼
┌────────────────────────────────────────────────────────────────────────┐
│ GIAI ĐOẠN 5: Bảng xếp hạng, Cựu học viên & Chuyển đổi dữ liệu cũ      │
│ - Bảng xếp hạng tuần & khóa (Leaderboard) cache 10 phút                │
│ - Quyền cựu học viên (Alumni Viewer) sau khi khóa kết thúc             │
│ - Gợi ý tuần theo CEFR & Sao chép tuần giữa các khóa học                   │
│ - Data Migration chuyển đổi dữ liệu syllabus_items cũ                  │
└──────────────────────────────────┬─────────────────────────────────────┘
                                   │
                                   ▼
┌────────────────────────────────────────────────────────────────────────┐
│ GIAI ĐOẠN 6: Chat Giáo viên – Học viên Khóa học Pro Max (Realtime)          │
│ - Migration V106: chat_conversations, chat_messages                    │
│ - Hạ tầng WebSocket / STOMP + Redis Pub/Sub đa instance                │
│ - REST API gửi nhận tin, chống trùng lặp (client_message_id)          │
│ - Kiểm soát điều kiện chat (học viên ACTIVE khóa học Pro Max, chưa ENDED)   │
│ - Tích hợp FCM Push Notification khi người nhận offline                │
└────────────────────────────────────────────────────────────────────────┘
```

---

## 3. Chi Tiết Kỹ Thuật Từng Giai Đoạn

### Giai Đoạn 1: Nền Tảng Khóa Học, Hai Kho Học Liệu & Lộ Trình Tuần

#### 1. Mục tiêu kỹ thuật
- Nâng cấp schema khóa học, thiết lập cơ chế 2 kho học liệu `SYSTEM` và `COURSE`.
- Xây dựng cấu trúc cây Lộ trình: `Class` ➔ `CourseWeek` ➔ `CourseWeekActivity`.
- Hiện thực hóa logic xuất bản tuần: sinh tự động các bản ghi `assignments` tương ứng trong một transaction an toàn.

#### 2. Các nhiệm vụ chi tiết (Tasks)
- **Task 1.1 (DB Migration):** Viết script Flyway `V104__course_management.sql`:
  - `ALTER TABLE courses`: cập nhật `required_plan` (chỉ nhận `PREMIUM`/`PRO_MAX`), thêm `max_students` (default 30), `status` (`DRAFT`, `ENROLLING`, `IN_PROGRESS`, `ENDED`), `enrollment_open_at`, `enrollment_close_at`.
  - Thêm cột `content_scope VARCHAR(20) DEFAULT 'SYSTEM'` trên: `topics`, `grammar_points`, `skill_exercises`, `speaking_scenarios`, `ipa_example_words`.
  - Tạo bảng `course_weeks` và `course_week_activities`.
  - `ALTER TABLE assignments`: thêm `available_from`, `week_activity_id BIGINT UNIQUE`.
- **Task 1.2 (Entity & Repository):**
  - Cập nhật `CourseEntity`, tạo mới `CourseWeekEntity`, `CourseWeekActivityEntity`.
  - Tạo `CourseWeekRepository`, `CourseWeekActivityRepository`.
- **Task 1.3 (Scope Access Guard):**
  - Xây dựng `CourseContentAccess.requireAssigned(studentId, type, refId)`: chặn học viên truy cập học liệu kho `COURSE` nếu không có bài tập đang mở.
- **Task 1.4 (Week & Activity Service):**
  - `CourseWeekService`: CRUD tuần học, kiểm tra số tuần duy nhất trong khóa học (`9404 COURSE_WEEK_EXISTS`), kiểm tra điều kiện xóa tuần (`9405 COURSE_WEEK_HAS_SUBMISSIONS`).
  - `CourseActivityService`: CRUD hoạt động ngày. Validate học liệu tồn tại và đúng loại (`9401 WEEK_ACTIVITY_INVALID`), chặn thêm `LIVE_SESSION` vào khóa học Premium (`9408 LIVE_SESSION_NOT_ALLOWED`).
- **Task 1.5 (Publish Logic & Assignment Generation):**
  - `CourseWeekPublishService.publishWeek(weekId, actorId)`:
    - Khóa bi quan dòng `course_weeks`.
    - Kiểm tra tuần có ít nhất 1 hoạt động.
    - Duyệt các hoạt động (trừ `MATERIAL`, `LIVE_SESSION`): tạo hoặc cập nhật bản ghi `assignments`.
    - Đổi trạng thái sang `PUBLISHED`.
    - Bắn notification thông báo tới toàn bộ học viên `ACTIVE` của khóa học.
- **Task 1.6 (Controller & DTO):**
  - Tạo `CourseWeekController`, `CourseActivityController` với đầy đủ `@PreAuthorize`.
  - Endpoint tiến độ học tập: `GET /courses/{id}/weeks/{weekId}/progress`.

---

### Giai Đoạn 2: Tuyển Sinh & Xét Duyệt Vào Khóa học (Enrollment)

#### 1. Mục tiêu kỹ thuật
- Cung cấp danh sách khóa học phù hợp với trình độ và gói dịch vụ của học viên.
- Quản lý quy trình đăng ký khóa học: học viên gửi yêu cầu ➔ Admin xét duyệt có kiểm tra xung đột sĩ số bằng khóa DB.

#### 2. Các nhiệm vụ chi tiết (Tasks)
- **Task 2.1 (DB Migration - bảng tuyển sinh):**
  - Tạo bảng `enrollment_requests` với ràng buộc duy nhất một phần: mỗi học viên chỉ có 1 yêu cầu `PENDING` cho 1 khóa học (`UNIQUE(course_id, student_id)` where `status = 'PENDING'`).
- **Task 2.2 (Entity & Repository):**
  - Tạo `EnrollmentRequestEntity` và `EnrollmentRequestRepository`.
- **Task 2.3 (Thuật toán khóa học phù hợp):**
  - `EnrollmentQueryService.getAvailableCoursesForStudent(studentId)`:
    - Lọc khóa học có `status` là `ENROLLING` hoặc `IN_PROGRESS`, `is_active = true`.
    - Lọc khóa học chưa quá hạn `enrollment_close_at`.
    - Kiểm tra gói: Premium chỉ thấy khóa học Premium; Pro Max thấy cả Premium và Pro Max.
    - So khớp trình độ: `ABS(class.cefr_level - student.current_cefr) <= 1`.
    - Tính số chỗ còn lại: `seatsLeft = max_students - count(ACTIVE students)`.
    - Gắn trạng thái yêu cầu của học viên (`PENDING`, `NONE`).
- **Task 2.4 (Luồng học viên xin vào khóa học):**
  - `EnrollmentCommandService.createRequest(studentId, courseId, message)`:
    - Kiểm tra khóa học mở đăng ký, kiểm tra trùng yêu cầu (`9411 ENROLLMENT_REQUEST_EXISTS`).
- **Task 2.5 (Admin phê duyệt có khóa đồng thời):**
  - `EnrollmentCommandService.approveRequest(requestId, adminId)`:
    - `@Transactional`: Khóa dòng `courses` (`Pessimistic Write Lock`).
    - Kiểm tra gói học viên còn hạn (`9407 COURSE_PLAN_REQUIRED`).
    - Kiểm tra sĩ số thực tế: nếu `count >= max_students` ➔ ném lỗi `9409 COURSE_FULL`.
    - Cập nhật yêu cầu sang `APPROVED`, tạo bản ghi `course_students` (`ACTIVE`).
    - Bắn thông báo đẩy cho học viên.
- **Task 2.6 (Tương tác gói dịch vụ):**
  - Lắng nghe event mua gói thành công: bắn thông báo nhắc Admin kèm link gợi ý khóa học `GET /admin/courses/suggestions?studentId=`.
  - Tự động hủy (`CANCELLED`) các yêu cầu `PENDING` nếu học viên bị hạ/mất gói.

---

### Giai Đoạn 3: Chấm Điểm, Cho Lại Điểm & Gia Hạn Nộp Bài Cá Nhân

#### 1. Mục tiêu kỹ thuật
- Tách bạch điểm chấm tự động của hệ thống và điểm đánh giá chính thức của giáo viên.
- Cho phép học viên xin gia hạn cá nhân và giáo viên phê duyệt độc lập mà không ảnh hưởng tới cả khóa học.

#### 2. Các nhiệm vụ chi tiết (Tasks)
- **Task 3.1 (DB Migration):**
  - Bảng `assignment_submissions`: thêm `auto_score NUMERIC(5,2)`, `score_overridden_by BIGINT`, `score_overridden_at TIMESTAMP`, `late BOOLEAN DEFAULT FALSE`.
  - Tạo bảng `assignment_extensions` (`UNIQUE(assignment_id, student_id)`).
- **Task 3.2 (Entity & Repository):**
  - Cập nhật `AssignmentSubmissionEntity`, tạo `AssignmentExtensionEntity`, `AssignmentExtensionRepository`.
- **Task 3.3 (Logic nộp bài & Chấm tự động):**
  - Nâng cấp `AssignmentSubmissionService`:
    - Khi học viên nộp bài: chấm tự động, ghi đồng thời vào `auto_score` và `score`.
    - Kiểm tra hạn nộp hiệu lực: lấy hạn gia hạn (`requested_deadline` nếu đã `APPROVED`), nếu không lấy `deadline_at` của bài tập.
    - Đánh dấu `late = true` nếu nộp sau ngày dự kiến của hoạt động tuần (nhưng vẫn trước deadline).
- **Task 3.4 (Xem chi tiết bài làm & Giáo viên cho lại điểm):**
  - `AssignmentSubmissionService.getSubmissionDetail(teacherId, courseId, assignmentId, submissionId)`:
    - Trả về `AssignmentSubmissionDetailResponse` gồm thông tin bài nộp và `SubmissionResultResponse`:
      - Bài kỹ năng & Ngữ pháp: từng câu hỏi, đáp án chọn vs đáp án đúng, giải thích, transcript bài nghe.
      - Luyện nói AI: transcript các lượt hội thoại, file audio ghi âm giọng nói của học viên từng lượt, điểm chi tiết (fluency, intonation, task completion) và nhận xét AI.
      - Phát âm IPA: file audio học viên đọc, điểm chi tiết Azure Speech (độ chính xác, lưu loát, đầy đủ, trọng âm).
      - Từ vựng: snapshot danh sách từ, số lượt chơi minigame, các từ/câu trả lời sai.
  - `TeacherGradingService.overrideGrade(submissionId, score, commentText, audioUrl, teacherId)`:
    - Giáo viên dựa vào chi tiết bài làm để quyết định giữ nguyên điểm tự động hoặc đặt `score` mới.
    - Giữ nguyên `auto_score`, cập nhật `score`, gán `score_overridden_by/at`, tăng `grading_revision`.
    - Bắn thông báo cập nhật điểm cho học viên kèm nhận xét text và file ghi âm nhận xét giọng nói.
- **Task 3.5 (Quy trình gia hạn cá nhân):**
  - `AssignmentExtensionService`:
    - Học viên gửi đơn xin gia hạn: kiểm tra khóa học chưa `ENDED` (`9410 COURSE_CLOSED`), kiểm tra số ngày lùi không vượt quá `course.extension.max-days` (7 ngày) (`9412 EXTENSION_INVALID`).
    - Giáo viên duyệt (`APPROVED`) hoặc từ chối (`REJECTED`).
    - Giáo viên chủ động gia hạn riêng cho học viên: tạo bản ghi `APPROVED` trực tiếp.
- **Task 3.6 (Mobile API hiển thị bài tập):**
  - Cập nhật các endpoint bài tập mobile: chỉ trả về bài có `available_from <= now()`, trường `deadline` trả về hạn nộp hiệu lực riêng của học viên đó.

---

### Giai Đoạn 4: Nhận Xét Định Kỳ Pro Max, AI Soạn Nháp & Buổi Học Trực Tuyến

#### 1. Mục tiêu kỹ thuật
- Tự động hóa chu kỳ nhận xét định kỳ (Tuần, Khối 4 tuần, Cuối khóa) cho khóa học Pro Max kèm cam kết hạn 3 ngày.
- Tích hợp Azure OpenAI hỗ trợ giáo viên soạn nháp nhận xét chất lượng cao.
- Quản lý buổi học online `LIVE_SESSION` an toàn, đúng phân quyền khóa học.

#### 2. Các nhiệm vụ chi tiết (Tasks)
- **Task 4.1 (DB Migration):**
  - Tạo bảng `course_reviews` với ràng buộc `UNIQUE(course_id, student_id, period_type, period_index)`.
- **Task 4.2 (Entity & Repository):**
  - Tạo `CourseReviewEntity`, `CourseReviewRepository`.
- **Task 4.3 (Số liệu tổng hợp kỳ):**
  - `CourseReviewStatsService.aggregatePeriodStats(courseId, studentId, periodType, periodIndex)`:
    - Đếm số bài đã nộp, bài trễ, bài chưa làm.
    - Tính điểm trung bình theo kỹ năng (`VOCABULARY`, `READING`, `LISTENING`, `SPEAKING`, `PRONUNCIATION`).
    - Thống kê số ngày có hoạt động học trong kỳ.
- **Task 4.4 (Job Scheduler nhận xét & Cảnh báo quá hạn):**
  - `CourseReviewScheduler` (chạy mỗi ngày lúc `08:00` theo cấu hình `course.review.check-time`):
    - Quét các khóa học `PRO_MAX` có kỳ vừa kết thúc: tự động tạo các bản ghi `course_reviews` ở trạng thái `PENDING` với `due_at = period_end 23:59 + 3 ngày`.
    - Gửi thông báo nhắc việc hàng ngày cho giáo viên khi còn nhận xét `PENDING`/`DRAFT` trong hạn.
    - Quét nhận xét quá hạn (`now > due_at` và chưa gửi): gửi cảnh báo khẩn cấp tới giáo viên và **toàn bộ Admin** (đúng 1 lần qua cờ `overdue_notified_at`).
- **Task 4.5 (Tích hợp AI soạn nháp nhận xét):**
  - `AiCourseReviewService.generateDraftReview(reviewId)`:
    - Lấy `stats_snapshot`, tạo prompt tiếng Việt chuẩn mực gửi tới Azure OpenAI.
    - AI trả về nhận xét chi tiết, điểm mạnh, điểm cần cải thiện và gợi ý điểm đánh giá từng kỹ năng (1-5).
    - Lưu vào bản ghi với cờ `ai_draft = true`, trạng thái chuyển sang `DRAFT`.
- **Task 4.6 (Giáo viên duyệt & Xuất bản nhận xét):**
  - Giáo viên chỉnh sửa câu chữ, điều chỉnh điểm số và nhấn Xuất bản (`PUBLISH`).
  - Chốt `stats_snapshot` tại thời điểm gửi, bắn thông báo gửi nhận xét cho học viên.
- **Task 4.7 (Buổi học trực tuyến Live Session):**
  - Chặn thêm `LIVE_SESSION` vào khóa học không phải `PRO_MAX` (`9408 LIVE_SESSION_NOT_ALLOWED`).
  - Job nhắc buổi học trước 15 phút kèm link phòng học (`live_meeting_url`).
  - Bảo mật: link học trực tuyến chỉ trả về cho học viên `ACTIVE` của khóa học.

---

### Giai Đoạn 5: Bảng Xếp Hạng, Cựu Học Viên & Chuyển Đổi Dữ Liệu Cũ

#### 1. Mục tiêu kỹ thuật
- Xây dựng bảng xếp hạng khóa học minh bạch, thúc đẩy động lực học tập.
- Đảm bảo quyền lợi truy cập dài hạn của cựu học viên sau khi khóa học kết thúc.
- Chuyển đổi an toàn dữ liệu từ bảng `syllabus_items` cũ sang cấu trúc tuần học mới.

#### 2. Các nhiệm vụ chi tiết (Tasks)
- **Task 5.1 (Bảng xếp hạng khóa học):**
  - `CourseLeaderboardService.getLeaderboard(courseId, period)`:
    - Công thức: $\text{Điểm xếp hạng} = \sum \text{score} \times \left(\frac{\text{Số bài đã nộp}}{\text{Tổng số bài của kỳ}}\right)$.
    - Tiêu chí phụ: cùng điểm thì ưu tiên học viên hoàn thành bài tập sớm hơn.
    - Áp dụng Redis Cache theo `(courseId, period)` trong 10 phút.
    - Tôn trọng cờ cấu hình `course.leaderboard.show-names`.
- **Task 5.2 (Chế độ Cựu học viên - Alumni Viewer):**
  - Nâng cấp `CourseAccessService.requireAlumniViewer(studentId, courseId)`:
    - Khi khóa học ở trạng thái `ENDED`: cho phép học viên từng `ACTIVE` tiếp tục truy cập xem lại tài liệu, hoạt động tuần, bài tập đã nộp, điểm và nhận xét.
    - Không chặn truy cập ngay cả khi gói đăng ký của học viên đã hết hạn.
- **Task 5.3 (Gợi ý tuần & Sao chép tuần):**
  - Tái sử dụng thuật toán phân bổ kỹ năng của `RoadmapGenerationService` để gợi ý học liệu tuần theo CEFR (Thứ 2: Từ vựng, Thứ 3: Ngữ pháp, Thứ 4: Phát âm, Thứ 5: Đọc/Nghe, Thứ 6: Nói, Thứ 7: Ôn tập). Ưu tiên học liệu kho khóa học.
  - API sao chép tuần học sang tuần khác hoặc khóa học khác.
- **Task 5.4 (Data Migration):**
  - Script chuyển đổi dữ liệu: gom các `syllabus_items` cũ thành tuần học `DRAFT` và map bài học thành hoạt động ngày Thứ Hai. Giữ nguyên bảng cũ ở chế độ chỉ đọc.

---

### Giai Đoạn 6: Chat Giáo Viên – Học Viên Khóa học Pro Max (Realtime)

> **Tham chiếu tài liệu đặc tả chi tiết:** [teacher_student_chat_design.md](../../chat/teacher_student_chat_design.md)

#### 1. Mục tiêu kỹ thuật
- Xây dựng hệ thống chat 1-1 giữa học viên khóa học Pro Max và giáo viên phụ trách khóa học.
- Đảm bảo kiểm tra điều kiện quyền truy cập nghiêm ngặt (`ChatAccessService.canChat`): học viên có gói `PRO_MAX` còn hạn và là thành viên `ACTIVE` của khóa học Pro Max chưa kết thúc.
- Mô hình kiến trúc Hybrid: gửi tin qua REST API (đảm bảo xác thực, kiểm tra quyền và chống trùng tin `client_message_id`), đẩy sự kiện real-time qua WebSocket / STOMP đa instance bằng Redis Pub/Sub, bắn FCM Push Notification khi người nhận offline.

#### 2. Các nhiệm vụ chi tiết (Tasks)
- **Task 6.1 (DB Migration):** Script Flyway `V106__chat.sql`:
  - Tạo bảng `chat_conversations`: `id`, `student_id`, `teacher_id`, `last_message_id`, `last_message_at`, `student_last_read_id`, `teacher_last_read_id`, `created_at`. Ràng buộc `UNIQUE(student_id, teacher_id)`.
  - Tạo bảng `chat_messages`: `id BIGSERIAL`, `conversation_id`, `sender_id`, `client_message_id UUID`, `content`, `attachment_url`, `created_at`. Ràng buộc `UNIQUE(sender_id, client_message_id)`.
  - Index tối ưu phân trang: `(conversation_id, id DESC)`.
- **Task 6.2 (Entity & Repository):**
  - Tạo `ChatConversationEntity`, `ChatMessageEntity` trong package `entity.chat`.
  - Tạo `ChatConversationRepository`, `ChatMessageRepository`.
- **Task 6.3 (Logic kiểm soát quyền Chat):**
  - `ChatAccessService.canChat(studentId, teacherId)`:
    - Kiểm tra role (`STUDENT`, `TEACHER`).
    - Kiểm tra gói học viên: `PlanAccessService.currentPlan(studentId).covers(PRO_MAX)`.
    - Kiểm tra khóa học: học viên là `ACTIVE` trong ít nhất 1 khóa học Pro Max (`courses.required_plan = 'PRO_MAX'`) đang hoạt động (`status <> 'ENDED'`) do giáo viên đó dạy.
    - Chuyển hội thoại sang chế độ Chỉ đọc (Read-only) khi khóa học kết thúc (`9453 CONVERSATION_READ_ONLY`).
- **Task 6.4 (REST API & Idempotency):**
  - `ChatController`:
    - `GET /api/v1/chat/contacts`: Danh bạ kèm cờ `canChat`.
    - `GET /api/v1/chat/conversations`: Danh sách hội thoại kèm số tin chưa đọc.
    - `GET /api/v1/chat/conversations/{id}/messages`: Lấy tin nhắn (phân trang con trỏ `before`/`after`).
    - `POST /api/v1/chat/conversations/{id}/messages`: Gửi tin nhắn mới. Kiểm tra `client_message_id` chống gửi đúp mạng chập chờn.
    - `PUT /api/v1/chat/conversations/{id}/read`: Cập nhật con trỏ `last_read_id`.
- **Task 6.5 (WebSocket & Realtime Delivery):**
  - Cấu hình STOMP WebSocket endpoint `/ws/chat`.
  - `RealtimePublisher`: đẩy sự kiện `chat.message` qua Redis Pub/Sub để phát tán tới đúng node máy chủ mà người nhận đang kết nối.
- **Task 6.6 (FCM Offline Push):**
  - Nếu người nhận không có phiên WebSocket active: gọi `FcmPushService` bắn notification hiển thị tin nhắn mới tới thiết bị di động.

---

## 4. Checklist Nghiệm Thu Chi Tiết (Acceptance Checklist)

### Checklist Giai Đoạn 1: Khóa học Học & Lộ Trình Tuần

| Mã tiêu chí | Hạng mục kiểm tra | Kịch bản thử nghiệm | Kết quả kỳ vọng (Expected Result) | Trạng thái |
|---|---|---|---|---|
| **AC-1.1** | Schema & Migration | Chạy `mvn clean compile` và migrate Flyway trên database sạch. | Migration `V104` thành công, các bảng và cột mới tạo đủ, index và FK hợp lệ. | [ ] |
| **AC-1.2** | Cấu hình loại khóa học | Tạo khóa học với `required_plan = 'BASIC'`. | Bị từ chối (chỉ chấp nhận `PREMIUM` hoặc `PRO_MAX`). | [ ] |
| **AC-1.3** | Hai kho học liệu | Học viên mở trực tiếp học liệu có `content_scope = 'COURSE'` bằng URL ID mà chưa được giao bài. | Trả về `404 Not Found` (`CourseContentAccess.requireAssigned`). | [ ] |
| **AC-1.4** | Tạo tuần học | Tạo 2 tuần cùng `week_number = 1` trong cùng một khóa học. | Nhận mã lỗi `9404 COURSE_WEEK_EXISTS`. | [ ] |
| **AC-1.5** | Thêm Live Session | Thêm hoạt động `LIVE_SESSION` vào khóa học có `required_plan = 'PREMIUM'`. | Nhận mã lỗi `9408 LIVE_SESSION_NOT_ALLOWED`. | [ ] |
| **AC-1.6** | Xuất bản tuần | Xuất bản một tuần có 3 hoạt động bài tập (Từ vựng, Bài đọc, Nói). | Tuần chuyển `PUBLISHED`, hệ thống tự sinh đúng 3 bản ghi `assignments` với deadline 23:59 Chủ nhật, `available_from` đúng ngày hoạt động. | [ ] |
| **AC-1.7** | Xuất bản lặp lại | Gọi xuất bản lại tuần đã xuất bản mà không thay đổi hoạt động. | Xử lý idempotent: không sinh thêm bản ghi `assignments` trùng lặp. | [ ] |
| **AC-1.8** | Khóa sửa học liệu | Đổi học liệu của một hoạt động ngày mà bài tập của nó đã có học viên nộp bài. | Nhận mã lỗi `9402 WEEK_ACTIVITY_LOCKED`. | [ ] |
| **AC-1.9** | Xóa tuần có bài nộp | Xóa một tuần học đã phát sinh ít nhất 1 bài nộp của học viên. | Nhận mã lỗi `9405 COURSE_WEEK_HAS_SUBMISSIONS`. | [ ] |

---

### Checklist Giai Đoạn 2: Tuyển Sinh & Xét Duyệt Vào Khóa học

| Mã tiêu chí | Hạng mục kiểm tra | Kịch bản thử nghiệm | Kết quả kỳ vọng (Expected Result) | Trạng thái |
|---|---|---|---|---|
| **AC-2.1** | Lọc khóa phù hợp | Học viên gói Premium (trình độ B1) gọi API lấy danh sách khóa phù hợp. | Chỉ thấy các khóa học Premium có CEFR từ A2 đến B2 đang mở đăng ký hoặc đang học, không thấy khóa học Pro Max, khóa học hết chỗ vẫn hiện kèm nhãn "Hết chỗ". | [ ] |
| **AC-2.2** | Xin vào khóa học | Học viên gửi yêu cầu vào khóa học hợp lệ. | Bản ghi `enrollment_requests` tạo ở trạng thái `PENDING`. | [ ] |
| **AC-2.3** | Chặn yêu cầu trùng | Học viên gửi tiếp yêu cầu thứ 2 vào cùng khóa học khi yêu cầu cũ đang `PENDING`. | Nhận mã lỗi `9411 ENROLLMENT_REQUEST_EXISTS`. | [ ] |
| **AC-2.4** | Duyệt khi khóa học đầy | Admin duyệt yêu cầu khi khóa học đã đạt sĩ số tối đa (`count >= max_students`). | Nhận mã lỗi `9409 COURSE_FULL`, giao dịch bị rollback. | [ ] |
| **AC-2.5** | Concurrency Lock | 2 Admin cùng nhấn duyệt 2 học viên khác nhau vào khóa học chỉ còn đúng 1 chỗ trống. | Nhờ Pessimistic Write Lock trên bảng `courses`, chỉ đúng 1 Admin duyệt thành công, Admin còn lại nhận lỗi `9409 COURSE_FULL`. Sĩ số không bao giờ vượt `max_students`. | [ ] |
| **AC-2.6** | Mất gói khi chờ | Học viên hết hạn gói đăng ký trong khi yêu cầu đang `PENDING`. | Yêu cầu tự động chuyển sang `CANCELLED`. Nếu Admin cố duyệt thì nhận `9407 COURSE_PLAN_REQUIRED`. | [ ] |

---

### Checklist Giai Đoạn 3: Bài Tập, Chấm Điểm & Gia Hạn Cá Nhân

| Mã tiêu chí | Hạng mục kiểm tra | Kịch bản thử nghiệm | Kết quả kỳ vọng (Expected Result) | Trạng thái |
|---|---|---|---|---|
| **AC-3.1** | Chấm tự động | Học viên nộp bài tập kỹ năng (Đọc/Nghe). | Hệ thống chấm điểm, lưu vào cả `auto_score` và `score`. Điểm số khớp với đáp án. | [ ] |
| **AC-3.2** | Đánh dấu nộp trễ | Học viên nộp bài sau ngày của hoạt động (ví dụ hoạt động thứ 3 nhưng thứ 5 mới nộp, deadline Chủ nhật). | `late = true`, bài vẫn được ghi nhận nộp thành công. | [ ] |
| **AC-3.3** | Xem chi tiết bài làm | Giáo viên mở xem chi tiết một bài nộp (`GET .../submissions/{sid}`). | Trả về `AssignmentSubmissionDetailResponse` đầy đủ: câu hỏi, đáp án học sinh chọn vs đáp án đúng (bài đọc/nghe/ngữ pháp), file audio ghi âm và transcript (bài nói/phát âm), snapshot từ đúng/sai (bài từ vựng). | [ ] |
| **AC-3.4** | Giáo viên chấm lại | Giáo viên khóa học chấm lại bài: nhập `score = 8.5` và gửi nhận xét text + audio. | `auto_score` giữ nguyên điểm cũ, `score` đổi thành 8.5, lưu `score_overridden_by/at`, `grading_revision` tăng lên 1, học viên nhận thông báo. | [ ] |
| **AC-3.5** | Xin gia hạn cá nhân | Học viên xin lùi hạn nộp bài thêm 5 ngày trước khi bài tập hết hạn. | Bản ghi `assignment_extensions` tạo với `status = 'REQUESTED'`. | [ ] |
| **AC-3.6** | Gia hạn vượt trần | Học viên xin gia hạn lùi thêm 10 ngày (cấu hình trần 7 ngày). | Nhận mã lỗi `9412 EXTENSION_INVALID`. | [ ] |
| **AC-3.7** | Nộp trong hạn gia hạn | Giáo viên duyệt gia hạn (`APPROVED`). Học viên nộp bài trong hạn mới (đã quá deadline chung của khóa học). | Bài nộp được chấp nhận bình thường, không bị tính quá hạn nộp bài. | [ ] |
| **AC-3.8** | Gia hạn khi khóa học kết thúc | Học viên xin gia hạn bài tập khi trạng thái khóa học đã chuyển sang `ENDED`. | Nhận mã lỗi `9410 COURSE_CLOSED`. | [ ] |

---

### Checklist Giai Đoạn 4: Nhận Xét Định Kỳ Pro Max & Buổi Học Trực Tuyến

| Mã tiêu chí | Hạng mục kiểm tra | Kịch bản thử nghiệm | Kết quả kỳ vọng (Expected Result) | Trạng thái |
|---|---|---|---|---|
| **AC-4.1** | Khởi tạo nhận xét tự động | Chủ nhật tuần 1 kết thúc đối với khóa học Pro Max. 08:00 Thứ Hai job `CourseReviewScheduler` chạy. | Tự động tạo bản ghi `course_reviews` cho toàn bộ học viên `ACTIVE` với `period_type = 'WEEK'`, `status = 'PENDING'`, `due_at = Thứ Tư 23:59`. | [ ] |
| **AC-4.2** | Nhận xét khóa học Premium | Gọi API yêu cầu nhận xét định kỳ cho một khóa học `PREMIUM`. | Nhận mã lỗi `9406 REVIEW_NOT_ALLOWED`. | [ ] |
| **AC-4.3** | AI soạn nháp | Giáo viên nhấn yêu cầu AI soạn nháp cho một nhận xét `PENDING`. | Azure OpenAI tạo nội dung nhận xét tiếng Việt, đề xuất điểm từng kỹ năng, lưu vào DB với `ai_draft = true`, trạng thái chuyển `DRAFT`. | [ ] |
| **AC-4.4** | Xuất bản nhận xét | Giáo viên chỉnh sửa nháp và nhấn xuất bản nhận xét. | Bản ghi chuyển `PUBLISHED`, `published_at` được gán, `stats_snapshot` được chốt, học viên nhận thông báo. | [ ] |
| **AC-4.5** | Cảnh báo quá hạn | Nhận xét chưa được gửi khi thời gian vượt quá `due_at`. Job 08:00 chạy. | Hệ thống gửi thông báo cảnh báo trễ hạn tới giáo viên và toàn bộ tài khoản `ADMIN`. Gán `overdue_notified_at` để không cảnh báo lặp cho Admin. | [ ] |
| **AC-4.6** | Nhận xét khối tuần 4 | Khi tuần 4 kết thúc. | Hệ thống tạo song song nhận xét tuần 4 và nhận xét khối `BLOCK` (khối tuần 1-4). Nháp khối lấy dữ liệu từ nháp tuần 4 làm đầu vào. | [ ] |
| **AC-4.7** | Nhắc Live Session | Đến thời điểm trước buổi học trực tuyến 15 phút. | Job gửi thông báo kèm đường dẫn `live_meeting_url` cho học viên `ACTIVE` khóa học Pro Max. | [ ] |
| **AC-4.8** | Bảo mật link học | Học viên đã bị hủy tư cách (`INACTIVE`) hoặc cựu học viên xem buổi học trực tuyến. | API không trả về trường `live_meeting_url` (chỉ trả `live_recording_url` nếu có). | [ ] |

---

### Checklist Giai Đoạn 5: Bảng Xếp Hạng & Cựu Học Viên

| Mã tiêu chí | Hạng mục kiểm tra | Kịch bản thử nghiệm | Kết quả kỳ vọng (Expected Result) | Trạng thái |
|---|---|---|---|---|
| **AC-5.1** | Điểm bảng xếp hạng | Kiểm tra công thức xếp hạng với 2 học viên có tổng điểm nộp bằng nhau nhưng 1 người hoàn thành nhiều bài hơn. | Học viên có tỷ lệ hoàn thành bài cao hơn được xếp hạng cao hơn. | [ ] |
| **AC-5.2** | Hòa điểm bảng xếp hạng | 2 học viên cùng điểm và cùng tỷ lệ hoàn thành. | Học viên đạt đủ số bài nộp sớm hơn đứng trước. | [ ] |
| **AC-5.3** | Caching bảng xếp hạng | Gọi liên tục API bảng xếp hạng của khóa học trong vòng 5 phút. | Lần gọi thứ 2 trở đi lấy dữ liệu từ Redis Cache, không truy vấn lại DB. | [ ] |
| **AC-5.4** | Quyền Cựu học viên | Khóa học chuyển trạng thái `ENDED`. Học viên đã hết hạn gói Pro Max đăng nhập xem lại khóa học cũ. | Xem được toàn bộ tài liệu, lộ trình, học liệu kho khóa học đã học, điểm và nhận xét (`Alumni Viewer`). Không nộp được bài mới. | [ ] |
| **AC-5.5** | Người ngoài xem khóa | Người dùng chưa từng học khóa học `ENDED` cố truy cập API xem tài liệu khóa. | Nhận lỗi `403 Forbidden` / `404 Not Found`. | [ ] |

---

### Checklist Giai Đoạn 6: Chat Giáo Viên – Học Viên Khóa học Pro Max

| Mã tiêu chí | Hạng mục kiểm tra | Kịch bản thử nghiệm | Kết quả kỳ vọng (Expected Result) | Trạng thái |
|---|---|---|---|---|
| **AC-6.1** | Kiểm tra quyền chat | Học viên chỉ có gói `PREMIUM` hoặc học viên khóa học Premium gọi API gửi tin nhắn tới giáo viên. | Bị từ chối với mã lỗi `9451 CHAT_NOT_ALLOWED`. | [ ] |
| **AC-6.2** | Danh bạ chat | Học viên khóa học Pro Max gọi `GET /api/v1/chat/contacts`. | Trả về thông tin giáo viên phụ trách khóa học với `canChat = true`. | [ ] |
| **AC-6.3** | Gửi tin nhắn qua REST | Học viên gửi tin nhắn văn bản hợp lệ (`client_message_id = UUID1`). | Tin nhắn được lưu vào `chat_messages`, cập nhật `last_message_id` của hội thoại, trả về `200 OK`. | [ ] |
| **AC-6.4** | Idempotency chống gửi trùng | Client gửi lại cùng `client_message_id = UUID1` (mạng chập chờn). | Trả về tin nhắn đã tạo trước đó, không sinh thêm bản ghi mới trong DB. | [ ] |
| **AC-6.5** | Realtime qua WebSocket | Giáo viên đang mở WebSocket kết nối tới node server B; học viên gửi tin qua node server A. | Redis Pub/Sub chuyển tiếp sự kiện `chat.message` sang node B và đẩy realtime xuống giao diện của giáo viên ngay lập tức. | [ ] |
| **AC-6.6** | FCM Push khi Offline | Giáo viên đóng trình duyệt / không kết nối WebSocket khi học viên gửi tin nhắn. | Hệ thống tự động kích hoạt `FcmPushService` gửi push notification thông báo tin nhắn mới tới thiết bị của giáo viên. | [ ] |
| **AC-6.7** | Đánh dấu đã đọc | Giáo viên mở xem hội thoại và gọi `PUT .../read {lastReadMessageId}`. | Cập nhật `teacher_last_read_id`, số tin chưa đọc giảm về 0, bắn sự kiện `chat.read` tới học viên. | [ ] |
| **AC-6.8** | Khóa chat khi khóa học kết thúc | Khóa học chuyển trạng thái `ENDED`. Học viên cố gửi tin nhắn mới. | Nhận mã lỗi `9453 CONVERSATION_READ_ONLY`. Học viên và giáo viên vẫn xem được lịch sử tin nhắn cũ. | [ ] |

---

## 5. Kế Hoạch Kiểm Thử Tự Động (Automated Testing Strategy)

### 5.1 Danh sách Unit Tests cần viết
1. `CourseWeekServiceTest`:
   - `testCreateWeek_DuplicateWeekNumber_Throws9404`
   - `testDeleteWeek_HasSubmissions_Throws9405`
   - `testAddActivity_InvalidMaterial_Throws9401`
   - `testAddActivity_LiveSessionInPremium_Throws9408`
2. `CourseWeekPublishServiceTest`:
   - `testPublishWeek_GeneratesAssignmentsCorrectly`
   - `testPublishWeek_Idempotent_DoesNotDuplicateAssignments`
   - `testPublishWeek_LocksWeekActivityIfHasSubmissions`
3. `EnrollmentEligibilityServiceTest`:
   - `testFilterCourses_MatchingPlanAndCefr`
   - `testFilterCourses_ClassFull_ShowsFullBadge`
4. `GradingOverrideServiceTest`:
   - `testOverrideGrade_UpdatesScoreAndRevision_PreservesAutoScore`
5. `AssignmentExtensionServiceTest`:
   - `testRequestExtension_Exceeds7Days_Throws9412`
   - `testRequestExtension_ClassEnded_Throws9410`
6. `CourseReviewSchedulerTest`:
   - `testScheduleReview_GeneratesPendingReviewsWith3DaysDue`
   - `testScheduleReview_NotifiesOverdueOnce`
7. `CourseLeaderboardServiceTest`:
   - `testLeaderboardRanking_FormulaAndTieBreaking`

### 5.2 Danh sách Integration Tests (PostgreSQL Testcontainers)
1. `EnrollmentConcurrencyIntegrationTest`:
   - Mô phỏng 10 thread đồng thời xin duyệt vào khóa học chỉ còn 2 chỗ trống.
   - Kỳ vọng: Đúng 2 thread thành công, 8 thread nhận `9409 COURSE_FULL`, tổng sĩ số không vượt quá `max_students`.
2. `WeeklyCoursePublishIntegrationTest`:
   - Thực thi xuất bản tuần hoàn chỉnh từ Controller xuống DB thật: kiểm tra commit transaction, bản ghi `assignments` sinh ra, và sự kiện phát ra sau commit.

---

## 6. Ma Trận Phụ Thuộc & Rủi Ro Kỹ Thuật (Risk Management)

| Rủi ro kỹ thuật | Mức độ | Hậu quả tiềm ẩn | Giải pháp kiểm soát |
|---|---|---|---|
| **Vượt sĩ số do Race Condition** | Cao | Khóa học nhận quá số lượng học viên quy định khi nhiều Admin cùng duyệt. | Bắt buộc dùng `Pessimistic Write Lock` (`SELECT ... FOR UPDATE`) trên bản ghi `courses` khi thực hiện thao tác duyệt vào khóa học. |
| **Sinh trùng bài tập khi xuất bản tuần** | Trung bình | Gây trùng lặp bài tập cho học viên, sai lệch tiến độ. | Ràng buộc duy nhất `UNIQUE(week_activity_id)` trên bảng `assignments`. Logic publish kiểm tra tồn tại trước khi insert. |
| **Giáo viên không kịp nhận xét sau 3 ngày** | Trung bình | Học viên Pro Max bị chậm nhận xét cam kết, giảm uy tín dịch vụ. | Job tự động quét gửi notification hàng ngày nhắc giáo viên; tích hợp Azure OpenAI hỗ trợ nháp sẵn 80% nội dung để giáo viên duyệt nhanh. |
| **Khóa học liệu gây nghẽn bài giảng** | Thấp | Giáo viên muốn đổi bài nhưng bị hệ thống chặn vì đã có bài nộp. | Phổ biến quy trình: đã phát sinh bài nộp thì không đổi học liệu; nếu cần thì giao bài tập bổ sung thay thế. |
| **Cache Bảng xếp hạng bị cũ** | Thấp | Học viên vừa nộp bài nhưng chưa thấy điểm nhảy trên bảng xếp hạng. | Giới hạn TTL cache ở mức 10 phút, hỗ trợ cơ chế xóa cache chủ động khi giáo viên cho lại điểm. |

