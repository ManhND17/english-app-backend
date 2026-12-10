# Kiến trúc và thiết kế

## MUST KNOW — cấu trúc

```mermaid
flowchart TB
 M[Mobile Flutter] -->|REST và sự kiện| B[Backend Spring Boot]
 W[Web React Admin và Teacher] -->|REST và WebSocket| B
 B --> P[(PostgreSQL và pgvector)]
 B --> R[(Redis)]
 B --> AI[Dịch vụ mô hình và giọng nói]
 B --> S[Cloudinary]
 G[Google Play và Pub/Sub] --> B
 B --> O[Outbox và worker]
 O --> P
```

Backend là Spring Boot tổ chức theo miền và lớp, phù hợp mô tả **modular monolith**. Service cùng tiến trình và DB không phải microservice độc lập.

| Lớp | Trách nhiệm | Ví dụ |
|---|---|---|
| Controller | HTTP, DTO, principal và vai trò | TeacherAssignmentController |
| Service | Luật, giao dịch, phối hợp dữ liệu | AssignmentSubmissionService |
| Repository hoặc Store | JPA nghiệp vụ, JDBC vector và queue | CourseRepository, KbChunkStore |
| Entity | Trạng thái và quan hệ lưu trữ | CourseStudent, AssignmentSubmission |
| DTO và Mapper | Hợp đồng API, chuyển dữ liệu | GradeSubmissionRequest, CourseMapper |
| Worker và Scheduler | Xử lý sau commit, retry, định kỳ | LearningEventWorker, CourseReviewScheduler |

Nguồn [TeacherAssignmentController · dòng 46](../../../src/main/java/com/example/english_app/controller/course/TeacherAssignmentController.java#L46), [AssignmentSubmissionService · dòng 210](../../../src/main/java/com/example/english_app/service/course/AssignmentSubmissionService.java#L210), [KbChunkStore · dòng 26](../../../src/main/java/com/example/english_app/repository/tutor/KbChunkStore.java#L26), [LearningEventWorker · dòng 22](../../../src/main/java/com/example/english_app/scheduler/LearningEventWorker.java#L22).

## SHOULD KNOW — Mobile và Web

Mobile chia presentation, domain, data theo tính năng. Widget nhận trạng thái Bloc/Cubit. Domain giữ mô hình và hợp đồng repository. Data gọi API và ánh xạ DTO. GetIt và Injectable nối phụ thuộc. Không khẳng định mọi tính năng đều tuân thủ Clean Architecture tuyệt đối. GetIt được khai báo ở injection.dart. AppDependencies đặt các phụ thuộc như SessionBloc, LoginUseCase và PlacementTestRepository vào constructor. [GetIt · dòng 6](../../../../nexlingo/lib/app/di/injection.dart#L6), [AppDependencies · dòng 24](../../../../nexlingo/lib/app/app_dependencies.dart#L24).

Ví dụ `ClassroomsPage → ClassroomListCubit → ClassroomUseCases → ClassroomRepositoryImpl → ClassroomRemoteDataSource`. `TodayPlanPage` mở hoạt động rồi refresh khi quay lại. `BillingCubit` phối hợp API và sự kiện SDK, không phải một HTTP request đơn lẻ. Nguồn [ClassroomsPage · dòng 125](../../../../nexlingo/lib/features/classroom/presentation/pages/classroom_pages.dart#L125), [TodayPlanPage._open · dòng 51](../../../../nexlingo/lib/features/adaptive_learning/presentation/pages/today_plan_page.dart#L51), [GoogleBillingStore.purchases · dòng 34](../../../../nexlingo/lib/features/premium/data/google_billing_store.dart#L34).

Web dùng trang, component, hook và service API. `api.ts` quản lý token và retry sau refresh. `refreshInFlight` gộp refresh trong cùng phiên JavaScript, không thay thế phối hợp nhiều tab hay phân quyền server. Nguồn [API client · dòng 6](../../../../english-app-frontend/src/lib/api.ts#L6), [DashboardPage · dòng 56](../../../../english-app-frontend/src/pages/DashboardPage.tsx#L56), [WeeklyPlanTab · dòng 54](../../../../english-app-frontend/src/components/courses/WeeklyPlanTab.tsx#L54).

## MUST KNOW — đồng bộ và bất đồng bộ

HTTP duyệt tham gia hoặc nộp bài trả kết quả sau xử lý request. Provider AI và cửa hàng thanh toán nằm ngoài rollback của PostgreSQL.

`LearningEventOutboxService.saveOutbox` yêu cầu giao dịch đang tồn tại bằng propagation MANDATORY. Worker được đánh thức sau commit và có polling. Queue claim nằm trong DB. `LearningEventProcessor` dùng REQUIRES_NEW, kiểm tra claim, chạy consumer, đánh dấu hoàn tất theo claim. Đây là xử lý có retry và chống tác động lặp, không bảo đảm “exactly once” cho mọi tác dụng bên ngoài.

Nguồn [LearningEventOutboxService · dòng 32](../../../src/main/java/com/example/english_app/service/adaptive/event/LearningEventOutboxService.java#L32), [LearningEventQueueStore · dòng 14](../../../src/main/java/com/example/english_app/repository/adaptive/LearningEventQueueStore.java#L14), [LearningEventProcessor · dòng 18](../../../src/main/java/com/example/english_app/service/adaptive/event/LearningEventProcessor.java#L18), [LearningEventRouter · dòng 21](../../../src/main/java/com/example/english_app/service/adaptive/event/LearningEventRouter.java#L21).

WebSocket dùng ticket truy cập. Speaking còn có SSE `stream-response`. REST đọc lại trạng thái hỗ trợ phục hồi khi realtime mất kết nối. Nguồn [RealtimeTicketService · dòng 17](../../../src/main/java/com/example/english_app/realtime/RealtimeTicketService.java#L17), [SpeakingSessionController · dòng 101](../../../src/main/java/com/example/english_app/controller/speaking/SpeakingSessionController.java#L101).

## ADVANCED — đánh giá lựa chọn

Các lý do dưới đây là **diễn giải kỹ thuật**, không phải lịch sử lựa chọn đã được nhóm xác nhận.

| Hiện có | Lợi ích | Đánh đổi | Thay thế và điều kiện cân nhắc |
|---|---|---|---|
| Monolith theo miền | Giao dịch chung thuận tiện | Dùng chung tài nguyên và chu kỳ triển khai | Tách dịch vụ khi cần mở rộng độc lập |
| JPA và JDBC | Quan hệ rõ, truy vấn chuyên biệt linh hoạt | Cần đồng nhất transaction và schema | Chỉ JPA hoặc query framework |
| PostgreSQL và pgvector | Nguồn, ACL, vector cùng DB | Vector cạnh tranh tài nguyên nghiệp vụ | Vector DB riêng, phải đồng bộ quyền |
| Redis | Trạng thái ngắn hạn dùng chung | TTL, mất kết nối, phối hợp nhiều tiến trình | DB lock hoặc broker tùy yêu cầu |
| Outbox trong DB | Không mất ý định xử lý sau commit | Backlog, polling và retry cần giám sát | Broker kết hợp outbox hoặc CDC |
| JSON snapshot | Giữ ngữ cảnh lịch sử | Dung lượng và phiên bản schema | Bảng lịch sử chuẩn hóa |
| AI provider ngoài | Không phải huấn luyện LLM lớn | Chi phí, độ trễ, thay đổi chất lượng | Mô hình local cần kiểm chứng lại |

Không có bằng chứng nhóm đã loại mọi phương án bằng benchmark.

## ADVANCED — điểm cần cải thiện khi tăng tải

`CourseReviewScheduler` đọc khóa rồi lặp học viên và kỳ. `generateAiDrafts` gọi AI trong đường giao dịch, có thể giữ tài nguyên lâu. `TutorGuard` dùng Redis nhưng giới hạn xử lý toàn cụm còn phụ thuộc phần điều phối trong tiến trình. Khóa assignment lúc nộp bảo vệ dữ liệu nhưng tuần tự hóa nhiều bài nộp cùng assignment.

Nguồn [CourseReviewScheduler · dòng 53](../../../src/main/java/com/example/english_app/scheduler/CourseReviewScheduler.java#L53), [CourseReviewService · dòng 171](../../../src/main/java/com/example/english_app/service/course/CourseReviewService.java#L171), [TutorGuard · dòng 27](../../../src/main/java/com/example/english_app/service/tutor/TutorGuard.java#L27), [AssignmentSubmissionService · dòng 66](../../../src/main/java/com/example/english_app/service/course/AssignmentSubmissionService.java#L66). Đây là rủi ro từ mã, chưa phải kết quả thử tải.
