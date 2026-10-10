# Kịch bản luyện nói tự tạo – Hướng dẫn tích hợp Mobile (Flutter)

Người học tự tạo kịch bản luyện nói (tình huống, vai AI, mục tiêu), có thể nhờ AI gợi ý, rồi luyện với AI như kịch bản thường.

- Kịch bản riêng **chỉ người tạo thấy và dùng được**.
- Có giới hạn theo gói: số kịch bản, số lượt nói mỗi phiên, lượt AI mỗi ngày.

Tài liệu gồm toàn bộ API **mới** và API **có thay đổi**. Phần luyện nói giữ nguyên như [mobile_integration.md](mobile_integration.md) (SSE, gửi audio, kết thúc phiên, báo cáo).

Mọi request cần `Authorization: Bearer <access-token>`. Response bọc trong:

```json
{ "success": true, "message": "...", "data": { ... }, "timestamp": "2026-10-10T12:00:00" }
```

Lỗi trả về:

```json
{ "timestamp": "...", "status": 403, "error": "Forbidden", "code": 8117,
  "message": "Bạn đã tạo tối đa số kịch bản của gói hiện tại. Hãy xoá bớt hoặc nâng cấp gói Premium", "path": "..." }
```

App nên xử lý theo `code`, và có thể hiện thẳng `message` (tiếng Việt).

---

## 1. Tóm tắt thay đổi

### API mới

| Method | Đường dẫn | Mục |
|---|---|---|
| `GET` | `/api/v1/me/speaking-scenarios` | [3.1](#31-danh-sách-kịch-bản-của-tôi) |
| `GET` | `/api/v1/me/speaking-scenarios/{id}` | [3.2](#32-chi-tiết) |
| `POST` | `/api/v1/me/speaking-scenarios` | [3.3](#33-tạo-kịch-bản) |
| `PUT` | `/api/v1/me/speaking-scenarios/{id}` | [3.4](#34-sửa-kịch-bản) |
| `DELETE` | `/api/v1/me/speaking-scenarios/{id}` | [3.5](#35-xoá-kịch-bản) |
| `POST` | `/api/v1/me/speaking-scenarios/suggest` | [3.6](#36-ai-gợi-ý-kịch-bản) |
| `GET` | `/api/v1/me/ai-usage` | [3.7](#37-lượt-ai-và-giới-hạn-của-gói) |

### API có thay đổi

| API | Thay đổi | App cần làm |
|---|---|---|
| `GET /speaking-scenarios` (thư viện) | Không bao giờ trả kịch bản tự tạo | Kịch bản của tôi lấy ở `/me/speaking-scenarios` |
| `POST /speaking-session/start` | `scenarioId` nhận được cả id kịch bản tự tạo của chính người học. Kịch bản của người khác hoặc đã xoá → `404` (`8101`) | Không đổi request |
| Response phiên (`start`, `active`, `report`, `recover`, SSE snapshot) | Thêm `studentTurnLimit` (`null` = không giới hạn) | Khoá nút gửi khi đủ lượt ([mục 4](#4-luyện-với-kịch-bản-tự-tạo)) |
| `POST /speaking-session/{id}/audio-input`, `/text-input` | Lỗi mới `8116 SPEAKING_TURN_LIMIT_REACHED` | Mời người học kết thúc phiên |
| `POST /speaking-session/{id}/hints` | Kịch bản không có gợi ý → `phrases: []`, không tính vào `hintUsedCount` | Ẩn nút gợi ý khi kịch bản không có `hints` |
| Id kịch bản (`scenarioId`, `id`) | Kiểu số trong DB đổi từ `smallint` sang `integer` | Dart dùng `int`, không cần đổi |
| `GET /subscription-plans` | Mỗi gói thêm `customScenarioLimit`, `customSessionTurnLimit`; `description` nhắc tới kịch bản tự tạo | Hiển thị trên màn chọn gói |
| XP khi hoàn thành phiên kịch bản tự tạo | Cố định **10** (kịch bản hệ thống 20–30) | Hiển thị theo `xpEarned` như cũ |

---

## 2. Luồng màn hình

```
Tab "Luyện nói"
 ├─ Thư viện        GET /speaking-scenarios                 (như cũ)
 └─ Kịch bản của tôi  GET /me/speaking-scenarios
        ├─ [+ Tạo mới]  (kiểm tra customScenarioCount < customScenarioLimit từ /me/ai-usage)
        │      Form ──"AI gợi ý"──► POST /me/speaking-scenarios/suggest   (trừ 1 lượt AI)
        │        │                       │
        │        │      ┌────────────────┼──────────────────┐
        │        │  "Áp dụng"       "Sửa rồi lưu"        "Gợi ý lại"
        │        │      │           đổ vào form           gọi /suggest lần nữa
        │        └──"Lưu"──────────► POST /me/speaking-scenarios   (không trừ lượt AI)
        ├─ Sửa  ► PUT /me/speaking-scenarios/{id}
        ├─ Xoá  ► DELETE /me/speaking-scenarios/{id}
        └─ "Luyện" ► POST /speaking-session/start {scenarioId: id} → luồng phiên như cũ
```

---

## 3. API kịch bản của tôi

### Mô hình dữ liệu

Body tạo/sửa **có cùng dạng với `suggestion` của API gợi ý**, nên "Áp dụng" chỉ là gửi nguyên `suggestion`.

| Trường | Kiểu | Bắt buộc khi tạo/sửa | Giới hạn | Ý nghĩa |
|---|---|---|---|---|
| `title` | string | Có | 3–100 ký tự; không trùng tên kịch bản khác của chính người học (không phân biệt hoa thường) | Tên hiển thị |
| `situation` | string | Có | 10–500 | Bối cảnh: ai, ở đâu, chuyện gì |
| `aiRole` | string | Có | 2–80 | Nhân vật AI đóng, ví dụ `"Marco, a waiter"` |
| `aiBehavior` | string? | Không | ≤ 300 | Tính cách của nhân vật |
| `goals` | string[] | Có | 1–3 mục, mỗi mục ≤ 150 | Việc người học cần nói được; dùng để chấm cuối phiên |
| `cefrLevel` | string? | Không | `A1`…`C2` | Bỏ trống = trình độ trong hồ sơ người học (chưa có thì `A2`) |
| `hints` | string[] | Không | 0–5 câu, mỗi câu ≤ 120 | Câu gợi ý khi bấm "Gợi ý" trong phiên |

- Server tự cắt khoảng trắng đầu/cuối và bỏ mục rỗng trong `goals`/`hints`.
- Dấu `;` trong một mục tiêu được đổi thành `,`.

Response (`CustomScenarioResponse`) gồm các trường trên, cộng thêm:

| Trường | Kiểu | Ghi chú |
|---|---|---|
| `id` | int | Dùng làm `scenarioId` khi bắt đầu phiên |
| `createdAt`, `updatedAt` | string (ISO, giờ server) | |

### 3.1 Danh sách kịch bản của tôi

```http
GET /api/v1/me/speaking-scenarios?page=0&size=20
```

Mặc định mới nhất trước (`createdAt` giảm dần). Muốn sắp theo lần sửa gần nhất: `sort=updatedAt,desc`.

```json
{
  "success": true,
  "data": {
    "currentPage": 0, "pageSize": 20, "totalPages": 1, "totalElements": 1,
    "content": [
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
    ]
  }
}
```

### 3.2 Chi tiết

```http
GET /api/v1/me/speaking-scenarios/{id}
```

Kịch bản không phải của mình hoặc đã xoá → `404` `8101`.

### 3.3 Tạo kịch bản

```http
POST /api/v1/me/speaking-scenarios
Content-Type: application/json

{
  "title": "Ordering dinner at an Italian restaurant",
  "situation": "A busy Italian restaurant on a Friday evening. You have just sat down and want to order dinner.",
  "aiRole": "Marco, a waiter",
  "aiBehavior": "Friendly and patient. Recommends the daily special.",
  "goals": ["Order a main dish", "Ask about one ingredient", "Ask for the bill"],
  "cefrLevel": "A2",
  "hints": ["Could I have the ...?", "What is in the ...?", "Can I have the bill, please?"]
}
```

`201 Created`, `data` là kịch bản vừa tạo. Không gọi AI, không trừ lượt AI.

| Lỗi | Khi nào |
|---|---|
| `400` (validation) | Thiếu trường / sai độ dài; `message` liệt kê lỗi bằng tiếng Việt |
| `400` `8102` | Trùng tên với kịch bản khác của chính người học |
| `403` `8117` | Đã đủ `customScenarioLimit` của gói |

### 3.4 Sửa kịch bản

```http
PUT /api/v1/me/speaking-scenarios/{id}
```

Cùng body và lỗi như khi tạo (trừ `8117`). Gửi **đầy đủ** các trường; trường không gửi được coi là rỗng. Phiên đã bắt đầu vẫn chạy theo nội dung cũ; chỉ phiên mới dùng nội dung đã sửa.

### 3.5 Xoá kịch bản

```http
DELETE /api/v1/me/speaking-scenarios/{id}
```

- Xoá mềm: kịch bản biến mất khỏi danh sách và không bắt đầu phiên mới được.
- Báo cáo các phiên cũ vẫn xem được (`/speaking-session/reports`).
- Xoá xong thì người học được tạo thêm kịch bản (không còn tính vào giới hạn).

### 3.6 AI gợi ý kịch bản

```http
POST /api/v1/me/speaking-scenarios/suggest
Content-Type: application/json
```

- **Trừ 1 lượt AI trong ngày**, kể cả khi nội dung bị từ chối hoặc AI lỗi.
- **Không lưu gì.**
- Thời gian phản hồi thường 2–10 giây; đặt timeout phía app khoảng 60 giây và hiện loading.

Request: mọi trường của mô hình dữ liệu đều **không bắt buộc**, cộng thêm `description`. Phải có `description` hoặc `situation`.

| Trường | Giới hạn |
|---|---|
| `description` | ≤ 300 ký tự, tiếng Việt hoặc tiếng Anh: người học muốn luyện gì |
| các trường còn lại | Cùng giới hạn tối đa như khi tạo; được phép để trống/thiếu |

```json
{
  "description": "Tôi muốn luyện gọi món ở nhà hàng Ý",
  "situation": "ăn tối",
  "aiRole": "waiter",
  "goals": ["nói về đồ ăn"]
}
```

Response khi hợp lệ:

```json
{
  "success": true,
  "data": {
    "rejected": false,
    "rejectReason": null,
    "suggestion": {
      "title": "Ordering dinner at an Italian restaurant",
      "situation": "A busy Italian restaurant on a Friday evening. You have just sat down and want to order dinner.",
      "aiRole": "Marco, a waiter",
      "aiBehavior": "Friendly and patient. Recommends the daily special and asks about drinks.",
      "goals": ["Order a main dish", "Ask about one ingredient", "Ask for the bill"],
      "cefrLevel": "A2",
      "hints": ["Could I have the ...?", "What is in the ...?", "Can I have the bill, please?"]
    },
    "changes": [
      { "field": "goals", "note": "Tách \"nói về đồ ăn\" thành 3 việc cụ thể để chấm được." },
      { "field": "aiRole", "note": "Đặt tên cho nhân vật để hội thoại tự nhiên hơn." }
    ]
  }
}
```

Response khi nội dung không phù hợp (bạo lực, tình dục, thù ghét, nhắm vào người thật, không phải hội thoại…):

```json
{ "success": true, "data": { "rejected": true, "rejectReason": "Nội dung không phù hợp để luyện nói.", "suggestion": null, "changes": [] } }
```

| Trường | Ghi chú |
|---|---|
| `suggestion` | Đã qua đúng bộ kiểm tra của API tạo, nên gửi thẳng lên `POST /me/speaking-scenarios` là hợp lệ |
| `suggestion.cefrLevel` | Luôn bằng `cefrLevel` gửi lên (hoặc trình độ hồ sơ) |
| `changes[].field` | Một trong `title`, `situation`, `aiRole`, `aiBehavior`, `goals`, `hints`; tối đa 5 mục |
| `changes[].note` | Một câu tiếng Việt; hiện cạnh ô tương ứng hoặc dưới dạng danh sách |

| Lỗi | Khi nào |
|---|---|
| `400` | Không có cả `description` lẫn `situation`, hoặc vượt độ dài |
| `403` `6001` | Hết lượt AI hôm nay |
| `502` `8118` | AI trả gợi ý sai dạng 2 lần liên tiếp; cho người học bấm thử lại |
| `503` `8105` | Dịch vụ AI tạm thời không khả dụng |

### 3.7 Lượt AI và giới hạn của gói

```http
GET /api/v1/me/ai-usage
```

```json
{
  "success": true,
  "data": {
    "plan": "BASIC",
    "dailyLimit": 5,
    "usedToday": 2,
    "remainingToday": 3,
    "customScenarioCount": 1,
    "customScenarioLimit": 3,
    "customSessionTurnLimit": 10
  }
}
```

| Trường | Ghi chú |
|---|---|
| `dailyLimit`, `remainingToday` | `null` với PREMIUM (không giới hạn) |
| `usedToday` | Tính cả bắt đầu phiên, mỗi lượt nói, mỗi lần gợi ý |
| `customScenarioCount` / `customScenarioLimit` | Ẩn hoặc khoá nút "Tạo mới" khi bằng nhau, gợi ý nâng cấp |
| `customSessionTurnLimit` | Số lượt nói tối đa mỗi phiên kịch bản tự tạo |

Giới hạn hiện tại: BASIC 5 lượt AI/ngày, 3 kịch bản, 10 lượt nói/phiên; PREMIUM không giới hạn lượt AI, 20 kịch bản, 20 lượt nói/phiên. Con số có thể đổi phía server; app luôn đọc từ API này, không hard-code.

---

## 4. Luyện với kịch bản tự tạo

Bắt đầu như kịch bản thường:

```http
POST /api/v1/speaking-session/start
Idempotency-Key: <key>
Content-Type: application/json

{ "scenarioId": 131 }
```

Response có thêm `studentTurnLimit`:

```json
{
  "success": true,
  "data": {
    "id": 57, "status": "ONGOING", "scenarioId": 131, "greetingTurnId": 301,
    "hintUsedCount": 0, "studentTurnLimit": 10,
    "turns": [ { "id": 301, "turnIndex": 1, "speaker": "AI", "status": "PENDING", "transcriptText": "" } ]
  }
}
```

| Tình huống | Cách xử lý |
|---|---|
| `studentTurnLimit == null` | Kịch bản hệ thống, không giới hạn lượt (như cũ) |
| Đếm lượt | `remaining = studentTurnLimit - (số turn có speaker == "STUDENT")`; hiển thị "Còn N lượt" |
| `remaining == 0` | Khoá nút ghi âm/gửi, hiện nút "Kết thúc và xem đánh giá" (`POST /speaking-session/{id}/end`) |
| Nhận `403` `8116` từ `audio-input`/`text-input` | Như `remaining == 0`. Lưu ý lần gửi này vẫn bị trừ 1 lượt AI, nên cần khoá nút trước |
| Mở lại phiên (`/active`, `/{id}/report`, `/recover`, SSE snapshot) | `studentTurnLimit` có trong các response này |
| Kịch bản không có `hints` | Ẩn nút "Gợi ý". Nếu vẫn gọi `POST /{id}/hints` thì nhận `phrases: []` và không bị tính lượt gợi ý |
| Không có `aiRoleAvatarUrl` | Dùng avatar mặc định của app |
| Hoàn thành | `xpEarned = 10` |

Lời chào đầu phiên do AI tự sinh theo `situation`, `aiRole` và `goals`, giống kịch bản hệ thống. App không cần gửi gì thêm.

---

## 5. Gợi ý model Dart

```dart
class CustomScenario {
  final int? id;
  final String title;
  final String situation;
  final String aiRole;
  final String? aiBehavior;
  final List<String> goals;
  final String? cefrLevel;
  final List<String> hints;
  final DateTime? createdAt;
  final DateTime? updatedAt;

  CustomScenario({this.id, required this.title, required this.situation, required this.aiRole,
      this.aiBehavior, required this.goals, this.cefrLevel, this.hints = const [],
      this.createdAt, this.updatedAt});

  factory CustomScenario.fromJson(Map<String, dynamic> j) => CustomScenario(
        id: j['id'] as int?,
        title: j['title'] ?? '',
        situation: j['situation'] ?? '',
        aiRole: j['aiRole'] ?? '',
        aiBehavior: j['aiBehavior'] as String?,
        goals: List<String>.from(j['goals'] ?? const []),
        cefrLevel: j['cefrLevel'] as String?,
        hints: List<String>.from(j['hints'] ?? const []),
        createdAt: j['createdAt'] != null ? DateTime.parse(j['createdAt']) : null,
        updatedAt: j['updatedAt'] != null ? DateTime.parse(j['updatedAt']) : null,
      );

  /// Body for POST/PUT /me/speaking-scenarios (also what "Áp dụng" sends).
  Map<String, dynamic> toRequest() => {
        'title': title,
        'situation': situation,
        'aiRole': aiRole,
        'aiBehavior': aiBehavior,
        'goals': goals,
        'cefrLevel': cefrLevel,
        'hints': hints,
      };
}

class ScenarioSuggestion {
  final bool rejected;
  final String? rejectReason;
  final CustomScenario? suggestion;
  final List<({String field, String note})> changes;

  ScenarioSuggestion(this.rejected, this.rejectReason, this.suggestion, this.changes);

  factory ScenarioSuggestion.fromJson(Map<String, dynamic> j) => ScenarioSuggestion(
        j['rejected'] == true,
        j['rejectReason'] as String?,
        j['suggestion'] != null ? CustomScenario.fromJson(j['suggestion']) : null,
        [for (final c in (j['changes'] as List? ?? const [])) (field: c['field'] as String, note: c['note'] as String)],
      );
}
```

Thêm vào model phiên hiện có: `final int? studentTurnLimit;` (đọc `j['studentTurnLimit'] as int?`).

---

## 6. Bảng mã lỗi liên quan

| `code` | Tên | HTTP | API | Xử lý trên app |
|---|---|---|---|---|
| 6001 | `QUOTA_EXCEEDED` | 403 | `suggest`, `start`, `audio-input`, `text-input` | Báo hết lượt AI hôm nay, gợi ý Premium |
| 8101 | `SCENARIO_NOT_FOUND` | 404 | `/me/speaking-scenarios/{id}`, `start` | Kịch bản đã xoá/không phải của mình; làm mới danh sách |
| 8102 | `SCENARIO_ALREADY_EXISTS` | 400 | tạo, sửa | Báo trùng tên, giữ form |
| 8105 | `SPEAKING_UNAVAILABLE` | 503 | `suggest` | Cho thử lại sau |
| 8116 | `SPEAKING_TURN_LIMIT_REACHED` | 403 | `audio-input`, `text-input` | Khoá gửi, mời kết thúc phiên |
| 8117 | `CUSTOM_SCENARIO_LIMIT_REACHED` | 403 | tạo | Báo đã đủ kịch bản, gợi ý xoá bớt hoặc Premium |
| 8118 | `SCENARIO_SUGGESTION_INVALID` | 502 | `suggest` | Cho bấm "Gợi ý lại" |

---

## 7. Checklist tích hợp

- [ ] Tab/section "Kịch bản của tôi" dùng `GET /me/speaking-scenarios` (phân trang).
- [ ] Màn tạo/sửa với validate phía app theo bảng ở mục 3 (đỡ phải gọi server mới biết lỗi).
- [ ] Nút "AI gợi ý" có loading; hiện `changes`; 3 nút "Áp dụng", "Sửa rồi lưu", "Gợi ý lại"; xử lý `rejected`.
- [ ] Đọc `GET /me/ai-usage` trước khi tạo/gợi ý; khoá "Tạo mới" khi đủ giới hạn.
- [ ] Xoá có hộp thoại xác nhận.
- [ ] "Luyện" gọi `start` với `scenarioId = id`.
- [ ] Trong phiên: đọc `studentTurnLimit`, hiển thị số lượt còn lại, khoá gửi khi hết, xử lý `8116`.
- [ ] Ẩn nút gợi ý khi kịch bản không có `hints`; avatar mặc định khi không có `aiRoleAvatarUrl`.
- [ ] Thư viện (`GET /speaking-scenarios`) không cần đổi.

---

## 8. Thay đổi khác (không thuộc mobile)

Dành cho web admin, ghi lại để đủ danh sách API thay đổi:

| API | Thay đổi |
|---|---|
| `GET /api/v1/speaking-scenarios?custom=true` (ADMIN/TEACHER) | Xem kịch bản người học tự tạo để kiểm duyệt. Không truyền `custom` = chỉ kịch bản hệ thống như cũ |
| `PATCH /api/v1/speaking-scenarios/{id}/activate`, `/deactivate` | Dùng được cho kịch bản tự tạo (tắt kịch bản vi phạm) |
| `PUT`, `DELETE /api/v1/speaking-scenarios/{id}` | Chỉ áp dụng kịch bản hệ thống; id kịch bản tự tạo → `404` |
| `POST /api/v1/speaking-scenarios` | Tên chỉ cần không trùng với kịch bản hệ thống khác |
| `POST`, `PUT /api/v1/subscription-plans` | Thêm `customScenarioLimit`, `customSessionTurnLimit` (≥ 1); `PUT` không gửi thì giữ giá trị cũ |
| `POST /api/v1/admin/vocabularies/generate` | Trả về ngay sau khi có nội dung chữ và audio; `imageUrl` lúc đầu là `null` và được gắn sau vài giây (tải lại để thấy ảnh). Lỗi tạo ảnh không còn làm hỏng cả request |
