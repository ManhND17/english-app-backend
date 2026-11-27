# Quản lý khóa học · Thiết kế

> Phạm vi: Backend (DB + API + luồng). Không mô tả giao diện.
> Liên quan:
> - [course_management_plan.md](../course_management_plan.md): trang khóa học theo vai trò (đã làm).
> - [../../chat/teacher_student_chat_design.md](../../chat/teacher_student_chat_design.md): chat.
> - [../../permissions/role_permission_design.md](../../permissions/role_permission_design.md): quyền chi tiết, hai kho học liệu.

**Đã chốt (07/11/2026):**
- Quyền lợi đi theo **loại khóa học**, không theo gói của từng học viên.
- Nhận xét định kỳ **mỗi 4 tuần** (tuần 4, 8, 12…), ngoài nhận xét tuần và cuối khóa.
- **Hạn nhận xét 3 ngày** sau khi hết kỳ. Trong 3 ngày nhắc giáo viên mỗi ngày; quá hạn thì báo cả giáo viên và admin.
- **Buổi học trực tuyến** là một loại hoạt động trong ngày của lộ trình.
- Chưa chốt: 3 điểm ở mục 12, đang dùng đề xuất.

---

## 1. Vòng đời khóa học

```
Tạo khóa (admin) → Lập lộ trình tuần → Mở đăng ký → Học viên xin vào / admin thêm → Đang học
   → mỗi ngày: bài tự tạo, tự chấm · mỗi tuần / 4 tuần: nhận xét (khóa học Pro Max) → Kết thúc: nhận xét cuối khóa, chỉ xem
```

**Nguyên tắc:**
1. **Loại khóa học quyết định quyền lợi** (mục 2). Gói của học viên chỉ quyết định được vào loại khóa học nào.
2. **Lộ trình là Tuần → Ngày → Hoạt động.** Xuất bản tuần thì hệ thống tự tạo bài tập cho từng ngày.
3. **Bài hằng ngày chấm tự động.** Giáo viên xem, nhận xét và cho lại điểm khi cần.
4. **Học liệu lấy từ hai kho:** kho dùng chung (mọi tài khoản, kể cả Free) và kho khóa học (chỉ học viên trong khóa học, qua bài tập của khóa học). Chi tiết ở mục 4.0.
5. **Quyền kiểm tra ở mỗi request** (gói, trạng thái khóa học, trạng thái ghi danh), không dựa vào job.
6. **Quyền soạn:** admin toàn quyền; giáo viên phụ trách thêm được và chỉ sửa, xóa phần mình tạo (`created_by`).

## 2. Loại khóa học và quyền lợi

| | Basic | Khóa học **Premium** | Khóa học **Pro Max** |
|---|---|---|---|
| Ai vào được | ❌ | Học viên gói Premium hoặc Pro Max | Chỉ học viên gói Pro Max |
| Lộ trình, bài tự tạo, tự chấm, bài bổ sung | — | ✅ | ✅ |
| Gia hạn nộp bài cá nhân | — | ✅ | ✅ |
| Bảng xếp hạng khóa học | — | ✅ | ✅ |
| Chat với giáo viên | — | ❌ | ✅ |
| Nhận xét tuần, 4 tuần, cuối khóa | — | ❌ (vẫn xem số liệu học tập của mình) | ✅ |
| Buổi học trực tuyến | — | ❌ | ✅ |
| Xem lại sau khi khóa kết thúc | — | ✅ | ✅ |

- Học viên Pro Max chọn học khóa học Premium thì nhận quyền lợi của khóa học Premium.
- **Hạ gói giữa khóa:**
  - còn đủ gói cho loại khóa học thì không đổi gì;
  - không còn đủ thì mất quyền vào khóa học ở request kế tiếp, chỗ ngồi được giải phóng sau thời gian ân hạn (`CoursePlanExpiryService`).
- Quy tắc "xem lại sau khi kết thúc" không phụ thuộc gói (mục 6.9).

## 3. Trạng thái khóa học

| Trạng thái | Học viên xin vào | Admin thêm học viên | Mở bài, nộp bài | Nhận xét |
|---|---|---|---|---|
| `DRAFT` (đang chuẩn bị) | ❌ | ✅ | ❌ | — |
| `ENROLLING` (mở đăng ký) | ✅ | ✅ | ❌ (chưa tới ngày học) | — |
| `IN_PROGRESS` (đang học) | ✅ nếu còn chỗ và chưa quá hạn đăng ký (mục 6.4) | ✅ cùng điều kiện | ✅ | ✅ |
| `ENDED` (đã kết thúc) | ❌ | ❌ | ❌ chỉ xem | Chỉ còn nhận xét cuối khóa trong hạn |

- Chuyển trạng thái tự động theo ngày (`enrollment_open_at`, `start_date`, `end_date`), admin chuyển tay được.
- `is_active = false` (tạm ngưng) giữ nguyên ý nghĩa hiện nay: khóa mọi thao tác của học viên.

## 4. Dữ liệu (Flyway `V104__course_management.sql`)

### 4.0 Hai kho học liệu

Cột mới `content_scope` (`SYSTEM` | `COURSE`, mặc định `SYSTEM`) trên `topics`, `grammar_points`, `skill_exercises`, `speaking_scenarios`, `ipa_example_words`.

| | `SYSTEM` (kho dùng chung) | `COURSE` (kho khóa học) |
|---|---|---|
| Ai dùng | Mọi tài khoản, kể cả Free, tự học | Học viên đang học một khóa học, chỉ qua bài tập của khóa học |
| Xuất hiện ở | Danh sách công khai, lộ trình cá nhân, Bài học hôm nay, minigame tự chọn | Chỉ trong lộ trình và bài tập của khóa học |
| Dùng cho | Mọi khóa học | Chung cho mọi khóa học, không phân biệt loại khóa học |
| Người soạn | Có quyền `CONTENT_*`, có duyệt | Có quyền `COURSE_CONTENT` (mặc định mọi giáo viên), không duyệt |

- Mở một mục `COURSE` mà không có bài tập đang mở (hoặc khóa đã kết thúc mà học viên từng học, ở chế độ chỉ xem) thì trả `404`.
- Kiểm tra bằng `CourseContentAccess.requireAssigned(studentId, type, refId)`.

### 4.1 `courses` ✏️

| Cột | Kiểu | Ý nghĩa |
|---|---|---|
| `required_plan` | có sẵn | **Loại khóa học:** `PREMIUM` hoặc `PRO_MAX`. Bỏ `BASIC`; dữ liệu cũ `BASIC` chuyển thành `PREMIUM` |
| `max_students` 🆕 | smallint, not null, mặc định 30 | Sĩ số tối đa (đếm học viên `ACTIVE`) |
| `status` 🆕 | varchar(20), mặc định `DRAFT` | `DRAFT`, `ENROLLING`, `IN_PROGRESS`, `ENDED` |
| `enrollment_open_at` 🆕 | date, null | Ngày mở đăng ký |
| `enrollment_close_at` 🆕 | date, null | Hạn đăng ký; null = tới khi kết thúc |

### 4.2 `course_weeks` 🆕: kế hoạch một tuần

| Cột | Kiểu | Ý nghĩa |
|---|---|---|
| `id` | bigint PK | |
| `course_id` | bigint FK `courses` | |
| `week_number` | smallint | Duy nhất trong khóa học |
| `start_date` | date | Thứ Hai của tuần. Mặc định `courses.start_date` + (tuần − 1) × 7, sửa được để lùi lịch khi nghỉ |
| `title` | varchar(200) | |
| `goal` | text, null | Mục tiêu tuần |
| `status` | varchar(20) | `DRAFT`, `PUBLISHED` |
| `published_at` | timestamp, null | |
| `created_by` | bigint FK `users` | |
| `created_at`, `updated_at` | timestamp | |

### 4.3 `course_week_activities` 🆕: hoạt động của một ngày

| Cột | Kiểu | Ý nghĩa |
|---|---|---|
| `id` | bigint PK | |
| `week_id` | bigint FK `course_weeks` (`ON DELETE CASCADE`) | |
| `day_of_week` | smallint | 1 = Thứ Hai … 7 = Chủ nhật |
| `activity_type` | varchar(20) | `VOCABULARY`, `GRAMMAR`, `SPEAKING`, `PRONUNCIATION`, `READING`, `LISTENING`, `MATERIAL`, `LIVE_SESSION` |
| `ref_id` | bigint, null | Học liệu (mục 6.2). null với `LIVE_SESSION` |
| `vocabulary_ids` | jsonb, null | `VOCABULARY`: từ được chọn; null = cả chủ đề |
| `grammar_point_id` | bigint FK `grammar_points`, null | `GRAMMAR`: điểm ngữ pháp để hiển thị |
| `material_ids` | jsonb, null | Tài liệu đính kèm (mọi loại hoạt động, tùy chọn) |
| `title` | varchar(200) | Mặc định lấy từ học liệu; với `LIVE_SESSION` là chủ đề buổi học |
| `note` | text, null | Lời dặn |
| `live_starts_at` | time, null | `LIVE_SESSION`: giờ bắt đầu |
| `live_duration_minutes` | smallint, null | `LIVE_SESSION`: thời lượng |
| `live_meeting_url` | varchar(500), null | `LIVE_SESSION`: link học (Google Meet, Zoom, Teams) |
| `live_recording_url` | varchar(500), null | `LIVE_SESSION`: link ghi hình sau buổi học |
| `sort_order` | smallint | |
| `assignment_id` | bigint FK `assignments`, null | Bài tập đã sinh; null khi nháp, với `MATERIAL` và `LIVE_SESSION` |
| `created_by` | bigint FK `users` | |
| `created_at`, `updated_at` | timestamp | |

`LIVE_SESSION` chỉ được thêm vào khóa học `PRO_MAX` (`9408`).

### 4.4 `assignments` ✏️

| Cột mới | Kiểu | Ý nghĩa |
|---|---|---|
| `available_from` | timestamp, null | Học viên chỉ thấy bài từ lúc này. null = thấy ngay (bài bổ sung) |
| `week_activity_id` | bigint FK `course_week_activities`, null, unique | null = bài bổ sung giáo viên giao tay |

Bài sinh tự động có `deadline_at` = 23:59 Chủ nhật của tuần.

### 4.5 `assignment_submissions` ✏️

| Cột | Kiểu | Ý nghĩa |
|---|---|---|
| `auto_score` 🆕 | numeric(5,2), null | Điểm hệ thống chấm, không đổi sau khi nộp |
| `score` | có sẵn | **Điểm dùng chính thức** = điểm giáo viên nếu có, không thì `auto_score` |
| `score_overridden_by` 🆕 | bigint FK `users`, null | Giáo viên cho lại điểm |
| `score_overridden_at` 🆕 | timestamp, null | |
| `late` 🆕 | boolean, mặc định false | Nộp sau ngày dự kiến của hoạt động (vẫn trong hạn) |
| `teacher_comment_text`, `teacher_audio_comment_url`, `graded_at`, `grading_revision` | có sẵn | Dùng cho nhận xét và cho lại điểm |

### 4.6 `assignment_extensions` 🆕: gia hạn cá nhân

| Cột | Kiểu | Ý nghĩa |
|---|---|---|
| `id` | bigint PK | |
| `assignment_id` | bigint FK `assignments` | |
| `student_id` | bigint FK `users` | |
| `requested_deadline` | timestamp | Hạn học viên xin, hoặc giáo viên đặt |
| `reason` | varchar(500), null | Lý do |
| `status` | varchar(20) | `REQUESTED`, `APPROVED`, `REJECTED` |
| `decided_by` | bigint FK `users`, null | |
| `decided_at` | timestamp, null | |
| `created_at` | timestamp | |

Ràng buộc `UNIQUE (assignment_id, student_id)`. Hạn nộp hiệu lực của một học viên = `requested_deadline` nếu đã `APPROVED`, không thì `assignments.deadline_at`.

### 4.7 `enrollment_requests` 🆕: học viên xin vào khóa học

| Cột | Kiểu | Ý nghĩa |
|---|---|---|
| `id` | bigint PK | |
| `course_id` | bigint FK `courses` | |
| `student_id` | bigint FK `users` | |
| `status` | varchar(20) | `PENDING`, `APPROVED`, `REJECTED`, `CANCELLED` |
| `message` | varchar(500), null | Lời nhắn của học viên |
| `decision_note` | varchar(500), null | Lý do từ chối |
| `decided_by` | bigint FK `users`, null | |
| `created_at`, `decided_at` | timestamp | |

Index duy nhất một-phần: mỗi học viên chỉ có một yêu cầu `PENDING` cho mỗi khóa học.

### 4.8 `course_reviews` 🆕: nhận xét định kỳ (khóa học Pro Max)

| Cột | Kiểu | Ý nghĩa |
|---|---|---|
| `id` | bigint PK | |
| `course_id` | bigint FK `courses` | |
| `student_id` | bigint FK `users` | |
| `period_type` | varchar(10) | `WEEK`, `BLOCK` (4 tuần), `FINAL` (cuối khóa) |
| `period_index` | smallint | Tuần thứ N; khối thứ N (khối 1 = tuần 1–4); 1 với `FINAL` |
| `period_start`, `period_end` | date | Khoảng số liệu được tổng hợp |
| `due_at` | timestamp | `period_end` 23:59 + 3 ngày (`course.review.due-days`) |
| `status` | varchar(20) | `PENDING` (chưa viết), `DRAFT`, `PUBLISHED` |
| `overall_rating` | smallint, null | 1–5 |
| `skill_ratings` | jsonb | `{"VOCABULARY":4,"SPEAKING":3,…}` |
| `comment_text` | text, null | |
| `comment_audio_url` | varchar(500), null | |
| `stats_snapshot` | jsonb, null | Số liệu kỳ lúc gửi |
| `ai_draft` | boolean | Bản đầu do AI soạn |
| `reviewer_id` | bigint FK `users`, null | |
| `published_at` | timestamp, null | |
| `overdue_notified_at` | timestamp, null | Đã báo quá hạn (không báo lại) |
| `created_at`, `updated_at` | timestamp | |

Ràng buộc `UNIQUE (course_id, student_id, period_type, period_index)`. Các dòng `PENDING` được job tạo sẵn khi hết kỳ (mục 6.7), để biết rõ ai còn thiếu nhận xét.

### 4.9 Lộ trình cũ `syllabus_items`

Migration tạo tuần `DRAFT` từ các tuần đã có và chép mỗi bài học thành hoạt động `MATERIAL` hoặc `VOCABULARY` vào Thứ Hai. Bảng cũ giữ lại để đọc.

## 5. API

Trả về `ApiResponse`. Quyền theo mục 1.6 và mục 2, kiểm tra bằng `CourseAccessService`.

### 5.1 Khóa học và lộ trình (admin, giáo viên phụ trách)

| Method + đường dẫn | Mô tả |
|---|---|
| `POST/PUT /admin/courses` | ✏️ Body thêm `maxStudents`, `enrollmentOpenAt`, `enrollmentCloseAt`; `requiredPlan` chỉ nhận `PREMIUM`/`PRO_MAX` |
| `PATCH /admin/courses/{id}/status` | Chuyển trạng thái tay `{status}` |
| `GET /courses/{id}/weeks` | Danh sách tuần |
| `POST /courses/{id}/weeks` | Tạo tuần |
| `POST /courses/{id}/weeks/suggest` | Gợi ý một tuần theo CEFR và chủ đề, ưu tiên kho khóa học (mục 6.3) |
| `POST /courses/{id}/weeks/{weekId}/copy` | Sao chép sang tuần khác hoặc khóa học khác |
| `GET/PUT/DELETE /courses/{id}/weeks/{weekId}` | Xem, sửa, xóa tuần (xóa khi chưa có bài nộp) |
| `POST/PUT/DELETE /courses/{id}/weeks/{weekId}/activities[/{actId}]` | Thêm, sửa, xóa hoạt động, kể cả `LIVE_SESSION` |
| `POST /courses/{id}/weeks/{weekId}/publish` | Xuất bản, sinh bài tập (mục 6.1) |
| `GET /courses/{id}/weeks/{weekId}/progress` | Lưới học viên × hoạt động: xong, trễ, chưa làm, điểm |

### 5.2 Vào khóa học

| Method + đường dẫn | Ai | Mô tả |
|---|---|---|
| `GET /student/courses/available` | Học viên | Khóa phù hợp (mục 6.4): loại khóa học, CEFR, giáo viên, lịch, số chỗ còn trống, đã xin chưa |
| `POST /student/courses/{id}/enrollment-requests` | Học viên | Xin vào khóa học `{message?}` |
| `DELETE /student/enrollment-requests/{reqId}` | Học viên | Hủy yêu cầu `PENDING` |
| `GET /admin/enrollment-requests?status=PENDING&courseId=` | Admin | Hàng chờ duyệt |
| `POST /admin/enrollment-requests/{reqId}/approve`, `/reject {note}` | Admin | Duyệt, từ chối (mục 6.4) |
| `GET /admin/courses/suggestions?studentId=` | Admin | Khóa gợi ý cho một học viên vừa mua gói |

### 5.3 Bài tập, chấm và gia hạn

| Method + đường dẫn | Ai | Mô tả |
|---|---|---|
| `GET /teacher/courses/{id}/assignments/{aid}/submissions` | Giáo viên | Danh sách bài nộp của cả khóa học (lọc theo trạng thái, sắp theo ngày nộp) |
| `GET /teacher/courses/{id}/assignments/{aid}/submissions/{sid}` | Giáo viên | **Xem chi tiết bài nộp của học viên:** trả về toàn bộ dữ liệu bài làm thực tế theo loại hoạt động (câu hỏi, đáp án đã chọn vs đáp án đúng, file audio học viên ghi âm, transcript hội thoại AI, điểm chi tiết từng tiêu chí) |
| `PUT /teacher/courses/{id}/assignments/{aid}/submissions/{sid}/grade` | Giáo viên | ✏️ Đã có; giờ là **cho lại điểm** `{score?, commentText?, commentAudioUrl?}`; không gửi `score` thì giữ điểm tự động |
| `POST /student/courses/{id}/assignments/{aid}/extension` | Học viên | Xin gia hạn `{requestedDeadline, reason}` |
| `GET /teacher/courses/{id}/extensions?status=REQUESTED` | Giáo viên | Yêu cầu gia hạn chờ duyệt |
| `POST /teacher/courses/{id}/extensions/{extId}/approve`, `/reject` | Giáo viên | Duyệt, từ chối |
| `PUT /teacher/courses/{id}/assignments/{aid}/extensions/{studentId}` | Giáo viên | Giáo viên chủ động gia hạn `{deadline, reason?}` (tạo luôn `APPROVED`) |

### 5.4 Nhận xét định kỳ (khóa học Pro Max)

| Method + đường dẫn | Ai | Mô tả |
|---|---|---|
| `GET /teacher/reviews?status=PENDING,DRAFT` | Giáo viên | Mọi nhận xét còn phải làm, sắp theo `due_at`, kèm số ngày còn lại |
| `GET /courses/{id}/reviews?periodType=&periodIndex=` | Admin, giáo viên khóa học | Nhận xét của một kỳ |
| `POST /courses/{id}/reviews/ai-drafts` | Giáo viên khóa học | AI soạn nháp `{periodType, periodIndex, studentIds?}`, chạy nền |
| `PUT /courses/{id}/reviews/{reviewId}` | Giáo viên khóa học | Lưu nháp |
| `POST /courses/{id}/reviews/{reviewId}/publish` | Giáo viên khóa học | Gửi cho học viên |
| `GET /admin/reviews/overdue` | Admin | Nhận xét quá hạn của mọi khóa học |

### 5.5 Phía học viên (mobile)

| Method + đường dẫn | Mô tả |
|---|---|
| `GET /student/courses/{id}/weeks/current` | Tuần đang học: các ngày, hoạt động đã mở, buổi học trực tuyến, trạng thái bài |
| `GET /student/courses/{id}/weeks` | Các tuần đã xuất bản, % hoàn thành |
| `GET /student/courses/{id}/reviews` | Nhận xét đã gửi (khóa học Pro Max) |
| `GET /student/courses/{id}/leaderboard?period=WEEK\|COURSE` | Bảng xếp hạng (mục 6.8) |

Danh sách bài tập hiện có ẩn bài có `available_from` ở tương lai và trả thêm hạn nộp hiệu lực của chính học viên (có tính gia hạn).

## 6. Luồng

### 6.1 Xuất bản tuần (một transaction)

1. Khóa dòng `course_weeks`. Kiểm tra khóa học không `ENDED` và tuần có ít nhất một hoạt động.
2. Với mỗi hoạt động có bài (trừ `MATERIAL`, `LIVE_SESSION`):
   - **chưa có bài:** tạo `assignments` với
     - `available_from` = 00:00 ngày của hoạt động,
     - `deadline_at` = 23:59 Chủ nhật,
     - `teacher` = giáo viên của khóa học,
     - `week_activity_id` = hoạt động;
   - **đã có bài:** cập nhật nếu chưa có bài nộp; đã có bài nộp thì chỉ đổi tiêu đề và ghi chú.
3. Bài của hoạt động đã bị xóa: xóa nếu chưa có bài nộp, ngược lại giữ (thành bài bổ sung).
4. `status = PUBLISHED`. Sau commit: thông báo cho học viên đang học.

Idempotent theo `week_activity_id` unique. Không đổi được học liệu của hoạt động đã có bài nộp (`9402`).

### 6.2 Hoạt động hợp lệ

| `activity_type` | `ref_id` | Bài tập `module_type` | Chấm tự động |
|---|---|---|---|
| `VOCABULARY` | `topics.id` | `VOCABULARY` | Minigame, SM-2 |
| `GRAMMAR`, `READING`, `LISTENING` | `skill_exercises.id` đúng loại, `PUBLISHED` | cùng tên | Theo đáp án |
| `SPEAKING` | `speaking_scenarios.id` | `SPEAKING` | AI chấm |
| `PRONUNCIATION` | `ipa_example_words.id` | `PRONUNCIATION` | Azure chấm |
| `MATERIAL` | `teaching_materials.id` của khóa học | — | — |
| `LIVE_SESSION` | — | — | — |

Học liệu thuộc kho nào cũng được. Sai loại hoặc không dùng được thì trả `9401`.

### 6.3 Gợi ý tuần

Dùng quy tắc của `RoadmapGenerationService` với CEFR của khóa học:

| Ngày | Gợi ý |
|---|---|
| Thứ Hai | Từ vựng chủ đề tuần |
| Thứ Ba | Ngữ pháp kế tiếp |
| Thứ Tư | Phát âm |
| Thứ Năm | Nghe hoặc đọc |
| Thứ Sáu | Nói |
| Thứ Bảy | Ôn từ vựng |
| Chủ nhật | Trống |

Ưu tiên kho khóa học rồi mới tới kho dùng chung, không lặp học liệu đã dùng trong khóa học. Buổi học trực tuyến không gợi ý, admin hoặc giáo viên tự thêm.

### 6.4 Vào khóa học

**Hai cách vào khóa học:**
1. Học viên **gửi yêu cầu**, admin **duyệt**.
2. Admin **thêm trực tiếp** (API sẵn có), thường sau khi nhận thông báo học viên mua gói.

Cả hai cách cùng kiểm tra các điều kiện dưới đây. Riêng điều kiện 7–8 chỉ áp dụng khi học viên tự gửi yêu cầu.

**Điều kiện được vào khóa học:**

| # | Điều kiện | Không đạt |
|---|---|---|
| 1 | Tài khoản `STUDENT` đang hoạt động | `403` |
| 2 | Gói hiện tại vào được loại khóa học: Premium → khóa học Premium; Pro Max → khóa học Premium và Pro Max | `9407 COURSE_PLAN_REQUIRED` |
| 3 | Khóa học `is_active = true` và trạng thái `ENROLLING` hoặc `IN_PROGRESS` | `9410 COURSE_CLOSED` |
| 4 | Chưa quá hạn đăng ký: hôm nay ≤ `enrollment_close_at`; nếu không đặt thì khóa học `IN_PROGRESS` chỉ nhận thêm tới **hết tuần 2** (`course.enrollment.late-join-weeks = 2`) | `9410 COURSE_CLOSED` |
| 5 | Khóa học còn chỗ: số học viên `ACTIVE` < `max_students` | `9409 COURSE_FULL` |
| 6 | Chưa là học viên `ACTIVE` của khóa học (học viên `INACTIVE` cũ được xin lại) | `9414 ALREADY_ENROLLED` |
| 7 | Chưa có yêu cầu `PENDING` cho khóa học này | `9411 ENROLLMENT_REQUEST_EXISTS` |
| 8 | Không có quá 3 yêu cầu `PENDING` cùng lúc (`course.enrollment.max-pending`) | `9413 TOO_MANY_ENROLLMENT_REQUESTS` |

Khi gửi yêu cầu thì kiểm tra 1–8. Khi admin duyệt thì kiểm tra lại 1–6 trong một transaction, có khóa dòng khóa học, để hai admin duyệt cùng lúc không vượt sĩ số.

**Khóa phù hợp** (`GET /student/courses/available`, đề xuất, chờ chốt mục 12.1): các khóa học đạt điều kiện 2–4 và 6, thêm điều kiện CEFR của khóa học lệch tối đa ±1 bậc so với trình độ hiện tại của học viên (`LearnerProfile`, hoặc kết quả kiểm tra đầu vào). Mỗi khóa học trả kèm `seatsLeft`, lịch học, giáo viên, `enrollmentCloseAt` và trạng thái yêu cầu của học viên (chưa gửi, đang chờ, bị từ chối). Khóa học hết chỗ vẫn hiện, gắn nhãn "Hết chỗ", không gửi yêu cầu được.

**Vòng đời yêu cầu:**

```
PENDING ──admin duyệt──▶ APPROVED (tạo course_students ACTIVE, joined_at = lúc duyệt)
   │  └──admin từ chối (kèm lý do)──▶ REJECTED (học viên được gửi lại)
   └──tự hủy──▶ CANCELLED
```

Yêu cầu `PENDING` **tự chuyển `CANCELLED`** khi:
- học viên tự hủy;
- học viên mất gói, hoặc gói không còn đủ cho loại khóa học;
- khóa học đủ sĩ số (kèm lý do "Khóa học đã đủ học viên");
- khóa học quá hạn đăng ký, chuyển `ENDED` hoặc bị tạm ngưng.

Các trường hợp do khóa học được xử lý ngay trong thao tác làm thay đổi khóa học (duyệt người cuối cùng, đổi trạng thái), và job hằng ngày quét lại cho chắc.

**Thông báo:**

| Khi | Gửi cho |
|---|---|
| Có yêu cầu mới | Mọi admin (gom theo khóa học) |
| Yêu cầu chờ quá 2 ngày (`course.enrollment.remind-after`) | Nhắc mọi admin mỗi ngày |
| Duyệt, từ chối, tự hủy | Học viên (kèm lý do) |
| Học viên được thêm vào khóa học | Học viên và giáo viên của khóa học |
| Học viên mua hoặc nâng gói | Mọi admin, link tới khóa gợi ý (`GET /admin/courses/suggestions?studentId=`) |

**Vào khóa học giữa chừng** (khóa học đang `IN_PROGRESS`):
- **Tuần hiện tại:** mọi bài đã mở của tuần làm được, hạn như mọi người (Chủ nhật). Bài của các ngày đã qua không bị tính trễ với người mới vào.
- **Các tuần trước:** học viên xem được lộ trình, tài liệu và bài tập ở chế độ ôn tập, không nộp tính điểm. Các tuần này không tính vào % hoàn thành, bảng xếp hạng và nhận xét.
- **Nhận xét (khóa học Pro Max):** kỳ đầu tiên của học viên là kỳ chứa ngày vào khóa học. Số liệu chỉ tính từ `joined_at`.

### 6.5 Chấm và cho lại điểm

1. **Học viên nộp bài:** hệ thống tự động chấm điểm (`auto_score`), gán vào `score`, đánh dấu `late` nếu nộp sau ngày dự kiến của hoạt động tuần.
2. **Giáo viên xem chi tiết bài làm của học viên (`GET .../submissions/{sid}`):**
   - Trước khi chấm hoặc cho lại điểm, giáo viên được cung cấp toàn bộ dữ liệu bài làm thực tế (`SubmissionResultResponse`):
     - **Bài tập kỹ năng & Ngữ pháp (`READING`, `LISTENING`, `GRAMMAR`):** Hiển thị từng câu hỏi, đáp án học viên đã chọn, đáp án chính xác, lời giải thích và transcript bài nghe để giáo viên kiểm tra lỗi sai cụ thể.
     - **Luyện nói AI (`SPEAKING`):** Toàn bộ transcript các lượt hội thoại giữa học viên và AI, file audio ghi âm giọng nói của học viên từng lượt (`studentAudioUrl`), các điểm thành phần do AI phân tích (hoàn thành nhiệm vụ, độ trôi chảy, ngữ điệu) và nhận xét của AI.
     - **Phát âm IPA (`PRONUNCIATION`):** File audio phát âm thực tế của học viên, các chỉ số Azure chấm (độ chính xác âm vị, độ lưu loát, độ đầy đủ, trọng âm).
     - **Từ vựng (`VOCABULARY`):** Bảng snapshot danh sách từ học viên đã làm, số lượt chơi minigame, các câu/từ trả lời sai trong lượt chơi.
3. **Giáo viên đánh giá & cho lại điểm (`PUT .../grade`):**
   - Dựa trên chi tiết bài làm, giáo viên có thể giữ nguyên điểm tự động hoặc đặt `score` mới (ghi đè khi thấy hệ thống chấm chưa sát thực tế).
   - Ghi nhận `score_overridden_by` và `score_overridden_at`, tăng `grading_revision`.
   - Gửi nhận xét chi tiết bằng văn bản (`commentText`) và/hoặc ghi âm nhận xét bằng giọng nói (`commentAudioUrl`).
   - Hệ thống phát thông báo đẩy tới học viên ("Điểm bài X được giáo viên cập nhật").
4. **Sử dụng điểm:** Mọi số liệu tính toán (tiến độ tuần, nhận xét định kỳ, bảng xếp hạng, mức thành thạo kỹ năng) đều lấy theo điểm chính thức `score`.

### 6.6 Gia hạn cá nhân

- **Học viên xin gia hạn** trước hạn hiện tại, tối đa 7 ngày sau hạn chung (`course.extension.max-days`). Giáo viên nhận thông báo.
- **Giáo viên duyệt** thì hạn mới áp dụng cho riêng học viên đó; nộp trong hạn mới không bị tính trễ quá hạn.
- **Giáo viên chủ động gia hạn** không cần học viên xin.
- Không gia hạn được sau khi khóa `ENDED` (`9410`).

### 6.7 Nhận xét định kỳ và hạn 3 ngày (khóa học Pro Max)

**Kỳ nhận xét:**

| `period_type` | Hết kỳ khi | Số liệu |
|---|---|---|
| `WEEK` | Hết Chủ nhật của mỗi tuần đã xuất bản | Tuần đó |
| `BLOCK` | Hết tuần 4, 8, 12… | 4 tuần của khối |
| `FINAL` | Khóa chuyển `ENDED` | Cả khóa |

Tuần 4 vừa có nhận xét tuần vừa có nhận xét khối. Khi AI soạn nháp khối, nháp tuần 4 được dùng làm đầu vào.

**Job `CourseReviewScheduler` mỗi ngày lúc 08:00** (`course.review.check-time`):
1. **Tạo dòng `PENDING`** cho mọi học viên `ACTIVE` của khóa học Pro Max có kỳ vừa hết, với `due_at = period_end + 3 ngày`.
2. **Nhắc giáo viên mỗi ngày** khi còn nhận xét `PENDING`/`DRAFT` chưa quá hạn. Gom theo khóa học và ngày, ví dụ: *"Bạn còn 2 ngày để nhận xét tuần 3 cho 5 học viên khóa học IELTS B1"*. Khóa idempotency theo giáo viên + khóa học + ngày.
3. **Quá hạn** (`now > due_at`, chưa gửi): báo **giáo viên và mọi admin** đúng một lần (`overdue_notified_at`). Sau đó tiếp tục nhắc giáo viên mỗi ngày tới khi gửi. Admin xem danh sách ở `GET /admin/reviews/overdue`.

**Viết và gửi:**
- **Số liệu kỳ:** hoàn thành, bài trễ, điểm theo kỹ năng, luyện nói, phát âm, từ vựng, số ngày có học.
- **AI nháp:** Azure OpenAI viết nhận xét tiếng Việt và đề xuất điểm kỹ năng, lưu `DRAFT`. Giáo viên luôn duyệt trước khi gửi.
- **Gửi:** chốt `stats_snapshot`, thông báo học viên.

### 6.8 Bảng xếp hạng

- **Điểm xếp hạng** của học viên trong kỳ = tổng `score` của các bài trong kỳ × hệ số hoàn thành (số bài đã nộp / số bài của kỳ). Hòa điểm thì ai nộp đủ sớm hơn đứng trước.
- **Kỳ:** `WEEK` (tuần hiện tại) và `COURSE` (từ đầu khóa).
- **Tính khi gọi**, có cache theo khóa học và kỳ trong 10 phút. Học viên `INACTIVE` không có trong bảng.
- Học viên thấy cả bảng (tên, ảnh đại diện, điểm). Có thể ẩn tên người khác bằng cấu hình `course.leaderboard.show-names`.

### 6.9 Kết thúc khóa và xem lại

- Khi khóa học `ENDED`:
  - không mở bài mới, không nộp bài, không gia hạn;
  - tạo kỳ nhận xét `FINAL` (khóa học Pro Max).
- **Chế độ chỉ xem:** học viên từng `ACTIVE` khi khóa kết thúc vẫn xem được tài liệu (kể cả tài liệu gắn theo ngày), lộ trình, học liệu kho khóa học đã được giao, bài đã làm, điểm và nhận xét. **Không phụ thuộc gói còn hay hết** (quyền lợi đã trả tiền). Kiểm tra bằng `CourseAccessService.requireAlumniViewer`.
- Chat của khóa học Pro Max chuyển chỉ đọc sau khi khóa kết thúc.

### 6.10 Buổi học trực tuyến

- Thông báo cho học viên khóa học Pro Max **trước 15 phút** (`course.live.remind-before`), kèm link.
- Link chỉ trả cho học viên `ACTIVE` của khóa học, không hiện trong chế độ chỉ xem trừ link ghi hình.
- Buổi học có trong "Bài học hôm nay" của học viên như một mục không có bài nộp.

## 7. Mã lỗi mới

| Mã | Tên | HTTP | Khi nào |
|---|---|---|---|
| 9401 | `WEEK_ACTIVITY_INVALID` | 400 | Học liệu sai loại hoặc không dùng được |
| 9402 | `WEEK_ACTIVITY_LOCKED` | 409 | Đổi học liệu của hoạt động đã có bài nộp |
| 9403 | `COURSE_WEEK_NOT_FOUND` | 404 | |
| 9404 | `COURSE_WEEK_EXISTS` | 409 | Trùng số tuần |
| 9405 | `COURSE_WEEK_HAS_SUBMISSIONS` | 409 | Xóa tuần đã có bài nộp |
| 9406 | `REVIEW_NOT_ALLOWED` | 409 | Nhận xét ở khóa học không phải Pro Max, hoặc kỳ chưa hết |
| 9407 | `COURSE_PLAN_REQUIRED` | 409 | Gói của học viên không vào được loại khóa học |
| 9408 | `LIVE_SESSION_NOT_ALLOWED` | 409 | Thêm buổi học trực tuyến vào khóa học Premium |
| 9409 | `COURSE_FULL` | 409 | Khóa học đã đủ sĩ số |
| 9410 | `COURSE_CLOSED` | 409 | Xin vào, nộp bài hoặc gia hạn khi khóa học không cho phép (theo trạng thái) |
| 9411 | `ENROLLMENT_REQUEST_EXISTS` | 409 | Đã có yêu cầu đang chờ |
| 9412 | `EXTENSION_INVALID` | 400 | Hạn mới không hợp lệ (trước hạn cũ, quá số ngày cho phép) |
| 9413 | `TOO_MANY_ENROLLMENT_REQUESTS` | 409 | Đã có quá số yêu cầu chờ cho phép |
| 9414 | `ALREADY_ENROLLED` | 409 | Đã là học viên của khóa học |

Chat dùng dải 9451–9456 (tài liệu chat).

## 8. Cấu hình

| Khóa | Mặc định | Ý nghĩa |
|---|---|---|
| `course.default-max-students` | `30` | Sĩ số mặc định khi tạo khóa học |
| `course.review.due-days` | `3` | Số ngày được viết nhận xét sau khi hết kỳ |
| `course.review.check-time` | `08:00` | Giờ job nhận xét chạy và gửi nhắc |
| `course.review.block-weeks` | `4` | Độ dài một khối nhận xét |
| `course.extension.max-days` | `7` | Gia hạn tối đa sau hạn chung |
| `course.enrollment.late-join-weeks` | `2` | Khóa học đang học nhận thêm học viên tới hết tuần này, khi không đặt `enrollment_close_at` |
| `course.enrollment.max-pending` | `3` | Số yêu cầu vào khóa học chờ duyệt tối đa của một học viên |
| `course.enrollment.remind-after` | `2d` | Nhắc admin khi yêu cầu chờ quá lâu |
| `course.daily-reminder.time` | `19:00` | Nhắc học viên còn bài hôm nay |
| `course.live.remind-before` | `15m` | Nhắc trước buổi học trực tuyến |
| `course.leaderboard.show-names` | `true` | Hiện tên học viên khác trên bảng xếp hạng |

## 9. Thứ tự triển khai

| Giai đoạn | Nội dung |
|---|---|
| 1 | Loại khóa học, sĩ số, trạng thái khóa (4.1, mục 2–3); hai kho học liệu (4.0); lộ trình tuần và xuất bản sinh bài (4.2–4.4, 5.1, 6.1–6.2) |
| 2 | Vào khóa học: khóa phù hợp, xin vào, duyệt, thông báo khi mua gói (4.7, 5.2, 6.4) |
| 3 | Cho lại điểm, gia hạn cá nhân, bài trễ (4.5–4.6, 5.3, 6.5–6.6); API học viên 5.5 (tuần) |
| 4 | Nhận xét định kỳ, job nhắc 3 ngày, AI nháp (4.8, 5.4, 6.7); buổi học trực tuyến (6.10) |
| 5 | Bảng xếp hạng (6.8), xem lại sau khi kết thúc (6.9), gợi ý và sao chép tuần, chuyển dữ liệu `syllabus_items` |

## 10. Kiểm thử

- **Loại khóa học:**
  - Basic không xin vào được;
  - Premium không vào khóa học Pro Max (`9407`);
  - Pro Max vào khóa học Premium thì không có chat, nhận xét, buổi học trực tuyến;
  - thêm `LIVE_SESSION` vào khóa học Premium bị `9408`.
- **Sĩ số:**
  - duyệt yêu cầu khi khóa học đầy bị `9409`;
  - hai admin duyệt cùng lúc chỗ cuối cùng thì chỉ một người thành công;
  - duyệt người cuối cùng thì các yêu cầu còn chờ của khóa học tự hủy.
- **Hạn đăng ký:** khóa học đang học không đặt hạn thì sang tuần 3 không gửi được yêu cầu (`9410`). Gửi quá 3 yêu cầu chờ bị `9413`.
- **Vào khóa học giữa chừng:** bài các tuần trước không tính vào % hoàn thành, bảng xếp hạng hay nhận xét; bài các ngày đã qua của tuần hiện tại không bị tính trễ.
- **Vào khóa học:**
  - danh sách khóa phù hợp đúng loại, CEFR, trạng thái, số chỗ;
  - không gửi được hai yêu cầu chờ cho cùng một khóa học;
  - học viên mất gói thì yêu cầu bị hủy;
  - mua gói thì admin nhận thông báo.
- **Xuất bản:** không tạo trùng; bài mở đúng ngày; đổi học liệu của hoạt động đã có bài nộp bị `9402`.
- **Chấm:**
  - cho lại điểm giữ `auto_score`, đổi `score`, học viên được thông báo;
  - số liệu tuần dùng `score`.
- **Gia hạn:**
  - học viên chỉ thấy hạn mới của mình;
  - nộp trong hạn mới không bị tính quá hạn;
  - quá 7 ngày bị `9412`;
  - khóa học kết thúc bị `9410`.
- **Nhận xét:**
  - hết tuần thì có dòng `PENDING` với `due_at` +3 ngày;
  - được nhắc mỗi ngày, có ghi số ngày còn lại;
  - quá hạn thì báo giáo viên và admin đúng một lần;
  - tuần 4 có cả nhận xét tuần và khối;
  - khóa học Premium không có kỳ nhận xét.
- **Kết thúc khóa:** học viên hết gói vẫn xem được tài liệu và kết quả, không nộp được bài; người chưa từng học khóa học không xem được.
- **Hai kho:** mục `COURSE` không có trong danh sách tự học; mở bằng id mà không có bài tập thì nhận 404.

## 11. Ngoài phạm vi (giai đoạn sau)

Danh sách chờ khi khóa học đầy, giấy chứng nhận hoàn thành, mẫu khóa học, xuất bảng điểm, học viên đánh giá khóa học, bảo lưu hoặc chuyển khóa học, quyền chi tiết theo nhóm (role_permission_design).

## 12. Còn chờ chốt (đang dùng đề xuất)

| # | Câu hỏi | Đề xuất đang dùng |
|---|---|---|
| 1 | Tiêu chí "khóa phù hợp" | Đúng loại khóa học theo gói, CEFR lệch tối đa ±1 bậc, khóa học đang mở đăng ký hoặc đang học, hiện cả khóa học hết chỗ kèm nhãn |
| 4 | Khóa học đang học nhận thêm học viên tới khi nào (khi không đặt hạn đăng ký) | Tới hết tuần 2 |
| 5 | Ai duyệt yêu cầu vào khóa học | Admin (giáo viên chỉ được thông báo khi có học viên mới) |
| 2 | Ai duyệt gia hạn | Giáo viên khóa học duyệt; giáo viên cũng chủ động gia hạn được |
| 3 | Trạng thái khóa | `DRAFT` → `ENROLLING` → `IN_PROGRESS` → `ENDED`, chuyển tự động theo ngày, admin chuyển tay được |
