# Đăng ký tham gia khóa học và duyệt yêu cầu

Học viên gửi yêu cầu trên Mobile qua `ClassroomsPage`, có thể mở `CourseCatalogDetailPage` rồi dùng biểu mẫu `_EnrollRequestSheet`. Quản trị viên xử lý hàng đợi trên `EnrollmentRequestsPage` qua `EnrollmentRequestPanel` của Web. Giáo viên phụ trách nhận thông báo khi có học viên được duyệt. Hai phiên đăng nhập độc lập, liên hệ qua mã yêu cầu (`requestId`). Các lời gọi HTTP chờ phản hồi cho từng thao tác. [M1] [M2] [W1] [W2] [B1] [B3] [B7]

Đối chiếu mã nguồn tại Backend `009d4e95`, Mobile `705b2b8e` và Web `ce6d99e2`. Ký hiệu `alt` chỉ nhánh thay thế, `opt` chỉ bước có điều kiện và `loop` chỉ bước lặp. Mã nguồn của từng thông điệp được liên kết ngay trong bảng.

## Học viên xem danh mục và gửi yêu cầu

| Step | Sender | Receiver | Method/Message | Return value | Condition |
|---|---|---|---|---|---|
| 1 | Học viên → ClassroomsPage | ClassroomListCubit → ClassroomUseCases | `initState` tải tab hiện hành hoặc `_refresh()`. `catalogCubit.load() → getCatalog(page: ...)` [M1] [M3] [M4] | Trang danh mục | opt · bảng tổng quan tải song song lớp đã vào, yêu cầu và danh mục. Loop tải thêm trang |
| 2 | ClassroomRepositoryImpl → ClassroomRemoteDataSource | StudentCourseController → CourseCatalogService | `catalog(page: ...) → catalog(page)`. GET `/api/v1/student/courses/catalog?page=…&size=20`. `getCatalog(pageable)` tra người dùng rồi gọi `getCatalog(studentId, bounded)` [M5] [M6] [B1] [B4] | HTTP 200, ApiResponse chứa `PageResponse<CourseCatalogItemResponse>` | STUDENT. Size phía máy chủ tối đa 20 |
| 3 | CourseCatalogService | UserRepository, PlanAccessService, EnrollmentEligibilityService, CourseRepository, CourseStudentRepository | `findById`, `currentPlan`, `resolveStudentCefr`, `findActiveCourseIdsByStudentId`, `findEligibleForEnrollmentWithTeacher`. Nạp số chỗ và yêu cầu, `evaluate` từng khóa [B4] [B5] | Danh mục có CTA, tình trạng yêu cầu, gói yêu cầu, cờ phù hợp CEFR | loop · loại khóa đã là thành viên, giữ khóa có thể giới thiệu. Khớp CEFR dùng khi sắp xếp/hiển thị |
| 4 | Học viên → ClassroomsPage | _EnrollRequestSheet → ClassroomUseCases | `_promptEnroll(course)` nhận lời nhắn từ biểu mẫu, gọi `requestEnrollment(course.id, message: message)` [M1] [M2] [M4] | `Future<Result<EnrollmentRequestItem>>` | opt · mở `_openCatalogDetail(item)` trước khi chọn đăng ký. Đóng biểu mẫu trả null hoặc đang gửi cùng courseId → dừng |
| 5 | ClassroomRepositoryImpl → ClassroomRemoteDataSource | StudentCourseController | `requestEnrollment(courseId, message: ...)` gửi POST `/api/v1/student/courses/{courseId}/enrollment-requests`. Chỉ thêm message sau trim nếu có nội dung [M5] [M6] [B1] [V1] | Đợi EnrollmentRequestResponse | STUDENT. Body có thể vắng, message tối đa 500 ký tự |
| 6 | StudentCourseController | UserRepository → EnrollmentCommandService | `getCurrentStudent()` dùng `findByEmail(email)` từ principal. `requestEnrollment(courseId, request) → createRequest(studentId, courseId, request)` [B1] [B6] | Danh tính học viên do máy chủ xác định | Bắt đầu giao dịch tạo yêu cầu |
| 7 | EnrollmentCommandService | UserRepository, CourseRepository → EnrollmentEligibilityService | `findByIdForUpdate(studentId)`, `findById(courseId)`, `requireEligibleForRequest(student, course, today)` [B5] [B6] | User đã khóa và Course, hoặc lỗi USER_NOT_FOUND/COURSE_NOT_FOUND/ACCESS_DENIED | Khóa theo học viên để tuần tự hóa hai lần gửi đồng thời |
| 8 | EnrollmentEligibilityService | PlanAccessService, CourseStudentRepository, EnrollmentRequestRepository | `canAttend`, `countByCourseIdAndStatus`, `findByCourseIdAndStudentId`, `existsByCourseIdAndStudentIdAndStatusIn`, `countByStudentIdAndStatusIn`. `evaluate(course, today, facts)` [B5] [B6] | Cho phép hoặc lỗi gói, khóa đóng, đủ sĩ số, đã ghi danh, trùng yêu cầu mở, vượt số yêu cầu mở | alt · kiểm tra PENDING và WAITLISTED khi đếm/tránh trùng. Lỗi dừng trước khi ghi |
| 9 | EnrollmentCommandService | EnrollmentRequestRepository → EnrollmentLifecycleService | `saveAndFlush` với course, student, message đã chuẩn hóa, status=PENDING. `notifyNewPendingRequestToAdmins(course, saved)` [B6] [B7] | Yêu cầu có id. Chưa có bản ghi thành viên mới | Giao dịch tạo. Lời nhắn trống lưu null |
| 10 | EnrollmentLifecycleService | UserRepository, EnrollmentRequestRepository, NotificationOutboxService | `findActiveIdsByRole(ADMIN)`, `countByCourseIdAndStatus`, `enqueue(...)` cho từng quản trị viên [B7] [N1] | Bản ghi thông báo chờ gửi | loop · quản trị viên đang hoạt động. Có nhiều yêu cầu thì dùng khóa gộp theo khóa học, ngày và quản trị viên |
| 11 | EnrollmentCommandService → StudentCourseController | ClassroomRepositoryImpl → ClassroomsPage | `toResponse(saved, course, student)`. HTTP 200. Mobile ánh xạ kết quả, `requestsCubit.upsert`, `_invalidate`, làm mới các danh sách liên quan [B1] [B6] [M1] [M5] | EnrollmentRequestItem, trạng thái PENDING trên đường tạo thông thường | alt · lỗi → hiện thông báo và cho phép thao tác lại. Trang chi tiết đánh dấu dữ liệu cần tải lại khi quay về |

## Quản trị viên xét duyệt trên Web

| Step | Sender | Receiver | Method/Message | Return value | Condition |
|---|---|---|---|---|---|
| 12 | Quản trị viên → EnrollmentRequestsPage | EnrollmentRequestPanel → enrollmentService | `load() → listForAdmin({status, courseId, page, size})`, GET `/api/v1/admin/enrollment-requests` [W1] [W2] [W3] [B3] | `Promise<PageResponse<EnrollmentRequest>>` trong Web | Phiên ADMIN độc lập. Mặc định lọc PENDING, có thể lọc WAITLISTED. Loop phân trang |
| 13 | AdminEnrollmentController | EnrollmentQueryService → EnrollmentRequestRepository | `listRequests(status, courseId, pageable) → listRequestsForAdmin(...) → filterForAdmin(...)`. Bổ sung gói, CEFR, số chỗ [B3] [B8] [W2] | HTTP 200, trang EnrollmentRequestResponse | Giao dịch chỉ đọc. Yêu cầu còn mở mới có thao tác quyết định trên Web |
| 14 | Quản trị viên → EnrollmentRequestPanel | enrollmentService → AdminEnrollmentController | `handleApprove(item) → approve(item.id)`. POST `/api/v1/admin/enrollment-requests/{requestId}/approve`. `approveRequest(requestId)` lấy `getCurrentAdminId()` qua UserRepository.findByEmail [W2] [W3] [B3] | Đợi kết quả quyết định | PENDING hoặc WAITLISTED |
| 15 | AdminEnrollmentController | EnrollmentCommandService → EnrollmentRequestRepository, CourseRepository | `approveRequest(requestId, adminId)`. Lần lượt `findCourseIdById(requestId)`, `findByIdForUpdate(courseId)`, `findByIdForUpdate(requestId)` [B3] [B6] | Khóa học và yêu cầu đã khóa để xét chỗ cuối cùng | Giao dịch duyệt riêng. CANCELLED do đầy → COURSE_FULL. Trạng thái đóng khác → ENROLLMENT_REQUEST_NOT_PENDING |
| 16 | EnrollmentCommandService | UserRepository → EnrollmentEligibilityService | `findById(adminId)`, `requireEligibleForApproval(student, course, today)` kiểm tra lại tài khoản, gói, lịch, sức chứa, tư cách thành viên [B5] [B6] | Cho phép hoặc lỗi nghiệp vụ | Quyết định dựa trên trạng thái hiện tại, kể cả khi khác lúc gửi. Lỗi ở đây không duyệt và không tự chuyển yêu cầu sang WAITLISTED |
| 17 | EnrollmentCommandService | CourseStudentRepository, EnrollmentRequestRepository | `findByCourseIdAndStudentId`. Tạo hoặc dùng lại thành viên, đặt ACTIVE và joinedAt, `saveAndFlush(enrollment)`. Ghi APPROVED, decidedBy, decidedAt bằng `save(request)` [B6] [E2] [E3] | Thành viên có hiệu lực và yêu cầu đã duyệt | Hai cập nhật cùng giao dịch |
| 18 | EnrollmentCommandService | NotificationOutboxService, EnrollmentLifecycleService | `enqueue` cho học viên. `notifyTeacherStudentJoined(course, student, keySuffix)`. `countByCourseIdAndStatus` ở CourseStudentRepository [B6] [B7] | Thông báo chờ gửi và sĩ số sau khi duyệt | opt · giáo viên phải tồn tại và khác người vừa được ghi danh |
| 19 | EnrollmentCommandService | EnrollmentLifecycleService, AdminAuditService → AdminAuditStore | `waitlistPendingForCourse(course, adminId, reason)` khi hết chỗ, `saveAll(pending)`. `record(ENROLLMENT_APPROVED, …)`. `toResponse(...)` [B6] [B7] [B9] [B10] [W1] [W2] | HTTP 200, EnrollmentRequestResponse. Web cập nhật danh sách và số lượng | opt/loop · khi activeAfter ≥ effectiveMaxStudents, các yêu cầu PENDING còn lại → WAITLISTED. Người vừa được duyệt giữ APPROVED |

## Từ chối, tự hủy và theo dõi kết quả

| Step | Sender | Receiver | Method/Message | Return value | Condition |
|---|---|---|---|---|---|
| 20 | Quản trị viên → RejectModal | enrollmentService → AdminEnrollmentController | `submit(event) → reject(request.id, trimmed)`. POST `/api/v1/admin/enrollment-requests/{requestId}/reject`, body {note} [W2] [W3] [B3] [V2] | Đợi EnrollmentRequestResponse | alt thay cho bước 14 · lý do bắt buộc, sau trim phải có nội dung, tối đa 500 ký tự |
| 21 | AdminEnrollmentController | EnrollmentCommandService → EnrollmentRequestRepository, UserRepository, NotificationOutboxService, AdminAuditService | `rejectRequest(requestId, adminId, body)` khóa yêu cầu, tra quản trị viên, lưu REJECTED với note, người và thời điểm quyết định, enqueue thông báo, ghi ENROLLMENT_REJECTED [B3] [B6] [W2] | HTTP 200, yêu cầu đã từ chối và lý do. Web cập nhật hàng đợi | Giao dịch riêng, chỉ PENDING/WAITLISTED. Quyết định tới sau gặp trạng thái đã đóng → lỗi |
| 22 | Học viên → ClassroomsPage | ClassroomUseCases → ClassroomRepositoryImpl → ClassroomRemoteDataSource | `_showRequest → _cancelRequest(request) → cancelEnrollmentRequest(request.id)`. DELETE `/api/v1/student/enrollment-requests/{requestId}` [M1] [M4] [M5] [M6] [B2] | Mobile nhận `Result<void>` và làm mới danh mục/yêu cầu | opt · học viên hủy khi yêu cầu còn mở |
| 23 | StudentEnrollmentController | EnrollmentCommandService → EnrollmentRequestRepository, NotificationOutboxService | `cancelRequest(studentId, requestId)`. `findByIdForUpdate`. Kiểm tra chủ sở hữu, lưu CANCELLED với decisionNote, decidedAt, enqueue thông báo cho chính học viên [B2] [B6] | HTTP 200, EnrollmentRequestResponse | Giao dịch riêng. Khác chủ → ACCESS_DENIED. Trạng thái đã đóng → ENROLLMENT_REQUEST_NOT_PENDING |
| 24 | Học viên → ClassroomsPage | ClassroomUseCases → ClassroomRepositoryImpl → ClassroomRemoteDataSource | `getEnrollmentRequests` gọi `enrollmentRequests(page, status: ...)` qua GET `/api/v1/student/enrollment-requests`. `StudentEnrollmentController.listMyRequests → EnrollmentQueryService.listRequestsForStudent → filterForStudent` [M1] [M4] [M5] [M6] [B1] [B2] [B8] | Trang yêu cầu của chính học viên, gồm trạng thái và quyết định | Phiên đọc độc lập. Mở lại hoặc làm mới. Danh sách lớp đã vào dùng GET /api/v1/student/courses và getCoursesByStudent |
| 25 | NotificationOutboxScheduler | NotificationOutboxService, NotificationService, NotificationPushDeliveryService | `triggerOnNewJob` sau commit hoặc `dispatchPendingNotifications` theo lịch. `claimBatch(1) → sendFromOutbox → deliver → markSent` hoặc markFailure [N1] [N2] | Trạng thái phát thông báo | Bất đồng bộ. Phản hồi tạo/duyệt không đợi thiết bị nhận thông báo |
| 26 | EnrollmentMaintenanceJob | EnrollmentLifecycleService → EnrollmentRequestRepository | `cleanupPendingRequests → runDailyCleanup`. `remindStalePendingRequests` xử lý yêu cầu treo theo cấu hình [B7] [B11] | Lưu các thay đổi phù hợp và/hoặc đưa thông báo nhắc vào outbox | loop · phiên theo lịch, có thể đưa yêu cầu vào danh sách chờ khi lớp đầy hoặc hủy khi mất điều kiện. Danh sách chờ vẫn cần quyết định duyệt |

**Điều kiện ghi danh.** Tài khoản phải có vai trò STUDENT, đang hoạt động và chưa xóa. Gói yêu cầu bằng null hoặc BASIC được chuẩn hóa thành PREMIUM. Khóa phải hoạt động, ở ENROLLING hoặc IN_PROGRESS, chưa qua ngày kết thúc và trong cửa sổ đăng ký. Nếu IN_PROGRESS và thiếu ngày đóng đăng ký cụ thể, hệ thống dùng giới hạn tuần vào muộn. Sức chứa lấy từ khóa học hoặc cấu hình mặc định. Độ lệch tối đa một bậc CEFR phục vụ đánh giá mức phù hợp của danh mục. Lệnh tạo và lệnh duyệt kiểm tra các điều kiện ở bước 8 và 16. [B4] [B5]

**Dữ liệu và quyền.** `User/users` nhận diện học viên, quản trị viên và giáo viên. `Course/courses`, `EnrollmentRequest/enrollment_requests` và `CourseStudent/course_students` phân biệt khóa, yêu cầu và tư cách thành viên. Quyền theo gói lấy qua `PlanAccessService`. `NotificationOutboxEvent/notification_outbox` lưu việc cần thông báo. `AdminAuditStore` ghi trực tiếp `admin_audit_logs` trong giao dịch quyết định. Duyệt thuộc vai trò ADMIN. Việc giáo viên nhận tin có thành viên mới không trao quyền quyết định yêu cầu. [E1] [E2] [E3] [E4] [E5] [E6] [B3] [B7] [B10]

[M1]: ../../../../nexlingo/lib/features/classroom/presentation/pages/classroom_pages.dart
[M2]: ../../../../nexlingo/lib/features/classroom/presentation/pages/course_catalog_detail_page.dart
[M3]: ../../../../nexlingo/lib/features/classroom/presentation/bloc/classroom_cubit.dart
[M4]: ../../../../nexlingo/lib/features/classroom/domain/use_cases/classroom_use_cases.dart
[M5]: ../../../../nexlingo/lib/features/classroom/data/repositories/classroom_repository_impl.dart
[M6]: ../../../../nexlingo/lib/features/classroom/data/data_sources/classroom_remote_data_source.dart
[W1]: ../../../../english-app-frontend/src/pages/EnrollmentRequestsPage.tsx
[W2]: ../../../../english-app-frontend/src/components/students/EnrollmentRequestPanel.tsx
[W3]: ../../../../english-app-frontend/src/services/enrollmentService.ts
[B1]: ../../../src/main/java/com/example/english_app/controller/course/StudentCourseController.java
[B2]: ../../../src/main/java/com/example/english_app/controller/course/StudentEnrollmentController.java
[B3]: ../../../src/main/java/com/example/english_app/controller/course/AdminEnrollmentController.java
[B4]: ../../../src/main/java/com/example/english_app/service/course/CourseCatalogService.java
[B5]: ../../../src/main/java/com/example/english_app/service/course/EnrollmentEligibilityService.java
[B6]: ../../../src/main/java/com/example/english_app/service/course/EnrollmentCommandService.java
[B7]: ../../../src/main/java/com/example/english_app/service/course/EnrollmentLifecycleService.java
[B8]: ../../../src/main/java/com/example/english_app/service/course/EnrollmentQueryService.java
[B9]: ../../../src/main/java/com/example/english_app/service/admin/AdminAuditService.java
[B10]: ../../../src/main/java/com/example/english_app/repository/admin/AdminAuditStore.java
[B11]: ../../../src/main/java/com/example/english_app/scheduler/EnrollmentMaintenanceJob.java
[V1]: ../../../src/main/java/com/example/english_app/dto/request/course/CreateEnrollmentRequest.java
[V2]: ../../../src/main/java/com/example/english_app/dto/request/course/RejectEnrollmentRequest.java
[N1]: ../../../src/main/java/com/example/english_app/service/notification/NotificationOutboxService.java
[N2]: ../../../src/main/java/com/example/english_app/scheduler/NotificationOutboxScheduler.java
[E1]: ../../../src/main/java/com/example/english_app/entity/course/Course.java
[E2]: ../../../src/main/java/com/example/english_app/entity/course/CourseStudent.java
[E3]: ../../../src/main/java/com/example/english_app/entity/course/EnrollmentRequest.java
[E4]: ../../../src/main/java/com/example/english_app/entity/user/User.java
[E5]: ../../../src/main/java/com/example/english_app/service/subscription/PlanAccessService.java
[E6]: ../../../src/main/java/com/example/english_app/entity/notification/NotificationOutboxEvent.java
