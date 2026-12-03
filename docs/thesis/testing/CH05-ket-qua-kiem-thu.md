# Kết quả kiểm thử tự động hệ thống NexLingo

Ngày 03/12/2026, nhóm kiểm thử trên ba bản sao Git biệt lập. Sau khi tính mỗi ca một lần, Backend đạt **1.792/1.801**; 9 ca không đạt. Lượt Flutter cuối đạt **3.654/3.654**. Web Admin và Teacher dùng chung một dự án; cả kiểm tra ESLint và bản dựng production đều hoàn tất với mã thoát 0.

## Kết quả theo lần thực thi

| Lần thực thi | Ca | Đạt | Sai kỳ vọng | Lỗi thực thi | Bỏ qua | Thời gian | Mã thoát |
|---|---|---|---|---|---|---|---|
| Backend · toàn bộ Maven | 1.801 | 1.790 | 1 | 8 | 2 | 13 phút 2,66 s | 1 |
| Backend · gia sư dùng mô hình cục bộ | 1 | 1 | 0 | 0 | 0 | 35 phút 25,00 s | 0 |
| Backend · xuất báo cáo chấm | 1 | 1 | 0 | 0 | 0 | 30,97 s | 0 |
| Backend · tái hiện hai lớp có lỗi | 10 | 1 | 1 | 8 | 0 | 1 phút 34,75 s | 1 |
| Mobile · Flutter lần đầu | 3.654 | 3.645 | 0 | 9 | 0 | 16 phút 32,34 s | 1 |
| Mobile · Flutter sau bổ sung thư viện | 3.654 | 3.654 | 0 | 0 | 0 | 9 phút 5,38 s | 0 |

Thời gian là thời gian thực của từng lệnh, gồm cả phần khởi động, biên dịch và xuất báo cáo của lệnh đó. Các tiến trình có lúc chạy đồng thời. Hai ca gia sư được Maven ghi bỏ qua ở lượt đầu vì cần bật tùy chọn riêng. Cả hai đã chạy và đạt ở lượt bổ sung. Lượt tái hiện Backend dùng lại các ca đã có trong tổng. Kết quả sau cùng của Backend gồm 0 ca bỏ qua.

![Số ca theo trạng thái ở kết quả cuối](figures/01-ket-qua.png)

## Backend

Maven thực thi 283 lớp kiểm thử trên Java 21.0.2. Checkstyle ghi nhận 0 vi phạm. Các bộ tích hợp được cấp PostgreSQL 16.14 với pgvector 0.8.3 trên địa chỉ loopback, bằng các cụm mới khởi tạo từ dữ liệu thử. Đã bật cả bài kiểm thử bảng xếp hạng 100.000 học viên giả lập; bài kiểm thử này đạt. Cấu hình CI của dự án dùng PostgreSQL 17.

| Lớp có ca không đạt | Số ca | Hiện tượng quan sát |
|---|---|---|
| Module4PostgresIntegrationTest | 1 lỗi | PostgreSQL báo thiếu bảng courses khi ca kiểm tra ràng buộc đăng ký học thêm khóa học mẫu. |
| SpeakingStorePostgresTest | 7 lỗi | Truy vấn của lớp lưu trữ yêu cầu cột content_scope nhưng lược đồ do lớp kiểm thử dựng lên thiếu cột này. |
| SpeakingStorePostgresTest | 1 sai kỳ vọng | Ca kiểm tra tiêu đề mong đợi “Gọi món nhà hàng”; dữ liệu trả về “Restaurant dinner”. |

Hai lớp trên tạo lược đồ riêng từ danh sách migration cố định. Khi chạy lại độc lập cả 10 ca trên hai cụm PostgreSQL mới, kết quả vẫn là 1 đạt, 1 sai kỳ vọng và 8 lỗi. Bằng chứng này xác định bất nhất trong điều kiện kiểm thử. Ảnh hưởng trên cơ sở dữ liệu triển khai thực tế chưa được đo. [Nhật ký toàn bộ Backend](nhat-ky/backend-verify.txt) · [Lượt tái hiện](nhat-ky/backend-failure-replay.txt)

Hai ca gia sư chạy bằng Qwen và cơ sở dữ liệu cục bộ. Bộ đánh giá ghi 432/432 lượt đủ điều kiện với 0 lỗi yêu cầu, cùng 24 tổ hợp bị bỏ qua theo thiết kế. Đây là các tổ hợp câu hỏi và cấu hình bên trong một ca JUnit. Ca xuất báo cáo dùng phiếu chấm trống; không có điểm giảng viên trong đợt kiểm thử. [Nhật ký gia sư](nhat-ky/backend-tutor-live.txt) · [Kết quả từng tổ hợp](data/gia-su-theo-luot.csv)

## Mobile

Chạy toàn bộ thư mục test bằng Flutter 3.44.2 và Dart 3.12.2 trên Windows, với hai tiến trình kiểm thử đồng thời. Lượt đầu có 9 ca liên quan đến Rive không nạp được rive_native.dll. Bộ cài đã nhận thư viện trong bộ nhớ đệm và bỏ qua bước chép sang bản sao mới. Nhóm chép đúng DLL của rive_native 0.1.11 vào thư mục build dành cho kiểm thử, đối chiếu SHA-256 rồi chạy lại nguyên bộ lệnh.

Lượt cuối nạp đủ 282/282 tệp kiểm thử; 9/9 ca lỗi ở lần đầu đã đạt ở lần chạy lại. Giao thức Flutter ghi 4.082 sự kiện kết thúc, gồm 428 sự kiện kỹ thuật như nạp tệp hoặc hàm thiết lập/dọn dẹp. Bảng chỉ đếm các ca chức năng. Hai phương thức XCTest mẫu của iOS và macOS chưa chạy vì máy Windows không có Xcode. Mỗi phương thức chỉ có phần thân mẫu, chưa có khẳng định kiểm thử. [Nhật ký Flutter của hai lượt](nhat-ky/flutter-machine.zip) · [Đối chiếu tệp DLL](nhat-ky/rive-local-copy.txt)

## Web Admin và Teacher

| Lệnh | Kết quả | Thời gian | Bằng chứng |
|---|---|---|---|
| npm run lint | Đạt, mã 0 | 40,94 s | [Nhật ký ESLint](nhat-ky/web-lint.txt) |
| npm run build | Đạt, mã 0 | 1 phút 45,34 s | [Nhật ký TypeScript và Vite](nhat-ky/web-build.txt) |

Bản dựng chạy tsc -b rồi vite build bằng Node 22.23.1, TypeScript 5.9.3 và Vite 5.4.21. Đã kiểm tra tệp dist/index.html và ghi kích thước, SHA-256 cho 176 tệp đầu ra. Vite cảnh báo có gói JavaScript vượt 500 kB sau minify. Hai lệnh kiểm tra mã và khả năng dựng bản phát hành; chúng không có số ca nghiệp vụ để cộng vào bảng JUnit hoặc Flutter. [Danh mục bản dựng](data/web-build-files.csv) · [Phụ thuộc đã dùng](data/web-package-lock.json)

![Thời gian thực thi các lệnh kiểm thử và kiểm tra Web](figures/02-thoi-gian.png)

## Đối chiếu và nguồn bằng chứng

Số ca và thời gian thực của từng lệnh có trong [bảng CSV theo lượt chạy](data/ket-qua-tung-luot.csv). Hai hàng Web chỉ ghi thời gian và mã thoát.

Phiên bản Backend `ae35c4ce89b3d952ab7fbc22ea9caec899af30ec`, Mobile `ee63a7755a04441417270a92be0cc06eaaddc1fa`, Web `ce6d99e2a594b9ff8db491ed565aae1e5f09a8f9`. Toàn bộ thay đổi phục vụ chạy thử nằm trong bản sao tạm hoặc thư mục xuất kết quả. Kiểm thử sử dụng dữ liệu tổng hợp và không truy cập dữ liệu vận hành.

[Số liệu tổng hợp](data/tong-hop.json) · [Tất cả ca và từng lần chạy](data/ca-kiem-thu.csv) · [Các ca lỗi, sai kỳ vọng hoặc bỏ qua](data/ca-khong-dat-hoac-bo-qua.csv) · [Báo cáo Surefire XML](data/surefire.zip) · [Lệnh và mốc thời gian](data/lenh-va-thoi-gian.json) · [Nhật ký chuẩn bị môi trường](nhat-ky/chuan-bi-va-moi-truong.zip)
