# Thay đổi API cho Mobile – 09/10/2026 21:30 → 10/10/2026

Tài liệu chỉ liệt kê **API**: thêm mới, đổi input, đổi output, mã lỗi mới. Chi tiết luồng màn hình xem tài liệu gốc ở cuối mỗi mục.

Quy ước chung không đổi:

- Base path: `/api/v1`, header `Authorization: Bearer <access-token>`.
- Thành công: `{ "success": true, "message": "...", "data": {...}, "timestamp": "..." }`
- Lỗi: `{ "timestamp", "status", "error", "code", "message", "path" }`. Xử lý theo `code`; `message` là tiếng Việt, hiện được trực tiếp.
- Thời gian dạng `yyyy-MM-ddTHH:mm:ss`, giờ Việt Nam.

---

## 1. Tổng hợp

| # | API | Loại | Mobile cần làm |
|---|---|---|---|
| 1 | `GET /learner/study-time` | 🆕 Mới | Hiển thị phút học hôm nay / biểu đồ |
| 2 | `GET /onboarding/roadmap/history` | 🆕 Mới | Màn "Lộ trình cũ" |
| 3 | `GET /onboarding/roadmap/history/{version}` | 🆕 Mới | Chi tiết lộ trình cũ |
| 4 | `GET /me/speaking-scenarios` | 🆕 Mới | Danh sách "Kịch bản của tôi" |
| 5 | `GET /me/speaking-scenarios/{id}` | 🆕 Mới | Chi tiết kịch bản |
| 6 | `POST /me/speaking-scenarios` | 🆕 Mới | Tạo kịch bản |
| 7 | `PUT /me/speaking-scenarios/{id}` | 🆕 Mới | Sửa kịch bản |
| 8 | `DELETE /me/speaking-scenarios/{id}` | 🆕 Mới | Xoá kịch bản |
| 9 | `POST /me/speaking-scenarios/suggest` | 🆕 Mới | Nút "AI gợi ý" |
| 10 | `GET /me/ai-usage` | 🆕 Mới | Lượt AI còn lại, giới hạn gói |
| 11 | `POST /users/me/deletion-request` | ✏️ Output | Đọc `identityReleased`, xoá token, về màn đăng nhập |
| 12 | `DELETE /users/me` (cũ) | ✏️ Output | Chỉ đổi `message`; nên chuyển sang #11 |
| 13 | `GET /subscription-plans`, `GET /subscription-plans/{id}` | ✏️ Output | Hiển thị 2 giới hạn mới của gói |
| 14 | `GET /speaking-scenarios` | ✏️ Hành vi | Không cần sửa |
| 15 | `POST /speaking-session/start` | ✏️ Input + Output + lỗi | Đọc `studentTurnLimit` |
| 16 | `GET /speaking-session/active` | ✏️ Output | Đọc `studentTurnLimit` |
| 17 | `GET /speaking-session/{id}/report`, `GET /speaking-session/recover`, SSE `/{id}/stream-response` | ✏️ Output | Đọc `studentTurnLimit` |
| 18 | `POST /speaking-session/{id}/audio-input`, `/text-input` | ✏️ Lỗi mới | Xử lý `8116` |
| 19 | `POST /speaking-session/{id}/hints` | ✏️ Output | `phrases` có thể rỗng |
| 20 | `GET /speaking-session/reports` | ✏️ Output | Không cần sửa (xem ghi chú) |
| 21 | Today Plan, Profile, Roadmap progress | Không đổi JSON | Không cần sửa (xem mục 4) |

---

## 2. API mới

### 2.1 `GET /api/v1/learner/study-time` (STUDENT)

**Input**

| Tham số | Kiểu | Bắt buộc | Mô tả |
|---|---|---|---|
| `days` (query) | int | Không | 1–30, mặc định 7 |

**Output** `data`:

```json
{
  "timezone": "Asia/Ho_Chi_Minh",
  "today": { "date": "2026-10-10", "measuredMinutes": 18, "estimatedMinutes": 6, "totalMinutes": 24, "activityCount": 5 },
  "days": [
    { "date": "2026-10-04", "measuredMinutes": 0, "estimatedMinutes": 0, "totalMinutes": 0, "activityCount": 0 },
    { "date": "2026-10-10", "measuredMinutes": 18, "estimatedMinutes": 6, "totalMinutes": 24, "activityCount": 5 }
  ]
}
```

- `days` sắp cũ → mới, luôn đủ số ngày (ngày không học = 0), phần tử cuối là hôm nay.
- Hiển thị `totalMinutes`.

**Lỗi:** `400` `4001` khi `days` ngoài 1–30.

Chi tiết: [module_5/mobile_integration_guide.md](module_5/mobile_integration_guide.md) mục 6.

### 2.2 `GET /api/v1/onboarding/roadmap/history` (STUDENT)

**Input:** không có.

**Output** `data` là mảng, mới → cũ; chưa có roadmap thì `[]`:

```json
[
  { "version": 2, "cefrLevel": "B1", "generatedAt": "2026-10-09T09:00:00", "supersededAt": null, "current": true,
    "completedModules": 0, "totalModules": 12, "progressPercent": 0.00 },
  { "version": 1, "cefrLevel": "A2", "generatedAt": "2026-10-01T10:20:00", "supersededAt": "2026-10-09T08:55:00",
    "current": false, "completedModules": 5, "totalModules": 12, "progressPercent": 41.67 }
]
```

### 2.3 `GET /api/v1/onboarding/roadmap/history/{version}` (STUDENT)

**Input:** `version` (path, int) lấy từ #2.2.

**Output** `data`:

```json
{
  "summary": { "version": 1, "cefrLevel": "A2", "generatedAt": "2026-10-01T10:20:00",
               "supersededAt": "2026-10-09T08:55:00", "current": false,
               "completedModules": 5, "totalModules": 12, "progressPercent": 41.67 },
  "roadmap": { "...": "cùng dạng GET /onboarding/roadmap" },
  "modules": [
    { "weekNumber": 1, "moduleKey": "VOCABULARY:12", "moduleType": "VOCABULARY",
      "doneCount": 10, "totalCount": 10, "status": "COMPLETED" }
  ]
}
```

Lộ trình cũ chỉ để xem, không mở bài học từ đây.

**Lỗi:** `404` `5014` khi `version` không tồn tại.

Chi tiết: [module_5/mobile_integration_guide.md](module_5/mobile_integration_guide.md) mục 7.2.

### 2.4 Kịch bản luyện nói tự tạo – `/api/v1/me/speaking-scenarios`

Kịch bản riêng của người học, chỉ người tạo thấy và dùng được.

**Body chung** cho tạo (#6), sửa (#7); cũng là dạng `suggestion` mà #9 trả về:

| Trường | Kiểu | Bắt buộc | Giới hạn |
|---|---|---|---|
| `title` | string | Có | 3–100 ký tự, không trùng tên kịch bản khác của chính người học |
| `situation` | string | Có | 10–500 |
| `aiRole` | string | Có | 2–80 |
| `aiBehavior` | string | Không | ≤ 300 |
| `goals` | string[] | Có | 1–3 mục, mỗi mục ≤ 150 |
| `cefrLevel` | `A1`…`C2` | Không | Trống = trình độ trong hồ sơ người học (mặc định `A2`) |
| `hints` | string[] | Không | 0–5 câu, mỗi câu ≤ 120 |

**Object kịch bản trả về** (`CustomScenarioResponse`): các trường trên, cộng thêm `id` (int, dùng làm `scenarioId` khi bắt đầu phiên), `createdAt` và `updatedAt`.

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
| 4 | `GET /me/speaking-scenarios` | `page`, `size`, `sort` (mặc định `createdAt,desc`) | Trang: `currentPage`, `pageSize`, `totalPages`, `totalElements`, `content[]` | – |
| 5 | `GET /me/speaking-scenarios/{id}` | `id` (path) | Object kịch bản | `404` `8101` |
| 6 | `POST /me/speaking-scenarios` | Body chung | Object kịch bản, HTTP `201` | `400` validation; `400` `8102` trùng tên; `403` `8117` đủ số kịch bản của gói |
| 7 | `PUT /me/speaking-scenarios/{id}` | Body chung (gửi đủ trường) | Object kịch bản | `400`; `400` `8102`; `404` `8101` |
| 8 | `DELETE /me/speaking-scenarios/{id}` | `id` (path) | `null` | `404` `8101` |

- Tạo và sửa **không** trừ lượt AI.
- Xoá là xoá mềm: báo cáo các phiên cũ vẫn xem được.
- Phiên đã bắt đầu không bị ảnh hưởng khi kịch bản bị sửa.

### 2.5 `POST /api/v1/me/speaking-scenarios/suggest` (#9)

AI hoàn thiện form người học đang nhập.

- **Trừ 1 lượt AI**, kể cả khi bị từ chối.
- **Không lưu gì.**
- Thời gian phản hồi 2–10 giây; đặt timeout phía app khoảng 60 giây.

**Input:** mọi trường của body chung đều không bắt buộc, cộng thêm `description` (≤ 300 ký tự, tiếng Việt hoặc tiếng Anh). Phải có `description` hoặc `situation`.

```json
{ "description": "Tôi muốn luyện gọi món ở nhà hàng Ý", "situation": "ăn tối", "aiRole": "waiter", "goals": ["nói về đồ ăn"] }
```

**Output** `data`:

```json
{
  "rejected": false,
  "rejectReason": null,
  "suggestion": { "title": "...", "situation": "...", "aiRole": "...", "aiBehavior": "...",
                  "goals": ["..."], "cefrLevel": "A2", "hints": ["..."] },
  "changes": [ { "field": "goals", "note": "Tách \"nói về đồ ăn\" thành 3 việc cụ thể để chấm được." } ]
}
```

| Trường | Ghi chú |
|---|---|
| `rejected` | `true` khi nội dung không phù hợp; khi đó `suggestion = null`, hiển thị `rejectReason` |
| `suggestion` | Gửi nguyên lên #6 là hợp lệ ("Áp dụng"), hoặc đổ vào form để sửa |
| `changes[].field` | `title`, `situation`, `aiRole`, `aiBehavior`, `goals` hoặc `hints`; tối đa 5 mục |

**Lỗi:**

| HTTP | `code` | Khi nào |
|---|---|---|
| 400 | – | Thiếu cả `description` lẫn `situation` |
| 403 | 6001 | Hết lượt AI hôm nay |
| 502 | 8118 | AI trả sai dạng; cho thử lại |
| 503 | 8105 | Dịch vụ AI tạm lỗi |

### 2.6 `GET /api/v1/me/ai-usage` (#10)

**Input:** không có.

**Output** `data`:

```json
{ "plan": "BASIC", "dailyLimit": 5, "usedToday": 2, "remainingToday": 3,
  "customScenarioCount": 1, "customScenarioLimit": 3, "customSessionTurnLimit": 10 }
```

- `dailyLimit` và `remainingToday` là `null` với PREMIUM (không giới hạn).
- `usedToday` tính cả bắt đầu phiên nói, mỗi lượt nói, mỗi lần gợi ý.

Chi tiết #4–#10: [module_3/custom_scenario_mobile_guide.md](module_3/custom_scenario_mobile_guide.md).

---

## 3. API thay đổi

### 3.1 `POST /api/v1/users/me/deletion-request` (#11)

**Input:** không đổi (`confirmation`, `refreshToken`).

**Output:**
- `message` đổi thành `"Quyền truy cập đã được thu hồi; dữ liệu tài khoản đang được xóa"`.
- `data` có thêm `identityReleased` (boolean):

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

Nhận `202` với `identityReleased = true`:
- xoá access/refresh token và cache người dùng, rồi về màn đăng nhập;
- email đó đăng ký lại được ngay;
- `status = PENDING` chỉ là việc xoá dữ liệu chạy nền, **không** gọi lại request.

Chi tiết: [account_deletion_flutter_contract.md](account_deletion_flutter_contract.md).

### 3.2 `DELETE /api/v1/users/me?refreshToken=` (#12, endpoint cũ)

Chỉ đổi `message` như #11. Endpoint này giữ cho app bản cũ; app mới dùng #11.

### 3.3 `GET /api/v1/subscription-plans`, `GET /api/v1/subscription-plans/{id}` (#13)

**Input:** không đổi.

**Output:** mỗi gói thêm 2 trường; `description` của BASIC/PREMIUM được viết lại.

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

| Trường mới | Ý nghĩa | BASIC | PREMIUM |
|---|---|---|---|
| `customScenarioLimit` | Số kịch bản luyện nói được tự tạo | 3 | 20 |
| `customSessionTurnLimit` | Số lượt nói mỗi phiên luyện kịch bản tự tạo | 10 | 20 |

`aiPromptLimit = null` nghĩa là không giới hạn lượt AI/ngày (như cũ).

### 3.4 `GET /api/v1/speaking-scenarios` (#14)

**Input/Output:** không đổi. Danh sách **không bao giờ** chứa kịch bản người học tự tạo; kịch bản của mình lấy ở #4.

### 3.5 `POST /api/v1/speaking-session/start` (#15)

**Input:** không đổi dạng. `scenarioId` nhận được cả `id` kịch bản tự tạo của **chính** người học.

**Output** (`SpeakingSessionResponse`): thêm `studentTurnLimit`.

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

- `studentTurnLimit`: số lượt nói tối đa của phiên.
  - Kịch bản tự tạo: lấy theo gói (10 hoặc 20).
  - Kịch bản hệ thống: `null`, tức không giới hạn.
- `xpEarned` khi hoàn thành phiên kịch bản tự tạo cố định **10**; kịch bản hệ thống vẫn 20–30.

**Lỗi mới:** `404` `8101` khi `scenarioId` là kịch bản tự tạo của người khác hoặc đã bị xoá.

### 3.6 `GET /api/v1/speaking-session/active` (#16)

**Output:** mỗi phần tử (`SpeakingSessionResponse`) thêm `studentTurnLimit` như #15.

### 3.7 `GET /speaking-session/{id}/report`, `GET /speaking-session/recover`, SSE `GET /speaking-session/{id}/stream-response` (#17)

**Output** (`SessionEvaluationResponse`, cũng là snapshot trong SSE): thêm `studentTurnLimit`.

```diff
 {
   "sessionId": 57,
   "status": "ONGOING",
   "hintUsedCount": 0,
+  "studentTurnLimit": 10,
   "turns": [ ... ]
 }
```

Dùng khi mở lại một phiên đang dở để biết còn bao nhiêu lượt:

```
remaining = studentTurnLimit - (số turn có speaker == "STUDENT")
```

Khi `remaining == 0`, khoá nút gửi và mời người học kết thúc phiên.

### 3.8 `POST /speaking-session/{id}/audio-input`, `POST /speaking-session/{id}/text-input` (#18)

**Input/Output:** không đổi.

**Lỗi mới:** `403` `8116` `SPEAKING_TURN_LIMIT_REACHED` khi đã dùng hết `studentTurnLimit`.
- Lần gửi bị chặn này **vẫn bị trừ 1 lượt AI**, nên app cần khoá nút trước khi người học gửi.
- Xử lý: mời người học gọi `POST /speaking-session/{id}/end`.

### 3.9 `POST /speaking-session/{id}/hints` (#19)

**Output:** `phrases` có thể là `[]` (kịch bản tự tạo không có câu gợi ý); khi đó `hintUsedCount` không tăng. Nên ẩn nút gợi ý khi kịch bản không có `hints`.

### 3.10 `GET /speaking-session/reports` (#20)

**Output:** không đổi trường. `scenarioId` của kịch bản tự tạo có thể lớn hơn 32767 (trước đây id kịch bản là `smallint`); Dart dùng `int` thì không ảnh hưởng. Báo cáo của kịch bản đã xoá vẫn còn trong danh sách.

---

## 4. Thay đổi hành vi (không đổi input/output)

| API | Thay đổi | Mobile cần làm |
|---|---|---|
| Speaking: SSE `stream-response`, `audio-input`, `text-input` | AI phản hồi nhanh hơn: job được xử lý ngay sau khi gửi thay vì chờ lượt quét định kỳ. `POST /{id}/retry` và `/{id}/turns/{turnId}/retry` cũng xử lý ngay | Không cần sửa |
| Speaking: lời thoại AI (`event: text`, `transcriptText` của lượt AI) | Chỉ còn câu nói thuần, không markdown, emoji hay `*cử chỉ*`; độ dài theo CEFR (A1/A2 ≤ 30 từ, B1 ≤ 50, B2+ ≤ 80); kết thúc bằng một câu hỏi dẫn tới mục tiêu tiếp theo (trừ khi đã đạt hết mục tiêu) | Không cần lọc markdown phía app nữa |
| Speaking: nhận xét từng lượt (`grammarErrors`, `vocabularySuggestions`) và báo cáo cuối phiên (`evaluation`) | Cùng dạng JSON. Nhận xét theo trình độ, bỏ qua lỗi chính tả/dấu câu do nhận dạng giọng nói, tối đa 5 lỗi ngữ pháp và 3 gợi ý từ vựng mỗi lượt, giải thích bằng tiếng Việt đơn giản | Không cần sửa |
| Thông báo (push, danh sách thông báo) | Thông báo mới được gửi ngay sau khi tạo, không còn trễ tới 30 phút | Không cần sửa |
| Today Plan `GET /recommendations/today` | Tối đa 2 bài tập quá hạn mỗi ngày; trả nhanh hơn khi không có thay đổi | Không cần sửa |
| Profile `GET /learner/profile`, Study time | Cập nhật sau mỗi hoạt động học (ôn từ, mini-game, phát âm, speaking, nộp bài), có thể trễ vài giây | Gọi lại khi quay về màn hình chính |
| Đăng nhập / `refresh-token` | Refresh token mới gắn với id người dùng; token đã cấp trước đó vẫn dùng được | Không cần sửa |

---

## 5. Mã lỗi mới

| `code` | Tên | HTTP | API |
|---|---|---|---|
| 8116 | `SPEAKING_TURN_LIMIT_REACHED` | 403 | `audio-input`, `text-input` |
| 8117 | `CUSTOM_SCENARIO_LIMIT_REACHED` | 403 | `POST /me/speaking-scenarios` |
| 8118 | `SCENARIO_SUGGESTION_INVALID` | 502 | `POST /me/speaking-scenarios/suggest` |

Các mã đã có, nay xuất hiện thêm ở API mới: `8101` (kịch bản không tồn tại / không phải của mình), `8102` (trùng tên kịch bản), `6001` (hết lượt AI), `8105` (AI tạm lỗi).

---

## 6. Ngoài mobile (web admin), để đủ danh sách

| API | Thay đổi |
|---|---|
| `POST`, `PUT /subscription-plans` | Input thêm `customScenarioLimit`, `customSessionTurnLimit` (≥ 1). Khi `PUT` không gửi 2 trường này thì giữ giá trị cũ |
| `GET /speaking-scenarios?custom=true` | Admin/teacher xem kịch bản người học tự tạo để kiểm duyệt |
| `PATCH /speaking-scenarios/{id}/activate`, `/deactivate` | Dùng được cho kịch bản tự tạo |
| `PUT`, `DELETE /speaking-scenarios/{id}` | Chỉ áp dụng kịch bản hệ thống; id kịch bản tự tạo → `404` |
| `POST /admin/vocabularies/generate` | Trả về ngay sau khi có nội dung chữ và audio; `imageUrl` lúc đầu `null`, được gắn sau vài giây. Ảnh lỗi không làm hỏng request |
