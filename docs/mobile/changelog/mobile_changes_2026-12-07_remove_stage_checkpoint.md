# Thay đổi API cho Mobile — Bỏ bài kiểm tra cuối chặng (07/12/2026)

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Mọi response bọc trong `ApiResponse<T>` (`success`, `message`, `data`, `timestamp`).

Bài kiểm tra cuối chặng thêm ở [changelog 06/12](mobile_changes_2026-12-06_roadmap_checkpoint.md) bị huỷ. Lộ trình chỉ
có **một** bài đánh giá: bài kiểm tra cuối khóa sau khi học xong mọi chặng (không đổi). App chưa dùng phần nào dưới đây,
nên **không cần sửa gì**; chỉ đừng làm các mục checkpoint trong changelog 06/12.

## Tóm tắt
| Loại | Vị trí | Ghi chú |
|---|---|---|
| BỎ | `POST /onboarding/roadmap/stages/{weekNumber}/checkpoint` | Endpoint không còn (404) |
| BỎ | `POST /onboarding/roadmap/checkpoints/{checkpointId}/submit` | Endpoint không còn (404) |
| BỎ | `GET /onboarding/roadmap/progress` → `pendingCheckpointWeek`, `milestones[].checkpoint` | Không còn trong response |
| BỎ GIÁ TRỊ ENUM | `unlockCondition.reasonCode = CHECKPOINT_REQUIRED` | Chỉ còn `PREVIOUS_WEEK_REQUIRED` |
| BỎ GIÁ TRỊ ENUM | `GET /recommendations/today`: `type = ROADMAP_CHECKPOINT` | Today Plan không giao mục kiểm tra |
| THAY ĐỔI (hành vi) | Mở chặng | Chặng sau mở ngay khi học xong mọi bài của chặng trước, như trước 06/12 |
| THAY ĐỔI (hành vi) | Thông báo nhắc bài của ngày | Không còn câu "Làm bài kiểm tra cuối chặng…" |
| BỎ | Mã lỗi `5026`–`5029` | Chỉ dùng cho bài kiểm tra cuối chặng |

Giữ nguyên mọi phần khác của changelog 05/12 và 06/12: lịch 7 ngày, `currentDay`, `days[]`, `remainingContentItemIds`,
`navigation.destination`, `reasonParams.stalledDay`, giới hạn theo số phút, thông báo nhắc bài.

## Luồng lộ trình

```
Chặng 1 (học xong) → Chặng 2 → … → Chặng cuối (học xong) → Bài kiểm tra cuối khóa
```

- Chặng chưa mở có `isAccessible = false`, `unlockCondition = {"reasonCode": "PREVIOUS_WEEK_REQUIRED", "prerequisiteWeek": N}`.
- Học xong chặng cuối: `GET /final-test/eligibility` trả `eligible = true`, kèm thông báo `FINAL_TEST`.

## Hành động cần làm phía mobile
- [ ] Không làm màn / thẻ / mục Today Plan cho bài kiểm tra cuối chặng (bỏ các việc checkpoint trong changelog 06/12).
- [ ] Nếu model đã thêm `pendingCheckpointWeek`, `checkpoint`, `ROADMAP_CHECKPOINT`, `CHECKPOINT_REQUIRED` thì có thể xoá.
