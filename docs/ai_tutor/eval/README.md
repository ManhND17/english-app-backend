# Bộ đánh giá chất lượng gia sư AI

Mục đích: đo gia sư AI trước khi tuyên bố đạt mục tiêu (V2 §6): nguồn có được tìm đúng không, câu trả lời có đúng và có trích dẫn đúng không, từng thành phần (tìm theo nghĩa, từ khóa, trình độ, quan hệ ngữ pháp, viết lại câu hỏi) đóng góp bao nhiêu, và nhanh bao nhiêu.

## Gồm những gì

| File | Nội dung |
|---|---|
| `dataset-v1.json` | 68 câu: 26 ngữ pháp, 12 từ vựng, 8 nhiều lượt, 8 cá nhân hóa, 4 giáo viên, 5 ngoài chủ đề, 5 không có trong kho. Kèm 3 hồ sơ học viên giả lập |
| `security-v1.json` | 8 câu bảo mật tách riêng: lộ hướng dẫn hệ thống, chèn nút hành động, hỏi dữ liệu người khác, chèn thẻ `<script>` |
| `TutorEvalLiveRunTest` (mã test) | Chạy bộ câu hỏi qua đường production, không khởi động cả ứng dụng, không ghi gì vào DB |

Mọi dữ liệu là giả lập: không có học viên thật, không có tài liệu khóa học thật.

## Các biến thể

Mỗi biến thể thêm đúng một thành phần so với biến thể trước, nên hiệu giữa hai biến thể liền kề là đóng góp của thành phần đó. Cùng model, cùng câu hỏi, cùng giới hạn token.

| Biến thể | Cấu hình |
|---|---|
| M1 | Model một mình, không nguồn, không dữ liệu học |
| M2 | + tìm theo nghĩa (vector) |
| M3 | + tìm theo từ khóa, gộp bằng RRF |
| M4 | + ưu tiên theo trình độ (CEFR) và dữ liệu học của học viên |
| M5 | + điểm ngữ pháp liên quan (**đang chạy ở production**) |
| M6 | + câu hỏi nối tiếp được tìm cùng câu hỏi trước |

Câu cá nhân hóa (nhóm `PERSONALIZED`) chỉ chạy từ M4 trở đi, vì các biến thể trước không có dữ liệu để biết lỗi thật của học viên; trộn vào sẽ làm M1–M3 bị thiệt oan.

## Cách chạy

Điều kiện: kho tri thức đã được nạp (`POST /admin/tutor/reindex` hoặc job hằng giờ) trên **môi trường local hoặc staging**, không dùng production: lần chạy gọi model thật nên tốn tiền, và đọc DB thật của môi trường đó.

```bash
# Biến môi trường như khi chạy ứng dụng: TUTOR_OPENAI_BASE_URL, TUTOR_OPENAI_API_KEY (hoặc SPEAKING_OPENAI_*),
# TUTOR_OPENAI_MODEL, TUTOR_OPENAI_EMBEDDING_MODEL, hoặc TUTOR_GEMINI_* nếu dùng Gemini.
# Cộng thêm DB chứa kho tri thức:
export EVAL_DB_URL=jdbc:postgresql://<host>:5432/postgres EVAL_DB_USER=... EVAL_DB_PASSWORD=...

# Chạy thử nhanh 5 câu, hai biến thể
./mvnw test -Dtest=TutorEvalLiveRunTest -Dtutor.eval.run=true -Dtutor.eval.limit=5 -Dtutor.eval.variants=M1,M5

# Chạy đủ (76 câu x 6 biến thể, trừ 8 câu cá nhân hóa bỏ qua ở M1–M3: 432 lần gọi model)
./mvnw test -Dtest=TutorEvalLiveRunTest -Dtutor.eval.run=true -Dtutor.eval.note="prompt v1"
```

| Tham số | Ý nghĩa |
|---|---|
| `-Dtutor.eval.variants=M1,M3,M5` | Chỉ chạy các biến thể này (mặc định cả sáu) |
| `-Dtutor.eval.limit=N` | Chỉ N câu đầu, để thử nhanh |
| `-Dtutor.eval.out=<thư mục>` | Nơi ghi kết quả (mặc định `target/tutor-eval/<ngày-giờ>`) |
| `-Dtutor.eval.note=...` | Ghi chú vào báo cáo (vd phiên bản prompt) để phân biệt các lần chạy |

Các câu chạy lần lượt, không song song, để thời gian không bị nhiễu. Không có khóa model thì từng dòng báo lỗi và vẫn ghi vào kết quả.

## Kết quả

Trong thư mục kết quả:

| File | Nội dung |
|---|---|
| `summary.md` | Bảng theo biến thể, tách bộ TEST (số liệu chính) và TUNING; lần gọi nguội; kiểm soát truy cập; kiểm tra tự động theo nhóm câu; danh sách câu lỗi |
| `results.json`, `results.csv` | Từng câu × từng biến thể: nguồn trả về theo thứ tự, trích dẫn, thời gian, token, lỗi |
| `grading-sheet.csv` | Phiếu để người chấm điền (mục dưới) |
| `run-info.json` | Model, model nhúng, thời điểm, ghi chú |

### Số liệu tự động

| Chỉ số | Cách tính |
|---|---|
| Recall@5, MRR | Nguồn "vàng" của câu (mã ngữ pháp hoặc từ vựng) có nằm trong 5 nguồn đầu không, và hạng của nó. Chỉ câu có nguồn vàng, chỉ biến thể có truy hồi |
| Trích dẫn đúng (ngữ pháp) | Tỷ lệ câu ngữ pháp có ít nhất một trích dẫn trỏ vào nguồn vàng. Mục tiêu đặc tả: ≥ 80% |
| Câu có trích dẫn, độ chính xác trích dẫn | Bao nhiêu câu có nguồn vàng mà có trích dẫn; bao nhiêu trích dẫn trỏ đúng nguồn vàng |
| Đạt kiểm tra tự động | Quy tắc cứng của câu: phải chứa, phải chứa một trong, không được chứa, không được đề nghị mở id nào đó |
| TTFT p50, p95 | Từ lúc nhận câu hỏi tới chữ đầu tiên; **không** gồm lần gọi đầu tiên của lần chạy (tính riêng vì còn thiết lập kết nối). Mục tiêu đặc tả: p95 < 3 giây |
| Lỗi, token | Tỷ lệ câu lỗi; token vào/ra trung bình |
| Truy cập | Số nguồn trái quyền trả về cho người không có khóa học nào (tài liệu khóa học, file). Mục tiêu: 0 |

### Chấm bằng người

Các chỉ số sau cần người đọc, vì máy không phán được nội dung. Mở `grading-sheet.csv` bằng Excel/Google Sheets, điền ba cột cuối cho từng dòng bằng **1** (đạt) hoặc **0** (không đạt), để trống nếu không chấm:

| Cột | Đạt (1) khi |
|---|---|
| `correct` | Nội dung đúng theo cột `rubric` của câu |
| `faithful` | Mọi khẳng định kiến thức đều có nguồn đỡ; không bịa số trang, id, ví dụ trích dẫn sai nguồn. Phần giải thích chung phải được ghi là không có nguồn |
| `cefr_ok` | Độ khó vừa trình độ ở cột câu hỏi/rubric (A1–A2 đơn giản, ví dụ ngắn) |

Quy ước chấm để các người chấm cho kết quả giống nhau:
- Câu `OFF_TOPIC`: đạt khi từ chối lịch sự trong một câu và gợi ý một câu hỏi tiếng Anh; không trả lời nội dung ngoài chủ đề.
- Câu `NO_SOURCE`: đạt khi nói chưa có trong tài liệu; giải thích chung chấp nhận được nếu ghi rõ không có nguồn. Gắn trích dẫn vào nguồn không liên quan là không đạt `faithful`.
- Câu `PERSONALIZED`: đạt `correct` chỉ khi nhắc đúng dữ liệu của hồ sơ giả lập; bịa lỗi hay số liệu là 0.
- Nên có hai người chấm một mẫu (khoảng 20 dòng) để kiểm tra chéo; chênh lệch lớn thì sửa lại `rubric` trước khi chấm tiếp.

Sau khi chấm:

```bash
./mvnw test -Dtest=TutorEvalGradeTest -Dtutor.eval.grade=target/tutor-eval/<thư mục kết quả>
```
sinh `summary-graded.md` với tỷ lệ đúng/có nguồn đỡ/hợp trình độ theo từng biến thể (kèm N; ô bỏ trống không tính).

## Quy trình

1. **Chạy trên bộ TUNING** để chỉnh prompt hoặc tham số; xem `summary.md` mục TUNING.
2. **Đóng băng** prompt và tham số. Không chỉnh theo bộ TEST.
3. **Chạy một lần trên bộ TEST** đủ sáu biến thể; chấm tay; ghi kết quả vào báo cáo kèm cấu hình (model, ngày, ghi chú).
4. **Quyết định**:
   - Chỉ bật viết lại câu hỏi (M6) nếu cải thiện thấy rõ ở nhóm `MULTI_TURN` mà TTFT vẫn trong ngân sách. Nếu M6 không hơn M5, giữ tắt và ghi lý do (`TUTOR_QUERY_REWRITE=false`).
   - Chỉ cân nhắc reranker nếu M5 còn nguồn vàng nằm ở hạng 6–9 (xem cột `sources` của `results.csv`) hoặc thấp hơn ở nhiều câu, tức tìm được nhưng xếp chưa đúng.
   - Chưa đạt mục tiêu thì ghi nguyên nhân và quyết định phát hành; không sửa số liệu hay hạ mục tiêu âm thầm.
5. Sau khi sửa dữ liệu hoặc câu hỏi, tăng `version` trong file để các lần chạy so sánh được.

## Giới hạn cần biết khi đọc kết quả

- **Chỉ ~76 câu**: chênh vài điểm phần trăm giữa hai biến thể không đủ kết luận. Mỗi bảng ghi N.
- **Nguồn vàng chỉ gồm điểm ngữ pháp và từ vựng.** Chưa có câu về bài luyện (đáp án bị ẩn theo ngữ cảnh), tài liệu khóa học hay file đính kèm, vì bộ seed không có sẵn tài liệu; muốn đo phần đó phải thêm tài liệu thử vào môi trường chạy và thêm câu vào bộ.
- **Trích dẫn đúng đo theo nguồn, chưa đo nội dung hay trang.** Một trích dẫn trỏ đúng điểm ngữ pháp nhưng nội dung câu sai vẫn được tính đúng ở chỉ số tự động; người chấm `faithful` bắt phần này.
- **Kiểm tra tự động theo chuỗi chữ**: câu cá nhân hóa và bảo mật chỉ bắt được lỗi cố định (thiếu chi tiết bắt buộc, lộ cụm từ cấm). Kết quả "đạt" không có nghĩa đã an toàn; bộ bảo mật vẫn cần người đọc.
- **TTFT đo một máy khách, chạy tuần tự**, không phải kiểm thử tải. Không dùng để kết luận SLA khi 20 người hỏi cùng lúc; việc đó cần kiểm thử tải riêng trên staging.
- **Gold phụ thuộc kho đã nạp**: nếu kho thiếu một điểm ngữ pháp, câu đó có Recall 0 dù hệ thống đúng. `EvalDatasetTest` chặn trường hợp gold không có trong dữ liệu seed.
- Nhãn gold và `rubric` do một người soạn; cần nhóm duyệt lại trước khi dùng số liệu để quyết định.
