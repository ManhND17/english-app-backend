# Tài liệu backend NexLingo

Tài liệu xếp theo chức năng. Mỗi chức năng có thể gồm: đặc tả (`*_spec`), thiết kế (`*_design`), kế hoạch (`*_plan`), hướng dẫn tích hợp mobile (`*_mobile_guide`).

| Thư mục | Nội dung | Module cũ |
|---|---|---|
| [onboarding/](onboarding/) | Đăng ký đầu vào, bài kiểm tra xếp lớp, lộ trình tuần, lịch sử lộ trình và bài kiểm tra | Module 0 |
| [pronunciation/](pronunciation/) | Phát âm IPA: 44 âm, từ ví dụ, cặp âm tối thiểu, quy tắc phát âm | Module 1 |
| [vocabulary/](vocabulary/) | Chủ đề, từ vựng, ôn tập, gamification | Module 2 |
| [speaking/](speaking/) | Luyện nói với AI, kịch bản tự tạo, tối ưu độ trễ | Module 3 |
| [classroom/](classroom/) | Lớp học, khóa học theo tuần, bài tập mini-game, lớp theo gói, quản lý khóa học | Module 4 |
| [adaptive_learning/](adaptive_learning/) | Học thích ứng: mô hình năng lực, kế hoạch hôm nay, tiến bộ, mốc thành tích; [v2/](adaptive_learning/v2/) — cá nhân hóa v2 (ôn từ có kiểm tra, FSRS, Elo, gợi ý có căn cứ) | Module 5 |
| [skill_practice/](skill_practice/) | Luyện Đọc, Nghe, Ngữ pháp | LRG |
| [final_assessment/](final_assessment/) | Bài kiểm tra cuối khóa, báo cáo, lộ trình tiếp theo | |
| [ai_tutor/](ai_tutor/) | Gia sư AI (chatbox RAG) | |
| [chat/](chat/) | Chat học viên – giáo viên – quản trị | |
| [notifications/](notifications/) | Thông báo, job thông báo xếp hạng | |
| [payment/](payment/) | Gói cước, Google Play Billing | |
| [permissions/](permissions/) | Phân quyền theo vai trò | |
| [mobile/](mobile/) | [mobile_api.md](mobile/mobile_api.md) — điểm vào cho mobile; [changelog/](mobile/changelog/) — thay đổi API theo ngày (`mobile_changes_YYYY-MM-DD.md`) | |

Quy ước khi thêm tài liệu:

- Đặt trong thư mục của chức năng; chức năng mới thì tạo thư mục mới và thêm một dòng vào bảng trên.
- Tên file theo mẫu `<chức năng>_<loại>.md` (ví dụ `ai_tutor_design.md`), không dùng tên chung như `flow.md`.
- Thay đổi API ảnh hưởng mobile ghi vào `mobile/changelog/mobile_changes_YYYY-MM-DD.md`.
