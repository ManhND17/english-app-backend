# Giới hạn theo gói và lỗi "gửi quá nhanh": cách hiển thị (26/11/2026)

> Người đọc: dev Flutter. Áp dụng cho mọi chức năng (luyện nói, phát âm, kịch bản tự tạo, chat, khóa học, gia sư AI). Schema đầy đủ: `docs/ai_tutor/openapi-tutor.json` (`ErrorResponse`, `LimitDetails`, `RetryDetails`, `AiUsageResponse`).

## 1. Quy tắc chung

Mọi lỗi có cùng body:
```json
{ "timestamp": "2026-11-26T09:15:30", "status": 403, "error": "Forbidden", "code": 6001,
  "message": "Bạn đã hết lượt sử dụng AI hôm nay. Vui lòng nâng cấp gói Premium!",
  "path": "/api/v1/speaking-session/start", "data": { ... } }
```

1. **Phân nhánh theo `code`, không theo HTTP `status`.** Cùng là "hết lượt" nhưng status khác nhau theo chức năng (403, 409, 429) và được giữ nguyên để không làm vỡ app đang chạy.
2. Hiển thị `message` (tiếng Việt, đã viết cho người dùng).
3. `data` có hay không tùy mã; đọc như mục 2, 3. Field nào không áp dụng thì là `null`.

## 2. Nhóm A: hết lượt theo gói → hộp thoại

| code | HTTP | Khi nào | `data.limitType` |
|---|---|---|---|
| 6001 | 403 | Hết lượt AI trong ngày (gói Basic: 10 lượt/ngày, dùng chung cho luyện nói, gợi ý kịch bản, luyện phát âm) | `AI_DAILY` |
| 8117 | 403 | Đã tạo đủ số kịch bản của gói | `CUSTOM_SCENARIO` |
| 8116 | 403 | Hết lượt nói trong một phiên kịch bản tự tạo | `SESSION_TURNS` |
| 9451 | 403 | Nhắn tin cần học viên có gói Pro Max | `FEATURE_PLAN` |
| 9407 | 409 | Khóa học yêu cầu gói cao hơn | `COURSE_PLAN` |
| 9513 | 429 | Hết số câu hỏi gia sư AI trong ngày: theo gói của học viên (`tutorDailyLimit` của gói) hoặc giới hạn chung của server | `TUTOR_DAILY` |

`data` (`LimitDetails`):
```json
{ "limitType": "AI_DAILY", "currentPlan": "BASIC", "limit": 10, "used": 10,
  "resetAt": "2026-11-27T00:00:00", "upgradeTo": "PREMIUM" }
```

| Field | Ý nghĩa | Hiển thị |
|---|---|---|
| `limitType` | Loại giới hạn (bảng trên) | Chọn icon/tiêu đề |
| `currentPlan` | Gói hiện tại; `null` khi giới hạn không theo gói (`SESSION_TURNS`, `FEATURE_PLAN`, `TUTOR_DAILY` của giáo viên) | |
| `limit`, `used` | Số lượt; `null` với `FEATURE_PLAN`, `COURSE_PLAN` | "Đã dùng 10/10 lượt hôm nay" |
| `resetAt` | Lúc lượt được làm mới, giờ Việt Nam; `null` khi không tự làm mới | "Lượt mới lúc 00:00" |
| `upgradeTo` | Gói **thấp nhất** gỡ được giới hạn; `null` khi nâng gói không giúp được | Nút **"Nâng cấp lên {upgradeTo}"** mở màn mua gói; `null` thì chỉ có nút "Đã hiểu" |

Ví dụ `upgradeTo = null`: `SESSION_TURNS` (giới hạn cố định từ lúc bắt đầu phiên, nên kết thúc phiên để nhận đánh giá), `TUTOR_DAILY` khi giới hạn chung của server là thứ chặn, `9451` khi người gửi là giáo viên, gói cao nhất.

Ví dụ khác:
```json
{ "limitType": "CUSTOM_SCENARIO", "currentPlan": "BASIC", "limit": 3, "used": 3, "resetAt": null, "upgradeTo": "PREMIUM" }
{ "limitType": "COURSE_PLAN", "currentPlan": "BASIC", "limit": null, "used": null, "resetAt": null, "upgradeTo": "PRO_MAX" }
```

## 3. Nhóm B: gửi quá nhanh hoặc hệ thống bận → toast, tự thử lại

| code | HTTP | Khi nào |
|---|---|---|
| 4029 | 429 | Gửi quá nhiều yêu cầu trong một phút (luyện phát âm, TTS) |
| 9455 | 429 | Gửi tin nhắn chat quá nhanh |
| 9502 | 409 | Gia sư AI đang trả lời câu trước |
| 9503 | 503 | Gia sư AI quá tải |
| 9514 | 429 | Hỏi gia sư AI quá nhanh (mặc định quá 10 câu/phút) |

`data` (`RetryDetails`): `{ "retryAfterSeconds": 20 }`, cùng giá trị trong header `Retry-After`.

Hiển thị `message` dạng toast, khóa nút gửi trong `retryAfterSeconds` giây rồi mở lại. **Không** mời nâng cấp gói. Với 9502, nút Dừng câu đang trả lời vẫn dùng được.

## 4. Xem trước lượt còn lại: `GET /api/v1/me/ai-usage`

Gọi khi mở màn luyện nói, phát âm, kịch bản, gia sư để hiện "Còn 3 lượt hôm nay" và khóa nút trước, thay vì để người dùng bấm rồi mới báo lỗi. Các field cũ giữ nguyên; thêm `resetAt` và `features`.

```json
{
  "plan": "BASIC",
  "dailyLimit": 10, "usedToday": 7, "remainingToday": 3,
  "customScenarioCount": 1, "customScenarioLimit": 3, "customSessionTurnLimit": 10,
  "resetAt": "2026-11-27T00:00:00",
  "features": [
    { "feature": "AI_DAILY", "limit": 10, "used": 7, "remaining": 3, "resetAt": "2026-11-27T00:00:00" },
    { "feature": "CUSTOM_SCENARIO", "limit": 3, "used": 1, "remaining": 2, "resetAt": null },
    { "feature": "TUTOR_DAILY", "limit": null, "used": 0, "remaining": null, "resetAt": "2026-11-27T00:00:00" }
  ]
}
```
- `feature` dùng cùng giá trị với `data.limitType` của lỗi, nên một bảng ánh xạ dùng được cho cả hai.
- `limit = null` / `remaining = null`: không giới hạn (gói trả phí với `AI_DAILY`; gia sư khi gói không đặt giới hạn). `used` của `TUTOR_DAILY` luôn là số câu đã hỏi hôm nay, kể cả khi không giới hạn.
- `TUTOR_DAILY` chỉ có khi gia sư AI đang bật.
- Chat không phải giới hạn đếm được: dùng `plan` (`PRO_MAX` mới nhắn tin được).
- Lượt bị từ chối không bị đếm. Lượt hỏng do lỗi phía server (AI hoặc chuyển giọng nói lỗi, quá thời gian) được **hoàn lại**; lỗi do yêu cầu sai (4xx) thì không.
