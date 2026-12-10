# Phiếu ôn ngay trước buổi bảo vệ

## MUST KNOW — bài nói mở đầu khoảng 40 giây

“Đề tài của em là hệ thống học tiếng Anh tích hợp trí tuệ nhân tạo. Bài toán em giải quyết là chọn hoạt động tiếp theo phù hợp với một người học cụ thể. Hệ thống bắt đầu từ khảo sát và đánh giá năng lực, theo dõi kết quả từng loại bài, rồi dùng hồ sơ đó để lập lộ trình và gợi ý việc học trong ngày. Giáo viên có thể tổ chức khóa, giao bài, theo dõi và phản hồi. Nhóm đã so sánh các thuật toán với baseline trên dữ liệu mô phỏng và giữ cả kết quả bất lợi. Hiệu quả đối với người học thực tế là bước đánh giá tiếp theo.”

## MUST KNOW — một câu cho mỗi thuật toán

| Khi hội đồng hỏi | Trả lời từ cơ chế |
|---|---|
| CAT chọn câu nào? | Chọn câu có phương sai năng lực hậu nghiệm kỳ vọng thấp nhất. Trong bài nhị phân, đúng/sai cập nhật phân bố năng lực trên lưới. |
| EAP và CEFR khác nhau ở đâu? | EAP là trung bình có trọng số của năng lực. Kết quả mỗi kỹ năng xét khối lượng theo band và giới hạn trong thiết kế. Tổng hợp placement dùng trung vị bậc kỹ năng. |
| Staircase là gì? | Baseline tăng một bậc sau câu đúng, giảm một bậc sau câu sai. Nó xác định mức câu tiếp theo bằng bước dịch bậc. |
| Elo cập nhật gì? | So đáp án thật với xác suất dự đoán trước khi trả lời, rồi điều chỉnh cả năng lực người học và độ khó câu. |
| Kalman tin điểm mới bao nhiêu? | Gain phụ thuộc bất định hiện tại và nhiễu quan sát. Điểm nói và phát âm có tham số nhiễu riêng. |
| FSRS xếp lịch thế nào? | Dùng độ ổn định của trí nhớ để tính lúc recall dự đoán chạm ngưỡng. Fixed7 và Fixed12 ôn theo khoảng cố định 7 và 12 ngày. |
| Một từ thành thạo khi nào? | Theo mặc định, S ≥ 90 ngày, ít nhất hai bằng chứng tự gõ và hai bằng chứng dùng trong ngữ cảnh. Hai lần tăng số tự gõ cách nhau ≥ 7 ngày, số sử dụng tăng tối đa một lần mỗi ngày. |
| Roadmap và gợi ý ngày khác nhau ra sao? | Roadmap tạo tuần từ mục tiêu, kỹ năng, mức CEFR và thư viện. Kế hoạch ngày xếp việc theo nhu cầu, độ phù hợp, hạn và ngân sách thời gian. |
| AHP dùng để làm gì? | Từ so sánh cặp, tính trọng số và CR. API trả cấu hình đề xuất khi nhất quán. |
| RAG có đóng góp gì? | Tìm nguồn được phép theo vector và từ khóa, hợp nhất hạng, đưa vào prompt và kiểm tra trích dẫn đầu ra. |

[Thuật toán, ví dụ tính tay và mã nguồn](05-adaptive-learning-and-ai.md).

## MUST KNOW — sáu tình huống nên nói được không cần nhìn giấy

1. **Mua gói.** Callback mua dẫn đến verify token, kiểm owner/product và đồng bộ quyền. Android có đường Google Play. iOS còn thiếu luồng Apple IAP hoàn chỉnh.
2. **Chỗ cuối.** Admin khóa course rồi request và kiểm lại điều kiện. APPROVED mới tạo hoặc kích hoạt membership. WAITLISTED vẫn là yêu cầu.
3. **Học tuần.** Học viên đủ quyền xem tuần PUBLISHED. Join-live từ 15 phút trước buổi, muộn từ đúng start+15 phút. Phút lưu theo lịch.
4. **Sửa nội dung.** Republish cho phép tiêu đề/mô tả đi theo giáo án, giữ nội dung và hạn của assignment khi đã có submission.
5. **Chấm bài.** Điểm máy, điểm cuối và revision có mục đích riêng. Sự kiện chấm tác động báo cáo và kế hoạch. Consumer năng lực nhận kết quả luyện tập gốc.
6. **Nhận xét.** Giáo viên xem thống kê kỳ, soạn/sửa rồi công bố. Nháp có thể đến từ model hoặc mẫu dự phòng. Học viên nhận bản đã công bố.

[Hành vi chính xác theo từng UC](06-my-responsibility-deep-dive.md) · [48 câu hỏi tình huống](11-my-responsibility-questions.md).

## MUST KNOW — số nào đáng nhớ?

| Phép đo | Kết quả cần nhớ | Điều kiện phải nói cùng |
|---|---|---|
| CAT | RMSE khoảng **147 so 204** cho Bayesian/Staircase | Mô phỏng 1PL, 120 người mỗi seed, 5 câu một kỹ năng, 5 seed |
| Elo | Log loss **0,567 so 0,631/0,632** | Bản tuned, dự đoán trước cập nhật, baseline learner/item trên cùng lịch sử |
| Kalman | Phát âm **10,870 so 10,855** RMSE của EWMA | Cùng dữ liệu mô phỏng. Hai bộ lọc gần nhau |
| FSRS | **7,43 so 12** lượt ôn, **73,53% so 90,82%** P nhớ ngày 90 | So Fixed7 trong lần thử ban đầu. Hai mục tiêu là số lượt và trí nhớ |
| Cá nhân hóa | **100% so 25%** chọn kỹ năng yếu đầu tiên | 576 tình huống mỗi phương án, bốn candidate cùng thời lượng, thiếu việc khẩn |
| RAG | M2 Recall@5 **0,735**, M6 **0,829** | Số câu có gold lần lượt là 34 và 35. Chấm ngữ nghĩa vẫn cần người |
| Speaking | WER **1,90% sạch**, **5,06% nhiễu** | Giọng tổng hợp và Whisper tiny.en tại máy thử |
| Kiểm thử | Backend **1.792/1.801**, còn 9 ca không đạt. Mobile **3.654/3.654** | Kết quả cuối trong hồ sơ. Web lint và production build đều exit 0 |

[Kết quả thực nghiệm và cách đọc mẫu số](09-testing-and-experiments.md) · [Báo cáo kiểm thử gốc](../testing/CH05-ket-qua-kiem-thu.md).

## SHOULD KNOW — câu trả lời khi thiếu phép đo

**“Công nghệ này có tốt hơn ngoài đời không?”** Em đã đo được kết quả trong các kịch bản mô phỏng và môi trường cục bộ đã nêu. Để kết luận ngoài đời em cần tập dữ liệu người học độc lập, đo trong cùng thời gian và có nhóm so sánh.

**“Phần nào do nhóm làm?”** Nhóm thiết kế luồng dữ liệu từ bài học đến hồ sơ, nối các thuật toán với nội dung có thật, triển khai quyền và nghiệp vụ, xây đường truy xuất cho AI và đánh giá bằng baseline. Phần sinh văn bản và các dịch vụ giọng nói phụ thuộc provider được cấu hình.

**“Em chắc chắn điều này từ đâu?”** Với chức năng, em chỉ đường gọi từ giao diện đến service và bản ghi. Với số liệu, em đưa commit đo, nguồn dữ liệu, mẫu số, baseline và log. Với một thiếu sót, em nêu điều kiện phát sinh, tác động và phép kiểm chứng tiếp theo.

## ADVANCED — dẫn chứng có thể mở khi bị hỏi sâu

- Trường hợp hai người cùng duyệt một chỗ. [approveRequest · dòng 97](../../../src/main/java/com/example/english_app/service/course/EnrollmentCommandService.java#L97).
- Trường hợp điểm giáo viên đổi và sự kiện gửi đi. [gradeSubmission · dòng 247](../../../src/main/java/com/example/english_app/service/course/AssignmentSubmissionService.java#L247), [assignmentGraded · dòng 187](../../../src/main/java/com/example/english_app/service/adaptive/event/LearningActivityEvents.java#L187).
- Công thức chọn câu và điều kiện thành thạo. [expectedPosteriorVariance · dòng 85](../../../src/main/java/com/example/english_app/service/assessment/cat/BayesCat.java#L85), [level · dòng 78](../../../src/main/java/com/example/english_app/service/adaptive/model/WordMemory.java#L78).
- Quyền sau khi hết plan, snapshot nhận xét và số liệu đo. [Các tình huống nhất quán](07-edge-cases-and-data-consistency.md), [những điểm hội đồng có thể phản biện](12-critical-review-and-limitations.md).
