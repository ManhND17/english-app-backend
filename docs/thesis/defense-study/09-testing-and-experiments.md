# Kiểm thử và đánh giá thực nghiệm

## MUST KNOW — nguồn và phạm vi

Phần này tổng hợp kết quả đã lưu, không phải một lần chạy mới. Commit, log, dữ liệu gốc và script được giữ ở [thực nghiệm](../experiments/00-summary.md) và [kiểm thử](../testing/CH05-ket-qua-kiem-thu.md). Phân biệt kiểm thử mã đúng hợp đồng với thực nghiệm thuật toán đạt mục tiêu dự đoán. Cả hai chưa tự chứng minh hiệu quả giáo dục thực tế.

## 1. MUST KNOW — kết quả kiểm thử tự động

| Phạm vi | Tổng số cuối | Đạt | Không đạt | Bỏ qua cuối | Thời gian thực thi ghi trong hồ sơ |
|---|---:|---:|---:|---:|---|
| Backend, hợp nhất ca định danh | 1.801 | 1.792 | 9 | 0 | Suite chính 13 phút 2,66 giây, cộng các lần bổ sung bên dưới |
| Mobile, lần chạy toàn bộ sau xử lý DLL | 3.654 | 3.654 | 0 | 0 | 9 phút 5,38 giây |
| Web lint | Không phải tập ca kiểm thử | Exit 0 | 0 lệnh lỗi | Không áp dụng | 40,94 giây |
| Web production build | Không phải tập ca kiểm thử | Exit 0 | 0 lệnh lỗi | Không áp dụng | 1 phút 45,34 giây |

Backend có 283 lớp kiểm thử. Lần chính ghi 1.790 đạt, 1 failure, 8 errors và 2 skipped. Hai ca opt-in tutor được chạy bổ sung, tổng cuối theo ca định danh thành 1.792 đạt và không còn skipped. Lần tutor live bổ sung mất 35 phút 25 giây, chấm tutor 30,97 giây. Rerun nhóm lỗi mất 1 phút 34,75 giây và không tạo thêm ca độc lập trong mẫu số.

Chín ca chưa đạt gồm một lỗi khởi tạo của Module4PostgresIntegrationTest do thiếu schema courses, bảy errors trong SpeakingStorePostgresTest do thiếu content_scope và một assertion khác kỳ vọng tiêu đề tiếng Việt so với tiếng Anh. Nhóm replay gồm 10 ca có 1 đạt, 1 failure và 8 errors. Không loại lỗi setup khỏi tỷ lệ đạt để làm đẹp kết quả.

Mobile lần đầu có 9 lỗi liên quan Rive DLL trong môi trường Windows, thời gian 16 phút 32,34 giây. Sau xử lý DLL trong môi trường riêng, chạy lại toàn suite đạt. Bộ đếm có 4.082 testDone, trừ 428 mục kỹ thuật cho 3.654 ca thực. Không dùng 4.082 như số test nghiệp vụ. Native XCTest iOS chưa chạy trên Windows.

Web build tạo 176 tệp, còn cảnh báo bundle lớn hơn 500 kB. Lint/build đạt chứng minh cú pháp, quy tắc và đóng gói, không chứng minh mọi hành vi người dùng. Nguồn [báo cáo đầy đủ](../testing/CH05-ket-qua-kiem-thu.md), [tổng hợp máy đọc](../testing/data/tong-hop.json).

## 2. SHOULD KNOW — các cấp kiểm thử

| Cấp | Ví dụ thực tế | Điều kiểm chứng |
|---|---|---|
| Unit/service | AssignmentSubmissionServiceTest, EnrollmentCommandServiceTest, RecommendationScorerTest | Nhánh luật, chọn hoạt động, xử lý trạng thái với phụ thuộc được kiểm soát |
| Integration | Các PostgresIntegrationTest, TutorExerciseAdapterPostgresIntegrationTest | SQL, schema, ánh xạ và hợp đồng giữa thành phần |
| Contract | EnrollmentControllerContractTest, TutorControllerContractTest | Quyền và hợp đồng API |
| Mobile widget/state/repository | Các kiểm thử classroom, premium, roadmap, Bloc/Cubit | Trạng thái, tương tác và ánh xạ dữ liệu |
| End-to-end thật | Chưa có kết quả đầy đủ bao trùm thiết bị, cửa hàng, provider, Web và Backend | Không dùng unit/widget thay bằng chứng E2E |

Nguồn [Kiểm thử chấm bài · dòng 1](../../../src/test/java/com/example/english_app/service/course/AssignmentSubmissionServiceTest.java#L1), [Kiểm thử duyệt tham gia · dòng 1](../../../src/test/java/com/example/english_app/service/course/EnrollmentCommandServiceTest.java#L1), [Kiểm thử gợi ý · dòng 1](../../../src/test/java/com/example/english_app/service/adaptive/recommendation/RecommendationScorerTest.java#L1), [Integration tutor · dòng 1](../../../src/test/java/com/example/english_app/integration/TutorExerciseAdapterPostgresIntegrationTest.java#L1).

## 3. MUST KNOW — phương pháp thực nghiệm

Các phép đo số học tái sử dụng implementation ứng dụng, cùng generator và seed cho so sánh ghép cặp. Seed phát triển 71 được tách khỏi các seed cuối 107, 211, 307, 401, 503 theo cấu hình từng thí nghiệm. Không coi nhiều dòng của cùng learner là mẫu người độc lập.

Trên Web, ModelEvaluationPanel có sáu mục Elo, Kalman, ôn từ, gợi ý, CAT và AHP. Backend nhận truy vấn dưới /api/v1/admin/adaptive. Endpoint mô phỏng CAT nhận purpose, learners và seed. Endpoint AHP nhận ma trận qua POST. Số liệu ở đây truy về tệp thực thi của từng thí nghiệm. [ModelEvaluationPanel · dòng 66](../../../../english-app-frontend/src/components/settings/ModelEvaluationPanel.tsx#L66), [AdminAdaptiveController · dòng 43](../../../src/main/java/com/example/english_app/controller/admin/AdminAdaptiveController.java#L43).

| Thí nghiệm | Dữ liệu và baseline | Mức kết luận |
|---|---|---|
| CAT | Ngân hàng 48 câu tổng hợp, 8/CEFR, 4 hoặc 5 câu mỗi kỹ năng, N40/N120 mỗi seed. So Bayesian với Staircase | Độ chính xác trong mô hình sinh đã quy định |
| Elo | 64 learner, 80 câu, 8.000 quan sát/seed, 6.400 warm-up và 1.600 đánh giá. Mean learner/item trơn cùng lịch sử | Dự đoán đúng/sai theo thời gian |
| Kalman | 48 learner, 80 ngày, 16 ngày cuối đánh giá, 768 quan sát/kỹ năng/seed. So điểm cuối và EWMA | Lọc nhiễu trên latent random walk |
| FSRS | 150 thẻ/seed, 5 seed, 90 ngày. So Fixed7, Fixed12 và phân tích ngân sách | Đánh đổi lịch ôn và recall tổng hợp |
| Roadmap/Recommendation | 576 hồ sơ mỗi phương án, 240 roadmap ghép cặp. So hồ sơ cá nhân và neutral | Phản ứng lựa chọn theo biến đầu vào |
| AHP | 5 seed, các mức nhiễu ma trận, cá nhân và nhóm 5 | Đúng phép tính và độ nhất quán nội bộ |
| RAG | 76 kịch bản, 57 TEST, 19 TUNING, 6 biến thể | Retrieval, đầu ra và độ trễ tại cấu hình local |
| Speaking | 24 audio sạch, 24 nhiễu, 72 tín hiệu tổng hợp, 24 đầu ra JSON | Kiểm tra tự động, chưa có phán xét người chấm |

Chi tiết dataset, tham số, seed, command và raw nằm trong từng báo cáo gốc. Không cộng N40 và N120 thành hai mẫu hoàn toàn độc lập, vì dùng cùng seed có mẫu lồng nhau.

## 4. MUST KNOW — kết quả số học

### CAT

Bốn kịch bản gồm 1PL, đoán mò với p=0,25+0,75p1PL, nhiễu độ khó SD75 và kết hợp. Ở N120, 5 câu/kỹ năng, Bayesian có RMSE **147,38±13,30** so Staircase **204,38±16,90** trong 1PL. Chênh ghép cặp khoảng −57±17. Đúng band 54,2% so 46,8%, coverage khoảng 90,5% cho khoảng hậu nghiệm 90%.

Kịch bản kết hợp cho RMSE **231,92 so 245,86**, chênh −13,9±18,3 và coverage giảm còn 75,8%. Mean prior và generator cùng 950 tạo lợi thế phù hợp mô hình, cần công khai. ± ở đây là độ lệch chuẩn qua seed theo báo cáo, không tự gọi là khoảng tin cậy. Nguồn [Báo cáo 01-cat.md](../experiments/01-cat.md).

### Elo và Kalman

Elo default log loss **0,570±0,022**, tuned **0,567±0,021**, baseline trung bình khoảng **0,631/0,632**. Tuned AUC **0,778±0,019**, accuracy **71,3±1,5%**, RMSE xác suất **0,437±0,010**. Tuning α=200, β=0,1 là cấu hình thí nghiệm, không phải mặc định ứng dụng.

Kalman tuned Q=2 có RMSE pronunciation **10,870**, EWMA **10,855**, last score **14,131**. Speaking tương ứng **12,748**, **12,779**, **16,792**. Phân tích tuning cân bằng trên seed 601,709,809,907,1009 vẫn cho chênh rất nhỏ, không có một bên thắng mọi kỹ năng. Nguồn [Báo cáo 02-elo-kalman.md](../experiments/02-elo-kalman.md).

### FSRS

Lần đầu FSRS khoảng **7,43 lượt ôn/thẻ**, xác suất nhớ kỳ vọng ngày 90 do bộ sinh bán rã tính **73,53%**, Fixed7 **12 lượt**, **90,82%**. Trên các lượt do lịch FSRS chọn, Brier khoảng **0,203**, tương đương baseline hằng ở độ chính xác làm tròn báo cáo.

Phát hiện tương quan từ các seed gần nhau của java.util.Random dẫn tới phân tích nhạy với SplittableRandom và seed mới. FSRS còn **6,39±0,27 lượt**, recall **72,67±1,18%**, Fixed7 **12 lượt**, **95,40±0,75%**. Không giấu thay đổi kết quả. Thí nghiệm cùng bảy lượt có lịch kết thúc khác nhau, nên không phải bằng chứng công bằng rằng một lịch luôn tốt hơn.

Kết luận hợp lệ là FSRS tiết kiệm lượt trong generator đã dùng nhưng recall cuối kỳ thấp hơn. Cần hiệu chuẩn retention và đánh giá đồng thời chi phí ôn–ghi nhớ. Nguồn [Báo cáo 03-fsrs.md](../experiments/03-fsrs.md).

### Cá nhân hóa và AHP

Trong 576 fixture với bốn candidate mỗi hoạt động 5 phút, không có mục khẩn, chọn kỹ năng yếu đầu tiên đạt **100%** khi cá nhân hóa và **25%** neutral. Trong 240 cặp roadmap, ưu tiên module phù hợp **100% so 62,5%**. Thay đổi điểm Kalman có kịch bản đổi lựa chọn từ ngày 2 khi tăng và ngày 1 khi giảm. Đây là kiểm chứng phản ứng thiết kế, không phải learning gain.

AHP ma trận tỷ lệ đúng có CR gần 0. Nhiễu σ=1,2 cho 0/5 ma trận cá nhân đạt, gộp nhóm 4/5 đạt. Chỉ năm seed nên không suy rộng xác suất đạt của chuyên gia thực tế. Nguồn [Báo cáo 04-roadmap-recommendation.md](../experiments/04-roadmap-recommendation.md), [Báo cáo 05-ahp.md](../experiments/05-ahp.md).

## 5. MUST KNOW — RAG và speaking

RAG có 456 tổ hợp dự kiến, bỏ 24 do thiếu learner tương ứng, thực thi **432**, trong đó **324 TEST**. Kho riêng chứa 30 grammar và 1.118 vocabulary chunks. Embedding multilingual MiniLM 384 chiều được đệm 0 thành 768, giữ cosine trong cùng cách biến đổi. Generator là Qwen2.5-0.5B-Instruct Q4_K_M, max64 token, temperature0, seed71.

| Biến thể | Thành phần thêm |
|---|---|
| M1 | Chỉ LLM |
| M2 | Vector retrieval |
| M3 | Keyword và RRF |
| M4 | CEFR và profile |
| M5 | Quan hệ grammar |
| M6 | Lịch sử cho câu hỏi tiếp nối |

Recall@5 M2 **0,735**, CI bootstrap [0,588;0,882], M6 **0,829**, [0,686;0,943]. Mẫu có gold của hai phép tổng hợp là 34 và 35, nên không coi hiệu hai mean đó tự động là kiểm định ghép cặp. So sánh chung mẫu M3→M4 và M4→M5 có delta 0, M5→M6 delta **0,086**, CI [0;0,200].

M6 có 52/57 câu không rỗng, M1 38/51, toàn TEST có 289/324 đầu ra text. Gộp các biến thể, 14/34 trích dẫn thuộc các câu có nguồn chuẩn khớp đúng loại và khóa. Riêng M6 là 6/9 trích dẫn, và 3/18 câu ngữ pháp có ít nhất một trích dẫn đúng. Khớp ID nguồn không phải entailment. M6 p50 tổng **2,20 giây**, p95 **8,76 giây**, token đầu p50 **0,23 giây**, chịu ảnh hưởng CPU chia sẻ, cache và thứ tự. Nguồn [Báo cáo 06-rag.md](../experiments/06-rag.md).

Speaking dùng David/Zira tổng hợp. Whisper tiny.en WER **1,90% sạch**, **5,06% khi nhiễu SNR5dB**. 72 tín hiệu tổng hợp cho pitch MAE **90,21 Hz**. Phát hiện khoảng lặng dài đạt 18/18 ở sạch nhưng 0/18 ở nhiễu trong fixture. Qwen có **0/12** kết quả goals hợp lệ và **1/12** feedback hợp lệ theo validator, phần còn lại lỗi JSON/validation, còn nội dung giải thích sai trong quan sát được ghi.

Những kết quả bất lợi là lý do cần kiểm tra provider thật và người chấm, không phải bằng chứng toàn bộ tính năng production luôn hỏng. Nguồn [Báo cáo 07-speaking-feedback.md](../experiments/07-speaking-feedback.md).

## 6. SHOULD KNOW — cách giải thích metric

| Metric | Công thức hoặc ý nghĩa | Cảnh báo |
|---|---|---|
| MAE | mean(abs(y−ŷ)) | Cùng đơn vị với đại lượng |
| RMSE | sqrt(mean((y−ŷ)²)) | Phạt sai số lớn mạnh hơn, không so trực tiếp giữa thang rating và thang 0–100 |
| Accuracy | Số dự đoán đúng / số quan sát | Phụ thuộc ngưỡng và phân bố lớp |
| AUC | Khả năng xếp điểm ca dương cao hơn ca âm | Không đo calibration |
| Log loss | −mean[y ln p+(1−y)ln(1−p)] | Phạt dự đoán tự tin sai |
| Brier | mean((p−y)²) | Xác suất và calibration/discrimination cùng ảnh hưởng |
| Recall@k | Phần nguồn gold được truy xuất trong k đầu | Cần gold và mẫu số rõ |
| Coverage | Tỷ lệ θ thật nằm trong khoảng posterior | Chỉ có θ thật vì dữ liệu mô phỏng |
| WER | (Substitution+Deletion+Insertion)/N từ tham chiếu | Không phải điểm phát âm |
| SD qua seed | Biến thiên các lần mô phỏng | Không phải CI, không phải biến thiên người dùng thực |
| p50/p95 latency | Trung vị và phân vị 95 | Phụ thuộc môi trường và cách đo |

## ADVANCED — tái lập và đe dọa tính hợp lệ

Dùng [manifest SHA256](../experiments/raw/sha256-manifest.csv), [environment](../experiments/raw/environment.json), [script tái lập](../experiments/reproduce/verify.py), raw và log để đối chiếu. Không tự đổi seed sau khi xem kết quả rồi gọi đó là final evaluation. Phải giữ tách tuning, test và phân tích nhạy.

Mô phỏng biết trước quy luật sinh nên có nguy cơ ưu ái thuật toán cùng giả định. Nhiều quan sát trong cùng learner có tương quan. Ngân hàng câu nhỏ, candidate đơn giản, ít seed và mô hình local nhỏ làm phạm vi suy rộng hẹp. Manual sheet còn trống, không có inter-rater agreement hay điểm chuyên gia để báo cáo.

Cần bổ sung đánh giá mù bởi ít nhất hai người chấm theo rubric đã thống nhất, đối chứng học viên, calibration thực địa, E2E thanh toán sandbox, tải đồng thời và phục hồi worker. Đây là nhiệm vụ tương lai, không được ghi vào cột kết quả đã đạt.
