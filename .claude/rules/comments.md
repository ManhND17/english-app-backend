# Quy tắc comment

Áp dụng cho mọi code mới hoặc code đang sửa. Code tự giải thích bằng tên rõ ràng; comment chỉ để nói điều code không nói được.

## Không viết comment khi
- Nó lặp lại điều code đã nói: `// lấy user theo email`, `// trả về response`, `// loop qua danh sách`.
- Javadoc cho getter/setter, field DTO/entity, constructor, hoặc method mà tên và chữ ký đã đủ rõ. Không thêm `@param`/`@return` chỉ để lặp tên.
- Nó mô tả thay đổi vừa làm hoặc lịch sử: `// added for phase 3`, `// fix bug X`, `// đã sửa`, `// new`. Việc đó thuộc commit message/PR.
- Block ngăn cách vô nghĩa: `// ===== Helpers =====`, `// ---- getters ----`.
- Code bị comment ra. Đã có Git, xóa luôn.
- `TODO`/`FIXME` không có lý do cụ thể và người chịu trách nhiệm.

## Chỉ viết comment khi
- Giải thích **vì sao**: ràng buộc nghiệp vụ, quyết định phân quyền ("admin cố ý bị loại"), workaround cho bug thư viện/DB, lựa chọn trông lạ nhưng có chủ đích.
- Cảnh báo bẫy: thứ tự bắt buộc, giả định về concurrency/transaction, hành vi khó thấy, đơn vị đo (giây hay mili-giây).
- Javadoc/JSDoc cho API công khai mà hợp đồng không rõ từ chữ ký (điều kiện lỗi, giá trị null, đơn vị).
- Biểu thức regex, SQL, công thức phức tạp: một dòng nói nó khớp/tính cái gì.

## Cách làm
- Muốn comment để giải thích đoạn code khó hiểu → đổi tên biến/method hoặc tách hàm trước, comment sau.
- Ngắn: tối đa 1–3 dòng. Cần nhiều hơn thì thường là thiết kế đang phức tạp, nên nói với người dùng thay vì viết đoạn văn trong code.
- Ngôn ngữ comment mới theo file đang sửa (Java hiện hữu trộn Việt/Anh; không dịch hay viết lại comment cũ).
- Không xóa hay sửa comment cũ ở đoạn code mà bạn không động tới; chỉ cập nhật comment khi chính thay đổi của bạn làm nó sai.
