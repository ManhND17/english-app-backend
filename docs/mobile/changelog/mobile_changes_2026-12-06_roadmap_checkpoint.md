# Thay đổi API cho Mobile — Bài kiểm tra cuối chặng, bài còn lại của ngày, chống kẹt ngày (06/12/2026)

> ⚠️ **07/12/2026: bài kiểm tra cuối chặng đã bị huỷ** ([chi tiết](mobile_changes_2026-12-07_remove_stage_checkpoint.md)).
> Bỏ qua mục 2, 3, 4.2 và mọi field/enum có chữ `checkpoint`/`CHECKPOINT`; **không cần làm màn kiểm tra cuối chặng**. Các phần
> còn lại (bài của ngày, `remainingContentItemIds`, `destination`, chống kẹt, giới hạn số phút, thông báo) vẫn giữ.

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Mọi response bọc trong `ApiResponse<T>` (`success`, `message`, `data`, `timestamp`).

Tiếp theo [lộ trình theo ngày (05/12)](mobile_changes_2026-12-05_roadmap_days.md). Chỉ **thêm** field, endpoint và giá
trị enum; không đổi tên hay xoá field nào. Nghiệp vụ chi tiết: [roadmap_daily_schedule.md](../../adaptive_learning/roadmap_daily_schedule.md).

## Tóm tắt
| Loại | Vị trí | Ghi chú |
|---|---|---|
| **ĐÃ HUỶ 07/12** · MỚI | `POST /onboarding/roadmap/stages/{weekNumber}/checkpoint` | Bắt đầu / tiếp tục bài kiểm tra cuối chặng |
| **ĐÃ HUỶ 07/12** · MỚI | `POST /onboarding/roadmap/checkpoints/{checkpointId}/submit` | Nộp bài, nhận điểm và đáp án |
| **ĐÃ HUỶ 07/12** · MỚI | `GET /onboarding/roadmap/progress` → `pendingCheckpointWeek`, `milestones[].checkpoint` | Trạng thái bài kiểm tra của chặng |
| **ĐÃ HUỶ 07/12** · GIÁ TRỊ ENUM MỚI | `unlockCondition.reasonCode = CHECKPOINT_REQUIRED` | Chặng bị khoá vì chặng trước chưa qua bài kiểm tra |
| **ĐÃ HUỶ 07/12** · THAY ĐỔI (hành vi) | Mở chặng | Chặng sau chỉ mở khi chặng trước xong **và** qua bài kiểm tra (trừ chặng cuối) |
| MỚI | `modules[].days[].remainingContentItemIds` | Bài của ngày chưa làm xong |
| **ĐÃ HUỶ 07/12** · GIÁ TRỊ ENUM MỚI | `GET /recommendations/today`: `type = ROADMAP_CHECKPOINT` | Mục "Kiểm tra cuối chặng" |
| MỚI | Mục `ROADMAP_MODULE`: `navigation.remainingContentItemIds`, `reasonParams.stalledDay` | |
| MỚI | Mục `ROADMAP_MODULE`: `navigation.destination` | Màn của bài còn thiếu đầu tiên, cùng dạng navigation của mục Luyện tập / âm yếu / giao tiếp (mục 4.1) |
| THAY ĐỔI (giá trị) | Mục `ROADMAP_MODULE`: `navigation.exerciseId` | Bài đọc/nghe/ngữ pháp còn thiếu đầu tiên, **bản đang xuất bản** (trước là bản đầu tiên, có thể đã lưu trữ và không mở được) |
| THAY ĐỔI (hành vi) | Today Plan khi kẹt ngày | Học dở một ngày ở 2 hôm trước mà chưa xong thì giao thêm ngày kế tiếp |
| THAY ĐỔI (hành vi) | Tiêu chí "đã học" của lộ trình | Từ: trả lời đúng ít nhất 1 lần; âm: một lần luyện đạt ≥ 60 điểm |
| THAY ĐỔI (hành vi) | Mục `SPEAKING` (`WEAK_SKILL` / `GOAL_FOCUS`) | Có lại, nhưng chỉ gợi ý kịch bản **ngoài** lộ trình |
| MỚI | Thông báo `SYSTEM`, `target.route = TODAY_PLAN` | Nhắc bài của ngày theo giờ nhắc học viên đã chọn |
| THAY ĐỔI (hành vi) | Today Plan theo số phút | Bài của ngày lộ trình được cắt cho vừa số phút chọn ở onboarding (ít nhất 1 mục), phần còn lại để hôm sau; giữ chỗ cho "Ôn từ đến hạn" (mục 4.4) |
| THAY ĐỔI (hành vi) | Chống kẹt | Lần luyện chưa đạt (trả lời sai, âm dưới 60 điểm) cũng tính là đã luyện; hôm làm xong phần được giao không tính là kẹt (mục 4.1) |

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

## 2. ~~Bắt đầu bài kiểm tra~~ — đã huỷ 07/12 (`POST /onboarding/roadmap/stages/{weekNumber}/checkpoint`)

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

## 3. ~~Nộp bài~~ — đã huỷ 07/12 (`POST /onboarding/roadmap/checkpoints/{checkpointId}/submit`)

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
- Chống kẹt: nếu học viên đã luyện **cùng một ngày** ở 2 ngày lịch trước mà các mục giao hôm đó vẫn chưa xong, kế hoạch
  giao cả bài còn lại của ngày đó **và** bài của ngày kế tiếp. Lần luyện chưa đạt (trả lời sai, âm dưới 60 điểm) cũng
  tính là đã luyện; hôm làm xong hết phần được giao (mục 4.4) thì không tính. Mục của ngày kế tiếp có
  `reasonParams.stalledDay` = ngày đang dở:

```json
{ "type": "ROADMAP_MODULE", "target": { "roadmapVersion": 1, "moduleKey": "VOCABULARY:12", "week": 1, "day": 4 },
  "reasonCode": "ROADMAP_NEXT", "reasonParams": { "week": 1, "day": 4, "stalledDay": 3 } }
```

  Gợi ý hiển thị: "Ngày 3 còn bài khó, học tiếp sang Ngày 4".
- `reasonParams` của mục lộ trình luôn có `week`, `day` (không bị thay bằng `KEEP_STREAK` nữa).
- `navigation.destination`: mở thẳng bài còn thiếu đầu tiên, giống mục Luyện tập ngữ pháp. Cùng dạng `navigation` của
  các loại mục khác nên dùng lại được ánh xạ route sẵn có (`navigation.route` của mục vẫn là `ROADMAP_MODULE`):

| `moduleType` | `destination` | Mở |
|---|---|---|
| `VOCABULARY` | `{"route": "VOCABULARY_TOPIC", "topicId": 12, "vocabularyIds": [104, 105]}` | Chủ đề, học các từ còn thiếu |
| `IPA_PRONUNCIATION` | `{"route": "IPA_PHONEME", "phonemeId": 21, "phonemeIds": [21, 22]}` | Chi tiết âm 21, xong thì sang 22 |
| `SPEAKING` | `{"route": "SPEAKING_SESSION", "scenarioId": 30}` | Kịch bản |
| `READING` / `LISTENING` / `GRAMMAR` | `{"route": "SKILL_EXERCISE", "exerciseId": 77, "skill": "GRAMMAR"}` | Làm bài |

  `exerciseId` (cả `navigation.exerciseId`) là bản đang xuất bản: bài sửa sau khi sinh lộ trình mở bản mới, không còn
  lỗi bài đã lưu trữ. Không có `destination` (học phần từ vựng không có chủ đề) thì mở màn học phần như cũ.

### 4.2 ~~Mục mới `ROADMAP_CHECKPOINT`~~ — đã huỷ 07/12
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

### 4.4 Giới hạn theo số phút đã chọn ở onboarding
Không đổi request/response. App gọi `GET /recommendations/today` không kèm `budgetMinutes` thì số phút là
`dailyStudyMinutes` học viên chọn ở khảo sát onboarding (5–120).

- Mỗi mục `ROADMAP_MODULE` là một học phần của ngày (không chia nhỏ). Kế hoạch đầu tiên trong ngày chỉ lấy các mục vừa
  số phút còn lại sau bài tập P0/P1 và chỗ dành cho "Ôn từ đến hạn" (`VOCABULARY_REVIEW`, lý do `SRS_DUE`).
- Luôn có ít nhất 1 mục lộ trình của ngày hiện tại (thêm 1 mục của ngày kế tiếp khi kẹt), kể cả khi riêng mục đó đã vượt
  số phút. Vì vậy tổng `estimatedMinutes` có thể lớn hơn số phút đã chọn.
- Các mục lộ trình đã giao trong ngày được giữ đến hết ngày; làm xong thì hôm đó **không** thêm mục lộ trình nào nữa.
  Hôm sau giao tiếp phần còn lại của cùng ngày học (cùng `target.day`).
- Ví dụ chọn 5 phút, ngày 1 có 12 từ (6 phút) và 2 âm (3 phút): hôm nay chỉ có mục từ vựng, mai có mục âm của ngày 1.

Gợi ý hiển thị: khi mọi mục `COMPLETED` mà ngày học chưa xong (`GET /onboarding/roadmap/progress` → `currentDay` vẫn là
ngày đó), hiện "Bạn đã học xong phần hôm nay, mai học tiếp Ngày {day}". Muốn học thêm thì mở màn Lộ trình.

## 5. Thông báo nhắc bài của ngày

Mỗi ngày, học viên có lộ trình mà chưa học gì trong hôm đó nhận một thông báo trong giờ của `reminderTime` đã gửi lúc
onboarding qua `POST /onboarding/settings` (không gửi thì 19:00):

- `type = SYSTEM`, tiêu đề "📚 Bài học hôm nay đang chờ bạn", `target = {"route": "TODAY_PLAN"}`.
- Nội dung ví dụ: "Chặng 2 · Ngày 3: 6 từ mới, 2 âm, bài Ngữ pháp. Mở kế hoạch hôm nay để học tiếp nhé!".

## Giá trị enum mới (đã huỷ 07/12, không còn trả về)
- `TodayPlanItemType`: `ROADMAP_CHECKPOINT`.
- `RoadmapUnlockReason`: `CHECKPOINT_REQUIRED`.
- `RoadmapCheckpointState` (mới): `LOCKED`, `AVAILABLE`, `PASSED`.
- `RoadmapCheckpointStatus` (mới, `status` của bài kiểm tra): `IN_PROGRESS`, `PASSED`, `FAILED`.

## Hành động cần làm phía mobile
- ~~[ ] Màn chặng: hiện thẻ "Kiểm tra cuối chặng" từ `milestones[].checkpoint` (khóa / làm bài / đã qua, điểm cao nhất).~~ Huỷ.
- ~~[ ] Màn làm bài: gọi mục 2, hiện từ + 4 nghĩa, nộp ở mục 3, hiện kết quả từng câu; trượt thì cho làm lại.~~ Huỷ.
- ~~[ ] Chặng khoá với `CHECKPOINT_REQUIRED`: thông báo "Qua bài kiểm tra chặng {prerequisiteWeek} để mở".~~ Huỷ.
- ~~[ ] Today Plan: thêm loại `ROADMAP_CHECKPOINT` (route `ROADMAP_CHECKPOINT` → mục 2).~~ Huỷ.
- [ ] Mục `ROADMAP_MODULE`: mở thẳng `navigation.destination` (ánh xạ `destination.route` như các mục khác); có `reasonParams.stalledDay` thì hiện câu giải thích.
- [ ] Today Plan xong mà ngày học chưa xong: hiện "mai học tiếp Ngày {day}" (mục 4.4), không coi là xong ngày học.
- [ ] Gửi `reminderTime` ở bước cài đặt onboarding (đã có field); hiện backend chưa cho đổi giờ nhắc sau onboarding.
