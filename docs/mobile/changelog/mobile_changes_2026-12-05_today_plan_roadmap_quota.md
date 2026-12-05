# Thay đổi API cho Mobile — Phần lộ trình mỗi ngày trong Today Plan (05/12/2026)

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Mọi response bọc trong `ApiResponse<T>` (`success`, `message`, `data`, `timestamp`).

Mục lộ trình trong kế hoạch học hôm nay (`type = ROADMAP_MODULE`) giờ chỉ giao **phần của hôm nay** (ví dụ 10 từ) thay
vì cả học phần, và mỗi ngày có tối đa một mục lộ trình. Không có endpoint hay field nào bị đổi tên/xoá; app hiện tại vẫn
chạy đúng mà không cần sửa. Chi tiết nghiệp vụ: [today_plan_daily_roadmap_quota.md](../../adaptive_learning/today_plan_daily_roadmap_quota.md).

## Tóm tắt
| Loại | Vị trí | Ghi chú |
|---|---|---|
| THAY ĐỔI (ý nghĩa) | `GET /recommendations/today` → `activities[]` có `type = ROADMAP_MODULE` | `completedUnits` / `totalUnits` là tiến độ **hôm nay**, không còn là tiến độ cả học phần |
| THAY ĐỔI (hành vi) | Như trên | Làm xong phần hôm nay thì backend **không** thêm học phần kế tiếp vào kế hoạch trong ngày |
| MỚI | `reasonParams.dailyUnits` của `reasonCode = ROADMAP_NEXT` | Số từ/âm/kịch bản/bài giao hôm nay (int) |

## 1. Kế hoạch học hôm nay (`GET /recommendations/today`)

Request không đổi. Mục `ROADMAP_MODULE` trong `activities`:

```json
{
  "recommendationId": "9f2c…(64 ký tự)",
  "type": "ROADMAP_MODULE",
  "title": "Từ vựng: Gia đình",
  "skill": "VOCABULARY",
  "estimatedMinutes": 5,
  "target": { "roadmapVersion": 1, "moduleKey": "VOCABULARY:5" },
  "navigation": { "route": "ROADMAP_MODULE", "moduleType": "VOCABULARY", "moduleKey": "VOCABULARY:5", "topicId": 5 },
  "reasonCode": "ROADMAP_NEXT",
  "reasonParams": { "week": 1, "dailyUnits": 10 },
  "priority": null,
  "status": "IN_PROGRESS",
  "completedUnits": 4,
  "totalUnits": 10,
  "progressPercent": 40.00,
  "isCompleted": false,
  "completedAt": null
}
```

| Field | Trước | Bây giờ |
|---|---|---|
| `totalUnits` | Toàn bộ nội dung học phần (ví dụ 30 từ) | Phần hôm nay: `min(hạn mức, phần còn lại)`. Hạn mức: 10 từ · 4 âm · 1 kịch bản · 1 bài đọc/nghe/ngữ pháp |
| `completedUnits` | Số đã học của cả học phần, từ trước đến nay | Số đã học **kể từ lúc tạo mục hôm nay**, tối đa `totalUnits` |
| `estimatedMinutes` | Cố định 5–10 | Theo khối lượng hôm nay (0,5 phút/từ, 1,5 phút/âm, 8 nói, 10 đọc/nghe, 7 ngữ pháp) |
| `reasonParams` | `{ "week" }` | `{ "week", "dailyUnits" }` (`dailyUnits` = `totalUnits` lúc tạo mục) |

Hành vi:
- Học vượt phần hôm nay vẫn được tính cho lộ trình (`/onboarding/roadmap/progress`), nhưng mục Today Plan dừng ở `totalUnits/totalUnits`.
- Mục lộ trình đã `IN_PROGRESS`/`COMPLETED` thì trong ngày không có mục `ROADMAP_MODULE` thứ hai. Học thêm qua màn Lộ trình.
- `navigation` không đổi: vẫn mở trang học phần đầy đủ.
- Ngày triển khai: mục lộ trình đã bắt đầu trước khi deploy giữ cách tính cũ đến hết ngày.

**Lỗi:** không có mã lỗi mới.

## Hành động cần làm phía mobile
- [ ] Không bắt buộc. Thẻ nhiệm vụ đang hiển thị `completedUnits/totalUnits` sẽ tự hiện đúng tiến độ hôm nay.
- [ ] Tuỳ chọn: hiển thị "Hôm nay: {dailyUnits} từ" (hoặc âm/bài theo `navigation.moduleType`) từ `reasonParams.dailyUnits`; field có thể vắng ở mục tạo trước ngày 05/12/2026.
- [ ] Tuỳ chọn: khi mục lộ trình đã `COMPLETED`, gợi ý "Học thêm ở Lộ trình" thay vì để trống.
