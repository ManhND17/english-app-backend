# Bàn giao sinh sơ đồ VPasCode · Nhóm 3 NexLingo

Bộ dữ liệu gồm một sơ đồ Use Case tổng thể, bảy sơ đồ Use Case chi tiết và 16 sơ đồ tuần tự. UC07 đứng riêng ở phụ lục. Dùng các ID trong bảng làm định danh xuyên tài liệu. Các alias của lifeline chỉ có hiệu lực trong từng SD. Mã ở cột bằng chứng trỏ đến mục E của đặc tả cùng nhóm.

## Thể thức trình bày

- **Use Case.** Dùng nền trắng, font Arial, elip xanh `#7ACFF5`, viền xám đậm `#404040`, đầu actor màu xanh. Gợi ý bố cục ngang, actor ở hai phía theo bảng. Dùng đường liền cho association và hạn chế giao cắt. Giữ biên NexLingo rõ ràng. Các quan hệ include/extend nếu dùng ở sơ đồ khác phải là nét đứt có hướng, kế thừa có tam giác rỗng. Các hình dưới đây chỉ cần association.
- **Tuần tự.** Dùng nền trắng, Arial, một bảng màu, kích thước in A4. Với mỗi SD, giữ thứ tự lifeline, actor và client như danh sách. Dùng mũi tên return cho phản hồi, async cho sự kiện đã có căn cứ. Đặt activation từ lúc nhận yêu cầu đến lúc trả kết quả. Các ghi chú dưới bảng quy định block và ngoại lệ theo số thứ tự.
- **Bố cục.** Có thể ngắt dòng trong nhãn message và đặt phản hồi ngay sau phần xử lý của request tương ứng. Khi in SD01.01, ưu tiên A4 ngang để giữ các nhánh của callback. Bố trí nhóm và thứ tự logic là gợi ý cho auto-layout, không ấn định tọa độ tuyệt đối.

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

**Quyết định mô hình.** UC02 kiểm tra gói khi gửi và duyệt, không bao hàm việc mua gói UC01. UC06 không có extension point trong UC05. Không thêm liên kết giữa các mục tiêu chỉ vì chúng dùng chung dữ liệu. Google Play Billing là hệ thống ngoài ở luồng Android. Apple In-App Purchase trên iOS có kết quả khảo sát NOT_FOUND đối với đường mua/xác minh. Không sinh hình giao dịch thành công cho iOS.

## UC01 · Đăng ký gói và thanh toán

[Đặc tả và sổ bằng chứng UC01](UC01-subscription-payment.md).

**Use Case.**

`HV` Học viên (actor, Ngoài NexLingo) · `GP` Google Play Billing (actor, Ngoài NexLingo) · `UC01.01` Mua gói qua Google Play Billing (usecase, NexLingo).

| Cạnh association | Điều kiện / ý nghĩa | Bằng chứng |
|---|---|---|
| HV — UC01.01 | Android, Học viên chọn gói. Khởi phát mua | P1–P4 |
| GP — UC01.01 | Giao dịch trên Android. Cung cấp kết quả SDK và trả trạng thái khi Backend đối chiếu | P2, P6, P7 |

**Sơ đồ tuần tự.**

| SD-ID | Tên sơ đồ | UC-ID | Kịch bản/bước | Mục tiêu |
|---|---|---|---|---|
| SD01.01 | Mua và xác minh gói trên Android | UC01.01 | 1–5, A01-1, A01-3, E01-2 | Phân biệt callback cửa hàng, ghi quyền ở Backend và cập nhật Mobile. |

| Alias | Nhãn hiển thị | Kiểu | Thành phần thật |
|---|---|---|---|
| HV | Học viên | actor | Người mở PremiumPage |
| M | Mobile | boundary | PremiumPage, BillingCubit, GoogleBillingStore |
| B | Backend | control | GooglePlayBillingController, GooglePlayBillingService, StoreSubscriptionSync |
| GP | Google Play Billing | participant | SDK Android và Google Play Developer API |

| STT | Gửi → nhận | Message | Loại | Frame và guard | Kết quả | Bước UC | Bằng chứng |
|---|---|---|---|---|---|---|---|
| 1 | HV → M | Mở màn hình gói | sync | Chính · Android hỗ trợ | Đọc thông tin | 1 | P1, P3 |
| 2 | M → B | Đọc gói hiện tại | sync | Chính · Phiên hợp lệ | Truy vấn quyền | 1 | P5, P10 |
| 3 | B → M | Trả mức gói | return | Chính | Biết gói đang dùng | 1 | P5, P10 |
| 4 | M → B | Lấy danh mục sản phẩm | sync | Chính | Tra gói đã ánh xạ | 1 | P5, P6 |
| 5 | B → M | Trả danh mục và mã tài khoản ẩn | return | Chính | Có productId | 1 | P6 |
| 6 | M → GP | Tra ưu đãi và giá | sync | Chính · Đúng package | Đọc sản phẩm | 1 | P2, P3 |
| 7 | GP → M | Trả thông tin ưu đãi | return | Chính · Có offer phù hợp | Hiện giá/kỳ | 1 | P2–P4 |
| 8 | HV → M | Chọn gói và xác nhận | sync | Chính · Đủ điều kiện mua | Chuẩn bị checkout | 2 | P1, P3 |
| 9 | M → GP | Tải lại ưu đãi | sync | Chính | Kiểm tra điều kiện mới nhất | 2 | P4 |
| 10 | GP → M | Trả ưu đãi hiện hành | return | Chính · Giá/kỳ/base plan khớp | Được mở cửa hàng | 2 | P4 |
| 11 | M → GP | Khởi chạy mua | sync | Chính | Gửi offer, mã tài khoản | 2 | P2, P4 |
| 12 | GP → M | Báo đã khởi chạy | return | Chính · SDK nhận yêu cầu | Chờ sự kiện | 2 | P4 |
| 13 | GP → M | Phát trạng thái giao dịch | async | Chính · purchaseStream | Phân loại sự kiện | 3 | P2, P3 |
| 14 | M → HV | Hiển thị chờ/hủy/lỗi | return | alt a · pending/canceled/error | Kết thúc xử lý sự kiện | 3 | P3 |
| 15 | M → B | Gửi token và mã sản phẩm | sync | alt b · purchased/restored, token khác rỗng | Bắt đầu verify | 3 | P3, P5, P6 |
| 16 | B → GP | Tra thuê bao bằng token | sync | alt b · Tích hợp bật | Tra theo package đã cấu hình | 4 | P6, P7 |
| 17 | GP → B | Trả dữ liệu thuê bao | return | alt b · Google nhận token | Có căn cứ đối chiếu | 4 | P6, P7 |
| 18 | B → M | Trả lỗi xác minh | return | alt b / alt b1 · Sản phẩm hoặc chủ tài khoản không khớp | Dừng trước ghi quyền | 4 | P6 |
| 19 | B → B | Ghi thuê bao, quyền và đơn | sync | alt b / alt b2 · Giao dịch hợp lệ và còn quyền | Kết thúc giao dịch CSDL | 4 | P8, P9 |
| 20 | B → GP | Xác nhận giao dịch | sync | b2 / opt · Chưa acknowledge, trạng thái cho quyền | Thử acknowledge | 4 | P7, P9 |
| 21 | GP → B | Trả kết quả xác nhận | return | b2 / opt | Ghi cờ nếu thành công; lỗi được dung nạp | 4 | P7, P9 |
| 22 | B → M | Trả kết quả quyền và thời hạn | return | b2 | Kiểm tra dữ liệu phía Mobile | 5 | P5, P7 |
| 23 | M → GP | Hoàn tất giao dịch SDK | sync | b2 / opt · canComplete và needsCompletion | completePurchase; chờ hoàn tất | 5 | P2, P3, P9 |
| 24 | M → B | Đọc lại gói hiện tại | sync | b2 · Sau xử lý complete | Lấy mức gói | 5 | P3, P5 |
| 25 | B → M | Trả gói hiện tại | return | b2 | Cập nhật màn hình, thông báo thành công | 5 | P1, P3, P10 |

Khung ngoài 14–25: nhánh a kết thúc tại 14, nhánh b từ 15. Trong b, khung 18–25 rẽ b1 (18) hoặc b2 (19–25); b2 biểu diễn trường hợp còn quyền. Hai opt của b2 lần lượt 20–21 và 23. Ở 23, vẽ trả điều khiển ngầm trước 24. Mobile kết thúc lần khởi chạy tại 12, mở activation xử lý mới khi nhận callback 13. Backend kích hoạt theo từng request; ở 15–22, giao dịch CSDL của bước 19 đã kết thúc trước 20. Phiên xử lý thông báo nền độc lập, không nối activation sau 25.

## UC02 · Đăng ký tham gia Khóa học

[Đặc tả và sổ bằng chứng UC02](UC02-course-enrollment.md).

**Use Case.**

`HV` Học viên (actor, Ngoài NexLingo) · `AD` Admin (actor, Ngoài NexLingo) · `UC02.01` Gửi yêu cầu tham gia Khóa học (usecase, NexLingo) · `UC02.02` Xét duyệt yêu cầu tham gia Khóa học (usecase, NexLingo).

| Cạnh association | Điều kiện / ý nghĩa | Bằng chứng |
|---|---|---|
| HV — UC02.01 | Có phiên Học viên. Tạo yêu cầu; có thể hủy khi còn mở | Q1, Q2, Q5, Q6 |
| AD — UC02.02 | Có quyền ADMIN. Duyệt hoặc từ chối yêu cầu hiện hữu | Q5, Q6, Q8, Q9 |

**Sơ đồ tuần tự.**

| SD-ID | Tên sơ đồ | UC-ID | Kịch bản/bước | Mục tiêu |
|---|---|---|---|---|
| SD02.01 | Gửi yêu cầu tham gia | UC02.01 | 1–4, E02-1 | Thấy điểm kiểm tra lại khi gửi và thời điểm lưu PENDING. |
| SD02.02 | Xét duyệt yêu cầu | UC02.02 | 1–4, A02-4/5, E02-3 | Phân biệt duyệt, từ chối và cách Web biết kết quả. |

**Lifeline theo thứ tự trái sang phải trong mỗi sơ đồ**

| SD-ID | Alias | Nhãn hiển thị | Kiểu | Thành phần thật |
|---|---|---|---|---|
| SD02.01 | HV | Học viên | actor | Người mở ClassroomsPage |
| SD02.01 | M | Mobile | boundary | ClassroomsPage, ClassroomListCubit, ClassroomRemoteDataSource |
| SD02.01 | B | Backend | control | StudentCourseController, StudentEnrollmentController, dịch vụ danh mục/đăng ký |
| SD02.02 | AD | Admin | actor | Người mở EnrollmentRequestsPage |
| SD02.02 | W | Web | boundary | EnrollmentRequestsPage, EnrollmentRequestPanel, enrollmentService |
| SD02.02 | B | Backend | control | AdminEnrollmentController, EnrollmentCommandService, EnrollmentLifecycleService |

**SD02.01**

| STT | Gửi → nhận | Message | Loại | Frame và guard | Kết quả | Bước UC | Bằng chứng |
|---|---|---|---|---|---|---|---|
| 1 | HV → M | Mở danh mục | sync | Chính · STUDENT | Tải trang | 1 | Q1 |
| 2 | M → B | Lấy danh mục và hành động | sync | Chính | Xét CTA | 1 | Q2–Q4 |
| 3 | B → M | Trả trang Khóa học | return | Chính | Hiện CTA | 1 | Q1, Q3 |
| 4 | HV → M | Gửi yêu cầu và lời nhắn tùy chọn | sync | Chính · REQUEST_ENROLLMENT | Khóa thao tác lặp | 2 | Q1 |
| 5 | M → B | Đề nghị tham gia Khóa học | sync | Chính | Xác định Học viên từ phiên | 2–3 | Q2, Q3 |
| 6 | B → B | Khóa Học viên và xét điều kiện | sync | Chính | Xét gói, chỗ, trùng và giới hạn | 3 | Q4, Q5 |
| 7 | B → M | Trả mã lỗi | return | alt a · Vi phạm kiểm tra | Báo lỗi và dừng | E02-1 | Q1, Q4, Q5 |
| 8 | B → B | Lưu yêu cầu và xếp thông báo theo điều kiện | sync | alt b · Được đăng ký | PENDING, giao dịch ghi hoàn tất | 3 | Q5, Q12 |
| 9 | B → M | Trả yêu cầu đang chờ | return | alt b | Mobile báo kết quả | 4 | Q1, Q5 |
| 10 | M → B | Đọc lại danh mục | sync | b / par 1 · Sau thành công | CTA mới | 4 | Q1, Q2 |
| 11 | B → M | Trả danh mục mới | return | b / par 1 | Cập nhật danh mục | 4 | Q1–Q3 |
| 12 | M → B | Đọc lại yêu cầu của tôi | sync | b / par 2 · Sau thành công | Đọc danh sách | 4 | Q1, Q2, Q6 |
| 13 | B → M | Trả danh sách yêu cầu | return | b / par 2 | Cập nhật danh sách | 4 | Q1, Q6 |

Khung alt 7–13, nhánh a kết thúc tại 7. Trong b, song song 10–11 và 12–13 có căn cứ từ `Future.wait`; từng cubit chờ lượt đọc hiện tại rồi mới tải lại. Mỗi GET có activation Backend riêng. Giao dịch POST bắt đầu tại 5 và kết thúc trước 9. Không giữ activation đến khi Admin duyệt.

**SD02.02**

| STT | Gửi → nhận | Message | Loại | Frame và guard | Kết quả | Bước UC | Bằng chứng |
|---|---|---|---|---|---|---|---|
| 1 | AD → W | Mở hàng đợi | sync | Chính · ADMIN | Dùng bộ lọc | 1 | Q8, Q9 |
| 2 | W → B | Lọc danh sách yêu cầu | sync | Chính | Truy vấn theo trạng thái/Khóa học | 1 | Q6, Q8, Q9 |
| 3 | B → W | Trả trang yêu cầu | return | Chính | Hiển thị thao tác theo trạng thái | 1 | Q6, Q8 |
| 4 | AD → W | Chọn duyệt | sync | alt a · Yêu cầu đang mở | Khởi động duyệt | 2 | Q8 |
| 5 | W → B | Duyệt theo mã yêu cầu | sync | alt a | Khóa Khóa học rồi yêu cầu, kiểm tra lại | 3 | Q4–Q6, Q9 |
| 6 | B → W | Trả lỗi duyệt | return | a / alt a1 · Không còn đủ điều kiện | Web báo lỗi, đọc lại bảng | E02-3 | Q4, Q5, Q8 |
| 7 | B → B | Kích hoạt thành viên, ghi quyết định, xếp thông báo | sync | a / alt a2 · Đủ điều kiện | ACTIVE và APPROVED | 3 | Q5, Q12 |
| 8 | B → B | Chuyển yêu cầu còn chờ sang danh sách chờ | sync | a2 / opt · Đã đủ chỗ sau khi thêm | WAITLISTED cho PENDING còn lại | A02-5 | Q5, Q12 |
| 9 | B → W | Trả kết quả đã duyệt | return | a2 | Đã ghi audit, kết thúc giao dịch | 3–4 | Q5, Q6 |
| 10 | AD → W | Chọn từ chối và nhập lý do | sync | alt b · Yêu cầu đang mở | Kiểm tra lý do | A02-4 | Q8 |
| 11 | W → B | Từ chối theo mã yêu cầu | sync | alt b · Lý do hợp lệ | Khóa yêu cầu và kiểm tra trạng thái | A02-4 | Q5–Q9 |
| 12 | B → B | Ghi lý do, quyết định, thông báo và audit | sync | alt b · Yêu cầu vẫn mở | REJECTED, không cấp thành viên | A02-4 | Q5 |
| 13 | B → W | Trả kết quả đã từ chối | return | alt b | Kết thúc giao dịch | A02-4 | Q5, Q6 |
| 14 | W → B | Tải lại bảng và bộ đếm | sync | opt · Sau quyết định thành công | Nhóm các request đọc thuộc giao diện | 4 | Q8, Q9 |
| 15 | B → W | Trả số liệu mới | return | opt | Web cập nhật kết quả cho Admin | 4 | Q8, Q9 |

Khung alt 4–13 gồm a (4–9) và b (10–13). Trong a, alt 6–9 rẽ lỗi ở 6 hoặc thành công 7–9 với opt 8. Opt 14–15 dành cho quyết định thành công, gộp các lần đọc và không cam kết thứ tự hoàn thành. Nhánh lỗi duyệt ở 6 có tải lại bảng riêng. Mỗi POST có một activation Backend và giao dịch độc lập; số liệu trên Web được truy vấn sau phản hồi. Phiên xem kết quả của Học viên xảy ra lúc Mobile đọc lại, không vẽ tín hiệu cập nhật tức thì từ Web đến Mobile.

## UC03 · Học Khóa học theo tuần

[Đặc tả và sổ bằng chứng UC03](UC03-weekly-learning.md).

**Use Case.**

`HV` Học viên (actor, Ngoài NexLingo) · `UC03.01` Xem nội dung tuần học (usecase, NexLingo) · `UC03.02` Tham gia buổi học trực tiếp (usecase, NexLingo).

| Cạnh association | Điều kiện / ý nghĩa | Bằng chứng |
|---|---|---|
| HV — UC03.01 | Có quyền đọc. Học viên tự mở lộ trình. | B1,B2,M2,M4 |
| HV — UC03.02 | Buổi đủ điều kiện tham gia. Học viên chủ động yêu cầu vào phòng; ghi điểm danh thuộc xử lý của yêu cầu đó. | B4,B5,M3 |

**Sơ đồ tuần tự.**

| SD-ID | Tên sơ đồ | UC-ID | Kịch bản/bước | Mục tiêu |
|---|---|---|---|---|
| SD03.01 | Đọc kế hoạch tuần đã công bố | UC03.01 | 1–4, E03.01a | Giải thích quyền đọc và dữ liệu riêng của người học. |
| SD03.02 | Vào buổi học và ghi nhận điểm danh | UC03.02 | 1–4, A03.02a, E03.02b | Phân biệt kiểm tra quyền, ghi chuyên cần và thao tác mở phòng. |

Lifeline dùng cho từng sơ đồ theo thứ tự trái sang phải.

| Alias | Nhãn hiển thị | Kiểu | Thành phần thật |
|---|---|---|---|
| HV | Học viên | actor | Người dùng phiên STUDENT |
| M | Mobile | boundary | ClassroomDetailPage, ClassroomRepositoryImpl |
| B | Backend | control | StudentCourseWeekController hoặc StudentLiveSessionController cùng service tương ứng |

### SD03.01 · Đọc kế hoạch tuần đã công bố

| STT | Gửi → nhận | Message | Loại | Frame và guard | Kết quả | Bước UC | Bằng chứng |
|---|---|---|---|---|---|---|---|
| 1 | HV → M | Mở chi tiết khóa | sync | Chung · ID hợp lệ | Mở màn hình | 1 | M1 |
| 2 | M → B | Đọc khóa của tôi | sync | Chung · Phiên hiện tại | Kiểm tra requireActiveStudent | 1 | M1,B0,B1 |
| 3 | B → M | Trả chi tiết khóa | return | Chung · Đọc thành công | Bắt đầu tải nội dung | 1 | M1,M2,M4,B0 |
| 4 | M → B | Lấy tuần của khóa | sync | Chung · Đã có khóa | Bắt đầu truy vấn riêng | 2 | M1,B2 |
| 5 | B → B | Xét quyền đọc đang học/cựu học viên | sync | Chung · Theo trạng thái khóa | Quyết định quyền | 2 | B1,B2 |
| 6 | B → B | Lọc tuần, chiếu hoạt động cho người học | sync | alt 1 · Được đọc | Chỉ PUBLISHED, ẩn liên kết, trả hạn hiệu lực | 2 | B2,B3 |
| 7 | B → M | Trả danh sách tuần | return | alt 1 · Được đọc | Danh sách kể cả rỗng | 2 | B2,M2 |
| 8 | M → HV | Hiện lộ trình | return | alt 1 · Được đọc | Mở tuần và đọc hoạt động | 3–4 | M4 |
| 9 | B → M | Báo mất quyền đọc | return | alt 2 · Mất quyền tại lần tải tuần | Có lỗi nghiệp vụ | E03.01a | B1,M2 |
| 10 | M → HV | Hiện khóa không khả dụng | return | alt 2 · Lỗi thuộc nhóm mất quyền | Có thể thử lại | E03.01a | M4 |

Frame alt từ 6 đến 10 có hai nhánh 6–8 và 9–10. Backend hoạt động trong từng cặp yêu cầu/phản hồi 2–3 và 4–7/9. Lần kéo làm mới tạo một yêu cầu mới. Phiên này chỉ đọc dữ liệu.

### SD03.02 · Vào buổi học và ghi nhận điểm danh

| STT | Gửi → nhận | Message | Loại | Frame và guard | Kết quả | Bước UC | Bằng chứng |
|---|---|---|---|---|---|---|---|
| 1 | HV → M | Chọn vào học | sync | Chung · LIVE_NOW và nút khả dụng | Khóa nút đang gửi | 1–2 | M3 |
| 2 | M → B | Yêu cầu vào buổi học | sync | Chung · courseId, activityId | Bắt đầu giao dịch | 2 | M1,B4,B5 |
| 3 | B → B | Kiểm tra quyền, khóa hoạt động và đối chiếu lịch | sync | Chung · Sau kiểm tra khóa và thành viên | Xác định khả năng vào học | 2–3 | B5 |
| 4 | B → M | Từ chối vào ngoài giờ | return | alt ngoài giờ · Sớm hoặc muộn hơn cửa sổ | Không tạo điểm danh | E03.02b | B5 |
| 5 | M → HV | Báo lỗi | return | alt ngoài giờ · Backend từ chối | Kết thúc | E03.02b | M3 |
| 6 | B → B | Tìm điểm danh của người gọi | sync | alt đúng giờ · Trong cửa sổ | Đọc bản ghi hiện có | 3 | B5 |
| 7 | B → B | Ghi giờ vào, trạng thái và cộng phút | sync | opt lần đầu · Chưa có bản ghi | ON_TIME hoặc LATE | 3 | B5 |
| 8 | B → M | Trả liên kết cùng điểm danh | return | alt đúng giờ · Bản ghi mới hoặc cũ | Kết thúc giao dịch ở Backend | 4/A03.02a | B5 |
| 9 | M → M | Yêu cầu mở liên kết ngoài | sync | opt có liên kết · URI HTTP(S) có host | Bàn giao cho hệ điều hành | 4 | M3 |
| 10 | M → B | Đọc lại các tuần | sync | alt đúng giờ · Màn hình còn hoạt động | Cập nhật trạng thái người học | 4 | M3,B2 |
| 11 | B → M | Trả tuần và cờ đã tham gia | return | alt đúng giờ · Có quyền đọc | Hiện theo kết quả mới | 4 | B2,M3 |

Frame alt 4–11, hai nhánh 4–5 và 6–11. Hai opt tại 7 và 9 độc lập. Activation Backend 2–4/8 bao gồm giao dịch ghi, rồi 10–11 là một truy vấn mới. Có bằng chứng về yêu cầu mở URI, chưa có callback từ nhà cung cấp cuộc họp xác nhận Học viên thực sự vào phòng.

## UC04 · Quản lý nội dung Khóa học

[Đặc tả và sổ bằng chứng UC04](UC04-course-content-management.md).

**Use Case.**

`GV` Giáo viên (actor, Ngoài NexLingo) · `AD` Admin (actor, Ngoài NexLingo) · `UC04.01` Soạn kế hoạch tuần (usecase, NexLingo) · `UC04.02` Xuất bản tuần học (usecase, NexLingo) · `UC04.03` Sao chép tuần học (usecase, NexLingo) · `UC04.04` Quản lý học liệu khóa học (usecase, NexLingo) · `UC04.05` Xếp lịch học trực tiếp (usecase, NexLingo) · `UC04.06` Cập nhật điểm danh (usecase, NexLingo).

| Cạnh association | Điều kiện / ý nghĩa | Bằng chứng |
|---|---|---|
| GV — UC04.01 | Theo quyền lập kế hoạch, quyền chủ sở hữu khi sửa. Giáo viên phụ trách thực hiện mục tiêu này trên Web. | W1–W3,B1–B3 |
| AD — UC04.01 | Theo quyền lập kế hoạch, quyền chủ sở hữu khi sửa. Admin thực hiện mục tiêu này trên Web. | W1–W3,B1–B3 |
| GV — UC04.02 | Theo quyền lập kế hoạch. Giáo viên phụ trách thực hiện mục tiêu này trên Web. | W2,B4 |
| AD — UC04.02 | Theo quyền lập kế hoạch. Admin thực hiện mục tiêu này trên Web. | W2,B4 |
| GV — UC04.03 | Web hiển thị khi có quyền chỉnh tuần. Giáo viên phụ trách thực hiện mục tiêu này trên Web. | W4,B6 |
| AD — UC04.03 | Web hiển thị khi có quyền chỉnh tuần. Admin thực hiện mục tiêu này trên Web. | W4,B6 |
| GV — UC04.04 | Theo khóa và người tải tệp khi sửa. Giáo viên phụ trách thực hiện mục tiêu này trên Web. | W5,B7 |
| AD — UC04.04 | Theo khóa và người tải tệp khi sửa. Admin thực hiện mục tiêu này trên Web. | W5,B7 |
| GV — UC04.05 | Khóa PRO_MAX chưa ENDED. Giáo viên phụ trách thực hiện mục tiêu này trên Web. | W6,B8 |
| AD — UC04.05 | Khóa PRO_MAX chưa ENDED. Admin thực hiện mục tiêu này trên Web. | W6,B8 |
| GV — UC04.06 | Buổi trực tiếp thuộc khóa. Giáo viên phụ trách thực hiện mục tiêu này trên Web. | W7,B9 |
| AD — UC04.06 | Buổi trực tiếp thuộc khóa. Admin thực hiện mục tiêu này trên Web. | W7,B9 |

**Sơ đồ tuần tự.**

| SD-ID | Tên sơ đồ | UC-ID | Kịch bản/bước | Mục tiêu |
|---|---|---|---|---|
| SD04.01 | Xuất bản tuần học | UC04.02 | 1–4, A04.02a/b | Thể hiện giao dịch công bố và quy tắc sinh bài theo hoạt động. |
| SD04.02 | Điều chỉnh điểm danh | UC04.06 | 1–3, A04.06a | Phân biệt đọc danh sách với thay đổi một Học viên. |

Lifeline cho từng sơ đồ theo thứ tự từ trái sang phải. Mỗi sơ đồ minh họa một phiên của Giáo viên phụ trách. Admin có thể khởi phát phiên tương đương theo quyền ở mục A.

| Alias | Nhãn hiển thị | Kiểu | Thành phần thật |
|---|---|---|---|
| GV | Giáo viên | actor | Người dùng có vai trò TEACHER của khóa |
| W | Web | boundary | WeeklyPlanTab hoặc LiveAttendanceModal |
| B | Backend | control | CourseWeekController và CourseWeekPublishService, hoặc TeacherLiveSessionController và CourseLiveScheduleService |

### SD04.01 · Xuất bản tuần học

| STT | Gửi → nhận | Message | Loại | Frame và guard | Kết quả | Bước UC | Bằng chứng |
|---|---|---|---|---|---|---|---|
| 1 | GV → W | Chọn xuất bản tuần | sync | Chung · Có hoạt động, khóa chưa kết thúc | Web khóa nút trong lúc gửi | 1 | W2 |
| 2 | W → B | Xuất bản tuần | sync | Chung · courseId, weekId | Bắt đầu giao dịch | 1–2 | W2,B2,B4 |
| 3 | B → B | Kiểm tra quyền, khóa tuần và lấy hoạt động | sync | Chung · Đúng khóa, có quyền, tuần có hoạt động | Ghi nhận có phải lần đầu công bố | 2 | B1,B4 |
| 4 | B → B | Xác định loại, nội dung, ngày mở và hạn | sync | loop hoạt động có chấm · Loại khác MATERIAL và LIVE_SESSION | Dữ liệu cho bài tập | 2 | B4,B5 |
| 5 | B → B | Tạo bài, gắn vào hoạt động | sync | alt mới · Chưa có bài liên kết | Assignment mới | 2 | B4 |
| 6 | B → B | Đồng bộ bài đã có | sync | alt đã có · Có bài liên kết | Luôn cập nhật tiêu đề/mô tả, giới hạn cập nhật nội dung khi có bài nộp | 2/A04.02a | B4 |
| 7 | B → B | Lưu trạng thái và thời điểm công bố | sync | Chung · Duyệt hết hoạt động | PUBLISHED | 3 | B4 |
| 8 | B → B | Xếp thông báo cho Học viên đủ quyền | sync | opt lần đầu · Chưa từng xuất bản | Ghi yêu cầu vào outbox | 3 | B4 |
| 9 | B → W | Trả thông tin tuần | return | Chung · Giao dịch thành công | Xóa dữ liệu tiến độ cục bộ của tuần | 3–4 | B4,W2 |
| 10 | W → B | Tải lại kế hoạch | sync | Chung · Phản hồi thành công | Đọc danh sách chi tiết | 4 | W2 |
| 11 | B → W | Trả tuần và hoạt động | return | Chung · Có quyền đọc | Chọn đúng tuần vừa công bố | 4 | B2,W2 |
| 12 | W → GV | Hiện kết quả | return | Chung · Đã tải lại | Tuần đã công bố | 4 | W2 |

Loop 4–6 biểu diễn phần xử lý sau khi bỏ qua hai loại không sinh bài. Alt 5/6 nằm trong loop. Opt 8 chỉ lần đầu. Activation Backend 2–9 bao gồm giao dịch publishWeek; 10–11 là lượt đọc mới. Học viên đọc tuần ở phiên SD03.01. Việc ghi thông báo vào outbox không xác nhận thiết bị đã nhận.

### SD04.02 · Điều chỉnh điểm danh

| STT | Gửi → nhận | Message | Loại | Frame và guard | Kết quả | Bước UC | Bằng chứng |
|---|---|---|---|---|---|---|---|
| 1 | GV → W | Mở danh sách điểm danh | sync | Chung · Chọn buổi trực tiếp | Mở hộp thoại | 1 | W2,W7 |
| 2 | W → B | Đọc điểm danh của buổi | sync | Chung · courseId, activityId | Kiểm tra quyền và hoạt động | 1 | W7,B9 |
| 3 | B → B | Ghép ghi danh đang hoạt động và điểm danh | sync | Chung · Buổi thuộc khóa | Tính số có mặt, muộn, vắng; thiếu bản ghi hiện ABSENT | 1 | B9 |
| 4 | B → W | Trả danh sách và tổng hợp | return | Chung · Đã đọc | Web nạp danh sách | 1 | B9,W7 |
| 5 | W → GV | Hiện bảng điểm danh | return | Chung · Dữ liệu khả dụng | Có thể chọn từng Học viên | 1 | W7 |
| 6 | GV → W | Chọn Học viên, sửa trạng thái và lưu | sync | Chung · Chọn dòng | Web khóa thao tác đang lưu | 2 | W7 |
| 7 | W → B | Gửi trạng thái và ghi chú tùy chọn | sync | Chung · activityId, studentId | Kiểm tra lại quyền và quan hệ buổi–khóa | 2 | B9,W7 |
| 8 | B → B | Khởi tạo bản điểm danh | sync | opt chưa có · Chưa tìm thấy bản ghi cho cặp buổi và Học viên | Gán người dùng, giờ hiện tại, thời lượng | 2/A04.06a | B9 |
| 9 | B → B | Lưu trạng thái và ghi chú đã gửi | sync | Chung · Người dùng tồn tại | Lưu CourseLiveAttendance | 2 | B9 |
| 10 | B → W | Trả dòng Học viên | return | Chung · Giao dịch thành công | Web thay dòng và tính lại tổng hợp | 3 | B9,W7 |
| 11 | W → GV | Hiện kết quả chỉnh sửa | return | Chung · Lưu thành công | Đóng chế độ sửa dòng | 3 | W7 |

Opt 8 chỉ dùng khi thiếu bản ghi. Activation Backend 2–4 chỉ đọc. Activation 7–10 là giao dịch ghi độc lập; khoảng người dùng đọc hoặc sửa biểu mẫu không giữ giao dịch. Luồng tự ghi khi Học viên vào học nằm tại SD03.02.

## UC05 · Giao bài tập và chấm bài

[Đặc tả và sổ bằng chứng UC05](UC05-assignment-grading.md).

**Use Case.**

`GV` Giáo viên (actor, Ngoài NexLingo) · `HV` Học viên (actor, Ngoài NexLingo) · `UC05.01` Giao bài tập cho Khóa học (usecase, NexLingo) · `UC05.02` Nộp bài tập (usecase, NexLingo) · `UC05.03` Chấm bài nộp (usecase, NexLingo) · `UC05.04` Xin gia hạn nộp bài (usecase, NexLingo) · `UC05.05` Xử lý gia hạn cá nhân (usecase, NexLingo).

| Cạnh association | Điều kiện / ý nghĩa | Bằng chứng |
|---|---|---|
| GV — UC05.01 | Phụ trách Khóa học. Giao bài | E1, E4, W1 |
| HV — UC05.02 | Bài đã mở. Nộp kết quả cá nhân | E2, E7, M1 |
| GV — UC05.03 | Bài nộp thuộc Khóa học. Chấm và nhận xét | E1, E9, W4 |
| HV — UC05.04 | Trước hoặc đúng hạn gốc. Đề nghị thay đổi hạn cá nhân | E10, M5 |
| GV — UC05.05 | Khóa học phụ trách. Duyệt, từ chối hoặc cấp trực tiếp | E10, E12, W5 |

**Sơ đồ tuần tự.**

### SD05.01 · Giao bài tập từ vựng

| SD-ID | Tên sơ đồ | UC-ID | Kịch bản/bước | Mục tiêu |
| --- | --- | --- | --- | --- |
| SD05.01 | Giao bài tập từ vựng | UC05.01 | 1–3, X1 | Xác định thời điểm chốt từ và tạo bài. |

| Alias | Nhãn hiển thị | Kiểu | Thành phần thật trong source |
| --- | --- | --- | --- |
| GV | Giáo viên | actor | Tài khoản TEACHER phụ trách Khóa học |
| W | Web | boundary | Biểu mẫu và trang nghiệp vụ nêu trong bảng message |
| B | Backend | control | Controller, dịch vụ và kho dữ liệu của lần gọi |

| STT | Gửi → nhận | Message | Loại | Frame và guard | Kết quả | Bước UC | Bằng chứng |
|---|---|---|---|---|---|---|---|
| 1 | GV → W | Chọn tạo bài từ vựng | sync | Khóa học đã chọn | Mở biểu mẫu | 1 | W1, W2 |
| 2 | GV → W | Chọn chủ đề, đặt tiêu đề và lưu | sync | Có đích nội dung | Dữ liệu hợp lệ tại Web | 2 | W1 |
| 3 | W → B | POST T/assignments | sync | TEACHER | Nhận AssignmentRequest | 2 | W3, E1 |
| 4 | B → B | Kiểm tra Khóa học, đích và danh sách từ | sync | Giáo viên phụ trách | Có danh sách từ chơi được hoặc lỗi | 2 | E3–E6 |
| 5 | B → B | Ghi bài và xếp thông báo | sync | alt thành công · Từ hợp lệ | Assignment, outbox theo Học viên đủ điều kiện | 3 | E4 |
| 6 | B → W | Trả bài vừa tạo | return | alt thành công · Đã lưu | Có ID bài | 3 | E1, E4 |
| 7 | W → GV | Cập nhật danh sách | return | alt thành công · onSaved | Thấy bài mới khi danh sách được đọc lại | 3 | W2 |
| 8 | B → W | Trả lỗi nội dung | return | alt lỗi · Chủ đề không chơi được | TOPIC_NOT_PLAYABLE | X1 | E6 |
| 9 | W → GV | Hiển thị lỗi lưu | return | alt lỗi · Lời gọi bị từ chối | Kết thúc lần lưu | X1 | W1 |

Activation của Backend từ 3 đến 6 hoặc 8. Khung alt 5–9. Ghi bài và outbox nằm trong cùng phương thức @Transactional. Không kéo activation sang lần Học viên đọc bài.

### SD05.02 · Nộp danh sách từ đã hoàn thành

| SD-ID | Tên sơ đồ | UC-ID | Kịch bản/bước | Mục tiêu |
| --- | --- | --- | --- | --- |
| SD05.02 | Nộp danh sách từ đã hoàn thành | UC05.02 | 1–3, X1 | Phân biệt kết quả lượt chơi, ảnh chụp bài nộp và điểm chấm. |

| Alias | Nhãn hiển thị | Kiểu | Thành phần thật trong source |
| --- | --- | --- | --- |
| HV | Học viên | actor | Tài khoản STUDENT được phép vào Khóa học |
| M | Mobile | boundary | RoundWordsPage và RoundWordsCubit |
| B | Backend | control | StudentAssignmentController và dịch vụ xử lý bài |

| STT | Gửi → nhận | Message | Loại | Frame và guard | Kết quả | Bước UC | Bằng chứng |
|---|---|---|---|---|---|---|---|
| 1 | HV → M | Mở bài từ vựng | sync | Biết Khóa học và bài | Đọc tiến độ | 1 | M1, M2 |
| 2 | M → B | GET S/A/vocabulary-progress | sync | Được xem bài | Kiểm tra quyền, thời điểm mở | 1 | M2, E2, E6 |
| 3 | B → M | Trả tiến độ và canSubmit | return | Truy cập hợp lệ | Mobile quyết định bật nút | 1 | M1, E6 |
| 4 | HV → M | Chọn nộp bài | sync | Đủ điều kiện trên màn hình | Khóa thao tác gửi lặp | 2 | M1 |
| 5 | M → B | POST S/A/submit với đối tượng rỗng | sync | Bài VOCABULARY | Backend khóa bài, kiểm tra quyền và bài cũ | 2 | E2, E7, M3 |
| 6 | B → B | Đối chiếu lượt hoàn thành sau lúc chốt nội dung | sync | Bài mở, chưa GRADED | Tập từ thiếu hoặc ảnh chụp | 2 | E6, E7 |
| 7 | B → B | Tính hạn, ghi ảnh chụp, cờ trễ và trạng thái | sync | alt đủ từ · Mọi từ có lượt | SUBMITTED hoặc LATE, xếp thông báo cho Giáo viên | 3 | E6–E8 |
| 8 | B → M | Trả bài nộp | return | alt đủ từ · Đã lưu | Mobile cập nhật kết quả gửi | 3 | M1, M3, E7 |
| 9 | B → M | Trả lỗi kèm các từ còn thiếu | return | alt thiếu từ · Dữ liệu làm bài chưa đủ khi Backend kiểm lại | VOCABULARY_ASSIGNMENT_INCOMPLETE | X1 | E6 |
| 10 | M → M | Đọc lại tiến độ qua kho dữ liệu, đánh dấu từ thiếu | sync | alt thiếu từ · Lỗi có danh sách từ | Hiển thị tiến độ sau lỗi | X1 | M1 |

Backend hoạt động ở 2–3 và 5–8 hoặc 5–9, ghi bài nộp trong giao dịch submitAssignment. Khung alt 7–10. Các lượt mini-game đã hoàn thành trước lần nộp được tóm bằng tiền điều kiện.

### SD05.03 · Chấm và trả kết quả bài nộp

| SD-ID | Tên sơ đồ | UC-ID | Kịch bản/bước | Mục tiêu |
| --- | --- | --- | --- | --- |
| SD05.03 | Chấm và trả kết quả bài nộp | UC05.03 | 1–3, A2 | Ghi và trả kết quả chấm trên Web. |

| Alias | Nhãn hiển thị | Kiểu | Thành phần thật trong source |
| --- | --- | --- | --- |
| GV | Giáo viên | actor | Tài khoản TEACHER phụ trách Khóa học |
| W | Web | boundary | Biểu mẫu và trang nghiệp vụ nêu trong bảng message |
| B | Backend | control | Controller, dịch vụ và kho dữ liệu của lần gọi |

| STT | Gửi → nhận | Message | Loại | Frame và guard | Kết quả | Bước UC | Bằng chứng |
|---|---|---|---|---|---|---|---|
| 1 | GV → W | Mở bài nộp để chấm | sync | Có bài trong danh sách | Mở cửa sổ chấm | 1 | W4 |
| 2 | W → B | GET T/A/submissions/{submissionId} | sync | Giáo viên phụ trách | Tải bài nộp gắn đúng Khóa học | 1 | W3, E1, E9 |
| 3 | B → W | Trả kết quả làm bài và đánh giá hiện có | return | Phạm vi hợp lệ | Điền sẵn biểu mẫu | 1 | W4, E9 |
| 4 | GV → W | Nhập điểm và nhận xét, lưu | sync | Điểm hợp lệ | Đóng gói dữ liệu chấm | 2 | W4 |
| 5 | W → B | PUT T/A/submissions/{submissionId}/grade | sync | Đúng người dạy | Khóa bài, đối chiếu yêu cầu | 2 | W3, E1, E9 |
| 6 | B → B | Ghi GRADED, tăng revision, xếp thông báo | sync | alt thay đổi · Lần chấm mới hoặc đã sửa | Cập nhật điểm và thời gian | 2 | E9 |
| 7 | B → B | Giữ kết quả chấm trước | sync | alt giống cũ · Bài đã GRADED và giá trị giống | Không thêm sự kiện | A2 | E9 |
| 8 | B → W | Trả bài đã chấm | return | Một trong hai nhánh hoàn tất | Dữ liệu hiện hành | 3 | E9 |
| 9 | W → GV | Cập nhật trang chấm | return | onGraded | Đóng biểu mẫu và làm mới số liệu | 3 | W4 |

Backend hoạt động ở 2–3, 5–8. Khung alt 6–7. Câu trả lời 8 kết thúc lời gọi chấm trong một giao dịch. Học viên xem kết quả qua một GET riêng trong UC05.03 bước 3.

### SD05.04 · Quyết định yêu cầu gia hạn

| SD-ID | Tên sơ đồ | UC-ID | Kịch bản/bước | Mục tiêu |
| --- | --- | --- | --- | --- |
| SD05.04 | Quyết định yêu cầu gia hạn | UC05.05 | 1–3, A1 | Làm rõ quyền dùng hạn mới và vòng đời một yêu cầu. |

| Alias | Nhãn hiển thị | Kiểu | Thành phần thật trong source |
| --- | --- | --- | --- |
| GV | Giáo viên | actor | Tài khoản TEACHER phụ trách Khóa học |
| W | Web | boundary | Biểu mẫu và trang nghiệp vụ nêu trong bảng message |
| B | Backend | control | Controller, dịch vụ và kho dữ liệu của lần gọi |

| STT | Gửi → nhận | Message | Loại | Frame và guard | Kết quả | Bước UC | Bằng chứng |
|---|---|---|---|---|---|---|---|
| 1 | GV → W | Mở hàng đợi gia hạn | sync | Phụ trách Khóa học | Lọc REQUESTED | 1 | W5 |
| 2 | W → B | GET T/extensions | sync | Có courseId, bài lọc tùy chọn | Đọc trang đề nghị | 1 | E10, E12, W5 |
| 3 | B → W | Trả danh sách đang chờ | return | Đúng quyền | Hiển thị người xin và hạn đề nghị | 1 | E10, W5 |
| 4 | GV → W | Chọn quyết định cho một đề nghị | sync | Có đề nghị | Lấy extensionId | 2 | W5 |
| 5 | W → B | POST T/extensions/{extensionId}/approve | sync | alt duyệt · Giáo viên đồng ý | Khóa bản ghi và kiểm tra REQUESTED | 2 | E10, E12, W3 |
| 6 | B → W | Lưu và trả APPROVED | return | alt duyệt · Bản ghi thuộc Khóa học | Xếp thông báo, hạn riêng sẽ được dùng | 2 | E8, E10 |
| 7 | W → B | POST T/extensions/{extensionId}/reject | sync | alt từ chối · Giáo viên từ chối | Có thể gửi note | A1 | E10, E12, W3 |
| 8 | B → W | Lưu và trả REJECTED | return | alt từ chối · Bản ghi thuộc Khóa học và REQUESTED | Xếp thông báo, vẫn dùng hạn gốc | A1 | E8, E10 |
| 9 | W → GV | Bỏ dòng đã xử lý và làm mới danh sách | return | Quyết định thành công | Kết thúc phiên xử lý | 3 | W5 |

Khung alt 5–8. Backend hoạt động ở 2–3, rồi 5–6 hoặc 7–8. Mỗi quyết định là giao dịch độc lập. Không giả định thiết bị Học viên nhận ngay hoặc kéo dài activation từ lúc xin gia hạn.

## UC06 · Theo dõi Học viên và nhận xét

[Đặc tả và sổ bằng chứng UC06](UC06-student-monitoring-feedback.md).

**Use Case.**

`GV` Giáo viên (actor, Ngoài NexLingo) · `AD` Admin (actor, Ngoài NexLingo) · `HV` Học viên (actor, Ngoài NexLingo) · `AI` Gemini (actor, Ngoài NexLingo) · `UC06.01` Theo dõi kết quả và tiến độ học viên (usecase, NexLingo) · `UC06.02` Soạn nháp nhận xét định kỳ (usecase, NexLingo) · `UC06.03` Chỉnh sửa và công bố nhận xét (usecase, NexLingo) · `UC06.04` Xem nhận xét đã công bố (usecase, NexLingo).

| Cạnh association | Điều kiện / ý nghĩa | Bằng chứng |
|---|---|---|
| GV — UC06.01 | Khóa phụ trách. Xem tổng quan, hồ sơ | B1, B6, W1 |
| AD — UC06.01 | Nhánh hồ sơ cá nhân. Admin mở hồ sơ riêng | B6, W2 |
| GV — UC06.02 | Khóa PRO_MAX. Yêu cầu tạo nháp | B8, W3 |
| AI — UC06.02 | Backend gọi nhà cung cấp. Trả dữ liệu sinh nháp | B10–B11 |
| GV — UC06.03 | Nhận xét chưa công bố. Sửa, công bố | B12, W3 |
| HV — UC06.04 | Đúng Học viên. Đọc nhận xét | B13, M1 |

**Sơ đồ tuần tự.**

### SD06.01 · Đọc chỉ báo và hồ sơ học viên

| SD-ID | Tên sơ đồ | UC-ID | Kịch bản/bước | Mục tiêu |
| --- | --- | --- | --- | --- |
| SD06.01 | Đọc chỉ báo và hồ sơ học viên | UC06.01 | 1–3 | Theo chân một Học viên được gắn tín hiệu rủi ro tới hồ sơ cá nhân. |

| Alias | Nhãn hiển thị | Kiểu | Thành phần thật trong source |
| --- | --- | --- | --- |
| GV | Giáo viên | actor | Tài khoản TEACHER |
| W | Web | boundary | Trang và biểu mẫu dẫn trong bảng message |
| B | Backend | control | Controller và dịch vụ cùng kho dữ liệu |

| STT | Gửi → nhận | Message | Loại | Frame và guard | Kết quả | Bước UC | Bằng chứng |
|---|---|---|---|---|---|---|---|
| 1 | GV → W | Mở hoặc lọc tổng quan | sync | Đăng nhập Giáo viên | Khởi chạy truy vấn | 1 | W1 |
| 2 | W → B | GET D/overview | sync | courseId tùy chọn | Chọn tập Khóa học do người gọi phụ trách | 1 | B1, B5, W1 |
| 3 | B → B | Tổng hợp tín hiệu và gộp theo người học | sync | Có thành viên đang học | Danh sách cần chú ý | 2 | B1, B2 |
| 4 | B → W | Trả overview, gồm atRisk | return | Đọc thành công | Nạp danh sách | 2 | B5, W1 |
| 5 | W → GV | Hiển thị Học viên và lý do | return | Có kết quả | Cho mở hồ sơ | 2 | W1 |
| 6 | GV → W | Chọn một Học viên | sync | opt mở hồ sơ · Có dòng học viên | Chuyển sang trang hồ sơ | 3 | W1, W2 |
| 7 | W → B | GET /api/v1/teacher/students/{studentId}/progress | sync | opt mở hồ sơ · Đăng nhập | Kiểm tra quan hệ rồi đọc hồ sơ | 3 | B6, W2 |
| 8 | B → W | Trả số liệu cá nhân | return | opt mở hồ sơ · Được phép | Có lịch sử và trường tùy theo placement | 3 | B6 |
| 9 | W → GV | Hiển thị hồ sơ | return | opt mở hồ sơ · Có dữ liệu | Kết thúc lượt đọc | 3 | W2 |

Backend hoạt động 2–4 và 7–8. Khung opt 6–9. Đây là nhánh overview trả atRisk; truy vấn lỗi từ vựng, âm vị và phân bố điểm độc lập, được truy vết tại UC06.01. Không đặt chúng vào trình tự bắt buộc của lần mở hồ sơ.

### SD06.02 · Tạo nháp cho một học viên

| SD-ID | Tên sơ đồ | UC-ID | Kịch bản/bước | Mục tiêu |
| --- | --- | --- | --- | --- |
| SD06.02 | Tạo nháp cho một học viên | UC06.02 | 1–3, A2 | Xác định dữ liệu được tạo tự động và trạng thái trước khi Giáo viên duyệt. |

| Alias | Nhãn hiển thị | Kiểu | Thành phần thật trong source |
| --- | --- | --- | --- |
| GV | Giáo viên | actor | Tài khoản TEACHER |
| W | Web | boundary | Trang và biểu mẫu dẫn trong bảng message |
| B | Backend | control | Controller và dịch vụ cùng kho dữ liệu |
| AI | Gemini | participant | AiTextService.generateFinalFeedback |

| STT | Gửi → nhận | Message | Loại | Frame và guard | Kết quả | Bước UC | Bằng chứng |
|---|---|---|---|---|---|---|---|
| 1 | GV → W | Yêu cầu nháp cho Học viên đã chọn | sync | Đúng kỳ | Chuẩn bị studentIds | 1 | W3 |
| 2 | W → B | POST R/ai-drafts | sync | periodType, periodIndex, studentIds | Kiểm tra quyền, PRO_MAX và bản ghi | 1 | B8, B14, W3 |
| 3 | B → B | Tập hợp snapshot nếu thiếu | sync | opt · Chưa có snapshot | Dữ liệu theo kỳ | 2 | B9, B10 |
| 4 | B → AI | Gửi prompt tạo nhận xét | sync | Bản ghi chưa PUBLISHED | Yêu cầu sinh JSON | 2 | B10, B11 |
| 5 | AI → B | Trả nội dung có rating và nhận xét | return | alt hợp lệ · JSON dùng được | Backend chuẩn hóa thang điểm | 2 | B10, B11 |
| 6 | AI → B | Trả lỗi hoặc nội dung không dùng được | return | alt dự phòng · Kết quả cuối không khả dụng | Backend chuyển sang mẫu xác định | A2 | B10, B11 |
| 7 | B → B | Lưu nhận xét và aiDraft=true | sync | Có nội dung từ một nhánh | DRAFT | 3 | B8, B10 |
| 8 | B → W | Trả danh sách bản ghi | return | Đã lưu | Web thay dòng tương ứng | 3 | B8, W3 |
| 9 | W → GV | Hiển thị nháp để kiểm duyệt | return | Đủ dữ liệu | Kết thúc trước thao tác công bố | 3 | W3 |

Backend hoạt động 2–8, Gemini 4–5 hoặc 4–6. Khung opt ở 3, alt 5–6. Message 4–6 tóm lược một yêu cầu logic. HTTP 429, 5xx hoặc lỗi kết nối có thể thử lại đến tổng cộng ba lần; khi không đọc được nội dung, Backend tạo mẫu. Lỗi kết nối có thể xảy ra ngay tại caller, không cần vẽ một phản hồi từ nhà cung cấp. Việc cập nhật DRAFT nằm trong giao dịch tạo nháp.

### SD06.03 · Lưu sửa và công bố nhận xét

| SD-ID | Tên sơ đồ | UC-ID | Kịch bản/bước | Mục tiêu |
| --- | --- | --- | --- | --- |
| SD06.03 | Lưu sửa và công bố nhận xét | UC06.03 | 1–3, X1 | Làm rõ hai giao dịch khi công bố từ biểu mẫu chỉnh sửa. |

| Alias | Nhãn hiển thị | Kiểu | Thành phần thật trong source |
| --- | --- | --- | --- |
| GV | Giáo viên | actor | Tài khoản TEACHER |
| W | Web | boundary | Trang và biểu mẫu dẫn trong bảng message |
| B | Backend | control | Controller và dịch vụ cùng kho dữ liệu |

| STT | Gửi → nhận | Message | Loại | Frame và guard | Kết quả | Bước UC | Bằng chứng |
|---|---|---|---|---|---|---|---|
| 1 | GV → W | Sửa bản ghi và chọn công bố | sync | Chưa PUBLISHED | Web kiểm tra nhận xét | 1 | W3 |
| 2 | W → B | PUT R/{reviewId} | sync | Có thay đổi từ form | Xác minh phạm vi, lưu trường và reviewer | 2 | B12, B14, W3 |
| 3 | B → W | Trả DRAFT | return | Lưu thành công | Web tiếp tục công bố | 2 | B12, W3 |
| 4 | W → B | POST R/{reviewId}/publish | sync | Sau khi PUT thành công | Kiểm tra rating, comment, trạng thái | 3 | B12, B14 |
| 5 | B → B | Lưu PUBLISHED và xếp TEACHER_COMMENT | sync | alt thành công · Điểm 1–5, có nhận xét | Ghi publishedAt và reviewer | 3 | B12 |
| 6 | B → W | Trả bản đã công bố | return | alt thành công · Đã lưu | Web thay bản ghi | 3 | B12, W3 |
| 7 | W → GV | Hiển thị đã công bố | return | alt thành công · Kết quả hợp lệ | Kết thúc phiên | 3 | W3 |
| 8 | B → W | Trả lỗi kiểm tra | return | alt lỗi · Điểm sai hoặc lời nhận xét rỗng | DRAFT từ lần PUT vẫn còn | X1 | B12 |
| 9 | W → GV | Hiển thị lỗi công bố | return | alt lỗi · POST thất bại | Cho kiểm tra lại | X1 | W3 |

Backend hoạt động 2–3 rồi 4–6 hoặc 4–8. Khung alt 5–9. PUT và POST là hai giao dịch tách biệt. Khi công bố trực tiếp từ thẻ đã lưu (A2), bắt đầu ở lời gọi POST mà không tạo PUT lần nữa.

### SD06.04 · Đọc nhận xét cá nhân

| SD-ID | Tên sơ đồ | UC-ID | Kịch bản/bước | Mục tiêu |
| --- | --- | --- | --- | --- |
| SD06.04 | Đọc nhận xét cá nhân | UC06.04 | 1–3, A1 | Làm rõ quyền xem của Học viên và bộ lọc công bố. |

| Alias | Nhãn hiển thị | Kiểu | Thành phần thật trong source |
| --- | --- | --- | --- |
| HV | Học viên | actor | Tài khoản STUDENT |
| M | Mobile | boundary | ClassroomDetailPage |
| B | Backend | control | StudentCourseReviewController, CourseReviewService |

| STT | Gửi → nhận | Message | Loại | Frame và guard | Kết quả | Bước UC | Bằng chứng |
|---|---|---|---|---|---|---|---|
| 1 | HV → M | Mở tab Nhận xét trong chi tiết Khóa học | sync | Vào được màn hình | Khởi chạy đọc khi cần | 1 | M1 |
| 2 | M → B | GET /api/v1/student/courses/{courseId}/reviews | sync | Phiên STUDENT | Dùng ID người gọi từ phiên | 1 | B13, M2 |
| 3 | B → B | Kiểm tra quyền và lọc PUBLISHED | sync | Thuộc Khóa học | Sắp xếp theo publishedAt giảm dần | 2 | B13 |
| 4 | B → M | Trả danh sách đã lọc | return | Đủ quyền | Danh sách có thể rỗng | 2 | B13, M2 |
| 5 | M → HV | Hiển thị kỳ và nhận xét đã công bố | return | alt có dữ liệu · Danh sách có mục | Đọc đánh giá của chính mình | 3 | M1 |
| 6 | M → HV | Hiển thị trạng thái trống | return | alt rỗng · Chưa có bản PUBLISHED | Kết thúc lượt đọc | A1 | M1 |

Backend hoạt động ở 2–4. Khung alt 5–6. Đây là phiên đọc sau công bố, không nối lời gọi trực tiếp từ Web hay giữ activation của Giáo viên.

## UC07 · Nhắn tin với Học viên (tùy chọn)

[Đặc tả và sổ bằng chứng UC07](UC07-course-messaging-optional.md).

**Use Case.**

`HV` Học viên (actor, Ngoài NexLingo) · `GV` Giáo viên (actor, Ngoài NexLingo) · `UC07.01` Trao đổi tin nhắn với Giáo viên hoặc Học viên (usecase, NexLingo).

| Cạnh association | Điều kiện / ý nghĩa | Bằng chứng |
|---|---|---|
| HV — UC07.01 | Theo quyền đọc/gửi. Học viên dùng Mobile để mở và trao đổi tin. | M1–M4, B2 |
| GV — UC07.01 | Theo quyền đọc/gửi. Giáo viên dùng Web để đọc và trả lời. | W1–W3, B2 |

**Sơ đồ tuần tự.**

| SD-ID | Tên sơ đồ | UC-ID | Kịch bản/bước | Mục tiêu |
|---|---|---|---|---|
| SD07.01 | Gửi tin và nhận trên hội thoại đang mở | UC07.01 | 3–6, A07-2 | Theo tin văn bản từ Mobile đến Web, tách xác nhận lưu và xác nhận đọc. |

| Alias | Nhãn hiển thị | Kiểu | Thành phần thật |
|---|---|---|---|
| HV | Học viên | actor | Người gửi trên Mobile |
| M | Mobile | boundary | ChatDetailPage, ChatDetailCubit |
| B | Backend | control | ChatController, ChatService, ChatEventListener và bộ phân phối WebSocket |
| W | Web | boundary | ChatPage, RealtimeClient |
| GV | Giáo viên | actor | Người nhận đang xem đoạn mới nhất |

| STT | Gửi → nhận | Message | Loại | Frame và guard | Kết quả | Bước UC | Bằng chứng |
|---|---|---|---|---|---|---|---|
| 1 | HV → M | Gửi văn bản | sync | Hội thoại hiện có, được gửi | Tin đang gửi | 3 | M3 |
| 2 | M → B | Gửi nội dung và ID tin client | sync | — | POST tin nhắn | 3 | M2, B4 |
| 3 | B → B | Tra tin của người gửi theo ID client | sync | — | Xác định nhánh | 4 | B5 |
| 4 | B → M | Trả tin đã lưu | return | alt A · ID đã có | Ghép với tin chờ, kết thúc nhánh A | 5, A07-2 | B5, M3 |
| 5 | B → B | Xét nội dung, thành viên, quyền gửi và tần suất | sync | else B · ID mới, các điều kiện hợp lệ | Cho ghi | 4 | B5 |
| 6 | B → B | Lưu tin, cập nhật tin cuối và con trỏ, commit | sync | B | Tin có ID máy chủ | 4 | B5, B6 |
| 7 | B → W | Phát chat.message sau commit | async | B · Phiên nhận đang kết nối | Sự kiện đi tới Web | 5–6 | B6, B8, W3 |
| 8 | B → M | Trả tin đã xác nhận | return | B | Hợp nhất với tin chờ | 5 | B4, M3 |
| 9 | W → GV | Hiển thị tin đã ghép vào hội thoại | async | B · Đang ở cuối hội thoại | Tin hiện trên Web | 6 | W3 |
| 10 | W → B | Đánh dấu đã xem tới ID mới nhất | sync | B · Đang hiển thị tin mới của đối phương | Xét con trỏ | 6 | W2, B7 |
| 11 | B → W | Xác nhận yêu cầu đánh dấu đã xem | return | B | Con trỏ tăng nếu cần | 6 | B4, B7 |

Frame alt từ 4 đến 11. Bắt đầu activation của Backend tại 2, kết thúc tại 4 hoặc 8. Activation thứ hai từ 10 đến 11. Message 7 ký hiệu quá trình phân phối bất đồng bộ. Tác vụ phát được kích hoạt sau commit, còn thứ tự hai thiết bị thực sự nhận dữ liệu ở 7 và 8 phụ thuộc vận chuyển. Tiền cảnh Web đã mở socket bằng vé trước sơ đồ. Với phiên Mobile khác của cùng người gửi, listener cũng phát sự kiện sau commit. Không nối activation giữa lúc mở danh bạ và lúc hai người trao đổi.
