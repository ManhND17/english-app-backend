# Thay đổi API cho Mobile — Lộ trình tuần của học viên & join-live (10/11/2026)

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Response bọc trong `ApiResponse<T>`.

## Tóm tắt
| Loại | Endpoint | Ghi chú |
|---|---|---|
| MỚI | `GET /student/courses/{courseId}/weeks` | Lộ trình các tuần **đã xuất bản** kèm hoạt động, student-safe |
| ĐÍNH CHÍNH | `GET /courses/{courseId}/weeks`, `/weeks/details`, `/weeks/{weekId}` | **Chỉ TEACHER/ADMIN**, học viên nhận 403. Tài liệu cũ ghi sai, mobile **không** dùng các route này |
| THÊM FIELD | `CourseWeekActivityResponse` | `hasAssignment`, `effectiveDeadlineAt` (nullable, additive) |
| HÀNH VI | `POST /student/courses/{courseId}/activities/{activityId}/join-live` | Idempotent kể cả khi gọi song song |
| ĐÍNH CHÍNH ENUM | tài liệu 07–08/11 | `WEEKLY`→`WEEK`, `PENDING`(gia hạn)→`REQUESTED`, `ATTENDED`→`ON_TIME` |

## 1. `GET /student/courses/{courseId}/weeks`
Role `STUDENT`. Trả toàn bộ lộ trình (kèm hoạt động) trong **một request**, không cần gọi từng tuần.

**Quy tắc**
- Chỉ tuần `PUBLISHED`; tuần nháp không bao giờ xuất hiện. Khóa chỉ có tuần nháp trả `[]`.
- `liveMeetingUrl` **luôn `null`**. Link phòng học chỉ nhận qua `join-live` (đúng cửa sổ thời gian, đúng quyền).
- Quyền: học viên `ACTIVE` của khóa (khóa đã `ENDED` thì học viên từng `ACTIVE` vẫn đọc được). Lỗi: `9007` chưa từng là học viên của khóa, `9008` khóa đã kết thúc mà bạn không còn ở trạng thái ACTIVE hoặc khóa ngừng hoạt động, `9013` gói không đủ (khóa đang chạy), `9001` không có khóa.

**Response** (`data` là mảng, sắp theo `week.weekNumber`; ví dụ rút gọn)
```json
[
  {
    "week": { "id": 45, "classId": 15, "weekNumber": 2, "title": "Environmental Challenges", "goal": "...", "status": "PUBLISHED", "startDate": "2026-11-10", "activityCount": 2 },
    "activities": [
      {
        "id": 121, "weekId": 45, "dayOfWeek": 2, "activityType": "VOCABULARY", "title": "Vocabulary: Climate Change",
        "note": "Ôn tập từ vựng", "refId": 88,
        "assignmentId": 340, "hasAssignment": true, "effectiveDeadlineAt": "2026-11-16T23:59:59",
        "liveMeetingUrl": null
      },
      {
        "id": 123, "weekId": 45, "dayOfWeek": 6, "activityType": "LIVE_SESSION", "title": "Live Workshop",
        "assignmentId": null, "hasAssignment": false, "effectiveDeadlineAt": null,
        "liveMeetingUrl": null, "exactStartsAt": "2026-11-15T19:30:00", "exactEndsAt": "2026-11-15T21:00:00", "liveStatus": "SCHEDULED"
      }
    ]
  }
]
```

**Cách đọc từng field**
| Field | Ý nghĩa |
|---|---|
| `hasAssignment` | Hoạt động có bài tập bắt buộc nộp. `false` = tự học, **không hiện nút nộp** |
| `assignmentId` | Có giá trị chỉ khi bài đã mở. `hasAssignment=true` mà `assignmentId=null` = bài chưa mở, hiện "Sắp mở", chưa cho nộp |
| `effectiveDeadlineAt` | Hạn áp dụng cho **chính học viên**: gia hạn cá nhân đã `APPROVED` thì dùng hạn đó, ngược lại là hạn của bài. Chỉ hiển thị, **không tự tính lại** ở Flutter. `null` khi không có bài hoặc bài chưa mở |
| `exactStartsAt`, `exactEndsAt` | Giờ buổi live, múi giờ Việt Nam (UTC+7), **không có offset trong chuỗi**. `liveStartsAt` (giờ trong ngày) chỉ để hiển thị lịch tuần |
| `liveStatus` | `SCHEDULED` / `LIVE_NOW` (từ 15 phút trước giờ bắt đầu đến khi kết thúc) / `COMPLETED` / `CANCELLED` |

Bài của tuần học trước thời điểm học viên vào khóa vẫn có `assignmentId`; việc có tính trễ hay không do backend quyết khi nộp (không phạt trễ cho bài trước ngày vào, ân hạn 7 ngày cho người vào Thứ 6–CN).

Các field khác của hoạt động (`vocabularyIds`, `grammarPointId`, `materialIds`, `liveRecordingUrl`, ...) giữ nguyên như trước. `userAttended` được điền cho hoạt động `LIVE_SESSION` (`true` nếu đã vào học đúng giờ hoặc trễ, `false` nếu chưa); các loại hoạt động khác để `null`. `attendanceCount` luôn `null` ở API học viên.

## 2. `POST .../join-live` — idempotent
- Bấm nhiều lần, refresh hoặc retry song song đều trả **cùng một kết quả**: cùng `attendanceStatus`, `joinedAt` của lần đầu và `studyMinutes`. Không tạo thêm điểm danh, không cộng thêm phút học.
- `studyMinutes` là **tổng số phút backend ghi nhận cho buổi này** (bằng thời lượng buổi, mặc định 60), **không phải** phút cộng thêm của lần gọi. Mobile **không tự cộng**.
- `attendanceStatus`: `ON_TIME` (vào trước giờ bắt đầu + 15 phút) hoặc `LATE`. (`ABSENT`/`EXCUSED` chỉ giáo viên đặt.)
- Chỉ cấp link khi tuần đã xuất bản, buổi chưa bị hủy, khóa đang hoạt động và gói còn hiệu lực (`9013`). Buổi thuộc tuần nháp hoặc đã hủy trả `9424`.
- Lỗi: `9423` chưa đến 15 phút trước giờ học, `9422` buổi đã kết thúc, `9424` không tìm thấy buổi, `9408` khóa không phải Pro Max, `9410` khóa đã kết thúc, `9008` không phải học viên đang học của khóa.

## Hành động cần làm phía mobile
- [ ] Đổi màn chi tiết khóa sang `GET /student/courses/{courseId}/weeks`; bỏ các route `/courses/{courseId}/weeks*`.
- [ ] Nút nộp bài chỉ hiện khi `assignmentId != null`; dùng `effectiveDeadlineAt` để hiển thị hạn.
- [ ] Không đọc `liveMeetingUrl` từ API tuần; mở phòng học bằng `meetingUrl` của `join-live`.
- [ ] Sửa enum: review `WEEK`, gia hạn `REQUESTED`/`APPROVED`/`REJECTED`, điểm danh `ON_TIME`/`LATE`/`ABSENT`/`EXCUSED`.

## 3. Thay đổi hành vi khác (cùng ngày)
- **`GET /student/assignments` (danh sách bài tập chéo khóa):** khóa đã `ENDED` luôn có mặt dù gói của học viên đã hết hạn (cựu học viên được xem lại bài tập và điểm). Khóa đang chạy mà gói không đủ vẫn bị ẩn như cũ.
- **Bảng xếp hạng khóa (`GET /student/courses/{courseId}/leaderboard`):** `averageScore` chỉ tính các bài **đã có điểm**; bài đã nộp nhưng chưa chấm vẫn tính vào `submittedCount` và `completionRate` nhưng không còn bị coi là 0 điểm. Với `period=WEEK`, học viên chỉ xếp hạng được tuần đã xuất bản: `weekId` là tuần nháp hoặc không tồn tại sẽ chuyển về tuần hiện tại (hoặc tuần xuất bản gần nhất); `weekId` trong response là `null` chỉ khi khóa chưa có tuần nào xuất bản. Học viên vào muộn chỉ bị tính các bài mở sau ngày vào (bài trước đó là ôn tập).
- **Cờ trễ khi nộp bài** không đổi về quy tắc (bài mở trước ngày học viên vào khóa là ôn tập, không phạt trễ; vào Thứ 6 đến Chủ nhật có 7 ngày ân hạn), nhưng nay dùng chung một hàm với phần hiển thị hạn nộp.
- **Hết gói không làm cựu học viên mất quyền xem lại:** job hết hạn gói hằng đêm không còn đưa học viên của khóa đã `ENDED` ra khỏi khóa (trước đây họ bị chuyển `INACTIVE` và mất toàn bộ quyền đọc).
- **`GET /student/assignments`:** các bài sắp phải làm và bài quá hạn không còn lẫn bài của khóa đã kết thúc (chỉ danh sách "Tất cả", "Đã nộp", "Đã chấm" mới có khóa đã kết thúc).
