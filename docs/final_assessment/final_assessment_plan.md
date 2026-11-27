# Kế hoạch thực hiện: Kiểm tra cuối khóa (2 dev song song)

| | |
|---|---|
| Ngày lập | 28/10/2026 (cập nhật 30/10/2026 sau khi merge PR A `#132`) |
| Thiết kế | [final_assessment_design.md](final_assessment_design.md) (TK §x) |
| Đặc tả | [final_assessment_spec.md](final_assessment_spec.md) (ĐT §x) |
| Hướng dẫn Mobile | [final_assessment_mobile_guide.md](final_assessment_mobile_guide.md) |
| Thời lượng | 4 ngày làm việc + 0,5 ngày ghép và kiểm thử chung |
| Nhánh | Mỗi dev một nhánh từ `main`: `feat/final-test` (Dev A — **đã merge vào `main` @ `9f32b9f`**), `feat/final-report` (Dev B); PR vào `main`, A trước B |

## 1. Chia việc

Chia theo **luồng dữ liệu**: Dev A làm từ "học xong lộ trình" tới lúc có dòng `course_assessments` `PENDING`; Dev B làm từ dòng `PENDING` tới báo cáo, lộ trình mới và giao diện. Chỗ chạm nhau duy nhất là `FinalAssessmentService.createPending(...)`, chốt ở ngày 0.

| | **Dev A: Bài kiểm tra (ĐÃ XONG — PR #132)** | **Dev B: Báo cáo và lộ trình** |
|---|---|---|
| Code chính | Tách `CatSessionService` + `CatScoreCalculator` theo `purpose`, `FinalTestService`, `FinalTestController` | `FinalAssessmentService`, `StrengthWeaknessRanker`, `RoadmapRecommender`, worker nhận xét, `NextRoadmapService`, `FinalReportController` |
| Năng lực | Event `FINAL_TEST_COMPLETED`, `applyFinalTest` (N3) | |
| Lộ trình | Giữ nguyên `PlacementTestService.queueRoadmapGeneration` cho B | `RoadmapQueueService`, `targetCefr`, bậc theo kỹ năng, không lặp bài (ĐT §6.3) |
| Thông báo | `FINAL_TEST` (`MilestoneCatalog` + `MilestoneConsumer`), nhắc sau 3 ngày (`ReminderService`) | `FINAL_REPORT` + cập nhật `notifications_mobile_guide.md` |
| Khác | Xóa tài khoản (`AccountDataPurgeService`), `SecurityConfig`, phần làm bài trong `final_assessment_mobile_guide.md` | API giáo viên, thẻ web, phần báo cáo/lộ trình trong `final_assessment_mobile_guide.md` |

### Ghi chú bàn giao từ PR A cho Dev B (khi rebase lên `main` @ `9f32b9f`)

1. **CAT đã tách sạch sang `service/assessment`:** `CatSessionService` và `CatScoreCalculator` xử lý toàn bộ luồng câu hỏi / chấm điểm CAT. `PlacementTestService` đã gọn còn ~345 dòng nhưng **vẫn giữ nguyên hàm `queueRoadmapGeneration(...)`** để Dev B tách thành `RoadmapQueueService` ở Ngày 4 đúng như kế hoạch.
2. **Tách riêng `FinalReportController`:** `FinalTestController` chỉ chứa 7 endpoint làm bài (`eligibility`, `start`, `next-question`, `submit-answer`, `pronunciation/submit-answer`, `{sessionId}/complete`, `skip`). Dev B tạo **`FinalReportController`** riêng cùng `@RequestMapping("/api/v1/final-test")` và `@PreAuthorize("hasRole('STUDENT')")` cho `GET /reports`, `GET /reports/{id}`, `POST /reports/{id}/next-roadmap` (`SecurityConfig` đã bật `.authenticated()` cho `/api/v1/final-test/**`).
3. **Sự kiện `FinalFeedbackRequested`:** `FinalTestService.complete` chỉ gọi `finalAssessmentService.createPending(...)` và không tự phát Spring application event. Dev B phát `FinalFeedbackRequested(assessmentId)` ngay bên trong `FinalAssessmentServiceImpl.createPending(...)` (bắt bằng `@TransactionalEventListener(phase = AFTER_COMMIT)`).
4. **Cấu hình `application.yaml`:** Đã có sẵn `final-test.max-questions`, `final-test.reminder-after-days`, `reminders.final-test.enabled` và `adaptive.learner.final-test-confidence`. Dev B chỉ việc thêm nhánh con `feedback:` dưới `final-test:`.
5. **Tài liệu Mobile:** Đã tạo [final_assessment_mobile_guide.md](final_assessment_mobile_guide.md) ghi đầy đủ phần API làm bài cuối khóa cho Flutter; Dev B bổ sung tiếp mục 6 (`GET /reports`, `GET /reports/{id}`, `POST /reports/{id}/next-roadmap`) và cập nhật 2 route `FINAL_TEST`, `FINAL_REPORT` vào [notifications_mobile_guide.md](../notifications/notifications_mobile_guide.md).

## 2. Ngày 0: commit nền chung

**Đã làm** (28/10): mục 2–5 dưới đây, cộng toàn bộ migration (`V99__final_assessment_schema.sql`: cột `purpose` / `roadmap_version`, index một phiên đang làm theo loại bài, bảng `course_assessments`, cột `target_cefr` / `skill_levels` của job) và map các cột mới vào `PlacementTestSession`, `RoadmapGenerationJob`. Đã kiểm tra: chạy đủ migration trên Postgres trống, Hibernate `validate` khớp mọi entity; test placement / roadmap / learner model xanh. Vì vậy **không dev nào phải viết migration** cho chức năng này.

Nội dung commit nền:

1. Chốt các câu còn mở của đặc tả (Q1, Q2, Q4, Q5, N1, N3–N5); giả định hiện tại ở TK §0.
2. `ErrorCode`: 4 mã 5101–5104 (TK §7).
3. Enum: `TestPurpose`, `CourseAssessmentStatus`, `FeedbackSource`, `LearningEventType.FINAL_TEST_COMPLETED`.
4. Entity `CourseAssessment` + `CourseAssessmentRepository`.
5. Hợp đồng giữa A và B:

```java
// service/assessment; Dev B cài đặt đầy đủ, Dev A gọi trong FinalTestService.complete / skip
public interface FinalAssessmentService {
    CourseAssessment createPending(Long studentId, int roadmapVersion, Long sessionId, SessionScore score);
    CourseAssessment createSkipped(Long studentId, int roadmapVersion, CefrLevel currentLevel);
}
public record SessionScore(CefrLevel overall, Map<Skill, CefrLevel> skillCefrs, SkillScores scores) {}
```

Bản cài đầu (`FinalAssessmentServiceImpl`, có trong commit nền) đã lưu được báo cáo: CEFR / điểm trước và sau từng kỹ năng, `recommendation = {}`, chưa viết nhận xét. A dùng ngay để chạy luồng đầu cuối; B thay dần bằng bản đầy đủ.

6. Kiểm tra production (người có quyền DB, cần xin phép): số câu hỏi placement theo kỹ năng × bậc; số bài luyện `PUBLISHED` theo kỹ năng × bậc (N5); có học viên nào hai phiên placement đang mở (điều kiện của unique index V99).

## 3. Lịch

### Dev A (Đã hoàn thành — PR `#132`)

| Ngày | Việc | Trạng thái |
|---|---|---|
| 1 | Mọi truy vấn phiên lọc `purpose` (repository, `PlacementSessionExpiryService`, `OnboardingLifecycleService`); `requireSession(…, purpose)`; tách `openSession`, `scoreSession`, `maxQuestions(purpose)` (TK §2.1) | Xong (`810eea5`) |
| 2 | `findBestAvailableForStudent` (TK §2.3) + test với Postgres thật; mức bắt đầu từ learner model (TK §2.4); `FinalTestService.eligibility`, `start` (TK §3.2); tách sạch `CatSessionService` & `CatScoreCalculator` | Xong (`57732ec`, `d01f6b1`) |
| 3 | `FinalTestController` đủ endpoint làm bài (TK §3.1) gồm phát âm; `complete` (TK §3.3) gọi `createPending`; `skip`; event `FINAL_TEST_COMPLETED` + `applyFinalTest` + các consumer (TK §3.4) | Xong (`12483bf`) |
| 4 | Thông báo `FINAL_TEST` (`MilestoneCatalog`), nhắc 3 ngày (`ReminderService`), xóa tài khoản, `SecurityConfig`; test service + Postgres IT; merge **PR A** | Xong (`1e48782`, merge `9f32b9f`) |

### Dev B

| Ngày | Việc | Xong khi |
|---|---|---|
| 1 | `StrengthWeaknessRanker`, `RoadmapRecommender` (lớp thuần) + test đơn vị đủ nhánh ĐT §5.2, §6.1, N1, N2 | Test đơn vị xanh |
| 2 | Số liệu `skills` (TK §4.1): trước / sau, `practiceScore`, `evidence`, `detail`, `overview`; `createPending`, `createSkipped` thật; `FinalReportController` + API đọc báo cáo (học viên, giáo viên) (TK §4.4) | Gọi `createPending` với dữ liệu mẫu ra đúng JSON TK §4.1; giáo viên khác khóa học bị chặn |
| 3 | Worker nhận xét (TK §4.3): prompt, `AiTextService.generateFinalFeedback`, validator, bản mẫu, quét PENDING, thông báo `FINAL_REPORT` | AI lỗi / JSON sai → `TEMPLATE`; chạy hai lần → một kết quả |
| 4 | `RoadmapQueueService` (tách từ `PlacementTestService` sau khi rebase lên `main` đã có PR A); `NextRoadmapService`; `RoadmapGenerationService` / `RoadmapContentSnapshotService` (target, bậc theo kỹ năng, không lặp bài) (TK §5) | Xác nhận → đúng một phiên bản lộ trình mới, module đúng bậc kỹ năng, không lặp bài đã làm |
| 4,5 | Thẻ web "Đánh giá cuối khóa" (TK §9); hoàn thiện mục báo cáo trong `final_assessment_mobile_guide.md` + `notifications_mobile_guide.md`; **PR B** | PR được duyệt |

### Ngày 5 (buổi sáng, cả hai)

Ghép trên `main`, chạy toàn bộ test, đi hết tiêu chí nghiệm thu ĐT §12 trên môi trường dev (DB + Redis thật): học xong một lộ trình mẫu → thông báo → làm bài → báo cáo → lộ trình mới. Ghi `change_log.md`.

## 4. Điểm dễ đụng nhau

| File | Ai sửa | Cách tránh |
|---|---|---|
| `ErrorCode`, enum, entity, migration | Ngày 0 (đã làm) | Commit nền trước khi tách nhánh |
| `PlacementTestService` | A (đã merge vào `main`), B (ngày 4: tách `queueRoadmapGeneration`) | PR A đã vào `main`, B rebase rồi tách `RoadmapQueueService` |
| `FinalTestController` vs `FinalReportController` | A: `FinalTestController`; B: `FinalReportController` | Hai class riêng cùng prefix `/api/v1/final-test` |
| `RoadmapJobService`, `RoadmapGenerationJob` | B | Cột và field đã có trong commit nền |
| `LearnerModelConsumer`, các consumer | A (đã làm) | B không sửa |
| `NotificationOutboxService`, `MilestoneCatalog`, `ReminderService` | A: `FINAL_TEST`, nhắc (đã làm); B: `FINAL_REPORT` | B chỉ gọi `enqueue`, không sửa catalog |
| `application.yaml` | A: `final-test.max-questions`, `final-test.reminder-after-days`, `adaptive.learner.final-test-confidence`; B: `final-test.feedback.*` | B thêm khối con `feedback:` dưới `final-test:` |

## 5. Rủi ro

| Rủi ro | Ứng phó |
|---|---|
| Tách `purpose` làm hỏng placement đang chạy | Đã kiểm chứng ở PR A (1.027 unit test + 14 Postgres integration test xanh) |
| Unique index V99 lỗi vì dữ liệu cũ | Kiểm tra ở ngày 0; migration đóng phiên trùng trước khi tạo index |
| Ngân hàng câu hỏi ít, bài cuối khóa gặp lại câu đầu vào | Truy vấn TK §2.3 vẫn chạy (dùng lại câu cũ nhất ở CEFR gần nhất); báo admin bổ sung câu |
| Kho bài luyện mỏng (N5) | Lộ trình vẫn tạo được, ít module hơn; admin sinh thêm bài trước khi mở chức năng |
| AI chậm / lỗi | Bản mẫu, quét PENDING; báo cáo không bao giờ treo |
| Mobile chưa có màn | Backend vào `main` không ảnh hưởng ai: chức năng chỉ hiện khi app gọi `/final-test`. Thông báo `FINAL_TEST` trên app cũ: app bỏ qua route lạ không crash (theo `notifications_mobile_guide.md`) |
