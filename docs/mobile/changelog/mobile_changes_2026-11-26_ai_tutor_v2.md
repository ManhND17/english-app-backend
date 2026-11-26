# Thay đổi API cho Mobile — Gia sư AI v2 và lỗi giới hạn gói (26/11/2026)

> Bổ sung cùng ngày: `mobile_changes_2026-11-26_ai_tutor_hardening.md` (đợt 2: `documentRemoved`, `unit`, mã 9514, giới hạn gia sư theo gói).

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Mọi response bọc trong `ApiResponse<T>` (`success`, `message`, `data`, `timestamp`). Bản này chỉ ghi phần **thêm/đổi** so với `mobile_changes_2026-11-25_ai_tutor.md`.
>
> **Nguồn sự thật:** REST = `docs/ai_tutor/openapi-tutor.json` (sinh từ code, có test chặn lệch); realtime = `docs/ai_tutor/realtime-tutor.md`; lỗi giới hạn = `docs/mobile/plan_limits_guide.md`.

## Tóm tắt
| Loại | Phạm vi | Ghi chú |
|---|---|---|
| MỚI | `GET /tutor/config` | Giới hạn và trạng thái bật/tắt; vẫn trả 200 khi gia sư tắt (mục 1) |
| MỚI | `GET /tutor/messages/{messageId}` | Một tin nhắn, để đối chiếu khi mất sự kiện (mục 2) |
| THAY ĐỔI | `tutor.done` | Thêm `conversationId`, `citations`, `actions` (mục 3) |
| THAY ĐỔI | `tutor.error` | Thêm `conversationId`, `status: "FAILED"`, `content` (mục 3) |
| THAY ĐỔI | `tutor.delta`, `tutor.citations`, `tutor.actions`, `tutor.document` | Thêm `conversationId` |
| THAY ĐỔI | `TutorMessageResponse.citations`, `.actions` | Luôn là mảng (trước đây `null` với câu hỏi, tin lỗi) (mục 4) |
| THAY ĐỔI | Lỗi giới hạn 6001, 8116, 8117, 9407, 9451, 9513 | Thêm `data` (`LimitDetails`) (mục 5) |
| THAY ĐỔI | Lỗi 4029, 9455, 9502, 9503 | Thêm `data.retryAfterSeconds` và header `Retry-After` (mục 5) |
| THAY ĐỔI | `GET /me/ai-usage` | Thêm `resetAt`, `features[]` (mục 5) |
| SỬA TÀI LIỆU | Swagger | 201/202 hiện đúng; `citations`/`actions` có schema; enum `aiStatus`; `content` tối đa 1.000 |

**Không có thay đổi phá vỡ:** chỉ thêm field. Thay đổi duy nhất về giá trị là `citations`/`actions` từ `null` thành `[]`; app đã xử lý `null` thì cũng xử lý được mảng rỗng.

Những điều **đã đúng từ 25/11**, chỉ ghi rõ lại: tạo hội thoại trả **201**, gửi tin và đính kèm trả **202** (Swagger cũ ghi 200 do thiếu annotation); `clientMessageId` 8–90 ký tự `[A-Za-z0-9_-]`; `content` tối đa **1.000** ký tự (quá thì 400, code 9501); dừng câu trả lời kết thúc bằng `tutor.done` với `status: "CANCELLED"`.

## 1. `GET /tutor/config`

Gọi khi mở màn gia sư (và khi app khởi động nếu cần ẩn lối vào). Không lưu cứng giới hạn trong app.

```json
{
  "enabled": true,
  "maxMessageChars": 1000,
  "dailyLimit": 20,
  "attachment": { "fileTypes": ["PDF", "DOCX", "PPTX", "TXT"], "maxBytes": 10485760, "maxPerConversation": 3, "retentionDays": 7 }
}
```
| Field | Ghi chú |
|---|---|
| `enabled` | `false`: mọi API gia sư khác trả 503 code 9512; ẩn hoặc làm mờ lối vào. Endpoint này vẫn trả 200 |
| `maxMessageChars` | Chặn ở ô nhập; quá giới hạn server trả 9501 |
| `dailyLimit` | Số câu mỗi ngày của **người đang gọi** (theo gói của học viên); `null` = không giới hạn |
| `attachment` | Lọc file khi chọn: loại, dung lượng (byte), số file mỗi hội thoại, số ngày giữ |

## 2. `GET /tutor/messages/{messageId}`

Trả một `TutorMessageResponse` (cùng dạng với lịch sử). Lỗi 404 code 9511 nếu không có hoặc không phải của mình.

Khi nào gọi (chi tiết ở `realtime-tutor.md` §2):
- Tin của AI còn `STREAMING` mà quá 5 giây không có sự kiện nào của nó.
- Vừa kết nối lại WebSocket.

Trạng thái khác `STREAMING` thì chốt tin theo response này.

## 3. Sự kiện realtime

```json
// tutor.done
{ "messageId": 987, "conversationId": 55, "status": "COMPLETED", "content": "…toàn văn [1].",
  "citations": [ { "n": 1, "sourceType": "GRAMMAR_POINT", "sourceId": 16, "title": "Present perfect" } ],
  "actions": [ { "type": "OPEN_EXERCISE", "id": 345, "label": "Luyện 10 câu Present perfect" } ],
  "inputTokens": 1200, "outputTokens": 350 }

// tutor.error
{ "messageId": 987, "conversationId": 55, "status": "FAILED", "code": 9504,
  "message": "Gia sư AI tạm thời không trả lời được, vui lòng thử lại", "content": "phần đã viết (có thể rỗng)" }
```
- `tutor.done` giờ mang **trạng thái cuối đầy đủ**: khi nhận, thay nội dung, trích dẫn và gợi ý bằng dữ liệu trong sự kiện. Không cần chờ `tutor.citations`/`tutor.actions` (vẫn được gửi cho app cũ).
- Mỗi câu trả lời kết thúc bằng đúng một `tutor.done` hoặc `tutor.error`.
- Quy tắc ghép `seq` không đổi.

## 4. `TutorMessageResponse`

`citations`, `actions` **luôn là mảng**. Item:

| Citation | Ghi chú |
|---|---|
| `n` | Số trong `[n]` |
| `sourceType` | `GRAMMAR_POINT`, `EXERCISE_ITEM`, `VOCABULARY`, `MATERIAL`, `ATTACHMENT` |
| `sourceId` | Id để **mở màn hình**: điểm ngữ pháp, bài luyện, từ vựng; `materialId` với `MATERIAL`; `documentId` của file với `ATTACHMENT` |
| `courseId`, `page` | Chỉ có khi áp dụng; vắng mặt thay vì `null` |

| Action | Ghi chú |
|---|---|
| `type` | `OPEN_EXERCISE`, `OPEN_GRAMMAR`, `OPEN_VOCABULARY`, `OPEN_MATERIAL` |
| `id`, `label` | Id màn hình cần mở, nhãn nút |
| `courseId`, `page` | Chỉ với `OPEN_MATERIAL` |

Lịch sử: cũ trước mới sau, `size` tối đa 50, tải thêm bằng `beforeId` = id nhỏ nhất đang có. Danh sách hội thoại có `attachments = null` (xem ở chi tiết).

## 5. Lỗi giới hạn gói (mọi chức năng)

Xem đầy đủ ở `docs/mobile/plan_limits_guide.md`. Tóm tắt:

- **Phân nhánh theo `code`**, không theo HTTP status.
- Nhóm A, hết lượt theo gói (`6001`, `8116`, `8117`, `9407`, `9451`, `9513`): hộp thoại với `message`, dòng "Lượt mới lúc …" khi có `data.resetAt`, nút "Nâng cấp lên {data.upgradeTo}" khi `upgradeTo` khác `null`.
  ```json
  "data": { "limitType": "AI_DAILY", "currentPlan": "BASIC", "limit": 10, "used": 10,
            "resetAt": "2026-11-27T00:00:00", "upgradeTo": "PREMIUM" }
  ```
- Nhóm B, gửi quá nhanh hoặc bận (`4029`, `9455`, `9502`, `9503`): toast, khóa nút gửi trong `data.retryAfterSeconds` giây (cũng có ở header `Retry-After`), không mời nâng cấp.
- `GET /me/ai-usage` thêm `resetAt` và `features[]` (`feature`, `limit`, `used`, `remaining`, `resetAt`); `feature` dùng cùng giá trị với `limitType`.

## Enum mới
- `LimitType`: `AI_DAILY`, `TUTOR_DAILY`, `CUSTOM_SCENARIO`, `SESSION_TURNS`, `FEATURE_PLAN`, `COURSE_PLAN`.
- `TutorActionType` (đặt tên cho giá trị đã có): `OPEN_EXERCISE`, `OPEN_GRAMMAR`, `OPEN_VOCABULARY`, `OPEN_MATERIAL`.

## Hành động cần làm phía mobile
- [ ] Gọi `GET /tutor/config` khi mở màn gia sư; dùng `maxMessageChars`, `attachment` thay cho số cứng; `enabled = false` thì ẩn lối vào.
- [ ] Khi nhận `tutor.done`/`tutor.error`, chốt tin bằng toàn bộ dữ liệu trong sự kiện (gồm `citations`, `actions`, `content` của lỗi).
- [ ] Đối chiếu bằng `GET /tutor/messages/{id}` khi tin `STREAMING` quá 5 giây không có sự kiện, hoặc khi kết nối lại WebSocket.
- [ ] Lọc sự kiện theo `conversationId`.
- [ ] Xử lý lỗi giới hạn theo hai nhóm (mục 5); đọc `data`.
- [ ] Hiện lượt còn lại từ `GET /me/ai-usage` → `features`.
