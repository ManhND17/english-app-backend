# Đặc tả chức năng: Luyện Nghe, Đọc, Ngữ pháp

| | |
|---|---|
| Phiên bản | 0.2 (đã chốt phạm vi) |
| Ngày | 17/10/2026 |
| Thuộc | Module 5 (Học thích ứng), hạng mục F8 mở rộng thêm Ngữ pháp |
| Trạng thái | Đang triển khai. PR1: nền tảng dữ liệu và danh mục ngữ pháp (V89–V90). PR2: validator và Admin CRUD thủ công. PR3: sinh bản nháp bằng Gemini, validate và retry một lần. PR4: sinh audio Listening bằng Azure TTS, lưu Cloudinary và quản lý vòng đời file. Thiết kế ở [skill_practice_design.md](skill_practice_design.md), CSDL ở [skill_practice_database.md](skill_practice_database.md) |
| Tài liệu liên quan | [../adaptive_learning/adaptive_learning_scope.md](../adaptive_learning/adaptive_learning_scope.md) (F8), [../adaptive_learning/adaptive_learning_design.md](../adaptive_learning/adaptive_learning_design.md), [../classroom/weekly_course/weekly_course_design.md](../classroom/weekly_course/weekly_course_design.md) (chức năng mới còn lại) |

---

## 0. Tổng quan và quyết định đã chốt

| | |
|---|---|
| Vấn đề hiện tại | Đọc, Nghe, Ngữ pháp chỉ có điểm từ bài kiểm tra đầu vào, không có bài luyện, điểm đứng yên |
| Kết quả mong muốn | Học viên luyện được ba kỹ năng; điểm thay đổi theo kết quả; được đưa vào kế hoạch học hôm nay, mốc thành tích, bài tập giáo viên giao |
| Người dùng | Học viên, Admin (duyệt nội dung), Giáo viên (giao bài) |
| Ước lượng | 9–12 ngày (backend + web), mobile tính riêng |

| # | Câu hỏi | Đã chốt (17/10/2026) |
|---|---|---|
| Q1 | Nội dung bài Nghe/Đọc/Ngữ pháp do đâu ra? | AI sinh hoặc Admin thêm tay; Admin duyệt trước khi xuất bản (giống từ vựng) |
| Q2 | Bài luyện có giới hạn theo gói không? | Không. Gói chỉ giới hạn lượt dùng AI như hiện tại |
| Q3 | Có thêm kỹ năng Viết không? | Không |
| Q4 | Có lấy lỗi ngữ pháp trong luyện nói để tính điểm Ngữ pháp không? | Không (chốt 19/10/2026, lý do ở mục 6). Điểm Ngữ pháp chỉ đổi qua bài luyện Ngữ pháp |

---

## 1. Hiện trạng

| Kỹ năng | Điểm có từ đâu | Có bài luyện? |
|---|---|---|
| Từ vựng | Placement, sau đó flashcard và mini-game | ✓ |
| Phát âm | Placement, sau đó luyện IPA | ✓ |
| Nói | Luyện nói với AI | ✓ |
| **Đọc, Nghe, Ngữ pháp** | **Chỉ placement** (`source = PLACEMENT`) | ✗ |

Hệ quả: điểm ba kỹ năng này không bao giờ đổi; không vào kế hoạch học hôm nay; không có mốc kỹ năng; giao diện gắn nhãn "Theo placement".

Thành phần dùng lại được:

| Đã có | Dùng cho |
|---|---|
| Bảng `questions` (kỹ năng, CEFR, `question_type`: `MULTIPLE_CHOICE`, `FILL_BLANK`, `READING_COMPREHENSION`, `LISTENING`) và màn Ngân hàng câu hỏi của Admin | Mẫu cấu trúc câu hỏi, kinh nghiệm chấm |
| Sinh audio Listening bằng Azure TTS (`AdminPlacementMediaController`, `AzureTtsService`) | Audio bài nghe |
| Sinh nội dung bằng AI rồi duyệt (`VocabularyGenerationService`: Gemini, trạng thái `DRAFT` → `PUBLISHED`) | Quy trình nội dung |
| Sự kiện học tập và `LearnerModelConsumer` (cập nhật điểm: `mastery += alpha × reliability × (score − mastery)`, `alpha = 0,2`) | Cập nhật điểm kỹ năng |
| Kế hoạch hôm nay (`TodayPlanService`, các `*CandidateSource`), mốc kỹ năng 60/80 điểm (F7), thời gian học (`StudyTimeConsumer`) | Tự hoạt động khi có sự kiện mới |

## 2. Mục tiêu

1. Học viên có bài luyện Đọc, Nghe, Ngữ pháp theo **chủ đề và CEFR**, chấm tự động, có giải thích.
2. Kết quả cập nhật điểm kỹ năng (`source` chuyển sang `PRACTICE`), thời gian học, kế hoạch hôm nay, mốc thành tích.
3. Nội dung do AI sinh, **Admin duyệt** trước khi học viên thấy.
4. Giáo viên giao được bài Đọc, Nghe, Ngữ pháp như bài tập hiện có.

## 3. Nội dung bài luyện

Một **bài luyện** (`skill_exercises`) gồm phần ngữ liệu và 5–8 câu hỏi.

| Kỹ năng | Ngữ liệu | Dạng câu hỏi |
|---|---|---|
| **Đọc** | Đoạn văn 80–350 từ tùy CEFR (A1 ≈ 80, C1 ≈ 350), có tiêu đề, gắn chủ đề | Trắc nghiệm ý chính/chi tiết, Đúng/Sai/Không có thông tin, điền từ vào chỗ trống trong đoạn, nối tiêu đề với đoạn |
| **Nghe** | Kịch bản hội thoại hoặc độc thoại 30–120 giây, sinh audio bằng Azure TTS (2 giọng nếu là hội thoại) | Trắc nghiệm, Đúng/Sai, điền từ nghe được (chính tả). Học viên nghe tối đa 2 lần trước khi nộp; transcript chỉ hiện sau khi nộp |
| **Ngữ pháp** | Một chủ điểm (ví dụ "Thì hiện tại hoàn thành", "Mạo từ a/an/the") kèm phần tóm tắt quy tắc ngắn | Trắc nghiệm chọn dạng đúng, điền dạng đúng của từ, tìm và sửa lỗi sai trong câu, sắp xếp từ thành câu |

**Danh mục chủ điểm ngữ pháp** (`grammar_points`): mã, tên, CEFR, mô tả ngắn. Ví dụ A1: `PRESENT_SIMPLE`, `ARTICLES`; A2: `PAST_SIMPLE`, `COMPARATIVES`; B1: `PRESENT_PERFECT`, `CONDITIONAL_1`. Bộ đầu tiên khoảng 30 chủ điểm A1–B2, nhập bằng migration seed.

**Chấm:** trắc nghiệm, Đúng/Sai, nối, sắp xếp so khớp đáp án; điền từ so chữ không phân biệt hoa thường, bỏ khoảng trắng thừa (dùng lại `MinigameQuestions.isCorrect`), chấp nhận danh sách đáp án thay thế. Không chấm bằng AI lúc làm bài. Điểm bài = số câu đúng / tổng × 100.

Mỗi câu có `explanationVi`, hiện sau khi nộp.

## 4. Quy trình nội dung

```
Admin chọn kỹ năng + CEFR + chủ đề (hoặc chủ điểm ngữ pháp) + số bài
  → AI (Gemini) sinh JSON: ngữ liệu, câu hỏi, đáp án, giải thích  → DRAFT
  → (Nghe) Azure TTS sinh audio từ kịch bản, lưu Cloudinary
  → Admin xem trước như học viên, sửa trực tiếp, bấm Xuất bản       → PUBLISHED
  → (khi cần) Ẩn                                                     → ARCHIVED
```

- Kiểm tra tự động trước khi cho xuất bản: đủ số câu; mỗi câu trắc nghiệm có đúng 1 đáp án đúng trong 4 lựa chọn; đáp án điền từ xuất hiện đúng chỗ trong đoạn (Đọc); độ dài đoạn hợp CEFR; bài Nghe đã có audio.
- Admin cũng tạo hoặc sửa bài bằng tay được.
- Việc Admin sinh nội dung không trừ vào lượt AI theo gói (giới hạn đó dành cho học viên).

## 5. Làm bài

| Mã | Quy tắc |
|---|---|
| R-01 | Học viên chỉ thấy bài `PUBLISHED`. Danh sách lọc theo kỹ năng, CEFR, chủ đề/chủ điểm; mặc định gợi ý theo CEFR hiện tại của kỹ năng đó |
| R-02 | Bắt đầu làm bài tạo một lượt (`skill_exercise_attempts`) trạng thái `IN_PROGRESS`; mỗi học viên chỉ có một lượt đang làm cho mỗi bài |
| R-03 | Nộp một lần cho cả bài (không chấm từng câu như mini-game), trả về điểm, đáp án đúng, giải thích |
| R-04 | Được làm lại; mỗi lần là một lượt mới. Điểm kỹ năng cập nhật theo **mọi** lượt, nhưng lượt làm lại cùng bài trong 24 giờ có độ tin cậy giảm một nửa (chống luyện thuộc đáp án) |
| R-05 | Thời gian làm bài đo từ lúc bắt đầu đến lúc nộp (tối đa 30 phút được tính vào thời gian học) |
| R-06 | Bài Nghe: client gửi số lần đã nghe; quá 2 lần vẫn chấm nhưng độ tin cậy giảm |

## 6. Ngữ pháp từ luyện nói: không làm

Bản 0.2 đề xuất lấy số lỗi ngữ pháp AI bắt trong luyện nói (`speaking_turns.grammar_errors_json`) để tính điểm Ngữ pháp trước khi có bài luyện. **Đã bỏ (19/10/2026)**, vì số lỗi này không đo được năng lực ngữ pháp:

| Vấn đề | Chi tiết |
|---|---|
| Lỗi do nhận dạng giọng nói | AI chấm trên transcript do nhận dạng giọng nói tạo ra. Nhận dạng hay nghe sai đúng những chỗ ngữ pháp: đuôi `-s`/`-ed`, mạo từ, `he's`/`he is`. Học viên nói đúng vẫn bị tính lỗi vì giọng hoặc micro |
| Ngưỡng lỗi theo CEFR | Prompt chỉ báo lỗi mà trình độ đó "đáng lẽ phải nắm", nên cùng một câu sai được tính khác nhau ở A2 và B1 |
| Thưởng cho nói ít | Câu ngắn hợp ngữ cảnh không bị báo lỗi; học viên trả lời "Yes." cả phiên được 100, học viên cố nói câu khó bị trừ |
| Phụ thuộc prompt | Chỉnh prompt bắt lỗi chặt hay lỏng là điểm của mọi học viên đổi theo |
| Độ tin cậy thấp không đủ | Luyện nói làm thường xuyên: sau 20 phiên, điểm Ngữ pháp đã bị kéo ~70% về phía tín hiệu này; `source` thành `PRACTICE`, mốc 60/80 và Kế hoạch hôm nay dựa trên đó |

Lợi ích (điểm Ngữ pháp đổi sớm hơn khoảng một tuần, trước khi có bài luyện Ngữ pháp) không bù được. Lỗi ngữ pháp vẫn lưu trong `speaking_turns`; sau này có thể dùng cho việc không ảnh hưởng điểm, như thống kê "lỗi hay gặp khi nói" cho giáo viên hoặc gợi ý chủ điểm nên luyện.

## 7. Tích hợp học thích ứng

| Thành phần | Thay đổi |
|---|---|
| `LearningEventType` | Thêm `SKILL_EXERCISE_COMPLETED` (payload: `exerciseId`, `skill`, `score`, `correct`, `total`, `attemptNo`, `listenCount`) |
| `LearnerModelConsumer` / `LearnerProfileService.observation` | Map sự kiện mới sang `READING`, `LISTENING` hoặc `GRAMMAR`; `reliability = min(1, total / 8)`, giảm theo R-04 và R-06 |
| `StudyTimeConsumer` | Hỗ trợ sự kiện mới: dùng thời gian đo được (R-05), ước tính mặc định 5 phút |
| Kế hoạch hôm nay | Thêm `TodayPlanItemType.SKILL_EXERCISE`; nguồn đề xuất mới `SkillExerciseCandidateSource` chọn bài theo kỹ năng yếu (`WEAK_SKILL`) và mục tiêu học (`GOAL_FOCUS`, đã có mã trong goal survey: `READING`, `LISTENING`, `GRAMMAR`). Hiện không có nguồn đề xuất nào cho ba kỹ năng này, nên chỉ cần thêm nguồn mới |
| Mốc thành tích (F7) | Không phải sửa: mốc "kỹ năng vượt 60/80 điểm" tự áp dụng khi `source = PRACTICE` |
| Lộ trình cá nhân (tùy chọn, giai đoạn sau) | Thêm loại module `READING`, `LISTENING`, `GRAMMAR` vào `RoadmapContentSnapshotService` và prompt sinh lộ trình |
| Hồ sơ học viên (web) | Thêm tab "Đọc · Nghe · Ngữ pháp": số bài đã làm, điểm trung bình, lịch sử lượt làm |
| Xóa tài khoản | Thêm các bảng lượt làm bài vào `AccountDataPurgeService` |

## 8. Bài tập giáo viên giao

- Thêm `ModuleType.READING`, `LISTENING`, `GRAMMAR`; giáo viên chọn một bài `PUBLISHED` làm nội dung bài tập (`ref_id = exercise_id`).
- Học viên làm bài tập = làm bài luyện đó; lượt nộp đầu tiên sau khi giao được ghi thành bài nộp của bài tập, **chấm tự động** (trạng thái `GRADED`, điểm = điểm bài), giáo viên vẫn nhận xét thêm được.
- Trang Chấm điểm hiển thị chi tiết từng câu đúng/sai.

## 9. Dữ liệu

Migration mới (số kế tiếp lúc làm; nếu Lịch giảng dạy làm trước thì dời số sau migration của nó):

```sql
CREATE TABLE grammar_points (
    id          SMALLSERIAL PRIMARY KEY,
    code        VARCHAR(50)  NOT NULL UNIQUE,
    name_vi     VARCHAR(150) NOT NULL,
    name_en     VARCHAR(150) NOT NULL,
    cefr_level  VARCHAR(2)   NOT NULL,
    summary_vi  TEXT,
    sort_order  SMALLINT     NOT NULL DEFAULT 0
);

CREATE TABLE skill_exercises (
    id               BIGSERIAL PRIMARY KEY,
    skill            VARCHAR(10)  NOT NULL CHECK (skill IN ('READING', 'LISTENING', 'GRAMMAR')),
    cefr_level       VARCHAR(2)   NOT NULL,
    topic_id         SMALLINT     REFERENCES topics(id),
    grammar_point_id SMALLINT     REFERENCES grammar_points(id),
    title            VARCHAR(200) NOT NULL,
    passage          TEXT,          -- Đọc: đoạn văn; Ngữ pháp: tóm tắt quy tắc
    transcript       TEXT,          -- Nghe: kịch bản, chỉ trả về sau khi nộp
    audio_url        VARCHAR(500),  -- Nghe
    audio_duration_s SMALLINT,
    status           VARCHAR(10)  NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    created_by       BIGINT       REFERENCES users(id),
    published_at     TIMESTAMP,
    created_at       TIMESTAMP    NOT NULL,
    updated_at       TIMESTAMP    NOT NULL,
    CONSTRAINT ck_exercise_grammar CHECK (skill <> 'GRAMMAR' OR grammar_point_id IS NOT NULL)
);
CREATE INDEX idx_skill_exercises_browse ON skill_exercises (skill, cefr_level, status);

CREATE TABLE skill_exercise_items (
    id              BIGSERIAL PRIMARY KEY,
    exercise_id     BIGINT      NOT NULL REFERENCES skill_exercises(id) ON DELETE CASCADE,
    position        SMALLINT    NOT NULL,
    item_type       VARCHAR(20) NOT NULL,  -- MULTIPLE_CHOICE, TRUE_FALSE_NG, FILL_BLANK, MATCHING, ERROR_CORRECTION, ORDERING
    prompt          JSONB       NOT NULL,
    options         JSONB,
    expected_answer TEXT        NOT NULL,
    accepted_answers JSONB,                -- đáp án thay thế cho câu điền
    explanation_vi  TEXT,
    UNIQUE (exercise_id, position)
);

CREATE TABLE skill_exercise_attempts (
    id            BIGSERIAL PRIMARY KEY,
    exercise_id   BIGINT    NOT NULL REFERENCES skill_exercises(id),
    student_id    BIGINT    NOT NULL REFERENCES users(id),
    status        VARCHAR(12) NOT NULL CHECK (status IN ('IN_PROGRESS', 'SUBMITTED')),
    started_at    TIMESTAMP NOT NULL,
    submitted_at  TIMESTAMP,
    score         SMALLINT,
    correct_count SMALLINT,
    total_count   SMALLINT,
    listen_count  SMALLINT,
    answers       JSONB     -- [{ itemId, answer, correct }]
);
CREATE INDEX idx_attempts_student ON skill_exercise_attempts (student_id, submitted_at DESC);
CREATE UNIQUE INDEX uk_attempt_open ON skill_exercise_attempts (exercise_id, student_id) WHERE status = 'IN_PROGRESS';
```

## 10. API

**Học viên**

| Method | Đường dẫn | Mô tả |
|---|---|---|
| `GET` | `/api/v1/skill-exercises?skill=READING&cefr=A2&topicId=&grammarPointId=&keyword=&page=` | Danh sách bài `PUBLISHED`, kèm điểm cao nhất của học viên |
| `GET` | `/api/v1/grammar-points?cefr=` | Danh mục chủ điểm ngữ pháp |
| `POST` | `/api/v1/skill-exercises/{id}/attempts` | Bắt đầu (hoặc lấy lại lượt đang làm); trả ngữ liệu và câu hỏi **không có đáp án**; bài Nghe không trả `transcript` |
| `POST` | `/api/v1/skill-exercises/attempts/{attemptId}/submit` | Body `{ "answers": [{ "itemId": 1, "answer": "B" }], "listenCount": 2 }`; trả điểm, đúng/sai từng câu, đáp án, giải thích, transcript; trả `409 EXERCISE_CHANGED` nếu bản của lượt làm đã bị `ARCHIVED` (trừ luồng assignment) |
| `GET` | `/api/v1/skill-exercises/attempts?skill=&page=` | Lịch sử lượt làm |
| `GET` | `/api/v1/skill-exercises/attempts/{attemptId}` | Kết quả một lượt đã nộp (mở lại từ lịch sử); lượt đang làm thì gọi lại API bắt đầu |

**Admin**

| Method | Đường dẫn | Mô tả |
|---|---|---|
| `POST` | `/api/v1/admin/skill-exercises/generate` | `{ skill, cefr, topicId \| grammarPointId, count }`; sinh bài `DRAFT` |
| `GET` / `POST` / `PUT` / `DELETE` | `/api/v1/admin/skill-exercises[/{id}]` | Quản lý cả aggregate bài + câu hỏi. `PUT` cần `lockVersion`; sửa bản `PUBLISHED` tạo successor `DRAFT` thay vì ghi đè |
| `POST` | `/api/v1/admin/skill-exercises/{id}/audio` | Sinh lại audio (Nghe) |
| `POST` | `/api/v1/admin/skill-exercises/{id}/publish`, `/archive` | Đổi trạng thái (kiểm tra mục 4 trước khi xuất bản) |

PR3 đã bổ sung `/generate`; PR4 bổ sung `/audio` và tự sinh audio cho từng draft Listening do Gemini tạo. Nếu Azure/Cloudinary lỗi, draft vẫn được giữ và `/generate` trả thêm `warnings`; Web Admin gọi lại `/audio` để retry. `POST`/`PUT` thủ công nhận toàn bộ `items` trong một request, nhưng không được tự gán `audioUrl`/`audioDurationSeconds` vì hai trường này do server quản lý. Response chi tiết có `publishValidation` (`valid`, `errors`, `warnings`) để Web Admin hiển thị lý do chưa thể xuất bản.

**Giáo viên:** dùng API bài tập hiện có với `moduleType` mới (mục 8); `GET /api/v1/teacher/skill-exercises` để chọn bài khi giao; `GET /api/v1/teacher/students/{id}/skill-exercises` (+ `/attempts`, `/attempts/{attemptId}`) cho tab mới trong hồ sơ học viên.

## 11. Giao diện

- **Web Admin:** trang "Bài luyện kỹ năng" (nhóm "Kho học liệu hệ thống"): lọc theo kỹ năng, CEFR, trạng thái; nút "Sinh bằng AI"; màn soạn và xem trước như học viên; nghe thử audio; xuất bản.
- **Web Giáo viên:** chọn bài khi giao bài tập loại Đọc/Nghe/Ngữ pháp; tab "Đọc · Nghe · Ngữ pháp" trong hồ sơ học viên; xem chi tiết bài nộp.
- **Mobile Học viên:** mục "Luyện kỹ năng" với 3 thẻ Đọc, Nghe, Ngữ pháp; màn làm bài (đoạn văn cuộn được cạnh câu hỏi; trình phát audio đếm số lần nghe); màn kết quả có giải thích; mục mới xuất hiện trong kế hoạch hôm nay.

## 12. Ngoài phạm vi

Kỹ năng Viết; chấm câu trả lời tự do bằng AI; bài đọc dài nhiều đoạn kiểu IELTS; tốc độ phát audio tùy chỉnh; sổ lỗi ngữ pháp cá nhân ôn theo SRS (đề xuất cho giai đoạn sau).

## 13. Tiêu chí nghiệm thu

1. Phiên luyện nói không làm đổi điểm Ngữ pháp (mục 6); Ngữ pháp chỉ chuyển `source = PRACTICE` sau lượt nộp bài luyện Ngữ pháp đầu tiên.
2. Admin sinh 3 bài Đọc A2 chủ đề "Du lịch" bằng AI; bài ở `DRAFT`, học viên không thấy; xuất bản xong học viên thấy.
3. Bài Nghe không xuất bản được khi chưa có audio.
4. API bắt đầu làm bài không trả đáp án, không trả transcript.
5. Nộp bài trả đúng điểm; điểm kỹ năng tương ứng đổi theo công thức hiện có; thời gian học của ngày tăng.
6. Làm lại cùng bài trong 24 giờ: điểm kỹ năng thay đổi ít hơn lần đầu (độ tin cậy giảm một nửa).
7. Kế hoạch hôm nay đề xuất bài của kỹ năng yếu nhất khi kỹ năng đó là Đọc, Nghe hoặc Ngữ pháp.
8. Giáo viên giao bài Đọc; học viên làm xong, bài nộp tự chấm `GRADED` với đúng điểm.

## 14. Kế hoạch

| Bước | Nội dung | Ước lượng |
|---|---|---|
| B-1 | (Bỏ, mục 6) | – |
| B-2 | Migration, entity, danh mục chủ điểm ngữ pháp (seed) | 1 ngày |
| B-3 | Admin: CRUD, sinh bằng AI, sinh audio, kiểm tra trước khi xuất bản | 2–3 ngày |
| B-4 | Học viên: danh sách, làm bài, nộp, chấm, lịch sử | 1,5 ngày |
| B-5 | Tích hợp học thích ứng: sự kiện mới, điểm kỹ năng, thời gian học, kế hoạch hôm nay | 1,5 ngày |
| B-6 | Bài tập giáo viên giao (mục 8), hồ sơ học viên | 1,5 ngày |
| B-7 | Web Admin và Giáo viên | 2 ngày |
| B-8 | Tài liệu tích hợp mobile, cập nhật tài liệu Module 5 (F8) | 0,5 ngày |

Thứ tự đề xuất: B-2 → B-5 cho Đọc và Ngữ pháp, sau đó thêm Nghe (phụ thuộc audio), cuối cùng B-6, B-7.
