# Thiết kế kỹ thuật: Mini-game theo từ và bài tập từ vựng

Tài liệu kỹ thuật cho phần **[Mới]** trong [minigame_assignment_business.md](minigame_assignment_business.md). Nghiệp vụ (quy tắc, ví dụ, trạng thái) xem ở tài liệu đó; tài liệu này chỉ mô tả **thay đổi database, entity, API, DTO, service** và thứ tự triển khai.

Ký hiệu: 🆕 tạo mới · ✏️ sửa · 🗑️ xoá.

**Quyết định:** **bỏ hẳn luồng mini-game cũ** (lượt theo topic, app tự chấm). Backend và app mobile phát hành cùng lúc; app bản cũ không còn chơi mini-game được. Dữ liệu cũ (lượt chơi, bài nộp) **giữ để xem lại**.

---

## 1. Tổng quan

| Phần | Hiện tại | Sau khi làm |
|---|---|---|
| Lượt chơi | Theo **topic**, một loại game, số câu tuỳ ý | Theo **một từ**, đủ 4 câu do backend tạo; loại game nằm ở từng câu |
| Chấm câu | App gửi `isCorrect` | Backend chấm từ `answer`; app không biết đáp án trước khi trả lời |
| Thời gian trả lời | App gửi `durationSeconds` | Backend tính từ `issued_at` → `answered_at` |
| SM-2 | Cập nhật sau mỗi câu (đúng = 4, sai = 0) | Cập nhật một lần khi xong lượt, mức theo số câu đúng (4/4 → 5 … 0/4 → 0) |
| Bài tập từ vựng | Nộp một `roundId` của topic | Danh sách từ chốt lúc giao; nộp khi xong mọi từ; backend tự chụp kết quả |
| Ghi từng câu trả lời | `POST /minigames/submit` + bảng `minigame_results` | Bảng `minigame_round_questions`; API `submit` và lịch sử `minigame-results` bị xoá |
| Trạng thái từ | Không có | Tính lúc đọc: `NOT_STARTED`, `IN_PROGRESS`, `COMPLETED`, `REPLAY_NEEDED` |

---

## 2. Database (Flyway)

Migration hiện tại mới nhất là `V81`. Bốn migration mới:

### V82__minigame_word_rounds.sql ✏️ `minigame_rounds`

```sql
-- Lượt kiểu cũ đang dở không chơi tiếp được nữa (API cũ bị xoá): gỡ khỏi minigame_results rồi xoá.
UPDATE minigame_results SET round_id = NULL
WHERE round_id IN (SELECT id FROM minigame_rounds WHERE status = 'IN_PROGRESS');
DELETE FROM minigame_rounds WHERE status = 'IN_PROGRESS';

-- Loại game chuyển xuống từng câu (minigame_round_questions). Loại game của lượt cũ vẫn còn trong minigame_results.
ALTER TABLE minigame_rounds DROP CONSTRAINT chk_minigame_rounds_game_type;
ALTER TABLE minigame_rounds DROP COLUMN game_type;

-- Lượt mới luôn có từ; lượt cũ (đã COMPLETED, trước V82) để NULL và chỉ dùng để xem lại bài nộp cũ.
ALTER TABLE minigame_rounds ADD COLUMN vocabulary_id BIGINT REFERENCES vocabulary(id);

-- Tiến độ và trạng thái từ: tìm lượt của học viên theo topic, theo từ, theo lúc hoàn thành.
CREATE INDEX idx_minigame_rounds_student_topic_word
    ON minigame_rounds (student_id, topic_id, vocabulary_id, completed_at);
-- V154 bỏ topic_id (chủ đề lấy qua vocabulary.topic_id) và thay index này bằng (student_id, vocabulary_id, completed_at).
-- Mỗi từ chỉ có một lượt dở dang cho mỗi học viên (chống hai thiết bị cùng tạo lượt).
CREATE UNIQUE INDEX uk_minigame_rounds_open_word
    ON minigame_rounds (student_id, vocabulary_id) WHERE status = 'IN_PROGRESS';
```

### V83__minigame_round_questions.sql 🆕 `minigame_round_questions`

```sql
CREATE TABLE minigame_round_questions (
    id              BIGSERIAL PRIMARY KEY,
    round_id        BIGINT      NOT NULL REFERENCES minigame_rounds(id) ON DELETE CASCADE,
    position        SMALLINT    NOT NULL,              -- 1..4, theo thứ tự game
    game_type       VARCHAR(32) NOT NULL,
    prompt          JSONB       NOT NULL,              -- nội dung hiển thị (mục 5)
    options         JSONB,                             -- lựa chọn có khoá; NULL với game gõ chữ
    expected_answer VARCHAR(255) NOT NULL,             -- KHÔNG BAO GIỜ trả cho app
    answer          VARCHAR(255),
    is_correct      BOOLEAN,
    xp_earned       SMALLINT    NOT NULL DEFAULT 0,
    attempt_id      VARCHAR(64),
    issued_at       TIMESTAMP   NOT NULL,              -- lúc câu được phát cho app
    answered_at     TIMESTAMP,
    CONSTRAINT uk_round_question_position UNIQUE (round_id, position),
    CONSTRAINT uk_round_question_attempt UNIQUE (round_id, attempt_id),
    CONSTRAINT chk_round_question_game_type
        CHECK (game_type IN ('MATCHING_FLASH', 'LISTEN_CHOOSE', 'WORD_SCRAMBLE', 'FILL_CONTEXT'))
);
```

### V84__vocabulary_assignment_word_list.sql ✏️ `assignments`

```sql
ALTER TABLE assignments ADD COLUMN vocabulary_ids JSONB;         -- id từ chốt lúc giao (bài VOCABULARY)
ALTER TABLE assignments ADD COLUMN content_updated_at TIMESTAMP; -- thời điểm giao bài
UPDATE assignments SET content_updated_at = created_at;
ALTER TABLE assignments ALTER COLUMN content_updated_at SET NOT NULL;

-- Mọi bài VOCABULARY đã có chuyển sang luồng mới: chốt danh sách từ đang xuất bản của topic.
UPDATE assignments a SET vocabulary_ids = (
    SELECT COALESCE(jsonb_agg(v.id ORDER BY v.id), '[]'::jsonb)
    FROM vocabulary v WHERE v.topic_id = a.ref_id AND v.status = 'PUBLISHED')
WHERE a.module_type = 'VOCABULARY';
```
Bài nộp cũ của các bài này vẫn giữ `result_ref_id` (lượt cũ) để xem và chấm; nếu chưa chấm và học viên nộp lại thì nộp theo luồng mới.

### V85__assignment_submission_snapshot.sql ✏️ `assignment_submissions`

```sql
ALTER TABLE assignment_submissions ADD COLUMN result_snapshot JSONB;  -- bản chụp lúc nộp (bài từ vựng mới)
```
`result_ref_id` đã cho phép `NULL`; bài nộp từ vựng mới để `NULL`. Bài nộp từ vựng cũ: `result_ref_id` có giá trị, `result_snapshot` là `NULL`.

---

## 3. Entity và enum

| Loại | Tên | Thay đổi |
|---|---|---|
| ✏️ Entity | `MinigameRound` | Thêm `@ManyToOne Vocabulary vocabulary` (cột nullable chỉ vì lượt cũ; lượt mới luôn có); **xoá `gameType`** |
| 🆕 Entity | `MinigameRoundQuestion` | Ánh xạ bảng `minigame_round_questions`; `prompt`, `options` dùng `@JdbcTypeCode(SqlTypes.JSON)` kiểu `JsonNode` (giống `LearnerProgressSnapshot`) |
| ✏️ Entity | `Assignment` | Thêm `List<Long> vocabularyIds` (`@JdbcTypeCode(SqlTypes.JSON)`), `LocalDateTime contentUpdatedAt` |
| ✏️ Entity | `AssignmentSubmission` | Thêm `JsonNode resultSnapshot` |
| 🗑️ Entity | `MinigameResult` + `MinigameResultRepository` | Xoá khỏi code. Bảng `minigame_results` đã được drop ở `V143__drop_unused_tables.sql` |
| — | `StudentVocabularyProgress` | Không đổi cột; đổi cách cập nhật (mục 6) |
| 🆕 Enum | `WordStatus` | `NOT_STARTED`, `IN_PROGRESS`, `COMPLETED`, `REPLAY_NEEDED` |

Repository:

| Repository | Thay đổi |
|---|---|
| ✏️ `MinigameRoundRepository` | `findOpenRound(studentId, vocabularyId)`; `summarizeWords(studentIds, topicId, cutoff)` trả `WordRoundSummary` theo học viên và từ (mục 7.2; một học viên hoặc cả khóa học cùng một query); `findCompletedAfter(studentId, vocabularyIds, cutoff)` cho bản chụp; lịch sử lượt theo từ/topic (phân trang) |
| 🆕 `MinigameRoundQuestionRepository` | `findByRoundIdOrderByPosition`, `findByRoundIdAndAttemptId`, `findLatestCompletedRoundQuestions(...)` cho bản chụp |
| ✏️ `VocabularyRepository` | `findPublishedPlayableByTopic(topicId)`; `findByIdInAndStatus(ids, PUBLISHED)`; chọn từ gây nhiễu `findDistractors(topicId, excludeId, cefrLevel, limit)` |
| ✏️ `AssignmentRepository` | `findOpenVocabularyAssignmentsForTopic(studentId, topicId)` (cho dòng nhắc ở màn topic) |

---

## 4. API

### 4.1 Tạo mới 🆕

Tất cả trả `ApiResponse<T>` như hiện tại.

| Method | Đường dẫn | Ai gọi | Mục đích |
|---|---|---|---|
| POST | `/api/v1/vocabularies/minigames/rounds` | Học viên | Bắt đầu lượt cho một từ; nếu đang có lượt dở thì trả lại lượt đó (cùng đường dẫn với API cũ; body đổi từ `{topicId, gameType}` sang `{vocabularyId}`) |
| GET | `/api/v1/vocabularies/minigames/rounds/{roundId}` | Học viên | Xem/tiếp tục lượt: câu đã trả lời + câu hiện tại (cùng đường dẫn với API cũ, response đổi) |
| POST | `/api/v1/vocabularies/minigames/rounds/{roundId}/questions/{questionId}/answer` | Học viên | Trả lời câu hiện tại |
| POST | `/api/v1/vocabularies/minigames/rounds/{roundId}/complete` | Học viên | Kết thúc lượt (đủ 4 câu): điểm, SM-2, thống kê topic (cùng đường dẫn với API cũ, response đổi) |
| GET | `/api/v1/vocabularies/minigames/rounds?vocabularyId=&topicId=&page=&size=` | Học viên | Lịch sử lượt (theo từ hoặc theo topic) |
| GET | `/api/v1/vocabularies/topics/{topicId}/words` | Học viên | Danh sách từ của topic, trạng thái chung (`mode = TOPIC`) + bài tập đang mở |
| GET | `/api/v1/vocabularies/topics/{topicId}/history` | Học viên | Thống kê topic: đã hoàn thành/tổng, đã thuộc, điểm TB, tổng XP, từ hay sai |
| GET | `/api/v1/student/courses/{courseId}/assignments/{assignmentId}/vocabulary-progress` | Học viên | Danh sách từ của bài (`mode = ASSIGNMENT`), có `canSubmit` |
| GET | `/api/v1/teacher/courses/{courseId}/assignments/{assignmentId}/vocabulary-progress` | Giáo viên | Tiến độ X/Y của từng học viên chưa nộp |

**Bắt đầu lượt**
```http
POST /api/v1/vocabularies/minigames/rounds
{ "vocabularyId": 41 }
```
```json
{ "roundId": 900, "vocabularyId": 41, "word": "luggage", "topicId": 3,
  "status": "IN_PROGRESS", "startedAt": "2026-10-15T10:00:00",
  "answered": [],
  "currentQuestion": {
    "questionId": 3601, "position": 1, "gameType": "MATCHING_FLASH",
    "prompt": { "word": "luggage", "imageUrl": "https://..." },
    "options": [ {"key": "A", "text": "hành lý"}, {"key": "B", "text": "vé máy bay"},
                 {"key": "C", "text": "hộ chiếu"}, {"key": "D", "text": "khách sạn"} ] } }
```

**Trả lời câu**
```http
POST /api/v1/vocabularies/minigames/rounds/900/questions/3601/answer
{ "answer": "A", "attemptId": "6f1c...e2" }
```
```json
{ "answered": { "questionId": 3601, "position": 1, "gameType": "MATCHING_FLASH", "prompt": {...}, "options": [...],
                "answer": "A", "correct": true, "correctAnswer": "A", "xpEarned": 15 },
  "speedBonus": true, "totalXp": 1240, "currentStreak": 5,
  "nextQuestion": { "questionId": 3602, "position": 2, "gameType": "LISTEN_CHOOSE", "prompt": {...}, "options": [...] } }
```
`nextQuestion = null` sau câu thứ 4 → app gọi `complete`.

**Kết thúc lượt**
```json
{ "roundId": 900, "vocabularyId": 41, "word": "luggage", "topicId": 3, "status": "COMPLETED",
  "score": 75, "correctCount": 3, "xpEarned": 45, "durationSeconds": 38,
  "answered": [ {"position": 1, "gameType": "MATCHING_FLASH", "correct": true, "xpEarned": 15, ...}, ... ],
  "learningStatus": "REVIEWING", "nextReviewAt": "2026-10-16T10:00:38",
  "topic": { "topicId": 3, "nameEn": "Travel", "done": 6, "total": 10, "mastered": 2 } }
```

**Danh sách từ** (cùng một dạng cho cả hai màn)
```json
{ "topic": { "topicId": 3, "nameEn": "Travel", "done": 2, "total": 10, "replayNeeded": 4, "mastered": 1 },
  "assignment": { "assignmentId": 5, "title": "Unit 3", "assignedAt": "2026-10-15T10:00:00",
                  "deadlineAt": "2026-10-20T23:59:00", "available": true, "canSubmit": false,
                  "submissionStatus": null },
  "activeAssignments": [],
  "nextVocabularyId": 41,
  "words": [ { "vocabularyId": 41, "word": "luggage", "imageUrl": "...", "status": "IN_PROGRESS",
               "lastScore": 75, "lastCompletedAt": "2026-10-12T09:00:00", "learningStatus": "REVIEWING" } ] }
```
- Màn topic (tự chơi): `assignment = null`, không có `topic.replayNeeded`; `activeAssignments = [{assignmentId, courseId, title, done, total}]` cho dòng nhắc.
- `words` đã sắp xếp: `IN_PROGRESS` → `REPLAY_NEEDED` → `NOT_STARTED` → `COMPLETED`.

**Tiến độ cho giáo viên**
```json
{ "assignmentId": 5, "total": 10,
  "students": [ { "studentId": 7, "fullName": "Lê Thu Hà", "done": 6, "replayNeeded": 1,
                  "submissionStatus": null, "lastPlayedAt": "2026-10-16T20:11:00" } ] }
```

### 4.2 Sửa ✏️

| API | Thay đổi |
|---|---|
| `POST /api/v1/student/courses/{courseId}/assignments/{assignmentId}/submit` | Bài `VOCABULARY`: **không cần `resultRefId`**. Backend kiểm tra đủ từ → tạo `resultSnapshot`. Bài phát âm/luyện nói giữ nguyên |
| `GET .../assignments/{assignmentId}/my-submission` và `GET /teacher/.../submissions/{submissionId}` | `SubmissionResultResponse` thêm `vocabularySnapshot` khi bài nộp có `resultSnapshot`; bài nộp cũ vẫn hiện điểm, số câu đúng, thời gian, XP của lượt cũ (bỏ `gameType`) |
| `POST`/`PUT /api/v1/teacher/courses/{courseId}/assignments` | Bài `VOCABULARY`: kiểm tra topic chơi được (mục 5.3), chốt `vocabularyIds`, đặt `contentUpdatedAt`. Đổi topic (khi chưa có bài nộp) thì chốt lại cả hai. `AssignmentResponse` thêm `wordCount` |
| Admin: tạo/sửa/xuất bản từ (`/api/v1/vocabulary`) | `VocabularyResponse` thêm `playable` và `missingForGames` (thiếu nghĩa, audio, câu ví dụ) để admin thấy cảnh báo |

### 4.3 Xoá 🗑️

| API | Thay thế bằng |
|---|---|
| `POST /api/v1/vocabularies/minigames/submit` (app gửi `isCorrect`) | `POST /minigames/rounds/{roundId}/questions/{questionId}/answer` |
| `GET /api/v1/gamification/minigame-results`, `GET /api/v1/gamification/minigame-results/{id}` | `GET /minigames/rounds?...` (lịch sử theo lượt), `GET /topics/{topicId}/history` |

Các API Flashcard (`/gamification/vocabulary-reviews/*`), tiến độ từ, daily mission giữ nguyên.

---

## 5. Tạo câu hỏi và chấm

### 5.1 Nội dung câu (`prompt`, `options`, `expected_answer`)

| Game | `prompt` | `options` | `expected_answer` | App gửi `answer` |
|---|---|---|---|---|
| `MATCHING_FLASH` | `{word, imageUrl}` | 4 nghĩa `{key, text}`, xáo | khoá của nghĩa đúng | `"A".."D"` |
| `LISTEN_CHOOSE` | `{audioUrl}` | 4 từ `{key, text}`, xáo | khoá của từ đúng | `"A".."D"` |
| `WORD_SCRAMBLE` | `{definitionVi, letters: ["g","a","l",...], wordLengths: [7]}` | `null` | `word` | chữ đã xếp |
| `FILL_CONTEXT` | `{sentence: "I lost my ____ at the airport.", translationVi}` | `null` | chữ đã khoét trong câu | chữ gõ vào |

- Khoá `A..D` gán sau khi xáo, mỗi câu một thứ tự riêng.
- `audioUrl` là URL audio của từ (US, không có thì UK). Tên file có thể chứa chữ của từ; chấp nhận vì mỗi lượt là một từ và response của lượt đã có `word` (câu 1 cũng hiện từ), nên không lộ thêm đáp án.

### 5.2 Chấm

```java
boolean correct = switch (question.getGameType()) {
    case MATCHING_FLASH, LISTEN_CHOOSE -> answer.equals(question.getExpectedAnswer());
    case WORD_SCRAMBLE, FILL_CONTEXT   -> normalize(answer).equals(normalize(question.getExpectedAnswer()));
};
// normalize: trim, lowercase (Locale.ROOT), gộp khoảng trắng, đổi ’ thành '
```

### 5.3 Điều kiện chơi được

Một từ chơi được khi có `definitionVi`, có `audioUsUrl` hoặc `audioUkUrl`, và có ít nhất một câu trong `exampleSentencesJson` chứa từ (khớp cả dạng biến đổi: regex `\b{word}(s|es|ed|d|ing)?\b`, không phân biệt hoa thường; với từ kết thúc bằng phụ âm nhân đôi thì thêm dạng gấp đôi). Topic chơi được khi có **ít nhất 4 từ chơi được**. Từ gây nhiễu: cùng topic trước, thiếu thì cùng `cefrLevel` topic khác, bỏ nghĩa trùng.

---

## 6. XP và SM-2

| Việc | Thay đổi |
|---|---|
| XP mỗi câu | Giữ bảng hiện tại (`calculateXp`), nhưng `duration = answered_at − issued_at` (giây) **trừ 1 giây** bù độ trễ mạng; ≤ 3 giây thì +5 |
| Cộng XP, streak | Ngay khi trả lời câu (như hiện tại), trong cùng transaction với ghi câu trả lời |
| SM-2 | Gọi **một lần** trong `complete`: mức = `{4:5, 3:4, 2:3, 1:1, 0:0}[correctCount]`, rồi dùng `applySmTwoAlgorithm` hiện có |
| Trạng thái từ (SM-2) | Sửa: mức < 3 → `LEARNING` (hiện chỉ mức 0); bỏ quy tắc cũ "đúng 3 câu → MASTERED" của luồng mới |
| Learning event | `minigameRoundCompleted`: bỏ `gameType`, thêm `vocabularyId`. Đã kiểm tra: không consumer nào đọc `gameType`; `LearnerProfileService` chỉ đọc điểm và `totalQuestions` (luôn = 4 → độ tin cậy 0,4) |

Tách `calculateXp`, `updateStreakLogic`, `applySmTwoAlgorithm` khỏi `GameficationService` sang `XpCalculator` và `SpacedRepetition`; Flashcard và mini-game dùng chung `SpacedRepetition`.

---

## 7. Service

### 7.1 Danh sách

| Service | Thay đổi |
|---|---|
| ✏️ `MinigameRoundService` | **Viết lại**: start/resume theo từ, answer, complete, history. Khoá lượt `FOR UPDATE` khi trả lời và khi complete |
| 🆕 `MinigameQuestions` | Tạo 4 câu khi bắt đầu lượt (mục 5), ném `VOCABULARY_NOT_PLAYABLE` nếu thiếu dữ liệu; `isCorrect` chấm câu trả lời; `missingForGames` cho cảnh báo admin |
| 🆕 `XpCalculator`, `SpacedRepetition` | Lớp static tách từ `GameficationService` (mục 6); Flashcard và mini-game dùng chung |
| 🆕 `TopicProgressService` | Danh sách từ (trạng thái, sắp xếp, `nextVocabularyId`, mục 7.2), tiến độ topic, lịch sử topic |
| 🆕 `VocabularyAssignmentService` | Chốt danh sách từ khi giao/đổi topic; tiến độ học viên và giáo viên; kiểm tra và tạo bản chụp khi nộp |
| ✏️ `AssignmentService` | `create`/`update` gọi `VocabularyAssignmentService` cho bài `VOCABULARY`; đổi `refId` thì cập nhật `contentUpdatedAt` |
| ✏️ `AssignmentSubmissionService` | `submitAssignment`: bài từ vựng không `validateResult`; kiểm tra đủ từ và tạo snapshot |
| ✏️ `AssignmentReferenceService` | `validateResult`: bài `VOCABULARY` không nhận kết quả đơn; `describeResult(submission)`: đọc `resultSnapshot`, không có thì đọc lượt cũ (không còn `gameType`). Kiểm tra topic chơi được nằm ở `VocabularyAssignmentService.fixWords` |
| ✏️ `GameficationService` | Xoá `procesGameSubmit`, `processMinigameSubmit`, `updateVocabularyProgressFromMinigame`, `getMinigameResults`, `getMinigameResult`; Flashcard dùng `SpacedRepetition` |
| ✏️ `MiniGameController`, `StudentGamificationController` | Đổi endpoint theo mục 4; xoá `submit` và `minigame-results*` |
| ✏️ `LearningActivityEvents` | Payload thêm `vocabularyId` |
| 🆕 `constant/MinigameConstants` | Hằng số dùng chung: số câu, khoá lựa chọn, XP, thưởng tốc độ, bù độ trễ mạng, lịch sử, tham số SM-2 |
| 🆕 `util/TextUtils` | `isBlank`, `normalize` (bỏ phân biệt hoa thường, khoảng trắng thừa, dấu nháy cong) |

### 7.2 Tính trạng thái từ

Hai query cho mỗi lần mở màn:
1. Từ của danh sách (**từ đang chơi được**: đã xuất bản và `missingForGames` rỗng): `TOPIC` → các từ đó của topic; `ASSIGNMENT` → `findByIdInAndStatus(assignment.vocabularyIds, PUBLISHED)` rồi lọc chơi được. Tiến độ topic (`progress`, ở kết quả lượt và lịch sử topic) tính trên cùng danh sách `TOPIC`.
2. Tổng hợp lượt theo từ (lượt cũ có `vocabulary_id NULL` tự bị loại):
```sql
SELECT r.vocabulary.id                                                                 AS vocabularyId,
       MAX(CASE WHEN r.status = 'COMPLETED' AND r.completedAt > :cutoff THEN r.completedAt END) AS completedAfterCutoff,
       MAX(CASE WHEN r.status = 'COMPLETED' THEN r.completedAt END)                    AS lastCompletedAt,
       SUM(CASE WHEN r.status = 'IN_PROGRESS' THEN 1 ELSE 0 END)                       AS openRounds
FROM MinigameRound r
WHERE r.student.id = :studentId AND r.topic.id = :topicId AND r.vocabulary IS NOT NULL
GROUP BY r.vocabulary.id
```
`cutoff` = `assignment.contentUpdatedAt` (chế độ `ASSIGNMENT`) hoặc `'-infinity'`/thời điểm rất sớm (chế độ `TOPIC`). Điểm lượt gần nhất lấy bằng query thứ ba theo `completedAt` lớn nhất (chỉ cho các từ có `lastCompletedAt`).

```java
static WordStatus status(WordRoundSummary row, boolean hasCutoff) {
    if (row.completedAfterCutoff() != null)  return COMPLETED;
    if (row.openRounds() > 0)                return IN_PROGRESS;
    if (hasCutoff && row.lastCompletedAt() != null) return REPLAY_NEEDED;
    return NOT_STARTED;
}
```
`available = topic.isActive && !words.isEmpty()`; `canSubmit = available && mọi từ COMPLETED && bài chưa được chấm`.

### 7.3 Nộp bài từ vựng

Trong `submitAssignment` (đã khoá dòng `assignments` `FOR UPDATE`, nên tuần tự với chấm bài):
1. `requireActiveStudent`.
2. Tính lại danh sách và trạng thái (7.2). Không `available` → `ASSIGNMENT_CONTENT_UNAVAILABLE`. Còn từ chưa `COMPLETED` → `VOCABULARY_ASSIGNMENT_INCOMPLETE` kèm `data.missingVocabularyIds`.
3. Tạo `resultSnapshot` từ **lượt hoàn thành gần nhất sau mốc** của mỗi từ:
```json
{ "version": 1, "assignedAt": "2026-10-15T10:00:00", "submittedAt": "2026-10-17T21:00:00",
  "wordCount": 10, "averageScore": 82.5, "totalDurationSeconds": 410,
  "words": [ { "vocabularyId": 41, "word": "luggage", "roundId": 910, "score": 75,
               "attempts": 2, "wrongGameTypes": ["FILL_CONTEXT"], "completedAt": "2026-10-16T20:11:00" } ] }
```
4. Lưu submission (`SUBMITTED`/`LATE`, `resultRefId = null`), gửi thông báo cho giáo viên như hiện tại.

---

## 8. DTO

| Loại | Tên | Trường chính |
|---|---|---|
| ✏️ Request | `MinigameRoundStartRequest` | Bỏ `topicId`, `gameType`; thêm `vocabularyId` (`@NotNull`) |
| 🆕 Request | `QuestionAnswerRequest` | `answer` (`@NotBlank`, ≤ 255), `attemptId` (`@NotBlank`, ≤ 64) |
| ✏️ Response | `MinigameRoundResponse` | Một DTO cho mọi màn của lượt: các trường của lượt; khi chơi thêm `answered`, `currentQuestion`; khi kết thúc thêm `learningStatus`, `nextReviewAt`, `topic`; trong lịch sử chỉ có các trường của lượt (trường null không xuất hiện trong JSON) |
| 🆕 Response | `QuestionResponse` | `questionId, position, gameType, prompt, options` (JSON như đã lưu); `answer, correct, correctAnswer, xpEarned` chỉ có sau khi trả lời |
| 🆕 Response | `AnswerResultResponse` | `answered: QuestionResponse, speedBonus, totalXp, currentStreak, nextQuestion` |
| 🆕 Response | `TopicProgressResponse` | `topicId, nameEn, nameVi, done, total, replayNeeded (chỉ màn bài tập), mastered` — dùng ở danh sách từ, kết quả lượt, lịch sử topic |
| 🆕 Response | `WordListResponse` | `topic: TopicProgressResponse, assignment, activeAssignments, nextVocabularyId, words: List<Item>`; `Item` lồng bên trong: `vocabularyId, word, imageUrl, status, lastScore, lastCompletedAt, learningStatus` |
| 🆕 Response | `ActiveAssignmentResponse` | `assignmentId, courseId, title, done, total` |
| 🆕 Response | `TopicHistoryResponse` | `topic: TopicProgressResponse, averageScore, totalXp, frequentlyWrongWords, recentRounds: List<MinigameRoundResponse>` |
| 🆕 Response | `WrongWordResponse` (record) | `vocabularyId, word, wrongAnswers`; query JPQL tạo trực tiếp |
| ✏️ Response | `WordListResponse.Assignment` (lồng) | `assignmentId, title, assignedAt, deadlineAt, available, canSubmit, submissionStatus` |
| 🆕 Response | `ActiveAssignmentResponse` | `assignmentId, courseId, title, done, total` |
| 🆕 Response | `TopicHistoryResponse` | `completedWords, totalWords, masteredWords, averageScore, totalXp, frequentlyWrongWords, recentRounds` |
| 🆕 Response | `VocabularyAssignmentProgressResponse` | `assignmentId, total, students: List<Student>` |
| 🆕 Response | `VocabularyAssignmentProgressResponse.Student` (lồng) | `studentId, fullName, done, replayNeeded, submissionStatus, lastPlayedAt` |
| — | (không có DTO) | `resultSnapshot` trả nguyên dạng `JsonNode` trong `SubmissionResultResponse.vocabularySnapshot` (mục 7.3) |
| ✏️ Request | `AssignmentSubmissionRequest` | `resultRefId` thành không bắt buộc (vẫn bắt buộc với phát âm, luyện nói — kiểm tra trong service) |
| ✏️ Response | `SubmissionResultResponse` | Thêm `vocabularySnapshot`; **xoá `gameType`** |
| ✏️ Response | `AssignmentResponse` | Thêm `wordCount` (bài từ vựng) |
| ✏️ Response | `VocabularyResponse` | Thêm `playable`, `missingForGames` |
| 🗑️ | `MinigameSubmitRequest`, `MinigameSubmitResponse`, `MinigameResultDetailResponse` | Xoá cùng API cũ |

---

## 9. Mã lỗi

| Mã | Tên | HTTP | Khi nào |
|---|---|---|---|
| 8015 | `MINIGAME_QUESTION_NOT_CURRENT` | 409 | Trả lời câu không phải câu hiện tại, hoặc câu đã có kết quả (khác `attemptId`) |
| 8016 | `VOCABULARY_NOT_PLAYABLE` | 400 | Bắt đầu lượt cho từ thiếu dữ liệu hoặc chưa xuất bản |
| 8017 | `TOPIC_NOT_PLAYABLE` | 400 | Giao bài với topic dưới 4 từ chơi được |
| 9014 | `VOCABULARY_ASSIGNMENT_INCOMPLETE` | 409 | Nộp khi còn từ chưa hoàn thành; `data.missingVocabularyIds` |
| 9015 | `ASSIGNMENT_CONTENT_UNAVAILABLE` | 409 | Topic bị tắt hoặc mọi từ đã chốt đều bị ẩn |

Sửa mã có sẵn: `MINIGAME_ROUND_EMPTY` (8012) đổi thông báo thành "Lượt chơi chưa trả lời đủ 4 câu" và dùng khi `complete` thiếu câu. `MINIGAME_ROUND_NOT_FOUND` (8010), `MINIGAME_ROUND_CLOSED` (8011) giữ nguyên.

`AppException` cần thêm trường `data` (tuỳ chọn) để handler đưa vào `ErrorResponse.data`, dùng cho `missingVocabularyIds`.

---

## 10. Đồng thời, retry, tương thích

| Tình huống | Xử lý |
|---|---|
| Mất mạng, gửi lại câu trả lời | Cùng `attemptId` → trả lại `AnswerResultResponse` đã lưu, không cộng XP lần hai (`uk_round_question_attempt`) |
| Gửi lại `complete` | Lượt đã `COMPLETED` → trả lại kết quả cũ, không chạy SM-2 lần hai |
| Hai thiết bị cùng bắt đầu một từ | Bắt đầu lượt khoá dòng `users` của học viên (`findByIdForUpdate`) nên chạy tuần tự; thiết bị thứ hai nhận lại lượt đang dở. `uk_minigame_rounds_open_word` là lớp chặn cuối ở DB |
| Hai thiết bị cùng trả lời một câu | Khoá lượt `FOR UPDATE`; thiết bị sau nhận `8015` (hoặc kết quả cũ nếu cùng `attemptId`) |
| Nộp lại khi giáo viên đang chấm | Cả hai khoá dòng `assignments` `FOR UPDATE` (đã có); nộp sau khi đã `GRADED` bị từ chối |
| Lượt cũ đang dở lúc nâng cấp | Bị xoá ở V82 (không chơi tiếp được) |
| Lượt cũ đã hoàn thành | Giữ (`vocabulary_id NULL`), không tính cho trạng thái từ hay bài tập; chỉ dùng để xem bài nộp cũ |
| Bài nộp từ vựng cũ | Xem và chấm qua `resultRefId` như hiện tại; nộp lại (khi chưa chấm) đi theo luồng mới, thay bằng snapshot |
| App bản cũ | Không còn chơi mini-game được (API cũ bị xoá); phát hành app mới cùng lúc với backend |

---

## 11. Test

| Nhóm | Trường hợp |
|---|---|
| Chấm | Mỗi game đúng/sai; chuẩn hoá chữ (hoa thường, khoảng trắng, `’`); Điền vào câu với dạng biến đổi |
| Tạo câu | Đủ 4 câu đúng thứ tự; từ gây nhiễu không trùng nghĩa; từ thiếu dữ liệu → `8016`; topic < 4 từ |
| Lượt | Resume trả đúng câu cũ; trả lời sai thứ tự → `8015`; retry cùng `attemptId`; complete thiếu câu → `8012`; complete hai lần |
| XP/SM-2 | Thưởng tốc độ theo giờ server; bảng mức nhớ 4/4…0/4; mức 1 đưa từ về `LEARNING`; ví dụ "luggage" trong tài liệu nghiệp vụ |
| Trạng thái | Lượt bắt đầu trước, xong sau mốc → `COMPLETED`; chỉ có lượt trước mốc → `REPLAY_NEEDED`; chế độ `TOPIC` không bao giờ `REPLAY_NEEDED`; hai bài cùng topic khác mốc |
| Bài tập | Admin thêm từ → không vào bài; ẩn từ → rời bài; hiện lại → lượt cũ vẫn tính; đổi topic → chốt lại và đặt lại mốc; topic tắt → `9015`; nộp thiếu → `9014` kèm danh sách; nộp lại khi chưa chấm |
| Nâng cấp dữ liệu | V82 xoá lượt cũ đang dở, giữ lượt cũ đã xong; bài nộp cũ vẫn xem được; nộp lại bài có bài nộp cũ đi theo luồng mới |
| Tích hợp (Postgres) | Unique index lượt dở; query `summarizeWords`; V82 trên dữ liệu có lượt cũ; V84 chốt từ cho mọi bài từ vựng |

---

## 12. Thứ tự triển khai

1. **Nền:** V82, V83; entity `MinigameRound`, `MinigameRoundQuestion`; tách `XpCalculator`, `SpacedRepetition`; xoá `MinigameResult` khỏi code.
2. **Lượt theo từ:** `MinigameQuestions`, viết lại `MinigameRoundService`, API 4.1 (lượt chơi, lịch sử); xoá API 4.3.
3. **Trạng thái từ:** `TopicProgressService`, `GET /topics/{topicId}/words`, `GET /topics/{topicId}/history`.
4. **Bài tập:** V84, V85; `VocabularyAssignmentService`; sửa giao bài, nộp bài, xem bài nộp; API tiến độ học viên và giáo viên; mã lỗi.
5. **Admin:** `playable`/`missingForGames` trong `VocabularyResponse`.
6. **Web giáo viên:** màn chấm bài từ vựng bỏ dòng "Loại trò chơi" (`SubmissionResultSummary.tsx`), hiện bản chụp theo từng từ.
7. **Phát hành:** backend và app mobile mới **cùng lúc** (app cũ không chơi mini-game được sau khi backend lên bản mới).
