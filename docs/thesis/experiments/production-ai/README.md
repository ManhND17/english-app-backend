# Chương 5. Thử nghiệm các dịch vụ trí tuệ nhân tạo của NexLingo

**Ngày thực hiện 13/12/2026. Trạng thái thử nghiệm sơ bộ:** Chưa thu được phản hồi từ nhà cung cấp. Chưa thực hiện lượt đánh giá có tính phí trên toàn bộ tập kiểm thử.

## 1. Mục tiêu và điều kiện đánh giá

Thử nghiệm nhằm xác định khả năng truy xuất và dẫn nguồn của gia sư AI, khả năng nhận dạng và chấm phát âm tiếng Anh, tính hợp lệ của hội thoại, kết quả đánh giá mục tiêu và phản hồi sửa lỗi. Phép đo sử dụng mã Backend tại phiên bản `d3b3c27fde69f1f62f183f1bca99f43b11c898bd`, cơ sở dữ liệu PostgreSQL 16.14 và pgvector 0.8.3 tạo riêng cho thử nghiệm. Dữ liệu gồm học liệu mẫu, hồ sơ giả lập và giọng đọc tổng hợp. Không sử dụng dữ liệu người dùng thực.

[Cấu hình đọc được](runs/20261213T141416Z-pilot/config.json) chọn GPT-4.1 mini để trả lời, text-embedding-3-small với 768 chiều để biểu diễn văn bản, Gemini 3.5 Flash cho hội thoại và đánh giá, Azure Speech tại Japan East cho nhận dạng và phát âm. Đây là giá trị mặc định của Backend. Cờ Tutor mặc định tắt và chưa xác minh được các biến thay thế trên máy chủ triển khai.

## 2. Thiết kế thử nghiệm

Bộ đánh giá gia sư có 76 câu, trong đó 19 câu dùng cho hiệu chỉnh và 57 câu dùng cho kiểm thử. Có 35 câu kiểm thử gắn nguồn chuẩn. Từ M1 đến M6, hệ thống lần lượt bổ sung truy xuất vector, tìm kiếm từ khóa, hồ sơ người học, quan hệ ngữ pháp và ngữ cảnh lượt trước. M1–M3 không nhận hồ sơ nên mỗi biến thể loại sáu câu cá nhân hóa. Tổng số tổ hợp đủ điều kiện là 324.

![Số câu đủ điều kiện theo biến thể](runs/20261213T141416Z-pilot/design.png)

*Hình 1. Quy mô tập kiểm thử theo từng biến thể của gia sư AI.*

Lượt sơ bộ dùng câu G03 có hai nguồn chuẩn nằm trong 40 đoạn học liệu đầu tiên, một câu đọc dưới hai điều kiện âm thanh và hai tình huống giao tiếp trình độ A2. Một tình huống không đạt mục tiêu, tình huống còn lại đạt mục tiêu nhưng có lỗi ngữ pháp. Các phép đánh giá dùng đầu vào cố định để lỗi chép lời không làm sai lệch việc kiểm tra phản hồi văn bản.

## 3. Kết quả thực hiện

| Phép đánh giá | Số lượt sơ bộ | Lượt bị chặn | Phản hồi từ API |
|---|---:|---:|---:|
| Gia sư AI, M1–M6 | 6 | 6 | 0 |
| Nhận dạng lời nói | 2 | 2 | 0 |
| Chấm phát âm | 2 | 2 | 0 |
| Sinh câu trả lời hội thoại | 2 | 2 | 0 |
| Xác định mức hoàn thành mục tiêu | 2 | 2 | 0 |
| Phản hồi sửa lỗi | 2 | 2 | 0 |
| **Tổng** | **16** | **16** | **0** |

![Các lượt bị chặn trước khi gọi dịch vụ](runs/20261213T141416Z-pilot/status.png)

*Hình 2. Trạng thái 16 lượt thử sơ bộ, chưa tính bước lập chỉ mục học liệu.*

Bước tạo vector cho 40 đoạn học liệu dừng do thiếu khóa. M2–M6 đều ghi nhận lỗi tạo vector truy vấn. Cơ chế dự phòng của Backend không có chỉ mục hợp lệ để đánh giá. Cả sáu biến thể đều dừng trước khi sinh câu trả lời. Dịch vụ nhận dạng chuyển sang nhánh dự phòng do thiếu cấu hình Azure, sau đó dừng vì thiếu khóa Gemini. Hai lượt chấm phát âm dừng tại bước kiểm tra khóa Azure. Các phép gọi hội thoại, mục tiêu và sửa lỗi đều bị chặn tại lớp xác thực cấu hình.

Nhật ký ghi nhận 21 kiểm thử Java hoàn tất, gồm 20 kiểm thử dữ liệu, quy tắc và cách tính chỉ số cùng một kiểm thử điều phối. Kiểm thử điều phối lưu cả lỗi từng tác vụ. Trạng thái thành công của kiểm thử Java chỉ xác nhận quy trình thu thập đã chạy xong.

| Chỉ số | Kết quả | Căn cứ |
|---|---|---|
| Recall@5 và tỷ lệ trích dẫn đúng nguồn | Chưa xác định | Chưa có chỉ mục và câu trả lời có trích dẫn để đối chiếu |
| WER theo điều kiện âm thanh | Chưa xác định | Chưa có bản chép lời |
| Điểm phát âm và độ chính xác đánh giá mục tiêu | Chưa xác định | Chưa có điểm hoặc dự đoán |
| Tỷ lệ đầu ra hợp lệ và tỷ lệ lỗi dịch vụ | Chưa xác định | Không có lượt gọi API đủ điều kiện |
| Độ trễ P50 và P95 | Chưa xác định | Thời gian ghi nhận chỉ phản ánh xử lý nội bộ trước khi dừng |

## 4. Nhận xét và giới hạn

Chưa có căn cứ xếp hạng sáu biến thể, nhận xét độ chính xác của dịch vụ hoặc suy luận hiệu quả học tập. Lượt thử này không sử dụng phản hồi giả lập hay kết quả từ mô hình chạy cục bộ. Khi có phản hồi thật, cần đánh giá riêng tính đúng về nội dung, mức độ phù hợp của hội thoại và khả năng nguồn trích dẫn chứng minh câu trả lời. Phản hồi đúng cấu trúc chỉ là điều kiện để tiếp tục đánh giá.

## 5. Dữ liệu kiểm chứng

- [Phương pháp, công thức, dự toán và cách tái lập](protocol.md) cùng [bảng dự toán chi tiết](runs/20261213T141416Z-pilot/estimate.json).
- [Danh sách đầu vào và mã kiểm tra](runs/20261213T141416Z-pilot/inputs.json) cùng [thời lượng, điều kiện và mã kiểm tra âm thanh](runs/20261213T141416Z-pilot/audio.json).
- [Nhật ký thực thi](runs/20261213T141416Z-pilot/execution.txt), [sự kiện gốc JSONL](runs/20261213T141416Z-pilot/events.jsonl), [bảng sự kiện CSV](runs/20261213T141416Z-pilot/events.csv), [chỉ số JSON](runs/20261213T141416Z-pilot/metrics.json) và [chỉ số CSV](runs/20261213T141416Z-pilot/metrics.csv). Giá trị không xác định được lưu dưới dạng null hoặc ô trống.
- Hai lượt chuẩn bị trước đó dừng do [tiến trình khởi động cụm tạm bị treo](runs/20261213T141129Z-pilot/execution.txt) và [lỗi biên dịch lớp đo](runs/20261213T141221Z-pilot/execution.txt). Hai lượt này chưa thực thi phép đo AI.
