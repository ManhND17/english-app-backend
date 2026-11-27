# Khóa học theo gói (BASIC, PREMIUM, PRO MAX)

Cách gán học viên vào khóa học theo gói đăng ký, giáo viên được xem gì, và xử lý khi gói hết hạn. Dựa trên Module 4 hiện có (Course, CourseStudent, Assignment) và các gói ở `docs/payment/README.md`.

**Trạng thái:** phần đánh dấu **Đã làm** đã có trong code (nhánh `manh-dev`); phần còn lại là thiết kế.

---

## 1. Nguyên tắc

1. **Khóa học là nơi duy nhất gắn giáo viên với học viên.** Không tạo bảng Mentorship.
2. **Mỗi khóa học có một loại** (`courses.required_plan`): `BASIC`, `PREMIUM` hoặc `PRO_MAX`. Học viên vào được khóa học có loại **bằng hoặc thấp hơn** gói hiện tại của mình:

   | Gói của học viên | Khóa học BASIC | Khóa học PREMIUM | Khóa học PRO_MAX |
   |---|---|---|---|
   | BASIC (không có gói trả phí) | Được | Không | Không |
   | PREMIUM | Được | Được | Không |
   | PRO_MAX | Được | Được | Được |

3. **Gói hiện tại** = gói cao nhất trong các dòng `user_subscriptions` đang `ACTIVE` và `end_date > now`; không có dòng nào thì là BASIC. Mua qua Google Play hay VNPay đều ghi vào đây, kể cả thời gian grace period khi lỗi thẻ.
4. **Một học viên học được nhiều khóa học**, chỉ không thêm trùng vào cùng một khóa học (`UNIQUE (course_id, student_id)`).
5. **Chỉ Admin thêm học viên vào khóa học.** Giáo viên không thêm được học viên.
6. **Giáo viên chỉ xem bài tập, bài nộp, điểm, nhận xét của khóa học mình**, cộng với **số liệu học tập chung** của học viên trong khóa học: tiến bộ, streak, lộ trình, CEFR (mục 3).
7. **Quyền vào khóa học được kiểm tra ngay lúc học viên gọi API**, gồm ba điều kiện: khóa học đang mở, `CourseStudent.status = ACTIVE`, và gói hiện tại (đọc tại thời điểm gọi) đủ cho loại khóa học. Vì vậy:
   - giáo viên/Admin tạm dừng học viên hoặc tắt khóa học → bị chặn ở request kế tiếp;
   - gói hết hạn (`end_date` qua) hoặc bị hoàn tiền → bị chặn ở request kế tiếp; gia hạn lại → vào lại được ngay, vì trạng thái trong khóa học vẫn `ACTIVE`;
   - Admin nâng loại khóa học → học viên không đủ gói bị chặn ngay.

   Cửa chung là `CourseAccessService.requireActiveStudent` (tài liệu, syllabus, bài tập, nộp bài). Các danh sách (khóa học của tôi, bài tập của tôi, Today Plan, từ mới theo khóa học) lọc thêm `requiredPlan IN openCoursePlans(student)`. Thông báo bài tập mới bỏ qua học viên không đủ gói.

---

## 2. Đã làm

| Phần | Code |
|---|---|
| Loại khóa học | Migration `V80__class_required_plan.sql` (khóa học cũ mặc định `BASIC`); `Course.requiredPlan`; `CourseRequest`/`CourseResponse.requiredPlan` |
| Thứ bậc gói | `PlanName.covers(required)` (thứ tự khai báo BASIC < PREMIUM < PRO_MAX) |
| Gói hiện tại | `PlanAccessService.currentPlan(userId)`, `UserSubscriptionRepository.findActivePlanNames` |
| Chặn thêm học viên không đủ gói | `CourseStudentService.addStudentToCourse` → `STUDENT_PLAN_TOO_LOW` (9013, HTTP 409) |
| Chặn mở lại học viên không đủ gói | `CourseStudentService.updateStudentStatus` khi chuyển sang `ACTIVE` |
| Ô tìm học viên chỉ hiện người đủ gói | `UserRepository.searchEnrollmentCandidates` lọc theo `plansCovering(requiredPlan)`; khóa học BASIC không lọc |
| Chỉ Admin thêm học viên | `@PreAuthorize("hasRole('ADMIN')")` ở `student-candidates` và `POST /teacher/courses/{id}/students`; web ẩn nút "Thêm học viên" với giáo viên |
| Giáo viên xem số liệu chung | `GET /api/v1/teacher/students/{studentId}/progress` (mục 4) |
| Web | Form tạo/sửa khóa học có ô chọn **Loại khóa học**; danh sách và trang chi tiết khóa học hiện loại khóa học |
| Chặn ngay khi gói hết hạn | `CourseAccessService.requireActiveStudent` kiểm tra gói lúc gọi API (`PlanAccessService.canAttend`); các truy vấn danh sách trong `AssignmentRepository`, `CourseStudentRepository` nhận `openPlans`; `requireStudentViewer` cũng xét gói |
| Index | Migration `V81__user_subscriptions_active_lookup_index.sql`: `(user_id, status, end_date)` |

---

## 3. Giáo viên được xem gì

| Dữ liệu | Giáo viên có học viên trong khóa học | Giáo viên khác |
|---|---|---|
| Bài tập, bài nộp, điểm, nhận xét, kết quả gốc **của khóa học mình** | Xem, chấm, nhận xét | Không |
| Bài tập, bài nộp, điểm, nhận xét **ở khóa học khác** | Không | Chỉ giáo viên khóa học đó |
| Số liệu chung: tiến bộ theo ngày, XP, streak, thời gian học, CEFR và kỹ năng, lộ trình | Xem | Không |
| Thêm học viên vào khóa học | Không (chỉ Admin) | Không |

- **Bài và điểm:** dữ liệu tách theo khóa học từ gốc (`assignment_submissions` → `assignments.course_id`). Mọi API giáo viên đi qua `/teacher/courses/{courseId}/…` và `AssignmentSubmissionService` kiểm tra hai lần: đối tượng thuộc đúng `courseId` trên URL, và người gọi là giáo viên khóa học đó (`requireCourseTeacher`).
- **Số liệu chung:** `CourseAccessService.requireStudentViewer(actorId, studentId)` cho qua Admin, hoặc giáo viên có học viên **`ACTIVE`** trong một khóa học của mình; không thỏa thì `COURSE_ACCESS_DENIED`.

---

## 4. API

### 4.1 Đã có

**`GET /api/v1/teacher/students/{studentId}/progress`** (giáo viên có học viên `ACTIVE` trong khóa học, Admin)

Header `Authorization: Bearer <JWT>`. Tham số `range`: `7d`, `30d` (mặc định), `90d`. Không trả bài tập hay điểm.

```json
{
  "student":  { "id": 42, "email": "…", "fullName": "…", "avatarUrl": "…" },
  "stats":    { "totalXp": 1250, "currentStreak": 6, "longestStreak": 14, "totalStudyMinutes": 930, "lastActivityDate": "2026-10-13" },
  "profile":  { "...": "giống GET /learner/profile" },
  "summary":  { "...": "giống GET /learner/progress/summary" },
  "history":  { "...": "giống GET /learner/progress/history?range=…" },
  "roadmap":  { "...": "giống GET /onboarding/roadmap/progress" }
}
```

`stats` là `null` khi chưa có hoạt động; `profile`, `summary` là `null` khi chưa làm bài kiểm tra đầu vào; `roadmap` là `null` khi chưa có lộ trình.

**Tạo/sửa khóa học** (`POST/PUT /api/v1/admin/courses`): thêm trường `requiredPlan` (`BASIC` | `PREMIUM` | `PRO_MAX`). Bỏ trống khi tạo thì là `BASIC`; bỏ trống khi sửa thì giữ nguyên. Response khóa học có `requiredPlan`.

**Thêm học viên** (`POST /api/v1/teacher/courses/{courseId}/students`, chỉ Admin): học viên có gói thấp hơn loại khóa học nhận `STUDENT_PLAN_TOO_LOW`.

### 4.2 Còn làm

**`GET /api/v1/student/course-placement`** (học viên): trạng thái và danh sách khóa học để app hiển thị.

| `status` | Khi nào | App hiển thị |
|---|---|---|
| `WAITING` | Có PRO MAX, chưa có khóa học `ACTIVE` nào | "Đang xếp khóa học cho bạn" |
| `PLACED` | Có ít nhất một khóa học `ACTIVE` | Danh sách khóa học và giáo viên |
| `NONE` | Không có PRO MAX và chưa có khóa học | Giới thiệu gói PRO MAX |

**`GET /api/v1/admin/students?plan=PRO_MAX&hasCourse=false`** (Admin): học viên theo gói hiện tại, lọc người chưa có khóa học nào, kèm CEFR, mục tiêu, `activeCourseCount`.

| API | Thay đổi còn lại |
|---|---|
| `POST /teacher/courses/{courseId}/students` | Sĩ số tối đa; gửi thông báo cho học viên và giáo viên |
| `POST/PUT /admin/courses` | `maxStudents` |
| `GET /admin/courses`, `GET /teacher/courses` | `activeStudentCount`, `maxStudents` |

Mã lỗi còn thêm: `COURSE_FULL` (9014, 409) khi khóa học đủ sĩ số.

---

## 5. Vòng đời tham gia khóa học

| Sự kiện | `course_students` | Học viên vào khóa học được không |
|---|---|---|
| Admin thêm vào khóa học (gói đủ) | `ACTIVE` | Được |
| Giáo viên/Admin tạm dừng | `INACTIVE` | Không, cho tới khi được mở lại |
| Gói hết hạn, bị hoàn tiền, hạ gói, hoặc Admin nâng loại khóa học | Giữ nguyên `ACTIVE` | **Không, ngay ở request kế tiếp** (`STUDENT_PLAN_TOO_LOW`) |
| Gia hạn / mua lại gói đủ | Giữ nguyên `ACTIVE` | Được lại ngay |

`INACTIVE` không xóa dữ liệu: bài nộp, điểm và nhận xét cũ vẫn còn.

## 6. Không dùng job

Không có job quét định kỳ. Quyền vào khóa học được tính lúc gọi API từ gói hiện tại (`PlanAccessService.canAttend`; khóa học BASIC bỏ qua bước này), nên:

- không có khoảng hở giữa lúc gói hết hạn và lúc bị chặn;
- không phải đổi trạng thái khi hết hạn rồi đổi lại khi gia hạn;
- chi phí: thêm 1 truy vấn nhỏ trên `user_subscriptions` mỗi request vào khóa học trả phí, có index `(user_id, status, end_date)`.

Đánh đổi: danh sách học viên của giáo viên vẫn hiện `ACTIVE` với học viên đã hết gói, và học viên không nhận thông báo "gói hết hạn, mất khóa học" (chỉ thấy lỗi khi mở khóa học). Nếu cần, thêm cờ tính lúc đọc (ví dụ `planCovered` trong danh sách học viên) thay vì job.

## 7. Dữ liệu

| Migration | Nội dung |
|---|---|
| `V80__class_required_plan.sql` — **đã có** | `courses.required_plan VARCHAR(20) NOT NULL DEFAULT 'BASIC'`, CHECK 3 giá trị |
| `V81__user_subscriptions_active_lookup_index.sql` — **đã có** | Index `user_subscriptions (user_id, status, end_date)` |
| `V82` (còn làm) | `courses.max_students INT NULL` |

---

## 8. Kiểm thử

| Kịch bản | Kết quả | Trạng thái |
|---|---|---|
| Thêm học viên PREMIUM vào khóa học PRO_MAX | `STUDENT_PLAN_TOO_LOW` | Có test |
| Thêm học viên PRO_MAX vào khóa học PREMIUM | Thành công | Có test |
| Mở lại học viên BASIC ở khóa học PRO_MAX | `STUDENT_PLAN_TOO_LOW` | Có test |
| Ô tìm học viên của khóa học PREMIUM | Chỉ học viên PREMIUM, PRO_MAX | Có test (mock) |
| Gói hiện tại khi có cả PREMIUM và PRO_MAX | PRO_MAX | Có test |
| Giáo viên gọi `student-candidates` / thêm học viên | 403 | Có test |
| Giáo viên khóa học A xem bài/điểm khóa học B | `COURSE_ACCESS_DENIED` | Đã có từ trước |
| Giáo viên xem `progress` của học viên không ở khóa học mình | `COURSE_ACCESS_DENIED` | Có test |
| Gói hết hạn, học viên gọi API khóa học | `STUDENT_PLAN_TOO_LOW` ngay | Có test |
| Giáo viên xem `progress` của học viên đã hết gói khóa học của mình | `COURSE_ACCESS_DENIED` | Có test |
| Gia hạn lại gói | Vào lại khóa học ngay, không cần Admin | Theo thiết kế (trạng thái không đổi) |
| Các truy vấn mới (`searchEnrollmentCandidates`, `findActivePlanNames`, `openPlans` trong `AssignmentRepository`/`CourseStudentRepository`) trên Postgres thật | Chạy đúng | **Chưa kiểm** |

---

## 9. Triển khai

1. Chạy V80: khóa học cũ thành `BASIC`, không ảnh hưởng học viên đang học.
2. Admin đặt loại khóa học cho từng khóa học trên web.
3. Ngay sau khi deploy, học viên đang ở khóa học có loại cao hơn gói của mình sẽ bị chặn khi mở khóa học; rà trước nếu cần cấp gói cho dữ liệu demo.

## 10. Cần chốt

| # | Câu hỏi | Đề xuất |
|---|---|---|
| 1 | Loại khóa học mặc định khi tạo | **Đã chốt (code):** BASIC nếu không chọn |
| 2 | Giới hạn số khóa học mỗi học viên? | Không giới hạn |
| 3 | Giáo viên tự thêm học viên? | **Đã chốt:** không, chỉ Admin |
| 4 | Giáo viên xem được gì? | **Đã chốt:** bài, điểm của khóa học mình; số liệu chung của học viên trong khóa học |
| 5 | Sĩ số tối đa mặc định? | Bỏ trống; Admin đặt theo khóa học |
| 6 | Học viên `INACTIVE` hoặc hết gói thì giáo viên còn xem số liệu chung? | Không |
