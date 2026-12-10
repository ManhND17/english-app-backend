# Tình huống biên và tính nhất quán

## MUST KNOW — bất biến và ranh giới

| Tình huống | Cơ chế hiện có | Điều chưa được suy ra |
|---|---|---|
| Token mua được gửi từ hai tài khoản | Owner check và unique store/reference | Unique không thay việc xác thực với Google |
| Verify và RTDN cùng cập nhật | Khóa token đã có, cập nhật trạng thái có điều kiện | Không có một transaction bao trùm Google và DB |
| Acknowledge lỗi sau commit | Retry và markAcknowledged riêng | Không rollback được quyền lợi đã ghi bằng rollback HTTP |
| Hai đơn đang mở cùng khóa/người | User lock khi tạo, partial unique PENDING/WAITLISTED | Không cấm lịch sử đơn đã kết thúc |
| Hai Admin duyệt ghế cuối | Khóa course trước request, kiểm tra lại capacity | UI hiển thị còn chỗ không phải cam kết giữ chỗ |
| Plan hết hạn sau gửi đơn | Kiểm tra lại khi duyệt, lifecycle cleanup | Không chỉ dựa eligibility lúc gửi |
| Bài nộp retry | Khóa assignment và unique assignment/student | Đã GRADED không được nộp lại như một bài mới |
| Giáo viên lưu cùng điểm | So sánh điểm và nhận xét, không tăng revision | Request score=null còn đường cần gia cố |
| Sửa điểm thật | Revision mới, sourceRef và notification key mới | Chưa có replay Elo theo điểm override |
| Hai lần join-live | Khóa activity, unique activity/student, cộng phút lần đầu | Không đo được thời gian hiện diện thật |
| Tuần được publish lại | Giữ nội dung/ngày bài đã có submission | Không thể tổng quát hóa cho mọi API sửa nội dung |
| Thay đổi profile đồng thời | @Version và retry trên đường tương ứng | Không phải mọi entity đều có optimistic locking |
| Mất tín hiệu after-commit | Worker có polling và claim DB | Không có số đo độ trễ backlog trong hồ sơ này |
| Retry sự kiện | Unique nguồn và transaction xử lý claim | Không bảo đảm mọi tác dụng provider đúng một lần |
| Push lỗi | Outbox tách gửi khỏi commit chính | Thiết bị không được bảo đảm nhận ngay |
| Upload tệp rồi DB lỗi | Hai hệ thống có biên giao dịch riêng | Không có rollback phân tán tự động |
| Đồng thời tạo lịch live | Query kiểm tra xung đột | Chưa chứng minh loại mọi race |
| Đồng thời tạo FINAL review | Scheduler dùng periodIndex=1, schema bắt buộc có giá trị, unique theo khóa–người–loại kỳ–chỉ số kỳ | Cần đo cách xử lý giao dịch thua cuộc khi cả hai cùng kiểm tra tồn tại trước insert |
| Tạo nháp khi AI lỗi | Fallback theo quy tắc | aiDraft=true không chứng minh gọi AI thành công |
| Xem lịch sử khóa ENDED | Alumni guard ở một số API | Gateway course detail còn có thể chặn |

Nguồn chính [StoreSubscriptionSync · dòng 74](../../../src/main/java/com/example/english_app/service/subscription/googleplay/StoreSubscriptionSync.java#L74), [EnrollmentCommandService · dòng 97](../../../src/main/java/com/example/english_app/service/course/EnrollmentCommandService.java#L97), [AssignmentSubmissionService · dòng 228](../../../src/main/java/com/example/english_app/service/course/AssignmentSubmissionService.java#L228), [CourseLiveScheduleService · dòng 124](../../../src/main/java/com/example/english_app/service/course/CourseLiveScheduleService.java#L124), [CourseWeekPublishService · dòng 53](../../../src/main/java/com/example/english_app/service/course/CourseWeekPublishService.java#L53), [TodayPlanService · dòng 90](../../../src/main/java/com/example/english_app/service/adaptive/recommendation/TodayPlanService.java#L90), [LearningEventProcessor · dòng 18](../../../src/main/java/com/example/english_app/service/adaptive/event/LearningEventProcessor.java#L18), [CourseReviewScheduler · dòng 143](../../../src/main/java/com/example/english_app/scheduler/CourseReviewScheduler.java#L143).

## SHOULD KNOW — phân tích chỗ cuối bằng trình tự thời gian

1. Admin A và B cùng có giao diện hiển thị một chỗ còn trống.
2. A khóa course, B chờ khóa course.
3. A khóa request của mình, kiểm tra lại và thêm membership ACTIVE, rồi commit.
4. B lấy được khóa, đọc sức chứa mới và không được thêm vượt giới hạn.
5. Nếu trước đó trạng thái request B đã được chuyển WAITLISTED, approval vẫn phải kiểm tra toàn bộ điều kiện hiện tại.

Điểm quyết định nằm ở service trong transaction, không nằm ở số đếm đã tải lên Web. Nguồn [EnrollmentCommandService · dòng 97](../../../src/main/java/com/example/english_app/service/course/EnrollmentCommandService.java#L97).

## SHOULD KNOW — mô hình nhất quán sự kiện

```mermaid
sequenceDiagram
 participant API as Nghiệp vụ
 participant DB as PostgreSQL
 participant Worker as Worker
 participant C as Consumer
 API->>DB: Lưu dữ liệu và outbox cùng transaction
 DB-->>API: Commit
 API-->>Worker: Đánh thức sau commit
 Worker->>DB: Claim công việc
 Worker->>C: Xử lý trong transaction riêng
 C->>DB: Cập nhật dữ liệu dẫn xuất
 Worker->>DB: Đánh dấu xong theo claim
 Note over Worker,DB: Polling phục hồi khi mất tín hiệu đánh thức
```

AtomicBoolean trong worker chỉ chặn reentry trong cùng tiến trình. Phối hợp nhiều instance phải dựa claim DB, không dựa biến Java. Khi một lần xử lý lỗi, rollback dữ liệu của transaction đó và cơ chế retry phải giữ quan hệ giữa claim và trạng thái. Nguồn [LearningEventWorker · dòng 22](../../../src/main/java/com/example/english_app/scheduler/LearningEventWorker.java#L22), [LearningEventQueueStore · dòng 14](../../../src/main/java/com/example/english_app/repository/adaptive/LearningEventQueueStore.java#L14).

## ADVANCED — trạng thái gần giống nhưng không đồng nghĩa

| Cặp | Phân biệt |
|---|---|
| CANCELED và EXPIRED subscription | Hủy gia hạn có thể còn thời gian quyền lợi |
| PENDING enrollment và ACTIVE membership | Chờ quyết định khác đã tham gia |
| WAITLISTED và APPROVED | Hàng chờ chưa cấp quyền học |
| LATE enum và late boolean | Một bên trạng thái bài nộp, một bên chỉ báo trễ theo quy tắc lịch |
| autoScore và score | Điểm nguồn tự động khác điểm cuối có thể override |
| DRAFT và PUBLISHED review | AI hoặc giáo viên soạn chưa đồng nghĩa đã công bố |
| MASTERED và PROFICIENT | Điều kiện stability/bằng chứng khác nhau |
| Score và confidence | Ước lượng năng lực khác độ chắc chắn nội bộ |
| Plan freshness và roadmap version | Làm mới gợi ý ngày khác sinh lại lộ trình |

## ADVANCED — những kiểm thử bổ sung nên làm

Đây là đề xuất, chưa chạy trong nhiệm vụ viết tài liệu. Dùng DB riêng và barrier để hai transaction cùng đến chỗ kiểm tra cuối. Kiểm tra số bản ghi cùng trạng thái sau commit, không chỉ HTTP status. Các ca ưu tiên gồm hai approval chỗ cuối, hai token lần đầu, publish đối đầu submit, hai lịch live chồng nhau, hai FINAL review và regrade null score. Fault injection cho outbox cần làm chết worker sau claim và trước markDone, rồi kiểm tra không mất công việc và không nhân đôi tác động.
