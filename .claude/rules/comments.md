# Quy tắc comment

**Mặc định không viết comment.** Tên rõ ràng và chữ ký method là tài liệu. Chỉ comment khi người đọc không thể tự suy ra điều đó từ code.

## Được viết (một dòng là mặc định, tối đa 3)
- **Vì sao**: ràng buộc nghiệp vụ, quyết định phân quyền, workaround bug thư viện/DB, lựa chọn trông lạ nhưng có chủ đích.
- **Bẫy**: thứ tự bắt buộc, giả định về transaction/lock/concurrency, đơn vị đo.
- Regex, SQL, công thức khó: nó khớp/tính cái gì.
- Javadoc chỉ cho API công khai khi chữ ký không nói hết hợp đồng (lỗi ném ra, null, đơn vị).

## Không viết
- Nói lại code: `// lấy user theo email`, `// trả về response`.
- Javadoc cho DTO, entity, getter/setter, constructor, method override, method có tên rõ; không `@param`/`@return` chỉ để lặp tên.
- Lịch sử thay đổi (`// added for…`, `// fix bug X`, `// đã sửa`), block ngăn cách, code bị comment ra, TODO không lý do.
- Comment chia "bước 1, bước 2" trong thân method: tách method có tên.

## Khi dùng AI agent
- Không bắt chước mật độ comment của code xung quanh: code cũ nhiều comment không có nghĩa code mới cũng vậy.
- Không thêm, sửa hay dịch comment ở dòng mình không thay đổi.
- Trước khi báo xong, đọc lại diff và xóa mọi comment mà bỏ đi người đọc không mất thông tin.

## Ví dụ
```java
// Xấu: nói lại code
// Find user by email
User user = userRepository.findByEmail(email).orElseThrow(...);

// Tốt: điều code không nói được
// Lock active admins in id order before the target row, so two admins editing each other cannot deadlock.
List<Long> lockedActiveAdmins = userRepository.lockActiveIdsByRole(Role.ADMIN);
```

Ngôn ngữ comment mới theo file đang sửa. Checkstyle (trong `mvn verify`) bắt TODO/FIXME; phần còn lại do người review (`java-code-review`).
