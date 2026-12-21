# Đặc tả chức năng: Kiểm tra cuối khóa, nhận xét và lộ trình tiếp theo

| | |
|---|---|
| Phiên bản | 0.3 (đã chốt Q3, N2; phần bài kiểm tra PR A đã lên `main` 30/10/2026) |
| Ngày | 30/10/2026 (v0.3: 28/10/2026, v0.2: 24/10/2026) |
| Thuộc | Module 0 (Onboarding, placement, lộ trình) và Module 5 (Học thích ứng) |
| Trạng thái | Đang triển khai: phần bài kiểm tra, cập nhật năng lực & thông báo `FINAL_TEST` (PR A `#132`) đã merge vào `main`; phần báo cáo AI & tạo lộ trình tiếp theo (PR B) đang hoàn thiện |
| Tài liệu liên quan | [final_assessment_design.md](final_assessment_design.md) (thiết kế kỹ thuật), [final_assessment_mobile_guide.md](final_assessment_mobile_guide.md) (hướng dẫn tích hợp Flutter), [../onboarding/onboarding_placement_roadmap.md](../onboarding/onboarding_placement_roadmap.md) (placement, lộ trình), [../adaptive_learning/adaptive_learning_design.md](../adaptive_learning/adaptive_learning_design.md) (learner model, event), [notifications_mobile_guide.md](../notifications/notifications_mobile_guide.md) (thông báo, `target`) |

---

## 0. Tổng quan và quyết định cần chốt

| | |
|---|---|
| Vấn đề hiện tại | Học xong lộ trình thì dừng ở thông báo "Hoàn thành lộ trình". Học viên không biết mình đã tiến bộ bao nhiêu, mạnh yếu ở đâu, học tiếp gì; lộ trình mới chỉ có khi làm lại onboarding |
| Kết quả mong muốn | Hết lộ trình, học viên làm một bài kiểm tra cuối khóa, nhận báo cáo so sánh trước / sau, điểm mạnh, điểm yếu, nhận xét, và một gợi ý lộ trình tiếp theo để bắt đầu ngay |
| Người dùng | Học viên (làm bài, xem báo cáo, bắt đầu lộ trình mới); Giáo viên, Admin (xem báo cáo của học viên) |
| Ước lượng | 4–5 ngày (backend + web), mobile tính riêng |

Các câu hỏi dưới đây có **đề xuất mặc định**; tài liệu viết theo đề xuất, đổi câu trả lời thì sửa các mục được chỉ ra.

| # | Câu hỏi | Đề xuất | Ảnh hưởng tới |
|---|---|---|---|
| Q1 | Bài kiểm tra: dùng chung ngân hàng câu hỏi và thuật toán CAT của placement, hay soạn đề cố định riêng? | Dùng chung (cùng thang đo, so sánh được, không phải soạn đề) | Mục 4 |
| Q2 | Được làm khi nào? | Khi hoàn thành 100% lộ trình hiện tại | Mục 3.1 |
| Q3 | Làm lại? | **Đã chốt:** chỉ làm một lần cho mỗi phiên bản lộ trình, không làm lại | Mục 3.2 |
| Q4 | Nhận xét do AI viết hay giáo viên viết? | AI viết cho mọi học viên, ngay khi nộp bài; giáo viên của khóa học được thêm ghi chú riêng (tùy chọn). Không trừ lượt AI của gói. Phân tích ở mục 5.4 | Mục 5.3, 5.4 |
| Q5 | Lộ trình tiếp theo: tự tạo hay học viên xác nhận? | Học viên xác nhận, được sửa mục tiêu và số phút học mỗi ngày | Mục 6 |
| Q6 | Có làm kèm việc đưa module Đọc / Nghe / Ngữ pháp vào lộ trình không? | **Đã có** (commit `09c4837`, PR #126). Còn 3 việc nhỏ để lộ trình sau bài cuối khóa dùng tốt, làm cùng chức năng này (kiểm tra lại 28/10: cả 3 vẫn chưa làm) | Mục 6.3 |

Điểm mở mới, phát hiện khi đối chiếu code (v0.3):

| # | Câu hỏi | Đề xuất | Ảnh hưởng tới |
|---|---|---|---|
| N1 | Học viên **bỏ qua bài đầu vào** được gán A1 mọi kỹ năng, điểm 20 (`PlacementTestService`, nhánh bỏ qua). So sánh trước → sau sẽ ra tiến bộ giả (vd. A1 → B1 dù vốn đã B1). Xử lý thế nào? | Báo cáo của học viên đã bỏ qua bài đầu vào không có cột "trước"; xếp mạnh / yếu chỉ theo `levelAfter`, bỏ `levelGain` | Mục 3.1, 5.1, 5.2 |
| N2 | Kỹ năng **Nói** không có trong CAT (chỉ Từ vựng, Ngữ pháp, Đọc, Nghe, Phát âm), nhưng learner model và `focusSkills` có `SPEAKING` | **Đã chốt:** không thi Nói. Báo cáo có thêm dòng Nói lấy từ learner model / lượt luyện nói, ghi "không có trong bài kiểm tra"; không xếp vào điểm mạnh / yếu. `SPEAKING` trong `focusSkills` của khảo sát vẫn giữ khi tạo lộ trình mới | Mục 4, 5.1, 5.2 |
| N3 | Cập nhật learner model: placement hiện ghi đè CEFR từng kỹ năng với độ tin `adaptive.learner.placement-confidence = 0.3` (`LearnerProfileService.applyPlacement`). Bài cuối khóa có phải "bằng chứng mạnh" hơn không? | Thêm nguồn `FINAL_TEST` (`cefrSource`) với độ tin cấu hình riêng (đề xuất 0.8); ghi đè CEFR từng kỹ năng như placement | Mục 4 |
| N4 | Số câu: mục 4 ghi 25, placement đang `onboarding.placement.max-questions: 20` | Cấu hình riêng `final-test.max-questions` (mặc định 25), không đổi số câu bài đầu vào | Mục 4 |
| N5 | Kho bài luyện: migration vẫn chỉ có 7 bài mẫu (V92) | Kiểm tra số bài `PUBLISHED` theo kỹ năng × bậc trên production trước khi mở chức năng (mục 6.3 điểm 3) | Mục 6.3 |

---

## 1. Hiện trạng

| Thành phần | Hiện có | Dùng lại thế nào |
|---|---|---|
| Bài kiểm tra đầu vào | CAT 20 câu, 5 kỹ năng (Từ vựng, Ngữ pháp, Đọc, Nghe, Phát âm), câu phát âm thu âm; CEFR tổng = trung vị 5 kỹ năng (`CatSessionService`, `CatScoreCalculator`) | Cùng thuật toán, cùng ngân hàng câu hỏi, cùng cách chấm |
| Kết quả đầu vào | `student_onboarding.placement_*_cefr`, `placement_*_score`, `placement_cefr_level` | Mốc "trước khóa" để so sánh |
| Năng lực trong quá trình học | `learner_skill_states` (điểm 0–100, CEFR từng kỹ năng), lượt bài luyện, luyện nói, từ vựng, phát âm, thời gian học | Bằng chứng cho điểm mạnh / yếu |
| Lộ trình | Sinh theo CEFR và khảo sát mục tiêu (gồm `focusSkills`), chạy nền (`RoadmapJobService`), lưu từng phiên bản (`roadmap_versions`) | Lộ trình tiếp theo = phiên bản mới, truyền CEFR mới và kỹ năng cần tập trung |
| Hoàn thành lộ trình | Event `ROADMAP_COMPLETED`, mốc `ROADMAP`, thông báo "🎉 Hoàn thành lộ trình" | Điểm vào của luồng mới |
| AI | `AiTextService` (Gemini), giới hạn tần suất | Viết nhận xét |
| Thông báo | Outbox, push FCM, `target` theo `route` | Mời làm bài, báo cáo đã sẵn sàng |

### 1.1 Đối chiếu code (28/10/2026, `main` @ `bbafe2a`)

| Thành phần | Trạng thái | Cần sửa để dùng cho bài cuối khóa |
|---|---|---|
| CAT placement | Có | Chặn làm lần hai (`PLACEMENT_TEST_ALREADY_COMPLETED` khi `placement_cefr_level` đã có): tách theo `purpose`. Mức bắt đầu cố định (ước lượng mặc định A2): thêm tham số mức bắt đầu theo kỹ năng. Số câu `max-questions: 20` (N4) |
| Tránh lặp câu | Chỉ trong một phiên (`pickNextQuestion(sessionId, …)`) | Loại thêm câu đã gặp ở placement và các bài cuối khóa trước (mục 4) |
| Hết hạn phiên | Có (`PlacementSessionExpiryService`) | Dùng lại |
| Learner model | `PLACEMENT_COMPLETED` → `applyPlacement` ghi đè CEFR từng kỹ năng (trừ `SPEAKING`) | Event `FINAL_TEST_COMPLETED` + nguồn riêng (N3) |
| `ROADMAP_COMPLETED`, mốc, thông báo | Có (`MilestoneDetector`, `RoadmapProgressConsumer`) | Đổi thông báo sang route `FINAL_TEST` (mục 7) |
| Thời gian học | `student_daily_activity` (tổng phút tính từ hoạt động ngày, sửa ở BUG-50) | Dùng cho phần tổng quan |
| Khảo sát mục tiêu | `GoalSurveyParser`: `focusSkills`, `dailyStudyMinutes`, mục tiêu, chủ đề | Không có CEFR mục tiêu |
| Sinh lộ trình | `RoadmapGenerationService.generateRoadmap(level, survey)`; mục tiêu luôn = bậc hiện tại + 1 | Nhận CEFR mục tiêu tùy chọn (Q5) và bậc theo kỹ năng (mục 6.3) |
| AI | `AiTextService` chỉ có hàm sinh từ vựng / bài luyện | Thêm hàm viết nhận xét (mục 5.3) |
| Giáo viên xem học viên | `/api/v1/teacher/students` (`TeacherStudentController`) | Thêm endpoint báo cáo (mục 9.2) |
| Xóa tài khoản, nhắc nhở | `AccountDataPurgeService`, `ReminderService` (mỗi giờ) | Thêm bảng mới, luật nhắc 3 ngày |
| Mã lỗi 5101–5104 | Chưa dùng | Dùng được (mục 9.3) |

Lộ trình (schema v3, từ commit `09c4837`) có module Từ vựng, Nói, Phát âm IPA, Đọc, Nghe, Ngữ pháp; hoàn thành bài Đọc / Nghe / Ngữ pháp (`SKILL_EXERCISE_COMPLETED`) được tính vào tiến độ lộ trình. Các giới hạn còn lại ở mục 6.3.

---

## 2. Mục tiêu

1. Đo lại năng lực cuối khóa trên cùng thang đo với bài đầu vào.
2. Cho học viên thấy tiến bộ: CEFR từng kỹ năng trước và sau.
3. Chỉ ra 2–3 điểm mạnh, 2–3 điểm yếu **dựa trên số liệu**, kèm lời khuyên cụ thể.
4. Đề xuất lộ trình tiếp theo (mục tiêu CEFR, kỹ năng cần tập trung, độ dài) và tạo được ngay khi học viên đồng ý.
5. Giáo viên xem được báo cáo của học viên trong khóa học.

---

## 3. Luồng nghiệp vụ

```
Hoàn thành lộ trình (ROADMAP_COMPLETED)
  → Thông báo "Làm bài kiểm tra cuối khóa"                    route FINAL_TEST
  → Học viên làm bài: CAT, 5 kỹ năng                            mục 4
  → Nộp: chấm ngay, trả CEFR từng kỹ năng và CEFR tổng
  → Báo cáo sinh ở nền: so sánh, điểm mạnh / yếu, nhận xét      mục 5
  → Thông báo "Báo cáo cuối khóa đã sẵn sàng"                   route FINAL_REPORT
  → Học viên xem báo cáo và gợi ý lộ trình tiếp theo            mục 6
  → Xác nhận (có thể sửa mục tiêu) → tạo lộ trình phiên bản mới
```

### 3.1 Điều kiện được làm

- Vai trò `STUDENT`, đã có kết quả bài đầu vào (kể cả bỏ qua bài đầu vào: được làm, nhưng báo cáo không có so sánh, xem N1).
- Lộ trình hiện tại hoàn thành 100% (Q2).
- Chưa có bài đã nộp cho phiên bản lộ trình này (Q3: mỗi phiên bản chỉ một bài).
- Có lộ trình đang tạo dở (`PENDING` / `PROCESSING`): không được làm.

### 3.2 Không làm lại (Q3)

- Mỗi phiên bản lộ trình có **đúng một bài kiểm tra cuối khóa đã nộp** và một báo cáo. Nộp xong thì không làm lại được; muốn đo lại thì học hết lộ trình tiếp theo.
- Phiên **hết hạn hoặc bỏ dở mà chưa nộp** không tính là lượt làm: học viên được bắt đầu phiên mới (mục 3.4). Chỉ việc nộp bài (hoặc bấm bỏ qua) mới khóa lượt làm.
- Lý do: kết quả là mốc so sánh trước / sau và căn cứ tạo lộ trình mới; cho làm lại thì học viên dễ làm đến khi được điểm cao, mốc mất ý nghĩa.

### 3.3 Bỏ qua bài kiểm tra

Học viên có thể bỏ qua và tạo lộ trình mới ngay: tạo dòng `course_assessments` đánh dấu `skipped = true` dùng CEFR hiện tại từ learner model (không có nhận xét AI, không có so sánh điểm thi), trả `assessmentId` để mở thẳng bước xác nhận lộ trình tiếp theo.

### 3.4 Bỏ dở, hết hạn

Như bài đầu vào: phiên làm bài có hạn; hết hạn thì đóng, **không** chấm từ dữ liệu dở. Mở lại trong hạn thì tiếp tục đúng câu đang làm. Phiên hết hạn chưa nộp không tính là lượt làm (mục 3.2): bắt đầu lại thì tạo phiên mới với câu hỏi mới.

---

## 4. Bài kiểm tra

| Thuộc tính | Giá trị |
|---|---|
| Số câu | 25 (5 kỹ năng × 5), cấu hình riêng `final-test.max-questions` (N4) |
| Thuật toán | CAT của placement, theo từng kỹ năng |
| Mức bắt đầu | CEFR hiện tại của từng kỹ năng (learner model), không bắt đầu từ mức mặc định như bài đầu vào |
| Chọn câu | Loại các câu đã gặp ở bài đầu vào và các bài cuối khóa trước; hết câu chưa gặp ở một ô CEFR × kỹ năng thì cho dùng lại câu cũ nhất ở bậc CEFR gần nhất |
| Câu phát âm | Thu âm và chấm như bài đầu vào |
| Thời hạn phiên | Như bài đầu vào |
| Kết quả | CEFR từng kỹ năng (giới hạn theo bằng chứng như placement), CEFR tổng = trung vị, điểm 0–100 từng kỹ năng |

Hệ quả lên năng lực: kết quả cuối khóa là bằng chứng mạnh, ghi event `FINAL_TEST_COMPLETED` để learner model cập nhật điểm và CEFR từng kỹ năng (cùng cách placement đang cập nhật, nhưng nguồn `FINAL_TEST` với độ tin riêng, N3). Kỹ năng Nói không thi (N2). Không ghi đè cột `placement_*` trong `student_onboarding`, để giữ mốc trước khóa.

---

## 5. Báo cáo cuối khóa

### 5.1 Nội dung

| Phần | Nội dung | Nguồn |
|---|---|---|
| Tổng quan | CEFR tổng trước → sau, số tuần học, tổng phút học, số hoạt động | Placement, bài cuối khóa, `student_daily_activity` |
| Từng kỹ năng | CEFR và điểm trước → sau, mức thay đổi (tăng / giữ / giảm); bỏ qua bài đầu vào thì chỉ có "sau" (N1). Thêm dòng Nói từ dữ liệu luyện tập, ghi "không có trong bài kiểm tra" (N2) | Placement, bài cuối khóa, learner model |
| Điểm mạnh | 2–3 kỹ năng, mỗi kỹ năng một câu giải thích kèm số liệu | Mục 5.2 |
| Điểm yếu | 2–3 kỹ năng, mỗi kỹ năng một lời khuyên cụ thể | Mục 5.2 |
| Nhận xét chung | 2–4 câu | AI (mục 5.3) |
| Gợi ý lộ trình | Mục tiêu CEFR, kỹ năng tập trung, số tuần | Mục 6 |

### 5.2 Điểm mạnh, điểm yếu: tính từ số liệu

Backend tự xếp hạng, AI không được thêm kỹ năng ngoài danh sách này.

Với mỗi kỹ năng, tính:

| Chỉ số | Cách tính |
|---|---|
| `levelAfter` | CEFR bài cuối khóa |
| `levelGain` | Số bậc CEFR tăng so với bài đầu vào |
| `practiceScore` | Điểm trung bình các lượt luyện trong lộ trình (nếu có) |
| `evidence` | Số lượt luyện / số câu đã làm |
| Chi tiết theo kỹ năng | Từ vựng: tỉ lệ từ thuộc / hay quên; Phát âm: các âm điểm thấp; Đọc / Nghe / Ngữ pháp: dạng câu sai nhiều |

Xếp hạng:

- **Điểm mạnh:** sắp theo `levelAfter` giảm dần rồi `levelGain` giảm dần; lấy 2–3 kỹ năng đầu có `levelAfter` ≥ CEFR tổng.
- **Điểm yếu:** sắp theo `levelAfter` tăng dần rồi `levelGain` tăng dần; lấy 2–3 kỹ năng đầu có `levelAfter` ≤ CEFR tổng. Kỹ năng thấp hơn CEFR tổng từ một bậc trở lên luôn là điểm yếu.
- Một kỹ năng không vừa mạnh vừa yếu. Ít bằng chứng (`evidence` thấp) thì ghi kèm "ít dữ liệu luyện tập".
- Chỉ xếp 5 kỹ năng có trong bài kiểm tra; Nói không xếp (N2). Học viên đã bỏ qua bài đầu vào: bỏ `levelGain` khỏi tiêu chí (N1).

### 5.3 Nhận xét bằng AI

- Đầu vào: bảng số liệu ở 5.2, danh sách điểm mạnh / yếu đã chọn, mục tiêu học trong khảo sát. Không gửi thông tin cá nhân ngoài tên gọi.
- Đầu ra JSON cố định:

```json
{
  "summary": "…",
  "strengths": [{ "skill": "READING", "text": "…" }],
  "weaknesses": [{ "skill": "LISTENING", "text": "…", "advice": "…" }]
}
```

- Kiểm tra: đúng cấu trúc; `skill` phải nằm trong danh sách backend chọn; độ dài mỗi ý giới hạn; tiếng Việt. Sai thì gọi lại một lần, vẫn sai thì dùng bản dự phòng.
- **Bản dự phòng:** câu mẫu theo số liệu ("Kỹ năng Nghe tăng từ A2 lên B1…"). Báo cáo luôn có nội dung kể cả khi AI lỗi hoặc hết hạn mức.
- Chạy nền sau khi nộp bài: trạng thái báo cáo `PENDING` → `READY` (hoặc `READY` với bản dự phòng). Không trừ lượt AI của gói: mỗi lộ trình chỉ sinh một lần, và học viên không được từ chối báo cáo vì hết lượt.

#### Gửi gì cho AI

Chỉ gửi số liệu đã tổng hợp và kết luận backend đã chọn; AI chỉ **diễn đạt**, không tự đánh giá lại.

| Nhóm | Trường | Ví dụ |
|---|---|---|
| Ngữ cảnh | Tên gọi (tên, không họ / email), mục tiêu học, kỹ năng học viên muốn tập trung | `"Lan"`, `COMMUNICATION`, `["SPEAKING","LISTENING"]` |
| Lộ trình | Số tuần, tổng phút học, số ngày có học, số hoạt động | `8 tuần`, `1 240 phút`, `41 ngày` |
| CEFR tổng | Trước → sau | `A2 → B1` |
| Từng kỹ năng (5 dòng) | CEFR trước / sau, điểm 0–100 trước / sau, `levelGain`, `practiceScore`, `evidence` | `LISTENING: A2→A2, 48→55, gain 0, practice 52, 6 lượt` |
| Chi tiết của điểm yếu | Từ vựng: số từ thuộc / hay quên, 3–5 từ hay sai; Phát âm: 3 âm điểm thấp nhất; Đọc / Nghe / Ngữ pháp: dạng câu sai nhiều nhất | `âm /θ/ 42 điểm, /r/ 51 điểm` |
| Kết luận đã chọn | Danh sách `strengths`, `weaknesses` (mã kỹ năng) theo mục 5.2 | `["READING","VOCABULARY"]`, `["LISTENING","PRONUNCIATION"]` |
| Ràng buộc đầu ra | Tiếng Việt, xưng "bạn", `summary` 2–4 câu, mỗi ý ≤ 200 ký tự, mỗi `advice` là một việc làm được trong app (luyện nghe, luyện âm…), chỉ dùng kỹ năng trong danh sách, không bịa số liệu | |

**Không gửi:** email, số điện thoại, ảnh, nội dung câu trả lời, file ghi âm, lời thoại luyện nói, câu hỏi của bài kiểm tra. Những thứ này không cần để viết nhận xét, và gửi ra dịch vụ ngoài là lộ dữ liệu.

Prompt đặt số liệu dưới dạng JSON có nhãn rõ, yêu cầu trả đúng schema ở trên; backend kiểm tra mọi `skill` thuộc danh sách đã chọn và mọi số trong `text` khớp số đã gửi (số lạ → coi là sai, gọi lại / dùng bản dự phòng).

### 5.4 Nhận xét: AI hay giáo viên (Q4)

| Tiêu chí | Giáo viên viết | AI viết (từ số liệu backend chọn) |
|---|---|---|
| Ai cũng có | Không: học viên tự học không thuộc khóa học nào thì không có giáo viên | Có, mọi học viên |
| Thời gian | Chờ giáo viên rảnh (vài ngày), báo cáo treo `PENDING` | Vài giây sau khi nộp |
| Tải cho giáo viên | Mỗi học viên xong lộ trình là một việc chấm; khóa học đông thì dồn việc | Không |
| Chất lượng, độ tin | Hiểu học viên, có thể nhắc chuyện trong khóa học | Đều, nhưng có thể nói chung chung hoặc bịa nếu không ràng buộc; giảm bằng cách chỉ cho AI diễn đạt số liệu và kết luận đã tính (mục 5.2, 5.3) |
| Chi phí | Công giáo viên | Một lần gọi AI mỗi lộ trình, không đáng kể |
| Khi lỗi | Giáo viên quên → không có nhận xét | Có bản dự phòng theo mẫu, báo cáo luôn có nội dung |

**Đề xuất:** AI viết nhận xét cho mọi học viên (mặc định). Nếu học viên đang ACTIVE trong một khóa học, giáo viên của khóa học thấy báo cáo trên trang chi tiết học viên và **có thể thêm một ghi chú riêng** (không sửa phần AI); ghi chú hiện trên báo cáo của học viên kèm tên giáo viên và gửi thông báo. Ghi chú giáo viên là tùy chọn, có thể làm ở giai đoạn sau mà không đổi dữ liệu khác (thêm cột `teacher_note`, `teacher_note_by`, `teacher_note_at` vào `course_assessments`).

Không nên để giáo viên viết toàn bộ: học viên tự học sẽ không bao giờ có nhận xét, và báo cáo của học viên trong khóa học phụ thuộc lịch giáo viên.

---

## 6. Gợi ý lộ trình tiếp theo

### 6.1 Luật

| Kết quả | Gợi ý |
|---|---|
| CEFR tổng tăng | Mục tiêu = CEFR mới + 1 bậc (tối đa C2), độ dài theo cấu hình (tối đa 12 tuần) |
| CEFR tổng không đổi | Giữ bậc hiện tại, lộ trình ngắn hơn, tập trung vào điểm yếu |
| CEFR tổng giảm | Giữ bậc mới, ôn lại, tập trung vào điểm yếu |
| Đã đạt mục tiêu trong khảo sát | Gợi ý cập nhật mục tiêu (mở lại khảo sát trước khi tạo) |

`focusSkills` của lộ trình mới = các điểm yếu ở 5.2 cộng các kỹ năng học viên đã chọn trong khảo sát.

### 6.2 Tạo lộ trình

- Học viên xác nhận (Q5), có thể sửa mục tiêu và số phút học mỗi ngày.
- Backend cập nhật khảo sát mục tiêu (`focusSkills`, mục tiêu), rồi đưa vào hàng đợi tạo lộ trình phiên bản mới với CEFR từ bài cuối khóa. Phiên bản cũ vào lịch sử như hiện tại.
- Tạo xong: thông báo "Lộ trình học đã sẵn sàng" (đã có, `route ROADMAP`).

### 6.3 Module Đọc / Nghe / Ngữ pháp trong lộ trình mới (Q6)

Đã kiểm tra code hiện tại trên `main` (`RoadmapGenerationService`, `RoadmapContentSnapshotService`, `SkillExerciseRepository.findCandidateIdsForRoadmap`):

| Điểm | Hiện tại | Ảnh hưởng tới lộ trình sau bài cuối khóa |
|---|---|---|
| Có module không | Mỗi tuần (mỗi chủ đề) thêm tối đa 1 bài Đọc, 1 bài Nghe (bắt buộc có audio), 1 bài Ngữ pháp (theo chủ điểm ngữ pháp của bậc) | Đủ: điểm yếu Đọc / Nghe / Ngữ pháp có module tương ứng |
| Khi nào có | Đọc: mục tiêu EXAM / WORK / GENERAL **hoặc** `focusSkills` có READING. Nghe: hầu như mọi mục tiêu hoặc `focusSkills` có LISTENING. Ngữ pháp: bậc A1–B1, mục tiêu EXAM **hoặc** `focusSkills` có GRAMMAR | Đủ, vì mục 6.1 đưa điểm yếu vào `focusSkills` |
| Bậc của bài | CEFR **tổng** của lộ trình | **Thiếu:** kỹ năng yếu thấp hơn CEFR tổng (vd. tổng B1, Nghe A2) vẫn nhận bài B1, quá khó |
| Tránh lặp | Chỉ loại các bài đã chọn **trong cùng lần tạo** | **Thiếu:** lộ trình mới lại chọn bài mới nhất của bậc, tức là bài học viên đã làm ở lộ trình trước |
| Trọng số điểm yếu | Điểm yếu và kỹ năng thường đều 1 bài / tuần | Chấp nhận được; có thể tăng sau |
| Kho bài | Chọn bài theo chủ đề, không có thì lấy bài bất kỳ cùng bậc; hết bài thì tuần đó không có module | **Rủi ro:** dữ liệu mẫu (V92) chỉ có 7 bài (Đọc A1–B1, Nghe A2, Ngữ pháp A1–B1), mỗi ô kỹ năng × bậc 1 bài, nên chỉ tuần đầu có module. Cần kiểm tra số bài đã xuất bản trên production |

**Tiến độ lộ trình mới bắt đầu từ 0%:** từ vựng, âm IPA và tình huống nói có thể lặp lại giữa hai lộ trình (bộ âm cố định; lộ trình cùng bậc chọn lại cùng chủ đề), nên tiến độ chỉ tính hoạt động kể từ lúc tạo lộ trình hiện tại; bài Đọc / Nghe / Ngữ pháp vẫn tính mọi lúc vì không lặp (điểm 2 dưới đây). Chi tiết: `docs/adaptive_learning/adaptive_learning_design.md` mục 2.4.

Việc làm cùng chức năng này (thêm khoảng 0,5 ngày vào bước 4 ở mục 13):

1. **Bậc theo kỹ năng:** module Đọc / Nghe / Ngữ pháp lấy CEFR của chính kỹ năng đó từ bài cuối khóa (thấp hơn CEFR tổng thì dùng bậc của kỹ năng), không dùng CEFR tổng.
2. **Không lặp bài đã làm:** `findCandidateIdsForRoadmap` loại thêm các bài học viên đã nộp (`skill_exercise_attempts` `SUBMITTED`, theo cả chuỗi phiên bản như `findSubmittedLineageRootIds`); hết bài chưa làm thì mới dùng lại bài cũ nhất.
3. **Kho bài:** trước khi mở chức năng, đảm bảo mỗi kỹ năng × bậc đang dùng có ít nhất số bài bằng số tuần lộ trình (mặc định tối đa 12); thiếu thì admin sinh thêm bằng AI ở trang quản lý bài luyện. Thiếu bài thì lộ trình vẫn tạo được, chỉ ít module hơn, và điểm yếu vẫn được đẩy qua Kế hoạch hôm nay (`WEAK_SKILL`).

---

## 7. Thông báo

| Khi | Tiêu đề | `type` | `route` |
|---|---|---|---|
| Hoàn thành lộ trình | 🎉 Hoàn thành lộ trình! Làm bài kiểm tra cuối khóa để xem bạn tiến bộ thế nào | `SYSTEM` | `FINAL_TEST` |
| Báo cáo sẵn sàng | Báo cáo cuối khóa của bạn đã sẵn sàng | `SYSTEM` | `FINAL_REPORT` (`assessmentId`) |
| 3 ngày sau khi xong lộ trình, chưa làm bài | Bạn chưa làm bài kiểm tra cuối khóa | `SYSTEM` | `FINAL_TEST` |

Thông báo "Hoàn thành lộ trình" hiện có được thay bằng dòng đầu, không gửi hai thông báo liền nhau. Nhắc sau 3 ngày là một luật mới trong job nhắc nhở mỗi giờ.

---

## 8. Dữ liệu

### 8.1 Phiên làm bài

Dùng lại `placement_test_sessions` và `placement_test_answers`, thêm:

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `purpose` | `VARCHAR(20)` | `PLACEMENT` (mặc định, dữ liệu cũ) hoặc `FINAL` |
| `roadmap_version` | `INT` | Phiên bản lộ trình mà bài cuối khóa đánh giá; `NULL` với placement |

Mọi truy vấn placement hiện có lọc thêm `purpose = 'PLACEMENT'`.

### 8.2 `course_assessments`

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `id` | `BIGSERIAL` | |
| `student_id` | `BIGINT` | FK `users`, xóa theo tài khoản |
| `roadmap_version` | `INT` | |
| `session_id` | `BIGINT` | FK phiên làm bài; `NULL` khi bỏ qua bài kiểm tra |
| `status` | `VARCHAR(20)` | `PENDING` (đang viết nhận xét), `READY` |
| `cefr_before`, `cefr_after` | `VARCHAR(2)` | CEFR tổng |
| `skills` | `JSONB` | Từng kỹ năng: CEFR / điểm trước, sau, chỉ số ở 5.2 |
| `feedback` | `JSONB` | `summary`, `strengths`, `weaknesses` (mục 5.3) |
| `feedback_source` | `VARCHAR(20)` | `AI` hoặc `TEMPLATE` |
| `recommendation` | `JSONB` | Mục tiêu CEFR, `focusSkills`, số tuần |
| `next_roadmap_version` | `INT` | Phiên bản lộ trình đã tạo từ báo cáo; `NULL` = chưa tạo |
| `completed_at`, `created_at` | `TIMESTAMP` | |

Ràng buộc: `UNIQUE (student_id, roadmap_version)`: mỗi phiên bản lộ trình một báo cáo (Q3); nộp hai lần đồng thời thì lần sau nhận lỗi "đã làm". Xóa tài khoản xóa luôn báo cáo (thêm vào `AccountDataPurgeService`).

---

## 9. API

> Chi tiết request / response JSON cho mobile xem tại [final_assessment_mobile_guide.md](final_assessment_mobile_guide.md).

### 9.1 Học viên (`STUDENT`, prefix `/api/v1`)

| API | Việc |
|---|---|
| `GET /final-test/eligibility` | `eligible`, lý do nếu không (`NO_PLACEMENT`, `ROADMAP_GENERATING`, `ROADMAP_NOT_COMPLETED`, `ALREADY_TAKEN`), `roadmapVersion`, `activeSessionId`, `latestReportId` |
| `POST /final-test/start` | Bắt đầu hoặc tiếp tục phiên đang mở; trả `PlacementQuestionResponse` (`totalQuestions = 25`) |
| `GET /final-test/next-question?sessionId=` | Lấy lại câu đang làm của phiên chưa hết hạn |
| `POST /final-test/submit-answer` | Trả lời một câu trắc nghiệm / điền từ |
| `POST /final-test/pronunciation/submit-answer` | Trả lời câu phát âm (`multipart/form-data`, giống placement) |
| `POST /final-test/{sessionId}/complete` | Chốt phiên sau khi trả lời đủ 25 câu, trả CEFR ngay và `assessmentId` |
| `POST /final-test/skip` | Bỏ qua bài kiểm tra cho phiên bản lộ trình hiện tại, trả `{ assessmentId }` |
| `GET /final-test/reports` | Lịch sử báo cáo, mới nhất trước |
| `GET /final-test/reports/{id}` | Báo cáo (mục 5.1); `status = PENDING` thì chưa có `feedback` |
| `POST /final-test/reports/{id}/next-roadmap` | Body tùy chọn `{ targetCefr, dailyStudyMinutes, focusSkills }`; tạo lộ trình mới, trả trạng thái tạo lộ trình như hiện tại |

### 9.2 Giáo viên, Admin

| API | Việc |
|---|---|
| `GET /teacher/students/{studentId}/final-assessments` | Báo cáo của học viên; quyền như các API xem học viên hiện có |

### 9.3 Mã lỗi mới

| `code` | HTTP | Khi nào |
|---|---|---|
| 5101 | 409 | Chưa đủ điều kiện làm bài (`NO_PLACEMENT`, `ROADMAP_GENERATING`, `ROADMAP_NOT_COMPLETED`, kèm `data.reason`) |
| 5102 | 409 | Đã làm hoặc đã bỏ qua bài cuối khóa cho lộ trình này (không làm lại) |
| 5103 | 409 | Báo cáo đã được dùng để tạo lộ trình |
| 5104 | 404 | Không tìm thấy báo cáo |

---

## 10. Giao diện

| Nơi | Nội dung |
|---|---|
| Mobile: màn lộ trình khi đã hoàn thành | Thẻ "Làm bài kiểm tra cuối khóa" / "Xem báo cáo" |
| Mobile: làm bài | Dùng lại màn bài đầu vào, đổi tiêu đề, sau câu #25 gọi `POST /final-test/{sessionId}/complete` |
| Mobile: báo cáo | Biểu đồ trước / sau theo kỹ năng, điểm mạnh, điểm yếu, nhận xét, thẻ gợi ý lộ trình với nút "Bắt đầu lộ trình mới" và "Điều chỉnh" |
| Web: trang chi tiết học viên | Thẻ "Đánh giá cuối khóa": CEFR trước / sau, điểm mạnh / yếu, nhận xét, ngày làm |

---

## 11. Ngoài phạm vi

- Chứng chỉ / giấy chứng nhận hoàn thành.
- Giáo viên chấm tay hoặc sửa nhận xét của AI (giáo viên chỉ thêm ghi chú riêng, mục 5.4, giai đoạn sau).
- Kỹ năng Viết.
- Bài kiểm tra cuối khóa theo khóa học (do giáo viên giao); đây là bài cá nhân theo lộ trình.

---

## 12. Tiêu chí nghiệm thu

1. Hoàn thành lộ trình thì nhận thông báo `FINAL_TEST`; chưa hoàn thành thì không bắt đầu được bài (mã lỗi ở 9.3).
2. Bài cuối khóa không lặp câu đã làm ở bài đầu vào khi ngân hàng còn câu; bắt đầu ở CEFR hiện tại của từng kỹ năng.
3. Nộp bài trả CEFR ngay; kết quả đầu vào trong `student_onboarding` không đổi; learner model được cập nhật.
4. Báo cáo có CEFR trước / sau từng kỹ năng, 2–3 điểm mạnh và 2–3 điểm yếu khớp với luật ở 5.2.
5. AI lỗi hoặc trả JSON sai: báo cáo vẫn `READY` với `feedback_source = TEMPLATE`.
6. Gợi ý lộ trình đúng luật ở 6.1; xác nhận thì tạo đúng một phiên bản lộ trình mới, `focusSkills` gồm các điểm yếu.
7. Đã nộp bài thì không bắt đầu được bài mới cho cùng phiên bản lộ trình (5102); phiên hết hạn chưa nộp thì bắt đầu lại được.
8. Giáo viên của khóa học xem được báo cáo; giáo viên khác khóa học và học viên khác không xem được.
9. Xóa tài khoản xóa báo cáo và phiên làm bài.

---

## 13. Kế hoạch

| Bước | Nội dung | Ước lượng |
|---|---|---|
| 0 | Chốt Q1, Q2, Q4, Q5, N1–N5; kiểm tra kho bài luyện trên production (N5) | |
| 1 | Migration (`purpose`, `roadmap_version`, `course_assessments`); placement lọc theo `purpose` | 0,5 ngày |
| 2 | Bài kiểm tra: điều kiện, chọn câu tránh lặp, mức bắt đầu theo learner model, chấm, event `FINAL_TEST_COMPLETED` | 1–1,5 ngày |
| 3 | Báo cáo: số liệu và xếp hạng (5.2), job nền, prompt AI, kiểm tra JSON, bản dự phòng | 1,5 ngày |
| 4 | Gợi ý và tạo lộ trình mới (gồm bậc theo kỹ năng, không lặp bài đã làm, mục 6.3); thông báo `FINAL_TEST`, `FINAL_REPORT` | 1–1,5 ngày |
| 5 | Web: thẻ "Đánh giá cuối khóa"; tài liệu mobile; test | 0,5 ngày |
