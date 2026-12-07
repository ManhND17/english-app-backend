# Thay đổi API cho Mobile — Tiêu đề và mô tả mục Today Plan (07/12/2026)

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Mọi response bọc trong `ApiResponse<T>` (`success`, `message`, `data`, `timestamp`).

Mỗi mục của kế hoạch học hôm nay giờ có `title` nói rõ học gì và field mới `description` ghi chi tiết, để học viên
biết luyện âm nào, học từ nào trước khi bấm vào. Chỉ **thêm** field, không đổi field cũ.

## Tóm tắt
| Loại | Vị trí | Ghi chú |
|---|---|---|
| MỚI | `GET /recommendations/today` → `activities[].description` | String, có thể `null` (tối đa 500 ký tự) |
| THAY ĐỔI (giá trị) | `GET /recommendations/today` → `activities[].title` | Cụ thể hơn; `PRONUNCIATION` không còn `null` |

## `activities[]` (ví dụ)

```json
{
  "recommendationId": "9f2c…(64 ký tự)",
  "type": "PRONUNCIATION",
  "title": "Luyện phát âm /æ/",
  "description": "Nghe mẫu và luyện phát âm qua các từ cat, apple, bag.",
  "skill": "PRONUNCIATION",
  "estimatedMinutes": 3,
  "...": "các field khác không đổi"
}
```

## `title` và `description` theo `type`

| `type` | `title` | `description` |
|---|---|---|
| `PRONUNCIATION` | `Luyện phát âm /æ/` | `Nghe mẫu và luyện phát âm qua các từ cat, apple, bag.` (tối đa 3 từ ví dụ) |
| `VOCABULARY_REVIEW` | `Ôn 12 từ đến hạn` | `Gồm các từ: apple, banana, cherry, grape, lemon…` |
| `VOCABULARY_TOPIC` | `Từ mới theo khóa học: {tên khóa}` | `Gồm các từ: …` |
| `ROADMAP_MODULE`, học phần phát âm | `Nguyên âm đơn IPA: /æ/, /e/` (các âm còn phải học trong ngày) | `Nghe mẫu và luyện phát âm qua các từ cat, bed.` |
| `ROADMAP_MODULE`, học phần từ vựng | `Từ vựng: Gia đình (8 từ)` | `Gồm các từ: mother, father, …` |
| `ROADMAP_MODULE`, học phần luyện nói | `Giao tiếp thực tế: {chủ đề}` | `Kịch bản: Gọi món ở nhà hàng` |
| `ROADMAP_MODULE`, học phần đọc/nghe/ngữ pháp | `Đọc hiểu: {chủ đề}`, `Luyện nghe: …`, `Ngữ pháp: …` | `Bài: {tên bài}, …` |
| `SKILL_EXERCISE` | tên bài | `Đọc hiểu · Du lịch · A2` (kỹ năng · chủ đề hoặc điểm ngữ pháp · trình độ) |
| `SPEAKING` | tên kịch bản | bối cảnh kịch bản (tối đa 160 ký tự) |
| `ASSIGNMENT` | tên bài tập | `Khóa IELTS 5.0 · hạn 21:30 09/12` |

- Danh sách dài hơn 5 phần tử chỉ ghi 5 phần tử đầu, kèm `…`.
- `description = null` khi không có gì để ghi thêm (ví dụ âm chưa có từ ví dụ, kịch bản không có bối cảnh).
- Tiêu đề và mô tả chốt lúc mục được đưa vào kế hoạch. Trong ngày deploy, mục chưa bắt đầu (`TODO`) nhận chữ mới ở
  lần lập lại kế hoạch kế tiếp (tối đa 30 phút); mục đang làm hoặc đã xong giữ chữ cũ (`PRONUNCIATION` có thể vẫn
  `title = null`, `description = null`) đến hết ngày.
- Tiêu đề học phần lộ trình vẫn có thể bắt đầu bằng "Chặng N:" ở dữ liệu cũ; cách app đang xử lý tiền tố này vẫn dùng được.

## Hành động cần làm phía mobile
- [ ] Thêm `description` (nullable) vào model mục Today Plan.
- [ ] Hiển thị `description` dưới `title` khi khác `null` (thay hoặc cùng với dòng lý do gợi ý, tuỳ thiết kế).
- [ ] Có thể bỏ tiêu đề dự phòng cho `PRONUNCIATION`; giữ fallback khi `title = null` cho kế hoạch cũ.
