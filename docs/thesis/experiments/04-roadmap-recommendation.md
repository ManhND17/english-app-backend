# Sự thay đổi của lộ trình và kế hoạch cá nhân

Thiết kế bắt cặp gồm sáu bậc CEFR, bốn kỹ năng ban đầu cần củng cố, bốn kỹ năng mục tiêu và ba ngân sách (5, 10, 20 phút). Mỗi tổ hợp có hai thời điểm, tổng cộng 576 tình huống cho mỗi phương pháp. Tại thời điểm sau, chuyển kỹ năng yếu sang kỹ năng kế tiếp và tăng một bậc CEFR trong giới hạn C2. Bốn hoạt động đều dài năm phút, cùng xác suất đúng 0,85. Không có nhiệm vụ khẩn cấp. Đây là thiết kế tất định, các tổ hợp lặp lại không dùng để ước lượng sai số chọn mẫu.

Cùng một RecommendationScorer chọn hoạt động cho cả hai phương pháp. Nhánh cá nhân hóa dùng nhu cầu 0,85 ở kỹ năng yếu, 0,30 ở kỹ năng còn lại và đánh dấu mục tiêu theo hồ sơ. Nhánh trung tính dùng nhu cầu 0,50 và bỏ cờ mục tiêu. So sánh lộ trình dùng RoadmapRecommender với quy tắc đối chứng giữ bậc đầu và luôn ưu tiên ngữ pháp. Điểm cuối là kỹ năng đầu tiên khớp nhu cầu, độ phủ mục tiêu và vi phạm thời lượng. Các chỉ số này đo mức đáp ứng đầu vào của quy tắc.

| Phút | Phương pháp | Tình huống | Ưu tiên đúng kỹ năng yếu (%) | Có mục tiêu (%) | Trọng tâm lộ trình đúng (%) | Vượt phút |
|---|---|---|---|---|---|---|
| 5 | Neutral | 192 | 25,00 | 25,00 | 25,00 | 0 |
| 5 | Personal | 192 | 100,00 | 25,00 | 100,00 | 0 |
| 10 | Neutral | 192 | 25,00 | 50,00 | 25,00 | 0 |
| 10 | Personal | 192 | 100,00 | 100,00 | 100,00 | 0 |
| 20 | Neutral | 192 | 25,00 | 100,00 | 25,00 | 0 |
| 20 | Personal | 192 | 100,00 | 100,00 | 100,00 | 0 |

Thí nghiệm thứ hai giữ nguyên ứng viên và ngân sách năm phút. Điểm luyện nói hằng ngày bằng 90, 20 hoặc 30. Bắt đầu với mastery 30, 80 hoặc 30 tương ứng và phương sai 100. Dùng Kalman với Q=1, R=144, sau đó dùng CandidateSupport để tính nhu cầu và RecommendationScorer để chọn giữa luyện nói và đọc. Nhu cầu đọc cố định 0,45. Mỗi chuỗi có 12 quan sát và một trạng thái đầu.

| Chuỗi | Mastery đầu | Mastery cuối | Ưu tiên đầu | Ưu tiên cuối | Ngày đổi lần đầu |
|---|---|---|---|---|---|
| fall | 80,00 | 25,28 | READING | SPEAKING | 1 |
| rise | 30,00 | 84,72 | SPEAKING | READING | 2 |
| stable | 30,00 | 30,00 | SPEAKING | SPEAKING | — |

![Hình 4. Độ phủ mục tiêu theo ngân sách và phản ứng sau chuỗi điểm kỹ năng.](figures/04-ca-nhan-hoa.png)

*Hình 4. Độ phủ mục tiêu theo ngân sách và phản ứng sau chuỗi điểm kỹ năng.*

Cá nhân hóa đổi hoạt động đầu khi kỹ năng yếu thay đổi và đổi ưu tiên khi chuỗi điểm mới làm nhu cầu luyện nói vượt qua hoặc xuống dưới nhu cầu đọc. Trong thiết kế bốn hoạt động, ngân sách 20 phút cho phép cả hai phương pháp bao phủ đủ mục tiêu. Hiệu quả giáo dục và tính phù hợp sư phạm cần đánh giá độc lập. Hai phép thử trên khảo sát cách chọn bậc, trọng tâm và thứ tự hoạt động.

[So sánh theo hồ sơ](raw/planning.csv) · [Chuỗi quan sát sau thay đổi](raw/performance-change.csv)

## Nội dung của mốc học theo tuần

Gọi dịch vụ sinh lộ trình với thư viện tổng hợp có đủ sáu loại học phần. Thiết kế gồm sáu bậc CEFR, năm mục tiêu có trong ứng dụng, bốn kỹ năng ưu tiên và hai ngân sách. Cùng một dịch vụ dùng hồ sơ đầy đủ hoặc dùng mục tiêu chung và danh sách ưu tiên trống. Mỗi lượt nhận một mốc tuần. Chỉ tiêu thành công là mốc chứa học phần của kỹ năng đã nêu trong hồ sơ gốc.

| Phút/ngày | Hồ sơ | Tổ hợp | Có học phần ưu tiên | Tỷ lệ (%) | Số chuỗi học phần khác nhau |
|---|---|---|---|---|---|
| 5 | Neutral | 120 | 75 | 62,50 | 3 |
| 5 | Personal | 120 | 120 | 100,00 | 10 |
| 20 | Neutral | 120 | 75 | 62,50 | 3 |
| 20 | Personal | 120 | 120 | 100,00 | 10 |

Trong 240 cặp hồ sơ, 150 cặp trả về chuỗi học phần khác nhau. Tỷ lệ có học phần ưu tiên đạt 100% với hồ sơ đầy đủ và 62,5% với hồ sơ trung tính ở cả hai ngân sách. Kết quả phản ánh lựa chọn loại học phần trong thư viện thử. Thời gian thực học, chất lượng nội dung và tiến bộ sau một tuần vẫn cần dữ liệu người học.

[Toàn bộ 480 lộ trình](raw/weekly.csv) · [Dịch vụ và đầu vào thử](reproduce/WeeklyAndMemoryTest.java)
