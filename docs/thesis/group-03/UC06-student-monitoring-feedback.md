# UC06 · Theo dõi học viên và nhận xét

Dashboard hỗ trợ Giáo viên chọn Học viên cần chú ý. Nhận xét định kỳ có vòng đời riêng theo Khóa học PRO_MAX. UC05 cung cấp dữ liệu bài nộp, không có extension point để nối hai nhóm bằng quan hệ extend. Các mã bằng chứng trong bảng chỉ đến mục E. Trong các endpoint rút gọn, D = /api/v1/teacher/dashboard, R = /api/v1/courses/{courseId}/reviews.

### UC06.01 · Theo dõi kết quả và tiến độ học viên

#### A. Đặc tả Use Case

| Trường | Nội dung |
| --- | --- |
| Mã Use Case | UC06.01 |
| Tên Use Case | Theo dõi kết quả và tiến độ học viên |
| Mục tiêu/Mô tả | Tìm Học viên có dấu hiệu rủi ro, xem lỗi phổ biến, phân bố điểm và tiến độ cá nhân. |
| Tác nhân chính/phụ | Giáo viên. Admin có lối đọc hồ sơ cá nhân trên Web. |
| Kích hoạt | Mở tổng quan Giáo viên hoặc chọn hồ sơ Học viên. |
| Tiền điều kiện | Phiên hợp lệ. Dashboard giới hạn Khóa học do người gọi phụ trách. Đọc hồ sơ cần Admin hoặc Giáo viên có ít nhất một quan hệ dạy Học viên ACTIVE đó. |
| Hậu điều kiện thành công | Các panel và hồ sơ hiển thị dữ liệu đọc được, không cập nhật kết quả học tập. |
| Hậu điều kiện thất bại | Mất một nguồn tổng quan thì các panel khác vẫn hiển thị. Sai quyền đọc hồ sơ thì Backend từ chối. |
| Quy tắc nghiệp vụ | BR06.01 Phạm vi, cách tính tín hiệu, lỗi và điểm ở bảng chỉ số dưới đây (B1–B5). BR06.02 Phân biệt hồ sơ toàn người học với bài tập theo từng Khóa học (B6, W2). |

#### B. Kịch bản Use Case

| Bước | Tác nhân | Hệ thống |
| --- | --- | --- |
| 1 | Mở tổng quan, chọn tất cả hoặc một Khóa học. | Web tải overview, các panel bổ sung và thẻ phân bố điểm, truyền bộ lọc thích hợp. |
| 2 | Đọc danh sách cần chú ý và các chỉ số. | Backend tổng hợp Học viên trong phạm vi. Web hiển thị kết quả, cho chọn một Học viên. |
| 3 | Chọn Học viên để xem tiến độ. | Web mở hồ sơ theo Khóa học/Học viên, tải các bài tập theo khóa và tiến độ cá nhân theo khoảng thời gian. |

**Luồng thay thế**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về hoặc kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| A1 | 3 | Admin mở hồ sơ từ trang dành cho Admin | Web gọi API tiến độ theo studentId, Backend cho Admin qua kiểm tra phạm vi. | Kết thúc | Có hồ sơ, không giả định có dashboard Giáo viên cho Admin. |
| A2 | 2 | Danh sách rủi ro trống | Web hiển thị danh sách rỗng. Giáo viên có thể tiếp tục đọc các panel khác. | Kết thúc | Không ghi trạng thái rủi ro lên Học viên. |

**Luồng ngoại lệ**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về hoặc kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| X1 | 1 | Một lời gọi panel lỗi | Web xử lý kết quả độc lập, báo thiếu một số số liệu và hiển thị phần có dữ liệu. | 2 | Kết quả một phần. |
| X2 | 3 | Học viên ngoài phạm vi Giáo viên | Backend trả COURSE_ACCESS_DENIED. | Kết thúc | Không trả hồ sơ. |

**Đối chiếu kịch bản**

| Bước/nhánh/BR | API hoặc event | Symbol/file | Trạng thái và thay đổi dữ liệu | Evidence |
| --- | --- | --- | --- | --- |
| 1–2, A2, X1, BR06.01 | GET D/overview, D/common-mistakes, D/score-distribution | TeacherOverviewPage, TeacherDashboardService | Truy vấn aggregate, phân phối theo panel. | B1–B5, W1 |
| 3, A1, X2, BR06.02 | GET /api/v1/teacher/students/{studentId}/progress?range=... | TeacherStudentProgressService, StudentDetailPage | Trả stats, profile/summary, history, roadmap. Trước placement một số phần null. | B6, W2 |

**Chỉ số dùng để đọc dashboard**

| Chỉ số | Cách tính và phạm vi | Bằng chứng |
| --- | --- | --- |
| Nguy cơ | Tập đăng ký ACTIVE theo Khóa học phụ trách. Nếu gói không đủ, chỉ trả NO_PLAN cho đăng ký đó. Nếu đủ, xét INACTIVE từ 5 ngày kể từ hoạt động cuối hoặc ngày vào. Trong cửa sổ 30 ngày, LATE_SUBMISSIONS khi tổng bài trễ và bài thiếu đã quá hạn sau lúc vào khóa đạt 2, LOW_SCORE khi có ít nhất 2 bài đã chấm và trung bình dưới 50. Có thể gộp tín hiệu của nhiều khóa cho cùng Học viên. | B1, B2 |
| Lỗi phổ biến | Tối đa 5 từ bị sai nhiều nhất theo tiến độ từ vựng tích lũy của tập Học viên và tối đa 5 âm vị yếu theo điểm luyện phát âm trong 30 ngày, tối thiểu 3 lượt. Dữ liệu luyện tập được lọc theo người học, không chỉ theo bài tập của Khóa học. | B1, B3 |
| Phân bố điểm | Theo thời điểm chấm trong khoảng ngày bao gồm hai đầu, mặc định 30 ngày, giới hạn 366. Lấy điểm trong [0,100], làm tròn khi xếp vào các dải 0–49, 50–64, 65–79, 80–89, 90–100. Trả số điểm, số người riêng biệt, trung bình và trung vị. Khóa học ngoài phạm vi trả các nhóm rỗng. | B4 |
| Tiến độ cá nhân | Thống kê XP, streak, số phút học, hồ sơ, tóm tắt, lịch sử theo khoảng và lộ trình nếu có. Bài đã giao/điểm trong một khóa được trang hồ sơ tải riêng theo Khóa học. | B6, W2 |

### UC06.02 · Soạn nháp nhận xét định kỳ

#### A. Đặc tả Use Case

| Trường | Nội dung |
| --- | --- |
| Mã Use Case | UC06.02 |
| Tên Use Case | Soạn nháp nhận xét định kỳ |
| Mục tiêu/Mô tả | Chuẩn bị bản nháp có điểm tổng thể, điểm kỹ năng và nhận xét tiếng Việt để Giáo viên duyệt. |
| Tác nhân chính/phụ | Giáo viên trên Web, Gemini hỗ trợ khi gọi dịch vụ ngoài. Admin có quyền tại API. |
| Kích hoạt | Chọn Soạn nháp AI trên thẻ nhận xét của một Học viên hoặc cho cả kỳ. |
| Tiền điều kiện | Khóa học yêu cầu PRO_MAX, có bản ghi đúng kỳ, chưa PUBLISHED để cập nhật. Đúng Giáo viên hoặc Admin. |
| Hậu điều kiện thành công | DRAFT, aiDraft=true, lưu rating, nội dung và snapshot nếu cần. Dữ liệu đã PUBLISHED được giữ nguyên. |
| Hậu điều kiện thất bại | Sai quyền hoặc gói Khóa học thì không ghi. Lỗi nhà cung cấp có thể được xử lý bằng mẫu trong Backend. |
| Quy tắc nghiệp vụ | BR06.03 Tác vụ định kỳ tạo PENDING ở Khóa học đang kích hoạt, PRO_MAX, Học viên ACTIVE, với tuần đã công bố và kết thúc, khối 4 tuần hoặc cuối khóa ENDED. BR06.04 Dùng snapshot nếu đã có, sinh lại khi thiếu. Điểm kỹ năng và điểm tổng thể chuẩn hóa 1–5, aiDraft=true cho cả nhánh dự phòng. (B7–B11) |

#### B. Kịch bản Use Case

| Bước | Tác nhân | Hệ thống |
| --- | --- | --- |
| 1 | Chọn kỳ, bấm tạo nháp cho một Học viên. | Web gửi loại kỳ, chỉ số kỳ và mã Học viên. |
| 2 | Đợi bản nháp. | Backend kiểm tra quyền và gói, tìm bản ghi đúng kỳ, lấy snapshot, gọi Gemini và chuyển kết quả dùng được thành nội dung nháp. |
| 3 | Đọc bản nháp. | Backend lưu DRAFT và trả danh sách. Web thay thẻ Học viên bằng kết quả trả về. |

**Luồng thay thế**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về hoặc kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| A1 | 1 | Chọn toàn kỳ | Web bỏ studentIds. Backend duyệt tuần tự các bản ghi kỳ, bỏ qua cập nhật đối với PUBLISHED và vẫn trả chúng trong kết quả. | 3 | Các nhận xét chưa công bố được soạn nháp. |
| A2 | 2 | Dịch vụ AI lỗi hoặc không trả kết quả có đủ trường | Backend tạo nhận xét theo mẫu từ các chỉ số, điền rating và các kỹ năng. | 3 | Vẫn là DRAFT và aiDraft=true. |
| A3 | 2 | Không có bản ghi phù hợp | Backend trả danh sách rỗng. | Kết thúc | Không tạo mới kỳ khi bấm nút AI. |

**Luồng ngoại lệ**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về hoặc kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| X1 | 2 | Khóa học không yêu cầu PRO_MAX hoặc người gọi ngoài phạm vi | Backend trả REVIEW_NOT_ALLOWED hoặc COURSE_ACCESS_DENIED. Web báo lỗi. | Kết thúc | Không lưu bản nháp. |

**Đối chiếu kịch bản**

| Bước/nhánh/BR | API hoặc event | Symbol/file | Trạng thái và thay đổi dữ liệu | Evidence |
| --- | --- | --- | --- | --- |
| 1–3, A1–A3, X1, BR06.03–04 | POST R/ai-drafts | generateAiDrafts, generateDraftReview, CourseReviewsTab | Cập nhật CourseReview hiện có và trả kết quả đồng bộ. | B7–B11, B14, W3 |
| 2, A2 | Gemini generateContent | generateFinalFeedback | Gửi tên Học viên/Khóa học, kỳ, tổng bài, đã nộp, trễ, thiếu, điểm trung bình và số ngày có bài nộp. Chỉ dùng skillAverages cho mẫu dự phòng trong code. | B9–B11 |

### UC06.03 · Chỉnh sửa và công bố nhận xét

#### A. Đặc tả Use Case

| Trường | Nội dung |
| --- | --- |
| Mã Use Case | UC06.03 |
| Tên Use Case | Chỉnh sửa và công bố nhận xét |
| Mục tiêu/Mô tả | Kiểm duyệt nhận xét trước khi Học viên có quyền xem. |
| Tác nhân chính/phụ | Giáo viên phụ trách dùng Web. Admin được phép ghi qua API, Web ẩn các nút này. |
| Kích hoạt | Giáo viên chọn Chỉnh sửa rồi chọn công bố trong biểu mẫu. |
| Tiền điều kiện | Khóa học PRO_MAX, bản ghi đúng Khóa học và chưa PUBLISHED. Rating tổng 1–5 và nhận xét có nội dung khi công bố. |
| Hậu điều kiện thành công | Lưu PUBLISHED, publishedAt, người duyệt, xếp thông báo TEACHER_COMMENT cho đúng Học viên. |
| Hậu điều kiện thất bại | Nếu lần lưu DRAFT thành công và lần công bố sau đó thất bại, bản nháp đã lưu vẫn còn. Bản PUBLISHED bị chặn sửa. |
| Quy tắc nghiệp vụ | BR06.05 API lưu chỉ cập nhật trường có mặt, trim nội dung, lưu reviewer, tạo snapshot nếu thiếu. BR06.06 Công bố kiểm tra lại rating, nội dung và trạng thái, lưu trong giao dịch riêng. (B12, B14) |

#### B. Kịch bản Use Case

| Bước | Tác nhân | Hệ thống |
| --- | --- | --- |
| 1 | Mở bản chưa công bố và sửa điểm, nhận xét hoặc liên kết âm thanh. | Web hiển thị và kiểm tra dữ liệu biểu mẫu. |
| 2 | Chọn công bố trong biểu mẫu. | Web lưu thay đổi bằng PUT. Backend kiểm tra quyền và lưu DRAFT. |
| 3 | Đợi Web hoàn tất công bố. | Sau khi PUT thành công, Web gửi POST. Backend kiểm tra dữ liệu đã lưu, ghi PUBLISHED, xếp thông báo. Web thay thẻ bằng bản đã công bố. |

**Luồng thay thế**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về hoặc kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| A1 | 2 | Chỉ muốn lưu nháp | Giáo viên chọn Lưu bản nháp. Web gửi PUT và thay thẻ. | Kết thúc | DRAFT vẫn có thể sửa. |
| A2 | 1 | Muốn công bố ngay từ thẻ có rating và nội dung | Web gọi POST publish trên dữ liệu đã lưu. | 3 | Không cần thực hiện PUT trước thao tác trên thẻ. |

**Luồng ngoại lệ**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về hoặc kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| X1 | 3 | Thiếu rating hợp lệ hoặc thiếu lời nhận xét | Backend trả REVIEW_RATING_INVALID hoặc REVIEW_NOT_ALLOWED. Web cũng chặn một số đầu vào trống. | Kết thúc | Không chuyển sang PUBLISHED. |
| X2 | 2 hoặc 3 | Bản ghi đã công bố | Backend trả REVIEW_ALREADY_PUBLISHED. | Kết thúc | Giữ bản đã công bố. |

**Đối chiếu kịch bản**

| Bước/nhánh/BR | API hoặc event | Symbol/file | Trạng thái và thay đổi dữ liệu | Evidence |
| --- | --- | --- | --- | --- |
| 1–2, A1, X2, BR06.05 | PUT R/{reviewId} | saveReviewDraft, EditReviewModal | DRAFT, reviewer, dữ liệu sửa. | B12, B14, W3 |
| 3, A2, X1–X2, BR06.06 | POST R/{reviewId}/publish | publishReview, CourseReviewsTab | PUBLISHED, publishedAt, reviewer, notification outbox. | B12, B14, W3 |

### UC06.04 · Xem nhận xét đã công bố

#### A. Đặc tả Use Case

| Trường | Nội dung |
| --- | --- |
| Mã Use Case | UC06.04 |
| Tên Use Case | Xem nhận xét đã công bố |
| Mục tiêu/Mô tả | Đọc đánh giá cá nhân theo kỳ trên Mobile. |
| Tác nhân chính/phụ | Học viên. |
| Kích hoạt | Học viên mở tab Nhận xét trong chi tiết Khóa học. |
| Tiền điều kiện | Phiên STUDENT. Khi khóa chưa ENDED cần ACTIVE, khóa được kích hoạt và đủ gói. Khi ENDED cần dòng thành viên ACTIVE. |
| Hậu điều kiện thành công | Danh sách PUBLISHED của đúng Học viên tại đúng Khóa học, mới nhất trước. |
| Hậu điều kiện thất bại | Mobile giữ danh sách cũ nếu có. Lần tải đầu thất bại có thể hiển thị trạng thái rỗng. |
| Quy tắc nghiệp vụ | BR06.07 Backend lấy Học viên từ phiên, lọc PUBLISHED và Khóa học. Tab tải lần đầu khi chọn và có thể kéo làm mới (B13, M1–M2). |

#### B. Kịch bản Use Case

| Bước | Tác nhân | Hệ thống |
| --- | --- | --- |
| 1 | Mở tab Nhận xét. | Mobile kích hoạt lần đọc theo courseId. |
| 2 | Đợi kết quả. | Backend kiểm tra quyền, lọc nhận xét riêng đã công bố và trả danh sách. |
| 3 | Đọc nhận xét theo kỳ. | Mobile hiển thị rating, người nhận xét, nội dung, kỹ năng và mục âm thanh khi có. |

**Luồng thay thế**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về hoặc kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| A1 | 2 | Chưa có nhận xét PUBLISHED | Backend trả danh sách rỗng. | Kết thúc | Mobile hiển thị trạng thái trống. |
| A2 | 1 | Kéo làm mới | Mobile gọi lại API theo khóa hiện tại. | 2 | Nhận dữ liệu ở lần đọc mới. |

**Luồng ngoại lệ**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về hoặc kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| X1 | 2 | Không đủ gói khi khóa chưa ENDED hoặc không có tư cách hợp lệ | Backend từ chối. Client ghi nhận lỗi tải, giữ danh sách cũ nếu có. | Kết thúc | Không tiết lộ bản nháp. |

**Đối chiếu kịch bản**

| Bước/nhánh/BR | API hoặc event | Symbol/file | Trạng thái và thay đổi dữ liệu | Evidence |
| --- | --- | --- | --- | --- |
| 1–3, A1–A2, X1, BR06.07 | GET /api/v1/student/courses/{courseId}/reviews | StudentCourseReviewController.getMyReviews, getStudentReviews, ClassroomDetailPage | Đọc theo phiên, không ghi dữ liệu. | B13, M1–M2 |

## C. Dữ liệu sơ đồ Use Case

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

Các quyền ghi của Admin ở API được nêu trong mục E. Sơ đồ trên giới hạn các thao tác có giao diện đã nối.

## D. Dữ liệu sơ đồ tuần tự

### SD06.01 · Đọc chỉ báo và hồ sơ học viên

| SD-ID | Tên sơ đồ | UC-ID | Kịch bản/bước | Mục tiêu |
| --- | --- | --- | --- | --- |
| SD06.01 | Đọc chỉ báo và hồ sơ học viên | UC06.01 | 1–3 | Theo chân một Học viên được gắn tín hiệu rủi ro tới hồ sơ cá nhân. |

| Alias | Nhãn hiển thị | Kiểu | Thành phần thật trong source |
| --- | --- | --- | --- |
| GV | Giáo viên | actor | Tài khoản TEACHER |
| W | Web | boundary | Trang và biểu mẫu dẫn trong bảng message |
| B | Backend | control | Controller và dịch vụ cùng kho dữ liệu |

| STT | Từ alias | Đến alias | Nhãn message | Loại | Frame/nhánh | Điều kiện guard | Kết quả | Bước UC | Evidence |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | GV | W | Mở hoặc lọc tổng quan | sync | — | Đăng nhập Giáo viên | Khởi chạy truy vấn | 1 | W1 |
| 2 | W | B | GET D/overview | sync | — | courseId tùy chọn | Chọn tập Khóa học do người gọi phụ trách | 1 | B1, B5, W1 |
| 3 | B | B | Tổng hợp tín hiệu và gộp theo người học | sync | — | Có thành viên đang học | Danh sách cần chú ý | 2 | B1, B2 |
| 4 | B | W | Trả overview, gồm atRisk | return | — | Đọc thành công | Nạp danh sách | 2 | B5, W1 |
| 5 | W | GV | Hiển thị Học viên và lý do | return | — | Có kết quả | Cho mở hồ sơ | 2 | W1 |
| 6 | GV | W | Chọn một Học viên | sync | opt mở hồ sơ | Có dòng học viên | Chuyển sang trang hồ sơ | 3 | W1, W2 |
| 7 | W | B | GET /api/v1/teacher/students/{studentId}/progress | sync | opt mở hồ sơ | Đăng nhập | Kiểm tra quan hệ rồi đọc hồ sơ | 3 | B6, W2 |
| 8 | B | W | Trả số liệu cá nhân | return | opt mở hồ sơ | Được phép | Có lịch sử và trường tùy theo placement | 3 | B6 |
| 9 | W | GV | Hiển thị hồ sơ | return | opt mở hồ sơ | Có dữ liệu | Kết thúc lượt đọc | 3 | W2 |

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

| STT | Từ alias | Đến alias | Nhãn message | Loại | Frame/nhánh | Điều kiện guard | Kết quả | Bước UC | Evidence |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | GV | W | Yêu cầu nháp cho Học viên đã chọn | sync | — | Đúng kỳ | Chuẩn bị studentIds | 1 | W3 |
| 2 | W | B | POST R/ai-drafts | sync | — | periodType, periodIndex, studentIds | Kiểm tra quyền, PRO_MAX và bản ghi | 1 | B8, B14, W3 |
| 3 | B | B | Tập hợp snapshot nếu thiếu | sync | opt | Chưa có snapshot | Dữ liệu theo kỳ | 2 | B9, B10 |
| 4 | B | AI | Gửi prompt tạo nhận xét | sync | — | Bản ghi chưa PUBLISHED | Yêu cầu sinh JSON | 2 | B10, B11 |
| 5 | AI | B | Trả nội dung có rating và nhận xét | return | alt hợp lệ | JSON dùng được | Backend chuẩn hóa thang điểm | 2 | B10, B11 |
| 6 | AI | B | Trả lỗi hoặc nội dung không dùng được | return | alt dự phòng | Kết quả cuối không khả dụng | Backend chuyển sang mẫu xác định | A2 | B10, B11 |
| 7 | B | B | Lưu nhận xét và aiDraft=true | sync | — | Có nội dung từ một nhánh | DRAFT | 3 | B8, B10 |
| 8 | B | W | Trả danh sách bản ghi | return | — | Đã lưu | Web thay dòng tương ứng | 3 | B8, W3 |
| 9 | W | GV | Hiển thị nháp để kiểm duyệt | return | — | Đủ dữ liệu | Kết thúc trước thao tác công bố | 3 | W3 |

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

| STT | Từ alias | Đến alias | Nhãn message | Loại | Frame/nhánh | Điều kiện guard | Kết quả | Bước UC | Evidence |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | GV | W | Sửa bản ghi và chọn công bố | sync | — | Chưa PUBLISHED | Web kiểm tra nhận xét | 1 | W3 |
| 2 | W | B | PUT R/{reviewId} | sync | — | Có thay đổi từ form | Xác minh phạm vi, lưu trường và reviewer | 2 | B12, B14, W3 |
| 3 | B | W | Trả DRAFT | return | — | Lưu thành công | Web tiếp tục công bố | 2 | B12, W3 |
| 4 | W | B | POST R/{reviewId}/publish | sync | — | Sau khi PUT thành công | Kiểm tra rating, comment, trạng thái | 3 | B12, B14 |
| 5 | B | B | Lưu PUBLISHED và xếp TEACHER_COMMENT | sync | alt thành công | Điểm 1–5, có nhận xét | Ghi publishedAt và reviewer | 3 | B12 |
| 6 | B | W | Trả bản đã công bố | return | alt thành công | Đã lưu | Web thay bản ghi | 3 | B12, W3 |
| 7 | W | GV | Hiển thị đã công bố | return | alt thành công | Kết quả hợp lệ | Kết thúc phiên | 3 | W3 |
| 8 | B | W | Trả lỗi kiểm tra | return | alt lỗi | Điểm sai hoặc lời nhận xét rỗng | DRAFT từ lần PUT vẫn còn | X1 | B12 |
| 9 | W | GV | Hiển thị lỗi công bố | return | alt lỗi | POST thất bại | Cho kiểm tra lại | X1 | W3 |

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

| STT | Từ alias | Đến alias | Nhãn message | Loại | Frame/nhánh | Điều kiện guard | Kết quả | Bước UC | Evidence |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | HV | M | Mở tab Nhận xét trong chi tiết Khóa học | sync | — | Vào được màn hình | Khởi chạy đọc khi cần | 1 | M1 |
| 2 | M | B | GET /api/v1/student/courses/{courseId}/reviews | sync | — | Phiên STUDENT | Dùng ID người gọi từ phiên | 1 | B13, M2 |
| 3 | B | B | Kiểm tra quyền và lọc PUBLISHED | sync | — | Thuộc Khóa học | Sắp xếp theo publishedAt giảm dần | 2 | B13 |
| 4 | B | M | Trả danh sách đã lọc | return | — | Đủ quyền | Danh sách có thể rỗng | 2 | B13, M2 |
| 5 | M | HV | Hiển thị kỳ và nhận xét đã công bố | return | alt có dữ liệu | Danh sách có mục | Đọc đánh giá của chính mình | 3 | M1 |
| 6 | M | HV | Hiển thị trạng thái trống | return | alt rỗng | Chưa có bản PUBLISHED | Kết thúc lượt đọc | A1 | M1 |

Backend hoạt động ở 2–4. Khung alt 5–6. Đây là phiên đọc sau công bố, không nối lời gọi trực tiếp từ Web hay giữ activation của Giáo viên.

## E. Bằng chứng và giới hạn

| Thành phần | Mức phủ | Giới hạn theo vai trò và nguồn |
| --- | --- | --- |
| Backend | CONFIRMED | Các API dashboard dùng teacherId của caller. Controller dashboard chấp nhận TEACHER/ADMIN, nhưng truy vấn không mở mọi Khóa học khi caller là Admin. API hồ sơ có guard riêng cho Admin. API tạo nháp, sửa và công bố nhận Admin hoặc đúng Giáo viên. |
| Web | CONFIRMED | Tổng quan TeacherOverviewPage dành cho Giáo viên. Admin có dashboard khác và có thể đọc hồ sơ, xem tab nhận xét ở Khóa học PRO_MAX. Nút AI/sửa/công bố chỉ hiện cho Giáo viên. Hàm getStudentReviews có trong client Web, chưa thấy UI của Học viên trong phạm vi Admin/Giáo viên. |
| Mobile | PARTIAL | CONFIRMED cho Học viên vào được màn hình chi tiết và đọc nhận xét, không có màn hình dashboard Giáo viên trong luồng này. Lối vào chi tiết đòi requireActiveStudent trước khi mở tab. Với Khóa học ENDED và gói hết hạn, API nhận xét cho thành viên ACTIVE đọc nhưng có thể bị chặn từ màn hình chi tiết. Xem [UC03, mục E](UC03-weekly-learning.md). |

Một nhận xét có thể mang aiDraft=true khi nội dung do mẫu sinh, và cờ này không tự xác nhận phần nào còn là văn bản AI sau chỉnh sửa. Trạng thái PUBLISHED ở đúng bản ghi, người duyệt và thời điểm công bố là bằng chứng phát hành. Snapshot nhận xét dựa trên các bài có ngày availableFrom, nếu thiếu mới xét deadlineAt rồi createdAt trong kỳ. activeDays là số ngày khác nhau có bài nộp, không phải số ngày mở ứng dụng. Không dùng dữ liệu thật hay khẳng định Gemini, scheduler hoặc kênh thông báo đã chạy trong môi trường vận hành. [B7–B12]

| Khóa | Vị trí mã nguồn và symbol |
| --- | --- |
| B1 | `BE:src/main/java/com/example/english_app/service/course/TeacherDashboardService.java:65-114` — TeacherDashboardService.scope, hằng số rủi ro |
| B2 | `BE:src/main/java/com/example/english_app/service/course/TeacherDashboardService.java:261-396` — atRiskStudents, flaggedEnrollments, signals, countMissed |
| B3 | `BE:src/main/java/com/example/english_app/service/course/TeacherDashboardService.java:452-475` — commonMistakes |
| B4 | `BE:src/main/java/com/example/english_app/service/course/TeacherDashboardService.java:191-258` — scoreDistribution, band, median |
| B5 | `BE:src/main/java/com/example/english_app/controller/course/TeacherDashboardController.java:41-150` — overview, scoreDistribution, commonMistakes |
| B5a | `BE:src/main/java/com/example/english_app/service/course/TeacherOverviewService.java:26-44` — overview, tải các phần độc lập |
| B6 | `BE:src/main/java/com/example/english_app/service/course/TeacherStudentProgressService.java:48-115` — getProgress, unlessNoPlacement |
| B6a | `BE:src/main/java/com/example/english_app/controller/course/TeacherStudentController.java:53-77` — progress |
| B6b | `BE:src/main/java/com/example/english_app/service/course/CourseAccessService.java:101-114` — requireStudentViewer |
| B7 | `BE:src/main/java/com/example/english_app/scheduler/CourseReviewScheduler.java:43-170` — runDailyReviewChecks, generatePendingReviews |
| B8 | `BE:src/main/java/com/example/english_app/service/course/CourseReviewService.java:170-198` — generateAiDrafts |
| B9 | `BE:src/main/java/com/example/english_app/service/course/CourseReviewStatsService.java:27-118` — aggregatePeriodStats, isAssignmentInPeriod |
| B10 | `BE:src/main/java/com/example/english_app/service/course/AiCourseReviewService.java:37-146` — generateDraftReview, draftWithAi, normalizeRatings |
| B10a | `BE:src/main/java/com/example/english_app/service/course/AiCourseReviewService.java:149-214` — buildRuleBasedDraft |
| B11 | `BE:src/main/java/com/example/english_app/service/integration/AiTextService.java:29-34` — cấu hình Gemini |
| B11a | `BE:src/main/java/com/example/english_app/service/integration/AiTextService.java:72-133` — generateFinalFeedback, generateJson |
| B12 | `BE:src/main/java/com/example/english_app/service/course/CourseReviewService.java:69-167` — saveReviewDraft, publishReview |
| B13 | `BE:src/main/java/com/example/english_app/controller/course/StudentCourseReviewController.java:22-45` — getMyReviews |
| B13a | `BE:src/main/java/com/example/english_app/service/course/CourseReviewService.java:228-237` — getStudentReviews |
| B13b | `BE:src/main/java/com/example/english_app/service/course/CourseAccessService.java:175-191` — requireAlumniViewer |
| B14 | `BE:src/main/java/com/example/english_app/controller/course/TeacherCourseReviewController.java:38-90` — các route và kiểm tra vai trò trên nhận xét |
| W1 | `WEB:src/pages/TeacherOverviewPage.tsx:59-89` — TeacherOverviewPage, Promise.allSettled |
| W1a | `WEB:src/pages/TeacherOverviewPage.tsx:169-202` — bảng cần chú ý, lỗi phổ biến, nút hồ sơ và phân bố điểm |
| W1b | `WEB:src/services/teacherDashboardInsightsService.ts:143-169` — teacherDashboardInsights |
| W2 | `WEB:src/pages/StudentDetailPage.tsx:79-120` — loadStudent, tải tiến độ cá nhân |
| W2a | `WEB:src/services/courseService.ts:140-141` — courseService.getStudentProgress |
| W2b | `WEB:src/pages/DashboardPage.tsx:348-356` — DashboardPage, phân trang theo role |
| W3 | `WEB:src/components/courses/CourseReviewsTab.tsx:54-150` — tải theo kỳ, handleBatchAiDraft, handleSingleAiDraft, handlePublish |
| W3a | `WEB:src/components/courses/CourseReviewsTab.tsx:336-391` — nút của Giáo viên và cập nhật thẻ |
| W3b | `WEB:src/components/courses/CourseReviewsTab.tsx:407-459` — EditReviewModal, handleSaveDraft, handlePublish |
| W3c | `WEB:src/services/courseReviewService.ts:6-36` — courseReviewService |
| W3d | `WEB:src/pages/CourseDetailPage.tsx:66-76` — CourseDetailPage, điều kiện tab PRO_MAX |
| M1 | `MOBILE:lib/features/classroom/presentation/pages/classroom_pages.dart:887-899` — _loadTab |
| M1a | `MOBILE:lib/features/classroom/presentation/pages/classroom_pages.dart:980-993` — _loadReviews |
| M1b | `MOBILE:lib/features/classroom/presentation/pages/classroom_pages.dart:1375-1492` — _buildReviewsTab |
| M2 | `MOBILE:lib/features/classroom/data/data_sources/classroom_remote_data_source.dart:96-97` — ClassroomRemoteDataSource.reviews |
| M2a | `MOBILE:lib/features/classroom/data/repositories/classroom_repository_impl.dart:246-252` — ClassroomRepositoryImpl.reviews |
| DB6 | `BE:src/main/resources/db/migration/V107__course_reviews.sql:1-32` — course_reviews, ràng buộc duy nhất theo khóa, Học viên và kỳ |
| T6 | `BE:src/test/java/com/example/english_app/service/course/CourseReviewServiceTest.java:101-194` — saveReviewDraft_success, publishReview_success, getStudentReviews_returnsPublishedOnly |

Các dòng hậu tố a–d bổ sung bằng chứng cho khóa cùng số. Phạm vi đọc test ở đây là đối chiếu điều kiện và kết quả kỳ vọng trong mã kiểm thử tĩnh.
