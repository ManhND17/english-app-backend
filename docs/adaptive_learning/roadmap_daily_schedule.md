# Lộ trình theo ngày · chặng 7 ngày, kiểm tra cuối chặng và Today Plan

> Áp dụng từ `rulesVersion` `2026-12-06.2`, roadmap `schemaVersion` 4, migration `V160`. Tài liệu liên quan:
> [Thiết kế Module 5](adaptive_learning_design.md) (mục 2.5, 6.1) · [Hướng dẫn mobile](adaptive_learning_mobile_guide.md)
> (mục 4.1, 7.1) · [Tham số v2](v2/adaptive_v2_parameters.md) (mục 6) · Changelog mobile
> [05/12](../mobile/changelog/mobile_changes_2026-12-05_roadmap_days.md) và
> [06/12](../mobile/changelog/mobile_changes_2026-12-06_roadmap_checkpoint.md) (mục 7: giới hạn theo số phút).

Mỗi chặng của lộ trình được chia sẵn thành **7 ngày học** có thời lượng gần bằng nhau. Mỗi bài (từ, âm, kịch bản giao
tiếp, bài đọc/nghe/ngữ pháp) thuộc đúng một ngày và được lưu trong lộ trình. Today Plan giao bài của **ngày hiện tại**,
vừa với số phút học viên chọn lúc onboarding; phần không vừa để hôm sau. Ngày chưa xong thì hôm sau chỉ giao phần còn
thiếu, không lấy ngày mới. Học xong 7 ngày thì làm **bài kiểm tra cuối
chặng**; đạt 70% mới mở chặng sau.

## 1. Vì sao đổi

- Trước đây Today Plan lấy cả học phần đang học làm một mục (ví dụ mọi từ của chủ đề) và xong học phần thì kéo ngay học
  phần kế tiếp vào trong ngày. Học viên vì vậy phải làm gần hết một chặng trong một ngày.
- Lộ trình không có khái niệm ngày: không biết bài nào thuộc ngày mấy, phát âm ngày nào học âm gì.
- Bài được tính xong chỉ cần "đã mở": từ có bản ghi tiến độ, âm có một lần luyện bất kỳ điểm nào.
- Chặng sau mở ngay khi học phần chặng trước xong, không có bước kiểm tra lại.

## 2. Chia chặng thành 7 ngày (`RoadmapDayPlanner`)

Mỗi loại học phần có một khung ngày. Thứ tự xếp: phát âm trước, rồi các bài dài, cuối cùng từ vựng lấp vào ngày nhẹ.

| Loại học phần | Khung ngày | Cách xếp |
|---|---|---|
| `IPA_PRONUNCIATION` | 1–7 | Rải đều theo thứ tự: `ngày = 1 + i × 7 / số âm` |
| `GRAMMAR` | 3 | Cố định |
| `SPEAKING` | 4–5 | Mỗi kịch bản vào ngày nhẹ hơn trong khung |
| `READING` | 6 | Cố định |
| `LISTENING` | 7 | Cố định |
| `VOCABULARY` | 1–5 | Từng từ vào ngày nhẹ nhất (theo phút) trong khung; một ngày nhận tối đa 2 × phần chia đều |

Bài trong một ngày luôn giữ thứ tự nội dung của học phần. Phút mỗi bài lấy từ `adaptive.roadmap.minutes.*`
(từ 0,5 · âm 1,5 · kịch bản 8 · đọc 10 · nghe 10 · ngữ pháp 7 · loại khác 5).

Ví dụ chặng 30 từ, 12 âm, 2 kịch bản, đủ Đọc/Nghe/Ngữ pháp:

| Ngày | Bài | Phút |
|---|---|---|
| 1 | 12 từ, 2 âm | 9 |
| 2 | 12 từ, 2 âm | 9 |
| 3 | 3 từ, 2 âm, Ngữ pháp | 11,5 |
| 4 | 3 từ, 1 âm, Giao tiếp 1 | 11 |
| 5 | 2 âm, Giao tiếp 2 | 11 |
| 6 | 2 âm, Đọc | 13 |
| 7 | 1 âm, Nghe | 11,5 |

Cách cũ (rải đều từng loại) cho ngày nhẹ nhất 6 phút, nặng nhất 14 phút; nay chênh lệch còn khoảng 4 phút.

- Ngày không có bài nào thì bỏ qua. Ít bài hơn số ngày của khung thì mỗi bài một ngày, ưu tiên ngày nhẹ.
- Chặng cuối của lộ trình ngắn (dưới 4 chặng) nhận nhiều nhóm âm; ngày vì vậy có thể có nhiều âm hơn.

**Lưu trữ.** Mỗi `RoadmapModule` trong `student_onboarding.roadmap_json` có `days: [{dayNumber, contentItemIds}]`.
Lộ trình mới được chia lúc sinh (`RoadmapGenerationService`); lộ trình cũ được chia khi đọc lần đầu
(`RoadmapContentResolver`) và ghi lại một lần. Cách chia là tất định nên đọc đồng thời vẫn ra cùng kết quả. Học phần có
`days` không khớp `contentItemIds` được chia lại, tính quanh các học phần còn khớp.

## 3. Khi nào một bài tính là xong (`RoadmapContentCompletion`)

Một nguồn duy nhất cho tiến độ lộ trình và mục Today Plan:

| Loại | Điều kiện | Tham số |
|---|---|---|
| Từ vựng | `student_vocabulary_progress.correct_count ≥ 1` | `adaptive.roadmap.min-correct-answers` |
| Phát âm | Có lần luyện âm đó với `overall_score ≥ 60` | `adaptive.roadmap.min-pronunciation-score` |
| Giao tiếp | Có phiên nói `COMPLETED` của kịch bản | — |
| Đọc / Nghe / Ngữ pháp | Đã nộp bài (theo bài gốc, tính cả bản sinh lại) | — |

Học phần đã ghi `COMPLETED` trong `roadmap_module_progress` vẫn giữ trạng thái xong; điều kiện mới chỉ áp cho bài
chưa xong.

## 4. Tiến độ (`GET /onboarding/roadmap/progress`)

- Mỗi ngày của học phần có `doneCount`, `isCompleted` và `remainingContentItemIds` (id bài còn thiếu, giữ thứ tự).
- Chặng có `days[]` tổng theo ngày và `currentDay` = ngày nhỏ nhất còn bài chưa xong (chỉ chặng đang học).
- Gốc response có `currentDay`; `currentModuleKey` trỏ vào học phần đầu tiên còn bài của ngày đó.
- Chặng (trừ chặng cuối) có `checkpoint`: `state` (`LOCKED` · `AVAILABLE` · `PASSED`), `questionCount`, `passPercent`,
  `attempts`, `bestScorePercent`.
- `pendingCheckpointWeek`: chặng đã học xong mọi bài nhưng chưa qua kiểm tra. Khi có giá trị này, chặng sau
  `isAccessible = false`, `unlockCondition.reasonCode = CHECKPOINT_REQUIRED`, và `currentWeek` trỏ vào chặng chờ kiểm tra.

## 5. Bài kiểm tra cuối chặng

| | |
|---|---|
| Nội dung | Mỗi câu một từ của chặng (tối đa 10, xáo trộn), chọn nghĩa tiếng Việt đúng trong 4 đáp án; 3 đáp án nhiễu là nghĩa của từ khác cùng chặng; chặng có dưới 4 nghĩa khác nhau thì lấy thêm nghĩa của từ cùng trình độ ở chủ đề khác |
| Đạt | `correct × 100 / total` làm tròn ≥ 70 |
| Làm lại | Không giới hạn. Mỗi lần bắt đầu sinh đề mới; đang có lần chưa nộp thì trả lại lần đó |
| Không áp dụng | Chặng cuối; chặng có dưới 4 từ; `adaptive.roadmap.checkpoint.enabled = false` |
| Học viên cũ | Chặng đã học xong trước `adaptive.roadmap.checkpoint.required-from` (giờ phát hành tính năng) không cần kiểm tra (checkpoint = `null`), nên học viên đang ở chặng sau không bị khoá lại. Xét theo thời điểm xong chặng chứ không theo tiến độ chặng sau, vì từ và âm của chặng đang khoá vẫn luyện được ở chỗ khác |

API (chỉ `STUDENT`):

- `POST /api/v1/onboarding/roadmap/stages/{weekNumber}/checkpoint` → bắt đầu hoặc tiếp tục. Lỗi `5026`
  `ROADMAP_CHECKPOINT_NOT_AVAILABLE` (409) khi chặng chưa học xong, đã qua, hoặc không có bài kiểm tra.
- `POST /api/v1/onboarding/roadmap/checkpoints/{checkpointId}/submit` với `{"answers": [0, 2, null, ...]}` (chỉ số đáp
  án 0–3, `null` = bỏ qua). Lỗi `5027` (404, không phải của mình), `5028` (409, đã nộp), `5029` (400, số đáp án lệch).

Đáp án đúng chỉ trả sau khi nộp. Qua bài thì kế hoạch hôm nay được đánh dấu cần tạo lại, nên chặng sau xuất hiện ngay.

Bảng `roadmap_stage_checkpoints` (V160) lưu đề (`questions_json`, có đáp án), câu trả lời, điểm. Unique index một phần
`uk_roadmap_checkpoint_open` bảo đảm mỗi học viên chỉ có một lần chưa nộp cho mỗi chặng; `start` khoá dòng `users` để hai
request đồng thời không cùng tạo đề.

## 6. Today Plan

1. `RoadmapCandidateSource`
   - Có `pendingCheckpointWeek` → một mục `ROADMAP_CHECKPOINT` (5 phút, `navigation.route = ROADMAP_CHECKPOINT`,
     `navigation.weekNumber`), không giao bài ngày nào.
   - Ngược lại → một mục `ROADMAP_MODULE` cho mỗi học phần còn bài ở `currentDay`: `totalUnits` = số bài của ngày,
     `completedUnits` = số đã xong, `target` = `{roadmapVersion, moduleKey, week, day}`,
     `navigation.remainingContentItemIds` = bài còn thiếu, `navigation.destination` = màn của bài còn thiếu đầu tiên
     (`VOCABULARY_TOPIC` + `vocabularyIds` · `IPA_PHONEME` + `phonemeId` · `SPEAKING_SESSION` + `scenarioId` ·
     `SKILL_EXERCISE` + `exerciseId` bản đang xuất bản), `sourceSnapshot.unitsDoneBefore` = số bài đã xong lúc giao,
     `sourceSnapshot.dayLessonsLeft` = số học phần của ngày còn bài lúc giao. Phút = số bài **còn thiếu** × phút mỗi
     bài, làm tròn lên.
2. **Chống kẹt.** Ngày hiện tại đã được luyện ở ít nhất `stall-days` (2) ngày lịch trước mà các mục giao hôm đó chưa
   xong hết → giao thêm bài của ngày kế tiếp, các mục này có `reasonParams.stalledDay`. Học viên vướng một bài khó (ví
   dụ một âm chưa đạt 60 điểm) vẫn tiến được.
   - Một ngày lịch tính là "có luyện" khi mục hôm đó xong thêm bài so với lúc được giao (`completed_units >
     unitsDoneBefore`), **hoặc** hôm đó có lần luyện một bài **còn thiếu** của mục (`navigation.remainingContentItemIds`),
     đạt hay chưa đạt; ôn lại từ đã thuộc không tính (`learning_events`: từ qua
     `VOCAB_REVIEWED`/`VOCAB_ROUND_COMPLETED.payload.vocabularyId`, âm qua `PRONUNCIATION_PRACTICED.payload.phonemeId`,
     kịch bản qua `SPEAKING_SESSION_EVALUATED`, bài kỹ năng qua `SKILL_EXERCISE_COMPLETED`). Chỉ mở app mà không luyện
     thì không tính.
   - Ngày lịch mà học viên làm xong mọi mục được giao hôm đó (phần đã cắt theo số phút) không tính là kẹt, dù ngày học
     còn bài: đó là học đúng nhịp, không phải vướng.
3. `RecommendationScorer` chọn theo thứ tự: bài tập P0/P1 (luôn giữ) → phần bài của ngày lộ trình vừa với số phút còn
   lại → ôn từ đến hạn (`SRS_DUE`) → các mục khác theo giá trị trên phút.
   - Số phút là `budgetMinutes` của request, không gửi thì lấy số phút mỗi ngày học viên chọn ở khảo sát onboarding
     (`dailyStudyMinutes`, 5–120), không có thì 15.
   - Bài lộ trình lấy theo thứ tự học phần, bài không vừa thì bỏ qua để thử bài sau. Phút dành cho lộ trình đã trừ chỗ
     cho mục ôn từ đến hạn (nếu mục này vừa số phút).
   - Luôn có ít nhất **bài đầu tiên của ngày hiện tại** (và bài đầu tiên của ngày kế tiếp khi đang kẹt), dù vượt số
     phút, để người chọn ít phút vẫn đi tiếp lộ trình. Một học phần của ngày không bị chia nhỏ.
   - Ví dụ chọn 5 phút: ngày 1 (12 từ = 6 phút, 2 âm = 3 phút) → hôm đầu giao phần từ vựng, hôm sau giao phần âm.
4. `TodayPlanService` khoá phần lộ trình: những học phần của ngày lộ trình đã được giao hôm nay (mục chưa `REMOVED`, cùng
   `roadmapVersion`) là những học phần duy nhất được giao đến hết ngày lịch, giữ nguyên dù vượt số phút còn lại. Xong
   phần được giao thì hôm đó không thêm bài; muốn học trước thì vào màn Lộ trình. Mục của phiên bản lộ trình cũ (sau khi
   sinh lại lộ trình) không khoá.
5. Mục lộ trình giữ lý do `ROADMAP_NEXT` với `week`/`day`; bước giữ streak (`KEEP_STREAK`) không ghi đè lý do này.
6. `TodayPlanCompletionService` đếm bài của ngày bằng `RoadmapContentCompletion`; mục `ROADMAP_CHECKPOINT` xong khi có
   lần nộp `PASSED` cho chặng đó.
7. `WeakSpeakingCandidateSource` thay `SpeakingCandidateSource`: chỉ khi kỹ năng nói yếu (mastery < 60) hoặc học viên
   chọn mục tiêu nói, gợi ý một kịch bản hệ thống cùng trình độ, chưa hoàn thành và **không thuộc lộ trình**
   (lý do `WEAK_SKILL` / `GOAL_FOCUS`). Kịch bản của lộ trình chỉ đến theo lịch ngày 4–5.

## 7. Thông báo nhắc bài của ngày

`ReminderService` (chạy mỗi giờ) gửi thông báo `SYSTEM` cho học viên có lộ trình, hôm nay chưa học gì:

- Học viên đã chọn `reminderTime` lúc onboarding → nhắc trong giờ đó; chưa chọn → `reminders.roadmap-day.default-hour` (19).
- Nội dung: "Chặng 2 · Ngày 3: 3 từ mới, 2 âm, bài Ngữ pháp. Mở kế hoạch hôm nay để học tiếp nhé!"; nếu đang chờ
  kiểm tra thì nhắc làm bài kiểm tra. `navigation.route = TODAY_PLAN`.
- Mỗi học viên tối đa một lần mỗi ngày (khoá `roadmap-day-reminder:{id}:{date}`). Tắt bằng
  `reminders.roadmap-day.enabled = false`.

## 8. Web quản trị

- `GET /api/v1/teacher/students/{studentId}/progress` có thêm `roadmapDay`: `{week, day, since, calendarDays,
  workedDays, isStalled}` — chặng/ngày hiện tại, ngày lịch bắt đầu được giao, số ngày đã trôi qua, số ngày đã luyện mà
  chưa xong phần được giao hôm đó, và cờ kẹt (`workedDays ≥ stall-days`). `null` khi chưa có lộ trình, đã xong lộ trình hoặc đang chờ kiểm tra cuối chặng;
  `since = null`, `calendarDays = 0` khi ngày hiện tại chưa từng được Today Plan giao.
- `GET /api/v1/admin/adaptive/roadmap-metrics?from&to` (ADMIN), số liệu cho báo cáo:
  - `days[]` theo ngày 1–7: số ngày học đã bắt đầu, đã xong, % xong, % xong ngay trong ngày đầu, số đang kẹt, số ngày
    lịch trung bình để xong. Ngày học tính là xong vào ngày lịch đầu tiên mà mọi mục giao hôm đó đã xong và phủ hết các
    học phần còn bài của ngày (`dayLessonsLeft`). Phần còn lại học ở màn Lộ trình thì ngày tính xong vào lần giao cuối,
    nếu phần giao hôm ấy đã xong và các hôm sau kế hoạch đã sang ngày khác. Người chọn ít phút học một ngày trong nhiều
    ngày lịch là bình thường, nên "% xong ngay trong ngày đầu" thấp chưa chắc là ngày quá nặng.
  - `stages`: số chặng đã xong, số ngày lịch trung bình và trung vị để xong một chặng.
  - `checkpoints`: số lần làm, số lần đạt, số chặng có người làm, % đạt, điểm trung bình.

## 9. File đã sửa

Đường dẫn tính từ `src/main/java/com/example/english_app/`.

| File | Thay đổi |
|---|---|
| `config/AdaptiveRoadmapProperties.java`, `resources/application.yaml` | `minutes.*`, `min-correct-answers`, `min-pronunciation-score`, `stall-days`, `checkpoint.*`; `reminders.roadmap-day.*` |
| `config/AdaptiveRecommendationProperties.java` | `rulesVersion` `2026-12-06.2`; bỏ `roadmap-minutes-per-word/-phoneme` |
| `service/adaptive/roadmap/RoadmapDayPlanner.java` (mới) | Chia 7 ngày cân theo phút |
| `service/adaptive/roadmap/RoadmapContentCompletion.java` (mới) | Điều kiện xong của từng loại bài |
| `service/adaptive/roadmap/RoadmapCheckpointService.java` (mới), `controller/onboarding/RoadmapCheckpointController.java` (mới) | Bài kiểm tra cuối chặng |
| `service/adaptive/roadmap/RoadmapDayStatusService.java` (mới) | Ngày hiện tại, số ngày học dở, cờ kẹt |
| `service/adaptive/roadmap/RoadmapProgressService.java` | Tiến độ ngày, `remainingContentItemIds`, `checkpoint`, `pendingCheckpointWeek`, `CHECKPOINT_REQUIRED` |
| `service/adaptive/roadmap/RoadmapContentResolver.java`, `service/onboarding/RoadmapGenerationService.java` | Chia ngày cho lộ trình cũ/mới; xoá field chỉ có ở API trước khi lưu |
| `service/adaptive/recommendation/RoadmapCandidateSource.java` | Bài của ngày, chống kẹt, mục kiểm tra, `dayLessonsLeft`, `navigation.destination` |
| `service/practice/SkillExerciseService.java` | `currentPublishedId`: bản đang xuất bản của bài đã sửa |
| `service/adaptive/recommendation/TodayPlanService.java` | Khoá phần lộ trình theo học phần đã giao; giữ lý do mục lộ trình |
| `service/adaptive/recommendation/RecommendationScorer.java` | Cắt ngày lộ trình theo số phút (ít nhất một bài), giữ chỗ ôn từ đến hạn |
| `service/adaptive/recommendation/TodayPlanCompletionService.java` | Đếm theo bài của ngày; mục kiểm tra |
| `repository/adaptive/TodayPlanItemRepository.java` | Ngày "có luyện" tính cả lần luyện chưa đạt (`learning_events`); kẹt chỉ khi chưa xong phần được giao |
| `service/adaptive/recommendation/WeakSpeakingCandidateSource.java` (mới), `SpeakingCandidateSource.java` (xoá) | Luyện nói ngoài lộ trình |
| `service/notification/ReminderService.java` | Nhắc bài của ngày |
| `service/course/TeacherStudentProgressService.java` | `roadmapDay` |
| `service/adaptive/evaluation/RoadmapMetricsService.java` (mới), `controller/admin/AdminAdaptiveController.java` | `roadmap-metrics` |
| `entity/adaptive/RoadmapStageCheckpoint.java`, `repository/adaptive/RoadmapStageCheckpointRepository.java` (mới) | Lần làm kiểm tra |
| `repository/adaptive/TodayPlanItemRepository.java` | `roadmapDayActivity`, `roadmapDayMetrics`, `roadmapStageMetric` |
| `repository/vocabulary/StudentVocabularyProgressRepository.java`, `repository/ipa/PronunciationPracticeLogRepository.java` | Truy vấn xong theo ngưỡng |
| `repository/speaking/SpeakingScenarioRepository.java`, `repository/onboarding/OnboardingRepository.java` | Gợi ý kịch bản; học viên cần nhắc |
| `entity/enums/*` | `RoadmapCheckpointStatus`, `RoadmapCheckpointState` (mới); `CHECKPOINT_REQUIRED`; `ROADMAP_CHECKPOINT` |
| `exception/ErrorCode.java` | `5026`–`5029` |
| `resources/db/migration/V160__roadmap_stage_checkpoints.sql` | Bảng kiểm tra; thêm `ROADMAP_CHECKPOINT` vào `ck_today_plan_item_type` |

## 10. Triển khai và tương thích

- Migration `V160` (bảng mới, sửa check constraint). `rulesVersion` mới làm kế hoạch hôm nay được tạo lại ở lần gọi
  tiếp theo.
- Đặt `ADAPTIVE_ROADMAP_CHECKPOINT_REQUIRED_FROM` bằng giờ deploy (mặc định `2026-12-07T00:00:00`): chặng học xong
  trước giờ đó không cần kiểm tra.
- API chỉ **thêm** field và giá trị enum. App hiện tại coi `ROADMAP_CHECKPOINT` là loại chưa biết và `reasonCode` mở
  khoá là chuỗi, nên không lỗi; nhưng chưa có màn kiểm tra thì học viên xong chặng sẽ thấy chặng sau khoá với lý do
  `CHECKPOINT_REQUIRED`. Muốn deploy backend trước app thì đặt `ADAPTIVE_ROADMAP_CHECKPOINT_ENABLED=false`, bật lại khi
  app có màn kiểm tra.
- Điều kiện xong chặt hơn: học viên đang học dở có thể thấy `doneCount` của học phần chưa xong giảm (từ đã mở nhưng
  chưa trả lời đúng, âm luyện dưới 60 điểm). Học phần đã `COMPLETED` không đổi.
- Mục lộ trình đã giao trước khi deploy (cả học phần, không có `day`) được giữ đến hết ngày; từ hôm sau mọi mục theo
  lịch ngày.

## 11. Giới hạn và điểm có thể chỉnh

- Khung ngày là hằng số trong `RoadmapDayPlanner`. Đổi khung hoặc phút mỗi bài thì lộ trình đã chia vẫn giữ lịch đã lưu.
- Lịch không phụ thuộc số phút học viên chọn lúc onboarding (mặc định 7 ngày mỗi chặng).
- Ngày là ngày học, không phải ngày lịch: nghỉ 3 hôm thì quay lại vẫn ở ngày đang dở (chống kẹt chỉ tính ngày đã học dở,
  không tính ngày nghỉ).
- `reminderTime` chỉ đặt được lúc onboarding; chưa có API đổi giờ nhắc.
- Bài kiểm tra chỉ hỏi nghĩa từ vựng; phát âm, ngữ pháp, đọc, nghe chưa có câu hỏi.

## 12. Kiểm thử

```bash
./mvnw test -Dtest='RoadmapDayPlannerTest,RoadmapContentResolverTest,RoadmapProgressServiceTest,RoadmapCheckpointServiceTest,RoadmapDayStatusServiceTest,RoadmapGenerationServiceTest,RoadmapCandidateSourceTest,WeakSpeakingCandidateSourceTest,TodayPlanCompletionServiceTest,TodayPlanServiceTest,RecommendationScorerTest,ReminderServiceTest,TeacherStudentProgressServiceTest,RoadmapProgressResponseContractTest,OnboardingAuthorizationContractTest'
ONBOARDING_TEST_JDBC_URL=jdbc:postgresql://127.0.0.1:55440/postgres ./mvnw test -Dtest='RoadmapDayPostgresIntegrationTest'
```

| Class | Trường hợp chính |
|---|---|
| `RoadmapDayPlannerTest` | Âm rải đều 1–2 âm/ngày; khung bài dài; từ tránh ngày ngữ pháp; 7 ngày chênh ≤ 5 phút; giữ lịch hợp lệ, chia lại lịch lệch |
| `RoadmapProgressServiceTest` | `currentDay`, `remainingContentItemIds`; checkpoint `AVAILABLE`/`LOCKED`/`PASSED`; `CHECKPOINT_REQUIRED`; chặng xong trước `required-from` không khoá chặng sau; luyện bài chặng sau ở chỗ khác không bỏ qua được kiểm tra |
| `RoadmapCheckpointServiceTest` | Đề 4 đáp án không trùng, ẩn đáp án; từ trùng nghĩa lấy đáp án nhiễu từ chủ đề khác; từ chối khi chưa học xong; tiếp tục lần chưa nộp; đạt/không đạt; nộp lại; số đáp án lệch; bài của người khác |
| `RoadmapCandidateSourceTest` | Mục theo ngày có bài còn thiếu, phút tính theo bài còn thiếu; lý do giữ week/day; kẹt thì thêm ngày sau; mục kiểm tra |
| `TodayPlanServiceTest` | Ngày đã giao chặn ngày sau; phiên bản lộ trình cũ không chặn; giữ streak không ghi đè lý do |
| `TodayPlanCompletionServiceTest` | Đếm đúng bài của ngày; âm dưới 60 chưa xong; mục kiểm tra xong khi đạt |
| `WeakSpeakingCandidateSourceTest` | Chỉ khi nói yếu hoặc mục tiêu nói; loại kịch bản của lộ trình |
| `ReminderServiceTest` | Nội dung theo ngày; nhắc kiểm tra; giờ nhắc |
| `RoadmapDayStatusServiceTest`, `TeacherStudentProgressServiceTest` | Cờ kẹt; `roadmapDay` cho giáo viên |
| `RoadmapDayPostgresIntegrationTest` | SQL thật: số ngày học dở (ngày chuyển sang mà không học thì không tính), số liệu theo ngày/chặng, tổng hợp kiểm tra, chỉ một lần chưa nộp |

Kiểm tra tay (`./mvnw spring-boot:run -Dspring-boot.run.profiles=local`, học viên A1 đã có lộ trình):

1. `GET /api/v1/onboarding/roadmap/progress`: chặng 1 có `days` 1–7, `currentDay = 1`, `checkpoint.state = LOCKED`.
2. `GET /api/v1/recommendations/today`: các mục `ROADMAP_MODULE` đúng bài của ngày 1, có `navigation.remainingContentItemIds`.
3. Học một phần ngày 1, sang ngày lịch sau (hoặc sửa `plan_date` trong DB local): kế hoạch chỉ giao phần còn thiếu của ngày 1.
4. Học dở ngày 1 ở 2 ngày lịch: ngày thứ 3 có thêm bài ngày 2 với `reasonParams.stalledDay`.
5. Học xong 7 ngày: `pendingCheckpointWeek = 1`, chặng 2 `CHECKPOINT_REQUIRED`, Today Plan có một mục `ROADMAP_CHECKPOINT`.
6. Gọi `POST .../stages/1/checkpoint`, nộp sai nhiều → `FAILED`; làm lại, đạt ≥ 70% → `PASSED`, chặng 2 mở, Today Plan giao ngày 1 của chặng 2.
7. `GET /api/v1/admin/adaptive/roadmap-metrics` và màn tiến độ học viên của giáo viên có số liệu tương ứng.
