# Nhận dạng tiếng nói và phản hồi luyện nói

Đánh giá ba khâu với đầu vào đã biết trước: nhận dạng câu, phân tích âm thanh và sinh phản hồi có cấu trúc. Bộ thử không dùng bản ghi hay điểm thi của sinh viên.

### Nhận dạng tiếng Anh

Tổng hợp 12 câu tiếng Anh bằng hai giọng Windows David và Zira. Với mỗi bản WAV, giữ bản sạch và tạo bản có nhiễu trắng ở SNR 5 dB (seed 71 cộng số thứ tự). Dùng cùng Whisper tiny.en chạy cục bộ, giải mã tham lam, so với câu nguyên bản đã chuẩn hóa chữ thường và dấu câu. WER = (thay + xóa + chèn) / số từ chuẩn. Đường đối chứng là chính tín hiệu sạch. Mô hình này là phép đối chứng ngoại tuyến độc lập cho ASR; hệ thống còn có đường tích hợp dịch vụ đám mây.

| Giọng | Tín hiệu | Câu | Lỗi từ | Từ chuẩn | WER (%) | Trung vị (s) |
|---|---|---|---|---|---|---|
| David | clean | 12 | 2 | 79 | 2,53 | 1,25 |
| David | snr5 | 12 | 4 | 79 | 5,06 | 1,17 |
| Zira | clean | 12 | 1 | 79 | 1,27 | 1,02 |
| Zira | snr5 | 12 | 4 | 79 | 5,06 | 1,04 |

Tổng WER từ 3/158 = 1,90% ở điều kiện sạch lên 8/158 = 5,06% khi thêm nhiễu. Chênh lệch 3,16 điểm phần trăm có khoảng bootstrap 95% [0,00; 7,59], 5.000 lần lấy lại mẫu theo 12 câu, giữ hai giọng và hai điều kiện trong cùng cụm. Hai giọng tổng hợp không đại diện cho giọng người học Việt Nam.

### Đặc trưng âm học của ứng dụng

Sinh PCM mono 16 kHz dài hai giây, tần số chuẩn 110, 180 hoặc 270 Hz, khoảng lặng 0, 200, 400 hoặc 600 ms, nhiễu Gaussian SD 0 hoặc 0,035; mỗi điều kiện có ba seed 107, 211, 307. So trung vị cao độ của từng tín hiệu với tần số chuẩn. Nhóm khoảng lặng dài dùng tối thiểu 400 ms.

| SD nhiễu | Tín hiệu | Có cao độ | MAE cao độ (Hz) | Phát hiện khoảng lặng dài | Báo sai khi 0 ms |
|---|---|---|---|---|---|
| 0,000 | 36 | 36 | 90,21 | 18/18 | 0/9 |
| 0,035 | 36 | 36 | 90,21 | 0/18 | 0/9 |

![Hình 7. WER khi thêm nhiễu và độ nhạy của bộ phát hiện khoảng lặng trên các tín hiệu kiểm soát.](figures/07-tieng-noi.png)

*Hình 7. WER khi thêm nhiễu và độ nhạy của bộ phát hiện khoảng lặng trên các tín hiệu kiểm soát.*

### Đánh giá mục tiêu và phản hồi từng lượt

Chọn trước 12 phát ngôn A2 cho sáu tình huống. Trong đó 8 câu đạt mục tiêu giao tiếp, 4 câu lạc mục tiêu, 2 câu chứa lỗi ngữ pháp chủ đích. Cả hai tác vụ gọi SpeakingAiClient với Qwen2.5-0.5B-Instruct cục bộ, xác thực đầu ra bằng quy tắc của ứng dụng, hạn mức máy chủ 256 token. Đã ghi 24/24 đầu ra. Mỗi tác vụ chạy một lần/câu; độ trễ gồm thời gian xác thực và lỗi.

| Tác vụ | Lượt | Đầu ra hợp lệ | Phân loại lỗi | Trung vị (s) |
|---|---|---|---|---|
| goal | 12 | 0 | HttpTimeoutException × 1, IllegalArgumentException × 11 | 23,40 |
| turn | 12 | 1 | IllegalArgumentException × 11 | 21,46 |

Ở tác vụ mục tiêu, 0/12 lượt vừa trả kết quả hợp lệ vừa khớp nhãn đã đặt. Có 0 lượt đưa ra quyết định hợp lệ. Đối chứng luôn dự đoán đạt cho kết quả 8/12 trên cùng câu. Mẫu nhỏ và giới hạn sinh ngắn ảnh hưởng mạnh tới kết quả. Không chấm điểm chất lượng sư phạm khi đầu ra bị từ chối.

Trong lượt hợp lệ duy nhất của đợt đo lưu tại đây, mô hình đổi “She work here.” thành “She works here.” nhưng lặp lại cùng đề xuất và giải thích rằng câu cần ở thì quá khứ. Sửa hình thức phù hợp với chủ ngữ ngôi thứ ba số ít ở hiện tại, còn lời giải thích sai về thì. Đây là đối chiếu văn bản của một trường hợp, chưa phải điểm chấm của giảng viên.

Hai giảng viên có thể chấm riêng độ chính xác, tính cụ thể và khả năng thực hành của phản hồi. Các ô đánh giá đang để trống. Độ đồng thuận phát âm với người chấm và hiệu quả sau luyện tập vẫn cần thu thập.

[Tín hiệu và câu chuẩn](raw/audio/references.csv) · [Nhận dạng theo câu](raw/asr.csv) · [Đặc trưng âm học](raw/acoustic.csv) · [Phản hồi mô hình](raw/speaking-feedback.json) · [Phiếu chấm](raw/manual/speaking.csv)
