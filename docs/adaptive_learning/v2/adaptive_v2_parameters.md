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
| `adaptive.learner.placement-confidence` | 0,3 | C | Độ tin cậy sau bài xếp lớp (giữ từ cấu hình cũ) |
| `adaptive.learner.final-test-confidence` | 0,8 | C | Độ tin cậy sau bài cuối khóa (giữ từ cấu hình cũ) |
| Mastery từ vựng | trung bình R × 100 | A | Suy trực tiếp từ FSRS; độ tin cậy = số từ / (số từ + 20) |

---

## 6. Kiểm chứng bằng dữ liệu (API quản trị, `ADMIN`)

| API | Kiểm tra | Cách làm |
|---|---|---|
| `GET /api/v1/admin/adaptive/model-evaluation?from&to` | Elo, Kalman (nhóm C ở mục 3, 4) | Chạy lại lịch sử theo thời gian: 80% cũ để cập nhật, 20% mới nhất để kiểm tra; trước mỗi câu trả lời hoặc điểm ở phần kiểm tra, lấy dự đoán của mô hình rồi so với thực tế |
| `GET /api/v1/admin/adaptive/review-calibration?from&to` | Ngưỡng chấm mức (mục 2), độ khớp của FSRS | Tỉ lệ nhớ ở lần ôn kế tiếp theo mức `HARD`/`GOOD`/`EASY`; độ nhớ FSRS dự đoán so với tỉ lệ nhớ thật theo từng khoảng |

| Mô hình | Thước đo | Mốc so sánh | Lưới tìm tham số |
|---|---|---|---|
| Elo | Log-loss (chọn theo cái này), RMSE, AUC, độ chính xác | Tỉ lệ đúng của câu hỏi; tỉ lệ đúng của học viên (làm trơn về tỉ lệ chung, trọng số 2 câu) | α học viên ∈ {87, 120, 150, 174, 200, 250} × β ∈ {0; 0,02; 0,05; 0,1}; α câu hỏi giữ tỉ lệ α câu hỏi / α học viên đang cấu hình |
| Kalman | MAE, RMSE (chọn theo RMSE), theo điểm 0–100 | Trung bình trượt cũ (α = 0,2); điểm lần trước | q ∈ {0; 0,25; 0,5; 1; 2; 4; 8} |
| Kalman – sai số đo r | Ước lượng = ½ trung bình bình phương chênh lệch giữa hai điểm liên tiếp **cùng ngày** của một học viên | So với `pronunciation-noise` / `speaking-noise` đang cấu hình | |
| Mức chấm ôn từ | Tỉ lệ nhớ lần sau: `HARD` 75–85%, `GOOD` 85–95%, `EASY` ≥ 95% | | `HARD` > 90% → đề xuất `slow-factor` + 0,5; `EASY` < 90% → `fast-factor` − 0,1 |

- Dưới 30 câu (hoặc điểm, lượt ôn) ở phần kiểm tra thì trả `NOT_ENOUGH_DATA`: vẫn có số nhưng chưa dùng để chọn tham số.
- Mỗi lần đọc tối đa 200.000 dòng mới nhất. Elo lấy năng lực khởi đầu theo CEFR **hiện tại** của học viên (không lưu CEFR theo thời gian) — xấp xỉ, ghi rõ khi đưa vào báo cáo.
- Tham số tốt hơn thì đổi qua biến môi trường (`ADAPTIVE_ELO_*`, `ADAPTIVE_KALMAN_*`, `ADAPTIVE_REVIEW_*`), không sửa code.

## 7. Tài liệu tham khảo

- Ye, J. et al. *FSRS – Free Spaced Repetition Scheduler*. Wiki "The Algorithm" (FSRS-4.5, FSRS-5, FSRS-6) và `py-fsrs`, `fsrs-rs` (open-spaced-repetition, MIT).
- Elo, A. (1978). *The Rating of Chessplayers, Past and Present*.
- Pelánek, R. (2016). Applications of the Elo rating system in adaptive educational systems. *Computers & Education*, 98.
- Kalman, R. E. (1960). A new approach to linear filtering and prediction problems. *Journal of Basic Engineering*, 82.
- Cepeda, N. J. et al. (2006). Distributed practice in verbal recall tasks. *Psychological Bulletin*, 132(3).
- Anki manual: thẻ "mature" là thẻ có khoảng ôn ≥ 21 ngày.
