# Hiệu chuẩn xác suất nhớ và lịch ôn FSRS-5

Theo dõi 150 thẻ/seed trong 90 ngày, tổng cộng 750 cặp thẻ qua năm seed. Hai lịch bắt đầu bằng cùng một lần học GOOD, cùng độ bền tiềm ẩn và cùng chuỗi biến ngẫu nhiên theo thứ tự ôn. FSRS dùng 19 trọng số mặc định, retention 0,90 và giới hạn 3.650 ngày. Đối chứng ôn đều bảy ngày. Mỗi lần ôn thành công ghi GOOD, thất bại ghi AGAIN.

Cơ chế sinh nhãn độc lập với FSRS. Thời gian bán rã H ban đầu phân bố đều từ 5 đến 20 ngày. Sau khoảng d ngày, xác suất nhớ thật bằng 2^(−d/H). Nếu nhớ, H tăng 1,45 lần và tối đa 150 ngày. Nếu quên, H giảm còn 0,88H và tối thiểu 4 ngày. Lượt ôn cuối trước ngày 90 xác định xác suất truy hồi tại ngày 90. Đây là kỳ vọng tính từ trạng thái mô phỏng. Số lần ôn của hai lịch có thể khác nhau.

Brier là trung bình (p − y)², càng nhỏ càng tốt. Tại mỗi lần ôn của cả hai lịch, so dự đoán FSRS với xác suất hằng 0,90 trên đúng cùng nhãn. Không dùng tập đánh giá để khớp trọng số. Bảng ghi trung bình ± SD giữa seed.

| Lịch | Thẻ | Lượt ôn | Lượt/thẻ | P nhớ ngày 90 (%) | Nhớ lúc ôn (%) | Brier FSRS | Brier hằng |
|---|---|---|---|---|---|---|---|
| FSRS | 750 | 5572 | 7,43 ± 1,38 | 73,53 ± 2,20 | 75,86 ± 2,77 | 0,203 ± 0,022 | 0,203 ± 0,022 |
| Fixed7 | 750 | 9000 | 12,00 ± 0,00 | 90,82 ± 6,84 | 75,47 ± 12,03 | 0,169 ± 0,062 | 0,206 ± 0,096 |

| Khoảng dự báo (FSRS) | N lượt | Dự báo TB | Tỷ lệ nhớ |
|---|---|---|---|
| (0.5, 0.7] | 2 | 0,646 | 0,500 |
| (0.7, 0.8] | 9 | 0,777 | 0,889 |
| (0.8, 0.9] | 2746 | 0,895 | 0,693 |
| (0.9, 1.0] | 2815 | 0,904 | 0,815 |

![Hình 3. Hiệu chuẩn tại các thời điểm lịch FSRS chọn. Mỗi điểm là một khoảng dự báo có dữ liệu.](figures/03-hieu-chuan.png)

*Hình 3. Hiệu chuẩn tại các thời điểm lịch FSRS chọn. Mỗi điểm là một khoảng dự báo có dữ liệu.*

FSRS dùng trung bình 7,43 lượt ôn/thẻ, so với 12 lượt của lịch cố định. Xác suất nhớ ngày 90 tương ứng là 73,53% và 90,82%. Không thể quy chênh lệch này riêng cho việc chọn ngày vì số lần ôn cũng thay đổi. Lấy mẫu đúng ngày đến hạn làm dự đoán tập trung quanh mục tiêu 0,90, do đó hình hiệu chuẩn chỉ bao quát một phần thang xác suất.

[Dữ liệu theo lượt ôn](raw/fsrs-events.csv) · [Kết quả tại ngày 90](raw/fsrs-final.csv)

## Giới hạn số lượt và kiểm tra ngoài ngày đến hạn

Áp cùng trần bảy lượt ôn trong 90 ngày. Lịch đối chứng ôn mỗi 12 ngày. Ghi riêng số lượt thực dùng vì thẻ FSRS có thể đến hạn sau khi kết thúc theo dõi.

| Lịch | Số thẻ | Lượt thực dùng/thẻ | P nhớ ngày 90 (%) |
|---|---|---|---|
| FSRS-cap7 | 750 | 5,86 ± 0,50 | 50,49 ± 13,96 |
| Fixed12 | 750 | 7,00 ± 0,00 | 71,61 ± 16,43 |

Tại trạng thái cuối của từng thẻ FSRS, sinh riêng sáu nhãn Bernoulli cho sáu độ trễ. Các phép thử này giữ nguyên trạng thái, nhờ đó có thể kiểm tra hiệu chuẩn ngoài ngày đến hạn. Mỗi hàng có 750 thẻ; các hàng dùng lại cùng thẻ.

| Số ngày | Thẻ | Dự báo | Tỷ lệ nhớ | Brier FSRS | Brier p = 0,90 |
|---|---|---|---|---|---|
| 1 | 750 | 0,985 | 1,000 | 0,001 | 0,010 |
| 3 | 750 | 0,961 | 0,947 | 0,054 | 0,053 |
| 7 | 750 | 0,925 | 0,857 | 0,126 | 0,124 |
| 14 | 750 | 0,879 | 0,739 | 0,214 | 0,219 |
| 30 | 750 | 0,809 | 0,545 | 0,317 | 0,374 |
| 60 | 750 | 0,726 | 0,327 | 0,387 | 0,549 |

![Hình 3b. Dự báo và tỷ lệ nhớ mô phỏng ngoài ngày đến hạn. Thanh sai số là một SD giữa seed.](figures/03-do-tre.png)

*Hình 3b. Dự báo và tỷ lệ nhớ mô phỏng ngoài ngày đến hạn. Thanh sai số là một SD giữa seed.*

Trong mô hình bán rã này, FSRS đánh giá cao khả năng nhớ ở các độ trễ dài. Các thẻ ban đầu dùng java.util.Random với seed liền kề, khiến các lần rút đầu tiên trong một lô có thể tương quan.

Kiểm tra độ nhạy bổ sung sau khi phát hiện tương quan giữa các seed thẻ. Giữ nguyên quy tắc học và lịch; thay bộ sinh bằng SplittableRandom trên năm seed mới 601, 709, 809, 907, 1009. Bảng trình bày toàn bộ các lịch của phép lặp này.

| Điều kiện | Lịch | Thẻ | Lượt/thẻ | P nhớ ngày 90 (%) |
|---|---|---|---|---|
| Lịch tự do | FSRS | 750 | 6,39 ± 0,27 | 72,67 ± 1,18 |
| Lịch tự do | Fixed7 | 750 | 12,00 ± 0,00 | 95,40 ± 0,75 |
| Trần bảy lượt | FSRS-cap7 | 750 | 5,46 ± 0,09 | 59,02 ± 2,00 |
| Trần bảy lượt | Fixed12 | 750 | 7,00 ± 0,00 | 82,24 ± 1,93 |

[Dữ liệu phép lặp độc lập](raw/memory-sensitivity/fsrs-final.csv) · [Lịch có trần](raw/memory-sensitivity/fsrs-budget.csv) · [Kiểm tra hiệu chuẩn](raw/memory-sensitivity/fsrs-probes.csv)

Phép bổ sung giữ đúng bảy lần ôn cho mỗi thẻ ở cả ba lịch, sau đó kiểm tra 14 ngày sau lần ôn thứ bảy. Dùng lại năm seed của phép kiểm tra độ nhạy. Thời gian lịch từ lúc bắt đầu đến lượt thứ bảy có thể khác. Báo cả kỳ vọng từ mô hình sinh và tỷ lệ từ nhãn Bernoulli.

| Lịch | Thẻ | Lượt/thẻ | Ngày tới lần 7 | P nhớ (%) | Tỷ lệ nhớ (%) |
|---|---|---|---|---|---|
| FSRS | 750 | 7 | 128,64 ± 5,91 | 83,28 ± 1,17 | 84,40 ± 2,97 |
| Fixed12 | 750 | 7 | 84,00 ± 0,00 | 68,82 ± 2,94 | 69,20 ± 3,41 |
| Fixed7 | 750 | 7 | 49,00 ± 0,00 | 81,76 ± 2,60 | 82,53 ± 2,80 |

[Dữ liệu cùng số lượt](raw/memory-sensitivity/equal-count.csv)

[Lịch có trần](raw/fsrs-budget.csv) · [Dữ liệu độ trễ](raw/fsrs-probes.csv) · [Mã thí nghiệm](reproduce/WeeklyAndMemoryTest.java)

Dùng đúng truy vấn PostgreSQL và dịch vụ hiệu chuẩn trên màn hình Admin với bảng tạm chứa các lượt ôn FSRS. Điểm quan sát tại lượt kế tiếp được tổng hợp theo mức đánh giá ở lượt trước. Các thẻ chỉ sinh GOOD và AGAIN; hai mức còn lại không có dữ liệu.

| Mức trước | Cặp có lượt tiếp | Dự báo nhớ kế tiếp (%) | Thực nhớ kế tiếp (%) | Trạng thái Admin |
|---|---|---|---|---|
| HARD | 0 | — | — | NOT_ENOUGH_DATA |
| GOOD | 3457 | 89,96 | 69,05 | TOO_LOW |
| EASY | 0 | — | — | NOT_ENOUGH_DATA |
| AGAIN | 1365 | 89,64 | 89,38 | OK |

Dịch vụ phân đủ 5572 lượt vào 4 khoảng xác suất có dữ liệu. [Phản hồi dịch vụ](raw/admin-recall.json) · [Mã tái lập](reproduce/AdminRecallProbe.java)
