# So sánh trắc nghiệm thích ứng Bayes và Staircase

Mục tiêu là ước lượng sai số của hai cách chọn câu khi biết năng lực thật của người học mô phỏng. Cùng một ngân hàng 48 câu, mỗi bậc A1–C2 có tám câu. Mỗi phương pháp nhận cùng năng lực, độ khó thật và seed phản hồi cho từng người. Hai phương pháp có thể chọn câu khác nhau và tiêu thụ số ngẫu nhiên theo thứ tự khác nhau.

Dùng trực tiếp CatSimulation, ngân hàng tổng hợp và bốn kịch bản của dịch vụ kiểm chứng Admin. Bayes dùng lưới 300–2060, bước 8, prior Gaussian 950 ± 300 và lựa chọn theo phương sai hậu nghiệm kỳ vọng. Staircase tăng hoặc giảm một bậc sau mỗi đáp án. Mỗi kỹ năng có 4 hoặc 5 câu, tương ứng độ dài bài đầu vào hoặc cuối kỳ. Ở mỗi cấu hình chạy 40 và 120 người trên từng seed 107, 211, 307, 401, 503. Đây là ngân hàng đại diện cho một kỹ năng. Các cỡ mẫu dùng lại seed nên có chồng lặp. Không cộng các hàng thành số người độc lập.

Năng lực thật lấy mẫu từ Gaussian 950 ± 300 điểm, chặn trong [300, 2060]. Phân bố sinh phù hợp với prior của Bayes và có thể tạo lợi thế cho phương pháp này. Trong điều kiện 1PL, đáp án được lấy mẫu từ xác suất đúng p của mô hình. Kịch bản đoán mò dùng 0,25 + 0,75p. Kịch bản sai độ khó cộng nhiễu Gaussian có độ lệch chuẩn 75 điểm. Kịch bản kết hợp áp dụng cả hai. Giữ nguyên prior, ngân hàng và ngưỡng trong tất cả các lần chạy.

Bảng ghi trung bình ± độ lệch chuẩn mẫu qua năm seed. Δ là RMSE Bayes trừ Staircase. Hai tỷ lệ đúng bậc theo thứ tự Bayes / Staircase. Độ phủ là tỷ lệ năng lực thật nằm trong EAP ± 1,645 SD. MAE, tỷ lệ lệch tối đa một bậc và p95 thời gian chọn câu từng lần chạy có trong dữ liệu thô.

| N/seed | Số câu | Kịch bản | RMSE Bayes | RMSE Staircase | Δ ghép cặp | Đúng bậc (%) | Độ phủ Bayes (%) |
|---|---|---|---|---|---|---|---|
| 40 | 4 | Kết hợp | 235,8 ± 12,1 | 245,9 ± 25,7 | -10,1 ± 22,6 | 41,5 / 37,0 | 78,0 |
| 40 | 4 | Đoán mò | 237,2 ± 12,7 | 243,5 ± 33,4 | -6,3 ± 28,3 | 40,5 / 39,5 | 77,0 |
| 40 | 4 | 1PL | 160,9 ± 19,2 | 215,1 ± 25,3 | -54,2 ± 15,4 | 52,5 / 50,0 | 89,5 |
| 40 | 4 | Sai độ khó | 165,8 ± 13,8 | 218,5 ± 23,6 | -52,7 ± 18,8 | 52,0 / 48,0 | 89,0 |
| 40 | 5 | Kết hợp | 220,2 ± 12,4 | 249,3 ± 28,3 | -29,1 ± 22,7 | 40,0 / 33,5 | 78,0 |
| 40 | 5 | Đoán mò | 221,5 ± 14,8 | 241,5 ± 29,0 | -20,0 ± 19,4 | 41,0 / 36,0 | 76,5 |
| 40 | 5 | 1PL | 147,9 ± 17,2 | 209,8 ± 11,9 | -61,9 ± 16,8 | 54,5 / 46,0 | 90,5 |
| 40 | 5 | Sai độ khó | 153,2 ± 16,5 | 218,5 ± 20,5 | -65,3 ± 17,6 | 51,0 / 45,5 | 88,0 |
| 120 | 4 | Kết hợp | 239,2 ± 26,8 | 244,3 ± 20,9 | -5,1 ± 15,8 | 39,8 / 36,8 | 77,5 |
| 120 | 4 | Đoán mò | 235,0 ± 28,0 | 243,1 ± 22,3 | -8,1 ± 17,7 | 40,8 / 38,8 | 79,2 |
| 120 | 4 | 1PL | 161,5 ± 14,8 | 209,5 ± 19,7 | -48,0 ± 13,3 | 52,3 / 47,8 | 89,8 |
| 120 | 4 | Sai độ khó | 167,1 ± 14,2 | 214,0 ± 17,6 | -46,9 ± 14,9 | 51,0 / 46,0 | 88,7 |
| 120 | 5 | Kết hợp | 231,9 ± 26,0 | 245,9 ± 21,5 | -13,9 ± 18,3 | 39,2 / 33,9 | 75,8 |
| 120 | 5 | Đoán mò | 227,0 ± 29,3 | 244,8 ± 19,9 | -17,8 ± 23,2 | 40,7 / 36,5 | 76,7 |
| 120 | 5 | 1PL | 147,4 ± 13,3 | 204,4 ± 16,9 | -57,0 ± 17,0 | 54,2 / 46,8 | 90,5 |
| 120 | 5 | Sai độ khó | 155,6 ± 13,3 | 207,1 ± 15,9 | -51,5 ± 16,4 | 51,3 / 46,5 | 88,7 |

![Hình 1. Sai số ước lượng tại N = 120 mỗi seed. Thanh sai số biểu thị một độ lệch chuẩn giữa seed.](figures/01-cat.png)

*Hình 1. Sai số ước lượng tại N = 120 mỗi seed. Thanh sai số biểu thị một độ lệch chuẩn giữa seed.*

Ở bài năm câu, N = 120, Bayes giảm RMSE từ 204,38 xuống 147,38 điểm trong điều kiện 1PL. Khi đồng thời có đoán mò và sai nhãn, hai giá trị là 245,86 và 231,92. Hiệu quả phụ thuộc mức phù hợp giữa mô hình trả lời và mô hình ước lượng. Độ chính xác gán bậc trong mô phỏng còn cần đối chiếu với bài đánh giá độc lập trên học viên.

[Dữ liệu từng cấu hình](raw/cat.csv) · [Mã tái lập](reproduce/AdaptiveBenchTest.java)
