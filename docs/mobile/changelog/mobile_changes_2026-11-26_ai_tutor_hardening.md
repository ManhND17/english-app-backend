# Thay đổi API cho Mobile — Gia sư AI: ổn định production (26/11/2026)

> Base path: `/api/v1`. Bản này nối tiếp `mobile_changes_2026-11-26_ai_tutor_v2.md`. Nguồn sự thật: `docs/ai_tutor/openapi-tutor.json`, `docs/ai_tutor/realtime-tutor.md`, `docs/mobile/plan_limits_guide.md`.

## Tóm tắt
| Loại | Phạm vi | Ghi chú |
|---|---|---|
| THAY ĐỔI | `TutorConversationResponse` | Thêm `documentRemoved` (boolean) (mục 1) |
| THAY ĐỔI | citation, action | Thêm `unit` đi kèm `page` (mục 2) |
| MỚI | Mã lỗi 9514 | Hỏi quá nhanh, 429, nhóm "chậm lại" (mục 3) |
| THAY ĐỔI | 9513 | Giới hạn câu hỏi theo gói; `data.currentPlan`, `data.upgradeTo` có giá trị với học viên (mục 3) |
| THAY ĐỔI | `GET /subscription-plans` | Thêm `tutorDailyLimit` (nullable) |
| HÀNH VI | `tutor.error` | Câu trả lời treo do server khởi động lại giờ cũng kết thúc bằng `tutor.error` (mục 4) |
| HÀNH VI | Nội dung cuối | `[n]` không có nguồn bị bỏ khỏi `content` của `tutor.done` |

Không có thay đổi phá vỡ: chỉ thêm field và một mã lỗi.

## 1. Tài liệu khóa học bị xóa

Hội thoại mở từ một tài liệu khóa học mà tài liệu đó sau này bị xóa:
- `GET /tutor/conversations`, `GET /tutor/conversations/{id}`: `documentRemoved = true`, `document = null`, `title` vẫn là tên tài liệu.
- Lịch sử vẫn xem được. Gửi câu hỏi mới trả **404, code 9505**, message "Tài liệu của cuộc trò chuyện này đã bị xóa".
- App: hiện dòng "Tài liệu đã bị xóa", khóa ô nhập, gợi ý tạo hội thoại mới.

Trước đây hội thoại như vậy lặng lẽ thành hỏi tự do.

## 2. `unit` của `page`

Citation và action `OPEN_MATERIAL` có `page` thì có thêm `unit`:

| `unit` | Loại file | App hiển thị |
|---|---|---|
| `PAGE` | PDF | "trang 4" |
| `SLIDE` | PPTX | "slide 4" |
| `SHEET` | XLSX | "sheet 4" |
| `SECTION` | DOCX, TXT (không có trang thật, server tự chia) | "đoạn 4" |

```json
{ "n": 2, "sourceType": "MATERIAL", "sourceId": 41, "courseId": 7, "title": "Unit 3.pptx", "page": 4, "unit": "SLIDE" }
```
Action `OPEN_MATERIAL` chỉ còn `page` khi vị trí đó nằm trong phần tài liệu AI đã đọc; nếu không, mở tài liệu từ đầu.

## 3. Giới hạn câu hỏi gia sư

- **Theo phút (mới, 9514, HTTP 429):** quá 10 câu/phút (cấu hình server). `data = { "retryAfterSeconds": 37 }`, header `Retry-After`. Xử lý như nhóm B trong `plan_limits_guide.md`: toast, khóa nút gửi tới khi hết thời gian.
- **Theo ngày (9513):** mỗi gói có `tutorDailyLimit` (admin đặt; `null` = không giới hạn). Hiện đang đặt: Basic 20, Premium 50, Pro Max 200 câu mỗi ngày, admin có thể đổi nên app không được ghi cứng các số này. Với học viên, `data` có `currentPlan` và `upgradeTo` (gói thấp nhất cho hỏi nhiều hơn) để hiện nút nâng cấp:
  ```json
  { "limitType": "TUTOR_DAILY", "currentPlan": "BASIC", "limit": 20, "used": 20,
    "resetAt": "2026-11-27T00:00:00", "upgradeTo": "PREMIUM" }
  ```
- `GET /tutor/config` → `dailyLimit` là giới hạn **của người đang gọi**. `GET /me/ai-usage` → feature `TUTOR_DAILY` có `used` là số câu đã hỏi hôm nay.
- Câu trả lời hỏng do AI lỗi (9504) được **hoàn lượt**.

## 4. Câu trả lời treo

Khi server khởi động lại giữa lúc đang trả lời, job chạy mỗi phút chuyển tin không được ghi thêm trong 5 phút sang `FAILED` **và gửi `tutor.error`** (code 9504, `content` là phần đã viết). App không còn phải chờ vô hạn; quy tắc đối chiếu bằng `GET /tutor/messages/{id}` không đổi.

## Hành động cần làm phía mobile
- [ ] Hiện "Tài liệu đã bị xóa" và khóa ô nhập khi `documentRemoved = true`.
- [ ] Hiển thị vị trí trích dẫn theo `unit` (trang/slide/sheet/đoạn).
- [ ] Thêm 9514 vào nhóm lỗi "chậm lại".
- [ ] Hiện nút nâng cấp cho 9513 khi `data.upgradeTo` khác `null`.
