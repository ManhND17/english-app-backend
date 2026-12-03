# Giới hạn suy luận và công việc cần thực hiện

| Kết quả hiện có | Giới hạn | Phép đo cần bổ sung |
|---|---|---|
| CAT có năng lực và độ khó thật do bộ mô phỏng cung cấp | Ngân hàng 48 câu của một kỹ năng, prior và phân bố phản hồi cố định | So với bài chuẩn độc lập và các ngân hàng được định chuẩn theo kỹ năng. Báo sai số từng bậc và độ phủ. |
| Elo và Kalman dự đoán quan sát tương lai trên các quần thể mới sinh | Mô hình sinh có giả định về độ khó, tốc độ tiến bộ và nhiễu | Giữ riêng học viên, tách thời gian huấn luyện và dự báo. So với cùng đường cơ sở, báo chênh lệch theo học viên. |
| FSRS điều chỉnh lịch theo đáp án | Bộ sinh dùng bán rã ở mức thẻ. Các lịch có số lần ôn thực tế khác nhau ngay cả khi cùng trần | Theo dõi xác suất nhớ ở cùng thời điểm kiểm tra, số phút học và số lần nhắc. Ghi nhận thẻ bị bỏ qua. |
| Kế hoạch và lộ trình thay đổi theo hồ sơ | Tỷ lệ khớp ưu tiên là một thuộc tính của quy tắc chọn. Các tổ hợp trong lưới có quan hệ với nhau | Phân nhóm ngẫu nhiên hoặc ghép cặp người học theo tiền kiểm, mục tiêu, ngân sách. Thu hậu kiểm và tỷ lệ hoàn thành theo nhóm. |
| AHP khôi phục tỷ trọng đã biết | Ma trận và nhiễu tổng hợp, CR chỉ đo tính nhất quán nội bộ | Thu ma trận độc lập từ chuyên gia; ghi CR từng người và của nhóm trước khi thống nhất. |
| Truy hồi và sinh câu trả lời qua sáu cấu hình thật | Nguồn chuẩn hữu hạn, mô hình ngôn ngữ nhỏ, giới hạn 64 token, một bộ câu hỏi. Khóa trích dẫn đúng chưa xác lập độ chính xác của mệnh đề | Chấm mù câu trả lời và bằng chứng. Lặp trên kho học liệu đại diện và nhiều phiên độc lập. |
| ASR, cao độ, khoảng lặng và phản hồi có cấu trúc | Giọng tổng hợp, âm đơn tần, dữ liệu ngắn. Một đầu ra qua kiểm tra định dạng vẫn có thể sai nội dung | Thu giọng tiếng Anh của người học có đồng thuận; phiên âm và chấm phát âm độc lập. Chạy lại trên cả giọng và môi trường thu đa dạng. |

## Chấm mù hai người

1. Người điều phối giữ riêng bảng ánh xạ mã và chỉ chuyển cho mỗi giảng viên các dòng mang mã A hoặc B tương ứng. Giữ nguyên tiêu chí và phân tập trước khi mở điểm. Các hàng chỉ chứa câu trả lời dùng được; dùng tỷ lệ lỗi hoặc rỗng trong báo cáo để phản ánh phần thiếu. Không điền điểm giả cho các hàng thiếu.
2. Với gia sư, đối chiếu câu hỏi, yêu cầu từng tình huống, nội dung trả lời và các đoạn tài liệu đã cung cấp. Chấm riêng đúng nội dung, có căn cứ và phù hợp trình độ. Khi cần bậc mục tiêu hoặc lịch sử hội thoại, dùng bộ đề gốc theo mã câu do người điều phối tra, không tiết lộ biến thể. Với phản hồi nói, chấm đúng lỗi, mức cụ thể và khả năng áp dụng. Dùng giá trị 0/1; NA chỉ áp dụng khi tiêu chí không thích hợp. Ghi lý do cho mỗi điểm 0 hoặc NA.
3. Khóa hai bảng điểm trước khi đối chiếu. Cho từng tiêu chí, báo số cặp đủ điểm, tỷ lệ đồng thuận, Cohen κ = (pₒ − pₑ)/(1 − pₑ). pₒ là tỷ lệ đồng thuận quan sát; pₑ lấy từ tích các tỷ lệ biên. Khi pₑ = 1, ghi “không xác định”. Ghi riêng tỷ lệ NA và số đầu ra thiếu. Thảo luận bất đồng sau khi tính chỉ số. Một mẫu phản hồi nói hợp lệ chưa đủ để ước lượng độ tin cậy có ý nghĩa.
4. Với thu âm thật, dùng mã ẩn danh và bảng đồng thuận riêng. Hai người phiên âm độc lập trước khi tính WER. Chấm 0–4 cho phát âm, độ trôi chảy và hoàn thành mục tiêu; báo đồng thuận có trọng số và số người học riêng biệt. Không suy từ cao độ tín hiệu tổng hợp sang điểm phát âm.

[Phiếu gia sư](raw/manual/rag.csv) · [Phiếu phản hồi nói](raw/manual/speaking.csv) · [Phiếu thu giọng thật](raw/manual/speech-fieldwork.csv) · [Mô tả mức chấm](raw/manual/rater-anchors.csv) · [Bảng mã dành cho điều phối viên](raw/manual/mapping.csv)

## Phạm vi dịch vụ và chi phí

Đợt đo này dùng PostgreSQL thử nghiệm và các mô hình tải công khai chạy trên CPU. Để so với Gemini, Azure Speech hoặc một dịch vụ sinh có tính phí, cần xác định nhà cung cấp, phiên bản, số lượt, lượng âm thanh hoặc token và trần chi phí, sau đó xin duyệt trước khi gọi. Chưa công bố số đo chạy thật với các nhà cung cấp này. Bằng chứng về hiệu quả học tập cần một nghiên cứu với người học và thước đo độc lập.
