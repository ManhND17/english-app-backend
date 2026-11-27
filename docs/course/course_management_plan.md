# Quản lý khóa học theo vai trò · Kế hoạch

> Mục tiêu: admin quản lý khóa học trong **một tab "Khóa học"**; giáo viên làm mọi việc giảng dạy **bên trong khóa học mình phụ trách**.
> Liên quan: [course_flow.md](course_flow.md) (luồng khóa học cũ, cần cập nhật), [course_plan_tiers.md](course_plan_tiers.md) (gói của khóa học).
> "Lộ trình" trong tài liệu này là **lộ trình của khóa học** (`SyllabusItem`: tuần, bài, chủ đề, tài liệu gắn kèm), không phải lộ trình học cá nhân của học viên.

---

## 1. Hiện trạng và chỗ lệch

| Hiện tại | Mục tiêu | Việc cần làm |
|---|---|---|
| Admin có 3 tab: Quản lý khóa học, Quản lý học viên, Tài liệu & lộ trình | Chỉ 1 tab **Khóa học** | Gộp học viên, lộ trình, tài liệu vào trang chi tiết khóa học |
| Giáo viên có 6 tab rời (khóa học, học viên, nhật ký, tài liệu, giao bài, chấm điểm), mỗi tab tự chọn khóa học | Vào **Khóa học của tôi** → mở một khóa → làm việc trong khóa | Trang chi tiết khóa học có tab theo vai trò |
| Trang chi tiết khóa học chỉ có thông tin và danh sách học viên (chỉ xem) | Trang chi tiết có các tab | Dựng trang tab, tái dùng phần thân các trang cũ |
| Giáo viên **sửa được lộ trình và tài liệu** (FE và BE) | Admin tạo lộ trình và tài liệu | BE đổi quyền ghi sang admin, FE ẩn nút với giáo viên |
| Giáo viên **đổi trạng thái và xóa học viên** được | Admin quản lý học viên | BE đổi quyền sang admin, FE ẩn nút |
| Admin không ra bài, không chấm điểm | Giữ nguyên | — |
| Giáo viên không tạo hoặc sửa khóa học | Giữ nguyên | — |

## 2. Phân quyền đích

| Chức năng | Admin | Giáo viên phụ trách | Học viên |
|---|---|---|---|
| Thêm, sửa, xóa, bật/tắt khóa học | ✅ | — | — |
| Chọn hoặc đổi giáo viên của khóa | ✅ | — | — |
| Thêm, xóa học viên, đổi trạng thái | ✅ | Xem | — |
| Lộ trình khóa học (thêm, sửa, xóa bài theo tuần) | ✅ | Xem | Xem (đã có) |
| Tài liệu (tải lên, sửa, xóa) | ✅ | Xem, tải về | Xem (đã có) |
| Ra bài tập (thêm, sửa, xóa) | Xem *(cần chốt)* | ✅ | Làm bài (đã có) |
| Chấm điểm, nhận xét bằng chữ hoặc giọng nói | Xem *(cần chốt)* | ✅ | Xem kết quả (đã có) |
| Nhật ký học tập, hồ sơ học viên | ✅ | ✅ (học viên khóa học mình) | — |

API của học viên (mobile) **không đổi**.

## 3. Giao diện

### 3.1 Sidebar

| Vai trò | Nhóm | Mục |
|---|---|---|
| Admin | Đào tạo | **Khóa học** (bỏ "Quản lý học viên", "Quản lý tài liệu & lộ trình") |
| Admin | Học liệu & AI, Quản trị hệ thống | Giữ nguyên |
| Giáo viên | Khóa học của tôi | **Khóa học của tôi**, **Chấm điểm** (hàng chờ bài nộp của mọi khóa học, lối tắt) |
| Giáo viên | Khác | Tổng quan, Thông báo, Luyện nói AI, Kho học liệu: giữ nguyên. Bỏ các tab rời: học viên, nhật ký, tài liệu, giao bài |

### 3.2 Trang danh sách `/courses`

- **Admin:** mọi khóa học, có lọc theo giáo viên và trạng thái, nút Thêm / Sửa / Bật–tắt / Xóa. Đã có, giữ nguyên.
- **Giáo viên:** chỉ các khóa mình phụ trách, dạng thẻ. Mỗi thẻ có số học viên, số bài chưa chấm và bài tập sắp đến hạn.

### 3.3 Trang chi tiết `/courses/:id/:tab`

Đầu trang: tên khóa, CEFR, gói, thời gian, giáo viên, trạng thái.

| Tab | Admin | Giáo viên | Tái dùng từ |
|---|---|---|---|
| `overview` Tổng quan | Thông tin, sửa, đổi giáo viên, bật/tắt | Thông tin (chỉ xem), số liệu nhanh của khóa học | `CourseFormModal`, `CourseDetailPage` |
| `students` Học viên | Thêm, đổi trạng thái, xóa | Xem, mở hồ sơ học viên | `StudentManagementPage`, `AddStudentModal` |
| `syllabus` Lộ trình | Thêm, sửa, xóa bài theo tuần | Xem | `ResourceManagementPage` (tab Lộ trình), `SyllabusFormModal` |
| `materials` Tài liệu | Tải lên, sửa, xóa | Xem, tải về | `ResourceManagementPage` (tab Tài liệu), `MaterialFormModal` |
| `assignments` Bài tập | Xem *(cần chốt)* | Thêm, sửa, xóa, nhắc học viên chưa nộp | `AssignmentManagementPage`, `AssignmentFormModal` |
| `grading` Chấm điểm | Xem *(cần chốt)* | Chấm điểm, nhận xét | `SubmissionGradingPage`, `GradeSubmissionModal` |
| `activity` Nhật ký | Xem | Xem | `LearningLogPage` |

**Cách tái dùng:** các trang cũ đang tự có ô chọn khóa học và tự đồng bộ `?courseId=` trên URL. Tách phần thân thành component nhận `courseId` và `canEdit` qua props. Trang cũ (nếu còn giữ) chỉ bọc lại component đó.

**URL cũ:** `/students?courseId=…`, `/resources?courseId=…`, `/assignments?courseId=…`, `/submissions?courseId=…` chuyển hướng sang `/courses/{id}/{tab}`, để link cũ trong thông báo vẫn mở đúng.

## 4. Backend

| # | Thay đổi | Chi tiết |
|---|---|---|
| B1 | Quyền ghi lộ trình → **chỉ admin** | `SyllabusController` POST/PUT/DELETE đổi thành `hasRole('ADMIN')`. Service kiểm tra admin thay cho `requireTeacherOrAdmin`. Quyền đọc giữ nguyên `requireCourseViewer` |
| B2 | Quyền ghi tài liệu → **chỉ admin** | `TeachingMaterialController` POST/PUT/PUT file/DELETE như B1. Xem và tải về giữ nguyên |
| B3 | Đổi trạng thái và xóa học viên → **chỉ admin** | `TeacherCourseController` PATCH `/students/{sid}/status` và DELETE `/students/{sid}` thêm `hasRole('ADMIN')`, giống POST thêm học viên |
| B4 | `GET /api/v1/admin/courses/{id}` 🆕 | Trang chi tiết của admin không phải mượn API của giáo viên |
| B5 | `PATCH /api/v1/admin/courses/{id}/teacher` 🆕 *(tùy chọn)* | Đổi giáo viên mà không gửi lại cả khóa học. Một khóa vẫn chỉ có một giáo viên (`courses.teacher_id` bắt buộc) |
| B6 | Số liệu cho thẻ khóa học của giáo viên | `GET /teacher/courses` trả thêm `pendingGradingCount` và `upcomingAssignmentCount` (hoặc thêm một endpoint `/summary` riêng) |
| B7 | Cập nhật tài liệu | `flow.md`: lộ trình và tài liệu chuyển từ luồng giáo viên sang luồng admin |

- **Không cần migration.** `TeachingMaterial.teacher` hiện lưu người tải lên. Sau thay đổi, cột này sẽ chứa admin; chỉ cần ghi rõ ý nghĩa là "người tải lên".
- **Mã lỗi:** dùng lại `COURSE_ACCESS_DENIED` cho giáo viên gọi API ghi. Không thêm mã mới.

## 5. Thứ tự triển khai

| Giai đoạn | Nội dung | Kiểm tra xong khi |
|---|---|---|
| 1. Quyền BE | B1–B4, test quyền | Giáo viên gọi API ghi lộ trình, tài liệu, học viên nhận 403; admin vẫn làm được. Test học viên không đổi |
| 2. Trang chi tiết cho admin | Route `/courses/:id/:tab`, khung tab, các tab Tổng quan, Học viên, Lộ trình, Tài liệu; gọn sidebar admin | Admin làm hết việc của 3 tab cũ chỉ trong tab Khóa học |
| 3. Trang chi tiết cho giáo viên | Danh sách thẻ "Khóa học của tôi" (B6), các tab Bài tập, Chấm điểm, Nhật ký; Lộ trình và Tài liệu chỉ xem; gọn sidebar giáo viên; lối tắt Chấm điểm | Giáo viên ra bài và chấm điểm không cần chọn lại khóa học |
| 4. Dọn dẹp | Chuyển hướng URL cũ, xóa trang và mục sidebar thừa, B5 nếu chốt, B7 | Không còn đường dẫn hỏng, tài liệu khớp code |

Giai đoạn 1 nên đi cùng giai đoạn 2 trong một lần phát hành. Nếu phát hành riêng giai đoạn 1, giáo viên sẽ mất nút trên trang cũ trước khi admin có chỗ thao tác mới.

## 6. Kiểm thử

- **BE:**
  - giáo viên bị 403 khi thêm, sửa, xóa lộ trình và tài liệu, và khi đổi trạng thái hoặc xóa học viên;
  - admin làm được tất cả;
  - giáo viên, học viên vẫn xem được lộ trình và tài liệu;
  - admin vẫn không ra bài, không chấm điểm (nếu chốt giữ nguyên).
- **FE:**
  - mỗi vai trò chỉ thấy tab và nút đúng quyền;
  - link cũ chuyển hướng đúng tab;
  - giáo viên không mở được khóa học không phải của mình (BE đã chặn, FE hiện thông báo).

## 7. Cần chốt

| # | Câu hỏi | Đề xuất |
|---|---|---|
| 1 | Giáo viên có được thêm tài liệu riêng cho khóa học mình không (ngoài tài liệu admin tạo)? | Bản đầu: không, chỉ admin |
| 2 | Admin có được xem bài tập và điểm của khóa học không? | Có, chỉ xem, để theo dõi chất lượng |
| 3 | Giáo viên có được đánh dấu học viên ngừng học không? | Không, báo admin xử lý |
| 4 | Một khóa có nhiều giáo viên không? | Không, giữ một giáo viên như hiện tại |
| 5 | Có giữ tab "Chấm điểm" chung cho mọi khóa học ở sidebar giáo viên không? | Có, làm lối tắt vào hàng chờ chấm của tất cả các khóa học |
