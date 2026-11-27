# Thông báo · Hướng dẫn tích hợp mobile

> Cập nhật 24/10/2026. Quy ước chung (base path `/api/v1`, `Authorization: Bearer <access-token>`, xử lý lỗi theo
> `code`) như [mobile_api.md](../mobile/mobile_api.md).

## 1. Tóm tắt

| Việc | API |
|---|---|
| Đăng ký thiết bị nhận push (sau khi đăng nhập, khi FCM đổi token) | `POST /notifications/token` |
| Gỡ thiết bị (khi đăng xuất) | `DELETE /notifications/token?token=...` |
| Danh sách thông báo, mới nhất trước | `GET /notifications?page=0&size=20` |
| Số thông báo chưa đọc (badge) | `GET /notifications/unread-count` |
| Đánh dấu một thông báo đã đọc | `PATCH /notifications/{id}/read` |
| Đánh dấu tất cả đã đọc | `PATCH /notifications/read-all` |

Mỗi thông báo vừa được lưu vào danh sách, vừa được gửi push FCM tới mọi thiết bị đã đăng ký của người nhận.
Thông báo tạo lúc chưa có thiết bị nào (ví dụ lời chào khi đăng ký) chỉ nằm trong danh sách.

## 2. Thiết bị nhận push

```http
POST /api/v1/notifications/token
Content-Type: application/json

{ "token": "<FCM registration token>", "deviceType": "ANDROID" }
```

- Gọi sau mỗi lần đăng nhập và mỗi khi FCM cấp token mới. Gọi lại với token đã có là an toàn.
- Khi đăng xuất: `DELETE /api/v1/notifications/token?token=<token>` **trước** khi xóa access token, để máy không
  nhận push của tài khoản cũ.
- Token hết hạn hoặc gỡ app: backend tự xóa khi FCM báo token không còn hợp lệ.

## 3. Danh sách thông báo

```http
GET /api/v1/notifications?page=0&size=20
```

```json
{
  "success": true,
  "data": {
    "currentPage": 0, "pageSize": 20, "totalPages": 1, "totalElements": 2,
    "content": [
      {
        "id": 31, "type": "ASSIGNMENT_DUE", "title": "Bài tập sắp hết hạn",
        "message": "Bài tập \"Unit 3\" hết hạn lúc 20:00 24/10/2026, bạn chưa nộp.",
        "read": false, "createdAt": "2026-10-24T09:00:00",
        "target": { "route": "ASSIGNMENT", "courseId": 10, "assignmentId": 3 }
      },
      {
        "id": 30, "type": "SYSTEM", "title": "Chào mừng đến với English App",
        "message": "Chào Lan! Hãy làm bài kiểm tra đầu vào để nhận lộ trình học phù hợp với trình độ của bạn. Chúc bạn học vui!",
        "read": true, "createdAt": "2026-10-20T08:15:00",
        "target": null
      }
    ]
  }
}
```

| Trường | Ý nghĩa |
|---|---|
| `id` | Dùng để đánh dấu đã đọc |
| `type` | Loại thông báo (mục 5), dùng chọn icon / màu |
| `title`, `message` | Hiển thị nguyên văn; `message` có thể nhiều dòng (`\n`) |
| `read` | Đã đọc chưa. Tên trường là `read`, **không phải** `isRead` |
| `createdAt` | Giờ Việt Nam, không kèm múi giờ (`yyyy-MM-ddTHH:mm:ss`) |
| `target` | Nơi mở khi chạm (mục 4); `null` = chỉ hiển thị |

- `page` bắt đầu từ 0; `currentPage` trong response cũng bắt đầu từ 0.
- `GET /notifications/unread-count` trả một số trong `data`, ví dụ `{ "success": true, "data": 3 }`.
- Chạm vào một thông báo chưa đọc: gọi `PATCH /notifications/{id}/read`, rồi điều hướng theo `target`. Không chờ lệnh
  đánh dấu xong mới điều hướng; lỗi đánh dấu thì bỏ qua.

## 4. `target`: mở màn hình nào khi chạm

Backend không gửi đường dẫn. `target` chỉ nói **mở cái gì**: một `route` và các id cần thiết; app tự đổi `route` sang
màn hình của mình (giống `navigation.route` của Kế hoạch hôm nay).

| `route` | Tham số | Gửi khi | Mobile mở |
|---|---|---|---|
| `ASSIGNMENT` | `courseId`, `assignmentId` | Bài tập mới; bài đổi hạn nộp hoặc nội dung; bài sắp hết hạn | Chi tiết bài tập |
| `MATERIAL` | `courseId`, `materialId` | Khóa học có tài liệu mới | Tài liệu của khóa học |
| `COURSE` | `courseId` | Được thêm / duyệt vào khóa học (học viên); khóa học có học viên mới (giáo viên web) | Màn khóa học |
| `AVAILABLE_COURSES` | `courseId` | Yêu cầu vào khóa học bị từ chối hoặc tự động hủy | Danh sách khóa học phù hợp / yêu cầu tham gia |
| `ROADMAP` | – | Lộ trình đã tạo xong | Màn lộ trình |
| `FINAL_TEST` | – | Hoàn thành lộ trình; nhắc 1 lần sau 3 ngày nếu chưa làm bài cuối khóa | Gọi `GET /final-test/eligibility`, mở màn bài kiểm tra cuối khóa (hoặc báo cáo nếu đã làm) |
| `FINAL_REPORT` | `assessmentId` | Báo cáo cuối khóa đã có nhận xét (`READY`) | Màn báo cáo cuối khóa (`GET /final-test/reports/{assessmentId}`) |
| `TODAY_PLAN` | – | Nhắc giữ chuỗi học | Kế hoạch hôm nay |
| `SUBSCRIPTION` | – | Thanh toán thành công / gói kích hoạt; tạm rời khóa học vì gói hết hạn | Màn gói cước |
| `SUBMISSION`, `SKILL_EXERCISE_MANAGEMENT`, `ENROLLMENT_REQUESTS`, `COURSE_SUGGESTIONS` | – | Chỉ gửi cho giáo viên / quản trị viên (web) | Không dùng |

Quy tắc:

- `target` là `null`, hoặc `route` app chưa biết: hiển thị thông báo, **không** điều hướng, không crash. Backend sẽ
  thêm `route` mới theo đúng cấu trúc này.
- Id là số (`long`). Tham số thiếu thì coi như `route` không mở được.
- Nội dung đích có thể đã bị xóa (bài tập bị xóa, học viên rời khóa học…): màn đích xử lý `404` như bình thường.

## 5. Loại thông báo

| `type` | Gửi khi |
|---|---|
| `ASSIGNMENT` | Giáo viên giao bài mới; bài tập đổi hạn nộp hoặc nội dung (chỉ học viên chưa nộp) |
| `ASSIGNMENT_DUE` | Bài chưa nộp sắp hết hạn (tự động); giáo viên bấm nhắc nộp bài |
| `GRADE` | Giáo viên chấm hoặc chấm lại bài (lưu lại mà không đổi điểm / nhận xét thì không gửi) |
| `NEW_MATERIAL` | Khóa học có tài liệu mới |
| `STREAK_REMINDER` | Sắp mất chuỗi học (tự động) |
| `ANNOUNCEMENT` | Giáo viên / Admin gửi thông báo về sự kiện, lịch học… |
| `SYSTEM` | Lời chào; lộ trình đã sẵn sàng; được thêm vào khóa học; thanh toán / kích hoạt gói; tạm rời khóa học vì gói; mốc chuỗi 7/14/30 ngày, hoàn thành tuần / lộ trình |

`TEACHER_COMMENT` có trong danh sách loại nhưng hiện không gửi. Gặp `type` chưa biết: hiển thị như thông báo chung.

## 6. Thông báo tự động

| Thông báo | Lúc gửi | Giới hạn |
|---|---|---|
| Lời chào | Khi tạo tài khoản (đăng ký, đăng nhập Google lần đầu, Admin tạo) | Một lần cho mỗi tài khoản, không gửi lại khi đăng nhập |
| Bài sắp hết hạn | Kiểm tra mỗi giờ: bài chưa nộp, hạn trong 24 giờ tới | Một lần cho mỗi hạn nộp; giáo viên lùi hạn thì nhắc lại theo hạn mới |
| Nhắc giữ chuỗi | 20:00 mỗi ngày: chuỗi từ 3 ngày, hôm qua có học, hôm nay chưa học gì | Tối đa một lần mỗi ngày |
| Lộ trình đã sẵn sàng | Khi tạo lộ trình chạy nền xong | Một lần cho mỗi phiên bản lộ trình |

Học viên có gói không còn bao gồm khóa học không nhận thông báo của khóa học đó (bài mới, tài liệu, nhắc hạn).

## 7. Push FCM

Mỗi push có phần `notification` (`title`, `body` như trong danh sách) để hệ điều hành tự hiển thị khi app ở nền, và
phần `data` (toàn bộ là chuỗi):

| Khóa `data` | Ví dụ | Ghi chú |
|---|---|---|
| `eventId` | `"812"` | Định danh lần gửi; khác `id` của thông báo trong danh sách |
| `type` | `"ASSIGNMENT_DUE"` | Như mục 5 |
| `route` | `"ASSIGNMENT"` | Chỉ có khi thông báo có `target` |
| `target` | `"{\"route\":\"ASSIGNMENT\",\"courseId\":10,\"assignmentId\":3}"` | `target` dạng chuỗi JSON; parse ra như mục 4 |

- Chạm push khi app ở nền / đã tắt: đọc `route` và `target` trong `data` để điều hướng, rồi tải lại danh sách và badge.
- Nhận push khi app đang mở: tự hiển thị (banner trong app) nếu cần, và tải lại `unread-count`.
- Một push có thể được gửi lại khi mạng lỗi; nếu app tự hiển thị thì bỏ qua `eventId` đã hiện.

## 8. Checklist

- Đăng ký token sau đăng nhập và khi FCM đổi token; gỡ token khi đăng xuất.
- Đọc trường `read` (không phải `isRead`); `page` bắt đầu từ 0.
- Điều hướng theo `target.route`; `null` hoặc `route` / `type` lạ: chỉ hiển thị, không crash.
- Chạm thông báo: đánh dấu đã đọc, điều hướng, cập nhật badge.
- Push: lấy `route` và `target` trong `data`; `target` là chuỗi JSON cần parse.
