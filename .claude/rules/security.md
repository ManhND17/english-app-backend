---
paths:
  - "src/main/java/**/security/**/*.java"
  - "src/main/java/**/controller/**/*.java"
  - "src/main/java/**/service/**/*.java"
  - "src/main/resources/application*.yaml"
---

# Quy tắc bảo mật

## Phân quyền 2 lớp (bắt buộc)
1. **Role** — `@PreAuthorize` ở controller: `hasRole('ADMIN')`, `hasAnyRole('TEACHER', 'ADMIN')`, `hasRole('STUDENT')`. Viết thống nhất dạng `hasAnyRole('TEACHER', 'ADMIN')`.
2. **Ownership** — trong service, với mọi tài nguyên có chủ: dùng `CourseAccessService` (`requireTeacherOrAdmin`, `requireOwnerOrAdmin`, `requireCourseTeacher`, `requireAdmin`) hoặc quyền chi tiết `Permission`. Teacher chỉ thao tác trên khóa học mình phụ trách; student chỉ thấy dữ liệu của mình.
- Truy cập sai quyền → `ErrorCode.COURSE_ACCESS_DENIED` / `ACCESS_DENIED`. Tài nguyên của người khác mà không được phép thấy → cân nhắc trả 404 thay vì 403 để không lộ sự tồn tại.
- Mỗi thay đổi phân quyền → thêm/cập nhật contract test (xem `TeacherCourseAuthorizationContractTest`).

## Dữ liệu & bí mật
- Không log: password, OTP, access/refresh token, JWT private key, nội dung `Authorization`, số thẻ/thông tin thanh toán, email+phone đầy đủ ở mức INFO.
- Secret chỉ đến từ biến môi trường / Azure App Settings. Không thêm giá trị thật vào `application.yaml`; không commit `firebase-adminsdk.json`, `application-*.yaml`.
- Token không bao giờ nằm trong query string (bị ghi log proxy) — dùng header/body.

## Input
- Validate mọi input ở DTO; giới hạn độ dài chuỗi, kích thước list, kích thước file (ảnh/audio ≤ cấu hình).
- Upload: kiểm tra MIME thật (magic bytes) chứ không tin extension/Content-Type; tên file lưu do server sinh.
- Endpoint gọi AI/tốn chi phí → `@RateLimitedAi` hoặc rate limit Redis.
- Webhook VNPay / Google Play: xác minh chữ ký trước khi xử lý.

## Thay đổi `security/`
- Không mở rộng `permitAll()` mà không giải thích lý do trong code review.
- CORS chỉ cho origin cấu hình qua biến môi trường (`app.frontend-url`), không `*` khi có credentials.
