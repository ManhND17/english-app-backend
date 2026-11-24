# Kiểm tra cuối khóa · Hướng dẫn tích hợp Mobile (Flutter)

> Bộ tài liệu: [Đặc tả](final_assessment_spec.md) · [Thiết kế](final_assessment_design.md) · [Kế hoạch](final_assessment_plan.md) · **Mobile** (tài liệu này)
> Cập nhật 30/10/2026. Quy ước chung (base path `/api/v1`, `Authorization: Bearer <accessToken>`, vỏ `ApiResponse`, xử lý lỗi theo `code`) như [mobile_api.md](../mobile/mobile_api.md).

---

## 1. Tóm tắt API

Tất cả endpoint dưới `/api/v1/final-test` yêu cầu đăng nhập với role `STUDENT`. Không giới hạn theo gói cước và **không trừ lượt AI**.

| Nhóm | API | Trạng thái trên `main` | Việc |
|---|---|---|---|
| Điều kiện | `GET /final-test/eligibility` | **Đã có (PR A)** | Kiểm tra đủ điều kiện làm bài, phiên đang dở và báo cáo gần nhất |
| Làm bài | `POST /final-test/start` | **Đã có (PR A)** | Bắt đầu phiên mới hoặc tiếp tục phiên đang mở (25 câu) |
| Làm bài | `GET /final-test/next-question?sessionId=` | **Đã có (PR A)** | Tải lại câu hiện tại khi khôi phục phiên (không cần gọi sau mỗi câu) |
| Làm bài | `POST /final-test/submit-answer` | **Đã có (PR A)** | Nộp câu trả lời thường (trắc nghiệm / điền từ) |
| Làm bài | `POST /final-test/pronunciation/submit-answer` | **Đã có (PR A)** | Nộp file ghi âm câu phát âm (`multipart/form-data`) |
| Chốt bài | `POST /final-test/{sessionId}/complete` | **Đã có (PR A)** | **Bắt buộc gọi sau câu #25** để chấm điểm và tạo báo cáo `PENDING` |
| Bỏ qua | `POST /final-test/skip` | **Đã có (PR A)** | Bỏ qua bài thi cho lộ trình hiện tại, tạo báo cáo `skipped` ngay |
| Báo cáo | `GET /final-test/reports` | *Đang lên ở PR B* | Lịch sử báo cáo cuối khóa |
| Báo cáo | `GET /final-test/reports/{id}` | *Đang lên ở PR B* | Chi tiết báo cáo (polling khi `status = PENDING` hoặc mở từ thông báo) |
| Lộ trình mới | `POST /final-test/reports/{id}/next-roadmap` | *Đang lên ở PR B* | Xác nhận mục tiêu và sinh phiên bản lộ trình tiếp theo |

---

## 2. Khác biệt quan trọng so với Placement Test (Flutter cần đọc kỹ)

Màn làm bài cuối khóa tái sử dụng gần như 100% model và UI của màn Placement Test, chỉ khác **4 điểm sau**:

| Điểm khác biệt | Placement Test (`/onboarding/placement-test`) | Final Test (`/final-test`) |
|---|---|---|
| Tổng số câu | `20` câu (4 câu × 5 kỹ năng) | **`25` câu** (`totalQuestions = 25`, 5 câu × 5 kỹ năng) |
| Hành vi khi nộp **câu cuối** | Nộp câu #20 tự động đóng phiên và trả luôn `placementResult != null` ngay trong response | Nộp câu #25 trả `isTestCompleted: true`, `sessionStatus: "COMPLETED"`, **`placementResult: null`**. App **bắt buộc gọi tiếp `POST /final-test/{sessionId}/complete`** |
| Đường dẫn `/complete` | Query param: `POST /onboarding/placement-test/complete?sessionId=123` | **Path param:** `POST /final-test/123/complete` |
| Kết quả trả về từ `/complete` | `PlacementResultResponse` (kèm tự tạo lộ trình luôn) | `FinalTestCompleteResponse` (`{ assessmentId, overallCefr, skills }`); lộ trình mới chỉ tạo khi user xác nhận ở màn Báo cáo |

> [!IMPORTANT]
> Vì vòng kỹ năng cố định theo thứ tự `VOCABULARY → GRAMMAR → READING → LISTENING → PRONUNCIATION`, câu thứ 25 (index `24`) là câu **Phát âm** (`POST /final-test/pronunciation/submit-answer`). Ngay khi nhận `isTestCompleted == true`, Flutter gọi `POST /api/v1/final-test/{sessionId}/complete` để chốt bài.

---

## 3. Chi tiết các API phần làm bài (PR A)

### 3.1 Kiểm tra điều kiện (`GET /api/v1/final-test/eligibility`)

Response có header `Cache-Control: no-store`. Gọi khi vào màn Lộ trình hoặc khi người dùng chạm thông báo `FINAL_TEST`.

```json
{
  "success": true,
  "data": {
    "eligible": true,
    "reason": null,
    "roadmapVersion": 1,
    "activeSessionId": 502,
    "latestReportId": null
  }
}
```

| Trường | Kiểu | Ý nghĩa |
|---|---|---|
| `eligible` | `boolean` | `true` nếu học viên được phép bắt đầu / tiếp tục làm bài hoặc bỏ qua |
| `reason` | `String?` | `null` khi `eligible = true`; nếu `false` nhận một trong 4 giá trị dưới đây |
| `roadmapVersion` | `int?` | Phiên bản lộ trình hiện tại (`null` nếu chưa làm placement) |
| `activeSessionId` | `long?` | Khác `null` nếu đang có phiên làm dở chưa hết hạn → hiện nút **"Tiếp tục làm bài"** |
| `latestReportId` | `long?` | ID báo cáo cuối khóa mới nhất (dùng mở màn Báo cáo khi `reason = "ALREADY_TAKEN"`) |

Các giá trị của `reason`:
- `NO_PLACEMENT`: Chưa hoàn thành hoặc bỏ qua bài đầu vào.
- `ROADMAP_GENERATING`: Lộ trình mới đang trong hàng đợi tạo (`PENDING` / `PROCESSING`).
- `ROADMAP_NOT_COMPLETED`: Chưa hoàn thành đủ 100% module của lộ trình hiện tại.
- `ALREADY_TAKEN`: Đã nộp bài hoặc đã bấm bỏ qua cho `roadmapVersion` hiện tại → hiển thị nút **"Xem báo cáo cuối khóa"** theo `latestReportId`.

---

### 3.2 Bắt đầu / Tiếp tục làm bài (`POST /api/v1/final-test/start`)

Không có request body.
- Nếu đang có phiên `FINAL` chưa hết hạn của cùng `roadmapVersion`, backend trả lại đúng câu đang làm của phiên đó (`sessionStatus = "IN_PROGRESS"`).
- Nếu phiên cũ đã hết hạn (quá thời gian không tương tác), backend tự đóng phiên cũ và mở phiên mới 25 câu (không tính là đã mất lượt).
- Response `data` dùng đúng schema `PlacementQuestionResponse` của Placement Test (`sessionId`, `currentQuestionNumber`, `totalQuestions: 25`, `nextQuestion`, ...).

---

### 3.3 Nộp từng câu (`submit-answer` & `pronunciation/submit-answer`)

1. **Câu thường (`MULTIPLE_CHOICE`, `FILL_IN_BLANK`, ...):**
   ```http
   POST /api/v1/final-test/submit-answer
   Content-Type: application/json
   ```
   ```json
   {
     "submissionId": "6c8f5e7a-3d1a-4b9c-9f0e-1a2b3c4d5e6f",
     "sessionId": 502,
     "questionId": 84,
     "answerGiven": "B",
     "timeSpentMs": 4200
   }
   ```
   - Giữ nguyên `submissionId` (UUID v4) khi retry cùng một câu do lỗi mạng để đảm bảo idempotency.
   - Từ câu 1 → 24: trả kèm `nextQuestion` trong cùng response (không cần gọi `GET /next-question`).

2. **Câu phát âm (`PRONUNCIATION`):**
   ```http
   POST /api/v1/final-test/pronunciation/submit-answer
   Content-Type: multipart/form-data
   ```
   Các form fields giống hệt Placement Test: `sessionId` (`long`), `questionId` (`long`), `submissionId` (`UUID`), `audioFile` (file WAV/WebM/OGG).

3. **Khi vừa nộp xong câu thứ 25:**
   Response trả `isTestCompleted: true`, `sessionStatus: "COMPLETED"`, `nextQuestion: null`, `placementResult: null`. Lúc này gọi tiếp mục **3.4**.

---

### 3.4 Chốt bài và nhận điểm CEFR (`POST /api/v1/final-test/{sessionId}/complete`)

```http
POST /api/v1/final-test/502/complete
```

Response trả ngay lập tức (không chờ AI viết nhận xét):

```json
{
  "success": true,
  "data": {
    "assessmentId": 77,
    "overallCefr": "B1",
    "skills": [
      { "skill": "VOCABULARY", "cefr": "B2", "score": 76 },
      { "skill": "GRAMMAR", "cefr": "B1", "score": 64 },
      { "skill": "READING", "cefr": "B1", "score": 68 },
      { "skill": "LISTENING", "cefr": "A2", "score": 48 },
      { "skill": "PRONUNCIATION", "cefr": "B1", "score": 62 }
    ]
  }
}
```

- `skills` luôn gồm đúng 5 phần tử theo thứ tự trên, `score` là số nguyên `0..100` (không bao giờ `null`).
- Sau khi nhận response này, Flutter có thể hiện màn chúc mừng kết quả nhanh hoặc chuyển thẳng sang màn chi tiết báo cáo `GET /api/v1/final-test/reports/{assessmentId}` (nếu báo cáo đang `PENDING`, hiện trạng thái *"Đang tổng hợp nhận xét..."*).

---

### 3.5 Bỏ qua bài kiểm tra (`POST /api/v1/final-test/skip`)

Dành cho học viên muốn chuyển thẳng sang tạo lộ trình tiếp theo dựa trên trình độ hiện tại trong Learner Model (mất lượt thi của lộ trình hiện tại):

```http
POST /api/v1/final-test/skip
```

```json
{
  "success": true,
  "data": {
    "assessmentId": 78
  }
}
```

Nếu đang có phiên làm dở, backend tự động đóng phiên đó và tạo báo cáo đánh dấu `skipped = true`, `status = "READY"`.

---

## 4. Mã lỗi cần xử lý

| `code` | HTTP | Tên lỗi | Khi nào xảy ra & Cách xử lý trên Flutter |
|---|---|---|---|
| `5101` | 409 | `FINAL_TEST_NOT_ELIGIBLE` | Gọi `/start` hoặc `/skip` khi chưa đủ điều kiện. Đọc `errorResponse.data["reason"]` (`NO_PLACEMENT`, `ROADMAP_GENERATING`, `ROADMAP_NOT_COMPLETED`) để hiển thị thông báo phù hợp |
| `5102` | 409 | `FINAL_TEST_ALREADY_TAKEN` | Đã nộp bài hoặc đã bỏ qua cho phiên bản lộ trình này. Gọi lại `/eligibility` lấy `latestReportId` và chuyển sang màn Xem báo cáo |
| `4009` | 410 | `PLACEMENT_SESSION_EXPIRED` | Phiên làm bài để ngỏ quá lâu bị hết hạn. Cho phép user bấm **"Làm lại từ đầu"** → gọi `POST /final-test/start` để mở phiên mới |
| `4004` | 400 | `PLACEMENT_TEST_INCOMPLETE` | Gọi `/{sessionId}/complete` khi chưa trả lời đủ 25 câu |
| `5103` | 409 | `FINAL_REPORT_ALREADY_USED` | Báo cáo này đã được dùng để tạo lộ trình tiếp theo rồi |
| `5104` | 404 | `FINAL_REPORT_NOT_FOUND` | Không tìm thấy báo cáo hoặc báo cáo không thuộc học viên hiện tại |

Ví dụ body lỗi `5101`:

```json
{
  "timestamp": "2026-10-30T16:00:00",
  "status": 409,
  "error": "Conflict",
  "code": 5101,
  "message": "Chưa đủ điều kiện làm bài kiểm tra cuối khóa",
  "path": "/api/v1/final-test/start",
  "data": {
    "reason": "ROADMAP_NOT_COMPLETED"
  }
}
```

---

## 5. Điều hướng từ Thông báo (`target.route`)

| `route` | `target` mẫu | Lúc gửi | Màn hình Flutter cần mở |
|---|---|---|---|
| `FINAL_TEST` | `{ "route": "FINAL_TEST" }` | 1) Ngay khi hoàn thành 100% lộ trình<br>2) Nhắc tự động 1 lần sau 3 ngày nếu chưa làm bài | Gọi `GET /final-test/eligibility` → mở màn Giới thiệu / Làm bài kiểm tra cuối khóa (hoặc màn Báo cáo nếu đã làm) |
| `FINAL_REPORT` | `{ "route": "FINAL_REPORT", "assessmentId": 77 }` | Khi AI viết xong nhận xét chuyển báo cáo sang `READY` | Mở thẳng màn Báo cáo cuối khóa theo `assessmentId` |

---

## 6. Báo cáo cuối khóa & Lộ trình tiếp theo (PR B)

Cả 3 API cần `Authorization` của học viên (`ROLE_STUDENT`).

| API | Việc |
|---|---|
| `GET /api/v1/final-test/reports` | Báo cáo của tôi, mới nhất trước |
| `GET /api/v1/final-test/reports/{id}` | Một báo cáo. Báo cáo của người khác → 404 `FINAL_REPORT_NOT_FOUND` (5104) |
| `POST /api/v1/final-test/reports/{id}/next-roadmap` | Tạo lộ trình tiếp theo từ báo cáo |

### 6.1 Báo cáo (`GET /reports/{id}`)

```json
{
  "id": 77,
  "roadmapVersion": 2,
  "status": "READY",
  "skipped": false,
  "placementSkipped": false,
  "cefrBefore": "A2",
  "cefrAfter": "B1",
  "skills": [
    { "skill": "READING", "inTest": true, "cefrBefore": "A2", "cefrAfter": "B2", "scoreBefore": 45, "scoreAfter": 72,
      "levelGain": 2, "practiceScore": 70, "evidence": 6, "lowEvidence": false,
      "detail": { "weakQuestionTypes": [{ "type": "TRUE_FALSE_NG", "wrongRate": 40 }] } },
    { "skill": "LISTENING", "inTest": true, "cefrBefore": "A2", "cefrAfter": "A2", "scoreBefore": 40, "scoreAfter": 44,
      "levelGain": 0, "practiceScore": 50, "evidence": 2, "lowEvidence": true, "detail": { "weakQuestionTypes": [] } },
    { "skill": "VOCABULARY", "inTest": true, "detail": { "masteredWords": 120, "forgottenWords": ["receipt", "borrow"] } },
    { "skill": "PRONUNCIATION", "inTest": true, "detail": { "weakPhonemes": [{ "symbol": "θ", "score": 42 }] } },
    { "skill": "SPEAKING", "inTest": false, "cefrAfter": "A2", "scoreAfter": 48, "practiceScore": 48, "evidence": 9, "lowEvidence": false }
  ],
  "overview": { "weeks": 8, "studyMinutes": 1240, "activeDays": 41, "activities": 156 },
  "strengths": ["READING", "VOCABULARY"],
  "weaknesses": ["LISTENING", "PRONUNCIATION"],
  "feedback": {
    "summary": "Bạn đã học 1.240 phút trong 41 ngày và lên B1...",
    "strengths": [{ "skill": "READING", "text": "..." }],
    "weaknesses": [{ "skill": "LISTENING", "text": "...", "advice": "Làm thêm bài Nghe ở mục Luyện kỹ năng..." }]
  },
  "feedbackSource": "AI",
  "recommendation": { "rule": "LEVEL_UP", "currentCefr": "B1", "targetCefr": "B2",
                      "focusSkills": ["LISTENING", "PRONUNCIATION", "SPEAKING"], "dailyStudyMinutes": 20 },
  "nextRoadmapVersion": null,
  "completedAt": "2026-10-30T10:15:00"
}
```

Cách hiển thị:

- **`status = PENDING`**: `feedback = null`, hiện "Đang viết nhận xét…". Chờ thông báo `FINAL_REPORT` hoặc gọi lại sau vài
  giây; backend tự viết nhận xét, không bao giờ treo quá 1 phút.
- **`skipped = true`** (học viên bỏ qua bài kiểm tra): không có so sánh, không có điểm mạnh / yếu, chỉ hiện trình độ hiện tại
  và gợi ý lộ trình.
- **`placementSkipped = true`**: không có cột "Trước" (`cefrBefore`, `scoreBefore`, `levelGain` vắng mặt).
- **`inTest = false`** (Nói): hiện dòng riêng "không có trong bài kiểm tra", không có trong `strengths` / `weaknesses`.
- **`lowEvidence = true`**: thêm nhãn "ít dữ liệu luyện tập".
- **`feedbackSource`**: `AI` hoặc `TEMPLATE` (nhận xét theo mẫu khi AI lỗi); nội dung cùng cấu trúc, app hiển thị như nhau.
- Mọi trường trong `skills[]` ngoài `skill`, `inTest`, `evidence`, `lowEvidence` có thể vắng mặt.

### 6.2 Tạo lộ trình tiếp theo (`POST /reports/{id}/next-roadmap`)

Body tùy chọn (không gửi body = dùng đúng gợi ý trong `recommendation`):

```json
{ "targetCefr": "B2", "dailyStudyMinutes": 30, "focusSkills": ["LISTENING", "SPEAKING"] }
```

- `targetCefr`: không thấp hơn `cefrAfter` (thấp hơn → 400 `INVALID_REQUEST`).
- `dailyStudyMinutes`: 5–120, như khảo sát mục tiêu.
- `focusSkills`: thay danh sách kỹ năng tập trung trong khảo sát.

Response giống `GET /onboarding/roadmap/status` (lộ trình mới đang được tạo, `PENDING` → `READY`; xong sẽ có thông báo
`ROADMAP`). Lộ trình mới: bắt đầu ở `cefrAfter`, nhắm tới `targetCefr`, bài Đọc / Nghe / Ngữ pháp của kỹ năng yếu ở bậc
của chính kỹ năng đó, không lặp bài luyện đã làm.

| Mã | HTTP | Khi nào | App nên làm |
|---|---|---|---|
| 5103 `FINAL_REPORT_ALREADY_USED` | 409 | Báo cáo đã tạo lộ trình, hoặc lộ trình hiện tại không còn là lộ trình của báo cáo | Ẩn nút "Bắt đầu lộ trình mới", mở màn lộ trình |
| 5101 `FINAL_TEST_NOT_ELIGIBLE` (`data.reason = ROADMAP_GENERATING`) | 409 | Đang tạo lộ trình | Hiện "Lộ trình đang được tạo" |
| 5104 `FINAL_REPORT_NOT_FOUND` | 404 | Không phải báo cáo của mình | Quay lại |
