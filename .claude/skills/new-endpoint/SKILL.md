---
name: new-endpoint
description: Thêm hoặc sửa REST API end-to-end trong backend Spring Boot (DTO, service, controller, ErrorCode, phân quyền, migration, test, changelog mobile). Dùng khi người dùng yêu cầu "thêm API", "tạo endpoint", "làm chức năng X cho admin/teacher/student" ở backend.
---

# Thêm endpoint mới

Làm theo thứ tự. Trước khi viết code, tìm 1 endpoint tương tự cùng domain (`controller/<domain>`) và bám theo style của nó.

## 1. Xác định hợp đồng
- Ai gọi? `ADMIN` / `TEACHER` (web) hay `STUDENT` (mobile) → quyết định prefix URL (`/admin`, `/teacher`, `/student`) và changelog.
- Method + URL theo `.claude/rules/api-design.md`. Kiểm tra trùng: `grep -rn "<path>" src/main/java/**/controller`.
- Rule ownership: ai được thao tác tài nguyên nào? Có helper trong `CourseAccessService` chưa?
- Nếu yêu cầu mơ hồ ở điểm ảnh hưởng hợp đồng (quyền, trạng thái, phân trang) → hỏi người dùng trước.

## 2. Schema (nếu cần)
Dùng skill `flyway-migration`. Cập nhật entity tương ứng (LAZY, `EnumType.STRING`, không `@Data`).

## 3. DTO
- `dto/request/<domain>/XxxRequest.java` — Lombok (`@Getter @Setter` hoặc `@Data` cho DTO), Bean Validation, message tiếng Việt.
- `dto/response/<domain>/XxxResponse.java` — `@Builder`, chỉ field client cần.
- Mapping entity → DTO đặt trong mapper của domain (`mapper/ClassroomMapper` …) hoặc private method trong service nếu chỉ dùng một chỗ.

## 4. ErrorCode
- Thêm hằng vào `exception/ErrorCode.java` đúng nhóm số (1xxx auth, 2xxx user/permission, 4xxx request, 9xxx classroom… — xem nhóm lân cận), **không trùng code**: `grep -n "(<code>," src/main/java/**/exception/ErrorCode.java`.
- Message tiếng Việt, thân thiện, HttpStatus đúng ngữ nghĩa (404 not found, 409 conflict trạng thái, 422/400 validation, 403 quyền).

## 5. Service
- `@Service @RequiredArgsConstructor`, `@Transactional` (đọc: `readOnly = true`).
- Bước đầu tiên: kiểm tra quyền sở hữu (`courseAccessService.requireXxx(actorId, course)`).
- Lỗi → `throw ErrorCode.XXX.toException()`.
- Ngưỡng/giới hạn → `*Properties` (vd `ClassroomProperties`), không magic number.
- Side effect bên ngoài (notification, email, AI) → publish event / outbox, không gọi trong transaction.

## 6. Controller
```java
@Operation(summary = "Mô tả tiếng Việt")
@PostMapping("/{courseId}/things")
@PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
public ResponseEntity<ApiResponse<ThingResponse>> create(
        @PathVariable Long courseId,
        @Valid @RequestBody CreateThingRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.success(thingService.create(currentUserId(), courseId, request), "Đã tạo ..."));
}
```

## 7. Test
- Contract test phân quyền (`@PreAuthorize` đúng role) — mẫu: `TeacherCourseAuthorizationContractTest`.
- Unit test service: happy path, sai quyền, not found, mỗi nhánh trạng thái, boundary.
- Chạy: `./mvnw test -Dtest=<NewTests>` và `./mvnw -q compile`.

## 8. Phía client
- Endpoint cho `STUDENT` hoặc thay đổi response mobile dùng → skill `mobile-api-changelog`.
- Endpoint cho web admin/teacher → nhắc người dùng cập nhật `../english-app-frontend` (`src/types.ts`, `src/services/*`) — skill `sync-backend-api` bên frontend.

## Checklist trước khi báo xong
- [ ] `@PreAuthorize` + ownership check ở service
- [ ] `@Valid` + validation DTO
- [ ] Không trả entity, không lộ field nhạy cảm
- [ ] Không N+1, list có phân trang
- [ ] ErrorCode mới không trùng
- [ ] Migration (nếu có) + entity khớp
- [ ] Test đã chạy pass (hoặc nói rõ chưa chạy được)
- [ ] Changelog mobile (nếu ảnh hưởng mobile)
