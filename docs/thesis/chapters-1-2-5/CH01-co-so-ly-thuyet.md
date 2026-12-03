# Chương 1 — Cơ sở lý thuyết (bằng chứng từ triển khai)

## 1. Phạm vi và quy ước đọc

Tài liệu này mô tả các nguyên lý chỉ khi có thể truy nguyên tới mã nguồn NexLingo ở các repository Mobile, Backend và Web. Công thức dưới đây là bản chép lại các phép tính trong mã, không phải đặc tả thuật toán mới. Giá trị trong `application.yaml` hoặc lớp `@ConfigurationProperties` là giá trị mặc định/configuration-dependent, không phải bằng chứng rằng môi trường chạy thực tế đã dùng đúng giá trị đó. Không tìm thấy mã huấn luyện/fine-tuning LLM hoặc ASR riêng trong phạm vi đã kiểm tra. Có cập nhật learner model online và dò lưới tham số Elo/Kalman trong công cụ đánh giá; hai hoạt động này được phân biệt với huấn luyện mô hình ngôn ngữ. Các lời gọi OpenAI, Gemini và Azure là sử dụng mô hình/dịch vụ bên ngoài, không được gọi là mô hình do nhóm huấn luyện.

Những kết luận lý thuyết nên được đối chiếu với [01-evidence-index.md](01-evidence-index.md), [CH02-nen-tang-ky-thuat-cong-nghe.md](CH02-nen-tang-ky-thuat-cong-nghe.md) và các giao thức đo trong `CH05-04-thuc-nghiem-danh-gia-AI.md`. Mã nguồn được kiểm tra ở snapshot Backend `ae35c4ce89b3d952ab7fbc22ea9caec899af30ec`, Mobile `ec6cafb` và Web `ce6d99e`.

## 2. Bức tranh lý thuyết của hệ thống

NexLingo kết hợp ba nhóm cơ chế.

* **Đo lường năng lực** dùng Bayesian 1PL/EAP cho bốn kỹ năng trong bài CAT và một staircase giới hạn cho pronunciation. Kết quả được ánh xạ theo các mốc CEFR cấu hình trong mã.
* **Cập nhật học tập liên tục** gồm Elo cho câu hỏi/knowledge component, Kalman cho mastery theo kỹ năng, và FSRS cho trí nhớ từ vựng. Đây là cập nhật xác định theo tương tác, không phải mô hình dự đoán được huấn luyện trên tập dữ liệu trong repository.
* **Cá nhân hóa và AI tạo sinh** gồm sinh roadmap theo luật, xếp hạng recommendation theo utility, RAG hybrid cho Tutor, và gọi provider speech/LLM cho speaking và feedback. Mọi nhánh fallback, kiểm tra schema và giới hạn quyền truy cập được xem là một phần của hành vi lý thuyết thực tế.

## 3. Khung năng lực và đánh giá đầu vào

### 3.1. CEFR và biến đo

`CefrLevel` được dùng làm nhãn cấp độ. CAT đặt các anchor trên thang Elo 800, 950, 1100, 1250, 1400, 1550 và dùng midpoint giữa anchor để gán band. Thang hiển thị được mở rộng bằng anchor 725 và 1625 rồi clamp về `[0,100]`. Đây là quy ước triển khai của NexLingo, không phải tuyên bố rằng thang Elo là thang CEFR chuẩn.

**Bằng chứng:** E-B-101 (`service/assessment/cat/BayesCat.java`, `BayesCat`), E-B-102 (`config/AdaptiveAssessmentProperties.java`, các anchor/prior), E-B-103 (`service/assessment/CatScoreCalculator.java`, `CatScoreCalculator`).

### 3.2. Bayesian 1PL trên lưới rời rạc

**Bài toán.** Ước lượng năng lực ẩn `θ` từ chuỗi đúng/sai khi độ khó câu hỏi `b` đã biết.

**Biến và mặc định.** Prior là Gaussian trên lưới `G={300,308,...,2060}` gồm 221 điểm, trung bình `μ₀=950`, độ lệch chuẩn `σ₀=300`. Xác suất đúng của câu hỏi dùng 1PL dạng base-10:

\[
 p(\theta,b)=\frac{1}{1+10^{(b-\theta)/400}}.
\]

Với đáp án `y∈{0,1}`, posterior chưa chuẩn hóa tại điểm `θ` là

\[
 \tilde{q}(\theta)=q(\theta) p(\theta,b)^y[1-p(\theta,b)]^{1-y},
 \qquad q'(\theta)=\frac{\tilde{q}(\theta)}{\sum_{u\in G}\tilde{q}(u)}.
\]

Mã clamp `p` vào `[10^{-9},1-10^{-9}]` trước khi nhân. EAP và độ lệch chuẩn hậu nghiệm là

\[
 \hat\theta=\sum_{\theta\in G}\theta q'(\theta),\qquad
 SD=\sqrt{\sum_{\theta\in G}(\theta-\hat\theta)^2q'(\theta)}.
\]

Khi chọn câu tiếp theo, mã tính posterior dự kiến cho cả hai kết quả đúng và sai, sau đó chọn câu có variance kỳ vọng nhỏ nhất. Điểm variance được làm tròn 6 chữ số, hòa thì chọn câu có `|b-EAP|` nhỏ hơn rồi đến ID ổn định. Giới hạn số câu và pool theo mục đích nằm trong `CatSessionService` và `application.yaml`.

**Pseudocode trung thành với mã.**

```text
grid <- 300..2060, step 8, posterior <- normalized Gaussian(950, 300)
for answer in session:
  p <- clamp(1 / (1 + 10^((b - theta)/400)), 1e-9, 1-1e-9)
  posterior[theta] <- posterior[theta] * (p if answer.correct else 1-p)
  normalize(posterior)
for candidate in active pool:
  calculate posterior_if_correct and posterior_if_wrong
  J <- p_correct * Var(correct) + (1-p_correct) * Var(wrong)
choose minimum rounded(J, 6), then nearest difficulty to EAP, then ID
```

**Ví dụ minh họa tổng hợp.** Tại θ=b=950, p=0.5. Ví dụ hai điểm với posterior/EAP đã tính đầy đủ nằm ở mục 10.1. Đây là số học với dữ liệu synthetic; chạy thật dùng 221 điểm và prior trong mã.

**Phạm vi và hạn chế.** Đây là Bayesian grid 1PL với `b` cố định theo item. Code không cung cấp bằng chứng về 2PL/3PL, calibration bằng dữ liệu người dùng hay độ tương đương đo lường giữa kỹ năng. Chọn MEPV là một tiêu chí thiết kế có thể hợp lý cho giảm bất định, nhưng lý do chọn nó chưa được ghi như một kết quả so sánh. Các giá trị prior và anchor là cấu hình dự án.

### 3.3. Chấm pronunciation trong CAT

Bốn kỹ năng vocabulary, grammar, reading, listening đi qua IRT. Pronunciation đi qua Azure Speech pronunciation assessment và một staircase bounded trong `CatScoreCalculator`. Bằng chứng chỉ cho thấy provider trả về các score theo word/phoneme và mã trộn chúng theo logic hiện có. Không được suy ra thuật toán nội bộ của Azure, cũng không được gọi điểm provider là mô hình phát triển bởi nhóm.

E-B-104 (`service/assessment/CatScoreCalculator.java`, `scorePronunciation`/mapping) và E-B-105 (`service/audio/AzureAudioAnalysisService.java`, `assess`/`parseResponse`) ghi nhận giới hạn điểm, granularity IPA/phoneme và việc xử lý lỗi provider. Độ chính xác, độ đầy đủ, fluency và pronunciation score được đọc từ payload nếu có. Khi thiếu accuracy nhưng có phoneme, mã lấy trung bình phoneme. Trọng số triển khai là pronunciation `0.50`, accuracy `0.30`, completeness `0.20` ở bước tính tổng quan của Azure adapter. Đây là công thức tích hợp provider, không phải công thức đánh giá phát âm của Azure.

## 4. Mô hình người học và cập nhật thích ứng

### 4.1. Elo hai phía cho câu hỏi và knowledge component

Với năng lực học viên `θ`, độ khó item `b`, câu trả lời `y∈{0,1}`, xác suất đúng dùng cùng hàm 1PL. Residual `e=y-p` cập nhật:

\[
 K_s=\frac{\alpha_s}{1+\beta_s\max(0,n_s)},\quad
 K_i=\frac{\alpha_i}{1+\beta_i\max(0,n_i)},
\]
\[
 θ' = θ+K_s(y-p),\qquad b'=b-K_i(y-p).
\]

Mặc định `α_s=174, β_s=0.05`, `α_i=87, β_i=0.05`. Bộ đếm `n` làm giảm K ở các lượt sau. Ví dụ tổng hợp `θ=b=1100`, `n_s=n_i=0`, trả lời đúng cho `p=0.5`, nên `θ'=1187` và `b'=1056.5`. Đây là số học từ defaults, không phải quan sát người dùng.

E-B-106 (`service/adaptive/model/Elo.java`, `update`), E-B-107 (`config/AdaptiveEloProperties.java`) và E-B-108 (`service/adaptive/learner/SkillMasteryModels.java`) là nguồn cho công thức, làm tròn và cách gắn trạng thái question/skill/grammar point. Mastery phần trăm được tính bằng `100·Elo.expected(θ,anchor)`. Mastery skill/grammar point là trung bình có trọng số theo số lần trả lời KC. Confidence là `n/(n+20)`. Khi thiếu anchor, code dùng anchor level B1. Đây là learner model online xác định, không có bước huấn luyện.

### 4.2. Kalman cho mastery kỹ năng

Với mean `μ`, variance `P`, số ngày phân số `d`, quan sát `z`, nhiễu tiến trình `q` và nhiễu đo `r`:

\[
 P^- = P+q\max(0,d),\quad G=\frac{P^-}{P^-+r},\quad
 μ'=clip(μ+G(z-μ),0,100),\quad P'=(1-G)P^-.
\]

Khi mastery trống, prior được tạo với μ=z, P=400, rồi vẫn thực hiện predict/update cho quan sát hiện tại. Ví dụ pronunciation với d=0 có P′=80 và confidence=0.8 ngay lần đầu. Thời gian được đổi từ phút sang ngày. Defaults là `q=1` mỗi ngày, pronunciation `r=100`, speaking `r=144`. Confidence là `clip(1-P'/400,0,1)`. Ví dụ tổng hợp `μ=60,P=100,d=0,z=80,r=100` cho `G=0.5`, `μ'=70`, `P'=50`. E-B-109 (`service/adaptive/model/Kalman.java`) và E-B-110 (`config/AdaptiveKalmanProperties.java`, `SkillMasteryModels`) xác nhận các nhánh này.

Kalman ở đây là bộ lọc một biến được dùng để làm mượt mastery, không có bằng chứng về mô hình trạng thái đa chiều. Công cụ đánh giá có ước lượng nhiễu và dò Q từ lịch sử (E-B-302, E-B-305), nhưng chưa có kết quả hoặc bằng chứng tự áp tham số vào runtime. `z` phải được truy nguyên từ điểm kỹ năng thực tế trước khi diễn giải educational effectiveness.

### 4.3. FSRS cho trí nhớ từ vựng

FSRS triển khai recall probability với `F=19/81`, decay `-1/2`:

\[
 R(t,S)=\left(1+F\frac{\max(t,0)}{S}\right)^{-1/2},
\]

trong đó `t` là số ngày kể từ review và `S` là stability. Khi cần tính interval mục tiêu retention `r`:

\[
 I=\min(I_{max},\max(1,round(\frac{S}{F}(r^{-2}-1))))
\]

với mặc định `r=0.9`, `Imax=3650`. Thẻ mới dùng grade `g∈{1,2,3,4}`, `S₀=max(0.001,w[g-1])`, `D₀=clip(w_4-exp(w_5(g-1))+1,1,10)`. Các nhánh `D'` và `S'` dùng 19 weights trong `AdaptiveFsrsProperties`, gồm nhánh t<1, nhánh lapse và hard/easy multiplier. Mã clip stability không thấp hơn `0.001`, làm tròn state lưu xuống hai chữ số.

`WordMemory` bổ sung quy tắc trạng thái ứng dụng: learning 3 ngày, mastered 21 ngày, proficient 90 ngày. Từ được xem xét thêm khi có ít nhất hai lần typed-correct cách nhau 7 ngày và ít nhất hai lần dùng ở các ngày khác nhau. Grading chấp nhận lexical correct, one-edit typo nếu độ dài từ ít nhất 4, hint/slower là HARD, và typed nhanh hơn median cá nhân sau ít nhất 10 attempts là EASY.

E-B-111 (`service/adaptive/model/Fsrs.java`), E-B-112 (`config/AdaptiveFsrsProperties.java`), E-B-113 (`service/adaptive/model/WordMemory.java`), E-B-114 (`service/vocabulary/review/VocabularyReviewGrading.java`) và E-B-115 (`config/AdaptiveReviewProperties.java`) là nguồn. Ví dụ tổng hợp GOOD trên thẻ mới trong test số học của cấu hình cho stability khoảng `3.173`, interval khoảng 3 ngày. Tại `t=S`, công thức recall cho `R=0.9`. Vector và các nhánh được chép đầy đủ ở mục 10.2; con số minh họa không phải kết quả đo.

FSRS là spaced-repetition state update có quy tắc, không phải bằng chứng nhóm đã huấn luyện các weights. Chưa có dữ liệu retention thực tế để kết luận lịch ôn làm tăng kết quả học.

## 5. Roadmap, recommendation và phân tích kết quả

### 5.1. Sinh roadmap theo luật

`RoadmapGenerationService` lọc topic theo level và survey focus, fallback lần lượt về level rồi toàn bộ. Mặc định tối đa 12 topic, mỗi topic không rỗng nhận một tuần. Survey focus chọn thêm vocabulary/speaking, reading theo EXAM/WORK/GENERAL, listening theo COMMUNICATION/EXAM/TRAVEL/WORK/GENERAL, grammar cho A1–B1/EXAM/focus, IPA cho A1/A2/COMMUNICATION/focus. Exercise được ưu tiên chưa từng attempt rồi fallback item đã dùng. IPA group gán vào tuần nhỏ hơn giữa chỉ số group và tuần cuối đã tạo, rồi bỏ tuần rỗng.

`RoadmapRecommender` so baseline với level cuối. Thiếu baseline hoặc tăng level là `LEVEL_UP` và nhắm level kế tiếp, cùng level là `HOLD`, thấp hơn là `REVIEW`, cap C2. Weaknesses được chèn trước survey focus theo thứ tự khử trùng lặp. Đây là deterministic rule engine. E-B-116 (`service/onboarding/RoadmapGenerationService.java`) và E-B-117 (`service/assessment/RoadmapRecommender.java`) ghi nhận thuật toán. Chưa có thử nghiệm đối chứng chứng minh roadmap cải thiện completion hoặc điểm số.

### 5.2. Utility và đa dạng hóa recommendation

Need nằm trên thang 0–1. Mastery quần thể có giá trị dự phòng 50 trên thang 0–100. Với confidence c được chặn trong [0,1], mã tính

\[
 n_p=1-\frac{m_p}{100},\qquad need=c(1-m_i/100)+(1-c)n_p,\qquad
 c=clip(confidence,0,1),\quad m_p=50\ \text{khi thiếu dữ liệu}.
\]

Các thành phần chính trong `RecommendationScorer` là:

\[
 fit=\exp\left(-\frac{(p-0.85)^2}{2(0.15)^2}\right),
\]
\[
 spacing=clip(h/24,0,1)\ (hoặc\ 1\ khi\ không\ có\ giờ),\quad
 deadline=clip(1-h/72,0,1),
\]
\[
 priority=1+w_g goal+w_r roadmap+w_d deadline,
\quad value=clip(need)\times fit\times effect\times spacing\times priority,
\quad density=value/\max(1,minutes).
\]

Candidate cùng skill đã chọn trước đó bị nhân diversity `0.7^{count}`. Candidate hard-priority non-null được đưa lên đầu trước ngân sách. Các candidate còn lại sort theo density và identity, có seed skill khác nếu đủ budget rồi greedy. Cap là 2 cho pronunciation/assignment/skill_exercise, 1 cho type khác và tối đa 2 mỗi skill. E-B-118 (`service/adaptive/recommendation/CandidateSupport.java`) và E-B-119 (`RecommendationScorer.java`), E-B-120 (`config/AdaptiveRecommendationProperties.java`) là nguồn. Ví dụ tổng hợp `need=.5, p=.85, effect=1, spacing=1, priority=1, minutes=5` cho `density=.1`.

Các trọng số goal/roadmap/deadline và hiệu lực item là cấu hình. Chưa có nhãn relevance của chuyên gia hoặc learner outcome để tính NDCG/MAP, nên không được gọi density là accuracy.

### 5.3. Strength/weakness và AHP

`StrengthWeaknessRanker` chỉ xếp các skill mà bài test đo, tối đa ba mỗi phía, không xếp speaking theo comment trong mã. Skill yếu là level sau không vượt mức tổng trừ một, strength là level sau đạt hoặc vượt overall, với tie-break score và thứ tự ổn định. E-B-121 trỏ `service/assessment/StrengthWeaknessRanker.java`.

Module `Ahp` hiện thực AHP khi có matrices so sánh cặp trên thang 1/9–9. Các judge được gộp theo geometric mean:

\[
 a_{ij}=\exp\left(\frac{1}{m}\sum_{k=1}^{m}\ln a_{ij}^{(k)}\right).
\]

Principal eigenvector được tìm bằng 200 power iterations và chuẩn hóa tổng 1. Với `λ_max`:

\[
 CI=\frac{λ_{max}-n}{n-1},\qquad CR=CI/RI_n.
\]

Kết quả chỉ consistent khi `CR<0.1`. Ma trận phải dương, đường chéo 1 và nghịch đảo trong tolerance 0.05. E-B-122 (`service/adaptive/evaluation/Ahp.java`) là mã nguồn. AdminAdaptiveController và Web ModelEvaluationPanel cung cấp đường gọi AHP, được truy nguyên tại E-B-301, E-B-307, E-W-301. API trả trọng số đề xuất và CR, chưa có kết quả chấm thực được lưu trong gói bằng chứng.

## 6. RAG và trợ giảng AI

### 6.1. Chunking, embedding và hybrid retrieval

`DocumentChunker` tách page text theo page/paragraph boundary, tối đa mặc định 2.800 ký tự và overlap 400 ký tự. Chunk nhớ page range để citation. `EmbeddingClient` hỗ trợ OpenAI-compatible API/Azure OpenAI hoặc Gemini. Mặc định config cho provider là OpenAI, dimension 768, document batch 20, query retry 2, document retry 6. OpenAI request gửi deployment/model cấu hình, Gemini dùng task type `RETRIEVAL_DOCUMENT` cho chunk và `RETRIEVAL_QUERY` cho câu hỏi. E-B-123 (`service/tutor/DocumentChunker.java`), E-B-124 (`service/tutor/EmbeddingClient.java`), E-B-125 (`config/TutorProperties.java`). Các model name là defaults/config keys, chưa phải model runtime đã quan sát.

`KbChunkStore` thực hiện semantic search bằng khoảng cách pgvector `<=>` và keyword search bằng PostgreSQL `ts_rank` với `to_tsquery('simple', tutor_unaccent(...))`. Hai rank được hợp nhất bằng Reciprocal Rank Fusion với `RRF_K=60`:

\[
 score(d)=\frac{1}{60+rank_{semantic}(d)}+\frac{1}{60+rank_{keyword}(d)}.
\]

Khi embedding query lỗi, `KnowledgeRetriever` bắt exception và tiếp tục keyword-only. Retriever giới hạn scope theo quyền course/document/attachment và thêm grammar relation. Chunk library của student được cộng level boost `0.005` khi CEFR của chunk phù hợp. E-B-126 (`repository/tutor/KbChunkStore.java`), E-B-127 (`service/tutor/KnowledgeRetriever.java`). Đây là RAG vì context được retrieval từ chunk/vector/keyword rồi đưa vào prompt. Chưa có đo Recall@k, nDCG, citation precision hay grounding score trong snapshot.

### 6.2. Prompt, kiểm chứng và fallback

`TutorOrchestrator` lấy learner snapshot, history và retrieved sources, tạo prompt rồi stream answer qua provider. Nếu retrieval lỗi, answer vẫn có thể chạy với danh sách nguồn rỗng và prompt nói không tìm thấy nguồn. `TutorAnswerVerifier` xóa action/citation không trỏ tới nguồn đã đưa cho model. Action chỉ mở ID/page trong sources và learner snapshot hợp lệ. Giới hạn mặc định gồm enabled false, max message 1.000 ký tự, answer timeout 60 giây, query embedding timeout 5 giây, max answer 1.200 output tokens, history 6 turns và 10 câu/phút. E-B-128 (`service/tutor/TutorOrchestrator.java`), E-B-129 (`service/tutor/TutorAnswerVerifier.java`), E-B-130 (`config/TutorProperties.java`).

Vì `enabled=false` là default, trạng thái hoạt động phải lấy từ cấu hình runtime. Không được kết luận Tutor đã phục vụ production hay model cụ thể đã được dùng nếu chưa có log/runtime artifact an toàn.

## 7. Speech, hội thoại và feedback

### 7.1. Speech-to-text và audio metrics

`SpeakingTranscriber` mặc định chọn Azure, có nhánh Gemini fallback/provider. `SpeakingAiClient` nhánh OpenAI gửi `whisper-1`, language `en`, verbose JSON và đọc duration provider. Gemini gửi audio inline, temperature 0 và yêu cầu JSON transcript. `AudioMetricsService` đếm từ ASCII và filler `um/uh/erm/er`, đo duration từ provider hoặc decode audio local, rồi tính:

\[
 WPM=60\times\frac{words}{durationSeconds}.
\]

E-B-131 (`service/speaking/SpeakingTranscriber.java`), E-B-132 (`service/speaking/SpeakingAiClient.java`), E-B-133 (`service/speaking/AudioMetricsService.java`). Không có bằng chứng mã tự nhận dạng phoneme hoặc tự huấn luyện ASR. Provider-internal model/accuracy phải được xem là external.

WPM chỉ có khi duration>0 và words>0; nếu không, fluencyStatus=INSUFFICIENT_DATA. Provider duration phải hữu hạn và dương. Decode PCM thành công sẽ ghi đè duration provider bằng số frame/sample rate. Nếu decode thất bại, giữ duration provider nếu hợp lệ; thiếu audio không được suy ra pause hoặc pitch. E-B-133, E-QA-031.

**Đặc trưng âm thanh tự tính.** measurePcm nhận audio decode được với sample rate 8–48 kHz, tối đa hai kênh, chuyển PCM signed 16-bit little-endian, tối đa 180 giây và tối thiểu 100 frame. Chuẩn hóa mẫu signed bằng 32768 rồi trung bình các kênh. Mã lấy mỗi bước \(s=\max(1,\lfloor f_s/8000\rfloor)\), sample rate hiệu dụng \(f=f_s/s\). Đây là decimation đơn giản; chưa có bằng chứng anti-alias filter riêng tại bước này.

Cửa sổ không chồng lấp dài \(L=\lfloor0.04f\rfloor\) mẫu. Với \(x_k\) đã chuẩn hóa,

\[
 RMS=\sqrt{\frac{1}{L}\sum_{k=0}^{L-1}x_k^2}.
\]

RMS<0.012 được coi là khoảng lặng. Sau khi đã nghe tiếng nói, mỗi cửa sổ im cộng 0.04 giây; khi có tiếng nói trở lại và tổng im≥0.3 giây thì tăng pauseCount và cộng pauseSeconds. Do bước 40 ms, ngưỡng thực quan sát được theo cửa sổ gần 320 ms. Im đầu/đuôi không được tính là pause nội bộ nếu không có tiếng nói ở cả hai phía. E-B-133.

Ở cửa sổ có tiếng nói, pitch dùng tự tương quan chuẩn hóa. Với lag \(\ell\),

\[
 C(\ell)=\frac{\sum_{k=0}^{L-\ell-1}x_kx_{k+\ell}}
 {\sqrt{\max(10^{-12},(\sum x_k^2)(\sum x_{k+\ell}^2))}}.
\]

Duyệt lag từ \(\lfloor f/400\rfloor\), tăng 1 đến \(\ell\le f/70\) và \(\ell<L\). Chọn correlation lớn nhất (hòa giữ lag nhỏ đã gặp), chỉ nhận khi C≥0.65 và lag>0; trả \(F_0=f/\ell\) Hz, nếu không trả 0 và không thêm contour. Cần ít nhất năm điểm contour để tính độ đổi cao độ: lấy \(n=\min(5,\lfloor N/2\rfloor)\) điểm đầu/cuối, rồi

\[
 \Delta_{\mathrm{semitone}}=12\log_2(\overline{F}_{last}/\overline{F}_{first}).
\]

Ví dụ synthetic 100 Hz → 200 Hz cho +12 semitone. Đây là chênh cao độ, không phải câu lên giọng đúng hoặc điểm phát âm. Code gắn MEASURED_UNCALIBRATED; ít contour thì INSUFFICIENT_VOICING. E-B-133.

    kiểm duration provider, đếm từ và filler
    nếu có audio: decode PCM → duration → mono/decimation
        chia cửa sổ 40 ms → RMS
        im sau tiếng nói: tích lũy thời gian
        tiếng nói trở lại: chốt pause nội bộ nếu đủ ngưỡng
        tính autocorrelation → thêm pitch hợp lệ
        đủ contour: tính chênh semitone đầu/cuối
    nếu duration và wordCount dương: tính WPM
    trả metric và status; không chuyển đặc trưng thành CEFR

INFERRED: cách này dễ truy nguyên và chạy cục bộ; nhạy với nhiễu/biên độ, codec, cửa sổ, aliasing và lỗi octave. VAD hoặc bộ ước lượng F0 đã hiệu chuẩn là hướng đối chứng, chưa xác nhận được dùng. Fixture E-QA-031 kiểm WAV tổng hợp và trường hợp thiếu audio; chưa có benchmark pause/pitch trên giọng người thật. Protocol speech tại MET-013 phải giữ các đặc trưng này tách khỏi provider score.

### 7.2. Speaking partner và kiểm tra evidence

Partner gửi 10 speaking turns gần nhất, giới hạn reply 400 tokens/config Gemini hoặc 150 tokens ở request OpenAI. Turn evaluation yêu cầu grammar errors và vocabulary suggestions có substring exact từ transcript, loại bỏ filler, spelling và pronunciation claims. Goal evaluation chỉ chấp nhận evidence là quote exact từ STUDENT turn, không chấp nhận câu AI nói. `validateGoals` kiểm tra `turn_id`, quote và transcript. E-B-134 (`service/speaking/SpeakingAiClient.java`, instruction/`evaluateTurn`/`evaluateGoals`) là bằng chứng. Điểm hoàn thành do mã tính lại: task_completion_score = round(100 × số goal đạt / tổng goal), không lấy nguyên điểm model trả về. Checklist phải đủ số goal và đúng goal_index; goal chưa đạt yêu cầu turn_id=null, evidence rỗng; tổng goal=0 bị từ chối. Ví dụ synthetic đạt 2/3 goal cho 67 điểm. Đây là LLM-assisted rubric/structured-output validation, không phải metric accuracy trên ground truth.

### 7.3. Pronunciation và TTS

Azure adapter gửi `Granularity=Phoneme`, `PhonemeAlphabet=IPA`, `NBestPhonemeCount=5`, sau đó đọc accuracy/completeness/fluency/pronunciation và chi tiết syllable/phoneme. TTS dùng Azure neural voices được định danh trong `AzureTtsService`. E-B-105 và E-B-135 (`service/audio/AzureTtsService.java`). Điểm provider cần benchmark với human annotation nếu luận văn muốn phát biểu về độ chính xác phát âm.

### 7.4. AI feedback và template xác định

`FinalFeedbackService` thử AI tối đa mặc định hai lần, validates JSON, rồi dùng `FinalFeedbackTemplate` nếu provider lỗi hoặc output invalid. Report được đánh dấu `FeedbackSource.AI` hoặc `TEMPLATE`. Logic ghi report trong transaction riêng và tránh ghi đè report READY. E-B-136 (`service/assessment/FinalFeedbackService.java`). `AiCourseReviewService` cũng có draft review AI và fallback rule-based theo average score/missing/submission, với ngưỡng 85, 70, 50 và skill rating 1–5. E-B-137 (`service/course/AiCourseReviewService.java`). Fallback xác nhận có nhánh dự phòng trong mã; độ sẵn sàng thực tế, tính đúng của feedback và hiệu quả học tập vẫn cần đo.

## 8. Phân loại AI, đo lường và khoảng trống

| Thành phần | Loại suy luận thực tế | Đầu ra có thể kiểm chứng | Metric cần có trước khi kết luận |
|---|---|---|---|
| CAT 1PL/EAP | Bayes/grid deterministic | EAP, SD, item selection | posterior consistency, calibration với ground truth |
| Elo/Kalman/FSRS | Learner-state update deterministic | mastery, confidence, next review | MAE/RMSE hoặc retention với nhãn, replay fixture |
| Roadmap/recommendation | Rule/utility ranking | week, candidate order | constraint satisfaction, ranking labels, completion |
| Tutor RAG | embedding API + vector/keyword RRF + LLM | answer/citation/action | Recall@k, citation precision, groundedness, latency |
| Speaking | ASR/LLM/Azure provider + schema validators | transcript, reply, correction, goal evidence | WER với transcript chuẩn, human rubric, goal agreement |
| Feedback/review | LLM có validator + template fallback | JSON/comment/rating | rubric agreement, invalid-output rate, fallback rate |
| AHP | pairwise matrix + power iteration | weights, CI/CR | matrix reproducibility, CR boundary cases |

Snapshot có fixture tổng hợp, bộ câu hỏi Tutor gắn rubric và split TUNING/TEST, mô phỏng CAT có seed và replay Elo/Kalman theo thời gian. Chi tiết ở E-B-302 đến E-B-319 trong CH05-04. Chưa thấy báo cáo chạy các phép đo này hoặc ground truth về tiến bộ của người học thật. Do đó tất cả kết quả hiệu quả giáo dục, accuracy, latency percentile, uptime và so sánh baseline đều mang trạng thái `TO_MEASURE`/`NOT_VERIFIED`. Có thể dùng fixture tổng hợp để kiểm tra boundary/formula, nhưng phải ghi rõ synthetic và không suy rộng sang người học thật.

## 9. Gợi ý cấu trúc trình bày Chương 1

1. CEFR, kỹ năng ngôn ngữ và bài toán placement.
2. Bayesian 1PL/EAP và lựa chọn item theo giảm phương sai.
3. Learner model online với Elo, Kalman và FSRS.
4. Luật sinh roadmap, utility ranking và diversity.
5. RAG, embedding, RRF và kiểm chứng citation/action.
6. Speech processing, pronunciation provider và LLM speaking rubric.
7. Phân biệt deterministic adaptation với external AI, fallback và giới hạn đánh giá.

Các hình nên vẽ từ mã, không vẽ thêm tính năng. Đề xuất `Hình 1.1` pipeline CAT posterior → item, `Hình 1.2` state update Elo/Kalman/FSRS, `Hình 1.3` RAG chunk → embedding/keyword → RRF → prompt → verifier, `Hình 1.4` speaking audio → STT → dialogue/evaluation → exact evidence. Mỗi hình cần gắn evidence ID và ghi rõ nhánh fallback/configuration-dependent.

## 10. Chi tiết tái lập và giới hạn thuật toán

### 10.1. CAT và nhãn cuối

Phiên BAYES_1PL_V1 dùng độ khó IRT của item nếu có, nếu thiếu dùng CEFR anchor. Câu trả lời có snapshot itemDifficulty dùng snapshot đó, dữ liệu cũ quay về question hiện tại. Mỗi kỹ năng tạo lại posterior từ câu đã lưu. Giá trị tạm trong session lấy band của EAP. Kết quả kỹ năng cuối lấy band có tổng posterior mass lớn nhất và chặn tối đa một bậc trên câu khó nhất đã gặp. Pronunciation/staircase bị chặn tại bậc khó nhất đã gặp. Session giữ modelVersion nên phiên cũ có thể tiếp tục bằng STAIRCASE. E-B-102, E-B-103, E-B-104.

\[
 position=round\left[clip\left(\frac{\hat\theta-725}{1625-725}\times100,0,100\right)\right].
\]

Phần trăm vị trí này có nghĩa khác mastery learner profile \(100P(\theta,b_{\text{level}})\). Với \(\theta=b=1100\), mastery bằng 50%, position bằng 42 sau làm tròn. E-B-103, E-B-108.

Ví dụ likelihood tổng hợp trên hai điểm 800 và 1200, prior mỗi điểm 0.5, item b=1000 cho p lần lượt 0.240253 và 0.759747. Sau một đáp án đúng, posterior là hai giá trị đó và EAP xấp xỉ 1103.899. Lưới ví dụ chỉ kiểm số học. Cấu hình mặc định dùng 221 điểm. E-B-101.

### 10.2. Toàn bộ nhánh FSRS-5

D là difficulty [1,10], S là stability theo ngày, g là grade 1–4. Chỉ số weights bắt đầu từ 0. Với trạng thái cũ

\[
 \Delta=-w_6(g-3),\quad D_d=D+\Delta(10-D)/9,\quad
 D'=clip(w_7D_0(4)+(1-w_7)D_d,1,10).
\]

Stability dùng D cũ. Với \(t<1\) ngày, mã dùng

\[
 S'=S\exp(w_{17}(g-3+w_{18})).
\]

Với \(t\ge1,g=1\), đặt \(R=R(t,S)\)

\[
 S'=\min\left[
 w_{11}D^{-w_{12}}\{(S+1)^{w_{13}}-1\}\exp((1-R)w_{14}),
 S/\exp(w_{17}w_{18})\right].
\]

Với \(t\ge1,g>1\)

\[
 S'=S\left[1+\exp(w_8)(11-D)S^{-w_9}
 \{\exp((1-R)w_{10})-1\}H_gE_g\right],
\]

trong đó \(H_2=w_{15}\), các H khác bằng 1, \(E_4=w_{16}\), các E khác bằng 1. Sau nhánh, S′ tối thiểu 0.001. Card mới hoặc thiếu lastReview dùng S0/D0 tại mục 4.3. Grade ngoài [1,4] báo lỗi. Card mới g=1 mang LEARNING, g>1 mang REVIEW. Card đã có g=1 mang RELEARNING, g>1 mang REVIEW. E-B-111, E-B-112.

    nếu card thiếu / lastReview thiếu / state NEW
        S = max(0.001, w[g-1])
        D = clip(w4 - exp(w5*(g-1)) + 1, 1, 10)
    ngược lại
        t = số phút từ lastReview tới now / 1440
        tính D' từ D cũ
        nếu t < 1 dùng shortTermStability
        nếu t >= 1 và g == 1 dùng forgetStability
        nếu t >= 1 và g > 1 dùng recallStability
        S' = max(0.001, S')
    trả Card với lastReview = now
    WordMemory lưu S,D làm tròn 2 chữ số HALF_UP
    nextReviewAt dùng interval của S chưa làm tròn

Vector mặc định từ E-B-112

    [0.40255, 1.18385, 3.173, 15.69105, 7.1949, 0.5345,
     1.4604, 0.0046, 1.54575, 0.1192, 1.01925, 1.9395,
     0.11, 0.29605, 2.2698, 0.2315, 2.9898, 0.51655, 0.6621]

Thẻ mới GOOD có S0=3.173, retention=0.9 cho interval=round(3.173)=3 ngày. Đây là phép tính tổng hợp từ defaults. WordMemory giữ LEARNING nếu S<3, REVIEWING nếu S<21 hoặc typedCorrect<2, MASTERED khi đủ hai điều kiện trên, PROFICIENT khi thêm S≥90 và usageCorrect≥2. Typed evidence được tính cách nhau ít nhất 7 ngày, usage evidence tối đa một lần/ngày. E-B-113, E-B-115.

### 10.3. Recommendation theo ngân sách

predictedCorrect trống cho fit=1, thời gian thực hành chưa có cho spacing=1, deadline trống cho deadline=0. Weights goal/roadmap/deadline mặc định đều 1, effect thiếu theo loại nhận 1. Candidate thiếu type/target/navigation/reasonCode, phút≤0, tổng unit≤0 hoặc đã hoàn thành bị loại. E-B-118, E-B-119, E-B-120.

    lọc candidate hợp lệ, gộp theo type + target
    khi trùng, ưu tiên hard-priority rồi score cao hơn
    thêm mọi hard-priority, sắp P0 trước rồi deadline và identity
    remaining = budget - tổng phút đã chọn
    nếu chưa có item, thêm regular khả thi có density cao nhất
    nếu dưới hai kỹ năng, tìm regular khả thi thuộc kỹ năng khác
    lặp
        chọn regular khả thi có density * 0.7^(số item cùng skill) lớn nhất
        trừ phút và cập nhật số item theo type/skill
    dừng khi không còn candidate khả thi

Hard-priority được thêm trước kiểm ngân sách/cap nên tổng plan có thể vượt budget. Cap áp dụng khi xét regular. Hòa được giữ theo danh sách density giảm dần rồi identity. Ví dụ tổng hợp confidence=0.6, mastery cá nhân=40, quần thể=50 cho need=0.56. Nếu p=0.85, effect=spacing=priority=1 và duration=5 phút thì density=0.112. E-B-118, E-B-119.

### 10.4. Pseudocode các pipeline và đánh đổi

| Cơ chế | Các bước trong mã | Đánh giá và giới hạn |
|---|---|---|
| Elo | Lấy KC/item → p và hai K → update hai rating → tăng count → lưu → weighted mastery/confidence | INFERRED về đánh đổi với mean score cố định. Replay log-loss/AUC, E-B-106–108, MET-005 |
| Kalman | Prior → q×ngày vào variance → r theo skill → update → clamp/round mastery, variance, confidence | INFERRED về smoothing so với last-score/EWMA. E-B-109–110, MET-006 |
| Roadmap | Lọc topic theo level/focus → fallback level rồi toàn bộ → gán tuần → chọn nội dung theo goal/level → bỏ tuần rỗng | INFERRED về khả năng giải thích của luật. Cần constraint/expert rating. E-B-116–117 |
| AHP | Validate → geometric mean theo judge → 200 power iterations → weights → CI/CR → đề xuất nếu CR<0.1 | Ví dụ synthetic ma trận 4×4 toàn 1 cho weights=0.25, λmax=4, CI=CR=0. E-B-122, E-B-307–308 |
| RAG | Extract → chunk có page → embedding → KB → lọc quyền → vector/keyword → RRF → prompt → stream → verifier | INFERRED về đánh đổi với model-alone. Có harness M1–M6. E-B-123–130, E-B-311–319 |
| Speech/feedback | Audio → STT → transcript/duration → LLM rubric → kiểm exact evidence → report hoặc fallback theo service | Ví dụ 20 từ/10 giây cho WPM=120. Chất lượng cần WER/human labels. E-B-131–137 |

RRF cho chunk d là tổng \(1/(60+r(d))\) ở từng danh sách chứa d, hạng bắt đầu từ 1. Chunk hạng 1 ở vector và 3 ở keyword có tổng \(1/61+1/63\approx0.032266\), trước boost/mở rộng theo quan hệ. Đây là phép tính synthetic của E-B-126, E-B-127. Nguồn chuẩn tại REF-010.

Độ phức tạp suy ra từ vòng lặp chỉ áp dụng tính toán trong bộ nhớ. CAT tái dựng n đáp án trên G điểm tốn O(nG), chọn trong C item tốn O(CG). Elo, Kalman và một FSRS update tốn O(1). AHP tốn O(200k²) sau gộp m ma trận O(mk²). Recommendation sort O(C log C), vòng chọn có cận bảo thủ O(C³) khi tính cả selected.contains trên List. Chi phí DB, provider và HNSW cần đo riêng. Hiệu quả học tập vẫn TO_MEASURE.

Nguồn lý thuyết trong [REF-tai-lieu-tham-khao.md](REF-tai-lieu-tham-khao.md) gồm REF-001 về CEFR, REF-005 Kalman, REF-006 FSRS, REF-008 RAG, REF-010 RRF, REF-012 speech và REF-013 về mục tiêu 85%. Chúng cung cấp bối cảnh lý thuyết, còn các tham số NexLingo cần đánh giá theo CH05-04.

## 11. Đăng ký bằng chứng của chương

Tra E-B-101 đến E-B-137 tại [sổ bằng chứng thống nhất](01-evidence-index.md). Registry ghi đường dẫn, symbol, dòng, quan sát và giới hạn; các chương giữ nguyên ID để đối chiếu.

