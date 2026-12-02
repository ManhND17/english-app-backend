# UC02 · Đăng ký tham gia Khóa học

Nhóm có hai mục tiêu độc lập: UC02.01 kết thúc khi Học viên gửi được yêu cầu; UC02.02 kết thúc khi Admin ghi nhận quyết định. Các mã Q ở mục E dẫn tới bằng chứng cho từng bước. Mọi đường dẫn API dưới đây có tiền tố `/api/v1`.

## A. Đặc tả Use Case

| Trường | UC02.01 | UC02.02 |
|---|---|---|
| Mã Use Case | UC02.01 | UC02.02 |
| Tên Use Case | Gửi yêu cầu tham gia Khóa học | Xét duyệt yêu cầu tham gia Khóa học |
| Mục tiêu/Mô tả | Học viên chọn Khóa học trong danh mục và đề nghị tham gia. | Admin quyết định nhận Học viên hoặc phản hồi lý do từ chối. |
| Tác nhân chính/phụ | Học viên trên Mobile. | Admin trên Web. Học viên là người nhận kết quả; Giáo viên phụ trách có thể nhận thông báo khi Học viên được duyệt. |
| Kích hoạt | Học viên mở mục khám phá Khóa học trên Mobile. | Admin mở mục xét duyệt vào Khóa học. |
| Tiền điều kiện | Có phiên STUDENT; tài khoản đang hoạt động, chưa bị xóa. Khóa học có thể xem trong danh mục. Backend kiểm tra lại điều kiện ở thời điểm gửi. Q1–Q5. | Có phiên ADMIN; có yêu cầu PENDING hoặc WAITLISTED để quyết định. Khi duyệt còn phải thỏa BR02-3. Q6–Q9. |
| Hậu điều kiện thành công | Yêu cầu PENDING được lưu; Mobile hiển thị kết quả và đọc lại danh mục, danh sách yêu cầu. Chưa có tư cách thành viên mới. Q1, Q5. | Duyệt: tư cách thành viên ACTIVE và yêu cầu APPROVED được ghi cùng giao dịch. Từ chối: yêu cầu REJECTED có lý do, người và thời điểm quyết định; không tạo thành viên. Web cập nhật danh sách/bộ đếm. Q5–Q9. |
| Hậu điều kiện thất bại | Backend từ chối lưu khi vi phạm điều kiện. Nếu chỉ gặp lỗi kết nối/đọc phản hồi thì Mobile báo lỗi; kết quả ghi thực tế phải đọc lại. Q1, Q3–Q5. | Vi phạm điều kiện trước khi ghi sẽ dừng xử lý. Khi hai người cùng xét, trạng thái/chỗ trống tại thời điểm Backend khóa dữ liệu quyết định kết quả. Q5–Q9. |
| Quy tắc nghiệp vụ | BR02-1, BR02-2, BR02-4. | BR02-3, BR02-4, BR02-5. |

| Mã | Quy tắc | Evidence |
|---|---|---|
| BR02-1 | Danh mục quảng bá gồm Khóa học đang hoạt động ở trạng thái ENROLLING/IN_PROGRESS, đang hoặc sắp mở đăng ký, bỏ Khóa học Học viên đã là thành viên ACTIVE. BASIC cũng xem được. Mức gói, tình trạng yêu cầu, chỗ trống và cửa sổ đăng ký quyết định hành động. CEFR dùng để hiển thị/sắp thứ tự trong danh mục. | Q3, Q4, Q10 |
| BR02-2 | Khi tạo yêu cầu, kiểm tra lần lượt gói, Khóa học mở, chỗ trống, tư cách thành viên ACTIVE, yêu cầu mở trùng, số yêu cầu mở tối đa. Mức gói yêu cầu null/BASIC được chuẩn hóa thành PREMIUM cho nghiệp vụ đăng ký. Yêu cầu mở gồm PENDING và WAITLISTED. Khóa dòng Học viên và chỉ mục duy nhất theo cặp Khóa học/Học viên với trạng thái mở hỗ trợ chống trùng. | Q4, Q5, Q11 |
| BR02-3 | Duyệt yêu cầu đang mở phải kiểm tra lại tài khoản Học viên, gói hiện hành, thời gian đăng ký, sức chứa và tư cách thành viên; khóa Khóa học trước rồi khóa yêu cầu. Từ chối chỉ cần yêu cầu đang mở, danh tính Admin và lý do hợp lệ; không xét lại gói/chỗ trống. | Q4–Q7 |
| BR02-4 | Học viên chỉ hủy được yêu cầu của mình đang PENDING/WAITLISTED. Khi duyệt làm đầy Khóa học, các yêu cầu PENDING còn lại có thể thành WAITLISTED. Khi gói mất hiệu lực, dịch vụ bảo trì có thể hủy yêu cầu mở không còn đủ điều kiện. | Q5, Q6, Q11, Q12 |
| BR02-5 | Ở lần tải sau, danh sách Khóa học của Học viên dựa trên thành viên ACTIVE. Khi mở chi tiết, server kiểm tra thêm Khóa học hoạt động, tư cách ACTIVE và gói đủ. Học viên có thể thấy mục trong danh sách nhưng bị từ chối lúc mở. | Q1, Q13 |

## B. Kịch bản Use Case

### UC02.01 · Gửi yêu cầu tham gia Khóa học

| Bước | Tác nhân | Hệ thống |
|---|---|---|
| 1 | Học viên mở danh mục Khóa học. | Mobile lấy trang danh mục, hiển thị thông tin và hành động tương ứng với từng Khóa học. |
| 2 | Học viên chọn đăng ký, có thể nhập lời nhắn rồi xác nhận. | Mobile chặn mở/gửi lặp cho cùng Khóa học trong khi đang xử lý; gửi mã Khóa học trên đường dẫn, lời nhắn nếu có. |
| 3 | Học viên chờ kết quả. | Backend xác định người gửi từ phiên, khóa dòng Học viên, kiểm tra điều kiện tại thời điểm gửi; lưu yêu cầu đang chờ và thực hiện nghiệp vụ thông báo cho Admin. |
| 4 | Học viên xem yêu cầu của mình. | Mobile nhận kết quả, báo đang chờ và tải lại danh mục cùng danh sách yêu cầu. |

**Luồng thay thế**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/kết thúc | Kết quả |
|---|---|---|---|---|---|
| A02-1 | 1 | CTA là UPGRADE_PLAN, VIEW_REQUEST hoặc NOT_AVAILABLE | Mobile mở màn hình gói, tìm và mở yêu cầu hiện hữu (khi có requestId), hoặc vô hiệu hóa thao tác theo CTA. | Kết thúc nhánh | Không tạo yêu cầu mới. Q1, Q3. |
| A02-2 | 2 | Đóng bảng nhập trước xác nhận | Mobile nhận kết quả đóng và dừng. | Kết thúc | Không gửi API. Q1. |
| A02-3 | 4 | Trong lần xem sau, Học viên chọn hủy yêu cầu đang mở | Mobile hiển thị hành động theo trạng thái, gọi DELETE theo requestId. Backend xác minh chính chủ, lưu CANCELLED, thời điểm và ghi chú, đưa thông báo vào hàng đợi; Mobile tải lại danh mục và yêu cầu. | Kết thúc phiên hủy | Không cấp tư cách thành viên. Q1, Q2, Q5, Q6. |

**Luồng ngoại lệ**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/kết thúc | Kết quả |
|---|---|---|---|---|---|
| E02-1 | 3 | Không đủ gói, Khóa học đóng/đầy, đã tham gia, trùng yêu cầu mở hoặc đạt giới hạn yêu cầu | Backend trả mã đầu tiên theo BR02-2; Mobile hiển thị lỗi. | Kết thúc | Không tạo yêu cầu. Q1, Q4, Q5. |
| E02-2 | A02-3 | Mã yêu cầu không tồn tại, thuộc người khác hoặc đã được quyết định | Backend trả ENROLLMENT_REQUEST_NOT_FOUND, ACCESS_DENIED hoặc ENROLLMENT_REQUEST_NOT_PENDING; Mobile báo lỗi. | Kết thúc | Không hủy. Q1, Q5, Q6. |

### UC02.02 · Xét duyệt yêu cầu tham gia Khóa học

| Bước | Tác nhân | Hệ thống |
|---|---|---|
| 1 | Admin mở hàng đợi, có thể lọc theo Khóa học/trạng thái và chọn trang. | Web truy vấn danh sách yêu cầu và số liệu tổng hợp. Mặc định bảng bắt đầu ở PENDING. |
| 2 | Admin chọn duyệt một yêu cầu còn mở. | Web gửi quyết định theo mã yêu cầu và khóa thao tác duyệt đang chạy. |
| 3 | Admin chờ xử lý. | Backend khóa dữ liệu và kiểm tra lại điều kiện; tạo hoặc kích hoạt lại thành viên, ghi APPROVED, thời điểm/người duyệt, xếp thông báo cho Học viên và Giáo viên theo điều kiện; xử lý danh sách chờ nếu đầy, ghi nhật ký quản trị. |
| 4 | Admin xem kết quả. | Web thông báo, tải lại hàng đợi hoặc lùi một trang khi trang cuối hết mục, cập nhật bộ đếm. Ở phiên Mobile sau, Học viên có thể đọc quyết định và mở Khóa học theo quyền hiện hành. |

**Luồng thay thế**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/kết thúc | Kết quả |
|---|---|---|---|---|---|
| A02-4 | 2 | Admin chọn từ chối yêu cầu mở | Web yêu cầu lý do; Backend lưu lý do đã cắt khoảng trắng, người quyết định, thời điểm và REJECTED; xếp thông báo cho Học viên và ghi nhật ký. | Trở về 4 | Học viên thấy trạng thái/lý do khi đọc yêu cầu. Q5–Q9. |
| A02-5 | 3 | Số thành viên ACTIVE đã đạt sức chứa sau khi duyệt | Backend xử lý các yêu cầu PENDING còn lại của cùng Khóa học thành WAITLISTED. Admin có thể lọc nhóm này, xét lại nếu sau đó còn chỗ. | Trở về 4 | Yêu cầu vừa duyệt vẫn APPROVED. Q4, Q5, Q8, Q12. |

**Luồng ngoại lệ**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/kết thúc | Kết quả |
|---|---|---|---|---|---|
| E02-3 | 2–3 | Yêu cầu không còn mở/không tồn tại hoặc điều kiện Học viên/Khóa học đã đổi trước lúc duyệt | Backend kiểm tra dưới khóa, có thể từ chối vì mất gói/đầy chỗ/đã là thành viên. Web báo lỗi duyệt và tải lại. | Kết thúc | Không ghi một quyết định duyệt mới. Q4–Q8. |
| E02-4 | A02-4 | Lý do trống hoặc dài hơn 500 ký tự | Web chặn gửi lý do trắng, trường nhập có giới hạn 500; DTO Backend có NotBlank và Size(max=500). Lỗi khi gửi từ chối được hiển thị trong hộp thoại. | Trở về bước 2 nếu sửa | Chưa ghi từ chối. Q7–Q9. |

**Đối chiếu bước, nhánh và quy tắc**

| Bước/nhánh/BR | API hoặc event | Symbol/file | Trạng thái và thay đổi dữ liệu | Evidence |
|---|---|---|---|---|
| UC02.01/1, A02-1, BR02-1 | GET `/student/courses/catalog?page=…&size=20` | ClassroomsPage, getCatalog, toCta | PageResponse; CTA REQUEST_ENROLLMENT/UPGRADE_PLAN/VIEW_REQUEST/NOT_AVAILABLE. Thứ tự ưu tiên hiển thị khác với thứ tự kiểm tra lỗi khi POST. | Q1–Q4, Q10 |
| UC02.01/2–3, A02-2, E02-1, BR02-2 | POST `/student/courses/{courseId}/enrollment-requests`; body tùy chọn `message` tối đa 500 ký tự | _promptEnroll, StudentCourseController.requestEnrollment, createRequest | Trim lời nhắn; lưu enrollment_requests(PENDING), không ghi course_students. Khóa dòng Học viên. | Q1–Q5, Q7, Q11 |
| UC02.01/4, A02-3, E02-2, BR02-4 | GET `/student/enrollment-requests`; DELETE `/student/enrollment-requests/{requestId}` | listMyRequests/cancelRequest | Danh sách lọc theo Học viên hiện tại; DELETE trả bản ghi CANCELLED; Mobile bỏ dữ liệu trả của DELETE rồi đọc lại. | Q1, Q2, Q5, Q6 |
| UC02.02/1–2 | GET `/admin/enrollment-requests`, có status/courseId/page/size | EnrollmentRequestPanel, listRequestsForAdmin | Lọc/phân trang; danh sách và bộ đếm là request đọc riêng. | Q6, Q8–Q10 |
| UC02.02/2–4, A02-5, E02-3, BR02-3/4 | POST `/admin/enrollment-requests/{requestId}/approve` | approveRequest, waitlistPendingForCourse | course_students.ACTIVE và joinedAt; enrollment_requests.APPROVED, decidedBy/At; hàng đợi thông báo, audit. | Q4–Q6, Q8, Q9, Q11, Q12 |
| UC02.02/A02-4, E02-4 | POST `/admin/enrollment-requests/{requestId}/reject`, body `note` | RejectEnrollmentRequest, rejectRequest | REJECTED và decisionNote/decidedBy/At; thông báo và audit. | Q5–Q9 |
| UC02.02/4, BR02-5 | GET `/student/courses`; GET `/student/courses/{courseId}` | getCoursesByStudent/getCourseForStudent | Đọc thành viên ACTIVE cho danh sách; guard khi truy cập chi tiết. | Q1, Q2, Q13 |

## C. Dữ liệu sinh sơ đồ Use Case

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

Chỉ vẽ hai association. Kiểm tra gói là quy tắc nội bộ của phương án gửi/duyệt. Người đã đủ gói không cần mua lại; việc Admin xét sau khi Học viên gửi là quan hệ thời gian qua bản ghi yêu cầu. Không dùng include/extend cho các trường hợp này.

## D. Dữ liệu sinh sơ đồ tuần tự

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

| STT | Từ alias | Đến alias | Nhãn message | Loại | Frame/nhánh | Guard | Kết quả | Bước UC | Evidence |
|---|---|---|---|---|---|---|---|---|---|
| 1 | HV | M | Mở danh mục | sync | Chính | STUDENT | Tải trang | 1 | Q1 |
| 2 | M | B | Lấy danh mục và hành động | sync | Chính | — | Xét CTA | 1 | Q2–Q4 |
| 3 | B | M | Trả trang Khóa học | return | Chính | — | Hiện CTA | 1 | Q1, Q3 |
| 4 | HV | M | Gửi yêu cầu và lời nhắn tùy chọn | sync | Chính | REQUEST_ENROLLMENT | Khóa thao tác lặp | 2 | Q1 |
| 5 | M | B | Đề nghị tham gia Khóa học | sync | Chính | — | Xác định Học viên từ phiên | 2–3 | Q2, Q3 |
| 6 | B | B | Khóa Học viên và xét điều kiện | sync | Chính | — | Xét gói, chỗ, trùng và giới hạn | 3 | Q4, Q5 |
| 7 | B | M | Trả mã lỗi | return | alt a | Vi phạm kiểm tra | Báo lỗi và dừng | E02-1 | Q1, Q4, Q5 |
| 8 | B | B | Lưu yêu cầu và xếp thông báo theo điều kiện | sync | alt b | Được đăng ký | PENDING, giao dịch ghi hoàn tất | 3 | Q5, Q12 |
| 9 | B | M | Trả yêu cầu đang chờ | return | alt b | — | Mobile báo kết quả | 4 | Q1, Q5 |
| 10 | M | B | Đọc lại danh mục | sync | b / par 1 | Sau thành công | CTA mới | 4 | Q1, Q2 |
| 11 | B | M | Trả danh mục mới | return | b / par 1 | — | Cập nhật danh mục | 4 | Q1–Q3 |
| 12 | M | B | Đọc lại yêu cầu của tôi | sync | b / par 2 | Sau thành công | Đọc danh sách | 4 | Q1, Q2, Q6 |
| 13 | B | M | Trả danh sách yêu cầu | return | b / par 2 | — | Cập nhật danh sách | 4 | Q1, Q6 |

Khung alt 7–13, nhánh a kết thúc tại 7. Trong b, song song 10–11 và 12–13 có căn cứ từ `Future.wait`; từng cubit chờ lượt đọc hiện tại rồi mới tải lại. Mỗi GET có activation Backend riêng. Giao dịch POST bắt đầu tại 5 và kết thúc trước 9. Không giữ activation đến khi Admin duyệt.

**SD02.02**

| STT | Từ alias | Đến alias | Nhãn message | Loại | Frame/nhánh | Guard | Kết quả | Bước UC | Evidence |
|---|---|---|---|---|---|---|---|---|---|
| 1 | AD | W | Mở hàng đợi | sync | Chính | ADMIN | Dùng bộ lọc | 1 | Q8, Q9 |
| 2 | W | B | Lọc danh sách yêu cầu | sync | Chính | — | Truy vấn theo trạng thái/Khóa học | 1 | Q6, Q8, Q9 |
| 3 | B | W | Trả trang yêu cầu | return | Chính | — | Hiển thị thao tác theo trạng thái | 1 | Q6, Q8 |
| 4 | AD | W | Chọn duyệt | sync | alt a | Yêu cầu đang mở | Khởi động duyệt | 2 | Q8 |
| 5 | W | B | Duyệt theo mã yêu cầu | sync | alt a | — | Khóa Khóa học rồi yêu cầu, kiểm tra lại | 3 | Q4–Q6, Q9 |
| 6 | B | W | Trả lỗi duyệt | return | a / alt a1 | Không còn đủ điều kiện | Web báo lỗi, đọc lại bảng | E02-3 | Q4, Q5, Q8 |
| 7 | B | B | Kích hoạt thành viên, ghi quyết định, xếp thông báo | sync | a / alt a2 | Đủ điều kiện | ACTIVE và APPROVED | 3 | Q5, Q12 |
| 8 | B | B | Chuyển yêu cầu còn chờ sang danh sách chờ | sync | a2 / opt | Đã đủ chỗ sau khi thêm | WAITLISTED cho PENDING còn lại | A02-5 | Q5, Q12 |
| 9 | B | W | Trả kết quả đã duyệt | return | a2 | — | Đã ghi audit, kết thúc giao dịch | 3–4 | Q5, Q6 |
| 10 | AD | W | Chọn từ chối và nhập lý do | sync | alt b | Yêu cầu đang mở | Kiểm tra lý do | A02-4 | Q8 |
| 11 | W | B | Từ chối theo mã yêu cầu | sync | alt b | Lý do hợp lệ | Khóa yêu cầu và kiểm tra trạng thái | A02-4 | Q5–Q9 |
| 12 | B | B | Ghi lý do, quyết định, thông báo và audit | sync | alt b | Yêu cầu vẫn mở | REJECTED, không cấp thành viên | A02-4 | Q5 |
| 13 | B | W | Trả kết quả đã từ chối | return | alt b | — | Kết thúc giao dịch | A02-4 | Q5, Q6 |
| 14 | W | B | Tải lại bảng và bộ đếm | sync | opt | Sau quyết định thành công | Nhóm các request đọc thuộc giao diện | 4 | Q8, Q9 |
| 15 | B | W | Trả số liệu mới | return | opt | — | Web cập nhật kết quả cho Admin | 4 | Q8, Q9 |

Khung alt 4–13 gồm a (4–9) và b (10–13). Trong a, alt 6–9 rẽ lỗi ở 6 hoặc thành công 7–9 với opt 8. Opt 14–15 dành cho quyết định thành công, gộp các lần đọc và không cam kết thứ tự hoàn thành. Nhánh lỗi duyệt ở 6 có tải lại bảng riêng. Mỗi POST có một activation Backend và giao dịch độc lập; số liệu trên Web được truy vấn sau phản hồi. Phiên xem kết quả của Học viên xảy ra lúc Mobile đọc lại, không vẽ tín hiệu cập nhật tức thì từ Web đến Mobile.

## E. Bằng chứng và giới hạn

### Mức phủ theo repository

| Repository | UC02.01 gửi yêu cầu | UC02.02 duyệt/từ chối | Phạm vi đã kiểm tra |
|---|---|---|---|
| Mobile | CONFIRMED | N/A | ClassroomsPage, danh mục, bảng nhập lời nhắn, danh sách yêu cầu và hủy yêu cầu. |
| Web | N/A đối với Học viên tự gửi | CONFIRMED | EnrollmentRequestsPage/EnrollmentRequestPanel, lọc, duyệt, từ chối và luồng gợi ý Admin. |
| Backend | CONFIRMED | CONFIRMED | Student/Admin Enrollment Controller, Eligibility, Catalog/Query, Command/Lifecycle và schema. |

| Mã | Vị trí kiểm chứng |
|---|---|
| Q1 | MOBILE:lib/app/router/classroom_routes.dart:18-32 — tuyến ClassroomsPage; MOBILE:lib/features/classroom/presentation/pages/classroom_pages.dart:84-151 — các cubit, _refresh và tải lại; MOBILE:lib/features/classroom/presentation/pages/classroom_pages.dart:162-228 — _promptEnroll và hủy; MOBILE:lib/features/classroom/presentation/pages/classroom_pages.dart:238-321 — _showRequest/_viewRequest/_catalogItem; MOBILE:lib/features/classroom/presentation/pages/classroom_pages.dart:656-799 — _EnrollmentRequestCard/_EnrollRequestSheet |
| Q2 | MOBILE:lib/features/classroom/data/data_sources/classroom_remote_data_source.dart:7-79 — read/post/delete/catalog/requestEnrollment; MOBILE:lib/features/classroom/data/repositories/classroom_repository_impl.dart:36-77 — _read/_failure; MOBILE:lib/features/classroom/data/repositories/classroom_repository_impl.dart:162-208 — catalog/enrollmentRequests/requestEnrollment/cancelEnrollmentRequest; MOBILE:lib/features/classroom/presentation/bloc/classroom_cubit.dart:26-64 — ClassroomListCubit.refreshAfterCurrent/load |
| Q3 | BE:src/main/java/com/example/english_app/controller/course/StudentCourseController.java:33-100 — getMyCourses/getAvailableCourses/getCatalog/requestEnrollment/getMyCourse; BE:src/main/java/com/example/english_app/service/course/CourseCatalogService.java:51-101 — getCatalog/isPromotable; BE:src/main/java/com/example/english_app/service/course/CourseCatalogService.java:104-167 — toItem/toCta |
| Q4 | BE:src/main/java/com/example/english_app/service/course/EnrollmentEligibilityService.java:77-145 — normalizeRequiredPlan/matchesCefrRange/isWithinEnrollmentDeadline/requireActiveStudentAccount; BE:src/main/java/com/example/english_app/service/course/EnrollmentEligibilityService.java:149-170 — requireEligibleForApproval; BE:src/main/java/com/example/english_app/service/course/EnrollmentEligibilityService.java:191-232 — evaluate/requireEligibleForRequest/countOpenRequests; BE:src/main/java/com/example/english_app/service/subscription/PlanAccessService.java:30-41 — currentPlan/canAttend |
| Q5 | BE:src/main/java/com/example/english_app/service/course/EnrollmentCommandService.java:44-94 — createRequest/cancelRequest; BE:src/main/java/com/example/english_app/service/course/EnrollmentCommandService.java:96-151 — approveRequest; BE:src/main/java/com/example/english_app/service/course/EnrollmentCommandService.java:153-212 — rejectRequest/toResponse |
| Q6 | BE:src/main/java/com/example/english_app/controller/course/AdminEnrollmentController.java:31-73 — listRequests/approveRequest/rejectRequest; BE:src/main/java/com/example/english_app/controller/course/StudentEnrollmentController.java:28-61 — listMyRequests/cancelRequest |
| Q7 | BE:src/main/java/com/example/english_app/dto/request/course/CreateEnrollmentRequest.java:11-15 — message; BE:src/main/java/com/example/english_app/dto/request/course/RejectEnrollmentRequest.java:12-17 — note |
| Q8 | WEB:src/components/students/EnrollmentRequestPanel.tsx:38-119 — EnrollmentRequestPanel, load và xử lý duyệt; WEB:src/components/students/EnrollmentRequestPanel.tsx:231-234 — isActionable; WEB:src/components/students/EnrollmentRequestPanel.tsx:303-338 — trạng thái, hành động; WEB:src/components/students/EnrollmentRequestPanel.tsx:366-421 — callback, xử lý từ chối; WEB:src/components/students/EnrollmentRequestPanel.tsx:445-466 — trường lý do |
| Q9 | WEB:src/pages/DashboardPage.tsx:80-85 — mục xét duyệt; WEB:src/pages/DashboardPage.tsx:375-382 — nhánh ADMIN; WEB:src/pages/EnrollmentRequestsPage.tsx:39-63 — loadCourses/loadCounts; WEB:src/pages/EnrollmentRequestsPage.tsx:121-137 — callback cập nhật; WEB:src/services/enrollmentService.ts:10-34 — listForAdmin/approve/reject/suggestions; WEB:src/lib/api.ts:1-5 — tiền tố API |
| Q10 | BE:src/main/java/com/example/english_app/service/course/EnrollmentQueryService.java:49-110 — getAvailableCoursesForStudent/listRequestsForAdmin/listRequestsForStudent và lọc điều kiện; BE:src/main/java/com/example/english_app/repository/course/CourseRepository.java:44-47 — findEligibleForEnrollmentWithTeacher; BE:src/main/resources/application.yaml:229-239 — mặc định sức chứa, giới hạn tuần và yêu cầu |
| Q11 | BE:src/main/resources/db/migration/V105__enrollment_requests.sql:5-22 — bảng ban đầu dùng `class_id`, `student_id` và chỉ mục PENDING; BE:src/main/resources/db/migration/V110__custom_deadlines_and_waitlist.sql:19-30 — trạng thái và chỉ mục duy nhất hai trạng thái mở; BE:src/main/resources/db/migration/V142__rename_classes_to_courses.sql:7-15 — đổi `enrollment_requests.class_id` thành `course_id`; BE:src/main/java/com/example/english_app/entity/course/EnrollmentRequest.java:37-43 — liên kết Khóa học bằng `course_id`; BE:src/main/java/com/example/english_app/entity/course/CourseStudent.java:14-31 — course_students và khóa ngoại |
| Q12 | BE:src/main/java/com/example/english_app/service/course/EnrollmentLifecycleService.java:56-110 — notifyNewPendingRequestToAdmins/notifyTeacherStudentJoined; BE:src/main/java/com/example/english_app/service/course/EnrollmentLifecycleService.java:154-186 — waitlistPendingForCourse; BE:src/main/java/com/example/english_app/service/course/EnrollmentLifecycleService.java:214-239 — cancelIneligiblePendingForStudent; BE:src/main/java/com/example/english_app/service/course/EnrollmentLifecycleService.java:286-337 — runDailyCleanup |
| Q13 | BE:src/main/java/com/example/english_app/service/course/CourseStudentService.java:293-309 — getCourseForStudent/getCoursesByStudent; BE:src/main/java/com/example/english_app/service/course/CourseAccessService.java:76-90 — requireActiveStudent |
| Q14 | WEB:src/pages/EnrollmentRequestsPage.tsx:237-249 — handleEnroll; WEB:src/services/courseService.ts:97-101 — addStudent; BE:src/main/java/com/example/english_app/service/course/CourseStudentService.java:70-113 — thêm thành viên trực tiếp; BE:src/main/java/com/example/english_app/service/course/EnrollmentLifecycleService.java:140-151 — completePendingOnDirectAdd |
| Q15 | BE:src/test/java/com/example/english_app/service/course/EnrollmentCommandServiceTest.java:112-201 — tạo/hủy/chống trùng; BE:src/test/java/com/example/english_app/service/course/EnrollmentCommandServiceTest.java:230-264 — trường hợp chỗ cuối, dữ liệu cũ đã hủy |

- **Mức phủ theo vai trò:** Mobile CONFIRMED (Học viên); Web CONFIRMED (Admin); Backend CONFIRMED cho hai UC con. N/A cho thao tác tự đăng ký của Học viên trên Web và duyệt trên Mobile trong các tuyến đã kiểm tra. Web tách menu xét duyệt theo ADMIN; quyền tại Backend nằm ở controller. Giáo viên nhận thông báo theo điều kiện, không tham gia quyết định. Q1, Q3, Q5, Q6, Q8, Q9, Q12.
- **Hai danh sách khác nhau.** Màn hình khám phá đang gọi `catalog`. Backend còn `GET /student/courses/available` và Mobile có phương thức tương ứng. Danh sách này rỗng với BASIC; lọc gói, chưa là thành viên ACTIVE và mức CEFR chênh tối đa một bậc nếu hai bên đều có CEFR. Quy tắc CEFR này không chặn POST đăng ký hoặc phê duyệt. Các giới hạn mặc định có thể cấu hình: 30 chỗ khi Khóa học không khai báo, tối đa 3 yêu cầu mở; với Khóa học IN_PROGRESS không có hạn đóng cụ thể, mặc định cho đăng ký trễ tới tuần 2. Q1–Q4, Q10.
- **Trạng thái khi đầy.** POST mới vào Khóa học đã đầy bị từ chối. Việc duyệt chỗ cuối chuyển những yêu cầu đang PENDING sang WAITLISTED. Một tên test/ghi chú cũ dùng chữ “cancel”; lời gọi được assert và mã dịch vụ đều dùng waitlist. Backend còn xử lý bản ghi cũ CANCELLED với lý do hết chỗ thành COURSE_FULL khi cố duyệt. Q4, Q5, Q12, Q15.
- **Thêm trực tiếp và giao diện cập nhật.** Tab gợi ý trên Web có hành động Admin thêm Học viên thẳng vào Khóa học bằng mã Khóa học và mã Học viên; dịch vụ có thể hoàn thành yêu cầu PENDING liên quan. Đây là lệnh thêm thành viên riêng; SD02.02 chỉ đặc tả quyết định theo requestId. Sự kiện xếp vào outbox không xác nhận thiết bị đã nhận thông báo hay Mobile đã tự tải lại bảng. Q1, Q5, Q12, Q14.
