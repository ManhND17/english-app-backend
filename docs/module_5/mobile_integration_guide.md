# Module 5 – Hướng dẫn tích hợp cho Mobile (Flutter)

Cập nhật: 2026-10-09 · Thay thế [today_plan_flutter_contract.md](today_plan_flutter_contract.md) (định dạng Today Plan
không đổi, tài liệu này bổ sung các API mới và luồng gọi).

## 1. Có gì mới so với bản trước

| Thay đổi | Mobile cần làm |
|---|---|
| **API mới** `GET /api/v1/learner/study-time` | Hiển thị số phút học hôm nay / biểu đồ 7 ngày |
| **API mới** `GET /api/v1/onboarding/roadmap/history` và `/history/{version}` | Màn hình "Lộ trình cũ" sau khi làm lại placement |
| Today Plan: tối đa 2 bài tập quá hạn mỗi ngày | Không cần làm gì; danh sách ngắn hơn |
| Today Plan trả nhanh hơn khi không có thay đổi | Không cần làm gì; vẫn gọi lại như trước |
| Điểm năng lực, thời gian học cập nhật sau mỗi hoạt động học | Gọi lại Profile / Study time khi quay về màn hình chính |
| Định dạng JSON của Today Plan, Profile, Roadmap progress | **Không đổi** |

## 2. Quy ước chung

- Base path: `/api/v1`. Mọi API trong tài liệu cần access token của tài khoản **STUDENT**
  (`Authorization: Bearer <token>`). Học viên được xác định từ token — **không** gửi `studentId`.
- Thời gian theo giờ Việt Nam (`Asia/Ho_Chi_Minh`), định dạng `yyyy-MM-ddTHH:mm:ss`, không có múi giờ trong chuỗi.
- Phản hồi thành công:

  ```json
  { "success": true, "message": null, "data": { ... }, "timestamp": "2026-10-09T08:00:00" }
  ```

- Phản hồi lỗi:

  ```json
  { "timestamp": "2026-10-09T08:00:00", "status": 400, "error": "Bad Request",
    "code": 4001, "message": "Dữ liệu không hợp lệ", "path": "/api/v1/learner/study-time" }
  ```

  Dùng `code` để xử lý theo từng loại lỗi; `message` là tiếng Việt, có thể hiển thị trực tiếp.
- Các API Module 5 trả `Cache-Control: no-store`: không cache phía HTTP, nhưng app **nên giữ bản gần nhất** để hiển thị
  khi mất mạng.
- **Mobile không tự tính** điểm, tiến độ, thứ tự đề xuất hay trạng thái hoàn thành — chỉ hiển thị dữ liệu backend trả.

## 3. Danh sách API

| API | Dùng cho |
|---|---|
| `GET /recommendations/today?budgetMinutes=` | Kế hoạch học hôm nay (Today Plan) |
| `GET /learner/profile` | Hồ sơ năng lực: CEFR, điểm từng kỹ năng |
| `GET /learner/study-time?days=` | Thời gian học hôm nay và N ngày gần nhất |
| `GET /onboarding/roadmap/progress` | Tiến độ roadmap hiện tại |
| `GET /onboarding/roadmap/history` | Danh sách các roadmap (hiện tại + cũ) |
| `GET /onboarding/roadmap/history/{version}` | Chi tiết một roadmap và tiến độ của nó |

---

## 4. Today Plan

```http
GET /api/v1/recommendations/today?budgetMinutes=20
```

- `budgetMinutes` (tuỳ chọn): số phút học viên muốn học hôm nay, **5–120**. Ngoài khoảng → lỗi `400` (code `4001`).
  Không gửi → dùng `dailyStudyMinutes` của Goal survey, nếu không có thì 15.

```json
{
  "date": "2026-10-09",
  "timezone": "Asia/Ho_Chi_Minh",
  "revision": 2,
  "generatedAt": "2026-10-09T08:10:00",
  "expiresAt": "2026-10-10T00:00:00",
  "profileVersion": 17,
  "rulesVersion": "2026-10-09.2",
  "budgetMinutes": 20,
  "estimatedMinutes": 18,
  "completedMinutes": 5,
  "progressPercent": 27.78,
  "isCompleted": false,
  "nextRecommendationId": "9f2c…(64 ký tự)",
  "emptyReason": null,
  "activities": [
    {
      "recommendationId": "9f2c…(64 ký tự)",
      "type": "PRONUNCIATION",
      "title": null,
      "skill": "PRONUNCIATION",
      "estimatedMinutes": 3,
      "target": { "phonemeId": 17 },
      "navigation": { "route": "IPA_PHONEME", "phonemeId": 17 },
      "reasonCode": "WEAK_PHONEME",
      "reasonParams": { "phonemeId": 17, "avgScore": 48 },
      "priority": null,
      "status": "IN_PROGRESS",
      "completedUnits": 1,
      "totalUnits": 3,
      "progressPercent": 33.33,
      "isCompleted": false,
      "completedAt": null
    }
  ]
}
```

### 4.1. Cách hiển thị

- Hiển thị `activities` **đúng thứ tự trả về**, không tự sắp xếp lại.
- Dùng `recommendationId` làm key của item trong list (ổn định trong ngày).
- `status`: `TODO` (chưa làm) · `IN_PROGRESS` (đang làm, xem `completedUnits/totalUnits`) · `COMPLETED`.
- `priority`: `P0` = bài tập **quá hạn**, `P1` = bài tập **hết hạn trong 24 giờ**, `null` = hoạt động thường. Nên làm
  nổi bật P0/P1. Chỉ P0/P1 được phép làm tổng `estimatedMinutes` vượt `budgetMinutes`.
- Trạng thái đặc biệt:

  | Điều kiện | Hiển thị |
  |---|---|
  | `activities = []`, `emptyReason = "NO_ELIGIBLE_ACTIVITIES"` | "Hôm nay chưa có hoạt động phù hợp" — **không** phải chúc mừng hoàn thành |
  | `activities` có phần tử và `isCompleted = true` | Đã hoàn thành kế hoạch hôm nay |
  | `nextRecommendationId` | Hoạt động nên làm tiếp (nút "Tiếp tục"); `null` khi đã xong hết |

### 4.2. Điều hướng khi bấm vào hoạt động

Mở màn hình theo `navigation.route`; tham số lấy trong `navigation`:

| `type` | `navigation.route` | Tham số |
|---|---|---|
| `VOCABULARY_REVIEW` | `VOCABULARY_REVIEW` | `mode` (`DUE`) |
| `ROADMAP_MODULE` | `ROADMAP_MODULE` | `moduleKey`, `moduleType`, `topicId` (nếu có) |
| `PRONUNCIATION` | `IPA_PHONEME` | `phonemeId` |
| `SPEAKING` | `SPEAKING_SESSION` | `scenarioId` |
| `ASSIGNMENT` | `ASSIGNMENT` | `courseId`, `assignmentId` |
| `VOCABULARY_TOPIC` | `VOCABULARY_TOPIC` | `topicId` |

Gặp `route` chưa biết (bản app cũ, backend thêm loại mới) → ẩn nút mở hoặc hiển thị "Cập nhật ứng dụng", không crash.

### 4.3. Lý do đề xuất (`reasonCode`)

Mobile tự dịch theo mã; có thể chèn `reasonParams`. Gợi ý câu tiếng Việt:

| `reasonCode` | `reasonParams` | Câu gợi ý |
|---|---|---|
| `SRS_DUE` | `dueCount` | "Có {dueCount} từ đến hạn ôn" |
| `ROADMAP_NEXT` | `week` | "Bài tiếp theo của lộ trình tuần {week}" |
| `WEAK_PHONEME` | `phonemeId`, `avgScore` | "Âm này bạn đang đạt {avgScore} điểm" |
| `WEAK_SKILL` | `skill` | "Kỹ năng cần luyện thêm" |
| `GOAL_FOCUS` | `skill` | "Đúng mục tiêu bạn đã chọn" |
| `ASSIGNMENT_OVERDUE` | `daysOverdue` | "Bài tập đã quá hạn {daysOverdue} ngày" |
| `ASSIGNMENT_DUE` | `hoursRemaining` | "Bài tập còn {hoursRemaining} giờ" |
| `CLASS_SYLLABUS` | `courseId` | "Theo lịch học của lớp" |
| `KEEP_STREAK` | `streak` | "Học một chút để giữ chuỗi {streak} ngày" |

Mã chưa biết → hiển thị câu chung "Gợi ý cho bạn".

### 4.4. Hoàn thành hoạt động

- **Không có API "đánh dấu hoàn thành".** Học viên làm bài ở màn hình gốc (ôn từ, mini-game, phát âm, speaking, nộp bài
  tập); backend tự nhận ra khi gọi lại Today Plan.
- Khi quay lại từ màn hình hoạt động → **gọi lại Today Plan**. Kết quả đã phản ánh việc vừa làm.
- Mục đã `IN_PROGRESS`/`COMPLETED` luôn giữ lại trong ngày; `revision` tăng khi danh sách việc chưa làm thay đổi.

---

## 5. Hồ sơ năng lực

```http
GET /api/v1/learner/profile
```

```json
{
  "cefr": "A2",
  "cefrSource": "PLACEMENT",
  "cefrAssessedAt": "2026-10-01T10:15:00",
  "overallMastery": 58.40,
  "profileVersion": 17,
  "totalActivities": 42,
  "skills": [
    { "skill": "VOCABULARY", "cefrLevel": "A2", "source": "PRACTICE", "mastery": 71.20, "recentScore": 75.00,
      "confidence": 0.820, "trend": "UP", "evidenceCount": 30, "lastPracticedAt": "2026-10-09T07:40:00" },
    { "skill": "READING", "cefrLevel": "A2", "source": "PLACEMENT", "mastery": 55.00, "recentScore": 55.00,
      "confidence": 0.300, "trend": "STABLE", "evidenceCount": 0, "lastPracticedAt": null }
  ]
}
```

| Trường | Cách hiển thị |
|---|---|
| `cefr` | Trình độ hiện tại, lấy từ placement gần nhất (không tự đổi theo điểm) |
| `mastery` | Điểm kỹ năng 0–100 |
| `source = PLACEMENT` | Gắn nhãn **"Theo placement"** (chưa có bài luyện; Reading/Listening/Grammar luôn ở trạng thái này) |
| `source = PRACTICE` | Điểm đã cập nhật từ bài luyện |
| `trend` | `UP` ↑, `DOWN` ↓, `STABLE` → |
| `confidence` | 0–1; có thể làm mờ điểm khi < 0,3 ("chưa đủ dữ liệu") |
| Kỹ năng `SPEAKING` | **Không có trong `skills`** cho tới phiên nói đầu tiên → hiển thị "Chưa có dữ liệu" |

Lỗi: học viên chưa làm placement → `409`, code `5017`. Chuyển học viên tới màn hình placement.

---

## 6. Thời gian học

```http
GET /api/v1/learner/study-time?days=7
```

- `days` (tuỳ chọn): 1–30, mặc định 7. Ngoài khoảng → `400`, code `4001`.

```json
{
  "timezone": "Asia/Ho_Chi_Minh",
  "today": { "date": "2026-10-09", "measuredMinutes": 18, "estimatedMinutes": 6, "totalMinutes": 24, "activityCount": 5 },
  "days": [
    { "date": "2026-10-03", "measuredMinutes": 0, "estimatedMinutes": 0, "totalMinutes": 0, "activityCount": 0 },
    { "date": "2026-10-09", "measuredMinutes": 18, "estimatedMinutes": 6, "totalMinutes": 24, "activityCount": 5 }
  ]
}
```

- `days` sắp **cũ → mới**, luôn đủ `days` phần tử (ngày không học = 0), ngày cuối là hôm nay — vẽ biểu đồ trực tiếp.
- Hiển thị `totalMinutes`. `measuredMinutes` (đo thật: mini-game, speaking) và `estimatedMinutes` (ước tính: ôn từ,
  phát âm) chỉ dùng nếu muốn tách chi tiết.
- Số phút làm tròn xuống; hoạt động rất ngắn có thể chưa làm tăng phút.

---

## 7. Roadmap

### 7.1. Tiến độ roadmap hiện tại

```http
GET /api/v1/onboarding/roadmap/progress
```

Không đổi so với trước: `roadmapVersion`, `currentWeek`, `currentModuleKey`, `completedWeeks/totalWeeks`,
`completedModules/totalModules`, `percentCompleted`, `milestones` (tuần → module, có `status`, `isAccessible`,
`unlockCondition`). Tuần N chỉ mở khi tuần N−1 xong.

### 7.2. Lịch sử roadmap (mới)

```http
GET /api/v1/onboarding/roadmap/history
```

```json
[
  { "version": 2, "cefrLevel": "B1", "generatedAt": "2026-10-09T09:00:00", "supersededAt": null, "current": true,
    "completedModules": 0, "totalModules": 12, "progressPercent": 0.00 },
  { "version": 1, "cefrLevel": "A2", "generatedAt": "2026-10-01T10:20:00", "supersededAt": "2026-10-09T08:55:00",
    "current": false, "completedModules": 5, "totalModules": 12, "progressPercent": 41.67 }
]
```

- Sắp **mới → cũ**. `current = true` là roadmap đang dùng; các bản khác là roadmap cũ trước khi làm lại placement.
- Học viên chưa có roadmap → danh sách rỗng `[]`.

```http
GET /api/v1/onboarding/roadmap/history/{version}
```

```json
{
  "summary": { "version": 1, "cefrLevel": "A2", "current": false, "completedModules": 5, "totalModules": 12,
               "progressPercent": 41.67, "generatedAt": "2026-10-01T10:20:00", "supersededAt": "2026-10-09T08:55:00" },
  "roadmap": { "totalWeeks": 4, "milestones": [ … giống GET /onboarding/roadmap … ] },
  "modules": [
    { "weekNumber": 1, "moduleKey": "VOCABULARY:12", "moduleType": "VOCABULARY",
      "doneCount": 10, "totalCount": 10, "status": "COMPLETED" }
  ]
}
```

- Roadmap cũ **chỉ để xem**: không mở bài học từ đây, không cập nhật tiến độ.
- `version` không tồn tại → `404`, code `5014`.

---

## 8. Khi nào gọi API nào

| Thời điểm | Gọi |
|---|---|
| Mở app / vào màn hình chính | Today Plan, Profile, Study time (`days=7`) — gọi song song |
| Quay lại từ màn hình học (ôn từ, mini-game, phát âm, speaking, nộp bài) | Today Plan; Profile và Study time khi màn hình chính hiện lại |
| Kéo để làm mới | Cả 3 API trên |
| Hoàn thành / làm lại placement | Roadmap progress, Today Plan, Profile; khi roadmap mới sẵn sàng (theo `/onboarding/roadmap/status`) mới gọi lại Today Plan |
| Mở màn hình lộ trình | Roadmap progress; nút "Lộ trình cũ" → Roadmap history |

Lưu ý:

- **Không polling** liên tục. Gọi lại theo các thời điểm trên là đủ.
- Today Plan phản ánh hoạt động vừa làm **ngay**. Điểm năng lực và thời gian học được cập nhật bằng xử lý nền, có thể trễ
  **vài giây**: nếu vừa học xong mà số chưa đổi, lần mở màn hình tiếp theo sẽ đúng — không cần gọi lặp.
- Một API lỗi thì chỉ thử lại / giữ dữ liệu cũ cho phần đó, không chặn cả màn hình.

## 9. Xử lý lỗi

| HTTP | `code` | Gặp ở | Xử lý |
|---|---|---|---|
| 401 | 1003 / 1007 | Mọi API | Làm mới token hoặc đăng nhập lại |
| 403 | 1005 | Mọi API | Tài khoản không phải học viên |
| 400 | 4001 | `budgetMinutes` ngoài 5–120, `days` ngoài 1–30 | Lỗi của app — kiểm tra tham số gửi lên |
| 404 | 5014 | Today Plan, roadmap progress, roadmap history detail | Chưa có roadmap → dẫn tới placement / đợi tạo roadmap |
| 409 | 5017 | Profile, Today Plan | Chưa làm placement → dẫn tới placement |
| 409 | 5018 | Roadmap | Roadmap đang được tạo → hiển thị "Đang tạo lộ trình", thử lại sau |
| 5xx | — | Mọi API | Giữ dữ liệu cũ, cho phép thử lại |

## 10. Checklist cho nhóm mobile

- [ ] Gọi `study-time` và hiển thị phút học hôm nay + biểu đồ 7 ngày.
- [ ] Màn hình lịch sử roadmap (danh sách + chi tiết chỉ đọc).
- [ ] Profile: nhãn "Theo placement", trạng thái "Chưa có dữ liệu" cho Speaking.
- [ ] Today Plan: làm nổi bật P0/P1, xử lý 2 trạng thái rỗng/hoàn thành, route lạ không crash.
- [ ] Bảng dịch `reasonCode` (mục 4.3) có câu dự phòng cho mã lạ.
- [ ] Gọi lại các API theo bảng mục 8; không polling.
- [ ] Xử lý lỗi theo bảng mục 9.
- [ ] Bỏ dần Daily Mission cũ: Today Plan thay thế (Daily Mission vẫn chạy cho bản app cũ).

## 11. Còn cần chốt

- `budgetMinutes` ngoài 5–120: backend đang **trả lỗi 400**. Nếu mobile muốn backend tự chỉnh về khoảng hợp lệ, báo
  nhóm backend.
