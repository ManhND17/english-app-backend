# Cá nhân hóa v2 – Nguồn gốc các tham số

| Mục | Nội dung |
|---|---|
| Phạm vi | Mọi con số của FSRS (từ vựng), Elo (ngữ pháp, đọc, nghe), Kalman (phát âm, nói) và phiên ôn từ vựng |
| Mã nguồn | `service/adaptive/model/` (`Fsrs`, `Elo`, `Kalman`, `WordMemory`), `service/adaptive/learner/SkillMasteryModels`, `config/Adaptive*Properties` |
| Cấu hình | `application.yaml` nhóm `adaptive.*`; mỗi khóa đổi được bằng biến môi trường, không cần sửa code |
| Liên quan | [adaptive_v2_design.md](adaptive_v2_design.md) §2, §3, §9 |

**Loại nguồn**

| Ký hiệu | Nghĩa |
|---|---|
| **A** | Lấy từ tài liệu hoặc mã nguồn đã công bố, hoặc suy ra trực tiếp từ đó |
| **B** | Chặn biên kỹ thuật, không ảnh hưởng kết quả trong điều kiện thường |
| **C** | Giá trị khởi đầu do thiết kế chọn, có lý do nhưng **phải hiệu chỉnh** khi có dữ liệu (cách hiệu chỉnh ở cột cuối) |

Đã đối chiếu nhóm A của FSRS với wiki FSRS (`open-spaced-repetition/awesome-fsrs/wiki/The-Algorithm`, mục FSRS-4.5 và FSRS-5) và mã nguồn `py-fsrs` (`fsrs/scheduler.py`).

---

## 1. FSRS-5 – trí nhớ từ vựng

Ký hiệu: S = độ bền trí nhớ (ngày), D = độ khó (1–10), R = xác suất còn nhớ, t = số ngày từ lần ôn trước, G = mức chấm (1 Again, 2 Hard, 3 Good, 4 Easy).

### 1.1 Hằng số trong `Fsrs.java`

| Hằng số | Giá trị | Loại | Ý nghĩa và nguồn |
|---|---|---|---|
| `DECAY` | −0,5 | A | Số mũ đường quên R(t) = (1 + F·t/S)^DECAY. Wiki FSRS-4.5/5. (FSRS-6 biến nó thành tham số học được w20 = 0,1542.) |
| `FACTOR` | 19/81 | A | Chọn để R = 0,9 khi t = S: 0,9^(1/−0,5) − 1 = 1/0,81 − 1 = 19/81. Nhờ vậy **S = số ngày đến khi còn nhớ 90%** |
| `MIN_STABILITY` | 0,001 | B | Sàn của S để không chia cho 0; bằng `STABILITY_MIN` của py-fsrs |
| Độ khó trong [1; 10] | 1, 10 | A | `MIN_DIFFICULTY`, `MAX_DIFFICULTY` của py-fsrs |
| Khoảng ôn tối thiểu | 1 ngày | A | Khoảng ôn làm tròn, tối thiểu 1 ngày như py-fsrs |
| Trần S sau khi quên | S / e^(w17·w18) | A | Có trong mã py-fsrs: quên rồi thì S mới không được dài hơn trước. Wiki FSRS-5 không ghi |

Khoảng ôn: I = S / F · (r^(1/DECAY) − 1); với r = 0,9 thì I = S.

### 1.2 `adaptive.fsrs.*` (`AdaptiveFsrsProperties`)

| Khóa | Giá trị | Loại | Ý nghĩa | Hiệu chỉnh |
|---|---|---|---|---|
| `desired-retention` | 0,9 | A | Ôn lại khi R xuống 90%; mặc định của FSRS và Anki | Tăng thì ôn dày hơn, nhớ chắc hơn; giữ 0,9 |
| `maximum-interval-days` | 3650 | C | Khoảng ôn dài nhất 10 năm (py-fsrs, Anki: 36500) | Hầu như không chạm tới |
| `weights` (19 số) | xem 1.3 | A | Bộ mặc định FSRS-5, tối ưu trên dữ liệu ôn thật của người dùng Anki; khớp wiki từng vị trí | Khi có ≥ 1.000 lượt ôn: chạy `fsrs-optimizer` trên `vocabulary_review_answers`, nạp bộ mới qua cấu hình |

### 1.3 Ý nghĩa 19 trọng số

| Trọng số | Giá trị | Công thức dùng | Ý nghĩa |
|---|---|---|---|
| w0, w1, w2, w3 | 0,40255; 1,18385; 3,173; 15,69105 | S₀(G) = w[G−1] | S sau lần ôn đầu tiên với Again / Hard / Good / Easy (ngày) |
| w4, w5 | 7,1949; 0,5345 | D₀(G) = w4 − e^(w5·(G−1)) + 1 | Độ khó ban đầu theo mức chấm đầu |
| w6 | 1,4604 | ΔD = −w6·(G−3), nhân (10 − D)/9 | Độ khó đổi bao nhiêu sau mỗi lần chấm; càng gần 10 đổi càng ít |
| w7 | 0,0046 | D' = w7·D₀(4) + (1 − w7)·D | Kéo độ khó dần về mức "Easy" (rất chậm) |
| w8, w9, w10 | 1,54575; 0,1192; 1,01925 | S' = S·(1 + e^w8·(11 − D)·S^−w9·(e^((1−R)·w10) − 1)·…) | S tăng khi nhớ đúng: từ dễ tăng nhiều; S đã lớn tăng chậm lại (w9); ôn lúc sắp quên (R thấp) tăng nhiều (w10) |
| w11, w12, w13, w14 | 1,9395; 0,11; 0,29605; 2,2698 | S' = w11·D^−w12·((S+1)^w13 − 1)·e^((1−R)·w14) | S mới sau khi quên |
| w15 | 0,2315 | nhân vào phần tăng của S | Phạt khi chấm Hard |
| w16 | 2,9898 | nhân vào phần tăng của S | Thưởng khi chấm Easy |
| w17, w18 | 0,51655; 0,6621 | S' = S·e^(w17·(G − 3 + w18)) | Ôn lại trong cùng một ngày (t < 1) |

### 1.4 Chuyển dữ liệu SM-2 cũ (migration V133)

| Cột mới | Lấy từ | Loại | Lý do |
|---|---|---|---|
| `fsrs_stability` | max(1, `interval_days`) | C | Ở SM-2 khoảng ôn là lúc "vẫn nhớ"; FSRS với r = 0,9 có khoảng ôn ≈ S |
| `fsrs_difficulty` | 5 + (2,5 − EF)·4/1,2, kẹp [1; 10] | C | Ánh xạ tuyến tính: EF 2,5 (mặc định) → D 5; EF 1,3 (khó nhất) → D 9 |
| `fsrs_state` | `RELEARNING` nếu đang `LEARNING`, còn lại `REVIEW` | C | |

Sai số khởi tạo tự mất sau vài lần ôn vì FSRS cập nhật S, D theo kết quả thật.

---

## 2. Mức của từ và phiên ôn – `adaptive.review.*` (`AdaptiveReviewProperties`)

| Khóa | Giá trị | Loại | Ý nghĩa | Hiệu chỉnh |
|---|---|---|---|---|
| `learning-stability-days` | 3 | C | S < 3 → `LEARNING`; gần bằng S₀ khi chấm Good (3,17), tức mới qua 1–2 lần ôn | Tỉ lệ nhớ thật của từ ở mỗi mức |
| `mastered-stability-days` | 21 | A | S ≥ 21 → có thể `MASTERED`; bằng ngưỡng thẻ "mature" của Anki (khoảng ôn ≥ 21 ngày) | |
| `proficient-stability-days` | 90 | C | S ≥ 90: sau 3 tháng vẫn nhớ 90% | |
| `required-typed-correct` | 2 | C | Cần 2 lần bài gõ đúng không gợi ý để `MASTERED` | |
| `mastered-spacing-days` | 7 | C | Hai lần gõ đúng cách nhau ≥ 7 ngày, loại trí nhớ ngắn hạn (hiệu ứng giãn cách, Cepeda et al., 2006) | |
| `required-usage-correct` | 2 | C | Cần 2 lần bài cách dùng đúng để `PROFICIENT`; mỗi ngày tính tối đa 1 lần | |
| `low-recall` | 0,5 | C | R < 0,5: 3 bài, có sẵn gợi ý | Tỉ lệ đúng bài cuối của từ |
| `high-recall` | 0,8 | C | 0,5 ≤ R < 0,8: 2 bài, gợi ý khi xin; R ≥ 0,8: 1 bài gõ, không gợi ý | |
| `slow-factor` | 2,0 | C | Trả lời chậm hơn 2 lần trung vị **của chính học viên** ở dạng bài đó → `HARD` | Tỉ lệ nhớ lần sau của từ chấm `HARD` phải 75–85% (thiết kế §2.6) |
| `fast-factor` | 0,7 | C | Bài gõ nhanh hơn 0,7 lần trung vị → `EASY` | Từ chấm `EASY` phải nhớ ≥ 95% lần sau |
| `min-answers-for-timing` | 10 | C | Dưới 10 câu ở dạng bài đó thì bỏ yếu tố thời gian (trung vị chưa tin được) | |
| `session-words` | 12 | C | 12 từ × ~2 bài × ~10 giây ≈ 4–5 phút một phiên | Tỉ lệ bỏ dở phiên |
| `session-ttl-hours` | 2 | C | Phiên bỏ dở quá 2 giờ thì hết hạn | |
| `recognition-xp` / `recall-xp` / `production-xp` | 1 / 2 / 4 | C | XP theo công sức: nhận diện < nhớ lại < tự gõ; dùng gợi ý còn một nửa, sai 0 | |
| `mastered-bonus-xp` / `proficient-bonus-xp` | 10 / 20 | C | Thưởng khi từ lên mức | |

Các con số của phần chấm mức (2,0 / 0,7 / 10) và ngưỡng R (0,5 / 0,8) được kiểm chứng bằng tỉ lệ nhớ ở lần ôn kế tiếp, tính từ `vocabulary_review_words` (API quản trị `review-calibration`).

---

## 3. Elo – ngữ pháp, đọc, nghe (`adaptive.elo.*`, `AdaptiveEloProperties`)

Xác suất đúng P = 1 / (1 + 10^((d − θ)/400)), θ = năng lực, d = độ khó câu. Sau mỗi câu: θ += K(n)·(đúng − P), K(n) = α / (1 + β·n), n = số câu đã làm.

| Khóa | Giá trị | Loại | Ý nghĩa | Hiệu chỉnh |
|---|---|---|---|---|
| Cơ số 10, thang 400 | | A | Elo (1978); tương đương mô hình Rasch với 1 logit = 400 / ln 10 ≈ 174 điểm | |
| `student-alpha` | 174 | A (quy đổi) | Câu đầu tiên dịch năng lực tối đa ~1 logit | Tìm lưới (α, β) theo log-loss dự đoán câu kế tiếp trên dữ liệu tách riêng |
| `student-beta` | 0,05 | C | K giảm dần: n = 0 → 174; n = 20 → 87; n = 40 → 58. Dạng "K giảm theo số lần quan sát" theo Pelánek (2016) | Như trên |
| `item-alpha` | 87 | C | Bằng một nửa của học viên: độ khó câu đổi chậm hơn vì nhiều người cùng làm | Như trên |
| `item-beta` | 0,05 | C | | |
| `cefr-anchors` | 800, 950, 1100, 1250, 1400, 1550 | C | Điểm khởi tạo A1–C2, cách nhau 150: người B1 làm câu B2 đúng ~30%, câu A2 đúng ~70%. Mốc 1100 chỉ là gốc thang | Độ khó câu tự trôi theo dữ liệu; kiểm tra tỉ lệ đúng thật theo từng cặp mức |

Mastery 0–100 hiển thị = P(đúng) × 100 của học viên với câu ở **đúng mức CEFR** của điểm ngữ pháp hoặc của học viên.

---

## 4. Kalman – phát âm, nói (`adaptive.kalman.*`, `AdaptiveKalmanProperties`)

Thang 0–100. Dự đoán: v += q·Δt (Δt = số ngày không luyện). Cập nhật: G = v / (v + r); m += G·(điểm − m); v = (1 − G)·v.

| Khóa | Giá trị | Loại | Ý nghĩa | Hiệu chỉnh |
|---|---|---|---|---|
| Công thức | | A | Bộ lọc Kalman một chiều (Kalman, 1960) | |
| `initial-variance` (v₀) | 400 | C | Độ lệch chuẩn ban đầu 20 điểm: chưa biết nhiều về học viên | |
| `pronunciation-noise` (r) | 100 | C | Một lần chấm phát âm lệch ~10 điểm. Bài đầu có G = 400 / 500 = 0,8 | Phương sai điểm của cùng học viên trong cùng ngày |
| `speaking-noise` (r) | 144 | C | Lệch ~12 điểm; cao hơn phát âm vì chấm nói bằng AI dao động hơn | Như trên |
| `process-noise-per-day` (q) | 1,0 | C | Mỗi ngày không luyện, phương sai tăng 1; ~100 ngày thì độ bất định về gần ban đầu | Tìm lưới theo RMSE dự đoán điểm lần sau |

Độ tin cậy = 1 − v / v₀.

---

## 5. Hằng số khác

| Chỗ | Giá trị | Loại | Ý nghĩa |
|---|---|---|---|
| `SkillMasteryModels.CONFIDENCE_HALF_ANSWERS` | 20 | C | Độ tin cậy Elo = n / (n + 20): đạt 0,5 sau 20 câu |
| `adaptive.learner.placement-confidence` | 0,3 | C | Độ tin cậy sau bài xếp trình độ (giữ từ cấu hình cũ) |
| `adaptive.learner.final-test-confidence` | 0,8 | C | Độ tin cậy sau bài cuối khóa (giữ từ cấu hình cũ) |
| Mastery từ vựng | trung bình R × 100 | A | Suy trực tiếp từ FSRS; độ tin cậy = số từ / (số từ + 20) |

---

## 6. Gợi ý học hôm nay – `adaptive.recommendation.*` (`AdaptiveRecommendationProperties`)

Điểm: ρ = need × fit(P) × effect × spacing × priority / phút; fit(P) = exp(−(P − P*)² / 2σ²); priority = 1 + w_goal·goal + w_roadmap·roadmap + w_deadline·max(0, 1 − giờ còn lại / H).

| Khóa | Giá trị | Loại | Ý nghĩa | Hiệu chỉnh |
|---|---|---|---|---|
| `target-correct` (P*) | 0,85 | A | Mức đúng tối ưu cho học (Wilson et al., 2019) | Đường hoàn thành theo P dự đoán (`recommendation-metrics.fitCurve`) |
| `fit-width` (σ) | 0,15 | C | Bài dự đoán đúng 70% hoặc 100% vẫn giữ ~0,6 giá trị | Như trên |
| `spacing-hours` | 24 | C | Cùng nội dung luyện trong vòng 24 giờ bị giảm giá trị theo tỉ lệ (hiệu ứng giãn cách) | |
| `diversity-factor` | 0,7 | C | Chọn lần lượt: mỗi mục cùng kỹ năng đã có trong kế hoạch nhân giá trị mục tiếp theo của kỹ năng đó với 0,7 (lợi ích giảm dần khi luyện dồn một kỹ năng). 1 = chỉ xếp theo giá trị | Tỉ lệ hoàn thành và mức tăng mastery theo số kỹ năng trong kế hoạch |
| `deadline-hours` (H) | 72 | C | Bài tập hạn trong 3 ngày được ưu tiên tăng dần; trùng `assignment-horizon-days` | |
| `priority.goal` / `roadmap` / `deadline` | 1 / 1 / 1 | B (AHP chưa có dữ liệu) | Trọng số so với tiêu chí "lấp chỗ yếu" (need). Bằng 1 nghĩa là AHP với ma trận toàn 1: bốn tiêu chí quan trọng ngang nhau | Gửi phiếu so sánh cặp của 3–5 giáo viên vào `POST /api/v1/admin/adaptive/ahp`; khi CR < 0,1 API trả sẵn giá trị biến môi trường `ADAPTIVE_RECOMMENDATION_PRIORITY_*` |
| `adaptive.roadmap.minutes.word` / `phoneme` / `scenario` / `reading` / `listening` / `grammar` / `other` | 0,5 / 1,5 / 8 / 10 / 10 / 7 / 5 | C | Phút ước tính mỗi bài lộ trình: dùng để chia 7 ngày của chặng cho đều và ước tính mục Today Plan ([lịch ngày](../roadmap_daily_schedule.md)). Lộ trình đã chia giữ lịch cũ | Thời gian học đo được (`student_daily_activity.measured_seconds`) |
| `adaptive.roadmap.min-correct-answers` / `min-pronunciation-score` | 1 / 60 | C | Từ của lộ trình xong sau ngần này lần trả lời đúng; âm xong khi có lần luyện đạt điểm này (trùng ngưỡng âm yếu) | Tỉ lệ nhớ ở lần ôn đầu của từ vừa học xong |
| `adaptive.roadmap.stall-days` | 2 | C | Ngày lộ trình học dở ở ngần này ngày lịch trước → giao thêm ngày sau | `roadmap-metrics.days[].stalled`, `avgCalendarDays` |
| `adaptive.roadmap.checkpoint.questions` / `pass-percent` | 10 / 70 | C | Số câu và ngưỡng đạt của bài kiểm tra cuối chặng | `roadmap-metrics.checkpoints.passedPct`, `avgScorePercent` |
| `effect.<loại>` | 1 cho mọi loại | B | Mức tiến bộ trung bình mỗi lần làm của từng loại hoạt động | Lấy `averageMasteryGain` theo loại từ `recommendation-metrics`, chia cho trung bình chung |
| Hệ số co về trung bình | độ tin của trạng thái kỹ năng; n/(n+20) với Elo và âm | C | need = c × need học viên + (1 − c) × need trung bình mọi học viên (thay mặc định 0,5 cứng) | |
| Phần thưởng | 0,5 × hoàn thành + 0,5 × min(1, mức tăng mastery / 10) | C (theo thiết kế §4.5) | Ghi trong `recommendation_events`; mục hiện trước hôm nay mà không làm tính 0 | |

`need` theo loại mục: ôn từ đến hạn = 1 − độ nhớ trung bình (FSRS); bài luyện kỹ năng = 1 − mastery Elo của điểm ngữ pháp/kỹ năng của bài, co hai tầng: điểm kiến thức → kỹ năng của học viên (theo n/(n+20)) → trung bình mọi học viên (theo độ tin của kỹ năng) (P = Elo dự đoán đúng với độ khó chuẩn theo CEFR của bài); mọi kỹ năng Đọc/Nghe/Ngữ pháp đều có ứng viên, kỹ năng đã vững tự có need nhỏ; âm yếu = 1 − điểm trung bình; bài lộ trình, luyện nói = 1 − mastery kỹ năng; từ mới và bài tập = 1 (chưa biết / bắt buộc làm).

## 7. Bài kiểm tra thích ứng – `assessment.cat.*` (`AdaptiveAssessmentProperties`)

| Khóa | Giá trị | Loại | Ý nghĩa | Hiệu chỉnh |
|---|---|---|---|---|
| `model` | `BAYES_1PL` | B | `STAIRCASE` để quay lại cách cũ; chỉ phiên mới đổi theo, phiên đang làm giữ model lúc tạo (`model_version`) | |
| Mô hình | IRT 1PL trên thang Elo, EAP, MEPV | A | Rasch / IRT 1PL (Lord, 1980); chọn câu theo phương sai posterior kỳ vọng nhỏ nhất (van der Linden, 1998) | |
| `prior-mean`, `prior-sd` | 950, 300 | C | Mọi kỹ năng khởi đầu ở A2 với độ bất định ±300 (cả đầu vào và cuối khóa). Vì lưới bị cắt ở 300, prior thực tế có trung bình ≈ 961, độ lệch ≈ 287 | Phân phối năng lực thật của học viên sau khi có dữ liệu |
| `grid-min`, `grid-max`, `grid-step` | 300, 2060, 8 | B | 221 điểm; cảnh báo log khi > `boundary-warn-mass` (1%) xác suất nằm ở hai đầu lưới | Mở rộng nếu log cảnh báo thường xuyên |
| Độ khó câu b | mốc CEFR của câu (800 … 1550) | C | Cột `questions.irt_difficulty` để thay bằng giá trị hiệu chỉnh (giai đoạn 2) | Rasch/Elo trên `placement_test_answers` |
| Bậc CEFR của kỹ năng | bậc có xác suất posterior lớn nhất, ≤ bậc khó nhất đã làm + 1 | C | Ngưỡng bậc là trung điểm giữa hai mốc | |
| Điểm kỹ năng 0–100 | (θ̂ − 725) / (1625 − 725) × 100 | B | Vị trí trên thang từ đầu dưới A1 đến đầu trên C2 | |
| Mastery khởi đầu (hồ sơ) | 100 × P(θ̂, mốc CEFR của kỹ năng) | A (cùng định nghĩa Elo §3) | Độ tin = min(cấu hình, 1 − SD / prior-sd); Elo `SKILL` của Ngữ pháp/Đọc/Nghe khởi đầu bằng θ̂; phát âm khởi đầu Kalman với phương sai r / số câu | |

Mô phỏng (`GET /api/v1/admin/adaptive/cat-simulation?purpose&learners&seed`): 4 kịch bản (đúng 1PL, đoán đáp án 25%, độ khó lệch ±75, cả hai); so MAE, RMSE, % đúng bậc, % lệch ≤ 1 bậc, độ phủ khoảng 90%, thời gian chọn câu P95. Kỹ năng có ngân hàng thật quá ít câu được mô phỏng trên ngân hàng giả lập và được báo rõ.

## 8. Kiểm chứng bằng dữ liệu (API quản trị, `ADMIN`)

| API | Kiểm tra | Cách làm |
|---|---|---|
| `GET /api/v1/admin/adaptive/model-evaluation?from&to` | Elo, Kalman (nhóm C ở mục 3, 4) | Chạy lại lịch sử theo thời gian: 80% cũ để cập nhật, 20% mới nhất để kiểm tra; trước mỗi câu trả lời hoặc điểm ở phần kiểm tra, lấy dự đoán của mô hình rồi so với thực tế |
| `GET /api/v1/admin/adaptive/recommendation-metrics?from&to` | Gợi ý học hôm nay | Tỉ lệ bắt đầu, hoàn thành, phần thưởng, mức tăng mastery theo loại hoạt động; tỉ lệ hoàn thành theo khoảng P dự đoán (kiểm tra đỉnh gần P*) |
| `POST /api/v1/admin/adaptive/ahp` | Trọng số ưu tiên | Ma trận so sánh cặp 4 × 4 (NEED, GOAL, ROADMAP, DEADLINE) của từng giáo viên → trung bình nhân, vector riêng chính, λmax, CI, CR (RI của Saaty); không lưu gì |
| `GET /api/v1/admin/adaptive/review-calibration?from&to` | Ngưỡng chấm mức (mục 2), độ khớp của FSRS | Tỉ lệ nhớ ở lần ôn kế tiếp theo mức `HARD`/`GOOD`/`EASY`; độ nhớ FSRS dự đoán so với tỉ lệ nhớ thật theo từng khoảng |

| Mô hình | Thước đo | Mốc so sánh | Lưới tìm tham số |
|---|---|---|---|
| Elo | Log-loss (chọn theo cái này), RMSE, AUC, độ chính xác | Tỉ lệ đúng của câu hỏi; tỉ lệ đúng của học viên (làm trơn về tỉ lệ chung, trọng số 2 câu) | α học viên ∈ {87, 120, 150, 174, 200, 250} × β ∈ {0; 0,02; 0,05; 0,1}; α câu hỏi giữ tỉ lệ α câu hỏi / α học viên đang cấu hình |
| Kalman | MAE, RMSE (chọn theo RMSE), theo điểm 0–100 | Trung bình trượt cũ (α = 0,2); điểm lần trước | q ∈ {0; 0,25; 0,5; 1; 2; 4; 8} |
| Kalman – sai số đo r | Ước lượng = ½ trung bình bình phương chênh lệch giữa hai điểm liên tiếp **cùng ngày** của một học viên | So với `pronunciation-noise` / `speaking-noise` đang cấu hình | |
| Mức chấm ôn từ | Tỉ lệ nhớ lần sau: `HARD` 75–85%, `GOOD` 85–95%, `EASY` ≥ 95% | | `HARD` > 90% → đề xuất `slow-factor` + 0,5; `EASY` < 90% → `fast-factor` − 0,1 |

- Dưới 30 câu (hoặc điểm, lượt ôn) ở phần kiểm tra thì trả `NOT_ENOUGH_DATA`: vẫn có số nhưng chưa dùng để chọn tham số.
- Mỗi lần đọc tối đa 200.000 dòng mới nhất. Elo lấy năng lực khởi đầu theo CEFR **hiện tại** của học viên (không lưu CEFR theo thời gian) — xấp xỉ, ghi rõ khi đưa vào báo cáo.
- Tham số tốt hơn thì đổi qua biến môi trường (`ADAPTIVE_ELO_*`, `ADAPTIVE_KALMAN_*`, `ADAPTIVE_REVIEW_*`, `ADAPTIVE_RECOMMENDATION_*`), không sửa code.

## 9. Tài liệu tham khảo

- Ye, J. et al. *FSRS – Free Spaced Repetition Scheduler*. Wiki "The Algorithm" (FSRS-4.5, FSRS-5, FSRS-6) và `py-fsrs`, `fsrs-rs` (open-spaced-repetition, MIT).
- Elo, A. (1978). *The Rating of Chessplayers, Past and Present*.
- Pelánek, R. (2016). Applications of the Elo rating system in adaptive educational systems. *Computers & Education*, 98.
- Kalman, R. E. (1960). A new approach to linear filtering and prediction problems. *Journal of Basic Engineering*, 82.
- Cepeda, N. J. et al. (2006). Distributed practice in verbal recall tasks. *Psychological Bulletin*, 132(3).
- Anki manual: thẻ "mature" là thẻ có khoảng ôn ≥ 21 ngày.
