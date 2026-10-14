# Kế hoạch thực hiện: Mini-game theo từ và bài tập từ vựng

Tài liệu chia việc thành từng phase để triển khai thiết kế trong [minigame_assignment_design.md](minigame_assignment_design.md) (gọi tắt **TK**). Nghiệp vụ xem [minigame_assignment_business.md](minigame_assignment_business.md) (gọi tắt **NV**).

Mỗi phase là **một PR** vào nhánh tính năng `feature/minigame-word-rounds`, có test đi kèm và build xanh (`mvnw test`). **Chỉ deploy production ở Phase 7**, vì từ Phase 2 API mini-game cũ bị xoá và app mobile bản cũ không chơi được nữa.

| Phase | Nội dung | Phụ thuộc | Ước lượng |
|---|---|---|---|
| 1 | Nền tảng: migration lượt chơi, entity, tách XP/SM-2, `AppException.data` | — | 2 ngày |
| 2 | Lượt chơi theo từ: tạo câu, chấm, API lượt chơi; xoá API cũ | 1 | 4 ngày |
| 3 | Trạng thái từ: danh sách từ của topic, lịch sử, thống kê topic | 2 | 2 ngày |
| 4 | Bài tập từ vựng: chốt từ, tiến độ, nộp bài, bản chụp | 3 | 4 ngày |
| 5 | Admin: cảnh báo từ thiếu dữ liệu | 2 | 1 ngày |
| 6 | Web giáo viên: màn chấm bài và tiến độ | 4 | 2 ngày |
| 7 | App mobile, kiểm thử tổng, phát hành | 4, 5, 6 | theo team mobile |

Đường dẫn file viết tắt: `…/` = `src/main/java/com/example/english_app/`, `db/` = `src/main/resources/db/migration/`.

---

## Phase 1 — Nền tảng

**Mục tiêu:** có cấu trúc dữ liệu cho lượt chơi theo từ; logic XP/SM-2 tách ra dùng chung; hành vi hiện tại **chưa đổi** (trừ dọn lượt cũ đang dở).

**Việc cần làm**

| File | Thay đổi |
|---|---|
| 🆕 `db/V82__minigame_word_rounds.sql` | Đúng như TK mục 2 (xoá lượt cũ đang dở, drop `game_type`, thêm `vocabulary_id`, 2 index) |
| 🆕 `db/V83__minigame_round_questions.sql` | Bảng `minigame_round_questions` (TK mục 2) |
| ✏️ `…/entity/vocabulary/MinigameRound.java` | Bỏ `gameType`; thêm `@ManyToOne(fetch = LAZY) @JoinColumn(name = "vocabulary_id") Vocabulary vocabulary` |
| 🆕 `…/entity/vocabulary/MinigameRoundQuestion.java` | Entity bảng mới; `prompt`, `options`: `@JdbcTypeCode(SqlTypes.JSON) JsonNode` (theo mẫu `LearnerProgressSnapshot`) |
| 🆕 `…/repository/gamification/MinigameRoundQuestionRepository.java` | `findByRoundIdOrderByPosition`, `findByRoundIdAndAttemptId` |
| 🆕 `…/service/gamification/XpCalculator.java` | Chuyển `calculateXp` + `updateStreakLogic` từ `GameficationService` sang (giữ nguyên công thức) |
| 🆕 `…/service/gamification/SpacedRepetition.java` | Chuyển `applySmTwoAlgorithm`; thêm `qualityFromCorrectCount(int)` (4→5, 3→4, 2→3, 1→1, 0→0); sửa trạng thái: mức < 3 → `LEARNING` (NV mục 2.5) |
| ✏️ `…/service/gamification/GameficationService.java` | Dùng `XpCalculator`, `SpacedRepetition` (Flashcard đi qua `SpacedRepetition`) |
| ✏️ `…/exception/AppException.java`, `GlobalExceptionHandler.java` | Thêm trường `data` tuỳ chọn; handler đưa vào `ErrorResponse.data` |
| ✏️ `…/exception/ErrorCode.java` | Thêm 8015, 8016, 8017, 9014, 9015; đổi thông báo 8012 (TK mục 9) |
| ✏️ `…/service/adaptive/event/LearningActivityEvents.java` | `minigameRoundCompleted`: bỏ `gameType`, thêm `vocabularyId` |

Tạm thời trong Phase 1, `MinigameRoundService` cũ phải biên dịch được khi không còn `gameType`: bỏ kiểm tra `gameType` trong `lockOpenRound` (cả service này sẽ viết lại ở Phase 2).

**Test**
- 🆕 `SpacedRepetitionTest`: bảng mức nhớ; ví dụ "luggage" trong NV (khoảng cách 1 → 6 → 16, hệ số 2,5 → 2,6 → 2,7 → 2,16); mức 1 đưa `MASTERED` về `LEARNING`.
- 🆕 `XpCalculatorTest`: XP theo loại game, thưởng tốc độ.
- ✏️ `LearningActivityEventsTest`: payload mới.
- Chạy app với DB local (`docker compose up -d` ở `english-app-backend/`): Flyway chạy V82, V83 không lỗi; Hibernate `validate` qua.

**Hoàn thành khi:** build xanh; app khởi động được trên DB có dữ liệu cũ; Flashcard vẫn chạy như trước.

**Lưu ý:** `AccountDataPurgeService` đang `DELETE FROM minigame_rounds WHERE student_id = ?` — câu hỏi đi theo nhờ `ON DELETE CASCADE`, không cần sửa; giữ dòng xoá `minigame_results`.

---

## Phase 2 — Lượt chơi theo từ

**Mục tiêu:** học viên chơi một từ qua 4 câu do backend tạo và chấm; API cũ bị xoá.

**Việc cần làm**

| File | Thay đổi |
|---|---|
| 🆕 `…/service/gamification/AnswerMatcher.java` | `normalize` (trim, lowercase `Locale.ROOT`, gộp khoảng trắng, `’` → `'`); `matches(gameType, answer, expected)` (TK 5.2) |
| 🆕 `…/service/gamification/MinigameQuestionGenerator.java` | Tạo 4 câu theo TK 5.1; kiểm tra điều kiện chơi được (TK 5.3); chọn từ gây nhiễu; tìm câu ví dụ chứa từ (regex dạng biến đổi); ném `VOCABULARY_NOT_PLAYABLE` |
| ✏️ `…/repository/vocabulary/VocabularyRepository.java` | `findDistractors(topicId, excludeId, limit)`, `findDistractorsByCefr(cefrLevel, excludeTopicId, limit)` |
| ✏️ `…/repository/gamification/MinigameRoundRepository.java` | `findOpenRoundForUpdate(studentId, vocabularyId)` (`PESSIMISTIC_WRITE`); `findByIdAndStudentIdForUpdate` (đã có) |
| ✏️ `…/service/gamification/MinigameRoundService.java` | **Viết lại**: `start(vocabularyId)` (trả lượt dở nếu có; bắt `DataIntegrityViolationException` từ unique index → đọc lại lượt dở), `get(roundId)`, `answer(roundId, questionId, request)`, `complete(roundId)`. `answer`: khoá lượt → kiểm tra câu hiện tại → retry theo `attemptId` → chấm → XP + streak → lưu câu. `complete`: đủ 4 câu → điểm → SM-2 một lần → event |
| ✏️ `…/dto/request/MinigameRoundStartRequest.java` | Chỉ còn `vocabularyId` |
| 🆕 `…/dto/request/QuestionAnswerRequest.java` | `answer`, `attemptId` |
| ✏️ `…/dto/response/MinigameRoundResponse.java` | Viết lại theo TK mục 8 |
| 🆕 `…/dto/response/QuestionResponse.java`, `OptionResponse.java`, `AnsweredQuestionResponse.java`, `AnswerResultResponse.java`, `RoundResultResponse.java`, `WordLearningResponse.java`, `TopicProgressResponse.java` | TK mục 8. `QuestionResponse` **không** có trường đáp án |
| ✏️ `…/controller/MiniGameController.java` | 4 endpoint lượt chơi (TK 4.1); xoá `POST /submit` |
| ✏️ `…/controller/StudentGamificationController.java` | Xoá `GET /minigame-results`, `GET /minigame-results/{id}` |
| ✏️ `…/service/gamification/GameficationService.java` | Xoá `procesGameSubmit`, `processMinigameSubmit`, `updateVocabularyProgressFromMinigame`, `getMinigameResults`, `getMinigameResult` |
| 🗑️ `MinigameSubmitRequest`, `MinigameSubmitResponse`, `MinigameResultDetailResponse`, `MinigameResult`, `MinigameResultRepository` | Xoá |
| ✏️ `…/service/classroom/AssignmentReferenceService.java` | `describeResult(VOCABULARY)`: bỏ `gameType`. (`validateResult` để Phase 4) |

**Test**
- 🆕 `AnswerMatcherTest`: hoa thường, khoảng trắng, dấu nháy.
- 🆕 `MinigameQuestionGeneratorTest`: đủ 4 câu đúng thứ tự; đáp án đúng nằm trong lựa chọn; nhiễu không trùng nghĩa; Điền vào câu khoét đúng dạng biến đổi (*travelled*); từ thiếu audio/câu ví dụ → `8016`; topic thiếu nhiễu thì lấy theo CEFR.
- ✏️ `MinigameRoundServiceTest` (viết lại): start trả lượt dở; trả lời đúng/sai; trả lời câu không phải hiện tại → `8015`; retry cùng `attemptId` không cộng XP; complete thiếu câu → `8012`; complete hai lần không chạy SM-2 lần hai; XP thưởng tốc độ theo giờ server.
- Kiểm tra JSON trả về không chứa `expectedAnswer` (test serialize `QuestionResponse`).

**Hoàn thành khi:** chơi trọn một từ qua Swagger: start → 4 lần answer → complete; XP, streak, SM-2 cập nhật đúng; `/minigames/submit` trả 404.

---

## Phase 3 — Trạng thái từ, danh sách từ, lịch sử

**Mục tiêu:** màn topic hiện trạng thái từng từ; có lịch sử lượt và thống kê topic. Logic trạng thái viết một lần, Phase 4 dùng lại.

**Việc cần làm**

| File | Thay đổi |
|---|---|
| 🆕 `…/entity/enums/WordStatus.java`, `WordListMode.java` | TK mục 3 |
| ✏️ `MinigameRoundRepository` | `summarizeWords(studentId, topicId, cutoff)` → projection `WordRoundSummary(vocabularyId, completedAfterCutoff, lastCompletedAt, openRounds)` (TK 7.2); `findLatestCompletedScores(studentId, vocabularyIds)`; lịch sử phân trang theo `vocabularyId`/`topicId` |
| ✏️ `VocabularyRepository` | `findPublishedByTopic(topicId)`, `findByIdInAndStatus(ids, status)` |
| 🆕 `…/service/gamification/WordStatusService.java` | `status(row, hasCutoff)` (hàm thuần); `buildWordList(studentId, topic, words, cutoff)` → `WordListResponse` (sắp xếp, `summary`, `nextVocabularyId`) |
| 🆕 `…/service/gamification/TopicHistoryService.java` | Thống kê topic (NV 2.6) |
| ✏️ `AssignmentRepository` | `findOpenVocabularyAssignmentsForTopic(studentId, topicId)` (bài của lớp học viên đang `ACTIVE`, chưa được chấm) |
| 🆕 `…/controller/VocabularyTopicController.java` (hoặc thêm vào controller mini-game) | `GET /api/v1/vocabularies/topics/{topicId}/words`, `GET /api/v1/vocabularies/topics/{topicId}/history`; `GET /api/v1/vocabularies/minigames/rounds?vocabularyId=&topicId=` |
| 🆕 DTO | `WordListResponse`, `WordItemResponse`, `WordListSummaryResponse`, `ActiveAssignmentResponse`, `TopicHistoryResponse` |

`activeAssignments` ở màn topic cần tiến độ theo từng bài → gọi `WordStatusService` với `cutoff` và danh sách từ của bài. Vì cần cột của Phase 4, ở Phase 3 trả **danh sách rỗng**, Phase 4 bổ sung.

**Test**
- 🆕 `WordStatusServiceTest`: 4 trạng thái; lượt bắt đầu trước, xong sau mốc → `COMPLETED`; chế độ `TOPIC` không bao giờ `REPLAY_NEEDED`; thứ tự sắp xếp; `nextVocabularyId`.
- 🆕 Test tích hợp Postgres cho `summarizeWords` (theo mẫu `*PostgresIntegrationTest`, bật bằng biến môi trường): lượt cũ `vocabulary_id NULL` bị loại; nhiều lượt cùng từ.

**Hoàn thành khi:** chơi vài từ rồi gọi `/topics/{id}/words` thấy đúng trạng thái và X/Y; lịch sử trả đúng các lượt.

---

## Phase 4 — Bài tập từ vựng

**Mục tiêu:** giao bài chốt danh sách từ; học viên xem tiến độ và nộp khi đủ; giáo viên xem tiến độ và bản chụp.

**Việc cần làm**

| File | Thay đổi |
|---|---|
| 🆕 `db/V84__vocabulary_assignment_word_list.sql` | TK mục 2 (chốt từ cho mọi bài `VOCABULARY` hiện có) |
| 🆕 `db/V85__assignment_submission_snapshot.sql` | Cột `result_snapshot` |
| ✏️ `…/entity/classroom/Assignment.java` | `List<Long> vocabularyIds` (`@JdbcTypeCode(SqlTypes.JSON)`), `LocalDateTime contentUpdatedAt` |
| ✏️ `…/entity/classroom/AssignmentSubmission.java` | `JsonNode resultSnapshot` |
| 🆕 `…/service/classroom/VocabularyAssignmentService.java` | `freezeWords(assignment)`; `studentProgress(studentId, assignment)` (dùng `WordStatusService`, `cutoff = contentUpdatedAt`); `teacherProgress(assignment)` (một query `summarizeWordsForStudents`); `submit(...)` → kiểm tra `available`, đủ từ, tạo snapshot (TK 7.3) |
| ✏️ `MinigameRoundRepository` | `summarizeWordsForStudents(studentIds, topicId, cutoff)`; lượt hoàn thành gần nhất sau mốc theo từng từ (cho snapshot) |
| ✏️ `…/service/classroom/AssignmentService.java` | `create`: bài `VOCABULARY` → `validateTarget` + `freezeWords`, đặt `contentUpdatedAt = now`; `update`: đổi `refId` (khi chưa có bài nộp) → chốt lại và đặt lại `contentUpdatedAt`; `AssignmentResponse.wordCount` |
| ✏️ `…/service/classroom/AssignmentReferenceService.java` | `validateTarget(VOCABULARY)`: topic chơi được (≥ 4 từ, dùng điều kiện của `MinigameQuestionGenerator`) → `TOPIC_NOT_PLAYABLE`; `validateResult`: bỏ nhánh `VOCABULARY`; `describeResult`: có `resultSnapshot` thì trả `vocabularySnapshot`, không thì đọc lượt cũ |
| ✏️ `…/service/classroom/AssignmentSubmissionService.java` | `submitAssignment`: bài `VOCABULARY` gọi `VocabularyAssignmentService.submit` (giữ khoá `assignments FOR UPDATE`, thông báo giáo viên); `resultRefId = null` |
| ✏️ `…/controller/StudentAssignmentController.java` | `GET /{assignmentId}/vocabulary-progress` |
| ✏️ `…/controller/TeacherAssignmentController.java` | `GET /{assignmentId}/vocabulary-progress` |
| ✏️ `…/service/gamification/WordStatusService` + controller topic | Bổ sung `activeAssignments` (để trống ở Phase 3) |
| 🆕 DTO | `AssignmentWordContextResponse`, `VocabularyAssignmentProgressResponse`, `StudentWordProgressResponse`, `VocabularySnapshotResponse` |
| ✏️ DTO | `AssignmentSubmissionRequest` (`resultRefId` không bắt buộc), `SubmissionResultResponse` (+`vocabularySnapshot`, −`gameType`), `AssignmentResponse` (+`wordCount`) |

**Test**
- 🆕 `VocabularyAssignmentServiceTest`: chốt từ lúc giao; admin thêm từ → không vào bài; ẩn từ → rời bài; hiện lại → lượt cũ vẫn tính; đổi topic → chốt lại, đặt lại mốc; topic tắt → `9015`; nộp thiếu → `9014` kèm `missingVocabularyIds`; snapshot lấy lượt gần nhất sau mốc; nộp lại khi chưa chấm tạo snapshot mới.
- ✏️ `AssignmentSubmissionServiceTest`, `AssignmentServiceTest`, `AssignmentReferenceServiceTest`: nhánh từ vựng mới; phát âm/luyện nói không đổi.
- Hai bài cùng topic khác mốc: cùng một từ `COMPLETED` ở bài này, `REPLAY_NEEDED` ở bài kia.
- Tích hợp Postgres: V84 trên dữ liệu có bài từ vựng cũ và bài nộp cũ.

**Hoàn thành khi:** giáo viên giao topic → học viên thấy X/Y, chơi đủ → nộp → giáo viên thấy bản chụp và chấm; bài nộp cũ vẫn xem và chấm được.

---

## Phase 5 — Admin: cảnh báo dữ liệu từ

**Mục tiêu:** admin biết từ nào chưa đủ dữ liệu để chơi trước khi xuất bản.

**Việc cần làm**

| File | Thay đổi |
|---|---|
| ✏️ `…/dto/response/VocabularyResponse.java` | `playable`, `missingForGames` (ví dụ `["AUDIO", "EXAMPLE_SENTENCE"]`) |
| ✏️ `…/service/vocabulary/VocabularyService.java` | Tính hai trường bằng điều kiện của `MinigameQuestionGenerator` (tách hàm `checkPlayable(Vocabulary)` dùng chung) |
| ✏️ Web admin: `english-app-frontend/src/pages/VocabularyManagementPage.tsx` | Hiện nhãn "Thiếu dữ liệu chơi" và lý do ở danh sách/form từ |

**Test:** `VocabularyServiceTest` cho từng loại thiếu dữ liệu.

**Hoàn thành khi:** từ thiếu audio hoặc câu ví dụ hiện cảnh báo ở web admin.

---

## Phase 6 — Web giáo viên

**Mục tiêu:** giáo viên chấm bài từ vựng theo bản chụp và theo dõi học viên chưa nộp.

**Việc cần làm** (`english-app-frontend/src/`)

| File | Thay đổi |
|---|---|
| ✏️ `types.ts` | Kiểu `VocabularySnapshot`, `VocabularyAssignmentProgress`; bỏ `gameType` khỏi `SubmissionResult` |
| ✏️ `components/assignments/SubmissionResultSummary.tsx` | Bỏ dòng "Loại trò chơi"; bài có `vocabularySnapshot` thì hiện điểm TB, tổng thời gian và bảng từng từ (điểm lượt gần nhất, số lần chơi, game sai) |
| ✏️ `services/assignmentService.ts` | `getVocabularyProgress(courseId, assignmentId)` |
| ✏️ `pages/SubmissionGradingPage.tsx` | Bài từ vựng: thêm khu "Chưa nộp" với X/Y từ của từng học viên |
| ✏️ `components/assignments/AssignmentFormModal.tsx` | Hiện số từ của topic khi chọn; báo lỗi `TOPIC_NOT_PLAYABLE` rõ ràng |

**Kiểm tra:** `npx tsc -b`; chấm một bài nộp mới và một bài nộp cũ trên web.

---

## Phase 7 — App mobile và phát hành

**Mục tiêu:** app mobile dùng API mới; backend và app phát hành cùng lúc.

**Việc cần làm**
1. **Team mobile** (theo TK mục 4): màn danh sách từ (một màn, hai chế độ), màn lượt chơi theo câu do backend gửi, màn kết quả lượt, màn bài tập (header tiến độ, nút "Chơi từ tiếp theo", nút Nộp theo `canSubmit`, xử lý `9014`/`9015`), lịch sử.
2. **Đổi URL audio** sang đường dẫn theo id (TK 5.1) — nếu chưa làm thì ghi nhận rủi ro lộ đáp án ở "Nghe và chọn".
3. **Kiểm thử tổng trên môi trường staging** với bản sao dữ liệu thật:
   - Flyway V82–V85 chạy trên dữ liệu thật; số lượt cũ đang dở bị xoá như dự kiến.
   - Kịch bản đầu cuối: tự chơi topic; giao bài → làm → nộp → chấm; hai bài cùng topic; admin ẩn/hiện từ; mất mạng giữa câu (retry); hai thiết bị.
4. **Phát hành:**
   - Backup database.
   - Merge `feature/minigame-word-rounds` vào `main`, deploy backend.
   - Phát hành app mobile mới ngay sau đó; thông báo học viên cập nhật app (app cũ báo lỗi khi chơi mini-game).
5. **Sau phát hành:** cập nhật [flow.md](flow.md) (API đang chạy), đổi các mục **[Mới]** trong NV thành **[Đã có]**.

**Hoàn thành khi:** học viên trên app mới chơi và nộp bài được; không còn request nào tới API đã xoá trong log sau vài ngày.

---

## Rủi ro chung

| Rủi ro | Cách giảm |
|---|---|
| Từ vựng hiện có thiếu audio/câu ví dụ → nhiều từ không chơi được | Làm Phase 5 sớm (sau Phase 2) và chạy truy vấn đếm từ chưa đủ dữ liệu để admin bổ sung trước khi phát hành |
| Câu ví dụ không chứa đúng từ (khác dạng biến đổi bất quy tắc) | `MinigameQuestionGenerator` bỏ qua câu không khớp; nếu không còn câu nào thì từ không chơi được → hiện ở cảnh báo Phase 5 |
| App mobile chậm hơn backend | Không deploy production trước Phase 7; giữ nhánh tính năng riêng |
| Query trạng thái chậm khi dữ liệu lớn | Index `idx_minigame_rounds_student_topic_word`; kiểm tra `EXPLAIN` ở test tích hợp Phase 3 |
