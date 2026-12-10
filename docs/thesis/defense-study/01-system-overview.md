# Tổng quan hệ thống và đóng góp

## MUST KNOW — vấn đề và phạm vi

NexLingo kết nối ba nhu cầu. Học viên cần biết điểm xuất phát và hoạt động nên học tiếp. Giáo viên cần giao nội dung, theo dõi và phản hồi. Quản trị viên cần kiểm soát tài khoản, nội dung, quyền lợi và yêu cầu tham gia. Đây là mục tiêu thể hiện qua chức năng, chưa phải kết quả khảo sát định lượng thị trường.

| Vai trò | Chức năng hiện có | Ranh giới |
|---|---|---|
| Học viên Mobile | Khảo sát, placement, roadmap, kế hoạch ngày, từ vựng, kỹ năng, phát âm, hội thoại, tutor, khóa học | Phụ thuộc nội dung và dữ liệu hoạt động |
| Giáo viên Web | Nội dung tuần, bài tập, chấm bài, gia hạn, điểm danh, dashboard, nhận xét | Quyền theo khóa được phân công |
| Admin Web | Quản trị tài khoản, khóa, yêu cầu tham gia, nội dung, xác minh mô hình | Có màn hình xác minh không đồng nghĩa đã chứng minh hiệu quả |

Điểm vào được thể hiện tại [ClassroomsPage · dòng 125](../../../../nexlingo/lib/features/classroom/presentation/pages/classroom_pages.dart#L125), [TodayPlanPage · dòng 28](../../../../nexlingo/lib/features/adaptive_learning/presentation/pages/today_plan_page.dart#L28), [DashboardPage · dòng 56](../../../../english-app-frontend/src/pages/DashboardPage.tsx#L56). Kiểm tra phạm vi khóa nằm ở [CourseAccessService · dòng 62](../../../src/main/java/com/example/english_app/service/course/CourseAccessService.java#L62).

## MUST KNOW — thành phần thông minh

| Nhóm | Thành phần | Bản chất |
|---|---|---|
| Ước lượng | Bayesian CAT, Elo, Kalman, FSRS | Thuật toán toán học áp dụng vào trạng thái người học |
| Cá nhân hóa | Roadmap, RecommendationScorer | Quy tắc và xếp hạng có điều kiện |
| Hỗ trợ cấu hình | AHP | So sánh cặp và kiểm tra tính nhất quán |
| AI sinh nội dung | Tutor, hội thoại, gợi ý kịch bản, nhận xét nháp | Tích hợp mô hình ngoài, điều phối ngữ cảnh và kiểm tra đầu ra |
| Giọng nói | STT, đánh giá phát âm, TTS, AudioMetricsService | Dịch vụ giọng nói kết hợp đặc trưng tín hiệu |
| Nghiệp vụ | Thanh toán, duyệt tham gia, giao bài | Máy trạng thái, giao dịch và kiểm tra quyền |

Nguồn [BayesCat · dòng 14](../../../src/main/java/com/example/english_app/service/assessment/cat/BayesCat.java#L14), [SkillMasteryModels · dòng 41](../../../src/main/java/com/example/english_app/service/adaptive/learner/SkillMasteryModels.java#L41), [RoadmapGenerationService · dòng 35](../../../src/main/java/com/example/english_app/service/onboarding/RoadmapGenerationService.java#L35), [SpeakingAiClient · dòng 522](../../../src/main/java/com/example/english_app/service/speaking/SpeakingAiClient.java#L522), [AudioMetricsService · dòng 22](../../../src/main/java/com/example/english_app/service/speaking/AudioMetricsService.java#L22).

## MUST KNOW — vòng phản hồi

```mermaid
flowchart LR
 A[Khảo sát và đánh giá đầu vào] --> B[Hồ sơ và ước lượng kỹ năng]
 A --> C[Lộ trình tuần]
 B --> D[Kế hoạch ngày]
 C --> D
 D --> E[Luyện tập và kết quả]
 E --> F[Sự kiện học tập]
 F --> B
 F --> G[Tiến độ và mốc thành tích]
 F --> D
 H[Đánh giá cuối] --> C
 H --> B
```

Nhánh sự kiện đến hồ sơ chỉ áp dụng cho loại consumer hỗ trợ. Chấm bài có thể cập nhật tổng hợp và làm cũ kế hoạch ngày nhưng không trực tiếp cập nhật mô hình năng lực. Lộ trình không sinh lại sau mọi câu trả lời. Nguồn [LearnerModelConsumer · dòng 15](../../../src/main/java/com/example/english_app/service/adaptive/learner/LearnerModelConsumer.java#L15), [TodayPlanInvalidationConsumer · dòng 29](../../../src/main/java/com/example/english_app/service/adaptive/recommendation/TodayPlanInvalidationConsumer.java#L29), [RoadmapJobService · dòng 35](../../../src/main/java/com/example/english_app/service/onboarding/RoadmapJobService.java#L35).

Hai người cùng CEFR có thể khác kế hoạch vì điểm yếu, xác suất làm đúng, từ đến hạn, mục tiêu, lộ trình, hạn bài và thời gian có thể học. CEFR không thay thế toàn bộ hồ sơ.

## SHOULD KNOW — đóng góp có thể bảo vệ

- Tổ chức dữ liệu kết quả thành vòng phản hồi có thể truy vết, dùng mô hình phù hợp với câu trả lời nhị phân, điểm liên tục và trí nhớ.
- Nối gợi ý cá nhân với hoạt động có thể mở thật, có thời gian dự kiến và kiểm tra quyền.
- Kết hợp tự học với khóa do giáo viên quản lý, bảo toàn quan hệ giữa nội dung và kết quả.
- Bổ sung truy xuất tri thức, trích dẫn và kiểm tra đầu ra cho tutor.
- So sánh với baseline và công bố cả kết quả bất lợi.

Đây là đóng góp tích hợp, thiết kế và đánh giá. Chưa có khảo sát đối thủ đủ để tuyên bố vượt mọi ứng dụng học tiếng Anh.

## ADVANCED — giới hạn và hướng tiếp theo

Hệ thống không cấp chứng nhận CEFR độc lập, không chứng minh chẩn đoán toàn diện năng lực, không đo trực tiếp sự chú ý trong lớp và không bảo đảm AI luôn đúng. Apple IAP chưa hoàn chỉnh. Mô phỏng cho thấy thuật toán phản ứng trong điều kiện dựng, chưa chứng minh người học tiến bộ nhanh hơn.

Hiệu chuẩn trên dữ liệu thật có đồng ý sử dụng, đối chứng người học, đánh giá bởi nhiều người chấm, hoàn thiện iOS và bổ sung bằng chứng vận hành là các đề xuất tiếp theo.
