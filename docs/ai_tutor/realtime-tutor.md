# Sự kiện realtime `tutor.*` (hợp đồng, 26/11/2026)

> Swagger không mô tả WebSocket, nên đây là nguồn sự thật cho các sự kiện gia sư AI. REST xem `openapi-tutor.json` cùng thư mục. Test giữ đúng hợp đồng: `TutorEventsTest`.

Dùng kết nối WebSocket hiện có (`POST /api/v1/realtime/ticket` rồi `ws(s)://<host>/api/v1/ws?ticket=...`), cùng định dạng `{ "type", "data", ... }` như chat. Chỉ người hỏi nhận sự kiện về câu trả lời của mình.

## 1. Các sự kiện

Mọi sự kiện về một câu trả lời đều có `messageId` (id tin của AI, chính là `assistantMessageId` trả về khi gửi) và `conversationId`.

| `type` | Khi nào | `data` |
|---|---|---|
| `tutor.delta` | Mỗi đoạn chữ mới (gom khoảng 150 ms hoặc 200 ký tự) | `{ "messageId": 987, "conversationId": 55, "seq": 3, "text": "phần chữ mới" }` |
| `tutor.citations` | Ngay trước `tutor.done`, khi có trích dẫn | `{ "messageId": 987, "conversationId": 55, "items": [ ...citation ] }` |
| `tutor.actions` | Ngay trước `tutor.done`, khi có gợi ý | `{ "messageId": 987, "conversationId": 55, "items": [ ...action ] }` |
| `tutor.done` | **Kết thúc** với `COMPLETED` hoặc `CANCELLED` | xem 1.1 |
| `tutor.error` | **Kết thúc** với `FAILED` | xem 1.2 |
| `tutor.document` | File đính kèm đọc xong hoặc lỗi | `{ "documentId": 70, "conversationId": 55, "status": "READY", "pageCount": 12, "truncated": false }` |

Mỗi câu trả lời kết thúc bằng **đúng một** trong hai sự kiện `tutor.done` hoặc `tutor.error`. Sự kiện kết thúc chỉ được gửi sau khi trạng thái cuối đã lưu vào DB, nên gọi REST sau đó luôn thấy đúng trạng thái.

### 1.1 `tutor.done`
```json
{
  "messageId": 987,
  "conversationId": 55,
  "status": "COMPLETED",
  "content": "Present perfect dùng cho việc bắt đầu trong quá khứ và còn liên quan đến hiện tại [1].",
  "citations": [ { "n": 1, "sourceType": "GRAMMAR_POINT", "sourceId": 16, "title": "Present perfect" } ],
  "actions": [ { "type": "OPEN_EXERCISE", "id": 345, "label": "Luyện 10 câu Present perfect" } ],
  "inputTokens": 1200,
  "outputTokens": 350
}
```
- `status`: `COMPLETED` hoặc `CANCELLED` (người dùng bấm Dừng; `content` là phần đã viết).
- `citations`, `actions`: **luôn là mảng** (có thể rỗng), cùng dạng với `TutorCitationResponse`, `TutorActionResponse` trong Swagger. Đây là bản chốt; `tutor.citations` / `tutor.actions` vẫn được gửi để app cũ chạy được.
- `inputTokens`, `outputTokens`: có thể `null` (tóm tắt dùng lại bản đã lưu, hoặc đã dừng trước khi AI báo số token).

### 1.2 `tutor.error`
```json
{
  "messageId": 987,
  "conversationId": 55,
  "status": "FAILED",
  "code": 9504,
  "message": "Gia sư AI tạm thời không trả lời được, vui lòng thử lại",
  "content": "Present perfect dùng cho"
}
```
- `content`: phần đã viết trước khi lỗi, có thể là chuỗi rỗng. App có thể giữ phần này kèm nút "Thử lại".
- "Thử lại" = gửi lại câu hỏi với `clientMessageId` **mới**.

### 1.3 Citation và action
| Field | Ghi chú |
|---|---|
| citation `n` | Số trong `[n]` của `content` |
| citation `sourceType` | `GRAMMAR_POINT`, `EXERCISE_ITEM`, `VOCABULARY`, `MATERIAL`, `ATTACHMENT` |
| citation `sourceId` | Id dùng để **mở màn hình**: id điểm ngữ pháp, bài luyện, từ vựng; `materialId` với `MATERIAL`; `documentId` của file với `ATTACHMENT` |
| citation `courseId`, `page`, `unit` | Chỉ có khi áp dụng (`courseId` với `MATERIAL`; `page` và `unit` khi nguồn chia vị trí). Field vắng mặt thay vì `null` |
| `unit` | Đơn vị của `page`: `PAGE` (PDF, hiện "trang"), `SLIDE` (PPTX), `SHEET` (XLSX), `SECTION` (DOCX, TXT: server tự chia, hiện "đoạn") |
| action `type` | `OPEN_EXERCISE`, `OPEN_GRAMMAR`, `OPEN_VOCABULARY`, `OPEN_MATERIAL`; render theo enum, bỏ qua giá trị lạ |
| action `id` | Id màn hình cần mở theo `type` |
| action `courseId`, `page`, `unit` | Chỉ với `OPEN_MATERIAL`; `page` chỉ có khi vị trí nằm trong phần tài liệu AI đã đọc, nếu không thì mở từ đầu |

Mọi `[n]` trong `content` cuối đều có citation tương ứng; số không có nguồn đã bị bỏ khỏi `content` của `tutor.done` (có thể vẫn thấy thoáng qua trong `tutor.delta`).

## 2. Quy tắc phía client

**Sự kiện có thể đến sai thứ tự** (kênh realtime xử lý mỗi tin trên một thread riêng).

1. Ghép `tutor.delta` theo `seq` (1, 2, 3…): chỉ nối khi đã có đủ các `seq` trước, giữ tạm các `seq` đến sớm.
2. Nhận `tutor.done` hoặc `tutor.error`: **thay toàn bộ** nội dung, trích dẫn, gợi ý bằng dữ liệu trong sự kiện; chốt tin; bỏ mọi sự kiện của tin đó đến sau.
3. Mở lại hội thoại có tin `STREAMING`: hiện `content` từ REST, **không** nối delta vào (REST lưu mỗi ~2 giây nên không biết đã gồm tới `seq` nào); chờ sự kiện kết thúc.
4. Đối chiếu khi mất sự kiện: nếu tin vẫn `STREAMING` mà quá **5 giây** không có sự kiện nào của nó (hoặc vừa kết nối lại WebSocket), gọi `GET /api/v1/tutor/messages/{messageId}`. Trạng thái khác `STREAMING` thì chốt theo REST như bước 2. Câu trả lời bị cắt sau 60 giây (tóm tắt: 120 giây). Nếu server khởi động lại giữa chừng, job chạy **mỗi phút** chuyển tin không được ghi thêm trong 5 phút sang `FAILED` và gửi `tutor.error` (code 9504). Tin còn `STREAMING` quá 3 phút thì app có thể coi là lỗi và cho "Thử lại" sớm hơn.
5. Lọc sự kiện theo `conversationId` khi người dùng đang ở hội thoại khác (chỉ cập nhật badge/danh sách).

## 3. Thời gian và định dạng
- Thời gian trong REST: `yyyy-MM-dd'T'HH:mm:ss`, giờ Việt Nam, **không có offset**.
- `content` là Markdown đơn giản: đoạn văn, gạch đầu dòng, `**đậm**`, `*nghiêng*`; không bảng, không tiêu đề.
