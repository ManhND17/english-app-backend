# Xếp lớp cho tài khoản PRO MAX

Thiết kế cách đưa học viên PRO MAX vào lớp có giáo viên, giữ đúng quyền theo gói và xử lý khi gói hết hạn. Tài liệu dựa trên Module 4 hiện có (Course, CourseStudent, Assignment) và gói PRO_MAX đã thêm ở V79 (xem `docs/payment/README.md`).

**Trạng thái:** thiết kế, chưa code.

---

## 1. Nguyên tắc

1. **Lớp là nơi duy nhất gắn giáo viên với học viên.** Không tạo bảng Mentorship. Giáo viên phụ trách lớp nào thì đồng hành với học viên của lớp đó.
2. **Mọi lớp đều là lớp PRO MAX.** Giáo viên đồng hành là quyền lợi của gói PRO MAX, nên chỉ học viên có PRO MAX còn hạn mới được vào lớp và ở lại `ACTIVE`. Không thêm loại lớp. Nếu sau này bán lớp cho trường hoặc trung tâm thì mới thêm `course_type`.
3. **Mỗi học viên PRO MAX chỉ học một lớp `ACTIVE` tại một thời điểm**, tức có một giáo viên đồng hành. Đổi giáo viên thì chuyển lớp.
4. **Quyền vào lớp chỉ phụ thuộc `CourseStudent.status`.** Các API của học viên trong lớp (tài liệu, syllabus, bài tập, nộp bài) đều kiểm tra qua `CourseAccessService.requireActiveStudent`. Danh sách lớp, danh sách bài tập chung và gợi ý bài tập trong Today Plan cũng chỉ lấy dòng `ACTIVE`. Vì vậy đổi trạng thái là đủ để mở hoặc khóa lớp, không phải sửa từng API.
5. **"Có PRO MAX" được đọc từ `user_subscriptions`:** dòng gói `PRO_MAX`, `status = ACTIVE`, `end_date > now`. Mua qua Google Play hay VNPay đều ghi vào đây, kể cả thời gian grace period khi lỗi thẻ.

---

## 2. Luồng xếp lớp

```mermaid
sequenceDiagram
    actor Student
    actor Admin
    actor Teacher
    participant BE as Backend
    participant DB as Database

    Student->>BE: Mua PRO MAX (Google Play verify / VNPay IPN)
    BE->>DB: user_subscriptions = PRO_MAX, ACTIVE
    Student->>BE: GET /api/v1/student/class-placement
    BE-->>Student: WAITING ("Đang xếp giáo viên cho bạn")

    Admin->>BE: GET /api/v1/admin/pro-max/waiting-students
    BE-->>Admin: Học viên PRO MAX chưa có lớp, kèm CEFR và mục tiêu học
    Admin->>BE: GET /api/v1/admin/courses (sĩ số, sức chứa, CEFR mục tiêu)
    Admin->>BE: POST /api/v1/teacher/courses/{courseId}/students {studentId}
    BE->>BE: Kiểm tra PRO MAX, chưa có lớp khác, lớp còn chỗ
    BE->>DB: CourseStudent ACTIVE
    BE-->>Student: Thông báo "Bạn đã được xếp vào lớp X, giáo viên Y"
    BE-->>Teacher: Thông báo "Lớp X có học viên mới"

    Student->>BE: GET /api/v1/student/class-placement
    BE-->>Student: PLACED (lớp, giáo viên)
```

- **Người xếp lớp:** giai đoạn đầu là Admin xếp tay. Giáo viên vẫn được tự thêm học viên vào lớp mình qua `student-candidates`, nhưng danh sách chỉ gồm học viên PRO MAX chưa có lớp.
- **Gợi ý khi xếp:** ưu tiên lớp có `cefr_target` gần với `LearnerProfile.cefrLevel` của học viên và còn chỗ. Backend chỉ cung cấp dữ liệu; Admin quyết định.
- **Sau khi xếp:** giao bài, nộp bài, chấm bài chạy theo luồng Module 4 hiện có (`flow.md`).

---

## 3. Vòng đời tham gia lớp

| Sự kiện | `class_students` | Ghi chú |
|---|---|---|
| Được xếp lớp | `ACTIVE` | Chỉ khi có PRO MAX còn hạn |
| Giáo viên/Admin tạm dừng | `INACTIVE`, `inactive_reason = MANUAL` | Như hiện nay |
| PRO MAX hết hạn, bị hoàn tiền, hoặc hạ xuống PREMIUM | `INACTIVE`, `inactive_reason = PLAN_EXPIRED` | Job đồng bộ (mục 5) |
| Mua lại PRO MAX | `ACTIVE` trở lại | Chỉ với dòng `PLAN_EXPIRED` và lớp còn `is_active` |
| Chuyển lớp | Lớp cũ `INACTIVE` (`TRANSFERRED`), lớp mới `ACTIVE` | Một transaction |
| Xóa tài khoản | Xóa như hiện nay (`AccountDataPurgeService`) | |

- `INACTIVE` không xóa dữ liệu: bài nộp, điểm và nhận xét cũ vẫn còn. Giáo viên vẫn thấy học viên trong danh sách lớp với bộ lọc `INACTIVE`.
- Cần cột `inactive_reason` để khi gói được mua lại, hệ thống chỉ mở lại những lớp bị khóa **do hết gói**, không mở lại học viên mà giáo viên đã chủ động tạm dừng.
- Mua lại PRO MAX sau khi lớp cũ đã đóng (`is_active = false`) thì học viên quay về trạng thái `WAITING` để Admin xếp lớp mới.

---

## 4. API

### 4.1 Mới

**`GET /api/v1/student/class-placement`** (học viên)

```json
{
  "status": "PLACED",
  "course": { "id": 12, "name": "PRO MAX – B1 tối thứ 3", "cefrTarget": "B1" },
  "teacher": { "id": 5, "fullName": "Nguyễn Văn A", "avatarUrl": "…" },
  "placedAt": "2026-10-14T09:00:00"
}
```

| `status` | Khi nào | App hiển thị |
|---|---|---|
| `NOT_ELIGIBLE` | Không có PRO MAX còn hạn | Giới thiệu gói PRO MAX |
| `WAITING` | Có PRO MAX, chưa có lớp `ACTIVE` | "Đang xếp giáo viên cho bạn" |
| `PLACED` | Có lớp `ACTIVE` | Thẻ giáo viên và lớp |

App dùng API này, **không** tự suy ra từ tên gói.

**`GET /api/v1/admin/pro-max/waiting-students`** (Admin, phân trang)

Học viên có PRO MAX còn hạn và không có lớp `ACTIVE`, sắp xếp theo thời điểm mua (chờ lâu nhất lên đầu). Mỗi dòng gồm `studentId`, `fullName`, `email`, `cefrLevel` (từ `LearnerProfile`), `goals` (đọc từ `StudentOnboarding.goalSurveyJson`), `proMaxSince`, `proMaxEndsAt`.

**`POST /api/v1/admin/students/{studentId}/transfer`** (Admin)

Body `{ "toCourseId": 15 }`. Chuyển lớp trong một transaction: lớp cũ `INACTIVE` (`TRANSFERRED`), lớp mới `ACTIVE`. Kiểm tra lớp mới còn chỗ.

### 4.2 Sửa

| API | Thay đổi |
|---|---|
| `GET /teacher/courses/{courseId}/student-candidates` | Chỉ trả học viên PRO MAX còn hạn và chưa có lớp `ACTIVE` |
| `POST /teacher/courses/{courseId}/students` | Kiểm tra PRO MAX, chưa có lớp `ACTIVE` khác, lớp còn chỗ; gửi thông báo cho học viên |
| `PATCH /teacher/courses/{courseId}/students/{studentId}/status` | Chuyển sang `ACTIVE` cũng phải có PRO MAX và chưa có lớp khác; chuyển sang `INACTIVE` ghi `MANUAL` |
| `POST/PUT /admin/courses` | Nhận thêm `maxStudents` (bỏ trống = không giới hạn) |
| `GET /admin/courses`, `GET /teacher/courses` | Trả thêm `activeStudentCount`, `maxStudents` |

### 4.3 Mã lỗi mới

| Mã | HTTP | Khi nào |
|---|---|---|
| `STUDENT_NOT_PRO_MAX` (9013) | 409 | Thêm hoặc mở lại học viên không có PRO MAX còn hạn |
| `STUDENT_ALREADY_HAS_CLASS` (9014) | 409 | Học viên đã có lớp `ACTIVE` khác; dùng API chuyển lớp |
| `COURSE_FULL` (9015) | 409 | Lớp đã đủ `max_students` |

---

## 5. Đồng bộ với gói: `ProMaxEnrollmentSyncJob`

Chạy mỗi giờ (`class-placement.sync-cron`, mặc định `0 0 * * * *`):

1. Học viên có lớp `ACTIVE` nhưng không còn PRO MAX → `INACTIVE`, `PLAN_EXPIRED`. Gửi thông báo "Gói PRO MAX đã hết hạn, gia hạn để tiếp tục học với giáo viên".
2. Học viên có PRO MAX, có lớp `INACTIVE` với `PLAN_EXPIRED` ở lớp còn `is_active`, và chưa có lớp `ACTIVE` nào → mở lại lớp gần nhất.

Ghi chú:
- Chạy được trên nhiều instance: mỗi bước là một câu `UPDATE … WHERE` theo điều kiện, chạy lặp lại không đổi kết quả.
- Độ trễ tối đa 1 giờ. Hoàn tiền (`REVOKED`) nên khóa lớp ngay: `StoreSubscriptionSync` phát sự kiện sau commit, listener chạy bước 1 cho đúng học viên đó.
- Grace period khi lỗi thẻ vẫn tính là có PRO MAX (`user_subscriptions` còn `ACTIVE`), nên học viên không bị khóa lớp chỉ vì thẻ lỗi vài ngày.

---

## 6. Thay đổi dữ liệu (migration V80)

```sql
ALTER TABLE classes       ADD COLUMN max_students INT CHECK (max_students IS NULL OR max_students > 0);
ALTER TABLE class_students ADD COLUMN inactive_reason VARCHAR(20);  -- MANUAL | PLAN_EXPIRED | TRANSFERRED

-- Chống xếp hai lớp ACTIVE cùng lúc khi hai Admin thao tác đồng thời.
CREATE UNIQUE INDEX uk_class_students_one_active
    ON class_students (student_id) WHERE status = 'ACTIVE';
```

- Unique index một phần là lớp bảo vệ cuối. Service vẫn kiểm tra trước để trả `STUDENT_ALREADY_HAS_CLASS` rõ ràng thay vì lỗi DB.
- **Trước khi chạy V80**, phải xử lý dữ liệu đang có học viên `ACTIVE` ở nhiều lớp, nếu không tạo index sẽ lỗi. Viết câu kiểm tra trong migration, hoặc chuyển các dòng thừa sang `INACTIVE` (`MANUAL`).

---

## 7. Code cần làm

| Phần | Việc |
|---|---|
| `UserSubscriptionRepository` | `existsActivePlan(studentId, PlanName, now)` |
| `ProMaxAccess` (service mới) | `hasProMax(studentId)`; dùng chung cho xếp lớp, candidates, job |
| `UserRepository.searchEnrollmentCandidates` | Thêm điều kiện có PRO MAX và `NOT EXISTS` lớp `ACTIVE` |
| `CourseStudentService` | Kiểm tra trong `addStudentToCourse`, `updateStudentStatus`; ghi `inactive_reason`; khóa hàng `Course` (`findByIdForUpdate`, đã có) khi đếm sĩ số |
| `ClassPlacementService` + controller | `class-placement`, `waiting-students`, `transfer` |
| `ProMaxEnrollmentSyncJob` + listener khi REVOKED | Mục 5 |
| Thông báo | `NotificationOutboxService.enqueue(…, NotificationType.SYSTEM, …)` với idempotency key theo `courseStudentId` |
| Entity/DTO | `Course.maxStudents`, `CourseStudent.inactiveReason`, `activeStudentCount` trong `CourseResponse` |

---

## 8. Kiểm thử

| Kịch bản | Kết quả mong đợi |
|---|---|
| Thêm học viên BASIC/PREMIUM vào lớp | `STUDENT_NOT_PRO_MAX` |
| Học viên PRO MAX chưa có lớp | Có trong `waiting-students` và `student-candidates`; `class-placement = WAITING` |
| Xếp lớp | `ACTIVE`, học viên nhận thông báo, `class-placement = PLACED` |
| Xếp vào lớp thứ hai | `STUDENT_ALREADY_HAS_CLASS` |
| Lớp đủ sĩ số | `COURSE_FULL` |
| Hai Admin xếp cùng học viên cùng lúc | Chỉ một lần thành công |
| PRO MAX hết hạn | Sau job: `INACTIVE` (`PLAN_EXPIRED`); học viên gọi API lớp nhận `STUDENT_NOT_IN_COURSE`; bài nộp cũ còn nguyên |
| Hoàn tiền Google Play | Lớp bị khóa ngay, không chờ job |
| Mua lại PRO MAX | Lớp cũ mở lại; lớp giáo viên tạm dừng (`MANUAL`) thì không mở lại |
| Mua lại khi lớp cũ đã đóng | `WAITING` |
| Lỗi thẻ, đang grace period | Vẫn `ACTIVE` trong lớp |
| Chuyển lớp | Lớp cũ `TRANSFERRED`, lớp mới `ACTIVE`; giáo viên cũ vẫn xem được bài đã chấm của lớp mình |

Test Postgres cho unique index một phần và câu `UPDATE` của job, theo mẫu `Module4PostgresIntegrationTest`.

---

## 9. Triển khai

1. Rà dữ liệu hiện có: học viên đang trong lớp mà không có PRO MAX sẽ bị job khóa ở lần chạy đầu. Với dữ liệu demo/đồ án, Admin cấp PRO MAX cho các học viên này trước, hoặc chấp nhận để họ chuyển `INACTIVE`.
2. Chạy V80 sau khi đã xử lý học viên `ACTIVE` ở nhiều lớp.
3. Bật job sau khi mobile đã có màn hình `class-placement`, để học viên hiểu vì sao mất lớp.

## 10. Cần chốt

| # | Câu hỏi | Đề xuất |
|---|---|---|
| 1 | Mọi lớp đều yêu cầu PRO MAX? | Có. Thêm `course_type` khi có lớp cho trường/trung tâm |
| 2 | Một học viên một lớp? | Có, để "giáo viên đồng hành" rõ ràng; chuyển lớp qua API transfer |
| 3 | Sĩ số tối đa mặc định? | Bỏ trống (không giới hạn); Admin đặt theo từng lớp, gợi ý 10–15 |
| 4 | Ai xếp lớp? | Admin; giáo viên được tự thêm từ danh sách chờ |
| 5 | Có tự động xếp lớp? | Chưa. Làm sau khi có đủ lớp và dữ liệu CEFR |
