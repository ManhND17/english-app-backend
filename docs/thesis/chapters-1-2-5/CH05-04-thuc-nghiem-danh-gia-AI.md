# Chương 5 · Thực nghiệm và đánh giá AI

Một kết quả phân loại CEFR cần bậc tham chiếu độc lập. Một số đo chất lượng truy hồi cần tập nguồn đúng đã gán nhãn. Một kết luận về tiến bộ cần quan sát người học theo thời gian. NexLingo có công cụ tính các chỉ số đầu vào cho các câu hỏi này. Đợt khảo sát ngày 02/12/2026 tìm được mã mô phỏng, công cụ đánh giá, bộ câu hỏi, quy tắc chấm và một số ca kiểm thử dùng fixture. Chưa tìm được bản xuất chỉ số CAT, Elo, Kalman, RAG hoặc bộ giọng nói có nhãn kèm kết quả, cấu hình và thời điểm đo. Trạng thái công cụ là CONFIRMED_CODE hoặc CONFIG_DEPENDENT, số liệu kết quả là TO_MEASURE. Kết quả chạy test Flutter đã lưu ở [mục kiểm thử hệ thống](CH05-03-kiem-thu-he-thong.md). [E-B-301, E-B-309, E-B-312, E-B-315, E-QA-011, E-QA-012, E-QA-013, E-QA-030]

## Kiểm chứng học thích ứng

**CAT và xếp lớp.** Câu hỏi thực nghiệm là với cùng số câu và cùng phân phối người học ảo, chọn câu Bayes có giảm sai số ước lượng so với cách tăng/giảm bậc kiểu bậc thang hay không. Trong mô phỏng, năng lực θ được lấy theo prior Gaussian rồi chặn ở hai đầu lưới. Xác suất trả lời đúng là `g + (1−g)P_1PL(θ,b_thật)`. Có bốn kịch bản kết hợp mức đoán mò g bằng 0 hoặc 0,25 với nhiễu độ khó bằng 0 hoặc Gaussian có độ lệch chuẩn 75 điểm. Nhãn giao diện “±75” cần chú thích vì phân phối Gaussian còn có giá trị ngoài khoảng này. Hai cách chọn câu lấy cùng θ, độ khó thật và seed trả lời cho từng học viên, nhưng có thể chọn câu khác nhau. Bộ điều phối dùng riêng ngân hàng của từng kỹ năng. Nếu số câu thật nhỏ hơn hai lần số câu cần cho kỹ năng, toàn bộ ngân hàng của kỹ năng được thay bằng ngân hàng tổng hợp gồm tám câu mỗi bậc. Phản hồi cho biết kỹ năng đã thay và kích thước gốc. [E-B-309, E-B-310]

Lấy `e = θ_ước_lượng − θ_thật`, tính MAE = trung bình |e|, RMSE = căn bậc hai của trung bình e². Bậc CEFR chính xác và sai lệch tối đa một bậc có mẫu số là số học viên ảo theo kỹ năng. Độ phủ khoảng 90% của Bayes là tỷ lệ thỏa |e| ≤ 1,645σ hậu nghiệm. Mã tổng hợp RMSE qua kỹ năng bằng căn của trung bình RMSE², còn p95 thời gian chọn câu lấy giá trị lớn nhất của các p95 theo kỹ năng. Các phép so trên người thật cần hai chuyên gia xếp bậc độc lập qua một bài tham chiếu, che kết quả hệ thống khi chấm. Báo ma trận nhầm lẫn, bậc liền kề, độ đồng thuận và số người từng bậc. [E-B-309, E-B-310]

**Elo và Kalman.** API Admin nhận khoảng ngày gồm cả hai đầu. SQL lấy tối đa 200.000 đáp án và 200.000 sự kiện điểm mới nhất trong hai truy vấn riêng, rồi đảo thứ tự về cũ trước. Elo dùng `floor(0,8N)` dòng đầu để khởi tạo/cập nhật và tính chỉ số trên phần còn lại. Trong toàn bộ lượt tái phát, mỗi dự đoán dùng trạng thái có trước câu trả lời đang xét, sau đó mới cập nhật. Mốc đối chiếu theo câu hỏi và theo người học dùng tỉ lệ đúng tích lũy có làm trơn bằng hai quan sát giả mang tỷ lệ đúng chung trước đó, ban đầu là 0,5. Cùng dòng dữ liệu lịch sử có thể được khởi tạo từ bậc CEFR hiện có tại thời điểm truy vấn, do SQL nối bảng trạng thái học viên hiện tại. Cần lưu snapshot hoặc phân tích độ nhạy khi diễn giải sai số trong quá khứ. [E-B-302, E-B-304, E-B-306]

Với nhãn y ∈ {0,1} và p được chặn trong [10⁻⁶, 1−10⁻⁶], log-loss dùng log tự nhiên, bằng −trung bình [y ln p + (1−y) ln(1−p)]. RMSE xác suất ở thang 0–1, accuracy dùng ngưỡng p ≥ 0,5. AUC dựa trên thứ hạng giữa hai lớp, dùng trung bình hạng khi bằng nhau và trả null nếu chỉ có một lớp. Mô-đun dò lưới α học viên ∈ {87,120,150,174,200,250}, β ∈ {0,0,02,0,05,0,1} (tức bốn giá trị 0 / 0.02 / 0.05 / 0.1), so log-loss với cấu hình hiện tại. Trạng thái NOT_ENOUGH_DATA áp dụng khi dưới 30 đáp án kiểm tra, kể cả khi một số trường vẫn tính được. [E-B-302, E-B-303, E-QA-011]

Với Kalman, mã tách PRONUNCIATION và SPEAKING, chọn mốc thời gian ở vị trí 80% trong từng chuỗi kỹ năng. Điểm đầu của mỗi học viên dùng để khởi tạo. Từ điểm kế tiếp, dự đoán trước cập nhật được so với điểm quan sát nếu thời gian đạt mốc. Độ chênh được đo bằng MAE/RMSE trên thang điểm 0–100. Mốc đối chiếu là điểm ngay trước đó và EWMA với α = 0,2. Mô-đun chọn Q có RMSE thấp hơn trong lưới 0 / 0.25 / 0.5 / 1 / 2 / 4 / 8 hoặc giữ Q hiện tại. Ước lượng nhiễu trong ngày bằng một nửa trung bình bình phương chênh giữa hai điểm liên tiếp cùng ngày của cùng học viên. Cả Elo lẫn Kalman đều chọn tham số ngay trên phần dùng báo cáo. Muốn báo khả năng khái quát sau điều chỉnh, khóa tham số và đánh giá trên cửa sổ thời gian thứ ba. [E-B-302, E-B-305, E-B-306]

**Ôn từ, gợi ý và lộ trình.** Theo từng người/từ, SQL dùng lần ôn kế tiếp để xác định có nhớ khi nhãn kế tiếp khác AGAIN. Cửa sổ chọn lần ôn gốc, lần kế có thể nằm sau ngày kết thúc. Chỉ các từ đã được ôn lại có mặt trong phép đo này. Mục tiêu HARD 75–85%, GOOD 85–95%, EASY 95–100%, tối thiểu 30 lượt mỗi nhóm để xét ngưỡng. Đây là dải mục tiêu trong mã. Bảng hiệu chuẩn FSRS dùng những lần đã qua trạng thái NEW và có recall trước phiên, nhóm xác suất theo các mốc 0, 50, 70, 80, 90, 100%, so trung bình dự đoán với tỷ lệ nhớ quan sát. Báo cỡ nhóm và độ trễ ôn để nhận diện thiên lệch do bỏ lượt ôn. [E-B-306, E-B-307]

Với gợi ý, mẫu số của tỷ lệ bắt đầu và hoàn thành là số lần hiển thị. Mức tăng mastery trung bình chỉ lấy các lượt hoàn thành có đủ trạng thái trước/sau. Khi reward trống, lượt đã được hiển thị trước ngày hiện tại được quy về 0, lượt trong ngày có thể bị loại khỏi trung bình. Mã phân nhóm theo loại hoạt động và theo khoảng 10 điểm phần trăm xác suất đúng dự đoán. Để đánh giá thứ tự gợi ý, cần thêm danh sách ứng viên được đóng băng và nhãn phù hợp của giáo viên. Số lượt bấm vẫn phụ thuộc vị trí hiển thị và cơ hội tiếp xúc. Với lộ trình, fixture hiện có kiểm quy tắc chọn bậc mục tiêu và ưu tiên kỹ năng yếu. Có thể đánh giá trên hồ sơ giả lập bằng tỷ lệ thỏa ràng buộc và tính phù hợp do chuyên gia chấm độc lập. [E-B-306, E-B-307, E-QA-009]

**AHP.** Mỗi người chấm gửi một ma trận so sánh cặp 4×4 theo thứ tự NEED, GOAL, ROADMAP, DEADLINE. Mã kiểm ma trận dương, đường chéo bằng 1 và tích cặp nghịch đảo sai lệch tối đa 0,05. Mã lấy trung bình nhân từng phần tử giữa người chấm, lặp lũy thừa 200 lần, chuẩn hóa tổng trọng số bằng 1. Với n = 4, CI = (λ_max−n)/(n−1), CR = CI/0,90. Chỉ trả đề xuất khóa cấu hình khi CR < 0,1, API không lưu. Đánh giá nên ghi CR từng giáo viên, CR gộp và độ nhạy của thứ tự khi bỏ lần lượt từng người. [E-B-301, E-B-307, E-B-308]

## Đánh giá trợ giảng có truy hồi

Bộ chính gồm 68 câu do dự án soạn và 3 hồ sơ giả lập, trong đó có 26 câu ngữ pháp, 12 từ vựng, 8 nhiều lượt, 8 cá nhân hóa, 4 giáo viên, 5 ngoài chủ đề và 5 thiếu nguồn. Có 19 câu TUNING và 49 câu TEST. Bộ kiểm tra hành vi riêng có 8 câu TEST. Nguồn vàng hiện đối chiếu loại và khóa của mục ngữ pháp/từ vựng. Việc trích đúng số trang hay tài liệu tải lên cần tập tài liệu và nhãn riêng. Tác giả bộ câu ghi nhận nhãn do một người soạn. [E-B-316, E-B-317, E-B-319]

| Biến thể kiểm thử | Thành phần thay đổi trong cùng bộ câu và model |
|---|---|
| M1 | Model trả lời không nhận nguồn, không có dữ liệu cá nhân. |
| M2 | Thêm truy hồi vector. |
| M3 | Thêm tìm từ khóa và gộp thứ hạng bằng Reciprocal Rank Fusion. |
| M4 | Thêm ưu tiên CEFR trong truy hồi và thông tin tổng hợp của học viên. |
| M5 | Thêm quan hệ giữa các điểm ngữ pháp trong truy hồi. |
| M6 | Thêm xử lý câu hỏi tiếp nối ngắn bằng cách ghép ngữ cảnh câu trước khi truy hồi. |

Mục tiêu là định lượng thay đổi giữa hai cấu hình liền kề. Riêng M3 → M4 thay đổi đồng thời hồ sơ và ưu tiên CEFR nên không tách được đóng góp của hai thành phần bằng cặp này. Harness bỏ qua 8 câu cá nhân hóa cho M1–M3. Khi chọn đủ 76 câu và sáu biến thể, có 432 tổ hợp dự kiến được thực hiện sau loại trừ, chưa có bằng chứng về số lượt đã chạy. Công cụ dùng mã người thử −1, không có quyền khóa học, timeout truyền cho lệnh sinh câu trả lời 90 giây. M5 là biến thể cấu hình đầy đủ của phép thử. Cần thông tin model/provider của lượt chạy mới có thể gán kết quả cho bản phục vụ nào. [E-B-311, E-B-312, E-B-313]

Tính Recall@5 cho từng câu có nguồn vàng bằng số nguồn vàng xuất hiện trong năm nguồn đầu chia số nguồn vàng của câu. MRR là trung bình nghịch đảo thứ hạng của nguồn vàng đầu tiên trong danh sách được trả, bằng 0 khi có gold nhưng không tìm thấy. Báo riêng TEST và TUNING. Tỷ lệ câu ngữ pháp trích đúng dùng mẫu số là câu ngữ pháp đã trả lời. Precision trích dẫn dùng tổng số trích dẫn trỏ đúng gold chia tổng trích dẫn trên các câu có gold đã trả lời. Cần kèm tỷ lệ lỗi và độ phủ câu có trích để tránh hệ thống chỉ trả lời ca dễ nhưng được điểm cao. [E-B-314, E-B-318]

Mỗi dòng chấm tay có ba tiêu chí nhị phân. `correct` yêu cầu nội dung đúng rubric của câu. `faithful` đòi hỏi từng khẳng định được nguồn hỗ trợ hoặc phần giải thích chung được ghi rõ, không bịa trang hoặc mã. `cefr_ok` đòi hỏi từ vựng, ví dụ và độ khó phù hợp mức người học. Ca ngoài chủ đề cần chuyển hướng, ca thiếu nguồn cần thừa nhận thiếu tài liệu, ca cá nhân hóa phải khớp hồ sơ giả. Ô trống không tham gia mẫu số của tiêu chí tương ứng. Đề xuất hai giáo viên chấm mù theo thứ tự ngẫu nhiên, báo tỷ lệ đồng thuận và Cohen κ = (p_o−p_e)/(1−p_e) nếu mẫu đủ và mẫu số khác 0, lưu cả điểm trước khi hòa giải. [E-B-318, E-B-319]

TTFT tính từ trước truy hồi đến callback đoạn văn bản đầu tiên. Tổng thời gian ở harness kết thúc sau khi xác minh câu trả lời. Chỉ lượt đầu tiên toàn phiên không bị skip được gắn cold. Báo cáo lấy p50/p95 warm trên những câu đã trả lời và có thời điểm chữ đầu tiên, theo thứ hạng ceil(q×n). Muốn đo riêng cold cho từng biến thể cần tiến trình riêng và ghi thứ tự chạy. Bổ sung lỗi, timeout và mẫu số theo từng biến thể. Các giá trị này chưa bao gồm Mobile, vẽ giao diện hoặc truyền âm thanh. [E-B-313, E-B-314, E-B-318]


## Speech và hội thoại

STT chọn Azure hoặc Gemini theo cấu hình, và có nhánh dự phòng khi nhà cung cấp chính không hoạt động. Ca unit kiểm tra điểm Azure được lưu và lỗi provider không lưu log. Ca speaking kiểm tra điểm được suy ra từ checklist và chặn bằng chứng sai lượt. Công thức WER dùng cho bộ đo riêng là WER = (S + D + I) / N với S thay thế, D xóa, I chèn, N từ tham chiếu. Cần tập ghi âm đã xin phép, chép lời chuẩn hóa bởi hai người, phân tầng theo giọng và nhiễu, rồi báo WER trung bình, trung vị và p95. Đánh giá provider score cần che điểm provider, cho hai chuyên gia chấm phát âm hoặc mức hoàn thành nhiệm vụ, sau đó báo MAE và Spearman rho cùng khoảng tin cậy. Không có WER, tương quan hoặc độ trễ thật trong nguồn khảo sát. Báo cáo tối ưu Mobile đánh dấu độ trễ thiết bị thật là NOT_VERIFIED. [E-QA-012, E-QA-013, E-QA-030, E-B-320]

## Bảng chỉ số và kết quả

| ID | Chỉ số / phương pháp | Đơn vị | Dữ liệu và môi trường | Giá trị quan sát | Nguồn / giới hạn |
|---|---|---|---|---|---|
| MET-001 | CAT MAE | điểm theta | Mô phỏng CAT | TO_MEASURE | Mô phỏng không phải người thật; [E-B-309, E-B-310] |
| MET-002 | CAT RMSE | điểm theta | Mô phỏng CAT | TO_MEASURE | Cần ghi bank synthetic; [E-B-309] |
| MET-003 | CEFR exact / within-one | phần trăm học viên | Mô phỏng hoặc tập chấm mù | TO_MEASURE | Chưa có nhãn chuyên gia; [E-B-310] |
| MET-004 | Coverage 90% Bayes | phần trăm học viên | Mô phỏng có sigma hậu nghiệm | TO_MEASURE | Chỉ Bayes; [E-B-310] |
| MET-005 | Elo log-loss, RMSE, AUC | điểm trên nhãn 0/1 | 20% sau lịch sử đáp án | TO_MEASURE | Dò lưới cùng cửa sổ đánh giá; [E-B-302, E-B-303] |
| MET-006 | Kalman MAE / RMSE | điểm 0–100 | 20% sau theo kỹ năng | TO_MEASURE | Chưa có split thứ ba; [E-B-305] |
| MET-007 | Tỷ lệ nhớ HARD/GOOD/EASY | phần trăm lần ôn | SQL lần ôn kế tiếp | TO_MEASURE | Chịu ảnh hưởng bỏ ôn; [E-B-306, E-B-307] |
| MET-008 | Hiệu chuẩn recall FSRS | phần trăm | Bin recall_before | TO_MEASURE | Chưa có kết quả; [E-B-306] |
| MET-009 | Recommendation start/completion/reward/gain | phần trăm, mastery | recommendation_events | TO_MEASURE | Không suy ra nhân quả; [E-B-306] |
| MET-010 | Recall@5 và MRR | tỷ lệ, điểm 0–1 | TEST M1–M6 | TO_MEASURE | Chưa có run-info/results; [E-B-314, E-B-316] |
| MET-011 | Citation và human rubric | phần trăm | TEST + security, chấm mù | TO_MEASURE | Nhãn một người soạn; [E-B-317, E-B-318] |
| MET-012 | TTFT p50/p95, tổng thời gian, lỗi | ms, phần trăm | Backend LLM live | TO_MEASURE | Timeout 90 giây, chưa gồm Mobile; [E-B-312, E-B-313] |
| MET-013 | WER và provider score MAE/Spearman | tỷ lệ, điểm, rho | Audio + transcript/chuyên gia | TO_MEASURE | Không có corpus hoặc kết quả; [E-B-320, E-QA-030] |
| MET-014 | AHP CR và ổn định thứ hạng | CR, thứ tự | Ma trận 4×4 | TO_MEASURE | API không lưu đề xuất; [E-B-308] |
| MET-015 | Roadmap constraint/expert agreement | tỷ lệ, điểm rubric | Hồ sơ synthetic khóa trước | TO_MEASURE | Protocol P7 đề xuất, chưa có runner kết quả; E-B-116, E-B-117, E-QA-009 |
| MET-016 | Feedback invalid-output/fallback và rubric | tỷ lệ, điểm rubric | Hồ sơ/điểm synthetic, provider mock hoặc sandbox | TO_MEASURE | Protocol P7 đề xuất; E-B-136, E-B-137, E-QA-020 |

## Protocol đo có thể tái lập

### P1 · CAT

Gieo seed 42, gọi endpoint purpose=PLACEMENT, ghi request, revision, bankSizes, syntheticSkills, learner count và response JSON. Chạy 500 và 5.000 học viên trong DB thử khử định danh. Lặp năm seed khác để báo trung bình và độ lệch chuẩn. So bốn kịch bản, từng kỹ năng và tổng hợp. Lưu số câu, prior, độ lệch Gaussian, guessing, thời gian chọn câu. Không dùng kết quả này làm bằng chứng tiến bộ học.

### P2 · Elo/Kalman

Dùng snapshot DB thử đã khử định danh, khóa khoảng ngày và dump cấu hình. Chạy endpoint hai lần cùng range. Xuất JSON thô gồm N, testN, distinct learner/item, tham số, baseline, grid và best. Chọn cửa sổ thứ ba theo thời gian sau khi khóa alpha/beta/Q. Báo mọi NOT_ENOUGH_DATA. Với điểm speech, ghi provider, thang điểm, kỹ năng và số học viên.

### P3 · Ôn và gợi ý

Chạy cửa sổ đủ dài để từng rating có ít nhất 30 lần ôn kế. Xuất review, recalled, predicted recall, gap days, bin recall, shown/started/completed/reward/gain. Ghi missing reward và lượt chưa hoàn thành. Không diễn giải completion là learning gain nếu không có đối chứng.

### P4 · RAG/tutor

Đóng băng prompt/config/dataset trước lượt xác nhận trong môi trường non-production được owner cho phép. Harness hiện đọc cả hai dataset, hỗ trợ variants/limit/out/note, chưa có tham số lọc split. limit lấy đầu danh sách, không phải chọn TUNING. Lệnh sau chạy cả bộ; báo riêng TUNING và TEST, không dùng TEST để chọn tham số. Nếu đã chỉnh theo TEST, cần holdout mới trước khi kết luận khái quát (E-B-312):

    ./mvnw test -Dtest=TutorEvalLiveRunTest -Dtutor.eval.run=true -Dtutor.eval.limit=76 -Dtutor.eval.variants=M1,M2,M3,M4,M5,M6 -Dtutor.eval.out=target/tutor-eval/<run-id>

Ghi run-info.json, model, embedding, timestamp, version dataset, commit và note. Lưu results.json, results.csv, summary.md, grading-sheet.csv. Sau đó hai rater chấm mù và chạy `./mvnw test -Dtest=TutorEvalGradeTest -Dtutor.eval.grade=target/tutor-eval/<run-id>`. Trên Windows dùng `./mvnw.cmd` với các tham số tương ứng; dependency phải sẵn và DB thử phải có KB indexed. Không đưa số liệu vào luận văn nếu thiếu provenance. Đây là phép đo dịch vụ có thể phát sinh chi phí, không chạy production.

### P5 · Speech

Thu mẫu được phê duyệt, phân tầng accent, nhiễu, thiết bị và CEFR. Hai annotator chép lời và chấm rubric độc lập, hòa giải bất đồng. Chạy provider cấu hình và đối chứng trên cùng audio, ghi model/region/version. Đề xuất tối thiểu 30 bản ghi độc lập mỗi tầng có đủ dữ liệu; nếu ít hơn, báo số thực và giới hạn, không gộp các lần lặp thành người nói mới. Chạy mỗi audio ba lần khi ngân sách cho phép, phân biệt biến thiên model với đa dạng người nói. Đo từ trước upload đến transcript trả về, và từ gửi yêu cầu đánh giá đến report cuối; dùng monotonic clock. Tách lần khởi động mới (cold) và các lượt cùng tiến trình/cache (warm), ghi n và timeout. Tính corpus WER bằng tổng S+D+I chia tổng N, đồng thời báo phân bố WER từng audio, MAE, Spearman và p50/p95.

Với đặc trưng PCM tự tính, dùng tín hiệu tổng hợp có tần số/khoảng lặng biết trước và ghi âm được gán nhãn pause/pitch để so sai số. Tách lỗi decode/UNAVAILABLE khỏi số đo 0; kiểm độ nhạy noise, RMS threshold, sample rate và octave error. WPM/pitch/semitone chưa phải điểm CEFR. Có unit fixture E-QA-031 nhưng chưa có benchmark; công thức E-B-133 và mục 7.1 CH01.

### P6 · AHP và gợi ý

Thu ma trận 4×4 từ từng giáo viên, tính CR từng người và gộp. Chạy leave-one-rater-out. Với gợi ý, tạo snapshot ứng viên và nhãn chuyên gia trước khi hiển thị, so NDCG@k/MRR nếu có thứ hạng, cùng completion và gain mô tả. Không gán kết quả cho hiệu quả học nếu không có nhóm so sánh.

### P7 · Roadmap và feedback

Đây là protocol đề xuất, chưa phải runner có kết quả. Dựng tối thiểu 12 hồ sơ synthetic phủ A1–C2, mức tăng/giữ/giảm, thiếu baseline, focus trùng, topic rỗng và hoạt động đã học. Khóa fixture và expected constraints trước khi sinh roadmap. Tỷ lệ thỏa ràng buộc = số trường hợp đạt toàn bộ điều kiện / số trường hợp hợp lệ; lưu lỗi từng quy tắc, không dùng tỷ lệ này làm learning gain. Hai giáo viên chấm độ phù hợp 0 (không phù hợp), 1 (một phần), 2 (phù hợp) khi chưa thấy đầu ra của nhau. E-B-116, E-B-117, E-QA-009.

Với final feedback/course review, dùng cùng snapshot điểm và evidence cho nhánh AI và template. Mock các lỗi schema/timeout trong môi trường thử để kiểm nguồn fallback; lần đo chất lượng AI thật cần provider được owner cho phép. Chấm riêng tính đúng theo evidence, tính cụ thể của gợi ý và phù hợp CEFR, mỗi tiêu chí 0–2 với cùng định nghĩa trước khi thu. Ghi N yêu cầu, N AI hợp lệ, N fallback, N lỗi cuối; fallback rate = N fallback/N yêu cầu, invalid-output rate = N phản hồi AI sai schema/N phản hồi AI nhận được, mẫu số 0 thì không tính. Không trộn attempt retry với request. Nháp phải được Teacher kiểm tra trước publish. E-B-136, E-B-137, E-B-410.

### Mẫu ghi kết quả và đồ thị

| MET-ID | Run-ID / SHA / config | Dataset, split, N và số lặp | Kết quả, đơn vị / baseline | Artifact và giới hạn |
|---|---|---|---|---|
| Điền ID tương ứng | TO_MEASURE | TO_MEASURE | TO_MEASURE | TO_MEASURE |

Các cỡ mẫu/số lặp được đề xuất ở P1/P5/P7 là thiết kế thu thập, không phải số mẫu đã có. Với RAG, chạy ít nhất ba lượt độc lập mỗi cấu hình nếu ngân sách cho phép, giữ TEST cố định; báo từng lượt và trung bình, không coi các lượt cùng câu là mẫu độc lập. Với latency lấy p50/p95 theo thứ hạng ceil(qN), báo N thành công, lỗi/timeout riêng và ranh giới đồng hồ. Seed chỉ tái lập mô phỏng CAT; không đảm bảo API LLM trả lại cùng nội dung.

Đồ thị đề xuất sau đo: CAT RMSE theo số câu/baseline; reliability plot recall FSRS với N mỗi bin; tỷ lệ bắt đầu/hoàn thành gợi ý với mẫu số shown; Recall@5/MRR và rubric theo M1–M6; ECDF latency warm/cold; scatter điểm chuyên gia so provider; constraint/fallback rate kèm N. Không vẽ số giả để minh họa kết quả.

## Khoảng trống và kết luận

Có thể kết luận mã đã hiện thực các phép đo và giao diện gọi chúng. Chưa thể kết luận mô hình tốt hơn baseline, CAT đặt bậc đúng với học viên, RAG trả lời đúng hơn, speech có WER cụ thể, hay hệ thống giúp tiến bộ. Các giá trị TO_MEASURE cần file thô và môi trường đi kèm. Thiết kế hiện tại có nguy cơ chọn tham số trên cùng holdout, lệch do nhãn/gold một người, ngân hàng CAT tổng hợp, mẫu RAG nhỏ, và dữ liệu speech phụ thuộc provider.

## Dấu vết mã nguồn

Tra E-B-301 đến E-B-320, E-W-301 đến E-W-303 và E-QA-030 tại [sổ bằng chứng thống nhất](01-evidence-index.md). Registry ghi đường dẫn, symbol, dòng, quan sát và giới hạn; các chương giữ nguyên ID để đối chiếu.

## Hình kết quả thực nghiệm cần bổ sung

[ẢNH IMG-5-25 — Kết quả mô phỏng và hiệu chuẩn adaptive — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-26 — Kết quả thực nghiệm RAG và speech — CHỜ ẢNH THẬT TỪ HỆ THỐNG]
