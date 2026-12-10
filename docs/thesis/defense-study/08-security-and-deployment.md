# Bảo mật và triển khai

## MUST KNOW — xác thực và phân quyền

AuthService dùng PasswordEncoder, OTP và TokenService. Access token và refresh token có loại và token version. ActiveAccountFilter kiểm tra trạng thái user/phiên bản để token cũ không mặc nhiên vượt thay đổi tài khoản. API còn có @PreAuthorize và guard theo đối tượng.

| Lớp bảo vệ | Ví dụ |
|---|---|
| Authentication | JWT hợp lệ và đúng loại |
| Account validity | ActiveAccountFilter, trạng thái tài khoản và token version |
| RBAC | AdminEnrollmentController chỉ ADMIN, TeacherAssignmentController chỉ TEACHER |
| Object authorization | requireCourseTeacher, requireStudentViewer, kiểm tra owner result |
| Entitlement | PlanAccessService và điều kiện tham gia khóa |
| Idempotency và ownership | Token mua, client message ID, submission unique |

Nguồn [SecurityConfig · dòng 52](../../../src/main/java/com/example/english_app/security/config/SecurityConfig.java#L52), [TokenService · dòng 17](../../../src/main/java/com/example/english_app/service/auth/TokenService.java#L17), [ActiveAccountFilter · dòng 28](../../../src/main/java/com/example/english_app/security/filter/ActiveAccountFilter.java#L28), [CourseAccessService · dòng 101](../../../src/main/java/com/example/english_app/service/course/CourseAccessService.java#L101).

Không coi Admin là “siêu giáo viên” cho mọi API. Role guard ở controller có thể chặn trước khi service xét quyền rộng. Không tin courseId/studentId từ client nếu chưa kiểm tra đối tượng.

## SHOULD KNOW — vòng đời token

Refresh xác thực token, version và binding Redis rồi cấp access mới, giữ refresh token hiện tại trong đường đã đọc. Không gọi đây là rotating refresh token theo từng lần sử dụng. Logout xóa binding refresh. Access đã cấp vẫn có thể sống đến expiry nếu version/account không đổi.

OAuth2 success tạo code trao đổi Redis sống ngắn, được tiêu thụ một lần, thay việc đưa access token dài hạn trực tiếp qua URL callback. RealtimeTicketService phát ticket dùng một lần cho WebSocket. Nguồn [AuthService · dòng 215](../../../src/main/java/com/example/english_app/service/auth/AuthService.java#L215), [AuthService · dòng 254](../../../src/main/java/com/example/english_app/service/auth/AuthService.java#L254), [OAuth2ExchangeCodeService · dòng 13](../../../src/main/java/com/example/english_app/security/oauth2/OAuth2ExchangeCodeService.java#L13), [RealtimeTicketService · dòng 17](../../../src/main/java/com/example/english_app/realtime/RealtimeTicketService.java#L17).

Web `api.ts` lưu token ở localStorage, có refreshInFlight và retry có giới hạn. Điều này thuận tiện nhưng XSS có thể đọc token. Chưa có bằng chứng kiểm thử xâm nhập đủ để kết luận không có XSS. Đề xuất cân nhắc mô hình cookie HttpOnly và bảo vệ CSRF tương ứng nếu thay kiến trúc, không mô tả như cấu hình hiện tại. Nguồn [API token storage · dòng 43](../../../../english-app-frontend/src/lib/api.ts#L43).

## ADVANCED — AI và dữ liệu riêng tư

Tutor phải kiểm tra scope tài liệu, hội thoại và plan trước retrieval. Nguồn có trích dẫn không được vượt quyền chỉ vì vector tương tự. Verifier hạn chế cấu trúc/source/action, không phải bộ chứng minh chống prompt injection hoàn chỉnh.

Transcript, tệp và nội dung câu hỏi gửi provider là biên dữ liệu cần quản trị khi triển khai thật. Không đưa API key, refresh token hoặc purchaseToken thô vào tài liệu/screenshot bảo vệ. Nguồn [KnowledgeRetriever · dòng 22](../../../src/main/java/com/example/english_app/service/tutor/KnowledgeRetriever.java#L22), [TutorAccess · dòng 14](../../../src/main/java/com/example/english_app/service/tutor/TutorAccess.java#L14), [TutorAnswerVerifier · dòng 22](../../../src/main/java/com/example/english_app/service/tutor/TutorAnswerVerifier.java#L22).

Thông báo Google Pub/Sub dùng cơ chế OIDC và cấu hình xác thực của đường billing riêng. Không khẳng định mọi môi trường đều bật xác thực khi chưa kiểm tra giá trị runtime. Nguồn [GooglePlayBillingService · dòng 105](../../../src/main/java/com/example/english_app/service/subscription/googleplay/GooglePlayBillingService.java#L105).

## MUST KNOW — công nghệ và phiên bản

| Thành phần | Căn cứ hiện tại | Cách trình bày |
|---|---|---|
| Backend | pom.xml Spring Boot 3.5.15, Java 21 | Phiên bản khai báo của ứng dụng |
| Mobile | pubspec.yaml Dart ^3.12.2, flutter_bloc ^9.1.1, Dio ^5.9.2, Injectable ^3.0.0 | Ràng buộc dependency, không đồng nhất mọi máy resolve một phiên bản |
| Web | React ^18.3.1, TypeScript ^5.5.4, Vite ^5.4.2 theo manifest | Lần kiểm thử ghi TypeScript 5.9.3 và Vite 5.4.21 |
| DB local | docker-compose pgvector/pgvector:pg15 | Môi trường phát triển |
| DB CI Backend | Container pgvector PostgreSQL 17 trong workflow | Môi trường kiểm tra CI |
| DB thực nghiệm/kiểm thử | PostgreSQL 16.14, pgvector 0.8.3 theo hồ sơ | Môi trường đã đo |
| Redis local | redis:7-alpine | Không suy ra phiên bản dịch vụ production |

Nguồn [pom.xml · dòng 8](../../../pom.xml#L8), [pubspec.yaml · dòng 21](../../../../nexlingo/pubspec.yaml#L21), [docker-compose.yml · dòng 5](../../../docker-compose.yml#L5), [Backend CI · dòng 1](../../../.github/workflows/ci.yml#L1), [hồ sơ kiểm thử](../testing/CH05-ket-qua-kiem-thu.md). [Web package.json · dòng 15](../../../../english-app-frontend/package.json#L15). Phiên bản khác nhau là điều cần giải thích, không tự sửa cho giống nhau trong tài liệu.

## MUST KNOW — pipeline Backend

```mermaid
flowchart LR
 A[Pull request main] --> B[CI Java 21 và PostgreSQL thử nghiệm]
 B --> C[mvn verify]
 D[Push main hoặc chạy deploy thủ công] --> E[Test job mvn verify]
 E --> F[Build job phụ thuộc test]
 F --> G[mvn clean package bỏ chạy lại test]
 G --> H[Azure Web App triển khai JAR]
```

Workflow deploy có job test trước job build/deploy. Bỏ chạy test ở bước package không đồng nghĩa pipeline bỏ kiểm thử, vì cần job test đạt. Dockerfile là lựa chọn đóng gói khác, không có bước build/push Docker image trong đường deploy JAR này. Secret và profile môi trường được cấu hình ngoài tài liệu. File workflow chứng minh quy trình khai báo, chưa chứng minh lần triển khai production thành công.

Nguồn [Backend CI · dòng 43](../../../.github/workflows/ci.yml#L43), [Backend deploy · dòng 43](../../../.github/workflows/deploy.yml#L43), [Azure deployment · dòng 63](../../../.github/workflows/deploy.yml#L63).

## SHOULD KNOW — Web và Mobile

Web có scripts lint và build, build chạy TypeScript rồi Vite. `vercel.json` khai báo rewrite cho SPA. Không tìm thấy GitHub Actions triển khai Web trong kho đã kiểm tra. Vì vậy pipeline “push Git → Vercel build → publish” chỉ là phương án khi xác minh cấu hình dashboard Vercel, không được trình bày như bằng chứng đã chạy.

Nguồn [Vercel SPA rewrite · dòng 1](../../../../english-app-frontend/vercel.json#L1), [kết quả lint/build](../testing/CH05-ket-qua-kiem-thu.md).

Mobile CI chạy dependencies, analyze, tests và build APK profile development. Closed Testing kiểm tra CI đúng SHA/nhánh/kho, build AAB đã ký rồi upload ở trạng thái draft. Production Gate chỉ kiểm tra điều kiện CI của main, không build bundle hoặc phát hành công khai trong workflow hiện tại.

Nguồn [Mobile CI · dòng 49](../../../../nexlingo/.github/workflows/ci.yml#L49), [Upload bản draft · dòng 280](../../../../nexlingo/.github/workflows/cd-closed-testing.yml#L280), [Production preflight · dòng 20](../../../../nexlingo/.github/workflows/cd-production.yml#L20).

## ADVANCED — mở rộng và bằng chứng còn thiếu

Cần đo pool DB, backlog, retry, Redis, giới hạn provider, timeout và độ trễ ở tải đồng thời đại diện. Giới hạn maxConcurrentAnswers=32 trong TutorProperties là theo instance, không tự tạo giới hạn chung cho mọi replica. Chưa có số liệu SLA, uptime, chi phí mỗi người dùng hay kiểm thử phục hồi thảm họa trong hồ sơ này.

Đề xuất khi tăng tải là phân trang scheduler, tách lời gọi AI khỏi transaction dài, kiểm soát quota toàn cụm, metric hàng đợi và rehearsal backup/restore. Đây là hướng cải tiến, không phải hệ thống đã hoàn thành tất cả.
