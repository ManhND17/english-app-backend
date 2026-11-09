# Thay đổi API cho Mobile — Giải đấu hằng tuần (09/11/2026)

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`, response bọc trong `ApiResponse<T>`.
> Tuần tính theo giờ Việt Nam, bắt đầu thứ Hai 00:00 và kết thúc Chủ nhật 23:59:59.

## 1. Cách hoạt động

- 5 hạng: `BRONZE` (Đồng), `SILVER` (Bạc), `GOLD` (Vàng), `SAPPHIRE` (Lam ngọc), `DIAMOND` (Kim cương). Học viên mới bắt đầu ở Đồng.
- Mỗi tuần, học viên có XP được xếp vào một nhóm khoảng 30 người cùng hạng và xếp theo XP kiếm được trong tuần. Vào nhóm ngay khi có XP đầu tiên trong tuần, không cần đăng ký.
- Cuối tuần (job 00:05 thứ Hai): tối đa 10 người đầu nhóm lên hạng (cần tối thiểu `minXpToPromote` XP), tối đa 5 người cuối xuống hạng, người không có XP nào bị xuống hạng. Nhóm nhỏ thì số người lên và xuống giảm theo (một phần ba và một phần sáu cỡ nhóm). Đồng không xuống, Kim cương không lên.
- Người đã tắt hiển thị trên bảng xếp hạng (`PATCH /users/me/leaderboard-settings`) không tham gia giải đấu.

## 2. `GET /leagues/me` (`ROLE_STUDENT`)

```json
{
  "hidden": false,
  "participating": true,
  "tier": "SILVER",
  "weekStart": "2026-11-09", "weekEnd": "2026-11-15",
  "resetsAt": "2026-11-16T00:00:00",
  "cohortSize": 30,
  "myRank": 8, "myXp": 310, "myZone": "PROMOTION",
  "promoteSlots": 10, "demoteSlots": 5, "minXpToPromote": 10,
  "standings": [
    { "rank": 1, "userId": 7, "displayName": "N. V. An", "avatarUrl": null, "xp": 820, "zone": "PROMOTION", "currentViewer": false }
  ],
  "lastResult": { "weekStart": "2026-11-02", "tier": "BRONZE", "rank": 3, "xp": 540, "outcome": "PROMOTED" }
}
```

- `zone` của mỗi dòng: `PROMOTION` (đang trong vùng lên hạng), `DEMOTION` (vùng xuống hạng), `SAFE`. Đây là dự đoán theo thứ hạng hiện tại và đổi khi tuần chưa kết thúc. Hiển thị vạch ngăn giữa các vùng như Duolingo.
- `participating = false`: chưa có XP trong tuần. Hiển thị "Kiếm XP để vào giải đấu" cùng `tier` hiện tại. Lần đầu có XP, gọi lại API sẽ được xếp nhóm.
- `hidden = true`: người dùng đã tắt hiển thị, hiển thị gợi ý bật lại.
- Tên người khác bị rút gọn và `avatarUrl = null` (cùng quy tắc với bảng xếp hạng toàn hệ thống). Tên mình đầy đủ.
- `lastResult.outcome`: `PROMOTED`, `DEMOTED` hoặc `STAY`. `null` nếu chưa có tuần nào được chốt.
- Thứ tự trong `standings`: nhiều XP hơn đứng trên; bằng XP thì ai đạt trước đứng trên.
- Khi tính năng chưa bật, API trả 404 với mã lỗi `9473`: app nên ẩn mục Giải đấu.

## 3. Thông báo kết quả tuần

Loại mới `LEAGUE_RESULT`, gửi sáng thứ Hai (qua kênh thông báo hiện có), `target.route = "LEAGUE"`: mở màn Giải đấu. Chỉ gửi cho người đã có XP tuần trước và chưa tắt thông báo xếp hạng (`notificationsEnabled`). Nội dung theo `locale` (`vi` hoặc `en`).
