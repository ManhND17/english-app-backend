# Thiết kế dữ liệu

## MUST KNOW — đọc schema theo chuỗi migration

Schema hiện tại dùng `courses`, `course_students` và `course_id`. Migration cũ còn tên `classes`, nhưng V142 đổi tên bảng, cột và tên ràng buộc liên quan. Không vẽ hai bảng như hai thực thể hiện cùng tồn tại. Nguồn [V142__rename_classes_to_courses.sql · dòng 3](../../../src/main/resources/db/migration/V142__rename_classes_to_courses.sql#L3).

## MUST KNOW — các cụm quan hệ chính

| Cụm | Bảng và entity | Quan hệ và lý do tách |
|---|---|---|
| Tài khoản | users — User | Một người liên kết nhiều kết quả, yêu cầu và giao dịch. Có trạng thái hoạt động, deletedAt và phiên bản token |
| Quyền lợi | subscription_plans, user_subscriptions — SubscriptionPlan, UserSubscription | Plan là cấu hình chung, subscription là quyền lợi có thời hạn của người dùng |
| Cửa hàng | store_subscriptions, store_orders — StoreSubscription, StoreOrder | Token gói khác đơn gia hạn. Tách để đối chiếu nguồn và lịch sử giao dịch |
| Tham gia | courses, enrollment_requests, course_students | Yêu cầu chưa phải tư cách học viên. CourseStudent là bảng nối nhiều người với nhiều khóa, có trạng thái và ngày tham gia |
| Nội dung tuần | course_weeks, course_week_activities | Một khóa nhiều tuần, một tuần nhiều hoạt động. Hoạt động có thể trỏ đến assignment |
| Bài tập | assignments, assignment_submissions, assignment_extensions | Nội dung giao, kết quả của từng người và quyết định gia hạn có vòng đời riêng |
| Học trực tuyến | course_live_attendances | Một học viên có tối đa một bản ghi cho một hoạt động |
| Nhận xét | course_reviews | Theo học viên, khóa và kỳ. Giữ statsSnapshot của kỳ nhận xét |
| Trạng thái thích nghi | learner_profiles, learner_skill_states, knowledge_states, item_difficulties | Hồ sơ tổng, từng kỹ năng, từng thành phần kiến thức và độ khó câu hỏi được tách theo độ hạt |
| Trí nhớ từ | student_vocabulary_progress, vocabulary_review_sessions, vocabulary_review_words, vocabulary_review_answers | Trạng thái hiện tại khác phiên ôn và bằng chứng trả lời |
| Kế hoạch | today_plans, today_plan_items | Khóa duy nhất gồm học viên, ngày và múi giờ. Mỗi kế hoạch có nhiều mục với trạng thái riêng. [V64__today_plans.sql · dòng 20](../../../src/main/resources/db/migration/V64__today_plans.sql#L20) |
| Sự kiện | learning_events | Nguồn hoạt động, payload, trạng thái claim và retry cho cập nhật dẫn xuất |
| Tutor | ai_conversation, ai_message, kb_document, kb_chunk, kb_relation | Hội thoại khác nguồn tài liệu, đoạn truy xuất và quan hệ tri thức |

Nguồn [User · dòng 14](../../../src/main/java/com/example/english_app/entity/user/User.java#L14), [StoreSubscription · dòng 19](../../../src/main/java/com/example/english_app/entity/subscription/StoreSubscription.java#L19), [CourseStudent · dòng 14](../../../src/main/java/com/example/english_app/entity/course/CourseStudent.java#L14), [AssignmentSubmission · dòng 16](../../../src/main/java/com/example/english_app/entity/course/AssignmentSubmission.java#L16), [V133__adaptive_v2_models.sql · dòng 43](../../../src/main/resources/db/migration/V133__adaptive_v2_models.sql#L43), [V137__ai_tutor.sql · dòng 15](../../../src/main/resources/db/migration/V137__ai_tutor.sql#L15).

```mermaid
erDiagram
 users ||--o{ enrollment_requests : submits
 courses ||--o{ enrollment_requests : receives
 users ||--o{ course_students : joins
 courses ||--o{ course_students : contains
 courses ||--o{ course_weeks : organizes
 course_weeks ||--o{ course_week_activities : contains
 courses ||--o{ assignments : assigns
 assignments ||--o{ assignment_submissions : receives
 users ||--o{ assignment_submissions : submits
 assignments ||--o{ assignment_extensions : allows
 course_week_activities ||--o{ course_live_attendances : records
 users ||--o{ course_live_attendances : joins
```

Sơ đồ chỉ biểu diễn quan hệ chính. Không hàm ý mọi hoạt động tuần đều sinh assignment.

Quan hệ một-một có thể là tùy chọn. Mỗi câu kỹ năng có tối đa một bản ghi độ khó vì item_difficulties.item_id vừa là PK vừa là FK đến skill_exercise_items.id. Bản ghi độ khó được bổ sung khi có dữ liệu, trong khi định nghĩa câu vẫn tồn tại độc lập. Một ví dụ khác là liên kết @OneToOne từ StoreSubscription sang UserSubscription. Với quan hệ một-nhiều, nhiều assignment_submissions cùng tham chiếu một assignment nhưng mỗi cặp assignment–student là duy nhất. [V133__adaptive_v2_models.sql · dòng 61](../../../src/main/resources/db/migration/V133__adaptive_v2_models.sql#L61), [StoreSubscription · dòng 42](../../../src/main/java/com/example/english_app/entity/subscription/StoreSubscription.java#L42), [AssignmentSubmission · dòng 16](../../../src/main/java/com/example/english_app/entity/course/AssignmentSubmission.java#L16).

## SHOULD KNOW — khóa và ràng buộc có ý nghĩa

| Bất biến | Bằng chứng | Ý nghĩa |
|---|---|---|
| Một membership cho cặp khóa–học viên | CourseStudent unique(course_id, student_id) | Duyệt lại cần cập nhật bản ghi phù hợp, không tạo thành viên trùng |
| Một yêu cầu đang mở cho cặp khóa–học viên | V110 partial unique với PENDING và WAITLISTED | Vẫn giữ được yêu cầu đã kết thúc để tra lịch sử |
| Một bài nộp cho cặp bài–học viên | AssignmentSubmission unique | Nộp lại khi được phép cập nhật cùng thực thể |
| Một gia hạn cho cặp bài–học viên | AssignmentExtension unique | Yêu cầu bị từ chối có thể chuyển lại REQUESTED theo luật |
| Một điểm danh cho cặp hoạt động–học viên | V108 unique | Chống hai bản ghi khi nhấn tham gia nhiều lần |
| Một tuần số n trong một khóa | CourseWeek unique | Không trùng số thứ tự trong cùng khóa |
| Token cửa hàng không trùng trong cùng store | StoreSubscription unique(store, store_reference) | Kết hợp kiểm tra owner để ngăn chuyển quyền token |
| Một trạng thái thành phần kiến thức | V133 unique(student_id, kc_type, kc_key) | Cập nhật tích lũy đúng đối tượng |
| Sự kiện nguồn không trùng | V60 uk_learning_event_source | Retry không tạo sự kiện nguồn mới ngoài ý định |
| Tin nhắn client không trùng trong hội thoại | V137 unique(conversation_id, client_message_id) | Hỗ trợ retry gửi tin |

Nguồn [V110__custom_deadlines_and_waitlist.sql · dòng 28](../../../src/main/resources/db/migration/V110__custom_deadlines_and_waitlist.sql#L28), [AssignmentExtension · dòng 13](../../../src/main/java/com/example/english_app/entity/course/AssignmentExtension.java#L13), [V108__live_session_schedule_and_attendance.sql · dòng 34](../../../src/main/resources/db/migration/V108__live_session_schedule_and_attendance.sql#L34), [CourseWeek · dòng 16](../../../src/main/java/com/example/english_app/entity/course/CourseWeek.java#L16), [V60__learning_events.sql · dòng 27](../../../src/main/resources/db/migration/V60__learning_events.sql#L27).

Chỉ PK/FK không đủ bảo đảm quyền người gọi, hạn nộp, sức chứa hoặc sở hữu token. Những luật đó cần service. Các khóa ref đa loại trong bài tập cần `AssignmentReferenceService` kiểm tra đúng loại và đúng chủ sở hữu, không thể coi một số ID bất kỳ là FK đến tất cả bảng nội dung.

## ADVANCED — chỉ mục và truy vấn

Index `student_id, next_review_at` phục vụ lấy từ đến hạn. Index trạng thái/thời điểm giúp claim sự kiện và nhận xét quá hạn. `kb_chunk` có HNSW cosine và GIN cho văn bản, thêm chỉ mục phạm vi nguồn. SQL truy xuất còn phải lọc quyền và phiên bản mô hình embedding. Có index không đồng nghĩa đã chứng minh tốc độ tại mọi quy mô.

Nguồn [V133__adaptive_v2_models.sql · dòng 34](../../../src/main/resources/db/migration/V133__adaptive_v2_models.sql#L34), [V137__ai_tutor.sql · dòng 91](../../../src/main/resources/db/migration/V137__ai_tutor.sql#L91), [KbChunkStore · dòng 26](../../../src/main/java/com/example/english_app/repository/tutor/KbChunkStore.java#L26).

## MUST KNOW — giao dịch, khóa và rollback

`approveRequest` tìm courseId, khóa khóa học, khóa yêu cầu rồi kiểm tra lại sức chứa. Hai Admin duyệt chỗ cuối cùng được tuần tự hóa ở cùng khóa học. `submitAssignment` và `gradeSubmission` khóa assignment, khi chấm còn khóa submission. `TodayPlan`, `LearnerProfile` và `LearnerSkillState` có `@Version`. TodayPlanService có retry xung đột cập nhật.

Nguồn [EnrollmentCommandService · dòng 97](../../../src/main/java/com/example/english_app/service/course/EnrollmentCommandService.java#L97), [AssignmentSubmissionService · dòng 210](../../../src/main/java/com/example/english_app/service/course/AssignmentSubmissionService.java#L210), [TodayPlan · dòng 92](../../../src/main/java/com/example/english_app/entity/adaptive/TodayPlan.java#L92), [LearnerProfile · dòng 60](../../../src/main/java/com/example/english_app/entity/adaptive/LearnerProfile.java#L60), [LearnerSkillState · dòng 97](../../../src/main/java/com/example/english_app/entity/adaptive/LearnerSkillState.java#L97), [TodayPlanService · dòng 90](../../../src/main/java/com/example/english_app/service/adaptive/recommendation/TodayPlanService.java#L90).

Rollback bảo vệ các ghi DB trong cùng transaction. Nó không thu hồi một email đã gửi, một tệp đã tải lên Cloudinary hay thao tác đã được Google Play tiếp nhận. Outbox ghi ý định thông báo cùng dữ liệu chính, rồi gửi sau commit để tách lỗi truyền tải khỏi nghiệp vụ.

## SHOULD KNOW — chuẩn hóa và snapshot

Tách request khỏi membership tránh đồng nhất “đã gửi đơn” với “đã được học”. Tách assignment khỏi submission tránh nhân bản nội dung giao cho từng học viên. Tách token khỏi order tránh coi gia hạn là gói hoàn toàn mới.

Snapshot từ vựng của bài nộp, kết quả theo kỳ và dữ liệu lộ trình là phi chuẩn hóa có mục đích giữ ngữ cảnh. Không dùng snapshot như dữ liệu realtime tuyệt đối. `autoScore`, điểm cuối và người sửa điểm lưu nguồn gốc quyết định. `gradingRevision` hỗ trợ phân biệt cập nhật thật với retry.

## ADVANCED — rủi ro còn lại

Scheduler ghi period_index=1 cho kỳ FINAL. Cột period_index bắt buộc có giá trị và khóa duy nhất gồm course_id, student_id, period_type, period_index. Nếu hai tiến trình cùng vượt qua bước kiểm tra tồn tại, chỉ một bản ghi cùng khóa có thể commit. Cách giao dịch còn lại phục hồi sau xung đột cần phép thử nhiều instance. [Kiểm tra và tạo kỳ FINAL · dòng 150](../../../src/main/java/com/example/english_app/scheduler/CourseReviewScheduler.java#L150), [Ràng buộc chỉ số kỳ · dòng 7](../../../src/main/resources/db/migration/V107__course_reviews.sql#L7).

Nguồn [V107__course_reviews.sql · dòng 23](../../../src/main/resources/db/migration/V107__course_reviews.sql#L23), [CourseReviewScheduler · dòng 143](../../../src/main/java/com/example/english_app/scheduler/CourseReviewScheduler.java#L143). Không khẳng định mọi bảng đều soft delete. `User.deletedAt` không tạo một chính sách xóa mềm toàn hệ thống.
