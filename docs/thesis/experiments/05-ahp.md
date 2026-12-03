# Trọng số AHP và tính nhất quán

Đối chứng giải tích dùng trọng số nhu cầu, mục tiêu, lộ trình và hạn chót bằng (0,4, 0,3, 0,2, 0,1). Tạo ma trận aᵢⱼ = wᵢ/wⱼ. Trong các điều kiện nhiễu, nhân tỷ số với exp(σZ), chặn vào [1/9, 9], giữ đường chéo bằng 1 và cặp đối xứng nghịch đảo. σ nhận 0, 0,25, 0,60, 1,20. Mỗi seed sinh năm ma trận. So sánh ma trận thứ nhất với kết quả gộp cả năm bằng chính Ahp.compute. Không có người chấm thật hoặc bước điều chỉnh theo kết quả.

Khi có nhiều ma trận, lấy trung bình nhân cho từng phần tử. Ước lượng trọng số bằng véc-tơ riêng chính chuẩn hóa. Tính CR = ((λmax−4)/3)/0,90. Đạt khi CR < 0,10. Sai số L1 bằng tổng độ lệch tuyệt đối của bốn trọng số so với đối chứng. Bảng ghi trung bình và SD giữa năm seed. Mỗi dòng có năm kết quả gộp hoặc đơn.

| σ | Số ma trận | Bốn trọng số trung bình | CR | Đạt | Sai số L1 |
|---|---|---|---|---|---|
| 0,00 | 1 | 0,400 / 0,300 / 0,200 / 0,100 | 0,000 ± 0,000 | 5/5 | 0,000 ± 0,000 |
| 0,00 | 5 | 0,400 / 0,300 / 0,200 / 0,100 | 0,000 ± 0,000 | 5/5 | 0,000 ± 0,000 |
| 0,25 | 1 | 0,419 / 0,267 / 0,215 / 0,099 | 0,013 ± 0,005 | 5/5 | 0,078 ± 0,026 |
| 0,25 | 5 | 0,403 / 0,292 / 0,202 / 0,103 | 0,003 ± 0,002 | 5/5 | 0,024 ± 0,006 |
| 0,60 | 1 | 0,443 / 0,225 / 0,234 / 0,098 | 0,079 ± 0,032 | 4/5 | 0,180 ± 0,053 |
| 0,60 | 5 | 0,405 / 0,280 / 0,208 / 0,108 | 0,018 ± 0,014 | 5/5 | 0,055 ± 0,015 |
| 1,20 | 1 | 0,470 / 0,165 / 0,259 / 0,105 | 0,314 ± 0,106 | 0/5 | 0,335 ± 0,064 |
| 1,20 | 5 | 0,394 / 0,256 / 0,228 / 0,122 | 0,064 ± 0,056 | 4/5 | 0,123 ± 0,043 |

![Hình 5. Tỷ số nhất quán theo mức nhiễu và số ma trận so sánh.](figures/05-ahp.png)

*Hình 5. Tỷ số nhất quán theo mức nhiễu và số ma trận so sánh.*

Khi σ bằng 0, phương pháp khôi phục đúng trọng số tham chiếu đến sai số làm tròn. Kết quả khi tăng nhiễu cho thấy CR và độ lệch trọng số đo hai đặc tính khác nhau. Một ma trận vượt qua ngưỡng CR vẫn có thể lệch khỏi trọng số tham chiếu. Các trọng số này chỉ thuộc thí nghiệm tổng hợp.

[Ma trận sinh theo seed và hàm tính](reproduce/AdaptiveBenchTest.java) · [Kết quả AHP](raw/ahp.csv)
