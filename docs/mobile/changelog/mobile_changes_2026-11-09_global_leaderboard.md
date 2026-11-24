# Thay đổi API cho Mobile — Bảng xếp hạng toàn hệ thống (09/11/2026)

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Mọi response bọc trong `ApiResponse<T>`.
> Tất cả mốc "hôm nay / tuần / tháng" tính theo giờ Việt Nam (Asia/Ho_Chi_Minh). Tuần bắt đầu từ thứ Hai.

## 1. Thay đổi hành vi BXH khóa học (không đổi contract)

`GET /student/courses/{courseId}/leaderboard` và `GET /courses/{courseId}/leaderboard`:
- `studyMinutes` giờ chỉ tính trong kỳ được chọn (tuần hoặc toàn khóa). Trước đây cộng dồn toàn bộ thời gian từ khi đăng ký app.
- `email` chỉ trả cho giáo viên và admin của khóa; học viên nhận `null`. App không được hiển thị email bạn học.
- Học viên đồng thành tích có cùng `rank` (1, 2, 2, 4) và cùng huy hiệu.

### 1.1 Tham số `metric` cho BXH khóa học (mới)

Cả hai endpoint BXH khóa học nhận thêm `metric` (mặc định `COURSE_POINTS`, nên app hiện tại không đổi hành vi):

| `metric` | Xếp theo | Ghi chú |
|---|---|---|
| `COURSE_POINTS` | Số bài nộp → điểm TB → phút học → nộp sớm hơn | Như cũ |
| `XP` | XP kiếm được trong kỳ | Bằng XP thì cùng hạng; phụ: phút học |
| `STUDY_TIME` | Phút học trong kỳ | Bằng phút thì cùng hạng; phụ: XP |

- Response có thêm `metric` ở cấp ngoài và `xpEarned` trong mỗi `rankings[]`. `studyMinutes` luôn có.
- XP và phút học chỉ tính từ ngày học viên vào lớp (`joinedAt`) và nằm trong kỳ `WEEK` hoặc `COURSE`. Học viên vào muộn không được cộng phần học trước khi vào lớp.
- Với `XP` và `STUDY_TIME`, mọi học viên đang học trong lớp đều có hạng, nhưng chỉ người có điểm > 0 mới nhận huy hiệu `THỦ KHOA`, `Á KHOA 1`, `Á KHOA 2`.

## 2. Endpoint mới (`ROLE_STUDENT`)

### 2.1 `GET /leaderboards/global`

| Param | Mặc định | Giá trị |
|---|---|---|
| `metric` | `XP` | `XP`, `STUDY_TIME` (đơn vị phút) |
| `period` | `WEEKLY` | `DAILY`, `WEEKLY`, `MONTHLY`, `ALL_TIME` |
| `limit` | `50` | 1–100 |
| `around` | `3` | 0–5, số người hiển thị quanh vị trí của mình |

```json
{
  "metric": "XP", "period": "WEEKLY",
  "periodStart": "2026-11-09", "periodEnd": "2026-11-15",
  "resetsAt": "2026-11-16T00:00:00",
  "totalParticipants": 1240,
  "top": [
    { "rank": 1, "userId": 7, "displayName": "N. V. An", "avatarUrl": null, "score": 820, "currentViewer": false, "myStudent": false }
  ],
  "around": [
    { "rank": 58, "userId": 31, "displayName": "Tran Thi Binh", "avatarUrl": "https://...", "score": 140, "currentViewer": true, "myStudent": false }
  ],
  "me": { "rank": 58, "score": 140, "gapToNext": 12, "hidden": false }
}
```

Quy ước hiển thị:
- `top` là top `limit`. `around` chỉ chứa những người nằm ngoài `top`; nếu `me.rank` nằm trong top thì `around` rỗng.
- Tên người khác bị rút gọn (`N. V. An`) và `avatarUrl = null`. Tên của chính mình hiện đầy đủ.
- `me.rank = null`: chưa có điểm trong kỳ, hiển thị "Chưa có hạng".
- `me.hidden = true`: người dùng đã tắt hiển thị, không xuất hiện trên BXH; hiển thị gợi ý bật lại.
- `me.gapToNext`: số điểm cần thêm để vượt người ngay trên; `null` khi đang hạng 1.
- `resetsAt = null` với `ALL_TIME`.
- Người bằng điểm cùng `rank`; thứ tự hiển thị ưu tiên người đạt điểm đó trước.

### 2.2 `GET /leaderboards/me`

Tóm tắt cho widget màn Home: `{ visible, xpWeekly: {rank, score, gapToNext, hidden}, studyTimeWeekly: {...} }`.

### 2.3 `PATCH /users/me/leaderboard-settings`

Body (mỗi trường tùy chọn, bỏ trống = giữ nguyên): `{ "visible": false, "notificationsEnabled": true }` → `{ "visible": false, "notificationsEnabled": true }`.
- `visible = false`: không còn xuất hiện trên BXH toàn hệ thống và không nhận thông báo xếp hạng.
- `notificationsEnabled = false`: vẫn xuất hiện trên BXH nhưng không nhận thông báo xếp hạng hằng ngày. Nên có công tắc này trong màn Cài đặt thông báo.

## 2b. Thông báo xếp hạng hằng ngày (19:30 giờ VN)

Hai loại thông báo mới, đi qua kênh thông báo hiện có (in-app và push). Mỗi học viên tối đa 1 thông báo mỗi loại mỗi ngày và chỉ nhận khi có điều đáng báo:

| `type` | `target.route` | Khi bấm mở |
|---|---|---|
| `LEADERBOARD_GLOBAL` | `LEADERBOARD_GLOBAL` | Màn BXH toàn hệ thống, metric `XP`, kỳ `WEEKLY` |
| `LEADERBOARD_COURSE` | `LEADERBOARD_COURSE` (kèm `courseId`) | BXH của khóa đó, kỳ `COURSE` |

- `type` mới phải được app nhận diện; loại không biết nên hiển thị như thông báo thường thay vì bỏ qua.
- Nội dung theo `locale` của người dùng (`vi` hoặc `en`) và không chứa tên người khác.
- Học viên học nhiều khóa chỉ nhận một thông báo khóa học, chọn khóa có tin quan trọng nhất.

## 3. Lưu ý dữ liệu

XP theo ngày chỉ được ghi từ ngày triển khai bản này; BXH tuần/tháng trước thời điểm đó sẽ trống. Giáo viên và admin gọi `GET /leaderboards/global` ở chế độ chỉ đọc (`me = null`).
