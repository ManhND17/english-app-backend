# Module 5 – Hướng dẫn tích hợp cho Mobile (Flutter)

Cập nhật: 2026-10-15 · Thay thế [today_plan_flutter_contract.md](today_plan_flutter_contract.md) (định dạng Today Plan
không đổi, tài liệu này bổ sung các API mới và luồng gọi).

## 1. Có gì mới so với bản trước

| Thay đổi | Mobile cần làm |
|---|---|
| **API mới** `GET /api/v1/learner/study-time` | Hiển thị số phút học hôm nay / biểu đồ 7 ngày |
| **API mới** `GET /api/v1/onboarding/roadmap/history` và `/history/{version}` | Màn hình "Lộ trình cũ" sau khi làm lại placement |
| **API mới (12/10)** `GET /api/v1/learner/progress/summary` và `/learner/progress/history` | Màn hình "Tiến bộ": tóm tắt và biểu đồ 7/30/90 ngày (mục 6.5) |
| **API mới (15/10)** `GET /api/v1/learner/milestones` | Thành tích đã đạt và tiến độ tới các mốc tiếp theo (mục 6.6) |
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
| `GET /learner/progress/summary` | Tóm tắt tiến bộ: hôm nay, streak, kỹ năng cần tập trung, thay đổi 7 ngày |
| `GET /learner/progress/history?range=` | Tiến bộ từng ngày để vẽ biểu đồ |
| `GET /learner/milestones` | Mốc đã đạt và mốc sắp tới |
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
- `ROADMAP_MODULE` là **bài của ngày hiện tại trong chặng** (mục 7.1), mỗi học phần có bài hôm đó một mục:
  `totalUnits` = số từ/âm/kịch bản/bài của ngày, `completedUnits` = số trong đó đã làm (tính cả khi làm ở màn Lộ trình).
  Ngày chưa xong thì hôm sau vẫn là ngày đó, chỉ còn bài thiếu (`navigation.remainingContentItemIds`). Xong ngày thì
  trong hôm đó không thêm ngày kế tiếp; muốn học trước thì vào màn Lộ trình. Ngày đã học dở ở 2 ngày lịch trước mà
  chưa xong thì kế hoạch có thêm bài của ngày sau, các mục đó có `reasonParams.stalledDay` (ngày đang dở).
- `ROADMAP_CHECKPOINT` là **bài kiểm tra cuối chặng**: xuất hiện khi học xong mọi bài của chặng mà chưa đạt kiểm tra,
  thay cho bài của ngày. Mở màn kiểm tra của chặng `navigation.weekNumber` (mục 7.1). Xong khi đạt ≥ 70%.
- `priority`: `P0` = bài tập **quá hạn**, `P1` = bài tập **hết hạn trong 24 giờ**, `null` = hoạt động thường. Nên làm
  nổi bật P0/P1. Chỉ P0/P1 và mục lộ trình bắt buộc (ít nhất một mỗi ngày, dù dài hơn số phút còn lại) được phép làm tổng `estimatedMinutes` vượt `budgetMinutes`; các mục lộ trình khác của ngày chỉ vào khi vừa số phút, phần còn lại để hôm sau.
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
| `ROADMAP_MODULE` | `ROADMAP_MODULE` | `moduleKey`, `moduleType`, `topicId` (nếu có), `dayNumber`, `contentItemIds` (từ/âm/kịch bản/bài của ngày), `remainingContentItemIds` (phần còn thiếu, cùng thứ tự), `exerciseId` (Đọc/Nghe/Ngữ pháp, bản đang xuất bản), `destination` (màn của bài còn thiếu đầu tiên, xem dưới) |
| `ROADMAP_CHECKPOINT` | `ROADMAP_CHECKPOINT` | `weekNumber` |
| `PRONUNCIATION` | `IPA_PHONEME` | `phonemeId` |
| `SPEAKING` | `SPEAKING_SESSION` | `scenarioId` |
| `ASSIGNMENT` | `ASSIGNMENT` | `courseId`, `assignmentId` |
| `VOCABULARY_TOPIC` | `VOCABULARY_TOPIC` | `topicId` |

`ROADMAP_MODULE` có `navigation.destination` cùng dạng với navigation của các loại trên, để mở thẳng bài như mục Luyện
tập (`SKILL_EXERCISE`): ánh xạ `destination.route` theo bảng này.

| `moduleType` | `destination` |
|---|---|
| `VOCABULARY` | `{"route": "VOCABULARY_TOPIC", "topicId", "vocabularyIds"}` — `vocabularyIds` = từ còn thiếu của ngày |
| `IPA_PRONUNCIATION` | `{"route": "IPA_PHONEME", "phonemeId", "phonemeIds"}` — `phonemeId` = âm còn thiếu đầu tiên |
| `SPEAKING` | `{"route": "SPEAKING_SESSION", "scenarioId"}` |
| `READING` / `LISTENING` / `GRAMMAR` | `{"route": "SKILL_EXERCISE", "exerciseId", "skill"}` |

Thiếu `destination` (học phần từ vựng không có chủ đề) thì mở màn học phần như trước.
| `SKILL_EXERCISE` | `SKILL_EXERCISE` | `exerciseId`, `skill` ([chi tiết](../skill_practice/skill_practice_mobile_guide.md)) |

Gặp `route` chưa biết (bản app cũ, backend thêm loại mới) → ẩn nút mở hoặc hiển thị "Cập nhật ứng dụng", không crash.

### 4.3. Lý do đề xuất (`reasonCode`)

Mobile tự dịch theo mã; có thể chèn `reasonParams`. Gợi ý câu tiếng Việt:

| `reasonCode` | `reasonParams` | Câu gợi ý |
|---|---|---|
| `SRS_DUE` | `dueCount` | "Có {dueCount} từ đến hạn ôn" |
| `ROADMAP_NEXT` | `week`, `day`, `stalledDay` (khi giao thêm ngày sau) | "Chặng {week} · Ngày {day}"; có `stalledDay` → "Học tiếp ngày {day} trong lúc hoàn thành ngày {stalledDay}"; mục `ROADMAP_CHECKPOINT` chỉ có `week` → "Kiểm tra cuối chặng {week}" |
| `WEAK_PHONEME` | `phonemeId`, `avgScore` | "Âm này bạn đang đạt {avgScore} điểm" |
| `WEAK_SKILL` | `skill` | "Kỹ năng cần luyện thêm" |
| `GOAL_FOCUS` | `skill` | "Đúng mục tiêu bạn đã chọn" |
| `ASSIGNMENT_OVERDUE` | `daysOverdue` | "Bài tập đã quá hạn {daysOverdue} ngày" |
| `ASSIGNMENT_DUE` | `hoursRemaining` | "Bài tập còn {hoursRemaining} giờ" |
| `COURSE_SYLLABUS` | `courseId` | "Theo lịch học của khóa học" |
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

## 6.5. Tiến bộ theo ngày (mới)

### Tóm tắt

```http
GET /api/v1/learner/progress/summary
```

```json
{
  "success": true,
  "message": "Thành công",
  "data": {
    "cefr": "A2",
    "overallMastery": 58.40,
    "currentRoadmap": {
      "roadmapVersion": 2,
      "week": 3,
      "moduleKey": "SPEAKING:12"
    },
    "today": {
      "date": "2026-10-12",
      "measuredMinutes": 18,
      "estimatedMinutes": 6,
      "totalMinutes": 24,
      "activityCount": 5
    },
    "streak": {
      "current": 6,
      "studiedToday": true
    },
    "focusSkills": [
      "PRONUNCIATION",
      "SPEAKING"
    ],
    "changes": {
      "comparedWith": "2026-10-05",
      "skills": [
        {
          "skill": "VOCABULARY",
          "from": 67.00,
          "to": 71.20,
          "delta": 4.20
        },
        {
          "skill": "PRONUNCIATION",
          "from": 52.00,
          "to": 49.50,
          "delta": -2.50
        }
      ]
    },
    "nextMilestone": {
      "type": "STREAK",
      "key": "7",
      "current": 6,
      "target": 7,
      "progressPercent": 85.71
    }
  },
  "timestamp": "2026-10-12T08:00:00"
}
```

| Trường | Hiển thị |
|---|---|
| `currentRoadmap` | Tuần và module đang học. `null` khi chưa có roadmap; `moduleKey = null` khi đã xong roadmap |
| `today` | Cùng dạng phần `today` của `/learner/study-time` |
| `streak.current` | Số ngày học liên tiếp; bằng 0 nếu đã bỏ lỡ một ngày. `studiedToday = false` → nhắc "Học hôm nay để giữ chuỗi" |
| `focusSkills` | Tối đa 2 kỹ năng đã luyện có điểm thấp nhất (không gồm kỹ năng chỉ có điểm placement) |
| `changes.skills` | Kỹ năng tăng (`delta > 0`) hoặc giảm (`delta < 0`) so với ngày `comparedWith` (khoảng 7 ngày trước); sắp theo mức thay đổi lớn nhất. Thay đổi dưới 0,5 điểm bị bỏ qua |
| `changes.comparedWith` | `null` khi chưa có dữ liệu ngày trước để so (học viên mới) → ẩn phần "Thay đổi" |
| `nextMilestone` | Mốc chưa đạt gần nhất; `null` khi không còn mốc phù hợp. Cùng contract với phần tử `upcoming` bên dưới |

Lỗi: chưa làm placement → `409`, code `5017`.

### Lịch sử để vẽ biểu đồ

```http
GET /api/v1/learner/progress/history?range=30d
```

- `range`: `7d`, `30d` (mặc định) hoặc `90d`. Giá trị khác → `400`, code `4001`.

```json
{
  "success": true,
  "message": "Thành công",
  "data": {
    "range": "7d",
    "timezone": "Asia/Ho_Chi_Minh",
    "days": [
      {
        "date": "2026-10-06",
        "studied": false,
        "totalMinutes": 0,
        "activityCount": 0,
        "overallMastery": 55.10,
        "skills": {
          "VOCABULARY": 66.00,
          "PRONUNCIATION": 50.20
        }
      },
      {
        "date": "2026-10-07",
        "studied": true,
        "totalMinutes": 22,
        "activityCount": 4,
        "overallMastery": 56.30,
        "skills": {
          "VOCABULARY": 68.40,
          "PRONUNCIATION": 50.20
        }
      }
    ]
  },
  "timestamp": "2026-10-12T08:00:00"
}
```

- `days` sắp cũ → mới, luôn đủ số ngày, phần tử cuối là hôm nay — vẽ biểu đồ trực tiếp, không cần lấp ngày trống.
- Ngày không học: `studied = false`, thời gian 0, điểm giữ nguyên ngày học gần nhất trước đó.
- Trước ngày học đầu tiên: `overallMastery = null`, `skills = {}` → không vẽ điểm.
- `skills` gồm cả kỹ năng chỉ có điểm placement (đường thẳng); có thể lọc theo `/learner/profile` (`source = PLACEMENT`).
- Số liệu hôm nay cập nhật vài giây sau mỗi hoạt động học.

---

## 6.6. Mốc thành tích

```http
GET /api/v1/learner/milestones
```

```json
{
  "success": true,
  "message": "Thành công",
  "data": {
    "achieved": [
      {
        "type": "ROADMAP_WEEK",
        "key": "2:3",
        "achievedAt": "2026-10-15T20:15:00",
        "payload": {
          "roadmapVersion": 2,
          "weekNumber": 3
        }
      },
      {
        "type": "STREAK",
        "key": "7",
        "achievedAt": "2026-10-14T08:02:00",
        "payload": { "streak": 7 }
      }
    ],
    "upcoming": [
      {
        "type": "STREAK",
        "key": "14",
        "current": 9,
        "target": 14,
        "progressPercent": 64.29
      },
      {
        "type": "SKILL_MASTERY",
        "key": "VOCABULARY:80",
        "current": 71.20,
        "target": 80,
        "progressPercent": 89.00
      }
    ]
  },
  "timestamp": "2026-10-15T20:16:00"
}
```

- `achieved`: mới → cũ, tối đa 100; mốc đã đạt không bị thu hồi khi streak hoặc mastery giảm.
- `upcoming`: tối đa một mốc kế tiếp cho mỗi nhóm ngưỡng; riêng skill chỉ trả kỹ năng gần mốc nhất và roadmap trả tuần hiện tại.
- `progressPercent` do backend tính, đã giới hạn `0..100`; Flutter không tự suy ra trạng thái hoàn thành.
- Dịch/hiển thị theo `type`, `key`, `payload`; không parse câu notification làm business logic.
- Các `type`: `STREAK`, `ACTIVITY_COUNT`, `SKILL_MASTERY`, `ROADMAP_MODULE`, `ROADMAP_WEEK`, `ROADMAP`.
- Backend gửi push tối đa một lần khi đạt streak, hoàn thành tuần hoặc hoàn thành roadmap. App vẫn nên gọi lại API khi quay về màn hình Tiến bộ vì xử lý learning event có thể trễ vài giây.
- Chưa làm placement: `409`, code `5017`.

---

## 7. Roadmap

### 7.1. Tiến độ roadmap hiện tại

```http
GET /api/v1/onboarding/roadmap/progress
```

Các field cũ giữ nguyên: `roadmapVersion`, `currentWeek`, `currentModuleKey`, `completedWeeks/totalWeeks`,
`completedModules/totalModules`, `percentCompleted`, `milestones` (chặng → module, có `status`, `isAccessible`,
`unlockCondition`). Chặng N chỉ mở khi chặng N−1 xong và đã đạt bài kiểm tra cuối chặng N−1 (nếu chặng đó có).

**Lịch ngày trong chặng** ([chi tiết](roadmap_daily_schedule.md)): mỗi chặng chia thành 7 ngày học.

| Field | Ở đâu | Ý nghĩa |
|---|---|---|
| `currentDay` | gốc, `milestones[]` | Ngày đang học của chặng hiện tại: ngày nhỏ nhất còn bài chưa xong. `null` khi chặng đã xong hoặc chưa mở |
| `days[]` | `milestones[]` | Tổng theo ngày: `dayNumber`, `totalCount`, `doneCount`, `isCompleted`. Ngày không có bài thì không có phần tử |
| `days[]` | `milestones[].modules[]` | Bài của học phần theo ngày: `dayNumber`, `contentItemIds` (id từ / âm / kịch bản / bài tập), `remainingContentItemIds` (phần chưa xong), `doneCount`, `isCompleted` |

`currentModuleKey` trỏ vào học phần đầu tiên còn bài của `currentDay`. Ngày là ngày học, không phải ngày lịch:
hôm nay chưa xong ngày 3 thì mai vẫn là ngày 3. Từ tính là xong khi đã trả lời đúng ít nhất một lần, âm khi có lần luyện
đạt ≥ 60 điểm.

**Kiểm tra cuối chặng** ([changelog](../mobile/changelog/mobile_changes_2026-12-06_roadmap_checkpoint.md)):

| Field | Ở đâu | Ý nghĩa |
|---|---|---|
| `checkpoint` | `milestones[]` | `state` (`LOCKED` chưa học xong · `AVAILABLE` làm được · `PASSED`), `questionCount`, `passPercent`, `attempts`, `bestScorePercent`. `null` = chặng không có kiểm tra (chặng cuối, ít từ) |
| `pendingCheckpointWeek` | gốc | Chặng đã học xong, đang chờ kiểm tra; `currentWeek` trỏ vào chặng này. Chặng sau có `unlockCondition.reasonCode = CHECKPOINT_REQUIRED` |

Làm bài: `POST /api/v1/onboarding/roadmap/stages/{weekNumber}/checkpoint` (bắt đầu hoặc tiếp tục lần chưa nộp) →
`POST /api/v1/onboarding/roadmap/checkpoints/{checkpointId}/submit` với `{"answers": [chỉ số 0–3 hoặc null, ...]}`.
Kết quả có `isPassed`, `scorePercent`, đáp án đúng từng câu. Không đạt thì gọi lại bước bắt đầu để có đề mới.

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
| Mở màn hình "Tiến bộ" | Progress summary và Progress history (`range=7d` mặc định trên app, đổi tab thì gọi lại với `30d`/`90d`) |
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
