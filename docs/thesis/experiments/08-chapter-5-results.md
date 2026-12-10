# Kết quả thực nghiệm phục vụ Chương 5

Các thí nghiệm đánh giá sai số ước lượng, hiệu chuẩn, khả năng đáp ứng hồ sơ và chất lượng xử lý ngôn ngữ trên dữ liệu kiểm soát. Bộ câu hỏi gia sư và thuật toán lấy từ NexLingo. Nhãn năng lực, trí nhớ, tiến trình điểm và âm thanh đều có nguồn gốc tổng hợp.

| Bài toán | Mẫu đánh giá | Kết quả quan sát | Phạm vi kết luận |
|---|---|---|---|
| Bayes / Staircase | 1PL, 120 người/seed × 5 seed, 5 câu | RMSE 147,38 / 204,38 điểm | Khi vừa có đoán mò vừa sai độ khó, chênh lệch giảm còn 13,94 điểm. |
| Elo | 8.000 dự đoán cuối trên 5 quần thể mô phỏng | Log-loss 0,567; theo người 0,631; theo câu 0,632 | Cùng lịch sử, dự đoán trước khi cập nhật nhãn. |
| Kalman / EWMA | 3.840 dự đoán cuối/kỹ năng | RMSE phát âm 10,870 / 10,855; nói 12,748 / 12,779 | Cả hai tốt hơn lấy điểm gần nhất trong điều kiện thử. |
| FSRS / lịch bảy ngày | 750 cặp thẻ, 90 ngày, phép thử ban đầu | 7,43 / 12,00 lượt; P nhớ ngày 90 là 73,53% / 90,82% | Có đánh đổi giữa số lượt và kỳ vọng nhớ; xem thêm trần lượt và độ nhạy. |
| Kế hoạch / lộ trình | 576 tình huống/phương pháp; 240 cặp lộ trình tuần | Hoạt động đầu khớp kỹ năng yếu 100% / 25%; có học phần ưu tiên 100% / 62,5% | Đo khả năng đáp ứng hồ sơ. Chuỗi điểm tăng/giảm làm đổi ưu tiên ngày 2/1. |
| AHP | 5 bộ seed, 4 mức nhiễu, đơn/gộp | Ma trận chuẩn khôi phục (0,4; 0,3; 0,2; 0,1), CR ≈ 0 | Ở σ = 1,2, nhóm năm ma trận đạt ngưỡng CR ở 4/5 lần. |
| Gia sư RAG | 432 tổ hợp truy hồi; 324 lượt sinh TEST | Recall@5 M2 0,735; M6 0,829 | M6 có văn bản 52/57 lượt TEST. Chấm nội dung và dẫn chứng vẫn cần giảng viên. |
| Tiếng nói / phản hồi | 24 WAV, hai điều kiện; 72 tín hiệu; 12 câu × 2 tác vụ | WER 1,90% / 5,06%; 1/24 phản hồi qua xác thực | Giọng tổng hợp và mô hình cục bộ. Chưa đo chất lượng phát âm của người học. |

Trắc nghiệm Bayes giúp giảm sai số rõ nhất ở kịch bản 1PL phù hợp với mô hình. Elo cải thiện dự báo đáp án so với trung bình theo người và theo câu. Với điểm kỹ năng liên tục, khác biệt giữa Kalman và trung bình trượt mũ nhỏ và đổi chiều theo kỹ năng. Với trí nhớ, tiết kiệm lượt ôn đi kèm xác suất nhớ thấp hơn tại ngày 90 trong quá trình bán rã đã chọn.

Hai phép so sánh lộ trình cho thấy hệ thống sử dụng hồ sơ và kết quả mới để đổi hoạt động. Chỉ tiêu khớp kỹ năng phản ánh hành vi của thuật toán. Để kiểm chứng tác động học tập cần một phép so sánh có bài tiền kiểm, hậu kiểm độc lập, lượng học tương đương và theo dõi bỏ học.

Gia sư trả văn bản trong 289/324 lượt TEST đã thực thi. Có 14/34 trích dẫn trùng nguồn chuẩn trên các câu có nguồn chuẩn.

Bộ thử tiếng nói cho thấy độ nhạy với nhiễu ở cả nhận dạng và phát hiện khoảng lặng. Tỷ lệ phản hồi qua xác thực thấp ở cấu hình mô hình nhỏ. Việc chấm tính tự nhiên, mức phù hợp sư phạm và lợi ích cho người học cần dữ liệu độc lập.

[Bảng theo seed và hình từng thí nghiệm](00-summary.md) · [Việc cần đo tiếp](09-limitations-and-manual-tasks.md)
