# Rà soát và khoảng trống bằng chứng

## Kết quả đối chiếu

Cả **7 nhóm** đều có ít nhất một luồng truy được đến mã thực thi. Bộ đặc tả chọn **21 UC con**, **16 sơ đồ tuần tự** và **8 sơ đồ Use Case** (1 tổng quan, 6 phân rã chính, 1 phụ lục nhắn tin). Đây là số kịch bản có căn cứ tĩnh để vẽ. Phần iOS của UC01 được khảo sát riêng và không đóng góp vào các số đếm này.

| Nhóm | UC con trong mục A–C | SD trong mục D | Mobile | Backend | Web |
|---|---|---|---|---|---|
| UC01 | UC01.01 | SD01.01 | PARTIAL | PARTIAL | N/A mua, CONFIRMED quản trị liên quan |
| UC02 | UC02.01–02 | SD02.01–02 | CONFIRMED | CONFIRMED | CONFIRMED |
| UC03 | UC03.01–02 | SD03.01–02 | PARTIAL | CONFIRMED | N/A phiên Học viên |
| UC04 | UC04.01–06 | SD04.01–02 | N/A quản lý | CONFIRMED | PARTIAL |
| UC05 | UC05.01–05 | SD05.01–04 | CONFIRMED | CONFIRMED | CONFIRMED |
| UC06 | UC06.01–04 | SD06.01–04 | PARTIAL | CONFIRMED | CONFIRMED cho các thao tác đúng vai trò |
| UC07 (tùy chọn) | UC07.01 | SD07.01 | CONFIRMED | CONFIRMED | CONFIRMED |

Mỗi mã dạng UC04.01–06 chỉ danh sách UC04.01 đến UC04.06. Danh mục tên đầy đủ, actor và liên kết mã nguồn nằm trong [tổng quan Use Case](01-use-case-overview.md) và [ma trận bằng chứng](00-scope-and-evidence.md).

## Bàn giao dữ liệu qua các phiên

| Điểm nối | Bên khởi phát và trạng thái đã xác minh | Bên đọc tiếp theo và giới hạn |
|---|---|---|
| Gói → quyền vào học | Android gửi productId và purchaseToken. Backend tra dữ liệu cửa hàng, áp trạng thái thuê bao và tính quyền. BASIC là giá trị mặc định. | Mobile đọc lại mức gói. Vào Khóa học còn phụ thuộc trạng thái ghi danh/quyền của tài nguyên. Không nối mũi tên từ mua thành công sang tự động ghi danh. [UC01, BR01-1 đến BR01-6](UC01-subscription-payment.md), [UC02, mục B](UC02-course-enrollment.md). |
| Yêu cầu → quyết định → quyền vào Khóa học | Học viên tạo PENDING. Admin xét trong phiên Web riêng. Duyệt thành công ghi APPROVED và thành viên ACTIVE. Từ chối ghi REJECTED. Khi duyệt chỗ cuối, các yêu cầu PENDING khác của khóa được đưa vào WAITLISTED. | Web tải lại danh sách và bộ đếm. Mobile thấy kết quả khi đọc lại yêu cầu hoặc Khóa học. Gửi một yêu cầu mới tới khóa đã đầy bị chặn từ đầu. [UC02, Q1–Q15](UC02-course-enrollment.md). |
| Tuần đã soạn → công bố → học | Web gọi lệnh publish. Backend kiểm tra quyền, xử lý các hoạt động theo loại, liên kết/tạo bài tập theo điều kiện, công bố tuần. | Mobile đọc API tuần ở lần tải hoặc làm mới. Endpoint đọc tuần lọc PUBLISHED. Điểm danh tự ghi ở lệnh vào buổi hợp lệ. Phút cộng khi vào lần đầu lấy theo lịch. [UC04, mục D/E](UC04-course-content-management.md), [UC03, B0–B5/M1–M4](UC03-weekly-learning.md). |
| Bài tập → bài nộp → điểm | Giáo viên giao bài. Với dạng từ vựng, Backend kiểm dữ liệu đã hoàn thành trước khi ghi bài nộp. Giáo viên ghi điểm/nhận xét và trạng thái GRADED trong lệnh chấm. | Web cập nhật sau thao tác chấm. Học viên xem kết quả từ truy vấn bài nộp của mình. Mã nguồn không có một bước công bố điểm riêng trong luồng này. [UC05, UC05.01–03 và SD05.01–03](UC05-assignment-grading.md). |
| Đề nghị gia hạn → hạn cá nhân | Học viên xin trước hoặc đúng hạn gốc. Giáo viên có thể duyệt, từ chối hoặc cấp hạn trực tiếp theo luồng riêng. | Hạn hiệu lực thay đổi theo quyết định được duyệt cho Học viên tương ứng. Giới hạn mặc định của Backend tính từ hạn gốc, khác khoảng chọn ngày của Mobile. [UC05, UC05.04–05](UC05-assignment-grading.md). |
| Số liệu học → nháp → nhận xét công bố | Giáo viên yêu cầu sinh nháp. Backend tổng hợp dữ liệu theo kỳ, gọi Gemini nếu khả dụng hoặc tạo nội dung bằng mẫu dự phòng. Giáo viên lưu sửa và chủ động công bố. | Endpoint cá nhân lọc PUBLISHED, courseId và người đang đăng nhập. Mở khóa trên Mobile còn phụ thuộc guard ở màn hình chi tiết. [UC06, mục B/D/E](UC06-student-monitoring-feedback.md), [UC03, B0/B1/B6](UC03-weekly-learning.md). |
| Tin → người nhận | Backend ghi tin/con trỏ trong giao dịch. Listener sau commit phân phối chat.message qua Redis và WebSocket. | Web nhận sự kiện khi trực tuyến, đồng thời đọc bù theo chu kỳ. Đã lưu tin và đã đọc có dấu vết khác nhau. [UC07, B5–B8/W3](UC07-course-messaging-optional.md). |

## Phần chưa đủ bằng chứng để đưa vào đồ án như chức năng hoàn chỉnh

| Nhóm | Kết luận và tác động khi vẽ |
|---|---|
| UC01 | **NOT_FOUND** cho đường mua Apple In-App Purchase. Dependency StoreKit gián tiếp và giá trị enum APPLE chưa thể hiện adapter iOS được gắn, dữ liệu giao dịch được gửi lên, lệnh xác minh Apple hoặc hoàn tất giao dịch. **UNVERIFIED** đối với việc bật cấu hình thực tế, giao dịch trên thiết bị và việc cửa hàng gửi thông báo thật cho Android. [UC01, P1/P2/P12–P15](UC01-subscription-payment.md). |
| UC02 | Lọc CEFR của danh sách available và phán quyết khi gửi/duyệt thuộc những đường khác nhau. Cũng cần phân biệt Admin thêm người học trực tiếp với việc ra quyết định trên một yêu cầu. Không có bằng chứng về cập nhật tức thì từ Web sang Mobile sau mọi quyết định. [UC02, Q2–Q6/Q10/Q14](UC02-course-enrollment.md). |
| UC03 | Backend cho phép cựu học viên có ghi danh ACTIVE đọc một số tài nguyên khóa ENDED. Mobile tải chi tiết khóa với requireActiveStudent trước khi mở tab. Thành công cho người đã hết gói tại lối vào này chưa được chứng minh. Chỉ xác nhận Mobile mở URI phòng họp và Backend ghi nhận lệnh vào, không có phép đo thời gian có mặt thực. [UC03, B0/B1/B5/M3/M4](UC03-weekly-learning.md). |
| UC04 | Web hiện chỉ chọn đích sao chép trong cùng khóa. Có API và biểu mẫu đề cương cũ, nhưng mục Lộ trình thực tế nạp WeeklyPlanTab. Danh sách điểm danh chỉ liệt kê ghi danh ACTIVE; lệnh cập nhật và truy vấn danh sách không có cùng tập kiểm tra. [UC04, W1–W7/B6/B9/B11](UC04-course-content-management.md). |
| UC05 | Mobile cho chọn hạn đề nghị xa hơn giới hạn mặc định Backend chấp nhận. Ngày gửi ở dạng UTC ISO trong Mobile và bên nhận dùng LocalDateTime; kết quả múi giờ giữa các môi trường còn UNVERIFIED. Không suy ra kết quả mini-game là điểm Giáo viên đã chấm. [UC05, E6/E7/E10/M5/M6](UC05-assignment-grading.md). |
| UC06 | Admin có một số API sửa/tạo nháp/công bố nhưng Web chỉ hiện các nút tương ứng cho Giáo viên. Cả nháp qua nhà cung cấp lẫn qua mẫu dự phòng có thể mang dấu nháp AI. Một bản ghi nháp không chứng minh lượt gọi Gemini đã thành công. [UC06, mục B/E](UC06-student-monitoring-feedback.md). |
| UC07 | Điều kiện gói kiểm trên Học viên của cặp trực tiếp. Danh bạ xét quan hệ Khóa học đang hoạt động. Không có quy tắc buộc mọi hội thoại tồn tại trong một Khóa học PRO_MAX. Chat nhóm, dữ liệu sau hết gói và việc giao đến thiết bị ngoại tuyến không được mở rộng thành năng lực tương đương ở hai client. [UC07, B1–B3/B6/M1/W1–W3](UC07-course-messaging-optional.md). |

## Câu hỏi cho các thành viên

| Phụ trách | Câu hỏi cần xác nhận | Bằng chứng còn thiếu |
|---|---|---|
| Mobile và Backend | Có nhánh hoặc bản phát hành nào đã gắn adapter StoreKit và triển khai xác minh giao dịch Apple không? | Màn hình gọi store, DTO thực, API xác minh và bằng chứng khôi phục/hoàn tất trên iOS. |
| Backend | Ở môi trường bảo vệ có cấu hình Google Play và nhận RTDN phù hợp không? | Kết quả kiểm thử bằng tài khoản thử, đã ẩn thông tin định danh và giao dịch. |
| Mobile và Backend | Cựu học viên hết gói có được vào lại màn hình để đọc tuần/nhận xét không? Hạn gia hạn được hiểu ở múi giờ nào? | Kết quả kiểm thử đúng trạng thái ghi danh, gói và ngày giờ tại hai đầu. |
| Web và Backend | Đề cương cũ còn có lối vào được hỗ trợ không? Quyền của Admin ở tab nhận xét có chủ đích chỉ đọc không? | Tuyến người dùng truy cập được và ma trận quyền đã được chủ sản phẩm xác nhận. |

## Luồng đề nghị trình bày khi bảo vệ

1. **Mua gói Android và cấp quyền** (SD01.01). Chỉ rõ điểm rời SDK, điểm xác minh bằng purchaseToken và điều kiện để Mobile hoàn tất giao dịch.
2. **Gửi yêu cầu và duyệt chỗ cuối** (SD02.01–02). Hai phiên tách biệt giúp giải thích vì sao một yêu cầu được duyệt, các yêu cầu chờ đổi trạng thái và Học viên phải đọc lại kết quả.
3. **Công bố Tuần học rồi vào buổi trực tiếp** (SD04.01, SD03.01–02). Thể hiện nội dung nào Học viên thấy, lúc nào Backend cấp liên kết và ghi chuyên cần.
4. **Giao bài từ vựng, nộp và chấm** (SD05.01–03). Theo cùng bài tập qua ba thời điểm, phân biệt kết quả luyện tập, bản chụp khi nộp và điểm chính thức.
5. **Nháp nhận xét, công bố và đọc kết quả** (SD06.02–04). Thể hiện dữ liệu đầu vào của nhà cung cấp, trường hợp dùng mẫu dự phòng và hành động chịu trách nhiệm của Giáo viên.

## Đề xuất cải tiến tách khỏi hiện trạng

Có thể bổ sung kiểm thử hợp đồng giữa API chi tiết Khóa học và các tab đọc lại của cựu học viên, kiểm thử hạn gia hạn sát nửa đêm trên hai client, và một ca tích hợp phân biệt nháp Gemini với nháp dự phòng. Các đề xuất này chưa được tính thành UC hay message.

## Kiểm tra phạm vi bàn giao

Đường dẫn và phiên bản của ba repository nằm ở [hồ sơ khảo sát](00-scope-and-evidence.md). Bộ tài liệu chỉ dùng nhãn Mobile, Web, Backend cho ba thành phần. Mỗi phiên người dùng có điểm kết thúc riêng, các quan hệ UML trong hồ sơ là association giữa actor và mục tiêu. Bằng chứng trong tài liệu là mã nguồn, migration và nội dung ca kiểm thử đã đọc. Đợt bàn giao chỉ tạo Markdown trong Backend, không chạy giao dịch cửa hàng, gọi production hoặc chạy/render sơ đồ.

Đã đối chiếu 21 ID UC con và 16 ID SD giữa tổng quan, đặc tả và bàn giao. Cả 178 hàng message dùng alias có khai báo, đánh số liên tục trong từng SD và khớp với dữ liệu bàn giao. Các đường dẫn Markdown nội bộ và khoảng dòng tham chiếu đã được kiểm tra trên ba cây làm việc.
