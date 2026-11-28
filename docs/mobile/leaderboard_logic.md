# Logic Bảng xếp hạng và Giải đấu (cho app Flutter)

> Tài liệu giải thích **logic** của 3 tính năng xếp hạng. Chi tiết contract từng đợt thay đổi xem thêm:
> `changelog/mobile_changes_2026-11-09_global_leaderboard.md`, `changelog/mobile_changes_2026-11-09_leagues.md`,
> `changelog/mobile_changes_2026-11-27_leaderboard_public.md`.
>
> Base path `/api/v1`, header `Authorization: Bearer <token>`, response bọc trong `ApiResponse<T>` (đọc `data`).

## 0. Tổng quan: có 3 thứ khác nhau

| | BXH lớp học | BXH toàn hệ thống | Giải đấu (League) |
|---|---|---|---|
| Ai được so với ai | Học viên trong **cùng một khóa học** | **Mọi học viên** trong app | Nhóm **~30 người cùng hạng**, chia ngẫu nhiên mỗi tuần |
| Endpoint | `GET /student/courses/{courseId}/leaderboard` | `GET /leaderboards/global`, `GET /leaderboards/me` | `GET /leagues/me` |
| Xếp theo | Bài nộp + điểm (mặc định), hoặc XP, hoặc phút học | XP hoặc phút học | XP trong tuần |
| Kỳ | Tuần học của khóa (`WEEK`) hoặc cả khóa (`COURSE`) | Ngày / tuần / tháng / mọi thời gian | Tuần (thứ Hai → Chủ nhật) |
| Hệ quả | Huy hiệu (Thủ khoa, Á khoa…) | Chỉ để xem hạng | **Lên hạng / xuống hạng** cuối tuần |
| Tắt hiển thị (`visible = false`) có ảnh hưởng | Không | Có (bị ẩn) | Có (không tham gia) |

Hiểu ngắn gọn:
- **BXH lớp học**: thi đua trong lớp, giáo viên cũng xem được.
- **BXH toàn hệ thống**: bảng tổng của cả app, chỉ để xem mình đứng thứ mấy.
- **Giải đấu**: kiểu Duolingo. Mỗi tuần bạn đấu với khoảng 30 người cùng hạng, top lên hạng, cuối bảng xuống hạng. Có 5 hạng: Đồng → Bạc → Vàng → Lam ngọc → Kim cương.

## 1. Dữ liệu dùng chung

- **XP**: cộng khi học viên hoàn thành bài học/bài tập, minigame, luyện phát âm (IPA), luyện nói, ôn từ vựng. Mỗi lần cộng được ghi theo ngày, nên BXH tính được XP theo bất kỳ khoảng ngày nào.
- **Phút học (`STUDY_TIME`)**: tổng thời gian học đo được và thời gian ước tính theo hoạt động trong ngày, đổi ra phút (làm tròn xuống).
- **Múi giờ**: mọi mốc ngày/tuần/tháng tính theo giờ Việt Nam. **Tuần bắt đầu thứ Hai 00:00**, kết thúc Chủ nhật 23:59:59.
- **Hạng bằng nhau** (BXH lớp và BXH toàn hệ thống): dùng kiểu xếp hạng thi đấu `1, 2, 2, 4`. Người bằng điểm cùng `rank`, người tiếp theo nhảy số. Giải đấu thì khác: mỗi người một hạng riêng (xem mục 4).

## 2. BXH lớp học (khóa học)

### 2.1 Gọi API

`GET /student/courses/{courseId}/leaderboard?metric=COURSE_POINTS&period=COURSE&weekId=`

| Param | Mặc định | Giá trị |
|---|---|---|
| `metric` | `COURSE_POINTS` | `COURSE_POINTS`, `XP`, `STUDY_TIME` |
| `period` | `COURSE` | `WEEK` (một tuần học của khóa), `COURSE` (toàn khóa) |
| `weekId` | (không bắt buộc) | Chỉ dùng với `WEEK`. Bỏ trống: lấy tuần đang diễn ra; nếu không có thì lấy tuần đã xuất bản gần nhất |

**Ai xem được**: học viên đang học (`ACTIVE`) trong khóa. Khi khóa đã kết thúc (`ENDED`), học viên cũ vẫn xem lại được. Người khác nhận `403` mã `9008`.

### 2.2 Ai có trong bảng

**Tất cả** học viên đang `ACTIVE` trong khóa, kể cả người chưa làm gì (đứng cuối, điểm 0). Cài đặt `visible` của BXH toàn hệ thống **không** áp dụng ở đây.

### 2.3 Thứ tự xếp hạng theo `metric`

| `metric` | Tiêu chí 1 | Tiêu chí 2 | Tiêu chí 3 | Tiêu chí 4 | Thế nào là cùng hạng |
|---|---|---|---|---|---|
| `COURSE_POINTS` | Số bài đã nộp (nhiều hơn đứng trên) | Điểm trung bình | Phút học | Nộp bài cuối sớm hơn | Bằng nhau cả 4 tiêu chí |
| `XP` | XP trong kỳ | Phút học | | | Bằng XP |
| `STUDY_TIME` | Phút học trong kỳ | XP | | | Bằng phút học |

- **Bài tính vào bảng**: chỉ các bài tập gắn trong tuần học đã xuất bản (kỳ `WEEK`: bài của tuần đó; kỳ `COURSE`: bài của mọi tuần đã xuất bản).
- **Điểm trung bình**: chỉ tính bài **đã có điểm**. Bài đã nộp nhưng chưa chấm vẫn được tính là đã nộp, nhưng không bị coi là 0 điểm.
- **XP và phút học** chỉ tính trong kỳ và **từ ngày vào lớp** (`joinedAt`). Người vào lớp muộn không được cộng phần đã học trước đó.
- **Học viên vào lớp muộn**: chỉ phải làm các bài mở từ ngày vào lớp trở đi. Nếu vào lớp từ thứ Sáu đến Chủ nhật thì tính từ thứ Hai tuần sau. Điều này ảnh hưởng `totalAssignments` và `completionRate` của riêng người đó.

### 2.4 Các trường trong `rankings[]`

| Field | Ý nghĩa |
|---|---|
| `rank` | Hạng (có thể trùng: 1, 2, 2, 4) |
| `studentId`, `displayName`, `avatarUrl` | Thông tin học viên. `email` luôn là `null` với học viên |
| `submittedCount` / `totalAssignments` | Số bài đã nộp / số bài người này phải làm |
| `completionRate` | % hoàn thành (0–100) |
| `averageScore` | Điểm trung bình các bài đã chấm |
| `leaderboardScore` | Điểm TB × tỉ lệ hoàn thành (chỉ để tham khảo, **không** dùng để xếp hạng) |
| `xpEarned`, `studyMinutes` | XP và phút học trong kỳ (luôn có, dù chọn `metric` nào) |
| `isCurrentViewer` | `true` nếu là chính mình: dùng để tô sáng dòng của mình |
| `badge` | Huy hiệu, `null` nếu không có (xem dưới) |

Cấp ngoài: `courseId`, `courseName`, `metric`, `period`, `weekId`, `weekNumber`, `periodStartDate`, `periodEndDate`, `totalActiveStudents`, `totalAssignments`.

### 2.5 Huy hiệu (`badge`)

Mỗi người tối đa 1 huy hiệu, xét theo thứ tự:

1. `THỦ KHOA` (hạng 1), `Á KHOA 1` (hạng 2), `Á KHOA 2` (hạng 3). Chỉ trao khi người đó **có điểm** theo metric đang xem: `COURSE_POINTS` cần ít nhất 1 bài nộp, `XP` cần XP > 0, `STUDY_TIME` cần phút học > 0. Người đồng hạng nhận cùng huy hiệu.
2. `CHĂM CHỈ`: phút học cao nhất lớp (và > 0).
3. `HOÀN THÀNH`: hoàn thành 100% bài.

App hiển thị chuỗi `badge` như backend trả (đã là tiếng Việt).

## 3. BXH toàn hệ thống

### 3.1 Màn BXH: `GET /leaderboards/global`

| Param | Mặc định | Giá trị |
|---|---|---|
| `metric` | `XP` | `XP`, `STUDY_TIME` |
| `period` | `WEEKLY` | `DAILY` (hôm nay), `WEEKLY` (tuần này), `MONTHLY` (tháng này), `ALL_TIME` |
| `limit` | `50` | 1–100: số người trong `top` |
| `around` | `3` | 0–5: số người hiển thị phía trên và phía dưới mình, khi mình nằm ngoài top |

**Ai có trong bảng**: học viên đang hoạt động, chưa xóa tài khoản, đang bật hiển thị (`visible = true`), không bị admin loại khỏi BXH, và **có điểm > 0 trong kỳ**. Người chưa có điểm trong kỳ không xuất hiện.

**Thứ tự**: điểm cao đứng trên. Người bằng điểm cùng `rank`; khi hiển thị, ai đạt mức điểm đó trước đứng trên.

**Response** (`data`):

```json
{
  "metric": "XP", "period": "WEEKLY",
  "periodStart": "2026-11-23", "periodEnd": "2026-11-29",
  "resetsAt": "2026-11-30T00:00:00",
  "totalParticipants": 1240,
  "top":    [ { "rank": 1,  "userId": 7,  "displayName": "Nguyễn Văn An", "avatarUrl": "https://...", "score": 820, "currentViewer": false, "myStudent": false } ],
  "around": [ { "rank": 58, "userId": 31, "displayName": "Trần Thị Bình", "avatarUrl": null,          "score": 140, "currentViewer": true,  "myStudent": false } ],
  "me": { "rank": 58, "score": 140, "gapToNext": 12, "hidden": false }
}
```

Cách vẽ màn hình:
- Vẽ `top` trước. Nếu `around` không rỗng, vẽ một dấu `…` ngăn cách, rồi vẽ `around` (mình và những người quanh mình). Nếu mình nằm trong top thì `around` rỗng.
- `score` là XP hoặc **phút** tùy `metric`.
- `resetsAt`: thời điểm kỳ reset, dùng để đếm ngược ("Còn 2 ngày"). Với `ALL_TIME` thì là `null`.
- `displayName`, `avatarUrl` là thông tin thật của mọi người. `avatarUrl = null` thì hiện chữ cái đầu tên.
- `myStudent` chỉ dùng cho giáo viên; app học viên bỏ qua.

Khối `me`:

| Trạng thái | Hiển thị |
|---|---|
| `me.hidden = true` | Mình đang tắt hiển thị: hiện gợi ý "Bật hiển thị để lên bảng xếp hạng" |
| `me.rank = null` (và `hidden = false`) | Chưa có điểm trong kỳ: "Chưa có hạng, hãy học để lên bảng" |
| `me.rank` có giá trị | "Hạng #58". Nếu `gapToNext` khác `null`: "Còn 12 XP để vượt người phía trên". `gapToNext = null` khi đang hạng 1 |

### 3.2 Widget màn Home: `GET /leaderboards/me`

Trả nhanh hạng **tuần này** của mình, không kèm danh sách:

```json
{
  "visible": true,
  "xpWeekly":        { "rank": 58,   "score": 140, "gapToNext": 12, "hidden": false },
  "studyTimeWeekly": { "rank": null, "score": null, "gapToNext": null, "hidden": false }
}
```

Mỗi khối có cùng ý nghĩa với `me` ở trên. Bấm vào widget thì mở màn BXH toàn hệ thống (`metric=XP`, `period=WEEKLY`).

## 4. Giải đấu (League)

### 4.1 Luật chơi

- **5 hạng**: `BRONZE` (Đồng) → `SILVER` (Bạc) → `GOLD` (Vàng) → `SAPPHIRE` (Lam ngọc) → `DIAMOND` (Kim cương). Người mới bắt đầu ở **Đồng**.
- **Vào giải**: không cần đăng ký. Có XP đầu tiên trong tuần là được xếp vào một **nhóm khoảng 30 người cùng hạng** (chia ngẫu nhiên). Người học liên tục từ tuần trước được xếp nhóm ngay đầu tuần; người bắt đầu giữa tuần được thêm vào nhóm còn trống chỗ của hạng mình.
- **Điểm**: XP kiếm được **trong tuần này**. Nhiều XP hơn đứng trên; bằng XP thì ai đạt trước đứng trên. Mỗi người **một hạng riêng** (1, 2, 3…, không trùng).
- **Chốt tuần** (job chạy 00:05 thứ Hai, giờ VN), xét từng người theo thứ tự:
  1. **Không có XP nào trong tuần** → xuống hạng (ở Đồng thì giữ nguyên).
  2. Nằm trong **vùng lên hạng** và có ít nhất `minXpToPromote` XP → lên hạng.
  3. Nằm trong **vùng xuống hạng** → xuống hạng.
  4. Còn lại → giữ hạng.
- **Kích thước vùng** (mặc định, admin có thể đổi; thay đổi áp dụng từ tuần sau):
  - Vùng lên hạng = `min(10, cỡ nhóm / 3)` người đầu bảng. Kim cương không có vùng lên.
  - Vùng xuống hạng = `min(5, cỡ nhóm / 6)` người cuối bảng. Đồng không có vùng xuống.
  - Phép chia làm tròn xuống, nên nhóm nhỏ có ít suất lên/xuống hơn (nhóm dưới 3 người không ai lên hạng, nhóm dưới 6 người không ai xuống hạng).
  - Ví dụ nhóm 30 người ở hạng Bạc: top 10 lên Vàng (nếu ≥ 10 XP), 5 người cuối xuống Đồng.
- Người **tắt hiển thị** (`visible = false`) không tham gia giải đấu.

### 4.2 `GET /leagues/me`

```json
{
  "hidden": false,
  "participating": true,
  "tier": "SILVER",
  "weekStart": "2026-11-23", "weekEnd": "2026-11-29",
  "resetsAt": "2026-11-30T00:00:00",
  "cohortSize": 30,
  "myRank": 8, "myXp": 310, "myZone": "PROMOTION",
  "promoteSlots": 10, "demoteSlots": 5, "minXpToPromote": 10,
  "standings": [
    { "rank": 1, "userId": 7, "displayName": "Nguyễn Văn An", "avatarUrl": "https://...", "xp": 820, "zone": "PROMOTION", "currentViewer": false }
  ],
  "lastResult": { "weekStart": "2026-11-16", "tier": "BRONZE", "rank": 3, "xp": 540, "outcome": "PROMOTED" }
}
```

Cách xử lý theo trạng thái:

| Trạng thái | Điều kiện | Hiển thị |
|---|---|---|
| Tính năng đang tắt | API trả `404`, mã lỗi `9473` | Ẩn hẳn mục Giải đấu |
| Đang tắt hiển thị | `hidden = true` | Hiện huy hiệu `tier` hiện tại kèm gợi ý bật hiển thị |
| Chưa vào giải tuần này | `hidden = false`, `participating = false` | "Kiếm XP để vào giải đấu" kèm `tier` hiện tại. Có XP rồi gọi lại API là được xếp nhóm ngay |
| Đang thi đấu | `participating = true` | Vẽ `standings` (xem dưới) |

Vẽ `standings`:
- Mỗi dòng có `zone`: `PROMOTION` (xanh), `SAFE` (bình thường), `DEMOTION` (đỏ). Vẽ vạch ngăn giữa các vùng: sau `promoteSlots` dòng đầu và trước `demoteSlots` dòng cuối.
- `zone` là **dự đoán theo thứ hạng hiện tại**, thay đổi liên tục cho đến khi chốt tuần. Lưu ý: người trong top nhưng chưa đủ `minXpToPromote` sẽ có `zone = SAFE`, còn người 0 XP ở hạng trên Đồng sẽ có `zone = DEMOTION` dù đứng ở đâu. Vì vậy **luôn tô màu theo `zone` của từng dòng**, đừng tự tính theo vị trí.
- `currentViewer = true` là dòng của mình. `myRank`, `myXp`, `myZone` là bản tóm tắt của dòng đó.
- `cohortSize` lúc đang thi đấu là số người thực tế trong nhóm.
- `resetsAt`: đếm ngược đến lúc chốt tuần.

`lastResult` (kết quả tuần trước, `null` nếu chưa có tuần nào được chốt): `outcome` là `PROMOTED` / `DEMOTED` / `STAY`. Gợi ý: đầu tuần hiện popup "Bạn đã lên hạng Bạc!" một lần (app tự nhớ đã hiện cho `weekStart` nào).

## 5. Cài đặt và thông báo

### 5.1 `PATCH /users/me/leaderboard-settings`

Body (mỗi field tùy chọn, bỏ trống = giữ nguyên): `{ "visible": false, "notificationsEnabled": true }`

| Cài đặt | Khi tắt |
|---|---|
| `visible` | Không xuất hiện trên BXH toàn hệ thống, không tham gia giải đấu, không nhận thông báo xếp hạng. **Vẫn** có trong BXH lớp học |
| `notificationsEnabled` | Vẫn xuất hiện trên BXH, chỉ không nhận thông báo xếp hạng và kết quả giải đấu |

### 5.2 Các loại thông báo (đi qua kênh thông báo in-app và push hiện có)

| `type` | Khi nào | `target.route` → mở màn |
|---|---|---|
| `LEADERBOARD_GLOBAL` | 19:30 hằng ngày, khi có thay đổi đáng báo | `LEADERBOARD_GLOBAL` → BXH toàn hệ thống, `XP`, `WEEKLY` |
| `LEADERBOARD_COURSE` | 19:30 hằng ngày; học nhiều khóa chỉ nhận 1 thông báo | `LEADERBOARD_COURSE` (kèm `courseId`) → BXH khóa đó, kỳ `COURSE` |
| `LEAGUE_RESULT` | Sáng thứ Hai, sau khi chốt tuần | `LEAGUE` → màn Giải đấu |

Loại `type` app không nhận ra thì hiển thị như thông báo thường, đừng bỏ qua.

## 6. Gợi ý bố cục trong app

Gợi ý gộp thành một màn "Bảng xếp hạng" có 2 tab:

1. **Giải đấu** (mặc định): `GET /leagues/me`. Nếu nhận lỗi `9473` thì ẩn tab này.
2. **Toàn hệ thống**: `GET /leaderboards/global`, có bộ chọn `metric` (XP / Thời gian học) và `period` (Hôm nay / Tuần / Tháng / Tất cả).

**BXH lớp học** nằm trong màn chi tiết khóa học (`GET /student/courses/{courseId}/leaderboard`), có bộ chọn kỳ (Tuần này / Toàn khóa) và metric. Màn Home dùng `GET /leaderboards/me` cho widget hạng tuần.

## 7. Mã lỗi liên quan

| HTTP | Mã | Khi nào |
|---|---|---|
| 404 | `9473` | Giải đấu chưa bật: ẩn mục Giải đấu |
| 404 | `9001` | Khóa học không tồn tại |
| 403 | `9008` | Không phải học viên của khóa (hoặc khóa chưa kết thúc mà mình không còn học) |
| 400 | | `metric` / `period` sai giá trị |
