package com.example.english_app.exception;

import org.springframework.http.HttpStatus;

public enum ErrorCode {
    COURSE_RESOURCE_IN_USE(9009, "Không thể xóa khóa học đang có dữ liệu liên quan (học viên, bài tập hoặc tài liệu)", HttpStatus.CONFLICT),

    // Authentication
    INVALID_CREDENTIALS(1001, "Email hoặc mật khẩu không đúng", HttpStatus.UNAUTHORIZED),
    ACCOUNT_LOCKED(1002, "Tài khoản đã bị khóa", HttpStatus.FORBIDDEN),
    INVALID_TOKEN(1003, "Token không hợp lệ hoặc đã hết hạn", HttpStatus.UNAUTHORIZED),
    TOKEN_REVOKED(1004, "Token đã bị thu hồi", HttpStatus.UNAUTHORIZED),
    ACCESS_DENIED(1005, "Bạn không có quyền thực hiện hành động này", HttpStatus.FORBIDDEN),
    INVALID_RESET_LINK(1006, "Phiên đặt lại mật khẩu đã hết hạn, vui lòng làm lại từ đầu", HttpStatus.BAD_REQUEST),
    UNAUTHORIZED(1007, "Không có quyền truy cập", HttpStatus.UNAUTHORIZED),
    PASSWORD_MISMATCH(1010, "Mật khẩu xác nhận không khớp", HttpStatus.BAD_REQUEST),
    INCORRECT_OLD_PASSWORD(1011, "Mật khẩu cũ không đúng", HttpStatus.BAD_REQUEST),
    // Password reset OTP (data carries remainingAttempts / retryAfterSeconds where relevant)
    INVALID_OTP(1012, "Mã OTP không đúng", HttpStatus.BAD_REQUEST),
    OTP_EXPIRED(1013, "Mã OTP đã hết hạn hoặc không tồn tại, vui lòng gửi lại mã", HttpStatus.BAD_REQUEST),
    OTP_TOO_MANY_ATTEMPTS(1014, "Nhập sai mã OTP quá nhiều lần, vui lòng gửi lại mã mới", HttpStatus.BAD_REQUEST),
    OTP_RESEND_TOO_SOON(1015, "Vui lòng chờ trước khi gửi lại mã OTP", HttpStatus.TOO_MANY_REQUESTS),
    OTP_SEND_LIMIT_REACHED(1016, "Đã gửi quá nhiều mã OTP, vui lòng thử lại sau", HttpStatus.TOO_MANY_REQUESTS),
    REGISTRATION_EXPIRED(1017, "Phiên đăng ký đã hết hạn, vui lòng đăng ký lại", HttpStatus.BAD_REQUEST),

    // User
    USER_NOT_FOUND(2001, "Người dùng không tồn tại", HttpStatus.NOT_FOUND),
    EMAIL_ALREADY_EXISTS(2002, "Email đã được sử dụng", HttpStatus.BAD_REQUEST),
    PHONE_ALREADY_EXISTS(2003, "Số điện thoại đã được sử dụng", HttpStatus.BAD_REQUEST),

    INVALID_ACCOUNT_DELETION_TOKEN(2004, "Liên kết xác minh xóa tài khoản không hợp lệ hoặc đã hết hạn", HttpStatus.BAD_REQUEST),
    CANNOT_DELETE_OWN_ACCOUNT(2005, "Không thể tự xóa tài khoản đang đăng nhập", HttpStatus.CONFLICT),
    USER_OWNS_COURSE_DATA(2006, "Giáo viên đang phụ trách khóa học, bài tập hoặc tài liệu; hãy chuyển cho giáo viên khác trước khi xóa", HttpStatus.CONFLICT),
    CANNOT_CHANGE_OWN_ROLE(2007, "Không thể tự thay đổi vai trò của tài khoản đang đăng nhập", HttpStatus.CONFLICT),
    CANNOT_LOCK_OWN_ACCOUNT(2008, "Không thể tự khóa tài khoản đang đăng nhập", HttpStatus.CONFLICT),
    CANNOT_DEMOTE_LAST_ADMIN(2009, "Không thể hạ quyền quản trị viên duy nhất đang hoạt động", HttpStatus.CONFLICT),
    CANNOT_DEACTIVATE_LAST_ADMIN(2010, "Không thể khóa quản trị viên duy nhất đang hoạt động", HttpStatus.CONFLICT),
    CANNOT_RESET_OWN_PASSWORD(2011, "Không thể đặt lại mật khẩu của chính mình tại đây, hãy dùng chức năng đổi mật khẩu", HttpStatus.CONFLICT),

    // Permissions & Content Review
    PERMISSION_DENIED(2101, "Bạn không có quyền thực hiện hành động này", HttpStatus.FORBIDDEN),
    PERMISSION_UNKNOWN(2102, "Mã quyền không tồn tại trong danh mục", HttpStatus.BAD_REQUEST),
    PERMISSION_TARGET_INVALID(2103, "Chỉ được gán quyền chi tiết cho tài khoản giáo viên", HttpStatus.CONFLICT),
    CONTENT_NOT_REVIEWABLE(2104, "Học liệu không ở trạng thái chờ kiểm duyệt", HttpStatus.CONFLICT),
    CONTENT_SCOPE_LOCKED(2105, "Không thể thay đổi kho học liệu của nội dung đã được sử dụng", HttpStatus.CONFLICT),
    CONTENT_REVIEW_REASON_REQUIRED(2107, "Vui lòng nhập lý do từ chối kiểm duyệt học liệu", HttpStatus.BAD_REQUEST),

    // Google OAuth
    GOOGLE_LOGIN_RESTRICTED(3001, "Tài khoản này chỉ được đăng nhập bằng Google", HttpStatus.BAD_REQUEST),
    GOOGLE_PASSWORD_RESET_NOT_ALLOWED(3002, "Tài khoản Google không thể đặt lại mật khẩu", HttpStatus.BAD_REQUEST),
    INVALID_OAUTH2_CODE(3003, "Mã xác thực OAuth2 không hợp lệ hoặc đã hết hạn", HttpStatus.BAD_REQUEST),

    // Validation and request-level errors (GlobalExceptionHandler, security entry points)
    VALIDATION_FAILED(4000, "Dữ liệu không hợp lệ", HttpStatus.BAD_REQUEST),
    INVALID_REQUEST(4001, "Dữ liệu không hợp lệ", HttpStatus.BAD_REQUEST),
    INVALID_IMAGE_FILE(4002, "File tải lên phải là ảnh hợp lệ và không vượt quá 5 MB", HttpStatus.BAD_REQUEST),
    INVALID_AUDIO_FILE(4003, "File âm thanh phải là MP3, WAV, WEBM hoặc M4A hợp lệ và không vượt quá 5 MB", HttpStatus.BAD_REQUEST),
    MISSING_PARAMETER(4004, "Thiếu tham số bắt buộc", HttpStatus.BAD_REQUEST),
    PARAMETER_TYPE_MISMATCH(4005, "Tham số không đúng định dạng", HttpStatus.BAD_REQUEST),
    MISSING_REQUEST_PART(4006, "Thiếu phần dữ liệu bắt buộc trong yêu cầu", HttpStatus.BAD_REQUEST),
    METHOD_NOT_ALLOWED(4007, "Phương thức HTTP không được hỗ trợ cho đường dẫn này", HttpStatus.METHOD_NOT_ALLOWED),
    UNSUPPORTED_MEDIA_TYPE(4008, "Kiểu nội dung (Content-Type) không được hỗ trợ", HttpStatus.UNSUPPORTED_MEDIA_TYPE),
    FILE_TOO_LARGE(4009, "Kích thước file upload vượt quá giới hạn cho phép", HttpStatus.PAYLOAD_TOO_LARGE),
    DATA_CONFLICT(4010, "Dữ liệu bị trùng hoặc đang được dữ liệu khác sử dụng", HttpStatus.CONFLICT),
    CONCURRENT_UPDATE(4011, "Dữ liệu vừa được người khác cập nhật, vui lòng tải lại", HttpStatus.CONFLICT),
    RATE_LIMIT_EXCEEDED(4029, "Bạn đã gửi quá nhiều yêu cầu, vui lòng thử lại sau", HttpStatus.TOO_MANY_REQUESTS),

    // Onboarding
    ONBOARDING_ALREADY_COMPLETED(5001, "Bạn đã hoàn thành quá trình Onboarding", HttpStatus.BAD_REQUEST),
    PLACEMENT_TEST_ALREADY_COMPLETED(5002, "Bạn đã hoàn thành bài kiểm tra phân loại", HttpStatus.BAD_REQUEST),
    PLACEMENT_TEST_NOT_FOUND(5003, "Không tìm thấy bài kiểm tra phân loại", HttpStatus.NOT_FOUND),
    PLACEMENT_TEST_EXPIRED(5004, "Bài kiểm tra đã hết hạn", HttpStatus.BAD_REQUEST),
    ANSWER_ALREADY_SUBMITTED(5005, "Câu hỏi này đã được trả lời trong phiên làm bài hiện tại", HttpStatus.CONFLICT),
    AUDIO_PROCESSING_FAILED(5009, "Không thể xử lý audio", HttpStatus.BAD_REQUEST),
    UNSUPPORTED_AUDIO_FORMAT(5010, "Định dạng audio không được hỗ trợ. Vui lòng sử dụng WAV, MP3, WebM, OGG hoặc MP4/M4A", HttpStatus.UNSUPPORTED_MEDIA_TYPE),
    AUDIO_PAYLOAD_TOO_LARGE(5011, "Kích thước file audio vượt quá giới hạn cho phép (tối đa 5MB)", HttpStatus.PAYLOAD_TOO_LARGE),
    AUDIO_EMPTY_OR_CORRUPT(5012, "File audio rỗng hoặc không thể xử lý", HttpStatus.BAD_REQUEST),
    PRONUNCIATION_UNAVAILABLE(5013, "Dịch vụ chấm phát âm tạm thời không khả dụng", HttpStatus.SERVICE_UNAVAILABLE),
    ROADMAP_NOT_GENERATED(5014, "Lộ trình chưa được tạo. Vui lòng hoàn thành bài kiểm tra phân loại trước.", HttpStatus.NOT_FOUND),
    PLACEMENT_QUESTION_EXHAUSTED(5015, "Hết câu hỏi khả dụng cho kỹ năng này", HttpStatus.SERVICE_UNAVAILABLE),
    PLACEMENT_QUESTION_MISMATCH(5016, "Câu hỏi không khớp với trạng thái hiện tại của bài kiểm tra", HttpStatus.CONFLICT),
    PLACEMENT_TEST_INCOMPLETE(5017, "Bạn cần hoàn thành đủ số câu hỏi trước khi kết thúc bài kiểm tra", HttpStatus.CONFLICT),

    ROADMAP_GENERATING(5018, "Lộ trình đang được tạo, vui lòng thử lại sau", HttpStatus.CONFLICT),
    ROADMAP_GENERATION_FAILED(5019, "Không thể tạo lộ trình. Vui lòng yêu cầu thử lại", HttpStatus.SERVICE_UNAVAILABLE),

    IDEMPOTENCY_KEY_REUSED(5020, "Submission ID đã được dùng cho dữ liệu khác", HttpStatus.CONFLICT),
    SUBMISSION_IN_PROGRESS(5021, "Đáp án này đang được xử lý, vui lòng retry cùng submissionId", HttpStatus.CONFLICT),
    GOAL_SURVEY_REQUIRED(5022, "Vui lòng hoàn thành khảo sát mục tiêu trước khi làm bài kiểm tra phân loại", HttpStatus.CONFLICT),
    GOAL_SURVEY_LOCKED(5023, "Không thể thay đổi khảo sát mục tiêu sau khi đã bắt đầu bài kiểm tra phân loại", HttpStatus.CONFLICT),
    QUESTION_NOT_FOUND(5024, "Không tìm thấy câu hỏi kiểm tra phân loại", HttpStatus.NOT_FOUND),
    QUESTION_IN_USE(5025, "Câu hỏi đã được sử dụng trong bài kiểm tra phân loại; hãy vô hiệu hóa thay vì xóa", HttpStatus.CONFLICT),
    // Final test (docs/final_assessment); FINAL_TEST_NOT_ELIGIBLE carries data.reason
    FINAL_TEST_NOT_ELIGIBLE(5101, "Chưa đủ điều kiện làm bài kiểm tra cuối khóa", HttpStatus.CONFLICT),
    FINAL_TEST_ALREADY_TAKEN(5102, "Bạn đã làm bài kiểm tra cuối khóa cho lộ trình này", HttpStatus.CONFLICT),
    FINAL_REPORT_ALREADY_USED(5103, "Báo cáo này đã được dùng để tạo lộ trình mới", HttpStatus.CONFLICT),
    FINAL_REPORT_NOT_FOUND(5104, "Không tìm thấy báo cáo cuối khóa", HttpStatus.NOT_FOUND),

    // AI Quota
    QUOTA_EXCEEDED(6001, "Bạn đã hết lượt sử dụng AI hôm nay. Vui lòng nâng cấp gói Premium!", HttpStatus.FORBIDDEN),

    // Subscription Plan & Payment
    PLAN_NOT_FOUND(7001, "Gói cước không tồn tại", HttpStatus.NOT_FOUND),
    PLAN_ALREADY_EXISTS(7002, "Tên gói cước đã tồn tại", HttpStatus.BAD_REQUEST),
    PAYMENT_TRANSACTION_NOT_FOUND(7003, "Giao dịch thanh toán không tồn tại", HttpStatus.NOT_FOUND),
    IAP_INVALID_PURCHASE(7004, "Giao dịch trên cửa hàng ứng dụng không hợp lệ", HttpStatus.BAD_REQUEST),
    IAP_PURCHASE_OWNED_BY_ANOTHER_ACCOUNT(7005, "Giao dịch này đã gắn với một tài khoản khác", HttpStatus.CONFLICT),
    PLAN_IN_USE(7007, "Gói cước đang được dùng (gói Basic mặc định, khóa học hoặc lượt đăng ký) nên không xóa được", HttpStatus.CONFLICT),
    SUBSCRIPTION_NOT_FOUND(7008, "Lượt đăng ký không tồn tại", HttpStatus.NOT_FOUND),
    SUBSCRIPTION_MANAGED_BY_STORE(7009, "Gói này mua qua Google Play hoặc App Store; người dùng phải tự hủy trên cửa hàng ứng dụng", HttpStatus.CONFLICT),
    SUBSCRIPTION_NOT_ACTIVE(7010, "Lượt đăng ký không còn hiệu lực nên không hủy được", HttpStatus.CONFLICT),
    IAP_STORE_UNAVAILABLE(7006, "Chưa kiểm tra được giao dịch với cửa hàng ứng dụng, vui lòng thử lại sau", HttpStatus.SERVICE_UNAVAILABLE),

    // Vocabulary
    TOPIC_NOT_FOUND(8001, "Chủ đề không tồn tại", HttpStatus.NOT_FOUND),
    TOPIC_ALREADY_EXISTS(8002, "Chủ đề đã tồn tại", HttpStatus.BAD_REQUEST),
    VOCABULARY_NOT_FOUND(8003, "Từ vựng không tồn tại", HttpStatus.NOT_FOUND),
    VOCABULARY_ALREADY_EXISTS(8004, "Từ vựng đã tồn tại", HttpStatus.BAD_REQUEST),
    VOCABULARY_PROGRESS_NOT_FOUND(8005, "Không tìm thấy tiến trình học từ vựng này", HttpStatus.NOT_FOUND),
    VOCABULARY_NOT_PUBLISHED(8006, "Từ vựng chưa được phát hành", HttpStatus.FORBIDDEN),
    INVALID_REVIEW_RATING(8007, "Mức đánh giá không hợp lệ", HttpStatus.BAD_REQUEST),
    /** attemptId đã được xử lý – trả 200 với cached result thay vì 409 để Mobile retry an toàn */
    DUPLICATE_ATTEMPT(8008, "Attempt này đã được xử lý", HttpStatus.OK),
    DUPLICATE_ATTEMPT_CONFLICT(8009, "AttemptId đã được dùng cho payload khác", HttpStatus.CONFLICT),
    MINIGAME_ROUND_NOT_FOUND(8010, "Lượt chơi mini-game không tồn tại", HttpStatus.NOT_FOUND),
    MINIGAME_ROUND_CLOSED(8011, "Lượt chơi mini-game đã kết thúc", HttpStatus.CONFLICT),
    MINIGAME_ROUND_EMPTY(8012, "Lượt chơi chưa trả lời đủ 4 câu", HttpStatus.BAD_REQUEST),
    IMAGE_PROVIDER_REJECTED(8013, "Dịch vụ tạo ảnh từ chối yêu cầu (có thể đã hết lượt miễn phí). Hãy thử lại sau hoặc tải ảnh lên thủ công", HttpStatus.BAD_GATEWAY),
    VOCABULARY_GENERATION_FAILED(8014, "Không sinh được từ vựng bằng AI, vui lòng thử lại", HttpStatus.BAD_GATEWAY),
    MINIGAME_QUESTION_NOT_CURRENT(8015, "Câu hỏi này không phải câu hiện tại của lượt chơi hoặc đã được trả lời", HttpStatus.CONFLICT),
    VOCABULARY_NOT_PLAYABLE(8016, "Từ vựng chưa đủ dữ liệu để chơi mini-game", HttpStatus.BAD_REQUEST),
    TOPIC_NOT_PLAYABLE(8017, "Chủ đề cần ít nhất 4 từ chơi được để giao bài tập", HttpStatus.BAD_REQUEST),
    TOPIC_IN_USE(8018, "Chủ đề còn từ vựng hoặc đã có dữ liệu học; hãy tạm ngưng chủ đề thay vì xóa", HttpStatus.CONFLICT),
    VOCABULARY_IN_USE(8019, "Từ vựng đã có dữ liệu học của học viên; hãy chuyển sang lưu trữ thay vì xóa", HttpStatus.CONFLICT),
    VOCABULARY_STATUS_TRANSITION_INVALID(8020, "Chỉ có thể lưu nháp hoặc gửi duyệt; từ vựng được xuất bản qua bước kiểm duyệt", HttpStatus.BAD_REQUEST),
    VOCABULARY_NOT_PENDING_REVIEW(8021, "Từ vựng không ở trạng thái chờ duyệt", HttpStatus.CONFLICT),
    VOCABULARY_SELF_APPROVAL_FORBIDDEN(8022, "Người soạn hoặc sửa từ vựng lần cuối không được tự duyệt; cần một quản trị viên khác", HttpStatus.FORBIDDEN),
    VOCABULARY_BULK_REVIEW_FLAGGED(8023, "Có từ được đánh dấu cần kiểm tra riêng; hãy duyệt từng từ", HttpStatus.CONFLICT),
    VOCABULARY_BULK_REVIEW_SAMPLE_REQUIRED(8024, "Cần duyệt tay đủ số từ mẫu của đợt nhập trước khi duyệt hàng loạt", HttpStatus.CONFLICT),
    VOCABULARY_IMPORT_FILE_INVALID(8025, "Tệp nhập không hợp lệ; cần tệp .jsonl, mỗi dòng là một từ vựng", HttpStatus.BAD_REQUEST),
    VOCABULARY_IMPORT_TOO_LARGE(8026, "Tệp nhập vượt quá giới hạn dung lượng hoặc số dòng", HttpStatus.BAD_REQUEST),
    VOCABULARY_PART_OF_SPEECH_REQUIRED(8028, "Từ chưa có loại từ; hãy bổ sung loại từ trước khi duyệt", HttpStatus.CONFLICT),
    VOCABULARY_IMPORT_BATCH_NOT_FOUND(8027, "Đợt nhập dữ liệu không tồn tại", HttpStatus.NOT_FOUND),
    VOCABULARY_IMPORT_BATCH_RUNNING(8028, "Đợt nhập dữ liệu đang được xử lý", HttpStatus.CONFLICT),

    // Speaking Coach
    SCENARIO_NOT_FOUND(8101, "Kịch bản giao tiếp không tồn tại", HttpStatus.NOT_FOUND),
    SCENARIO_ALREADY_EXISTS(8102, "Tên kịch bản giao tiếp đã tồn tại", HttpStatus.BAD_REQUEST),
    SESSION_NOT_FOUND(8103, "Không tìm thấy phiên giao tiếp", HttpStatus.NOT_FOUND),

    SPEAKING_CONFLICT(8104, "Phiên hoặc lượt nói chưa sẵn sàng", HttpStatus.CONFLICT),
    SPEAKING_UNAVAILABLE(8105, "Dịch vụ hội thoại tạm thời không khả dụng", HttpStatus.SERVICE_UNAVAILABLE),
    SPEAKING_AUDIO_PENDING(8106, "Âm thanh đang được tạo, vui lòng chờ", HttpStatus.CONFLICT),
    SPEAKING_AUDIO_FAILED(8107, "Tạo âm thanh thất bại, vui lòng thử lại lượt nói", HttpStatus.CONFLICT),
    SPEAKING_AUDIO_MISSING(8108, "Không tìm thấy dữ liệu âm thanh", HttpStatus.NOT_FOUND),
    SPEAKING_AUDIO_NO_SPEECH(8112, "Không phát hiện tiếng nói trong bản ghi", HttpStatus.BAD_REQUEST),
    SPEAKING_TTS_INVALID_OUTPUT(8113, "Dịch vụ tạo giọng nói không trả về âm thanh MP3 hợp lệ", HttpStatus.SERVICE_UNAVAILABLE),
    SPEAKING_TTS_UNAVAILABLE(8114, "Dịch vụ tạo giọng nói tạm thời không khả dụng", HttpStatus.SERVICE_UNAVAILABLE),
    SPEAKING_TTS_INTERRUPTED(8115, "Quá trình tạo giọng nói bị gián đoạn", HttpStatus.SERVICE_UNAVAILABLE),
    SPEAKING_TURN_LIMIT_REACHED(8116, "Bạn đã dùng hết số lượt nói của phiên này. Hãy kết thúc phiên để nhận đánh giá", HttpStatus.FORBIDDEN),
    CUSTOM_SCENARIO_LIMIT_REACHED(8117, "Bạn đã tạo tối đa số kịch bản của gói hiện tại. Hãy xoá bớt hoặc nâng cấp gói Premium", HttpStatus.FORBIDDEN),
    SCENARIO_IN_USE(8120, "Kịch bản đã có phiên luyện nói hoặc đang được giao làm bài tập; hãy tắt kịch bản thay vì xóa", HttpStatus.CONFLICT),
    SPEAKING_RETRY_LIMIT_REACHED(8119, "Đã thử lại quá số lần cho phép. Hãy bắt đầu phiên mới", HttpStatus.CONFLICT),
    SCENARIO_SUGGESTION_INVALID(8118, "AI chưa tạo được gợi ý hợp lệ, vui lòng thử lại", HttpStatus.BAD_GATEWAY),

    // Course
    COURSE_NOT_FOUND(9001, "Khóa học không tồn tại", HttpStatus.NOT_FOUND),
    STUDENT_ALREADY_IN_COURSE(9002, "Học viên đã tham gia khóa học này", HttpStatus.BAD_REQUEST),
    MATERIAL_NOT_FOUND(9003, "Tài liệu giảng dạy không tồn tại", HttpStatus.NOT_FOUND),
    SYLLABUS_NOT_FOUND(9004, "Lộ trình học không tồn tại", HttpStatus.NOT_FOUND),
    ASSIGNMENT_NOT_FOUND(9005, "Bài tập không tồn tại", HttpStatus.NOT_FOUND),
    SUBMISSION_NOT_FOUND(9006, "Bài nộp không tồn tại", HttpStatus.NOT_FOUND),
    STUDENT_NOT_IN_COURSE(9007, "Học viên không thuộc khóa học này", HttpStatus.FORBIDDEN),
    COURSE_ACCESS_DENIED(9008, "Bạn không có quyền truy cập vào khóa học này", HttpStatus.FORBIDDEN),
    COURSE_HAS_STUDENTS(9010, "Không thể hủy kích hoạt khóa học đang có học viên đăng ký", HttpStatus.BAD_REQUEST),
    MATERIAL_CONTENT_UNAVAILABLE(9012, "Không thể tải nội dung tài liệu từ kho lưu trữ. Vui lòng tải lại tài liệu", HttpStatus.BAD_GATEWAY),
    STUDENT_PLAN_TOO_LOW(9013, "Gói hiện tại của học viên thấp hơn gói yêu cầu của khóa học", HttpStatus.CONFLICT),
    VOCABULARY_ASSIGNMENT_INCOMPLETE(9014, "Bạn chưa hoàn thành tất cả các từ của bài tập", HttpStatus.CONFLICT),
    ASSIGNMENT_CONTENT_UNAVAILABLE(9015, "Nội dung bài tập tạm thời không khả dụng", HttpStatus.CONFLICT),
    ASSIGNMENT_RESULT_NOT_FIRST_ATTEMPT(9016, "Chỉ nộp được lượt làm bài đầu tiên sau khi bài tập được giao", HttpStatus.BAD_REQUEST),
    ASSIGNMENT_HAS_SUBMISSIONS(9011, "Bài tập đã có bài nộp nên không thể xóa hoặc đổi nội dung được giao", HttpStatus.CONFLICT),

    // IPA Module
    PHONEME_NOT_FOUND(9101, "Không tìm thấy âm IPA với id đã cho", HttpStatus.NOT_FOUND),
    EXAMPLE_WORD_NOT_FOUND(9102, "Không tìm thấy từ ví dụ với id đã cho", HttpStatus.NOT_FOUND),
    PRONUNCIATION_RULE_NOT_FOUND(9103, "Không tìm thấy quy tắc phát âm", HttpStatus.NOT_FOUND),
    MINIMAL_PAIR_NOT_FOUND(9104, "Không tìm thấy cặp âm đối lập", HttpStatus.NOT_FOUND),
    PRACTICE_LOG_NOT_FOUND(9105, "Không tìm thấy lịch sử luyện phát âm", HttpStatus.NOT_FOUND),

    // Skill practice: Reading, Listening, Grammar
    EXERCISE_NOT_FOUND(9201, "Bài luyện kỹ năng không tồn tại", HttpStatus.NOT_FOUND),
    EXERCISE_NOT_AVAILABLE(9202, "Bài luyện kỹ năng hiện không khả dụng", HttpStatus.CONFLICT),
    EXERCISE_INVALID_CONTENT(9203, "Nội dung bài luyện chưa hợp lệ", HttpStatus.BAD_REQUEST),
    EXERCISE_NOT_EDITABLE(9204, "Không thể chỉnh sửa trực tiếp phiên bản bài luyện này", HttpStatus.CONFLICT),
    ATTEMPT_NOT_FOUND(9205, "Không tìm thấy lượt làm bài", HttpStatus.NOT_FOUND),
    GRAMMAR_POINT_NOT_FOUND(9206, "Chủ điểm ngữ pháp không tồn tại hoặc đã bị ẩn", HttpStatus.NOT_FOUND),
    LISTENING_AUDIO_FAILED(9207, "Không thể tạo audio cho bài nghe", HttpStatus.BAD_GATEWAY),
    EXERCISE_CHANGED(9208, "Bài luyện đã có phiên bản mới, vui lòng bắt đầu lại", HttpStatus.CONFLICT),
    EXERCISE_EDIT_CONFLICT(9209, "Bản nháp đã được người khác cập nhật, vui lòng tải lại", HttpStatus.CONFLICT),
    EXERCISE_VERSION_ALREADY_EXISTS(9210, "Bài luyện đã có một phiên bản nháp kế tiếp", HttpStatus.CONFLICT),
    SKILL_EXERCISE_GENERATION_FAILED(9211, "Không thể sinh bài luyện bằng AI", HttpStatus.BAD_GATEWAY),

    // Announcements
    ANNOUNCEMENT_AUDIENCE_NOT_ALLOWED(9301, "Bạn không được gửi thông báo tới nhóm người nhận này", HttpStatus.FORBIDDEN),
    ANNOUNCEMENT_NO_RECIPIENTS(9302, "Không có người nhận phù hợp", HttpStatus.BAD_REQUEST),

    // Weekly Course Management (Module 4)
    WEEK_ACTIVITY_INVALID(9401, "Học liệu sai loại hoặc không dùng được cho hoạt động này", HttpStatus.BAD_REQUEST),
    WEEK_ACTIVITY_LOCKED(9402, "Không thể thay đổi hoặc xóa học liệu của hoạt động đã có bài nộp", HttpStatus.CONFLICT),
    COURSE_WEEK_NOT_FOUND(9403, "Không tìm thấy tuần học", HttpStatus.NOT_FOUND),
    COURSE_WEEK_EXISTS(9404, "Số tuần này đã tồn tại trong khóa học", HttpStatus.CONFLICT),
    COURSE_WEEK_HAS_SUBMISSIONS(9405, "Không thể xóa tuần học đã có học viên nộp bài", HttpStatus.CONFLICT),
    REVIEW_NOT_ALLOWED(9406, "Chức năng nhận xét chỉ áp dụng cho khóa học Pro Max hoặc kỳ học chưa kết thúc", HttpStatus.CONFLICT),
    COURSE_PLAN_REQUIRED(9407, "Gói tài khoản hiện tại không đủ điều kiện tham gia khóa học này", HttpStatus.CONFLICT),
    LIVE_SESSION_NOT_ALLOWED(9408, "Buổi học trực tuyến chỉ được áp dụng cho khóa học Pro Max", HttpStatus.CONFLICT),
    COURSE_FULL(9409, "Khóa học đã đủ sĩ số tối đa", HttpStatus.CONFLICT),
    COURSE_CLOSED(9410, "Khóa học đã kết thúc hoặc không còn cho phép thao tác này", HttpStatus.CONFLICT),
    ENROLLMENT_REQUEST_EXISTS(9411, "Bạn đã có một yêu cầu tham gia khóa học đang chờ xét duyệt", HttpStatus.CONFLICT),
    EXTENSION_INVALID(9412, "Thời gian gia hạn không hợp lệ hoặc vượt quá số ngày cho phép", HttpStatus.BAD_REQUEST),
    TOO_MANY_ENROLLMENT_REQUESTS(9413, "Bạn đã có quá số yêu cầu tham gia khóa học đang chờ duyệt cho phép", HttpStatus.CONFLICT),
    ALREADY_ENROLLED(9414, "Bạn đã là học viên đang theo học của khóa học này", HttpStatus.CONFLICT),
    ENROLLMENT_REQUEST_NOT_FOUND(9415, "Yêu cầu tham gia khóa học không tồn tại", HttpStatus.NOT_FOUND),
    ENROLLMENT_REQUEST_NOT_PENDING(9416, "Yêu cầu tham gia khóa học không còn ở trạng thái chờ duyệt", HttpStatus.CONFLICT),
    COURSE_REVIEW_NOT_FOUND(9417, "Không tìm thấy bản nhận xét định kỳ", HttpStatus.NOT_FOUND),
    REVIEW_ALREADY_PUBLISHED(9418, "Bản nhận xét này đã được xuất bản", HttpStatus.CONFLICT),
    REVIEW_RATING_INVALID(9419, "Điểm đánh giá phải từ 1 đến 5", HttpStatus.BAD_REQUEST),
    TEACHER_SCHEDULE_CONFLICT(9420, "Giáo viên đã có lịch dạy khóa học khác trùng khung giờ này", HttpStatus.CONFLICT),
    COURSE_SCHEDULE_CONFLICT(9421, "Khóa học đã có buổi học trực tuyến khác trùng khung giờ này", HttpStatus.CONFLICT),
    LIVE_SESSION_ENDED(9422, "Buổi học trực tuyến đã kết thúc", HttpStatus.BAD_REQUEST),
    LIVE_SESSION_NOT_STARTED(9423, "Chưa đến thời gian mở phòng học trực tuyến (mở trước 15 phút)", HttpStatus.BAD_REQUEST),
    LIVE_SESSION_NOT_FOUND(9424, "Không tìm thấy buổi học trực tuyến", HttpStatus.NOT_FOUND),

    // Teacher - Student Chat (Pro Max)
    CHAT_PLAN_REQUIRED(9451, "Học viên cần có gói Pro Max để sử dụng chức năng nhắn tin", HttpStatus.FORBIDDEN),
    CHAT_NOT_ALLOWED(9452, "Bạn không đủ điều kiện để nhắn tin với người dùng này", HttpStatus.FORBIDDEN),
    CHAT_CONVERSATION_NOT_FOUND(9453, "Cuộc trò chuyện không tồn tại hoặc bạn không có quyền truy cập", HttpStatus.NOT_FOUND),
    CHAT_MESSAGE_INVALID(9454, "Nội dung tin nhắn rỗng, quá dài hoặc file đính kèm không hợp lệ", HttpStatus.BAD_REQUEST),
    CHAT_MESSAGE_TOO_LONG(9459, "Nội dung tin nhắn vượt quá độ dài cho phép", HttpStatus.BAD_REQUEST),
    CHAT_ATTACHMENT_INVALID(9458, "File đính kèm không hợp lệ", HttpStatus.BAD_REQUEST),
    CHAT_RATE_LIMIT(9455, "Bạn đang gửi tin nhắn quá nhanh, vui lòng thử lại sau giây lát", HttpStatus.TOO_MANY_REQUESTS),
    REALTIME_TICKET_INVALID(9456, "Vé kết nối không hợp lệ hoặc đã hết hạn", HttpStatus.UNAUTHORIZED),
    CONVERSATION_READ_ONLY(9457, "Cuộc trò chuyện đang ở chế độ chỉ đọc, bạn không thể gửi tin nhắn", HttpStatus.FORBIDDEN),
    CHAT_MESSAGE_NOT_FOUND(9460, "Tin nhắn không tồn tại", HttpStatus.NOT_FOUND),
    CHAT_MESSAGE_FORBIDDEN(9461, "Bạn chỉ có thể sửa hoặc thu hồi tin nhắn của chính mình", HttpStatus.FORBIDDEN),
    CHAT_MESSAGE_NOT_EDITABLE(9462, "Tin nhắn này không thể chỉnh sửa", HttpStatus.BAD_REQUEST),
    CHAT_GROUP_FORBIDDEN(9463, "Chỉ quản trị viên nhóm mới thực hiện được thao tác này", HttpStatus.FORBIDDEN),
    CHAT_GROUP_INVALID(9464, "Thông tin nhóm chat không hợp lệ", HttpStatus.BAD_REQUEST),
    CHAT_NOT_A_GROUP(9465, "Cuộc trò chuyện này không phải nhóm chat", HttpStatus.BAD_REQUEST),
    CHAT_GROUP_CREATE_FORBIDDEN(9466, "Chỉ giáo viên hoặc quản trị viên mới có thể tạo nhóm chat", HttpStatus.FORBIDDEN),

    // Leaderboard
    LEADERBOARD_USER_NOT_RANKABLE(9470, "Chỉ học viên mới có thể bị loại khỏi bảng xếp hạng", HttpStatus.BAD_REQUEST),
    LEADERBOARD_JOB_RUNNING(9471, "Job thông báo xếp hạng đang chạy, vui lòng thử lại sau", HttpStatus.CONFLICT),
    LEADERBOARD_NOTIFICATION_DISABLED(9472, "Thông báo xếp hạng đang tắt, chỉ có thể chạy thử (dry-run)", HttpStatus.CONFLICT),
    LEAGUE_DISABLED(9473, "Giải đấu chưa được bật", HttpStatus.NOT_FOUND),
    LEAGUE_WEEK_INVALID(9474, "Tuần giải đấu không hợp lệ: phải là ngày thứ Hai và không nằm ở tương lai", HttpStatus.BAD_REQUEST),
    LEAGUE_COHORT_NOT_FOUND(9475, "Nhóm giải đấu không tồn tại", HttpStatus.NOT_FOUND),

    // System settings
    SETTING_GROUP_NOT_FOUND(9480, "Nhóm cấu hình không tồn tại", HttpStatus.NOT_FOUND),
    SETTING_INVALID(9481, "Giá trị cấu hình không hợp lệ", HttpStatus.BAD_REQUEST),
    SETTING_VERSION_CONFLICT(9482, "Cấu hình vừa được người khác thay đổi, vui lòng tải lại rồi thử lại", HttpStatus.CONFLICT),

    // AI tutor
    TUTOR_CONVERSATION_NOT_FOUND(9500, "Hội thoại không tồn tại", HttpStatus.NOT_FOUND),
    TUTOR_MESSAGE_TOO_LONG(9501, "Câu hỏi quá dài", HttpStatus.BAD_REQUEST),
    TUTOR_BUSY_ANSWERING(9502, "Gia sư AI đang trả lời câu trước, vui lòng chờ", HttpStatus.CONFLICT),
    TUTOR_OVERLOADED(9503, "Gia sư AI đang bận, vui lòng thử lại sau ít giây", HttpStatus.SERVICE_UNAVAILABLE),
    TUTOR_AI_UNAVAILABLE(9504, "Gia sư AI tạm thời không trả lời được, vui lòng thử lại", HttpStatus.BAD_GATEWAY),
    TUTOR_DOCUMENT_NOT_FOUND(9505, "Tài liệu không tồn tại", HttpStatus.NOT_FOUND),
    TUTOR_DOCUMENT_NOT_READY(9506, "Đang xử lý tài liệu, vui lòng thử lại sau ít phút", HttpStatus.CONFLICT),
    TUTOR_DOCUMENT_NO_TEXT(9507, "Không đọc được chữ trong tài liệu này", HttpStatus.UNPROCESSABLE_ENTITY),
    TUTOR_FILE_NOT_SUPPORTED(9508, "Chỉ hỗ trợ file PDF, DOCX, PPTX hoặc TXT", HttpStatus.BAD_REQUEST),
    TUTOR_FILE_TOO_LARGE(9509, "File vượt quá dung lượng cho phép (10 MB)", HttpStatus.BAD_REQUEST),
    TUTOR_ATTACHMENT_LIMIT(9510, "Mỗi hội thoại chỉ đính kèm tối đa 3 file", HttpStatus.CONFLICT),
    TUTOR_MESSAGE_NOT_FOUND(9511, "Tin nhắn không tồn tại", HttpStatus.NOT_FOUND),
    TUTOR_DISABLED(9512, "Gia sư AI đang tạm tắt", HttpStatus.SERVICE_UNAVAILABLE),
    TUTOR_DAILY_LIMIT_REACHED(9513, "Bạn đã hỏi hết số câu hôm nay, vui lòng quay lại ngày mai", HttpStatus.TOO_MANY_REQUESTS),
    TUTOR_RATE_LIMIT(9514, "Bạn đang hỏi quá nhanh, vui lòng chờ ít giây", HttpStatus.TOO_MANY_REQUESTS),
    TUTOR_CONTEXT_NOT_FOUND(9515, "Không tìm thấy kết quả bài làm này", HttpStatus.NOT_FOUND),

    // Vocabulary review sessions (adaptive v2)
    VOCABULARY_REVIEW_NOTHING_DUE(9600, "Không có từ nào đến hạn ôn", HttpStatus.NOT_FOUND),
    VOCABULARY_REVIEW_SESSION_NOT_FOUND(9601, "Phiên ôn từ vựng không tồn tại", HttpStatus.NOT_FOUND),
    VOCABULARY_REVIEW_SESSION_CLOSED(9602, "Phiên ôn từ vựng đã kết thúc hoặc hết hạn", HttpStatus.CONFLICT),
    VOCABULARY_REVIEW_EXERCISE_NOT_CURRENT(9603, "Bài này không phải bài hiện tại của phiên ôn", HttpStatus.CONFLICT),
    VOCABULARY_REVIEW_HINT_UNAVAILABLE(9604, "Bài này không có gợi ý", HttpStatus.BAD_REQUEST),
    VOCABULARY_REVIEW_ANSWER_INVALID(9605, "Câu trả lời không hợp lệ cho dạng bài này", HttpStatus.BAD_REQUEST),
    VOCABULARY_REVIEW_WORD_ALREADY_STUDIED(9606, "Từ này đã có trong lịch ôn, hãy ôn trong phiên ôn từ vựng", HttpStatus.CONFLICT),

    // Demo data
    DEMO_SEEDER_NOT_CONFIGURED(9700, "Chưa cấu hình mật khẩu cho tài khoản demo (DEMO_SEEDER_PASSWORD)", HttpStatus.CONFLICT),
    DEMO_SEEDER_RUNNING(9701, "Đang tạo dữ liệu demo, vui lòng chờ", HttpStatus.CONFLICT),
    DEMO_SEEDER_NO_VOCABULARY(9702, "Chưa có từ vựng đã xuất bản để tạo lịch sử học", HttpStatus.CONFLICT),

    // System
    SYSTEM_ERROR(9999, "Lỗi hệ thống máy chủ", HttpStatus.INTERNAL_SERVER_ERROR);

    private final int code;
    private final String message;
    private final HttpStatus httpStatus;

    ErrorCode(int code, String message, HttpStatus httpStatus) {
        this.code = code;
        this.message = message;
        this.httpStatus = httpStatus;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    public AppException toException() {
        return new AppException(this);
    }

    /** Same, with details for the client (returned as {@code data} in the error body). */
    public AppException toException(Object data) {
        return new AppException(this, data);
    }
}
