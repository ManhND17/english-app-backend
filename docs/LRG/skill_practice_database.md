# Luyện Nghe, Đọc, Ngữ pháp · Thiết kế cơ sở dữ liệu

> Bộ tài liệu: [Đặc tả](skill_practice_spec.md) · [Thiết kế](skill_practice_design.md) · **CSDL** (tài liệu này)
> Tài liệu này là bản chính thức cho phần dữ liệu; phác thảo bảng trong Đặc tả mục 9 chỉ để tham khảo.
> CSDL: PostgreSQL (Neon). Migration bằng Flyway. `V89` tạo các bảng nền tảng; `V90` harden chuỗi phiên bản và seed 30 chủ điểm ngữ pháp A1–B2.

---

## 1. Tổng quan

### 1.1 Bảng mới

| Bảng | Vai trò | Ước lượng số dòng |
|---|---|---|
| `grammar_points` | Danh mục chủ điểm ngữ pháp | ~30–60 |
| `skill_exercises` | Bài luyện Đọc / Nghe / Ngữ pháp, mỗi phiên bản một dòng | vài trăm |
| `skill_exercise_items` | Câu hỏi của bài | 5–8 mỗi bài, vài nghìn |
| `skill_exercise_attempts` | Lượt làm bài của học viên | tăng theo người dùng: ~10 lượt/học viên/tuần |
| `skill_exercise_attempt_answers` | Câu trả lời của từng câu trong một lượt | 5–8 mỗi lượt |

### 1.2 Bảng hiện có bị ảnh hưởng

| Bảng | Thay đổi |
|---|---|
| `today_plan_items` | Ràng buộc `ck_today_plan_item_type`: thêm `SKILL_EXERCISE` |
| `assignments` | Ràng buộc `assignments_module_type_check`: thêm `READING`, `LISTENING`, `GRAMMAR`; `ref_id` trỏ tới `skill_exercises.id` (không có khóa ngoại, như các loại bài tập hiện có) |
| `assignment_submissions` | Không đổi cấu trúc: `result_ref_id` = id lượt làm; `result_snapshot` chứa kết quả |
| `learning_events` | Không đổi cấu trúc: thêm giá trị `SKILL_EXERCISE_COMPLETED` / `SKILL_EXERCISE_ATTEMPT` (cột không có CHECK) |
| `learner_skill_states` | Không đổi: các dòng `READING`, `LISTENING`, `GRAMMAR` đã có từ placement, chuyển `source` sang `PRACTICE` khi luyện |
| `stored_files` | Không đổi: audio bài Nghe đi qua `StorageLifecycleService` như các file khác |

### 1.3 Sơ đồ quan hệ

```mermaid
erDiagram
    users ||--o{ skill_exercises : "tạo (created_by)"
    topics |o--o{ skill_exercises : "chủ đề (Đọc, Nghe)"
    grammar_points |o--o{ skill_exercises : "chủ điểm (Ngữ pháp)"
    skill_exercises |o--o| skill_exercises : "phiên bản trước"
    skill_exercises ||--|{ skill_exercise_items : "gồm"
    skill_exercises ||--o{ skill_exercise_attempts : "được làm"
    users ||--o{ skill_exercise_attempts : "học viên làm"
    skill_exercise_attempts ||--o{ skill_exercise_attempt_answers : "gồm"
    skill_exercise_items ||--o{ skill_exercise_attempt_answers : "trả lời cho"
    assignments }o..o| skill_exercises : "ref_id (không FK)"
    assignment_submissions }o..o| skill_exercise_attempts : "result_ref_id (không FK)"

    grammar_points {
        smallint id PK
        varchar code UK
        varchar name_vi
        varchar cefr_level
    }
    skill_exercises {
        bigint id PK
        varchar skill
        varchar cefr_level
        smallint topic_id FK
        smallint grammar_point_id FK
        varchar status
        smallint version
        bigint previous_version_id FK
    }
    skill_exercise_items {
        bigint id PK
        bigint exercise_id FK
        smallint position
        varchar item_type
        jsonb prompt
        varchar expected_answer
    }
    skill_exercise_attempts {
        bigint id PK
        bigint exercise_id FK
        bigint student_id FK
        varchar status
        smallint score
        timestamp submitted_at
    }
    skill_exercise_attempt_answers {
        bigint attempt_id PK,FK
        bigint item_id PK,FK
        varchar answer
        boolean is_correct
    }
```

### 1.4 Quy ước (theo các migration hiện có)

- Khóa chính `BIGSERIAL` (danh mục nhỏ dùng `SMALLSERIAL`); thời gian `TIMESTAMP` không múi giờ, lưu **giờ Việt Nam** do backend ghi.
- Enum lưu `VARCHAR` kèm `CHECK` liệt kê giá trị (như `chk_round_question_game_type` ở V83).
- Tên ràng buộc: `pk_`, `fk_<bảng>_<cột>`, `uk_`, `ck_`, `idx_`.
- `cefr_level`: `VARCHAR(2)` trong `('A1','A2','B1','B2','C1')`, cùng bộ giá trị với `questions`, `speaking_scenarios`.

---

## 2. Từ điển dữ liệu

### 2.1 `grammar_points`: chủ điểm ngữ pháp

| Cột | Kiểu | Null | Mặc định | Mô tả |
|---|---|---|---|---|
| `id` | `SMALLSERIAL` | – | | Khóa chính |
| `code` | `VARCHAR(50)` | – | | Mã ổn định, ví dụ `PRESENT_PERFECT`; duy nhất |
| `name_vi` | `VARCHAR(150)` | – | | "Thì hiện tại hoàn thành" |
| `name_en` | `VARCHAR(150)` | – | | "Present perfect" |
| `cefr_level` | `VARCHAR(2)` | – | | Trình độ thường gặp |
| `summary_vi` | `TEXT` | ✓ | | Tóm tắt quy tắc, hiện cho học viên trước bài |
| `sort_order` | `SMALLINT` | – | `0` | Thứ tự trong cùng CEFR |
| `is_active` | `BOOLEAN` | – | `TRUE` | Ẩn chủ điểm mà không xóa |

### 2.2 `skill_exercises`: bài luyện (mỗi phiên bản một dòng)

| Cột | Kiểu | Null | Mặc định | Mô tả |
|---|---|---|---|---|
| `id` | `BIGSERIAL` | – | | Khóa chính |
| `skill` | `VARCHAR(10)` | – | | `READING`, `LISTENING`, `GRAMMAR` |
| `cefr_level` | `VARCHAR(2)` | – | | Trình độ của bài |
| `topic_id` | `SMALLINT` | ✓ | | → `topics.id`. Bắt buộc với Đọc, Nghe |
| `grammar_point_id` | `SMALLINT` | ✓ | | → `grammar_points.id`. Bắt buộc với Ngữ pháp |
| `title` | `VARCHAR(200)` | – | | Tiêu đề bài |
| `passage` | `TEXT` | ✓ | | Đọc: đoạn văn (bắt buộc). Ngữ pháp: phần nhắc quy tắc (bắt buộc). Nghe: không dùng |
| `transcript` | `TEXT` | ✓ | | Nghe: kịch bản, dòng `A: …` / `B: …` (bắt buộc). Chỉ trả cho học viên sau khi nộp |
| `audio_url` | `VARCHAR(500)` | ✓ | | Nghe: link Cloudinary; bắt buộc khi xuất bản |
| `audio_duration_s` | `SMALLINT` | ✓ | | Nghe: thời lượng audio (giây) |
| `estimated_minutes` | `SMALLINT` | – | `5` | Thời gian làm dự kiến (1–30), dùng cho Kế hoạch hôm nay |
| `status` | `VARCHAR(10)` | – | `'DRAFT'` | `DRAFT`, `PUBLISHED`, `ARCHIVED` |
| `version` | `SMALLINT` | – | `1` | Phiên bản; tăng khi Admin sửa bài đã xuất bản |
| `previous_version_id` | `BIGINT` | ✓ | | → `skill_exercises.id` của phiên bản trước |
| `lock_version` | `BIGINT` | – | `0` | Optimistic lock cho thao tác sửa bản nháp của Admin |
| `origin` | `VARCHAR(10)` | – | | `AI` hoặc `MANUAL`: bài sinh bằng AI hay Admin thêm tay |
| `created_by` | `BIGINT` | ✓ | | → `users.id` (Admin tạo). `NULL` nếu tài khoản bị xóa |
| `published_by` | `BIGINT` | ✓ | | → `users.id` (Admin duyệt phiên bản). `NULL` nếu tài khoản bị xóa |
| `published_at` | `TIMESTAMP` | ✓ | | Lần xuất bản |
| `created_at`, `updated_at` | `TIMESTAMP` | – | | |

### 2.3 `skill_exercise_items`: câu hỏi

| Cột | Kiểu | Null | Mặc định | Mô tả |
|---|---|---|---|---|
| `id` | `BIGSERIAL` | – | | Khóa chính |
| `exercise_id` | `BIGINT` | – | | → `skill_exercises.id`, xóa theo bài |
| `position` | `SMALLINT` | – | | Thứ tự 1–8, duy nhất trong bài |
| `item_type` | `VARCHAR(20)` | – | | `MULTIPLE_CHOICE`, `TRUE_FALSE_NG`, `FILL_BLANK`, `MATCHING`, `ERROR_CORRECTION`, `ORDERING` |
| `prompt` | `JSONB` | – | | Đề, theo dạng câu (Thiết kế mục 3.1) |
| `options` | `JSONB` | ✓ | | Lựa chọn (trắc nghiệm) |
| `expected_answer` | `VARCHAR(500)` | – | | Đáp án chuẩn. **Không bao giờ gửi cho app trước khi nộp** |
| `accepted_answers` | `JSONB` | ✓ | | Mảng đáp án thay thế (câu điền, sửa lỗi) |
| `explanation_vi` | `TEXT` | ✓ | | Giải thích, hiện sau khi nộp; bắt buộc khi xuất bản |

### 2.4 `skill_exercise_attempts`: lượt làm bài

| Cột | Kiểu | Null | Mặc định | Mô tả |
|---|---|---|---|---|
| `id` | `BIGSERIAL` | – | | Khóa chính; cũng là `source_reference` của sự kiện học tập và `result_ref_id` của bài nộp |
| `exercise_id` | `BIGINT` | – | | → `skill_exercises.id` (đúng phiên bản đã làm) |
| `student_id` | `BIGINT` | – | | → `users.id` |
| `attempt_no` | `SMALLINT` | – | | Lần thứ mấy học viên nộp bài này (1, 2, …) |
| `status` | `VARCHAR(12)` | – | `'IN_PROGRESS'` | `IN_PROGRESS`, `SUBMITTED` |
| `started_at` | `TIMESTAMP` | – | | Lúc bắt đầu |
| `submitted_at` | `TIMESTAMP` | ✓ | | Lúc nộp; bắt buộc khi `SUBMITTED` |
| `duration_seconds` | `INTEGER` | ✓ | | `min(submitted_at − started_at, 1800)` |
| `listen_count` | `SMALLINT` | ✓ | | Bài Nghe: số lần nghe client báo |
| `correct_count` | `SMALLINT` | ✓ | | Số câu đúng |
| `total_count` | `SMALLINT` | ✓ | | Số câu của bài |
| `score` | `SMALLINT` | ✓ | | 0–100 |
| `repeat_within_24h` | `BOOLEAN` | – | `FALSE` | Đã nộp cùng bài trong 24 giờ trước (tính lúc nộp, dùng cho độ tin cậy) |

### 2.5 `skill_exercise_attempt_answers`: câu trả lời

| Cột | Kiểu | Null | Mô tả |
|---|---|---|---|
| `attempt_id` | `BIGINT` | – | → `skill_exercise_attempts.id`, xóa theo lượt |
| `item_id` | `BIGINT` | – | → `skill_exercise_items.id` |
| `answer` | `VARCHAR(500)` | ✓ | Câu trả lời học viên gửi; `NULL` nếu bỏ trống |
| `is_correct` | `BOOLEAN` | – | Kết quả chấm |

Khóa chính `(attempt_id, item_id)`. Chỉ ghi khi nộp.

**Vì sao tách bảng thay vì một cột JSONB trong lượt làm:** thống kê theo câu và theo chủ điểm ("câu nào hay sai", "học viên yếu chủ điểm nào") chỉ cần `GROUP BY`, giống cách trang giáo viên đang đọc `minigame_round_questions` để ra "Từ hay sai".

---

## 3. Ràng buộc và quy tắc dữ liệu

| Quy tắc | Đặt ở đâu |
|---|---|
| Đọc, Nghe phải có `topic_id`; Ngữ pháp phải có `grammar_point_id` và không có `topic_id` | `CHECK` `ck_skill_exercise_target` |
| Đọc, Ngữ pháp phải có `passage`; Nghe phải có `transcript` | `CHECK` `ck_skill_exercise_content` |
| Bài `PUBLISHED` có `published_at`; bài Nghe đã `PUBLISHED` phải có `audio_url` | `CHECK` `ck_skill_exercise_published` |
| Mỗi chuỗi phiên bản chỉ có **một** bài `PUBLISHED` | Ứng dụng (khi xuất bản bản mới, chuyển bản cũ sang `ARCHIVED` trong cùng transaction) |
| Một phiên bản chỉ có tối đa một bản kế tiếp | Unique partial index `uk_skill_exercise_next_version` trên `previous_version_id` |
| Hai Admin không ghi đè cùng bản nháp | `lock_version` + JPA `@Version` |
| Câu hỏi có `position` 1–8, duy nhất trong bài | `CHECK` + `UNIQUE (exercise_id, position)` |
| 5–8 câu mỗi bài; đúng 4 lựa chọn trắc nghiệm; đáp án hợp lệ theo dạng câu | Ứng dụng (`ExerciseContentValidator`) vì phụ thuộc nhiều dòng và JSON |
| Mỗi học viên chỉ có **một** lượt `IN_PROGRESS` cho mỗi bài | Index duy nhất có điều kiện `uk_skill_attempt_open` |
| Lượt `SUBMITTED` phải có `submitted_at`, `score`, `correct_count`, `total_count` | `CHECK` `ck_skill_attempt_submitted` |
| `score` 0–100; `correct_count ≤ total_count` | `CHECK` |
| Không sửa bài đã `PUBLISHED` (chỉ tạo phiên bản mới) | Ứng dụng |

**Xóa dữ liệu**

| Khi | Xử lý |
|---|---|
| Xóa bài `DRAFT` chưa từng xuất bản | Xóa luôn câu hỏi (`ON DELETE CASCADE`). Bài đã có lượt làm không xóa được (`fk_skill_attempt_exercise` là `RESTRICT`) |
| Xóa tài khoản học viên | `AccountDataPurgeService` xóa `skill_exercise_attempts` của học viên (câu trả lời xóa theo `CASCADE`) |
| Xóa tài khoản Admin | `skill_exercises.created_by` thành `NULL` (`ON DELETE SET NULL`) |
| Xóa chủ đề / chủ điểm | Không xóa được khi còn bài trỏ tới (`RESTRICT`); dùng `is_active` để ẩn |
| Lượt `IN_PROGRESS` bỏ dở quá 24 giờ | Job dọn dẹp hằng ngày xóa |

---

## 4. Index và truy vấn sử dụng

| Index | Phục vụ truy vấn |
|---|---|
| `idx_skill_exercises_browse (skill, cefr_level, status)` | Danh sách bài cho học viên (lọc kỹ năng, CEFR, chỉ `PUBLISHED`); chọn bài cho Kế hoạch hôm nay |
| `idx_skill_exercises_topic (topic_id) WHERE topic_id IS NOT NULL` | Lọc theo chủ đề; ưu tiên chủ đề tuần lộ trình |
| `idx_skill_exercises_grammar (grammar_point_id) WHERE grammar_point_id IS NOT NULL` | Lọc theo chủ điểm |
| `idx_skill_exercises_admin (status, updated_at DESC)` | Trang Admin: bài nháp mới sửa |
| `uk_skill_item_position (exercise_id, position)` | Lấy câu hỏi theo thứ tự |
| `uk_skill_attempt_open (exercise_id, student_id) WHERE status = 'IN_PROGRESS'` | Bắt đầu làm bài (lấy lại lượt đang mở), chống tạo trùng |
| `idx_skill_attempts_student (student_id, submitted_at DESC) WHERE status = 'SUBMITTED'` | Lịch sử của học viên; tab trong hồ sơ học viên; "đã làm trong 7 ngày" |
| `idx_skill_attempts_student_exercise (student_id, exercise_id, submitted_at DESC)` | Tính `attempt_no`, `repeat_within_24h`; Kế hoạch hôm nay "đã làm bài này từ lúc tạo mục" |
| `idx_skill_attempts_open_started (started_at) WHERE status = 'IN_PROGRESS'` | Job dọn lượt bỏ dở |
| Khóa chính `(attempt_id, item_id)` của bảng câu trả lời | Đọc kết quả một lượt |
| `idx_skill_answers_item (item_id) WHERE is_correct = FALSE` | Thống kê câu hay sai |

Ví dụ truy vấn chọn bài cho Kế hoạch hôm nay (Thiết kế mục 9.4):

```sql
SELECT e.*
FROM skill_exercises e
WHERE e.skill = :skill
  AND e.cefr_level = :cefr
  AND e.status = 'PUBLISHED'
  AND NOT EXISTS (
      SELECT 1 FROM skill_exercise_attempts a
      WHERE a.exercise_id = e.id AND a.student_id = :studentId
        AND a.status = 'SUBMITTED' AND a.submitted_at >= :since7Days)
ORDER BY (e.topic_id = :roadmapTopicId) DESC NULLS LAST, e.published_at DESC
LIMIT 1;
```

---

## 5. Script migration

### 5.1 `V89__skill_practice_tables.sql`

```sql
-- Practice exercises for the skills that only had a placement score so far: reading, listening, grammar.
-- One row per exercise version; a published exercise is never edited in place (a new version replaces it).

CREATE TABLE grammar_points (
    id          SMALLSERIAL  PRIMARY KEY,
    code        VARCHAR(50)  NOT NULL,
    name_vi     VARCHAR(150) NOT NULL,
    name_en     VARCHAR(150) NOT NULL,
    cefr_level  VARCHAR(2)   NOT NULL,
    summary_vi  TEXT,
    sort_order  SMALLINT     NOT NULL DEFAULT 0,
    is_active   BOOLEAN      NOT NULL DEFAULT TRUE,
    CONSTRAINT uk_grammar_point_code UNIQUE (code),
    CONSTRAINT ck_grammar_point_cefr CHECK (cefr_level IN ('A1', 'A2', 'B1', 'B2', 'C1'))
);

CREATE TABLE skill_exercises (
    id                  BIGSERIAL    PRIMARY KEY,
    skill               VARCHAR(10)  NOT NULL,
    cefr_level          VARCHAR(2)   NOT NULL,
    topic_id            SMALLINT,
    grammar_point_id    SMALLINT,
    title               VARCHAR(200) NOT NULL,
    passage             TEXT,
    transcript          TEXT,
    audio_url           VARCHAR(500),
    audio_duration_s    SMALLINT,
    estimated_minutes   SMALLINT     NOT NULL DEFAULT 5,
    status              VARCHAR(10)  NOT NULL DEFAULT 'DRAFT',
    version             SMALLINT     NOT NULL DEFAULT 1,
    previous_version_id BIGINT,
    origin              VARCHAR(10)  NOT NULL,
    created_by          BIGINT,
    published_at        TIMESTAMP,
    created_at          TIMESTAMP    NOT NULL,
    updated_at          TIMESTAMP    NOT NULL,
    CONSTRAINT fk_skill_exercise_topic FOREIGN KEY (topic_id) REFERENCES topics (id),
    CONSTRAINT fk_skill_exercise_grammar FOREIGN KEY (grammar_point_id) REFERENCES grammar_points (id),
    CONSTRAINT fk_skill_exercise_previous FOREIGN KEY (previous_version_id) REFERENCES skill_exercises (id),
    CONSTRAINT fk_skill_exercise_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT ck_skill_exercise_skill CHECK (skill IN ('READING', 'LISTENING', 'GRAMMAR')),
    CONSTRAINT ck_skill_exercise_cefr CHECK (cefr_level IN ('A1', 'A2', 'B1', 'B2', 'C1')),
    CONSTRAINT ck_skill_exercise_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    CONSTRAINT ck_skill_exercise_origin CHECK (origin IN ('AI', 'MANUAL')),
    CONSTRAINT ck_skill_exercise_minutes CHECK (estimated_minutes BETWEEN 1 AND 30),
    CONSTRAINT ck_skill_exercise_version CHECK (version >= 1),
    CONSTRAINT ck_skill_exercise_target CHECK (
        (skill IN ('READING', 'LISTENING') AND topic_id IS NOT NULL AND grammar_point_id IS NULL)
        OR (skill = 'GRAMMAR' AND grammar_point_id IS NOT NULL AND topic_id IS NULL)),
    CONSTRAINT ck_skill_exercise_content CHECK (
        (skill IN ('READING', 'GRAMMAR') AND passage IS NOT NULL)
        OR (skill = 'LISTENING' AND transcript IS NOT NULL)),
    CONSTRAINT ck_skill_exercise_published CHECK (
        status <> 'PUBLISHED'
        OR (published_at IS NOT NULL AND (skill <> 'LISTENING' OR audio_url IS NOT NULL)))
);
CREATE INDEX idx_skill_exercises_browse ON skill_exercises (skill, cefr_level, status);
CREATE INDEX idx_skill_exercises_topic ON skill_exercises (topic_id) WHERE topic_id IS NOT NULL;
CREATE INDEX idx_skill_exercises_grammar ON skill_exercises (grammar_point_id) WHERE grammar_point_id IS NOT NULL;
CREATE INDEX idx_skill_exercises_admin ON skill_exercises (status, updated_at DESC);

CREATE TABLE skill_exercise_items (
    id               BIGSERIAL    PRIMARY KEY,
    exercise_id      BIGINT       NOT NULL,
    position         SMALLINT     NOT NULL,
    item_type        VARCHAR(20)  NOT NULL,
    prompt           JSONB        NOT NULL,
    options          JSONB,
    expected_answer  VARCHAR(500) NOT NULL,
    accepted_answers JSONB,
    explanation_vi   TEXT,
    CONSTRAINT fk_skill_item_exercise FOREIGN KEY (exercise_id) REFERENCES skill_exercises (id) ON DELETE CASCADE,
    CONSTRAINT uk_skill_item_position UNIQUE (exercise_id, position),
    CONSTRAINT ck_skill_item_position CHECK (position BETWEEN 1 AND 8),
    CONSTRAINT ck_skill_item_type CHECK (item_type IN (
        'MULTIPLE_CHOICE', 'TRUE_FALSE_NG', 'FILL_BLANK', 'MATCHING', 'ERROR_CORRECTION', 'ORDERING')),
    CONSTRAINT ck_skill_item_accepted CHECK (accepted_answers IS NULL OR jsonb_typeof(accepted_answers) = 'array')
);

CREATE TABLE skill_exercise_attempts (
    id                BIGSERIAL   PRIMARY KEY,
    exercise_id       BIGINT      NOT NULL,
    student_id        BIGINT      NOT NULL,
    attempt_no        SMALLINT    NOT NULL,
    status            VARCHAR(12) NOT NULL DEFAULT 'IN_PROGRESS',
    started_at        TIMESTAMP   NOT NULL,
    submitted_at      TIMESTAMP,
    duration_seconds  INTEGER,
    listen_count      SMALLINT,
    correct_count     SMALLINT,
    total_count       SMALLINT,
    score             SMALLINT,
    repeat_within_24h BOOLEAN     NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_skill_attempt_exercise FOREIGN KEY (exercise_id) REFERENCES skill_exercises (id),
    CONSTRAINT fk_skill_attempt_student FOREIGN KEY (student_id) REFERENCES users (id),
    CONSTRAINT ck_skill_attempt_status CHECK (status IN ('IN_PROGRESS', 'SUBMITTED')),
    CONSTRAINT ck_skill_attempt_no CHECK (attempt_no >= 1),
    CONSTRAINT ck_skill_attempt_score CHECK (score IS NULL OR score BETWEEN 0 AND 100),
    CONSTRAINT ck_skill_attempt_counts CHECK (
        correct_count IS NULL OR (correct_count >= 0 AND total_count > 0 AND correct_count <= total_count)),
    CONSTRAINT ck_skill_attempt_duration CHECK (duration_seconds IS NULL OR duration_seconds BETWEEN 0 AND 1800),
    CONSTRAINT ck_skill_attempt_listen CHECK (listen_count IS NULL OR listen_count >= 0),
    CONSTRAINT ck_skill_attempt_submitted CHECK (
        status <> 'SUBMITTED'
        OR (submitted_at IS NOT NULL AND score IS NOT NULL AND correct_count IS NOT NULL AND total_count IS NOT NULL))
);
CREATE UNIQUE INDEX uk_skill_attempt_open
    ON skill_exercise_attempts (exercise_id, student_id) WHERE status = 'IN_PROGRESS';
CREATE INDEX idx_skill_attempts_student
    ON skill_exercise_attempts (student_id, submitted_at DESC) WHERE status = 'SUBMITTED';
CREATE INDEX idx_skill_attempts_student_exercise
    ON skill_exercise_attempts (student_id, exercise_id, submitted_at DESC);
CREATE INDEX idx_skill_attempts_open_started
    ON skill_exercise_attempts (started_at) WHERE status = 'IN_PROGRESS';

CREATE TABLE skill_exercise_attempt_answers (
    attempt_id BIGINT       NOT NULL,
    item_id    BIGINT       NOT NULL,
    answer     VARCHAR(500),
    is_correct BOOLEAN      NOT NULL,
    CONSTRAINT pk_skill_attempt_answer PRIMARY KEY (attempt_id, item_id),
    CONSTRAINT fk_skill_answer_attempt FOREIGN KEY (attempt_id) REFERENCES skill_exercise_attempts (id) ON DELETE CASCADE,
    CONSTRAINT fk_skill_answer_item FOREIGN KEY (item_id) REFERENCES skill_exercise_items (id)
);
CREATE INDEX idx_skill_answers_item ON skill_exercise_attempt_answers (item_id) WHERE is_correct = FALSE;
```

### 5.2 `V__skill_practice_existing_constraints.sql` (PR tích hợp sau PR1)

```sql
-- Let the today plan and teacher assignments point at the new skill exercises.

ALTER TABLE today_plan_items DROP CONSTRAINT ck_today_plan_item_type;
ALTER TABLE today_plan_items ADD CONSTRAINT ck_today_plan_item_type CHECK (type IN (
    'VOCABULARY_REVIEW', 'ROADMAP_MODULE', 'PRONUNCIATION',
    'SPEAKING', 'ASSIGNMENT', 'VOCABULARY_TOPIC', 'SKILL_EXERCISE'));

ALTER TABLE assignments DROP CONSTRAINT assignments_module_type_check;
ALTER TABLE assignments ADD CONSTRAINT assignments_module_type_check CHECK (module_type IN (
    'PRONUNCIATION', 'VOCABULARY', 'SPEAKING', 'READING', 'LISTENING', 'GRAMMAR'));
```

### 5.3 `V90__skill_practice_foundation_and_grammar_catalog.sql`

```sql
-- V90 bổ sung lock_version, published_by và unique partial index cho previous_version_id.
-- Migration cũng seed 30 chủ điểm đã biên soạn cho A1–B2; dưới đây là phần trích.
INSERT INTO grammar_points
    (code, name_vi, name_en, cefr_level, summary_vi, sort_order, is_active)
VALUES
('PRESENT_SIMPLE', 'Thì hiện tại đơn', 'Present simple', 'A1',
 'Diễn tả thói quen, lịch trình và sự thật; động từ ngôi thứ ba số ít thường thêm -s hoặc -es.', 20, TRUE),
('PAST_SIMPLE', 'Thì quá khứ đơn', 'Past simple', 'A2',
 'Diễn tả sự việc đã xảy ra và kết thúc trong quá khứ bằng động từ có quy tắc hoặc dạng bất quy tắc.', 10, TRUE),
('PRESENT_PERFECT', 'Thì hiện tại hoàn thành', 'Present perfect', 'B1',
 'Dùng have hoặc has với quá khứ phân từ cho trải nghiệm, kết quả hiện tại và sự việc kéo dài đến hiện tại.', 10, TRUE);
-- Bộ đầy đủ 30 chủ điểm A1–B2 nằm trong migration V90.
```

V89 và V90 được giữ riêng vì V89 đã merge trước PR1. Migration tích hợp Today Plan và Assignment sẽ lấy số Flyway kế tiếp ở PR tương ứng, không sửa lại hai migration đã có.

---

## 6. Ánh xạ JPA

| Bảng | Entity | Ghi chú |
|---|---|---|
| `grammar_points` | `GrammarPoint` (`Short id`) | |
| `skill_exercises` | `SkillExercise` | `@Enumerated(STRING)` cho `skill`, `cefrLevel`, `status`, `origin`; `topic`, `grammarPoint`, `previousVersion`, `createdBy` là `@ManyToOne(fetch = LAZY)` |
| `skill_exercise_items` | `SkillExerciseItem` | `prompt`, `options`, `acceptedAnswers` kiểu `JsonNode` với `@JdbcTypeCode(SqlTypes.JSON)` như `MinigameRoundQuestion` |
| `skill_exercise_attempts` | `SkillExerciseAttempt` | `exercise`, `student` LAZY |
| `skill_exercise_attempt_answers` | `SkillExerciseAttemptAnswer` | Khóa ghép `@IdClass` hoặc `@EmbeddedId (attemptId, itemId)` |

Không dùng `@OneToMany` từ bài sang lượt làm (bảng lượt làm tăng không giới hạn); đọc qua repository.

---

## 7. Dữ liệu ví dụ

```
skill_exercises
 id | skill   | cefr | topic_id | grammar_point_id | title                      | status    | version | origin
 12 | READING | A2   | 3        | NULL             | A weekend in Da Lat        | PUBLISHED | 1       | AI
 13 | GRAMMAR | B1   | NULL     | 6                | Present perfect: ever/never | PUBLISHED | 2       | MANUAL   (previous_version_id = 9, bản 9 đã ARCHIVED)

skill_exercise_items (bài 12)
 id  | position | item_type        | expected_answer | accepted_answers
 101 | 1        | MULTIPLE_CHOICE  | B               | NULL
 102 | 2        | TRUE_FALSE_NG    | NOT_GIVEN       | NULL
 103 | 3        | FILL_BLANK       | waterfall       | ["waterfalls"]

skill_exercise_attempts
 id  | exercise_id | student_id | attempt_no | status    | score | correct/total | duration_s | repeat_within_24h
 501 | 12          | 7          | 1          | SUBMITTED | 67    | 4/6           | 412        | false
 502 | 12          | 7          | 2          | SUBMITTED | 100   | 6/6           | 180        | true

skill_exercise_attempt_answers (lượt 501)
 attempt_id | item_id | answer    | is_correct
 501        | 101     | B         | true
 501        | 102     | FALSE     | false
 501        | 103     | waterfall | true
```

Lượt 501 tạo một dòng `learning_events` (`SKILL_EXERCISE_COMPLETED`, `source_reference = '501'`, `score = 67`). Dòng `learner_skill_states` của học viên 7, kỹ năng `READING`, chuyển `source` sang `PRACTICE`.
