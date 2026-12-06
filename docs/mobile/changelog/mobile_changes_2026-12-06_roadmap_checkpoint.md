# Thay đổi API cho Mobile — Bài kiểm tra cuối chặng, bài còn lại của ngày, chống kẹt ngày (06/12/2026)

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Mọi response bọc trong `ApiResponse<T>` (`success`, `message`, `data`, `timestamp`).

Tiếp theo [lộ trình theo ngày (05/12)](mobile_changes_2026-12-05_roadmap_days.md). Chỉ **thêm** field, endpoint và giá
trị enum; không đổi tên hay xoá field nào. Nghiệp vụ chi tiết: [roadmap_daily_schedule.md](../../adaptive_learning/roadmap_daily_schedule.md).

## Tóm tắt
| Loại | Vị trí | Ghi chú |
|---|---|---|
| MỚI | `POST /onboarding/roadmap/stages/{weekNumber}/checkpoint` | Bắt đầu / tiếp tục bài kiểm tra cuối chặng |
| MỚI | `POST /onboarding/roadmap/checkpoints/{checkpointId}/submit` | Nộp bài, nhận điểm và đáp án |
| MỚI | `GET /onboarding/roadmap/progress` → `pendingCheckpointWeek`, `milestones[].checkpoint` | Trạng thái bài kiểm tra của chặng |
| GIÁ TRỊ ENUM MỚI | `unlockCondition.reasonCode = CHECKPOINT_REQUIRED` | Chặng bị khoá vì chặng trước chưa qua bài kiểm tra |
| THAY ĐỔI (hành vi) | Mở chặng | Chặng sau chỉ mở khi chặng trước xong **và** qua bài kiểm tra (trừ chặng cuối) |
| MỚI | `modules[].days[].remainingContentItemIds` | Bài của ngày chưa làm xong |
| GIÁ TRỊ ENUM MỚI | `GET /recommendations/today`: `type = ROADMAP_CHECKPOINT` | Mục "Kiểm tra cuối chặng" |
| MỚI | Mục `ROADMAP_MODULE`: `navigation.remainingContentItemIds`, `reasonParams.stalledDay` | |
| THAY ĐỔI (hành vi) | Today Plan khi kẹt ngày | Học dở một ngày ở 2 hôm trước mà chưa xong thì giao thêm ngày kế tiếp |
| THAY ĐỔI (hành vi) | Tiêu chí "đã học" của lộ trình | Từ: trả lời đúng ít nhất 1 lần; âm: một lần luyện đạt ≥ 60 điểm |
| THAY ĐỔI (hành vi) | Mục `SPEAKING` (`WEAK_SKILL` / `GOAL_FOCUS`) | Có lại, nhưng chỉ gợi ý kịch bản **ngoài** lộ trình |
| MỚI | Thông báo `SYSTEM`, `target.route = TODAY_PLAN` | Nhắc bài của ngày theo giờ nhắc học viên đã chọn |

## 1. Tiến độ lộ trình (`GET /onboarding/roadmap/progress`)

Request không đổi. Phần thêm vào `data` (rút gọn), khi học viên đã học xong mọi bài chặng 1 nhưng chưa qua bài kiểm tra:

```json
{
  "currentWeek": 1,
  "currentDay": null,
  "pendingCheckpointWeek": 1,
  "milestones": [
    {
      "weekNumber": 1,
      "isCompleted": true,
      "checkpoint": {
        "state": "AVAILABLE",
        "questionCount": 10,
        "passPercent": 70,
        "attempts": 1,
        "bestScorePercent": 60
      },
      "modules": [
        {
          "type": "VOCABULARY",
          "days": [
            { "dayNumber": 5, "contentItemIds": [121, 122], "doneCount": 2, "isCompleted": true,
              "remainingContentItemIds": [] }
          ]
        }
      ]
    },
    {
      "weekNumber": 2,
      "isAccessible": false,
      "status": "LOCKED",
      "unlockCondition": { "reasonCode": "CHECKPOINT_REQUIRED", "prerequisiteWeek": 1 }
    }
  ]
}
```

| Field | Kiểu | Ý nghĩa |
|---|---|---|
| `pendingCheckpointWeek` | int, nullable | Chặng đã học xong, đang chờ bài kiểm tra. Khi có giá trị: `currentWeek` = chặng này, `currentDay = null` |
| `milestones[].checkpoint` | object, có thể vắng | Vắng khi chặng không cần bài kiểm tra: chặng cuối (đã có bài kiểm tra cuối khóa), chặng có dưới 4 từ, hoặc chặng đã học xong trước khi có tính năng này |
| `checkpoint.state` | `LOCKED` \| `AVAILABLE` \| `PASSED` | `LOCKED`: còn bài của chặng chưa xong; `AVAILABLE`: làm được; `PASSED`: đã qua |
| `checkpoint.questionCount` | int | Số câu (tối đa 10, không quá số từ của chặng) |
| `checkpoint.passPercent` | int | Điểm (%) cần đạt |
| `checkpoint.attempts` | int | Số lượt đã nộp |
| `checkpoint.bestScorePercent` | int, nullable | Điểm cao nhất, `null` khi chưa nộp lượt nào |
| `modules[].days[].remainingContentItemIds` | list<long> | Bài của ngày chưa xong, theo thứ tự; rỗng khi ngày đã xong |

- Chặng sau chỉ mở (`isAccessible = true`) khi chặng trước xong **và** `checkpoint.state = PASSED` (hoặc không có `checkpoint`).
  Chặng bị khoá vì chưa qua bài kiểm tra có `unlockCondition.reasonCode = CHECKPOINT_REQUIRED`.
- Tiêu chí "đã học" chặt hơn: từ phải được trả lời **đúng** ít nhất 1 lần (ôn tập hoặc mini-game), âm phải có một lần
  luyện đạt ≥ 60 điểm. Học phần đã `COMPLETED` giữ nguyên; ngày đang dở có thể giảm `doneCount` so với trước.

## 2. Bắt đầu bài kiểm tra (`POST /onboarding/roadmap/stages/{weekNumber}/checkpoint`)

Gọi khi `milestones[].checkpoint.state = AVAILABLE` (hoặc khi bấm mục Today Plan `ROADMAP_CHECKPOINT`). Nếu đang có lượt
chưa nộp thì trả lại lượt đó (cùng câu hỏi), nên gọi lại an toàn.

**Request:** path `weekNumber` (int ≥ 1, = `milestones[].weekNumber`), không có body.

**Response** `data`:

```json
{
  "checkpointId": 40,
  "roadmapVersion": 2,
  "weekNumber": 1,
  "status": "IN_PROGRESS",
  "totalCount": 10,
  "passPercent": 70,
  "correctCount": null,
  "scorePercent": null,
  "isPassed": null,
  "submittedAt": null,
  "questions": [
    {
      "index": 0,
      "vocabularyId": 103,
      "word": "grandmother",
      "ipa": "/ˈɡrænˌmʌð.ər/",
      "audioUrl": "https://.../grandmother_us.mp3",
      "options": ["bà", "chú", "anh họ", "cháu gái"],
      "correctOption": null,
      "chosenOption": null,
      "isCorrect": null
    }
  ]
}
```

Câu hỏi: hiện `word` (kèm `ipa`, nút phát `audioUrl`), chọn nghĩa tiếng Việt đúng trong 4 `options`. Chưa nộp thì
`correctOption`, `chosenOption`, `isCorrect` đều `null`.

**Lỗi**
| HTTP | code | Khi nào | Mobile nên làm gì |
|---|---|---|---|
| 404 | 5014 | Chưa có lộ trình | Về luồng onboarding |
| 409 | 5026 | Chặng chưa học xong, chặng không có bài kiểm tra, đã qua, hoặc chặng đang bị khoá | Tải lại tiến độ, ẩn nút |

## 3. Nộp bài (`POST /onboarding/roadmap/checkpoints/{checkpointId}/submit`)

**Request**

```json
{ "answers": [0, 2, null, 1, 3, 0, 0, 1, 2, 3] }
```

- `answers`: bắt buộc, đúng `totalCount` phần tử, theo thứ tự câu hỏi; mỗi phần tử là chỉ số trong `options` (0–3)
  hoặc `null` nếu bỏ qua (tính sai).

**Response** `data`: cùng cấu trúc mục 2, với `status` = `PASSED` hoặc `FAILED`, `correctCount`, `scorePercent`
(làm tròn), `isPassed`, `submittedAt` (`yyyy-MM-dd'T'HH:mm:ss`) và mỗi câu có `correctOption`, `chosenOption`, `isCorrect`.

- Qua (`scorePercent ≥ passPercent`): chặng sau mở ngay; kế hoạch hôm nay được tính lại ở lần gọi
  `GET /recommendations/today` tiếp theo. Nếu hôm nay đã được giao bài ngày cuối của chặng cũ thì bài của chặng mới có
  từ hôm sau, vì một ngày lịch chỉ học một ngày lộ trình.
- Trượt: làm lại không giới hạn bằng cách gọi lại mục 2 (câu hỏi được chọn lại).

**Lỗi**
| HTTP | code | Khi nào | Mobile nên làm gì |
|---|---|---|---|
| 400 | 4000 | `answers` thiếu, quá 30 phần tử, giá trị ngoài 0–3 | Lỗi lập trình, kiểm tra payload |
| 400 | 5029 | Số câu trả lời khác `totalCount` | Gửi đủ, dùng `null` cho câu bỏ qua |
| 404 | 5027 | `checkpointId` không tồn tại hoặc của người khác | Gọi lại mục 2 |
| 409 | 5028 | Lượt này đã nộp | Hiện kết quả đã có / gọi lại mục 2 để làm lượt mới |

## 4. Kế hoạch học hôm nay (`GET /recommendations/today`)

### 4.1 Mục `ROADMAP_MODULE`
- `navigation.remainingContentItemIds`: bài của ngày chưa làm. Bấm vào nên mở thẳng các bài này (học tiếp phần còn lại);
  `navigation.contentItemIds` vẫn là toàn bộ bài của ngày.
- Chống kẹt: nếu học viên đã học dở **cùng một ngày** ở 2 ngày lịch trước mà vẫn chưa xong, kế hoạch giao cả bài còn lại
  của ngày đó **và** bài của ngày kế tiếp. Mục của ngày kế tiếp có `reasonParams.stalledDay` = ngày đang dở:

```json
{ "type": "ROADMAP_MODULE", "target": { "roadmapVersion": 1, "moduleKey": "VOCABULARY:12", "week": 1, "day": 4 },
  "reasonCode": "ROADMAP_NEXT", "reasonParams": { "week": 1, "day": 4, "stalledDay": 3 } }
```

  Gợi ý hiển thị: "Ngày 3 còn bài khó, học tiếp sang Ngày 4".
- `reasonParams` của mục lộ trình luôn có `week`, `day` (không bị thay bằng `KEEP_STREAK` nữa).

### 4.2 Mục mới `ROADMAP_CHECKPOINT`
Có khi `pendingCheckpointWeek != null`:

```json
{
  "type": "ROADMAP_CHECKPOINT",
  "title": "Kiểm tra cuối chặng: Gia đình",
  "skill": "VOCABULARY",
  "estimatedMinutes": 5,
  "target": { "roadmapVersion": 2, "week": 1 },
  "navigation": { "route": "ROADMAP_CHECKPOINT", "weekNumber": 1 },
  "reasonCode": "ROADMAP_NEXT",
  "reasonParams": { "week": 1 },
  "priority": null,
  "completedUnits": 0,
  "totalUnits": 1
}
```

Bấm → gọi mục 2 với `navigation.weekNumber`. Mục `COMPLETED` khi đã qua bài kiểm tra. App bản cũ đọc `type` lạ thành
`unknown`; cần thêm loại này.

### 4.3 Mục `SPEAKING`
Học viên có kỹ năng nói yếu (mastery < 60) hoặc chọn Nói làm kỹ năng trọng tâm được gợi ý 1 kịch bản giao tiếp **không thuộc
lộ trình**, chưa từng hoàn thành, đúng trình độ. `reasonCode` = `WEAK_SKILL` hoặc `GOAL_FOCUS`, `reasonParams = {"skill": "SPEAKING"}`,
`navigation = {"route": "SPEAKING_SESSION", "scenarioId": …}` như trước 05/12.

## 5. Thông báo nhắc bài của ngày

Mỗi ngày, học viên có lộ trình mà chưa học gì trong hôm đó nhận một thông báo trong giờ của `reminderTime` đã gửi lúc
onboarding qua `POST /onboarding/settings` (không gửi thì 19:00):

- `type = SYSTEM`, tiêu đề "📚 Bài học hôm nay đang chờ bạn", `target = {"route": "TODAY_PLAN"}`.
- Nội dung ví dụ: "Chặng 2 · Ngày 3: 6 từ mới, 2 âm, bài Ngữ pháp. Mở kế hoạch hôm nay để học tiếp nhé!" hoặc, khi chờ bài
  kiểm tra, "Bạn đã học xong chặng 1. Làm bài kiểm tra cuối chặng để mở chặng tiếp theo nhé!".

## Giá trị enum mới
- `TodayPlanItemType`: `ROADMAP_CHECKPOINT`.
- `RoadmapUnlockReason`: `CHECKPOINT_REQUIRED`.
- `RoadmapCheckpointState` (mới): `LOCKED`, `AVAILABLE`, `PASSED`.
- `RoadmapCheckpointStatus` (mới, `status` của bài kiểm tra): `IN_PROGRESS`, `PASSED`, `FAILED`.

## Hành động cần làm phía mobile
- [ ] Màn chặng: hiện thẻ "Kiểm tra cuối chặng" từ `milestones[].checkpoint` (khóa / làm bài / đã qua, điểm cao nhất).
- [ ] Màn làm bài: gọi mục 2, hiện từ + 4 nghĩa, nộp ở mục 3, hiện kết quả từng câu; trượt thì cho làm lại.
- [ ] Chặng khoá với `CHECKPOINT_REQUIRED`: thông báo "Qua bài kiểm tra chặng {prerequisiteWeek} để mở".
- [ ] Today Plan: thêm loại `ROADMAP_CHECKPOINT` (route `ROADMAP_CHECKPOINT` → mục 2).
- [ ] Mục `ROADMAP_MODULE`: mở bài theo `navigation.remainingContentItemIds`; có `reasonParams.stalledDay` thì hiện câu giải thích.
- [ ] Gửi `reminderTime` ở bước cài đặt onboarding (đã có field); hiện backend chưa cho đổi giờ nhắc sau onboarding.
