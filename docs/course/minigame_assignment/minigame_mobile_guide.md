# Tài liệu tích hợp mobile: Mini-game theo từ và bài tập từ vựng

Dành cho team app mobile (màn học sinh). Mô tả API backend mới, cách dựng từng màn và cách xử lý lỗi, mất mạng.

Nghiệp vụ đầy đủ ở [minigame_assignment_business.md](minigame_assignment_business.md); thiết kế backend ở [minigame_assignment_design.md](minigame_assignment_design.md).

---

## 1. Thay đổi so với bản cũ (breaking)

| Bản cũ | Bản mới |
|---|---|
| App tự tạo câu hỏi, tự chấm rồi gửi `isCorrect` lên `POST /vocabularies/minigames/submit` | **Backend tạo câu và chấm.** App chỉ hiển thị câu backend gửi và gửi lên câu trả lời của học sinh |
| Một lượt chơi = một topic + một loại game | Một lượt chơi = **một từ**, đủ **4 câu** theo thứ tự cố định: Ghép nghĩa → Nghe chọn từ → Xếp chữ → Điền từ |
| `GET /gamification/minigame-results`, `GET /gamification/minigame-results/{id}` | `GET /vocabularies/minigames/rounds` (lịch sử lượt), `GET /vocabularies/topics/{topicId}/history` (thống kê topic) |
| Bài tập từ vựng nộp bằng `resultRefId` của một lượt | Bài tập từ vựng là **một danh sách từ**; nộp khi đã chơi xong mọi từ, **không gửi body** |

Ba API cũ ở dòng 1 và 3 đã bị xoá: app bản cũ không chơi mini-game được với backend mới. App bản mới và backend phải phát hành cùng lúc.

Flashcard (`/gamification/vocabulary-reviews/*`), tiến độ từ, daily mission không đổi.

---

## 2. Quy ước chung

- **Base URL:** `{host}/api/v1`. Mọi API cần `Authorization: Bearer {accessToken}` của tài khoản **học sinh**.
- **Thành công:** `{ "success": true, "message": "...", "data": {...}, "timestamp": "..." }`. Các ví dụ dưới đây chỉ ghi phần `data`.
- **Lỗi:** HTTP 4xx/5xx với
  ```json
  { "timestamp": "2026-10-15T09:41:00", "status": 409, "error": "Conflict", "code": 9014,
    "message": "Bạn chưa hoàn thành tất cả các từ của bài tập", "path": "/api/v1/...",
    "data": { "missingVocabularyIds": [2, 4] } }
  ```
  App xử lý theo `code` (mục 7), không theo `message`. `data` chỉ có ở vài lỗi.
- **Thời gian:** chuỗi ISO **không có múi giờ** (`2026-10-15T09:41:00.123456`), là giờ Việt Nam (`Asia/Ho_Chi_Minh`). Đọc như giờ địa phương VN, không cộng/trừ UTC.
- **Trường null:** ở `MinigameRoundResponse`, `QuestionResponse`, `TopicProgressResponse` trường null **không xuất hiện** trong JSON. Parser phải coi "thiếu trường" = `null`.
- **Phân trang:** tham số `page` và `currentPage` trong response đều bắt đầu từ **0**.
- **Enum** (chuỗi):

| Enum | Giá trị |
|---|---|
| `gameType` | `MATCHING_FLASH` (Ghép nghĩa), `LISTEN_CHOOSE` (Nghe chọn từ), `WORD_SCRAMBLE` (Xếp chữ), `FILL_CONTEXT` (Điền từ) |
| `status` của lượt | `IN_PROGRESS`, `COMPLETED` |
| `status` của từ trong danh sách | `NOT_STARTED`, `IN_PROGRESS`, `REPLAY_NEEDED`, `COMPLETED` |
| `learningStatus` (lịch ôn SM-2) | `NEW`, `LEARNING`, `REVIEWING`, `MASTERED` |
| `submissionStatus` | `SUBMITTED`, `LATE`, `GRADED` |

---

## 3. Danh sách API

| # | Method | Đường dẫn | Dùng ở màn |
|---|---|---|---|
| 1 | GET | `/vocabularies/topics/{topicId}/words` | Danh sách từ của topic (tự chơi) |
| 2 | POST | `/vocabularies/minigames/rounds` | Bắt đầu hoặc tiếp tục lượt của một từ |
| 3 | GET | `/vocabularies/minigames/rounds/{roundId}` | Mở lại một lượt |
| 4 | POST | `/vocabularies/minigames/rounds/{roundId}/questions/{questionId}/answer` | Trả lời câu hiện tại |
| 5 | POST | `/vocabularies/minigames/rounds/{roundId}/complete` | Kết thúc lượt, xem kết quả |
| 6 | GET | `/vocabularies/minigames/rounds?vocabularyId=&topicId=&page=&size=` | Lịch sử lượt chơi |
| 7 | GET | `/vocabularies/topics/{topicId}/history` | Thống kê topic |
| 8 | GET | `/student/assignments?status=ALL\|TODO\|SUBMITTED\|GRADED&page=&size=` | Danh sách bài tập mọi khóa học (đã có, thêm `wordCount`) |
| 9 | GET | `/student/courses/{courseId}/assignments/{assignmentId}/vocabulary-progress` | Màn bài tập từ vựng |
| 10 | POST | `/student/courses/{courseId}/assignments/{assignmentId}/submit` | Nộp bài |
| 11 | GET | `/student/courses/{courseId}/assignments/{assignmentId}/my-submission` | Xem bài đã nộp, điểm, nhận xét |

---

## 4. Danh sách từ (API 1 và 9)

Hai màn dùng **cùng một dạng response** (`WordListResponse`) nên dùng chung một widget, khác nhau ở phần header.

### 4.1 Tự chơi theo topic — `GET /vocabularies/topics/{topicId}/words`

```json
{
  "topic": { "topicId": 1, "nameEn": "Daily Life & Routines", "nameVi": "Cuộc sống thường ngày",
             "done": 2, "total": 5, "mastered": 0 },
  "assignment": null,
  "activeAssignments": [
    { "assignmentId": 6, "courseId": 3, "title": "Ôn tập Daily life", "done": 2, "total": 5 }
  ],
  "nextVocabularyId": 3,
  "words": [
    { "vocabularyId": 3, "word": "Commute", "imageUrl": null, "status": "NOT_STARTED" },
    { "vocabularyId": 1, "word": "Routine", "imageUrl": "https://...", "status": "COMPLETED",
      "lastScore": 25, "lastCompletedAt": "2026-10-15T09:41:12.120000", "learningStatus": "LEARNING" }
  ]
}
```

- `topic.done/total`: số từ đã hoàn thành ít nhất một lượt / tổng số từ chơi được của topic. `mastered`: số từ đã thuộc (SM-2).
- `words` **đã được sắp xếp sẵn**: `IN_PROGRESS` → `REPLAY_NEEDED` → `NOT_STARTED` → `COMPLETED`. App giữ nguyên thứ tự.
- Chỉ có **từ chơi được** (đã xuất bản và đủ dữ liệu cho 4 game). Bấm vào bất kỳ từ nào trong danh sách đều bắt đầu được lượt.
- `nextVocabularyId`: từ gợi ý cho nút **"Chơi từ tiếp theo"**; `null` khi đã xong hết.
- `activeAssignments`: bài tập từ vựng **đang mở** của topic này (chưa được chấm, khóa học còn hoạt động). Hiện dòng nhắc "Bạn có bài tập *{title}*: {done}/{total} từ", bấm vào mở màn bài tập (API 9) với `courseId`, `assignmentId`.
- Ở màn này không có `topic.replayNeeded` và không có trạng thái `REPLAY_NEEDED`.
- `404 / 8001`: topic không tồn tại hoặc đã bị tắt.

### 4.2 Bài tập từ vựng — `GET /student/courses/{courseId}/assignments/{assignmentId}/vocabulary-progress`

```json
{
  "topic": { "topicId": 1, "nameEn": "Daily Life & Routines", "nameVi": "Cuộc sống thường ngày",
             "done": 2, "total": 5, "replayNeeded": 1, "mastered": 0 },
  "assignment": { "assignmentId": 6, "title": "Ôn tập Daily life",
                  "assignedAt": "2026-10-15T09:40:58.512000", "deadlineAt": "2027-01-15T23:59:00",
                  "available": true, "canSubmit": false, "submissionStatus": null },
  "activeAssignments": [],
  "nextVocabularyId": 3,
  "words": [
    { "vocabularyId": 3, "word": "Commute", "status": "REPLAY_NEEDED", "lastScore": 0,
      "lastCompletedAt": "2026-10-15T01:32:49.000000" },
    { "vocabularyId": 16, "word": "Breakfast", "status": "NOT_STARTED" },
    { "vocabularyId": 1, "word": "Routine", "status": "COMPLETED", "lastScore": 25 }
  ]
}
```

- **Danh sách từ chốt lúc giáo viên giao bài.** Từ admin thêm vào topic sau đó không thuộc bài. Từ bị ẩn hoặc không còn chơi được thì tự biến mất khỏi bài (`total` giảm).
- **Chỉ lượt hoàn thành sau `assignedAt` mới được tính.** Từ học sinh đã chơi trước khi được giao có trạng thái `REPLAY_NEEDED`: hiện nhãn "Cần chơi lại" và giải thích "Bạn đã chơi từ này trước khi được giao bài, hãy chơi lại để tính vào bài tập".
- Header: thanh tiến độ `done/total`, `replayNeeded` từ cần chơi lại, hạn nộp `deadlineAt` (null = không hạn).
- **Nút Nộp** chỉ bật khi `assignment.canSubmit = true`.
- `assignment.available = false`: topic bị tắt hoặc mọi từ đều bị ẩn. Hiện "Nội dung bài tập tạm thời không khả dụng", khoá nút chơi và nút nộp.
- `assignment.submissionStatus`: `null` (chưa nộp), `SUBMITTED`/`LATE` (đã nộp, còn **nộp lại** được), `GRADED` (đã chấm, không nộp lại được).
- Lỗi: `404 / 9005` bài không tồn tại, không thuộc khóa học hoặc không phải bài từ vựng; `403 / 9007` học sinh không còn trong khóa học; `403 / 9008` khóa học đã bị tắt; `409 / 9013` gói của học sinh không còn đủ cho khóa học.

### 4.3 Danh sách bài tập — `GET /student/assignments`

Đã có từ trước. Bài từ vựng có `moduleType = "VOCABULARY"`, `refId` = id topic, và **`wordCount`** = số từ chốt lúc giao. Bấm vào bài từ vựng mở màn 4.2.

---

## 5. Lượt chơi (API 2–5)

### 5.1 Luồng

```
Bấm từ / "Chơi từ tiếp theo"
  → POST /minigames/rounds {vocabularyId}         (trả lượt mới, hoặc lượt đang dở của từ đó)
  → hiện currentQuestion
  → POST .../questions/{questionId}/answer        (lặp 4 lần; mỗi lần nhận kết quả + nextQuestion)
  → nextQuestion = null → POST .../complete       (điểm, XP, lịch ôn, tiến độ topic)
  → về danh sách từ: GỌI LẠI API 1 hoặc 9 để cập nhật trạng thái
```

- Học sinh thoát giữa chừng thì lượt vẫn `IN_PROGRESS`. Lần sau `POST /minigames/rounds` với cùng `vocabularyId` sẽ **trả lại đúng lượt đó** để chơi tiếp từ câu đang dở (`answered` chứa các câu đã làm).
- Một từ chỉ có một lượt đang dở tại một thời điểm, kể cả khi mở trên hai thiết bị.
- Sau khi `complete`, chơi lại từ đó thì `POST /minigames/rounds` tạo lượt mới.

### 5.2 Bắt đầu lượt — `POST /vocabularies/minigames/rounds`

```json
// request
{ "vocabularyId": 3 }
// response
{ "roundId": 41, "vocabularyId": 3, "word": "Commute", "topicId": 1, "status": "IN_PROGRESS",
  "correctCount": 0, "xpEarned": 0, "durationSeconds": 0, "startedAt": "2026-10-15T10:02:11.402000",
  "answered": [],
  "currentQuestion": {
    "questionId": 161, "position": 1, "gameType": "MATCHING_FLASH",
    "prompt": { "word": "Commute", "ipaTranscription": "/kəˈmjuːt/", "imageUrl": null },
    "options": [ { "key": "A", "text": "Lịch trình, thời gian biểu" },
                 { "key": "B", "text": "Đi lại hằng ngày giữa nhà và nơi làm việc" },
                 { "key": "C", "text": "Bữa sáng" },
                 { "key": "D", "text": "Thói quen hằng ngày, nề nếp sinh hoạt" } ] } }
```

Lỗi: `404 / 8003` từ không tồn tại; `400 / 8016` từ chưa xuất bản hoặc thiếu dữ liệu (không xảy ra với từ lấy từ API 1/9, chỉ khi app giữ danh sách cũ).

### 5.3 Hiển thị từng loại câu

Câu hỏi **không bao giờ chứa đáp án**. `options` chỉ có ở hai game chọn; game gõ chữ có `options = null` (không có trường).

| `gameType` | `prompt` | Hiển thị | App gửi `answer` |
|---|---|---|---|
| `MATCHING_FLASH` | `{word, ipaTranscription, imageUrl}` | Từ, phiên âm, ảnh (có thể null); 4 nghĩa tiếng Việt để chọn | `key` đã chọn: `"A"`..`"D"` |
| `LISTEN_CHOOSE` | `{audioUrl}` | Nút phát audio (tự phát khi mở câu); 4 từ tiếng Anh để chọn | `key` đã chọn |
| `WORD_SCRAMBLE` | `{definitionVi, letters: ["m","o","t",...], wordLengths: [7]}` | Nghĩa tiếng Việt; các ô chữ cái đã xáo để học sinh sắp xếp | Chữ đã ghép, ví dụ `"commute"` |
| `FILL_CONTEXT` | `{sentence: "I ____ to work by bus.", translationVi}` | Câu có chỗ trống `____` và bản dịch; ô nhập chữ | Chữ gõ vào chỗ trống |

- `WORD_SCRAMBLE` với cụm nhiều từ: `letters` là chữ cái của **tất cả các từ nối liền**, `wordLengths` là độ dài từng từ (ví dụ `"take off"` → `wordLengths: [4, 3]`). Dựng các nhóm ô theo `wordLengths`, gửi lên các từ cách nhau một dấu cách: `"take off"`.
- `FILL_CONTEXT`: chỗ trống có thể là dạng biến đổi của từ (`commutes`, `commuted`, `commuting`). Học sinh gõ đúng dạng trong câu.
- Chấm chữ (`WORD_SCRAMBLE`, `FILL_CONTEXT`) không phân biệt hoa thường, bỏ khoảng trắng thừa và coi `’` như `'`. App không cần chuẩn hoá trước khi gửi, chỉ cần không gửi chuỗi rỗng.
- `answer` tối đa 255 ký tự.

### 5.4 Trả lời câu — `POST .../rounds/{roundId}/questions/{questionId}/answer`

```json
// request
{ "answer": "B", "attemptId": "0b7f3c2e-5d6a-4e7b-9f1a-2c3d4e5f6a7b" }
// response
{ "answered": { "questionId": 161, "position": 1, "gameType": "MATCHING_FLASH", "prompt": {...}, "options": [...],
                "answer": "B", "correct": true, "correctAnswer": "B", "xpEarned": 15 },
  "speedBonus": true, "totalXp": 1340, "currentStreak": 6,
  "nextQuestion": { "questionId": 162, "position": 2, "gameType": "LISTEN_CHOOSE",
                    "prompt": { "audioUrl": "https://..." }, "options": [...] } }
```

- **`attemptId`**: app tạo **một UUID mới cho mỗi lần học sinh bấm trả lời** và **giữ nguyên khi gửi lại** do lỗi mạng (mục 8). Tối đa 64 ký tự.
- Sau khi trả lời, hiện ngay đúng/sai (`correct`), đáp án đúng (`correctAnswer`, là `key` với game chọn, là chữ với game gõ) và XP câu đó (`xpEarned`).
- `totalXp`, `currentStreak`: tổng XP và chuỗi ngày học của học sinh sau câu này, cập nhật lên header.
- `nextQuestion = null` sau câu thứ 4 → gọi `complete`.
- Lỗi: `409 / 8015` câu không phải câu hiện tại hoặc đã được trả lời (ví dụ thiết bị khác vừa trả lời): gọi API 3 để lấy lại trạng thái lượt rồi hiện câu đúng. `409 / 8011` lượt đã kết thúc. `404 / 8010` lượt không tồn tại hoặc không phải của học sinh.

**XP mỗi câu đúng:** Ghép nghĩa 10, Nghe chọn từ 10, Xếp chữ 15, Điền từ 20; trả lời trong 3 giây (tính từ lúc câu được gửi, đã trừ 1 giây bù mạng) được thêm 5 (`speedBonus = true`). Câu sai 0 XP. XP được cộng ngay khi trả lời, không đợi `complete`.

### 5.5 Kết thúc lượt — `POST .../rounds/{roundId}/complete`

```json
{ "roundId": 41, "vocabularyId": 3, "word": "Commute", "topicId": 1, "status": "COMPLETED",
  "score": 75, "correctCount": 3, "xpEarned": 45, "durationSeconds": 38,
  "startedAt": "2026-10-15T10:02:11.402000", "completedAt": "2026-10-15T10:02:49.877000",
  "answered": [ { "questionId": 161, "position": 1, "gameType": "MATCHING_FLASH", "answer": "B",
                  "correct": true, "correctAnswer": "B", "xpEarned": 15, "prompt": {...}, "options": [...] } ],
  "learningStatus": "REVIEWING", "nextReviewAt": "2026-10-16T10:02:49.877000",
  "topic": { "topicId": 1, "nameEn": "Daily Life & Routines", "nameVi": "Cuộc sống thường ngày",
             "done": 3, "total": 5, "mastered": 0 } }
```

- Màn kết quả: `score` (0, 25, 50, 75, 100), `correctCount`/4, `xpEarned` của lượt, `durationSeconds`, bảng 4 câu (`answered`), trạng thái học của từ (`learningStatus`) và ngày ôn tiếp (`nextReviewAt`), tiến độ topic (`topic.done/total`, tự chơi).
- `400 / 8012`: chưa trả lời đủ 4 câu. Gọi lại `complete` cho lượt đã kết thúc trả lại đúng kết quả cũ, không tính lại.
- Từ trong **bài tập** được tính khi lượt `COMPLETED` sau `assignedAt`, **bất kể điểm** (kể cả 0). Sau `complete`, nếu đang ở màn bài tập thì gọi lại API 9 để cập nhật `done` và `canSubmit`.

### 5.6 Mở lại lượt — `GET .../rounds/{roundId}`

Cùng dạng response với 5.2 (lượt đang dở: `answered` + `currentQuestion`) hoặc 5.5 không có `topic`/`learningStatus` (lượt đã xong). Dùng khi app khôi phục sau khi bị tắt hoặc sau lỗi `8015`.

---

## 6. Bài tập từ vựng: nộp và xem kết quả (API 10, 11)

### 6.1 Nộp — `POST /student/courses/{courseId}/assignments/{assignmentId}/submit`

- **Không gửi body** (hoặc `{}`). Backend tự kiểm tra và chốt kết quả.
- Thành công: trả `AssignmentSubmissionResponse` với `status = SUBMITTED` (hoặc `LATE` nếu sau hạn). Giáo viên nhận thông báo.
- Được **nộp lại** khi giáo viên chưa chấm (ví dụ chơi lại vài từ để có điểm cao hơn): kết quả chốt lại theo lần nộp mới nhất.

| Lỗi | Khi nào | App làm gì |
|---|---|---|
| `409 / 9014` | Còn từ chưa hoàn thành (sau `assignedAt`) | Đọc `data.missingVocabularyIds`, gọi lại API 9, cuộn tới và tô nổi các từ đó |
| `409 / 9015` | Topic bị tắt hoặc mọi từ bị ẩn | Hiện "Nội dung bài tập tạm thời không khả dụng", gọi lại API 9 |
| `400 / 4001` | Bài đã được chấm (`GRADED`) | Gọi lại API 9 (`canSubmit` đã là `false`) |
| `403 / 9007`, `403 / 9008`, `409 / 9013` | Không còn trong khóa học bị tắt, gói không đủ | Quay về danh sách khóa học, hiện `message` |

### 6.2 Xem bài đã nộp — `GET .../assignments/{assignmentId}/my-submission`

```json
{
  "submission": { "id": 7, "assignmentId": 6, "status": "GRADED", "score": 90,
                  "submittedAt": "2026-10-15T10:05:00", "teacherCommentText": "Tốt lắm",
                  "teacherAudioCommentUrl": null, "commentedAt": "2026-10-15T11:00:00" },
  "result": {
    "moduleType": "VOCABULARY", "completedAt": "2026-10-15T10:05:00", "overallScore": 83, "durationSeconds": 410,
    "vocabularySnapshot": {
      "version": 1, "assignedAt": "2026-10-15T09:40:58", "submittedAt": "2026-10-15T10:05:00",
      "wordCount": 5, "averageScore": 82.5, "totalDurationSeconds": 410,
      "words": [ { "vocabularyId": 3, "word": "Commute", "roundId": 41, "score": 75, "attempts": 2,
                   "wrongGameTypes": ["FILL_CONTEXT"], "completedAt": "2026-10-15T10:02:49" } ] } } }
```

- `submission.score`, `teacherCommentText`, `teacherAudioCommentUrl`, `commentedAt` chỉ có khi `status = GRADED`.
- `result.vocabularySnapshot`: kết quả **chốt lúc nộp**, mỗi từ lấy lượt hoàn thành gần nhất sau khi giao bài: `score` của lượt đó, `attempts` = số lượt đã hoàn thành sau khi giao, `wrongGameTypes` = các game trả lời sai trong lượt đó. Chơi thêm sau khi nộp không làm đổi bản này.
- Bài nộp **cũ** (trước bản mới) không có `vocabularySnapshot`; thay vào đó có `resultId`, `overallScore`, `correctCount`, `totalQuestions`, `durationSeconds`, `xpEarned` của một lượt. App hiện đơn giản: "Điểm lượt chơi: {overallScore}/100".
- `404 / 9006`: chưa nộp.

---

## 7. Lịch sử (API 6, 7)

**Lịch sử lượt** — `GET /vocabularies/minigames/rounds?vocabularyId=3&page=0&size=20` (lọc theo từ), hoặc `?topicId=1` (theo topic), hoặc không lọc. Mới nhất trước. Mỗi phần tử là `MinigameRoundResponse` chỉ có các trường của lượt (`roundId, vocabularyId, word, topicId, status, score, correctCount, xpEarned, durationSeconds, startedAt, completedAt`). Lượt đang dở có `status = IN_PROGRESS` và không có `score`.

**Thống kê topic** — `GET /vocabularies/topics/{topicId}/history`:
```json
{ "topic": { "topicId": 1, "nameEn": "Daily Life & Routines", "nameVi": "Cuộc sống thường ngày",
             "done": 3, "total": 5, "mastered": 1 },
  "averageScore": 62.5, "totalXp": 410,
  "frequentlyWrongWords": [ { "vocabularyId": 2, "word": "Schedule", "wrongAnswers": 4 } ],
  "recentRounds": [ { "roundId": 41, "word": "Commute", "status": "COMPLETED", "score": 75, ... } ] }
```
`averageScore` có thể `null` khi chưa hoàn thành lượt nào. `frequentlyWrongWords` tối đa 5 từ, `recentRounds` tối đa 10 lượt.

---

## 8. Mã lỗi tổng hợp

| HTTP / `code` | Tên | Ở API | Xử lý trên app |
|---|---|---|---|
| 404 / 8001 | `TOPIC_NOT_FOUND` | 1, 7 | Topic bị tắt: quay về danh sách topic |
| 404 / 8003 | `VOCABULARY_NOT_FOUND` | 2 | Gọi lại danh sách từ |
| 404 / 8010 | `MINIGAME_ROUND_NOT_FOUND` | 3, 4, 5 | Bỏ lượt đang giữ, gọi lại danh sách từ |
| 409 / 8011 | `MINIGAME_ROUND_CLOSED` | 4 | Lượt đã kết thúc (thiết bị khác): gọi API 3 hiện kết quả |
| 400 / 8012 | `MINIGAME_ROUND_EMPTY` | 5 | Chưa đủ 4 câu: gọi API 3, hiện câu còn lại |
| 409 / 8015 | `MINIGAME_QUESTION_NOT_CURRENT` | 4 | Gọi API 3, hiện đúng câu hiện tại |
| 400 / 8016 | `VOCABULARY_NOT_PLAYABLE` | 2 | Từ không còn chơi được: gọi lại danh sách từ |
| 404 / 9005 | `ASSIGNMENT_NOT_FOUND` | 9, 10, 11 | Bài bị xoá hoặc không thuộc khóa học: quay về danh sách bài |
| 404 / 9006 | `SUBMISSION_NOT_FOUND` | 11 | Chưa nộp |
| 403 / 9007 | `STUDENT_NOT_IN_COURSE` | 9, 10, 11 | Quay về danh sách khóa học |
| 403 / 9008 | `COURSE_ACCESS_DENIED` | 9, 10, 11 | Khóa học đã bị tắt: quay về danh sách khóa học |
| 409 / 9013 | `STUDENT_PLAN_TOO_LOW` | 9, 10, 11 | Gói hết hạn hoặc thấp hơn gói của khóa học: mời gia hạn |
| 409 / 9014 | `VOCABULARY_ASSIGNMENT_INCOMPLETE` | 10 | `data.missingVocabularyIds` (mục 6.1) |
| 409 / 9015 | `ASSIGNMENT_CONTENT_UNAVAILABLE` | 10 | Mục 6.1 |
| 400 / 4000 | Lỗi validate | 2, 4 | Thiếu `vocabularyId`, `answer` rỗng, thiếu `attemptId` hoặc quá dài: lỗi của app |
| 400 / 4001 | `INVALID_REQUEST` | 10 | Nộp bài đã được chấm |

---

## 9. Mất mạng, gửi lại, nhiều thiết bị

| Tình huống | Backend | App |
|---|---|---|
| Gửi câu trả lời, không nhận được response | Câu đã được chấm và lưu (hoặc chưa, tuỳ lúc đứt mạng) | **Gửi lại đúng request với cùng `attemptId`**. Backend trả lại kết quả đã lưu, không chấm lại, không cộng XP lần hai |
| Gửi lại sau khi lượt đã `COMPLETED` (cùng `attemptId`) | Vẫn trả kết quả đã lưu | Như trên |
| Dùng `attemptId` cũ cho câu khác | `409 / 8015` | Không tái sử dụng `attemptId` giữa các câu |
| `complete` không nhận được response | Lượt đã kết thúc (hoặc chưa) | Gọi lại `complete`: lượt đã xong thì nhận lại kết quả cũ |
| Hai thiết bị cùng bắt đầu một từ | Cả hai nhận **cùng một lượt** | Không cần xử lý riêng |
| Hai thiết bị cùng trả lời một câu | Thiết bị sau nhận `409 / 8015` | Gọi API 3 để đồng bộ |
| App bị tắt giữa lượt | Lượt giữ `IN_PROGRESS` | Lần sau bấm từ đó: `POST /minigames/rounds` trả lại lượt, tiếp tục câu đang dở |

Khuyến nghị: lưu tạm `{roundId, questionId, answer, attemptId}` của câu đang gửi; khi có mạng lại thì gửi lại trước khi cho học sinh làm tiếp.

Thời gian trả lời (để tính thưởng tốc độ) đo trên server từ lúc câu được gửi xuống đến lúc nhận câu trả lời. Gửi lại sau khi mất mạng không làm mất XP đã được tính ở lần nhận đầu tiên.

---

## 10. Checklist kiểm thử cho team mobile

- [ ] Danh sách từ topic: thứ tự, nhãn trạng thái, X/Y, nút "Chơi từ tiếp theo", dòng nhắc bài tập đang mở
- [ ] Chơi đủ 4 game; mỗi game gửi đúng định dạng `answer`; hiện đúng/sai và đáp án sau mỗi câu
- [ ] `WORD_SCRAMBLE` với cụm hai từ (`wordLengths` nhiều phần tử)
- [ ] Thoát giữa lượt rồi vào lại: tiếp tục đúng câu đang dở
- [ ] Màn kết quả: điểm, XP, `learningStatus`, ngày ôn, tiến độ topic
- [ ] Màn bài tập: X/Y, "Cần chơi lại", nút Nộp theo `canSubmit`, hạn nộp
- [ ] Nộp thiếu từ (9014) tô nổi đúng các từ; topic bị tắt (9015)
- [ ] Nộp lại trước khi chấm; bài đã chấm không nộp được
- [ ] Xem bài đã nộp: bảng từng từ; bài nộp cũ hiện điểm lượt chơi
- [ ] Bật chế độ máy bay giữa lúc gửi câu trả lời, tắt rồi gửi lại cùng `attemptId`: không cộng XP hai lần
- [ ] Hai thiết bị cùng tài khoản chơi một từ
- [ ] Thời gian hiển thị đúng giờ Việt Nam
