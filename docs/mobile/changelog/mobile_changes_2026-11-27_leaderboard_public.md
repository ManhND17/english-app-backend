# Thay đổi API cho Mobile — Bảng xếp hạng công khai (27/11/2026)

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Mọi response bọc trong `ApiResponse<T>` (`success`, `message`, `data`, `timestamp`).

## Tóm tắt
| Loại | Endpoint | Ghi chú |
|---|---|---|
| THAY ĐỔI | `GET /leaderboards/global` | `displayName` luôn là tên đầy đủ, `avatarUrl` là ảnh đại diện thật của mọi học viên (trước đây người khác bị rút gọn tên và `avatarUrl = null`) |
| THAY ĐỔI (28/11) | `GET /leagues/me` | `standings[].displayName` và `standings[].avatarUrl` cũng công khai như trên, cho mọi thành viên trong nhóm giải đấu |

Không đổi request, tên field hay kiểu dữ liệu; không breaking.

## 1. Bảng xếp hạng toàn hệ thống (`GET /leaderboards/global`)
Bảng xếp hạng là trang công khai để khích lệ người học: mọi người xem đều thấy tên và ảnh đại diện của nhau.

**Response** — ví dụ một phần tử của `top` / `around`:
```json
{ "rank": 1, "userId": 7, "displayName": "Nguyễn Văn An", "avatarUrl": "https://res.cloudinary.com/.../avatar.jpg", "score": 820, "currentViewer": false, "myStudent": false }
```
- `displayName`: tên đầy đủ của học viên, không còn dạng rút gọn `N. V. An`.
- `avatarUrl`: ảnh đại diện; `null` khi học viên chưa đặt ảnh.
- Học viên đã tắt hiển thị (`PATCH /users/me/leaderboard-settings` với `visible = false`) vẫn không xuất hiện như trước.

## Hành động cần làm phía mobile
- [ ] Hiện ảnh `avatarUrl` cho mọi dòng; chỉ dùng chữ cái đầu tên khi `avatarUrl` là `null`.
- [ ] Bỏ xử lý riêng cho tên rút gọn nếu có.
