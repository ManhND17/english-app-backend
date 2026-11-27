# Module 5 – Luyện Nghe, Đọc, Ngữ pháp · Thiết kế

> Đặc tả (làm gì): [skill_practice_spec.md](skill_practice_spec.md) · **Thiết kế** (tài liệu này: làm thế nào)
> Liên quan: [adaptive_learning_design.md](../adaptive_learning/adaptive_learning_design.md) (luồng sự kiện, Learner Model, Today Plan), [post_mvp_progress_milestones_design.md](../adaptive_learning/post_mvp_progress_milestones_design.md) (F6, F7).
> Các con số (độ tin cậy, thời lượng, giới hạn) là **mặc định**, đặt trong config để chỉnh mà không sửa code.

**Quyết định đã chốt (17/10/2026):** nội dung do AI sinh **hoặc** Admin thêm tay, Admin duyệt trước khi xuất bản; bài luyện **không** giới hạn theo gói; **không** làm kỹ năng Viết.

---

## 1. Kiến trúc

```text
 Admin ──► SkillExerciseAdminService ──► AiTextService (Gemini) ──► ExerciseContentValidator
              │                     └──► AzureTtsService (Nghe) ──► CloudinaryService
              ▼
      skill_exercises (DRAFT → PUBLISHED → ARCHIVED) + skill_exercise_items
              │
 Học viên ──► SkillExerciseService: bắt đầu → nộp → ExerciseGrader
              │  CÙNG transaction: lưu lượt làm + LearningActivityEvents.skillExerciseCompleted(...)
              ▼
      learning_events (SKILL_EXERCISE_COMPLETED)
              │  worker hiện có, thứ tự consumer không đổi
              ▼
  LearnerModel (READING/LISTENING/GRAMMAR) → StudyTime → ProgressSnapshot → Milestones → PlanCache
              ▼
  Hồ sơ năng lực · Thời gian học · Tiến bộ theo ngày · Mốc kỹ năng · Kế hoạch hôm nay (nguồn mới)
```

Luyện nói **không** cập nhật điểm Ngữ pháp (mục 8); Ngữ pháp chỉ có điểm luyện tập từ bài luyện Ngữ pháp.

**Nguyên tắc**
1. Không dùng AI lúc học viên làm bài và lúc chấm; AI chỉ dùng khi Admin sinh nội dung.
2. Đáp án không bao giờ rời server trước khi nộp.
3. Mỗi lượt nộp ghi **đúng một** sự kiện học tập, cùng transaction với lượt làm (outbox như các module khác).
4. Bài đã xuất bản không sửa trực tiếp được (mục 5.3), để lượt làm đang dở và lịch sử luôn khớp nội dung.

## 2. Cấu trúc code

| Package / file | Nội dung |
|---|---|
| `entity/practice/` | `SkillExercise`, `SkillExerciseItem`, `SkillExerciseAttempt`, `GrammarPoint` |
| `entity/enums/` | `PracticeSkill` (`READING`, `LISTENING`, `GRAMMAR`), `ExerciseStatus` (`DRAFT`, `PUBLISHED`, `ARCHIVED`), `ExerciseItemType`, `AttemptStatus` (`IN_PROGRESS`, `SUBMITTED`) |
| `repository/practice/` | Repository cho 4 entity |
| `service/practice/SkillExerciseService` | Học viên: danh sách, bắt đầu, nộp, lịch sử |
| `service/practice/ExerciseGrader` | Chấm từng dạng câu (mục 6); thuần Java, không truy cập DB |
| `service/practice/SkillExerciseAdminService` | Admin: CRUD, sinh bằng AI, xuất bản, ẩn, tạo phiên bản mới |
| `service/practice/ExerciseContentValidator` | Kiểm tra trước khi lưu bản nháp do AI sinh và trước khi xuất bản (mục 5.2) |
| `service/practice/ListeningAudioService` | Sinh audio bài Nghe (mục 5.4) |
| `controller/SkillExerciseController`, `AdminSkillExerciseController` | API (đặc tả mục 10) |
| `service/adaptive/recommendation/SkillExerciseCandidateSource` | Nguồn đề xuất mới cho Kế hoạch hôm nay (mục 9.4) |
| Sửa | `LearningActivityEvents`, `LearnerProfileService.observation`, `StudyTimeConsumer`, `TodayPlanCompletionService`, `TodayPlanInvalidationConsumer`, `AssignmentReferenceService`, `AssignmentSubmissionService`, `AccountDataPurgeService`, `AiTextService` (thêm hàm sinh bài) |

Dùng lại: `MinigameQuestions.isCorrect` và cách chuẩn hóa chữ của nó (chấm câu điền), `CloudinaryService` + `StorageLifecycleService` (audio), quy trình nháp → duyệt của `VocabularyGenerationService`.

## 3. Dữ liệu

Chi tiết bảng, cột, ràng buộc, index và script migration ở **[skill_practice_database.md](skill_practice_database.md)** (bản chính thức). Tóm tắt các điểm thêm so với phác thảo trong đặc tả mục 9:

| Bổ sung | Lý do |
|---|---|
| `skill_exercises.version SMALLINT NOT NULL DEFAULT 1`, `previous_version_id BIGINT NULL` | Sửa bài đã xuất bản bằng cách tạo phiên bản mới (mục 5.3) |
| `skill_exercises.estimated_minutes SMALLINT NOT NULL` | Dùng cho Kế hoạch hôm nay và thời gian học ước tính |
| `skill_exercises.lock_version BIGINT NOT NULL DEFAULT 0` | Optimistic locking, không để hai Admin âm thầm ghi đè cùng bản nháp |
| `skill_exercises.published_by BIGINT NULL` | Audit Admin đã duyệt và xuất bản đúng phiên bản này |
| Unique partial index trên `previous_version_id` | Một phiên bản chỉ có tối đa một bản kế tiếp, lịch sử không bị phân nhánh |
| `skill_exercise_attempts.attempt_no SMALLINT NOT NULL` | Lần làm thứ mấy của học viên với bài này (dùng cho độ tin cậy) |
| `skill_exercise_attempts.duration_seconds INT` | Thời gian làm bài đo trên server |
| `skill_exercise_attempts.repeat_within_24h BOOLEAN` | Tính lúc nộp, dùng cho độ tin cậy (mục 7) |
| `skill_exercises.origin` (`AI` / `MANUAL`) | Phân biệt bài AI sinh và Admin thêm tay |
| Bảng `skill_exercise_attempt_answers` thay cho cột JSONB `answers` | Thống kê câu hay sai, chủ điểm yếu bằng `GROUP BY` |

**Migration** (số kế tiếp lúc làm):
1. Bảng `grammar_points` + dữ liệu mẫu ~30 chủ điểm A1–B2.
2. Bảng `skill_exercises`, `skill_exercise_items`, `skill_exercise_attempts`.
3. Mở rộng ràng buộc hiện có:
   - `today_plan_items.ck_today_plan_item_type`: thêm `SKILL_EXERCISE` (ràng buộc kỹ năng đã có sẵn `READING`, `LISTENING`, `GRAMMAR`).
   - `assignments.assignments_module_type_check`: thêm `READING`, `LISTENING`, `GRAMMAR`.

`learning_events.event_type` và `source` không có ràng buộc CHECK, nên chỉ cần thêm giá trị vào enum Java: `LearningEventType.SKILL_EXERCISE_COMPLETED`, `LearningEventSource.SKILL_EXERCISE_ATTEMPT`.

### 3.1 JSON của câu hỏi

| `item_type` | `prompt` | `options` | `expected_answer` | Học viên gửi |
|---|---|---|---|---|
| `MULTIPLE_CHOICE` | `{ "question": "..." }` | `[{ "key": "A", "text": "..." }, …]` (4) | `"B"` | `"B"` |
| `TRUE_FALSE_NG` | `{ "statement": "..." }` | – | `"TRUE"` / `"FALSE"` / `"NOT_GIVEN"` (Đọc); Nghe chỉ `TRUE`/`FALSE`; Ngữ pháp không dùng dạng này | `"FALSE"` |
| `FILL_BLANK` | `{ "sentence": "She ___ to work by bus.", "hint": "(go)" }` | – | `"goes"`; `accepted_answers`: `["goes"]` | `"goes"` |
| `MATCHING` | `{ "left": [{ "key": "1", "text": "..." }], "right": [{ "key": "a", "text": "..." }] }` | – | `"1-c,2-a,3-b"` | `"1-c,2-a,3-b"` |
| `ERROR_CORRECTION` | `{ "sentence": "He don't like coffee." }` | – | `"doesn't"` (từ/cụm đúng thay chỗ sai); `accepted_answers`: `["does not"]` | `"doesn't"` |
| `ORDERING` | `{ "tokens": ["usually", "I", "at", "7", "get up"] }` | – | `"I usually get up at 7"` | Chuỗi các token theo thứ tự |

`explanation_vi` cho mọi dạng. Bài Đọc dùng `passage` của bài; câu `FILL_BLANK` của bài Đọc có thể trỏ tới chỗ trống trong đoạn bằng `prompt.blankIndex`.

## 4. Luồng làm bài

### 4.1 Bắt đầu: `POST /skill-exercises/{id}/attempts`

1. Bài phải `PUBLISHED`, nếu không trả `EXERCISE_NOT_AVAILABLE`. Ngoại lệ: bài `ARCHIVED` mở được khi học viên đi qua bài tập giáo viên đang trỏ tới đúng bài đó (mục 10).
2. Có lượt `IN_PROGRESS` của học viên cho bài này (`uk_attempt_open`) thì trả lại lượt đó (idempotent). Lượt dở của phiên bản cũ là một `exercise_id` khác nên không chặn lượt mới; job dọn dẹp xóa nó sau 24 giờ.
3. Tạo lượt mới: `attempt_no = số lượt đã SUBMITTED + 1`, `started_at = now`.
4. Trả ngữ liệu và câu hỏi **không** có `expected_answer`, `accepted_answers`, `explanation_vi`; bài Nghe không có `transcript`.
5. Hai request đồng thời: khóa dòng `users` của học viên (`findByIdForUpdate`, như mini-game) trước khi tìm lượt đang mở, nên request thứ hai đợi rồi nhận lại lượt của request đầu. Không bắt `DataIntegrityViolationException`: trên PostgreSQL lỗi ràng buộc làm hỏng cả transaction, không đọc lại được. `uk_skill_attempt_open` giữ làm lớp chặn cuối.

Danh sách bài (`GET /skill-exercises`) không tự lọc theo CEFR: khi có `skill`, bài ở CEFR hiện tại của học viên trong kỹ năng đó xếp trước, các CEFR khác vẫn hiện (học viên vẫn xem được bài dễ hơn hoặc khó hơn).

### 4.2 Nộp: `POST /skill-exercises/attempts/{attemptId}/submit`

Trong **một transaction**:
1. Khóa dòng lượt làm (`PESSIMISTIC_WRITE`). Không phải của học viên thì trả `ATTEMPT_NOT_FOUND`; đã `SUBMITTED` thì trả lại kết quả cũ (nộp hai lần không ghi thêm sự kiện).
2. Bài của lượt đã `ARCHIVED` (có phiên bản mới thay hoặc Admin đã ẩn) và lượt không đi qua bài tập giáo viên thì trả `EXERCISE_CHANGED` (409), client bắt đầu lại với bài đang xuất bản. Phát hiện bằng `status`, không bằng `version`: mỗi phiên bản là một dòng riêng và dòng cũ không bao giờ bị sửa, nên `version` của bài mà lượt trỏ tới không bao giờ đổi (mục 5.3).
3. Chấm (mục 6). Câu bỏ trống tính là sai. `itemId` lạ hoặc trùng thì trả `INVALID_REQUEST`.
4. `duration_seconds = min(now − started_at, 1800)`.
5. Lưu `score`, `correct_count`, `total_count`, `listen_count`, `repeat_within_24h`, `status = SUBMITTED`, `submitted_at`; ghi từng câu trả lời vào `skill_exercise_attempt_answers` (đúng/sai từng câu).
6. `learningActivityEvents.skillExerciseCompleted(attempt)` (mục 9.1).
7. Trả: điểm, từng câu (đáp án đã chọn, đúng/sai, đáp án đúng, giải thích), `transcript` (bài Nghe).

Lượt `IN_PROGRESS` quá 24 giờ được xóa bởi job dọn dẹp hằng ngày.

## 5. Nội dung

### 5.1 Sinh bằng AI: `POST /admin/skill-exercises/generate`

- Đầu vào: `skill`, `cefr`, `topicId` (Đọc, Nghe) hoặc `grammarPointId` (Ngữ pháp), `count` (1–3).
- Mỗi bài một lời gọi `AiTextService.generateSkillExercise(...)`, chạy song song trên virtual thread như `VocabularyGenerationService`; tối đa 3 bài mỗi request để request xong trong ~60 giây.
- Prompt yêu cầu **trả đúng JSON** theo schema (ngữ liệu, danh sách câu theo mục 3.1, `explanationVi`, `estimatedMinutes`) và nêu ràng buộc theo CEFR: độ dài đoạn (A1 ≈ 80 từ … C1 ≈ 350), độ dài kịch bản Nghe (30–120 giây ≈ 75–300 từ), số câu 5–8, các dạng câu được phép cho từng kỹ năng (đặc tả mục 3).
- Kết quả qua `ExerciseContentValidator` (mục 5.2). Lỗi thì gọi lại **một lần**, kèm danh sách lỗi trong prompt; vẫn lỗi thì bỏ bài đó và báo trong phản hồi (`generated`, `failed: [{ reason }]`). Không lưu bài lỗi.
- Bài hợp lệ lưu ở `DRAFT`, `created_by = admin`. Với bài Nghe, PR4 sinh audio sau khi mọi draft hợp lệ đã được lưu; lỗi audio không làm mất bài và Admin có thể bấm "Sinh lại audio".
- Admin thêm tay: cùng API tạo/sửa, cùng bộ kiểm tra khi xuất bản.

#### 5.1.1 Contract đã triển khai ở PR3

Request:

```json
{
  "skill": "READING",
  "cefr": "A2",
  "topicId": 3,
  "grammarPointId": null,
  "count": 3
}
```

- `READING`/`LISTENING` nhận đúng `topicId`; `GRAMMAR` nhận đúng `grammarPointId`, và CEFR phải khớp danh mục ngữ pháp.
- Chỉ hỗ trợ A1–C1 và 1–3 bài mỗi request. Server kiểm tra target trước khi gọi Gemini để không tốn request vô ích.
- Các lời gọi Gemini chạy song song; mỗi bài sai schema hoặc sai validator được sinh lại đúng một lần. Thao tác lưu chạy tuần tự trên request thread để giữ đúng Admin trong `createdBy`.
- Quy tắc Ngữ pháp trong bản nháp luôn lấy từ `grammar_points.summary_vi` đã kiểm duyệt, không tin phần quy tắc do AI tự viết.
- PR3 sinh `transcript` cho bài Nghe. Từ PR4, backend tự sinh và gắn `audioUrl`/`audioDurationSeconds`; nếu audio lỗi thì hai trường vẫn rỗng và validator không cho xuất bản cho đến khi Admin retry thành công.

Response `200 OK` hỗ trợ thành công một phần (kể cả khi không variant nào vượt qua kiểm tra):

```json
{
  "success": true,
  "data": {
    "requestedCount": 3,
    "generatedCount": 2,
    "failedCount": 1,
    "generated": [{ "id": 123, "status": "DRAFT", "origin": "AI" }],
    "failed": [{
      "variant": 3,
      "reasonCode": "AI_CONTENT_INVALID",
      "reason": "Nội dung AI không vượt qua kiểm tra chất lượng sau 2 lần thử",
      "validationErrors": []
    }],
    "warnings": [{
      "variant": 2,
      "exerciseId": 123,
      "code": "LISTENING_AUDIO_FAILED",
      "message": "Đã lưu bản nháp nhưng chưa sinh được audio; Admin có thể thử lại"
    }]
  }
}
```

`generated` luôn là các dòng `DRAFT`, `origin=AI`. Lỗi riêng của một variant không rollback các variant hợp lệ; lỗi DB khi lưu không bị che thành lỗi AI. `warnings` chỉ báo lỗi hậu xử lý không làm mất draft (hiện là audio Listening); `failedCount` chỉ đếm variant không tạo được draft.

### 5.2 Kiểm tra nội dung (`ExerciseContentValidator`)

| Kiểm tra | Khi lưu bản AI | Khi xuất bản |
|---|---|---|
| 5–8 câu, `position` liên tục từ 1 | ✓ | ✓ |
| Dạng câu được phép cho kỹ năng | ✓ | ✓ |
| `MULTIPLE_CHOICE`: đúng 4 lựa chọn, khóa A–D, `expected_answer` là một khóa, không có hai lựa chọn trùng chữ | ✓ | ✓ |
| `FILL_BLANK`: câu có đúng một `___`; đáp án không rỗng | ✓ | ✓ |
| `ORDERING`: các token ghép lại đúng `expected_answer` | ✓ | ✓ |
| `MATCHING`: mỗi khóa trái ghép đúng một khóa phải | ✓ | ✓ |
| Đọc: số từ của đoạn trong khoảng của CEFR (±30%) | ✓ | ✓ |
| Ngữ pháp: có `grammar_point_id`, `passage` (tóm tắt quy tắc) không rỗng | ✓ | ✓ |
| Nghe: có `audio_url`, `audio_duration_s` trong khoảng 30–120 giây | – | ✓ |
| Nghe: transcript có 75–300 từ | ✓ | ✓ |
| Mọi câu có `explanation_vi` | cảnh báo | ✓ |

Mốc số từ dùng để kiểm tra bài Đọc là A1=80, A2=120, B1=180, B2=250, C1=350; khoảng hợp lệ bằng ±30% quanh mốc. `DRAFT` thủ công dùng cùng kiểm tra cấu trúc như bản AI để không lưu dữ liệu sai schema; thiếu giải thích vẫn lưu được nhưng xuất hiện trong `warnings`. Response chi tiết luôn trả `publishValidation` để Web Admin biết chính xác bài còn thiếu gì trước khi bấm xuất bản.

### 5.3 Vòng đời và phiên bản

```
DRAFT ──(xuất bản, qua kiểm tra)──► PUBLISHED ──(ẩn)──► ARCHIVED
  ▲                                     │
  └──(Admin "Sửa"): tạo DRAFT mới, version + 1, previous_version_id = bài cũ
                                        │ xuất bản bản mới: bản cũ tự chuyển ARCHIVED
```

- Chỉ sửa trực tiếp được bài `DRAFT`.
- Sửa bài `PUBLISHED` = tạo bản sao `DRAFT` (phiên bản mới). Khi bản mới được xuất bản, bản cũ chuyển `ARCHIVED`. Bài tập giáo viên đang trỏ tới bản cũ vẫn làm được bản cũ cho tới khi hết hạn (mục 10).
- Bài `ARCHIVED` không hiện trong danh sách học viên, nhưng lịch sử lượt làm vẫn đọc được.
- Xóa: chỉ bài `DRAFT` chưa từng xuất bản.

Phía học viên dựa vào hai điều sau để phát hiện bài đã đổi khi đang làm (mục 4.2 bước 2), nên phía Admin phải giữ đúng:
- Xuất bản bản mới và chuyển bản trước (`previous_version_id`) sang `ARCHIVED` trong **cùng transaction**. Nếu không, có lúc hai bản cùng `PUBLISHED`: học viên thấy bài trùng và lượt đang làm bản cũ không bị báo `EXERCISE_CHANGED`.
- Không sửa nội dung (`passage`, `transcript`, câu hỏi, đáp án, giải thích) của dòng `PUBLISHED` hoặc `ARCHIVED`, kể cả qua API sửa câu hỏi. Lượt đang làm và lịch sử chấm dựa vào nội dung dòng cũ đứng yên.

Ví dụ: 9h00 học viên bắt đầu bài 12 (version 1). 9h05 Admin xuất bản bài 20 (version 2, `previous_version_id = 12`), bài 12 thành `ARCHIVED`. 9h10 học viên nộp lượt của bài 12 → `EXERCISE_CHANGED`; app bắt đầu lại và nhận bài 20.

#### 5.3.1 Contract Admin CRUD thủ công (PR2)

- `GET /api/v1/admin/skill-exercises`: lọc `skill`, `cefrLevel`, `status`, `topicId`, `grammarPointId`, `keyword`, có phân trang.
- `GET /api/v1/admin/skill-exercises/{id}`: trả toàn bộ câu hỏi, audit/version và `publishValidation`.
- `POST /api/v1/admin/skill-exercises`: tạo `DRAFT`, server cố định `origin=MANUAL`, `version=1`, `createdBy` là Admin đang đăng nhập.
- `PUT /api/v1/admin/skill-exercises/{id}`: body gửi lại toàn bộ aggregate và `lockVersion`. Với `DRAFT`, thay nội dung và câu hỏi trong một transaction; với `PUBLISHED`, tạo successor `DRAFT` có `version+1` và `previousVersionId`; với `ARCHIVED`, trả `EXERCISE_NOT_EDITABLE`.
- `DELETE /api/v1/admin/skill-exercises/{id}`: chỉ xóa `DRAFT`.
- `POST /api/v1/admin/skill-exercises/{id}/publish`: validate nghiêm ngặt; nếu có bản trước đang `PUBLISHED`, archive bản trước và publish bản mới trong cùng transaction.
- `POST /api/v1/admin/skill-exercises/{id}/archive`: chỉ ẩn bản `PUBLISHED`; gọi lại với bản đã `ARCHIVED` là idempotent.

Body create/update chứa `skill`, `cefrLevel`, đúng một trong `topicId`/`grammarPointId`, `title`, `passage` hoặc `transcript`, `estimatedMinutes`, `lockVersion` (chỉ update) và `items`. Client không được gửi `audioUrl`, `audioDurationSeconds`, `status`, `origin`, `version`, `createdBy`, `publishedBy`: các trường audio/lifecycle/audit do server sở hữu.

### 5.4 Audio bài Nghe (`ListeningAudioService`)

- Kịch bản lưu trong `transcript` theo dòng `A: ...` / `B: ...` (hội thoại) hoặc văn bản thường (độc thoại).
- Dựng **một** SSML với nhiều thẻ `<voice>`: A dùng `AzureTtsService.VOICE_MALE_US`, B dùng `VOICE_FEMALE_US`, nghỉ 400 ms giữa các lượt (`<break>`); gọi Azure một lần, nhận MP3. Thêm hàm `AzureTtsService.synthesizeSsml(String ssml)` (hiện chỉ có hàm cho một từ và một âm).
- Escape toàn bộ nội dung trước khi đưa vào SSML; hội thoại không được trộn dòng có nhãn A/B với dòng không nhãn. MP3 phải có MIME hợp lệ trước khi upload.
- Tải lên Cloudinary dưới `resource_type=video`; thời lượng lấy từ metadata Cloudinary và phải nằm trong 30–120 giây, không dùng ước lượng từ số từ.
- File mới được ghi vào `stored_files` ở trạng thái `PENDING`. Backend khóa bài `DRAFT`, kiểm tra transcript vẫn đúng với transcript đã dùng để sinh, gắn URL/thời lượng trong transaction rồi mới kích hoạt file. Nếu request chết ở giữa, job cleanup sau một giờ sẽ kích hoạt file đang được bài tham chiếu hoặc xóa file mồ côi.
- `POST /api/v1/admin/skill-exercises/{id}/audio` sinh hoặc sinh lại audio cho bài Listening `DRAFT`. Bài sai cấu trúc bị chặn trước khi gọi dịch vụ trả phí.
- Khi transcript của draft đổi, backend xóa liên kết audio cũ ngay trong transaction và đưa file cũ vào hàng đợi cleanup. Xóa draft cũng đưa audio của nó vào hàng đợi; không xóa đồng bộ trong transaction DB.
- Sau khi Gemini lưu tất cả draft hợp lệ, các bài Listening sinh audio song song. Lỗi Azure/Cloudinary được trả ở `warnings` và không rollback draft, để Admin có thể sửa transcript hoặc retry `/audio`.

## 6. Chấm điểm (`ExerciseGrader`)

| Dạng | Chuẩn hóa | Đúng khi |
|---|---|---|
| `MULTIPLE_CHOICE`, `TRUE_FALSE_NG` | `trim`, viết hoa | bằng `expected_answer` |
| `FILL_BLANK`, `ERROR_CORRECTION` | như `MinigameQuestions.isCorrect` (bỏ hoa thường, khoảng trắng thừa, dấu nháy cong), thêm: bỏ dấu chấm cuối | bằng `expected_answer` hoặc một phần tử của `accepted_answers` |
| `ORDERING` | như trên, gộp khoảng trắng | bằng `expected_answer` |
| `MATCHING` | tách theo `,`, sắp xếp các cặp | tập cặp bằng tập cặp đúng (sai một cặp là sai cả câu) |

`score = round(correct / total × 100)`.

## 7. Độ tin cậy của một lượt làm

Dùng cho Learner Model (mục 9.2):

```
reliability = base × min(1, total / 8) × repeatFactor × listenFactor
  base         = adaptive.learner.skill-exercise-reliability (mặc định 0,8)
  repeatFactor = 0,5 nếu đã có lượt SUBMITTED của cùng bài trong 24 giờ trước; ngược lại 1
  listenFactor = 0,5 nếu bài Nghe có listen_count > maxListens (practice.max-listens, mặc định 2); ngược lại 1
```

Ví dụ: bài Đọc 6 câu, làm lần đầu: 0,8 × 0,75 = 0,6. Làm lại sau 1 giờ: 0,3.

Mức 0,8 đặt giữa phát âm (0,6) và luyện nói (1,0): bài nhiều câu, chấm khách quan, nhưng có thể đoán trắc nghiệm.

## 8. Ngữ pháp từ luyện nói: không làm

Đã bỏ (19/10/2026), lý do ở [Đặc tả mục 6](skill_practice_spec.md): số lỗi AI bắt trên transcript nhận dạng giọng nói lẫn lỗi nhận dạng, đổi theo CEFR và prompt, và thưởng cho câu trả lời ngắn. `SPEAKING_SESSION_EVALUATED` giữ nguyên: chỉ một quan sát kỹ năng Nói; `LearnerProfileService.applyPractice` vẫn xử lý một quan sát mỗi sự kiện.

## 9. Tích hợp học thích ứng

### 9.1 Sự kiện

```java
learningActivityEvents.skillExerciseCompleted(attempt);
// eventType       = SKILL_EXERCISE_COMPLETED
// source          = SKILL_EXERCISE_ATTEMPT, sourceReference = attemptId   (unique → không ghi trùng)
// skill           = READING | LISTENING | GRAMMAR
// score           = attempt.score
// durationSeconds = attempt.durationSeconds, durationSource = MEASURED
// occurredAt      = attempt.submittedAt
// payload         = { exerciseId, exerciseVersion, title, skill, cefr, correctCount, totalCount,
//                     attemptNo, repeatWithin24h, topicId | grammarPointId,
//                     listenCount, maxListens (chỉ bài Nghe) }
```

`repeatWithin24h` tính lúc nộp và ghi vào payload, để consumer không phải truy vấn lại và kết quả không đổi khi xử lý lại sự kiện.

### 9.2 Learner Model

- `LearnerModelConsumer.PRACTICE_EVENTS`: thêm `SKILL_EXERCISE_COMPLETED`.
- `observation(...)`: map sang `LearnerSkill.READING`, `LISTENING`, `GRAMMAR`; `score` của sự kiện; độ tin cậy theo mục 7.
- Công thức cập nhật giữ nguyên: `mastery += alpha × reliability × (score − mastery)`, `alpha = 0,2`. Lần đầu luyện, kỹ năng chuyển `source` từ `PLACEMENT` sang `PRACTICE`. Lúc đó điểm placement là điểm khởi đầu (đã có trong `learner_skill_states`), không bị thay bằng điểm của lượt đầu.

> Lưu ý: code hiện tại đặt `mastery = score` khi `mastery` đang `null`. Kỹ năng Đọc/Nghe/Ngữ pháp đã có điểm placement nên không rơi vào trường hợp này; học viên chưa làm placement thì `findOrBootstrapProfile` không tạo hồ sơ và sự kiện chỉ cập nhật thời gian học.

### 9.3 Thời gian học, tiến bộ, mốc, lộ trình

- `StudyTimeConsumer.SUPPORTED_EVENTS`: thêm sự kiện mới; dùng `durationSeconds` đo được (đã giới hạn 30 phút, và `max-seconds-per-activity` 15 phút áp tiếp). Ước tính khi thiếu: `adaptive.study-time.skill-exercise-seconds` (mặc định 300).
- Tiến bộ theo ngày (F6), mốc kỹ năng 60/80 (F7): logic không đổi (đều lọc `source = PRACTICE`, kỹ năng chuyển sang `PRACTICE` ở lượt đầu), nhưng `ProgressSnapshotConsumer` và `MilestoneConsumer` chọn sự kiện theo danh sách loại, nên phải **thêm `SKILL_EXERCISE_COMPLETED` vào danh sách** của hai consumer này.
- Dòng hoạt động của học viên trên trang giáo viên (`StudentActivityService`): tiêu đề lấy từ `payload.title`.
- `RoadmapProgressConsumer.SUPPORTED_EVENTS`: thêm `SKILL_EXERCISE_COMPLETED` để tính lại tiến độ cho các module lộ trình loại `READING`, `LISTENING`, `GRAMMAR` (`ROADMAP_SCHEMA_VERSION = 3`). Một `exerciseId` trong snapshot của module được tính là hoàn thành khi học viên có lượt `SUBMITTED` trên chính phiên bản đó hoặc bất kỳ phiên bản kế tiếp nào trong chuỗi `previous_version_id` (`SkillExerciseAttemptRepository.findSubmittedLineageRootIds`). Khi mở bài từ lộ trình, app gọi `GET /api/v1/skill-exercises/{id}/current` để lấy `currentExerciseId` đang `PUBLISHED` mới nhất trước khi bắt đầu lượt làm.
- `TodayPlanInvalidationConsumer.SUPPORTED`: thêm sự kiện mới để Kế hoạch hôm nay tính lại.

### 9.4 Kế hoạch hôm nay: `SkillExerciseCandidateSource`

Với mỗi kỹ năng `READING`, `LISTENING`, `GRAMMAR`:

1. **Có tạo đề xuất không?** Có khi kỹ năng **yếu** (`mastery < 60`) **hoặc** nằm trong `survey.focusSkills` (`CandidateSupport.goalFocus`). Không thì bỏ qua.
2. **Chọn bài:** bài `PUBLISHED` của kỹ năng đó, CEFR = CEFR hiện tại của kỹ năng (lấy từ placement; nếu không có thì CEFR chung của hồ sơ), học viên **chưa nộp trong 7 ngày**; ưu tiên chủ đề của tuần lộ trình hiện tại (Đọc, Nghe), hoặc chủ điểm ngữ pháp chưa làm lần nào; **bỏ qua các `exerciseId` đã nằm trong module lộ trình của tuần hiện tại** để tránh trùng với `RoadmapCandidateSource`. Hết bài cùng CEFR: kỹ năng **yếu** lấy CEFR thấp hơn một bậc (củng cố); kỹ năng chỉ nằm trong **mục tiêu** (đã ≥ 60) lấy CEFR cao hơn một bậc (tối đa C1), vì bài dễ hơn không còn giúp tiến bộ. Hướng đó cũng hết bài thì không đề xuất.
3. **Ứng viên:**

| Trường | Giá trị |
|---|---|
| `type` | `SKILL_EXERCISE` |
| `title` | Tiêu đề bài |
| `target` / `navigation` | `{ "exerciseId": … }` / `{ "route": "SKILL_EXERCISE", "exerciseId": … }` |
| `reasonCode` | `WEAK_SKILL` nếu yếu, ngược lại `GOAL_FOCUS` |
| `estimatedMinutes` | `skill_exercises.estimated_minutes` |
| `totalUnits` | 1 |
| `weakness` | `CandidateSupport.weakness(context, skill)` |
| `goalRelevance` | 1 nếu nằm trong mục tiêu, ngược lại 0 |
| `roadmapRelevance` | 1 nếu chủ đề trùng tuần lộ trình hiện tại, ngược lại 0 |
| `dueUrgency`, `freshness` | 0, 1 |
| `priority` | `null` (chỉ bài tập sắp hạn hoặc quá hạn mới là P0/P1) |

Tối đa **một** ứng viên mỗi kỹ năng, để kế hoạch không bị lấn bởi một loại.

- `TodayPlanCompletionService.completedUnits`: thêm `case SKILL_EXERCISE`: 1 nếu có lượt `SUBMITTED` của `exerciseId` từ lúc tạo mục kế hoạch, ngược lại 0.
- `RecommendationScorer` giữ nguyên trọng số; giới hạn số mục `SKILL_EXERCISE` trong một kế hoạch là 2 (như `PRONUNCIATION`, `ASSIGNMENT`), để học viên yếu cả ba kỹ năng vẫn được hai bài khác kỹ năng thay vì một.
- "Chủ đề tuần lộ trình hiện tại" = `topicId` của các module trong tuần `currentWeek` của `RoadmapProgressResponse`.
- Tăng `adaptive.recommendation.rules-version` (2026-10-21.1) để các kế hoạch hôm nay đã tạo được dựng lại với nguồn mới.
- `TodayPlanCompletionService.hasLearningActivitySince` tính cả lượt nộp bài luyện (dùng cho quy tắc giữ chuỗi ngày học).

## 10. Bài tập giáo viên giao

- `ModuleType`: thêm `READING`, `LISTENING`, `GRAMMAR`; `ref_id = exercise_id`.
- `AssignmentReferenceService.validateTarget`: bài phải `PUBLISHED`, kỹ năng khớp `moduleType`. Bài tập lưu **id của phiên bản** lúc giao, nên học viên làm đúng phiên bản giáo viên đã chọn kể cả khi bài sau đó có phiên bản mới.
- Bản `ARCHIVED` vẫn mở và nộp được khi bài đó đang được giao cho học viên (`AssignmentRepository.isSkillExerciseAssigned`: bài tập thuộc khóa học đang hoạt động mà học viên `ACTIVE`). API học viên **không** cần tham số thêm: app gọi `POST /skill-exercises/{refId}/attempts` như bài thường.
- `AssignmentReferenceService.validateResult`: `resultId = attemptId`; lượt phải của học viên, `SUBMITTED`, cùng `exercise_id` của bài tập, `submitted_at` sau thời điểm giao bài (`content_updated_at`, thiếu thì `created_at`).
- **Chấm tự động** trong `AssignmentSubmissionService.submit`: với ba `moduleType` mới, sau khi lưu bài nộp, đặt `status = GRADED`, `score = attempt.score`, tăng `grading_revision`. Không ghi `resultSnapshot` (cột đó dành cho danh sách từ của bài Từ vựng): lượt làm đã nộp không bao giờ đổi, nên `describeResult` đọc thẳng lượt làm và trả `skillExerciseResult` (đúng/sai, đáp án, giải thích từng câu). Thông báo cho giáo viên vẫn ghi "Bài nộp trễ" nếu nộp sau hạn. Giáo viên vẫn thêm nhận xét được (sửa nhận xét không đổi điểm, trừ khi giáo viên chủ động sửa điểm). Ghi sự kiện `ASSIGNMENT_GRADED` như khi giáo viên chấm.
- API giáo viên: `GET /api/v1/teacher/skill-exercises` (bài `PUBLISHED` để chọn khi giao); `GET /api/v1/teacher/students/{id}/skill-exercises` (theo kỹ năng: số lượt, số bài, điểm trung bình), `.../skill-exercises/attempts` (lịch sử), `.../skill-exercises/attempts/{attemptId}` (chi tiết một lượt).
- Nộp lại: chỉ khi bài nộp chưa `GRADED` như quy tắc hiện tại. Vì bài mới tự `GRADED` ngay, học viên **chỉ nộp được một lần**; lượt làm thêm sau đó vẫn tính vào luyện tập, không vào bài tập.

## 11. Bảo mật và phân quyền

| API | Quyền |
|---|---|
| `/api/v1/skill-exercises/**` | `STUDENT`; lượt làm chỉ của chính học viên |
| `/api/v1/admin/skill-exercises/**`, sinh AI, sinh audio | `ADMIN` |
| `/api/v1/teacher/students/{id}/skill-exercises` | `TEACHER`, `ADMIN`, qua `CourseAccessService.requireStudentViewer` |
| Giao bài tập | Như bài tập hiện có (`requireCourseTeacher`) |

Học viên không bao giờ nhận `expected_answer`, `accepted_answers`, `explanation_vi`, `transcript` trước khi nộp. Response DTO tách riêng cho "đang làm" và "kết quả", không dùng chung entity.

## 12. Cấu hình

```yaml
adaptive:
  learner:
    skill-exercise-reliability: ${ADAPTIVE_LEARNER_SKILL_EXERCISE_RELIABILITY:0.8}
  study-time:
    skill-exercise-seconds: ${ADAPTIVE_STUDY_TIME_SKILL_EXERCISE_SECONDS:300}
practice:
  max-attempt-seconds: 1800
  open-attempt-ttl-hours: 24
  repeat-window-hours: 24
  max-listens: 2
  ai-generate-max-count: 3
```

## 13. Mã lỗi mới

`EXERCISE_NOT_FOUND`, `EXERCISE_NOT_AVAILABLE` (không `PUBLISHED` và không được truy cập qua một lượt/bài tập hợp lệ), `EXERCISE_CHANGED` (409, phiên bản của lượt làm đã bị `ARCHIVED`), `EXERCISE_INVALID_CONTENT` (kèm danh sách lỗi kiểm tra), `EXERCISE_NOT_EDITABLE`, `EXERCISE_EDIT_CONFLICT` (stale `lockVersion`), `EXERCISE_VERSION_ALREADY_EXISTS` (đã có successor `DRAFT`), `ATTEMPT_NOT_FOUND`, `GRAMMAR_POINT_NOT_FOUND`, `LISTENING_AUDIO_FAILED`, `SKILL_EXERCISE_GENERATION_FAILED` (lỗi Gemini/schema; được retry nội bộ và chỉ trả thành variant thất bại nếu lần hai vẫn lỗi).

## 14. Triển khai từng phần

| Đợt | Nội dung | Điều kiện lên production |
|---|---|---|
| 1 | (Bỏ, mục 8) | – |
| 2 | Bảng, Admin (thêm tay, sinh AI, xuất bản), Đọc + Ngữ pháp cho học viên, sự kiện và Learner Model, thời gian học | Có ít nhất 5 bài đã duyệt mỗi CEFR A1–B1 cho Đọc và Ngữ pháp |
| 3 | Nghe (audio) | Kiểm tra chất lượng audio hội thoại |
| 4 | Kế hoạch hôm nay (mục 9.4) | Sau đợt 2, khi đã có đủ bài để đề xuất |
| 5 | Bài tập giáo viên, tab trong hồ sơ học viên, web Admin/Giáo viên | – |

Mobile chỉ thấy mục mới khi API của đợt tương ứng đã lên production; các API hiện có không đổi hợp đồng.

## 15. Kiểm thử

| Loại | Nội dung |
|---|---|
| Đơn vị | `ExerciseGrader` cho từng dạng câu (chuẩn hóa, đáp án thay thế, nối sai một cặp); `ExerciseContentValidator` (từng luật ở mục 5.2); công thức độ tin cậy (mục 7); `SkillExerciseCandidateSource` (yếu/mục tiêu, lọc 7 ngày, hạ CEFR khi hết bài) |
| Service | Bắt đầu idempotent; nộp hai lần không ghi thêm sự kiện; nộp lượt của bản vừa bị `ARCHIVED` trả `EXERCISE_CHANGED` trừ luồng assignment; học viên khác không đọc được lượt làm; API "đang làm" không có đáp án |
| Tích hợp Postgres | Migration và ràng buộc mới (`ck_today_plan_item_type`, `assignments_module_type_check`); `uk_attempt_open` dưới hai request đồng thời; truy vấn chọn bài cho Kế hoạch hôm nay |
| Luồng sự kiện | Nộp bài → kỹ năng chuyển `PRACTICE`, `mastery` đổi đúng công thức, thời gian học tăng, Kế hoạch hôm nay tính lại, mốc 60/80 được trao khi vượt ngưỡng |
| Bài tập | Giao bài Đọc → học viên làm → bài nộp `GRADED` với đúng điểm; bản `ARCHIVED` vẫn làm được qua bài tập |
