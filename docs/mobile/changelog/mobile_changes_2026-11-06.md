# Thay đổi API cho mobile · Lịch sử luyện nói kèm trạng thái chấm (06/11/2026)

> Quy ước chung (base path `/api/v1`, format response `ApiResponse<T>`, format lỗi `ErrorResponse`) như [mobile_api.md](../mobile_api.md).

## 1. Tóm tắt

| API | Thay đổi | Flutter cần làm |
|---|---|---|
| `GET /speaking-session/reports` | Trả thêm các phiên **đã kết thúc nhưng đang chấm** hoặc **chấm lỗi**, không chỉ phiên đã chấm xong. Mỗi phần tử có thêm trường `status` | Thêm `status` vào model; hiện nhãn trạng thái ở danh sách lịch sử; phiên chưa chấm thì điểm để trống |

## 2. Trường `status`

| `status` | Ý nghĩa | Điểm (`taskCompletionScore`, `fluencyScore`, `intonationScore`, `xpEarned`) | Gợi ý hiển thị |
|---|---|---|---|
| `COMPLETED` | Đã kết thúc và đã chấm | Có | "Đã chấm" |
| `EVALUATING` | Đã kết thúc, AI đang chấm (thường vài giây đến vài phút) | `null` | "Đang chấm"; mở chi tiết bằng `GET /speaking-session/{id}/report` để xem lại khi xong |
| `EVALUATION_FAILED` | Chấm lỗi | `null` | "Chấm lỗi" kèm nút **Chấm lại** → `POST /speaking-session/{id}/retry` |

Phiên đang diễn ra (`ONGOING`) và phiên kết thúc trước khi người học nói (`CANCELLED`) không có trong danh sách này. Thứ tự mặc định vẫn là `endedAt` mới nhất trước.

## 3. Ví dụ phần tử

```json
{
  "sessionId": 128,
  "status": "EVALUATING",
  "scenarioId": 3,
  "scenarioTitleVi": "Gọi món",
  "scenarioTitleEn": "Ordering food",
  "cefrLevel": "A2",
  "startedAt": "2026-11-06T09:10:00",
  "endedAt": "2026-11-06T09:16:30",
  "hintUsedCount": 1,
  "taskCompletionScore": null,
  "fluencyScore": null,
  "intonationScore": null,
  "xpEarned": null
}
```
