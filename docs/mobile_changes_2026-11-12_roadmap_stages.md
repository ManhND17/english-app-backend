# Thay đổi API cho Mobile — Lộ trình gọi là "chặng" (12/11/2026)

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`, response bọc trong `ApiResponse<T>`.

## Tóm tắt

| Loại | Nơi | Ghi chú |
|---|---|---|
| THAY ĐỔI NỘI DUNG | `milestones[].title` của lộ trình | chỉ còn tên chủ đề, bỏ tiền tố "Tuần N: " |
| THAY ĐỔI NỘI DUNG | `milestones[].description` | mô tả mức thành thạo, sinh theo các module thật của chặng |
| THAY ĐỔI NỘI DUNG | push "Hoàn thành chặng N" | trước là "Hoàn thành tuần N" |

Không có field nào bị đổi tên, xóa hay đổi kiểu. Không có thay đổi phá vỡ (breaking).

## Áp dụng cho endpoint nào

Mọi API trả lộ trình: `GET /onboarding/roadmap`, `GET /onboarding/roadmap/progress`, `GET /onboarding/roadmap/history`, `GET /onboarding/roadmap/history/{version}`, cùng kết quả placement/final test có kèm lộ trình.

## 1. `title` chỉ còn tên chủ đề

```json
{
  "weekNumber": 10,
  "title": "Âm nhạc & Nhạc cụ",
  "description": "Thành thạo từ vựng, nghe hiểu và giao tiếp trong chủ đề Âm nhạc & Nhạc cụ. Củng cố thêm ngữ pháp và phát âm.",
  "modules": []
}
```

- App tự ghép nhãn hiển thị: `"Chặng ${weekNumber}: ${title}"`.
- `weekNumber` giờ có nghĩa là **số thứ tự chặng**, không phải tuần lịch. Tên field **giữ nguyên** (`weekNumber`, `totalWeeks`, `currentWeek`, `prerequisiteWeek`, `ROADMAP_WEEK`...) để bản app đã phát hành không bị vỡ; chỉ nhãn hiển thị đổi thành "chặng".
- Chặng chỉ có bài phát âm (hiếm gặp) có `title` là `"Nền tảng phát âm"`, trước đây lấy tên một chủ đề không liên quan.
- Lộ trình đã tạo trước đây **đã được cập nhật** bằng migration (cả lộ trình hiện tại lẫn lịch sử). App nên vẫn bỏ tiền tố `^Tuần \d+\s*[:·–-]\s*` nếu gặp, để an toàn.

## 2. `description`

Câu mô tả mức thành thạo, ghép theo các module thật của chặng:

| Chặng có | Ví dụ description |
|---|---|
| từ vựng + nghe + đọc + nói + ngữ pháp + phát âm | "Thành thạo từ vựng, nghe hiểu, đọc hiểu và giao tiếp trong chủ đề X. Củng cố thêm ngữ pháp và phát âm." |
| chỉ từ vựng | "Thành thạo từ vựng trong chủ đề X." |
| chỉ ngữ pháp/phát âm | "Củng cố phát âm làm nền tảng cho các chặng tiếp theo." |

App chỉ hiển thị chuỗi này, không phân tích nội dung của nó.

## 3. Push khi xong một chặng

- Tiêu đề: "Hoàn thành chặng N"
- Nội dung: "Bạn đã xong chặng N của lộ trình. Chặng tiếp theo đã mở."

## Việc cần làm bên Flutter

- [ ] Hiển thị `Chặng {weekNumber}: {title}` thay cho `title` nguyên bản.
- [ ] Đổi mọi chữ "tuần" gắn với lộ trình (tiến độ "Tuần x/y", "tổng số tuần"...) thành "chặng"; dùng `currentWeek` và `totalWeeks` như cũ.
- [ ] Không suy ra ngày/tuần lịch từ `weekNumber`.

Bản app cũ chưa cập nhật vẫn chạy bình thường, chỉ hiện tên chủ đề không có số thứ tự.
