# Module 5 – Sau MVP: F6 Tiến bộ theo ngày và F7 Mốc thành tích

Tài liệu phân tích, thiết kế và chia bước thực hiện cho 2 chức năng sau MVP trong [Phạm vi](adaptive_learning_scope.md) (F6, F7) và [Thiết kế](adaptive_learning_design.md) mục 7, 8.4. F8 (Reading/Listening) cần thiết kế riêng, không thuộc tài liệu này.

| | F6 – Tiến bộ theo ngày | F7 – Mốc thành tích |
|---|---|---|
| Người học thấy | Hôm nay học bao lâu, kỹ năng nào tăng/giảm trong 7 ngày, biểu đồ 7/30/90 ngày | Các mốc đã đạt (streak, xong tuần, kỹ năng 80 điểm…), mốc sắp đạt, thông báo khi đạt |
| Bảng mới | `learner_progress_snapshots` | `learner_milestones` |
| API mới | `GET /learner/progress/summary`, `GET /learner/progress/history` | `GET /learner/milestones` |
| Phụ thuộc | Learner Model, Study Time, Roadmap progress (đã có) | F6 dùng "mốc tiếp theo" của F7 trong summary |
| Ước lượng | 4–5 ngày | 3–4 ngày |
| Trạng thái | ✅ Đã làm (12/10/2026), đã nối `nextMilestone` từ F7 | ✅ Đã làm (15/10/2026) |

---

## 1. Hiện trạng có thể dùng lại

| Đã có | Ở đâu | Dùng cho |
|---|---|---|
| Sự kiện học tập, xử lý nền, chống trùng | `learning_events`, `LearningEventProcessor`, `LearningEventRouter` | Cả F6 và F7 chạy như một consumer mới |
| Thứ tự consumer theo stage | `LearningEventConsumerStage`: `ROADMAP_PROGRESS → LEARNER_MODEL → STUDY_TIME → PROGRESS_SNAPSHOT → MILESTONE → PLAN_CACHE` | F7 dùng `MILESTONE`, sau khi F6 đã ghi snapshot |
| Điểm năng lực hiện tại | `learner_profiles` (`overall_mastery`, `total_activities`, `cefr_level`), `learner_skill_states` (`mastery`, `confidence`, `source`) | Snapshot (F6), mốc kỹ năng và số hoạt động (F7) |
| Thời gian học theo ngày | `student_daily_activity` (`measured_seconds`, `estimated_seconds`, `activity_count`), `StudyTimeService` | Snapshot, phần "hôm nay" của summary |
| Tiến độ roadmap | `RoadmapProgressService`; consumer phát `ROADMAP_MODULE_COMPLETED`, `ROADMAP_WEEK_COMPLETED`, `ROADMAP_COMPLETED` | Snapshot (tuần hiện tại, số module xong), mốc roadmap |
| Streak | `student_stats.current_streak` (cập nhật lúc học, trước khi event được xử lý) | Mốc streak, snapshot |
| Thông báo | `NotificationOutboxService.enqueue(recipientId, type, title, body, idempotencyKey)`, chạy trong transaction của người gọi; gửi ngay sau commit | Thông báo khi đạt mốc |
| Xoá dữ liệu khi xoá tài khoản | `AccountDataPurgeService` | Thêm 2 bảng mới |

**Điểm cần lưu ý từ code hiện tại:**
- Điểm năng lực **không tự giảm** theo thời gian, nên "giảm" trong F6 chỉ xảy ra do kết quả học mới kém đi.
- Kỹ năng Reading/Listening/Grammar chỉ có điểm từ placement (`source = PLACEMENT`). Không được tính là "tiến bộ" và không được trao mốc kỹ năng.
- `current_streak` chỉ cập nhật khi người học học. Nếu nghỉ một ngày, giá trị trong DB vẫn là số cũ cho tới lần học sau, nên không dùng để hiển thị streak "hôm nay" mà không kiểm tra `last_activity_date`.
- Migration thực tế: **`V76` cho F6, `V86` cho F7**. `V78` đã được dùng để tinh chỉnh ngân hàng câu hỏi placement và `V79–V85` đã thuộc các chức năng khác, nên không được tái sử dụng số cũ.

---

## 2. F6 – Tiến bộ theo ngày

### 2.1 Yêu cầu

1. Mỗi ngày học viên có học thì lưu một "ảnh chụp": CEFR, điểm tổng, điểm từng kỹ năng, thời gian học, số hoạt động, streak, tiến độ roadmap.
2. **Tóm tắt:**
   - hôm nay học bao lâu;
   - 2 kỹ năng cần tập trung;
   - kỹ năng nào tăng/giảm so với 7 ngày trước;
   - mốc sắp đạt.
3. **Lịch sử 7/30/90 ngày** để vẽ biểu đồ. Ngày không học vẫn có điểm (giữ giá trị ngày gần nhất), thời gian = 0.

### 2.2 Quyết định thiết kế

| Vấn đề | Thiết kế gốc | Đề xuất | Lý do |
|---|---|---|---|
| Khi nào ghi snapshot | Cron 23:55 mỗi tối | **Cập nhật ngay sau mỗi sự kiện học tập** (consumer `PROGRESS_SNAPSHOT`), cộng job đối soát lúc 00:15 cho ngày hôm trước | Cron 23:55 bỏ sót hoạt động từ 23:55–24:00 và dồn tải vào một thời điểm. Cập nhật theo sự kiện thì snapshot hôm nay luôn đúng, summary đọc được ngay trong ngày |
| Ngày của snapshot | Ngày chạy job | Ngày của `occurredAt` của sự kiện, theo giờ Việt Nam (giống `StudyTimeConsumer`) | Sự kiện bị xử lý trễ qua nửa đêm vẫn rơi đúng ngày học |
| Ngày không học | Không có dòng | Giữ nguyên: không ghi dòng; API lịch sử tự điền giá trị gần nhất | Bảng nhỏ (1 dòng/học viên/ngày có học); mobile không phải tự lấp ngày trống, giống `study-time` |
| Dữ liệu kỹ năng | jsonb `skills` | jsonb `{ "VOCABULARY": { "mastery", "confidence", "source" } }` | Số kỹ năng có thể tăng (F8) mà không phải đổi bảng |

### 2.3 Dữ liệu – `V76__learner_progress_snapshots.sql`

```sql
CREATE TABLE learner_progress_snapshots (
    id                 BIGSERIAL PRIMARY KEY,
    student_id         BIGINT       NOT NULL REFERENCES users(id),
    snapshot_date      DATE         NOT NULL,
    cefr_level         VARCHAR(2),
    overall_mastery    NUMERIC(5,2),
    skills             JSONB        NOT NULL DEFAULT '{}'::jsonb,
    measured_seconds   INT          NOT NULL DEFAULT 0,
    estimated_seconds  INT          NOT NULL DEFAULT 0,
    activity_count     INT          NOT NULL DEFAULT 0,
    current_streak     INT          NOT NULL DEFAULT 0,
    roadmap_version    INT,
    roadmap_week       INT,
    completed_modules  INT,
    total_modules      INT,
    updated_at         TIMESTAMP    NOT NULL,
    CONSTRAINT uq_progress_snapshot UNIQUE (student_id, snapshot_date)
);
CREATE INDEX idx_progress_snapshot_student_date ON learner_progress_snapshots (student_id, snapshot_date DESC);
```

Truy cập qua entity `LearnerProgressSnapshot` và `LearnerProgressSnapshotRepository` (Spring Data), không viết SQL thô.

### 2.4 Ghi snapshot – `ProgressSnapshotConsumer`

- **Stage:** `PROGRESS_SNAPSHOT` (thêm vào enum, giữa `STUDY_TIME` và `MILESTONE`). Chạy sau Learner Model và Study Time nên đọc được điểm và thời gian mới.
- **Nhận các sự kiện:** mọi sự kiện có hoạt động học (`VOCAB_REVIEWED`, `VOCAB_ROUND_COMPLETED`, `PRONUNCIATION_PRACTICED`, `SPEAKING_SESSION_EVALUATED`, `ASSIGNMENT_GRADED`, `PLACEMENT_COMPLETED`) và `ROADMAP_*`.
- **Các bước `apply(event)`:**
  1. `date = event.occurredAt` theo giờ Việt Nam.
  2. Đọc `LearnerProfile` và danh sách `LearnerSkillState` của học viên; dòng `student_daily_activity` của `date`; `student_stats.current_streak`; tiến độ roadmap hiện tại (`roadmapVersion`, `currentWeek`, `completedModules`, `totalModules`).
  3. Tìm snapshot `(studentId, date)`; chưa có thì tạo mới. Ghi đè toàn bộ cột bằng giá trị vừa đọc (không cộng dồn), nên xử lý lại một sự kiện không làm sai số liệu.
  4. Lưu. Nếu 2 sự kiện cùng học viên chạy song song cùng tạo dòng mới, ràng buộc `UNIQUE` chặn dòng thứ hai; transaction đó lỗi và processor xử lý lại sự kiện như các lỗi khác.
- Roadmap progress tính khá nặng. Chỉ gọi khi sự kiện là `ROADMAP_*` hoặc snapshot chưa có số roadmap; các trường hợp còn lại giữ số đã lưu.

### 2.5 Job đối soát – `ProgressSnapshotReconcileJob`

- `@Scheduled(cron = "0 15 0 * * *", zone = "Asia/Ho_Chi_Minh")`.
- Tìm học viên có `student_daily_activity` ngày hôm qua nhưng chưa có snapshot ngày đó (ví dụ sự kiện lỗi). Với mỗi học viên, gọi cùng hàm ghi snapshot ở 2.4.
- Chạy nhiều instance cùng lúc vẫn an toàn: thao tác ghi là ghi đè và có ràng buộc `UNIQUE`.

### 2.6 API

Tất cả: `@PreAuthorize("hasRole('STUDENT')")`, học viên lấy từ token, `Cache-Control: no-store`, đặt trong `AdaptiveLearningController`.

#### `GET /api/v1/learner/progress/summary`

```json
{
  "success": true,
  "message": "Thành công",
  "data": {
    "cefr": "A2",
    "overallMastery": 58.40,
    "currentRoadmap": {
      "roadmapVersion": 2,
      "week": 3,
      "moduleKey": "SPEAKING:12"
    },
    "today": {
      "totalMinutes": 24,
      "measuredMinutes": 18,
      "estimatedMinutes": 6,
      "activityCount": 5
    },
    "streak": {
      "current": 6,
      "studiedToday": true
    },
    "focusSkills": [
      "PRONUNCIATION",
      "SPEAKING"
    ],
    "changes": {
      "comparedWith": "2026-10-05",
      "skills": [
        {
          "skill": "VOCABULARY",
          "from": 67.00,
          "to": 71.20,
          "delta": 4.20
        },
        {
          "skill": "PRONUNCIATION",
          "from": 52.00,
          "to": 49.50,
          "delta": -2.50
        }
      ]
    },
    "nextMilestone": {
      "type": "STREAK",
      "key": "7",
      "current": 6,
      "target": 7,
      "progressPercent": 85.71
    }
  },
  "timestamp": "2026-10-12T08:00:00"
}
```

| Trường | Cách tính |
|---|---|
| `today` | Gọi lại `StudyTimeService` (cùng số với `/learner/study-time`) |
| `streak.current` | `current_streak` nếu `last_activity_date` là hôm nay hoặc hôm qua; ngược lại 0 |
| `focusSkills` | Tối đa 2 kỹ năng `source = PRACTICE` có `mastery` thấp nhất. Chưa có kỹ năng nào thì `[]` |
| `changes.skills` | So điểm hiện tại với snapshot mốc: snapshot gần nhất có `snapshot_date ≤ hôm nay − 7`. Không có thì lấy snapshot cũ nhất trong 7 ngày (học viên mới). Chỉ kỹ năng `PRACTICE`, bỏ chênh lệch dưới 0,5 điểm, sắp theo trị tuyệt đối giảm dần |
| `changes.comparedWith` | Ngày của snapshot mốc; `null` khi chưa có snapshot (khi đó `changes.skills = []`) |
| `nextMilestone` | Từ F7: mốc chưa đạt có `current / target` lớn nhất, cùng dạng phần tử `upcoming` của API mốc (mục 3.5); `null` khi không còn mốc phù hợp |

**Lỗi:** `409` `5017` khi chưa làm placement (giống Profile).

#### `GET /api/v1/learner/progress/history?range=7d|30d|90d`

```json
{
  "success": true,
  "message": "Thành công",
  "data": {
    "range": "30d",
    "timezone": "Asia/Ho_Chi_Minh",
    "days": [
      {
        "date": "2026-09-13",
        "studied": false,
        "totalMinutes": 0,
        "activityCount": 0,
        "overallMastery": null,
        "skills": {}
      },
      {
        "date": "2026-09-14",
        "studied": true,
        "totalMinutes": 22,
        "activityCount": 4,
        "overallMastery": 55.10,
        "skills": {
          "VOCABULARY": 66.00,
          "PRONUNCIATION": 50.20
        }
      },
      {
        "date": "2026-09-15",
        "studied": false,
        "totalMinutes": 0,
        "activityCount": 0,
        "overallMastery": 55.10,
        "skills": {
          "VOCABULARY": 66.00,
          "PRONUNCIATION": 50.20
        }
      }
    ]
  },
  "timestamp": "2026-10-12T08:00:00"
}
```

- `range` mặc định `30d`; giá trị khác `7d`, `30d`, `90d` → `400` `4001`.
- `days` luôn đủ số ngày, cũ → mới, phần tử cuối là hôm nay.
- Ngày không có snapshot: `studied = false`, thời gian 0, điểm lấy từ snapshot gần nhất trước đó. Trước snapshot đầu tiên thì điểm là `null`.
- Đọc: 1 truy vấn snapshot trong khoảng `[from, today]`, cộng 1 truy vấn snapshot gần nhất trước `from` để có giá trị lấp ngày đầu.

### 2.7 Các bước thực hiện F6

| Bước | Việc | File | Kiểm tra |
|---|---|---|---|
| 1 | Migration `V76`, entity, repository (`findByStudentIdAndSnapshotDate`, `findByStudentIdAndSnapshotDateBetweenOrderBySnapshotDate`, `findFirstByStudentIdAndSnapshotDateLessThanEqualOrderBySnapshotDateDesc`) | `V76__learner_progress_snapshots.sql`, `entity/adaptive/LearnerProgressSnapshot.java`, `repository/adaptive/LearnerProgressSnapshotRepository.java` | IT Postgres: migration chạy, mapping `validate` qua, `UNIQUE` chặn trùng |
| 2 | Thêm stage `PROGRESS_SNAPSHOT`; `ProgressSnapshotWriter.write(studentId, date)` (dùng chung cho consumer và job); `ProgressSnapshotConsumer` | `LearningEventConsumerStage.java`, `service/adaptive/progress/ProgressSnapshotWriter.java`, `ProgressSnapshotConsumer.java` | Unit: ghi đúng các cột; xử lý lại cùng sự kiện ra cùng kết quả; sự kiện 23:59 ghi vào đúng ngày |
| 3 | Job đối soát 00:15 | `scheduler/ProgressSnapshotReconcileJob.java` (+ query "có activity hôm qua mà chưa có snapshot") | Unit: chỉ ghi học viên còn thiếu |
| 4 | `ProgressSummaryService` + DTO; `nextMilestone` được F7 cung cấp | `service/adaptive/progress/ProgressSummaryService.java`, `dto/response/adaptive/ProgressSummaryResponse.java` | Unit: chọn snapshot mốc; `focusSkills` chỉ lấy `PRACTICE`; học viên mới chưa có snapshot |
| 5 | `ProgressHistoryService` + DTO, điền ngày trống | `ProgressHistoryService.java`, `ProgressHistoryResponse.java` | Unit: đủ số ngày, lấp đúng, `range` sai → 400 |
| 6 | 2 endpoint trong `AdaptiveLearningController` | | Test controller: quyền STUDENT, `no-store` |
| 7 | Xoá tài khoản xoá `learner_progress_snapshots` | `AccountDataPurgeService` | Test purge |
| 8 | Tài liệu mobile: thêm mục "Tiến bộ" vào `mobile_integration_guide.md`, ghi vào changelog API | `docs/adaptive_learning/` | |

**Xong khi:**
- Sau mỗi hoạt động, snapshot hôm nay đổi trong vài giây.
- Summary và history trả đúng số trên môi trường thật.
- Xử lý lại sự kiện không làm sai snapshot.

---

## 3. F7 – Mốc thành tích

### 3.1 Danh mục mốc

| `type` | `key` | Điều kiện đạt | Nguồn dữ liệu | Thông báo (O5) |
|---|---|---|---|---|
| `STREAK` | `7`, `14`, `30` | `current_streak ≥ key` | `student_stats` | ✓ |
| `ACTIVITY_COUNT` | `10`, `50`, `100` | `total_activities ≥ key` | `learner_profiles` | |
| `SKILL_MASTERY` | `{SKILL}:60`, `{SKILL}:80` | Kỹ năng `source = PRACTICE` có `mastery ≥` ngưỡng | `learner_skill_states` | |
| `ROADMAP_MODULE` | `{version}:{moduleKey}` | Sự kiện `ROADMAP_MODULE_COMPLETED` | payload sự kiện | |
| `ROADMAP_WEEK` | `{version}:{week}` | Sự kiện `ROADMAP_WEEK_COMPLETED` | payload sự kiện | ✓ |
| `ROADMAP` | `{version}` | Sự kiện `ROADMAP_COMPLETED` | payload sự kiện | ✓ |

**Quy tắc chung:**
- **Mỗi `(học viên, type, key)` chỉ đạt một lần.** Streak bị đứt rồi đạt lại 7 ngày thì không tính mốc mới; mốc giữ nguyên ngày đạt đầu tiên.
- **Mốc không bị thu hồi**, kể cả khi điểm kỹ năng giảm lại dưới ngưỡng.
- **Kỹ năng chỉ có điểm placement không được trao mốc**, để học viên không nhận mốc khi chưa luyện gì.
- **Làm lại placement sinh roadmap mới (`version` mới):** mốc module/tuần/roadmap tính lại theo version mới; mốc của version cũ vẫn giữ.
- **Danh mục mốc nằm ở một chỗ** (`MilestoneCatalog`), để thêm mốc không phải sửa nhiều nơi.

### 3.2 Dữ liệu – `V86__learner_milestones.sql`

```sql
CREATE TABLE learner_milestones (
    id              BIGSERIAL PRIMARY KEY,
    student_id      BIGINT       NOT NULL REFERENCES users(id),
    milestone_type  VARCHAR(30)  NOT NULL,
    milestone_key   VARCHAR(200) NOT NULL,
    achieved_at     TIMESTAMP    NOT NULL,
    payload         JSONB        NOT NULL DEFAULT '{}'::jsonb,
    source_event_id UUID,
    CONSTRAINT uq_learner_milestone UNIQUE (student_id, milestone_type, milestone_key)
);
CREATE INDEX idx_learner_milestone_student ON learner_milestones (student_id, achieved_at DESC);
```

`payload` lưu thông tin để hiển thị, ví dụ `{ "roadmapVersion": 2, "weekNumber": 3 }` hoặc `{ "skill": "VOCABULARY", "threshold": 80, "mastery": 81.2 }`.

### 3.3 Phát hiện mốc – `MilestoneConsumer`

- **Stage:** `MILESTONE`, chạy sau Learner Model, Study Time và snapshot, nên đọc được điểm và số hoạt động mới. Chạy trong cùng transaction với các consumer trước: mốc chỉ được lưu khi cả sự kiện xử lý xong.
- **Nhận các sự kiện:** mọi sự kiện hoạt động học, cộng `ROADMAP_MODULE_COMPLETED`, `ROADMAP_WEEK_COMPLETED`, `ROADMAP_COMPLETED`.
- **Các bước `apply(event)`:**
  1. Tạo danh sách mốc ứng viên:
     - sự kiện hoạt động: kiểm tra `STREAK`, `ACTIVITY_COUNT`, `SKILL_MASTERY` theo bảng 3.1;
     - sự kiện `ROADMAP_*`: tạo đúng 1 mốc từ payload.
  2. Đọc các mốc đã đạt của học viên (1 truy vấn); bỏ ứng viên đã có.
  3. Lưu từng mốc mới với `achieved_at = event.occurredAt`.
  4. Mốc có thông báo: gọi `notificationOutboxService.enqueue(studentId, SYSTEM, title, body, "milestone:{studentId}:{type}:{key}")`. Khoá idempotency chặn gửi trùng khi sự kiện bị xử lý lại.
- **Nhiều mốc đạt trong một sự kiện** (ví dụ streak 7 và 10 hoạt động): lưu tất cả, nhưng **gửi tối đa 1 thông báo** cho mốc quan trọng nhất (thứ tự `ROADMAP > ROADMAP_WEEK > STREAK`), tránh dồn thông báo.

**Nội dung thông báo:**

| Mốc | Tiêu đề | Nội dung |
|---|---|---|
| `STREAK:7/14/30` | "🔥 Chuỗi {n} ngày!" | "Bạn đã học liên tục {n} ngày. Giữ vững phong độ nhé!" |
| `ROADMAP_WEEK` | "Hoàn thành tuần {week}" | "Bạn đã xong tuần {week} của lộ trình. Tuần tiếp theo đã mở." |
| `ROADMAP` | "🎉 Hoàn thành lộ trình" | "Bạn đã hoàn thành toàn bộ lộ trình {cefr}. Làm bài kiểm tra để lên trình độ mới!" |

### 3.4 Mốc sắp tới

`MilestoneProgressService.upcoming(studentId)`: với mỗi loại có ngưỡng, lấy ngưỡng nhỏ nhất chưa đạt.

| Loại | `current` | `target` |
|---|---|---|
| `STREAK` | streak hiện tại (0 nếu đã đứt, theo cách tính ở 2.6) | 7 / 14 / 30 |
| `ACTIVITY_COUNT` | `total_activities` | 10 / 50 / 100 |
| `SKILL_MASTERY` | `mastery` của kỹ năng `PRACTICE` gần ngưỡng nhất | 60 / 80 |
| `ROADMAP_WEEK` | số module đã xong của tuần hiện tại | tổng module của tuần |

- "Mốc tiếp theo" trong F6 = mốc sắp tới có `current / target` lớn nhất; hoà thì ưu tiên theo thứ tự bảng.
- Thứ tự hoà này chỉ dùng để chọn `nextMilestone` cho UI, **không phải** thứ tự notification ở mục 3.3.
- Đã đạt hết mốc của một loại thì loại đó không có trong `upcoming`.

### 3.5 API – `GET /api/v1/learner/milestones`

```json
{
  "success": true,
  "message": "Thành công",
  "data": {
    "achieved": [
      {
        "type": "ROADMAP_WEEK",
        "key": "2:3",
        "achievedAt": "2026-10-11T20:15:00",
        "payload": {
          "roadmapVersion": 2,
          "weekNumber": 3
        }
      },
      {
        "type": "STREAK",
        "key": "7",
        "achievedAt": "2026-10-10T08:02:00",
        "payload": {
          "streak": 7
        }
      }
    ],
    "upcoming": [
      {
        "type": "STREAK",
        "key": "14",
        "current": 9,
        "target": 14,
        "progressPercent": 64.29
      },
      {
        "type": "ACTIVITY_COUNT",
        "key": "50",
        "current": 42,
        "target": 50,
        "progressPercent": 84.00
      },
      {
        "type": "SKILL_MASTERY",
        "key": "VOCABULARY:80",
        "current": 71.20,
        "target": 80,
        "progressPercent": 89.00
      }
    ]
  },
  "timestamp": "2026-10-12T08:00:00"
}
```

- `achieved` sắp mới → cũ, tối đa 100 mục (đủ cho học viên bình thường; không cần phân trang ở bản đầu).
- Mobile tự dịch theo `type`/`key` (giống `reasonCode` của Today Plan); `payload` chứa số để chèn vào câu.

### 3.6 Các bước thực hiện F7

| Bước | Việc | File | Kiểm tra |
|---|---|---|---|
| 1 | Migration `V86`, entity, repository và atomic store (`INSERT ... ON CONFLICT DO NOTHING`) | `V86__learner_milestones.sql`, `entity/adaptive/LearnerMilestone.java`, `repository/adaptive/LearnerMilestoneRepository.java`, `LearnerMilestoneStore.java` | IT Postgres: `UNIQUE` chặn trùng |
| 2 | `MilestoneType` enum, `MilestoneCatalog` (ngưỡng, loại có thông báo, mẫu thông báo) | `entity/enums/MilestoneType.java`, `service/adaptive/milestone/MilestoneCatalog.java` | |
| 3 | `MilestoneDetector`: nhận trạng thái hiện tại (streak, tổng hoạt động, điểm kỹ năng, sự kiện roadmap), trả danh sách mốc ứng viên; logic thuần, không đụng DB | `MilestoneDetector.java` | Unit: đúng ngưỡng; kỹ năng `PLACEMENT` không được mốc; nhiều mốc cùng lúc |
| 4 | `MilestoneConsumer`: lọc mốc đã có, lưu, gửi tối đa 1 thông báo | `MilestoneConsumer.java` | Unit: xử lý lại sự kiện không tạo mốc trùng, không gửi trùng; IT: chạy cùng transaction với Learner Model |
| 5 | `MilestoneProgressService` (achieved + upcoming) và endpoint | `MilestoneProgressService.java`, `dto/response/adaptive/MilestonesResponse.java`, `AdaptiveLearningController` | Unit: ngưỡng tiếp theo đúng; hết mốc thì không có trong `upcoming` |
| 6 | Nối `nextMilestone` vào summary của F6 | `ProgressSummaryService` | Unit |
| 7 | Xoá tài khoản xoá `learner_milestones` | `AccountDataPurgeService` | |
| 8 | Tài liệu mobile + changelog; danh sách câu tiếng Việt cho từng `type` | `docs/adaptive_learning/` | |

**Xong khi:**
- Đạt streak 7, xong một tuần roadmap, hoặc một kỹ năng vượt 60 thì có mốc trong vài giây.
- Mốc streak và tuần có thông báo, gửi đúng 1 lần.
- Xử lý lại sự kiện không tạo mốc hay thông báo trùng.

---

## 4. Thứ tự làm và chia việc

| Ngày | Dev A (event, năng lực) | Dev B (API, roadmap) |
|---|---|---|
| 1 | F6 bước 1–2 (bảng, consumer snapshot) | F7 bước 1–3 (bảng, danh mục, detector) |
| 2 | F6 bước 3 (job đối soát) + IT | F7 bước 4 (consumer, thông báo) + IT |
| 3 | F6 bước 4–5 (summary, history) | F7 bước 5 (API mốc) |
| 4 | F6 bước 6–7, nối F7 bước 6 | F7 bước 7, test thông báo trên máy thật |
| 5 | Tài liệu mobile, chạy thử trên môi trường thật (cả hai) | |

- 2 phần độc lập cho tới bước "nối `nextMilestone`" (F7 bước 6). Hai bên thống nhất trước chữ ký `MilestoneProgressService.next(studentId)`.
- Không ai sửa consumer của người kia. `LearningEventConsumerStage` chỉ thêm 1 giá trị (`PROGRESS_SNAPSHOT`), do Dev A thêm ngày 1.

---

## 5. Rủi ro và câu hỏi cần chốt

| # | Vấn đề | Đề xuất mặc định |
|---|---|---|
| R1 | Học viên đang dùng đã vượt ngưỡng (ví dụ streak 20) sẽ nhận nhiều mốc cùng lúc ở lần học đầu tiên sau khi deploy F7 | Chấp nhận (chưa có người dùng production). Nếu đã có: migration backfill riêng thêm sẵn mốc đã đạt với `payload.backfilled = true` và không gửi thông báo |
| R2 | Mốc streak dựa vào `student_stats`, được cập nhật ở nhiều module khác nhau | Giữ; nếu thấy lệch thì kiểm tra các chỗ ghi streak, không tính lại trong F7 |
| R3 | Snapshot ghi khi sự kiện được xử lý, nên điểm là điểm lúc xử lý chứ không phải đúng lúc học | Chấp nhận: độ trễ chỉ vài giây; sự kiện bị trễ qua ngày vẫn vào đúng ngày học |
| R4 | Số lần ghi DB tăng thêm 1–2 lần mỗi sự kiện | Nhỏ so với các consumer hiện có; theo dõi thời gian xử lý sự kiện sau khi bật |
| Q1 | Mốc nào gửi thông báo (O5)? | Streak, xong tuần, xong roadmap |
| Q2 | Streak đứt rồi đạt lại có tính mốc mới không? | Không (mỗi mốc một lần) |
| Q3 | Có cần thông báo trong app (popup chúc mừng) ngoài push không? | Mobile so `achieved` với danh sách đã hiển thị để tự hiện popup; backend không cần thêm API |
