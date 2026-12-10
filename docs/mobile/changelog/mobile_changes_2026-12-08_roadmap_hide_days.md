# Thay đổi API cho Mobile — Màn Lộ trình không còn chia theo ngày (08/12/2026)

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Mọi response bọc trong `ApiResponse<T>` (`success`, `message`, `data`, `timestamp`).

Lộ trình chỉ nói **mục tiêu chung của từng chặng**: các học phần và tiến độ của chúng. Việc chia chặng thành 7 ngày
giờ là cơ chế ngầm của Today Plan; response lộ trình gửi cho học viên không còn các field ngày. Chặng sau mở khi học
xong mọi học phần của chặng trước (không đổi). Trường hợp này **gỡ field** khỏi response, nhưng app hiện tại không phải
sửa gì để chạy: field ngày đều nullable và app tự hiện mọi học phần trong một danh sách khi không có ngày.

## Tóm tắt
| Loại | Endpoint | Ghi chú |
|---|---|---|
| BỎ FIELD | `GET /onboarding/roadmap/progress` | Không còn `currentDay`, `milestones[].currentDay`, `milestones[].days`, `milestones[].modules[].days` |
| BỎ FIELD | `GET /onboarding/roadmap` | Không còn `milestones[].modules[].days` (lịch ngày đã lưu trong lộ trình) |
| BỎ FIELD | `GET /student/history/roadmaps/{version}` | Như `/onboarding/roadmap/progress` |
| THAY ĐỔI (hành vi) | Thông báo nhắc bài của ngày | "Chặng 2 hôm nay: 2 từ mới, 1 âm. …" thay cho "Chặng 2 · Ngày 3: …" |
| KHÔNG ĐỔI | `GET /recommendations/today` | Vẫn có `navigation.dayNumber`, `remainingContentItemIds`, `destination`, `reasonParams.day`, `stalledDay` |

Các field bị bỏ **vắng mặt hẳn** trong JSON (không trả `null`).

## Response lộ trình sau thay đổi

```json
{
  "roadmapVersion": 1,
  "status": "IN_PROGRESS",
  "currentWeek": 2,
  "currentModuleKey": "VOCABULARY:5",
  "completedWeeks": 1,
  "totalWeeks": 7,
  "completedModules": 8,
  "totalModules": 40,
  "percentCompleted": 20.0,
  "milestones": [
    {
      "weekNumber": 2,
      "title": "Gia đình",
      "status": "IN_PROGRESS",
      "isCompleted": false,
      "isAccessible": true,
      "progressPercent": 25.0,
      "modules": [
        {
          "type": "VOCABULARY",
          "title": "Từ vựng: Gia đình",
          "moduleKey": "VOCABULARY:5",
          "itemCount": 20,
          "status": "IN_PROGRESS",
          "isCompleted": false,
          "isAccessible": true,
          "doneCount": 5,
          "totalCount": 20,
          "progressPercent": 25.0
        }
      ]
    },
    {
      "weekNumber": 3,
      "status": "LOCKED",
      "isAccessible": false,
      "unlockCondition": { "reasonCode": "PREVIOUS_WEEK_REQUIRED", "prerequisiteWeek": 2 }
    }
  ]
}
```

(Ví dụ rút gọn; các field khác của chặng và học phần không đổi.)

- Màn Lộ trình: hiện chặng → học phần với `doneCount/totalCount`, không nhóm theo ngày, không hiện "Ngày N".
- Học phần mở theo chặng, không khoá theo ngày: học viên mở và học bất kỳ học phần nào của chặng đã mở.
- "Hôm nay học gì" lấy từ Today Plan; `navigation.dayNumber` chỉ để mở đúng bài, không cần hiển thị.

## Hành động cần làm phía mobile
- [ ] Không bắt buộc: bỏ nhóm học phần theo ngày ở bảng chi tiết chặng và dòng "Ngày N" ở thẻ tóm tắt lộ trình.
- [ ] Khi tiện, xoá `currentDay`, `days` và model `RoadmapLearningDay` khỏi DTO lộ trình (mọi field đều nullable).
- [ ] Giữ nguyên phần Today Plan.
