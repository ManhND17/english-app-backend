# Checklist hoàn thành: Mini-game theo từ và bài tập từ vựng

Đánh dấu `[x]` khi xong. Chi tiết từng mục xem [minigame_assignment_implementation.md](minigame_assignment_implementation.md) (KH) và [minigame_assignment_design.md](minigame_assignment_design.md) (TK).

Mỗi phase chỉ được merge khi **mọi mục "Nghiệm thu"** đã đánh dấu.

---

## Phase 1 — Nền tảng

**Database**
- [x] `V82__minigame_word_rounds.sql`: xoá lượt cũ đang dở (gỡ `round_id` trong `minigame_results` trước), drop `game_type` + constraint, thêm `vocabulary_id`, 2 index
- [x] `V83__minigame_round_questions.sql`: bảng câu hỏi, unique `(round_id, position)` và `(round_id, attempt_id)`

**Code**
- [x] `MinigameRound`: bỏ `gameType`, thêm `vocabulary`
- [x] Entity `MinigameRoundQuestion` + `MinigameRoundQuestionRepository`
- [x] `XpCalculator` (chuyển `calculateXp`, `updateStreakLogic`)
- [x] `SpacedRepetition` (chuyển `applySmTwoAlgorithm`, thêm `qualityFromCorrectCount`, mức < 3 → `LEARNING`)
- [x] `GameficationService` dùng hai lớp trên; Flashcard đi qua `SpacedRepetition`
- [x] `AppException.data` + `GlobalExceptionHandler` đưa vào `ErrorResponse.data`
- [x] `ErrorCode`: thêm 8015, 8016, 8017, 9014, 9015; đổi thông báo 8012
- [x] `LearningActivityEvents.minigameRoundCompleted`: bỏ `gameType`, thêm `vocabularyId`
- [x] `MinigameRoundService` cũ sửa tạm để biên dịch được

**Test**
- [x] `SpacedRepetitionTest` (bảng mức nhớ, ví dụ "luggage", mức 1 → `LEARNING`)
- [x] `XpCalculatorTest`
- [x] `LearningActivityEventsTest` cập nhật payload

**Nghiệm thu**
- [x] `mvnw test` xanh
- [x] App khởi động trên DB có dữ liệu cũ: Flyway chạy V82, V83; Hibernate `validate` qua
- [x] Ôn Flashcard vẫn cập nhật lịch ôn như trước
- [x] Đã push lên `manh-dev`

---

## Phase 2 — Lượt chơi theo từ

**Code**
- [x] `MinigameQuestions`: chấm (`isCorrect`) và đủ 4 loại câu (TK 5.1), điều kiện chơi được (TK 5.3), chọn nhiễu cùng topic → cùng CEFR, bỏ nghĩa trùng
- [x] `VocabularyRepository`: query chọn từ gây nhiễu
- [x] `MinigameRoundRepository.findOpenRound` (bắt đầu lượt khoá dòng user nên không cần khoá lượt)
- [x] `MinigameRoundService` viết lại: `start` (trả lượt dở; khoá dòng user để hai thiết bị không mở trùng), `get`, `answer`, `complete`
- [x] `answer`: chỉ câu hiện tại; retry theo `attemptId`; XP theo giờ server (trừ 1 giây); streak
- [x] `complete`: đủ 4 câu; điểm; SM-2 một lần; phát event
- [x] DTO: sửa `MinigameRoundStartRequest`, `MinigameRoundResponse`; tạo `QuestionAnswerRequest`, `QuestionResponse`, `AnswerResultResponse`, `TopicProgressResponse`
- [x] `MiniGameController`: 4 endpoint lượt chơi; xoá `POST /submit`
- [x] `StudentGamificationController`: xoá `minigame-results*`
- [x] `GameficationService`: xoá 5 method của luồng cũ
- [x] Xoá `MinigameSubmitRequest`, `MinigameSubmitResponse`, `MinigameResultDetailResponse`, `MinigameResult`, `MinigameResultRepository`
- [x] `AssignmentReferenceService.describeResult`: bỏ `gameType`

**Test**
- [x] `MinigameQuestionsTest` (chấm, thứ tự, đáp án nằm trong lựa chọn, nhiễu không trùng nghĩa, *travelled*, `8016`, nhiễu theo CEFR)
- [x] `MinigameRoundServiceTest` viết lại (lượt dở, đúng/sai, `8015`, retry, `8012`, complete hai lần, thưởng tốc độ)
- [x] JSON của `QuestionResponse` không chứa đáp án

**Nghiệm thu**
- [x] `mvnw test` xanh
- [x] Chơi trọn một từ qua Swagger: start → 4 × answer → complete; XP, streak, SM-2 đúng
- [x] Mở lại lượt dở thấy đúng câu cũ
- [x] `POST /minigames/submit` và `GET /gamification/minigame-results` trả 404
- [x] Đã push lên `manh-dev`

---

## Phase 3 — Trạng thái từ, danh sách từ, lịch sử

**Code**
- [x] Enum `WordStatus`
- [x] `MinigameRoundRepository.summarizeWords` (projection `WordRoundSummary`), điểm lượt gần nhất, lịch sử phân trang
- [x] `VocabularyRepository.findByTopicIdAndStatusOrderById` (`findByIdInAndStatus` để Phase 4)
- [x] `TopicProgressService` (hàm `status`, sắp xếp, tiến độ, `nextVocabularyId`, lịch sử topic)
- [x] `AssignmentRepository.findOpenVocabularyAssignmentsForTopic` → làm ở Phase 4 (tên `findOpenVocabularyAssignments`)
- [x] Endpoint `GET /vocabularies/topics/{topicId}/words`, `GET /vocabularies/topics/{topicId}/history`, `GET /minigames/rounds?vocabularyId=&topicId=`
- [x] DTO `WordListResponse` (`Item` lồng bên trong), `ActiveAssignmentResponse`, `TopicHistoryResponse`, `WrongWordResponse`
- [x] `activeAssignments` tạm trả rỗng (bổ sung ở Phase 4)

**Test**
- [x] `TopicProgressServiceTest` (4 trạng thái, xét theo lúc hoàn thành, `TOPIC` không có `REPLAY_NEEDED`, sắp xếp, từ tiếp theo)
- [x] Test tích hợp Postgres `summarizeWords` (loại lượt cũ, nhiều lượt cùng từ)

**Nghiệm thu**
- [x] `mvnw test` xanh
- [x] Chơi vài từ → `/topics/{id}/words` đúng trạng thái và X/Y
- [x] Lịch sử theo từ và theo topic trả đúng các lượt
- [x] Đã push lên `manh-dev`

---

## Phase 4 — Bài tập từ vựng

**Database**
- [x] `V84__vocabulary_assignment_word_list.sql` (chốt các từ đang xuất bản cho mọi bài `VOCABULARY` cũ, `content_updated_at = created_at`)
- [x] `V85__assignment_submission_snapshot.sql`

**Code**
- [x] `Assignment`: `vocabularyIds`, `contentUpdatedAt`
- [x] `AssignmentSubmission`: `resultSnapshot`
- [x] `VocabularyAssignmentService`: `fixWords`, `studentProgress`, `teacherProgress`, `snapshot` (kiểm tra `available`, đủ từ, tạo bản chụp)
- [x] `MinigameRoundRepository.summarizeWords` nhận danh sách học viên (một truy vấn cho cả lớp); `findCompletedAfter` lấy các lượt hoàn thành sau mốc
- [x] `AssignmentService`: giao bài chốt từ + đặt mốc; đổi topic chốt lại + đặt lại mốc; `wordCount`
- [x] Chỉ chốt các từ **chơi được**; dưới 4 từ chơi được → `8017` (kiểm tra trong `fixWords`)
- [x] `AssignmentReferenceService`: `validateResult` không nhận kết quả đơn cho bài `VOCABULARY`; `describeResult(submission)` đọc snapshot hoặc lượt cũ
- [x] `AssignmentSubmissionService`: bài từ vựng lấy `VocabularyAssignmentService.snapshot`, `resultRefId = null`, giữ khoá và thông báo; body nộp bài không bắt buộc
- [x] Endpoint `GET .../vocabulary-progress` cho học viên và giáo viên
- [x] Bổ sung `activeAssignments` ở màn topic (`AssignmentRepository.findOpenVocabularyAssignments`)
- [x] DTO: `WordListResponse.Assignment` (lồng bên trong, thay cho `AssignmentWordContextResponse`), `VocabularyAssignmentProgressResponse` (`Student` lồng bên trong); bản chụp lưu và trả dạng `JsonNode`, không có DTO riêng
- [x] DTO sửa: `AssignmentSubmissionRequest` (`resultRefId` không bắt buộc), `SubmissionResultResponse` (+`vocabularySnapshot`, −`gameType`), `AssignmentResponse` (+`wordCount`)

**Test**
- [x] `VocabularyAssignmentServiceTest`: chốt từ chơi được, `8017`; admin thêm từ / ẩn từ; `REPLAY_NEEDED`; `9015` (topic tắt, hết từ); `9014` kèm `missingVocabularyIds`; snapshot lấy lượt gần nhất sau mốc; đã chấm thì không nộp lại; tiến độ giáo viên
- [x] Hai bài cùng topic khác mốc
- [x] Cập nhật `AssignmentSubmissionServiceTest`, `AssignmentServiceTest` (giao bài / đổi topic / đổi tên), `AssignmentReferenceServiceTest`, `TopicProgressServiceTest`; phát âm vẫn nộp bằng `resultRefId`
- [x] Tích hợp Postgres: `findCompletedAfter`, `findOpenVocabularyAssignments`, đọc `vocabulary_ids`/`result_snapshot`; V84 chạy trên bản sao dữ liệu (2 bài từ vựng cũ được chốt từ)

**Nghiệm thu**
- [x] `mvnw test` xanh (573 test, 0 lỗi)
- [x] Đầu cuối trên bản sao dữ liệu (22/22): giáo viên giao → học viên thấy X/Y và "Cần chơi lại" → admin ẩn một từ → chơi đủ → nộp → giáo viên thấy bản chụp → chấm
- [x] Nộp thiếu từ bị từ chối, response có danh sách từ còn thiếu
- [x] Bài nộp cũ vẫn xem được (kết quả từ lượt cũ)
- [x] Đã push lên `manh-dev`

---

## Phase 5 — Admin: cảnh báo dữ liệu từ

- [x] Dùng `MinigameQuestions.missingForGames` cho admin (không tách hàm mới)
- [x] `VocabularyResponse`: `playable`, `missingForGames` (`DEFINITION_VI`, `AUDIO`, `EXAMPLE_SENTENCE`)
- [x] `VocabularyServiceTest` cho từng loại thiếu dữ liệu
- [x] Web admin (`VocabularyManagementPage.tsx`): nhãn "Thiếu dữ liệu chơi" + lý do ở danh sách; cảnh báo trong form sửa; thông báo khi lưu từ đã xuất bản mà chưa chơi được
- [x] Đếm từ đang xuất bản chưa chơi được trên bản sao dữ liệu: 0/18 (cần chạy lại trên dữ liệu thật trước khi phát hành — mục Phase 7)

**Nghiệm thu**
- [x] API trả `playable=false`, `missingForGames=["EXAMPLE_SENTENCE"]` cho từ có câu ví dụ không chứa từ (bản sao dữ liệu)
- [x] Kiểm tra bằng mắt nhãn và cảnh báo trên web admin (danh sách và form sửa)
- [x] `mvnw test` và `npx tsc -b` xanh
- [x] Đã push lên `manh-dev`

---

## Phase 6 — Web giáo viên

- [x] `types.ts`: kiểu `VocabularySnapshot`, `VocabularyAssignmentProgress`, `Assignment.wordCount`; bỏ `gameType`; `resultId` có thể null
- [x] `SubmissionResultSummary.tsx`: bỏ "Loại trò chơi"; hiện bản chụp (điểm TB, số từ, thời gian, bảng từng từ: điểm, số lần chơi, game trả lời sai); bài nộp cũ ghi chú là một lượt chơi
- [x] `assignmentService.ts`: `getVocabularyProgress`
- [x] `SubmissionGradingPage.tsx`: khu "Chưa nộp" với X/Y từ, số từ cần chơi lại, lần chơi gần nhất; số từ của bài ở danh sách chọn bài tập
- [x] `AssignmentFormModal.tsx`: hiện số từ của topic và cách chốt từ; sửa bài thì hiện số từ đã chốt và báo đổi chủ đề sẽ tính lại; lỗi `TOPIC_NOT_PLAYABLE` hiện nguyên thông báo của backend

**Nghiệm thu**
- [x] `npx tsc -b` xanh
- [x] Chấm được một bài nộp mới (bản chụp) và một bài nộp cũ trên web (bản sao dữ liệu, chụp màn hình)
- [x] Danh sách học viên chưa nộp hiện đúng tiến độ (2/5, 2 từ cần chơi lại)
- [x] Đã push lên `manh-dev`

---

## Phase 7 — App mobile và phát hành

> ⚠️ `manh-dev` (Phase 1–6) đã được merge vào `main` (PR #108, 15/10 09:46) và workflow `deploy.yml` tự deploy `main` lên Azure. Nếu deploy thành công thì API mini-game cũ **đã bị xoá trên production** trong khi app mobile mới chưa phát hành. Cần kiểm tra trạng thái production (mục "Trước phát hành").

- [x] Tài liệu tích hợp cho team mobile: [minigame_mobile_integration.md](minigame_mobile_integration.md)

**App mobile**
- [ ] Màn danh sách từ (một màn, chế độ `TOPIC`/`ASSIGNMENT`), dòng nhắc bài tập đang mở
- [ ] Màn lượt chơi theo câu backend gửi; hiện đúng/sai và đáp án sau khi trả lời
- [ ] Màn kết quả lượt (điểm, XP, trạng thái từ, ngày ôn)
- [ ] Màn bài tập: tiến độ X/Y, "Chơi từ tiếp theo", nút Nộp theo `canSubmit`, xử lý `9014`/`9015`
- [ ] Lịch sử theo từ và theo topic
- [ ] Retry câu trả lời cùng `attemptId` khi mất mạng

**Trước phát hành**
- [x] URL audio: **giữ nguyên, ghi nhận rủi ro không đáng kể**. Mỗi lượt là một từ và response của lượt đã có `word`, câu Ghép nghĩa (câu 1) cũng hiện từ, nên tên file audio chứa từ không làm lộ thêm gì ở câu Nghe chọn từ
- [x] Sửa lỗi phát hiện khi chuẩn bị phát hành: danh sách từ, tiến độ topic và bài tập chỉ gồm **từ chơi được**. Trước đó từ đã xuất bản nhưng thiếu dữ liệu vẫn nằm trong danh sách tự chơi: bấm vào bị `8016`, `nextVocabularyId` có thể trỏ vào nó và topic không bao giờ đạt 100%. Từ không còn chơi được sau khi giao bài cũng rời khỏi bài (như từ bị ẩn)
- [x] Kịch bản đầu cuối trên bản sao dữ liệu (23/23): tự chơi topic (từ không chơi được bị loại); mất mạng gửi lại cùng `attemptId` (không cộng XP hai lần, cả sau khi lượt đã xong), `complete` gửi lại; hai thiết bị cùng bắt đầu (một lượt) và cùng trả lời (một `200`, một `8015`); hai bài cùng topic khác mốc; admin ẩn/hiện từ; giao → nộp thiếu (`9014`) → chơi đủ → nộp → chấm → học sinh xem điểm và bản chụp → nộp lại bị chặn (`4001`)
- [x] `mvnw test` xanh (584 test)
- [ ] Kiểm tra production: Azure đã deploy commit `1279a3b` chưa, Flyway V82–V85 đã chạy chưa (`/v3/api-docs` và `/actuator/health` trên production đang trả `500`, trong khi bản chạy local trả `200`)
- [ ] Đếm từ đang xuất bản chưa chơi được trên dữ liệu thật (câu SQL ở mục "Truy vấn kiểm tra" bên dưới) và gửi danh sách cho admin bổ sung
- [ ] Admin đã bổ sung dữ liệu cho các từ chưa chơi được; topic đang bật có dưới 4 từ chơi được thì giáo viên chưa giao bài được
- [ ] Staging với bản sao dữ liệu thật: Flyway V82–V85 chạy; số lượt cũ đang dở bị xoá đúng dự kiến

**Truy vấn kiểm tra trên dữ liệu thật** (chỉ đọc; xấp xỉ `MinigameQuestions.missingForGames`):
```sql
SELECT v.id, v.word, t.name_en AS topic,
       concat_ws(', ',
         CASE WHEN coalesce(btrim(v.definition_vi), '') = '' THEN 'DEFINITION_VI' END,
         CASE WHEN coalesce(btrim(v.audio_us_url), '') = '' AND coalesce(btrim(v.audio_uk_url), '') = '' THEN 'AUDIO' END,
         CASE WHEN NOT EXISTS (SELECT 1 FROM jsonb_array_elements(coalesce(v.example_sentences_json, '[]'::jsonb)) s
                               WHERE s ->> 'sentence' ~* ('\m' || btrim(v.word) || '(s|es|ed|d|ing)?\M'))
              THEN 'EXAMPLE_SENTENCE' END) AS missing
FROM vocabulary v JOIN topics t ON t.id = v.topic_id
WHERE v.status = 'PUBLISHED'
  AND (coalesce(btrim(v.definition_vi), '') = ''
       OR (coalesce(btrim(v.audio_us_url), '') = '' AND coalesce(btrim(v.audio_uk_url), '') = '')
       OR NOT EXISTS (SELECT 1 FROM jsonb_array_elements(coalesce(v.example_sentences_json, '[]'::jsonb)) s
                      WHERE s ->> 'sentence' ~* ('\m' || btrim(v.word) || '(s|es|ed|d|ing)?\M')))
ORDER BY topic, v.word;
```
Web admin (Phase 5) cũng hiện nhãn "Thiếu dữ liệu chơi" cho từng từ.