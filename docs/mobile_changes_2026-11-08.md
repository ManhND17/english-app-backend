# Thay đổi API cho Mobile — Tuyển sinh & Xin vào lớp (08/11/2026)

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Mọi response bọc trong `ApiResponse<T>` (`success`, `code`, `message`, `data`).

---

## 1. Endpoint mới cho Học viên (`ROLE_STUDENT`)

### 1.1 Xem danh sách lớp học phù hợp (`GET /student/courses/available`)

Trả về danh sách `AvailableCourseResponse` đã lọc theo:
- Gói hiện tại của học viên (`BASIC` trả về mảng rỗng `[]`; `PREMIUM` chỉ thấy lớp `PREMIUM`; `PRO_MAX` thấy cả `PREMIUM` và `PRO_MAX`).
- Trạng thái lớp `ENROLLING` hoặc `IN_PROGRESS` (còn trong hạn đăng ký: `enrollmentCloseAt`, hoặc hết tuần 2 nếu lớp đang học không đặt hạn), `isActive = true`, và học viên chưa ở trạng thái `ACTIVE` trong lớp.
- Trình độ mục tiêu `cefrTarget` lệch tối đa `±1` bậc so với trình độ hiện tại của học viên (`LearnerProfile` fallback `StudentOnboarding.placementCefrLevel`).
- Lớp đã đủ sĩ số vẫn xuất hiện với `full: true`, `seatsLeft: 0`, `badgeLabel: "Hết chỗ"`, `canRequest: false`.

Ví dụ response item:
```json
{
  "id": 12,
  "name": "IELTS Intensive B1",
  "description": "Luyện 4 kỹ năng mục tiêu B1",
  "cefrTarget": "B1",
  "requiredPlan": "PREMIUM",
  "status": "ENROLLING",
  "teacher": { "id": 5, "fullName": "Nguyễn Đức Mạnh", "email": "...", "avatarUrl": "..." },
  "maxStudents": 30,
  "activeStudents": 18,
  "seatsLeft": 12,
  "full": false,
  "badgeLabel": null,
  "canRequest": true,
  "enrollmentOpenAt": "2026-11-01",
  "enrollmentCloseAt": "2026-11-20",
  "startDate": "2026-11-25",
  "endDate": "2027-02-28",
  "requestStatus": "NONE",
  "requestId": null,
  "decisionNote": null,
  "requestedAt": null
}
```

### 1.2 Gửi yêu cầu xin vào lớp (`POST /student/courses/{courseId}/enrollment-requests`)

Body JSON (tùy chọn):
```json
{ "message": "Em muốn tham gia lớp để luyện thêm Speaking ạ" }
```
(`message` tối đa 500 ký tự). Trả về `EnrollmentRequestResponse` với `status: "PENDING"`.

### 1.3 Danh sách yêu cầu của tôi (`GET /student/enrollment-requests?status=&page=0&size=20`)

Trả về `PageResponse<EnrollmentRequestResponse>`, mặc định mới nhất trước (`createdAt DESC`). Có thể lọc theo `status` (`PENDING`, `APPROVED`, `REJECTED`, `CANCELLED`).

### 1.4 Tự hủy yêu cầu đang chờ (`DELETE /student/enrollment-requests/{requestId}`)

Chuyển yêu cầu `PENDING` của chính học viên sang `CANCELLED`. Nếu không phải chủ sở hữu trả HTTP `403` (`1005`); nếu yêu cầu đã xử lý trước đó trả `9416`.

---

## 2. Mã lỗi mới liên quan

| Code | Name | HTTP | Ý nghĩa gợi ý hiển thị |
|---|---|---|---|
| `9407` | `COURSE_PLAN_REQUIRED` | 409 | Gói hiện tại không đủ điều kiện vào lớp (nút nâng cấp gói) |
| `9409` | `COURSE_FULL` | 409 | Lớp đã đủ sĩ số tối đa |
| `9410` | `COURSE_CLOSED` | 409 | Lớp đã đóng đăng ký, quá hạn hoặc đã kết thúc |
| `9411` | `ENROLLMENT_REQUEST_EXISTS` | 409 | Bạn đã gửi yêu cầu đang chờ duyệt cho lớp này |
| `9413` | `TOO_MANY_ENROLLMENT_REQUESTS` | 409 | Đã đạt giới hạn số yêu cầu chờ duyệt đồng thời (tối đa 3) |
| `9414` | `ALREADY_ENROLLED` | 409 | Bạn đang là học viên của lớp này |
| `9415` | `ENROLLMENT_REQUEST_NOT_FOUND` | 404 | Không tìm thấy yêu cầu tham gia lớp |
| `9416` | `ENROLLMENT_REQUEST_NOT_PENDING` | 409 | Yêu cầu này đã được xử lý hoặc hủy trước đó |

---

## 3. Notification Target Routes

| `route` | Tham số | Hành vi gợi ý trên Mobile |
|---|---|---|
| `COURSE` | `courseId` | Mở chi tiết lớp học (gửi khi Admin duyệt yêu cầu hoặc thêm trực tiếp vào lớp) |
| `AVAILABLE_COURSES` | `courseId` | Mở danh sách lớp phù hợp / chi tiết trạng thái yêu cầu (gửi khi bị từ chối hoặc yêu cầu tự hủy kèm `decisionNote` trong nội dung thông báo) |

---

## 4. Thay đổi ràng buộc khóa học

- Không còn tạo/dùng khóa học hạng `BASIC`; tất cả lớp hiện tại đều yêu cầu `PREMIUM` hoặc `PRO_MAX`.
- Tài khoản `BASIC` gọi `GET /student/courses/available` sẽ nhận `[]`.

