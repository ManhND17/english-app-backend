package com.example.english_app.service.assessment;

import com.example.english_app.entity.assessment.CourseAssessment;
import com.example.english_app.entity.enums.CourseAssessmentStatus;
import com.example.english_app.entity.enums.FeedbackSource;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.repository.assessment.CourseAssessmentRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.integration.AiTextService;
import com.example.english_app.service.notification.NotificationOutboxService;
import com.example.english_app.service.onboarding.GoalSurveyParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

/**
 * Writes the feedback of a PENDING report and makes it READY (final_assessment_design.md §4.3): the AI words the
 * numbers; an invalid answer is asked again once, and if it still fails (or the AI is down) the template is used, so
 * every report gets content. Runs in the background right after the report is saved (FinalFeedbackListener), or when
 * a stuck report is opened. Safe to run twice: a READY report is left alone. Becoming READY notifies the student
 * (route FINAL_REPORT).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FinalFeedbackService {

    /** Published by FinalAssessmentServiceImpl when a PENDING report is saved. */
    public record ReportCreated(Long assessmentId) {
    }

    private record Feedback(ObjectNode content, FeedbackSource source, int aiCalls) {
    }

    private final CourseAssessmentRepository assessmentRepository;
    private final OnboardingRepository onboardingRepository;
    private final UserRepository userRepository;
    private final GoalSurveyParser goalSurveyParser;
    private final AiTextService aiTextService;
    private final PlatformTransactionManager transactionManager;
    private final NotificationOutboxService notificationOutboxService;
    private final ObjectMapper objectMapper;

    /** AI answers tried before falling back to the template. */
    @Value("${final-test.feedback.max-attempts:2}")
    private int maxAttempts = 2;

    /**
     * Writes the feedback once; a READY report is returned unchanged. The AI is called outside any transaction (it can
     * take many seconds); the report is then saved in its own transaction, so a read-only caller can use this too.
     */
    public CourseAssessment generate(Long assessmentId) {
        CourseAssessment report = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new IllegalArgumentException("No final report " + assessmentId));
        if (report.getStatus() == CourseAssessmentStatus.READY) {
            return report;
        }
        Feedback feedback = write(report);

        TransactionTemplate save = new TransactionTemplate(transactionManager);
        save.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return save.execute(status -> {
            CourseAssessment locked = assessmentRepository.findByIdForUpdate(assessmentId).orElseThrow();
            if (locked.getStatus() == CourseAssessmentStatus.READY) {
                return locked;
            }
            locked.setFeedbackAttempts((short) (locked.getFeedbackAttempts() + feedback.aiCalls()));
            locked.setFeedback(feedback.content().toString());
            locked.setFeedbackSource(feedback.source());
            locked.setStatus(CourseAssessmentStatus.READY);
            CourseAssessment saved = assessmentRepository.save(locked);
            notificationOutboxService.enqueue(saved.getStudentId(), NotificationType.SYSTEM,
                    "Báo cáo cuối khóa của bạn đã sẵn sàng",
                    "Xem bạn đã tiến bộ thế nào, điểm mạnh, điểm cần cải thiện và gợi ý lộ trình tiếp theo.",
                    "final-report:" + saved.getId(),
                    NotificationOutboxService.target("FINAL_REPORT", "assessmentId", saved.getId()));
            return saved;
        });
    }

    private Feedback write(CourseAssessment report) {
        JsonNode skills = read(report.getSkills());
        String before = report.getCefrBefore() == null ? null : report.getCefrBefore().name();
        String after = report.getCefrAfter().name();

        ObjectNode data = promptData(report, skills, before, after);
        String prompt = FinalFeedbackPromptBuilder.prompt(data);
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                JsonNode answer = aiTextService.generateFinalFeedback(prompt);
                List<String> problems = FinalFeedbackValidator.validate(answer, data);
                if (problems.isEmpty()) {
                    return new Feedback((ObjectNode) answer, FeedbackSource.AI, attempt);
                }
                log.warn("Final report {}: AI feedback rejected on attempt {}: {}", report.getId(), attempt, problems);
            } catch (RuntimeException e) {
                // The AI is down or over its limit: asking again now would not help.
                log.warn("Final report {}: AI feedback failed, using the template: {}", report.getId(), e.getMessage());
                return template(skills, before, after, attempt);
            }
        }
        log.warn("Final report {}: using the template after {} invalid AI answers", report.getId(), maxAttempts);
        return template(skills, before, after, maxAttempts);
    }

    private Feedback template(JsonNode skills, String before, String after, int aiCalls) {
        return new Feedback(FinalFeedbackTemplate.write(objectMapper, skills.path("items"), skills.path("overview"),
                skills.path("strengths"), skills.path("weaknesses"), before, after), FeedbackSource.TEMPLATE, aiCalls);
    }

    /** Given name (last word of the full name, as Vietnamese names go), goal and chosen focus skills; nothing else personal. */
    private ObjectNode promptData(CourseAssessment report, JsonNode skills, String before, String after) {
        String fullName = userRepository.findById(report.getStudentId()).map(user -> user.getFullName()).orElse(null);
        String givenName = fullName == null || fullName.isBlank() ? "bạn" : fullName.trim().replaceAll(".*\\s", "");
        StudentOnboarding onboarding = onboardingRepository.findByStudentId(report.getStudentId()).orElse(null);
        GoalSurveyParser.ParsedGoalSurvey survey = onboarding == null || onboarding.getGoalSurveyJson() == null
                ? null : goalSurveyParser.parse(onboarding.getGoalSurveyJson());
        return FinalFeedbackPromptBuilder.data(objectMapper, givenName,
                survey == null || survey.learningGoal() == null ? null : survey.learningGoal().name(),
                survey == null ? List.of() : survey.focusSkills().stream().map(Enum::name).toList(),
                skills, before, after);
    }

    private JsonNode read(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Invalid JSON in course_assessments", e);
        }
    }
}
