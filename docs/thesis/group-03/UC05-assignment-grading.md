# UC05 · Giao bài tập và chấm bài

Giáo viên giao bài cho một Khóa học và xử lý bài nộp trên Web. Học viên làm bài, xin gia hạn và đọc kết quả trên Mobile. Tách năm mục tiêu theo người thực hiện và thời điểm. Bài từ vựng là ví dụ xuyên suốt vì kết quả của từng lượt chơi và điểm Giáo viên ghi cho bài nộp có ý nghĩa khác nhau.

Trong bảng truy vết, `T` = `/api/v1/teacher/courses/{courseId}`, `S` = `/api/v1/student/courses/{courseId}`, `A` = `assignments/{assignmentId}`. Các khóa E, W, M dẫn đến bảng E cuối tài liệu. Mỗi khóa có các dòng bằng chứng bổ sung mang hậu tố a/b cùng số. Trạng thái là giá trị Backend lưu.

## A–B. Đặc tả và kịch bản theo mục tiêu

### UC05.01 · Giao bài tập cho Khóa học

#### A. Đặc tả Use Case

| Trường | Nội dung |
| --- | --- |
| Mã Use Case | UC05.01 |
| Tên Use Case | Giao bài tập cho Khóa học |
| Mục tiêu/Mô tả | Đặt một nhiệm vụ học tập gắn với nội dung cụ thể của Khóa học. |
| Tác nhân chính/phụ | Giáo viên phụ trách Khóa học. |
| Kích hoạt | Giáo viên mở biểu mẫu giao bài trong mục Bài tập của Khóa học. |
| Tiền điều kiện | Đăng nhập với vai trò TEACHER, được phân công phụ trách, có nội dung đích hợp lệ. |
| Hậu điều kiện thành công | Bản ghi Assignment thuộc Khóa học được lưu. Thành viên ACTIVE có gói bao phủ yêu cầu của Khóa học được xếp thông báo vào outbox. |
| Hậu điều kiện thất bại | Thiếu tiêu đề hoặc đích trên biểu mẫu thì Web chưa gửi. Backend từ chối đích không hợp lệ trước khi lưu. |
| Quy tắc nghiệp vụ | BR05.01 Chỉ Giáo viên phụ trách giao bài (E1, E3, E4). BR05.02 Tất cả bài có loại và refId hợp lệ, từ vựng chốt danh sách từ chơi được lúc giao (E5, E6). |

#### B. Kịch bản Use Case

| Bước | Tác nhân | Hệ thống |
| --- | --- | --- |
| 1 | Chọn giao bài trong Khóa học. | Web mở biểu mẫu với loại bài, đích nội dung, tiêu đề, mô tả và hạn tùy chọn. |
| 2 | Chọn chủ đề từ vựng, nhập tiêu đề và lưu. | Web kiểm tra biểu mẫu. Backend kiểm tra người dạy và chủ đề, lấy các từ đã công bố đáp ứng điều kiện trò chơi. |
| 3 | Xem lại danh sách bài. | Backend lưu bài và xếp thông báo cho người đủ điều kiện. Web đóng biểu mẫu, cập nhật trang danh sách. |

**Luồng thay thế**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về hoặc kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| A1 | 2 | Chọn loại khác | Chọn từ mẫu phát âm, kịch bản nói chung đã duyệt, hoặc bài READING/LISTENING/GRAMMAR đã công bố đúng kỹ năng. | 3 | Gắn đúng phiên bản/nội dung qua refId. |

**Luồng ngoại lệ**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về hoặc kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| X1 | 2 | Đích sai hoặc chủ đề không có từ chơi được | Backend trả INVALID_REQUEST hoặc TOPIC_NOT_PLAYABLE. Web hiển thị lỗi lưu. | Kết thúc lần gửi | Chưa tạo bài. |
| X2 | 2 | Thiếu tiêu đề hoặc chưa chọn đích | Web hiển thị lỗi trường. | 2 | Có thể sửa dữ liệu. |

**Đối chiếu kịch bản**

| Bước/nhánh/BR | API hoặc event | Symbol/file | Trạng thái và thay đổi dữ liệu | Evidence |
| --- | --- | --- | --- | --- |
| 1–3, X2 | POST T/assignments | AssignmentFormModal, AssignmentManagementPage | Tải lại hoặc chuyển trang đầu sau khi lưu. | W1, W2, W3 |
| 2–3, A1, X1, BR05.01–02 | POST T/assignments | createAssignment, validateTarget, fixWords | Assignment và thông báo được ghi trong giao dịch của dịch vụ. | E1, E3–E6 |

### UC05.02 · Nộp bài tập

#### A. Đặc tả Use Case

| Trường | Nội dung |
| --- | --- |
| Mã Use Case | UC05.02 |
| Tên Use Case | Nộp bài tập |
| Mục tiêu/Mô tả | Nộp bằng chứng hoàn thành bài đã giao và xem trạng thái trả về. |
| Tác nhân chính/phụ | Học viên. |
| Kích hoạt | Học viên mở bài từ danh sách bài tập, hoàn thành nội dung và chọn nộp. |
| Tiền điều kiện | Vai trò STUDENT, đúng Khóa học và bài đã mở. Khóa học đang học cần tư cách ACTIVE và đủ gói. Với Khóa học ENDED cần tư cách ACTIVE và gia hạn đã duyệt còn hiệu lực để nộp. |
| Hậu điều kiện thành công | Ghi hoặc cập nhật một AssignmentSubmission của Học viên trên bài, thời gian nộp, cờ trễ, trạng thái, ảnh chụp kết quả từ vựng hoặc mã kết quả riêng. |
| Hậu điều kiện thất bại | Lỗi điều kiện nộp xảy ra trước khi lưu. Mobile có thể đọc lại tiến độ và đánh dấu các từ còn thiếu. |
| Quy tắc nghiệp vụ | BR05.03 Lượt từ vựng phải hoàn thành sau khi nội dung giao được cập nhật, đủ mọi từ trong danh sách (E6). BR05.04 Hạn cá nhân APPROVED được ưu tiên, cờ late còn xét lịch ngày và ngày nhập học. Có điểm tự động thì GRADED, thiếu điểm và quá hạn hiệu lực thì LATE, còn lại SUBMITTED. Bài đã GRADED chặn nộp lại (E7, E8). |

#### B. Kịch bản Use Case

| Bước | Tác nhân | Hệ thống |
| --- | --- | --- |
| 1 | Mở bài từ vựng đã giao. | Mobile đọc tiến độ theo từng từ và trạng thái nộp của Học viên. |
| 2 | Hoàn tất các từ và chọn nộp. | Mobile dùng courseId và assignmentId. Backend khóa bài, xác minh quyền, thời điểm mở và kết quả của chính Học viên. |
| 3 | Đọc kết quả gửi bài. | Backend lưu ảnh chụp gồm kết quả lượt gần nhất từng từ, điểm trung bình các lượt và thời lượng. Điểm chấm bài từ vựng do Giáo viên quyết định. Mobile nhận bài nộp, cập nhật trạng thái. |

**Luồng thay thế**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về hoặc kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| A1 | 2 | Bài kỹ năng, phát âm hoặc nói | Mobile gửi resultRefId. Backend đối chiếu chủ sở hữu, đích, thời điểm và việc dùng lại cho bài khác. Với ba loại bài kỹ năng, chỉ nhận lần làm đầu tiên đã nộp sau khi giao. | 3 | Nếu tính được điểm thì tự chuyển GRADED kể cả khi trễ. |
| A2 | 2 | Đã nộp nhưng chưa GRADED | Backend ghi đè kết quả lên cùng bài nộp và tính lại thời gian/trạng thái. | 3 | Giữ quan hệ duy nhất giữa Học viên và bài. |
| A3 | 3 | Không có điểm tự động và quá hạn hiệu lực | Backend lưu LATE. Nếu chỉ trễ theo ngày dự kiến mà chưa quá hạn hiệu lực, có thể là SUBMITTED với late=true. | Kết thúc | Giáo viên thấy thời điểm nộp và cờ trễ. |

**Luồng ngoại lệ**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về hoặc kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| X1 | 2 | Thiếu lượt hoàn thành của một số từ hoặc nội dung đã hết khả dụng | Backend trả VOCABULARY_ASSIGNMENT_INCOMPLETE kèm missingVocabularyIds hoặc ASSIGNMENT_CONTENT_UNAVAILABLE. | Kết thúc lần gửi | Chưa ghi ảnh chụp mới. |
| X2 | 2 | Sai khóa, bài chưa mở, khóa ENDED không còn gia hạn, hoặc bài đã GRADED | Backend chặn trước khi ghi. Trường hợp đã chấm trả INVALID_REQUEST. | Kết thúc | Giữ nguyên kết quả. |
| X3 | 2 | Lần làm kỹ năng không phải lần đầu hợp lệ | Backend trả ASSIGNMENT_RESULT_NOT_FIRST_ATTEMPT. | Kết thúc | Không ghi bài nộp. |

**Đối chiếu kịch bản**

| Bước/nhánh/BR | API hoặc event | Symbol/file | Trạng thái và thay đổi dữ liệu | Evidence |
| --- | --- | --- | --- | --- |
| 1 | GET S/A/vocabulary-progress | RoundWordsCubit.load, studentProgress | Tải trạng thái làm từng từ và canSubmit. | M1, M2, E2, E6 |
| 2–3, A2–A3, X1–X2, BR05.03–04 | POST S/A/submit | RoundWordsCubit, submitAssignment, snapshot | Đọc/khóa Assignment. Ghi AssignmentSubmission và xếp thông báo cho Giáo viên hiện tại. | M1–M3, E2, E3, E6–E8 |
| A1, X3 | POST S/A/submit với resultRefId | validateResult, calculateAutoScore | Điểm từ lần làm kỹ năng, điểm phát âm hoặc trung bình các chỉ báo nói có giá trị. | E5, E7, M9 |

### UC05.03 · Chấm bài nộp

#### A. Đặc tả Use Case

| Trường | Nội dung |
| --- | --- |
| Mã Use Case | UC05.03 |
| Tên Use Case | Chấm bài nộp |
| Mục tiêu/Mô tả | Đánh giá bài của Học viên, ghi điểm và nhận xét để Học viên xem lại. |
| Tác nhân chính/phụ | Giáo viên phụ trách. Học viên đọc kết quả trong phiên sau. |
| Kích hoạt | Giáo viên chọn bài nộp trên trang chấm bài của Khóa học. |
| Tiền điều kiện | Vai trò TEACHER, bài nộp thuộc đúng bài và Khóa học của người dạy. |
| Hậu điều kiện thành công | Bài chuyển GRADED. Lần chấm có thay đổi ghi thời điểm, tăng gradingRevision, phát sự kiện và xếp thông báo cho Học viên. |
| Hậu điều kiện thất bại | Sai bài/Khóa học hoặc điểm vượt giới hạn thì Backend từ chối trước khi ghi. |
| Quy tắc nghiệp vụ | BR05.05 Điểm ghi đè trong khoảng 0–100. So sánh nội dung cũ để xử lý lần lưu giống hệt của bài đã GRADED. Chưa GRADED thì API đọc chi tiết che điểm, nhận xét và thời điểm nhận xét (E7, E9). |

#### B. Kịch bản Use Case

| Bước | Tác nhân | Hệ thống |
| --- | --- | --- |
| 1 | Chọn một bài đã nộp. | Web đọc chi tiết bài nộp, kết quả đính kèm và giá trị chấm hiện có. |
| 2 | Nhập điểm và nhận xét, bấm lưu. | Web kiểm tra điểm, gửi yêu cầu chấm. Backend khóa, đối chiếu bài và Khóa học, lưu kết quả. |
| 3 | Xem danh sách cập nhật. | Web nhận kết quả chấm, cập nhật mục liên quan. Khi Học viên mở lại bài trong một phiên khác, Mobile đọc kết quả đã chấm. |

**Luồng thay thế**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về hoặc kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| A1 | 2 | Có bình luận âm thanh mới | Web tải tệp âm thanh lên trước rồi gửi URL cùng kết quả chấm. | 3 | Bài nộp có thể chứa cả nhận xét chữ và URL. |
| A2 | 2 | Bài GRADED và điểm, nhận xét, âm thanh giống lần trước theo phép so sánh của dịch vụ | Backend trả bài cũ. | 3 | Không tăng phiên chấm, không xếp thông báo mới. |

**Luồng ngoại lệ**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về hoặc kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| X1 | 2 | Sai mã bài nộp, sai phạm vi hoặc điểm ngoài 0–100 | Web chặn điểm sai tại biểu mẫu hoặc Backend trả lỗi khi kiểm tra yêu cầu. | Kết thúc lần lưu | Không cập nhật kết quả. |

**Đối chiếu kịch bản**

| Bước/nhánh/BR | API hoặc event | Symbol/file | Trạng thái và thay đổi dữ liệu | Evidence |
| --- | --- | --- | --- | --- |
| 1 | GET T/A/submissions và GET T/A/submissions/{submissionId} | getSubmissionsByAssignment, getSubmissionDetail | Danh sách lọc thành viên đang hoạt động. Chi tiết tải theo ID. | E1, E9, W4 |
| 2–3, A1–A2, X1, BR05.05 | PUT T/A/submissions/{submissionId}/grade | gradeSubmission, GradeSubmissionModal | GRADED, score, gradedAt, gradingRevision và nhận xét. | E7, E9, W3, W4 |
| 3 (phiên sau) | GET S/A/my-submission | WordSubmissionPage, getMySubmission | Học viên chỉ đọc bài của mình, hiển thị nhận xét theo trạng thái. | E2, E9, M4 |

### UC05.04 · Xin gia hạn nộp bài

#### A. Đặc tả Use Case

| Trường | Nội dung |
| --- | --- |
| Mã Use Case | UC05.04 |
| Tên Use Case | Xin gia hạn nộp bài |
| Mục tiêu/Mô tả | Đề nghị hạn nộp riêng cho một bài của Học viên. |
| Tác nhân chính/phụ | Học viên. |
| Kích hoạt | Học viên chọn xin gia hạn trên thẻ bài tập. |
| Tiền điều kiện | Khóa học chưa ENDED, Học viên ACTIVE đủ gói, bài thuộc Khóa học và có hạn gốc chưa qua. |
| Hậu điều kiện thành công | Lưu hoặc cập nhật AssignmentExtension thành REQUESTED và xếp thông báo cho Giáo viên. Hạn nộp hiệu lực vẫn theo hạn gốc đến khi được duyệt. |
| Hậu điều kiện thất bại | Thời hạn hoặc trạng thái không hợp lệ thì không thay quyết định hiện hành. |
| Quy tắc nghiệp vụ | BR05.06 Hạn đề nghị phải sau hạn gốc và trong số ngày tối đa cấu hình (mặc định trong lớp cấu hình là 7). Backend chặn REQUESTED/APPROVED lặp lại, cho xin lại sau REJECTED (E10, E11). |

#### B. Kịch bản Use Case

| Bước | Tác nhân | Hệ thống |
| --- | --- | --- |
| 1 | Mở biểu mẫu gia hạn, chọn ngày và có thể nhập lý do. | Mobile hiển thị ngày được chọn. |
| 2 | Gửi yêu cầu. | Backend xác minh Khóa học, tư cách, hạn và trạng thái cũ rồi lưu REQUESTED. |
| 3 | Xem thẻ bài tập sau khi gửi. | Mobile báo thành công, danh sách hỗ trợ tải lại, dữ liệu có trạng thái gia hạn và hạn hiệu lực. |

**Luồng thay thế**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về hoặc kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| A1 | 2 | Đề nghị cũ đã REJECTED | Backend cập nhật ngày, lý do, đặt lại người/thời điểm quyết định. | 3 | REQUESTED trên bản ghi cũ. |

**Luồng ngoại lệ**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về hoặc kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| X1 | 2 | Không có hạn gốc, đã quá hạn gốc hoặc ngày yêu cầu ngoài khoảng cho phép | Backend trả EXTENSION_INVALID. Mobile hiển thị lỗi. | Kết thúc | Không phát sinh gia hạn. |
| X2 | 2 | Đã REQUESTED hoặc APPROVED | Backend trả INVALID_REQUEST. | Kết thúc | Giữ quyết định trước. |

**Đối chiếu kịch bản**

| Bước/nhánh/BR | API hoặc event | Symbol/file | Trạng thái và thay đổi dữ liệu | Evidence |
| --- | --- | --- | --- | --- |
| 1–3, A1, X1–X2, BR05.06 | POST S/A/extension với requestedDeadline, reason | showAssignmentExtensionSheet, requestExtension | Ghi yêu cầu cho cặp bài và Học viên. Chưa đổi hạn chung. | M5, M6, E2, E10, E11 |
| 3 | GET /api/v1/student/assignments hoặc GET S/assignments | toStudentPage, WordAssignmentMapper | Trả extension và effectiveDeadlineAt. | E4, M6 |

### UC05.05 · Xử lý gia hạn cá nhân

#### A. Đặc tả Use Case

| Trường | Nội dung |
| --- | --- |
| Mã Use Case | UC05.05 |
| Tên Use Case | Xử lý gia hạn cá nhân |
| Mục tiêu/Mô tả | Duyệt, từ chối đề nghị hoặc chủ động cấp hạn riêng cho một Học viên. |
| Tác nhân chính/phụ | Giáo viên phụ trách. |
| Kích hoạt | Giáo viên mở danh sách yêu cầu trong trang chấm bài của Khóa học. |
| Tiền điều kiện | Có quyền TEACHER phụ trách Khóa học. Đối với quyết định duyệt/từ chối, bản ghi thuộc đúng Khóa học và có trạng thái REQUESTED. |
| Hậu điều kiện thành công | Lưu APPROVED hoặc REJECTED, người và thời gian quyết định. Chỉ APPROVED mới có hiệu lực khi đọc danh sách và khi nộp bài. |
| Hậu điều kiện thất bại | Sai trạng thái hoặc sai phạm vi thì dịch vụ từ chối trước khi ghi. |
| Quy tắc nghiệp vụ | BR05.07 Duyệt/từ chối khóa bản ghi gia hạn theo ID. Cấp trực tiếp là thao tác khác, yêu cầu Khóa học chưa ENDED và thành viên ACTIVE. Nếu có hạn gốc, kiểm tra khoảng gia hạn theo cấu hình (E10, E12). |

#### B. Kịch bản Use Case

| Bước | Tác nhân | Hệ thống |
| --- | --- | --- |
| 1 | Chọn xem đề nghị đang chờ. | Web lọc REQUESTED theo Khóa học và tùy chọn bài. |
| 2 | Chọn duyệt một đề nghị. | Backend khóa bản ghi, kiểm tra Giáo viên và trạng thái, ghi APPROVED và xếp thông báo cho Học viên. |
| 3 | Xem lại hàng đợi. | Web bỏ dòng đã xử lý và tải lại các danh sách. Hạn riêng sẽ xuất hiện khi Học viên đọc lại bài. |

**Luồng thay thế**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về hoặc kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| A1 | 2 | Giáo viên từ chối | Web cho nhập ghi chú. Backend lưu REJECTED, xếp thông báo có thể kèm ghi chú. | 3 | Hạn gốc vẫn có hiệu lực. |
| A2 | 1 | Chủ động cấp hạn cho Học viên đang học | Giáo viên chọn Học viên, ngày và lý do. Web gửi PUT, Backend tạo hoặc cập nhật bản ghi thành APPROVED. | Kết thúc | Hạn cá nhân có hiệu lực dù chưa có yêu cầu trước đó. |

**Luồng ngoại lệ**

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về hoặc kết thúc | Kết quả |
| --- | --- | --- | --- | --- | --- |
| X1 | 2 | Bản ghi không thuộc Khóa học hoặc không còn REQUESTED | Backend trả INVALID_REQUEST, Web báo lỗi. | Kết thúc | Không ghi đè quyết định. |
| X2 | A2 | Khóa học ENDED hoặc người nhận không ACTIVE | Dịch vụ từ chối lệnh cấp trực tiếp. | Kết thúc | Chưa cấp hạn mới. |

**Đối chiếu kịch bản**

| Bước/nhánh/BR | API hoặc event | Symbol/file | Trạng thái và thay đổi dữ liệu | Evidence |
| --- | --- | --- | --- | --- |
| 1–3, A1, X1, BR05.07 | GET T/extensions, POST T/extensions/{extensionId}/approve hoặc /reject | approveExtension, rejectExtension, PendingExtensionsModal | Lưu quyết định và người xử lý, hạn chung không đổi. | E10, E12, W5 |
| A2, X2 | PUT T/A/extensions/{studentId} | grantExtensionByTeacher, GrantExtensionModal | Ghi APPROVED cho một Học viên. | E10, E12, W5 |
| 3 (phiên sau) | GET S/assignments hoặc POST S/A/submit | toStudentPage, AssignmentDeadlines.effective | Dùng requestedDeadline của bản ghi APPROVED. | E4, E7, E8, M6 |

## C. Dữ liệu sơ đồ Use Case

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

UC05 là nhóm nghiệp vụ. Giao bài, nộp bài, chấm và gia hạn có thời điểm kích hoạt riêng. Không nối các mục tiêu bằng include/extend để biểu diễn thứ tự.

## D. Dữ liệu sơ đồ tuần tự

### SD05.01 · Giao bài tập từ vựng

| SD-ID | Tên sơ đồ | UC-ID | Kịch bản/bước | Mục tiêu |
| --- | --- | --- | --- | --- |
| SD05.01 | Giao bài tập từ vựng | UC05.01 | 1–3, X1 | Xác định thời điểm chốt từ và tạo bài. |

| Alias | Nhãn hiển thị | Kiểu | Thành phần thật trong source |
| --- | --- | --- | --- |
| GV | Giáo viên | actor | Tài khoản TEACHER phụ trách Khóa học |
| W | Web | boundary | Biểu mẫu và trang nghiệp vụ nêu trong bảng message |
| B | Backend | control | Controller, dịch vụ và kho dữ liệu của lần gọi |

| STT | Từ alias | Đến alias | Nhãn message | Loại | Frame/nhánh | Điều kiện guard | Kết quả | Bước UC | Evidence |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | GV | W | Chọn tạo bài từ vựng | sync | — | Khóa học đã chọn | Mở biểu mẫu | 1 | W1, W2 |
| 2 | GV | W | Chọn chủ đề, đặt tiêu đề và lưu | sync | — | Có đích nội dung | Dữ liệu hợp lệ tại Web | 2 | W1 |
| 3 | W | B | POST T/assignments | sync | — | TEACHER | Nhận AssignmentRequest | 2 | W3, E1 |
| 4 | B | B | Kiểm tra Khóa học, đích và danh sách từ | sync | — | Giáo viên phụ trách | Có danh sách từ chơi được hoặc lỗi | 2 | E3–E6 |
| 5 | B | B | Ghi bài và xếp thông báo | sync | alt thành công | Từ hợp lệ | Assignment, outbox theo Học viên đủ điều kiện | 3 | E4 |
| 6 | B | W | Trả bài vừa tạo | return | alt thành công | Đã lưu | Có ID bài | 3 | E1, E4 |
| 7 | W | GV | Cập nhật danh sách | return | alt thành công | onSaved | Thấy bài mới khi danh sách được đọc lại | 3 | W2 |
| 8 | B | W | Trả lỗi nội dung | return | alt lỗi | Chủ đề không chơi được | TOPIC_NOT_PLAYABLE | X1 | E6 |
| 9 | W | GV | Hiển thị lỗi lưu | return | alt lỗi | Lời gọi bị từ chối | Kết thúc lần lưu | X1 | W1 |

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

| STT | Từ alias | Đến alias | Nhãn message | Loại | Frame/nhánh | Điều kiện guard | Kết quả | Bước UC | Evidence |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | HV | M | Mở bài từ vựng | sync | — | Biết Khóa học và bài | Đọc tiến độ | 1 | M1, M2 |
| 2 | M | B | GET S/A/vocabulary-progress | sync | — | Được xem bài | Kiểm tra quyền, thời điểm mở | 1 | M2, E2, E6 |
| 3 | B | M | Trả tiến độ và canSubmit | return | — | Truy cập hợp lệ | Mobile quyết định bật nút | 1 | M1, E6 |
| 4 | HV | M | Chọn nộp bài | sync | — | Đủ điều kiện trên màn hình | Khóa thao tác gửi lặp | 2 | M1 |
| 5 | M | B | POST S/A/submit với đối tượng rỗng | sync | — | Bài VOCABULARY | Backend khóa bài, kiểm tra quyền và bài cũ | 2 | E2, E7, M3 |
| 6 | B | B | Đối chiếu lượt hoàn thành sau lúc chốt nội dung | sync | — | Bài mở, chưa GRADED | Tập từ thiếu hoặc ảnh chụp | 2 | E6, E7 |
| 7 | B | B | Tính hạn, ghi ảnh chụp, cờ trễ và trạng thái | sync | alt đủ từ | Mọi từ có lượt | SUBMITTED hoặc LATE, xếp thông báo cho Giáo viên | 3 | E6–E8 |
| 8 | B | M | Trả bài nộp | return | alt đủ từ | Đã lưu | Mobile cập nhật kết quả gửi | 3 | M1, M3, E7 |
| 9 | B | M | Trả lỗi kèm các từ còn thiếu | return | alt thiếu từ | Dữ liệu làm bài chưa đủ khi Backend kiểm lại | VOCABULARY_ASSIGNMENT_INCOMPLETE | X1 | E6 |
| 10 | M | M | Đọc lại tiến độ qua kho dữ liệu, đánh dấu từ thiếu | sync | alt thiếu từ | Lỗi có danh sách từ | Hiển thị tiến độ sau lỗi | X1 | M1 |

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

| STT | Từ alias | Đến alias | Nhãn message | Loại | Frame/nhánh | Điều kiện guard | Kết quả | Bước UC | Evidence |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | GV | W | Mở bài nộp để chấm | sync | — | Có bài trong danh sách | Mở cửa sổ chấm | 1 | W4 |
| 2 | W | B | GET T/A/submissions/{submissionId} | sync | — | Giáo viên phụ trách | Tải bài nộp gắn đúng Khóa học | 1 | W3, E1, E9 |
| 3 | B | W | Trả kết quả làm bài và đánh giá hiện có | return | — | Phạm vi hợp lệ | Điền sẵn biểu mẫu | 1 | W4, E9 |
| 4 | GV | W | Nhập điểm và nhận xét, lưu | sync | — | Điểm hợp lệ | Đóng gói dữ liệu chấm | 2 | W4 |
| 5 | W | B | PUT T/A/submissions/{submissionId}/grade | sync | — | Đúng người dạy | Khóa bài, đối chiếu yêu cầu | 2 | W3, E1, E9 |
| 6 | B | B | Ghi GRADED, tăng revision, xếp thông báo | sync | alt thay đổi | Lần chấm mới hoặc đã sửa | Cập nhật điểm và thời gian | 2 | E9 |
| 7 | B | B | Giữ kết quả chấm trước | sync | alt giống cũ | Bài đã GRADED và giá trị giống | Không thêm sự kiện | A2 | E9 |
| 8 | B | W | Trả bài đã chấm | return | — | Một trong hai nhánh hoàn tất | Dữ liệu hiện hành | 3 | E9 |
| 9 | W | GV | Cập nhật trang chấm | return | — | onGraded | Đóng biểu mẫu và làm mới số liệu | 3 | W4 |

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

| STT | Từ alias | Đến alias | Nhãn message | Loại | Frame/nhánh | Điều kiện guard | Kết quả | Bước UC | Evidence |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | GV | W | Mở hàng đợi gia hạn | sync | — | Phụ trách Khóa học | Lọc REQUESTED | 1 | W5 |
| 2 | W | B | GET T/extensions | sync | — | Có courseId, bài lọc tùy chọn | Đọc trang đề nghị | 1 | E10, E12, W5 |
| 3 | B | W | Trả danh sách đang chờ | return | — | Đúng quyền | Hiển thị người xin và hạn đề nghị | 1 | E10, W5 |
| 4 | GV | W | Chọn quyết định cho một đề nghị | sync | — | Có đề nghị | Lấy extensionId | 2 | W5 |
| 5 | W | B | POST T/extensions/{extensionId}/approve | sync | alt duyệt | Giáo viên đồng ý | Khóa bản ghi và kiểm tra REQUESTED | 2 | E10, E12, W3 |
| 6 | B | W | Lưu và trả APPROVED | return | alt duyệt | Bản ghi thuộc Khóa học | Xếp thông báo, hạn riêng sẽ được dùng | 2 | E8, E10 |
| 7 | W | B | POST T/extensions/{extensionId}/reject | sync | alt từ chối | Giáo viên từ chối | Có thể gửi note | A1 | E10, E12, W3 |
| 8 | B | W | Lưu và trả REJECTED | return | alt từ chối | Bản ghi thuộc Khóa học và REQUESTED | Xếp thông báo, vẫn dùng hạn gốc | A1 | E8, E10 |
| 9 | W | GV | Bỏ dòng đã xử lý và làm mới danh sách | return | — | Quyết định thành công | Kết thúc phiên xử lý | 3 | W5 |

Khung alt 5–8. Backend hoạt động ở 2–3, rồi 5–6 hoặc 7–8. Mỗi quyết định là giao dịch độc lập. Không giả định thiết bị Học viên nhận ngay hoặc kéo dài activation từ lúc xin gia hạn.

## E. Bằng chứng và giới hạn

**Mức phủ mã nguồn.** Mobile CONFIRMED cho bài, kết quả và xin gia hạn ở tuyến được nối callback. Web CONFIRMED cho giao bài, chấm bài và xử lý gia hạn. Backend CONFIRMED cho các quy tắc đã nêu. Không có bước công bố điểm thủ công khác sau lệnh chấm trong phạm vi các controller trên. Điểm chung, nhận xét và liên kết âm thanh trong GET chi tiết được kiểm theo GRADED. Việc giao thông báo tới thiết bị thực tế là UNVERIFIED.

**Khác biệt quan sát được.** Mobile ẩn nút xin gia hạn nếu SUBMITTED/GRADED hoặc đã chờ/được duyệt. Bộ chọn ngày có thể cho chọn đến 90 ngày tính từ hiện tại. Backend áp giới hạn kể từ hạn gốc, mặc định 7 ngày. Mobile gửi thời gian UTC ISO, Backend dùng LocalDateTime, cần dữ liệu chạy để xác nhận chuyển múi giờ trong mọi cấu hình. Web có hàm khách xin gia hạn dưới vai trò Học viên, chưa thấy nơi gọi ở giao diện Admin/Giáo viên. Không vẽ actor Học viên dùng Web cho thao tác này. Đổi đích và xóa bài sau khi có bài nộp bị chặn ở dịch vụ. [E4, E10, E11, W3, M5, M6]

| Khóa | Vị trí mã nguồn và symbol |
| --- | --- |
| E1 | `BE:src/main/java/com/example/english_app/controller/course/TeacherAssignmentController.java:42-145` — TeacherAssignmentController.createAssignment, getSubmissionDetail, gradeSubmission |
| E2 | `BE:src/main/java/com/example/english_app/controller/course/StudentAssignmentController.java:29-99` — StudentAssignmentController.getAssignments, submitAssignment, requestExtension |
| E3 | `BE:src/main/java/com/example/english_app/service/course/CourseAccessService.java:62-90` — CourseAccessService.requireCourseTeacher, requireActiveStudent |
| E3a | `BE:src/main/java/com/example/english_app/service/course/CourseAccessService.java:175-191` — CourseAccessService.requireAlumniViewer |
| E4 | `BE:src/main/java/com/example/english_app/service/course/AssignmentService.java:68-121` — AssignmentService.createAssignment, getAssignmentsForTeacher |
| E4a | `BE:src/main/java/com/example/english_app/service/course/AssignmentService.java:152-232` — AssignmentService.getAssignmentsForStudent, toStudentPage, toMySubmission |
| E4b | `BE:src/main/java/com/example/english_app/service/course/AssignmentService.java:288-350` — AssignmentService.updateAssignment, deleteAssignment |
| E5 | `BE:src/main/java/com/example/english_app/service/course/AssignmentReferenceService.java:59-124` — AssignmentReferenceService.validateTarget, validateResult |
| E6 | `BE:src/main/java/com/example/english_app/service/course/VocabularyAssignmentService.java:68-105` — VocabularyAssignmentService.fixWords, studentProgress |
| E6a | `BE:src/main/java/com/example/english_app/service/course/VocabularyAssignmentService.java:154-185` — VocabularyAssignmentService.snapshot |
| E7 | `BE:src/main/java/com/example/english_app/service/course/AssignmentSubmissionService.java:65-201` — AssignmentSubmissionService.submitAssignment, calculateAutoScore |
| E8 | `BE:src/main/java/com/example/english_app/service/course/AssignmentDeadlines.java:17-56` — AssignmentDeadlines.effective, isLate |
| E9 | `BE:src/main/java/com/example/english_app/service/course/AssignmentSubmissionService.java:209-275` — AssignmentSubmissionService.gradeSubmission, unchanged |
| E9a | `BE:src/main/java/com/example/english_app/service/course/AssignmentSubmissionService.java:281-333` — AssignmentSubmissionService.getSubmissionsByAssignment, getSubmissionDetail, getMySubmission |
| E9b | `BE:src/main/java/com/example/english_app/dto/request/course/GradeSubmissionRequest.java:21-37` — GradeSubmissionRequest, điểm 0–100 với tối đa hai chữ số thập phân, nhận xét tối đa 5.000 ký tự, URL âm thanh HTTPS tối đa 500 ký tự |
| E10 | `BE:src/main/java/com/example/english_app/service/course/AssignmentExtensionService.java:49-141` — AssignmentExtensionService.requestExtension, listExtensionsForTeacher |
| E10a | `BE:src/main/java/com/example/english_app/service/course/AssignmentExtensionService.java:145-216` — AssignmentExtensionService.approveExtension, rejectExtension |
| E10b | `BE:src/main/java/com/example/english_app/service/course/AssignmentExtensionService.java:218-287` — AssignmentExtensionService.grantExtensionByTeacher, resolveEffectiveDeadline |
| E11 | `BE:src/main/java/com/example/english_app/config/CourseProperties.java:19-29` — CourseProperties.Extension |
| E12 | `BE:src/main/java/com/example/english_app/controller/course/TeacherAssignmentExtensionController.java:26-82` — TeacherAssignmentExtensionController.listExtensions, approveExtension, rejectExtension, grantExtension |
| W1 | `WEB:src/components/assignments/AssignmentFormModal.tsx:40-84` — AssignmentFormModal |
| W2 | `WEB:src/pages/AssignmentManagementPage.tsx:88-121` — AssignmentManagementPage.loadAssignments, onSaved |
| W2a | `WEB:src/pages/CourseDetailPage.tsx:27-79` — CourseDetailPage |
| W3 | `WEB:src/services/assignmentService.ts:43-109` — assignmentService |
| W4 | `WEB:src/components/assignments/GradeSubmissionModal.tsx:40-84` — GradeSubmissionModal |
| W4a | `WEB:src/pages/SubmissionGradingPage.tsx:116-188` — SubmissionGradingPage.loadSubmissions, onGraded |
| W5 | `WEB:src/components/assignments/PendingExtensionsModal.tsx:29-84` — PendingExtensionsModal |
| W5a | `WEB:src/components/assignments/GrantExtensionModal.tsx:61-95` — GrantExtensionModal |
| W5b | `WEB:src/pages/SubmissionGradingPage.tsx:454-486` — SubmissionGradingPage |
| M1 | `MOBILE:lib/features/vocabulary/presentation/bloc/round_words_cubit.dart:21-110` — RoundWordsState.canSubmit, RoundWordsCubit |
| M2 | `MOBILE:lib/features/vocabulary/data/api/minigame_api.dart:48-69` — MinigameApi.assignmentWords, submitAssignment, submission |
| M3 | `MOBILE:lib/features/vocabulary/data/repositories/minigame_repository_impl.dart:239-267` — MinigameRepositoryImpl.submitAssignment, submission |
| M4 | `MOBILE:lib/features/vocabulary/presentation/pages/word_submission_page.dart:38-115` — WordSubmissionPage |
| M4a | `MOBILE:lib/features/vocabulary/presentation/widgets/word_submission_report.dart:122-180` — _TeacherFeedback.build |
| M5 | `MOBILE:lib/features/classroom/presentation/pages/classroom_pages.dart:2308-2430` — showAssignmentExtensionSheet, _AssignmentExtensionSheet |
| M5a | `MOBILE:lib/features/classroom/data/data_sources/classroom_remote_data_source.dart:96-110` — ClassroomRemoteDataSource.requestAssignmentExtension |
| M5b | `MOBILE:lib/features/classroom/data/repositories/classroom_repository_impl.dart:254-267` — ClassroomRepositoryImpl.requestAssignmentExtension |
| M6 | `MOBILE:lib/features/vocabulary/presentation/pages/round_catalog_pages.dart:390-412` — onRequestExtension |
| M6a | `MOBILE:lib/features/vocabulary/data/word_assignment_mapper.dart:18-63` — WordAssignmentMapper.assignments |
| M6b | `MOBILE:lib/features/vocabulary/presentation/widgets/assignment_summary.dart:323-343` — _AssignmentExtensionFooter.build |
| M9 | `MOBILE:lib/features/skill_practice/data/skill_exercise_repository_impl.dart:229-250` — SkillExerciseRepositoryImpl |
| M9a | `MOBILE:lib/features/speaking/presentation/speaking_entry.dart:52-66` — onAssignmentCompleted |
| M9b | `MOBILE:lib/app/router/app_router.dart:766-785` — _assignmentResultCallback |
| DB5 | `BE:src/main/resources/db/migration/V106__assignment_grading_and_extensions.sql:1-36` — assignment_extensions, grading |
| T5 | `BE:src/test/java/com/example/english_app/service/course/AssignmentExtensionServiceTest.java:82-228` — studentCanRequestExtensionBeforeDeadlineWithinMaxDays, teacherCanApprovePendingExtension |
