# Thay đổi API cho Mobile – 09/10/2026 21:30 → 10/10/2026

Tài liệu gồm:

- **Phần A:** 10 API mới cần tích hợp.
- **Phần B:** 6 API cũ có **response** thay đổi (thêm trường, mã lỗi mới, giá trị mới); mobile cần cập nhật model và xử lý.

Quy ước chung không đổi:

- Base path `/api/v1`, header `Authorization: Bearer <access-token>`.
- Thành công: `{ "success": true, "message": "...", "data": {...}, "timestamp": "..." }`
- Lỗi: `{ "timestamp", "status", "error", "code", "message", "path" }`. Xử lý theo `code`; `message` là tiếng Việt, hiện được trực tiếp.

| # | API | Loại | Dùng cho / thay đổi |
|---|---|---|---|
| 1 | `GET /learner/study-time` | 🆕 Mới | Phút học hôm nay / biểu đồ N ngày |
| 2 | `GET /onboarding/roadmap/history` | 🆕 Mới | Danh sách lộ trình cũ |
| 3 | `GET /onboarding/roadmap/history/{version}` | 🆕 Mới | Chi tiết một lộ trình cũ |
| 4 | `GET /me/speaking-scenarios` | 🆕 Mới | Danh sách kịch bản luyện nói tự tạo |
| 5 | `GET /me/speaking-scenarios/{id}` | 🆕 Mới | Chi tiết kịch bản |
| 6 | `POST /me/speaking-scenarios` | 🆕 Mới | Tạo kịch bản |
| 7 | `PUT /me/speaking-scenarios/{id}` | 🆕 Mới | Sửa kịch bản |
| 8 | `DELETE /me/speaking-scenarios/{id}` | 🆕 Mới | Xoá kịch bản |
| 9 | `POST /me/speaking-scenarios/suggest` | 🆕 Mới | AI gợi ý kịch bản |
| 10 | `GET /me/ai-usage` | 🆕 Mới | Lượt AI còn lại và giới hạn của gói |
| 11 | `POST /users/me/deletion-request`, `DELETE /users/me` | ✏️ Response | Thêm `identityReleased`, đổi `message` |
| 12 | `GET /subscription-plans`, `GET /subscription-plans/{id}` | ✏️ Response | Thêm `customScenarioLimit`, `customSessionTurnLimit`; `description` mới |
| 13 | `POST /speaking-session/start`, `GET /speaking-session/active` | ✏️ Response + lỗi | Thêm `studentTurnLimit`; lỗi `8101` với kịch bản của người khác |
| 14 | `GET /speaking-session/{id}/report`, `GET /speaking-session/recover`, SSE `/{id}/stream-response` | ✏️ Response | Thêm `studentTurnLimit` |
| 15 | `POST /speaking-session/{id}/audio-input`, `/text-input` | ✏️ Lỗi mới | `403` `8116` khi hết lượt nói |
| 16 | `POST /speaking-session/{id}/hints` | ✏️ Response | `phrases` có thể rỗng |

# Phần A – API mới

---

## 1. `GET /api/v1/learner/study-time`

**Input:** query `days` (int, không bắt buộc, 1–30, mặc định 7).

**Output** `data`:

```json
{
  "timezone": "Asia/Ho_Chi_Minh",
  "today": {
    "date": "2026-10-10",
    "measuredMinutes": 18,
    "estimatedMinutes": 6,
    "totalMinutes": 24,
    "activityCount": 5
  },
  "days": [
    {
      "date": "2026-10-04",
      "measuredMinutes": 0,
      "estimatedMinutes": 0,
      "totalMinutes": 0,
      "activityCount": 0
    },
    {
      "date": "2026-10-10",
      "measuredMinutes": 18,
      "estimatedMinutes": 6,
      "totalMinutes": 24,
      "activityCount": 5
    }
  ]
}
```

- `days` sắp cũ → mới, luôn đủ số ngày (ngày không học = 0), phần tử cuối là hôm nay.
- Hiển thị `totalMinutes`.

**Lỗi:** `400` `4001` khi `days` ngoài 1–30.

## 2. `GET /api/v1/onboarding/roadmap/history`

**Input:** không có.

**Output** `data`: mảng, mới → cũ; chưa có lộ trình thì `[]`.

```json
[
  {
    "version": 2,
    "cefrLevel": "B1",
    "generatedAt": "2026-10-09T09:00:00",
    "supersededAt": null,
    "current": true,
    "completedModules": 0,
    "totalModules": 12,
    "progressPercent": 0.00
  },
  {
    "version": 1,
    "cefrLevel": "A2",
    "generatedAt": "2026-10-01T10:20:00",
    "supersededAt": "2026-10-09T08:55:00",
    "current": false,
    "completedModules": 5,
    "totalModules": 12,
    "progressPercent": 41.67
  }
]
```

## 3. `GET /api/v1/onboarding/roadmap/history/{version}`

**Input:** path `version` (int, lấy từ API #2).

**Output** `data`:

```json
{
  "summary": {
    "version": 1,
    "cefrLevel": "A2",
    "generatedAt": "2026-10-01T10:20:00",
    "supersededAt": "2026-10-09T08:55:00",
    "current": false,
    "completedModules": 5,
    "totalModules": 12,
    "progressPercent": 41.67
  },
  "roadmap": {
    "...": "cùng dạng GET /onboarding/roadmap"
  },
  "modules": [
    {
      "weekNumber": 1,
      "moduleKey": "VOCABULARY:12",
      "moduleType": "VOCABULARY",
      "doneCount": 10,
      "totalCount": 10,
      "status": "COMPLETED"
    }
  ]
}
```

Lộ trình cũ chỉ để xem, không mở bài học từ đây.

**Lỗi:** `404` `5014` khi `version` không tồn tại.

---

## 4–8. Kịch bản luyện nói tự tạo – `/api/v1/me/speaking-scenarios`

Kịch bản riêng của người học: chỉ người tạo thấy và dùng được.

**Body** của tạo (#6) và sửa (#7):

| Trường | Kiểu | Bắt buộc | Giới hạn |
|---|---|---|---|
| `title` | string | Có | 3–100 ký tự, không trùng tên kịch bản khác của chính người học |
| `situation` | string | Có | 10–500 |
| `aiRole` | string | Có | 2–80 |
| `aiBehavior` | string | Không | ≤ 300 |
| `goals` | string[] | Có | 1–3 mục, mỗi mục ≤ 150 |
| `cefrLevel` | `A1`…`C2` | Không | Trống = trình độ trong hồ sơ người học (mặc định `A2`) |
| `hints` | string[] | Không | 0–5 câu, mỗi câu ≤ 120 |

**Object kịch bản trả về:** các trường trên, cộng thêm `id`, `createdAt`, `updatedAt`.

```json
{
  "id": 131,
  "title": "Ordering dinner at an Italian restaurant",
  "situation": "A busy Italian restaurant on a Friday evening. You have just sat down and want to order dinner.",
  "aiRole": "Marco, a waiter",
  "aiBehavior": "Friendly and patient. Recommends the daily special.",
  "goals": ["Order a main dish", "Ask about one ingredient", "Ask for the bill"],
  "cefrLevel": "A2",
  "hints": ["Could I have the ...?", "What is in the ...?", "Can I have the bill, please?"],
  "createdAt": "2026-10-10T12:30:00",
  "updatedAt": "2026-10-10T12:30:00"
}
```

| # | API | Input | Output `data` | Lỗi |
|---|---|---|---|---|
| 4 | `GET /me/speaking-scenarios` | query `page`, `size`, `sort` (mặc định `createdAt,desc`) | Trang: `currentPage`, `pageSize`, `totalPages`, `totalElements`, `content[]` | – |
| 5 | `GET /me/speaking-scenarios/{id}` | path `id` | Object kịch bản | `404` `8101` |
| 6 | `POST /me/speaking-scenarios` | Body | Object kịch bản, HTTP `201` | `400` validation · `400` `8102` trùng tên · `403` `8117` đủ số kịch bản của gói |
| 7 | `PUT /me/speaking-scenarios/{id}` | Body (gửi đủ trường) | Object kịch bản | `400` · `400` `8102` · `404` `8101` |
| 8 | `DELETE /me/speaking-scenarios/{id}` | path `id` | `null` | `404` `8101` |

- Luyện với kịch bản tự tạo: gọi `POST /speaking-session/start` như cũ, với `scenarioId` = `id` của kịch bản (request không đổi).
- Khi luyện kịch bản tự tạo:
  - response phiên có `studentTurnLimit` (số lượt nói tối đa);
  - gửi quá số lượt thì `audio-input`/`text-input` trả `403` `8116`;
  - kịch bản không có `hints` thì `POST /{id}/hints` trả `phrases: []`.

## 9. `POST /api/v1/me/speaking-scenarios/suggest`

AI hoàn thiện form người học đang nhập.

- **Trừ 1 lượt AI**, kể cả khi bị từ chối.
- **Không lưu gì.**
- Thời gian phản hồi 2–10 giây; đặt timeout phía app khoảng 60 giây.

**Input:** mọi trường của body #6 đều không bắt buộc, cộng thêm `description` (≤ 300 ký tự). Phải có `description` hoặc `situation`.

```json
{
  "description": "Tôi muốn luyện gọi món ở nhà hàng Ý",
  "situation": "ăn tối",
  "aiRole": "waiter",
  "goals": ["nói về đồ ăn"]
}
```

**Output** `data`:

```json
{
  "rejected": false,
  "rejectReason": null,
  "suggestion": {
    "title": "...",
    "situation": "...",
    "aiRole": "...",
    "aiBehavior": "...",
    "goals": ["..."],
    "cefrLevel": "A2",
    "hints": ["..."]
  },
  "changes": [
    {
      "field": "goals",
      "note": "Tách \"nói về đồ ăn\" thành 3 việc cụ thể để chấm được."
    }
  ]
}
```

- `rejected = true`: nội dung không phù hợp; `suggestion = null`, hiển thị `rejectReason`.
- "Áp dụng" = gửi nguyên `suggestion` lên #6; "Sửa" = đổ `suggestion` vào form.
- `changes[].field`: `title`, `situation`, `aiRole`, `aiBehavior`, `goals` hoặc `hints`.

**Lỗi:**

| HTTP | `code` | Khi nào |
|---|---|---|
| 400 | – | Thiếu cả `description` lẫn `situation` |
| 403 | 6001 | Hết lượt AI hôm nay |
| 502 | 8118 | AI trả sai dạng; cho thử lại |
| 503 | 8105 | Dịch vụ AI tạm lỗi |

## 10. `GET /api/v1/me/ai-usage`

**Input:** không có.

**Output** `data`:

```json
{
  "plan": "BASIC",
  "dailyLimit": 5,
  "usedToday": 2,
  "remainingToday": 3,
  "customScenarioCount": 1,
  "customScenarioLimit": 3,
  "customSessionTurnLimit": 10
}
```

`dailyLimit` và `remainingToday` là `null` với PREMIUM (không giới hạn).

---

# Phần B – API cũ có response thay đổi

## 11. `POST /api/v1/users/me/deletion-request` và `DELETE /api/v1/users/me`

**Request:** không đổi.

**Response:** `message` đổi thành `"Quyền truy cập đã được thu hồi; dữ liệu tài khoản đang được xóa"`. `POST /users/me/deletion-request` có thêm `data.identityReleased`:

```diff
 {
   "requestId": 123,
   "status": "PENDING",
+  "identityReleased": true,
   "requestedAt": "2026-10-09T21:00:00",
   "scheduledAt": "2026-10-09T21:00:00",
   "completedAt": null
 }
```

Mobile cần làm khi nhận `202` với `identityReleased = true`:
- xoá access/refresh token và cache người dùng, rồi về màn đăng nhập;
- email đó đăng ký lại được ngay;
- `status = PENDING` chỉ là việc xoá dữ liệu chạy nền, **không** gọi lại request.

`DELETE /users/me` là endpoint cũ, chỉ đổi `message`; app mới dùng `POST /users/me/deletion-request`. Chi tiết: [account_deletion_flutter_contract.md](account_deletion_flutter_contract.md).

## 12. `GET /api/v1/subscription-plans`, `GET /api/v1/subscription-plans/{id}`

**Request:** không đổi.

**Response:** mỗi gói thêm 2 trường; `description` của BASIC/PREMIUM được viết lại.

```diff
 {
   "id": 2,
   "name": "PREMIUM",
   "price": 99000.00,
   "durationDays": 30,
   "aiPromptLimit": null,
+  "customScenarioLimit": 20,
+  "customSessionTurnLimit": 20,
-  "description": "Gói cao cấp, không giới hạn dùng AI trong 1 tháng.",
+  "description": "Gói cao cấp trong 1 tháng: không giới hạn lượt dùng AI, tự tạo tối đa 20 kịch bản luyện nói, 20 lượt nói mỗi phiên.",
   "createdAt": "...",
   "updatedAt": "..."
 }
```

| Trường mới | Kiểu | Ý nghĩa | BASIC | PREMIUM |
|---|---|---|---|---|
| `customScenarioLimit` | int | Số kịch bản luyện nói được tự tạo | 3 | 20 |
| `customSessionTurnLimit` | int | Số lượt nói mỗi phiên luyện kịch bản tự tạo | 10 | 20 |

Mobile cần làm: thêm 2 trường vào model gói và hiển thị trên màn chọn/mua gói.

## 13. `POST /api/v1/speaking-session/start`, `GET /api/v1/speaking-session/active`

**Request:** không đổi. `scenarioId` nhận được thêm `id` kịch bản tự tạo của chính người học (lấy từ API #4).

**Response** (`SpeakingSessionResponse`; với `/active` là từng phần tử của mảng): thêm `studentTurnLimit`.

```diff
 {
   "id": 57,
   "status": "ONGOING",
   "scenarioId": 131,
   "greetingTurnId": 301,
   "hintUsedCount": 0,
+  "studentTurnLimit": 10,
   "turns": [ ... ]
 }
```

| Trường mới | Kiểu | Ý nghĩa |
|---|---|---|
| `studentTurnLimit` | int? | Số lượt nói tối đa của phiên. Kịch bản tự tạo: 10 (BASIC) hoặc 20 (PREMIUM). Kịch bản hệ thống: `null` = không giới hạn |

**Lỗi mới:** `404` `8101` khi `scenarioId` là kịch bản tự tạo của người khác hoặc đã bị xoá.

Mobile cần làm:
- Thêm `studentTurnLimit` vào model phiên.
- Hiển thị số lượt còn lại: `remaining = studentTurnLimit - (số turn có speaker == "STUDENT")`.
- Khi `remaining == 0`: khoá nút ghi âm/gửi, mời bấm kết thúc phiên (`POST /speaking-session/{id}/end`).

Phiên kịch bản tự tạo hoàn thành được `xpEarned = 10` (kịch bản hệ thống vẫn 20–30).

## 14. `GET /speaking-session/{id}/report`, `GET /speaking-session/recover`, SSE `GET /speaking-session/{id}/stream-response`

**Request:** không đổi.

**Response** (`SessionEvaluationResponse`, cũng là snapshot gửi qua SSE): thêm `studentTurnLimit`, cùng ý nghĩa như #13.

```diff
 {
   "sessionId": 57,
   "status": "ONGOING",
   "hintUsedCount": 0,
+  "studentTurnLimit": 10,
   "turns": [ ... ]
 }
```

Mobile cần làm: đọc trường này khi mở lại một phiên đang dở, để tính số lượt còn lại như #13.

## 15. `POST /speaking-session/{id}/audio-input`, `POST /speaking-session/{id}/text-input`

**Request / response thành công:** không đổi.

**Lỗi mới:**

| HTTP | `code` | Tên | Khi nào |
|---|---|---|---|
| 403 | 8116 | `SPEAKING_TURN_LIMIT_REACHED` | Đã dùng hết `studentTurnLimit` |

Mobile cần làm:
- Gặp lỗi này thì khoá gửi và mời người học kết thúc phiên.
- Lần gửi bị chặn này **vẫn bị trừ 1 lượt AI**, nên cần khoá nút trước theo #13.

## 16. `POST /speaking-session/{id}/hints`

**Request:** không đổi.

**Response:** `phrases` có thể là `[]` (kịch bản tự tạo không có câu gợi ý); khi đó `hintUsedCount` không tăng.

```json
{
  "success": true,
  "data": {
    "phrases": []
  }
}
```

Mobile cần làm: ẩn nút "Gợi ý" khi kịch bản không có `hints`; nếu vẫn nhận `[]` thì hiện "Kịch bản này không có gợi ý".

---

Chi tiết luồng màn hình: [module_3/custom_scenario_mobile_guide.md](module_3/custom_scenario_mobile_guide.md) (kịch bản tự tạo), [module_5/mobile_integration_guide.md](module_5/mobile_integration_guide.md) (study-time, lịch sử lộ trình).
