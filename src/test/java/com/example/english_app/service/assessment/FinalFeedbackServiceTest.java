package com.example.english_app.service.assessment;

import com.example.english_app.entity.assessment.CourseAssessment;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseAssessmentStatus;
import com.example.english_app.entity.enums.FeedbackSource;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.assessment.CourseAssessmentRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.integration.AiTextService;
import com.example.english_app.service.notification.NotificationOutboxService;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.service.onboarding.GoalSurveyParser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FinalFeedbackServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock private CourseAssessmentRepository assessmentRepository;
    @Mock private OnboardingRepository onboardingRepository;
    @Mock private UserRepository userRepository;
    @Mock private GoalSurveyParser goalSurveyParser;
    @Mock private AiTextService aiTextService;
    @Mock private PlatformTransactionManager transactionManager;
    @Mock private NotificationOutboxService notificationOutboxService;

    private FinalFeedbackService service;
    private CourseAssessment report;

    @BeforeEach
    void setUp() {
        service = new FinalFeedbackService(assessmentRepository, onboardingRepository, userRepository,
                goalSurveyParser, aiTextService, transactionManager, notificationOutboxService, objectMapper);
        report = pending();
        when(transactionManager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        when(assessmentRepository.findById(5L)).thenReturn(Optional.of(report));
        when(assessmentRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(report));
        when(assessmentRepository.save(any())).thenAnswer(saved -> saved.getArgument(0));
        when(userRepository.findById(7L)).thenReturn(Optional.of(User.builder().id(7L).fullName("Nguyễn Thị Lan").build()));
        when(onboardingRepository.findByStudentId(7L)).thenReturn(Optional.empty());
    }

    @Test
    void validAiFeedbackIsStored() throws Exception {
        when(aiTextService.generateFinalFeedback(anyString())).thenReturn(objectMapper.readTree("""
                {"summary": "Bạn đã học 1.240 phút trong 41 ngày và lên B1.",
                 "strengths": [{"skill": "READING", "text": "Đọc tăng từ A2 lên B2, rất tốt."}],
                 "weaknesses": [{"skill": "LISTENING", "text": "Nghe vẫn ở A2.", "advice": "Làm thêm bài Nghe."}]}"""));

        CourseAssessment result = service.generate(5L);

        assertThat(result.getStatus()).isEqualTo(CourseAssessmentStatus.READY);
        assertThat(result.getFeedbackSource()).isEqualTo(FeedbackSource.AI);
        assertThat(result.getFeedbackAttempts()).isEqualTo((short) 1);
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(aiTextService).generateFinalFeedback(prompt.capture());
        // Only the given name goes to the AI, never the full name.
        assertThat(prompt.getValue()).contains("\"name\" : \"Lan\"").doesNotContain("Nguyễn");
        verify(notificationOutboxService).enqueue(eq(7L), eq(NotificationType.SYSTEM), anyString(), anyString(),
                eq("final-report:5"), any());
    }

    @Test
    void anInventedNumberIsAskedAgainThenTheTemplateIsUsed() throws Exception {
        when(aiTextService.generateFinalFeedback(anyString())).thenReturn(objectMapper.readTree("""
                {"summary": "Bạn đã học 3000 phút.",
                 "strengths": [{"skill": "READING", "text": "Đọc tốt."}],
                 "weaknesses": [{"skill": "LISTENING", "text": "Nghe yếu.", "advice": "Luyện nghe."}]}"""));

        CourseAssessment result = service.generate(5L);

        verify(aiTextService, times(2)).generateFinalFeedback(anyString());
        assertThat(result.getFeedbackSource()).isEqualTo(FeedbackSource.TEMPLATE);
        assertThat(result.getFeedbackAttempts()).isEqualTo((short) 2);
    }

    @Test
    void aSkillOutsideTheChosenOnesIsRejected() throws Exception {
        when(aiTextService.generateFinalFeedback(anyString())).thenReturn(objectMapper.readTree("""
                {"summary": "Bạn đã tiến bộ.",
                 "strengths": [{"skill": "GRAMMAR", "text": "Ngữ pháp tốt."}],
                 "weaknesses": [{"skill": "LISTENING", "text": "Nghe yếu.", "advice": "Luyện nghe."}]}"""));

        assertThat(service.generate(5L).getFeedbackSource()).isEqualTo(FeedbackSource.TEMPLATE);
    }

    @Test
    void anAiErrorFallsBackAtOnce() {
        when(aiTextService.generateFinalFeedback(anyString())).thenThrow(ErrorCode.SYSTEM_ERROR.toException());

        CourseAssessment result = service.generate(5L);

        verify(aiTextService, times(1)).generateFinalFeedback(anyString());
        assertThat(result.getFeedbackSource()).isEqualTo(FeedbackSource.TEMPLATE);
        assertThat(result.getStatus()).isEqualTo(CourseAssessmentStatus.READY);
    }

    @Test
    void templateFeedbackQuotesTheNumbers() throws Exception {
        when(aiTextService.generateFinalFeedback(anyString())).thenThrow(ErrorCode.SYSTEM_ERROR.toException());

        JsonNode feedback = objectMapper.readTree(service.generate(5L).getFeedback());

        assertThat(feedback.path("summary").asText()).contains("từ A2 lên B1").contains("1240 phút trong 41 ngày");
        assertThat(feedback.path("strengths").get(0).path("text").asText()).isEqualTo("Kỹ năng Đọc tăng từ A2 lên B2.");
        assertThat(feedback.path("weaknesses").get(0).path("text").asText())
                .isEqualTo("Kỹ năng Nghe vẫn ở mức A2 như lúc bắt đầu. (ít dữ liệu luyện tập)");
        assertThat(feedback.path("weaknesses").get(0).path("advice").asText()).contains("bài Nghe");
    }

    @Test
    void aReadyReportIsLeftAlone() {
        report.setStatus(CourseAssessmentStatus.READY);

        service.generate(5L);

        verify(aiTextService, never()).generateFinalFeedback(anyString());
        verify(assessmentRepository, never()).save(any());
        verifyNoInteractions(notificationOutboxService);
    }

    private static CourseAssessment pending() {
        return CourseAssessment.builder()
                .id(5L)
                .studentId(7L)
                .roadmapVersion(2)
                .status(CourseAssessmentStatus.PENDING)
                .cefrBefore(CefrLevel.A2)
                .cefrAfter(CefrLevel.B1)
                .skills("""
                        {"items":[{"skill":"READING","cefrBefore":"A2","cefrAfter":"B2","lowEvidence":false},
                                  {"skill":"LISTENING","cefrBefore":"A2","cefrAfter":"A2","lowEvidence":true}],
                         "overview":{"weeks":8,"studyMinutes":1240,"activeDays":41,"activities":156},
                         "strengths":["READING"],"weaknesses":["LISTENING"]}""")
                .recommendation("{}")
                .completedAt(LocalDateTime.now())
                .build();
    }
}
