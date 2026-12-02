# UC04 · Quản lý nội dung khóa học

Sáu Use Case con mô tả các mục tiêu độc lập. Trong mỗi phiên, Giáo viên hoặc Admin thao tác trên Web. Học viên đọc kết quả ở một phiên Mobile khác qua [UC03](UC03-weekly-learning.md). Mã chứng cứ ở mục E. Trong bảng API, tiền tố chung là `/api/v1`, `K = /courses/{courseId}`, `L = /teacher/courses/{courseId}/activities/{activityId}`, `w` là weekId, `a` là activityId và `m` là materialId.

## A. Đặc tả Use Case

### UC04.01 · Soạn kế hoạch tuần

| Trường | Nội dung |
| --- | --- |
| Mã Use Case | UC04.01 |
| Tên Use Case | Soạn kế hoạch tuần |
| Mục tiêu/Mô tả | Tạo tuần nháp và sắp nội dung theo ngày cho khóa đang phụ trách. |
| Tác nhân chính/phụ | Giáo viên phụ trách khóa hoặc Admin. Mỗi người khởi phát phiên riêng. |
| Kích hoạt | Mở Lộ trình rồi chọn thêm tuần hoặc hoạt động. |
| Tiền điều kiện | Khóa chưa ENDED; vai trò qua controller và được requireWeekPlanner chấp nhận. |
| Hậu điều kiện thành công | Một tuần mới ở DRAFT; các hoạt động gắn đúng tuần và ngày. Web đọc lại kế hoạch. |
| Hậu điều kiện thất bại | Nếu trùng số tuần hoặc thông tin hoạt động sai, thao tác tương ứng bị từ chối. Tuần đã tạo ở yêu cầu trước vẫn tồn tại. |
| Quy tắc nghiệp vụ | BR04.1 Số tuần duy nhất trong khóa, lưu tác giả. BR04.2 Tạo dùng quyền lập kế hoạch; sửa/xóa tuần hoặc hoạt động kiểm tra chủ sở hữu đối tượng, Admin có thể xử lý mọi mục. Kiểm tra thêm bài nộp khi đổi nội dung/vị trí hoặc xóa [B1–B3,W1–W3]. |

### UC04.02 · Xuất bản tuần học

| Trường | Nội dung |
| --- | --- |
| Mã Use Case | UC04.02 |
| Tên Use Case | Xuất bản tuần học |
| Mục tiêu/Mô tả | Cho phép Học viên đọc tuần và tạo hoặc đồng bộ bài tập từ các hoạt động có chấm. |
| Tác nhân chính/phụ | Giáo viên phụ trách khóa hoặc Admin. Mỗi người khởi phát phiên riêng. |
| Kích hoạt | Chọn xuất bản hoặc xuất bản lại tuần. |
| Tiền điều kiện | Khóa chưa ENDED; tác nhân có quyền lập kế hoạch. Tuần thuộc khóa và có ít nhất một hoạt động. |
| Hậu điều kiện thành công | Backend lưu PUBLISHED và publishedAt, tạo/liên kết hoặc cập nhật bài tương ứng. Lần đầu xếp thông báo cho Học viên đủ điều kiện. |
| Hậu điều kiện thất bại | Tuần rỗng, khóa đóng hoặc sai tuần bị từ chối trước khi lưu kết quả xuất bản. |
| Quy tắc nghiệp vụ | BR04.3 Khóa ghi bản ghi tuần. Bỏ qua MATERIAL và LIVE_SESSION khi sinh bài. BR04.4 Có bài nộp thì chỉ cập nhật tiêu đề/mô tả bài đã liên kết. Chỉ lần xuất bản đầu xếp thông báo [B4,B5]. |

### UC04.03 · Sao chép tuần học

| Trường | Nội dung |
| --- | --- |
| Mã Use Case | UC04.03 |
| Tên Use Case | Sao chép tuần học |
| Mục tiêu/Mô tả | Tái sử dụng nội dung tuần thành bản nháp độc lập. |
| Tác nhân chính/phụ | Giáo viên phụ trách khóa hoặc Admin. Mỗi người khởi phát phiên riêng. |
| Kích hoạt | Chọn Sao chép tại tuần nguồn. |
| Tiền điều kiện | Web cho chọn trên tuần còn sửa được và khóa chưa kết thúc. Backend cần xác định được nguồn và tác nhân có quyền lập kế hoạch tại khóa đích. |
| Hậu điều kiện thành công | Tạo tuần DRAFT và hoạt động mới, có tác giả hiện tại. Bản sao không gắn Assignment hay bản ghi điểm danh cũ. |
| Hậu điều kiện thất bại | Số tuần đích đã tồn tại hoặc khóa đích ENDED thì chưa lưu tuần mới. |
| Quy tắc nghiệp vụ | BR04.5 Web gửi số tuần, ngày bắt đầu, tiêu đề, duy trì cùng khóa. API có targetCourseId tùy chọn; chỉ đích được kiểm tra requireWeekPlanner trong copyWeek. BR04.6 Sao chép ID học liệu, hạn tùy chỉnh theo giá trị gốc; buổi trực tiếp tính lại mốc giờ và bỏ liên kết bản ghi hình [W4,B6]. |

### UC04.04 · Quản lý học liệu khóa học

| Trường | Nội dung |
| --- | --- |
| Mã Use Case | UC04.04 |
| Tên Use Case | Quản lý học liệu khóa học |
| Mục tiêu/Mô tả | Đưa tệp đến danh mục tài liệu để Học viên đủ quyền có thể mở. |
| Tác nhân chính/phụ | Giáo viên phụ trách khóa hoặc Admin. Mỗi người khởi phát phiên riêng. |
| Kích hoạt | Mở Tài liệu trong khóa và chọn tải tệp. |
| Tiền điều kiện | Phiên Admin hoặc Giáo viên của khóa. Khi thay đổi tài liệu cũ, yêu cầu quyền theo người tải lên. |
| Hậu điều kiện thành công | Backend lưu thông tin tệp và khóa học rồi trả TeachingMaterialResponse; Web tải lại danh mục. Học viên thấy ở lần đọc danh mục tiếp theo. |
| Hậu điều kiện thất bại | Thiếu tên, thiếu tệp khi tạo hoặc tệp quá giới hạn ở Web thì chưa gửi. Sai tài liệu/phạm vi ở Backend thì không thực hiện sửa. |
| Quy tắc nghiệp vụ | BR04.7 Backend kiểm tra khóa, loại tệp và tên, đưa tệp lên Cloudinary trước khi lưu metadata. Sửa/xóa dùng requireOwnerOrAdmin; quyền chỉnh học liệu khác quyền lập kế hoạch tuần [W5,B1,B7]. |

### UC04.05 · Xếp lịch học trực tiếp

| Trường | Nội dung |
| --- | --- |
| Mã Use Case | UC04.05 |
| Tên Use Case | Xếp lịch học trực tiếp |
| Mục tiêu/Mô tả | Thêm buổi học lặp theo thứ và giờ trên các tuần đã chọn. |
| Tác nhân chính/phụ | Giáo viên phụ trách khóa hoặc Admin. Mỗi người khởi phát phiên riêng. |
| Kích hoạt | Chọn xếp lịch định kỳ trong Lộ trình. |
| Tiền điều kiện | Khóa PRO_MAX chưa ENDED, người gọi có quyền lập kế hoạch; đã có tuần đích để phát sinh buổi. |
| Hậu điều kiện thành công | Backend lưu từng hoạt động LIVE_SESSION/SCHEDULED khả dụng và trả số tạo, số bỏ qua cùng lý do. Web nạp lại kế hoạch. |
| Hậu điều kiện thất bại | Mẫu không hợp lệ, sai quyền, khóa đã kết thúc hoặc sai gói thì không tạo thành công theo yêu cầu. |
| Quy tắc nghiệp vụ | BR04.8 Không gửi weekIds hoặc gửi danh sách rỗng áp dụng trên toàn bộ tuần của khóa. Lịch trùng trong khóa hoặc Giáo viên trùng ca ở khóa khác được bỏ qua riêng từng tuần [W6,B8]. |

### UC04.06 · Cập nhật điểm danh

| Trường | Nội dung |
| --- | --- |
| Mã Use Case | UC04.06 |
| Tên Use Case | Cập nhật điểm danh |
| Mục tiêu/Mô tả | Xem chuyên cần của buổi và sửa trạng thái của một Học viên. |
| Tác nhân chính/phụ | Giáo viên phụ trách khóa hoặc Admin. Mỗi người khởi phát phiên riêng. |
| Kích hoạt | Mở Điểm danh trên một hoạt động trực tiếp. |
| Tiền điều kiện | Vai trò được controller chấp nhận, có quyền lập kế hoạch khóa, hoạt động LIVE_SESSION thuộc khóa. Người được chọn từ danh sách ACTIVE trên Web. |
| Hậu điều kiện thành công | Backend tạo hoặc cập nhật CourseLiveAttendance. Web thay dòng theo studentId và tính lại số có mặt, đến muộn, vắng. |
| Hậu điều kiện thất bại | Buổi không tồn tại/không thuộc khóa, không đủ quyền hoặc người dùng không tồn tại thì trả lỗi. Web giữ lỗi để người dùng xử lý. |
| Quy tắc nghiệp vụ | BR04.9 Chưa có bản ghi thì GET biểu diễn ABSENT, không tự ghi vắng. BR04.10 PUT cho ON_TIME/LATE/ABSENT/EXCUSED, có thể khởi tạo bản ghi, không cộng thời lượng vào hoạt động ngày ở thao tác thủ công [B9,W7]. |

## B. Kịch bản Use Case

### UC04.01 · Soạn kế hoạch tuần

| Bước | Tác nhân | Hệ thống |
| --- | --- | --- |
| 1 | Mở Lộ trình của khóa và chọn thêm tuần. | Web tải các tuần và mở biểu mẫu có số tuần, ngày bắt đầu, tiêu đề, mục tiêu. |
| 2 | Điền thông tin và lưu tuần. | Backend kiểm tra quyền, số tuần; tạo tuần nháp. Web tải lại tuần vừa tạo. |
| 3 | Thêm hoạt động vào ngày và chọn loại, nội dung, tệp liên quan. | Web kiểm tra trường theo loại. Backend kiểm tra khóa, tuần, ngày và tham chiếu rồi lưu hoạt động. |
| 4 | Xem lại kế hoạch. | Web đọc lại tuần chứa hoạt động vừa lưu. |

**Luồng thay thế**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/Kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| A04.01a | 2–3 | Cần chỉnh một mục đã có | Sửa thuộc tính hoặc chuyển vị trí. Web có thể gửi lệnh di chuyển rồi mới gửi lệnh sửa. | 4 | Lệnh di chuyển và chỉnh sửa có phản hồi riêng. |
| A04.01b | 2 | Cần bỏ một mục | Sau xác nhận trên Web, Backend kiểm tra chủ sở hữu và các bài nộp. Với hoạt động đơn lẻ đã có bài nộp, tách bài tập thành bài độc lập; nếu chưa có bài nộp, xóa bài liên kết. | 4 | Danh sách cập nhật theo kết quả thao tác. |

**Luồng ngoại lệ**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/Kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| E04.01a | 2 | Trùng số tuần hoặc khóa ENDED | Backend trả COURSE_WEEK_EXISTS hoặc COURSE_CLOSED. | Kết thúc | Web hiển thị lỗi lưu. |
| E04.01b | 3 | Sai ngày/loại, tệp ngoài khóa hoặc sai quyền sửa | Backend từ chối ghi hoạt động. | Kết thúc | Giữ tuần đã có. |
| E04.01c | A04.01a/b | Đổi vị trí tuần hoặc xóa cả tuần có bài đã nộp | Backend từ chối bằng COURSE_WEEK_HAS_SUBMISSIONS. | Kết thúc | Tuần vẫn tồn tại. |

| Bước/nhánh/BR | API hoặc event | Symbol/file | Trạng thái và thay đổi dữ liệu | Evidence |
| --- | --- | --- | --- | --- |
| 1–2, E04.01a, BR04.1 | GET K/weeks/details; POST K/weeks | WeeklyPlanTab.saveWeek, CourseWeekService.createWeek | Gửi weekNumber, startDate, title, goal; trả tuần DRAFT và nạp lại. | W1,W2,B2 |
| 3–4, E04.01b, BR04.2 | POST K/weeks/{w}/activities | ActivityFormModal.submit, CourseActivityService.addActivity | Lưu dayOfWeek, activityType, refId và các trường theo loại. Hoạt động không tự sinh bài qua lệnh thêm. | W2,W3,B3,B4 |
| A04.01a/b, E04.01c | PUT K/weeks/{w}, PUT K/weeks/reorder; PUT/DELETE K/weeks/{w}/activities/{a}, PUT …/{a}/move; DELETE K/weeks/{w} | CourseWeekService, CourseActivityService | Đối chiếu chủ sở hữu và ràng buộc bài nộp theo từng lệnh; khi chuyển rồi sửa có hai giao dịch riêng. | W2,W3,B1–B3 |

### UC04.02 · Xuất bản tuần học

| Bước | Tác nhân | Hệ thống |
| --- | --- | --- |
| 1 | Chọn một tuần có hoạt động, nhấn xuất bản. | Web đánh dấu tuần đang xử lý và gửi yêu cầu. |
| 2 | Chờ xử lý kế hoạch. | Backend kiểm tra quyền, khóa bản ghi tuần, duyệt hoạt động và sinh bài cho loại đủ điều kiện. |
| 3 | Nhận kết quả. | Backend đánh dấu tuần đã công bố, ghi thời điểm. Lần đầu xếp thông báo theo từng Học viên ACTIVE có gói đủ quyền. |
| 4 | Xem trạng thái tuần. | Web xóa kết quả tiến độ đã giữ cho tuần và tải lại lộ trình. Học viên có thể đọc tuần từ Mobile trong phiên sau. |

**Luồng thay thế**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/Kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| A04.02a | 2 | Tuần đã từng công bố | Duyệt lại hoạt động; tạo bài còn thiếu, cập nhật bài đã có. Có bài nộp thì bảo toàn nội dung/hạn hiện có, vẫn cập nhật tiêu đề và mô tả. | 3 | PUBLISHED, publishedAt được ghi lại, không xếp thông báo lần đầu. |
| A04.02b | 2 | Có hoạt động học liệu hoặc buổi trực tiếp | Bỏ qua bước sinh bài cho các hoạt động này. | 3 | Tuần vẫn được công bố, kể cả khi chỉ có loại không sinh bài. |

**Luồng ngoại lệ**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/Kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| E04.02a | 1–2 | Tuần rỗng, khóa ENDED, tuần sai khóa hoặc không đủ quyền | Web vô hiệu hóa nút khi tuần rỗng; nếu Backend nhận yêu cầu, kiểm tra điều kiện và trả lỗi. | Kết thúc | Không công bố tuần từ yêu cầu bị từ chối. |

| Bước/nhánh/BR | API hoặc event | Symbol/file | Trạng thái và thay đổi dữ liệu | Evidence |
| --- | --- | --- | --- | --- |
| 1–3, A04.02a/b, E04.02a, BR04.3–4 | POST K/weeks/{w}/publish | publishWeek, AssignmentDeadlines.forActivity | Tạo hoặc đồng bộ Assignment và liên kết hoạt động, lưu CourseWeek.PUBLISHED, xếp thông báo lần đầu. | W2,B4,B5 |
| 4 | GET K/weeks/details; ở phiên Học viên GET /student/courses/{courseId}/weeks | loadRoadmap, getPublishedWeekDetailsForStudent | Web đọc lại kế hoạch, Mobile chỉ đọc tuần công bố và chưa có ID bài khi bài chưa mở. | W2,M1,B10 |

### UC04.03 · Sao chép tuần học

| Bước | Tác nhân | Hệ thống |
| --- | --- | --- |
| 1 | Mở Sao chép tại tuần nguồn rồi chọn số tuần, ngày bắt đầu và tiêu đề. | Web giữ courseId hiện tại và ID tuần nguồn. |
| 2 | Xác nhận sao chép. | Backend xác định khóa đích, kiểm tra quyền và số tuần, lưu tuần DRAFT, chép các hoạt động đủ điều kiện. |
| 3 | Xem bản sao. | Web đóng biểu mẫu và tải lại lộ trình với tuần mới được chọn. |

**Luồng thay thế**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/Kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| A04.03a | 2 | Tiêu đề gửi trống | Backend ghép số tuần mới với tên nguồn đã bỏ tiền tố tuần. | 3 | Có tiêu đề cho bản nháp. |

**Luồng ngoại lệ**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/Kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| E04.03a | 1–2 | Thiếu ngày trên Web, trùng số tuần ở Backend hoặc khóa đích đã kết thúc | Web chặn khi thiếu ngày; Backend từ chối các điều kiện còn lại. | Kết thúc | Không tạo bản sao thành công. |

| Bước/nhánh/BR | API hoặc event | Symbol/file | Trạng thái và thay đổi dữ liệu | Evidence |
| --- | --- | --- | --- | --- |
| 1–3, A04.03a, E04.03a, BR04.5–6 | POST K/weeks/{w}/copy, GET K/weeks/details | CopyWeekModal.handleSubmit, CourseWeekService.copyWeek | Nguồn giữ nguyên, tạo DRAFT và hoạt động mới. API có thể bỏ buổi trực tiếp khi đích không PRO_MAX; Web hiện chỉ dùng cùng khóa. | W2,W4,B6 |

### UC04.04 · Quản lý học liệu khóa học

| Bước | Tác nhân | Hệ thống |
| --- | --- | --- |
| 1 | Mở Tài liệu của khóa, chọn tải tài liệu lên. | Web nạp danh sách, mở biểu mẫu nhập tên và chọn tệp. |
| 2 | Chọn tệp, nhập tên và lưu. | Web gửi multipart. Backend xác minh quyền, loại tệp và tên, upload rồi lưu metadata cùng khóa, người tải. |
| 3 | Xem tài liệu vừa thêm. | Backend phát sự kiện thay đổi tài liệu và gọi thông báo cho khóa. Web nạp lại danh mục. |

**Luồng thay thế**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/Kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| A04.04a | 2 | Sửa tài liệu được phép | Đổi tên qua JSON hoặc thay tệp qua multipart; Web nhận phản hồi và tải lại danh mục. | 3 | Danh mục phản ánh bản cập nhật, không lặp thao tác tạo mới. |
| A04.04b | 1 | Chọn xóa tài liệu được phép | Xác nhận, Backend kiểm tra khóa/quyền, xóa bản ghi; Web tải lại dữ liệu. | Kết thúc | Tài liệu không còn trong danh mục. |

**Luồng ngoại lệ**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/Kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| E04.04a | 2 | Thiếu tên, thiếu tệp mới, tệp vượt 10 MB trên Web, hoặc sai quyền sở hữu khi sửa | Web chặn lỗi nhập liệu hoặc hiện lỗi API. | Kết thúc | Không có xác nhận đã lưu. |

| Bước/nhánh/BR | API hoặc event | Symbol/file | Trạng thái và thay đổi dữ liệu | Evidence |
| --- | --- | --- | --- | --- |
| 1–3, BR04.7, E04.04a | GET/POST K/materials | MaterialFormModal.submit, TeachingMaterialService.uploadAndCreateMaterial | Multipart file, title; lưu metadata Cloudinary vào TeachingMaterial và phát sự kiện. | W1,W5,B1,B7 |
| A04.04a/b | PUT/DELETE K/materials/{m}, PUT K/materials/{m}/file | courseContentService, TeachingMaterialService | Cập nhật metadata, thay file hoặc xóa; Web tải lại; đọc Mobile qua GET K/materials và GET K/materials/{m}/view. | W5,B7,M1 |

### UC04.05 · Xếp lịch học trực tiếp

| Bước | Tác nhân | Hệ thống |
| --- | --- | --- |
| 1 | Chọn xếp lịch định kỳ, giờ, thứ, thời lượng, liên kết, tiêu đề và các tuần. | Web kiểm tra tiêu đề và tiền tố HTTP(S) của liên kết. |
| 2 | Gửi lịch. | Backend kiểm tra khóa, gói và quyền, duyệt từng tuần, tính thời điểm buổi theo ngày đầu tuần. |
| 3 | Xem số buổi đã thêm. | Với tuần không trùng giờ, Backend lưu hoạt động SCHEDULED. Trả appliedCount, skippedCount, messages, createdActivities; Web nạp lại lộ trình. |

**Luồng thay thế**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/Kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| A04.05a | 2 | Chọn tất cả tuần | Backend duyệt toàn bộ tuần hiện có của khóa. | 3 | Áp dụng lịch theo tập tuần thực tế. |
| A04.05b | 2 | Có tuần trùng lịch khóa hoặc trùng ca Giáo viên | Tăng skippedCount và thêm lý do, tiếp tục xét tuần kế tiếp. | 3 | Có thể chỉ áp dụng một phần hoặc không tạo buổi nào. |

**Luồng ngoại lệ**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/Kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| E04.05a | 1–2 | Thiếu tiêu đề/URL hợp lệ trên Web, sai gói ở Backend hoặc khóa đã kết thúc | Web dừng ở biểu mẫu hoặc Backend trả LIVE_SESSION_NOT_ALLOWED/COURSE_CLOSED. | Kết thúc | Không nhận kết quả tạo lịch thành công. |

| Bước/nhánh/BR | API hoặc event | Symbol/file | Trạng thái và thay đổi dữ liệu | Evidence |
| --- | --- | --- | --- | --- |
| 1–3, A04.05a/b, E04.05a, BR04.8 | POST /teacher/courses/{courseId}/live-sessions/apply-schedule | ApplyRecurringLiveModal.handleSubmit, applyRecurringSchedule | weekIds tùy chọn, dayOfWeek 1–7, liveStartsAt, liveDurationMinutes 1–300, liveMeetingUrl, title, note. Lưu lịch theo từng tuần không xung đột. | W6,B8 |

### UC04.06 · Cập nhật điểm danh

| Bước | Tác nhân | Hệ thống |
| --- | --- | --- |
| 1 | Mở Điểm danh của buổi học. | Backend đối chiếu quyền và buổi, ghép ghi danh ACTIVE với các bản điểm danh. Web hiện danh sách. |
| 2 | Chọn Học viên, chọn trạng thái, có thể nhập ghi chú rồi lưu. | Backend đọc bản ghi theo buổi và Học viên, gán trạng thái, cập nhật ghi chú khi được gửi và lưu. |
| 3 | Đọc kết quả. | Web thay đúng dòng bằng phản hồi, tính lại số có mặt, muộn, vắng, đóng dòng sửa. |

**Luồng thay thế**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/Kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| A04.06a | 1–2 | Chưa có bản điểm danh | GET hiện ABSENT; nếu có lệnh sửa thì PUT tạo bản ghi với joinedAt hiện tại và thời lượng mặc định theo buổi (thiếu thì 60 phút). | 3 | Trạng thái được lưu là lựa chọn của người sửa. |

**Luồng ngoại lệ**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/Kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| E04.06a | 1–2 | Buổi không thuộc khóa, sai loại, người dùng không tồn tại hoặc sai quyền | Backend trả lỗi. Web hiển thị lỗi tải hoặc lỗi lưu. | Kết thúc | Không thay dòng bằng kết quả mới. |

| Bước/nhánh/BR | API hoặc event | Symbol/file | Trạng thái và thay đổi dữ liệu | Evidence |
| --- | --- | --- | --- | --- |
| 1, BR04.9 | GET L/attendances | getLiveAttendances, LiveAttendanceModal | Hiển thị ABSENT khi thiếu bản ghi; ON_TIME và LATE tính vào có mặt, LATE còn tính vào đến muộn. | W7,B9 |
| 2–3, A04.06a, E04.06a, BR04.10 | PUT L/attendances/{studentId} | handleSaveAttendance, updateLiveAttendance | Gửi status, note tùy chọn; trả StudentLiveAttendanceDto, Web dùng phản hồi thay dòng, không đọc lại toàn bộ. | W7,B9 |

## C. Dữ liệu để sinh sơ đồ Use Case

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

Không cần include giữa soạn, sao chép, công bố, xếp lịch và điểm danh. Tạo bản nháp không bắt buộc công bố trong cùng phiên; từng lệnh có tác nhân khởi phát và kết quả riêng [W2,W4,W6,W7].

## D. Dữ liệu để sinh sơ đồ tuần tự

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

| STT | Từ alias | Đến alias | Nhãn message | Loại | Frame/nhánh | Guard | Kết quả | Bước UC | Evidence |
|---|---|---|---|---|---|---|---|---|---|
| 1 | GV | W | Chọn xuất bản tuần | sync | Chung | Có hoạt động, khóa chưa kết thúc | Web khóa nút trong lúc gửi | 1 | W2 |
| 2 | W | B | Xuất bản tuần | sync | Chung | courseId, weekId | Bắt đầu giao dịch | 1–2 | W2,B2,B4 |
| 3 | B | B | Kiểm tra quyền, khóa tuần và lấy hoạt động | sync | Chung | Đúng khóa, có quyền, tuần có hoạt động | Ghi nhận có phải lần đầu công bố | 2 | B1,B4 |
| 4 | B | B | Xác định loại, nội dung, ngày mở và hạn | sync | loop hoạt động có chấm | Loại khác MATERIAL và LIVE_SESSION | Dữ liệu cho bài tập | 2 | B4,B5 |
| 5 | B | B | Tạo bài, gắn vào hoạt động | sync | alt mới | Chưa có bài liên kết | Assignment mới | 2 | B4 |
| 6 | B | B | Đồng bộ bài đã có | sync | alt đã có | Có bài liên kết | Luôn cập nhật tiêu đề/mô tả, giới hạn cập nhật nội dung khi có bài nộp | 2/A04.02a | B4 |
| 7 | B | B | Lưu trạng thái và thời điểm công bố | sync | Chung | Duyệt hết hoạt động | PUBLISHED | 3 | B4 |
| 8 | B | B | Xếp thông báo cho Học viên đủ quyền | sync | opt lần đầu | Chưa từng xuất bản | Ghi yêu cầu vào outbox | 3 | B4 |
| 9 | B | W | Trả thông tin tuần | return | Chung | Giao dịch thành công | Xóa dữ liệu tiến độ cục bộ của tuần | 3–4 | B4,W2 |
| 10 | W | B | Tải lại kế hoạch | sync | Chung | Phản hồi thành công | Đọc danh sách chi tiết | 4 | W2 |
| 11 | B | W | Trả tuần và hoạt động | return | Chung | Có quyền đọc | Chọn đúng tuần vừa công bố | 4 | B2,W2 |
| 12 | W | GV | Hiện kết quả | return | Chung | Đã tải lại | Tuần đã công bố | 4 | W2 |

Loop 4–6 biểu diễn phần xử lý sau khi bỏ qua hai loại không sinh bài. Alt 5/6 nằm trong loop. Opt 8 chỉ lần đầu. Activation Backend 2–9 bao gồm giao dịch publishWeek; 10–11 là lượt đọc mới. Học viên đọc tuần ở phiên SD03.01. Việc ghi thông báo vào outbox không xác nhận thiết bị đã nhận.

### SD04.02 · Điều chỉnh điểm danh

| STT | Từ alias | Đến alias | Nhãn message | Loại | Frame/nhánh | Guard | Kết quả | Bước UC | Evidence |
|---|---|---|---|---|---|---|---|---|---|
| 1 | GV | W | Mở danh sách điểm danh | sync | Chung | Chọn buổi trực tiếp | Mở hộp thoại | 1 | W2,W7 |
| 2 | W | B | Đọc điểm danh của buổi | sync | Chung | courseId, activityId | Kiểm tra quyền và hoạt động | 1 | W7,B9 |
| 3 | B | B | Ghép ghi danh đang hoạt động và điểm danh | sync | Chung | Buổi thuộc khóa | Tính số có mặt, muộn, vắng; thiếu bản ghi hiện ABSENT | 1 | B9 |
| 4 | B | W | Trả danh sách và tổng hợp | return | Chung | Đã đọc | Web nạp danh sách | 1 | B9,W7 |
| 5 | W | GV | Hiện bảng điểm danh | return | Chung | Dữ liệu khả dụng | Có thể chọn từng Học viên | 1 | W7 |
| 6 | GV | W | Chọn Học viên, sửa trạng thái và lưu | sync | Chung | Chọn dòng | Web khóa thao tác đang lưu | 2 | W7 |
| 7 | W | B | Gửi trạng thái và ghi chú tùy chọn | sync | Chung | activityId, studentId | Kiểm tra lại quyền và quan hệ buổi–khóa | 2 | B9,W7 |
| 8 | B | B | Khởi tạo bản điểm danh | sync | opt chưa có | Chưa tìm thấy bản ghi cho cặp buổi và Học viên | Gán người dùng, giờ hiện tại, thời lượng | 2/A04.06a | B9 |
| 9 | B | B | Lưu trạng thái và ghi chú đã gửi | sync | Chung | Người dùng tồn tại | Lưu CourseLiveAttendance | 2 | B9 |
| 10 | B | W | Trả dòng Học viên | return | Chung | Giao dịch thành công | Web thay dòng và tính lại tổng hợp | 3 | B9,W7 |
| 11 | W | GV | Hiện kết quả chỉnh sửa | return | Chung | Lưu thành công | Đóng chế độ sửa dòng | 3 | W7 |

Opt 8 chỉ dùng khi thiếu bản ghi. Activation Backend 2–4 chỉ đọc. Activation 7–10 là giao dịch ghi độc lập; khoảng người dùng đọc hoặc sửa biểu mẫu không giữ giao dịch. Luồng tự ghi khi Học viên vào học nằm tại SD03.02.

## E. Bằng chứng và giới hạn

| Mã | Tham chiếu mã nguồn | Phạm vi |
|---|---|---|
| W1 | WEB:src/pages/DashboardPage.tsx:175-203 — DashboardPage, chuyển hướng tài nguyên cũ; WEB:src/pages/CourseDetailPage.tsx:25-93 — TABS, openTab; WEB:src/pages/CourseDetailPage.tsx:197-205 — CourseDetailPage; WEB:src/lib/currentUser.ts:5-23 — currentUserId, canChangeItem | Hai vai trò có Lộ trình và Tài liệu, kiểm tra hiển thị ở Web. |
| W2 | WEB:src/services/courseWeekService.ts:9-36 — courseWeekService; WEB:src/components/courses/WeeklyPlanTab.tsx:80-101 — loadRoadmap; WEB:src/components/courses/WeeklyPlanTab.tsx:150-198 — saveWeek, publishWeek; WEB:src/components/courses/WeeklyPlanTab.tsx:220-297 — confirmDelete, đổi thứ tự và di chuyển; WEB:src/components/courses/WeeklyPlanTab.tsx:552-556 — canEditWeek; WEB:src/components/courses/WeeklyPlanTab.tsx:628-715 — thêm hoạt động, sao chép, sửa, xóa và xuất bản; WEB:src/components/courses/WeeklyPlanTab.tsx:883-900 — mở danh sách điểm danh; WEB:src/components/courses/WeeklyPlanTab.tsx:1017-1092 — nạp lại sau thay đổi | Nút, request và cập nhật màn hình. |
| W3 | WEB:src/components/courses/ActivityFormModal.tsx:69-127 — validate, submit | Payload và hai lệnh liên tiếp khi chuyển vị trí rồi sửa. |
| W4 | WEB:src/components/courses/CopyWeekModal.tsx:32-57 — handleSubmit | Web giữ nguyên khóa nguồn; không gửi targetCourseId. |
| W5 | WEB:src/pages/ResourceManagementPage.tsx:36-49 — ResourceManagementPage; WEB:src/pages/ResourceManagementPage.tsx:92-124 — loadMaterials, loadSyllabus, loadAll; WEB:src/pages/ResourceManagementPage.tsx:149-175 — xóa, onMaterialSaved, onLessonSaved; WEB:src/pages/ResourceManagementPage.tsx:286-319 — nút chỉnh tài liệu và biểu mẫu; WEB:src/components/resources/MaterialFormModal.tsx:40-75 — pick, submit; WEB:src/services/courseContentService.ts:4-40 — courseContentService | Đọc học liệu, metadata, tệp, và nhánh mã đề cương. |
| W6 | WEB:src/components/courses/WeeklyPlanTab.tsx:471-493 — nút lập lịch PRO_MAX; WEB:src/components/courses/ApplyRecurringLiveModal.tsx:44-73 — handleSubmit; WEB:src/services/liveSessionService.ts:17-21 — applyRecurringLiveSchedule | Chọn tuần, dữ liệu lịch, trả số tạo/bỏ qua. |
| W7 | WEB:src/services/liveSessionService.ts:23-38 — getLiveAttendances, updateLiveAttendance; WEB:src/components/courses/LiveAttendanceModal.tsx:30-82 — load, startEdit, handleSaveAttendance | Hai yêu cầu và cập nhật dòng. |
| B1 | BE:src/main/java/com/example/english_app/service/course/CourseAccessService.java:23-34 — requireTeacherOrAdmin; BE:src/main/java/com/example/english_app/service/course/CourseAccessService.java:53-59 — requireOwnerOrAdmin; BE:src/main/java/com/example/english_app/service/course/CourseAccessService.java:135-164 — requireWeekPlanner, requirePlanOwner | Phân quyền tại service. Quyền COURSE_PLAN_ANY được xét trong kế hoạch; controller tuần vẫn giới hạn TEACHER/ADMIN. |
| B2 | BE:src/main/java/com/example/english_app/controller/course/CourseWeekController.java:34-155 — phân quyền, createWeek đến publishWeek; BE:src/main/java/com/example/english_app/controller/course/CourseWeekController.java:164-180 — suggestWeek, copyWeek; BE:src/main/java/com/example/english_app/service/course/CourseWeekService.java:165-247 — getWeekDetails, createWeek, updateWeek; BE:src/main/java/com/example/english_app/service/course/CourseWeekService.java:255-341 — reorderWeeks; BE:src/main/java/com/example/english_app/service/course/CourseWeekService.java:345-371 — deleteWeek | Ràng buộc khóa, số tuần, thứ tự, quyền sở hữu, bài nộp. |
| B3 | BE:src/main/java/com/example/english_app/service/course/CourseActivityService.java:67-109 — addActivity; BE:src/main/java/com/example/english_app/service/course/CourseActivityService.java:112-186 — updateActivity; BE:src/main/java/com/example/english_app/service/course/CourseActivityService.java:191-305 — moveActivity, deleteActivity; BE:src/main/java/com/example/english_app/service/course/CourseActivityService.java:311-395 — validateActivity, checkLiveSessionConflicts | Loại hoạt động, ngày 1–7, tệp thuộc khóa, quan hệ với bài. |
| B4 | BE:src/main/java/com/example/english_app/service/course/CourseWeekPublishService.java:52-141 — publishWeek; BE:src/main/java/com/example/english_app/service/course/CourseWeekPublishService.java:145-180 — fixWords, notifyStudents, mapActivityTypeToModuleType | Tạo/đồng bộ bài, khóa ghi trên tuần, thời điểm công bố, outbox cho học viên đủ gói. |
| B5 | BE:src/main/java/com/example/english_app/service/course/AssignmentDeadlines.java:25-32 — forActivity | Hạn tùy chỉnh ưu tiên; nếu thiếu, lấy ngày đầu tuần cộng 6 ngày cho hoạt động ngày 1–4 hoặc 13 ngày cho ngày 5–7, lúc 23:59:59. |
| B6 | BE:src/main/java/com/example/english_app/service/course/CourseWeekService.java:537-623 — copyWeek; BE:src/main/java/com/example/english_app/dto/request/course/CopyCourseWeekRequest.java:12-20 — CopyCourseWeekRequest | Đích tùy chọn. Sao chép buổi trực tiếp chỉ vào khóa PRO_MAX; gán SCHEDULED và tính lại giờ từ ngày đầu tuần đích. |
| B7 | BE:src/main/java/com/example/english_app/controller/course/TeachingMaterialController.java:49-118 — getMaterials, viewMaterial, uploadeMaterial, deleteMaterial, updateMaterial, replaceMaterialFile; BE:src/main/java/com/example/english_app/service/course/TeachingMaterialService.java:100-159 — uploadAndCreateMaterial, getMaterialsByCourse; BE:src/main/java/com/example/english_app/service/course/TeachingMaterialService.java:170-246 — deleteMaterial, updateMaterialInfo, replaceMaterialFile; BE:src/main/java/com/example/english_app/service/course/TeachingMaterialService.java:287-296 — getMaterialContent | Lưu file ngoài và metadata, quyền tải lên/sửa/tải xuống. |
| B8 | BE:src/main/java/com/example/english_app/controller/course/TeacherLiveSessionController.java:23-48 — applySchedule; BE:src/main/java/com/example/english_app/dto/request/course/ApplyLiveScheduleRequest.java:19-43 — ApplyLiveScheduleRequest; BE:src/main/java/com/example/english_app/service/course/CourseLiveScheduleService.java:39-120 — applyRecurringSchedule | Ràng buộc request, xung đột lịch và danh sách phản hồi. |
| B9 | BE:src/main/java/com/example/english_app/controller/course/TeacherLiveSessionController.java:50-72 — getAttendances, updateAttendance; BE:src/main/java/com/example/english_app/service/course/CourseLiveScheduleService.java:210-280 — getLiveAttendances; BE:src/main/java/com/example/english_app/service/course/CourseLiveScheduleService.java:283-321 — updateLiveAttendance; BE:src/main/java/com/example/english_app/entity/enums/LiveAttendanceStatus.java:3-8 — LiveAttendanceStatus; BE:src/main/resources/db/migration/V108__live_session_schedule_and_attendance.sql:24-35 — course_live_attendances | Khóa duy nhất activity_id, student_id; xử lý xem/sửa. |
| B10 | BE:src/main/java/com/example/english_app/service/course/CourseWeekService.java:94-161 — getPublishedWeekDetailsForStudent, toStudentActivity | Ranh giới bàn giao Web → Backend → Mobile. |
| B11 | BE:src/main/java/com/example/english_app/controller/course/SyllabusController.java:35-94 — getSyllabus, createSyllabusItem, updateSyllabusItem, deleteSyllabusItem; BE:src/main/java/com/example/english_app/service/course/SyllabusService.java:41-75 — createSyllabusItem; BE:src/main/java/com/example/english_app/service/course/SyllabusService.java:89-154 — getSyllabusByCourseWithFilters, deleteSyllabusItem, updateSyllabusItem | Đề cương cũ theo SyllabusItem. |
| M1 | MOBILE:lib/features/classroom/data/data_sources/classroom_remote_data_source.dart:40-49 — course, syllabus, materials; MOBILE:lib/features/classroom/data/data_sources/classroom_remote_data_source.dart:81-85 — weekDetails, joinLiveSession; MOBILE:lib/features/classroom/presentation/pages/classroom_pages.dart:887-915 — _loadTab, _loadWeeks; MOBILE:lib/features/classroom/presentation/pages/classroom_pages.dart:1242-1308 — _buildRoadmapOrSyllabus | Client đọc kết quả mỗi lần tải, không quản lý kế hoạch. |
| T1 | BE:src/test/java/com/example/english_app/service/course/CourseWeekPublishServiceTest.java:78-158 — testPublishWeek_GeneratesAssignmentsCorrectly, testPublishWeek_Idempotent_DoesNotDuplicateAssignments; BE:src/test/java/com/example/english_app/service/course/CourseWeekServiceTest.java:253-310 — đổi vị trí có bài nộp, sai ID và sai quyền; BE:src/test/java/com/example/english_app/service/course/CourseLiveScheduleServiceTest.java:290-347 — testGetLiveAttendances, testUpdateLiveAttendance | Đối chiếu mã kiểm thử, chưa chạy các test này trong nhiệm vụ tài liệu. |

| Thành phần | Mức phủ UC04 | Phạm vi xác minh |
|---|---|---|
| Web | PARTIAL | Sáu nghiệp vụ ở mục A có lối vào cho Admin và Giáo viên, theo quyền hiển thị từng đối tượng. Biểu mẫu SyllabusFormModal và hàm gọi API đề cương vẫn có trong ResourceManagementPage. Trong DashboardPage và CourseDetailPage, đường dẫn tài nguyên cũ chuyển sang thẻ khóa, `syllabus` mở WeeklyPlanTab, còn ResourceManagementPage chỉ được gắn ở `fixedTab="materials"`. NOT_FOUND đối với lối nhập đề cương cũ từ menu hiện hành đã khảo sát [W1,W5]. |
| Backend | CONFIRMED | Xác minh luồng lập kế hoạch, xuất bản, sao chép, tệp, lịch và điểm danh. Riêng API cũ `GET/POST K/syllabus`, `PUT/DELETE K/syllabus/{itemId}` vẫn lưu SyllabusItem; kiểm tra materialId thuộc khóa, topic tồn tại, quyền người tạo/Admin khi sửa/xóa [B1,B11]. |
| Mobile | N/A | Không có vai trò quản trị/soạn tuần trong luồng classroom đã khảo sát. Việc đọc kết quả công bố, mở tài liệu và vào buổi ở [UC03](UC03-weekly-learning.md) [M1,B10]. |

**Sai khác ảnh hưởng đến mô hình.** Web giới hạn nút Sao chép bằng canEditWeek; Backend kiểm tra quyền lập kế hoạch ở đích. Sao chép khác khóa chỉ có ở hợp đồng API đã khảo sát [W2,W4,B6]. Chưa có bằng chứng rằng lần xuất bản đồng bộ tức thì vào một màn hình Mobile đang mở [M1]. Trang điểm danh chỉ liệt kê ghi danh ACTIVE, nhưng phương thức PUT kiểm tra sự tồn tại của người dùng và quan hệ buổi–khóa, không có bước kiểm tra ACTIVE của studentId như GET; không ghi vào đồ án rằng máy chủ đã xác minh điều kiện này ở thao tác sửa [B9,W7]. Không đồng nhất thời gian thủ công với thời gian Học viên thực sự hiện diện.
