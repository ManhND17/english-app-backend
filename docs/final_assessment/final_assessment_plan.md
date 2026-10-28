# Kế hoạch thực hiện: Kiểm tra cuối khóa (2 dev song song)

| | |
|---|---|
| Ngày lập | 28/10/2026 |
| Thiết kế | [final_assessment_design.md](final_assessment_design.md) (TK §x) |
| Đặc tả | [final_assessment_spec.md](final_assessment_spec.md) (ĐT §x) |
| Thời lượng | 4 ngày làm việc + 0,5 ngày ghép và kiểm thử chung |
| Nhánh | Mỗi dev một nhánh từ `main`: `feat/final-test` (Dev A), `feat/final-report` (Dev B); PR vào `main`, A trước B |

## 1. Chia việc

Chia theo **luồng dữ liệu**: Dev A làm từ "học xong lộ trình" tới lúc có dòng `course_assessments` `PENDING`; Dev B làm từ dòng `PENDING` tới báo cáo, lộ trình mới và giao diện. Chỗ chạm nhau duy nhất là `FinalAssessmentService.createPending(...)`, chốt ở ngày 0.

| | **Dev A: Bài kiểm tra** | **Dev B: Báo cáo và lộ trình** |
|---|---|---|
| Code chính | `PlacementTestService` tách theo `purpose`, `FinalTestService`, `FinalTestController` | `FinalAssessmentService`, `StrengthWeaknessRanker`, `RoadmapRecommender`, worker nhận xét, `NextRoadmapService` |
| Năng lực | Event `FINAL_TEST_COMPLETED`, `applyFinalTest` (N3) | |
| Lộ trình | | `RoadmapQueueService`, `targetCefr`, bậc theo kỹ năng, không lặp bài (ĐT §6.3) |
| Thông báo | `FINAL_TEST` (sửa `MilestoneCatalog`), nhắc sau 3 ngày | `FINAL_REPORT` |
| Khác | Xóa tài khoản, `SecurityConfig` | API giáo viên, thẻ web, tài liệu mobile |

## 2. Ngày 0: commit nền chung

**Đã làm** (28/10, chưa push): mục 2–5 dưới đây, cộng toàn bộ migration (`V99__final_assessment_schema.sql`: cột `purpose` / `roadmap_version`, index một phiên đang làm theo loại bài, bảng `course_assessments`, cột `target_cefr` / `skill_levels` của job) và map các cột mới vào `PlacementTestSession`, `RoadmapGenerationJob`. Đã kiểm tra: chạy đủ migration trên Postgres trống, Hibernate `validate` khớp mọi entity; test placement / roadmap / learner model xanh. Vì vậy **không dev nào phải viết migration** cho chức năng này; việc migration đã bỏ khỏi bảng việc của Dev A.

Nội dung commit nền (một commit lên `main` trước khi tách nhánh, để không sửa trùng file):

1. Chốt các câu còn mở của đặc tả (Q1, Q2, Q4, Q5, N1, N3–N5); giả định hiện tại ở TK §0.
2. `ErrorCode`: 4 mã 5101–5104 (TK §7).
3. Enum: `TestPurpose`, `CourseAssessmentStatus`, `FeedbackSource`, `LearningEventType.FINAL_TEST_COMPLETED`.
4. Entity `CourseAssessment` + `CourseAssessmentRepository` (chưa cần migration để biên dịch).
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

### Dev A

| Ngày | Việc | Xong khi |
|---|---|---|
| 1 | Mọi truy vấn phiên lọc `purpose` (repository, `PlacementSessionExpiryService`, `OnboardingLifecycleService`); `requireSession(…, purpose)`; tách `openSession`, `scoreSession`, `maxQuestions(purpose)` (TK §2.1) | Toàn bộ test placement cũ xanh; migration chạy trên DB sạch và DB có dữ liệu |
| 2 | `findBestAvailableForStudent` (TK §2.3) + test với Postgres thật; mức bắt đầu từ learner model (TK §2.4); `FinalTestService.eligibility`, `start` (TK §3.2) | Bắt đầu được bài, câu không lặp với bài đầu vào, mức bắt đầu đúng |
| 3 | `FinalTestController` đủ endpoint (TK §3.1) gồm phát âm; `complete` (TK §3.3) gọi `createPending`; `skip`; event `FINAL_TEST_COMPLETED` + `applyFinalTest` + các consumer (TK §3.4) | Làm hết 25 câu → có `course_assessments` `PENDING`, learner model đổi, `placement_*` không đổi; nộp lần hai → 5102 |
| 4 | Thông báo `FINAL_TEST` (`MilestoneCatalog`), nhắc 3 ngày (`ReminderService`), xóa tài khoản, `SecurityConfig`; test service; **PR A** | PR được duyệt và vào `main` cuối ngày 4 |

### Dev B

| Ngày | Việc | Xong khi |
|---|---|---|
| 1 | `StrengthWeaknessRanker`, `RoadmapRecommender` (lớp thuần) + test đơn vị đủ nhánh ĐT §5.2, §6.1, N1, N2 | Test đơn vị xanh |
| 2 | Số liệu `skills` (TK §4.1): trước / sau, `practiceScore`, `evidence`, `detail`, `overview`; `createPending`, `createSkipped` thật; API đọc báo cáo (học viên, giáo viên) (TK §4.4) | Gọi `createPending` với dữ liệu mẫu ra đúng JSON TK §4.1; giáo viên khác lớp bị chặn |
| 3 | Worker nhận xét (TK §4.3): prompt, `AiTextService.generateFinalFeedback`, validator, bản mẫu, quét PENDING, thông báo `FINAL_REPORT` | AI lỗi / JSON sai → `TEMPLATE`; chạy hai lần → một kết quả |
| 4 | `RoadmapQueueService` (tách từ `PlacementTestService`, **phối hợp với A** vì cùng file, làm sau khi PR A vào); `NextRoadmapService`; `RoadmapGenerationService` / `RoadmapContentSnapshotService` (target, bậc theo kỹ năng, không lặp bài) (TK §5) | Xác nhận → đúng một phiên bản lộ trình mới, module đúng bậc kỹ năng, không lặp bài đã làm |
| 4,5 | Thẻ web "Đánh giá cuối khóa" (TK §9); tài liệu mobile; **PR B** (rebase lên `main` đã có PR A) | PR được duyệt |

### Ngày 5 (buổi sáng, cả hai)

Ghép trên `main`, chạy toàn bộ test, đi hết tiêu chí nghiệm thu ĐT §12 trên môi trường dev (DB + Redis thật): học xong một lộ trình mẫu → thông báo → làm bài → báo cáo → lộ trình mới. Ghi `change_log.md`.

## 4. Điểm dễ đụng nhau

| File | Ai sửa | Cách tránh |
|---|---|---|
| `ErrorCode`, enum, entity, migration | Ngày 0 (đã làm) | Commit nền trước khi tách nhánh |
| `PlacementTestService` | A (ngày 1–3), B (ngày 4: tách `queueRoadmapGeneration`) | B chỉ đụng sau khi PR A vào `main` |
| `RoadmapJobService`, `RoadmapGenerationJob` | B | Cột và field đã có trong commit nền |
| `LearnerModelConsumer`, các consumer | A | B không sửa |
| `NotificationOutboxService`, `MilestoneCatalog`, `ReminderService` | A: `FINAL_TEST`, nhắc; B: `FINAL_REPORT` | B chỉ gọi `enqueue`, không sửa catalog |
| `application.yaml` | A: `final-test.max-questions`, `adaptive.learner.final-test-confidence`; B: `final-test.feedback.*` | Mỗi người một khóa con riêng; xung đột chỉ là ghép dòng |

## 5. Rủi ro

| Rủi ro | Ứng phó |
|---|---|
| Tách `purpose` làm hỏng placement đang chạy | Ngày 1 của A chỉ làm việc này, xong khi test placement cũ xanh; review kỹ mọi truy vấn phiên |
| Unique index V99 lỗi vì dữ liệu cũ | Kiểm tra ở ngày 0; migration đóng phiên trùng trước khi tạo index |
| Ngân hàng câu hỏi ít, bài cuối khóa gặp lại câu đầu vào | Truy vấn TK §2.3 vẫn chạy (dùng lại câu cũ nhất); báo admin bổ sung câu |
| Kho bài luyện mỏng (N5) | Lộ trình vẫn tạo được, ít module hơn; admin sinh thêm bài trước khi mở chức năng |
| AI chậm / lỗi | Bản mẫu, quét PENDING; báo cáo không bao giờ treo |
| Mobile chưa có màn | Backend vào `main` không ảnh hưởng ai: chức năng chỉ hiện khi app gọi `/final-test`. Thông báo `FINAL_TEST` trên app cũ: kiểm tra app cũ bỏ qua route lạ (theo `notifications_mobile_guide.md`), nếu không thì giữ route `ROADMAP` cho tới khi app mới phát hành |
