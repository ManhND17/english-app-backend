# Module 0: Onboarding, Placement Test và Weekly Roadmap

Tài liệu này là contract chuẩn cho backend và Flutter. Chi tiết vận hành ngân hàng câu hỏi
và Listening audio nằm tại [placement_question_bank_runbook.md](placement_question_bank_runbook.md).

## 1. Luồng onboarding

`AuthResponse.onboardingCompleted` chỉ là cờ điều hướng nhanh:

- `true`: vào Home.
- `false`: gọi `GET /api/v1/onboarding/status`.
- `null`: onboarding không áp dụng cho role hiện tại.

Flutter phải dùng `data.nextStep` từ API status làm nguồn quyết định duy nhất:

| `nextStep` | Hành động |
|---|---|
| `GOAL_SURVEY` | Hiển thị khảo sát mục tiêu |
| `PLACEMENT_TEST` | Bắt đầu hoặc tiếp tục placement test |
| `ROADMAP_GENERATING` | Hiển thị chờ và poll roadmap status |
| `ROADMAP_FAILED` | Cho phép người dùng gọi retry |
| `SETTINGS` | Chọn XP/ngày và giờ nhắc |
| `COMPLETE` | Xác nhận hoàn tất onboarding |
| `COMPLETED` | Vào Home |

Trình tự bắt buộc:

```text
GOAL_SURVEY -> PLACEMENT_TEST -> ROADMAP -> SETTINGS -> COMPLETE -> COMPLETED
```

Không tự suy luận bước tiếp theo từ nhiều cờ ở client.

## 2. API onboarding

Tất cả API yêu cầu access token của `STUDENT`.

| API | Mục đích |
|---|---|
| `GET /api/v1/onboarding/status` | Trạng thái và bước tiếp theo |
| `POST /api/v1/onboarding/goal-survey` | Lưu khảo sát mục tiêu |
| `POST /api/v1/onboarding/placement-test/start` | Start/resume và trả câu hiện tại |
| `POST /api/v1/onboarding/placement-test/submit-answer` | Nộp đáp án và trả câu tiếp theo |
| `POST /api/v1/onboarding/placement-test/pronunciation/submit-answer` | Nộp audio phát âm và trả câu tiếp theo |
| `POST /api/v1/onboarding/placement-test/skip` | Bỏ qua placement, nhận mức A1 mặc định |
| `GET /api/v1/onboarding/placement-test/result` | Lấy kết quả placement |
| `GET /api/v1/onboarding/roadmap/status` | Trạng thái worker sinh roadmap |
| `POST /api/v1/onboarding/roadmap/retry` | Retry roadmap thất bại |
| `GET /api/v1/onboarding/roadmap` | Weekly roadmap hiện tại |
| `GET /api/v1/onboarding/roadmap/progress` | Trạng thái và tiến độ tuần/module |
| `POST /api/v1/onboarding/settings` | Lưu XP/ngày và giờ nhắc |
| `POST /api/v1/onboarding/complete` | Hoàn tất onboarding, idempotent |

`GET /placement-test/next-question` và `POST /placement-test/complete` là compatibility
endpoints. Tích hợp mới không cần dùng: `start` trả câu đầu, mỗi `submit` trả `nextQuestion`,
và submit câu 20 trả luôn kết quả.

## 3. Goal Survey

```json
{
  "learningGoal": "COMMUNICATION",
  "otherGoalText": null,
  "focusSkills": ["SPEAKING", "PRONUNCIATION"],
  "dailyStudyMinutes": 30,
  "preferredEnvironment": "ONLINE",
  "previousExperience": "BEGINNER"
}
```

- `learningGoal`: `COMMUNICATION`, `WORK`, `TRAVEL`, `EXAM`, `GENERAL`.
- `focusSkills`: chọn 1-3 mã trong `VOCABULARY`, `SPEAKING`, `PRONUNCIATION`,
  `READING`, `LISTENING`, `GRAMMAR`.
- `dailyStudyMinutes`: tùy chọn, từ 5 đến 120.
- `otherGoalText`: tùy chọn, tối đa 200 ký tự.
- Flutter gửi mã cố định, không gửi label hiển thị.
- Retry cùng payload là an toàn. Sau khi placement bắt đầu, payload khác bị từ chối với `5023`.

## 4. Placement Test

Một phiên hợp lệ luôn có đúng 20 câu, gồm bốn câu cho mỗi kỹ năng:
`VOCABULARY`, `GRAMMAR`, `READING`, `LISTENING`, `PRONUNCIATION`.

### Trắc nghiệm, Reading và Listening

```json
{
  "submissionId": "47a18f74-1b55-45fe-bca2-7cb9b7fdcf83",
  "sessionId": 108,
  "questionId": 25,
  "answerGiven": "At the library",
  "timeSpentMs": 12400
}
```

- Flutter tạo UUID khi render câu hỏi và giữ UUID đó cho mọi retry của cùng đáp án.
- Không tạo UUID mới khi timeout hoặc mất response.
- Khi `isTestCompleted=false`, render `nextQuestion`.
- Khi `isTestCompleted=true`, dùng `placementResult` và dừng submit.
- Options được backend đảo ổn định theo session; client không được tự ánh xạ đáp án theo vị trí.
- Listening chỉ trả `audioUrl`, không trả transcript hoặc đáp án đúng.

### Pronunciation

Gửi `multipart/form-data` đến
`POST /api/v1/onboarding/placement-test/pronunciation/submit-answer`:

- `sessionId`
- `questionId`
- `submissionId`
- `audioFile` (`WAV`, `WebM` hoặc `OGG`, tối đa 5 MB)

Không gửi reference text từ client. Backend lấy nội dung chuẩn từ `questionId`.
Flutter ưu tiên hiển thị `content.referenceText`, fallback sang `content.word` để tương thích.
Cả hai hiện có thể là một câu nhiều từ, vì vậy UI phải hỗ trợ wrap text.

- Retry cùng bản ghi âm: giữ UUID.
- Thu âm lại: tạo UUID mới.
- `INVALID_AUDIO` hoặc dịch vụ chấm tạm unavailable không làm tăng số câu đã hoàn thành.

## 5. Roadmap và tiến độ

Roadmap là kế hoạch ổn định theo tuần. Today Plan là kế hoạch thích ứng theo ngày và dùng API
riêng `GET /api/v1/recommendations/today`; không thêm `dayNumber` vào roadmap.

Sau placement hoặc skip:

1. Gọi `GET /api/v1/onboarding/roadmap/status` khi màn hình chờ đang hiển thị.
2. Với `PENDING`/`PROCESSING`, poll theo `retryAfterMs`; nếu thiếu dùng 1.5-2 giây và
   backoff tối đa khoảng 10 giây.
3. Dừng poll khi app background, rời màn hình, `READY` hoặc `FAILED`.
4. Với `FAILED`, chỉ retry khi người dùng xác nhận.
5. Với `READY`, tải roadmap/progress rồi chuyển sang Settings.

Roadmap chỉ được chuyển `READY` khi có milestone và module hợp lệ. Module rỗng, trùng key,
không hỗ trợ hoặc có snapshot dữ liệu sai đều bị từ chối.

Các trường progress quan trọng:

| Trường | Ý nghĩa |
|---|---|
| `roadmapVersion`, `schemaVersion` | Phiên bản roadmap và JSON contract |
| `status`, `isCompleted` | Trạng thái tổng do backend sở hữu |
| `currentWeek` | Tuần accessible đầu tiên chưa hoàn tất |
| `currentDay` | Ngày học (1–7) đầu tiên của chặng hiện tại còn bài chưa xong ([lịch ngày](../adaptive_learning/roadmap_daily_schedule.md)) |
| `currentModuleKey` | Module đầu tiên còn bài của `currentDay` |
| `pendingCheckpointWeek` | Chặng đã học xong, chờ bài kiểm tra cuối chặng ([chi tiết](../adaptive_learning/roadmap_daily_schedule.md#5-bài-kiểm-tra-cuối-chặng)); chặng sau khóa với `CHECKPOINT_REQUIRED` |
| `completedWeeks`, `totalWeeks` | Tiến độ tuần |
| `completedModules`, `totalModules` | Tiến độ module |
| `percentCompleted` | Phần trăm hoàn thành theo item |

Week/module trả `LOCKED`, `AVAILABLE`, `IN_PROGRESS` hoặc `COMPLETED`, cùng
`isCompleted`, `isAccessible`, `progressPercent` và `unlockCondition` khi bị khóa.
Flutter phải coi `moduleKey` là opaque identifier và không parse title/key để điều hướng.
`nextSuggestedModule` đã deprecated; dùng `currentModuleKey`.

Nguồn hoàn thành module:

| Module | Nguồn dữ liệu |
|---|---|
| `VOCABULARY` | Vocabulary có `correctCount ≥ 1` (`adaptive.roadmap.min-correct-answers`) |
| `SPEAKING` | Có speaking session hoàn tất |
| `IPA_PRONUNCIATION` | Có pronunciation practice log đạt `overallScore ≥ 60` (`adaptive.roadmap.min-pronunciation-score`) |

Read API vẫn đối chiếu source tables để bảo đảm đúng khi event worker bị trễ.

## 6. Settings và Complete

Settings chỉ hợp lệ sau khi roadmap `READY`:

```json
{
  "dailyGoalXp": 20,
  "reminderTime": "20:30:00"
}
```

`dailyGoalXp` phải thuộc `dailyGoalOptions` của `GET /onboarding/status` (mặc định `10`, `20`, `30`, `50`; admin có thể đổi); `reminderTime` có thể bỏ qua.
`POST /onboarding/complete` là idempotent và đồng bộ `users.onboarding_completed`.

## 7. Mã lỗi Flutter cần xử lý

| Code | HTTP | Xử lý |
|---:|---:|---|
| `5012` | 400 | Audio không hợp lệ; yêu cầu thu âm lại |
| `5013` | 503 | Dịch vụ phát âm unavailable; cho retry |
| `5015` | 503 | Thiếu câu hỏi active; báo backend/content deployment |
| `5016` | 409 | Question/session lệch; gọi status/start để resync |
| `5017` | 409 | Chưa đủ 20 câu; tiếp tục bài test |
| `5018` | 409 | Roadmap đang sinh; tiếp tục polling có backoff |
| `5019` | 503 | Roadmap thất bại; hiển thị retry |
| `5020` | 409 | UUID đã dùng cho payload khác; lỗi idempotency phía client |
| `5021` | 409 | Submission đang xử lý; retry cùng UUID |
| `5022` | 409 | Goal Survey chưa hoàn tất |
| `5023` | 409 | Goal Survey đã khóa |

## 8. Checklist bàn giao Flutter

- Login mới trả `onboardingCompleted=false`, sau đó status trả `GOAL_SURVEY`.
- Start hai lần trả cùng active session.
- Retry cùng UUID không tăng `questionIndex` hai lần.
- Câu 1-19 chưa hoàn tất; câu 20 trả placement result.
- Listening phát đúng nội dung và learner response không lộ transcript/đáp án.
- Pronunciation hiển thị được câu nhiều từ và retry đúng UUID.
- Roadmap chuyển `ROADMAP_GENERATING -> SETTINGS`; roadmap rỗng không thành `READY`.
- Settings trước `READY` bị từ chối; Complete gọi lặp vẫn thành công.
- Login/refresh sau Complete trả `onboardingCompleted=true`.
