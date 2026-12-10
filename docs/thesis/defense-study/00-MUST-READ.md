# Hướng dẫn ôn bảo vệ NexLingo

Ngày đối chiếu 04/12/2026, múi giờ Asia/Bangkok. Đề tài **Hệ thống học tập tiếng Anh tích hợp trí tuệ nhân tạo**. Tài liệu giải thích thiết kế và giới hạn của phiên bản được kiểm tra, không thay thế nghiên cứu người học.

## MUST KNOW — luận điểm trung tâm

NexLingo tổ chức vòng phản hồi từ đánh giá đầu vào, luyện tập, cập nhật trạng thái người học đến lựa chọn hoạt động tiếp theo. Đóng góp cần trình bày là tích hợp các thuật toán có thể kiểm tra với nghiệp vụ học tập. Không trình bày Elo, Kalman, FSRS hay mô hình ngôn ngữ như thuật toán mới do nhóm phát minh.

| Tầng chứng cứ | Có thể kết luận | Không thể suy ra |
|---|---|---|
| Mã nguồn và kiểm thử | Có đường xử lý, trạng thái và kiểm soát cụ thể | Mọi tình huống vận hành đều đã được kiểm chứng |
| Thực nghiệm mô phỏng | Sai số hoặc hành vi trong cấu hình và dữ liệu đã chạy | Hiệu quả học tập thực tế |
| Nghiên cứu người dùng | Chưa có đối chứng dài hạn trong hồ sơ được kiểm tra | Không được tự điền mức tăng CEFR hoặc sự hài lòng |

## MUST KNOW — những điều không được nói sai

1. Google Play Billing có luồng mua và xác minh. iOS chưa có luồng Apple IAP hoàn chỉnh. Dependency StoreKit hoặc enum không chứng minh đã triển khai.
2. Lộ trình tuần dựa trên quy tắc và thư viện nội dung. Kế hoạch ngày dùng ngân sách thời gian và trạng thái mới.
3. Chấm hoặc sửa điểm phát `ASSIGNMENT_GRADED`, nhưng `LearnerModelConsumer` không nhận sự kiện này. Không nói mọi lần sửa điểm đều cập nhật Elo hoặc Kalman.
4. “Thành thạo” từ vựng là trạng thái dựa trên độ ổn định trí nhớ và bằng chứng sử dụng, không phải chứng nhận năng lực.
5. Điểm danh ghi nhận yêu cầu tham gia. Thời gian cộng theo thời lượng dự kiến chưa phải thời gian hiện diện được nhà cung cấp cuộc họp xác nhận.
6. Backend còn **9 ca không đạt trên 1.801 ca** trong lần kiểm thử được lưu.
7. RAG được đánh giá với mô hình cục bộ nhỏ và kho thử nghiệm, không đại diện trực tiếp cho provider vận hành.
8. AHP đề xuất trọng số. API tính AHP không tự áp dụng cấu hình.
9. Mobile Production Gate hiện kiểm tra điều kiện, chưa phát hành công khai.
10. Chưa có bằng chứng đào tạo LLM riêng hay cải thiện kết quả học tập ngoài đời qua đối chứng.

Nguồn [GoogleBillingStore.supported · dòng 25](../../../../nexlingo/lib/features/premium/data/google_billing_store.dart#L25), [LearnerModelConsumer · dòng 15](../../../src/main/java/com/example/english_app/service/adaptive/learner/LearnerModelConsumer.java#L15), [WordMemory · dòng 56](../../../src/main/java/com/example/english_app/service/adaptive/model/WordMemory.java#L56), [CourseLiveScheduleService · dòng 124](../../../src/main/java/com/example/english_app/service/course/CourseLiveScheduleService.java#L124), [AdaptiveEvaluationService · dòng 227](../../../src/main/java/com/example/english_app/service/adaptive/evaluation/AdaptiveEvaluationService.java#L227) và [báo cáo kiểm thử](../testing/CH05-ket-qua-kiem-thu.md).

## Phiên bản và phạm vi

| Kho | Commit đã đọc | Trạng thái lúc bắt đầu |
|---|---|---|
| Backend | `009d4e95add7a5c1899bc1e29adf382a9cb85d5f` | Chỉ có `docs/thesis/sequence/` chưa theo dõi, gồm ba tệp của nhiệm vụ trước |
| Mobile | `705b2b8eb173fd24544e537267c41de897ae2be4` | Sạch |
| Web Admin và Teacher | `ce6d99e2a594b9ff8db491ed565aae1e5f09a8f9` | Sạch |

Lần này chỉ thêm 14 tài liệu trong `docs/thesis/defense-study/`, không sửa ứng dụng, cấu hình hay kiểm thử. Kết quả thí nghiệm và kiểm thử được đọc từ hồ sơ có sẵn, không chạy lại hoặc gọi API tính phí.

Commit Backend của hồ sơ thực nghiệm là `ae35c4ce89b3d952ab7fbc22ea9caec899af30ec`, Mobile của hồ sơ kiểm thử là `ee63a7755a04441417270a92be0cc06eaaddc1fa`. Đối chiếu Backend giữa commit thực nghiệm và HEAD không có khác biệt trong `src` và `.github`. Vẫn giữ thời điểm và commit gốc của lần chạy, không gọi kết quả lịch sử là một lần chạy mới.

## Thứ tự ôn

| Mức | Tài liệu | Mục tiêu |
|---|---|---|
| MUST KNOW | [Tổng quan](01-system-overview.md), [thuật toán](05-adaptive-learning-and-ai.md), [sáu UC](06-my-responsibility-deep-dive.md) | Hiểu đóng góp và nghiệp vụ |
| MUST KNOW | [Thực nghiệm](09-testing-and-experiments.md), [phản biện](12-critical-review-and-limitations.md) | Hiểu kết luận được phép |
| SHOULD KNOW | [Kiến trúc](02-system-architecture-and-design.md), [dữ liệu](03-database-design.md), [luồng nghiệp vụ](04-business-workflows.md) | Truy vết xuyên ba kho |
| SHOULD KNOW | [Nhất quán](07-edge-cases-and-data-consistency.md), [bảo mật và triển khai](08-security-and-deployment.md) | Giải thích lỗi và đồng thời |
| MUST KNOW | [120 câu chung](10-defense-questions-and-answers.md), [48 câu UC](11-my-responsibility-questions.md) | Tập trả lời và phản biện |
| MUST KNOW | [Phiếu ôn cuối](13-final-defense-cheatsheet.md) | Nhớ luận điểm và số liệu |

**Đã triển khai** nghĩa là có đường xử lý trong mã. **Một phần** nghĩa là còn thiếu đường sử dụng hoàn chỉnh. **Chưa kiểm chứng** nghĩa là chưa có phép đo tương ứng. **Đề xuất** là cải tiến chưa được xem là chức năng hiện có.

Lý do kiến trúc được ghi như diễn giải kỹ thuật, trừ khi có tài liệu quyết định trực tiếp. Các ví dụ tính tay là minh họa, không phải số liệu thực nghiệm. Dòng mã dẫn theo các commit ở trên.
