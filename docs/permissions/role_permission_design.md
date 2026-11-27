# Thiết Kế Phân Quyền Chi Tiết & Quản Trị Học Liệu, Đào Tạo

> **Tài liệu đặc tả kỹ thuật Backend (Database + Security Architecture + API + Access Matrix)**
> **Ngày cập nhật:** 07/11/2026 | **Phiên bản:** 2.0 (Chuẩn hóa toàn diện ma trận CRUD & Phê duyệt)
> **Tài liệu liên quan mật thiết:**
> - [weekly_course_design.md](../course/weekly_course/weekly_course_design.md): Quản lý khóa học theo tuần, lộ trình học, bài tập, chấm điểm, gia hạn và nhận xét định kỳ.
> - [course_management_plan.md](../course/course_management_plan.md): Tái cấu trúc trang quản trị khóa học cho Admin và Giáo viên.
> - [teacher_student_chat_design.md](../chat/teacher_student_chat_design.md): Hệ thống chat và hỗ trợ giữa giáo viên và học viên khóa học Pro Max.

---

## 1. Nguyên Tắc & Kiến Trúc Phân Quyền Tổng Thể

Hệ thống English App áp dụng mô hình phân quyền kết hợp 3 tầng: **RBAC (Role-Based Access Control) thô** + **PBAC (Permission-Based Access Control) chi tiết** + **ABAC/Data Ownership (Kiểm soát cấp dữ liệu theo chủ sở hữu và trạng thái)**.

```
┌────────────────────────────────────────────────────────────────────────┐
│                        TẦNG 1: VAI TRÒ GỐC (ROLE)                     │
│               ADMIN                 TEACHER               STUDENT      │
└─────────┬───────────────────────────────┬──────────────────────────────┘
          │                               │
          │ Luôn có mọi quyền             ▼
          │ (Wildcard '*')       ┌───────────────────────────────────────┐
          │                      │  TẦNG 2: QUYỀN CHỨC NĂNG (PERMISSION) │
          │                      │  - Quyền mặc định dạy khóa học của mình    │
          │                      │  - Quyền soạn kho khóa học (mặc định) │
          │                      │  - Quyền biên soạn kho hệ thống (gán) │
          │                      │  - Quyền kiểm duyệt & xuất bản (gán)  │
          │                      │  - Quyền lập kế hoạch mọi khóa học (gán)   │
          │                      └──────────────────┬────────────────────┘
          │                                         │
          ▼                                         ▼
┌────────────────────────────────────────────────────────────────────────┐
│               TẦNG 3: KIỂM SOÁT CẤP DỮ LIỆU & VÒNG ĐỜI (ABAC)          │
│  - Kho học liệu: SYSTEM (cần duyệt) vs COURSE (không cần duyệt)        │
│  - Chủ sở hữu: created_by == current_user (chỉ sửa nháp của mình)      │
│  - Trạng thái: DRAFT ──▶ PENDING_REVIEW ──▶ PUBLISHED / REJECTED       │
│  - Khóa dữ liệu: Đã dùng trong bài tập/lộ trình thì cấm sửa/đổi kho    │
│  - Khóa học: Khóa học kết thúc (ENDED) chỉ xem (Alumni Viewer)              │
└────────────────────────────────────────────────────────────────────────┘
```

### 1.1 Nguyên tắc cốt lõi
1. **Giữ cố định 3 Vai trò hệ thống (`Role`):** `ADMIN`, `TEACHER`, `STUDENT`. Tuyệt đối không thêm role cố định mới ở bảng người dùng (như `CONTENT_CREATOR`, `REVIEWER`, `ACADEMIC_HEAD`) nhằm bảo toàn toàn bộ logic xác thực hiện tại, tránh làm xáo trộn hơn 70 vị trí kiểm tra `hasRole(...)`, router của frontend và navigation của app mobile.
2. **Admin luôn có toàn quyền tuyệt đối (`*`):** Admin sở hữu quyền hạn tối cao trên toàn hệ thống mà không cần gán quyền lẻ và không thể bị tước quyền.
3. **Giáo viên có sẵn "Quyền tự nhiên" giảng dạy khóa học mình phụ trách:** Khi được gán làm giáo viên phụ trách một khóa học (`courses.teacher_id = user_id`), giáo viên mặc định có toàn quyền thao tác nghiệp vụ trong phạm vi khóa học đó: lập lộ trình tuần, thêm hoạt động, xuất bản tuần để sinh bài tập, xem bài nộp, cho lại điểm (`override score`), phê duyệt gia hạn nộp bài, và viết nhận xét định kỳ.
4. **Phân biệt triệt để Hai Kho Học Liệu (`content_scope`):**
   - **Kho Hệ Thống (`SYSTEM`):** Dùng chung cho toàn nền tảng (học viên tự học, minigame, kiểm tra đầu vào, lộ trình cá nhân). Đòi hỏi tính chuẩn hóa cao nên bắt buộc phải trải qua quy trình kiểm duyệt nội dung nghiêm ngặt (`review_status`: `DRAFT` ➔ `PENDING_REVIEW` ➔ `PUBLISHED`). Giáo viên muốn soạn kho này phải được Admin cấp quyền chức năng tương ứng.
   - **Kho Khóa Học (`COURSE`):** Dùng phục vụ giảng dạy trong các khóa học (thông qua hoạt động tuần và bài tập). Giáo viên mặc định có quyền soạn kho này (`COURSE_CONTENT`) và nội dung khi tạo không cần qua hàng chờ duyệt của hệ thống (lưu là có thể giao ngay vào bài tập của khóa học).
5. **Học viên không có quyền chi tiết RBAC:** Quyền lợi học tập của học viên phụ thuộc vào:
   - Gói dịch vụ đã đăng ký (`FREE`/`BASIC`, `PREMIUM`, `PRO_MAX`).
   - Khóa học đang tham gia hợp lệ (`course_students` trạng thái `ACTIVE`).
   - Quyền cựu học viên (`Alumni Viewer`): khi khóa học kết thúc (`ENDED`), học viên vẫn giữ quyền xem lại toàn bộ bài giảng, học liệu kho khóa học đã giao, bài đã làm và nhận xét mà không phụ thuộc vào trạng thái gói tài khoản còn hạn hay không.
6. **Thay đổi quyền có hiệu lực tức thì (Zero-delay Revocation):** Khi Admin thay đổi nhóm quyền, quyền lẻ hoặc vô hiệu hóa quyền của giáo viên, hệ thống lập tức tăng `users.token_version`. `ActiveAccountFilter` tại backend sẽ từ chối access token cũ ở ngay request tiếp theo, buộc client phải refresh token để nhận bộ quyền mới.

---

## 2. Danh Mục Mã Quyền Chuẩn Hóa (Permission Registry)

Mã quyền được định nghĩa dưới dạng Java enum `Permission` trong backend. Bất kỳ mã quyền nào không nằm trong danh mục này đều bị từ chối với lỗi `2102 PERMISSION_UNKNOWN`.

### 2.1 Bảng mã quyền chi tiết

| Mã quyền | Danh mục nghiệp vụ | Ý nghĩa & Thao tác cho phép | API & Controller bị ảnh hưởng |
|---|---|---|---|
| `CONTENT_VOCAB` | Học liệu kho hệ thống | Tạo, sửa, xóa các Topic và Từ vựng trong **kho hệ thống** (`SYSTEM`). Chỉ sửa/xóa được mục do chính mình tạo khi còn ở trạng thái nháp (`DRAFT`/`REJECTED`). | `TopicController`, `VocabularyController` |
| `CONTENT_EXERCISE` | Học liệu kho hệ thống | Tạo, sửa, xóa các bài tập kỹ năng (Đọc, Nghe, Ngữ pháp) và Điểm ngữ pháp trong **kho hệ thống** (`SYSTEM`). Chỉ sửa/xóa bài nháp của mình. | `AdminSkillExerciseController`, `GrammarPointController` |
| `CONTENT_SPEAKING` | Học liệu kho hệ thống | Tạo, sửa, xóa các kịch bản luyện nói AI (AI Speaking Scenarios) dùng chung cho toàn hệ thống. Chỉ sửa/xóa kịch bản nháp của mình. | `AdminSpeakingScenarioController` |
| `CONTENT_IPA` | Học liệu kho hệ thống | Tạo, sửa, xóa các từ ví dụ phát âm IPA, câu luyện âm trong **kho hệ thống**. Chỉ sửa/xóa mục nháp của mình. | `AdminIpaController`, `IpaExampleWordController` |
| `ASSESSMENT_AUTHOR` | Khảo thí & Đánh giá | Tạo, sửa, xóa câu hỏi kiểm tra trình độ đầu vào (`placement_questions`) và ngân hàng đề thi đánh giá cuối khóa (`final_assessment`). | `PlacementQuestionController`, `FinalAssessmentAdminController` |
| `CONTENT_PUBLISH` | Kiểm duyệt & Xuất bản | **Quyền Kiểm duyệt viên:** Xem hàng chờ duyệt (`PENDING_REVIEW`), Phê duyệt xuất bản (`PUBLISH`), Từ chối trả lại kèm lý do (`REJECT`), và sửa trực tiếp nội dung kho hệ thống do người khác tạo. | Toàn bộ endpoint duyệt và xuất bản học liệu hệ thống |
| `COURSE_CONTENT` | Học liệu kho khóa học | Tạo, sửa, xóa học liệu trong **kho khóa học** (`COURSE`) gồm từ vựng, ngữ pháp, bài luyện tập, kịch bản nói. Chỉ sửa/xóa mục do chính mình tạo (`created_by`). Mặc định cấp cho mọi Giáo viên (có thể bị tắt qua `users.course_content_disabled`). | Các endpoint tạo/sửa học liệu với `contentScope = COURSE` |
| `COURSE_CONTENT_ADMIN` | Quản trị kho khóa học | **Quyền Quản lý kho khóa học:** Xem, sửa, cập nhật, xóa **toàn bộ** học liệu trong kho khóa học (`COURSE`) bất kể ai là người tạo ban đầu. | Endpoint quản lý kho khóa học nâng cao |
| `COURSE_PLAN_ANY` | Kế hoạch đào tạo | **Quyền Trưởng bộ môn:** Soạn thảo, chỉnh sửa lộ trình tuần (`course_weeks`), hoạt động ngày (`course_week_activities`) và xuất bản tuần cho **bất kỳ khóa học nào** trong hệ thống, không bị giới hạn chỉ ở khóa học mình phụ trách. | `CourseWeekController`, `CourseActivityController` |

> **Quyền tự nhiên của Giáo viên (không cần lưu trong DB):**
> - Xem danh sách khóa học mình dạy (`courses.teacher_id = me`).
> - Soạn lộ trình tuần, thêm hoạt động và xuất bản tuần cho khóa học mình dạy.
> - Xem bài nộp của học viên trong khóa học, cho lại điểm (`override score`), nhận xét văn bản & audio.
> - Duyệt hoặc chủ động gia hạn nộp bài cho học viên khóa học mình (`assignment_extensions`).
> - Viết, yêu cầu AI soạn nháp và xuất bản nhận xét định kỳ (tuần, 4 tuần, cuối khóa) cho học viên khóa học mình.

---

### 2.2 Các Nhóm Quyền Mẫu (Predefined Permission Groups)

Hệ thống seed sẵn 6 nhóm quyền chuẩn nhằm giúp Admin phân công công việc nhanh chóng cho giáo viên theo phòng ban chuyên môn:

| Mã / Tên nhóm quyền | Danh sách mã quyền tích hợp | Đối tượng & Mô tả vai trò thực tế |
|---|---|---|
| `CONTENT_CREATOR_SYSTEM` <br>*(Tổ Biên soạn Học liệu Hệ thống)* | `CONTENT_VOCAB`<br>`CONTENT_EXERCISE`<br>`CONTENT_SPEAKING`<br>`CONTENT_IPA` | Dành cho giáo viên chuyên trách nghiên cứu phát triển nội dung tự học, bài tập kỹ năng và phát âm chung cho toàn bộ ứng dụng. |
| `ASSESSMENT_COMMITTEE` <br>*(Hội đồng Khảo thí & Đề thi)* | `ASSESSMENT_AUTHOR` | Dành cho giáo viên chuyên xây dựng ngân hàng câu hỏi phân loại đầu vào và đề thi chuẩn hóa cuối khóa. |
| `CONTENT_REVIEW_BOARD` <br>*(Ban Kiểm duyệt & Xuất bản)* | `CONTENT_PUBLISH` | Dành cho các chuyên gia học thuật, giáo viên cao cấp chịu trách nhiệm thẩm định chất lượng, duyệt hoặc từ chối bài soạn trước khi công khai. |
| `COURSE_CONTENT_MANAGER` <br>*(Quản trị Kho Khóa học)* | `COURSE_CONTENT_ADMIN` | Dành cho người điều phối học liệu nội bộ của các khóa học, có quyền dọn dẹp, chỉnh sửa toàn bộ kho bài giảng chung giữa các khóa học. |
| `ACADEMIC_HEAD` <br>*(Trưởng Bộ môn / Điều phối Đào tạo)* | `COURSE_PLAN_ANY`<br>`COURSE_CONTENT_ADMIN`<br>`CONTENT_PUBLISH` | Dành cho Trưởng bộ môn hoặc Trưởng khoa đào tạo: được duyệt lộ trình và can thiệp kế hoạch học tập của mọi khóa học, duyệt nội dung và quản lý kho học liệu. |
| `FULL_CONTENT_SPECIALIST` <br>*(Chuyên viên Học thuật Toàn diện)* | `CONTENT_VOCAB`<br>`CONTENT_EXERCISE`<br>`CONTENT_SPEAKING`<br>`CONTENT_IPA`<br>`ASSESSMENT_AUTHOR`<br>`CONTENT_PUBLISH`<br>`COURSE_CONTENT_ADMIN`<br>`COURSE_PLAN_ANY` | Dành cho Phó giám đốc học thuật hoặc nhân sự chuyên trách quản trị toàn bộ nội dung giáo dục. |

---

## 3. Ma Trận Phân Quyền Chi Tiết (CRUD, Phê Duyệt & Thao Tác Nghiệp Vụ)

Bảng dưới đây quy định chi tiết từng hành động nghiệp vụ (Create, Read, Update, Delete, Phê duyệt, Chấm điểm, v.v.), chỉ rõ Actor được phép, Phạm vi dữ liệu (Scope), Quyền/Điều kiện bắt buộc và Ràng buộc trạng thái nghiệp vụ.

### 3.1 Bảng ma trận chi tiết

| # | Danh mục / Tài nguyên | Thao tác | Phạm vi (Scope) | Vai trò & Quyền yêu cầu | Điều kiện sở hữu & Ràng buộc trạng thái nghiệp vụ |
|---|---|---|---|---|---|
| **1** | **Chủ đề & Từ vựng** (`topics`, `vocabularies`) |
| 1.1 | | **Create** (Tạo mới) | `SYSTEM` | `ADMIN` hoặc có `CONTENT_VOCAB` | Tạo ở trạng thái `DRAFT`, gán `created_by = current_user`. |
| 1.2 | | **Create** (Tạo mới) | `COURSE` | `ADMIN` hoặc có `COURSE_CONTENT` | Tạo ở trạng thái `PUBLISHED`, gán `created_by = current_user`. Không cần duyệt. |
| 1.3 | | **Read** (Xem danh sách/chi tiết) | `SYSTEM` | Tất cả mọi người (kể cả Guest/Student) | Học viên/Guest chỉ thấy mục `PUBLISHED`. Tác giả thấy bản `DRAFT`/`REJECTED` của mình. Admin & người có `CONTENT_PUBLISH` thấy thêm `PENDING_REVIEW`. |
| 1.4 | | **Read** (Xem trong khóa học) | `COURSE` | Giáo viên & Học viên được giao | Học viên chỉ xem được khi mục đó đã được đưa vào bài tập của khóa học mà học viên đang học (`requireAssigned`). Trả `404` nếu mở trực tiếp không qua bài tập. |
| 1.5 | | **Update** (Chỉnh sửa) | `SYSTEM` | `ADMIN` hoặc có `CONTENT_PUBLISH`<br>---<br>Tác giả có `CONTENT_VOCAB` | - Admin / `CONTENT_PUBLISH`: Sửa được mọi mục bất kể ai tạo.<br>- Tác giả: **Chỉ sửa được mục do mình tạo** (`created_by == me`) khi ở trạng thái `DRAFT` hoặc `REJECTED`. Nếu mục đã `PUBLISHED`, tác giả sửa sẽ tạo bản chỉnh sửa chuyển về `PENDING_REVIEW`. |
| 1.6 | | **Update** (Chỉnh sửa) | `COURSE` | `ADMIN` hoặc có `COURSE_CONTENT_ADMIN`<br>---<br>Tác giả có `COURSE_CONTENT` | - Admin / `COURSE_CONTENT_ADMIN`: Sửa được mọi mục.<br>- Tác giả: Chỉ sửa được mục do mình tạo (`created_by == me`).<br>- **Ràng buộc:** Nếu từ vựng/chủ đề đã có bài nộp trong bài tập của khóa học thì cấm sửa các trường cốt lõi làm sai lệch kết quả chấm. |
| 1.7 | | **Delete** (Xóa) | `SYSTEM` | `ADMIN` hoặc có `CONTENT_PUBLISH`<br>---<br>Tác giả có `CONTENT_VOCAB` | Tác giả chỉ xóa được bản nháp của mình (`DRAFT`/`REJECTED`). Không được xóa mục đã xuất bản đang được dùng trong hệ thống. |
| 1.8 | | **Delete** (Xóa) | `COURSE` | `ADMIN` hoặc có `COURSE_CONTENT_ADMIN`<br>---<br>Tác giả có `COURSE_CONTENT` | Chỉ xóa được khi mục **chưa từng được gán vào bất kỳ bài tập nào** (`assignments`). |
| 1.9 | | **Submit Review** (Gửi duyệt) | `SYSTEM` | Tác giả có `CONTENT_VOCAB` | Chuyển trạng thái từ `DRAFT`/`REJECTED` sang `PENDING_REVIEW`. |
| 1.10 | | **Approve / Publish** (Phê duyệt) | `SYSTEM` | `ADMIN` hoặc có `CONTENT_PUBLISH` | Chỉ duyệt mục đang ở trạng thái `PENDING_REVIEW`. Chuyển sang `PUBLISHED`, lưu thông tin người duyệt và thời gian duyệt. |
| 1.11 | | **Reject** (Từ chối) | `SYSTEM` | `ADMIN` hoặc có `CONTENT_PUBLISH` | Chỉ từ chối mục đang `PENDING_REVIEW`. Bắt buộc gửi kèm lý do từ chối (`decision_note`), chuyển trạng thái về `REJECTED`. |
| **2** | **Ngữ pháp & Bài tập Kỹ năng** (`grammar_points`, `skill_exercises`) |
| 2.1 | | **Create** | `SYSTEM` | `ADMIN` hoặc có `CONTENT_EXERCISE` | Trạng thái ban đầu `DRAFT`, gán `created_by = current_user`. |
| 2.2 | | **Create** | `COURSE` | `ADMIN` hoặc có `COURSE_CONTENT` | Trạng thái `PUBLISHED` (kho khóa học), gán `created_by = current_user`. |
| 2.3 | | **Read** | `SYSTEM` / `COURSE` | Tương tự mục 1.3 và 1.4 | Tuân thủ nghiêm ngặt điều kiện trạng thái và quyền truy cập bài tập. |
| 2.4 | | **Update** | `SYSTEM` | `ADMIN` hoặc có `CONTENT_PUBLISH`<br>---<br>Tác giả có `CONTENT_EXERCISE` | Tác giả chỉ sửa được bài nháp của mình. Nếu bài tập đã được gắn vào lộ trình của khóa học và có bài nộp thì cấm sửa (`9402 WEEK_ACTIVITY_LOCKED`). |
| 2.5 | | **Update** | `COURSE` | `ADMIN` hoặc có `COURSE_CONTENT_ADMIN`<br>---<br>Tác giả có `COURSE_CONTENT` | Chỉ sửa được bài do mình tạo. Nếu đã có học viên nộp bài thì khóa không cho đổi đáp án hoặc câu hỏi cốt lõi. |
| 2.6 | | **Delete** | `SYSTEM` / `COURSE` | Tương tự mục 1.7 và 1.8 | Không xóa được bài tập đã phát sinh kết quả làm bài của học viên. |
| 2.7 | | **Approve / Reject** | `SYSTEM` | `ADMIN` hoặc có `CONTENT_PUBLISH` | Thao tác trên hàng chờ duyệt bài tập kỹ năng và điểm ngữ pháp. |
| **3** | **Kịch bản Luyện nói AI** (`speaking_scenarios`) |
| 3.1 | | **Create / Update / Delete** | `SYSTEM` | `ADMIN` hoặc có `CONTENT_SPEAKING` | Biên soạn kịch bản hội thoại AI dùng chung, avatar AI, prompt bối cảnh. Chủ sở hữu sửa nháp của mình. |
| 3.2 | | **Approve / Reject** | `SYSTEM` | `ADMIN` hoặc có `CONTENT_PUBLISH` | Duyệt kịch bản hội thoại AI đưa vào danh mục luyện nói công khai. |
| 3.3 | | **Create / Update / Delete** | `COURSE` | `ADMIN` hoặc có `COURSE_CONTENT` | Soạn kịch bản nói riêng cho khóa học (luyện phỏng vấn, thuyết trình theo chủ đề khóa học). |
| **4** | **Phát âm & Bảng âm IPA** (`ipa_example_words`) |
| 4.1 | | **Create / Update / Delete** | `SYSTEM` | `ADMIN` hoặc có `CONTENT_IPA` | Biên soạn từ ví dụ phát âm, âm vị IPA, audio mẫu. Chủ sở hữu sửa nháp của mình. |
| 4.2 | | **Approve / Reject** | `SYSTEM` | `ADMIN` hoặc có `CONTENT_PUBLISH` | Duyệt từ phát âm vào thư viện chuẩn IPA của hệ thống. |
| **5** | **Khảo thí & Đề thi** (`placement_questions`, `final_assessment`) |
| 5.1 | | **Create / Update / Delete** | Toàn hệ thống | `ADMIN` hoặc có `ASSESSMENT_AUTHOR` | Soạn câu hỏi phân loại đầu vào, bộ đề kiểm tra cuối khóa, cấu hình thang điểm và tiêu chí đánh giá. |
| 5.2 | | **Publish / Activate** | Toàn hệ thống | `ADMIN` hoặc có `CONTENT_PUBLISH` | Kích hoạt bộ đề thi chính thức cho học viên làm bài. |
| **6** | **Quản trị Khóa học** (`courses`) |
| 6.1 | | **Create / Update / Delete** | Toàn hệ thống | `ADMIN` | Tạo khóa học, cấu hình `required_plan` (`PREMIUM`/`PRO_MAX`), cấu hình sĩ số tối đa `max_students`, ngày mở/đóng đăng ký. |
| 6.2 | | **Change Status** (Đổi trạng thái) | Toàn hệ thống | `ADMIN` (hoặc chuyển tự động theo lịch) | Chuyển trạng thái khóa học: `DRAFT` ➔ `ENROLLING` ➔ `IN_PROGRESS` ➔ `ENDED`. |
| 6.3 | | **Assign Teacher** (Phân công GV) | Toàn hệ thống | `ADMIN` | Phân công hoặc thay đổi giáo viên phụ trách (`courses.teacher_id`). |
| 6.4 | | **Read** (Xem thông tin khóa học) | Toàn hệ thống | `ADMIN` / Giáo viên phụ trách / Học viên trong khóa học | - Admin: Xem mọi khóa học.<br>- Giáo viên: Xem các khóa học mình được phân công.<br>- Học viên: Xem các khóa học mình đang tham gia hoặc khóa học đang mở đăng ký phù hợp với trình độ. |
| **7** | **Duyệt Ghi danh vào Khóa học** (`enrollment_requests`) |
| 7.1 | | **Create Request** (Xin vào khóa học) | Khóa học | Học viên có gói phù hợp (`PREMIUM`/`PRO_MAX`) | Học viên gửi yêu cầu vào khóa học phù hợp với CEFR và gói dịch vụ. Chỉ được có 1 yêu cầu `PENDING` cho 1 khóa học. |
| 7.2 | | **Cancel Request** (Hủy yêu cầu) | Khóa học | Chính học viên đó | Hủy yêu cầu đang ở trạng thái `PENDING`. |
| 7.3 | | **Approve / Reject Request** | Toàn hệ thống | `ADMIN` | Admin duyệt yêu cầu ghi danh: kiểm tra gói còn hạn, kiểm tra sĩ số khóa học còn chỗ (`seatsLeft > 0`). Nếu duyệt: tạo bản ghi `course_students` `ACTIVE`. Nếu từ chối: gửi kèm `decision_note`. |
| **8** | **Lộ trình Tuần & Hoạt động Ngày** (`course_weeks`, `course_week_activities`) |
| 8.1 | | **Create / Update / Delete Week** | Khóa học được phân công | Giáo viên phụ trách khóa học đó | Thêm tuần học (`course_weeks`), sửa tiêu đề, mục tiêu, dời ngày. Chỉ xóa được tuần khi **chưa có học viên nào nộp bài** (`COURSE_WEEK_HAS_SUBMISSIONS`). |
| 8.2 | | **Create / Update / Delete Week** | Bất kỳ khóa học nào | `ADMIN` hoặc có `COURSE_PLAN_ANY` | Trưởng bộ môn hoặc Admin lập kế hoạch tuần cho khóa học của giáo viên khác. |
| 8.3 | | **Add / Edit Activity** (Thêm hoạt động) | Khóa học | GV phụ trách khóa học / `ADMIN` / có `COURSE_PLAN_ANY` | Thêm hoạt động ngày (Từ vựng, Ngữ pháp, Bài đọc, Nghe, Nói, Phát âm, Tài liệu, hoặc Buổi học online `LIVE_SESSION`).<br>- **Ràng buộc:** Hoạt động `LIVE_SESSION` chỉ được phép thêm vào khóa học `PRO_MAX` (`9408 LIVE_SESSION_NOT_ALLOWED`). Không đổi học liệu của hoạt động đã có bài nộp (`9402`). |
| 8.4 | | **Publish Week** (Xuất bản tuần) | Khóa học | GV phụ trách khóa học / `ADMIN` / có `COURSE_PLAN_ANY` | Xuất bản tuần học sang trạng thái `PUBLISHED`. **Hệ thống tự động sinh ra các bài tập (`assignments`)** tương ứng cho từng ngày với deadline 23:59 Chủ nhật. |
| 8.5 | | **Copy Week / Suggest** | Khóa học | GV phụ trách khóa học / `ADMIN` / có `COURSE_PLAN_ANY` | Gợi ý tuần học tự động từ kho học liệu (ưu tiên kho khóa học), hoặc sao chép tuần giữa các khóa học. |
| **9** | **Bài tập & Chấm điểm** (`assignments`, `assignment_submissions`) |
| 9.1 | | **Auto Grade** (Chấm tự động) | Hệ thống | Background Job / Internal System | Hệ thống tự động chấm điểm khi học viên nộp bài, lưu điểm vào `auto_score` và `score`. |
| 9.2 | | **View Submissions** (Xem bài nộp) | Khóa học | GV phụ trách khóa học / `ADMIN` | Xem danh sách bài nộp của học viên, file đính kèm, câu trả lời, bản ghi âm nói. |
| 9.3 | | **Override Score & Comment** (Cho lại điểm & Nhận xét) | Khóa học | Giáo viên phụ trách khóa học đó | Giáo viên đánh giá lại bài nộp: ghi đè điểm chính thức `score`, lưu `score_overridden_by/at`, tăng `grading_revision`, gửi nhận xét text và audio. Hệ thống gửi thông báo cho học viên. |
| **10** | **Gia hạn Nộp bài Cá nhân** (`assignment_extensions`) |
| 10.1 | | **Request Extension** (Xin gia hạn) | Bài tập cá nhân | Học viên trong khóa học | Học viên xin lùi hạn nộp bài trước khi hạn hiện tại kết thúc, tối đa lùi thêm 7 ngày. |
| 10.2 | | **Approve / Reject Extension** | Khóa học | Giáo viên phụ trách khóa học đó | Giáo viên duyệt hoặc từ chối yêu cầu gia hạn của học viên. |
| 10.3 | | **Grant Extension Directly** (Chủ động gia hạn) | Khóa học | Giáo viên phụ trách khóa học đó | Giáo viên chủ động gia hạn riêng cho một học viên mà không cần học viên gửi đơn xin trước. |
| **11** | **Nhận xét Định kỳ** (`course_reviews` - Khóa học Pro Max) |
| 11.1 | | **View Pending Reviews** | Khóa học | GV phụ trách khóa học (`ADMIN` xem toàn trường) | Xem danh sách nhận xét cần hoàn thành (Tuần, Khối 4 tuần, Cuối khóa) kèm đếm ngược hạn 3 ngày. |
| 11.2 | | **Generate AI Draft** (AI soạn nháp) | Khóa học | Giáo viên phụ trách khóa học đó | Gọi Azure OpenAI tổng hợp số liệu học tập và tạo bản nháp nhận xét tiếng Việt (`ai_draft = true`). |
| 11.3 | | **Edit Draft & Publish Review** | Khóa học | Giáo viên phụ trách khóa học đó | Chỉnh sửa nội dung nhận xét, chấm điểm kỹ năng và xuất bản (`PUBLISH`) gửi tới học viên. |
| 11.4 | | **View Overdue Reviews** (Giám sát trễ hạn) | Toàn hệ thống | `ADMIN` | Xem danh sách các nhận xét bị quá hạn 3 ngày của toàn bộ các khóa học để nhắc nhở giáo viên. |
| **12** | **Quản Trị Phân Quyền & Nhóm Quyền** (`permission_groups`, `user_permissions`) |
| 12.1 | | **CRUD Permission Groups** | Toàn hệ thống | `ADMIN` | Thêm, xem, sửa, xóa các nhóm quyền hệ thống. |
| 12.2 | | **Assign / Revoke Permissions** | Toàn hệ thống | `ADMIN` | Gán hoặc gỡ nhóm quyền, gán/gỡ quyền lẻ cho tài khoản `TEACHER`. Tắt quyền kho khóa học (`course_content_disabled`). Tự động tăng `token_version` để thu hồi phiên cũ ngay lập tức. |

---

## 4. Vòng Đời Trạng Thái & Quy Trình Kiểm Duyệt (Workflows & Lifecycle)

### 4.1 Quy trình kiểm duyệt học liệu kho hệ thống (`SYSTEM`)

Tất cả học liệu trong kho hệ thống bắt buộc tuân theo máy trạng thái sau:

```
┌─────────────────────────────────────────────────────────────────────────────────────────┐
│                    VÒNG ĐỜI HỌC LIỆU KHO HỆ THỐNG (SYSTEM SCOPE)                       │
└─────────────────────────────────────────────────────────────────────────────────────────┘

        Tác giả soạn
             │
             ▼
      ┌──────────────┐          Tác giả gửi duyệt (`POST .../submit-review`)
      │    DRAFT     │ ──────────────────────────────────────────────┐
      │  (Bản nháp)  │                                               │
      └──────┬───────┘                                               │
             ▲                                                       ▼
             │ Từ chối kèm lý do (`POST .../reject`)       ┌──────────────────┐
             └──────────────────────────────────────────── │  PENDING_REVIEW  │
                                                           │ (Chờ kiểm duyệt) │
                                                           └─────────┬────────┘
                                                                     │
                                      Duyệt xuất bản (`POST .../publish`)
                                      (Admin hoặc có `CONTENT_PUBLISH`)
                                                                     │
                                                                     ▼
                                                           ┌──────────────────┐
                                                           │    PUBLISHED     │
                                                           │ (Đã xuất bản)    │
                                                           └──────────────────┘
```

#### Quy tắc nghiệp vụ kiểm duyệt:
1. **Quyền Xuất Bản Trực Tiếp:** `ADMIN` và người có quyền `CONTENT_PUBLISH` khi tự tay tạo học liệu thì có thể chọn xuất bản thẳng sang `PUBLISHED` mà không cần qua trạng thái `PENDING_REVIEW`.
2. **Quyền Chỉnh Sửa Bản Đang Xuất Bản:**
   - Người chỉ có quyền soạn thảo (`CONTENT_*`) không được sửa trực tiếp nội dung đã `PUBLISHED`. Nếu muốn sửa, hệ thống sẽ nhân bản một bản thảo sửa đổi (`DRAFT_UPDATE`) và gửi vào hàng chờ `PENDING_REVIEW`. Trong thời gian chờ duyệt, học viên và hệ thống vẫn sử dụng phiên bản `PUBLISHED` hiện tại.
   - Admin và người có quyền `CONTENT_PUBLISH` được phép chỉnh sửa trực tiếp nội dung đã `PUBLISHED`.
3. **Khóa Học Liệu Khi Đang Được Sử Dụng:** Nếu một mục học liệu đã được gán vào hoạt động tuần (`course_week_activities`) của một khóa học và đã có học viên nộp bài (`assignment_submissions`), hệ thống cấm hoàn toàn hành động sửa đổi các câu hỏi/đáp án cốt lõi hoặc xóa mục đó (`9402 WEEK_ACTIVITY_LOCKED`).

---

### 4.2 Quy trình học liệu kho khóa học (`COURSE`)

1. **Tính Tự Do:** Học liệu kho khóa học do giáo viên soạn thảo để phục vụ giảng dạy khóa học. Không đi qua hàng chờ kiểm duyệt; trạng thái mặc định là `PUBLISHED` ngay khi lưu và có thể được chọn ngay vào lộ trình tuần của khóa học.
2. **Nguyên Tắc Sở Hữu:**
   - Giáo viên chỉ sửa và xóa được nội dung do chính mình tạo (`created_by == current_user`).
   - Giáo viên có quyền `COURSE_CONTENT_ADMIN` hoặc `ADMIN` có thể chỉnh sửa/dọn dẹp nội dung của bất kỳ giáo viên nào trong kho khóa học.
3. **Khóa Đổi Kho Học Liệu (`CONTENT_SCOPE_LOCKED` 2105):**
   - Tuyệt đối không cho phép đổi phạm vi từ `COURSE` sang `SYSTEM` hoặc ngược lại một khi mục học liệu đó đã được gắn vào bài tập hoặc đã phát sinh kết quả học tập.
   - Nếu muốn đưa một bài giảng xuất sắc từ kho khóa học lên kho hệ thống dùng chung, người có thẩm quyền phải thực hiện thao tác **"Đề xuất lên kho chung" (Promote to System)**. Thao tác này sẽ sao chép dữ liệu sang một bản ghi mới với `content_scope = 'SYSTEM'` ở trạng thái `PENDING_REVIEW` để Ban Kiểm duyệt thẩm định độc lập.

---

### 4.3 Quy trình lộ trình tuần & Sinh bài tập tự động

```
[Giáo viên/Admin lập tuần DRAFT]
             │
             ▼
[Thêm hoạt động ngày: Từ vựng, Ngữ pháp, Kỹ năng, Nói, Phát âm, Live Session]
             │
             ▼
[Nhấn "Xuất bản tuần" (POST /courses/{id}/weeks/{weekId}/publish)]
             │
             ├── 1. Khóa dòng dữ liệu (Pessimistic Lock)
             ├── 2. Duyệt từng hoạt động có bài tập (trừ MATERIAL, LIVE_SESSION):
             │      └── Tự động sinh bản ghi `assignments`:
             │          - available_from = 00:00 ngày diễn ra hoạt động
             │          - deadline_at = 23:59 Chủ nhật của tuần
             │          - week_activity_id = id hoạt động (UNIQUE ràng buộc)
             ├── 3. Chuyển tuần sang trạng thái PUBLISHED
             └── 4. Bắn thông báo đẩy (Notification) tới toàn bộ học viên ACTIVE của khóa học
```

---

## 5. Thiết Kế Cơ Sở Dữ Liệu (Database Schema)

Dữ liệu phân quyền chi tiết được triển khai qua Flyway Migration `V105__permissions.sql`.

```
┌─────────────────────────┐          ┌─────────────────────────┐
│    permission_groups    │          │          users          │
├─────────────────────────┤          ├─────────────────────────┤
│ id (PK)                 │          │ id (PK)                 │
│ name (VARCHAR 100)      │          │ role (VARCHAR 20)       │
│ description             │          │ token_version (INT)     │
│ permissions (JSONB)     │          │ course_content_disabled │
└───────────┬─────────────┘          └────────────┬────────────┘
            │                                     │
            │          ┌───────────────────────┐  │
            └─────────▶│ user_permission_groups│◀─┘
                       ├───────────────────────┤
                       │ user_id (FK users)    │
                       │ group_id (FK groups)  │
                       │ granted_by (FK users) │
                       │ granted_at (TIMESTAMP)│
                       └───────────────────────┘
                                  │
                       ┌──────────▼────────────┐
                       │    user_permissions   │
                       ├───────────────────────┤
                       │ user_id (FK users)    │
                       │ permission (VARCHAR)  │
                       │ granted_by (FK users) │
                       │ granted_at (TIMESTAMP)│
                       └───────────────────────┘
```

### 5.1 Bảng `permission_groups` 🆕
Lưu định nghĩa các nhóm quyền nghiệp vụ.

```sql
CREATE TABLE permission_groups (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE,
    description VARCHAR(300),
    permissions JSONB NOT NULL, -- Ví dụ: ["CONTENT_VOCAB", "CONTENT_EXERCISE"]
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
```

### 5.2 Bảng `user_permission_groups` 🆕
Gán nhóm quyền cho tài khoản giáo viên.

```sql
CREATE TABLE user_permission_groups (
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    group_id BIGINT NOT NULL REFERENCES permission_groups(id) ON DELETE CASCADE,
    granted_by BIGINT REFERENCES users(id),
    granted_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, group_id)
);
CREATE INDEX idx_user_perm_groups_user ON user_permission_groups(user_id);
```

### 5.3 Bảng `user_permissions` 🆕
Gán quyền chức năng lẻ trực tiếp cho giáo viên (ngoài các nhóm quyền).

```sql
CREATE TABLE user_permissions (
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    permission VARCHAR(40) NOT NULL,
    granted_by BIGINT REFERENCES users(id),
    granted_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, permission)
);
CREATE INDEX idx_user_perms_user ON user_permissions(user_id);
```

### 5.4 Cập nhật bảng `users` ✏️
- Bổ sung cờ `course_content_disabled BOOLEAN DEFAULT FALSE NOT NULL`: Cho phép Admin tước quyền soạn kho khóa học mặc định của một giáo viên cụ thể.

### 5.5 Cập nhật các bảng học liệu hệ thống & kho khóa học ✏️
Áp dụng trên: `topics`, `vocabularies`, `grammar_points`, `skill_exercises`, `speaking_scenarios`, `ipa_example_words`, `placement_questions`.

```sql
-- Thêm cột chủ sở hữu và trạng thái duyệt
ALTER TABLE topics 
    ADD COLUMN IF NOT EXISTS created_by BIGINT REFERENCES users(id),
    ADD COLUMN IF NOT EXISTS review_status VARCHAR(20) DEFAULT 'PUBLISHED' NOT NULL,
    ADD COLUMN IF NOT EXISTS content_scope VARCHAR(20) DEFAULT 'SYSTEM' NOT NULL;

-- Dữ liệu lịch sử mặc định là PUBLISHED do admin tạo (created_by NULL)
CREATE INDEX idx_topics_review_scope ON topics(content_scope, review_status);
```
*(Thực hiện tương tự cho các bảng học liệu còn lại)*

---

## 6. Kiến Trúc Kỹ Thuật & Kiểm Tra Quyền (Security Implementation)

### 6.1 Cơ chế tính toán quyền hiệu lực (Effective Permissions)
Quyền hiệu lực của một tài khoản Giáo viên được tổng hợp từ:
$$\text{EffectivePermissions} = \left(\bigcup_{g \in \text{Groups}} g.\text{permissions}\right) \cup \text{DirectPermissions} \cup \left(\text{COURSE\_CONTENT nếu !course\_content\_disabled}\right)$$

Nếu tài khoản có `role = 'ADMIN'`, tập quyền hiệu lực luôn là `["*"]`.

### 6.2 Cấu trúc JWT Claims & Bộ chuyển đổi `JwtAuthenticationConverter`
Để giảm thiểu truy vấn DB ở mỗi request, danh sách quyền hiệu lực được đóng gói trực tiếp vào Access Token:
- Claim `role`: `"ADMIN"` | `"TEACHER"` | `"STUDENT"`.
- Claim `perms`: Mảng các mã quyền hiệu lực, ví dụ: `["CONTENT_VOCAB", "CONTENT_EXERCISE", "COURSE_CONTENT"]`. Đối với Admin: `["*"]`.

`JwtAuthenticationConverter` trong [SecurityConfig.java](file:///d:/DATN/english-app-backend/english_app/src/main/java/com/example/english_app/security/config/SecurityConfig.java) được nâng cấp để nạp đồng thời:
1. Quyền vai trò có tiền tố: `ROLE_TEACHER`, `ROLE_ADMIN`, `ROLE_STUDENT`.
2. Quyền chức năng không có tiền tố: `CONTENT_VOCAB`, `CONTENT_PUBLISH`... (Nếu gặp `*`, tự động map thành danh sách toàn bộ quyền trong hệ thống).

### 6.3 Cơ chế kiểm tra bảo mật 2 tầng (Two-tier Authorization)

#### Tầng 1: Kiểm tra quyền chức năng tại Controller (`@PreAuthorize`)
Kiểm tra xem người gọi có quyền thao tác trên danh mục chức năng đó hay không:
```java
// Ví dụ tại TopicController
@PostMapping("/api/v1/admin/topics")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('CONTENT_VOCAB')")
public ApiResponse<TopicResponse> createTopic(@Valid @RequestBody CreateTopicRequest request) { ... }

// Endpoint duyệt nội dung
@PostMapping("/api/v1/admin/topics/{id}/publish")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('CONTENT_PUBLISH')")
public ApiResponse<Void> publishTopic(@PathVariable Long id) { ... }
```

#### Tầng 2: Kiểm tra cấp dữ liệu tại Service Layer (`ContentAccessService`)
Kiểm tra tính hợp lệ về chủ sở hữu dữ liệu, phạm vi kho và trạng thái khóa:

```java
@Service
@RequiredArgsConstructor
public class ContentAccessService {

    public void requireEditor(UserPrincipal actor, ContentScope scope, Long ownerId, ReviewStatus status) {
        if (actor.isAdmin()) {
            return; // Admin toàn quyền
        }
        
        if (scope == ContentScope.SYSTEM) {
            // Nếu có quyền duyệt nội dung thì được sửa mọi bài
            if (actor.hasAuthority("CONTENT_PUBLISH")) {
                return;
            }
            // Tác giả chỉ được sửa bài nháp/bị từ chối do chính mình tạo
            if (ownerId != null && ownerId.equals(actor.getId())) {
                if (status == ReviewStatus.PUBLISHED) {
                    throw new ApiException(ErrorCode.CONTENT_NOT_REVIEWABLE, "Published system content requires CONTENT_PUBLISH to edit directly");
                }
                return;
            }
            throw new ApiException(ErrorCode.PERMISSION_DENIED);
        }

        if (scope == ContentScope.COURSE) {
            // Người quản lý kho khóa học được sửa tất cả
            if (actor.hasAuthority("COURSE_CONTENT_ADMIN")) {
                return;
            }
            // Giáo viên chỉ được sửa mục của mình
            if (ownerId != null && ownerId.equals(actor.getId())) {
                return;
            }
            throw new ApiException(ErrorCode.PERMISSION_DENIED);
        }
    }
}
```

### 6.4 Thu hồi quyền tức thì qua `token_version`
Khi Admin thực hiện bất kỳ thao tác nào sau đây:
- Thêm hoặc xóa nhóm quyền của một giáo viên;
- Thay đổi danh sách quyền bên trong một `permission_groups`;
- Bật/tắt cờ `course_content_disabled`;
- Gán/gỡ quyền lẻ của một giáo viên;

Hệ thống lập tức thực thi câu lệnh cập nhật số phiên bản token:
```sql
UPDATE users SET token_version = token_version + 1 WHERE id IN (:affectedUserIds);
```
Bộ lọc `ActiveAccountFilter` (chạy trên mỗi request đến) kiểm tra `claim.token_version < user.token_version`. Token cũ bị từ chối với lỗi `401 TOKEN_REVOKED`, buộc giao diện phải gọi API `/refresh-token` để sinh Access Token mới mang tập quyền mới nhất.

---

## 7. Danh Mục API Quản Trị Phân Quyền

Toàn bộ các endpoint dưới đây nằm dưới tiền tố `/api/v1/admin`, yêu cầu quyền `hasRole('ADMIN')`.

### 7.1 Quản trị Danh mục & Nhóm Quyền

| # | HTTP Method | Đường dẫn API | Mô tả chức năng | Body Request / Response chính |
|---|---|---|---|---|
| 1 | `GET` | `/permissions` | Lấy danh mục toàn bộ mã quyền có sẵn trong hệ thống | Trả về `List<PermissionDto>` `{code, category, name, description}` |
| 2 | `GET` | `/permission-groups` | Lấy danh sách các nhóm quyền kèm số lượng giáo viên đang thuộc nhóm | Trả về `List<PermissionGroupResponse>` `{id, name, permissions[], memberCount}` |
| 3 | `POST` | `/permission-groups` | Tạo mới một nhóm quyền | `{name: string, description: string, permissions: string[]}` |
| 4 | `PUT` | `/permission-groups/{id}` | Cập nhật tên, mô tả và danh sách quyền của nhóm. Tự động tăng `token_version` của toàn bộ thành viên nhóm | `{name: string, description: string, permissions: string[]}` |
| 5 | `DELETE` | `/permission-groups/{id}` | Xóa một nhóm quyền. Tự động tăng `token_version` của các giáo viên bị ảnh hưởng | Trả về `ApiResponse<Void>` |

### 7.2 Quản trị Phân quyền Giáo viên

| # | HTTP Method | Đường dẫn API | Mô tả chức năng | Body Request / Response chính |
|---|---|---|---|---|
| 6 | `GET` | `/users/{id}/permissions` | Xem chi tiết nhóm quyền, quyền lẻ, cờ kho khóa học và tập quyền hiệu lực của một giáo viên | Trả về `{userId, groupIds[], customPermissions[], courseContentDisabled, effectivePermissions[]}` |
| 7 | `PUT` | `/users/{id}/permissions` | Cập nhật toàn bộ phân quyền cho một giáo viên (chỉ áp dụng cho tài khoản `TEACHER`). Tăng `token_version` | `{groupIds: number[], customPermissions: string[], courseContentDisabled: boolean}` |

### 7.3 API Dành Cho Người Dùng Hiện Tại (Client Navigation)

| # | HTTP Method | Đường dẫn API | Quyền gọi | Mô tả chức năng |
|---|---|---|---|---|
| 8 | `GET` | `/api/v1/me/permissions` | Tất cả user đã đăng nhập | Trả về danh sách quyền hiệu lực của tài khoản hiện tại (`effectivePermissions[]`) và vai trò (`role`) để Frontend hiển thị menu và các nút hành động chính xác. |

### 7.4 API Kiểm Duyệt Học Liệu Kho Hệ Thống (Dành cho `CONTENT_PUBLISH` hoặc `ADMIN`)

| # | HTTP Method | Đường dẫn API | Quyền gọi | Mô tả chức năng |
|---|---|---|---|---|
| 9 | `GET` | `/api/v1/admin/content-review` | `CONTENT_PUBLISH` hoặc `ADMIN` | Hàng chờ kiểm duyệt chung: lọc theo loại (`TOPIC`, `EXERCISE`, `SPEAKING`, `IPA`), từ khóa, tác giả |
| 10 | `POST` | `/api/v1/admin/content-review/{type}/{id}/approve` | `CONTENT_PUBLISH` hoặc `ADMIN` | Phê duyệt học liệu chuyển sang `PUBLISHED` |
| 11 | `POST` | `/api/v1/admin/content-review/{type}/{id}/reject` | `CONTENT_PUBLISH` hoặc `ADMIN` | Từ chối học liệu, chuyển về `REJECTED`. Body: `{reason: string}` |

---

## 8. Bảng Mã Lỗi Chuẩn Hóa (Error Codes)

Phân hệ phân quyền và kiểm duyệt dữ liệu sử dụng dải mã lỗi chuẩn từ `2101` đến `2110`:

| Mã lỗi | Tên lỗi (`ErrorCode`) | HTTP Status | Nguyên nhân xảy ra lỗi | Hướng xử lý của Client |
|---|---|---|---|---|
| **2101** | `PERMISSION_DENIED` | 403 Forbidden | Giáo viên không có quyền chức năng cần thiết, hoặc cố tình sửa/xóa học liệu do người khác tạo. | Hiển thị thông báo "Bạn không có quyền thực hiện hành động này". |
| **2102** | `PERMISSION_UNKNOWN` | 400 Bad Request | Mã quyền gửi lên không tồn tại trong danh mục enum `Permission`. | Kiểm tra lại danh mục mã quyền hợp lệ từ API `/api/v1/admin/permissions`. |
| **2103** | `PERMISSION_TARGET_INVALID` | 409 Conflict | Cố tình gán quyền chi tiết hoặc nhóm quyền cho tài khoản không phải là `TEACHER` (ví dụ tài khoản `STUDENT` hoặc `ADMIN`). | Chỉ cho phép chọn tài khoản Giáo viên trên giao diện quản trị phân quyền. |
| **2104** | `CONTENT_NOT_REVIEWABLE` | 409 Conflict | Thực hiện thao tác Duyệt (`Approve`) hoặc Từ chối (`Reject`) trên một nội dung không ở trạng thái `PENDING_REVIEW` (ví dụ bài đã xuất bản hoặc đang nháp). | Cập nhật lại trạng thái mới nhất của danh sách chờ duyệt. |
| **2105** | `CONTENT_SCOPE_LOCKED` | 409 Conflict | Yêu cầu thay đổi phạm vi kho học liệu (`SYSTEM` ↔ `COURSE`) trên một mục đã được gán vào bài tập hoặc đã có lượt học của học viên. | Sử dụng tính năng "Nhân bản lên kho chung" thay vì đổi trực tiếp. |
| **2106** | `TOKEN_REVOKED` | 401 Unauthorized | Phiên làm việc đã bị thu hồi do quyền của tài khoản vừa được Admin cập nhật (`token_version` tăng). | Tự động gọi API `/refresh-token` để lấy Access Token mới hoặc chuyển hướng về trang đăng nhập. |
| **2107** | `CONTENT_REVIEW_REASON_REQUIRED` | 400 Bad Request | Từ chối duyệt học liệu nhưng không nhập lý do từ chối. | Yêu cầu người kiểm duyệt nhập lý do phản hồi cho tác giả. |

*(Tham chiếu thêm các mã lỗi quản lý khóa học theo tuần từ `9401` đến `9412` trong [weekly_course_design.md](../course/weekly_course/weekly_course_design.md)).*

---

## 9. Kế Hoạch Triển Khai (Implementation Roadmap)

Kế hoạch triển khai được đồng bộ hóa với lộ trình phát triển Module 4 (Weekly Course Management):

```
┌────────────────────────────────────────────────────────────────────────┐
│ Giai đoạn 1: Nền tảng Phân quyền & Kho học liệu (Tuần 1)               │
│ - Tạo Enum Permission, Flyway migration V105                           │
│ - Tích hợp claim perms vào JWT & JwtAuthenticationConverter            │
│ - Xây dựng các API quản trị nhóm quyền & phân quyền user (5.1 - 5.8)   │
│ - Bổ sung ContentAccessService & cột content_scope, created_by         │
└──────────────────────────────────┬─────────────────────────────────────┘
                                   │
                                   ▼
┌────────────────────────────────────────────────────────────────────────┐
│ Giai đoạn 2: Tích hợp Lộ trình tuần & Bài tập khóa học (Tuần 2)              │
│ - Cấp quyền COURSE_CONTENT cho giáo viên để soạn kho khóa học          │
│ - Cấp quyền COURSE_PLAN_ANY cho Trưởng bộ môn lập kế hoạch tuần       │
│ - Khóa kiểm soát dữ liệu bài tập đã có bài nộp (WEEK_ACTIVITY_LOCKED)   │
│ - Đấu nối quyền tự nhiên của giáo viên khóa học (chấm bài, gia hạn)        │
└──────────────────────────────────┬─────────────────────────────────────┘
                                   │
                                   ▼
┌────────────────────────────────────────────────────────────────────────┐
│ Giai đoạn 3: Quy trình Kiểm duyệt Kho Hệ thống & Hoàn thiện (Tuần 3)   │
│ - Triển khai luồng review_status (DRAFT ➔ PENDING ➔ PUBLISHED)         │
│ - Hoàn thiện các API hàng chờ duyệt & cấp quyền CONTENT_PUBLISH        │
│ - Kiểm thử tích hợp toàn diện (E2E Integration Test)                   │
└────────────────────────────────────────────────────────────────────────┘
```

---

## 10. Kịch Bản Kiểm Thử Chi Tiết (Test Cases)

### 10.1 Kiểm thử Tính toán Quyền hiệu lực & Token Version
1. **Gán quyền:** Tạo giáo viên T1. Gán T1 vào nhóm "Tổ Biên soạn Học liệu Hệ thống" (`CONTENT_VOCAB`, `CONTENT_EXERCISE`). Gọi API `/api/v1/me/permissions` xác nhận trả về đủ 2 quyền + `COURSE_CONTENT` (mặc định).
2. **Thu hồi phiên tức thì:** Admin gỡ T1 khỏi nhóm. T1 dùng token cũ gọi bất kỳ API nào lập tức nhận mã lỗi `401 TOKEN_REVOKED`. T1 refresh token thì token mới không còn quyền `CONTENT_VOCAB`.
3. **Chặn gán sai đối tượng:** Admin cố gán quyền cho học viên S1 ➔ Hệ thống trả lỗi `2103 PERMISSION_TARGET_INVALID`.

### 10.2 Kiểm thử Phân quyền CRUD Học liệu & Quyền sở hữu (`created_by`)
1. **Soạn bài kho hệ thống:**
   - T1 (có `CONTENT_VOCAB`) tạo Chủ đề mới ở kho `SYSTEM` ➔ Thành công, bài ở trạng thái `DRAFT`, `created_by = T1`.
   - T2 (không có `CONTENT_VOCAB`) gọi API tạo Chủ đề kho `SYSTEM` ➔ Nhận lỗi `403 PERMISSION_DENIED`.
2. **Quyền sở hữu:**
   - T2 (dù có `CONTENT_VOCAB`) cố tình sửa Chủ đề `DRAFT` do T1 tạo ➔ Nhận lỗi `403 PERMISSION_DENIED`.
   - T1 tự sửa Chủ đề `DRAFT` của chính mình ➔ Thành công.
   - Admin sửa Chủ đề do T1 tạo ➔ Thành công.
3. **Phê duyệt kho hệ thống:**
   - T1 gửi duyệt bài của mình ➔ Bài chuyển sang `PENDING_REVIEW`.
   - T1 cố tự duyệt bài của mình (không có `CONTENT_PUBLISH`) ➔ Nhận lỗi `403 PERMISSION_DENIED`.
   - R1 (có `CONTENT_PUBLISH`) duyệt bài ➔ Chuyển sang `PUBLISHED`.
   - R1 cố duyệt lại một bài đã `PUBLISHED` ➔ Nhận lỗi `2104 CONTENT_NOT_REVIEWABLE`.

### 10.3 Kiểm thử Hai Kho Học Liệu & Khóa Dữ Liệu
1. **Kho khóa học:**
   - T1 tạo Bài đọc với `content_scope = 'COURSE'` ➔ Lưu thành công ở trạng thái `PUBLISHED` ngay lập tức, không qua hàng chờ duyệt.
   - Admin bật cờ `course_content_disabled = true` cho T1 ➔ T1 tạo bài kho khóa học bị từ chối với lỗi `403 PERMISSION_DENIED`.
2. **Khóa dữ liệu bài tập đã dùng:**
   - Bài tập A trong kho khóa học đã được gán vào tuần 1 của Khóa học 10A và học viên đã nộp bài.
   - T1 cố tình gọi API xóa Bài tập A ➔ Hệ thống chặn với lỗi `9402 WEEK_ACTIVITY_LOCKED`.
   - T1 cố đổi kho của Bài tập A sang `SYSTEM` ➔ Hệ thống chặn với lỗi `2105 CONTENT_SCOPE_LOCKED`.

### 10.4 Kiểm thử Nghiệp vụ Lộ trình Tuần & Khóa học
1. **Giáo viên dạy khóa học:**
   - T1 là giáo viên khóa học IELTS 01. T1 tạo tuần học, thêm hoạt động ngày, xuất bản tuần, chấm điểm cho học viên khóa học IELTS 01 ➔ Toàn bộ thành công mà không cần gán thêm quyền chi tiết.
   - T1 cố tạo tuần học cho khóa học IELTS 02 (do T2 phụ trách) ➔ Nhận lỗi `403 PERMISSION_DENIED`.
2. **Trưởng bộ môn (`COURSE_PLAN_ANY`):**
   - T3 được gán quyền `COURSE_PLAN_ANY`. T3 gọi API tạo tuần học và xuất bản tuần cho cả khóa học IELTS 01 và IELTS 02 ➔ Toàn bộ thành công.
