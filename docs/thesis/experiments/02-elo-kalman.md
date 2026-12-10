# Dự đoán đáp án và điểm kỹ năng

Thí nghiệm so sánh dự đoán trước khi thấy đáp án hoặc điểm kế tiếp. Dùng EloEvaluation và KalmanEvaluation của mô-đun Admin, cùng các đường cơ sở chạy trên chính chuỗi quan sát đó.

Elo dùng 64 người và 80 câu cho mỗi seed. Năng lực và độ khó được rút đều trong [750, 1500]. Xác suất sinh đáp án bằng 0,10 + 0,86 / (1 + exp((độ khó − năng lực − 40 sin(t/1150))/185)). Cả hai mức CEFR ban đầu để trống. Đường cơ sở dùng tỷ lệ đúng có làm trơn theo người hoặc theo câu. Mỗi chuỗi có 8.000 đáp án, 6.400 lượt đầu để tích lũy trạng thái và 1.600 lượt sau để chấm dự đoán tuần tự.

Với Kalman, mỗi kỹ năng có 48 người, 80 ngày, mỗi ngày một điểm. Trạng thái thật khởi tạo đều 30–80, mỗi ngày đổi 0,1 + 1,9Z rồi chặn 10–95, với Z chuẩn tắc. Điểm đo thêm nhiễu chuẩn SD 10 ở phát âm hoặc 12 ở luyện nói, chặn 0–100. Chấm 16 ngày cuối, 768 dự đoán/kỹ năng/seed. So sánh với điểm gần nhất và trung bình trượt mũ α = 0,2. Hai kỹ năng dùng cùng seed nên không gộp như hai mẫu độc lập.

Seed 71 dùng riêng cho dò lưới. Trên năm quần thể mới sinh từ seed 107, 211, 307, 401, 503, giữ nguyên tham số đã chọn. Dự đoán được ghi trước khi cập nhật bằng nhãn hiện tại. Cả đường cơ sở và mô hình đều có cùng lịch sử tại thời điểm dự đoán. Tham số chọn trên tập phát triển được ghi dưới đây.

| Mô hình | α hoặc Q | β (Elo) | Hàm mất mát tập phát triển |
|---|---|---|---|
| Elo | 200,00 | 0,10 | 0,5369 |
| PRONUNCIATION | 2,00 | — | 10,3948 |
| SPEAKING | 2,00 | — | 12,2007 |

| Bài toán | Phương pháp | N/seed | RMSE | Log-loss | AUC | Đúng (%) Elo / MAE điểm |
|---|---|---|---|---|---|---|
| Elo | Elo-default | 1600 | 0,439 ± 0,010 | 0,570 ± 0,022 | 0,776 ± 0,020 | 71,1 ± 1,9 |
| Elo | Elo-tuned | 1600 | 0,437 ± 0,010 | 0,567 ± 0,021 | 0,778 ± 0,019 | 71,3 ± 1,5 |
| Elo | ItemMean | 1600 | 0,469 ± 0,006 | 0,632 ± 0,013 | 0,694 ± 0,018 | 65,0 ± 2,1 |
| Elo | StudentMean | 1600 | 0,469 ± 0,005 | 0,631 ± 0,010 | 0,695 ± 0,014 | 65,3 ± 1,4 |
| PRONUNCIATION | EWMA | 768 | 10,855 ± 0,258 | — | — | 8,70 ± 0,24 |
| PRONUNCIATION | Kalman-default | 768 | 11,005 ± 0,254 | — | — | 8,83 ± 0,23 |
| PRONUNCIATION | Kalman-tuned | 768 | 10,870 ± 0,255 | — | — | 8,72 ± 0,22 |
| PRONUNCIATION | Last | 768 | 14,131 ± 0,245 | — | — | 11,33 ± 0,20 |
| SPEAKING | EWMA | 768 | 12,779 ± 0,288 | — | — | 10,25 ± 0,27 |
| SPEAKING | Kalman-default | 768 | 12,881 ± 0,284 | — | — | 10,35 ± 0,25 |
| SPEAKING | Kalman-tuned | 768 | 12,748 ± 0,284 | — | — | 10,24 ± 0,25 |
| SPEAKING | Last | 768 | 16,792 ± 0,302 | — | — | 13,45 ± 0,25 |

![Hình 2. Sai số dự đoán trên dữ liệu độc lập. Thanh sai số biểu thị SD giữa năm seed.](figures/02-du-bao.png)

*Hình 2. Sai số dự đoán trên dữ liệu độc lập. Thanh sai số biểu thị SD giữa năm seed.*

Elo đã chọn đạt log-loss khoảng 0,567, thấp hơn cả hai đường cơ sở (khoảng 0,63). Với Kalman, EWMA có RMSE trung bình thấp hơn một chút ở phát âm, còn Kalman đã chọn có RMSE thấp hơn một chút ở luyện nói. Cả hai bộ làm trơn dự đoán tốt hơn điểm gần nhất trên quá trình sinh này. Chênh lệch nhỏ giữa Kalman và EWMA chưa đủ để chọn một phương pháp cho mọi kỹ năng.

[Tập phát triển](raw/tuning.csv) · [Kết quả tập đánh giá](raw/prediction.csv)

## Đối chứng có cùng ngân sách chọn tham số

Thực hiện thêm phép kiểm tra độ nhạy sau phân tích chính. EWMA và Kalman cùng thử bảy giá trị trên seed phát triển 71. EWMA chọn α trong {0,05; 0,10; 0,15; 0,20; 0,25; 0,30; 0,40}, còn Kalman chọn Q trong {0; 0,25; 0,5; 1; 2; 4; 8}. Giữ nguyên phương sai quan sát 100 ở phát âm, 144 ở luyện nói và phương sai khởi tạo 400. Kiểm tra hàm EWMA khớp kết quả lớp đánh giá của ứng dụng khi α = 0,20.

Chấm lại trên năm seed mới 601, 709, 809, 907, 1009, mỗi seed 768 dự báo/kỹ năng. Bảng ghi trung bình ± SD giữa seed. Δ là RMSE Kalman trừ RMSE EWMA, tính theo cặp.

| Kỹ năng | Dự báo | α | Q | RMSE EWMA | RMSE Kalman | Δ |
|---|---|---|---|---|---|---|
| Phát âm | 3840 | 0,15 | 2,00 | 10,537 ± 0,189 | 10,561 ± 0,194 | 0,024 ± 0,016 |
| Luyện nói | 3840 | 0,10 | 2,00 | 12,356 ± 0,227 | 12,325 ± 0,222 | -0,030 ± 0,009 |

Dấu của chênh lệch vẫn phụ thuộc kỹ năng khi hai phương pháp có cùng số cấu hình để lựa chọn. Sai khác chỉ ở mức phần trăm của một điểm trên thang 100.

[Lưới phát triển](raw/ewma-grid.csv) · [Đánh giá độc lập](raw/ewma-independent.csv) · [Mã đối chiếu](reproduce/EwmaSensitivity.java)
