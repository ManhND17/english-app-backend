# Thiết kế kỹ thuật: Kiểm tra cuối khóa, báo cáo và lộ trình tiếp theo

| | |
|---|---|
| Phiên bản | 0.2 (đồng bộ sau khi merge PR A `#132` @ `9f32b9f`) |
| Ngày | 30/10/2026 (v0.1: 28/10/2026) |
| Đặc tả | [final_assessment_spec.md](final_assessment_spec.md) v0.3 (nghiệp vụ, luật, tiêu chí nghiệm thu) |
| Kế hoạch | [final_assessment_plan.md](final_assessment_plan.md) (chia việc 2 dev) |
| Hướng dẫn Mobile | [final_assessment_mobile_guide.md](final_assessment_mobile_guide.md) |

Tài liệu này mô tả **cách làm**: thay đổi dữ liệu, lớp / service, API, job nền, điểm nối với code hiện có. Luật nghiệp vụ (điều kiện làm bài, xếp mạnh / yếu, gợi ý lộ trình) không chép lại; tham chiếu theo số mục của đặc tả (ĐT §x).

---

## 0. Giả định

Các câu chưa chốt trong đặc tả, tài liệu này theo **đề xuất mặc định**. Đổi câu trả lời thì sửa mục ghi ở cột cuối.

| # | Giả định | Mục bị ảnh hưởng |
|---|---|---|
| Q1 | Dùng chung ngân hàng câu hỏi và CAT của placement | §2, §3 |
| Q2 | Làm được khi lộ trình hiện tại xong 100% | §3.2 |
| Q3 | Đã chốt: mỗi phiên bản lộ trình một bài đã nộp | §1.2, §3.2 |
| Q4 | AI viết nhận xét, có bản dự phòng theo mẫu; ghi chú giáo viên để giai đoạn sau | §4.3 |
| Q5 | Học viên xác nhận, được sửa mục tiêu CEFR, số phút / ngày, `focusSkills` | §5 |
| N1 | Bỏ qua bài đầu vào → báo cáo không có "trước", xếp hạng không dùng `levelGain` | §4.1 |
| N2 | Đã chốt: không thi Nói; dòng Nói lấy từ learner model, không xếp hạng | §4.1 |
| N3 | Nguồn `FINAL_TEST` trong learner model, độ tin `0.8` (cấu hình) | §3.4 |
| N4 | `final-test.max-questions: 25` | §2.2 |

---

## 1. Dữ liệu

**Đã làm ở commit nền (ngày 0):** toàn bộ schema nằm trong một migration `V99__final_assessment_schema.sql` (gồm §1.1 và §1.2), entity và enum ở §1.3 đã map. Hai dev không cần thêm migration cho chức năng này. Nội dung:

### 1.1 Phiên làm bài dùng chung bảng placement

```sql
ALTER TABLE placement_test_sessions
    ADD COLUMN purpose VARCHAR(20) NOT NULL DEFAULT 'PLACEMENT',
    ADD COLUMN roadmap_version INT;

ALTER TABLE placement_test_sessions
    ADD CONSTRAINT chk_placement_sessions_purpose CHECK (purpose IN ('PLACEMENT', 'FINAL')),
    ADD CONSTRAINT chk_placement_sessions_final_version CHECK (purpose = 'PLACEMENT' OR roadmap_version IS NOT NULL);

-- Thay index V22 (một phiên đang làm / học viên) bằng một phiên đang làm / học viên / loại bài.
DROP INDEX IF EXISTS uidx_placement_sessions_one_active_per_student;
CREATE UNIQUE INDEX uidx_placement_sessions_one_active_per_purpose
    ON placement_test_sessions (student_id, purpose) WHERE is_completed = false;

-- Chọn câu tránh lặp theo học viên (§2.3).
CREATE INDEX IF NOT EXISTS idx_placement_answers_question ON placement_test_answers (question_id, session_id);
```

Dữ liệu cũ không vướng index mới: index V22 đã bảo đảm mỗi học viên chỉ một phiên đang làm.

### 1.2 Báo cáo và job lộ trình

```sql
CREATE TABLE course_assessments (
    id                   BIGSERIAL PRIMARY KEY,
    student_id           BIGINT      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    roadmap_version      INT         NOT NULL,
    session_id           BIGINT      REFERENCES placement_test_sessions(id) ON DELETE SET NULL,
    status               VARCHAR(20) NOT NULL,           -- PENDING | READY
    skipped              BOOLEAN     NOT NULL DEFAULT FALSE,
    placement_skipped    BOOLEAN     NOT NULL DEFAULT FALSE, -- N1: không có mốc "trước"
    cefr_before          VARCHAR(2),
    cefr_after           VARCHAR(2)  NOT NULL,
    skills               JSONB       NOT NULL,            -- §4.1
    feedback             JSONB,                           -- §4.3, NULL khi PENDING
    feedback_source      VARCHAR(20),                     -- AI | TEMPLATE
    feedback_attempts    SMALLINT    NOT NULL DEFAULT 0,
    recommendation       JSONB       NOT NULL,            -- §5.1
    next_roadmap_version INT,
    completed_at         TIMESTAMP   NOT NULL,
    created_at           TIMESTAMP   NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMP   NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_course_assessment_version UNIQUE (student_id, roadmap_version),
    CONSTRAINT chk_course_assessment_status CHECK (status IN ('PENDING', 'READY')),
    CONSTRAINT chk_course_assessment_source CHECK (feedback_source IS NULL OR feedback_source IN ('AI', 'TEMPLATE'))
);
CREATE INDEX idx_course_assessments_student_created ON course_assessments (student_id, created_at DESC);
CREATE INDEX idx_course_assessments_pending ON course_assessments (updated_at) WHERE status = 'PENDING';

ALTER TABLE roadmap_generation_jobs
    ADD COLUMN target_cefr  VARCHAR(2),   -- Q5: mục tiêu học viên chọn; NULL = bậc hiện tại + 1 như cũ
    ADD COLUMN skill_levels JSONB;        -- §5.3: CEFR từng kỹ năng cho module Đọc / Nghe / Ngữ pháp
```

`UNIQUE (student_id, roadmap_version)` là chốt chặn cuối của Q3: hai lần nộp đồng thời → lần sau `DataIntegrityViolationException` → map sang `FINAL_TEST_ALREADY_TAKEN`.

### 1.3 Entity, enum

| Mới / sửa | Nội dung |
|---|---|
| `enum TestPurpose { PLACEMENT, FINAL }` | `entity/enums` |
| `PlacementTestSession` | thêm `purpose` (`@Enumerated(STRING)`, mặc định `PLACEMENT`), `roadmapVersion` |
| `CourseAssessment` + `CourseAssessmentRepository` | `entity/assessment`, `repository/assessment`; JSONB là `String` qua `@JdbcTypeCode(SqlTypes.JSON)` như `LearnerMilestone` |
| `CourseAssessmentStatus { PENDING, READY }`, `FeedbackSource { AI, TEMPLATE }` | enum mới |
| `LearningEventType.FINAL_TEST_COMPLETED` | event mới |
| `RoadmapGenerationJob` | thêm `targetCefr`, `skillLevels` |

---

## 2. Bài kiểm tra: dùng lại CAT

### 2.1 Cách tách (đã hoàn thành ở PR A)

Không viết CAT thứ hai. Toàn bộ phần quản lý phiên CAT và chấm điểm đã được tách khỏi `PlacementTestService` thành hai lớp dùng chung trong `service/assessment` để không phụ thuộc chéo giữa `assessment` và `onboarding`:

```
FinalTestController ──► FinalTestService ──┬─► CatSessionService ──► CatScoreCalculator
                                           ├─► FinalAssessmentService (tạo báo cáo PENDING / skipped, §4)
                                           └─► LearningEventOutboxService (FINAL_TEST_COMPLETED)

OnboardingController ─► PlacementTestService ──► CatSessionService ──► CatScoreCalculator
                        (giữ nguyên queueRoadmapGeneration cho Dev B tách thành RoadmapQueueService)

PronunciationService ──────────────────────────► CatSessionService (nhận TestPurpose: PLACEMENT | FINAL)
```

| Lớp | Trách nhiệm |
|---|---|
| `CatScoreCalculator` | Thuần tính toán CAT: vòng 5 kỹ năng (`getTargetSkill`), tăng/giảm bậc ước lượng, trần bằng chứng, `scoreSession(session, answers) → SessionScore` |
| `CatSessionService` | Quản lý phiên theo `TestPurpose`: `openSession`, `getNextQuestion`, `submitAnswer` (có `SessionCompletionCallback` cho placement câu #20; truyền `null` cho final câu #25), chuẩn bị & ghi nhận chấm phát âm, kiểm tra hết hạn, idempotency replay |
| `PlacementTestService` | Nghiệp vụ đầu vào (`purpose = PLACEMENT`, 20 câu, bắt đầu A2): ghi `student_onboarding.placement_*`, phát `PLACEMENT_COMPLETED`, giữ `queueRoadmapGeneration(...)` để Dev B tách `RoadmapQueueService` |
| `FinalTestService` | Nghiệp vụ cuối khóa (`purpose = FINAL`, 25 câu): `eligibility`, `start`, `nextQuestion`, `submitAnswer`, `complete`, `skip` |

### 2.2 Cấu hình

```yaml
final-test:
  max-questions: ${FINAL_TEST_MAX_QUESTIONS:25}
  reminder-after-days: ${FINAL_TEST_REMINDER_AFTER_DAYS:3}
  feedback:                                                 # Dev B thêm ở PR B
    max-attempts: ${FINAL_TEST_FEEDBACK_MAX_ATTEMPTS:2}     # gọi AI tối đa 2 lần rồi dùng mẫu
    sweep-ms: ${FINAL_TEST_FEEDBACK_SWEEP_MS:300000}        # quét báo cáo PENDING bị treo

adaptive:
  learner:
    final-test-confidence: ${ADAPTIVE_LEARNER_FINAL_TEST_CONFIDENCE:0.8}

reminders:
  final-test:
    enabled: ${REMINDERS_FINAL_TEST_ENABLED:true}
```

Thứ tự kỹ năng theo câu (`CatScoreCalculator.getTargetSkill`) giữ nguyên vòng 5 kỹ năng; 25 câu = 5 câu mỗi kỹ năng (câu #25 ở index `24` là câu Phát âm).

### 2.3 Chọn câu tránh lặp (ĐT §4)

Truy vấn `QuestionRepository.findBestAvailableForStudent(:sessionId, :studentId, :skill, :targetRank)` cùng cách lọc với `findBestAvailableForPlacement` nhưng loại câu theo **học viên**:

```sql
... WHERE <các điều kiện hiện có của findBestAvailableForPlacement: kỹ năng, câu đang dùng, audio Nghe hợp lệ>
      AND NOT EXISTS (SELECT 1 FROM placement_test_answers a WHERE a.session_id = :sessionId AND a.question_id = q.id)
ORDER BY
      -- 1) câu học viên chưa từng gặp ở mọi phiên trước (placement + final cũ)
      CASE WHEN EXISTS (SELECT 1 FROM placement_test_answers a
                        JOIN placement_test_sessions s ON s.id = a.session_id
                        WHERE s.student_id = :studentId AND a.question_id = q.id) THEN 1 ELSE 0 END ASC,
      -- 2) độ lệch bậc CEFR gần nhất
      ABS(rank - :targetRank) ASC,
      -- 3) nếu đã gặp thì ưu tiên câu gặp lâu nhất
      (SELECT MAX(a.answered_at) ...) ASC NULLS FIRST,
      RANDOM()
LIMIT 1
```

Không bao giờ hết câu vì luôn có thể dùng lại câu cũ; `PLACEMENT_QUESTION_EXHAUSTED` chỉ còn khi ô kỹ năng trống hẳn.

### 2.4 Mức bắt đầu (ĐT §4)

`startLevels` = CEFR từng kỹ năng trong `learner_skill_states` (Từ vựng, Ngữ pháp, Đọc, Nghe, Phát âm); thiếu kỹ năng nào thì lấy CEFR tổng của `learner_profiles`; vẫn không có thì A2. Ghi vào các cột `*_cefr_estimate` của phiên lúc tạo.

---

## 3. Luồng làm bài

### 3.1 API học viên (`/api/v1/final-test`, `ROLE_STUDENT`)

Để tránh xung đột file giữa hai dev, nhóm API dưới `/api/v1/final-test` được tách thành **2 controller riêng** (URL với client không đổi; `SecurityConfig` đã yêu cầu đăng nhập cho `/api/v1/final-test/**`):

| Controller | API | Gọi xuống | Ghi chú |
|---|---|---|---|
| `FinalTestController` *(Dev A — đã có trên `main`)* | `GET /eligibility` | `FinalTestService.eligibility` | `{ eligible, reason, roadmapVersion, activeSessionId, latestReportId }` (`Cache-Control: no-store`) |
| `FinalTestController` | `POST /start` | `FinalTestService.start` | Trả `PlacementQuestionResponse` (`totalQuestions = 25`) |
| `FinalTestController` | `GET /next-question?sessionId=` | `FinalTestService.nextQuestion` | Dùng khi khôi phục phiên đang làm |
| `FinalTestController` | `POST /submit-answer` | `FinalTestService.submitAnswer` | Body `PlacementAnswerRequest` như placement. Câu #25 trả `isTestCompleted = true`, `placementResult = null` (chưa chốt phiên) |
| `FinalTestController` | `POST /pronunciation/submit-answer` (multipart) | `PronunciationService.submitPronunciationWithProgression(…, FINAL)` | Form fields `sessionId`, `questionId`, `submissionId`, `audioFile`. Câu #25 trả `isTestCompleted = true`, `placementResult = null` |
| `FinalTestController` | `POST /{sessionId}/complete` | `FinalTestService.complete` (§3.3) | **Bắt buộc gọi sau câu #25**; trả `{ assessmentId, overallCefr, skills[] }` |
| `FinalTestController` | `POST /skip` | `FinalTestService.skip` (§3.5) | Trả `{ assessmentId }` |
| `FinalReportController` *(Dev B — PR B)* | `GET /reports`, `GET /reports/{id}` | `FinalAssessmentService` | §4.4 |
| `FinalReportController` *(Dev B — PR B)* | `POST /reports/{id}/next-roadmap` | `NextRoadmapService` | §5 |

### 3.2 Điều kiện (`FinalTestService.eligibility`)

Theo thứ tự, lý do đầu tiên không thỏa là `reason`:

| Lý do | Kiểm tra | Mã lỗi khi gọi `POST /start` hoặc `POST /skip` |
|---|---|---|
| `NO_PLACEMENT` | `student_onboarding.placement_cefr_level IS NULL` | `5101` (`FINAL_TEST_NOT_ELIGIBLE`) kèm `data.reason = "NO_PLACEMENT"` |
| `ROADMAP_GENERATING` | `roadmap_status IN (PENDING, PROCESSING)` | `5101` kèm `data.reason = "ROADMAP_GENERATING"` |
| `ROADMAP_NOT_COMPLETED` | Chưa có event `ROADMAP_COMPLETED` với `sourceReference = "{studentId}:{version}:ALL"` cho phiên bản hiện tại (`roadmap_generation_version`) | `5101` kèm `data.reason = "ROADMAP_NOT_COMPLETED"` |
| `ALREADY_TAKEN` | Có `course_assessments` cho `(student, version)` | `5102` (`FINAL_TEST_ALREADY_TAKEN`) |

`start` và `skip` đều kiểm tra lại dưới khóa `users … FOR UPDATE` để hai request đồng thời không tạo hai phiên hoặc hai báo cáo.

### 3.3 Nộp bài

`FinalTestService.complete(sessionId, userId)`, một transaction:

1. Kiểm tra hết hạn ngoài giao dịch chính (`rejectAndCommitIfExpired`), khóa phiên (`requireSessionForUpdate(…, FINAL)`), kiểm tra đủ 25 câu đã lưu.
2. `catSessionService.scoreSession` → CEFR từng kỹ năng (giới hạn theo bằng chứng), điểm 0–100, CEFR tổng = trung vị.
3. Đóng phiên (`isCompleted = true`, `currentQuestionId = null`). **Không** ghi `student_onboarding.placement_*`.
4. `FinalAssessmentService.createPending(student, version, session, score)`: tính số liệu §4.1, xếp hạng §4.2, gợi ý §5.1, lưu `status = PENDING` và **đăng ký sự kiện `FinalFeedbackRequested(assessmentId)` ngay bên trong `createPending`** (bắt qua `@TransactionalEventListener(phase = AFTER_COMMIT)` để gọi worker viết nhận xét §4.3 — `FinalTestService` không tự bắn event này).
5. Outbox `FINAL_TEST_COMPLETED` (payload giống `PLACEMENT_COMPLETED`: `overallCefr`, `skipped = false`, `skills{score,cefr}`, thêm `assessmentId`, `roadmapVersion`).

Trả CEFR ngay (`FinalTestCompleteResponse`), không chờ nhận xét AI. Nếu phiên đã nộp hoặc đụng unique `(student_id, roadmap_version)` → `5102` (`FINAL_TEST_ALREADY_TAKEN`).

### 3.4 Learner model (N3)

`LearnerModelConsumer` nhận thêm `FINAL_TEST_COMPLETED` → `LearnerProfileService.applyFinalTest(event)`: tách hàm chung `applyAssessment(event, source, confidence, overwritePracticed)`, đặt `cefrSource = "FINAL_TEST"`, độ tin tối thiểu `final-test-confidence` (`0.800`), ghi đè cả kỹ năng đã `PRACTICE` (giữ nguyên `SPEAKING`). Các consumer khác (`ProgressSnapshotConsumer`, `TodayPlanInvalidationConsumer`, `StudentActivityService`) đã nhận thêm `FINAL_TEST_COMPLETED`; `MilestoneConsumer` không cần.

### 3.5 Bỏ qua bài (ĐT §3.3)

`skip` đóng phiên `FINAL` đang dở (nếu có), lấy CEFR tổng hiện tại từ `learner_profiles` (fallback về `student_onboarding.placement_cefr_level` hoặc `A2`), gọi `finalAssessmentService.createSkipped(studentId, version, currentLevel)` tạo `course_assessments` với `skipped = true`, `session_id = NULL`, `status = READY`, `feedback = NULL`, kèm `recommendation`. Không phát `FINAL_TEST_COMPLETED`. Chiếm luôn lượt của phiên bản lộ trình.

---

## 4. Báo cáo

### 4.1 `skills` (JSONB)

```json
{
  "items": [
    { "skill": "LISTENING", "inTest": true,
      "cefrBefore": "A2", "cefrAfter": "A2", "scoreBefore": 48, "scoreAfter": 55,
      "levelGain": 0, "practiceScore": 52, "evidence": 6, "lowEvidence": false,
      "detail": { "weakQuestionTypes": ["DETAIL"] } },
    { "skill": "SPEAKING", "inTest": false, "cefrAfter": "A2", "scoreAfter": 61, "evidence": 9 }
  ],
  "overview": { "weeks": 8, "studyMinutes": 1240, "activeDays": 41, "activities": 156 }
}
```

| Trường | Nguồn |
|---|---|
| `cefrBefore`, `scoreBefore` | `student_onboarding.placement_*`; `placement_skipped` → `null` (N1) |
| `cefrAfter`, `scoreAfter` | Kết quả bài; dòng `SPEAKING` từ `learner_skill_states` (N2) |
| `practiceScore`, `evidence` | Trung bình / số lượt luyện của kỹ năng từ `learning_events` trong khoảng `roadmap_versions.generated_at` → lúc nộp (`SKILL_EXERCISE_COMPLETED`, `PRONUNCIATION_PRACTICED`, `VOCAB_REVIEWED`, `SPEAKING_SESSION_EVALUATED`) |
| `detail` | Từ vựng: số từ thuộc / hay quên (bảng ôn từ); Phát âm: 3 âm điểm thấp nhất; Đọc / Nghe / Ngữ pháp: dạng câu sai nhiều nhất trong `skill_exercise_attempts` |
| `overview` | `student_daily_activity` trong cùng khoảng thời gian |

`lowEvidence = evidence < 3` (cấu hình).

### 4.2 Xếp hạng (ĐT §5.2)

`StrengthWeaknessRanker` (lớp thuần, không truy cập DB, test đơn vị đầy đủ), đầu vào là các `items` có `inTest = true`:

- Mạnh: sắp `cefrAfter` giảm, rồi `levelGain` giảm; lấy tối đa 3 kỹ năng có `cefrAfter ≥ CEFR tổng`.
- Yếu: sắp `cefrAfter` tăng, rồi `levelGain` tăng; lấy tối đa 3 kỹ năng có `cefrAfter ≤ CEFR tổng`; kỹ năng thấp hơn CEFR tổng ≥ 1 bậc luôn vào.
- Không trùng: kỹ năng đã vào "yếu" vì thấp hơn tổng thì loại khỏi "mạnh"; còn lại ưu tiên danh sách đến trước.
- `placementSkipped` → bỏ tiêu chí `levelGain` (N1).

### 4.3 Nhận xét (ĐT §5.3, Q4)

```
createPending ──after commit──► FinalFeedbackWorker.generate(id)   (@Async, executor riêng 2 luồng)
                                   │  1. FinalFeedbackPromptBuilder: JSON số liệu (ĐT §5.3 "Gửi gì cho AI")
                                   │  2. AiTextService.generateFinalFeedback(prompt) → JSON
                                   │  3. FinalFeedbackValidator: schema, skill ∈ danh sách, độ dài, số khớp
                                   │  sai → thử lại 1 lần; vẫn sai / lỗi / timeout → FinalFeedbackTemplate
                                   └► status READY, feedback, feedback_source, thông báo FINAL_REPORT
@Scheduled(sweep-ms): báo cáo PENDING quá 5 phút → chạy lại generate (mất job khi restart)
```

- Gọi AI **không** qua `@RateLimitedAi` / hạn mức gói (ĐT §5.3). Gemini lỗi 429 → dùng mẫu ngay, không chờ.
- `generate` idempotent: khóa dòng `FOR UPDATE`, đã `READY` thì bỏ qua; tăng `feedback_attempts`.
- Validator số liệu: tách các số trong `text`, mỗi số phải xuất hiện trong prompt (điểm, CEFR, số tuần…); có số lạ → coi là sai.
- `FinalFeedbackTemplate`: câu mẫu theo số liệu cho `summary`, mỗi điểm mạnh / yếu, lời khuyên cố định theo kỹ năng (vd. Nghe → "Làm thêm bài Nghe ở mục Luyện kỹ năng").

### 4.4 Đọc báo cáo

`FinalAssessmentResponse`: `id, roadmapVersion, status, skipped, placementSkipped, cefrBefore, cefrAfter, overview, skills[], strengths[], weaknesses[], feedback, feedbackSource, recommendation, nextRoadmapVersion, completedAt`. `PENDING` thì `feedback = null`, client hiện "Đang viết nhận xét…" và chờ thông báo / gọi lại.

Giáo viên, Admin: `GET /api/v1/teacher/students/{studentId}/final-assessments` trong `TeacherStudentController`, dùng đúng kiểm tra quyền hiện có của controller này (giáo viên chỉ xem học viên trong khóa học mình). Học viên chỉ đọc báo cáo của chính mình (`student_id = currentUser`, không thì 404).

---

## 5. Lộ trình tiếp theo

### 5.1 Gợi ý (`recommendation` JSONB, ĐT §6.1)

```json
{ "rule": "LEVEL_UP", "targetCefr": "B2", "currentCefr": "B1",
  "focusSkills": ["LISTENING", "PRONUNCIATION", "SPEAKING"],
  "dailyStudyMinutes": 20, "goalReached": false }
```

`RoadmapRecommender` (lớp thuần): `rule ∈ LEVEL_UP | HOLD | REVIEW` theo CEFR tổng tăng / giữ / giảm; `focusSkills` = điểm yếu ∪ `focusSkills` khảo sát; `goalReached` khi CEFR mới ≥ mục tiêu khảo sát (nếu khảo sát có).

### 5.2 Xác nhận (`NextRoadmapService.create(assessmentId, request)`)

1. Khóa báo cáo; `next_roadmap_version` đã có → `FINAL_REPORT_ALREADY_USED`.
2. Gộp `request` (tùy chọn `targetCefr`, `dailyStudyMinutes`, `focusSkills`) với `recommendation`; kiểm tra `targetCefr ≥ cefrAfter`.
3. Cập nhật `goal_survey_json` (`focusSkills`, `dailyStudyMinutes`) qua `GoalSurveyParser` để giữ định dạng.
4. Tạo phiên bản lộ trình mới: tách `queueRoadmapGeneration` khỏi `PlacementTestService` thành `RoadmapQueueService.queue(onboarding, level, targetCefr, skillLevels)` dùng chung cho placement và final.
5. Ghi `next_roadmap_version`; trả `RoadmapGenerationStatusResponse` như `/onboarding/roadmap/status`.

### 5.3 Sinh lộ trình (ĐT §6.3)

| Thay đổi | Chỗ |
|---|---|
| `RoadmapJobService.enqueue(userId, version, level, survey, targetCefr, skillLevels)`; lưu 2 cột mới vào job | `RoadmapJobService`, `RoadmapGenerationJob` |
| `generateRoadmap(level, survey, RoadmapOptions options)`: `targetCefrLevel = options.targetCefr ?: nextLevel(level)` | `RoadmapGenerationService` |
| Module Đọc / Nghe / Ngữ pháp dùng `skillLevels[skill]` nếu có và thấp hơn `level`, không thì `level` | `RoadmapContentSnapshotService` |
| Không lặp bài đã làm: thêm tham số `excludeIds` = các bài học viên đã nộp (`skill_exercise_attempts` `SUBMITTED`, theo cả chuỗi phiên bản như `findSubmittedLineageRootIds`); hết bài chưa làm thì gọi lại không loại | `SkillExerciseRepository`, `RoadmapContentSnapshotService` |

Placement gọi với `targetCefr = null`, `skillLevels = null` → hành vi cũ không đổi.

---

## 6. Thông báo

| Khi | Cách làm |
|---|---|
| Hoàn thành lộ trình *(đã có trên `main`)* | `MilestoneCatalog` (case `ROADMAP`) + `MilestoneConsumer`: tiêu đề ĐT §7, `target = {"route": "FINAL_TEST"}`, idempotency key `milestone:{studentId}:ROADMAP:{version}` |
| Báo cáo READY *(Dev B)* | `NotificationOutboxService.enqueue(SYSTEM, …, route FINAL_REPORT, assessmentId)` trong cùng transaction chuyển `READY` |
| Nhắc sau 3 ngày *(đã có trên `main`)* | `ReminderService.remindFinalTests` (mỗi giờ): có `ROADMAP_COMPLETED` cho phiên bản hiện tại ≥ 3 ngày (`final-test.reminder-after-days`), chưa có `course_assessments`, idempotency key `final-test-reminder:{studentId}:{version}`, `target = {"route": "FINAL_TEST"}` |

Dev B cập nhật thêm cả 2 route `FINAL_TEST`, `FINAL_REPORT` vào bảng route trong `notifications_mobile_guide.md`.

---

## 7. Mã lỗi

| Tên | `code` | HTTP | Khi nào |
|---|---|---|---|
| `FINAL_TEST_NOT_ELIGIBLE` | 5101 | 409 | Chưa đủ điều kiện (`NO_PLACEMENT`, `ROADMAP_GENERATING`, `ROADMAP_NOT_COMPLETED`); kèm `data.reason` (§3.2) |
| `FINAL_TEST_ALREADY_TAKEN` | 5102 | 409 | Đã có báo cáo cho phiên bản lộ trình hiện tại |
| `FINAL_REPORT_ALREADY_USED` | 5103 | 409 | Báo cáo đã dùng tạo lộ trình |
| `FINAL_REPORT_NOT_FOUND` | 5104 | 404 | Không có / không phải của mình |

---

## 8. Xóa tài khoản, bảo mật

- `AccountDataPurgeService`: đã thêm `DELETE FROM course_assessments WHERE student_id = ?` ngay trước `placement_test_sessions` trong `DELETE_PERSONAL_DATA_SQL` (đảm bảo xóa sạch cả ở luồng `purge` giữ dòng ẩn danh lẫn `hardDelete`).
- `SecurityConfig`: `/api/v1/final-test/**` yêu cầu đăng nhập (`.authenticated()`), `@PreAuthorize("hasRole('STUDENT')")` ở controller.
- Prompt AI chỉ chứa tên gọi và số liệu tổng hợp (ĐT §5.3 "Không gửi").

---

## 9. Web

Trang chi tiết học viên (`StudentDetailPage`): thẻ "Đánh giá cuối khóa" gọi API §4.4: CEFR trước → sau, bảng kỹ năng trước / sau, điểm mạnh / yếu, nhận xét, nguồn nhận xét (AI / mẫu), ngày làm; nhiều báo cáo thì chọn theo phiên bản lộ trình. Không có báo cáo thì không hiện thẻ.

---

## 10. Kiểm thử

| Mức | Nội dung |
|---|---|
| Đơn vị | `StrengthWeaknessRanker` (mọi nhánh §4.2, N1), `RoadmapRecommender`, `FinalFeedbackValidator` (skill lạ, số lạ, quá dài), `FinalFeedbackTemplate` |
| Service (Mockito) | Điều kiện §3.2 từng lý do; `complete` không ghi `placement_*`, tạo PENDING, phát event; nộp hai lần → 5102; `skip`; `next-roadmap` hai lần → 5103 |
| Repository (Postgres thật) | `findBestAvailableForStudent`: ưu tiên câu chưa gặp, rồi câu gặp lâu nhất ở CEFR gần nhất; unique index phiên đang làm theo `purpose`; `findFinalTestReminders` |
| Hồi quy placement | Test placement hiện có chạy xanh; placement và final cùng lúc không đụng nhau |
| Worker | AI trả JSON sai 2 lần → `TEMPLATE`; AI 429 → `TEMPLATE`; chạy `generate` hai lần → một kết quả, một thông báo |
