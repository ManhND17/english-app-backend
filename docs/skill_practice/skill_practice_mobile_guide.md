# Luyện Đọc · Nghe · Ngữ pháp · Hướng dẫn tích hợp mobile

> Bộ tài liệu: [Đặc tả](skill_practice_spec.md) · [Thiết kế](skill_practice_design.md) · [CSDL](skill_practice_database.md) · **Mobile** (tài liệu này)
> Cập nhật 23/10/2026. Quy ước chung (base path, token, xử lý lỗi theo `code`) như [mobile_api.md](../mobile/mobile_api.md).

## 1. Tóm tắt cho mobile

| Việc | API |
|---|---|
| Danh sách bài luyện | `GET /skill-exercises` |
| Giải bài hiện hành theo chuỗi phiên bản (khi mở từ lộ trình) | `GET /skill-exercises/{exerciseId}/current` |
| Bắt đầu / tiếp tục một bài | `POST /skill-exercises/{exerciseId}/attempts` |
| Nộp cả bài, nhận kết quả | `POST /skill-exercises/attempts/{attemptId}/submit` |
| Lịch sử lượt làm | `GET /skill-exercises/attempts` |
| Xem lại kết quả một lượt | `GET /skill-exercises/attempts/{attemptId}` |
| Danh mục chủ điểm ngữ pháp (bộ lọc) | `GET /grammar-points?cefr=` |

Tất cả cần role `STUDENT` (trừ `grammar-points`: mọi role đăng nhập). Bài luyện **không giới hạn theo gói**, không trừ lượt AI.

Ba kỹ năng dùng chung một bộ API; khác nhau ở nội dung:

| Kỹ năng | Nội dung hiển thị khi làm | Sau khi nộp có thêm |
|---|---|---|
| `READING` | `passage` (đoạn văn) | – |
| `LISTENING` | `audioUrl` (MP3), `audioDurationSeconds`, `maxListens` | `transcript` (kịch bản) |
| `GRAMMAR` | `passage` (tóm tắt quy tắc), `grammarPointName` | – |

## 2. Danh sách bài

```http
GET /api/v1/skill-exercises?skill=READING&cefr=A2&topicId=3&grammarPointId=&keyword=farm&page=0&size=20
```

- Mọi tham số đều tùy chọn. `page` bắt đầu từ 0, `size` 1–100.
- `keyword`: tìm theo một phần **tiêu đề**, không phân biệt hoa thường, bỏ khoảng trắng hai đầu; để trống là không lọc. Dùng được cho cả Đọc, Nghe và Ngữ pháp, kết hợp được với các bộ lọc khác.
- Không truyền `cefr`: trả mọi trình độ, bài ở **trình độ hiện tại của học viên trong kỹ năng đó** xếp trước (chỉ khi có `skill`).
- Chỉ trả bài đã xuất bản.

```json
{
  "currentPage": 0, "pageSize": 20, "totalPages": 1, "totalElements": 2,
  "content": [
    {
      "id": 12, "skill": "READING", "cefrLevel": "A2", "title": "A weekend in Da Lat",
      "topicId": 3, "topicName": "Du lịch", "estimatedMinutes": 6,
      "bestScore": 83, "submittedCount": 2, "lastSubmittedAt": "2026-10-21T09:07:00"
    }
  ]
}
```

`bestScore`, `lastSubmittedAt` không có khi học viên chưa nộp bài đó (`submittedCount = 0`). Lưu ý `currentPage` trong response bắt đầu từ 0, giống tham số `page`.

## 3. Làm bài

### 3.1 Bắt đầu

```http
POST /api/v1/skill-exercises/12/attempts
```

- Nếu học viên đang có lượt chưa nộp của bài này, trả lại **đúng lượt đó** (an toàn khi gọi lại, khi mất mạng, khi mở lại app). Không có body.
- Lượt bỏ dở quá 24 giờ bị xóa; gọi lại API này để bắt đầu lượt mới.

```json
{
  "attemptId": 501, "attemptNo": 1, "startedAt": "2026-10-21T09:00:00",
  "exerciseId": 12, "skill": "LISTENING", "cefrLevel": "A2", "title": "At the market",
  "topicName": "Mua sắm", "audioUrl": "https://res.cloudinary.com/…/market.mp3",
  "audioDurationSeconds": 40, "maxListens": 2, "estimatedMinutes": 4,
  "items": [
    { "id": 101, "position": 1, "itemType": "MULTIPLE_CHOICE",
      "prompt": { "question": "How much are the apples?" },
      "options": [ { "key": "A", "text": "20,000 dong a kilo" }, { "key": "B", "text": "30,000 dong a kilo" } ] },
    { "id": 102, "position": 2, "itemType": "TRUE_FALSE_NG", "prompt": { "statement": "The shop has bananas." } }
  ]
}
```

Response **không bao giờ** có đáp án, giải thích hay `transcript`.

### 3.2 Hiển thị và trả lời theo `itemType`

| `itemType` | `prompt` | App gửi `answer` |
|---|---|---|
| `MULTIPLE_CHOICE` | `question`; lựa chọn trong `options` | khóa: `"B"` |
| `TRUE_FALSE_NG` | `statement` | `"TRUE"`, `"FALSE"`, `"NOT_GIVEN"` (chỉ bài Đọc có `NOT_GIVEN`) |
| `FILL_BLANK` | `sentence` có `___`, `hint` (tùy chọn) | từ điền: `"goes"` |
| `ERROR_CORRECTION` | `sentence` có một lỗi | từ/cụm đúng thay chỗ sai: `"doesn't"` |
| `ORDERING` | `tokens` (mảng, đã xáo) | câu hoàn chỉnh: `"I usually get up at 7"` |
| `MATCHING` | `left`, `right` (mảng `{key, text}`) | các cặp: `"1-c,2-a,3-b"` |

Chấm không phân biệt hoa thường, bỏ khoảng trắng thừa, dấu nháy cong và dấu chấm cuối câu.

### 3.3 Bài Nghe

- Phát `audioUrl`; **đếm số lần nghe** (mỗi lần bấm phát từ đầu) và gửi khi nộp.
- `maxListens` (hiện là 2) là số lần nghe khuyến nghị: nghe nhiều hơn vẫn được chấm bình thường nhưng kết quả ảnh hưởng ít hơn tới điểm kỹ năng. App nên hiển thị số lần còn lại, không bắt buộc khóa nút phát.
- Không hiển thị kịch bản trước khi nộp (API cũng không trả).

### 3.4 Nộp

```http
POST /api/v1/skill-exercises/attempts/501/submit
Content-Type: application/json
```

```json
{ "answers": [ { "itemId": 101, "answer": "B" }, { "itemId": 102, "answer": "FALSE" } ], "listenCount": 2 }
```

- Nộp **một lần cho cả bài**. Câu không gửi hoặc gửi rỗng tính là sai.
- `listenCount` chỉ dùng cho bài Nghe.
- `itemId` không thuộc bài hoặc lặp lại → `4001`.
- Gọi lại (mất response) trả **đúng kết quả lần đầu**, không chấm lại.

```json
{
  "attemptId": 501, "attemptNo": 1, "exerciseId": 12, "skill": "LISTENING", "cefrLevel": "A2",
  "title": "At the market", "score": 50, "correctCount": 1, "totalCount": 2, "durationSeconds": 212,
  "listenCount": 2, "startedAt": "2026-10-21T09:00:00", "submittedAt": "2026-10-21T09:03:32",
  "transcript": "A: Good morning. How much are these apples?\nB: They are thirty thousand dong a kilo.",
  "audioUrl": "https://res.cloudinary.com/…/market.mp3",
  "items": [
    { "id": 101, "position": 1, "itemType": "MULTIPLE_CHOICE", "prompt": { "question": "How much are the apples?" },
      "options": [ … ], "answer": "B", "correct": true, "expectedAnswer": "B",
      "explanationVi": "B: \"They are thirty thousand dong a kilo.\"" },
    { "id": 102, "position": 2, "itemType": "TRUE_FALSE_NG", "prompt": { "statement": "The shop has bananas." },
      "answer": "TRUE", "correct": false, "expectedAnswer": "FALSE", "explanationVi": "…" }
  ]
}
```

Màn kết quả: điểm, số câu đúng, từng câu (đáp án đã chọn, đúng/sai, đáp án đúng, giải thích), kịch bản bài Nghe. Nút "Làm lại" gọi lại API bắt đầu (lượt mới, `attemptNo` tăng).

### 3.5 Bài đã đổi trong lúc làm: `9208`

Admin có thể thay bài bằng phiên bản mới hoặc ẩn bài trong lúc học viên đang làm. Khi đó nộp trả `409` mã `9208` (`EXERCISE_CHANGED`). App báo "Bài vừa được cập nhật", tải lại danh sách và để học viên bắt đầu bài mới; câu trả lời cũ bỏ đi.

## 4. Lịch sử và xem lại

```http
GET /api/v1/skill-exercises/attempts?skill=GRAMMAR&page=0&size=20
GET /api/v1/skill-exercises/attempts/501
```

- Lịch sử chỉ gồm lượt đã nộp, mới nhất trước: `attemptId`, `attemptNo`, `exerciseId`, `skill`, `cefrLevel`, `title`, `score`, `correctCount`, `totalCount`, `durationSeconds`, `submittedAt`.
- Xem lại trả cùng định dạng với kết quả nộp (mục 3.4). Lượt chưa nộp trả `9205`; muốn làm tiếp thì gọi API bắt đầu.

## 5. Lộ trình học và Kế hoạch hôm nay

### 5.1 Module Đọc / Nghe / Ngữ pháp trong lộ trình (`schemaVersion = 3`)

Trong `GET /api/v1/onboarding/roadmap/progress`, mỗi tuần (`milestones[].modules[]`) có thể có thêm 3 loại module mới:
- `type = "READING"` (`moduleKey = "READING:W1"`)
- `type = "LISTENING"` (`moduleKey = "LISTENING:W1"`)
- `type = "GRAMMAR"` (`moduleKey = "GRAMMAR:W1"`)

`contentItemIds` của module chứa danh sách `exerciseId` (thường 1 bài). Vì snapshot của lộ trình giữ `exerciseId` tại thời điểm sinh lộ trình, nếu sau đó Admin sửa bài và xuất bản phiên bản mới thì ID gốc đã chuyển sang `ARCHIVED`. Do đó, khi học viên mở bài từ lộ trình:

1. Gọi `GET /api/v1/skill-exercises/{exerciseId}/current` để lấy phiên bản `PUBLISHED` hiện hành:
   ```json
   { "currentExerciseId": 20 }
   ```
2. Gọi `POST /api/v1/skill-exercises/{currentExerciseId}/attempts` để bắt đầu làm bài.
3. Khi học viên nộp lượt làm của `currentExerciseId`, backend tự động tính hoàn thành cho `exerciseId` gốc trong lộ trình.

### 5.2 Kế hoạch hôm nay

`GET /recommendations/today` có thể trả mục loại mới:

```json
{ "type": "SKILL_EXERCISE", "title": "A weekend in Da Lat", "skill": "READING",
  "navigation": { "route": "SKILL_EXERCISE", "exerciseId": 12, "skill": "READING" },
  "reasonCode": "WEAK_SKILL", "estimatedMinutes": 6, "totalUnits": 1, "completedUnits": 0 }
```

- `route = SKILL_EXERCISE` → mở màn làm bài với `exerciseId` (gọi API bắt đầu).
- Nếu mục là `type = ROADMAP_MODULE` với `navigation.moduleType` là `READING`, `LISTENING` hoặc `GRAMMAR`, `navigation.exerciseId` cũng được đính kèm sẵn; app gọi `GET /skill-exercises/{exerciseId}/current` rồi bắt đầu bài.
- `reasonCode`: `WEAK_SKILL` (kỹ năng dưới 60 điểm) hoặc `GOAL_FOCUS` (kỹ năng học viên chọn làm mục tiêu).
- Mục tự hoàn thành khi học viên nộp bài đó; kéo lại kế hoạch để thấy trạng thái mới.
- Bản app cũ chưa biết `route` này: ẩn nút mở như với route lạ khác ([../adaptive_learning/adaptive_learning_mobile_guide.md](../adaptive_learning/adaptive_learning_mobile_guide.md) mục 4.2).

## 6. Bài tập giáo viên giao

Bài tập có `moduleType` mới `READING`, `LISTENING`, `GRAMMAR`; `refId` là `exerciseId`.

1. Mở bài tập → gọi `POST /skill-exercises/{refId}/attempts` như bài thường (kể cả khi bài đã bị Admin thay phiên bản: học viên vẫn làm đúng phiên bản giáo viên giao).
2. Nộp lượt làm (mục 3.4).
3. Nộp bài tập: `POST /student/courses/{courseId}/assignments/{assignmentId}/submit` với `{ "resultRefId": <attemptId> }`.
4. Bài nộp được chấm ngay: `status = GRADED`, `score` = điểm lượt làm. Không nộp lại được; làm thêm sau đó chỉ tính là luyện tập.

Chỉ lượt làm **nộp sau khi bài được giao** mới dùng được để nộp bài tập (lượt cũ hơn trả `4001`).

## 7. Ảnh hưởng tới các màn khác

- Hồ sơ năng lực, điểm kỹ năng: Đọc / Nghe / Ngữ pháp đổi sau mỗi lượt nộp, nguồn chuyển từ "Theo placement" sang luyện tập (`source = PRACTICE`).
- Thời gian học, tiến bộ theo ngày, mốc 60/80 điểm: tính cả bài luyện. Không cần đổi gì ở app.

## 8. Mã lỗi

| `code` | HTTP | Khi nào | App xử lý |
|---|---|---|---|
| `9201` | 404 | Bài không tồn tại | Quay về danh sách |
| `9202` | 409 | Bài chưa xuất bản hoặc đã ẩn (khi bắt đầu) | Báo "Bài không còn khả dụng", tải lại danh sách |
| `9205` | 404 | Lượt làm không tồn tại / không phải của học viên / chưa nộp (khi xem lại) | Quay về danh sách |
| `9208` | 409 | Bài đã đổi trong lúc làm (khi nộp) | Mục 3.5 |
| `4001` | 400 | `itemId` lạ hoặc lặp; `answer` > 500 ký tự; nộp bài tập bằng lượt không hợp lệ | Lỗi app, ghi log |

## 9. Checklist

- Không lưu đáp án đúng ở client trước khi nộp (API không trả).
- Bài Nghe: đếm và gửi `listenCount`; không hiện kịch bản trước khi nộp.
- Mất mạng khi nộp: gửi lại cùng request, không tạo lượt mới.
- Xử lý `9208` bằng cách bắt đầu lại, không retry nộp.
- Mở bài từ lộ trình (`READING`/`LISTENING`/`GRAMMAR`) gọi `GET /skill-exercises/{id}/current` trước khi `POST /attempts`.
- `route = SKILL_EXERCISE` trong Kế hoạch hôm nay mở đúng bài.
