# Thay đổi API cho Mobile — Gia sư AI (chatbox) (25/11/2026)

> Bổ sung 26/11/2026: `mobile_changes_2026-11-26_ai_tutor_v2.md` (`/tutor/config`, `/tutor/messages/{id}`, sự kiện kết thúc mang đủ trạng thái, lỗi giới hạn có `data`).

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Mọi response bọc trong `ApiResponse<T>` (`success`, `message`, `data`, `timestamp`). Đặc tả: `docs/ai_tutor/ai_tutor_spec.md`; thiết kế: `docs/ai_tutor/ai_tutor_design.md` §5.

## Tóm tắt
| Loại | Phạm vi | Ghi chú |
|---|---|---|
| MỚI | `/tutor/**` | Chatbox gia sư AI cho mọi vai trò, mọi gói, không giới hạn số câu (mục 1) |
| MỚI | Sự kiện realtime `tutor.*` | Câu trả lời đến dần qua kết nối WebSocket đang dùng cho chat (mục 2) |
| THAY ĐỔI | `GET /courses/{courseId}/materials` (danh sách tài liệu khóa học) | Thêm field `aiStatus` (nullable), mục 3 |
| MỚI | Mã lỗi 9500–9513 | Mục 4 |

Không có field nào bị xóa, không có thay đổi phá vỡ. Khi server tắt gia sư AI (`tutor.enabled=false`), mọi endpoint `/tutor/**` trả **503, code 9512**: app nên ẩn hoặc làm mờ nút chatbox.

## 1. REST (`STUDENT`, `TEACHER`, `ADMIN`)

| Method | Đường dẫn | Mô tả |
|---|---|---|
| POST | `/tutor/conversations` | Tạo hội thoại. Body `{}` (hỏi tự do) hoặc `{ "materialId": 41 }` (hỏi về một tài liệu khóa học, phải có quyền xem khóa học). Trả 201 |
| GET | `/tutor/conversations?page=0&size=20` | Hội thoại của tôi, mới hoạt động nhất trước (`PageResponse`) |
| GET | `/tutor/conversations/{conversationId}` | Chi tiết, gồm `document` và `attachments` |
| GET | `/tutor/conversations/{conversationId}/messages?beforeId=&size=30` | Lịch sử, **cũ trước mới sau**. Tải thêm tin cũ: `beforeId` = id nhỏ nhất đang có |
| POST | `/tutor/conversations/{conversationId}/messages` | Gửi câu hỏi hoặc yêu cầu tóm tắt. **Trả 202** |
| POST | `/tutor/messages/{messageId}/cancel` | Dừng câu trả lời đang viết (`messageId` = id tin của AI) |
| DELETE | `/tutor/conversations/{conversationId}` | Xóa hội thoại cùng tin nhắn và file đính kèm |
| POST | `/tutor/conversations/{conversationId}/attachments` | Đính kèm file (multipart, field `file`). **Trả 202** |
| GET | `/tutor/documents/{documentId}` | Trạng thái một tài liệu (tài liệu khóa học hoặc file đính kèm) |

### 1.1 Gửi tin nhắn

**Request**
```json
{ "content": "Khi nào dùng present perfect?", "mode": "ASK", "clientMessageId": "c0f3b2a9-8d1e-4f7a" }
```
| Field | Kiểu | Bắt buộc | Ghi chú |
|---|---|---|---|
| `content` | string | Có với `ASK` | Tối đa 1.000 ký tự |
| `mode` | `ASK` \| `SUMMARY` | Không | Mặc định `ASK` |
| `documentId` | number | Với `SUMMARY` khi hội thoại không gắn tài liệu | Id file đính kèm (hoặc tài liệu khóa học) cần tóm tắt |
| `clientMessageId` | string | Có | 8–90 ký tự `[A-Za-z0-9_-]`, app tự sinh (UUID). Gửi lại cùng giá trị (mất mạng, bấm hai lần) trả lại đúng hai id cũ, không hỏi AI lần nữa |

**Response 202**
```json
{ "userMessageId": 986, "assistantMessageId": 987, "status": "STREAMING" }
```
Thêm ngay tin của người dùng và một bong bóng AI rỗng `987` vào màn hình; chữ đến qua sự kiện `tutor.*` của `987`.

### 1.2 Tin nhắn (`TutorMessageResponse`)
```json
{
  "id": 987,
  "conversationId": 55,
  "role": "ASSISTANT",
  "mode": "ASK",
  "documentId": null,
  "content": "Present perfect dùng cho việc bắt đầu trong quá khứ và còn liên quan đến hiện tại [1]...",
  "citations": [ { "n": 1, "sourceType": "GRAMMAR_POINT", "sourceId": 16, "title": "Present perfect – Thì hiện tại hoàn thành" } ],
  "actions": [ { "type": "OPEN_EXERCISE", "id": 345, "label": "Luyện 10 câu Present perfect" } ],
  "status": "COMPLETED",
  "createdAt": "2026-11-25T10:15:02"
}
```
- `role`: `USER` | `ASSISTANT`. `status`: `STREAMING` (đang viết; `content` là phần đã viết), `COMPLETED`, `CANCELLED` (đã dừng, giữ phần đã viết), `FAILED` (cho bấm "Thử lại": gửi lại câu hỏi với `clientMessageId` **mới**).
- `content` là Markdown đơn giản; `[n]` trong chữ ứng với `citations[].n`.
- `citations[]`: `sourceType` = `GRAMMAR_POINT` (mở điểm ngữ pháp `sourceId`), `EXERCISE_ITEM` (mở bài luyện `sourceId`), `VOCABULARY` (mở từ `sourceId`), `MATERIAL` (tài liệu khóa học `sourceId` của khóa `courseId`, trang `page`), `ATTACHMENT` (file đính kèm, `page`).
- `actions[]`: `OPEN_EXERCISE`, `OPEN_GRAMMAR`, `OPEN_VOCABULARY`, `OPEN_MATERIAL` (kèm `courseId`, có thể kèm `page`). Mọi id đã được server kiểm là có thật và người dùng mở được.

### 1.3 Hỏi và tóm tắt tài liệu khóa học
1. Ở danh sách tài liệu khóa học, hiện nút "Hỏi AI về tài liệu này" theo `aiStatus` (mục 3).
2. Bấm nút: `POST /tutor/conversations` với `materialId`. `data.document.status` cho biết đã sẵn sàng chưa.
3. Nút "Tóm tắt": gửi tin `{ "mode": "SUMMARY", "clientMessageId": "..." }` (không cần `content`). Bản tóm tắt được lưu; tóm tắt lại tài liệu không đổi trả ngay bản đã lưu.

### 1.4 File đính kèm
- PDF, DOCX, PPTX, TXT; tối đa 10 MB; tối đa 3 file mỗi hội thoại; chỉ người gửi dùng được; tự xóa sau 7 ngày.
- Response 202 là `TutorDocumentResponse` với `status = PENDING`; hiện "Đang đọc tài liệu…" tới khi nhận sự kiện `tutor.document` có `status = READY` (hoặc `NO_TEXT` / `FAILED`). Nếu server khởi động lại khi đang đọc, file thành `FAILED`: cho người dùng gửi lại.
- Tóm tắt file: `{ "mode": "SUMMARY", "documentId": <id file>, "clientMessageId": "..." }`. Hỏi bình thường thì AI tự tìm trong các file của hội thoại.

`TutorDocumentResponse`:
```json
{ "id": 70, "kind": "ATTACHMENT", "materialId": null, "courseId": null, "conversationId": 55, "title": "notes.pdf",
  "fileType": "PDF", "status": "READY", "pageCount": 12, "truncated": false, "hasSummary": false,
  "expiresAt": "2026-12-02T10:20:00" }
```
`truncated = true`: tài liệu quá 300 trang hoặc 400.000 ký tự, phần dư không được đọc (nên báo cho người dùng).

## 2. Sự kiện realtime `tutor.*`

Dùng kết nối WebSocket hiện có (`POST /realtime/ticket` rồi `ws(s)://<host>/api/v1/ws?ticket=...`), cùng định dạng `{ "type", "data", ... }` như chat.

| `type` | `data` |
|---|---|
| `tutor.delta` | `{ "messageId": 987, "seq": 3, "text": "phần chữ mới" }` |
| `tutor.citations` | `{ "messageId": 987, "items": [ ...như citations ] }` |
| `tutor.actions` | `{ "messageId": 987, "items": [ ...như actions ] }` |
| `tutor.done` | `{ "messageId": 987, "status": "COMPLETED", "content": "toàn văn cuối", "inputTokens": 1200, "outputTokens": 350 }` |
| `tutor.error` | `{ "messageId": 987, "code": 9504, "message": "Gia sư AI tạm thời không trả lời được, vui lòng thử lại" }` |
| `tutor.document` | `{ "documentId": 70, "status": "READY", "pageCount": 12, "truncated": false }` |

**Quan trọng: sự kiện có thể đến sai thứ tự.**
- Ghép `tutor.delta` theo `seq` (1, 2, 3…): chỉ nối khi đã có đủ các `seq` trước, giữ tạm các `seq` đến sớm.
- Nhận `tutor.done` (hoặc `tutor.error`) thì **thay toàn bộ nội dung bằng `data.content`** và bỏ mọi `tutor.delta` của tin đó đến sau.
- `tutor.citations` / `tutor.actions` có thể đến sau `tutor.done`: vẫn áp dụng.
- Mở lại hội thoại có tin `STREAMING`: hiện `content` từ REST, **không** nối delta vào; chờ `tutor.done`. Nếu đã rời màn hình hoặc mất mạng, câu trả lời vẫn được viết tiếp và lưu; tải lại lịch sử là thấy đủ.

## 3. `aiStatus` trong danh sách tài liệu khóa học

`TeachingMaterialResponse` thêm `aiStatus` (string, nullable):
| Giá trị | App hiển thị |
|---|---|
| `READY` | Nút "Hỏi AI về tài liệu này" |
| `PENDING`, `PROCESSING` | Nút mờ "Đang xử lý tài liệu" (thường xong sau khoảng 1 phút) |
| `NO_TEXT` | "Không đọc được chữ trong tài liệu này" (PDF scan) |
| `FAILED` | Ẩn nút (server tự thử lại mỗi giờ) |
| `UNSUPPORTED` | Ẩn nút (video, âm thanh, ảnh) |
| `null` | Gia sư AI đang tắt: ẩn nút |

## 4. Mã lỗi mới

| HTTP | code | Khi nào | Mobile nên làm gì |
|---|---|---|---|
| 404 | 9500 | Hội thoại không có / không phải của mình | Quay về danh sách |
| 400 | 9501 | Câu hỏi quá 1.000 ký tự | Chặn sẵn ở ô nhập |
| 409 | 9502 | Câu trước chưa trả lời xong | Báo "Đang trả lời câu trước"; cho bấm Dừng |
| 503 | 9503 | Server quá tải | Báo bận, thử lại sau vài giây |
| 502 | 9504 | AI lỗi hoặc quá thời gian (qua `tutor.error`) | Nút "Thử lại" |
| 404 | 9505 | Tài liệu không có hoặc không có quyền | Báo "Tài liệu không tồn tại" |
| 409 | 9506 | Tài liệu đang xử lý | Báo "Đang xử lý tài liệu, thử lại sau ít phút" |
| 422 | 9507 | Không đọc được chữ (PDF scan) hoặc đọc lỗi | Báo lỗi, không cho hỏi tài liệu này |
| 400 | 9508 | File không phải PDF/DOCX/PPTX/TXT | Chặn sẵn khi chọn file |
| 400 | 9509 | File quá 10 MB | Chặn sẵn khi chọn file |
| 409 | 9510 | Đã đủ 3 file trong hội thoại | Ẩn nút đính kèm |
| 404 | 9511 | Dừng một tin không có / không phải của mình | Bỏ qua |
| 503 | 9512 | Gia sư AI đang tắt | Ẩn chatbox |
| 429 | 9513 | Hết số câu trong ngày (theo gói của học viên; xem `mobile_changes_2026-11-26_ai_tutor_hardening.md`) | Báo quay lại ngày mai |

## Hành động cần làm phía mobile
- [ ] Màn danh sách hội thoại và màn chat gia sư AI (REST mục 1).
- [ ] Lắng nghe `tutor.*` trên kết nối realtime hiện có, ghép `delta` theo `seq`, chốt bằng `tutor.done` (mục 2).
- [ ] Hiển thị Markdown, trích dẫn `[n]` chạm được, nút hành động mở đúng màn hình.
- [ ] Nút Dừng, Thử lại; sinh `clientMessageId` mới cho mỗi câu hỏi mới.
- [ ] Nút "Hỏi AI về tài liệu này" theo `aiStatus`; chế độ tóm tắt.
- [ ] Đính kèm file và trạng thái `tutor.document`.
