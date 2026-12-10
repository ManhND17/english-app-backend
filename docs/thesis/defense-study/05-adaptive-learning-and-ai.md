# Học thích nghi và trí tuệ nhân tạo

## MUST KNOW — phân biệt ba loại giá trị

**Năng lực ước lượng** không phải tỷ lệ câu đúng. **Độ tin cậy nội bộ** không phải xác suất mô hình đúng trong mọi tình huống. **Trạng thái nghiệp vụ** như MASTERED không phải chứng chỉ năng lực. Các tham số dưới đây là mặc định trong mã, có thể bị cấu hình ghi đè. Ví dụ tính tay dùng đầu vào giả định, không phải kết quả đo người học.

## 1. MUST KNOW — Bayesian CAT, IRT 1PL, EAP và MEPV

### Bài toán, đầu vào và đầu ra

CAT chọn câu tiếp theo dựa trên câu đã trả lời để giảm bất định về năng lực. Đầu vào gồm ngân hàng câu hỏi, độ khó, lịch sử đúng/sai và prior. Đầu ra gồm posterior, EAP, độ lệch chuẩn, khối lượng sát biên và câu tiếp theo.

[BayesCat · dòng 46](../../../src/main/java/com/example/english_app/service/assessment/cat/BayesCat.java#L46) dùng mô hình một tham số với thang 400.

```text
p(θ,b) = 1 / [1 + 10^((b − θ)/400)]
w′j = wj × p(θj,b)^y × [1 − p(θj,b)]^(1−y)
wj ← w′j / Σw′j
EAP = Σwjθj
V = Σwj(θj − EAP)²
```

Mặc định prior Gaussian với trung bình 950, SD 300, rời rạc trên [300, 2060] bước 8. Mô hình 1PL không ước lượng riêng hệ số phân biệt và tham số đoán mò. Nguồn [AdaptiveAssessmentProperties · dòng 35](../../../src/main/java/com/example/english_app/config/AdaptiveAssessmentProperties.java#L35).

### Chọn câu

Với mỗi candidate b, tính q là xác suất trả lời đúng tích phân trên posterior. Cập nhật thử cho hai nhánh y=1 và y=0, rồi tối thiểu hóa

```text
J(b) = q × V(posterior khi đúng) + (1 − q) × V(posterior khi sai)
```

Đây là MEPV, giảm phương sai hậu nghiệm kỳ vọng. Cách gọi MEP chỉ nên dùng khi giải thích rõ tiêu chuẩn đang dùng. Code làm tròn J đến 10⁻⁶ trước khi phá hòa theo khoảng cách và ID. Không nhầm EPSILON 10⁻⁹ dùng cho số học với mức làm tròn khi chọn câu. Nguồn [BayesCat · dòng 85](../../../src/main/java/com/example/english_app/service/assessment/cat/BayesCat.java#L85), [BayesCat · dòng 104](../../../src/main/java/com/example/english_app/service/assessment/cat/BayesCat.java#L104).

### Ví dụ từng bước

Dùng lưới rút gọn θ = (800, 1000, 1200) với trọng số tương ứng 25%, 50%, 25% để dễ tính. Ứng dụng dùng lưới đầy đủ đã mô tả ở trên.

1. EAP trước trả lời là 1000 và phương sai 20.000.
2. Câu b=1000 có p tại ba điểm xấp xỉ lần lượt 24,03%, 50% và 75,97%, q=0,5.
3. Nếu đúng, posterior xấp xỉ 12,01%, 50% và 37,99% tại ba điểm.
4. EAP mới 1051,95, phương sai 17.301,26. Nếu sai, EAP 948,05 với cùng phương sai.
5. J(1000)=17.301,26. Với b=1400, J≈18.905,76. Thuật toán chọn b=1000 giữa hai candidate.

### CEFR và sử dụng kết quả

CatScoreCalculator áp dụng Bayesian cho vocabulary, grammar, reading, listening. Pronunciation dùng điểm từ đánh giá phát âm và đường phân loại tương ứng, không dùng likelihood đúng/sai như bốn kỹ năng trên. Phiên giữ model version để không đổi thuật toán giữa chừng.

CEFR giữa phiên dựa EAP band. Cuối phiên dùng band có tổng posterior lớn nhất, với giới hạn không quá một bậc trên câu khó nhất đã gặp/trả lời. Không đổi thành “câu khó nhất trả lời đúng”. `scalePosition` là vị trí trên thang nội bộ, không phải accuracy. PlacementResultFactory sắp xếp các bậc của kỹ năng có kết quả và lấy phần tử giữa. Ví dụ A1, A2, A2, B1, B2 cho CEFR tổng A2. [calculateFinalCefrMedian · dòng 91](../../../src/main/java/com/example/english_app/service/onboarding/PlacementResultFactory.java#L91). Nguồn [CatScoreCalculator · dòng 25](../../../src/main/java/com/example/english_app/service/assessment/CatScoreCalculator.java#L25).

Ưu điểm là có bất định và không chỉ phản ứng câu gần nhất như Staircase. Hạn chế là ít câu, ngân hàng nhỏ, prior và độ khó chưa hiệu chuẩn thực địa có thể chi phối kết quả. Khi dữ liệu ít, prior mạnh. Khi nhiều nhiễu/đoán mò, 1PL sai mô hình và interval có thể thiếu coverage. Phương án thay thế gồm Staircase, 2PL/3PL, posterior hoặc item calibration phong phú hơn, nhưng cần dữ liệu tương ứng.

Đánh giá hiện có gồm bốn kịch bản mô phỏng, nhiều seed và N40/N120. Bayesian giảm RMSE rõ trong kịch bản 1PL, giảm ít và biến thiên lớn hơn ở nhiễu kết hợp. Xem [Báo cáo 01-cat.md](../experiments/01-cat.md).

## 2. MUST KNOW — Elo

Elo cập nhật năng lực người học và độ khó câu theo sai số dự đoán đúng/sai. Đầu vào là θ, b, số quan sát của mỗi phía và y∈{0,1}. Đầu ra là hai rating mới và p trước cập nhật.

```text
p = 1 / [1 + 10^((b − θ)/400)]
Ks = αs / (1 + βs ns)
Ki = αi / (1 + βi ni)
θ′ = θ + Ks(y − p)
b′ = b − Ki(y − p)
```

Mặc định αs=174, αi=87, βs=βi=0,05. Các anchor A1–C2 là [800,950,1100,1250,1400,1550]. Nguồn [Elo · dòng 22](../../../src/main/java/com/example/english_app/service/adaptive/model/Elo.java#L22), [AdaptiveEloProperties · dòng 26](../../../src/main/java/com/example/english_app/config/AdaptiveEloProperties.java#L26).

**Ví dụ** θ=b=1100, ns=ni=10, y=1. p=0,5, Ks=116, Ki=58. Sau trả lời θ′=1158 và b′=1071. Nếu sai thì θ′=1042, b′=1129. Dự đoán phải được ghi trước cập nhật để đánh giá không nhìn đáp án.

SkillMasteryModels dùng kết quả từng câu, lưu knowledge_states theo SKILL hoặc GRAMMAR_POINT và item_difficulties. Mastery phần trăm được ánh xạ bằng 100×Elo.expected(ability, anchor CEFR), không phải số câu đúng chia tổng câu. Confidence n/(n+20) là heuristic. Khi n tăng, bước cập nhật nhỏ hơn. Điều này ổn định nhưng có thể thích nghi chậm khi năng lực thay đổi nhanh.

Ưu điểm là online, dễ giải thích, ít tài nguyên. Hạn chế là rating phụ thuộc chuỗi dữ liệu, thang đo và K. Không chứng minh xác suất đúng đã được hiệu chuẩn chỉ bằng AUC tốt. Baseline thực nghiệm là trung bình trơn theo learner/item trên cùng lịch sử, tách warm-up và phần đánh giá. Elo có log loss tốt hơn hai baseline trong dữ liệu tổng hợp. Xem [SkillMasteryModels · dòng 41](../../../src/main/java/com/example/english_app/service/adaptive/learner/SkillMasteryModels.java#L41), [Báo cáo 02-elo-kalman.md](../experiments/02-elo-kalman.md).

## 3. MUST KNOW — Kalman một chiều

Kalman lọc điểm liên tục có nhiễu, dùng cho pronunciation và speaking. Trạng thái là mean μ và variance P, quan sát là điểm z.

```text
P⁻ = P + Q × max(Δngày,0)
K = P⁻ / (P⁻ + R)
μ′ = clip(μ + K(z − μ), 0, 100)
P′ = (1 − K)P⁻
```

Mặc định P khởi tạo 400, Q=1/ngày, R phát âm=100, R speaking=144. R là phương sai, không phải độ lệch chuẩn. Dẫn chứng [Kalman · dòng 16](../../../src/main/java/com/example/english_app/service/adaptive/model/Kalman.java#L16), [AdaptiveKalmanProperties · dòng 21](../../../src/main/java/com/example/english_app/config/AdaptiveKalmanProperties.java#L21).

**Ví dụ** μ=60, P=400, qua một ngày, z=80, R=100. P⁻=401, K≈0,8004, μ′≈76,008, P′≈80,040. Quan sát nhiễu lớn hơn làm K nhỏ hơn. Thực tế đường khởi tạo trong SkillMasteryModels còn xử lý trường hợp chưa có mastery, nên ví dụ này giả định trạng thái đã tồn tại.

Khi nghỉ lâu, variance tăng chứ mean không tự giảm trong bước predict. Vì vậy không mô tả Kalman hiện tại như mô hình quên làm điểm giảm mỗi ngày. Khi dữ liệu thay đổi, Q ảnh hưởng độ nhạy. Confidence dẫn xuất từ variance là chỉ báo nội bộ.

So với lấy điểm cuối, Kalman ổn định hơn trong mô phỏng. So với EWMA được tuning công bằng, kết quả gần tương đương và có kỹ năng EWMA tốt hơn. Không khẳng định Kalman luôn thắng. Xem [Báo cáo 02-elo-kalman.md](../experiments/02-elo-kalman.md).

## 4. MUST KNOW — FSRS và điều kiện thành thạo một từ

### Mô hình trí nhớ

Mỗi từ lưu stability S, difficulty D, trạng thái FSRS, thời điểm ôn và bằng chứng. Grade 1=AGAIN, 2=HARD, 3=FAIR/GOOD, 4=EASY trong ánh xạ nghiệp vụ.

```text
F = 19/81, decay = −0,5
R(t) = (1 + F × t/S)^decay
I = round[(S/F) × (r^(1/decay) − 1)]
I được chặn trong [1, maximumIntervalDays]
```

r mặc định 0,9 và maximumIntervalDays=3650. Khi t=S, R=0,9. Nguồn [Fsrs · dòng 69](../../../src/main/java/com/example/english_app/service/adaptive/model/Fsrs.java#L69), [Fsrs · dòng 74](../../../src/main/java/com/example/english_app/service/adaptive/model/Fsrs.java#L74), [AdaptiveFsrsProperties · dòng 25](../../../src/main/java/com/example/english_app/config/AdaptiveFsrsProperties.java#L25).

FSRS-5 dùng 19 trọng số. Đây là mô hình có bộ tham số, không phải hardcode “mỗi tuần ôn một lần”.

```text
S ban đầu = max(w[grade−1], 0,001)
D ban đầu = clip(w4 − exp(w5(grade−1)) + 1, 1, 10)
ΔD = −w6(grade−3)
D* = D + ΔD(10−D)/9
D′ = clip(w7 × Dbanđầu(4) + (1−w7)D*, 1, 10)

Nếu t ≥ 1 ngày và nhớ đúng
S′ = S[1 + exp(w8)(11−D)S^(−w9)
          × (exp((1−R)w10)−1) × hardPenalty × easyBonus]

Nếu t ≥ 1 ngày và quên
S′ = min[w11 D^(−w12)((S+1)^w13−1)exp((1−R)w14),
         S/exp(w17w18)]

Nếu t < 1 ngày
S′ = S × exp[w17(grade−3+w18)]
```

hardPenalty=w15 khi HARD, easyBonus=w16 khi EASY, còn lại bằng 1. Kết quả stability được chặn tối thiểu 0,001. Toàn bộ trọng số chính xác ở [AdaptiveFsrsProperties · dòng 32](../../../src/main/java/com/example/english_app/config/AdaptiveFsrsProperties.java#L32), không thay bằng trọng số đã tuning trong thí nghiệm nếu cấu hình ứng dụng chưa đổi.

**Ví dụ** thẻ mới grade GOOD có S=3,173 theo trọng số mặc định, interval khoảng 3 ngày ở r=0,9. Với thẻ S=21, sau 7 ngày recall≈0,9631, sau 21 ngày recall=0,9. S là thời gian gắn ngưỡng recall, không phải số ngày người học đã học.

### Logic nghiệp vụ thành thạo

| Điều kiện, xét theo thứ tự | Trạng thái |
|---|---|
| S < 3 | LEARNING |
| S < 21 hoặc typedCorrect < 2 | REVIEWING |
| Đã vượt hai điều kiện trên, S ≥ 90 và usageCorrect ≥ 2 | PROFICIENT |
| Các trường hợp còn lại | MASTERED |

Nguồn [WordMemory · dòng 56](../../../src/main/java/com/example/english_app/service/adaptive/model/WordMemory.java#L56), [AdaptiveReviewProperties · dòng 52](../../../src/main/java/com/example/english_app/config/AdaptiveReviewProperties.java#L52).

Muốn từ thành **PROFICIENT — Thành thạo**, người học cần độ ổn định ít nhất 90 ngày, ít nhất hai bằng chứng tự gõ hợp lệ và ít nhất hai bằng chứng sử dụng. Hai lần tăng typedCorrect phải cách ít nhất 7 ngày. Usage tăng tối đa một lần mỗi ngày. Trả lời kiểu production đúng nhưng đã được cung cấp hoặc dùng hint không được tính như bằng chứng tự gõ độc lập trong đường review. Flashcard không tự tạo bằng chứng sử dụng ngữ cảnh.

Ví dụ S=95, typed=2, usage=1 vẫn MASTERED. Khi có thêm một bằng chứng usage vào ngày khác và lần review vẫn giữ S≥90 thì chuyển PROFICIENT. Nếu quên làm S giảm, trạng thái có thể hạ xuống. Không có quy tắc cố định “học đúng X lần là thành thạo”. Nguồn [WordMemory · dòng 54](../../../src/main/java/com/example/english_app/service/adaptive/model/WordMemory.java#L54), [VocabularyReviewService · dòng 363](../../../src/main/java/com/example/english_app/service/vocabulary/review/VocabularyReviewService.java#L363).

**Ví dụ thao tác của học viên.** Với dạng CLOZE_TYPE, tự gõ đúng từ vào câu và không nhận gợi ý có thể cung cấp cả bằng chứng gõ lẫn bằng chứng dùng từ. TYPE_FROM_MEANING hoặc DICTATION đúng không gợi ý cung cấp bằng chứng gõ. Trong minigame, hoàn thành vòng có câu FILL_CONTEXT đúng cũng chuyển cả hai tín hiệu cho WordMemory. Người học làm lại cùng ngày vẫn chịu giới hạn đếm. Cần ôn ở các thời điểm khác và duy trì stability đủ cao. [VocabularyExerciseType · dòng 15](../../../src/main/java/com/example/english_app/entity/enums/VocabularyExerciseType.java#L15), [finishWord · dòng 363](../../../src/main/java/com/example/english_app/service/vocabulary/review/VocabularyReviewService.java#L363), [Đánh giá vòng từ vựng · dòng 201](../../../src/main/java/com/example/english_app/service/gamification/MinigameRoundService.java#L201), [countEvidence · dòng 91](../../../src/main/java/com/example/english_app/service/adaptive/model/WordMemory.java#L91).

Mô hình giúp ưu tiên từ cần ôn và tổng hợp recall kỹ năng vocabulary. Nhưng tham số chưa được hiệu chuẩn trên lịch sử thật của nhóm người học mục tiêu. Thực nghiệm cho thấy giảm số lượt ôn đi kèm recall cuối kỳ thấp hơn Fixed7, không chứng minh tốt hơn toàn diện. **Fixed7** và **Fixed12** là lịch ôn đều cách 7 hoặc 12 ngày, không phải số câu hay số lần học. Xem [Báo cáo 03-fsrs.md](../experiments/03-fsrs.md).

## 5. MUST KNOW — Roadmap

RoadmapGenerationService là thuật toán quy tắc tạo tuần từ CEFR, goal, focus, chủ đề và nội dung hiện có. Dùng snapshot nội dung để phiên bản lộ trình có thể truy vết. Có đường lọc bài đã làm trong ngữ cảnh tạo tiếp và fallback khi thiếu nội dung. Speaking, IPA và các module kỹ năng được chọn theo điều kiện cụ thể, không phải mọi học viên đều được gán mọi module.

**Ví dụ có thể truy vết.** Giữ cùng B1 và cùng thư viện khả dụng. Hồ sơ thứ nhất chọn mục tiêu COMMUNICATION nên includeSpeaking=true. Hồ sơ thứ hai chọn mục tiêu khác và danh sách focus không chứa SPEAKING nên cờ này bằng false. Service chỉ có thể gắn nội dung nói khi tìm được nội dung phù hợp. Ba ngân sách 5, 10 và 20 phút của phép thử kế hoạch ngày được xử lý riêng ở bộ gợi ý ngày. [Điều kiện includeSpeaking · dòng 95](../../../src/main/java/com/example/english_app/service/onboarding/RoadmapGenerationService.java#L95).

Dẫn chứng [RoadmapGenerationService · dòng 35](../../../src/main/java/com/example/english_app/service/onboarding/RoadmapGenerationService.java#L35), [RoadmapJobService · dòng 147](../../../src/main/java/com/example/english_app/service/onboarding/RoadmapJobService.java#L147). Lợi ích là nội dung thật và tái lập. Giới hạn là độ phong phú thư viện, quy tắc thủ công và mức thích nghi ở các mốc sinh phiên bản. Thay thế bằng tối ưu hoặc planner học từ dữ liệu là đề xuất. Đánh giá 240 roadmap ghép cặp chứng minh thay đổi ưu tiên module trong fixture, không chứng minh tăng thành tích học tập. Xem [Báo cáo 04-roadmap-recommendation.md](../experiments/04-roadmap-recommendation.md).

## 6. MUST KNOW — RecommendationScorer và phân bổ thời gian

Đầu vào là candidate có target, navigation, số phút, need, predictedCorrect, goal, roadmap và thời gian. Đầu ra là danh sách mục ưu tiên.

```text
fit = exp[−(p−0,85)²/(2×0,15²)]
spacing = min(1, max(0, giờ từ lần luyện)/24)
urgency = clip(1−giờ đến hạn/72, 0, 1)
priority = 1 + wg×goal + wr×roadmap + wd×urgency
value = clip(need,0,1) × fit × effect × spacing × priority
density = value/max(1,phút)
diversifiedDensity = density × 0,7^(số mục cùng kỹ năng đã chọn)
```

Nếu thiếu predictedCorrect hoặc thời gian luyện, mã dùng giá trị fit/spacing mặc định 1. effect thiếu cấu hình cũng bằng 1. Mặc định wg=wr=wd=1. Đây là điểm ưu tiên thiết kế, không phải “learning gain” được mô hình nhân quả dự đoán. Nguồn [RecommendationScorer · dòng 117](../../../src/main/java/com/example/english_app/service/adaptive/recommendation/RecommendationScorer.java#L117), [AdaptiveRecommendationProperties · dòng 63](../../../src/main/java/com/example/english_app/config/AdaptiveRecommendationProperties.java#L63).

**Ví dụ** A có need=0,8, p=0,85, effect=1, spacing=1, goal=1, roadmap=0, chưa gấp hạn, 10 phút. value=1,6, density=0,16. B giống A nhưng need=0,5 và 5 phút thì density=0,20. B đứng trước theo density. Sau khi đã chọn một mục cùng kỹ năng, score bổ sung bị nhân 0,7, giúp đa dạng hóa.

Thuật toán khử trùng, lấy P0/P1 trước, sau đó chọn mục thường theo density, cân nhắc kỹ năng thứ hai, giới hạn loại/kỹ năng và phút còn lại. P0/P1 không bị chặn bởi budget như mục thường. Do đó kế hoạch có thể vượt ngân sách. Không bảo đảm luôn có hai kỹ năng nếu thiếu candidate hoặc thời gian. Đây là greedy heuristic, không phải nghiệm knapsack tối ưu.

TodayPlanService lấy số phút yêu cầu, rồi mới xét khảo sát và mặc định 15 nếu thiếu. Giá trị ngoài 5–120 phút bị từ chối. Service dùng freshness và version để quyết định tính lại. Thực nghiệm 576 hồ sơ chọn kỹ năng yếu đầu tiên 100% so với 25% neutral trong fixture không có mục khẩn, một kiểm chứng hành vi hữu ích nhưng phạm vi hẹp.

## 7. SHOULD KNOW — AHP

AHP tính trọng số NEED, GOAL, ROADMAP, DEADLINE từ ma trận so sánh cặp dương, đối ứng và trong miền giá trị được chấp nhận. Nhiều người đánh giá được gộp bằng trung bình nhân từng ô. Power iteration tìm eigenvector chính.

```text
Aij = 1/Aji
Aw ≈ λmax w, Σwi=1
CI = (λmax−n)/(n−1)
CR = CI/RI
Với n=4, RI=0,90 và nhất quán khi CR<0,10
```

**Ví dụ** w=(0,4;0,3;0,2;0,1), đặt Aij=wi/wj. Hàng đầu là (1;4/3;2;4), λmax=4, CI=CR=0. API đề xuất goal=0,75, roadmap=0,50, deadline=0,25 tính tương đối với NEED. API không tự lưu thành cấu hình vận hành. Nguồn [Ahp · dòng 11](../../../src/main/java/com/example/english_app/service/adaptive/evaluation/Ahp.java#L11), [AdaptiveEvaluationService · dòng 227](../../../src/main/java/com/example/english_app/service/adaptive/evaluation/AdaptiveEvaluationService.java#L227).

CR thấp chỉ cho thấy các phán đoán nội bộ ít mâu thuẫn, không chứng minh trọng số tối ưu cho học tập. Khi thiếu đánh giá chuyên gia, ma trận tổng hợp trong thí nghiệm không được gọi là hội đồng chuyên gia thật. Xem [Báo cáo 05-ahp.md](../experiments/05-ahp.md).

## 8. MUST KNOW — Hybrid RAG và tutor

Pipeline thực tế gồm kiểm tra quyền/quota, chuẩn hóa truy vấn và lịch sử hỏi nối tiếp, embedding, retrieval có ACL, trộn semantic/keyword, điều chỉnh CEFR và quan hệ tri thức theo tùy chọn, dựng prompt, gọi model, kiểm tra đầu ra, lưu và truyền câu trả lời.

```text
cosine(u,v) = (u·v)/(||u|| ||v||)
RRF(d) = Σnhánh 1/(60 + ranknhánh(d))
```

**Ví dụ** tài liệu ở rank2 semantic và rank5 keyword có RRF=1/62+1/65≈0,03151. Tài liệu chỉ có rank1 semantic được khoảng 0,01639. Trộn thứ hạng có thể ưu tiên nguồn được hai nhánh cùng tìm thấy. Không giả định điểm RRF là xác suất đúng.

Nguồn [KbChunkStore · dòng 29](../../../src/main/java/com/example/english_app/repository/tutor/KbChunkStore.java#L29), [KnowledgeRetriever · dòng 22](../../../src/main/java/com/example/english_app/service/tutor/KnowledgeRetriever.java#L22), [TutorOrchestrator · dòng 43](../../../src/main/java/com/example/english_app/service/tutor/TutorOrchestrator.java#L43). Truy xuất phải đúng nguồn/quyền và embeddingModelId. Cùng số chiều không đủ để trộn embedding từ mô hình khác.

Cấu hình mặc định khai báo OpenAI `gpt-4.1-mini`, `text-embedding-3-small` hoặc Gemini `gemini-3.5-flash`, `gemini-embedding-001`, dimension 768. Đây là chuỗi cấu hình trong kho, không phải chứng cứ provider thực tế đã phục vụ request hay tên model luôn khả dụng. Feature tutor mặc định tắt trong lớp properties, môi trường có thể bật. Nguồn [TutorProperties · dòng 21](../../../src/main/java/com/example/english_app/config/TutorProperties.java#L21).

Verifier kiểm tra source index, cấu trúc và action hợp lệ, không chứng minh entailment. Keyword fallback giúp retrieval khi embedding lỗi, không thay thế LLM khi provider trả lời hỏng. RAG giảm thiếu căn cứ bằng đưa nguồn vào ngữ cảnh, không loại mọi hallucination hay prompt injection. Ablation M1–M6 và manual sheet nằm tại [Báo cáo 06-rag.md](../experiments/06-rag.md).

## 9. SHOULD KNOW — speaking, pronunciation và đánh giá AI

SpeakingTranscriber kết hợp Azure STT và Gemini fallback theo cấu hình/định dạng. SpeakingAiClient xử lý hội thoại, mục tiêu và đánh giá JSON. AudioMetricsService tính các đặc trưng như RMS, khoảng lặng và pitch. TTS tạo giọng trả lời. PronunciationService xử lý bài phát âm đầu vào với claim và kết quả đánh giá provider.

**Ví dụ chỉ để hiểu metric** transcript tham chiếu có 20 từ, 2 thay thế, 1 xóa, 1 chèn thì WER=(2+1+1)/20=20%. Đó là lỗi nhận dạng, không phải điểm phát âm. Với pitch 100 Hz và 200 Hz, độ chênh 12×log₂(200/100)=12 bán âm, nhưng không tự suy ra ngữ điệu đúng hay sai.

Điểm speaking có thể dùng cho Kalman khi sự kiện đánh giá phiên được ghi. Với auto-grade assignment speaking, code lấy trung bình các thành phần task completion, fluency, intonation hiện có, làm tròn hai chữ số, không thay bằng điểm phát âm của một từ.

**Bài IPA có âm vị mục tiêu.** Người học đọc từ mẫu. Service lấy điểm từ và đối chiếu âm vị mục tiêu trong kết quả của provider. Nếu đối chiếu được, điểm có trọng số bằng round(0,60 × điểm âm mục tiêu + 0,40 × điểm cả từ). Khi điểm âm mục tiêu dưới 55, điểm kết hợp bị chặn tối đa 65, sau đó chặn về 0–100. Ví dụ âm mục tiêu 50 và cả từ 95 cho 68 trước khi chặn, nên lưu 65. Nếu thiếu thông tin âm vị hoặc không khớp, service dùng điểm cả từ. Đường IPA này có phép tính riêng với điểm nói hội thoại và đánh giá phát âm của placement. [computeTargetWeightedOverallScore · dòng 189](../../../src/main/java/com/example/english_app/service/ipa/IpaPronunciationServiceImpl.java#L189), [Sự kiện sau đánh giá · dòng 72](../../../src/main/java/com/example/english_app/service/ipa/IpaPronunciationStore.java#L72).

Với phân tích tín hiệu, AudioMetricsService ghi phương pháp phát hiện khoảng lặng bên trong lời nói bằng ngưỡng RMS 0,012 và đoạn im 300 ms. Nếu chưa đo được, trạng thái có thể là UNAVAILABLE. Thuộc tính này quan trọng khi so mẫu sạch với mẫu có nhiễu. [analyze · dòng 54](../../../src/main/java/com/example/english_app/service/speaking/AudioMetricsService.java#L54), [Chỉ dấu phương pháp đo · dòng 172](../../../src/main/java/com/example/english_app/service/speaking/AudioMetricsService.java#L172).

Nguồn [SpeakingTranscriber · dòng 28](../../../src/main/java/com/example/english_app/service/speaking/SpeakingTranscriber.java#L28), [SpeakingAiClient · dòng 522](../../../src/main/java/com/example/english_app/service/speaking/SpeakingAiClient.java#L522), [AudioMetricsService · dòng 22](../../../src/main/java/com/example/english_app/service/speaking/AudioMetricsService.java#L22), [AssignmentSubmissionService · dòng 133](../../../src/main/java/com/example/english_app/service/course/AssignmentSubmissionService.java#L133).

Đánh giá hiện có dùng giọng tổng hợp, Whisper nhỏ và model local, nên không đại diện accent thật hoặc Azure production. Prompt và JSON validation kiểm tra cấu trúc, chưa thay rubric người chấm. Khi provider lỗi phải thể hiện lỗi/retry, không sinh điểm 0 như một quan sát năng lực. Xem [Báo cáo 07-speaking-feedback.md](../experiments/07-speaking-feedback.md).

## ADVANCED — trả lời các phản biện trọng tâm

**Vì sao không học sâu hoặc huấn luyện riêng?** Bộ thuật toán hiện có phù hợp cập nhật online, dữ liệu ít và yêu cầu giải thích. Đây là lập luận về độ phù hợp, không phải kết quả benchmark khẳng định deep learning kém hơn. Nhóm chưa có bằng chứng đủ về dữ liệu và tài nguyên để trình bày một LLM tự huấn luyện.

**Có chỉ là gọi API AI?** Không. Nhóm triển khai trạng thái người học, chọn bài, lưu bằng chứng, quyền nội dung, retrieval, kiểm tra đầu ra và đánh giá so sánh. Tuy nhiên phần sinh ngôn ngữ vẫn dựa provider, phải nói đúng ranh giới đóng góp.

**Chứng minh cá nhân hóa thế nào?** Thực nghiệm cùng candidate và thay hồ sơ cho thấy lựa chọn đổi theo kỹ năng, goal, budget và biến động điểm. Sau đó cần nghiên cứu đối chứng người học để chứng minh lợi ích giáo dục. Kết quả giai đoạn thứ hai chưa có.

**Khi model ngoài ngừng hoạt động?** Nghiệp vụ và các mô hình số học vẫn có đường chạy độc lập. Những chức năng phụ thuộc provider có timeout, lỗi hoặc fallback cụ thể, không có cam kết toàn bộ chức năng AI tiếp tục hoạt động đầy đủ.
