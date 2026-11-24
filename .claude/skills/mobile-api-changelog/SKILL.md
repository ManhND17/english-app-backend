---
name: mobile-api-changelog
description: Viết tài liệu thay đổi API cho team mobile Flutter tại docs/mobile/changelog/mobile_changes_<yyyy-MM-dd>.md. Dùng sau khi thêm/sửa endpoint, DTO, enum, ErrorCode mà app mobile (role STUDENT hoặc endpoint dùng chung) sử dụng, hoặc khi người dùng yêu cầu "viết doc cho mobile", "changelog API".
---

# Changelog API cho mobile

Người đọc: dev Flutter — không đọc code backend, cần biết chính xác request/response để code theo.

## Bước
1. Xác định thay đổi: `git diff main...HEAD --stat` và `git diff` các file trong `controller/`, `dto/`, `entity/enums/`, `exception/ErrorCode.java`.
2. Chỉ ghi những gì ảnh hưởng mobile (endpoint `STUDENT`, endpoint dùng chung như `/auth`, `/users/me`, notification, subscription). Bỏ qua endpoint chỉ dành cho admin/teacher.
3. File: `docs/mobile/changelog/mobile_changes_<yyyy-MM-dd>.md` theo ngày hôm nay. Nếu đã tồn tại → bổ sung section, không ghi đè. Thay đổi lớn theo chủ đề có thể dùng hậu tố: `mobile_changes_<date>_<topic>.md`.
4. Nếu thay đổi làm đổi hành vi đã mô tả trong `docs/mobile/mobile_api.md` hoặc các guide `docs/*_mobile_guide.md`, cập nhật luôn file đó.

## Mẫu
````markdown
# Thay đổi API cho Mobile — <Chủ đề> (<dd/MM/yyyy>)

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Mọi response bọc trong `ApiResponse<T>` (`success`, `message`, `data`, `timestamp`).

## Tóm tắt
| Loại | Endpoint | Ghi chú |
|---|---|---|
| MỚI | `GET /student/...` | ... |
| THAY ĐỔI | `POST /...` | thêm field `xxx` (nullable) |
| BREAKING | ... | ... |

## 1. <Tên endpoint> (`METHOD /path`)
Mục đích, ai gọi, khi nào gọi.

**Request**
- Path/query params: tên, kiểu, bắt buộc?, mặc định.
- Body JSON ví dụ + ràng buộc (độ dài tối đa, enum hợp lệ).

**Response** — ví dụ JSON đầy đủ của `data`, giải thích field mới / field có thể `null`.

**Lỗi**
| HTTP | code | message | Khi nào | Mobile nên làm gì |
|---|---|---|---|---|

## Enum mới / giá trị enum mới
## Hành động cần làm phía mobile
- [ ] ...
````

## Quy tắc
- Ví dụ JSON phải khớp DTO thật (đọc class response, đúng tên field, kiểu, format ngày `yyyy-MM-dd` / `yyyy-MM-dd'T'HH:mm:ss`).
- Đánh dấu rõ **BREAKING** nếu có — và kèm kế hoạch tương thích (endpoint cũ giữ đến khi nào).
- Viết tiếng Việt; giữ nguyên tên field, endpoint, enum.
