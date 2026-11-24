---
paths:
  - "src/main/java/**/controller/**/*.java"
  - "src/main/java/**/dto/**/*.java"
  - "src/main/java/**/mapper/**/*.java"
---

# Quy tắc thiết kế REST API

## URL
- Prefix `/api/v1`, theo đối tượng sử dụng: `/admin/...`, `/teacher/...`, `/student/...`; endpoint dùng chung không prefix role.
- Danh từ số nhiều, kebab-case: `/teacher/courses/{courseId}/assignments`, `/admin/enrollment-requests`.
- Hành động không phải CRUD → sub-resource động từ: `POST /admin/enrollment-requests/{id}/approve`.
- Path variable đặt tên rõ: `{courseId}`, `{studentId}` — không dùng `{id}` khi có nhiều cấp.

## Controller
- Mỏng: chỉ nhận input, gọi service, bọc `ApiResponse`. Không có logic nghiệp vụ, không gọi repository trực tiếp (ngoại lệ hiện hữu: lấy user hiện tại).
- Luôn có `@PreAuthorize` ở class hoặc method. Method ghi (POST/PUT/PATCH/DELETE) phải ghi rõ role nếu khác class.
- `@Valid` cho mọi `@RequestBody`. `@Operation(summary = "...")` tiếng Việt cho mọi endpoint.
- Phân trang: `@PageableDefault(sort = "id", ...) Pageable` → trả `PageResponse<T>`; không trả `Page<T>` của Spring.
- Kiểu trả về: `ResponseEntity<ApiResponse<T>>`. Tạo mới trả 201 khi phù hợp; xóa trả `ApiResponse.success("Đã xóa ...")`.
- Không bao giờ nhận `userId`/`teacherId` của người gọi từ client — luôn lấy từ `SecurityContext`.

## DTO
- Request: `XxxRequest`, response: `XxxResponse`, đặt trong sub-package domain (`dto/request/classroom`).
- Request DTO dùng Bean Validation (`@NotNull`, `@NotBlank`, `@Size(max=...)`, `@Positive`...) với message tiếng Việt.
- Không lộ entity, không lộ field nhạy cảm (password hash, token, tokenVersion, providerId).
- Enum trong JSON serialize bằng `name()`; thêm giá trị enum mới là thay đổi API → mobile phải biết.

## Tương thích ngược (mobile đã phát hành không update ngay được)
- **Không** đổi tên/xóa field, đổi kiểu, đổi nghĩa field hoặc đổi URL đang được mobile dùng.
- Chỉ **thêm** field (nullable/có default). Cần phá vỡ → endpoint mới hoặc version mới, giữ cái cũ đến khi mobile migrate.
- Mọi thay đổi ảnh hưởng mobile → cập nhật `docs/mobile/changelog/mobile_changes_<yyyy-MM-dd>.md` (skill `mobile-api-changelog`).
