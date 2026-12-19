# Chạy thực nghiệm và trình diễn trước giảng viên

## Trình diễn trên Web Admin

Đăng nhập bằng tài khoản ADMIN, mở **Cấu hình hệ thống → Kiểm chứng mô hình**.

- Chọn **Bài kiểm tra thích ứng** để chạy mô phỏng CAT với số học viên, mục đích kiểm tra và seed trên giao diện. Dùng cùng cấu hình khi so sánh kết quả giữa các lần chạy.
- Chọn **Trọng số ưu tiên (AHP)**, nhập các đánh giá so sánh cặp rồi tính trọng số và CR. Đây là kiểm tra tính nhất quán, không đo mức tiến bộ của học viên.
- Các mục Elo, Kalman, FSRS, gợi ý và lộ trình sử dụng lịch sử đang có trong cơ sở dữ liệu của môi trường Web đang kết nối. Nếu thiếu lịch sử, giao diện có thể báo chưa đủ dữ liệu. Dùng một môi trường demo có lịch sử thử để trình diễn các mục này.

Nếu chạy Web cục bộ, từ thư mục Web thực hiện `npm install`, sau đó `npm run dev`. Mở địa chỉ Vite in trong terminal. Backend và địa chỉ API của Web phải được cấu hình trước theo môi trường demo. Lệnh khởi động Web không tự tạo dữ liệu hoặc khởi động Backend.

## Chạy bộ số liệu mô phỏng từ PowerShell

Tệp [run-numeric.ps1](run-numeric.ps1) chạy trực tiếp các lớp thuật toán trên bản mã nguồn đã dùng cho báo cáo tại commit `ae35c4ce89b3d952ab7fbc22ea9caec899af30ec`. Bộ chạy tạo thư mục mới dưới `D:/NexLingo-runs`, xuất mã bằng git archive, thêm ba lớp thực nghiệm vào bản sao rồi gọi Maven. Không khởi động ứng dụng Spring, không cần PostgreSQL và không gọi API AI. Thư viện nội dung của phép thử lộ trình được thay bằng dữ liệu thử qua Mockito.

Yêu cầu Git, JDK 21 và Maven. Các giá trị mặc định khớp đường dẫn đã kiểm tra trên máy hiện tại. Lần đầu Maven có thể tải các phụ thuộc qua Internet.

```powershell
Set-Location D:/Flutter_Projects/english-app-backend
powershell -NoProfile -ExecutionPolicy Bypass -File docs/thesis/experiments/demo/run-numeric.ps1
```

Nếu công cụ ở đường dẫn khác, truyền rõ tham số.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File docs/thesis/experiments/demo/run-numeric.ps1 -Jdk 'C:/Program Files/Java/jdk-21' -Maven 'C:/Program Files/Apache/Maven/apache-maven-3.9.11/bin/mvn.cmd' -OutputParent D:/NexLingo-runs
```

Giữ terminal để giảng viên quan sát quá trình biên dịch, thực thi kiểm thử và mã kết thúc. Mỗi lần chạy có thư mục mới với CSV trong `raw/`, nhật ký `execution.txt`, thông tin phiên bản và thời gian trong `run.json`, cùng báo cáo JUnit XML tại `source/target/surefire-reports/`. `inputs.csv` ghi mã băm ba tệp thí nghiệm. Trạng thái Maven thành công xác nhận bộ đo hoàn tất. Giá trị trong CSV mới là bằng chứng để so sánh thuật toán.

Xem ngay so sánh CAT sau khi chạy thành công bằng lệnh sau.

```powershell
$latest = Get-ChildItem D:/NexLingo-runs -Directory -Filter 'numeric-*' | Sort-Object LastWriteTime -Descending | Select-Object -First 1
Import-Csv (Join-Path $latest.FullName 'raw/cat.csv') | Where-Object { $_.scenario -eq 'IDEAL' -and $_.n -eq '120' -and $_.length -eq '5' } | Format-Table seed, method, rmse, mae, exact
Import-Csv (Join-Path $latest.FullName 'raw/prediction.csv') | Where-Object { $_.task -eq 'Elo' } | Format-Table seed, method, n, logloss, auc
Invoke-Item (Join-Path $latest.FullName 'raw')
```

| Tệp kết quả | Nội dung |
|---|---|
| cat.csv | Bayes và Staircase, bốn kịch bản, hai cỡ mẫu, hai độ dài, năm seed |
| prediction.csv | Elo, Kalman và các phương pháp đối chứng |
| tuning.csv | Tham số chọn trên seed phát triển riêng |
| fsrs-events.csv, fsrs-final.csv | Dự đoán nhớ và lịch ôn 90 ngày |
| fsrs-budget.csv, fsrs-probes.csv | Lịch có giới hạn số lượt ôn và phép kiểm tra liên quan |
| planning.csv | Đáp ứng hồ sơ, mục tiêu và ngân sách thời gian |
| performance-change.csv | Thay đổi ưu tiên khi kết quả học tăng hoặc giảm |
| weekly.csv | So sánh lộ trình tuần |
| ahp.csv | Trọng số và CR của ma trận có nhiễu |

## Chạy toàn bộ thực nghiệm gồm RAG và âm thanh

Thực hiện [hướng dẫn môi trường và thư viện Python](../reproduce/README.md) trước. Bộ chạy dùng PostgreSQL có pgvector, tải mô hình công khai và cần cổng 58943–58946 còn trống. Thư mục output phải chưa tồn tại.

```powershell
Set-Location D:/Flutter_Projects/english-app-backend
$output = 'D:/NexLingo-runs/full-' + (Get-Date -Format 'yyyyMMdd-HHmmss')
python -B docs/thesis/experiments/reproduce/replay.py --backend D:/Flutter_Projects/english-app-backend --output $output --jdk 'C:/Program Files/Java/jdk-21' --maven 'C:/Program Files/Apache/Maven/apache-maven-3.9.11/bin/mvn.cmd' --pgbin D:/AI_Service_runtime/mfa/Library/bin
```

Bộ chạy này tạo CSV, JSON, báo cáo và hình PNG, sử dụng Qwen, MiniLM và Whisper cục bộ. Lần đo RAG cũ riêng phần sinh câu trả lời mất khoảng 39 phút. Lượt đầy đủ còn thời gian tải mô hình, biên dịch và các thí nghiệm khác nên phù hợp chạy trước buổi trình diễn. Lệnh đầy đủ này chưa được chạy lại khi viết hướng dẫn demo.

Đánh giá qua API nhà cung cấp có bộ chạy khác tại [production-ai](../production-ai/protocol.md). Cần khóa API và ngân sách đã được duyệt. Bộ kết quả cũ ở đó ghi nhận bị chặn vì thiếu khóa, chưa có phản hồi từ nhà cung cấp.

## Cách giải thích kết quả khi trình diễn

Cho giảng viên xem cấu hình, chạy một phép mô phỏng, mở CSV mới và đối chiếu hai phương pháp trên cùng điều kiện. CAT sử dụng RMSE, Elo dùng log-loss, Kalman dùng RMSE, FSRS dùng Brier và số lượt ôn, AHP dùng trọng số và CR. Các thí nghiệm này đo hành vi thuật toán trên dữ liệu kiểm soát. Để kết luận hiệu quả học tập cần thực nghiệm tiền kiểm và hậu kiểm trên người học.

Các biểu đồ đã lưu trong [figures](../figures) và báo cáo [Chương 5](../08-chapter-5-results.md) thuộc lần đo trước. Bản chạy số mới không tự tạo lại các hình đó. Các tệp mới và kết quả Web Admin có thể khác báo cáo khi dùng phiên bản mã, tham số hoặc dữ liệu khác.

## Lần chạy đã kiểm tra

Ngày 19/12/2026, lệnh chạy số ở trên hoàn tất trong 122,7 giây trên máy hiện tại. Maven ghi 8 ca, tất cả đạt, không có lỗi hoặc ca bỏ qua. Đầu ra tại `D:/NexLingo-runs/numeric-20261219-113750-d15d66` có đủ 11 tệp CSV. Đối chiếu từng trường CSV với bộ lưu trước cho kết quả trùng khớp trên cả 11 bảng, bỏ cột thời gian máy `p95ms` khi so sánh CAT. Thời lượng này gồm xuất mã nguồn, giải nén, biên dịch và chạy bộ đo, sử dụng bộ nhớ đệm Maven sẵn có.
