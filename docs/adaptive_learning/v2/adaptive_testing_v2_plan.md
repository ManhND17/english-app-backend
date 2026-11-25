# Bài kiểm tra thích ứng v2 – Rà soát hiện trạng và kế hoạch nâng cấp

| Mục | Nội dung |
|---|---|
| Phạm vi | Bài kiểm tra đầu vào (`PLACEMENT`) và cuối khóa (`FINAL`): chọn câu, chấm, ước lượng trình độ, nạp kết quả vào hồ sơ năng lực |
| Đầu vào | Đề xuất "NexLingo — Adaptive Testing v2" (Bayesian CAT, IRT 1PL, EAP, MEPV) |
| Mã nguồn chính | `service/assessment/CatSessionService`, `CatScoreCalculator`, `service/onboarding/PlacementResultFactory`, `PlacementTestService`, `assessment/FinalTestService`, `repository/question/QuestionRepository`, `adaptive/learner/LearnerProfileService` |
| Liên quan | [adaptive_v2_design.md](adaptive_v2_design.md), [adaptive_v2_parameters.md](adaptive_v2_parameters.md) |

> **Trạng thái (25/11/2026): đã làm giai đoạn 1** theo các đề xuất ở mục 6: prior chung cho đầu vào và cuối khóa, phát âm giữ cách cũ, 1PL (biến thể đoán đáp án chỉ có trong mô phỏng), sửa mastery khởi đầu. Mã: `service/assessment/cat/` (`BayesCat`, `CatSimulation`, `CatSimulationService`, `AbilityJson`), `CatScoreCalculator`, `CatSessionService`; migration `V139__bayesian_cat.sql`; flag `assessment.cat.model`; mô phỏng ở `GET /api/v1/admin/adaptive/cat-simulation` và tab "Kiểm chứng mô hình". Điểm kỹ năng (0–100) của 4 kỹ năng IRT giờ là vị trí trên thang CEFR thay cho % câu đúng. Chưa làm: giai đoạn 2; kiểm tra ngân hàng câu trên production.

---

## 1. Hiện trạng (rà soát mã nguồn)

| Hạng mục | Hiện tại | Vị trí |
|---|---|---|
| Số câu | Đầu vào 20, cuối khóa 25 (`onboarding.placement.max-questions`, `final-test.max-questions`) | `CatSessionService` |
| Thứ tự kỹ năng | Xoay vòng cố định Từ vựng → Ngữ pháp → Đọc → Nghe → Phát âm: 4 câu/kỹ năng (đầu vào), 5 câu (cuối khóa) | `CatScoreCalculator.SKILL_BLUEPRINT` |
| Ước lượng | Staircase theo từng kỹ năng: đúng +1 bậc CEFR, sai −1 bậc | `updateSkillCatState` |
| Điểm bắt đầu | Đầu vào: A2 mọi kỹ năng. Cuối khóa: CEFR hiện tại của từng kỹ năng trong hồ sơ (`resolveStartLevels`) | `PlacementTestService`, `FinalTestService` |
| Độ khó câu hỏi | Chỉ có nhãn CEFR (6 bậc). Cột `questions.difficulty_index` có nhưng **không được dùng** khi chọn câu | `Question`, `QuestionRepository` |
| Chọn câu | Câu cùng kỹ năng, chưa làm trong phiên, CEFR gần ước lượng nhất (ưu tiên dễ hơn), rồi ngẫu nhiên. Cuối khóa ưu tiên câu học viên chưa gặp ở các lần trước. Nghe chỉ lấy câu có audio hợp lệ | `findBestAvailableForPlacement`, `findBestAvailableForStudent` |
| Chấm | Server so đáp án (không phân biệt hoa thường). Phát âm: điểm Azure ≥ 60 là "đúng" để đi bậc | `submitAnswer`, `recordPronunciationAssessment` |
| CEFR kỹ năng | Bậc staircase cuối cùng, không vượt bậc khó nhất học viên đã gặp | `scoreSession` |
| CEFR tổng | Trung vị 5 kỹ năng | `calculateFinalCefrMedian` |
| Điểm kỹ năng (0–100) | % câu đúng; phát âm = trung bình điểm Azure | `calculateAllSkills` |
| Nạp vào hồ sơ | `learner_skill_states.mastery = điểm kỹ năng` (% đúng), `cefrLevel` = CEFR kỹ năng, độ tin 0,3 (đầu vào) / 0,8 (cuối khóa). Không chạm FSRS | `LearnerProfileService.applyAssessmentSkill` |
| Chống trùng, đồng thời | Đã có: `submissionId` + hash, khóa dòng phiên, câu được giao trước (`currentQuestionId`), kiểm tra hết hạn | `CatSessionService` |

## 2. Vấn đề

| # | Vấn đề | Hệ quả |
|---|---|---|
| 1 | Staircase chỉ nhìn câu trả lời gần nhất, 4 câu/kỹ năng | Đúng–sai–đúng–sai vẫn đứng ở A2; kết quả phụ thuộc thứ tự câu; không biết kết quả chắc chắn đến đâu |
| 2 | **Điểm kỹ năng = % câu đúng của bài thích ứng** | Bài thích ứng cố tình đưa câu vừa sức, nên % đúng của người giỏi và người yếu đều quanh 50%. Con số này lại được ghi thẳng vào `mastery` của hồ sơ → mastery khởi đầu gần như không phân biệt được trình độ. Đây là lỗi cần sửa kể cả khi chưa đổi thuật toán |
| 3 | Độ khó chỉ có 6 nấc CEFR, chưa từng hiệu chỉnh | Câu dễ và câu khó trong cùng bậc được coi như nhau |
| 4 | Cuối khóa bắt đầu từ trình độ trong hồ sơ | Kết quả cuối khóa bị kéo về phía điểm bắt đầu; so sánh tiến bộ giữa đầu vào và cuối khóa không độc lập |
| 5 | Câu trắc nghiệm 4 lựa chọn có xác suất đoán đúng 25% | Staircase và IRT 1PL đều bỏ qua yếu tố đoán; một lần đoán đúng đẩy ước lượng lên |
| 6 | Phát âm bị nén thành đúng/sai ở ngưỡng 60 để đi bậc | Mất thông tin của điểm liên tục |

## 3. Đối chiếu với đề xuất

| Nội dung đề xuất | Đánh giá | Điều chỉnh khi áp dụng vào code hiện tại |
|---|---|---|
| IRT 1PL trên thang Elo (A1 = 800 … C2 = 1550) | Đồng ý. Trùng thang với Elo của phần luyện tập nên nạp kết quả không cần quy đổi | Độ khó câu b = mốc CEFR của câu cho đến khi có dữ liệu hiệu chỉnh (cột mới, mục 4.1) |
| Prior N(950, 300²), lưới 221 điểm 300–2060, bước 8 | Đồng ý | Cùng prior cho đầu vào và cuối khóa (sửa vấn đề 4). Cảnh báo khi khối xác suất ở 2 đầu lưới > 1% |
| Cập nhật Bayes, EAP, SD | Đồng ý | **Không lưu posterior**: tính lại từ các câu đã trả lời mỗi lần (≤ 25 câu × 221 điểm, rất rẻ), nên không có trạng thái lệch. Mỗi câu trả lời lưu độ khó b lúc giao câu (snapshot) |
| Chọn câu MEPV | Đồng ý | Giữ xoay vòng kỹ năng hiện tại (không đổi số câu mỗi kỹ năng); MEPV chọn câu **trong kỹ năng đến lượt**. Hòa điểm: J nhỏ hơn → \|b − θ̂\| nhỏ hơn → hash ổn định (id phiên, id câu). Cuối khóa vẫn ưu tiên câu chưa gặp |
| Phát âm không đưa vào IRT | Đồng ý | Giai đoạn 1 giữ nguyên cách đi bậc và điểm trung bình Azure; ghi rõ là ngoài mô hình IRT |
| Đoán đáp án | Đề xuất chưa xử lý | Chạy mô phỏng thêm biến thể P = c + (1 − c)·P₁PL với c = 0,25 cho câu trắc nghiệm; chỉ đổi mô hình nếu mô phỏng cho thấy lợi rõ |
| Kết quả `ability`, `posteriorSd`, `estimatedCefr`, `answeredCount`, `modelVersion`, xác suất từng bậc | Đồng ý | Thêm vào `skills[...]` của `PlacementResultResponse`, **chỉ thêm field**, giữ `cefr`, `score` cũ |
| Không ghi đè mastery mù quáng, không cập nhật FSRS | Đồng ý | Sửa vấn đề 2 cùng lúc (mục 4.4) |
| Feature flag, phiên giữ model version | Đồng ý | `assessment.cat.model = STAIRCASE \| BAYES_1PL`; phiên đang chạy giữ model của lúc tạo |

## 4. Thiết kế triển khai

### 4.1 Dữ liệu (migration mới, chỉ thêm cột)

| Bảng | Cột | Kiểu | Giải thích |
|---|---|---|---|
| `questions` | `irt_difficulty` | NUMERIC(7,2) | b (thang Elo); null = dùng mốc CEFR của câu |
| | `irt_response_count`, `irt_calibrated_at` | INTEGER, TIMESTAMP | Hiệu chỉnh giai đoạn 2 |
| `placement_test_sessions` | `model_version` | VARCHAR(20) | `STAIRCASE` hoặc `BAYES_1PL_V1`; null = phiên cũ (staircase) |
| | `skill_estimates` | JSONB | Kết quả cuối từng kỹ năng: `{ability, sd, cefr, cefrProbabilities, answered}`; chỉ ghi khi hoàn thành |
| `placement_test_answers` | `item_difficulty` | NUMERIC(7,2) | b của câu lúc giao, để tính lại posterior đúng như lúc làm bài |

Các cột ước lượng CEFR từng kỹ năng hiện có vẫn được cập nhật (bậc của θ̂ hiện tại), để giao diện và luồng cũ không đổi.

### 4.2 Bộ tính toán (lớp thuần, không phụ thuộc Spring)

| Thành phần | Nội dung |
|---|---|
| `BayesCat.posterior(prior, answers)` | Nhân likelihood từng câu, chuẩn hóa sau mỗi bước, làm việc trên log khi cần; kiểm tra NaN/Infinity |
| `eap`, `sd` | Theo công thức của đề xuất |
| `mepv(posterior, candidates)` | J cho từng ứng viên, O(C × G) |
| `cefrProbabilities` | Khối xác suất posterior trong từng bậc; ngưỡng bậc = trung điểm giữa 2 mốc (875, 1025, 1175, 1325, 1475) |
| `estimatedCefr` | Bậc có xác suất lớn nhất; không vượt bậc khó nhất đã gặp + 1 (thay luật "không vượt bậc đã gặp" của staircase) |

### 4.3 Luồng

1. Tạo phiên: gắn `model_version` theo flag.
2. Lấy câu tiếp theo: kỹ năng theo xoay vòng (như cũ) → posterior của kỹ năng đó từ các câu đã trả lời → lọc ứng viên (đúng kỹ năng, đang dùng, chưa làm trong phiên, Nghe có audio hợp lệ; cuối khóa ưu tiên chưa gặp) → MEPV → giao câu (`currentQuestionId`, như cũ).
3. Nộp câu: chấm như cũ, lưu `item_difficulty`; phát âm giữ nguyên.
4. Hoàn thành: tính θ̂, SD, CEFR, xác suất bậc cho 4 kỹ năng IRT; phát âm như cũ; CEFR tổng = trung vị như cũ (giai đoạn 2 cân nhắc trung bình θ̂ có trọng số theo 1/SD²).
5. Hết câu hợp lệ giữa chừng: giữ hành vi hiện tại (lỗi `PLACEMENT_QUESTION_EXHAUSTED`), cùng bước kiểm tra dung lượng ngân hàng câu trước khi mở phiên như đang làm.

### 4.4 Nạp kết quả vào hồ sơ năng lực

| Kỹ năng | Hiện tại | Sau nâng cấp |
|---|---|---|
| Ngữ pháp, Đọc, Nghe | mastery = % đúng | Đặt năng lực Elo của thành phần `SKILL` trong `knowledge_states` = θ̂ (cùng thang, không quy đổi); mastery = 100 × P(θ̂, mốc CEFR của kỹ năng), đúng định nghĩa mastery Elo hiện tại; độ tin theo SD (ví dụ 1 − SD/300) |
| Từ vựng | mastery = % đúng | Như trên cho mastery ban đầu; khi học viên đã có từ ôn, mastery FSRS (độ nhớ trung bình) thay thế như hiện tại. Không tạo lịch ôn FSRS từ bài test |
| Phát âm | mastery = trung bình điểm Azure | Giữ; dùng làm điểm khởi đầu của bộ lọc Kalman với phương sai = r / số câu phát âm, không ghi đè ước lượng Kalman đã có từ luyện tập |
| Cuối khóa | Ghi đè cả kỹ năng đã luyện | Chỉ cập nhật CEFR và thêm bằng chứng; không ghi đè năng lực Elo/Kalman đã có từ luyện tập (tránh tính trùng) |

## 5. Kế hoạch

### Giai đoạn 1 – giữ 20/25 câu và quota kỹ năng (khoảng 3,5 ngày)

| Việc | Nội dung | Ngày |
|---|---|---|
| 1. Bộ tính toán | `BayesCat` + unit test: chuẩn hóa, toàn đúng/toàn sai, độ khó khác nhau, MEPV, EAP/SD, biên lưới, hòa điểm | 0,5 |
| 2. Migration và entity | Các cột mục 4.1 | 0,25 |
| 3. Chọn câu MEPV | Truy vấn ứng viên (thay `ORDER BY` theo CEFR bằng chọn trong Java), giữ ưu tiên câu chưa gặp của cuối khóa; flag `assessment.cat.model` | 0,5 |
| 4. Kết quả | θ̂, SD, CEFR, xác suất bậc; field mới trong kết quả; phiên cũ vẫn tính bằng staircase | 0,5 |
| 5. Hồ sơ năng lực | Mục 4.4, sửa vấn đề 2; payload sự kiện `PLACEMENT_COMPLETED`/`FINAL_TEST_COMPLETED` thêm `ability`, `sd`, `modelVersion` | 0,5 |
| 6. Mô phỏng | Học viên ảo θ thật đã biết, seed cố định, cùng ngân hàng câu và số câu: staircase vs BAYES_1PL; MAE/RMSE, đúng bậc CEFR, độ phủ khoảng 90%, thời gian chọn câu P95; biến thể đoán đáp án 25% và nhãn độ khó sai ±1 bậc | 0,75 |
| 7. Tích hợp | Test luồng tạo, tiếp tục, nộp trùng, hoàn thành, flag tắt/bật, phiên cũ | 0,25 |
| 8. Quản trị, mobile | Mục "Bài kiểm tra thích ứng" trong tab Thuật toán (prior, lưới, model, flag); kết quả mô phỏng trong tab Kiểm chứng mô hình; changelog mobile (chỉ thêm field) | 0,25 |

### Giai đoạn 2 – sau khi có dữ liệu thật

| Việc | Nội dung |
|---|---|
| Hiệu chỉnh độ khó câu | Ước lượng b từ câu trả lời thật (Rasch hoặc Elo trên `placement_test_answers`), ghi `irt_difficulty`; chỉ dùng câu có đủ lượt trả lời |
| Bài dài hơn, dừng sớm | 30–60 câu, tối thiểu 6–8 câu/kỹ năng, dừng khi SD < ngưỡng hoặc xác suất bậc > ngưỡng, ngưỡng chọn bằng mô phỏng |
| Mở rộng ngân hàng câu | MEPV chỉ có lợi khi mỗi kỹ năng có câu trải đều các bậc; dùng `GET /admin/questions/stats` để bổ sung chỗ thiếu |
| CEFR tổng | So trung vị với trung bình θ̂ có trọng số trên dữ liệu thật |

## 6. Cần chốt trước khi code

| # | Câu hỏi | Đề xuất |
|---|---|---|
| 1 | Cuối khóa dùng prior chung N(950, 300²) hay bắt đầu từ trình độ hiện tại như bây giờ? | Prior chung, để so tiến bộ độc lập; bù lại bằng 25 câu |
| 2 | Phát âm trong giai đoạn 1 | Giữ nguyên cách hiện tại, ghi rõ ngoài IRT |
| 3 | Xử lý đoán đáp án | Giữ 1PL như đề xuất, đánh giá biến thể có c = 0,25 bằng mô phỏng rồi mới quyết |
| 4 | Sửa mastery khởi đầu (vấn đề 2) | Làm cùng giai đoạn 1, vì đang ảnh hưởng gợi ý học và lộ trình ngay từ đầu |
| 5 | Ngân hàng câu hiện có đủ trải đều các bậc cho từng kỹ năng chưa? | Kiểm tra số liệu thật trên production trước khi bật flag |

Kết quả mô phỏng chỉ cho thấy thuật toán ước lượng tốt hơn khi giả định IRT đúng; không phải bằng chứng hiệu quả giáo dục. Ngưỡng và độ khó phải hiệu chỉnh lại trên dữ liệu thật trước khi khẳng định độ chính xác.
