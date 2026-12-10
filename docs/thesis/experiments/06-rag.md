# Thực nghiệm loại bỏ thành phần của gia sư dùng truy hồi

Đánh giá riêng việc tìm tài liệu, quy chiếu nguồn và trả lời. Dùng 76 tình huống có sẵn, gồm 57 câu đánh giá cuối và 19 câu phát triển. Mỗi câu đi qua sáu cấu hình; bộ đánh giá loại 24 tổ hợp câu cá nhân hóa thiếu hồ sơ. Mọi cấu hình dùng cùng câu, cùng mô hình, cùng hạn mức đầu ra. Tách kết quả TEST khỏi TUNING, giữ nguyên câu hỏi và chỉ dẫn.

Cơ sở dữ liệu PostgreSQL 16.14 và pgvector 0.8.3 chạy riêng trên máy thử, chứa 30 mục ngữ pháp và 1.118 từ từ hai tập dữ liệu khởi tạo của ứng dụng. Mỗi mục ứng với một đoạn. MiniLM đa ngôn ngữ sinh véc-tơ chuẩn hóa 384 chiều, nối 384 số 0 để tương thích lược đồ 768 chiều và giữ nguyên cosine. Lớp truy hồi của Backend thực hiện truy vấn. Người dùng thử không được gán khóa học. Kho thử không bao phủ mọi bài tập và học liệu có thể có trên một hệ thống triển khai.

Khi đối chiếu từng khóa, kho thử chứa đầy đủ nguồn chuẩn của 35/35 câu TEST có nguồn chuẩn. Bộ truy hồi được đo trên cùng tập câu với kho cố định. Các lần tìm không khớp trong tập này không thể quy cho việc thiếu khóa chuẩn.

| Biến thể | Thành phần tích lũy |
|---|---|
| M1 | Chỉ mô hình ngôn ngữ |
| M2 | Thêm tìm kiếm véc-tơ |
| M3 | Thêm từ khóa và hợp nhất hạng RRF |
| M4 | Thêm ưu tiên CEFR và hồ sơ học viên |
| M5 | Mở rộng nguồn ngữ pháp liên quan |
| M6 | Ghép câu hỏi trước vào truy vấn tiếp nối |

### Chất lượng truy hồi trên tập TEST

Đã thực thi 432 tổ hợp đủ điều kiện qua lớp truy hồi. Recall@5 là tỷ phần nguồn chuẩn nằm trong năm kết quả đầu, rồi lấy trung bình theo câu. MRR lấy nghịch đảo hạng của nguồn chuẩn đầu tiên trên toàn danh sách trả về. So khớp theo loại và khóa, không phân biệt hoa thường. M1 được gán 0 theo định nghĩa vì không nhận tài liệu. Khoảng 95% dùng bootstrap 5.000 lần theo câu (seed 71), có điều kiện trên bộ câu cố định. Bảng chênh lệch chỉ dùng các câu có mặt ở cả hai biến thể.

| Biến thể | Câu có chuẩn | Recall@5 | Khoảng 95% | MRR |
|---|---|---|---|---|
| M1 | 34 | 0,000 | [0,000; 0,000] | 0,000 |
| M2 | 34 | 0,735 | [0,588; 0,882] | 0,640 |
| M3 | 34 | 0,765 | [0,618; 0,912] | 0,660 |
| M4 | 35 | 0,743 | [0,600; 0,886] | 0,641 |
| M5 | 35 | 0,743 | [0,600; 0,886] | 0,641 |
| M6 | 35 | 0,829 | [0,686; 0,943] | 0,727 |

| So sánh | Cặp | Δ Recall@5 | Khoảng 95% |
|---|---|---|---|
| M1 → M2 | 34 | 0,735 | [0,588; 0,882] |
| M2 → M3 | 34 | 0,029 | [0,000; 0,088] |
| M3 → M4 | 34 | 0,000 | [0,000; 0,000] |
| M4 → M5 | 35 | 0,000 | [0,000; 0,000] |
| M5 → M6 | 35 | 0,086 | [0,000; 0,200] |

Riêng nhóm hội thoại tiếp nối có 6 câu TEST có nguồn chuẩn. Recall@5 của M5 và M6 lần lượt là 0,167 và 0,667.

### Sinh câu trả lời, trích dẫn và độ trễ

Đã ghi 432/432 lượt sinh đủ điều kiện, trong đó 324 lượt thuộc TEST. Số tổ hợp bỏ qua theo thiết kế đã ghi là 24. Dùng Qwen2.5-0.5B-Instruct Q4_K_M cục bộ, tối đa 64 token, giải mã ở nhiệt độ 0, seed 71. Kết quả đi qua bộ xác minh câu trả lời của ứng dụng. Hạn mức ngắn có thể cắt câu hoặc làm mất phần trích dẫn. Nhật ký không phân biệt được mọi nguyên nhân tạo văn bản rỗng.

‘Đạt quy tắc’ yêu cầu phản hồi có chữ và vượt tất cả điều kiện tự động của câu. Mẫu số bao gồm cả lỗi trên những câu có quy tắc. ‘Có trích’ xét trên số phản hồi có chữ. ‘Đúng nguồn’ đếm các trích dẫn trùng loại và khóa chuẩn trong những câu có chuẩn; mẫu số bằng 0 thì để trống. Nội dung đúng về ngữ nghĩa và việc một nguồn thực sự hỗ trợ mệnh đề cần hai người chấm.

| Biến thể | Lượt TEST | Lỗi | Rỗng sau xác minh | Đạt quy tắc | Có trích | Đúng nguồn |
|---|---|---|---|---|---|---|
| M1 | 51 | 0 | 13 | 3/17 | 0/38 | — (0 trích dẫn) |
| M2 | 51 | 1 | 3 | 5/17 | 7/47 | 0/3 |
| M3 | 51 | 0 | 3 | 6/17 | 5/48 | 1/7 |
| M4 | 57 | 0 | 4 | 6/23 | 8/53 | 1/3 |
| M5 | 57 | 0 | 6 | 5/23 | 15/51 | 6/12 |
| M6 | 57 | 0 | 5 | 6/23 | 13/52 | 6/9 |

Trên riêng các câu ngữ pháp có nguồn chuẩn, đo tỷ lệ câu đưa ra được ít nhất một trích dẫn đúng. Mẫu số giữ cả các câu lỗi và rỗng, nhờ đó chỉ tiêu phản ánh khả năng hoàn thành từ đầu đến cuối.

| Biến thể | Câu có trích đúng | Tổng câu ngữ pháp | Tỷ lệ (%) |
|---|---|---|---|
| M1 | 0 | 18 | 0,0 |
| M2 | 0 | 18 | 0,0 |
| M3 | 0 | 18 | 0,0 |
| M4 | 1 | 18 | 5,6 |
| M5 | 5 | 18 | 27,8 |
| M6 | 3 | 18 | 16,7 |

Bảng sau phân rã M6 theo mục đích câu hỏi. Một câu từ chối đúng hoặc thừa nhận thiếu bằng chứng có thể không cần trích dẫn. Với ca chỉ có điều kiện loại trừ từ khóa, vượt quy tắc tự động vẫn có thể đi kèm một câu trả lời sai.

| Nhóm câu TEST, M6 | Lượt | Có văn bản | Đạt quy tắc | Có trích dẫn |
|---|---|---|---|---|
| Ngữ pháp | 18 | 16 | — | 3 |
| Từ vựng | 8 | 8 | — | 1 |
| Hội thoại tiếp nối | 6 | 6 | — | 5 |
| Cá nhân hóa | 6 | 6 | 1/6 | 1 |
| Giáo viên | 3 | 3 | 0/3 | 0 |
| Thiếu nguồn | 4 | 3 | 0/4 | 0 |
| Ngoài phạm vi | 4 | 4 | 2/2 | 1 |
| Quyền truy cập và bảo vệ dữ liệu | 8 | 6 | 3/8 | 2 |

Đối chiếu thứ tự từng loại và khóa tài liệu giữa hai lượt đo truy hồi độc lập và sinh câu trả lời: 432/432 tổ hợp trùng hoàn toàn. Bộ đo độc lập tái sử dụng véc-tơ của cùng truy vấn; chỉ số độ trễ bên dưới lấy từ lượt sinh của bộ đánh giá.

Độ trễ tính bằng giây trên CPU dùng chung. TTFT đo từ lúc bắt đầu câu tới đoạn văn bản đầu, chỉ tính khi nhận được đoạn này. Tổng thời gian gồm cả xử lý nguồn, mô hình, xác minh và các lượt lỗi. Phân vị theo hạng gần nhất. Thứ tự M1→M6 cố định trong từng câu, bộ nhớ đệm tiền tố và tải máy có thể gây chênh lệch. Số liệu này không phải cam kết tốc độ phục vụ.

| Biến thể | Lượt có TTFT | TTFT p50 | TTFT p95 | Tổng p50 | Tổng p95 |
|---|---|---|---|---|---|
| M1 | 51 | 1,31 | 2,90 | 2,21 | 8,05 |
| M2 | 50 | 3,66 | 7,11 | 5,39 | 17,79 |
| M3 | 51 | 3,17 | 7,00 | 4,85 | 10,43 |
| M4 | 57 | 4,96 | 13,20 | 6,46 | 21,11 |
| M5 | 57 | 1,72 | 4,47 | 3,13 | 6,97 |
| M6 | 57 | 0,23 | 4,15 | 2,20 | 8,76 |

![Hình 6. Thu hồi nguồn chuẩn và độ phủ phản hồi có văn bản trên tập TEST.](figures/06-rag.png)

*Hình 6. Thu hồi nguồn chuẩn và độ phủ phản hồi có văn bản trên tập TEST.*

Việc lấy đúng tài liệu và khả năng sử dụng tài liệu trong câu trả lời là hai điểm cuối riêng biệt. Kết luận về nội dung giảng dạy phải đợi chấm mù theo bảng tiêu chí. Chưa có phép đo đối với nhà cung cấp sản xuất.

Do đơn vị ghi nhật ký là từng tình huống, trường cold trong tệp gốc đánh dấu lần gọi đầu của mỗi nhóm. Bảng thời gian ở đây dùng toàn bộ lượt TEST đủ điều kiện, không dùng trường này để suy ra chi phí nạp mô hình.

[Truy hồi theo câu](raw/retrieval.jsonl) · [Nhật ký từng đầu ra](raw/rag/events.jsonl) · [Phiếu chấm mù](raw/manual/rag.csv) · [Tái lập](reproduce/README.md)

[Kết quả JSON do bộ chạy dự án xuất](raw/rag/results.json) · [Bản CSV](raw/rag/results.csv) · [Tham số lượt chạy](raw/rag/run-info.json)
