# english-app-backend

Backend Spring Boot cho app học tiếng Anh. Phục vụ 2 client:
- **Web quản trị** (`../english-app-frontend`, React) — role `ADMIN`, `TEACHER`.
- **App mobile** (Flutter, repo khác) — role `STUDENT`. Mọi thay đổi API mà mobile dùng phải có changelog trong `docs/` (xem skill `mobile-api-changelog`).

## Stack
Java 21 · Spring Boot 3.5 · Spring Security (OAuth2 resource server, JWT) · JPA/Hibernate · PostgreSQL 15 + pgvector (gia sư AI) · Flyway · Redis (cache, rate limit) · LLM gọi trực tiếp qua REST (Gemini, OpenAI), không dùng Spring AI · Azure Blob/Speech · Cloudinary · Firebase FCM · VNPay · springdoc-openapi. Deploy: GitHub Actions → Azure Web App (push `main`).

## Lệnh thường dùng
```bash
docker compose up -d postgres redis         # DB 5433, Redis 6379
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
./mvnw test                                  # toàn bộ test
./mvnw test -Dtest=TeacherCourseAuthorizationContractTest   # một class
# Test *PostgresIntegrationTest (bị bỏ qua nếu thiếu biến môi trường; CI luôn chạy):
docker run -d --name pg-test -e POSTGRES_PASSWORD=postgres -p 127.0.0.1:55440:5432 pgvector/pgvector:pg17 -c max_connections=500
ONBOARDING_TEST_JDBC_URL=jdbc:postgresql://127.0.0.1:55440/postgres ./mvnw test -Dtest='*PostgresIntegrationTest'
./mvnw -q compile                            # kiểm tra biên dịch nhanh
./mvnw checkstyle:check@comment-policy      # Checkstyle: TODO/FIXME, thụt lề comment (cũng chạy trong mvn verify)
```
Swagger: `http://localhost:8080/swagger-ui.html`.

## Kiến trúc (package `com.example.english_app`)
`controller/<domain>` → `service/<domain>` → `repository/<domain>` → `entity/<domain>`.
- `dto/request`, `dto/response` — DTO tách khỏi entity; **không bao giờ trả entity ra API**.
- `mapper/` — mapper viết tay (`@Component`, builder), không dùng MapStruct.
- `exception/` — `ErrorCode` (enum: code + message tiếng Việt + HttpStatus), `AppException`, `GlobalExceptionHandler`, `ApiErrorWriter`.
- `config/*Properties` — tham số vận hành qua `@ConfigurationProperties`.
- `scheduler/`, `event/`, `listener/` — job định kỳ, domain event, outbox.
- `entity/enums/` — toàn bộ enum nghiệp vụ.
- Domain: `course` (khóa học, tuần, bài tập, tuyển sinh, live session, review), `adaptive`, `assessment`, `practice`, `speaking`, `ipa`, `vocabulary`, `gamification`, `notification`, `subscription`, `onboarding`, `storage`, `auth`, `user`.

## Convention bắt buộc (tóm tắt — chi tiết trong `.claude/rules/`)
- Response thành công: `ResponseEntity<ApiResponse<T>>` với `ApiResponse.success(...)`; danh sách phân trang dùng `PageResponse<T>`.
- Lỗi nghiệp vụ: `throw ErrorCode.XXX.toException()` (hoặc `new AppException(ErrorCode.XXX, msg, data)`). Không throw `RuntimeException`/`ResponseStatusException` trần.
- Phân quyền 2 lớp: `@PreAuthorize` ở controller (role) **và** kiểm tra quyền sở hữu ở service (`CourseAccessService`, `Permission`).
- Thay đổi schema **chỉ** qua Flyway migration mới (`ddl-auto: validate`). Không sửa migration đã merge.
- Thời gian nghiệp vụ theo `AppTimeZone` (Asia/Ho_Chi_Minh).
- Không hardcode ngưỡng/URL/timeout/secret → `*Properties` + biến môi trường.
- Message hiển thị cho người dùng: tiếng Việt. Tên định danh code, log, Javadoc: tiếng Anh.
- Comment: **mặc định không viết**; chỉ giải thích vì sao hoặc cảnh báo bẫy, không bắt chước mật độ comment của code cũ (xem `.claude/rules/comments.md`).

## Git
- Commit message viết tiếng Anh, theo Conventional Commits: `feat|fix|refactor|test|docs|chore(scope): short description` (ví dụ `fix(auth): reject expired OTP`); mỗi commit một mục đích.
- `main` là nhánh triển khai, chỉ merge qua PR khi CI xanh. Commit/push chỉ khi người dùng yêu cầu.
- Không làm việc hay commit trực tiếp trên `main`. Trước khi làm chức năng hoặc sửa lỗi, tạo nhánh từ `main` mới nhất: `git fetch origin && git switch --no-track -c <tên-nhánh> origin/main`.
- Luôn thêm `--no-track` khi tạo nhánh từ `origin/main` (không thì `git push` đẩy thẳng vào `main`); lần push đầu dùng `git push -u origin <tên-nhánh>`.
- Tên nhánh theo kebab-case: `feat/<tên>` cho chức năng, `fix/<tên>` cho sửa lỗi. Một nhánh một chức năng; chức năng đụng cả backend và frontend dùng cùng tên nhánh ở hai repo.
- Nếu đang ở `main` (hoặc nhánh không liên quan) mà đã có thay đổi chưa commit: dừng, báo người dùng rồi tạo nhánh mới trước khi commit; thay đổi chưa commit đi theo sang nhánh mới.

## Bí mật — KHÔNG đọc, in, commit
`src/main/resources/firebase-adminsdk.json`, `application-local.yaml`, `application-prod.yaml`, `.env*`. `application.yaml` chỉ chứa `${ENV_VAR}`.

## Hooks (`.claude/hooks/`, khai báo trong `.claude/settings.json`, cần Node)
- `guard.mjs` (PreToolUse): chặn lệnh/công cụ chạm file bí mật, `git commit`/`push` khi đang ở `main` hoặc push lên `main`, sửa migration đã có trên `origin/main`, tạo migration trùng version. Là rào chống nhầm, không phải ranh giới bảo mật.
- `verify.mjs` (UserPromptSubmit + Stop): nếu lượt đó làm đổi `src/`/`pom.xml`, chạy `./mvnw -q compile` (gồm Checkstyle) trước khi Claude kết thúc; lỗi thì phải sửa tiếp (tối đa 3 lần). Lượt chỉ hỏi đáp hoặc cây code đã pass thì bỏ qua. Test vẫn chạy tay hoặc trên CI.
- `session-context.mjs` (SessionStart): báo nhánh hiện tại, số file chưa commit, version Flyway kế tiếp.
- Test hook: `node --test ".claude/hooks/*.test.mjs"` (chạy lại sau khi sửa hook).

## Skills của repo
- `new-endpoint` — thêm API end-to-end (DTO, service, controller, ErrorCode, test, changelog).
- `flyway-migration` — tạo migration đúng chuẩn.
- `mobile-api-changelog` — ghi `docs/mobile/changelog/mobile_changes_<date>.md` cho team Flutter.
- `java-code-review` — review code Java/Spring theo checklist dự án.
