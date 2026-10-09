# Module 5 – Đánh giá hiện trạng và các phase tiếp theo

Cập nhật: 2026-10-09 · Nhánh `main` · Phase 1 (`e838eea`), Phase 2 (`83b91de`) và Phase 3 (`52975d8`) đã xong.

## 1. Kết luận

Sau Phase 1–3, mọi hoạt động học ghi learning event và được xử lý đúng một lần; điểm năng lực và thời gian học được
cập nhật từ hoạt động thật; có API thời gian học và lịch sử roadmap; Today Plan giới hạn bài tập quá hạn và trả nhanh khi
không có thay đổi. **Việc còn lại cho MVP: nghiệm thu trên môi trường thật (Phase 4).**

| DoD | Tiêu chí | Trước | Hiện tại |
|---|---|---|---|
| 1 | Mỗi hoạt động học tạo đúng một event | ❌ | ✅ |
| 2 | API tiến độ roadmap trả số thật | ✅ | ✅ |
| 3 | Làm lại placement → tính lại roadmap, giữ roadmap cũ | ⚠️ | ✅ Phase 3 (`roadmap_versions`) |
| 4 | Điểm Vocabulary/Pronunciation/Speaking đổi sau khi học | ❌ | ✅ |
| 5 | Thời gian học theo giờ VN, tách đo thật/ước tính | ❌ | ✅ Phase 3 (`/learner/study-time`) |
| 6 | Today Plan đúng ngân sách, ưu tiên bài tập, đổi sau khi học | ✅ | ✅ |
| 7 | API hồ sơ năng lực | ✅ | ✅ |
| 8 | Mobile không chứa logic tính toán | ✅ | ✅ |
| 9 | Goal survey mã cố định | ✅ | ✅ |
| 10 | Unit test + test Postgres chống trùng event | ⚠️ | ✅ |

**10/10 đạt ở mức code và test** (401 test pass, gồm test Postgres). Chưa xác nhận trên môi trường thật — Phase 4.

## 2. Đã làm

- Tiến độ roadmap theo module/tuần, mở khoá theo tuần, chia module phát âm (`V59`).
- Hạ tầng learning event: outbox, chống trùng, worker, retry (`V60`, `V61`).
- Hồ sơ năng lực (`V62`), thời gian học (`V63`) — đã được kích hoạt từ Phase 2.
- Today Plan lưu theo ngày, đúng contract Flutter (`V64`).
- Goal survey dùng mã cố định.
- API: `/onboarding/roadmap/progress`, `/learner/profile`, `/recommendations/today`, `/learner/study-time`,
  `/onboarding/roadmap/history`.
- Phase 1: sửa worker (mục 4). Phase 2: gắn 5 hook (mục 5). Phase 3: hoàn thiện Today Plan và API (mục 6).

## 3. Danh sách việc

| # | Việc | Trạng thái |
|---|---|---|
| 1 | `markDirty` có `clearAutomatically = true` làm event không được đánh dấu `DONE` | ✅ Phase 1 |
| 2 | `releaseStuck` không tăng `attempt_count`; ghi `DONE` không kiểm tra `correlation_id` | ✅ Phase 1 |
| 3 | Thiếu 5 hook hoạt động học | ✅ Phase 2 |
| 4 | Thiếu test `LearnerProfileService`, `StudyTimeConsumer`, test Postgres chống trùng | ✅ Phase 2 |
| 5 | Chưa có API thời gian học hôm nay | ✅ Phase 3 |
| 6 | Bài tập quá hạn không giới hạn → Today Plan vượt ngân sách | ✅ Phase 3 |
| 7 | `GET /recommendations/today` tính lại toàn bộ mỗi lần gọi | ✅ Phase 3 |
| 8 | Làm lại placement thì roadmap cũ bị ghi đè | ✅ Phase 3 |
| 9 | Lần học đầu sau placement làm `confidence` giảm 0,30 → khoảng 0,06–0,11 | ✅ Phase 3 |
| 10 | Test Postgres chỉ chạy khi đặt `ONBOARDING_TEST_JDBC_URL`; chưa chạy trong CI | Sau |

## 4. Phase 1 — Sửa worker ✅

| Lỗi | Đã sửa |
|---|---|
| Event kẹt `PROCESSING`, chặn hàng đợi của học viên và bị xử lý lại sau mỗi 10 phút | Bỏ `clearAutomatically` ở `TodayPlanRepository.markDirty`. `LearningEventProcessor` ghi `DONE` bằng `LearningEventQueueStore.markDone` (UPDATE có điều kiện `status = 'PROCESSING' AND correlation_id = ?`) thay vì sửa entity |
| Mất claim giữa chừng vẫn ghi `DONE` | `markDone` trả 0 dòng → processor ném lỗi → rollback toàn bộ thay đổi của consumer |
| Event treo lặp mãi, không bao giờ `FAILED` | `releaseStuck` tăng `attempt_count`, đạt `maxAttempts` thì chuyển `FAILED` |

Test: `LearningEventProcessorPostgresIntegrationTest` chạy processor → router → `markDirty` thật trên Postgres (tái hiện
được lỗi trước khi sửa); test `markDone` và event treo trong `LearningEventPostgresIntegrationTest`.

## 5. Phase 2 — Gắn hook hoạt động học ✅

### 5.1. Đã làm

- Component mới `LearningActivityEvents` (`service/adaptive/event`) dựng event cho 5 hoạt động và gọi
  `LearningEventOutboxService.saveOutbox` **trong transaction nghiệp vụ** của module nguồn.
- Gắn 1 dòng gọi vào 5 service, ở đúng nhánh thành công.
- `LearnerProfileService.applyPractice`: học viên chưa làm placement → bỏ qua phần năng lực, không ném lỗi. Trước đây
  lỗi này rollback cả thời gian học và tiến độ roadmap của cùng event rồi thử lại tới khi `FAILED`.
- Test: payload từng event, hook ở từng module, `LearnerProfileService`, `StudyTimeConsumer`, và test Postgres "gửi
  lại cùng request → 1 event; xử lý lại → thời gian học chỉ cộng một lần".

### 5.2. Dữ liệu ghi vào outbox cho mỗi hook

Cột chung: `studentId`, `eventType`, `source`, `sourceReference`, `schemaVersion = 1`. Ràng buộc
`UNIQUE(student_id, source, source_reference, event_type)` đảm bảo mỗi hành động chỉ có một event.

| Event | Nơi ghi (điều kiện) | `source` / `sourceReference` | `skill` | `entityType` / `entityId` | `score` (0–100) | Thời lượng | `payload` | `occurredAt` |
|---|---|---|---|---|---|---|---|---|
| `VOCAB_REVIEWED` | `GameficationService.processReviewSubmitMutation`, sau khi lưu SM-2 | `VOCAB_REVIEW` / `attemptId` (UUID idempotency của request) | `VOCABULARY` | `VOCABULARY` / vocabularyId | AGAIN 0 · HARD 25 · FAIR 50 · GOOD 75 · EASY 100 | Để trống → ước tính 10 s | `rating`, `vocabularyId`, `topicId` (nếu có) | Thời điểm ghi |
| `VOCAB_ROUND_COMPLETED` | `MinigameRoundService.completeRound`, **lần đầu** chuyển `COMPLETED` | `MINIGAME_ROUND` / roundId | `VOCABULARY` | `TOPIC` / topicId | Điểm lượt = đúng / tổng × 100 | `completedAt − startedAt`, `MEASURED` | `roundId`, `topicId`, `gameType`, `totalQuestions`, `correctCount` | `completedAt` |
| `PRONUNCIATION_PRACTICED` | `IpaPronunciationServiceImpl.assess`, sau khi lưu log. **Không ghi** nếu Azure không trả `overallScore` | `PRONUNCIATION_LOG` / logId | `PRONUNCIATION` | `EXAMPLE_WORD` / exampleWordId | `overallScore` | Để trống → ước tính 60 s | `exampleWordId`, `phonemeId` (nếu có) | Thời điểm ghi |
| `SPEAKING_SESSION_EVALUATED` | `SpeakingStore.reportDone`, khi phiên chuyển `COMPLETED`. **Không ghi** nếu không có điểm nào | `SPEAKING_SESSION` / sessionId | `SPEAKING` | `SCENARIO` / scenarioId | Trung bình các điểm khác null của task completion, fluency, intonation | `endedAt − startedAt`, `MEASURED` | `sessionId`, `scenarioId`, `hintUsedCount`, các điểm thành phần | `endedAt` (hoặc thời điểm ghi) |
| `ASSIGNMENT_GRADED` | `AssignmentSubmissionService.gradeSubmission`, sau khi lưu điểm | `ASSIGNMENT_SUBMISSION` / `{submissionId}:{gradingRevision}` | Theo `moduleType` của bài | `ASSIGNMENT` / assignmentId | Điểm giáo viên, làm tròn | — | `assignmentId`, `submissionId`, `gradingRevision`, `moduleType` | Thời điểm ghi |

Hai hook có từ trước, không đổi: `PLACEMENT_COMPLETED` (`PlacementTestService`, ref `PLACEMENT:{version}`) và
`ROADMAP_GENERATED` (`RoadmapJobService.markReady`, ref `{studentId}:{version}`).

Ghi chú:

- Thời lượng đo thật bị cắt tối đa 900 s/hoạt động; giá trị ước tính lấy từ `adaptive.study-time.*`.
- Chấm lại bài tập tăng `gradingRevision`, nên mỗi lần chấm là một event riêng (Today Plan được làm mới lại).
- Gửi lại request ôn từ cùng `attemptId`, hoàn thành lại lượt mini-game, hay job speaking chạy lại đều **không** tạo
  event thứ hai.

### 5.3. Event được xử lý thế nào

| Event | Tiến độ roadmap | Năng lực (EMA, độ tin cậy) | Thời gian học | Làm mới Today Plan |
|---|:-:|:-:|:-:|:-:|
| `VOCAB_REVIEWED` | ✓ | ✓ (độ tin cậy 0,3) | ✓ | ✓ |
| `VOCAB_ROUND_COMPLETED` | ✓ | ✓ (min(1, số câu / 10)) | ✓ | ✓ |
| `PRONUNCIATION_PRACTICED` | ✓ | ✓ (0,6) | ✓ | ✓ |
| `SPEAKING_SESSION_EVALUATED` | ✓ | ✓ (1,0) | ✓ | ✓ |
| `ASSIGNMENT_GRADED` | – | – | – | ✓ |

Năng lực chỉ cập nhật khi học viên đã làm placement.

## 6. Phase 3 — Hoàn thiện Today Plan và API ✅

| Việc | Kết quả |
|---|---|
| Bài tập quá hạn | Tối đa 2 bài/ngày (`max-overdue-assignments`), bài mới quá hạn trước; bài hạn trong 24 giờ không bị đẩy ra |
| Today Plan chậm | Kế hoạch đã lưu được trả ngay (không khoá, không tính lại) khi chưa có thay đổi và chưa quá 30 phút; bài tập mới giao vẫn hiện ngay |
| API thời gian học | `GET /api/v1/learner/study-time?days=7` |
| Lịch sử roadmap | Bảng `roadmap_versions` (`V70`); API `/onboarding/roadmap/history`, `/history/{version}`; xoá tài khoản xoá luôn lịch sử |
| Độ tin cậy sau placement | Học thêm chỉ làm độ tin cậy tăng |
| Âm yếu | Tối đa 3 âm; âm vừa luyện trong 2 giờ chưa gợi ý lại |

Còn để ngỏ: `budgetMinutes` ngoài 5–120 vẫn trả 400 (chốt với nhóm mobile); hai API mới chưa có trong contract Flutter.

## 7. Các phase tiếp theo

Chi tiết từng việc (cách làm, API, migration, test, tiêu chí xong): [Kế hoạch Phase 3–5](adaptive_learning_phase3_5_plan.md).

### Phase 4 — Nghiệm thu MVP (tiếp theo)

- Deploy, chạy checklist 9 bước trong [Kế hoạch Phase 3–5](adaptive_learning_phase3_5_plan.md) trên môi trường thật.
- Kiểm tra `learning_events` chuyển `DONE` sau mỗi hoạt động; `learner_skill_states`, `student_daily_activity` thay đổi.
- Báo nhóm mobile 2 API mới (`/learner/study-time`, `/onboarding/roadmap/history`); chốt cách xử lý `budgetMinutes`.
- Cập nhật bảng trạng thái trong tài liệu Kế hoạch thực thi.

### Phase 5 — Sau MVP

- F6: tiến bộ theo ngày, API Progress Summary/History.
- F7: mốc (streak, hoàn thành module/tuần, kỹ năng vượt 60/80) và thông báo.
- F8: bài Reading/Listening.

## 8. Chia việc cho 2 người

| Phase | Dev A (event, worker, năng lực) | Dev B (Today Plan, API, roadmap) |
|---|---|---|
| 1–3 | ✅ Đã xong | ✅ Đã xong |
| 4 | Cùng chạy demo, mỗi người sửa lỗi thuộc phần mình | |
| 5 | F7 Milestones | F6 Progress Summary/History |

Quy ước:

- Migration: Dev A dùng `V65`–`V69`, Dev B dùng `V70`–`V74`.
- `LearningEventProcessor`, `LearningActivityEvents`, `LearnerProfileService` do Dev A sửa; `TodayPlanService`,
  `*CandidateSource` do Dev B sửa.
- Ước tính Phase 4: khoảng **2–3 ngày**.
