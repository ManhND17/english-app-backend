# Thay đổi API cho Mobile — Gia sư AI: hỏi từ màn kết quả bài, chống lộ đáp án (26/11/2026)

> Base path: `/api/v1`. Nối tiếp `mobile_changes_2026-11-26_ai_tutor_hardening.md`. Schema đầy đủ: `docs/ai_tutor/openapi-tutor.json`.

## Tóm tắt
| Loại | Phạm vi | Ghi chú |
|---|---|---|
| MỚI | `POST /tutor/conversations/{conversationId}/messages` → field `context` | Hỏi AI về một câu ở màn kết quả bài luyện kỹ năng (mục 1) |
| MỚI | Mã lỗi 9515 | Không tìm thấy kết quả bài làm (mục 1) |
| HÀNH VI | Câu trả lời cho học viên | Không nêu đáp án bài luyện chưa nộp (mục 2) |
| HÀNH VI | Câu hỏi nối tiếp | "Ví dụ khác?", "còn cái đó thì sao" tìm nguồn theo câu hỏi trước (mục 3) |
| HÀNH VI | Dữ liệu học | AI thấy kết quả học mới ngay, không chờ 5 phút (mục 3) |

Không có thay đổi phá vỡ: `context` là field tùy chọn.

## 1. Hỏi AI từ màn kết quả bài luyện kỹ năng

Ở màn kết quả (`GET /skill-exercises/attempts/{attemptId}`), mỗi câu có thể có nút "Hỏi AI về câu này". Bấm nút thì:

1. Tạo hội thoại mới (`POST /tutor/conversations` với body `{}`) hoặc dùng hội thoại đang mở.
2. Gửi tin với `context`:

```json
{
  "content": "Vì sao câu này mình sai?",
  "clientMessageId": "5d1f2c3a-8b7e-4f10-9a2b-6c4d3e2f1a0b",
  "context": { "type": "EXERCISE_RESULT", "attemptId": 812, "itemId": 4410 }
}
```

| Field | Ghi chú |
|---|---|
| `context.type` | Hiện chỉ có `EXERCISE_RESULT` |
| `context.attemptId` | id lần làm bài **đã nộp** của chính học viên |
| `context.itemId` | id câu trong bài đó |

- App chỉ gửi id. Server tự đọc đề, lựa chọn, câu trả lời của học viên, đáp án và lời giải của đúng câu đó; không cần (và không nên) gửi nội dung câu hỏi trong `content`.
- `content` vẫn bắt buộc. App có thể điền sẵn một câu gợi ý ("Vì sao câu này mình sai?", "Giải thích câu này giúp mình") và cho người dùng sửa.
- AI trả lời: vì sao đáp án đúng là đúng, câu trả lời của học viên sai ở đâu, có thể kèm nút mở lại bài (`OPEN_EXERCISE` với id bài này).
- Response, sự kiện realtime: không đổi.

**Lỗi**
| HTTP | code | Khi nào | Mobile nên làm gì |
|---|---|---|---|
| 404 | 9515 | `attemptId` không phải của mình, chưa nộp, hoặc `itemId` không thuộc lần làm đó; hoặc người gọi không phải học viên | Báo "Không tìm thấy kết quả bài làm này"; vẫn cho hỏi không kèm `context` |
| 400 | 4000 | Thiếu `type`, `attemptId` hoặc `itemId` | Lỗi lập trình phía app |

## 2. Không lộ đáp án bài chưa nộp

Khi học viên hỏi, nguồn là câu trong bài luyện mà học viên **chưa nộp lần nào** thì server bỏ đáp án và lời giải trước khi gửi cho AI. AI chỉ gợi ý quy tắc, cách nghĩ, kể cả khi được hỏi thẳng "đáp án là gì". Bài đã nộp thì giải thích đầy đủ như trước. Giáo viên và quản trị viên không bị ảnh hưởng.

App không cần làm gì.

## 3. Thay đổi nhỏ về chất lượng
- Câu hỏi ngắn hoặc nối tiếp ("Ví dụ khác?", "Giải thích thêm", "Còn cái thứ hai thì sao") được tìm nguồn cùng câu hỏi ngay trước, nên trích dẫn đúng chủ đề hơn.
- Sau khi học viên học (nộp bài, ôn từ, luyện nói…), câu hỏi kế tiếp thấy ngay dữ liệu mới (lỗi sai, kỹ năng yếu, kế hoạch hôm nay).

## Hành động cần làm phía mobile
- [ ] Nút "Hỏi AI về câu này" ở màn kết quả bài luyện kỹ năng, gửi `context` như mục 1.
- [ ] Xử lý 9515.
