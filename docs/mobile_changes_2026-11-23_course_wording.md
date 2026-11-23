# Thay đổi API cho Mobile — Đổi cách gọi "lớp học" thành "khóa học" (23/11/2026)

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Mọi response bọc trong `ApiResponse<T>` (`success`, `message`, `data`, `timestamp`).

## Tóm tắt
| Loại | Phạm vi | Ghi chú |
|---|---|---|
| THAY ĐỔI NỘI DUNG | `message` của lỗi | Các message có chữ "lớp"/"lớp học" nay dùng "khóa học". **`code` và HTTP status giữ nguyên.** |
| THAY ĐỔI NỘI DUNG | `title`/`body` của thông báo (FCM và `GET /notifications`) | Thông báo liên quan khóa học dùng "khóa học" thay cho "lớp". `type`, `route`, `data` giữ nguyên. |
| THAY ĐỔI NỘI DUNG | `reason` của gợi ý Today Plan | "Từ mới theo lớp: …" → "Từ mới theo khóa học: …" |
| THAY ĐỔI NỘI DUNG | `description` của gói cước (màn chọn gói) | "lớp" → "khóa học" (migration V127). Sửa luôn chỗ sai: Basic không tham gia được khóa học nào, Premium chỉ tham gia khóa học loại Premium (không có khóa học loại Basic). |
| THAY ĐỔI NỘI DUNG | Email chào mừng | Mục "Lớp học" → "Khóa học" |

Không có endpoint, field, enum hay mã lỗi nào bị đổi. Không có thay đổi phá vỡ (breaking).

## 1. Message lỗi mới
| HTTP | code | message mới |
|---|---|---|
| 409 | 9013 | Gói hiện tại của học viên thấp hơn gói yêu cầu của khóa học |
| 409 | 9406 | Chức năng nhận xét chỉ áp dụng cho khóa học Pro Max hoặc kỳ học chưa kết thúc |
| 409 | 9407 | Gói tài khoản hiện tại không đủ điều kiện tham gia khóa học này |
| 409 | 9408 | Buổi học trực tuyến chỉ được áp dụng cho khóa học Pro Max |
| 409 | 9409 | Khóa học đã đủ sĩ số tối đa |
| 409 | 9411 | Bạn đã có một yêu cầu tham gia khóa học đang chờ xét duyệt |
| 409 | 9413 | Bạn đã có quá số yêu cầu tham gia khóa học đang chờ duyệt cho phép |
| 409 | 9414 | Bạn đã là học viên đang theo học của khóa học này |
| 404 | 9415 | Yêu cầu tham gia khóa học không tồn tại |
| 409 | 9416 | Yêu cầu tham gia khóa học không còn ở trạng thái chờ duyệt |

Lý do tự động hủy yêu cầu tham gia (nằm trong body thông báo và `decisionNote`) cũng đổi: "Khóa học đã đủ học viên", "Gói tài khoản hiện tại không còn đủ điều kiện tham gia khóa học này".

## 2. Thông báo gửi tới học viên (ví dụ)
| Trước | Sau |
|---|---|
| Bạn đã được thêm vào lớp | Bạn đã được thêm vào khóa học |
| Yêu cầu vào lớp đã được duyệt / chưa được duyệt | Yêu cầu vào khóa học đã được duyệt / chưa được duyệt |
| Tạm rời lớp {tên} | Tạm rời khóa học {tên} |
| Lớp {tên} có tài liệu mới: {tài liệu} | Khóa học {tên} có tài liệu mới: {tài liệu} |
| Buổi học '{tên}' lớp {khóa} sẽ bắt đầu lúc … Hãy chuẩn bị vào lớp nhé! | Buổi học '{tên}' của khóa học {khóa} sẽ bắt đầu lúc … Hãy chuẩn bị vào học nhé! |
| Buổi học '{tên}' lớp {khóa} đã được dời sang … | Buổi học '{tên}' của khóa học {khóa} đã được dời sang … |

Thông báo đã gửi trước ngày 23/11/2026 vẫn giữ nội dung cũ.

## Hành động cần làm phía mobile
- [ ] Nếu app so khớp chuỗi `message` hoặc `title` thông báo (không nên), chuyển sang dùng `code` / `type` / `route`.
- [ ] (Tùy chọn) Đổi chữ "lớp học" thành "khóa học" trong UI của app cho thống nhất với web quản trị.
