# Tài liệu Thay đổi & Tích hợp Mobile: Toàn bộ cập nhật Lớp học & Tính năng mới (07/11/2026 – 08/11/2026)

> **Quy ước chung hệ thống:**
> - Base path: `/api/v1`
> - Header xác thực bắt buộc: `Authorization: Bearer <accessToken>`
> - Định dạng phản hồi: Tất cả API thành công đều bọc trong `ApiResponse<T>`:
>   ```json
>   {
>     "success": true,
>     "message": "Thành công",
>     "data": { ... },
>     "timestamp": "2026-11-08T16:30:00"
>   }
>   ```
> - Định dạng lỗi: Phản hồi lỗi theo `ErrorResponse` (`success: false`, `code: <int>`, `message: <string>`). Ứng dụng mobile luôn phân nhánh logic theo `code` (mã số), không dựa vào text `message`.

---

## PHẦN 1. BẢNG TỔNG HỢP TẤT CẢ COMMIT (07/11/2026 – 08/11/2026)

### 1.1. Backend (`english-app-backend/english_app`)

| Commit Hash | Thời gian (UTC+7) | Thông điệp commit | Tác động trực tiếp đến Mobile |
|---|---|---|---|
| `b8c1edc` | 2026-11-08 16:24:05 | `feat(classroom): support custom deadlines, waitlist queue, late joiner grace period, and course content access` | **Rất lớn**: Thêm hạn nộp riêng `customDeadlineAt`, hàng đợi `WAITLISTED`, ân hạn 7 ngày cho học viên vào muộn, cho phép nộp bài khóa đã kết thúc nếu có gia hạn hợp lệ, mở quyền truy cập học liệu lớp. |
| `ad566a0` | 2026-11-08 15:12:08 | `feat(classroom): implement Phase 5 leaderboard, alumni access, week suggestions, and copy week` | **Lớn**: Bổ sung API Bảng xếp hạng lớp học (`leaderboard`), quyền xem lại cho cựu học viên (`alumni`), migrate giáo trình cũ. |
| `0bbb5b5` | 2026-11-08 14:45:33 | `feat(course): implement live session conflict detection, recurring schedule & attendance tracking` | **Lớn**: API học trực tuyến cho học viên (`join-live`), tự động điểm danh chuyên cần và cộng phút học. |
| `1af98b6` | 2026-11-08 14:13:32 | `feat(reviews): implement phase 4 periodic reviews, AI drafting, and live sessions` | **Lớn**: API nhận xét định kỳ (`/reviews`) cho học viên lớp Pro Max (đánh giá sao, thang điểm kỹ năng, nhận xét giáo viên). |
| `01cfb68` | 2026-11-08 13:36:37 | `feat(classroom): Phase 3 - grading, score overrides, speaking/pronunciation result enrichment, and personal extensions` | **Lớn**: Bổ sung API xin gia hạn bài tập (`/extension`), xem bài nộp chi tiết kèm điểm ghi đè của giáo viên. |
| `e871828` | 2026-11-08 13:08:39 | `feat(classroom): Phase 1 & 2 course weekly plan, activities and enrollment management` | **Lớn**: Quản lý lộ trình tuần, hoạt động theo ngày, cơ chế tuyển sinh và duyệt vào lớp. |
| `b05910f` | 2026-11-08 00:36:23 | `Content libraries: topics, speaking scenarios and skill exercises take and return contentScope` | **Trung bình**: Phân định phạm vi học liệu `GLOBAL` và `COURSE`. |
| `a067d8b` | 2026-11-08 00:32:44 | `Classroom phase 1: weekly course plan, two content libraries, course types and lifecycle` | **Trung bình**: Vòng đời khóa học, cấu trúc lộ trình tuần. |
| `48e84e0` | 2026-11-07 22:36:17 | `Classroom: teachers add roadmap lessons and materials, and change only their own; admins change anything` | Backend security / phân quyền quản lý lớp học. |
| `6748996` | 2026-11-07 22:03:24 | `Classroom: only admins run a course (roadmap, materials, enrollment); teachers read them and teach` | Backend security / phân quyền vận hành khóa học. |
| `905847f` | 2026-11-07 21:59:23 | `Docs: mobile integration for the faster speaking turn (SSE error for silent recordings, segments, BE audio URL)` | Tài liệu tích hợp luyện nói nhanh cho mobile. |
| `9b26a20` | 2026-11-07 21:58:33 | `Merge branch 'feature/speaking-latency'` | Merge nhánh tối ưu độ trễ luyện nói AI. |
| `2d5d7d7` | 2026-11-07 21:57:55 | `Speaking: sentence-by-sentence voice, optional Cloudinary upload, quicker turn handling` | **Lớn**: Streaming audio AI từng câu qua SSE `audio-segment`, phát audio trực tiếp từ BE. |
| `4d309b6` | 2026-11-07 18:35:46 | `Speaking: the partner speaks with Azure Speech; read SPEAKING_OPENAI_API_KEY` | Cải thiện giọng đọc AI tự nhiên hơn bằng Azure Speech. |
| `a97c9c2` | 2026-11-07 18:22:19 | `Speaking: attaching the uploaded recording no longer resets a transcribed turn` | Fix race condition khi upload audio lên cloud. |
| `fb4b09c` | 2026-11-07 18:02:26 | `Merge branch 'main' of https://github.com/ManhND17/english-app-backend` | Sync code chính. |
| `d46f64d` | 2026-11-07 18:02:23 | `Speaking: run replies before gradings and do not hold the report for the partner's voice` | Giảm thời gian chờ phản hồi AI khi luyện nói. |
| `e3425fc` | 2026-11-07 12:24:56 | `Merge pull request #136 from ManhND17/son-dev` | Merge module luyện phát âm IPA. |
| `8730361` | 2026-11-07 12:24:22 | `feat: add IPA phonemes module with Azure TTS and pronunciation practice` | **Lớn**: Chấm phát âm IPA chi tiết theo từng âm/âm tiết, hướng dẫn sửa khẩu hình tiếng Việt, lịch sử chấm chi tiết. |

---

### 1.2. Frontend Web (`english-app-frontend`)

| Commit Hash | Thời gian (UTC+7) | Thông điệp commit | Ý nghĩa tính năng tương đương |
|---|---|---|---|
| `c02253f` | 2026-11-08 16:24:16 | `feat(classroom): add custom activity deadlines, waitlist status, and leaderboard query fixes` | Giao diện hiển thị trạng thái `WAITLISTED`, đặt hạn nộp riêng theo hoạt động, sửa tham số query bảng xếp hạng. |
| `d6bce71` | 2026-11-08 15:44:55 | `feat(courses): add leaderboard tab, top 3 podium, CEFR week suggestions and copy week modal` | Giao diện Bảng xếp hạng bục vinh quang Top 3, gợi ý tuần học AI CEFR. |
| `6eaf288` | 2026-11-08 14:46:41 | `feat(course): add recurring live schedule, conflict awareness & attendance modal` | Lịch học trực tuyến định kỳ, phát hiện trùng lịch, modal điểm danh. |
| `aacd8ac` | 2026-11-08 14:14:15 | `feat(reviews): implement phase 4 course reviews tab, AI draft modal, and services` | Tab đánh giá học viên định kỳ, sinh nháp nhận xét bằng AI. |
| `355b144` | 2026-11-08 13:50:43 | `feat(courses): align week roadmap header actions and use dashboard empty illustration` | Tinh chỉnh UI lộ trình tuần. |
| `7c157ad` | 2026-11-08 13:37:08 | `feat(assignments): Phase 3 - grading UI with auto-score vs override, late badge, and extension management modals` | Giao diện chấm điểm, huy hiệu nộp trễ `LATE`, modal duyệt đơn xin gia hạn. |
| `85073c5` | 2026-11-08 13:08:45 | `feat(courses): Course weekly syllabus, suggestions and enrollment review UI` | Giao diện lộ trình giáo trình tuần và duyệt yêu cầu vào lớp. |

---

## PHẦN 2. CHI TIẾT CÁC THAY ĐỔI NGHIỆP VỤ & QUY TẮC DÀNH CHO MOBILE

### 2.1. Quản lý Tuyển sinh & Hàng đợi Danh sách chờ (`WAITLISTED`)
- **Trước đây:** Khi lớp học đầy sĩ số (`activeStudents >= maxStudents`), mọi yêu cầu đang chờ (`PENDING`) tự động chuyển sang `CANCELLED`. Nếu sau này có học viên rời lớp thì học viên cũ bị mất lượt.
- **Hiện tại:** 
  - Yêu cầu **đã gửi (`PENDING`)** sẽ do **hệ thống** chuyển sang **`WAITLISTED`** khi lớp vừa đầy (kèm lý do `Lớp học đã đủ sĩ số tối đa; yêu cầu được đưa vào danh sách chờ`). **Học viên không thể tự đăng ký vào danh sách chờ**: khi lớp đã đầy, `canRequest=false` và `POST /enrollment-requests` trả `9409` (bị từ chối, không tạo yêu cầu). Xem `mobile_changes_2026-11-10_course_catalog.md`.
  - Admin duyệt thủ công; hệ thống **không tự** đưa `WAITLISTED` lên `PENDING`/`APPROVED` khi có chỗ, UI không được hứa "tự động được nhận".
  - Học viên trong danh sách chờ **có thể tự hủy yêu cầu** của chính mình bất kỳ lúc nào qua `DELETE /student/enrollment-requests/{requestId}`.
  - Khi lớp có chỗ trống, Admin có thể duyệt trực tiếp một yêu cầu từ `WAITLISTED` sang `APPROVED` mà không bắt học viên phải nộp đơn lại từ đầu.
  - Mobile cần hiển thị huy hiệu trạng thái màu cam/vàng: **"Danh sách chờ"**.

### 2.2. Quy tắc Hạn nộp thông minh & Hạn nộp riêng (`customDeadlineAt`)
- **Vấn đề đã khắc phục:** Bài mở vào tối Thứ 7 hoặc Chủ nhật nếu ép hạn nộp chung vào Chủ nhật 23:59 cùng tuần thì học viên chỉ có vài giờ để làm bài.
- **Quy tắc tính Hạn nộp hiệu lực (`effectiveDeadlineAt`):**
  1. **Hạn nộp riêng (`customDeadlineAt`):** Nếu giáo viên chỉ định ngày giờ cụ thể cho hoạt động, hệ thống ưu tiên dùng `customDeadlineAt`.
  2. **Hạn nộp mặc định thông minh:**
     - Các hoạt động từ **Thứ 2 đến Thứ 5** (Day 1 - Day 4): Hạn nộp mặc định là **23:59:59 Chủ nhật của tuần đó**.
     - Các hoạt động từ **Thứ 6 đến Chủ nhật** (Day 5 - Day 7): Hạn nộp mặc định tự động dời sang **23:59:59 Chủ nhật của TUẦN TIẾP THEO** (+7 ngày) để học viên có ít nhất 1 tuần hoàn thành.
  3. **Hạn gia hạn cá nhân (`AssignmentExtension`):** Nếu học viên có đơn gia hạn được giáo viên duyệt (`APPROVED`), hạn nộp cá nhân của học viên đó sẽ là `requestedDeadline` và ghi đè toàn bộ hạn chung.

### 2.3. Quy tắc Nộp bài Khóa học đã kết thúc (`ENDED`)
- **Trước đây:** Khóa học chuyển trạng thái `ENDED` thì chặn toàn bộ API nộp bài (`409 COURSE_CLOSED`). Dẫn đến mâu thuẫn: học viên được giáo viên gia hạn bài tập thêm 3-7 ngày nhưng khóa học kết thúc trước đó thì lại không nộp bài được.
- **Hiện tại:**
  - Khi khóa học `ENDED`, hệ thống **VẪN CHO PHÉP NỘP BÀI** nếu thỏa mãn đồng thời:
    1. Học viên có đơn xin gia hạn ở trạng thái `APPROVED` cho bài tập đó.
    2. Thời điểm hiện tại `now <= requestedDeadline` (chưa quá hạn đã xin).
  - Khóa đã `ENDED` không phát sinh thêm bài tập mới hay hoạt động mới.

### 2.4. Phân biệt Hoạt động sinh Bài tập và Hoạt động tự học
- **Trước đây:** Mỗi hoạt động trong tuần đều tự động sinh ra một `Assignment` bắt buộc phải nộp và chấm điểm.
- **Hiện tại:** Trường `hasAssignment` (boolean) quyết định:
  - `hasAssignment: true`: Tự động tạo bài tập, cần nộp bài, tính điểm và tính vào tỷ lệ hoàn thành trên bảng xếp hạng.
  - `hasAssignment: false`: Là hoạt động tự học (đọc tài liệu, tham gia lớp trực tuyến Zoom/Meet, ôn tập). Không sinh bản ghi `Assignment`, không bắt học viên nộp bài.

### 2.5. Ân hạn cho Học viên vào giữa khóa (Late-joiner Grace Period)
- **Vấn đề:** Học viên được duyệt vào lớp vào cuối tuần (Thứ 6 – Chủ nhật) không kịp làm bài tập của tuần hiện tại.
- **Quy tắc:**
  - Nếu học viên tham gia lớp vào các ngày **Thứ 6, Thứ 7 hoặc Chủ nhật**, hệ thống áp dụng **thời gian ân hạn 7 ngày** tính từ ngày vào lớp (`joinedAt`). Mọi bài tập nộp trong thời gian này **KHÔNG BỊ ĐÁNH DẤU NỘP TRỄ** (`late = false`).
  - Bài tập của các tuần trước ngày học viên vào lớp chỉ dùng ở chế độ luyện tập / ôn tập (audit mode), không bị tính phạt điểm trễ.

### 2.6. Bảng xếp hạng Lớp học (Course Leaderboard)
- Hỗ trợ 2 phạm vi: `WEEK` (theo tuần cụ thể) và `COURSE` (toàn khóa học).
- **Mẫu số công bằng (Fair Denominator):** Tỷ lệ hoàn thành `completionRate` của học viên vào giữa khóa chỉ tính trên các bài tập được giao từ ngày học viên tham gia lớp trở đi, không bị thiệt thòi mẫu số.
- Tiêu chí sắp xếp bảng xếp hạng:
  $$\text{Số bài hoàn thành (DESC)} \rightarrow \text{Điểm TB (DESC)} \rightarrow \text{Thời gian học (DESC)} \rightarrow \text{Thời điểm nộp cuối (ASC)}$$

### 2.7. Đánh giá định kỳ (Course Periodic Reviews)
- Dành cho học viên các lớp **Pro Max** (học viên có tương tác 1:1 với giáo viên).
- 3 chu kỳ đánh giá:
  - `WEEK`: Đánh giá tuần.
  - `BLOCK`: Đánh giá khối 4 tuần (tiến độ theo tháng).
  - `FINAL`: Nhận xét tổng kết cuối khóa.
- Dữ liệu trả về gồm: Đánh giá sao tổng quan (1 đến 5 sao), điểm chi tiết từng kỹ năng (`grammar`, `vocabulary`, `pronunciation`, `fluency`, `coherence`), lời nhận xét từ giáo viên (văn bản & file audio nhận xét), và ảnh chụp số liệu học tập (`statsSnapshot`: tỷ lệ chuyên cần, tỷ lệ nộp bài, điểm TB).

### 2.8. Buổi học Trực tuyến & Điểm danh (Live Sessions)
- Áp dụng cho các hoạt động có kiểu `LIVE_SESSION`.
- Link phòng học (`meetingUrl`) được bảo vệ: chỉ học viên chính thức trong lớp mới mở được.
- Link bắt đầu mở từ **15 phút trước giờ học** cho đến khi buổi học kết thúc.
- Khi học viên bấm nút vào học, hệ thống **tự động ghi nhận điểm danh chuyên cần** (`ON_TIME` hoặc `LATE`) và tự động cộng số phút học vào hoạt động ngày.

### 2.9. Quyền xem lại cho Cựu học viên (Alumni Viewer Access)
- Khi khóa học kết thúc (`status = ENDED`), các học viên từng hoạt động trong lớp (`ACTIVE`) tự động nhận quyền **Cựu học viên (Alumni Viewer)**.
- Học viên vẫn có thể mở lại lớp để xem lại giáo trình, bài tập đã làm, điểm số, lời phê của giáo viên, bảng xếp hạng và các bài giảng ghi hình mà không bắt buộc phải duy trì gói tài khoản trả phí.

### 2.10. Truy cập Học liệu Lớp học (Course-Scoped Content Access)
- Học liệu (Topic từ vựng, Tình huống luyện nói, Bài tập kỹ năng) có phạm vi `COURSE` trước đây chỉ mở được qua bài tập.
- Nay học viên có thể mở trực tiếp nếu học liệu đó xuất hiện ở:
  1. Bất kỳ bài tập (`Assignment`) nào của lớp.
  2. Lộ trình hoạt động tuần đã xuất bản (`CourseWeekActivity`).
  3. Danh mục tài liệu tham khảo của lớp (`TeachingMaterial`).

---

## PHẦN 3. CHI TIẾT CONTRACT API CHO MOBILE (KÈM JSON MẪU)

### 3.1. Tuyển sinh & Danh sách lớp phù hợp

#### 3.1.1. Lấy danh sách lớp phù hợp để xin vào
- **Method & URL:** `GET /api/v1/student/courses/available`
- **Mô tả:** Trả về danh sách lớp học có trình độ $\pm 1$ bậc CEFR và phù hợp gói đăng ký của học viên.
- **Response mẫu (`200 OK`):**
```json
{
  "success": true,
  "message": "Thành công",
  "data": [
    {
      "id": 15,
      "name": "IELTS Speaking Intensive B2",
      "description": "Luyện phản xạ và từ vựng nâng cao mục tiêu 6.5+",
      "cefrTarget": "B2",
      "requiredPlan": "PRO_MAX",
      "status": "ENROLLING",
      "teacher": {
        "id": 4,
        "fullName": "Cô Lan Hương",
        "email": "lanhuong@englishapp.com",
        "avatarUrl": "https://cdn.example.com/avatars/teacher-4.png"
      },
      "maxStudents": 25,
      "activeStudents": 25,
      "seatsLeft": 0,
      "full": true,
      "badgeLabel": "Hết chỗ - Chờ duyệt",
      "canRequest": true,
      "enrollmentOpenAt": "2026-11-01",
      "enrollmentCloseAt": "2026-11-15",
      "startDate": "2026-11-20",
      "endDate": "2027-01-20",
      "requestStatus": "WAITLISTED",
      "requestId": 102,
      "decisionNote": "Lớp học đã đủ sĩ số tối đa; yêu cầu được đưa vào danh sách chờ.",
      "requestedAt": "2026-11-08T10:30:00"
    }
  ]
}
```

> **Lưu ý UI Mobile:**
> - `requestStatus`: `NONE` (chưa gửi đơn), `PENDING` (chờ duyệt), `WAITLISTED` (trong danh sách chờ), `APPROVED` (đã duyệt), `REJECTED` (từ chối).
> - Nếu `requestStatus == "WAITLISTED"`, hiện nút **"Hủy đăng ký chờ"** (`DELETE /student/enrollment-requests/{requestId}`).

#### 3.1.2. Tự hủy yêu cầu tham gia lớp (kể cả PENDING và WAITLISTED)
- **Method & URL:** `DELETE /api/v1/student/enrollment-requests/{requestId}`
- **Response mẫu (`200 OK`):**
```json
{
  "success": true,
  "message": "Đã hủy yêu cầu tham gia lớp thành công",
  "data": null
}
```

---

### 3.2. Lộ trình Tuần, Hoạt động & Hạn nộp bài

#### 3.2.1. Lấy danh sách tuần học của khóa
- **Method & URL:** ~~`GET /api/v1/courses/{courseId}/weeks`~~ — **học viên không gọi được (403, chỉ TEACHER/ADMIN)**. Dùng `GET /api/v1/student/courses/{courseId}/weeks` (xem `mobile_changes_2026-11-10_student_weeks_and_live.md`).
- **Response mẫu item (`200 OK`):**
```json
{
  "id": 45,
  "courseId": 15,
  "weekNumber": 2,
  "title": "Topic 2: Environmental Challenges",
  "focusArea": "Climate Change & Green Energy",
  "status": "PUBLISHED",
  "startDate": "2026-11-10",
  "endDate": "2026-11-16",
  "activityCount": 5
}
```

#### 3.2.2. Lấy chi tiết tuần học kèm hoạt động theo ngày
- **Method & URL:** ~~`GET /api/v1/courses/{courseId}/weeks/{weekId}`~~ — chỉ TEACHER/ADMIN; học viên dùng danh sách tuần kèm hoạt động ở endpoint student ở trên.
- **Response mẫu (`200 OK`):**
```json
{
  "success": true,
  "data": {
    "week": {
      "id": 45,
      "courseId": 15,
      "weekNumber": 2,
      "title": "Topic 2: Environmental Challenges",
      "status": "PUBLISHED",
      "startDate": "2026-11-10",
      "endDate": "2026-11-16",
      "activityCount": 3
    },
    "activities": [
      {
        "id": 121,
        "weekId": 45,
        "dayOfWeek": 2,
        "activityType": "VOCABULARY",
        "title": "Vocabulary: Climate Change Impact",
        "description": "Học 15 từ vựng trọng tâm về biến đổi khí hậu",
        "hasAssignment": true,
        "customDeadlineAt": null,
        "effectiveDeadlineAt": "2026-11-16T23:59:59",
        "refId": 88,
        "assignmentId": 340,
        "liveStartsAt": null,
        "liveDurationMinutes": null,
        "liveMeetingUrl": null
      },
      {
        "id": 122,
        "weekId": 45,
        "dayOfWeek": 5,
        "activityType": "SPEAKING",
        "title": "Speaking Practice: Renewable Solutions",
        "description": "Luyện hội thoại AI về các giải pháp năng lượng tái tạo",
        "hasAssignment": true,
        "customDeadlineAt": "2026-11-23T23:59:59",
        "effectiveDeadlineAt": "2026-11-23T23:59:59",
        "refId": 42,
        "assignmentId": 341,
        "liveStartsAt": null,
        "liveDurationMinutes": null,
        "liveMeetingUrl": null
      },
      {
        "id": 123,
        "weekId": 45,
        "dayOfWeek": 6,
        "activityType": "LIVE_SESSION",
        "title": "Live Workshop: Presentation Skills with Native Teacher",
        "description": "Buổi học tương tác trực tuyến qua Google Meet",
        "hasAssignment": false,
        "customDeadlineAt": null,
        "effectiveDeadlineAt": null,
        "refId": null,
        "assignmentId": null,
        "liveStartsAt": "2026-11-15T19:30:00",
        "liveDurationMinutes": 90,
        "liveMeetingUrl": null
      }
    ]
  }
}
```

> **Lưu ý Mobile:**
> - `dayOfWeek`: `1` (Thứ Hai) đến `7` (Chủ Nhật).
> - Hoạt động `LIVE_SESSION` có `hasAssignment = false`: Không hiển thị nút "Nộp bài", thay bằng nút **"Vào phòng học"**. `liveMeetingUrl` ở đây được ẩn (`null`), chỉ trả về khi gọi API `join-live`.

---

### 3.3. Vào phòng học Trực tuyến & Tự động điểm danh

- **Method & URL:** `POST /api/v1/student/courses/{courseId}/activities/{activityId}/join-live`
- **Mô tả:** Gọi khi học viên bấm nút "Vào phòng học trực tuyến". Mở trước giờ học 15 phút. Hệ thống tự động ghi nhận điểm danh `ON_TIME` (vào trễ quá 15 phút sau giờ bắt đầu: `LATE`).
- **Response mẫu (`200 OK`):**
```json
{
  "success": true,
  "message": "Điểm danh thành công",
  "data": {
    "activityId": 123,
    "activityTitle": "Live Workshop: Presentation Skills with Native Teacher",
    "meetingUrl": "https://meet.google.com/abc-defg-hij",
    "startsAt": "2026-11-15T19:30:00",
    "endsAt": "2026-11-15T21:00:00",
    "attendanceStatus": "ON_TIME",
    "joinedAt": "2026-11-15T19:25:12",
    "studyMinutes": 90
  }
}
```

---

### 3.4. Xin gia hạn bài tập cá nhân (Assignment Extension)

- **Method & URL:** `POST /api/v1/student/courses/{courseId}/assignments/{assignmentId}/extension`
- **Request Body:**
```json
{
  "requestedDeadline": "2026-11-20T23:59:59",
  "reason": "Em bị sốt xuất huyết phải nằm viện điều trị, kính xin thầy cô gia hạn thêm 3 ngày ạ."
}
```
- **Response mẫu (`200 OK`):**
```json
{
  "success": true,
  "data": {
    "id": 14,
    "assignmentId": 340,
    "assignmentTitle": "Vocabulary: Climate Change Impact",
    "studentId": 89,
    "studentName": "Trần Văn An",
    "requestedDeadline": "2026-11-20T23:59:59",
    "reason": "Em bị sốt xuất huyết...",
    "status": "REQUESTED",
    "reviewNote": null,
    "reviewedAt": null,
    "reviewedByName": null
  }
}
```

> **Trạng thái đơn gia hạn (`status`):** `PENDING` (chờ giáo viên duyệt), `APPROVED` (đã duyệt — hạn nộp bài của học viên này tự động kéo dài đến `requestedDeadline`), `REJECTED` (từ chối).

---

### 3.5. Bảng xếp hạng Lớp học (Course Leaderboard)

- **Method & URL:** `GET /api/v1/student/courses/{courseId}/leaderboard?period=WEEK&weekId=45`
- Hoặc lấy tích lũy toàn khóa: `GET /api/v1/student/courses/{courseId}/leaderboard?period=COURSE`
- **Response mẫu (`200 OK`):**
```json
{
  "success": true,
  "data": {
    "courseId": 15,
    "courseName": "IELTS Speaking Intensive B2",
    "period": "WEEK",
    "weekId": 45,
    "weekNumber": 2,
    "periodStartDate": "2026-11-10",
    "periodEndDate": "2026-11-16",
    "totalActiveStudents": 24,
    "totalAssignments": 6,
    "rankings": [
      {
        "rank": 1,
        "studentId": 92,
        "displayName": "Lê Hoàng Nam",
        "email": "nam.lh@example.com",
        "avatarUrl": "https://cdn.example.com/avatars/student-92.png",
        "submittedCount": 6,
        "totalAssignments": 6,
        "completionRate": 100.0,
        "averageScore": 94.5,
        "leaderboardScore": 94.5,
        "studyMinutes": 320,
        "lastSubmittedAt": "2026-11-15T16:20:00",
        "isCurrentViewer": false,
        "badge": "TOP_1"
      },
      {
        "rank": 2,
        "studentId": 89,
        "displayName": "Trần Văn An",
        "email": "an.tv@example.com",
        "avatarUrl": "https://cdn.example.com/avatars/student-89.png",
        "submittedCount": 5,
        "totalAssignments": 6,
        "completionRate": 83.3,
        "averageScore": 88.0,
        "leaderboardScore": 88.0,
        "studyMinutes": 240,
        "lastSubmittedAt": "2026-11-16T11:05:00",
        "isCurrentViewer": true,
        "badge": "TOP_2"
      }
    ]
  }
}
```

> **Lưu ý Mobile:**
> - `isCurrentViewer = true`: Dùng để tô màu/highlight thẻ của chính học viên đang đăng nhập, hoặc ghim vị trí của mình ở thanh đáy màn hình (Bottom Sticky Bar).
> - `badge`: `"TOP_1"`, `"TOP_2"`, `"TOP_3"` hoặc `null` để hiển thị cúp/huy chương vinh danh.

---

### 3.6. Xem Nhận xét định kỳ (Periodic Reviews - Lớp Pro Max)

- **Method & URL:** `GET /api/v1/student/courses/{courseId}/reviews`
- **Response mẫu (`200 OK`):**
```json
{
  "success": true,
  "data": [
    {
      "id": 56,
      "courseId": 15,
      "courseName": "IELTS Speaking Intensive B2",
      "periodType": "WEEK",
      "periodIndex": 2,
      "periodStart": "2026-11-10",
      "periodEnd": "2026-11-16",
      "status": "PUBLISHED",
      "overallRating": 5,
      "skillRatings": {
        "pronunciation": 85,
        "fluency": 90,
        "grammar": 80,
        "vocabulary": 88
      },
      "commentText": "Em có sự tiến bộ rất rõ rệt ở ngữ điệu câu hỏi và phản xạ từ vựng về chủ đề môi trường. Cần chú ý thêm đuôi /s/ và /ed/.",
      "commentAudioUrl": "https://cdn.example.com/audio/feedback-review-56.mp3",
      "statsSnapshot": {
        "attendanceRate": 100,
        "completionRate": 83.3,
        "averageScore": 88.0,
        "studyMinutes": 240
      },
      "reviewerName": "Cô Lan Hương",
      "publishedAt": "2026-11-16T18:00:00"
    }
  ]
}
```

> **Lưu ý Mobile:**
> - `overallRating`: Thang điểm sao từ 1 đến 5 sao.
> - `commentAudioUrl`: Nếu có URL âm thanh, hiển thị trình phát audio để học viên nghe lời nhận xét bằng giọng nói của giáo viên.
> - `periodType`: `WEEK` (Tuần), `BLOCK` (Khối 4 tuần), `FINAL` (Tổng kết).

---

### 3.7. Cập nhật Luyện phát âm IPA (Commit 07/11)

- Chấm phát âm từ ví dụ IPA: `POST /api/v1/ipa/phonemes/practice` (Multipart: `exampleWordId`, `audio`).
  - Phản hồi mảng `phonemes` có `recognizedPhoneme`, `accuracyScore`, `correctionHint` tiếng Việt.
  - Lỗi khi không có tiếng nói: mã lỗi `8112` (HTTP 400).
- Lịch sử luyện tập 1 âm: `GET /api/v1/ipa/phonemes/{id}/history?page=0&size=20` (trả về `PageResponse<IpaPracticeHistoryResponse>`).
- Chi tiết 1 lần chấm: `GET /api/v1/ipa/phonemes/history/{practiceId}` (trả về toàn bộ chi tiết âm, âm tiết, audio mẫu và điểm thành phần).

---

### 3.8. Cập nhật Luyện nói AI tốc độ cao (Commit 07/11)

- Phát âm từng câu qua Server-Sent Events (SSE `audio-segment`).
- `audioUrl` là đường dẫn tương đối cần kèm Header `Authorization: Bearer <token>`.
- Ghi âm im lặng trả ngay event `error` với mã `SPEAKING_AUDIO_NO_SPEECH` (`status = SKIPPED`). Ứng dụng mobile không gọi retry mà mở lại nút ghi âm cho người học.

---

## PHẦN 4. BẢNG MÃ LỖI ERROR CODES MỚI LIÊN QUAN

| Mã lỗi (Code) | Tên lỗi (Enum) | HTTP Status | Thông báo gợi ý cho người dùng trên Mobile |
|---|---|---|---|
| `9407` | `COURSE_PLAN_REQUIRED` | 409 Conflict | *"Gói học hiện tại không đủ điều kiện tham gia lớp này. Vui lòng nâng cấp gói."* |
| `9409` | `COURSE_FULL` | 409 Conflict | *"Khóa học đã đủ chỗ."* (yêu cầu **không** được tạo; học viên không thể tự vào danh sách chờ) |
| `9410` | `COURSE_CLOSED` | 409 Conflict | *"Khóa học đã đóng đăng ký hoặc đã kết thúc."* |
| `9411` | `ENROLLMENT_REQUEST_EXISTS` | 409 Conflict | *"Bạn đã có yêu cầu tham gia lớp này đang chờ xử lý."* |
| `9413` | `TOO_MANY_ENROLLMENT_REQUESTS`| 409 Conflict | *"Bạn chỉ có thể gửi tối đa 3 yêu cầu xin vào lớp đồng thời."* |
| `9414` | `ALREADY_ENROLLED` | 409 Conflict | *"Bạn đã là học viên chính thức của lớp học này."* |
| `9415` | `ENROLLMENT_REQUEST_NOT_FOUND` | 404 Not Found | *"Không tìm thấy yêu cầu tham gia lớp học."* |
| `9416` | `ENROLLMENT_REQUEST_NOT_PENDING` | 409 Conflict | *"Yêu cầu này đã được xử lý hoặc đã hủy trước đó."* |
| `9001` | `COURSE_NOT_FOUND` | 404 Not Found | *"Khóa học không tồn tại."* |
| `9006` | `SUBMISSION_NOT_FOUND` | 404 Not Found | *"Chưa nộp bài tập này."* |
| `9007` | `STUDENT_NOT_IN_COURSE` | 403 Forbidden | *"Bạn không thuộc danh sách học viên của lớp này."* |
| `9008` | `COURSE_INACTIVE` | 409 Conflict | *"Lớp học tạm ngừng hoạt động."* |
| `9013` | `STUDENT_PLAN_TOO_LOW` | 409 Conflict | *"Gói học tài khoản đã hết hạn hoặc không đủ quyền truy cập lớp."* |
| `8112` | `IPA_AUDIO_NO_SPEECH` | 400 Bad Request | *"Không phát hiện giọng nói rõ ràng. Vui lòng phát âm to và rõ hơn."* |

---

## PHẦN 5. CHECKLIST CÁC MÀN HÌNH CẦN NÂNG CẤP TRÊN MOBILE APP

### 1. Màn hình Khám phá & Danh sách lớp (`AvailableCoursesScreen`)
- [ ] Tích hợp API `GET /student/courses/available`.
- [ ] Hiển thị badge: `Hết chỗ` (nếu `seatsLeft == 0`), `Đang chờ duyệt` (`PENDING`), `Danh sách chờ` (`WAITLISTED`).
- [ ] Với lớp có trạng thái `WAITLISTED`, bổ sung nút **"Hủy đăng ký chờ"** gọi `DELETE /student/enrollment-requests/{requestId}` kèm dialog xác nhận.
- [ ] Gửi đơn xin vào lớp `POST /student/courses/{courseId}/enrollment-requests` với modal nhập ghi chú nguyện vọng (tối đa 500 ký tự).

### 2. Màn hình Chi tiết Lớp học & Lộ trình Tuần (`CourseDetailScreen`)
- [ ] Tích hợp `GET /student/courses/{courseId}/weeks` (thay cho `/courses/{courseId}/weeks*`, vốn dành cho giáo viên/admin).
- [ ] Hiển thị danh sách hoạt động học theo từng ngày trong tuần.
- [ ] Phân loại hoạt động:
  - Hoạt động có bài tập (`hasAssignment: true`): Hiện hạn nộp (`effectiveDeadlineAt`), trạng thái đã nộp/chưa nộp, nút "Làm bài".
  - Hoạt động học trực tuyến (`activityType == LIVE_SESSION`): Hiện thời gian bắt đầu, thời lượng và nút **"Vào phòng học"** (gọi `join-live`).
  - Hoạt động tự học/xem tài liệu (`hasAssignment: false`): Hiện nút "Xem tài liệu", không đòi nộp bài.

### 3. Màn hình Chi tiết Bài tập & Nộp bài (`AssignmentDetailScreen`)
- [ ] Kiểm tra điều kiện nộp bài khi khóa học `ENDED`: Nếu có đơn gia hạn `APPROVED` và `now <= requestedDeadline` thì vẫn cho phép bấm nộp bài.
- [ ] Thêm nút **"Xin gia hạn nộp bài"** mở BottomSheet nhập ngày muốn xin và lý do (`POST .../extension`).
- [ ] Hiển thị thông báo trạng thái đơn xin gia hạn: "Đang chờ duyệt gia hạn đến dd/MM/yyyy", "Đã được gia hạn đến dd/MM/yyyy".
- [ ] Hiển thị nhãn **"Nộp trễ"** (màu đỏ) nếu `submission.late == true`. Lưu ý học viên vào giữa tuần sẽ không bị phạt nhãn này trong 7 ngày đầu.

### 4. Màn hình Bảng xếp hạng Lớp học (`LeaderboardScreen`)
- [ ] Bổ sung Segmented Control / Tab chuyển đổi: **"Tuần này"** (`WEEK`) vs **"Toàn khóa"** (`COURSE`).
- [ ] Vẽ bục vinh danh Podium cho **Top 1, Top 2, Top 3** với avatar, tên, điểm trung bình và số bài đã làm.
- [ ] Danh sách các vị trí tiếp theo kèm thanh Sticky Bar ở dưới đáy màn hình hiển thị vị trí xếp hạng của chính học viên (`isCurrentViewer == true`).
- [ ] Hiển thị tỷ lệ hoàn thành `%` dựa trên công thức công bằng cho học viên vào muộn.

### 5. Màn hình Nhận xét từ Giáo viên (`TeacherReviewsScreen` - Lớp Pro Max)
- [ ] Tích hợp `GET /student/courses/{courseId}/reviews`.
- [ ] Hiển thị thẻ nhận xét với số sao (1-5 sao vàng), điểm từng kỹ năng dạng biểu đồ thanh ngang hoặc radar chart.
- [ ] Trình phát audio nghe lời nhận xét giọng nói của giáo viên (`commentAudioUrl`).
- [ ] Thống kê số liệu học tập tuần: Chuyên cần `%`, Hoàn thành bài tập `%`, Thời gian học `X giờ Y phút`.

### 6. Cựu học viên (`Alumni Mode`)
- [ ] Khi học viên mở lớp có trạng thái `ENDED`, hiển thị banner thông báo: *"Khóa học đã kết thúc. Bạn đang ở chế độ Xem lại (Cựu học viên)"*.
- [ ] Giữ quyền mở và xem lại toàn bộ bài giảng, tài liệu, bài nộp cũ và bảng xếp hạng mà không yêu cầu gia hạn gói trả phí.
