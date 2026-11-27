# Tích hợp Khóa học cho mobile (học viên)

> **Cập nhật mới nhất (07/11 - 08/11/2026):** Toàn bộ tài liệu chi tiết các thay đổi mới nhất (Bảng xếp hạng, Đánh giá định kỳ Pro Max, Buổi học trực tuyến, Hàng đợi danh sách chờ `WAITLISTED`, Hạn nộp thông minh `customDeadlineAt`, và Cựu học viên) xem tại: **[mobile_changes_2026-11-07_to_11-08_classroom_full.md](../mobile/changelog/mobile_changes_2026-11-07_to_11-08_classroom_full.md)**.
>
> Quy ước chung như [mobile_api.md](../mobile/mobile_api.md): base path `/api/v1`, `Authorization: Bearer <access-token>`, xử lý lỗi
> theo `code`, `message` chỉ để hiển thị. Mọi API dưới đây cần tài khoản `STUDENT`.
> Tài liệu liên quan: [../chat/chat_mobile_guide.md](../chat/chat_mobile_guide.md) (Chat Giáo viên – Học viên Pro Max),
> [notifications_mobile_guide.md](../notifications/notifications_mobile_guide.md) (thông báo, `target`),
> [../skill_practice/skill_practice_mobile_guide.md](../skill_practice/skill_practice_mobile_guide.md) (bài Đọc / Nghe / Ngữ pháp),
> [minigame_assignment/minigame_assignment_business.md](minigame_assignment/minigame_assignment_business.md) (nghiệp vụ bài tập từ vựng).

## 1. Tổng quan

Giáo viên tạo khóa học, **thêm học viên vào khóa học** (học viên không tự tham gia), giao bài tập, đăng giáo trình và tài liệu. Học
viên trên app:

| Màn | Nội dung | API |
|---|---|---|
| Khóa học của tôi | Các khóa học đang học | `GET /student/courses` |
| Chi tiết khóa học | Thông tin khóa học, giáo trình theo tuần, tài liệu, bài tập của khóa học | `GET /student/courses/{courseId}`, `GET /courses/{courseId}/syllabus`, `/materials`, `GET /student/courses/{courseId}/assignments` |
| Bài tập của tôi | Bài tập mọi khóa học, lọc theo trạng thái, sắp theo hạn nộp | `GET /student/assignments` |
| Làm bài | Dùng màn luyện tập sẵn có (mini game, phát âm IPA, luyện nói AI, bài luyện kỹ năng) | xem mục 4 |
| Nộp bài | Nộp kết quả vừa làm | `POST /student/courses/{courseId}/assignments/{assignmentId}/submit` |
| Xem bài đã nộp | Kết quả, điểm và nhận xét của giáo viên | `GET .../{assignmentId}/my-submission` |

**Điều kiện để vào khóa học** (mọi API theo `courseId`, kiểm tra ở server):
1. Khóa học đang hoạt động (`isActive = true`).
2. Học viên là thành viên **đang học** (`ACTIVE`) của khóa học. Bị giáo viên chuyển sang tạm ngưng → 403 `STUDENT_NOT_IN_COURSE` (9007).
3. **Gói hiện tại ≥ gói yêu cầu của khóa học** (`requiredPlan`; gói cao hơn vào được khóa học gói thấp hơn). Gói hết hạn hoặc hạ gói →
   409 `STUDENT_PLAN_TOO_LOW` (9013); hệ thống cũng tự chuyển học viên sang tạm ngưng sau khi gói hết hạn. App nên mời gia hạn
   gói (route `SUBSCRIPTION`).

## 2. Danh sách API

| API | Việc | Ghi chú |
|---|---|---|
| `GET /student/courses?page=&size=` | Khóa học đang học (`ACTIVE`) | `PageResponse<CourseResponse>` |
| `GET /student/courses/{courseId}` | Một khóa học đang học, cùng dữ liệu với một phần tử danh sách | `CourseResponse`; dùng khi mở khóa học từ thông báo `COURSE`. Lỗi 9001 / 9007 / 9008 / 9013 như mục 7 |
| `GET /courses/{courseId}/syllabus?keyword=&weekNumber=&page=&size=` | Giáo trình của khóa học | Sắp theo tuần, thứ tự |
| `GET /courses/{courseId}/syllabus/summary` | Số bài học, tuần cao nhất | Không theo bộ lọc |
| `GET /courses/{courseId}/materials` | Tài liệu của khóa học | Danh sách, không phân trang |
| `GET /courses/{courseId}/materials/{materialId}/view` | Mở tài liệu (stream nội dung, kiểm tra quyền) | Dùng thay cho `fileUrl` |
| `GET /courses/{courseId}/materials/{materialId}/download` | Tải tài liệu về máy | `Content-Disposition: attachment` |
| `GET /student/assignments?status=ALL\|TODO\|SUBMITTED\|GRADED&page=&size=` | Bài tập của tôi ở mọi khóa học | Có `courseName`; sắp theo hạn nộp gần nhất, bài không có hạn ở cuối |
| `GET /student/courses/{courseId}/assignments?keyword=&page=&size=` | Bài tập của một khóa học | |
| `GET /student/courses/{courseId}/assignments/{assignmentId}/vocabulary-progress` | Bài từ vựng: danh sách từ, tiến độ, được nộp chưa | Chỉ cho `VOCABULARY` |
| `POST /student/courses/{courseId}/assignments/{assignmentId}/submit` | Nộp bài | Body `{ "resultRefId": … }`, trừ bài từ vựng (không cần body) |
| `GET /student/courses/{courseId}/assignments/{assignmentId}/my-submission` | Bài nộp của tôi + kết quả gốc | 404 `SUBMISSION_NOT_FOUND` (9006) nếu chưa nộp |

Lọc `status` của `/student/assignments`: `TODO` = chưa nộp; `SUBMITTED` = đã nộp chờ chấm (gồm nộp trễ); `GRADED` = đã có điểm.
Bài tập của khóa học yêu cầu gói cao hơn gói hiện tại **không hiện** trong danh sách.

## 3. Dữ liệu

### 3.1 Khóa học (`CourseResponse`)

```json
{
  "id": 10, "name": "IELTS Foundation 01",
  "teacher": { "id": 3, "fullName": "Nguyễn Văn A", "email": "…", "avatarUrl": "…" },
  "description": "…", "cefrTarget": "B1", "requiredPlan": "PRO",
  "startDate": "2026-09-01", "endDate": "2026-12-31", "isActive": true,
  "createdAt": "…", "updatedAt": "…"
}
```

### 3.2 Giáo trình (`SyllabusItemResponse`)

`id, courseId, weekNumber, title, description, scheduledDate, materialId, sortOrder, topics[], updatedAt`.
`materialId` (có thể null): tài liệu đính kèm bài học, mở bằng `/materials/{materialId}/view`. `topics`: chủ đề từ vựng
liên quan, mở màn chủ đề / mini game.

### 3.3 Tài liệu (`TeachingMaterialResponse`)

`id, courseId, title, fileType (PDF|DOCX|PPTX|XLSX|MP4|MP3|OTHER), fileUrl, fileSizeKb, isLivePresenting, uploadedAt, updatedAt`.
Luôn mở / tải qua `/view` hoặc `/download` (có kiểm tra quyền); `fileUrl` có thể là link nội bộ không truy cập trực tiếp được.
Lỗi kho lưu trữ → 502 `MATERIAL_CONTENT_UNAVAILABLE` (9012).

### 3.4 Bài tập (`AssignmentResponse`)

```json
{
  "id": 55, "courseId": 10, "courseName": "IELTS Foundation 01",
  "title": "Ôn từ chủ đề Travel", "description": "…",
  "moduleType": "VOCABULARY", "refId": 4, "wordCount": 12,
  "deadlineAt": "2026-11-05T23:59:00", "createdAt": "…", "updatedAt": "…",
  "mySubmission": { "id": 901, "status": "SUBMITTED", "score": null, "submittedAt": "…",
                    "commentedAt": null, "hasTeacherComment": false }
}
```

- `courseName` chỉ có trong `/student/assignments`.
- `mySubmission` = `null` khi chưa nộp. `score` chỉ có khi `status = GRADED`.
- `submissionStats` luôn `null` với học viên.

## 4. Làm bài và nộp theo từng loại (`moduleType`)

`refId` là **nội dung được giao**; sau khi làm, app nộp **id kết quả** (`resultRefId`) của lần làm đó.

| `moduleType` | `refId` là | Học viên làm ở | `resultRefId` để nộp |
|---|---|---|---|
| `VOCABULARY` | id chủ đề từ vựng | Mini game theo từng từ (mục 4.1) | **Không gửi**: server tự lấy danh sách từ |
| `PRONUNCIATION` | id từ ví dụ IPA (`exampleWordId`) | `POST /ipa/phonemes/practice` (multipart `exampleWordId`, `audio`) | `practiceId` trong response |
| `SPEAKING` | id kịch bản luyện nói (`scenarioId`) | `POST /speaking-session/start` `{ scenarioId }`, nói đến khi phiên `COMPLETED` | id phiên luyện nói |
| `READING`, `LISTENING`, `GRAMMAR` | id bài luyện kỹ năng (đúng phiên bản được giao) | `POST /skill-exercises/{refId}/attempts` → `POST /skill-exercises/attempts/{attemptId}/submit` | `attemptId` |

**Kết quả hợp lệ để nộp** (sai → 400 `INVALID_REQUEST`):
- Của chính học viên, **đúng nội dung được giao**, làm **sau thời điểm giao bài** (luyện trước đó không tính).
- Chưa dùng để nộp cho bài tập khác cùng loại.
- `SPEAKING`: phiên phải ở trạng thái `COMPLETED`.
- `READING` / `LISTENING` / `GRAMMAR`: chỉ nhận **lượt làm đầu tiên** sau khi giao bài → nếu không phải 400
  `ASSIGNMENT_RESULT_NOT_FIRST_ATTEMPT` (9016). Nên báo học viên trước khi làm: "Lần nộp đầu tiên sẽ được tính cho bài tập".

### 4.1 Bài từ vựng

1. Mở bài → `GET .../vocabulary-progress`:

   ```json
   {
     "topic": { … },
     "assignment": { "assignmentId": 55, "title": "…", "assignedAt": "2026-10-28T08:00:00",
                     "deadlineAt": "…", "available": true, "canSubmit": false, "submissionStatus": null },
     "nextVocabularyId": 812,
     "words": [ { "vocabularyId": 812, "word": "luggage", "imageUrl": "…", "status": "IN_PROGRESS",
                  "lastScore": null, "lastCompletedAt": null, "learningStatus": "LEARNING" } ]
   }
   ```

   `status` từng từ: `IN_PROGRESS` đang dở, `REPLAY_NEEDED` chỉ chơi **trước** ngày giao (phải chơi lại),
   `NOT_STARTED`, `COMPLETED`. Danh sách đã sắp sẵn từ cần làm lên trước; tiến độ X/Y = số `COMPLETED` / tổng số từ.
   Server tính toàn bộ, app chỉ hiển thị.
2. "Chơi từ tiếp theo" → mini game với `nextVocabularyId` (cùng luồng tự chơi, `/vocabularies/minigames/rounds…`).
3. `canSubmit = true` khi mọi từ `COMPLETED` → `POST .../submit` **không cần body**. Còn thiếu từ → 409
   `VOCABULARY_ASSIGNMENT_INCOMPLETE` (9014), `data.missingVocabularyIds` là các từ còn thiếu.
4. `available = false` (chủ đề bị tắt / mọi từ bị ẩn) → hiện "Nội dung bài tập tạm thời không khả dụng", khoá nộp
   (409 `ASSIGNMENT_CONTENT_UNAVAILABLE` (9015)).

## 5. Trạng thái bài nộp

| `status` | Khi nào | Nộp lại? |
|---|---|---|
| `SUBMITTED` | Nộp trước hạn (hoặc bài không có hạn) | Được, thay kết quả cũ, cho tới khi được chấm |
| `LATE` | Nộp sau `deadlineAt` (vẫn nhận bài) | Được, như trên |
| `GRADED` | Giáo viên đã chấm; **bài Đọc / Nghe / Ngữ pháp được chấm tự động ngay khi nộp** | **Không** (400 `INVALID_REQUEST`) |

Hạn nộp chỉ đánh dấu nộp trễ, không khoá nút nộp.

### 5.1 Xem bài đã nộp (`my-submission`)

```json
{
  "submission": { "id": 901, "assignmentId": 55, "resultRefId": 3301, "status": "GRADED", "score": 8.5,
                  "submittedAt": "…", "teacherCommentText": "Phát âm tốt…", "teacherAudioCommentUrl": "…",
                  "commentedAt": "…" },
  "result": { "moduleType": "PRONUNCIATION", "resultId": 3301, "completedAt": "…",
              "overallScore": 82, "fluencyScore": 78, "completenessScore": 90, "stressCorrect": true,
              "studentAudioUrl": "…" }
}
```

- Điểm và nhận xét của giáo viên (`score`, `teacherCommentText`, `teacherAudioCommentUrl`) **chỉ có khi `GRADED`**.
- `result` theo loại bài; trường không liên quan là `null`:
  - `PRONUNCIATION`: `overallScore`, `fluencyScore`, `completenessScore`, `stressCorrect`, `studentAudioUrl`;
  - `VOCABULARY`: `overallScore` (trung bình), `durationSeconds`, `vocabularySnapshot` (danh sách từ chốt lúc nộp);
  - `SPEAKING`: `taskCompletionScore`, `fluencyScore`, `intonationScore`, `xpEarned`;
  - `READING` / `LISTENING` / `GRAMMAR`: `overallScore`, `correctCount`, `totalQuestions`, `durationSeconds`,
    `skillExerciseResult` (từng câu, đáp án, giải thích, transcript bài nghe).
- `result = null`: kết quả gốc đã bị xoá; vẫn hiện điểm và nhận xét.

## 6. Thông báo

| Loại / `route` | Tham số `target` | Gửi khi | App mở |
|---|---|---|---|
| `ASSIGNMENT` | `courseId`, `assignmentId` | Bài tập mới; bài đổi hạn hoặc nội dung; bài sắp hết hạn; đã có điểm | Chi tiết bài tập |
| `MATERIAL` | `courseId`, `materialId` | Khóa học có tài liệu mới | Tài liệu của khóa học |
| `COURSE` | `courseId` | Được thêm vào khóa học; giáo viên gửi thông báo cho khóa học (loại `ANNOUNCEMENT`) | Màn khóa học: gọi `GET /student/courses/{courseId}` để có thông tin khóa học |
| `SUBSCRIPTION` | – | Tạm rời khóa học vì gói hết hạn | Màn gói cước |

Chi tiết push và cách parse `target`: [notifications_mobile_guide.md](../notifications/notifications_mobile_guide.md).

## 7. Mã lỗi

| `code` | HTTP | Tên | App nên làm |
|---|---|---|---|
| 9001 | 404 | `COURSE_NOT_FOUND` | Quay lại danh sách khóa học |
| 9003 | 404 | `MATERIAL_NOT_FOUND` | Tải lại danh sách tài liệu |
| 9005 | 404 | `ASSIGNMENT_NOT_FOUND` | Bài đã bị xoá: tải lại danh sách |
| 9006 | 404 | `SUBMISSION_NOT_FOUND` | Chưa nộp: hiện nút làm bài |
| 9007 | 403 | `STUDENT_NOT_IN_COURSE` | Không còn trong khóa học / đang tạm ngưng: ẩn khóa học |
| 9008 | 403 | `COURSE_ACCESS_DENIED` | Khóa học đã ngừng hoạt động |
| 9012 | 502 | `MATERIAL_CONTENT_UNAVAILABLE` | Báo lỗi tải tài liệu, thử lại sau |
| 9013 | 409 | `STUDENT_PLAN_TOO_LOW` | Mời nâng / gia hạn gói |
| 9014 | 409 | `VOCABULARY_ASSIGNMENT_INCOMPLETE` | Hiện các từ còn thiếu (`data.missingVocabularyIds`) |
| 9015 | 409 | `ASSIGNMENT_CONTENT_UNAVAILABLE` | Khoá nộp, hiện thông báo |
| 9016 | 400 | `ASSIGNMENT_RESULT_NOT_FIRST_ATTEMPT` | Báo chỉ lượt đầu được tính |
| 4001 | 400 | `INVALID_REQUEST` | Kết quả không hợp lệ (sai nội dung, làm trước ngày giao, đã dùng cho bài khác, phiên nói chưa xong) hoặc nộp lại bài đã chấm |

## 8. Checklist

- [ ] Màn "Khóa học của tôi" và chi tiết khóa học: giáo trình theo tuần, tài liệu (mở qua `/view`), bài tập của khóa học.
- [ ] Màn "Bài tập của tôi" với 4 bộ lọc, hiển thị hạn nộp, `courseName`, trạng thái từ `mySubmission`.
- [ ] Làm bài theo từng `moduleType`, lưu `resultRefId` (`practiceId`, id phiên nói, `attemptId`) để nộp.
- [ ] Bài từ vựng: màn tiến độ từ `vocabulary-progress`, "Chơi từ tiếp theo", nút nộp theo `canSubmit`.
- [ ] Cảnh báo "lượt đầu tiên được tính" trước khi làm bài Đọc / Nghe / Ngữ pháp được giao.
- [ ] Xem bài đã nộp: kết quả theo loại, điểm và nhận xét khi `GRADED` (cả nhận xét bằng audio).
- [ ] Điều hướng thông báo `ASSIGNMENT`, `MATERIAL`, `COURSE`, `SUBSCRIPTION`.
- [ ] Xử lý 9007 / 9013 (ẩn khóa học, mời gia hạn gói) và các mã lỗi ở mục 7.
