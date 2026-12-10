# Thay đổi API cho Mobile — Lộ trình theo ngày (05/12/2026)

> **Cập nhật 08/12:** các field ngày của response lộ trình (`currentDay`, `days[]`) không còn trả cho học viên, xem
> [changelog 08/12](mobile_changes_2026-12-08_roadmap_hide_days.md). Today Plan không đổi.

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Mọi response bọc trong `ApiResponse<T>` (`success`, `message`, `data`, `timestamp`).

Mỗi chặng của lộ trình giờ được chia sẵn thành **7 ngày học**; mỗi bài (từ, âm, kịch bản, bài đọc/nghe/ngữ pháp) thuộc
một ngày. Kế hoạch học hôm nay giao đúng bài của ngày đang học. Chỉ **thêm** field, không đổi tên hay xoá field nào:
app hiện tại vẫn chạy, nhưng cần cập nhật để hiển thị theo ngày. Chi tiết nghiệp vụ:
[roadmap_daily_schedule.md](../../adaptive_learning/roadmap_daily_schedule.md).

## Tóm tắt
| Loại | Vị trí | Ghi chú |
|---|---|---|
| MỚI | `GET /onboarding/roadmap/progress` → `currentDay` (gốc và từng `milestones[]`) | Ngày đang học (1–7) của chặng hiện tại |
| MỚI | `milestones[].days[]` | Tổng theo ngày của chặng |
| MỚI | `milestones[].modules[].days[]` (cả `GET /onboarding/roadmap`) | Bài của học phần theo ngày |
| THAY ĐỔI (hành vi) | `currentModuleKey` | Học phần đầu tiên còn bài của `currentDay` |
| THAY ĐỔI (ý nghĩa) | `GET /recommendations/today`, mục `ROADMAP_MODULE` | Mỗi học phần có bài trong ngày một mục; `completedUnits/totalUnits` là của **ngày**, không phải cả học phần |
| MỚI | `ROADMAP_MODULE`: `navigation.dayNumber`, `navigation.contentItemIds`, `reasonParams.day`, `target.week/day` | |
| THAY ĐỔI (hành vi) | Mục `SPEAKING` lý do `WEAK_SKILL`/`GOAL_FOCUS` | Kịch bản giao tiếp của chặng nay nằm trong lịch ngày (mục `ROADMAP_MODULE`, `moduleType = SPEAKING`); mục `SPEAKING` chỉ gợi ý kịch bản ngoài lộ trình ([06/12](mobile_changes_2026-12-06_roadmap_checkpoint.md)) |

## 1. Tiến độ lộ trình (`GET /onboarding/roadmap/progress`)

Request không đổi. Phần thêm vào `data` (rút gọn):

```json
{
  "currentWeek": 1,
  "currentDay": 3,
  "currentModuleKey": "VOCABULARY:12",
  "milestones": [
    {
      "weekNumber": 1,
      "title": "Gia đình",
      "currentDay": 3,
      "days": [
        { "dayNumber": 1, "totalCount": 8, "doneCount": 8, "isCompleted": true },
        { "dayNumber": 2, "totalCount": 8, "doneCount": 8, "isCompleted": true },
        { "dayNumber": 3, "totalCount": 9, "doneCount": 2, "isCompleted": false }
      ],
      "modules": [
        {
          "type": "VOCABULARY",
          "moduleKey": "VOCABULARY:12",
          "contentItemIds": [101, 102, 103, 104, 105, 106],
          "days": [
            { "dayNumber": 1, "contentItemIds": [101, 102], "doneCount": 2, "isCompleted": true },
            { "dayNumber": 3, "contentItemIds": [103, 104], "doneCount": 1, "isCompleted": false }
          ]
        },
        {
          "type": "IPA_PRONUNCIATION",
          "moduleKey": "IPA:IPA_VOWELS_BASIC",
          "days": [
            { "dayNumber": 3, "contentItemIds": [5, 6], "doneCount": 0, "isCompleted": false }
          ]
        }
      ]
    }
  ]
}
```

| Field | Kiểu | Ý nghĩa |
|---|---|---|
| `currentDay` (gốc) | int, nullable | Ngày đang học của chặng hiện tại. `null` khi lộ trình đã xong |
| `milestones[].currentDay` | int, có thể vắng | Chỉ có ở chặng đang học |
| `milestones[].days[]` | list, có thể vắng | `dayNumber`, `totalCount`, `doneCount`, `isCompleted`. Ngày không có bài thì không có phần tử (ví dụ chỉ có ngày 1, 2, 4) |
| `modules[].days[]` | list | `dayNumber`, `contentItemIds` (id từ / id âm / id kịch bản / id bài tập theo `type`), `doneCount`, `isCompleted` |

- Ngày là **ngày học**, không phải ngày lịch: chưa xong ngày 3 thì hôm sau vẫn là ngày 3.
- `GET /onboarding/roadmap` cũng trả `modules[].days[]` như trên.
- Phát âm: `contentItemIds` của ngày là `phonemeId`, dùng để hiện "Ngày 3: /iː/, /ɪ/".

## 2. Kế hoạch học hôm nay (`GET /recommendations/today`)

Request không đổi. Mỗi học phần còn bài trong ngày hiện tại là một mục `ROADMAP_MODULE`:

```json
{
  "recommendationId": "9f2c…(64 ký tự)",
  "type": "ROADMAP_MODULE",
  "title": "Từ vựng: Gia đình",
  "skill": "VOCABULARY",
  "estimatedMinutes": 1,
  "target": { "roadmapVersion": 1, "moduleKey": "VOCABULARY:12", "week": 1, "day": 3 },
  "navigation": {
    "route": "ROADMAP_MODULE", "moduleType": "VOCABULARY", "moduleKey": "VOCABULARY:12",
    "dayNumber": 3, "topicId": 12, "contentItemIds": [103, 104]
  },
  "reasonCode": "ROADMAP_NEXT",
  "reasonParams": { "week": 1, "day": 3 },
  "priority": null,
  "status": "IN_PROGRESS",
  "completedUnits": 1,
  "totalUnits": 2,
  "progressPercent": 50.00,
  "isCompleted": false,
  "completedAt": null
}
```

- `totalUnits` = số bài của học phần trong ngày; `completedUnits` = số đã làm, tính cả khi học ở màn Lộ trình.
- Bài của ngày luôn có trong kế hoạch, kể cả khi tổng `estimatedMinutes` vượt `budgetMinutes` (giống P0/P1).
- Xong ngày thì trong hôm đó không có bài của ngày sau; `isCompleted = true` khi các mục khác cũng xong.
- `navigation.exerciseId` vẫn có với Đọc/Nghe/Ngữ pháp.
- Kế hoạch tạo trước khi deploy giữ mục cũ (cả học phần, không có `day`) đến hết ngày.

**Lỗi:** không có mã lỗi mới.

## Hành động cần làm phía mobile
- [ ] Màn chặng: nhóm bài theo `milestones[].days[]` ("Ngày 1 … Ngày 7"), đánh dấu `currentDay`, hiển thị bài của từng ngày từ `modules[].days[]`.
- [ ] Phát âm: hiện tên âm của mỗi ngày từ `contentItemIds` (`phonemeId`).
- [ ] Mục Today Plan `ROADMAP_MODULE`: hiển thị "Chặng {week} · Ngày {day}" (`reasonParams`); khi bấm, mở đúng các bài trong `navigation.contentItemIds` thay vì cả chủ đề.
- [ ] Đọc `days`, `currentDay`, `dayNumber`, `day` dạng nullable để vẫn chạy với dữ liệu cũ.
