package com.example.english_app.controller.classroom;

import java.util.List;
import com.example.english_app.service.assessment.FinalReportService;
import com.example.english_app.dto.response.FinalAssessmentResponse;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.SessionEvaluationResponse;
import com.example.english_app.dto.response.classroom.LearningLogEntryResponse;
import com.example.english_app.dto.response.classroom.StudentHistoryResponses.RoadmapHistoryItem;
import com.example.english_app.dto.response.classroom.StudentHistoryResponses.TestDetail;
import com.example.english_app.dto.response.classroom.StudentHistoryResponses.TestHistoryItem;
import com.example.english_app.dto.response.roadmap.RoadmapProgressResponse;
import com.example.english_app.dto.response.classroom.StudentActivityResponse;
import com.example.english_app.dto.response.classroom.StudentPronunciationResponse;
import com.example.english_app.dto.response.classroom.StudentSpeakingSessionResponse;
import com.example.english_app.dto.response.classroom.StudentVocabularyResponse;
import com.example.english_app.dto.response.practice.SkillExerciseAttemptSummaryResponse;
import com.example.english_app.dto.response.practice.SkillExerciseResultResponse;
import com.example.english_app.dto.response.practice.StudentSkillPracticeResponse;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.dto.response.classroom.TeacherStudentProgressResponse;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.classroom.StudentActivityService;
import com.example.english_app.service.classroom.StudentHistoryService;
import com.example.english_app.service.classroom.StudentLearningService;
import com.example.english_app.service.classroom.TeacherLearningLogService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.PageRequest;
import com.example.english_app.service.classroom.TeacherStudentProgressService;
import com.example.english_app.service.practice.SkillPracticeTeacherService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/teacher/students")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
@Tag(name = "Teacher Students", description = "Số liệu học tập chung của học viên trong khóa học của giáo viên")
public class TeacherStudentController {

    private final TeacherStudentProgressService progressService;
    private final StudentActivityService activityService;
    private final StudentLearningService learningService;
    private final SkillPracticeTeacherService skillPracticeService;
    private final FinalReportService finalReportService;
    private final TeacherLearningLogService learningLogService;
    private final StudentHistoryService historyService;
    private final UserRepository userRepository;

    @Operation(summary = "Tiến bộ, streak, CEFR, lộ trình của học viên",
            description = "Chỉ giáo viên có học viên đang ACTIVE trong một khóa học của mình, hoặc Admin. "
                    + "Không trả bài tập và điểm; những dữ liệu đó xem theo từng khóa học. range: 7d, 30d (mặc định), 90d.")
    @GetMapping("/{studentId}/progress")
    public ResponseEntity<ApiResponse<TeacherStudentProgressResponse>> progress(
            @PathVariable Long studentId,
            @RequestParam(required = false) String range,
            Authentication authentication) {
        Long actorId = userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException())
                .getId();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(progressService.getProgress(actorId, studentId, range)));
    }

    @Operation(summary = "Nhật ký học tập của học viên trong các khóa học của giáo viên",
            description = "Ôn flashcard, mini-game, phát âm, luyện nói AI, bài luyện kỹ năng, bài kiểm tra đầu vào và cuối khóa; "
                    + "bài tập đã nộp và đã chấm, mốc đạt được; mới nhất trước. Lọc tùy chọn: courseId, studentId, "
                    + "type (tên LearningEventType, ASSIGNMENT_SUBMITTED hoặc MILESTONE), from/to (yyyy-MM-dd, "
                    + "mặc định 7 ngày gần nhất, tối đa 1 năm). Khóa học hoặc học viên ngoài phạm vi trả trang rỗng. Admin xem mọi khóa học.")
    @GetMapping("/learning-log")
    public ResponseEntity<ApiResponse<PageResponse<LearningLogEntryResponse>>> learningLog(
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) Long studentId,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            Authentication authentication) {
        Long actorId = userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException())
                .getId();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(learningLogService.log(actorId, courseId, studentId, type, from, to, page, size)));
    }

    @Operation(summary = "Hoạt động học của học viên trong một ngày",
            description = "Flashcard, mini-game, phát âm, luyện nói, bài luyện, nộp bài; mới nhất trước, kèm các mốc đạt được. "
                    + "date dạng yyyy-MM-dd, bỏ trống = hôm nay. Quyền như API tiến bộ.")
    @GetMapping("/{studentId}/activities")
    public ResponseEntity<ApiResponse<StudentActivityResponse>> activities(
            @PathVariable Long studentId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            Authentication authentication) {
        Long actorId = userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException())
                .getId();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(activityService.activities(actorId, studentId, date)));
    }

    @Operation(summary = "Từ vựng của học viên",
            description = "Số từ theo trạng thái SM-2, số từ đến hạn ôn, các topic đã chơi mini-game, từ hay sai nhất.")
    @GetMapping("/{studentId}/vocabulary")
    public ResponseEntity<ApiResponse<StudentVocabularyResponse>> vocabulary(@PathVariable Long studentId,
                                                                            Authentication authentication) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(learningService.vocabulary(actorId(authentication), studentId)));
    }

    @Operation(summary = "Danh sách từ của học viên", description = "Lọc theo status (NEW, LEARNING, REVIEWING, MASTERED) "
            + "và topicId; mới luyện gần nhất trước. page bắt đầu từ 0.")
    @GetMapping("/{studentId}/vocabulary/words")
    public ResponseEntity<ApiResponse<PageResponse<StudentVocabularyResponse.Word>>> words(
            @PathVariable Long studentId,
            @RequestParam(required = false) LearningStatus status,
            @RequestParam(required = false) Short topicId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            Authentication authentication) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(learningService.words(actorId(authentication), studentId, status, topicId,
                        PageRequest.of(page, size))));
    }

    @Operation(summary = "Phát âm của học viên",
            description = "Số lần luyện IPA, điểm trung bình, các âm đã luyện (yếu nhất trước).")
    @GetMapping("/{studentId}/pronunciation")
    public ResponseEntity<ApiResponse<StudentPronunciationResponse>> pronunciation(@PathVariable Long studentId,
                                                                                 Authentication authentication) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(learningService.pronunciation(actorId(authentication), studentId)));
    }

    @Operation(summary = "Lịch sử luyện phát âm", description = "Mới nhất trước, lọc theo phonemeId. page bắt đầu từ 0.")
    @GetMapping("/{studentId}/pronunciation/practices")
    public ResponseEntity<ApiResponse<PageResponse<StudentPronunciationResponse.Practice>>> pronunciationPractices(
            @PathVariable Long studentId,
            @RequestParam(required = false) Short phonemeId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            Authentication authentication) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(learningService.pronunciationPractices(actorId(authentication), studentId,
                        phonemeId, PageRequest.of(page, size))));
    }

    @Operation(summary = "Các phiên luyện nói của học viên", description = "Mới nhất trước, kèm điểm và nhận xét ngắn của AI.")
    @GetMapping("/{studentId}/speaking-sessions")
    public ResponseEntity<ApiResponse<PageResponse<StudentSpeakingSessionResponse>>> speakingSessions(
            @PathVariable Long studentId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int size,
            Authentication authentication) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(learningService.speakingSessions(actorId(authentication), studentId,
                        PageRequest.of(page, size))));
    }

    @Operation(summary = "Báo cáo một phiên luyện nói", description = "Điểm, đánh giá đầy đủ của AI và lời thoại.")
    @GetMapping("/{studentId}/speaking-sessions/{sessionId}")
    public ResponseEntity<ApiResponse<SessionEvaluationResponse>> speakingSession(@PathVariable Long studentId,
                                                                                 @PathVariable Long sessionId,
                                                                                 Authentication authentication) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(learningService.speakingSession(actorId(authentication), studentId, sessionId)));
    }

    @Operation(summary = "Báo cáo cuối khóa của học viên", description = "Mới nhất trước. Quyền như API tiến bộ.")
    @GetMapping("/{studentId}/final-assessments")
    public ResponseEntity<ApiResponse<List<FinalAssessmentResponse>>> finalAssessments(@PathVariable Long studentId,
                                                                                      Authentication authentication) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(finalReportService.reportsForViewer(actorId(authentication), studentId)));
    }

    @Operation(summary = "Đọc · Nghe · Ngữ pháp của học viên",
            description = "Theo từng kỹ năng: số lượt đã nộp, số bài khác nhau, điểm trung bình, lần nộp gần nhất.")
    @GetMapping("/{studentId}/skill-exercises")
    public ResponseEntity<ApiResponse<StudentSkillPracticeResponse>> skillExercises(@PathVariable Long studentId,
                                                                                  Authentication authentication) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(skillPracticeService.overview(actorId(authentication), studentId)));
    }

    @Operation(summary = "Lịch sử làm bài luyện kỹ năng", description = "Các lượt đã nộp, mới nhất trước, lọc theo skill.")
    @GetMapping("/{studentId}/skill-exercises/attempts")
    public ResponseEntity<ApiResponse<PageResponse<SkillExerciseAttemptSummaryResponse>>> skillExerciseAttempts(
            @PathVariable Long studentId,
            @RequestParam(required = false) PracticeSkill skill,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            Authentication authentication) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(skillPracticeService.attempts(actorId(authentication), studentId, skill,
                        page, size)));
    }

    @Operation(summary = "Kết quả một lượt làm bài luyện kỹ năng", description = "Đúng/sai, đáp án và giải thích từng câu.")
    @GetMapping("/{studentId}/skill-exercises/attempts/{attemptId}")
    public ResponseEntity<ApiResponse<SkillExerciseResultResponse>> skillExerciseAttempt(@PathVariable Long studentId,
                                                                                       @PathVariable Long attemptId,
                                                                                       Authentication authentication) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(skillPracticeService.attempt(actorId(authentication), studentId, attemptId)));
    }

    private Long actorId(Authentication authentication) {
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException())
                .getId();
    }

    @Operation(summary = "Các lộ trình của học viên",
            description = "Mới nhất trước: lộ trình hiện tại và các lộ trình đã thay sau bài cuối khóa, kèm tiến độ đã lưu "
                    + "và kết quả bài cuối khóa đã đóng lộ trình đó. Quyền như API tiến bộ.")
    @GetMapping("/{studentId}/roadmaps")
    public ResponseEntity<ApiResponse<List<RoadmapHistoryItem>>> roadmaps(
            @PathVariable Long studentId, Authentication authentication) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(historyService.roadmaps(actorId(authentication), studentId)));
    }

    @Operation(summary = "Một lộ trình của học viên",
            description = "Các tuần và module như lộ trình hiện tại, với tiến độ đã lưu của phiên bản đó; không có module nào bị khóa.")
    @GetMapping("/{studentId}/roadmaps/{version}")
    public ResponseEntity<ApiResponse<RoadmapProgressResponse>> roadmap(
            @PathVariable Long studentId, @PathVariable int version, Authentication authentication) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(historyService.roadmap(actorId(authentication), studentId, version)));
    }

    @Operation(summary = "Lịch sử bài kiểm tra đầu vào và cuối khóa",
            description = "Mới nhất trước: bài đã xong, bài bỏ dở (IN_PROGRESS) và bài bỏ qua (SKIPPED, không có sessionId).")
    @GetMapping("/{studentId}/tests")
    public ResponseEntity<ApiResponse<List<TestHistoryItem>>> tests(
            @PathVariable Long studentId, Authentication authentication) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(historyService.tests(actorId(authentication), studentId)));
    }

    @Operation(summary = "Chi tiết một bài kiểm tra",
            description = "Kết quả từng kỹ năng và từng câu theo thứ tự làm: nội dung câu hỏi như học viên đã thấy, "
                    + "đáp án đã chọn, đáp án đúng, đúng/sai, thời gian, điểm phát âm.")
    @GetMapping("/{studentId}/tests/{sessionId}")
    public ResponseEntity<ApiResponse<TestDetail>> test(
            @PathVariable Long studentId, @PathVariable Long sessionId, Authentication authentication) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(historyService.test(actorId(authentication), studentId, sessionId)));
    }

}
