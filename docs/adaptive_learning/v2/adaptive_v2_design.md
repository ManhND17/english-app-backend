# Cá nhân hóa v2 – Thiết kế: Ôn từ vựng có kiểm tra, Gợi ý học hôm nay, Lộ trình thích ứng

| | |
|---|---|
| Phiên bản | 0.3 (Elo có căn cứ và kiểm chứng, lọc Kalman cho phát âm/nói, cách suy ra công thức gợi ý, nghiên cứu cắt bỏ) |
| Ngày | 23/11/2026 |
| Trạng thái | Đề xuất, chưa triển khai |
| Thay đổi so với | [../adaptive_learning_design.md](../adaptive_learning_design.md) §4 (Learner Model), §6 (Today Plan); flashcard (`/vocabulary-reviews/*`); lộ trình (`RoadmapGenerationService`) |
| Thực trạng, lựa chọn giải pháp | [adaptive_v2_options.md](adaptive_v2_options.md) |
| Kế hoạch thực hiện | [adaptive_v2_plan.md](adaptive_v2_plan.md) |
| Liên quan | [../../ai_tutor/ai_tutor_design.md](../../ai_tutor/ai_tutor_design.md) (dùng chung lớp gọi Gemini, công cụ `get_review_suggestions`) |

---

## 0. Tóm tắt

| Phần | Hiện nay | Sau nâng cấp |
|---|---|---|
| **A. Ôn từ vựng** | Flashcard: học viên tự bấm AGAIN…EASY, không kiểm tra | Mỗi từ đến hạn có 1–3 bài khác dạng theo độ nhớ hiện tại, server chấm, tự suy ra mức nhớ; mức thuộc dựa trên độ bền trí nhớ và sở cứ; lưu lịch sử làm sở cứ |
| **B. Mô hình trí nhớ, năng lực** | SM-2 cho từ; mastery chỉ theo 6 kỹ năng | FSRS cho từ (xác suất còn nhớ); Elo theo từng điểm ngữ pháp và từng câu hỏi |
| **C. Gợi ý học hôm nay** | Tổng có trọng số đặt tay (0,35 / 0,25 / 0,20 / 0,10 / 0,10) | Xếp theo lợi ích học tập kỳ vọng trên mỗi phút; mỗi thành phần có cơ sở (FSRS, Elo, quy tắc 85%, AHP); hiệu chỉnh bằng dữ liệu và bandit |
| **D. Lộ trình** | Sinh một lần từ CEFR + khảo sát; chỉ sinh lại sau bài kiểm tra cuối khóa | Tuần sau tự điều chỉnh theo điểm yếu/điểm đã vững; hiểu mục tiêu ghi bằng lời |
| **E. AI tạo sinh (Gemini)** | Không dùng | Chỉ diễn đạt: lời giải thích "vì sao học bài này", báo cáo tuần, mô tả lộ trình; không quyết định chọn bài |

**Nguyên tắc:**

1. **Chọn bài bằng mô hình học máy giáo dục** (FSRS, Elo, lợi ích kỳ vọng, bandit), không bằng LLM: kết quả ổn định, giải thích được bằng con số, có tài liệu tham khảo, chạy rẻ.
2. **LLM chỉ diễn đạt** con số thành lời; lỗi AI thì dùng câu mẫu, chức năng vẫn chạy.
3. **Mọi đánh giá dựa trên sở cứ khách quan** (đúng/sai, thời gian, gợi ý), không dựa vào học viên tự khai.
4. **Đo được hiệu quả:** mọi gợi ý và kết quả được ghi lại để kiểm chứng và chỉnh tham số.

---

## 1. Hiện trạng và vấn đề

| # | Vấn đề | Trong code | Hậu quả |
|---|---|---|---|
| P1 | Flashcard để học viên tự đánh giá | `ReviewRating` (AGAIN…EASY) → `SpacedRepetition.quality` → SM-2; XP theo mức tự bấm (`ReviewXpConfig`) | Bấm EASY liên tục là "thuộc" và được nhiều XP; không có sở cứ |
| P2 | Không lưu lịch sử từng lần ôn | `student_vocabulary_progress` chỉ có số đúng/sai cộng dồn | Không xem lại được, không hiệu chỉnh được thuật toán |
| P3 | "Mức yếu" chỉ theo cả kỹ năng | `CandidateSupport.weakness = 1 − mastery kỹ năng / 100`, không có dữ liệu → 0,5 | Không phân biệt yếu điểm ngữ pháp nào; học viên mới bị coi là "yếu vừa" mọi kỹ năng |
| P4 | Độ gấp ôn từ chỉ đếm số từ | `min(1, dueCount / 20)` | Không biết học viên còn nhớ từ bao nhiêu |
| P5 | Trọng số đặt tay, thang đo lệch | Đặc trưng 0/1 (lộ trình, mục tiêu) cộng với đặc trưng liên tục | Điểm khó giải thích; không kiểm chứng |
| P6 | Không xét độ vừa sức | Càng yếu càng ưu tiên | Có thể giao liên tục bài quá khó |
| P7 | Không học từ kết quả | Không ghi gợi ý nào được làm, có tiến bộ không | Không tự cải thiện, không chứng minh được hiệu quả |
| P8 | Lộ trình tĩnh | `RoadmapGenerationService` chọn chủ đề theo CEFR + danh mục khảo sát, sinh một lần | Học viên đã vững vẫn phải học lại; điểm yếu không được bổ sung |
| P9 | Mục tiêu chỉ chọn từ danh sách | `GoalSurveyParser` đọc mã cố định; `otherGoalText` không được dùng | Mục tiêu thật (phỏng vấn, du học…) không ảnh hưởng lộ trình |

Bài kiểm tra xếp trình độ CAT hiện nâng/hạ theo bậc CEFR (`CatScoreCalculator`), **không dùng IRT**; độ khó ban đầu của câu hỏi trong Elo (mục 3.2) lấy từ bậc CEFR.

---

## 2. Phần A – Ôn từ vựng có kiểm tra

### 2.1 Luồng

| Bước | Học viên | Hệ thống |
|---|---|---|
| 1 | Mở "Ôn từ vựng" | Tạo phiên: lấy tối đa 12 từ có xác suất còn nhớ R thấp nhất (mục 3.1); với mỗi từ chọn **1–3 bài khác dạng** theo R (mục 2.3); xen kẽ bài của các từ (mục 2.4); **đáp án giữ ở server** |
| 2 | Làm từng bài (có thể xin gợi ý nếu bài cho phép) | Server chấm từng bài, ghi `vocabulary_review_answers` |
| 3 | Xem kết quả bài | Đúng/sai, đáp án, ví dụ, phát âm |
| 4 | Làm xong bài cuối của một từ | Gộp kết quả các bài của từ đó thành một mức nhớ (mục 2.5), cập nhật FSRS **một lần cho từ**, cập nhật mức của từ (mục 2.7) |
| 5 | Kết thúc phiên | Tổng kết: số từ nhớ, số từ cần ôn lại, từ lên/xuống mức, XP |

Một phiên mặc định 12 từ, khoảng 25–30 bài, 5–7 phút.

### 2.2 Các dạng bài

Dữ liệu dùng từ bảng từ vựng: `word`, `ipaTranscription`, audio US/UK, `definitionVi`, `imageUrl`, `collocationJson`, `nuanceNote`, `exampleSentencesJson`, `dialogueJson`. Thiếu dữ liệu nào thì không ra dạng bài cần dữ liệu đó.

| Nhóm | Dạng bài (`exercise_type`) | Mô tả | Dữ liệu cần | Sở cứ |
|---|---|---|---|---|
| **Nhận diện** | `LISTEN_PICK_WORD` | Nghe audio → chọn từ đúng trong 4 từ | Audio | Yếu |
| | `LISTEN_PICK_MEANING` | Nghe từ → chọn nghĩa tiếng Việt | Audio, `definitionVi` | Yếu |
| | `IMAGE_PICK_WORD` | Xem ảnh → chọn từ | `imageUrl` | Yếu |
| | `MATCH_PAIRS` | Nối 4–6 cặp tiếng Việt ↔ tiếng Anh; gom nhiều từ trong phiên | `definitionVi` | Yếu |
| | `PICK_IPA` | Nhìn từ → chọn phiên âm đúng trong 3 lựa chọn | `ipaTranscription` | Yếu (rèn phát âm) |
| **Nhớ lại** | `SCRAMBLE` | Xếp các chữ cái bị xáo thành từ (có sẵn ở mini-game) | `word` | Vừa |
| | `CLOZE_PICK` | Câu ví dụ khuyết từ → chọn từ | `exampleSentencesJson` | Vừa |
| | `COLLOCATION_PICK` | Chọn từ đi kèm đúng (*___ a decision*: make / do / take / have) | `collocationJson` | Vừa (cách dùng) |
| | `DIALOGUE_FILL` | Hội thoại ngắn khuyết từ → chọn hoặc gõ | `dialogueJson` | Vừa (ngữ cảnh) |
| | `PICK_CORRECT_USAGE` | Chọn câu dùng từ đúng nghĩa, đúng sắc thái trong 3 câu | `nuanceNote`, ví dụ | Vừa – Mạnh (cách dùng) |
| **Tự nhớ ra** | `TYPE_FROM_MEANING` | Nghĩa tiếng Việt → gõ từ; có hoặc không có gợi ý (mục 2.3) | `definitionVi` | Mạnh |
| | `DICTATION` | Nghe → gõ đúng từ | Audio | Mạnh (nghe + chính tả) |
| | `CLOZE_TYPE` | Gõ từ còn thiếu trong câu ví dụ, không gợi ý chữ cái đầu | Ví dụ | Mạnh |
| | `SPEAK_WORD` | Đọc to từ hoặc câu ví dụ, chấm bằng Azure Speech | Audio mẫu | Mạnh (phát âm); chỉ khi học viên bật phát âm |

- Lựa chọn nhiễu lấy từ các từ cùng chủ đề và CEFR, dùng lại logic sinh câu của mini-game (`MinigameRoundService`).
- `MATCH_PAIRS` tính kết quả riêng cho từng từ trong bài nối.
- *Để sau:* học viên tự đặt câu với từ, Gemini nhận xét — chủ quan nên chỉ để luyện, không tính vào mức của từ.

### 2.3 Chọn bài theo độ nhớ hiện tại

| Độ nhớ của từ | Số bài | Chọn bài | Gợi ý |
|---|---|---|---|
| Từ mới, hoặc R < 0,5 | 3 | 1 bài nhận diện → 1 bài nhớ lại (`SCRAMBLE`, `CLOZE_PICK`) → `TYPE_FROM_MEANING` | Có sẵn: chữ cái đầu + số ký tự, hoặc chọn từ 4 từ |
| 0,5 ≤ R < 0,8 | 2 | 1 bài nhớ lại về cách dùng (`COLLOCATION_PICK`, `DIALOGUE_FILL`, `PICK_CORRECT_USAGE`) → `DICTATION` hoặc `CLOZE_TYPE` | Chỉ khi xin (đánh dấu `hint_used`) |
| R ≥ 0,8 | 1–2 | `TYPE_FROM_MEANING` hoặc `DICTATION`; thêm `SPEAK_WORD` nếu bật phát âm | Không có |
| Từ ở mức `MASTERED`, `PROFICIENT` đến hạn | 1 | Một bài gõ không gợi ý; `PROFICIENT` thỉnh thoảng (1/3 số lần) thay bằng bài cách dùng | Không có |

Mỗi từ phải phủ ít nhất 2 trong 4 khía cạnh: **nghĩa, nghe, chính tả, cách dùng** (trừ dòng cuối).

### 2.4 Ghép bài trong phiên

| Quy tắc | Lý do |
|---|---|
| Không xếp hai bài của cùng một từ liền nhau; cách nhau ít nhất 2 bài | Buộc phải nhớ lại thật, không nhìn đáp án vừa thấy (interleaving) |
| Bài khó hơn của một từ đứng sau bài dễ hơn của chính từ đó | Từ nhận diện → nhớ lại → tự nhớ ra |
| Một dạng bài không lặp quá 2 lần liên tiếp | Đỡ nhàm |
| Các từ có R < 0,5 gom chung vào một bài `MATCH_PAIRS` (4–6 từ) thay cho bài nhận diện riêng | Tiết kiệm thời gian |

### 2.5 Suy ra mức nhớ

Bốn mức lấy theo định nghĩa của Anki/FSRS: Again (quên), Hard (nhớ ra rất vất vả), Good (nhớ sau chút do dự), Easy (nhớ ngay).

**Mức của từng bài:**

| Bước | Quy tắc | Lý do |
|---|---|---|
| 1 | Sai → `AGAIN` | Không nhớ ra |
| 2 | Bài gõ sai đúng 1 ký tự (Levenshtein = 1) → `HARD` | Nhớ từ, chưa chắc chính tả |
| 3 | Đúng nhưng có gợi ý (có sẵn hoặc xin) → `HARD` | Không tự nhớ ra hoàn toàn |
| 4 | Bài chọn/nối đúng → tối đa `GOOD` | Đoán bừa có thể đúng, sở cứ yếu |
| 5 | So thời gian trả lời `t` với trung vị thời gian của **chính học viên** ở cùng dạng bài (`t_med`); bài gõ đo đến ký tự đầu tiên | Mỗi người nhanh chậm khác nhau |
| 6 | `t > 2,0 × t_med` → `HARD`; bài gõ và `t < 0,7 × t_med` → `EASY`; còn lại → `GOOD` | Hệ số 2,0 và 0,7 là **giá trị khởi đầu**, hiệu chỉnh ở mục 2.6 |
| 7 | Chưa đủ 10 lần trả lời ở dạng bài đó | Bỏ yếu tố thời gian, đúng → `GOOD` |

**Mức của từ** (gộp sau bài cuối của từ trong phiên):

| Điều kiện | Mức của từ |
|---|---|
| Có bài `AGAIN` | `AGAIN` |
| Không bài nào sai, có bài `HARD` | `HARD` |
| Còn lại | Mức của **bài có sở cứ mạnh nhất** (nhóm "Tự nhớ ra" > "Nhớ lại" > "Nhận diện") |

FSRS chỉ cập nhật **một lần cho mỗi từ mỗi phiên**: 3 bài trong vài phút không phải 3 lần ôn cách nhau. `FAIR` của flashcard cũ không còn dùng (FSRS chỉ có 4 mức).

### 2.6 Hiệu chỉnh ngưỡng

Từ `vocabulary_review_words`, đo tỉ lệ nhớ ở **lần ôn kế tiếp** theo mức của từ đã suy ra:

| Mức suy ra | Tỉ lệ nhớ lần sau mong muốn | Lệch thì |
|---|---|---|
| `HARD` | 75–85% | Cao hơn 90%: nới ngưỡng "chậm" (2,0 → 2,5) |
| `GOOD` | ~90% | |
| `EASY` | ≥ 95% | Thấp hơn 90%: siết ngưỡng "nhanh" (0,7 → 0,6) |

Báo cáo hiệu chỉnh nằm trong API quản trị (mục 8.3). Hệ số để trong cấu hình hệ thống (nhóm `VOCAB_REVIEW`), chỉnh không cần deploy.

### 2.7 Mức của một từ

R giảm dần theo thời gian nếu không ôn (mục 3.1), nên "thuộc" xét theo **độ bền trí nhớ S** (chỉ đổi khi ôn) cộng **sở cứ**, không xét theo R tại một thời điểm.

| Mức (`LearningStatus`) | Điều kiện | Ý nghĩa |
|---|---|---|
| `NEW` | Chưa ôn lần nào | |
| `LEARNING` | S < 3 ngày | Vừa học, dễ quên |
| `REVIEWING` | 3 ≤ S < 21 ngày | Nhớ ngắn hạn |
| `MASTERED` (Đã thuộc) | S ≥ 21 ngày **và** bài gõ (`TYPE_FROM_MEANING`, `DICTATION`, `CLOZE_TYPE`) đúng không gợi ý ít nhất 2 lần, cách nhau ≥ 7 ngày | Vào trí nhớ dài hạn, có sở cứ |
| `PROFICIENT` (Thành thạo) — **Mới** | S ≥ 90 ngày **và** đã đúng ít nhất 2 bài cách dùng (`COLLOCATION_PICK`, `DIALOGUE_FILL`, `PICK_CORRECT_USAGE`, `CLOZE_TYPE`) | Nhớ lâu và dùng đúng ngữ cảnh |

- **Mức có thể giảm:** từ `MASTERED`/`PROFICIENT` mà lần ôn sau ra `AGAIN` thì S giảm mạnh (FSRS chuyển sang học lại) và từ về `REVIEWING`; học viên được báo "từ này cần ôn lại".
- Ôn nhiều lần trong một ngày không tính cho điều kiện "cách nhau ≥ 7 ngày".
- **Hiển thị:** mỗi từ có mức và "độ nhớ hiện tại" R (%), R giảm dần mỗi ngày; tổng quan có số từ theo mức (ổn định) và độ nhớ trung bình (đổi hằng ngày).

Ví dụ R theo thời gian kể từ lần ôn trước:

| Độ bền S | Sau 1 ngày | Sau S ngày | Sau 60 ngày | Sau 1 năm |
|---|---|---|---|---|
| 2 ngày | ~97% | 90% | ~44% | ~19% |
| 21 ngày | ~99% | 90% | ~77% | ~51% |
| 90 ngày | ~100% | 90% | ~93% | ~72% |

### 2.8 Nút "Tôi biết từ này rồi"

Hiện ngay một bài `TYPE_FROM_MEANING` không gợi ý: đúng → khởi tạo FSRS như `EASY` (từ vẫn phải qua điều kiện ở 2.7 mới lên `MASTERED`); sai → `AGAIN`.

### 2.9 XP

XP theo bài đúng và nhóm bài, không theo mức tự đánh giá: nhận diện 1 XP, nhớ lại 2 XP, tự nhớ ra 4 XP, `SPEAK_WORD` 3 XP; dùng gợi ý còn một nửa; sai 0 XP; mỗi từ lên mức `MASTERED` thưởng 10 XP, `PROFICIENT` 20 XP. Nhóm cấu hình "XP ôn từ vựng" (`REVIEW_XP`) đổi từ 5 mức tự đánh giá sang XP theo nhóm bài.

---

## 3. Phần B – Mô hình trí nhớ và năng lực (dùng chung cho A, C, D)

### 3.1 FSRS cho từ vựng (thay SM-2)

| Đại lượng | Ý nghĩa |
|---|---|
| `stability` S (ngày) | Thời gian để xác suất còn nhớ giảm xuống 90% |
| `difficulty` D (1–10) | Độ khó của từ đối với học viên này |
| Xác suất còn nhớ R(t) | Đường quên của FSRS-4.5/5: R(t) = (1 + 19/81 · t/S)^(−0,5), t = số ngày từ lần ôn trước |
| Lịch ôn | Ôn lại khi R xuống mức mong muốn `desiredRetention` (mặc định 0,9); với 0,9 thì khoảng ôn ≈ S |

- Cập nhật S, D sau mỗi lần ôn theo công thức FSRS-5 với **tham số mặc định đã công bố**; port mã nguồn mở FSRS vào `FsrsScheduler`, có test đối chiếu bộ số mẫu.
- Khi đủ dữ liệu (≥ vài nghìn lượt ôn), tối ưu tham số FSRS từ `vocabulary_review_answers` (công cụ optimizer chạy ngoài hệ thống, nạp tham số qua cấu hình).
- Từ vựng: mastery kỹ năng VOCABULARY = trung bình R của các từ đã học (thay quy đổi AGAIN 0 … EASY 100 ở §4.3 thiết kế cũ).
- Mini-game (`VOCAB_ROUND_COMPLETED`) cũng cập nhật FSRS: các câu của một từ trong lượt được gộp thành một mức theo mục 2.5 (câu chọn đúng tối đa `GOOD`), rồi cập nhật FSRS một lần cho từ.

**Chuyển từ SM-2:** từ đã có dữ liệu khởi tạo `stability = interval_days` (tối thiểu 1), `difficulty` từ `easiness_factor` (EF 2,5 → D 5; EF 1,3 → D 9), `last_review_at = last_practiced_at`. Giữ cột SM-2 thêm một phiên bản để rollback.

### 3.2 Elo theo điểm ngữ pháp và câu hỏi

Áp cho câu hỏi bài luyện kỹ năng (`SkillExerciseItem`) có điểm ngữ pháp, và câu hỏi bài kiểm tra. Đọc/nghe không gắn điểm ngữ pháp dùng một năng lực θ theo kỹ năng (`READING`, `LISTENING`).

**Công thức:**

| Đại lượng | Công thức |
|---|---|
| Xác suất làm đúng | P = 1 / (1 + 10^((d − θ) / 400)); θ: năng lực của học viên ở điểm kiến thức, d: độ khó câu hỏi |
| Cập nhật học viên | θ ← θ + K_s(n_s) · (kết quả − P), kết quả = 1 (đúng) / 0 (sai) |
| Cập nhật câu hỏi | d ← d − K_i(n_i) · (kết quả − P) |
| Hệ số cập nhật | K(n) = α / (1 + β · n), n: số câu học viên đã trả lời ở điểm kiến thức (hoặc số lượt câu hỏi đã được trả lời); K lớn khi còn ít dữ liệu, nhỏ dần khi đã chắc chắn |
| Mức nắm vững | `mastery = 100 × P` với một câu có độ khó bằng mốc CEFR của điểm kiến thức (cách hiểu của mô hình Rasch: xác suất làm đúng câu chuẩn) |

**Căn cứ:**

| Phần | Nguồn |
|---|---|
| Công thức dự đoán và cập nhật | Elo (1978), *The Rating of Chessplayers, Past and Present* — hệ xếp hạng cờ vua FIDE |
| Elo cho học viên và câu hỏi cùng lúc trong hệ thống học | Klinkenberg, Straatemeier & van der Maas (2011), *Computer adaptive practice of Maths ability using a new item response model for on the fly ability and difficulty estimation*, Computers & Education |
| Tổng hợp ứng dụng, hệ số K giảm dần theo số lần trả lời | Pelánek (2016), *Applications of the Elo rating system in adaptive educational systems*, Computers & Education |
| Liên hệ lý thuyết khảo thí | Công thức dự đoán của Elo **là mô hình Rasch** (IRT một tham số) P = 1 / (1 + e^−(θ − b)) với thang đổi 1 logit ≈ 174 điểm Elo (400 / ln 10); bước cập nhật Elo tương đương một bước gradient trên log-likelihood của mô hình Rasch. Elo là cách ước lượng **trực tuyến** mô hình Rasch, không cần dữ liệu lớn để hiệu chỉnh trước |

**Tham số: nguồn gốc và cách xác định:**

| Tham số | Giá trị khởi đầu | Nguồn gốc | Xác định cuối cùng |
|---|---|---|---|
| Cơ số 10, thang 400 | 10, 400 | Elo (1978) | Giữ nguyên |
| α, β của K học viên | α = 1 logit (≈ 174 điểm), β = 0,05 | Giá trị thử ban đầu | Tìm lưới trên dữ liệu (mục 3.5) |
| α, β của K câu hỏi | α = 0,5 logit (≈ 87 điểm), β = 0,05 | Giá trị thử ban đầu | Tìm lưới trên dữ liệu |
| Độ khó khởi tạo theo CEFR | A1 800, A2 950, B1 1100, B2 1250, C1 1400, C2 1550 | **Thiết kế**: mỗi bậc 150 điểm, học viên cao hơn bài một bậc thì P ≈ 70% | Câu hỏi tự cập nhật theo câu trả lời thật; sau vài chục lượt không còn phụ thuộc giá trị đầu |
| Năng lực khởi tạo | Theo CEFR kỹ năng hiện tại (bài xếp trình độ), cùng thang | Kết quả bài xếp trình độ | Tự cập nhật |

`learner_skill_state.mastery` của Grammar/Reading/Listening = trung bình các mastery con có trọng số theo số câu đã trả lời (sửa §4.4 thiết kế cũ: "Grammar/Reading/Listening không có sự kiện luyện").

### 3.3 Phát âm và Luyện nói: lọc Kalman một chiều

Điểm đầu vào do Azure Speech (phát âm) và Gemini (luyện nói) chấm, không có "độ khó câu hỏi" để dùng Elo. Thay trung bình trượt với α, độ tin cậy tự đặt (§4.3–4.4 thiết kế cũ) bằng **lọc Kalman một chiều** (Kalman, 1960): vẫn là trung bình trượt, nhưng **hệ số cập nhật được tính ra** từ độ bất định và nhiễu đo.

| Bước | Công thức | Ý nghĩa |
|---|---|---|
| Trạng thái | Ước lượng năng lực m (0–100) và phương sai v | Mastery và mức "chắc chắn đến đâu" |
| Khởi tạo | m₀ = điểm bài xếp trình độ (hoặc trung bình hệ thống), v₀ = 20² | Lúc đầu rất không chắc chắn |
| Dự đoán (trước mỗi lần đo) | v ← v + q · Δt, Δt: số ngày từ lần đo trước | Càng lâu không luyện, càng kém chắc (học thêm hoặc quên) |
| Hệ số cập nhật | G = v / (v + r_nguồn) | Tự lớn khi còn ít dữ liệu, tự nhỏ khi đã chắc chắn; nguồn ít nhiễu được tin nhiều hơn |
| Cập nhật | m ← m + G · (z − m); v ← (1 − G) · v; z: điểm lần này | |
| Độ tin (`confidence`) | 1 − v / v₀ | Thay công thức 1 − e^(−w/5) tự đặt |
| Xu hướng (`trend`) | UP/DOWN khi `recent_score` lệch m quá 1 độ lệch chuẩn (√v) | Thay ngưỡng ±3 tự đặt |

| Tham số | Nguồn gốc | Cách xác định từ dữ liệu |
|---|---|---|
| Nhiễu đo `r_nguồn` (phát âm, nói; thay "độ tin cậy" 0,6 / 1,0) | Đặc tính của bộ chấm | Phương sai chênh lệch giữa hai lần chấm liên tiếp của cùng học viên, cùng loại bài, cách nhau ≤ 1 ngày, chia 2 (giả định năng lực không đổi trong 1 ngày) |
| Độ trôi năng lực `q` (mỗi ngày) | Tốc độ năng lực thay đổi | Chọn bằng tìm lưới sao cho sai số dự đoán điểm lần sau nhỏ nhất (mục 3.5) |
| v₀ | Độ phân tán năng lực ban đầu | Phương sai điểm lần đầu của các học viên |

Chưa đủ dữ liệu ước lượng thì dùng giá trị khởi đầu r_phát âm = 10², r_nói = 12², q = 1 mỗi ngày, ghi rõ là giá trị tạm.

### 3.4 Tổng hợp nguồn gốc tham số các mô hình

Giải thích từng con số, giá trị mặc định và cách hiệu chỉnh: [adaptive_v2_parameters.md](adaptive_v2_parameters.md).

| Mô hình | Tham số | Loại |
|---|---|---|
| FSRS (từ vựng) | Công thức, tham số mặc định | Tài liệu công bố của FSRS; tối ưu lại từ dữ liệu khi đủ lượt ôn |
| | `desiredRetention` = 0,9 | Mặc định của FSRS |
| Suy ra mức nhớ (phần A) | Hệ số chậm 2,0 / nhanh 0,7 | Giá trị khởi đầu; hiệu chỉnh theo tỉ lệ nhớ lần sau (mục 2.6) |
| | Ngưỡng mức thuộc S = 3 / 21 / 90 ngày | Thiết kế; kiểm tra bằng tỉ lệ nhớ thực tế của từ ở mỗi mức |
| Elo (ngữ pháp, đọc, nghe) | Cơ số, thang | Elo (1978) |
| | α, β của K | Tìm lưới trên dữ liệu |
| | Độ khó khởi tạo theo CEFR | Thiết kế, tự hiệu chỉnh theo dữ liệu |
| Kalman (phát âm, nói) | r, q, v₀ | Ước lượng từ dữ liệu |
| Gợi ý học (phần C) | P* = 0,85 | Wilson et al. (2019); kiểm chứng lại bằng dữ liệu |
| | Trọng số ưu tiên | AHP (Saaty, 1980), sau đó hồi quy logistic |
| | `effect(type)` | Đo từ nhật ký |

### 3.5 Kiểm chứng mô hình năng lực bằng dữ liệu

Chạy định kỳ (job hằng tuần) và khi đổi tham số; kết quả qua API quản trị `GET /admin/adaptive/model-evaluation`.

| Bước | Elo | Kalman |
|---|---|---|
| 1. Chia dữ liệu | Theo thời gian: 80% đầu để cập nhật, 20% sau để kiểm tra | Như Elo |
| 2. Đại lượng dự đoán | P làm đúng câu tiếp theo | Điểm của lần làm tiếp theo |
| 3. Thước đo | Log-loss, RMSE, AUC | MAE, RMSE |
| 4. So với mốc | Tỉ lệ đúng trung bình của câu hỏi; tỉ lệ đúng trung bình của học viên | Trung bình trượt cũ (α = 0,2); điểm lần trước |
| 5. Chọn tham số | Tìm lưới α, β; lấy bộ có log-loss nhỏ nhất | Tìm lưới q; lấy giá trị có RMSE nhỏ nhất |
| Điều kiện chấp nhận | Tốt hơn cả hai mốc | Tốt hơn trung bình trượt cũ |

Bảng kết quả bước 3–5 đưa vào báo cáo làm căn cứ cho mô hình và tham số.

---

## 4. Phần C – Gợi ý học hôm nay v2

Mục tiêu: **mọi thành phần của điểm gợi ý đều có cơ sở** — hoặc lấy từ một mô hình đã được nghiên cứu, hoặc xác định bằng một phương pháp có quy trình (AHP), hoặc học từ dữ liệu — không còn trọng số tự điền.

> **Trạng thái triển khai (24/11/2026):** đã làm mục 4.2 (công thức v2 thay hẳn công thức cộng có trọng số, không chạy song song v1), 4.5 (`recommendation_events`, `propensity` = 1, phần thưởng), API `recommendation-metrics` và công cụ AHP `POST /admin/adaptive/ahp` (mục 4.4 tầng 2). Chưa làm: thử nghiệm A/B (không giữ v1), lời giải thích Gemini (B6), bộ mô phỏng (B8), bandit (B9). Phần D (điều chỉnh lộ trình theo tuần) để sau bản này.

### 4.1 Giữ nguyên

Nguồn ứng viên (`CandidateSource`), ưu tiên cứng bài tập P0/P1, giới hạn đa dạng theo loại và kỹ năng, ghép theo ngân sách phút, giữ streak, plan lưu theo ngày (§6.1, §6.3, §6.4 thiết kế cũ).

### 4.2 Mô hình điểm: lợi ích học tập kỳ vọng trên mỗi phút

Mỗi ứng viên được chấm bằng **mức tăng kiến thức kỳ vọng** nếu học viên làm nó, nhân với mức ưu tiên, chia cho số phút:

```
value   = need × fit(P) × effect(type) × spacing × priority
density = value / estimatedMinutes
```

| Thành phần | Cách tính | Ý nghĩa |
|---|---|---|
| `need` (0–1) | Từ vựng: 1 − R (xác suất còn nhớ, FSRS); ngữ pháp/đọc/nghe: 1 − mastery của **điểm kiến thức của chính bài** (Elo); phát âm: 1 − điểm trượt của âm | Khoảng trống kiến thức còn có thể lấp |
| Co về trung bình | `need = c × need_học viên + (1 − c) × need_trung bình cả khóa học/hệ thống`, `c` = độ tin (số câu đã trả lời) | Ít dữ liệu thì không kết luận vội (thay mặc định 0,5 cứng) |
| `fit(P)` (0–1) | `exp(−(P − P*)² / (2σ²))`, P: xác suất làm đúng (Elo; từ vựng dùng R), P* = 0,85, σ = 0,15 | Bài vừa sức: không quá dễ, không quá khó |
| `effect(type)` | Mức tăng mastery trung bình mỗi lần làm của từng loại hoạt động, **đo từ nhật ký**; chưa đủ dữ liệu thì bằng 1 cho mọi loại | Loại bài nào thực sự giúp tiến bộ hơn |
| `spacing` (0–1) | `min(1, giờ kể từ lần luyện cùng điểm kiến thức / 24)`; từ vựng: 1 (FSRS đã lo khoảng cách) | Không dồn cùng một nội dung trong một ngày |
| `priority` (≥ 1) | `1 + w_goal × goal + w_roadmap × roadmap + w_deadline × deadline`; `goal`, `roadmap` 0/1; `deadline` = 1 − giờ còn lại / 72 cho bài tập hạn 1–3 ngày | Mức ưu tiên sư phạm; trọng số xác định ở mục 4.4 |
| `density` | `value / estimatedMinutes` | Xếp theo giá trị trên mỗi phút: cách giải gần đúng chuẩn của bài toán chọn trong ngân sách thời gian (knapsack) |

**Cách suy ra công thức** (công thức do nhóm xây dựng, không chép từ một tài liệu; từng thừa số có cơ sở ở mục 4.3):

| Bước | Lập luận |
|---|---|
| 1. Mức tăng kỳ vọng sau một lần luyện | Theo knowledge tracing: mức tăng ≈ (1 − mức nắm vững) × xác suất học được qua lần luyện. Thừa số đầu là `need` |
| 2. Xác suất học được không cố định | Phụ thuộc độ khó so với năng lực (`fit`, vùng vừa sức, quy tắc 85%), loại hoạt động (`effect`, đo từ dữ liệu) và thời điểm (`spacing`, hiệu ứng giãn cách). Đây là các hệ số co giãn của cùng một xác suất nên **nhân** với nhau |
| 3. Giá trị đối với học viên | Cùng mức tăng, nội dung đúng mục tiêu, đúng lộ trình, sắp đến hạn có giá trị hơn: nhân `priority` |
| 4. Thời gian có hạn | Chọn các mục để tổng giá trị lớn nhất trong ngân sách phút là bài toán cái túi (knapsack); cách giải tham lam kinh điển là xếp theo giá trị trên khối lượng (Dantzig, 1957): `density` |

**Vì sao nhân mà không cộng như công thức cũ:**

| Tình huống | Cộng có trọng số (v1) | Nhân (v2) |
|---|---|---|
| Bài thuộc lộ trình nhưng học viên đã nắm vững | Vẫn điểm cao nhờ phần "lộ trình" → vẫn gợi ý | `need` ≈ 0 → không gợi ý |
| Đúng chỗ yếu nhưng quá khó (P ≈ 20%) | Điểm cao vì "rất yếu" | `fit` thấp → ưu tiên bài vừa sức |
| Vừa luyện cùng nội dung 1 giờ trước | Chỉ bị trừ một phần nhỏ | `spacing` thấp → đẩy sang hôm sau |

Thứ tự xếp theo `density` giảm dần, rồi áp các giới hạn ở mục 4.1. `reasonParams` lưu đủ con số để giải thích: `{ need, recallPct, masteryPct, predictedCorrectPct, goal, roadmap, hoursToDeadline, dueCount, grammarCode }`.

### 4.3 Cơ sở khoa học của từng thành phần

| Thành phần | Cơ sở | Tài liệu tham khảo |
|---|---|---|
| Ôn bằng kiểm tra thay vì xem lại (phần A) | Hiệu ứng kiểm tra (testing effect): nhớ lại chủ động giúp nhớ lâu hơn đọc lại | Roediger & Karpicke (2006), *Test-enhanced learning*, Psychological Science |
| `need` từ vựng = 1 − R; lịch ôn | Đường quên và hiệu ứng giãn cách; FSRS mô hình hóa xác suất còn nhớ, tối ưu lịch ôn | Cepeda et al. (2006), *Distributed practice in verbal recall tasks*, Psychological Bulletin; Ye et al. (2022), thuật toán lập lịch ôn tối ưu (cơ sở của FSRS), KDD |
| `need` kiến thức = 1 − mastery (Elo) | Elo được dùng rộng rãi trong hệ thống học thích ứng để ước lượng năng lực học viên và độ khó câu hỏi khi ít dữ liệu | Pelánek (2016), *Applications of the Elo rating system in adaptive educational systems*, Computers & Education |
| Mastery như xác suất đã nắm kiến thức | Knowledge tracing: mô hình hóa xác suất học viên đã nắm từng kỹ năng | Corbett & Anderson (1994), *Knowledge tracing*, User Modeling and User-Adapted Interaction |
| `fit(P)` với P* = 0,85 | Vùng phát triển gần; "khó vừa đủ" giúp học tốt hơn; mức đúng ~85% là tối ưu cho học | Vygotsky (1978); Bjork (1994), *desirable difficulties*; Wilson et al. (2019), *The Eighty Five Percent Rule for optimal learning*, Nature Communications |
| `spacing` và xen kẽ bài (phần A, mục 2.4) | Giãn cách và xen kẽ (interleaving) tốt hơn học dồn | Cepeda et al. (2006); Rohrer & Taylor (2007), *The shuffling of mathematics problems improves learning* |
| Trọng số `priority` | Phân tích thứ bậc AHP: tổng hợp ý kiến chuyên gia bằng so sánh cặp, có kiểm tra tính nhất quán | Saaty (1980), *The Analytic Hierarchy Process* |
| Xếp theo giá trị trên mỗi phút | Cách giải tham lam cho bài toán cái túi | Dantzig (1957), *Discrete-variable extremum problems*, Operations Research |
| Năng lực Elo, Kalman | Xem mục 3.2, 3.3 | Elo (1978); Klinkenberg et al. (2011); Kalman (1960) |
| Hiệu chỉnh và tự học từ kết quả | Contextual bandit cho hệ thống dạy học thông minh | Clement et al. (2015), *Multi-Armed Bandits for Intelligent Tutoring Systems*, JEDM; Li et al. (2010) LinUCB; Agrawal & Goyal (2013) Thompson sampling |

### 4.4 Trọng số lấy từ đâu (ba tầng)

| Tầng | Tham số | Cách xác định |
|---|---|---|
| **1. Từ mô hình, không phải chọn** | `need`, `P`, R, mastery | Do FSRS và Elo tính từ câu trả lời thật |
| | P* = 0,85 | Theo Wilson et al. (2019); kiểm chứng lại bằng dữ liệu: mức đúng nào cho tỉ lệ hoàn thành và tiến bộ cao nhất |
| | σ = 0,15 | Giá trị khởi đầu (bài có P từ 0,7 đến 1,0 vẫn được điểm ≥ 0,6); hiệu chỉnh cùng P* |
| **2. Từ ý kiến chuyên gia (AHP), trước khi có dữ liệu** | `w_goal`, `w_roadmap`, `w_deadline` | 3–5 giáo viên so sánh cặp mức quan trọng của 4 tiêu chí: lấp chỗ yếu, bám mục tiêu cá nhân, bám lộ trình, chuẩn bị hạn nộp (thang Saaty 1–9). Tổng hợp bằng trung bình nhân, lấy vector riêng chính làm trọng số, chỉ chấp nhận khi tỉ số nhất quán CR < 0,1. Đổi trọng số tương đối thành `w` so với tiêu chí "lấp chỗ yếu" (là phần `need`) |
| **3. Học từ dữ liệu, khi đủ nhật ký** | `effect(type)` | Mức tăng mastery trung bình mỗi lần làm, theo loại hoạt động, từ `recommendation_events` |
| | `w_goal`, `w_roadmap`, `w_deadline`, P*, σ | Hồi quy logistic dự đoán phần thưởng "hoàn thành và có tiến bộ" từ các đặc trưng; hệ số thay trọng số AHP nếu dự đoán tốt hơn trên dữ liệu kiểm tra |
| | Toàn bộ hàm điểm | Giai đoạn 4: Thompson sampling tuyến tính (mục 4.7), khởi đầu bằng trọng số tầng 2 |

Kết quả AHP (ma trận so sánh, trọng số, CR) và kết quả hiệu chỉnh lưu trong phụ lục tài liệu và trong cấu hình, có phiên bản theo `algorithm_version`.

### 4.5 Nhật ký gợi ý

Mỗi mục của plan ghi vào `recommendation_events` (mục 7): đặc trưng, điểm, **xác suất được chọn (`propensity`)**, lúc hiện, lúc bắt đầu, lúc xong, mastery trước/sau, **phần thưởng**.

- Phần thưởng = 0,5 × (có hoàn thành) + 0,5 × min(1, mức tăng mastery / 10); không bắt đầu trong ngày thì 0.
- `propensity`: với thuật toán xác định là 1 cho mục được chọn; với bandit là xác suất rút được mục đó. Cần để đánh giá lại thuật toán mới bằng dữ liệu cũ (inverse propensity scoring).

### 4.6 Kiểm chứng hiệu quả

| Cách | Nội dung | Dùng để |
|---|---|---|
| Chỉ số vận hành | Tỉ lệ làm theo, tỉ lệ hoàn thành, mức tăng mastery sau khi làm, Brier score của dự đoán P | Theo dõi hằng ngày (API quản trị) |
| Thử nghiệm A/B | Chia học viên theo hash mã học viên vào `v1` (công thức cũ), `v2`, `bandit`; so các chỉ số trên | Chứng minh bằng người dùng thật |
| Đánh giá lại bằng dữ liệu cũ | Inverse propensity scoring trên `recommendation_events` | So thuật toán mới mà không cần chạy thật |
| **Bộ mô phỏng học viên** | Học viên ảo có mastery ẩn theo điểm kiến thức, đường quên, xác suất bỏ dở khi bài quá khó; chạy `v1`, `v2`, `bandit` 60 ngày mô phỏng; vẽ đồ thị mastery và tỉ lệ hoàn thành | Chứng minh khi chưa đủ người dùng thật (quy mô đồ án) |
| **Nghiên cứu cắt bỏ (ablation)** | Trên bộ mô phỏng, chạy v2 khi bỏ lần lượt từng thừa số (không `fit`, không `spacing`, không `effect`, không `priority`, không chia phút); so mức nắm vững cuối kỳ và tỉ lệ hoàn thành với v2 đầy đủ | Chứng minh mỗi thừa số đều có đóng góp, công thức không ghép tùy tiện |
| **Hình dạng `fit`** | Từ nhật ký: nhóm bài theo P dự đoán (khoảng 0,1), xem nhóm nào có tỉ lệ hoàn thành và mức tăng mastery cao nhất | Kiểm tra đỉnh có gần P* = 0,85 không; chỉnh P*, σ |

### 4.7 Giai đoạn 4: tự học từ kết quả (Thompson sampling tuyến tính)

| Bước | Việc làm |
|---|---|
| Ngữ cảnh | ~20 đặc trưng: `need`, `fit`, `spacing`, `goal`, `roadmap`, `deadline`, `confidence`, loại hoạt động và kỹ năng (one-hot), ngân sách phút, chuỗi ngày học, buổi trong ngày |
| Chấm điểm | Rút θ ~ N(θ̂, v²·A⁻¹); điểm = θ · đặc trưng; chỉ chọn **trong top 8 theo công thức v2** để luôn hợp lý |
| Khởi đầu | θ̂ đặt sao cho xếp hạng ban đầu khớp v2 (trọng số tầng 2) |
| Cập nhật | Job mỗi giờ cộng các phần thưởng mới vào A, b (phần thưởng có độ trễ) |
| Mô hình | Một mô hình chung, cá nhân hóa qua đặc trưng; lưu ở `bandit_models` |
| Thư viện | Ma trận ~20×20 bằng EJML hoặc Apache Commons Math, không cần hạ tầng Python |

Hồi quy logistic/LightGBM xếp hạng để sau khi có hàng nghìn–chục nghìn lượt gợi ý thật.

### 4.8 Trả lời khi hội đồng hỏi

| Câu hỏi | Trả lời |
|---|---|
| Gợi ý dựa trên cái gì? | Dựa trên mức tăng kiến thức kỳ vọng: học viên còn thiếu bao nhiêu ở nội dung đó (FSRS, Elo tính từ câu trả lời thật), bài có vừa sức không (dự đoán đúng gần 85%), có đúng mục tiêu và lộ trình không, chia cho số phút |
| Trọng số tính hay tự điền? | Phần lõi không có trọng số tự chọn: lấy từ mô hình FSRS, Elo và quy tắc 85% (Wilson et al., 2019). Trọng số ưu tiên xác định bằng AHP với ý kiến giáo viên, CR < 0,1. Sau đó hiệu chỉnh bằng hồi quy logistic và bandit trên dữ liệu thật |
| Công thức điểm lấy từ đâu? | Nhóm xây dựng, suy ra từ mức tăng kiến thức kỳ vọng của knowledge tracing; mỗi thừa số dựa trên nghiên cứu (vùng vừa sức, quy tắc 85%, giãn cách); chia theo thời gian là cách giải bài toán cái túi (Dantzig, 1957); kiểm chứng bằng mô phỏng, nghiên cứu cắt bỏ và A/B |
| Điểm kỹ năng tăng sau mỗi bài theo công thức nào? | Ngữ pháp, đọc, nghe: Elo (Elo, 1978), tương đương mô hình Rasch trong IRT, có tính độ khó câu hỏi; từ vựng: độ nhớ trung bình của FSRS; phát âm, nói: lọc Kalman (Kalman, 1960) với nhiễu đo ước lượng từ dữ liệu. Tham số chọn bằng sai số dự đoán trên dữ liệu kiểm tra (mục 3.5) |
| Làm sao biết gợi ý tốt hơn? | Thử nghiệm A/B giữa công thức cũ, v2 và bandit; bộ mô phỏng học viên khi dữ liệu thật còn ít; các chỉ số tỉ lệ hoàn thành và mức tăng mastery |
| Vì sao không dùng LLM chọn bài? | LLM có thể bịa bài, kết quả không ổn định, khó kiểm chứng; LLM chỉ dùng để diễn đạt lý do từ các con số trên |

---

## 5. Phần D – Lộ trình thích ứng

### 5.1 Mục tiêu ghi bằng lời

| Bước | Việc làm |
|---|---|
| 1 | Học viên nhập thêm `goalText` (≤ 300 ký tự), ví dụ "tháng sau phỏng vấn xin việc bằng tiếng Anh" |
| 2 | Gemini chuyển thành JSON có cấu trúc (structured output): `learningGoal`, `focusSkills` (≤ 3), `topicCategories`, `deadline?` — chỉ được dùng giá trị trong enum có sẵn |
| 3 | Backend kiểm tra hợp lệ; sai hoặc lỗi AI thì bỏ qua, dùng khảo sát chọn sẵn |
| 4 | App hiện kết quả để học viên xác nhận/sửa trước khi lưu vào `goal_survey_json` (`parsedGoal`) |

### 5.2 Điều chỉnh tuần kế tiếp

Chạy khi có sự kiện `ROADMAP_WEEK_COMPLETED` hoặc hằng tuần (thứ Hai 00:30). **Không đổi tuần đang học**, chỉ đổi tuần kế tiếp.

| Quy tắc | Điều kiện | Thay đổi |
|---|---|---|
| Bổ sung điểm yếu | Điểm ngữ pháp có mastery < 50, đã trả lời ≥ 5 câu, chưa có trong 2 tuần tới | Thêm 1 module ôn điểm đó vào tuần kế tiếp (tối đa 1 module/tuần) |
| Cho phép bỏ qua | Điểm ngữ pháp của tuần kế tiếp có mastery ≥ 85 và confidence ≥ 0,6 | Module đánh dấu "Có thể bỏ qua": học viên làm kiểm tra nhanh 5 câu, đúng ≥ 4 thì module hoàn thành |
| Từ vựng tồn | > 50 từ đến hạn với R < 0,7 | Thêm 1 module "Ôn từ tồn" vào tuần kế tiếp |
| Đổi mục tiêu | Học viên xác nhận mục tiêu mới (6.1) | Chọn lại chủ đề các tuần chưa bắt đầu theo `topicCategories` mới |

Mỗi lần điều chỉnh tạo phiên bản mới qua `RoadmapHistoryService` (giữ tiến độ các module đã làm), kèm `adjustments[]` mô tả lý do để hiện cho học viên.

### 5.3 Mô tả lộ trình

Gemini viết tên giai đoạn, mục tiêu tuần, lời nhắn mở đầu từ cấu trúc lộ trình đã sinh (không đổi nội dung). Lưu cùng phiên bản lộ trình; lỗi AI thì dùng tên mẫu hiện có (`RoadmapMilestoneText`).

---

## 6. Phần E – AI tạo sinh (Gemini)

| Chức năng | Đầu vào | Đầu ra | Khi nào gọi | Dự phòng |
|---|---|---|---|---|
| Lời giải thích mục kế hoạch | `type`, `reasonCode`, `reasonParams` | 1 câu ≤ 160 ký tự, tiếng Việt | Chạy nền sau khi dựng plan; đẩy WebSocket `today-plan.explained`; lưu theo `revision` của plan | Câu mẫu theo `reasonCode` (hiện có) |
| Báo cáo tuần | Thay đổi mastery theo kỹ năng/điểm ngữ pháp, số từ thuộc mới, lỗi lặp lại, thời gian học | Tóm tắt ≤ 150 từ + 3 gợi ý tuần tới | Khi học viên mở, tối đa 1 lần/tuần, lưu lại | Bảng số liệu không có phần lời |
| Hiểu mục tiêu ghi bằng lời | `goalText` | JSON theo enum | Khi học viên lưu mục tiêu | Khảo sát chọn sẵn |
| Mô tả lộ trình | Cấu trúc lộ trình | Tên, mục tiêu từng tuần | Khi sinh/điều chỉnh lộ trình | Tên mẫu |

Dùng chung `TutorLlmClient` của gia sư AI; prompt trong `resources/prompts/adaptive/*.st`; ghi token để thống kê chi phí.

---

## 7. Dữ liệu

Migration `V{số kế tiếp}__adaptive_v2.sql` (lấy số kế tiếp lúc gộp; có thể tách theo PR B1, B3, B5, B9).

### 7.1 `vocabulary_review_sessions` (Mới)

| Cột | Kiểu | Ràng buộc | Thay đổi | Giải thích |
|---|---|---|---|---|
| `id` | BIGSERIAL | PK | Mới | |
| `student_id` | BIGINT | NOT NULL, FK `users` | Mới | |
| `status` | VARCHAR(12) | NOT NULL | Mới | `IN_PROGRESS`, `COMPLETED`, `EXPIRED` (quá 2 giờ) |
| `word_count` | SMALLINT | NOT NULL | Mới | Số từ trong phiên |
| `exercise_count` | SMALLINT | NOT NULL | Mới | Số bài trong phiên |
| `correct_count` | SMALLINT | NOT NULL, mặc định 0 | Mới | Số bài đúng |
| `xp_earned` | INTEGER | NOT NULL, mặc định 0 | Mới | |
| `started_at` | TIMESTAMP | NOT NULL | Mới | |
| `completed_at` | TIMESTAMP | | Mới | |

### 7.2 `vocabulary_review_words` (Mới) — kết quả của từng từ trong phiên

| Cột | Kiểu | Ràng buộc | Thay đổi | Giải thích |
|---|---|---|---|---|
| `id` | BIGSERIAL | PK | Mới | |
| `session_id` | BIGINT | NOT NULL, FK `vocabulary_review_sessions` ON DELETE CASCADE | Mới | |
| `student_id` | BIGINT | NOT NULL | Mới | Chép để truy vấn nhanh |
| `vocabulary_id` | BIGINT | NOT NULL, FK `vocabularies` | Mới | Unique (`session_id`, `vocabulary_id`) |
| `recall_before` | NUMERIC(4,3) | | Mới | R lúc tạo phiên; quyết định số bài và dạng bài (mục 2.3) |
| `status_before` | VARCHAR(12) | NOT NULL | Mới | Mức của từ trước phiên |
| `planned_exercises` | SMALLINT | NOT NULL | Mới | 1–3 |
| `rating` | VARCHAR(6) | | Mới | Mức của từ sau khi gộp (mục 2.5); null khi chưa làm xong các bài |
| `stability_after` | NUMERIC(8,2) | | Mới | S sau khi cập nhật FSRS |
| `status_after` | VARCHAR(12) | | Mới | Mức của từ sau phiên (mục 2.7) |
| `completed_at` | TIMESTAMP | | Mới | Index (`student_id`, `completed_at`) — dùng hiệu chỉnh mục 2.6 |

### 7.3 `vocabulary_review_answers` (Mới) — sở cứ từng bài

| Cột | Kiểu | Ràng buộc | Thay đổi | Giải thích |
|---|---|---|---|---|
| `id` | BIGSERIAL | PK | Mới | |
| `session_id` | BIGINT | NOT NULL, FK `vocabulary_review_sessions` ON DELETE CASCADE | Mới | |
| `review_word_id` | BIGINT | NOT NULL, FK `vocabulary_review_words` ON DELETE CASCADE | Mới | Từ được chấm; `MATCH_PAIRS` có một dòng cho mỗi từ trong bài nối |
| `position` | SMALLINT | NOT NULL | Mới | Thứ tự bài trong phiên; các dòng của cùng một bài nối có cùng `position` |
| `exercise_type` | VARCHAR(24) | NOT NULL | Mới | Mục 2.2 |
| `exercise_group` | VARCHAR(12) | NOT NULL | Mới | `RECOGNITION`, `RECALL`, `PRODUCTION` |
| `question` | JSONB | NOT NULL | Mới | Đề và các lựa chọn đã gửi cho app |
| `expected_answer` | VARCHAR(255) | NOT NULL | Mới | Không gửi cho app |
| `hint_provided` | BOOLEAN | NOT NULL, mặc định false | Mới | Bài có sẵn gợi ý (R < 0,5) |
| `hint_used` | BOOLEAN | NOT NULL, mặc định false | Mới | Học viên xin gợi ý |
| `answer` | VARCHAR(255) | | Mới | Null khi chưa trả lời |
| `correct` | BOOLEAN | | Mới | |
| `edit_distance` | SMALLINT | | Mới | Bài gõ |
| `response_ms` | INTEGER | | Mới | Bài gõ: đến ký tự đầu tiên |
| `rating` | VARCHAR(6) | | Mới | Mức của bài (mục 2.5) |
| `answered_at` | TIMESTAMP | | Mới | |

### 7.4 `student_vocabulary_progress` (Sửa)

| Cột | Kiểu | Ràng buộc | Thay đổi | Giải thích |
|---|---|---|---|---|
| `id` | BIGSERIAL | PK | Có sẵn | |
| `student_id` | BIGINT | NOT NULL, FK `users` | Có sẵn | |
| `vocabulary_id` | BIGINT | NOT NULL, FK `vocabularies` | Có sẵn | |
| `status` | VARCHAR | NOT NULL | Sửa | Thêm giá trị `PROFICIENT`; điều kiện các mức theo mục 2.7 |
| `next_review_at` | TIMESTAMP | | Có sẵn | Tính bằng FSRS thay SM-2 |
| `correct_count` | SMALLINT | | Có sẵn | |
| `incorrect_count` | SMALLINT | | Có sẵn | |
| `last_practiced_at` | TIMESTAMP | | Có sẵn | |
| `easiness_factor` | REAL | | Có sẵn | SM-2, giữ một phiên bản để rollback rồi bỏ |
| `interval_days` | INTEGER | | Có sẵn | SM-2, như trên |
| `repetitions` | INTEGER | | Có sẵn | SM-2, như trên |
| `fsrs_stability` | NUMERIC(8,2) | | Mới | S |
| `fsrs_difficulty` | NUMERIC(4,2) | | Mới | D |
| `fsrs_state` | VARCHAR(10) | | Mới | `NEW`, `LEARNING`, `REVIEW`, `RELEARNING` |
| `last_review_at` | TIMESTAMP | | Mới | Mốc tính t trong R(t) |
| `typed_correct_count` | SMALLINT | NOT NULL, mặc định 0 | Mới | Số lần bài gõ đúng không gợi ý, tính tối đa 1 lần/ngày (điều kiện `MASTERED`) |
| `last_typed_correct_at` | TIMESTAMP | | Mới | Kiểm tra cách nhau ≥ 7 ngày |
| `usage_correct_count` | SMALLINT | NOT NULL, mặc định 0 | Mới | Số lần bài cách dùng đúng (điều kiện `PROFICIENT`) |
| `status_changed_at` | TIMESTAMP | | Mới | Lần đổi mức gần nhất (báo "cần ôn lại") |

### 7.5 `knowledge_states` (Mới) — năng lực Elo của học viên

| Cột | Kiểu | Ràng buộc | Thay đổi | Giải thích |
|---|---|---|---|---|
| `id` | BIGSERIAL | PK | Mới | |
| `student_id` | BIGINT | NOT NULL, FK `users` | Mới | |
| `kc_type` | VARCHAR(12) | NOT NULL | Mới | `GRAMMAR_POINT`, `SKILL` |
| `kc_key` | VARCHAR(50) | NOT NULL | Mới | Mã điểm ngữ pháp, hoặc `READING` / `LISTENING` |
| `rating` | NUMERIC(7,2) | NOT NULL | Mới | θ |
| `answer_count` | INTEGER | NOT NULL, mặc định 0 | Mới | Quyết định K và confidence |
| `last_answered_at` | TIMESTAMP | | Mới | |
| `updated_at` | TIMESTAMP | NOT NULL | Mới | |

Unique (`student_id`, `kc_type`, `kc_key`).

### 7.6 `item_difficulties` (Mới) — độ khó Elo của câu hỏi

| Cột | Kiểu | Ràng buộc | Thay đổi | Giải thích |
|---|---|---|---|---|
| `item_id` | BIGINT | PK, FK `skill_exercise_items` ON DELETE CASCADE | Mới | |
| `rating` | NUMERIC(7,2) | NOT NULL | Mới | d, khởi tạo theo CEFR của bài |
| `answer_count` | INTEGER | NOT NULL, mặc định 0 | Mới | |
| `updated_at` | TIMESTAMP | NOT NULL | Mới | |

### 7.7 `recommendation_events` (Mới) — nhật ký gợi ý

| Cột | Kiểu | Ràng buộc | Thay đổi | Giải thích |
|---|---|---|---|---|
| `id` | BIGSERIAL | PK | Mới | |
| `student_id` | BIGINT | NOT NULL | Mới | |
| `plan_item_id` | BIGINT | FK `today_plan_items` ON DELETE SET NULL | Mới | |
| `recommendation_id` | VARCHAR(64) | NOT NULL | Mới | Như §6.3 cũ |
| `type` | VARCHAR(30) | NOT NULL | Mới | |
| `target` | JSONB | NOT NULL | Mới | |
| `features` | JSONB | NOT NULL | Mới | `need`, `fit`, `effect`, `spacing`, `goal`, `roadmap`, `deadline`, `confidence` |
| `score` | NUMERIC(8,5) | NOT NULL | Mới | `density` (v2) hoặc điểm bandit |
| `propensity` | NUMERIC(5,4) | NOT NULL | Mới | Xác suất mục được chọn (mục 4.5) |
| `algorithm_version` | VARCHAR(20) | NOT NULL | Mới | `v1`, `v2`, `bandit`; cũng là nhóm A/B |
| `shown_at` | TIMESTAMP | NOT NULL | Mới | |
| `started_at` | TIMESTAMP | | Mới | |
| `completed_at` | TIMESTAMP | | Mới | |
| `mastery_before` | NUMERIC(5,2) | | Mới | Mastery của đối tượng lúc gợi ý |
| `mastery_after` | NUMERIC(5,2) | | Mới | Sau khi hoàn thành |
| `reward` | NUMERIC(5,4) | | Mới | Phần thưởng (mục 4.5); tính khi xong hoặc cuối ngày |
| `reward_applied_at` | TIMESTAMP | | Mới | Đã cộng vào mô hình bandit |

### 7.8 `bandit_models` (Mới) — mô hình giai đoạn 4

| Cột | Kiểu | Ràng buộc | Thay đổi | Giải thích |
|---|---|---|---|---|
| `id` | BIGSERIAL | PK | Mới | |
| `version` | VARCHAR(20) | NOT NULL, unique | Mới | Phiên bản mô hình |
| `feature_names` | JSONB | NOT NULL | Mới | Danh sách và thứ tự đặc trưng |
| `matrix_a` | JSONB | NOT NULL | Mới | Ma trận A (d × d) |
| `vector_b` | JSONB | NOT NULL | Mới | Vector b (d) |
| `noise` | NUMERIC(6,4) | NOT NULL | Mới | Hệ số v của Thompson sampling |
| `sample_count` | INTEGER | NOT NULL, mặc định 0 | Mới | Số phần thưởng đã học |
| `updated_at` | TIMESTAMP | NOT NULL | Mới | |

### 7.9 `today_plan_items` (Sửa — chỉ thêm cột)

| Cột | Kiểu | Thay đổi | Giải thích |
|---|---|---|---|
| (các cột hiện có) | | Có sẵn | Không đổi |
| `explanation` | VARCHAR(255) | Mới | Lời giải thích của Gemini |
| `explanation_revision` | INTEGER | Mới | `revision` của plan lúc sinh lời giải thích |

### 7.10 `weekly_reports` (Mới)

| Cột | Kiểu | Ràng buộc | Thay đổi | Giải thích |
|---|---|---|---|---|
| `id` | BIGSERIAL | PK | Mới | |
| `student_id` | BIGINT | NOT NULL, FK `users` | Mới | |
| `week_start` | DATE | NOT NULL | Mới | Thứ Hai |
| `metrics` | JSONB | NOT NULL | Mới | Số liệu đầu vào |
| `summary` | TEXT | | Mới | Phần lời của Gemini (null nếu lỗi) |
| `created_at` | TIMESTAMP | NOT NULL | Mới | |

Unique (`student_id`, `week_start`).

### 7.11 `learner_skill_state` (Sửa)

| Cột | Kiểu | Ràng buộc | Thay đổi | Giải thích |
|---|---|---|---|---|
| `id` | BIGSERIAL | PK | Có sẵn | |
| `student_id` | BIGINT | NOT NULL | Có sẵn | Unique (`student_id`, `skill`) |
| `skill` | VARCHAR | NOT NULL | Có sẵn | 6 kỹ năng |
| `cefr_level` | VARCHAR | | Có sẵn | |
| `source` | VARCHAR | | Có sẵn | `PLACEMENT` / `PRACTICE` |
| `mastery` | NUMERIC(5,2) | | Sửa | Tính theo mô hình của kỹ năng (cột `model`) thay cho trung bình trượt |
| `recent_score` | NUMERIC(5,2) | | Có sẵn | |
| `confidence` | NUMERIC(4,3) | | Sửa | Kalman: 1 − v / v₀; Elo: theo số câu đã trả lời; từ vựng: theo số từ đã ôn |
| `evidence_weight` | NUMERIC(8,3) | | Có sẵn | Giữ cho `v1`, bỏ sau khi chuyển hẳn |
| `evidence_count` | INTEGER | | Có sẵn | |
| `trend` | VARCHAR | | Sửa | Ngưỡng theo độ lệch chuẩn (mục 3.3) thay cho ±3 |
| `last_practiced_at` | TIMESTAMP | | Có sẵn | |
| `updated_at` | TIMESTAMP | | Có sẵn | |
| `version` | BIGINT | | Có sẵn | |
| `model` | VARCHAR(10) | NOT NULL, mặc định `EWMA` | Mới | `ELO` (ngữ pháp, đọc, nghe), `FSRS` (từ vựng), `KALMAN` (phát âm, nói), `EWMA` (cách cũ) |
| `estimate_variance` | NUMERIC(8,2) | | Mới | v của lọc Kalman |

### 7.12 Xóa tài khoản

Thêm các bảng `vocabulary_review_sessions`, `knowledge_states`, `recommendation_events`, `weekly_reports` vào `AccountDataPurgeService` (`vocabulary_review_words`, `vocabulary_review_answers` xóa theo cascade).

---

## 8. API

### 8.1 Ôn từ vựng (`STUDENT`, prefix `/api/v1/gamification`, cạnh API flashcard cũ)

| Method | Đường dẫn | Mô tả |
|---|---|---|
| POST | `/vocabulary-reviews/sessions` | Tạo phiên; body `{ words?: 1–20, topicId? }`; trả danh sách bài đã xếp xen kẽ, mỗi bài có `position`, `exerciseType`, `question`, `hintProvided`, `vocabularyIds` — **không kèm đáp án** |
| POST | `/vocabulary-reviews/sessions/{id}/exercises/{position}/hint` | Xin gợi ý (đánh dấu `hint_used`); trả nội dung gợi ý |
| POST | `/vocabulary-reviews/sessions/{id}/exercises/{position}` | Nộp `{ answer, responseMs }` (bài nối: `{ pairs: [{ vocabularyId, meaningId }] }`); trả `{ correct, expectedAnswer, xp, wordResults? }` — `wordResults` có khi đó là bài cuối của từ: `{ vocabularyId, rating, recallPct, statusBefore, statusAfter, nextReviewAt }` |
| POST | `/vocabulary-reviews/sessions/{id}/complete` | Kết thúc; trả tổng kết (từ nhớ, từ cần ôn lại, từ lên/xuống mức, XP) |
| POST | `/vocabulary-reviews/known/{vocabularyId}` | "Tôi biết từ này rồi": trả một bài `TYPE_FROM_MEANING` không gợi ý để kiểm tra |
| GET | `/vocabulary-reviews/words/{vocabularyId}/history` | Sở cứ của một từ: các lần ôn, dạng bài, đúng/sai, mức |

`/vocabulary-reviews/submit` (tự đánh giá) giữ đến khi app mới phát hành, đánh dấu deprecated, vẫn cập nhật FSRS. Cờ `adaptive.review.legacy-strict` (mặc định tắt): bật thì API cũ **không cho lên `MASTERED`/`PROFICIENT`** và XP tối đa như `GOOD` — chỉ bật khi đa số người dùng đã có app mới.

`LearningStatus` có thêm `PROFICIENT`: app cũ phải hiển thị được giá trị lạ (coi như `MASTERED`); ghi rõ trong changelog mobile.

`responseMs` do app gửi; server chặn giá trị phi lý (< 300 ms hoặc lớn hơn thời gian từ lúc phát câu hỏi).

### 8.2 Thay đổi API có sẵn (thêm trường)

| API | Thêm |
|---|---|
| `GET /recommendations/today` | Mỗi mục thêm `explanation` (có thể null lúc đầu), `reasonParams` có thêm `masteryPct`, `predictedCorrectPct`, `recall` |
| `GET /learner/profile` | `grammarPoints[]`: `{ code, name, masteryPct, answerCount }`; `vocabulary`: `{ averageRecallPct, countByStatus: { NEW, LEARNING, REVIEWING, MASTERED, PROFICIENT } }` |
| Danh sách / chi tiết từ của học viên | Mỗi từ thêm `recallPct` (độ nhớ hiện tại), `stabilityDays` |
| Lộ trình (`/roadmap/...`) | `adjustments[]`: `{ week, type: ADD_REVIEW / SKIPPABLE / BACKLOG / GOAL_CHANGED, reason }`; module có `skippable: true` |
| Khảo sát mục tiêu | Nhận thêm `goalText`; `POST /onboarding/goal/parse` trả bản phân tích để xác nhận |

Mới: `GET /learner/weekly-report?weekStart=` (`STUDENT`); `POST /roadmap/modules/{moduleKey}/skip-check` (kiểm tra nhanh 5 câu).

Sự kiện WebSocket mới: `today-plan.explained` `{ planDate, items: [{ id, explanation }] }`.

### 8.3 Quản trị

| Method | Đường dẫn | Mô tả |
|---|---|---|
| GET | `/admin/adaptive/review-calibration?from&to` | Tỉ lệ nhớ lần sau theo mức suy ra (mục 2.6), kèm đề xuất chỉnh ngưỡng và bảng độ khớp của FSRS — **đã làm** |
| GET | `/admin/adaptive/recommendation-metrics?from&to` | Chỉ số mục 4.6: tỉ lệ bắt đầu, hoàn thành, phần thưởng, mức tăng mastery theo loại; đường hoàn thành theo P dự đoán — **đã làm** |
| POST | `/admin/adaptive/ahp` | Tính trọng số ưu tiên từ ma trận so sánh cặp của giáo viên (mục 4.4), trả CR và giá trị cấu hình — **đã làm** |
| GET | `/admin/adaptive/recommendation-offline-eval?algorithm&from&to` | Đánh giá lại thuật toán bằng dữ liệu cũ (inverse propensity scoring) |
| GET | `/admin/adaptive/model-evaluation?from&to` | Kết quả kiểm chứng Elo và Kalman (mục 3.5): log-loss, RMSE, AUC, so với mốc, tham số được chọn — **đã làm**, tính khi gọi (chưa có job hằng tuần); chi tiết ở [adaptive_v2_parameters.md](adaptive_v2_parameters.md) §6 |

Ghi changelog mobile (`docs/mobile/changelog/mobile_changes_YYYY-MM-DD.md`) cho mọi thay đổi ở 8.1, 8.2.

---

## 9. Cấu hình

| Khóa | Mặc định | Giải thích |
|---|---|---|
| `adaptive.fsrs.desired-retention` | 0.9 | |
| `adaptive.fsrs.parameters` | Tham số mặc định FSRS-5 | Thay bằng tham số tối ưu khi đủ dữ liệu |
| `adaptive.review.slow-factor` | 2.0 | Mục 2.5 (cũng chỉnh được trong Cấu hình hệ thống) |
| `adaptive.review.fast-factor` | 0.7 | |
| `adaptive.review.min-answers-for-timing` | 10 | |
| `adaptive.review.session-words` | 12 | Số từ mỗi phiên |
| `adaptive.review.recall-bands` | 0.5, 0.8 | Ngưỡng R chọn số bài và gợi ý (mục 2.3) |
| `adaptive.review.level-stability-days` | 3, 21, 90 | Ngưỡng S của `LEARNING` / `MASTERED` / `PROFICIENT` (mục 2.7) |
| `adaptive.review.mastered-spacing-days` | 7 | Hai lần gõ đúng cách nhau tối thiểu |
| `adaptive.review.legacy-strict` | false | Mục 8.1 |
| `adaptive.elo.student-k` | α = 174, β = 0.05 | K(n) = α / (1 + β·n), điểm Elo; thay bằng kết quả tìm lưới (mục 3.5) |
| `adaptive.elo.item-k` | α = 87, β = 0.05 | Như trên, cho câu hỏi |
| `adaptive.elo.cefr-anchors` | 800, 950, 1100, 1250, 1400, 1550 | Độ khó khởi tạo A1–C2 |
| `adaptive.kalman.measurement-noise` | phát âm 100, nói 144 | r (phương sai); thay bằng giá trị ước lượng từ dữ liệu |
| `adaptive.kalman.process-noise-per-day` | 1.0 | q; thay bằng kết quả tìm lưới |
| `adaptive.kalman.initial-variance` | 400 | v₀ |
| `adaptive.learner.model` | `v2` | `v1` = trung bình trượt cũ, để so sánh hoặc quay lại |
| `adaptive.recommendation.target-correct` | 0.85 | P* (Wilson et al., 2019) |
| `adaptive.recommendation.fit-width` | 0.15 | σ |
| `adaptive.recommendation.weights.goal` / `roadmap` / `deadline` | Theo kết quả AHP | Mục 4.4 tầng 2; ghi kèm CR và ngày khảo sát |
| `adaptive.recommendation.effect` | 1.0 mọi loại | Thay bằng giá trị đo từ nhật ký (mục 4.4 tầng 3) |
| `adaptive.recommendation.ab-split` | `v2:100` | Tỉ lệ nhóm A/B, ví dụ `v1:20,v2:40,bandit:40` |
| `adaptive.recommendation.bandit.top-k` | 8 | Bandit chỉ chọn trong top-k của v2 |
| `adaptive.recommendation.bandit.noise` | 0.25 | Hệ số v |
| `adaptive.roadmap.weak-threshold` | 50 | Mục 5.2 |
| `adaptive.roadmap.skip-threshold` | 85 | |

---

## 10. Ngoài phạm vi

- Deep Knowledge Tracing, lọc cộng tác (cần dữ liệu lớn).
- Hồi quy logistic / LightGBM xếp hạng (khi có hàng nghìn–chục nghìn lượt gợi ý thật; bandit đã có ở giai đoạn 4).
- Dùng LLM để chọn bài, sinh lộ trình hoặc chấm câu trả lời.
- Chấm phát âm trong phiên ôn từ (để phiên bản sau).

---

## 11. Tiêu chí nghiệm thu

1. Không còn cách nào để từ lên `MASTERED` mà không có độ bền S ≥ 21 ngày và ít nhất 2 lần gõ đúng không gợi ý cách nhau ≥ 7 ngày; `PROFICIENT` cần thêm S ≥ 90 ngày và 2 bài cách dùng đúng.
2. Mỗi từ đến hạn có 1–3 bài theo độ nhớ (mục 2.3), bài của cùng một từ không đứng liền nhau; mỗi bài có một dòng `vocabulary_review_answers`, mỗi từ có một dòng `vocabulary_review_words`; FSRS cập nhật một lần cho mỗi từ mỗi phiên.
3. Từ đã thuộc mà ôn sai thì về `REVIEWING` và được báo cần ôn lại.
4. Đáp án không bao giờ nằm trong phản hồi tạo phiên; server chấm.
5. Gợi ý ngữ pháp chỉ ra đúng điểm ngữ pháp yếu (không còn chỉ "kỹ năng ngữ pháp"), kèm phần trăm nắm vững và phần trăm dự đoán làm đúng.
6. Học viên chưa có dữ liệu không bị coi là yếu ở mọi kỹ năng (confidence thấp kéo về trung tính).
7. Mỗi mục kế hoạch có lời giải thích (Gemini hoặc câu mẫu); Gemini lỗi thì kế hoạch vẫn dùng được.
8. Lộ trình tự thêm module ôn cho điểm ngữ pháp yếu và cho phép bỏ qua module đã vững; không đổi tuần đang học.
9. API quản trị trả được bảng hiệu chỉnh mức nhớ và chỉ số hiệu quả gợi ý theo phiên bản thuật toán.
10. Mỗi tham số của điểm gợi ý có nguồn gốc ghi trong tài liệu: từ mô hình (FSRS, Elo), từ tài liệu tham khảo (P*), từ AHP (kèm CR < 0,1) hoặc từ dữ liệu; không còn trọng số không rõ nguồn.
11. Có bộ mô phỏng học viên so sánh `v1`, `v2`, `bandit` và đồ thị kết quả.
12. Chuyển dữ liệu SM-2 → FSRS không làm mất lịch ôn của từ đang học.
13. Elo dự đoán câu tiếp theo tốt hơn hai mốc (tỉ lệ đúng trung bình của câu hỏi, của học viên) và Kalman dự đoán điểm lần sau tốt hơn trung bình trượt cũ trên dữ liệu kiểm tra; kết quả trả qua `/admin/adaptive/model-evaluation`.
14. Có kết quả nghiên cứu cắt bỏ trên bộ mô phỏng cho từng thừa số của công thức gợi ý.

---

## 12. Kế hoạch thực hiện

Chi tiết PR, lịch, cách bật tính năng, kiểm thử và rủi ro: [adaptive_v2_plan.md](adaptive_v2_plan.md).

| Giai đoạn | Nội dung | Ước lượng (ngày công) |
|---|---|---|
| 1. Sở cứ và mô hình | Ôn từ có kiểm tra, FSRS, Elo, Kalman, kiểm chứng mô hình, màn ôn từ trên app | ~11,75 |
| 2. Gợi ý có căn cứ | Công thức lợi ích kỳ vọng, AHP, nhật ký gợi ý, lời giải thích bằng Gemini | ~4 |
| 3. Lộ trình thích ứng | Điều chỉnh tuần kế tiếp, mục tiêu bằng lời, báo cáo tuần | ~4,5 |
| 4. Tự học từ kết quả | Bandit, bộ mô phỏng, nghiên cứu cắt bỏ, hồi quy logistic | ~7 |
| Chung | Kiểm thử tích hợp, changelog mobile, tài liệu | 2 |
