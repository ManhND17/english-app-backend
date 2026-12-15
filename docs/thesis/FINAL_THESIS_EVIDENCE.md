# Kiểm toán bằng chứng luận văn tốt nghiệp NexLingo

Ngày đối chiếu: **11/12/2026 (UTC+07)**. Phạm vi: mã nguồn hiện tại, migration, cấu hình, báo cáo cục bộ và dữ liệu GitHub đọc bằng `gh`. Chỉ tạo tài liệu này; không sửa ứng dụng, cấu hình, dữ liệu hoặc tài liệu có sẵn; không chạy lại toàn bộ test, thực nghiệm tốn tài nguyên hay gọi AI trả phí.

## 1. Quy ước và mốc mã nguồn

| Ký hiệu | Repository / nhánh tại thời điểm kiểm tra | Commit SHA đầy đủ |
|---|---|---|
| B | Backend — `ManhND17/english-app-backend`, `main` | `d3b3c27fde69f1f62f183f1bca99f43b11c898bd` |
| M | Mobile — `Dat271001/nexlingo`, `main-dev` | `4f18150fbfd375aeb8fab7f027815fa0871a48fa` |
| W | Web — `ManhND17/english-app-frontend`, `main` | `e855e631a5491cea08bdec88e38db478b995c773` |
| HB | Backend dùng trong hồ sơ thực nghiệm/test lịch sử | `ae35c4ce89b3d952ab7fbc22ea9caec899af30ec` |
| HM | Mobile dùng trong hồ sơ test lịch sử | `ee63a7755a04441417270a92be0cc06eaaddc1fa` |
| HW | Web dùng trong hồ sơ test lịch sử | `ce6d99e2a594b9ff8db491ed565aae1e5f09a8f9` |

Ba working tree sạch trước khi kiểm toán. Mốc HB/HM/HW được ghi trong `B:docs/thesis/testing/data/tong-hop.json:3` và `B:docs/thesis/experiments/00-summary.md:3`; không thay thế bằng SHA hiện tại khi trích kết quả lịch sử.

Để rút gọn bảng, nguồn có dạng `B/J/...java:70`, trong đó số cuối là **dòng bắt đầu bằng chứng**; tiền tố B/M/W xác định repository và SHA ở bảng trên:

- `J/` = `src/main/java/com/example/english_app/` trong B.
- `SQL/` = `src/main/resources/db/migration/` trong B.
- `X/` = `docs/thesis/experiments/` trong B; `T/` = `docs/thesis/testing/` trong B.
- Các đường dẫn còn lại tính từ gốc repository tương ứng. Log CI được dẫn bằng URL run, thời điểm và thông điệp thay cho số dòng không ổn định.

**VERIFIED**: có mã nguồn hoặc bằng chứng trực tiếp cho đúng phạm vi phát biểu. **PARTIAL**: mới kiểm chứng một phần hoặc chỉ trong điều kiện giới hạn. **NOT_VERIFIED**: chưa có bằng chứng đủ. **OUTDATED**: mô tả/kết quả có thật nhưng không phản ánh phiên bản hoặc phạm vi hiện tại. Kiểm chứng mã nguồn không đồng nghĩa kiểm chứng chất lượng thực tế, hiệu năng hay cấu hình đang chạy trên production.

## 2. Học liệu, số lượng và nguồn dữ liệu

### 2.1. Số đếm có thể tái kiểm tra

Không xác lập được kết nối database được cấp quyền cho phiên kiểm toán: cấu hình datasource dùng biến môi trường, phiên shell không có các biến kết nối tương ứng; không có Docker CLI để kiểm tra database cục bộ. **Không thực hiện truy vấn database.** Vì vậy, số lượng đang triển khai của cả mười nhóm dưới đây đều là **NOT_VERIFIED**. Nguồn giới hạn: `B:src/main/resources/application.yaml:5`. Không cộng các migration để suy ra tổng hiện hành vì có chống trùng, cập nhật, xóa và trạng thái xuất bản.

Phân bố trong bảng theo thứ tự **A1 / A2 / B1 / B2 / C1 / C2**; dấu `—` nghĩa là không có bằng chứng hoặc không áp dụng, không phải số 0.

| Nhóm | Số đếm xác minh trong tệp, không phải tổng DB | CEFR | Nguồn tại B | Trạng thái / đề xuất đưa vào luận văn |
|---|---|---|---|---|
| Từ vựng | 1.118 tuple ứng viên trong V96 | 153 / 206 / 350 / 250 / 151 / 8 | `SQL/V96__seed_100_topics_vocabulary.sql:112` | VERIFIED phạm vi seed; ghi rõ `WHERE NOT EXISTS` có thể làm số insert thực tế thấp hơn. |
| Chủ đề | 100 tuple trong V96 | 12 / 20 / 31 / 29 / 8 / 0 | `SQL/V96__seed_100_topics_vocabulary.sql:6` | VERIFIED seed; không coi là tổng chủ đề đang hoạt động. |
| Câu hỏi placement | 400 tuple bổ sung: 80 cho mỗi kỹ năng Vocabulary, Grammar, Reading, Listening, Pronunciation | Mỗi kỹ năng: 10 / 15 / 15 / 15 / 10 / 5; tổng: 50 / 75 / 75 / 75 / 50 / 25 | `SQL/V146__expand_placement_bank_vocabulary.sql:5`, V147/V148/V149/V150 cùng nhóm migration | VERIFIED lô bổ sung; số câu sẵn sàng sử dụng phải đếm theo điều kiện repository, không chỉ theo số bản ghi. |
| Bài ngữ pháp | 150 selector tạo bài trong V100 | 40 / 35 / 45 / 30 / 0 / 0 | `SQL/V100__seed_skill_exercises.sql:1` | VERIFIED seed; không gộp với 30 grammar point của corpus RAG. |
| Bài đọc | 150 selector tạo bài trong V100 | 30 / 35 / 35 / 30 / 20 / 0 | `SQL/V100__seed_skill_exercises.sql:10` | VERIFIED seed; chưa xác minh tổng PUBLISHED hiện hành. |
| Bài nghe | 150 selector tạo bài trong V100; được seed dưới trạng thái DRAFT, chờ audio/xuất bản | 30 / 35 / 35 / 30 / 20 / 0 | `SQL/V100__seed_skill_exercises.sql:1` | VERIFIED seed; OUTDATED nếu gọi toàn bộ 150 bài là học liệu đã dùng được. |
| Phát âm | 5 phoneme V8 + 39 phoneme V13; V74 có cấu hình đồng bộ bộ 44 IPA | Phoneme seed gộp: 22 / 16 / 5 / 1 / 0 / 0 | `SQL/V8__seed_ipa_data.sql:3`; `SQL/V13__update_ipa_and_admin.sql:21`; `SQL/V74__sync_44_ipa_names_and_isolated_audio.sql:1` | VERIFIED số mục âm trong seed; PARTIAL đối với “số bài phát âm”. Phoneme, từ ví dụ, minimal pair và câu hỏi placement là đơn vị khác nhau. |
| Kịch bản nói | V34 có 30 câu INSERT, V135 có 30 câu INSERT; 60 ứng viên trong hai lô | V34: 0 / 8 / 10 / 7 / 5 / 0; V135: 6 / 8 / 8 / 5 / 3 / 0 | `SQL/V34__speaking_scenario_library.sql:1`; `SQL/V135__speaking_scenarios_more.sql:1` | VERIFIED lô seed; không suy ra tổng kịch bản hệ thống/cá nhân hoặc số đã duyệt trên DB. |
| Tài liệu RAG | Chưa có số đếm tài liệu đang lưu/đã index | — | `J/service/tutor/KnowledgeRetriever.java:48`; `X/raw/corpus.jsonl:1` | NOT_VERIFIED tổng DB. Không gọi số dòng corpus là số tài liệu người dùng tải lên. |
| Knowledge chunks | Chưa có số đếm chunk hiện hành; corpus thực nghiệm có 1.148 dòng: 1.118 VOCABULARY + 30 GRAMMAR_POINT | Corpus không có trường CEFR riêng để thống kê trực tiếp | `X/raw/corpus.jsonl:1`; `X/reproduce/export_corpus.py:1`; `J/repository/tutor/KbChunkStore.java:29` | VERIFIED corpus lưu trữ; NOT_VERIFIED số chunk production. Phải phân biệt tài liệu nguồn, mục học liệu và chunk sau index. |

Phương pháp đếm: đọc tuple theo từng khối INSERT của V96; đọc selector `(skill, cefr)` trong V100; tuple `(cefr, skill)` trong V146–V150; INSERT và trường CEFR trong V34/V135; đọc JSONL corpus. Không chạy SQL seed. Một số migration cũ có dữ liệu bị thay đổi ở migration sau; số đếm trên chỉ chứng minh nội dung các lô được nêu tên.

### 2.2. Nguồn, giấy phép và kiểm duyệt

| Phát hiện xác minh | Nguồn / SHA | Trạng thái | Chỉnh hoặc bổ sung luận văn |
|---|---|---|---|
| Có pipeline tải CEFR-J, Octanove, IPA Dict và Kaikki/Wiktionary; có bộ chuyển đổi và lọc đầu vào. Đây là nguồn ngoài, khác nội dung tự biên soạn. | `B:tools/vocab-pipeline/vocab_pipeline/sources.py:15`, `:62`, `:137` | VERIFIED cơ chế; PARTIAL dữ liệu đã import | Ghi tên/version nguồn và trường được sử dụng. Mã tải dữ liệu không chứng minh mọi bản ghi hiện hành xuất phát từ nguồn đó. |
| Bảng nguồn khai báo CEFR-J 1.5 được dùng có trích dẫn; Octanove CC BY-SA 4.0; Wiktionary CC BY-SA 4.0/GFDL; IPA Dict MIT, kèm lưu ý nguồn CMUdict. | `B:SQL/V164__vocabulary_import_review.sql:18` | PARTIAL | Đây là điều kiện được ghi trong repository, chưa phải thẩm định độc lập giấy phép từng snapshot. Bổ sung bản LICENSE/đường dẫn phiên bản và nghĩa vụ ghi công/chia sẻ tương tự trước khi khẳng định quyền tái phân phối. |
| ARASAAC dùng cho ảnh minh họa; migration ghi **CC BY-NC-SA 4.0**, gán attribution riêng cho `imageUrl`. | `B:SQL/V168__vocabulary_arasaac_images.sql:4`, `:384` | VERIFIED khai báo; PARTIAL phạm vi quyền | Không viết “mọi nguồn đều cho phép khai thác thương mại”. Cần làm rõ điều kiện phi thương mại khi ứng dụng có gói trả phí; chưa kết luận vi phạm hoặc được miễn trừ. |
| CEFR-J Grammar/Core Inventory/English Grammar Profile dùng làm tham chiếu; EGP được khai báo tham chiếu phi thương mại. PROJECT_AUTHORED và AI_ASSISTED được phân biệt với nguồn ngoài. | `B:SQL/V165__content_provenance.sql:4`, `:23`; `B:SQL/V164__vocabulary_import_review.sql:18` | VERIFIED mô hình provenance; PARTIAL lịch sử biên soạn | Không mô tả toàn bộ bài tập như một dataset công khai đã được chứng nhận. Mục nội bộ/AI hỗ trợ phải nêu quy trình duyệt và giới hạn bằng chứng. |
| Từ vựng có DRAFT/PENDING_REVIEW/PUBLISHED/REJECTED; JSONL được validate lại ở Backend, xử lý nền thành từ chờ duyệt. | `B:SQL/V164__vocabulary_import_review.sql:4`; `B:J/service/vocabulary/importing/VocabularyImportService.java:55`; `B:tools/vocab-pipeline/vocab_pipeline/validate.py:24` | VERIFIED | Nêu kiểm tra cấu trúc, CEFR, nguồn attribution và trạng thái duyệt; không suy thành “100% nội dung chính xác về sư phạm”. |
| V96 chống trùng không phân biệt hoa/thường; V100 chống trùng theo kỹ năng/tiêu đề; provenance được lưu theo trường. | `B:SQL/V96__seed_100_topics_vocabulary.sql:110`, `:1343`; `B:SQL/V100__seed_skill_exercises.sql:1`; `B:SQL/V165__content_provenance.sql:14` | VERIFIED | Mô tả chuẩn hóa/chống trùng và khả năng truy nguồn; tổng DB, số đã duyệt và tỷ lệ lỗi vẫn cần thống kê độc lập. |

## 3. Học tập thích ứng

| Thành phần / kết quả kiểm chứng | Nguồn / SHA | Trạng thái | Chỉnh hoặc bổ sung luận văn |
|---|---|---|---|
| Khảo sát đọc learningGoal, focusSkills, dailyStudyMinutes, otherGoalText; hỗ trợ mục đích legacy và fallback GENERAL. | `B:J/service/onboarding/GoalSurveyParser.java:25`, `:176` | VERIFIED | Trình bày như dữ liệu đầu vào có cấu trúc; không coi là suy luận tâm lý người học bằng AI. |
| Placement mặc định 20 câu, blueprint luân phiên 5 kỹ năng; final mặc định 25 câu. Tương ứng 4 và 5 câu/kỹ năng nếu hoàn tất; Speaking không là một nhánh riêng trong blueprint này. | `B:J/service/assessment/CatSessionService.java:55`; `B:J/service/assessment/CatScoreCalculator.java:27`; `B:src/main/resources/application.yaml:104` | VERIFIED cấu hình mặc định | Phân biệt 5 kỹ năng assessment với mô hình hồ sơ 6 kỹ năng; cấu hình final có thể đổi bằng môi trường. Không gọi đây là chứng chỉ CEFR chuẩn hóa. |
| Mặc định phiên mới BAYES_1PL; phiên ghi modelVersion. IRT 1PL áp dụng Vocabulary/Grammar/Reading/Listening, posterior trên lưới 300–2060, bước 8, prior Gaussian 950±300; EAP và SD; chọn MEPV. | `B:J/config/AdaptiveAssessmentProperties.java:28`; `B:J/service/assessment/cat/BayesCat.java:10`; `B:J/service/assessment/CatSessionService.java:429` | VERIFIED | Nêu đúng Rasch trên thang Elo: `P=1/(1+10^((b−θ)/400))`. Không mô tả IRT 2PL/3PL hoặc tham số đã hiệu chuẩn bằng mẫu người học thật. |
| CEFR Bayes lấy band có khối lượng hậu nghiệm lớn nhất và chặn mức vượt quá bằng chứng; độ khó ưu tiên giá trị đã lưu, thiếu thì dùng anchor CEFR. Dừng theo số câu cấu hình, không có bằng chứng về dừng sớm theo SD trong luồng này. | `B:J/service/assessment/CatScoreCalculator.java:85`, `:112`; `B:J/service/assessment/CatSessionService.java:137` | VERIFIED | Phân biệt ước lượng liên tục, band CEFR và điểm hiển thị. Bỏ mô tả “tự dừng khi đủ độ tin cậy” nếu dùng cho luồng hiện tại. |
| Pronunciation vẫn dùng điểm Azure và Staircase; điểm ≥60 được xem là đạt để tăng một bậc, ngược lại giảm một bậc; khởi đầu A2. Overall CEFR được tính từ median các kỹ năng. | `B:J/service/assessment/CatSessionService.java:276`; `B:J/service/assessment/CatScoreCalculator.java:31`, `:200`, `:235` | VERIFIED | OUTDATED nếu viết “mọi kỹ năng đều dùng Bayes” hoặc “toàn bộ placement chỉ dùng Staircase”. |
| Learner model nhận placement/final/practice qua learning event. Elo cập nhật năng lực và độ khó từ kết quả bài; Kalman một chiều dùng cho phát âm/nói; mastery từ vựng được làm mới riêng. | `B:J/service/adaptive/learner/LearnerModelConsumer.java:32`; `B:J/service/adaptive/learner/LearnerProfileService.java:124`; `B:J/service/adaptive/learner/SkillMasteryModels.java:70`, `:133` | VERIFIED | Không đồng nhất recent score, mastery, confidence và CEFR. Mô tả rõ kỹ năng nào dùng mô hình nào. |
| Elo: K giảm theo số đáp án, cập nhật người học và item đối chiều; Kalman tăng phương sai theo thời gian, gain phụ thuộc nhiễu đo, mean bị chặn 0–100. | `B:J/service/adaptive/model/Elo.java:12`; `B:J/service/adaptive/model/Kalman.java:16` | VERIFIED | Có triển khai toán học; tính ưu việt với người học thật chưa được chứng minh. |
| FSRS có 19 trọng số, stability/difficulty, retrievability và interval từ desiredRetention; chặn khoảng ôn tối thiểu/tối đa. | `B:J/service/adaptive/model/Fsrs.java:22`, `:69`, `:74` | VERIFIED | “Mục tiêu retention” là tham số, không phải tỷ lệ ghi nhớ đã đo. Không khẳng định mô hình đã được huấn luyện cá nhân từ dữ liệu thật nếu chưa có log fit. |
| Roadmap được lắp ghép từ chủ đề và học liệu, theo CEFR/khảo sát/options; fallback chọn chủ đề rộng hơn khi thiếu, loại milestone rỗng và lập ngày học. Không phải LLM tự sinh tùy ý chương trình. | `B:J/service/onboarding/RoadmapGenerationService.java:78`, `:112`, `:198` | VERIFIED | Viết “cá nhân hóa bằng quy tắc và dữ liệu học liệu”; tách khỏi AI diễn đạt phản hồi. |
| Tiến độ tính từ nội dung đã hoàn tất; chặng kế tiếp dựa vào hoàn thành các chặng trước; module hoàn tất khi số mục đạt tổng. | `B:J/service/adaptive/roadmap/RoadmapProgressService.java:218`, `:259`, `:434` | VERIFIED | Không mô tả mở chặng chỉ vì đã hết một tuần lịch hoặc chỉ vì mở màn hình. |
| Final assessment kiểm tra event ROADMAP_COMPLETED theo roadmap version, chặn đã thi/đã có báo cáo; có đường skip; lưu điểm và tạo feedback PENDING→READY. | `B:J/service/assessment/FinalTestService.java:185`, `:250`; `B:J/service/assessment/FinalAssessmentServiceImpl.java:51` | VERIFIED | Phân biệt “hoàn tất lộ trình”, “đủ điều kiện final”, “thi”, “bỏ qua” và “báo cáo sẵn sàng”. |
| RecommendationScore có dạng `need × fit × effect × spacing × priority / max(1,minutes)`; fit Gaussian quanh xác suất đúng mục tiêu; priority gồm goal/roadmap/deadline; có giảm điểm lặp kỹ năng. | `B:J/service/adaptive/recommendation/RecommendationScorer.java:118`, `:134`; `B:J/config/AdaptiveRecommendationProperties.java:63` | VERIFIED | Không viết thành tổng tuyến tính AHP bốn tiêu chí. Mặc định targetCorrect=.85, fitWidth=.15, diversity=.7; không phải tham số tối ưu đã xác nhận ngoài thực nghiệm. |
| Lựa chọn ưu tiên nhiệm vụ khẩn, phần roadmap, ôn từ và ứng viên thường; đa dạng ít nhất hai kỹ năng khi khả thi. Mục khẩn và bài roadmap đầu tiên có ngoại lệ ngân sách. | `B:J/service/adaptive/recommendation/RecommendationScorer.java:31`, `:51`, `:165` | VERIFIED | Không bảo đảm mọi kế hoạch luôn ≤ budget. Kết quả không vượt ngân sách trong fixture thường không bao phủ ngoại lệ khẩn cấp. |
| AHP gộp ma trận bằng trung bình nhân, lấy eigenvector chính, kiểm CR<.1. API trả trọng số tương đối với NEED và gợi ý biến cấu hình, không ghi trực tiếp trọng số runtime. Runtime mặc định goal/roadmap/deadline đều 1.0. | `B:J/service/adaptive/evaluation/Ahp.java:8`, `:72`, `:100`; `B:J/service/adaptive/evaluation/AdaptiveEvaluationService.java:227`; `B:J/config/AdaptiveRecommendationProperties.java:100` | VERIFIED cơ chế; NOT_VERIFIED đã áp dụng ma trận chuyên gia | Bỏ khẳng định “AHP tự động cập nhật hệ gợi ý” hoặc “trọng số được chuyên gia xác nhận” khi chưa có ma trận và bản ghi cấu hình triển khai. |

## 4. Tích hợp AI và giới hạn kiểm chứng

| Kết quả kiểm chứng | Nguồn / SHA | Trạng thái | Chỉnh hoặc bổ sung luận văn |
|---|---|---|---|
| Tutor có cờ enabled mặc định false; answer/embedding provider mặc định OpenAI-compatible, cấu hình Gemini thay thế. Model mặc định gpt-4.1-mini/text-embedding-3-small; nhánh Gemini gemini-3.5-flash/gemini-embedding-001; dimension cấu hình 768. | `B:J/config/TutorProperties.java:24`, `:118`; `B:src/main/resources/application.yaml:419` | VERIFIED cấu hình; NOT_VERIFIED provider/model runtime | Tách “hỗ trợ”, “giá trị mặc định trong repo” và “dịch vụ thực tế đang dùng”. Tên model trong config chưa chứng minh endpoint hoạt động. |
| Embedding gọi API ngoài, có batch/timeout/retry. Retriever kết hợp vector và keyword, RRF với k=60; có CEFR boost, quan hệ ngữ pháp và giới hạn nguồn theo quyền. Lỗi embedding có thể chuyển keyword-only. | `B:J/service/tutor/EmbeddingClient.java:48`; `B:J/repository/tutor/KbChunkStore.java:29`, `:157`; `B:J/service/tutor/KnowledgeRetriever.java:48`, `:94` | VERIFIED | Đây là thuật toán retrieval nội bộ kết hợp dịch vụ embedding; không gọi là tự huấn luyện foundation model. |
| Output verifier lọc số citation không hợp lệ và action không trỏ đến nguồn/đích được phép. | `B:J/service/tutor/TutorAnswerVerifier.java:19`, `:65`, `:111` | VERIFIED | Không suy ra phát hiện mọi hallucination hoặc xác minh chân lý ngữ nghĩa. Citation hợp lệ về ID chưa chắc nội dung trả lời đúng. |
| Speaking STT mặc định Azure; có fallback Gemini và xác thực WAV/chunk/header; pronunciation assessment gọi Azure; TTS có các giọng Azure US/UK. | `B:J/service/speaking/SpeakingTranscriber.java:56`, `:92`; `B:J/service/audio/AzureAudioAnalysisService.java:69`, `:145`; `B:J/service/audio/AzureTtsService.java:22`; `B:src/main/resources/application.yaml:332` | VERIFIED mã tích hợp; PARTIAL hoạt động đầu cuối | Không gán kết quả Whisper cục bộ cho Azure/Gemini. Chưa có runtime iOS/Android được kiểm tra trong audit này. |
| Worker lưu trạng thái job/turn và giới hạn retry; INPUT audio rỗng/hỏng hoặc không có giọng nói được SKIPPED, không lặp mãi; lỗi terminal có FAILED/EVALUATION_FAILED. | `B:J/service/speaking/SpeakingWorker.java:70`; `B:J/service/speaking/SpeakingStore.java:541`, `:583` | VERIFIED cơ chế | Mô tả phục hồi có giới hạn; không khẳng định mọi lỗi provider đều được fallback thành công. |
| Mobile Speaking có tổng ngân sách chờ không bị heartbeat gia hạn, kiểm generation/lifecycle, reconcile và xử lý skipped/failed/report. | `M:lib/features/speaking/presentation/bloc/speaking_session_cubit.dart:1080`, `:1122`, `:1222` | VERIFIED mã; PARTIAL tương thích thiết bị | Có cơ chế chống treo trạng thái; vẫn cần xác nhận mic, audio route, vòng đời và mạng trên iPhone thật. Test Flutter không thay thế kiểm tra này. |
| Phản hồi final dựa trên số liệu đã tính; validate output, giới hạn số lần thử và fallback template, giữ report READY idempotent. | `B:J/service/assessment/FinalFeedbackService.java:29`, `:67`, `:103` | VERIFIED | AI diễn đạt/giải thích; không phải AI tùy ý thay đổi điểm hay thuật toán đánh giá. |
| Comment STT ghi “well under half the time” và “a turn never fails because of the provider”, nhưng mã vẫn có đường lỗi và retry terminal. | `B:J/service/speaking/SpeakingTranscriber.java:22`; `B:J/service/speaking/SpeakingStore.java:555` | OUTDATED / NOT_VERIFIED hiệu năng | Không dùng comment này làm kết quả thực nghiệm hoặc bảo đảm vận hành. Không sửa mã trong audit. |

## 5. Test: hiện tại và lịch sử

### 5.1. Kết quả mới nhất có bằng chứng

Tổng = đạt + thất bại assertion + lỗi thực thi + bỏ qua. “CI thành công” không có nghĩa mọi test đều thực thi. Thời gian trong bảng CI là UTC để khớp log gốc.

| Repository / commit | Thời gian bằng chứng | Tổng | Đạt | Fail | Error | Skip | Nguồn / trạng thái / cách trích |
|---|---|---:|---:|---:|---:|---:|---|
| B — d3b3c27fde69f1f62f183f1bca99f43b11c898bd | 11/12/2026 04:15:18Z, summary Maven | 2.016 | 2.004 | 0 | 0 | 12 | [Run 48711348234](https://github.com/ManhND17/english-app-backend/actions/runs/48711348234), job test, `Tests run: 2016...Skipped: 12`. VERIFIED full Maven verify theo cấu hình CI. Ghi cả 12 skip trong mẫu số. |
| M — 4f18150fbfd375aeb8fab7f027815fa0871a48fa | 11/12/2026 11:42:46Z, kết thúc Flutter tests | 3.727 | 3.727 | 0 | 0 | 0 | [Run 48773579025](https://github.com/Dat271001/nexlingo/actions/runs/48773579025). VERIFIED: log `Test impact: full (0 selected)` lúc 11:29:53Z và `+3727: All tests passed!`; không có bộ đếm skip trong log test. |
| M staging — 3d233d47a641043080f5cc5248e83f79a75bdd80 | 11/12/2026 11:58:18Z | 3.727 | 3.727 | 0 | 0 | 0 | [Run 48776147625](https://github.com/Dat271001/nexlingo/actions/runs/48776147625). VERIFIED kết quả log full suite trên staging; SHA khác working tree M, không gán nhầm. |
| W — e855e631a5491cea08bdec88e38db478b995c773 | Kiểm tra ngày 11/12/2026 | — | — | — | — | — | `W:package.json:6`; GitHub Actions run list rỗng, không có workflow và test script trong repository. NOT_VERIFIED bộ test chức năng đầy đủ; không báo “0 lỗi/100% pass”. |
| Backend Surefire cục bộ, SHA của lượt chạy chưa xác lập | Artifact hiện có ngày audit; không có timestamp suite đủ để gán một lượt chạy | 2.008 | 1.995 | 0 | 1 | 12 | `B:target/surefire-reports/` (309 XML). PARTIAL: thư mục có thể trộn báo cáo cũ, không coi là full suite hiện tại hay ghi đè kết quả CI. |

**12 test Backend bị skip có căn cứ cụ thể**, không bị loại khỏi tổng:

| Suite | Skip | Nguồn / điều kiện | Trạng thái và đề xuất |
|---|---:|---|---|
| TutorEvalGradeTest / TutorEvalLiveRunTest | 1 + 1 | `B:src/test/java/com/example/english_app/service/tutor/eval/TutorEvalGradeTest.java:16`; `TutorEvalLiveRunTest.java:42` — bật bằng system property | VERIFIED skip có điều kiện; CI không xác nhận AI live/chấm thủ công. |
| SpeakingStorePostgresTest | 7 | `B:src/test/java/com/example/english_app/service/speaking/SpeakingStorePostgresTest.java:38` — cần biến DB Speaking riêng | VERIFIED; CI pass chưa chứng minh nhóm tích hợp này đã chạy. |
| Module4PostgresIntegrationTest | 2 | `B:src/test/java/com/example/english_app/integration/Module4PostgresIntegrationTest.java:26` — cần MODULE4_TEST_JDBC_URL | VERIFIED; phân biệt các PostgreSQL integration test đang bật với suite này đang skip. |
| LeaderboardLoadPostgresIntegrationTest | 1 | `B:src/test/java/com/example/english_app/integration/LeaderboardLoadPostgresIntegrationTest.java:48` — cờ load test và DB | VERIFIED; không suy kết quả tải từ CI thường. |

Lỗi Surefire cục bộ thuộc `OnboardingPostgresIntegrationTest.databaseRejectsDuplicateAnswerAndConcurrentPronunciationClaims`: `DuplicateKeyException` do constraint chỉ cho một placement session active theo `(student_id,purpose)`. Nguồn: `B:target/surefire-reports/TEST-com.example.english_app.service.onboarding.OnboardingPostgresIntegrationTest.xml:1`. **PARTIAL**: thấy xung đột dữ liệu fixture/lượt chạy; chưa tái hiện ở commit hiện tại, CI hiện tại không có lỗi này. Không đưa mã định danh người học vào luận văn.

### 5.2. Lượt chạy lịch sử không được thay thế bằng kết quả mới

| Lượt chạy / SHA | Ngày giờ UTC+07 | Tổng / đạt / fail / error / skip | Bằng chứng | Kết luận sử dụng |
|---|---|---|---|---|
| Backend verify — HB | 03/12/2026 11:40–11:53 | 1.801 / 1.790 / 1 / 8 / 2 | `B:T/data/tong-hop.json:25`, `:91`; `B:T/nhat-ky/backend-verify.txt:1` | VERIFIED lịch sử, build thất bại. Không thay mẫu số bằng số test pass. |
| Backend tổng hợp sau chạy bổ sung — HB | 03/12/2026 | 1.801 / 1.792 / 1 / 8 / 0 | `B:T/data/tong-hop.json:8`, `:33` | PARTIAL như một tổng hợp nhiều lượt; không gọi là một lượt Maven full suite xanh. |
| Mobile lần đầu — HM | 03/12/2026 11:47–12:03 | 3.654 / 3.645 / 9 không đạt / 0 skip | `B:T/data/tong-hop.json:1`; `B:T/nhat-ky/flutter-machine.zip` | VERIFIED lịch sử; giữ 9 ca không đạt trong báo cáo. Log Flutter không được tự quy đổi sang phân loại exception/assertion của Maven. |
| Mobile full rerun — HM | 03/12/2026 13:51–14:00 | 3.654 / 3.654 / 0 / 0 / 0 | `B:T/data/tong-hop.json:1`; `B:T/nhat-ky/flutter-machine.zip` | VERIFIED lịch sử; tách rerun khỏi lượt đầu. |
| Web — HW | 03/12/2026 11:42–11:44 | Không có số functional tests | `B:T/nhat-ky/web-lint.txt:1`; `B:T/nhat-ky/web-build.txt:1` | VERIFIED lint/build đã chạy; NOT_VERIFIED test chức năng. |

Chi tiết lỗi Backend lịch sử trong `B:T/data/ca-khong-dat-hoac-bo-qua.csv:1`: fixture SQL của Module4 không khớp cấu trúc, nhóm Speaking gặp thiếu cột `content_scope`, và một assertion seed mong tên tiếng Việt khác dữ liệu thực tế. Đây là bằng chứng lỗi tại HB; không tự động quy thành lỗi production hiện tại. Các con số 1.801/3.654 là **OUTDATED nếu dùng để mô tả full suite B/M hiện tại**.

## 6. Thực nghiệm và khả năng tái lập

Các kết quả dưới đây thuộc hồ sơ lịch sử HB/HM/HW, lưu tại B hiện tại. Có script, raw data, báo cáo và manifest; **không chạy lại mô hình hoặc gọi nhà cung cấp AI trong audit**. Không có bằng chứng đánh giá trên người học thật hoặc thử nghiệm ngẫu nhiên về hiệu quả học tập.

| Thực nghiệm / dữ liệu / baseline | Kết quả lưu trữ đã đối chiếu | Nguồn B (snapshot lịch sử HB) | Trạng thái và giới hạn cần ghi |
|---|---|---|---|
| CAT: ngân hàng mô phỏng 48 câu, 4 kịch bản, 5 seed; Bayes vs Staircase | N=120/seed, 4 câu, sinh đúng 1PL: RMSE 161,5±14,8 vs 209,5±19,7; đúng CEFR 52,3% vs 47,8%. Kịch bản kết hợp: RMSE 239,2 vs 244,3, chênh nhỏ hơn. | `X/01-cat.md:3`, `:21`; `X/raw/cat.csv:1`; `X/reproduce/AdaptiveBenchTest.java:1` | VERIFIED kết quả mô phỏng lưu trữ; PARTIAL giá trị bên ngoài. Không suy ra chứng nhận CEFR hay độ chính xác với người thật. |
| Elo/Kalman: 5 seed độc lập; Elo 8.000 phản hồi/seed, tách theo thời gian; Kalman người học/chuỗi điểm tổng hợp | Elo tuned log-loss .567, AUC .778; default .570/.776. Pronunciation: EWMA RMSE 10,855, Kalman tuned 10,870; Speaking: 12,779 vs 12,748. | `X/02-elo-kalman.md:5`, `:19`; `X/raw/prediction.csv:1`; `X/raw/tuning.csv:1` | VERIFIED archive; không khẳng định Kalman luôn tốt hơn EWMA. Dữ liệu mô phỏng, tham số tuned khác mặc định runtime. |
| FSRS vs Fixed7: 750 thẻ, 5 seed, 90 ngày | FSRS 5.572 lượt, P nhớ ngày 90 là 73,53%; Fixed7 9.000 lượt, 90,82%. Số lượt ôn không bằng nhau. Kiểm tra calibration GOOD: dự đoán 89,96% nhưng thực tế mô phỏng 69,05%. | `X/03-fsrs.md:3`, `:11`, `:83`; `X/raw/fsrs-final.csv:1`; `X/raw/fsrs-probes.csv:1` | VERIFIED archive; không chọn riêng chỉ số tiết kiệm lượt ôn để tuyên bố vượt trội. So sánh matched-count còn khác số ngày, HARD/EASY thiếu dữ liệu. |
| Roadmap/recommendation: 576 tình huống mỗi phương pháp, neutral vs personalized | Weak-skill match 25% vs 100%; fixture thường không vượt budget. Kiểm tra tuần 480 tổ hợp: priority coverage 62,5% vs 100%. | `X/04-roadmap-recommendation.md:5`, `:36`; `X/raw/planning.csv:1`; `X/raw/weekly.csv:1` | VERIFIED hành vi trên fixture; không đo learning gain. Không bao phủ mọi trường hợp ưu tiên khẩn của scorer hiện tại. |
| AHP: ma trận tổng hợp, trọng số chuẩn .4/.3/.2/.1; 40 dòng kết quả | Không nhiễu khôi phục đúng trọng số, CR=0; mức nhiễu lớn có trường hợp không đạt CR. | `X/05-ahp.md:3`, `:9`; `X/raw/ahp.csv:1` | VERIFIED kiểm thử thuật toán; NOT_VERIFIED khảo sát chuyên gia. Không gọi ma trận giả lập là ý kiến giảng viên thực tế. |
| RAG retrieval: 76 ca × 6 biến thể=456 tổ hợp; 24 loại theo thiết kế, 432 thực thi; 57 TEST, 19 TUNING | M2 vector Recall@5=.735/MRR=.640, N=34; M3 hybrid .765/.660, N=34; M6 thêm ngữ cảnh .829/.727, N=35. | `X/06-rag.md:3`, `:24`; `X/raw/retrieval.jsonl:1`; `X/raw/rag/results.json:1` | VERIFIED archive; phải nêu mẫu số khác nhau, tiêu chí ca hợp lệ và tập TEST/TUNING. Không gọi 456 là số retrieval đã thực thi. |
| RAG generation: Qwen2.5-0.5B GGUF Q4_K_M cục bộ, 64 token, seed 71; embedding MiniLM | 324 lượt TEST: 1 lỗi và 34 output rỗng, không được bỏ khỏi mẫu số. M6 có citation 13/52 output thành công; metric đúng nguồn trên tập con 6/9 không phải answer accuracy chung. | `X/06-rag.md:43`, `:47`; `X/reproduce/README.md:19`; `X/raw/rag/results.json:1` | VERIFIED archive; PARTIAL chất lượng ngữ nghĩa, chưa có điểm người chấm. Không gán kết quả cho model Azure/OpenAI/Gemini cấu hình hiện nay. |
| STT: 24 WAV tổng hợp, hai giọng, clean/noise SNR5; Whisper tiny.en cục bộ | 48 lượt nhận dạng; pooled WER clean 3/158=1,90%, noise 8/158=5,06%; bootstrap theo cụm cho chênh lệch có CI [0;7,59]. | `X/07-speaking-feedback.md:3`, `:16`; `X/raw/asr.csv:1`; `X/reproduce/asr.py:1` | VERIFIED archive; không phải phát âm người Việt/iPhone thực tế và không phải Azure STT benchmark. |
| Acoustic: 72 tín hiệu tổng hợp 2 giây, mono16k; pitch/silence/noise có ground truth | Pitch MAE khoảng 90,21 Hz; pause clean đúng 18/18, noise 0/18. | `X/07-speaking-feedback.md:20`, `:24`; `X/raw/acoustic.csv:1`; `X/reproduce/SpeechBenchTest.java:1` | VERIFIED, có kết quả yếu. Phải giữ kết quả nhiễu trong báo cáo; không tuyên bố đo ngữ điệu chính xác với âm thanh thực. |
| Feedback nói: 24 lần sinh, hai loại goal/turn | Goal 0/12 hợp lệ, turn 1/12; tổng 1/24 qua validator, 23/24 không qua/lỗi, gồm 1 timeout. | `X/07-speaking-feedback.md:37`; `X/raw/speaking-feedback.json:1` | VERIFIED archive; validator đo hợp lệ cấu trúc/quy tắc, không chứng minh đúng nội dung. Không bỏ timeout hoặc chỉ báo kết quả 1 ca thành công. |

### 6.1. Kiểm tra tái lập trong phiên audit

| Kiểm tra | Bằng chứng / kết quả | Trạng thái / đề xuất |
|---|---|---|
| Môi trường, model và lệnh tái lập được ghi lại | `B:X/reproduce/README.md:11`, `:19`, `:38`: Java21, Maven3.9.11, Python3.12, PostgreSQL16.14/pgvector0.8.3; model revision được ghi. | VERIFIED mô tả môi trường lịch sử; không đồng nhất PostgreSQL CI17 hoặc production. Script benchmark trên bản sao không phải quy trình CI chuẩn. |
| Repeat số học lịch sử | `B:X/raw/numeric-repeat.json:1`: 11 bảng báo match; latency CAT bị loại khỏi phép so sánh. | VERIFIED bản ghi lịch sử; PARTIAL tái lập hiện tại, chưa chạy lại các benchmark. |
| Chạy verifier nhẹ, chỉ đọc | `python -B docs/thesis/experiments/reproduce/verify.py docs/thesis/experiments`; `B:X/reproduce/verify.py:79` dừng ở `checksum 09-limitations-and-manual-tasks.md`, exit 1. | VERIFIED kiểm tra **không pass** trên checkout hiện tại. Không mô tả gói bằng chứng là đã xác minh toàn vẹn hoàn toàn. |
| Đối chiếu riêng manifest SHA-256 | `B:X/raw/sha256-manifest.csv:1`: 142 tệp; 38 khác byte trên checkout. Chuẩn hóa CRLF→LF giải thích 36; còn 2 tệp khác nội dung: `raw/manual/rag.csv`, `raw/rag/grading-sheet.csv`. | VERIFIED kiểm tra chỉ đọc; cần tái xuất manifest có kiểm soát sau khi xác định thay đổi. Audit không sửa archive/manifest. |
| Chấm thủ công RAG | `B:X/raw/manual/rag.csv:1`: 578 dòng, các cột dung_noi_dung/co_can_cu/phu_hop_trinh_do chưa có điểm; `B:X/raw/rag/grading-sheet.csv:1`: 431 dòng, correct/faithful/cefr_ok đều trống. | VERIFIED chưa có điểm trong các phiếu này; NOT_VERIFIED chất lượng do chuyên gia đánh giá. Trường người chấm được điền không đồng nghĩa đã chấm. |

## 7. Kiến trúc và yêu cầu phi chức năng

| Cơ chế đã thấy | Nguồn / SHA | Trạng thái | Giới hạn và nội dung nên ghi |
|---|---|---|---|
| Backend Spring Security OAuth2/JWT, method security và phân quyền endpoint; các endpoint công khai được khai báo riêng; CSRF bị tắt trong chain API. | `B:J/security/config/SecurityConfig.java:50`, `:73`, `:85` | VERIFIED cấu hình | Không suy ra đã pentest, bảo mật tuyệt đối hoặc mọi endpoint công khai đều không có kiểm tra riêng. Cần đánh giá thực tế nếu muốn đưa chỉ số an toàn. |
| Mobile lưu token qua SecureTokenStorage; account switch/logout xóa cache và dữ liệu phiên liên quan. | `M:lib/core/storage/secure_storage_service.dart:8`; `M:lib/app/di/modules/network_module.dart:248` | VERIFIED | Mô tả cơ chế lưu trữ của nền tảng; không khẳng định toàn bộ dữ liệu/cache đều được mã hóa đầu cuối. |
| Web lưu access/refresh token trong localStorage, refresh single-flight và gắn Bearer header. | `W:src/lib/api.ts:43`, `:51`, `:74`, `:104` | VERIFIED | Không viết Web dùng HttpOnly cookie hoặc được bảo vệ tuyệt đối trước XSS. Route/menu theo role là UI, không thay quyền Backend. |
| Placement có transaction, assignment check, submissionId/requestHash replay và lỗi khi tái dùng key với payload khác; final start/skip khóa theo người học. | `B:J/service/assessment/CatSessionService.java:46`, `:477`; `B:J/service/assessment/FinalTestService.java:95`, `:185` | VERIFIED | Nêu idempotency đúng phạm vi thao tác; không tuyên bố mọi API exactly-once. |
| Event queue dùng PostgreSQL `FOR UPDATE SKIP LOCKED`, claim/correlation, retry và thu hồi job kẹt; Speaking có lease và tái sử dụng text khi TTS lỗi. | `B:J/repository/adaptive/LearningEventQueueStore.java:18`, `:104`, `:126`; `B:J/service/speaking/SpeakingWorker.java:109`, `:130` | VERIFIED | Đây là cơ chế bất đồng bộ/khôi phục; chưa có bằng chứng chịu tải hoặc chống mất dữ liệu trong mọi tình huống sự cố. |
| Mobile SWR cache theo tài khoản, có freshness/in-flight/epoch và giới hạn bản ghi persist; Tutor có TTL snapshot và giới hạn thời gian gọi embedding. | `M:lib/core/cache/swr_cache.dart:33`, `:99`, `:143`; `B:J/config/TutorProperties.java:59`, `:85` | VERIFIED cơ chế | Không tự đưa số giảm latency, cache-hit hoặc khả năng phục vụ đồng thời nếu chưa có benchmark tương ứng. |
| Phân tách service/repository/domain, migration và test; Mobile BLoC/repository/API mapper; Web có API layer/role routes. | `B:J/service/adaptive/learner/LearnerProfileService.java:45`; `M:lib/features/vocabulary/data/repositories/review_repository_impl.dart:15`; `W:src/routes/routeConfig.ts:4` | VERIFIED cấu trúc; PARTIAL maintainability | Có cơ sở mô tả phân lớp; không suy ra điểm chất lượng, chi phí bảo trì hay kiến trúc microservices từ số thư mục. |
| Có mã hỗ trợ Flutter Android/iOS, xử lý stream/lifecycle và sửa WAV Backend; CI Mobile chạy Linux test và Android build. | `M:.github/workflows/ci.yml:51`, `:217`; `M:lib/features/speaking/presentation/bloc/speaking_session_cubit.dart:1122`; `B:J/service/speaking/SpeakingTranscriber.java:92` | PARTIAL tương thích nền tảng | Chưa kiểm tra runtime iPhone, thiết bị Android, accessibility hoặc E2E trong audit. Không nói “cùng mã nguồn bảo đảm hoạt động giống nhau”. |

## 8. Phiên bản, CI/CD và triển khai

| Hạng mục | Kết quả và nguồn / SHA | Trạng thái | Cách mô tả trong luận văn |
|---|---|---|---|
| Backend stack | Spring Boot 3.5.15, Java21: `B:pom.xml:8`, `:29`; CI PostgreSQL pgvector PG17: `B:.github/workflows/ci.yml:31`. | VERIFIED cấu hình build | Phiên bản PostgreSQL production chưa xác minh; không lấy PG16.14 trong thực nghiệm làm phiên bản triển khai hiện tại. |
| Mobile stack | Flutter3.44.2 theo `M:.fvmrc:1`; Dart SDK constraint ^3.12.2 theo `M:pubspec.yaml:25`; CI lấy Flutter version từ .fvmrc. | VERIFIED cấu hình | Phân biệt constraint SDK với phiên bản binary đã cài; không coi version1.0.0+1 trong pubspec là versionCode đã upload. |
| Web stack | React ^18.3.1, Vite ^5.4.2, TypeScript ^5.5.4 trong `W:package.json:12`; không tìm thấy lockfile ở gốc để chốt bản resolve. | PARTIAL phiên bản chính xác | Trích constraint, không bỏ dấu ^ để biến thành phiên bản deploy xác định. |
| Backend CI/deploy | PR có Maven verify; push main/manual chạy test trước Azure deploy; package ở deploy dùng -DskipTests sau job test thành công. `B:.github/workflows/ci.yml:4`, `:43`; `B:.github/workflows/deploy.yml:4`, `:43`, `:46`, `:60`. | VERIFIED cấu hình | Không kết luận toàn pipeline bỏ test chỉ vì lệnh package có -DskipTests. |
| Backend triển khai thực tế | [Run 48711348234](https://github.com/ManhND17/english-app-backend/actions/runs/48711348234), SHA B, success; log deploy Azure App Service ngày 11/12/2026 04:17:13Z. | VERIFIED run triển khai thành công | Chứng minh deploy workflow thành công; chưa kiểm tra endpoint health, SLO hoặc chất lượng AI sau deploy. |
| Mobile CI | PR/push main-dev, staging, main; enforce lockfile, codegen diff, format, analyze, test. Impact selection cho main-dev; staging/main full. `M:.github/workflows/ci.yml:5`, `:33`, `:65`, `:93`; `M:tool/ci/impact.py:16`, `:68`. | VERIFIED | Không nói mọi push đều chạy full test: docs-only/affected có điều kiện. Lint/build không được cộng vào test chức năng. |
| Android phát hành | Chỉ push staging kích hoạt job Internal, environment staging, flavor production; helper cố định track internal, cấp versionCode và kiểm kết quả upload. `M:.github/workflows/ci.yml:102`, `:178`, `:217`; `M:tool/ci/play_release.py:18`, `:66`, `:101`. | VERIFIED cấu hình | “Flavor production” không đồng nghĩa “Google Play Production track”. Không có đường auto deploy Closed/Open/Production trong workflow hiện tại đã kiểm tra. |
| Android đã upload | [Run 48776147625](https://github.com/Dat271001/nexlingo/actions/runs/48776147625), SHA `3d233d47a641043080f5cc5248e83f79a75bdd80`, job Internal success; log 11/12/2026 12:12:43Z: `Published internal versionCode=796990324`. | VERIFIED Internal Testing | Không gọi là phát hành công khai Google Play. Public Production release: NOT_VERIFIED. |
| iOS | Không thấy workflow iOS/TestFlight trong `.github/workflows` hiện tại; tài liệu Firebase chỉ có upload symbols opt-in, không phải upload app. `M:docs/ios-firebase-setup.md:15`. | NOT_VERIFIED deployment hiện tại | Không suy ra TestFlight đang tự động hóa từ cấu hình signing/Firebase hoặc ảnh chụp ứng dụng. Cần bản ghi App Store Connect/build/upload gắn SHA để chứng minh. |
| Web | Không có workflow GitHub Actions/test script; Vercel SPA rewrite tại `W:vercel.json:1`. GitHub deployment 8473324719 cho SHA W có status success/Production lúc 11/12/2026 14:08:23Z. Nguồn đọc: API `repos/ManhND17/english-app-frontend/deployments/8473324719/statuses`. | VERIFIED deployment status; NOT_VERIFIED E2E | Có bằng chứng Vercel hoàn tất triển khai; không khẳng định tất cả chức năng web đã được test hoặc đo trên production. |
| Branch policy | API branches báo Mobile main-dev/staging/main protected=true, Backend main protected=true, Web main protected=false. Chi tiết protection Backend không đọc được (404); Mobile rulesets trả danh sách rỗng. | PARTIAL | `protected=true` không chứng minh số reviewer/required checks. Rulesets rỗng không phủ định classic protection. Không ghi “mọi repo bắt buộc review + CI” khi chưa có rule chi tiết. |

## 9. Các chỉnh sửa luận văn cần ưu tiên

| Ưu tiên | Phát biểu phải tránh hoặc cập nhật | Trạng thái bằng chứng và thay thế đề nghị |
|---|---|---|
| 1 | “Toàn bộ test của ba hệ thống đều pass” | NOT_VERIFIED cho Web; Backend 12 skip. Dùng số liệu và SHA tại §5, tách kết quả lịch sử và lỗi cục bộ. |
| 1 | Dùng số seed/corpus làm số học liệu production | NOT_VERIFIED tổng DB. Ghi rõ phạm vi từng lô tại §2; cần bản thống kê DB chỉ đọc, thời điểm, trạng thái xuất bản và đơn vị đếm để bổ sung. |
| 1 | “AI đạt độ chính xác cao với người dùng thực” | PARTIAL: dữ liệu mô phỏng, mô hình local; 34 generation rỗng, 1 lỗi và 23/24 feedback không hợp lệ phải được giữ trong kết quả (§6). |
| 1 | “Nguồn học liệu đều miễn phí và được thương mại hóa” | PARTIAL: ARASAAC có NC; nhiều nguồn cần attribution/share-alike; nội dung dự án khác dataset ngoài (§2.2). |
| 1 | “Gói thực nghiệm đã kiểm tra toàn vẹn và tái lập hoàn toàn” | OUTDATED tại checkout này: verifier exit1; 2 tệp còn lệch sau chuẩn hóa newline (§6.1). |
| 2 | “Staircase cho mọi kỹ năng” / “Bayes cho cả phát âm” | OUTDATED: Bayesian 1PL cho 4 kỹ năng, Azure+Staircase cho pronunciation; lưu modelVersion cho tương thích phiên cũ (§3). |
| 2 | “AHP tự học và tự cập nhật trọng số production” | NOT_VERIFIED: API chỉ trả cấu hình đề xuất; ma trận thực nghiệm là tổng hợp (§3, §6). |
| 2 | “Roadmap do LLM sinh”, “luôn không vượt thời gian”, “mở chặng theo tuần lịch” | Không phù hợp mã hiện tại: roadmap lắp ghép theo quy tắc, ngân sách có ngoại lệ, mở chặng dựa tiến độ (§3). |
| 2 | “Verifier bảo đảm không hallucination”, “fallback luôn thành công” | NOT_VERIFIED; verifier giới hạn citation/action, worker có đường terminal failure (§4). |
| 2 | “Đã phát hành công khai Android và tự động TestFlight” | NOT_VERIFIED; xác minh được Internal Testing, chưa có bằng chứng public store/iOS release (§8). |
| 2 | “Hệ thống đáp ứng N người đồng thời/latency X/bảo mật tuyệt đối” | NOT_VERIFIED trong audit; cơ chế cache, queue, JWT không thay phép đo tải, kiểm thử an ninh và runtime thiết bị (§7). |

Các chức năng phụ thuộc điều kiện phải ghi rõ: Tutor mặc định tắt; Google Play/App Store billing mặc định tắt nếu thiếu cờ môi trường (`B:src/main/resources/application.yaml:280`, `:297`, `:421`); bài nghe seed có thể chưa có audio; evaluation/load tests có cờ riêng. Có mã triển khai không chứng minh tính năng đang bật cho mọi người dùng.

## 10. Phạm vi xác nhận cuối cùng

Báo cáo xác nhận được các cơ chế từ mã nguồn, số lượng trong từng artifact, kết quả test CI có gắn SHA và các deployment có status thành công. Chưa xác nhận tổng dữ liệu production, điểm đánh giá thủ công, hiệu quả học tập với người thật, hiệu năng dịch vụ live, kiểm thử bảo mật, trải nghiệm thiết bị iOS/Android và phát hành công khai trên cửa hàng. Các mục này được giữ nguyên là NOT_VERIFIED/PARTIAL; không bổ sung số liệu suy đoán.

Kiểm tra tài liệu: đối chiếu đường dẫn/số dòng tham chiếu, phép cộng mẫu số test, phân biệt trạng thái bằng chứng và phạm vi thay đổi. Việc kiểm tra checksum thực nghiệm **thất bại như đã ghi tại §6.1**, không được báo là một kiểm tra thành công.
