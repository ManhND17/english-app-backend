# Lịch sử lộ trình và bài kiểm tra: hướng dẫn tích hợp mobile

Học viên xem lại **các lộ trình** của mình (lộ trình hiện tại và các lộ trình đã thay sau bài kiểm tra cuối khóa) và **các bài kiểm tra** đầu vào, cuối khóa với **từng câu đã làm**. Giáo viên và admin xem cùng dữ liệu này trên web, ở trang hồ sơ học viên.

Mọi API dưới đây chỉ cho tài khoản **STUDENT** và luôn trả dữ liệu của **chính tài khoản trong token**: không có tham số id học viên, phiên bản lộ trình hoặc bài kiểm tra của người khác trả lỗi không tìm thấy.

## 1. API

| Method / path | Mục đích | Trả về |
|---|---|---|
| `GET /api/v1/student/history/roadmaps` | Các lộ trình, mới nhất trước | `RoadmapHistoryItem[]` |
| `GET /api/v1/student/history/roadmaps/{version}` | Một lộ trình với tiến độ đã lưu | `RoadmapProgressResponse` (cùng dạng `/onboarding/roadmap/progress`) |
| `GET /api/v1/student/history/tests` | Các bài kiểm tra, mới nhất trước | `TestHistoryItem[]` |
| `GET /api/v1/student/history/tests/{sessionId}` | Chi tiết một bài kiểm tra | `TestDetail` |

Lộ trình **hiện tại** vẫn lấy như cũ bằng `GET /api/v1/onboarding/roadmap/progress`; danh sách ở đây dùng để vẽ phần "Các lộ trình trước" (các phần tử `current = false`).

## 2. Dữ liệu

### 2.1 `RoadmapHistoryItem`

```json
{
  "version": 1, "current": false,
  "cefrLevel": "A2", "targetCefrLevel": "B1", "totalWeeks": 12,
  "generatedAt": "2026-08-01T09:00:00", "supersededAt": "2026-10-29T20:10:00",
  "completedModules": 40, "totalModules": 48, "percentCompleted": 86.5,
  "finalCefrBefore": "A2", "finalCefrAfter": "B1", "finalSkipped": false
}
```

- `supersededAt`: ngày lộ trình bị thay; `null` với lộ trình hiện tại.
- `finalCefrBefore` / `finalCefrAfter`: kết quả bài cuối khóa đã đóng lộ trình đó (null nếu chưa làm); `finalSkipped = true` nếu học viên bỏ qua bài cuối khóa.

### 2.2 Một lộ trình (`/roadmaps/{version}`)

Cùng cấu trúc tuần → module như lộ trình hiện tại. Khác biệt: không module nào bị khóa (`accessible = true`, `status` chỉ là `COMPLETED`, `IN_PROGRESS` hoặc `AVAILABLE`), `currentWeek`, `currentModuleKey`, `nextSuggestedModule` là `null`. Đây là tiến độ đã lưu lúc lộ trình bị thay, chỉ để xem.

### 2.3 `TestHistoryItem`

```json
{
  "sessionId": 812, "purpose": "FINAL", "roadmapVersion": 1,
  "status": "COMPLETED",
  "startedAt": "2026-10-29T19:40:00", "finishedAt": "2026-10-29T20:05:00",
  "cefrBefore": "A2", "cefr": "B1",
  "answered": 25, "correct": 19, "totalQuestions": 25
}
```

| `status` | Ý nghĩa | Mở chi tiết |
|---|---|---|
| `COMPLETED` | Đã nộp | Có |
| `IN_PROGRESS` | Làm dở (chưa trả lời hết) | Có, chỉ các câu đã làm; `cefr` null |
| `SKIPPED` | Bỏ qua bài kiểm tra | Không (`sessionId` null) |

`purpose`: `PLACEMENT` (đầu vào) hoặc `FINAL` (cuối khóa). `cefrBefore` chỉ có với bài cuối khóa.

### 2.4 `TestDetail`

```json
{
  "summary": { "...": "như TestHistoryItem" },
  "skills": [
    { "skill": "GRAMMAR", "cefr": "B1", "answered": 5, "correct": 4, "score": 80 }
  ],
  "answers": [
    {
      "index": 1, "questionId": 301, "skill": "GRAMMAR", "cefrLevel": "A2",
      "questionType": "MULTIPLE_CHOICE",
      "content": { "question": "She ___ to school every day.", "options": ["go", "goes", "going", "gone"] },
      "answerGiven": "go", "correctAnswer": "goes", "explanation": "Chủ ngữ ngôi thứ ba số ít…",
      "correct": false, "timeSpentMs": 8200,
      "pronunciationScore": null, "accuracyScore": null, "fluencyScore": null, "completenessScore": null,
      "answeredAt": "2026-10-29T19:41:10"
    }
  ]
}
```

- `answers` theo đúng thứ tự học viên đã làm; `options` cùng thứ tự học viên đã thấy.
- `content` theo `questionType` (giống lúc làm bài): `question`, `options`; `READING_COMPREHENSION` có thêm `passage`; `LISTENING` có `audioUrl`; `PRONUNCIATION` có `word`, `referenceText`, `ipaTranscription` và các điểm phát âm.
- `skills[].cefr` và `score` là `null` khi bài chưa hoàn thành.

## 3. Mã lỗi

| `code` | HTTP | Khi nào | App nên làm |
|---|---|---|---|
| 5014 `ROADMAP_NOT_GENERATED` | 404 | Không có lộ trình phiên bản đó của tôi | Tải lại danh sách |
| 5003 `PLACEMENT_TEST_NOT_FOUND` | 404 | Bài kiểm tra không phải của tôi hoặc không tồn tại | Tải lại danh sách |
