# Today Plan · Phần lộ trình mỗi ngày

> Áp dụng từ `rulesVersion` `2026-12-05.1`. Tài liệu liên quan: [Thiết kế Module 5](adaptive_learning_design.md) (mục 2.5, 6.1) ·
> [Hướng dẫn mobile](adaptive_learning_mobile_guide.md) · [Tham số v2](v2/adaptive_v2_parameters.md) (mục 6) ·
> [Changelog mobile](../mobile/changelog/mobile_changes_2026-12-05_today_plan_roadmap_quota.md).

Mỗi ngày Today Plan chỉ giao **một phần** của học phần lộ trình hiện tại (ví dụ 10 từ); làm xong phần đó là xong mục lộ
trình của ngày. Trước đây mục `ROADMAP_MODULE` lấy cả học phần làm chỉ tiêu và kéo học phần kế tiếp vào ngay trong ngày,
nên học viên phải làm gần hết một chặng trong một ngày.

## 1. Lỗi cũ

| # | Lỗi | Vị trí | Hậu quả |
|---|---|---|---|
| 1 | `totalUnits` = toàn bộ `contentItemIds` của học phần; phút ước tính cố định 5–10 | `RoadmapCandidateSource.collect` | Mục "5 phút" thực chất là mọi từ của chủ đề hoặc 12 âm |
| 2 | `completedUnits` = `doneCount` cộng dồn từ trước đến nay | `TodayPlanCompletionService.completedUnits` | Học cả ngày mà học phần chưa xong thì nhiệm vụ ngày vẫn chưa xong |
| 3 | Học phần xong → `currentModuleKey` chuyển sang học phần sau, thành ứng viên mới, được thêm nếu còn ngân sách | `TodayPlanService.getTodayPlan` | Kế hoạch trong ngày nối tiếp các học phần của chặng |

## 2. Quy tắc mới

1. **Hạn mức ngày:** `totalUnits = min(hạn mức theo loại, totalCount − doneCount)`.

   | Loại học phần | Hạn mức mỗi ngày | Phút ước tính |
   |---|---|---|
   | `VOCABULARY` | 10 từ | 0,5 phút/từ (làm tròn lên) |
   | `IPA_PRONUNCIATION` | 4 âm | 1,5 phút/âm (làm tròn lên) |
   | `SPEAKING` | 1 kịch bản | 8 |
   | `READING`, `LISTENING` | 1 bài (học phần chỉ có 1 bài) | 10 |
   | `GRAMMAR` | 1 bài (học phần chỉ có 1 bài) | 7 |

2. **Tiến độ trong ngày:** lúc tạo mục, `sourceSnapshot.baselineDone` = `doneCount` của học phần.
   `completedUnits = doneCount hiện tại − baselineDone`, giới hạn trong `[0, totalUnits]`.
3. **Tối đa một mục lộ trình mỗi ngày:** nếu hôm nay đã có mục `ROADMAP_MODULE` `IN_PROGRESS` hoặc `COMPLETED`, mọi ứng
   viên `ROADMAP_MODULE` bị bỏ trước khi chấm điểm. Mục `REMOVED` không tính. Học thêm thì vào màn Lộ trình.
4. **Không đổi:** cách tính tiến độ học phần/chặng (`roadmap_module_progress`), điều kiện mở khóa chặng, các sự kiện
   `ROADMAP_MODULE_COMPLETED` / `ROADMAP_WEEK_COMPLETED` / `ROADMAP_COMPLETED`, mục Giao tiếp từ `SpeakingCandidateSource`.

Ví dụ: học phần Từ vựng 30 từ được giao trong 3 ngày, mỗi ngày 10 từ. Ngày thứ ba học xong 10 từ cuối thì học phần xong;
hôm sau Today Plan mới giao học phần kế tiếp.

## 3. Thay đổi trong code

Không có migration: `baselineDone` nằm trong cột `jsonb` `today_plan_items.source_snapshot` sẵn có. Đường dẫn tính từ
`src/main/java/com/example/english_app/`.

| File | Thay đổi |
|---|---|
| `config/AdaptiveRecommendationProperties.java`, `resources/application.yaml` | Thêm 5 tham số (mục 4); `rulesVersion` → `2026-12-05.1` |
| `service/adaptive/recommendation/RoadmapCandidateSource.java` | Tính `dailyUnits` và phút theo hạn mức; ứng viên có `completedUnits = 0`, `totalUnits = dailyUnits`; ghi `baselineDone`, `dailyUnits` vào `sourceSnapshot`, `dailyUnits` vào `reasonParams`. `target` giữ nguyên nên `recommendationId` ổn định trong ngày |
| `service/adaptive/recommendation/TodayPlanCompletionService.java` | `roadmapCompletedUnits`: trừ `baselineDone`; mục không có `baselineDone` (tạo trước khi triển khai) giữ cách tính cũ |
| `service/adaptive/recommendation/TodayPlanService.java` | `roadmapTakenToday`: bỏ ứng viên `ROADMAP_MODULE` khi hôm nay đã có mục lộ trình đang làm/đã xong |

Phần tính tiến độ dùng chung cho đường đọc nhanh (`storedPlanIfUnchanged`) và đường tạo lại, nên chỉ sửa một chỗ.

## 4. Cấu hình

| Khóa `adaptive.recommendation.*` | Biến môi trường | Mặc định |
|---|---|---|
| `roadmap-daily-words` | `ADAPTIVE_RECOMMENDATION_ROADMAP_DAILY_WORDS` | 10 |
| `roadmap-daily-phonemes` | `ADAPTIVE_RECOMMENDATION_ROADMAP_DAILY_PHONEMES` | 4 |
| `roadmap-daily-scenarios` | `ADAPTIVE_RECOMMENDATION_ROADMAP_DAILY_SCENARIOS` | 1 |
| `roadmap-minutes-per-word` | `ADAPTIVE_RECOMMENDATION_ROADMAP_MINUTES_PER_WORD` | 0,5 |
| `roadmap-minutes-per-phoneme` | `ADAPTIVE_RECOMMENDATION_ROADMAP_MINUTES_PER_PHONEME` | 1,5 |

Đổi hạn mức thì tăng luôn `ADAPTIVE_RECOMMENDATION_RULES_VERSION` để kế hoạch hôm nay được tạo lại.

## 5. Triển khai và tương thích

- `rulesVersion` mới làm kế hoạch đã lưu được tạo lại ở lần gọi tiếp theo.
- Mục lộ trình đang `IN_PROGRESS`/`COMPLETED` vào hôm triển khai không bị `replan` ghi đè, nên giữ chỉ tiêu cũ (cả học
  phần) đến hết ngày; nhánh "không có `baselineDone`" xử lý phần này. Từ hôm sau mọi mục theo quy tắc mới.
- Giáo viên xem kế hoạch của học viên (`storedPlan`) đọc dữ liệu đã lưu, không bị ảnh hưởng.
- App không bắt buộc sửa: response giữ nguyên field, chỉ đổi ý nghĩa `completedUnits`/`totalUnits` của `ROADMAP_MODULE`
  và thêm `reasonParams.dailyUnits`.

## 6. Giới hạn đã biết

- Baseline lấy lúc tạo kế hoạch trong ngày (lần đầu app gọi Today Plan), không phải 0h:
  `student_vocabulary_progress` không lưu thời điểm học lần đầu nên không tính ngược được. Học trên màn Lộ trình trước
  khi Today Plan được tạo thì phần đó không tính vào nhiệm vụ ngày (vẫn tính cho lộ trình).
- Phút ước tính đổi nên thứ tự ưu tiên của `RecommendationScorer` (giá trị trên mỗi phút) đổi theo: học phần Từ vựng
  ít từ còn lại rẻ hơn, dễ được chọn hơn.
- Học phần chỉ còn ít nội dung (ví dụ còn 3 từ) thì giao 3 từ rồi dừng, không bù bằng học phần kế tiếp.

## 7. Kiểm thử

`./mvnw test -Dtest='RoadmapCandidateSourceTest,TodayPlanCompletionServiceTest,TodayPlanServiceTest'`

| Class | Trường hợp |
|---|---|
| `RoadmapCandidateSourceTest` (mới) | 30 từ/đã học 0 → 10 từ, 5 phút · 30 từ/đã học 25 → 5 từ · 12 âm → 4 âm, 6 phút · Đọc 1 bài → 1 · học phần xong → không có ứng viên |
| `TodayPlanCompletionServiceTest` | baseline 10, done 14 → 4, `IN_PROGRESS` · baseline 10, done 25 → 10/10, `COMPLETED` · không có baseline → cách tính cũ |
| `TodayPlanServiceTest` | Hôm nay đã có mục lộ trình `COMPLETED` → không thêm học phần kế tiếp · mục lộ trình `REMOVED` không chặn |

Kiểm tra tay (`./mvnw spring-boot:run -Dspring-boot.run.profiles=local`, học viên đã có lộ trình):

1. `GET /api/v1/recommendations/today`: mục lộ trình `0/10` với học phần Từ vựng.
2. Học 4 từ của chủ đề, gọi lại: `4/10`, `IN_PROGRESS`.
3. Học thêm 6 từ: `10/10`, `COMPLETED`, không có học phần mới; các mục khác cũng xong thì `isCompleted = true`.
4. `GET /api/v1/onboarding/roadmap/progress`: học phần và chặng tính đủ số từ đã học, như trước.
5. Ngày hôm sau (hoặc xoá kế hoạch hôm nay trong DB local): giao 10 từ tiếp theo.
