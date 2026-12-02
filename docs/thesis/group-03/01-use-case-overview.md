# Tổng quan Use Case · Nhóm 3 NexLingo

Sơ đồ tổng thể G3 chứa sáu nhóm chính. Bảy sơ đồ chi tiết sử dụng ID dạng UCxx.yy, trong đó UC07 là phụ lục tùy chọn. Mã nhóm biểu thị phạm vi trình bày, dấu chấm trong ID biểu thị cách đánh số. Các quyết định về quan hệ dựa trên những hành động người dùng có thể thực hiện từ giao diện.

## G3 · Sơ đồ Use Case tổng thể

| ID | Nhãn tiếng Việt | Kiểu | Biên hệ thống | Vị trí gợi ý |
|---|---|---|---|---|
| HV | Học viên | actor | Ngoài NexLingo | Trái |
| GV | Giáo viên | actor | Ngoài NexLingo | Phải |
| AD | Admin | actor | Ngoài NexLingo | Phải, gần UC02 và UC04 |
| GP | Google Play Billing | actor | Ngoài NexLingo | Cạnh UC01 |
| AI | Gemini | actor | Ngoài NexLingo | Cạnh UC06 |
| UC01 | Đăng ký gói và thanh toán | usecase | NexLingo | Hàng 1 |
| UC02 | Đăng ký tham gia Khóa học | usecase | NexLingo | Hàng 2 |
| UC03 | Học Khóa học theo tuần | usecase | NexLingo | Hàng 3 |
| UC04 | Quản lý nội dung Khóa học | usecase | NexLingo | Hàng 4 |
| UC05 | Giao bài tập và chấm bài | usecase | NexLingo | Hàng 5 |
| UC06 | Theo dõi Học viên và nhận xét | usecase | NexLingo | Hàng 6 |

| Từ ID | Đến ID | Quan hệ | Điều kiện | Lý do | Bằng chứng |
|---|---|---|---|---|---|
| HV | UC01 | Association | Android | Học viên chủ động mua gói. | UC01/P1–P5 |
| GP | UC01 | Association | Mua và xác minh qua Google | Cung cấp dữ liệu mua và trạng thái thuê bao. | UC01/P2, P6–P9 |
| HV | UC02 | Association | Phiên STUDENT | Gửi yêu cầu tham gia. | UC02/Q1–Q5 |
| AD | UC02 | Association | Phiên ADMIN | Duyệt hoặc từ chối. | UC02/Q5, Q6, Q8, Q9 |
| HV | UC03 | Association | Đủ điều kiện của tài nguyên | Đọc tuần hoặc yêu cầu vào buổi trực tiếp. | UC03/M1–M6, B0–B7 |
| GV | UC04 | Association | Phụ trách khóa, có quyền tương ứng với thao tác | Chuẩn bị nội dung, lịch và điểm danh. | UC04/W1–W7, B1–B9 |
| AD | UC04 | Association | Guard cho phép Admin | Có thao tác quản trị trên màn hình Khóa học. | UC04/W1–W7, B1–B9 |
| GV | UC05 | Association | Được quản lý bài của khóa | Giao, chấm và xử lý hạn riêng. | UC05/E1, E4, E9, E10, W1, W4, W5 |
| HV | UC05 | Association | Bài đã mở hoặc đủ điều kiện xin gia hạn | Nộp và theo dõi kết quả của mình. | UC05/E2, E7, E10, M1, M5 |
| GV | UC06 | Association | Phạm vi Khóa học của Giáo viên | Xem chỉ báo, yêu cầu tạo nháp, sửa và công bố. | UC06/B1, B8, B12, W1, W3 |
| AD | UC06 | Association | Nhánh hồ sơ cá nhân | Admin xem hồ sơ Học viên qua Web. | UC06/B6, W2 |
| HV | UC06 | Association | Có quyền xem, đúng Học viên, nhận xét PUBLISHED | Đọc nhận xét trên Mobile. | UC06/B13, M1 |
| AI | UC06 | Association | Nhánh Backend gọi Gemini | Trả nội dung nháp. | UC06/B10–B11 |

## Cách đọc các quan hệ

Trên hình, association là đường liền giữa actor và mục tiêu, không có mũi tên trình tự. UC02 xét gói ở nhiều điểm của lệnh gửi/duyệt. Học viên có thể đã đủ gói trước khi đăng ký, nên UC02 không bao hàm UC01. UC06 dùng dữ liệu từ nhiều nguồn, có phiên tạo nháp và công bố riêng. Không thấy extension point trong UC05 gọi UC06. Các tác vụ soạn, sao chép, xuất bản, chấm, gia hạn đều có kích hoạt và kết quả riêng. Không có cạnh include, extend hoặc generalization trong bộ sơ đồ đã chọn.

Nếu đọc mã quan hệ UML ở tài liệu khác, include đi từ mục tiêu cơ sở tới hành vi bắt buộc dùng chung, extend đi từ hành vi mở rộng tới mục tiêu cơ sở, generalization đi từ phần tử chuyên biệt tới phần tử tổng quát. Không gán các quan hệ này cho một lần gọi API kiểm tra quyền. [UC02, mục B–C](UC02-course-enrollment.md), [UC05, mục B–C](UC05-assignment-grading.md), [UC06, mục B–C](UC06-student-monitoring-feedback.md).

## UC01 · Đăng ký gói và thanh toán

Bảng đầu liệt kê node, bảng sau liệt kê từng cạnh. Mã bằng chứng dẫn về [đặc tả UC01, mục E](UC01-subscription-payment.md).

| ID | Nhãn tiếng Việt | Kiểu | Biên hệ thống | Vai trò/vị trí |
|---|---|---|---|---|
| HV | Học viên | actor | Ngoài NexLingo | Trái |
| GP | Google Play Billing | actor | Ngoài NexLingo | Phải |
| UC01.01 | Mua gói qua Google Play Billing | usecase | NexLingo | Trung tâm |

| Từ ID | Đến ID | Loại | Điều kiện hoặc extension point | Lý do | Bằng chứng |
|---|---|---|---|---|---|
| HV | UC01.01 | Association | Android, Học viên chọn gói | Khởi phát mua | P1–P4 |
| GP | UC01.01 | Association | Giao dịch trên Android | Cung cấp kết quả SDK và trả trạng thái khi Backend đối chiếu | P2, P6, P7 |

## UC02 · Đăng ký tham gia Khóa học

Bảng đầu liệt kê node, bảng sau liệt kê từng cạnh. Mã bằng chứng dẫn về [đặc tả UC02, mục E](UC02-course-enrollment.md).

| ID | Nhãn tiếng Việt | Kiểu | Biên hệ thống | Vai trò/vị trí |
|---|---|---|---|---|
| HV | Học viên | actor | Ngoài NexLingo | Trái |
| AD | Admin | actor | Ngoài NexLingo | Phải |
| UC02.01 | Gửi yêu cầu tham gia Khóa học | usecase | NexLingo | Gần Học viên |
| UC02.02 | Xét duyệt yêu cầu tham gia Khóa học | usecase | NexLingo | Gần Admin |

| Từ ID | Đến ID | Loại | Điều kiện hoặc extension point | Lý do | Bằng chứng |
|---|---|---|---|---|---|
| HV | UC02.01 | Association | Có phiên Học viên | Tạo yêu cầu; có thể hủy khi còn mở | Q1, Q2, Q5, Q6 |
| AD | UC02.02 | Association | Có quyền ADMIN | Duyệt hoặc từ chối yêu cầu hiện hữu | Q5, Q6, Q8, Q9 |

## UC03 · Học Khóa học theo tuần

Bảng đầu liệt kê node, bảng sau liệt kê từng cạnh. Mã bằng chứng dẫn về [đặc tả UC03, mục E](UC03-weekly-learning.md).

| ID | Nhãn tiếng Việt | Kiểu | Biên hệ thống | Vai trò/vị trí |
|---|---|---|---|---|
| HV | Học viên | actor | Ngoài NexLingo | Bên trái |
| UC03.01 | Xem nội dung tuần học | usecase | NexLingo | Trên |
| UC03.02 | Tham gia buổi học trực tiếp | usecase | NexLingo | Dưới |

| Từ ID | Đến ID | Quan hệ | Điều kiện hoặc extension point | Lý do | Bằng chứng |
|---|---|---|---|---|---|
| HV | UC03.01 | Association | Có quyền đọc | Học viên tự mở lộ trình. | B1,B2,M2,M4 |
| HV | UC03.02 | Association | Buổi đủ điều kiện tham gia | Học viên chủ động yêu cầu vào phòng; ghi điểm danh thuộc xử lý của yêu cầu đó. | B4,B5,M3 |

## UC04 · Quản lý nội dung Khóa học

Bảng đầu liệt kê node, bảng sau liệt kê từng cạnh. Mã bằng chứng dẫn về [đặc tả UC04, mục E](UC04-course-content-management.md).

| ID | Nhãn tiếng Việt | Kiểu | Biên hệ thống | Vai trò/vị trí |
| --- | --- | --- | --- | --- |
| GV | Giáo viên | actor | Ngoài NexLingo | Bên trái |
| AD | Admin | actor | Ngoài NexLingo | Bên phải |
| UC04.01 | Soạn kế hoạch tuần | usecase | NexLingo | Nhóm UC04 |
| UC04.02 | Xuất bản tuần học | usecase | NexLingo | Nhóm UC04 |
| UC04.03 | Sao chép tuần học | usecase | NexLingo | Nhóm UC04 |
| UC04.04 | Quản lý học liệu khóa học | usecase | NexLingo | Nhóm UC04 |
| UC04.05 | Xếp lịch học trực tiếp | usecase | NexLingo | Nhóm UC04 |
| UC04.06 | Cập nhật điểm danh | usecase | NexLingo | Nhóm UC04 |

| Từ ID | Đến ID | Quan hệ | Điều kiện hoặc extension point | Lý do | Bằng chứng |
| --- | --- | --- | --- | --- | --- |
| GV | UC04.01 | Association | Theo quyền lập kế hoạch, quyền chủ sở hữu khi sửa | Giáo viên phụ trách thực hiện mục tiêu này trên Web. | W1–W3,B1–B3 |
| AD | UC04.01 | Association | Theo quyền lập kế hoạch, quyền chủ sở hữu khi sửa | Admin thực hiện mục tiêu này trên Web. | W1–W3,B1–B3 |
| GV | UC04.02 | Association | Theo quyền lập kế hoạch | Giáo viên phụ trách thực hiện mục tiêu này trên Web. | W2,B4 |
| AD | UC04.02 | Association | Theo quyền lập kế hoạch | Admin thực hiện mục tiêu này trên Web. | W2,B4 |
| GV | UC04.03 | Association | Web hiển thị khi có quyền chỉnh tuần | Giáo viên phụ trách thực hiện mục tiêu này trên Web. | W4,B6 |
| AD | UC04.03 | Association | Web hiển thị khi có quyền chỉnh tuần | Admin thực hiện mục tiêu này trên Web. | W4,B6 |
| GV | UC04.04 | Association | Theo khóa và người tải tệp khi sửa | Giáo viên phụ trách thực hiện mục tiêu này trên Web. | W5,B7 |
| AD | UC04.04 | Association | Theo khóa và người tải tệp khi sửa | Admin thực hiện mục tiêu này trên Web. | W5,B7 |
| GV | UC04.05 | Association | Khóa PRO_MAX chưa ENDED | Giáo viên phụ trách thực hiện mục tiêu này trên Web. | W6,B8 |
| AD | UC04.05 | Association | Khóa PRO_MAX chưa ENDED | Admin thực hiện mục tiêu này trên Web. | W6,B8 |
| GV | UC04.06 | Association | Buổi trực tiếp thuộc khóa | Giáo viên phụ trách thực hiện mục tiêu này trên Web. | W7,B9 |
| AD | UC04.06 | Association | Buổi trực tiếp thuộc khóa | Admin thực hiện mục tiêu này trên Web. | W7,B9 |

## UC05 · Giao bài tập và chấm bài

Bảng đầu liệt kê node, bảng sau liệt kê từng cạnh. Mã bằng chứng dẫn về [đặc tả UC05, mục E](UC05-assignment-grading.md).

| ID | Nhãn tiếng Việt | Kiểu | Biên hệ thống | Vai trò/vị trí |
| --- | --- | --- | --- | --- |
| GV | Giáo viên | actor | Ngoài NexLingo | Trái, quản lý bài của Khóa học phụ trách |
| HV | Học viên | actor | Ngoài NexLingo | Phải, thực hiện bài của mình |
| UC05.01 | Giao bài tập cho Khóa học | usecase | NexLingo | Nhóm UC05 |
| UC05.02 | Nộp bài tập | usecase | NexLingo | Nhóm UC05 |
| UC05.03 | Chấm bài nộp | usecase | NexLingo | Nhóm UC05 |
| UC05.04 | Xin gia hạn nộp bài | usecase | NexLingo | Nhóm UC05 |
| UC05.05 | Xử lý gia hạn cá nhân | usecase | NexLingo | Nhóm UC05 |

| Từ ID | Đến ID | Quan hệ | Điều kiện hoặc extension point | Lý do | Bằng chứng |
| --- | --- | --- | --- | --- | --- |
| GV | UC05.01 | Association | Phụ trách Khóa học | Giao bài | E1, E4, W1 |
| HV | UC05.02 | Association | Bài đã mở | Nộp kết quả cá nhân | E2, E7, M1 |
| GV | UC05.03 | Association | Bài nộp thuộc Khóa học | Chấm và nhận xét | E1, E9, W4 |
| HV | UC05.04 | Association | Trước hoặc đúng hạn gốc | Đề nghị thay đổi hạn cá nhân | E10, M5 |
| GV | UC05.05 | Association | Khóa học phụ trách | Duyệt, từ chối hoặc cấp trực tiếp | E10, E12, W5 |

## UC06 · Theo dõi Học viên và nhận xét

Bảng đầu liệt kê node, bảng sau liệt kê từng cạnh. Mã bằng chứng dẫn về [đặc tả UC06, mục E](UC06-student-monitoring-feedback.md).

| ID | Nhãn tiếng Việt | Kiểu | Biên hệ thống | Vai trò/vị trí |
| --- | --- | --- | --- | --- |
| GV | Giáo viên | actor | Ngoài NexLingo | Theo dõi và đánh giá |
| AD | Admin | actor | Ngoài NexLingo | Đọc hồ sơ, có quyền qua API theo ghi chú |
| HV | Học viên | actor | Ngoài NexLingo | Đọc nhận xét riêng |
| AI | Gemini | actor | Ngoài NexLingo | Hỗ trợ sinh nội dung |
| UC06.01 | Theo dõi kết quả và tiến độ học viên | usecase | NexLingo | Nhóm UC06 |
| UC06.02 | Soạn nháp nhận xét định kỳ | usecase | NexLingo | Nhóm UC06 |
| UC06.03 | Chỉnh sửa và công bố nhận xét | usecase | NexLingo | Nhóm UC06 |
| UC06.04 | Xem nhận xét đã công bố | usecase | NexLingo | Nhóm UC06 |

| Từ ID | Đến ID | Quan hệ | Điều kiện hoặc extension point | Lý do | Bằng chứng |
| --- | --- | --- | --- | --- | --- |
| GV | UC06.01 | Association | Khóa phụ trách | Xem tổng quan, hồ sơ | B1, B6, W1 |
| AD | UC06.01 | Association | Nhánh hồ sơ cá nhân | Admin mở hồ sơ riêng | B6, W2 |
| GV | UC06.02 | Association | Khóa PRO_MAX | Yêu cầu tạo nháp | B8, W3 |
| AI | UC06.02 | Association | Backend gọi nhà cung cấp | Trả dữ liệu sinh nháp | B10–B11 |
| GV | UC06.03 | Association | Nhận xét chưa công bố | Sửa, công bố | B12, W3 |
| HV | UC06.04 | Association | Đúng Học viên | Đọc nhận xét | B13, M1 |

## UC07 · Nhắn tin với Học viên (tùy chọn)

Bảng đầu liệt kê node, bảng sau liệt kê từng cạnh. Mã bằng chứng dẫn về [đặc tả UC07, mục E](UC07-course-messaging-optional.md).

| ID | Nhãn tiếng Việt | Kiểu | Biên | Vai trò/vị trí |
|---|---|---|---|---|
| HV | Học viên | actor | Ngoài NexLingo | Bên trái |
| GV | Giáo viên | actor | Ngoài NexLingo | Bên phải |
| UC07.01 | Trao đổi tin nhắn với Giáo viên hoặc Học viên | usecase | NexLingo | Trung tâm |

| Từ ID | Đến ID | Quan hệ | Điều kiện | Lý do | Bằng chứng |
|---|---|---|---|---|---|
| HV | UC07.01 | Association | Theo quyền đọc/gửi | Học viên dùng Mobile để mở và trao đổi tin. | M1–M4, B2 |
| GV | UC07.01 | Association | Theo quyền đọc/gửi | Giáo viên dùng Web để đọc và trả lời. | W1–W3, B2 |

## Chỉ mục sơ đồ tuần tự

| SD-ID | Tên sơ đồ | UC-ID | Kịch bản/bước | Mục tiêu |
|---|---|---|---|---|
| SD01.01 | Mua và xác minh gói trên Android | UC01.01 | 1–5, A01-1, A01-3, E01-2 | Phân biệt callback cửa hàng, ghi quyền ở Backend và cập nhật Mobile. |
| SD02.01 | Gửi yêu cầu tham gia | UC02.01 | 1–4, E02-1 | Thấy điểm kiểm tra lại khi gửi và thời điểm lưu PENDING. |
| SD02.02 | Xét duyệt yêu cầu | UC02.02 | 1–4, A02-4/5, E02-3 | Phân biệt duyệt, từ chối và cách Web biết kết quả. |
| SD03.01 | Đọc kế hoạch tuần đã công bố | UC03.01 | 1–4, E03.01a | Giải thích quyền đọc và dữ liệu riêng của người học. |
| SD03.02 | Vào buổi học và ghi nhận điểm danh | UC03.02 | 1–4, A03.02a, E03.02b | Phân biệt kiểm tra quyền, ghi chuyên cần và thao tác mở phòng. |
| SD04.01 | Xuất bản tuần học | UC04.02 | 1–4, A04.02a/b | Thể hiện giao dịch công bố và quy tắc sinh bài theo hoạt động. |
| SD04.02 | Điều chỉnh điểm danh | UC04.06 | 1–3, A04.06a | Phân biệt đọc danh sách với thay đổi một Học viên. |
| SD05.01 | Giao bài tập từ vựng | UC05.01 | 1–3, X1 | Xác định thời điểm chốt từ và tạo bài. |
| SD05.02 | Nộp danh sách từ đã hoàn thành | UC05.02 | 1–3, X1 | Phân biệt kết quả lượt chơi, ảnh chụp bài nộp và điểm chấm. |
| SD05.03 | Chấm và trả kết quả bài nộp | UC05.03 | 1–3, A2 | Ghi và trả kết quả chấm trên Web. |
| SD05.04 | Quyết định yêu cầu gia hạn | UC05.05 | 1–3, A1 | Làm rõ quyền dùng hạn mới và vòng đời một yêu cầu. |
| SD06.01 | Đọc chỉ báo và hồ sơ học viên | UC06.01 | 1–3 | Theo chân một Học viên được gắn tín hiệu rủi ro tới hồ sơ cá nhân. |
| SD06.02 | Tạo nháp cho một học viên | UC06.02 | 1–3, A2 | Xác định dữ liệu được tạo tự động và trạng thái trước khi Giáo viên duyệt. |
| SD06.03 | Lưu sửa và công bố nhận xét | UC06.03 | 1–3, X1 | Làm rõ hai giao dịch khi công bố từ biểu mẫu chỉnh sửa. |
| SD06.04 | Đọc nhận xét cá nhân | UC06.04 | 1–3, A1 | Làm rõ quyền xem của Học viên và bộ lọc công bố. |
| SD07.01 | Gửi tin và nhận trên hội thoại đang mở | UC07.01 | 3–6, A07-2 | Theo tin văn bản từ Mobile đến Web, tách xác nhận lưu và xác nhận đọc. |

Các alias, message, nhánh và activation của 16 sơ đồ có trong [bàn giao VPasCode](08-vpascode-handoff.md).
