# Chương 5.2 — Kết quả xây dựng chức năng

Phạm vi bao phủ Mobile, Backend và Web cho cả Admin/Teacher. Các bảng sau ghi nhận source, còn kết quả thao tác runtime và ảnh màn hình của đợt khảo sát đều chưa được thu thập. Cần dùng [checklist ảnh](CH05-05-danh-muc-anh-can-bo-sung.md) khi trình diễn bằng tài khoản thử.

| Module / actor | Route | Hành vi mong đợi theo code | Quan sát hiện có | Trạng thái xác minh | Evidence / ảnh |
|---|---|---|---|---|---|
| Onboarding, xác thực — Học viên / Mobile | /login, /register, /forgot-password, /onboarding | OTP đăng ký, login/refresh, khảo sát mục tiêu và placement theo session. | Đã đọc source, chưa thao tác runtime | CONFIRMED_CODE; mail/OAuth2 CONFIG_DEPENDENT | E-M-401, E-B-403, E-QA-007, E-QA-008 · IMG-5-01 |
| Home và today plan — Học viên / Mobile | /home, /today-plan | Lấy plan theo budget, hiển thị hoạt động và cập nhật trạng thái learner. | Đã đọc source, chưa thao tác runtime | CONFIRMED_CODE | E-M-401, E-M-405, E-B-401, E-B-402, E-B-119 · IMG-5-02 |
| Roadmap — Học viên / Mobile | /roadmap, /roadmap/history | Tạo roadmap theo level/goal, xem tuần và lịch sử version. | Đã đọc source, chưa thao tác runtime | CONFIRMED_CODE | E-M-401, E-B-116, E-B-117 · IMG-5-03 |
| Luyện grammar/reading/listening — Học viên / Mobile | /practice/exercises/{skill}, /practice/exercises/start/{id} | Catalog, attempt, submit, history và result. Elo cập nhật từ câu đã chấm. | Đã đọc source, chưa thao tác runtime | CONFIRMED_CODE | E-M-404, E-B-413, E-B-108, E-QA-028 · IMG-5-04 |
| Từ vựng, flashcard, review và game — Học viên / Mobile | /learning/vocabulary, /learning/vocabulary/review | Tra topic/từ, ôn theo session, hint, typed answer, known check, FSRS và history. | Đã đọc source, chưa thao tác runtime | CONFIRMED_CODE | E-M-401, E-B-414, E-B-111, E-B-113, E-QA-010 · IMG-5-05 |
| Pronunciation và IPA — Học viên / Mobile | /practice/pronunciation/ipa, /practice/pronunciation/minimal-pairs | Library/rule/bookmark/mastery, ghi âm theo example, điểm/phoneme từ Azure. | Đã đọc source, chưa thao tác runtime | CONFIG_DEPENDENT | E-M-401, E-B-105, E-B-222, E-QA-012 · IMG-5-06 |
| Speaking — Học viên / Mobile | /practice/speaking, /practice/speaking/history/{sessionId} | Scenario hệ thống/cá nhân, STT, hội thoại, kiểm evidence và báo cáo. | Đã đọc source, chưa thao tác runtime | CONFIG_DEPENDENT | E-M-401, E-B-131, E-B-132, E-B-134, E-QA-013 · IMG-5-07 |
| AI tutor — Học viên / Mobile | /ai-tutor, /ai-tutor/new, /ai-tutor/{id} | Hỏi đáp với retrieval, citation/action và điều hướng học liệu có quyền. | Đã đọc source, chưa thao tác runtime | CONFIG_DEPENDENT | E-M-403, E-B-123, E-B-127, E-B-128, E-B-129 · IMG-5-08 |
| Progress, league và notification — Học viên / Mobile | /progress, /progress/league, /notifications | Mastery, hoạt động, milestones, bảng xếp hạng và thông báo. | Đã đọc source, chưa thao tác runtime | CONFIRMED_CODE; push CONFIG_DEPENDENT | E-M-401, E-B-401, E-M-217, E-QA-022, E-QA-025 · IMG-5-09 |
| Học trong course — Học viên / Mobile | /classrooms/{courseId} | Tuần đã công bố, tài liệu, assignment, join-live, reviews, leaderboard và xin gia hạn. | Đã đọc source, chưa thao tác runtime | CONFIRMED_CODE; media/live CONFIG_DEPENDENT | E-M-402, E-M-406, E-QA-018, E-QA-019, E-QA-020, E-QA-026 · IMG-5-10 |
| Google Play Billing — Học viên / Android | /premium | Query/buy/restore, client verify, đối chiếu product/account, entitlement, RTDN và acknowledge. | Đã đọc source, chưa thao tác runtime | CONFIG_DEPENDENT; store run NOT_VERIFIED | E-M-219, E-M-407, E-B-411, E-B-412, E-QA-015, E-QA-016 · IMG-5-11 |
| Web login — Admin, Teacher / Web | login shell và /dashboard | Chấp nhận ADMIN/TEACHER, khôi phục phiên và refresh. Student session bị từ chối. | Đã đọc source, chưa thao tác runtime | CONFIRMED_CODE | E-W-204, E-W-203, E-W-401 · IMG-5-12 |
| Admin dashboard — Admin / Web | /dashboard | Users/course/subscription/content KPI, cảnh báo và tutor usage. | Đã đọc source, chưa thao tác runtime | CONFIRMED_CODE | E-W-403, E-W-401 · IMG-5-13 |
| Quản trị course — Admin / Web | /courses, /courses/{id}/students, /courses/{id}/syllabus | Tạo/sửa course, membership, tuần/tài liệu, leaderboard. Reviews xuất hiện với PRO_MAX. | Đã đọc source, chưa thao tác runtime | CONFIRMED_CODE | E-W-402, E-W-404, E-B-406, E-B-407, E-B-408 · IMG-5-14 |
| Course của Teacher và grading — Teacher / Web | /my_courses, /courses/{id}/assignments, /courses/{id}/grading | Course được phân công, giao bài, đọc bài nộp, chấm và xử lý extension. | Đã đọc source, chưa thao tác runtime | CONFIRMED_CODE | E-W-402, E-W-405, E-B-406, E-B-409, E-QA-019, E-QA-026 · IMG-5-15 |
| Nội dung học — Admin, Teacher / Web | /topics, /vocabularies, /questions, /skill-exercises, /ipa, /speaking | Admin quản lý topic/IPA/question bank. Teacher có menu topic/IPA dạng xem, từ vựng/scenario có thao tác theo quyền. | Đã đọc source, chưa thao tác runtime | CONFIRMED_CODE | E-W-401 · IMG-5-16 |
| Tutor Web — Admin, Teacher / Web | /tutor | Conversation, citation và tài liệu theo quyền, tích hợp Backend RAG. | Đã đọc source, chưa thao tác runtime | CONFIG_DEPENDENT | E-W-401, E-B-128, E-B-129, E-QA-014 · IMG-5-17 |
| Kiểm chứng adaptive — Admin / Web | /settings → tab Kiểm chứng mô hình | Sáu panel Elo, Kalman, review, recommendation, CAT và AHP. | Đã đọc source, chưa thao tác runtime | CONFIRMED_CODE; kết quả TO_MEASURE | E-W-301, E-W-302, E-W-303, E-B-301 · IMG-5-18 |
| Chat và speaking reports — Admin, Teacher / Web | /chat, /speaking | Chat realtime/polling, scenario và báo cáo phiên luyện nói. | Đã đọc source, chưa thao tác runtime | CONFIG_DEPENDENT | E-W-411, E-W-401, E-W-208, E-W-209, E-W-407, E-B-132, E-QA-021 · IMG-5-19 |
| Users/subscription/audit — Admin / Web | /users, /subscriptions, /audit-logs | Trang quản trị tài khoản, gói và nhật ký. Quyền server cần đối chiếu riêng từng thao tác. | Đã đọc source, chưa thao tác runtime | CONFIRMED_CODE ở menu/component | E-W-401 · IMG-5-20 |
| Đánh giá cuối roadmap — Học viên / Mobile | /final-assessment, /final-assessment/report/{id} | Eligibility, phiên cuối, report AI/template và tạo roadmap tiếp theo. | Đã đọc source, chưa thao tác runtime | CONFIRMED_CODE; feedback AI CONFIG_DEPENDENT | E-M-408, E-M-409, E-B-103, E-B-136, E-QA-023 · IMG-5-27 |
| Enrollment — Học viên Mobile, Admin Web | /classrooms?view=catalog, /classrooms?view=requests; Web /enrollment-requests | Học viên gửi/hủy yêu cầu. Admin approve/reject, membership được xử lý ở Backend. | Đã đọc source, chưa thao tác runtime | CONFIRMED_CODE | E-M-406, E-W-406, E-B-404, E-B-405, E-QA-017 · IMG-5-28 |
| Theo dõi và feedback — Teacher / Web, Học viên / Mobile | /students/{courseId}/{studentId}, /courses/{id}/reviews | Theo dõi vocabulary/pronunciation/speaking/skill/roadmap/test, AI draft và publish review theo course. | Đã đọc source, chưa thao tác runtime | CONFIRMED_CODE; AI CONFIG_DEPENDENT | E-W-410, E-W-401, E-W-407, E-W-404, E-W-409, E-B-410, E-B-137, E-QA-020 · IMG-5-29 |
| Profile, settings, announcement — Học viên Mobile; Admin, Teacher Web | Mobile /profile/information, /profile/settings; Web /profile, /announcements | Thông tin cá nhân, theme/language/password, thông báo và nhắc assignment theo role. | Đã đọc source, chưa thao tác runtime | CONFIRMED_CODE; delivery CONFIG_DEPENDENT | E-M-401, E-W-401, E-W-408, E-B-403 · IMG-5-30 |

## Các hình dành cho kết quả chức năng

[ẢNH IMG-5-01 — Onboarding, xác thực — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-02 — Home và today plan — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-03 — Roadmap — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-04 — Luyện grammar/reading/listening — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-05 — Từ vựng, flashcard, review và game — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-06 — Pronunciation và IPA — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-07 — Speaking — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-08 — AI tutor — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-09 — Progress, league và notification — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-10 — Học trong course — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-11 — Google Play Billing — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-12 — Web login — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-13 — Admin dashboard — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-14 — Quản trị course — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-15 — Course của Teacher và grading — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-16 — Nội dung học — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-17 — Tutor Web — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-18 — Kiểm chứng adaptive — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-19 — Chat và speaking reports — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-20 — Users/subscription/audit — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-27 — Đánh giá cuối roadmap — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-28 — Enrollment — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-29 — Theo dõi và feedback — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-30 — Profile, settings, announcement — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

## Kịch bản trình diễn xuyên client

1. Admin tạo course thử, gán Teacher và chuẩn bị tài khoản Học viên. Teacher tạo tuần và assignment trong course được phân công.
2. Học viên gửi enrollment request trên Mobile, Admin xét duyệt ở /enrollment-requests. Học viên tải lại để thấy membership.
3. Học viên đọc tuần published, làm/nộp bài. Teacher chấm ở /courses/{id}/grading, tạo nháp nhận xét và publish theo điều kiện course.
4. Học viên tải lại Mobile để đối chiếu assignment/result/review. Dùng ID dữ liệu thử xuyên hai client, ghi thời gian và SHA.
5. Với Android Billing, owner trình diễn bằng môi trường test được phép dùng và che mọi token/receipt/account. Với Tutor/Speaking, ghi provider/model/config thực và trạng thái fallback.

Các bước dựa trên E-B-405, E-B-406, E-B-408, E-B-409, E-B-410, E-M-406, E-W-402, E-W-405, E-W-406. Trạng thái kịch bản là NOT_RUN. Apple purchase verification còn NOT_FOUND trong scope E-M-219, E-M-407, E-B-412.

Ảnh triển khai/CI, báo cáo test và biểu đồ thực nghiệm dùng IMG-5-21 đến IMG-5-26 trong checklist. Các kết luận accuracy, latency, WER, retention và learning gain cần số đo có provenance theo [CH05-04](CH05-04-thuc-nghiem-danh-gia-AI.md).
