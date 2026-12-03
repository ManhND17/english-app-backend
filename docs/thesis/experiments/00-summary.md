# Thực nghiệm đánh giá NexLingo

Bộ kết quả ghi nhận phép đo trên mã Backend của NexLingo trong môi trường cục bộ biệt lập. Phiên bản đối chiếu của Backend là ae35c4ce89b3d952ab7fbc22ea9caec899af30ec, Mobile là ee63a7755a04441417270a92be0cc06eaaddc1fa và Web là ce6d99e2a594b9ff8db491ed565aae1e5f09a8f9. Đối chiếu ba kho cho thấy nơi gọi chức năng ở ứng dụng học viên và giao diện kiểm chứng Admin. Các bảng thống kê xuất từ lớp nghiệp vụ Backend và các bộ thử độc lập.

| Mục | Nội dung | Tài liệu |
|---|---|---|
| 01 | Trắc nghiệm thích ứng Bayes và Staircase | [Báo cáo](01-cat.md) |
| 02 | Đánh giá độc lập Elo và Kalman | [Báo cáo](02-elo-kalman.md) |
| 03 | Hiệu chuẩn và lịch ôn FSRS | [Báo cáo](03-fsrs.md) |
| 04 | Khuyến nghị và lộ trình tuần | [Báo cáo](04-roadmap-recommendation.md) |
| 05 | Trọng số và nhất quán AHP | [Báo cáo](05-ahp.md) |
| 06 | Sáu cấu hình gia sư truy hồi | [Báo cáo](06-rag.md) |
| 07 | Nhận dạng tiếng nói và phản hồi | [Báo cáo](07-speaking-feedback.md) |
| 08 | Kết quả dùng cho luận văn | [Chương 5](08-chapter-5-results.md) |
| 09 | Giới hạn và chấm độc lập | [Hướng dẫn](09-limitations-and-manual-tasks.md) |

![Hình 0. Quy trình tạo dữ liệu, đánh giá độc lập và tổng hợp kết quả.](figures/00-quy-trinh.png)

*Hình 0. Quy trình tạo dữ liệu, đánh giá độc lập và tổng hợp kết quả.*

Đã chạy bốn kịch bản CAT, năm seed đánh giá dự báo, hai phép so sánh lịch ôn có kiểm soát và một phép lặp độ nhạy, các cấu hình hồ sơ cá nhân và bốn mức nhiễu AHP. Tầng truy hồi chạy 432 tổ hợp. Phần sinh câu trả lời có 324 lượt thuộc tập TEST. Hai tác vụ phản hồi nói có 24 lượt, trong đó 1 lượt được ứng dụng chấp nhận. Tất cả mô hình sinh và nhận dạng chạy trên máy cục bộ.

Tám bộ kiểm thử có sẵn được chạy trên bản sao Backend, tổng cộng 56 ca đạt, gồm tính mô hình, sinh lộ trình, xếp hoạt động, phản hồi, âm học và bộ đánh giá gia sư. Đây là kiểm tra hồi quy của các thành phần được sử dụng. [Nhật ký kiểm thử](raw/logs/verification.log) · [Kiểm thử lộ trình tuần](raw/logs/weekly.log)

Các kết quả định lượng mô tả điều kiện thí nghiệm. Chưa có điểm người chấm, dữ liệu học viên thật hay ước lượng tác động nhân quả đối với tiến bộ học tập. Trong từng báo cáo, đối chứng dùng cùng đầu vào và giữ đơn vị so sánh theo người, thẻ, câu hỏi hoặc cấu hình tương ứng.

Đã thực thi lại các phép thử số trong thư mục trống và đối chiếu 11 bảng. Các giá trị phụ thuộc đầu vào và seed trùng khớp. Riêng CAT loại cột thời gian p95 khi đối chiếu. [Kết quả chạy lặp](raw/numeric-repeat.json)

[Quy trình tái lập](reproduce/README.md) · [Đối chiếu mã nguồn](reproduce/source-map.md) · [Dấu vân tay dữ liệu](raw/sha256-manifest.csv)
