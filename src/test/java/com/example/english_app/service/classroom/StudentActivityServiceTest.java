package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.adaptive.TodayPlanResponse;
import com.example.english_app.dto.response.classroom.StudentActivityResponse;
import com.example.english_app.entity.adaptive.LearnerMilestone;
import com.example.english_app.entity.adaptive.LearningEvent;
import com.example.english_app.entity.adaptive.StudentDailyActivity;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.AssignmentSubmission;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.enums.MilestoneType;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.ipa.IpaExampleWord;
import com.example.english_app.entity.speaking.SpeakingScenario;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.LearnerMilestoneRepository;
import com.example.english_app.repository.adaptive.LearningEventRepository;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.ipa.IpaExampleWordRepository;
import com.example.english_app.repository.speaking.SpeakingScenarioRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.service.adaptive.recommendation.TodayPlanService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class StudentActivityServiceTest {

    private static final LocalDate DAY = LocalDate.of(2026, 10, 17);
    private final ObjectMapper objectMapper = new ObjectMapper();

    private final CourseAccessService courseAccessService = mock(CourseAccessService.class);
    private final LearningEventRepository eventRepository = mock(LearningEventRepository.class);
    private final AssignmentSubmissionRepository submissionRepository = mock(AssignmentSubmissionRepository.class);
    private final VocabularyRepository vocabularyRepository = mock(VocabularyRepository.class);
    private final IpaExampleWordRepository exampleWordRepository = mock(IpaExampleWordRepository.class);
    private final SpeakingScenarioRepository scenarioRepository = mock(SpeakingScenarioRepository.class);
    private final TodayPlanService todayPlanService = mock(TodayPlanService.class);
    private final LearnerMilestoneRepository milestoneRepository = mock(LearnerMilestoneRepository.class);
    private final StudentDailyActivityRepository dailyActivityRepository = mock(StudentDailyActivityRepository.class);
    private final StudentActivityService service = new StudentActivityService(courseAccessService, eventRepository,
            submissionRepository, vocabularyRepository, exampleWordRepository, scenarioRepository,
            todayPlanService, milestoneRepository, dailyActivityRepository, objectMapper);

    @Test
    void listsTheDaysActivitiesNewestFirstWithWhatTheyWereAbout() {
        when(eventRepository.findByStudentIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThan(
                7L, DAY.atStartOfDay(), DAY.plusDays(1).atStartOfDay())).thenReturn(List.of(
                event(LearningEventType.VOCAB_ROUND_COMPLETED, LearnerSkill.VOCABULARY, 4L, 9, 75, 40,
                        "{\"vocabularyId\": 11, \"topicId\": 4}"),
                event(LearningEventType.VOCAB_REVIEWED, LearnerSkill.VOCABULARY, 12L, 8, 50, null, "{}"),
                event(LearningEventType.PRONUNCIATION_PRACTICED, LearnerSkill.PRONUNCIATION, 30L, 10, 88, null, "{}"),
                event(LearningEventType.SPEAKING_SESSION_EVALUATED, LearnerSkill.SPEAKING, 5L, 14, 70, 300, "{}"),
                event(LearningEventType.FINAL_TEST_COMPLETED, null, 500L, 15, null, null, "{\"overallCefr\": \"B1\"}"),
                event(LearningEventType.ROADMAP_GENERATED, null, null, 7, null, null, "{}"),
                event(LearningEventType.ROADMAP_WEEK_COMPLETED, null, null, 15, null, null, "{\"weekNumber\": 1}"),
                event(LearningEventType.ASSIGNMENT_GRADED, null, 3L, 16, 90, null, "{}")));
        when(dailyActivityRepository.findByStudentIdAndActivityDate(7L, DAY)).thenReturn(Optional.of(
                StudentDailyActivity.builder().measuredSeconds(340).estimatedSeconds(30).activityCount(4).build()));
        when(submissionRepository.findByStudentIdAndSubmittedAtGreaterThanEqualAndSubmittedAtLessThan(
                7L, DAY.atStartOfDay(), DAY.plusDays(1).atStartOfDay())).thenReturn(List.of(
                AssignmentSubmission.builder().submittedAt(DAY.atTime(16, 0)).assignment(Assignment.builder().id(3L)
                        .course(courseOf(1L)).title("Unit 3").moduleType(ModuleType.VOCABULARY).build()).build(),
                AssignmentSubmission.builder().submittedAt(DAY.atTime(17, 0)).assignment(Assignment.builder().id(4L)
                        .course(courseOf(9L)).title("Other class").moduleType(ModuleType.VOCABULARY).build()).build()));
        when(vocabularyRepository.findAllById(any())).thenReturn(List.of(
                Vocabulary.builder().id(11L).word("luggage").build(), Vocabulary.builder().id(12L).word("ticket").build()));
        when(exampleWordRepository.findAllById(any())).thenReturn(List.of(word(30L, "cat")));
        when(scenarioRepository.findAllById(any())).thenReturn(List.of(scenario(5, "Đặt phòng khách sạn")));

        StudentActivityResponse day = service.activities(1L, 7L, DAY);

        assertThat(day.getItems()).extracting(StudentActivityResponse.Item::getType).containsExactly(
                StudentActivityService.ASSIGNMENT_SUBMITTED, "FINAL_TEST_COMPLETED", "SPEAKING_SESSION_EVALUATED",
                "PRONUNCIATION_PRACTICED", "VOCAB_ROUND_COMPLETED", "VOCAB_REVIEWED");
        assertThat(day.getItems()).extracting(StudentActivityResponse.Item::getTitle).containsExactly(
                "Unit 3", "B1", "Đặt phòng khách sạn", "cat", "luggage", "ticket");
        assertEquals(370, day.getTotalSeconds());
        assertEquals(DAY, day.getDate());
    }

    @Test
    void listsTheDaysMilestonesSeparatelyFromActivities() {
        LocalDateTime from = DAY.atStartOfDay();
        LocalDateTime to = DAY.plusDays(1).atStartOfDay();
        when(eventRepository.findByStudentIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThan(7L, from, to))
                .thenReturn(List.of());
        when(submissionRepository.findByStudentIdAndSubmittedAtGreaterThanEqualAndSubmittedAtLessThan(7L, from, to))
                .thenReturn(List.of());
        when(milestoneRepository
                .findByStudentIdAndAchievedAtGreaterThanEqualAndAchievedAtLessThanOrderByAchievedAtDescIdDesc(7L, from, to))
                .thenReturn(List.of(
                        LearnerMilestone.builder().studentId(7L).milestoneType(MilestoneType.SKILL_MASTERY)
                                .milestoneKey("READING:60").achievedAt(DAY.atTime(19, 8))
                                .payload("{\"skill\": \"READING\", \"threshold\": 60}").build(),
                        LearnerMilestone.builder().studentId(7L).milestoneType(MilestoneType.STREAK)
                                .milestoneKey("7").achievedAt(DAY.atTime(8, 0))
                                .payload("{\"streak\": 7}").build()));

        StudentActivityResponse day = service.activities(1L, 7L, DAY);

        assertThat(day.getItems()).isEmpty();
        assertThat(day.getMilestones()).extracting(milestone -> milestone.type())
                .containsExactly("SKILL_MASTERY", "STREAK");
        assertThat(day.getMilestones().get(0).payload()).containsEntry("skill", "READING").containsEntry("threshold", 60);
    }

    @Test
    void anEmptyDayHasNoItems() {
        when(eventRepository.findByStudentIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThan(any(), any(), any()))
                .thenReturn(List.of());
        when(submissionRepository.findByStudentIdAndSubmittedAtGreaterThanEqualAndSubmittedAtLessThan(any(), any(), any()))
                .thenReturn(List.of());

        StudentActivityResponse day = service.activities(1L, 7L, DAY);

        assertThat(day.getItems()).isEmpty();
        assertEquals(0, day.getTotalSeconds());
        assertThat(day.getPlan()).isNull();
    }

    @Test
    void includesThePlanSuggestedThatDayAsStored() {
        when(eventRepository.findByStudentIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThan(any(), any(), any()))
                .thenReturn(List.of());
        when(submissionRepository.findByStudentIdAndSubmittedAtGreaterThanEqualAndSubmittedAtLessThan(any(), any(), any()))
                .thenReturn(List.of());
        TodayPlanResponse plan = TodayPlanResponse.builder().date(DAY).activities(List.of()).build();
        when(todayPlanService.storedPlan(7L, DAY)).thenReturn(Optional.of(plan));

        assertThat(service.activities(1L, 7L, DAY).getPlan()).isSameAs(plan);
    }

    private static com.example.english_app.entity.classroom.Course courseOf(Long teacherId) {
        return com.example.english_app.entity.classroom.Course.builder()
                .teacher(com.example.english_app.entity.user.User.builder().id(teacherId).build()).build();
    }

    @Test
    void teacherWithoutTheStudentIsDenied() {
        doThrow(ErrorCode.COURSE_ACCESS_DENIED.toException()).when(courseAccessService).requireStudentViewer(2L, 7L);

        AppException error = assertThrows(AppException.class, () -> service.activities(2L, 7L, DAY));

        assertEquals(ErrorCode.COURSE_ACCESS_DENIED, error.getErrorCode());
        verifyNoInteractions(eventRepository);
    }

    private LearningEvent event(LearningEventType type, LearnerSkill skill, Long entityId, int hour, Integer score,
                                Integer durationSeconds, String payload) {
        try {
            return LearningEvent.builder().eventType(type).skill(skill).entityId(entityId)
                    .occurredAt(LocalDateTime.of(DAY, java.time.LocalTime.of(hour, 0)))
                    .score(score == null ? null : score.shortValue()).durationSeconds(durationSeconds)
                    .payload(objectMapper.readTree(payload)).build();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static IpaExampleWord word(Long id, String text) {
        IpaExampleWord word = new IpaExampleWord();
        word.setId(id);
        word.setWord(text);
        return word;
    }

    private static SpeakingScenario scenario(Integer id, String title) {
        SpeakingScenario scenario = new SpeakingScenario();
        scenario.setId(id);
        scenario.setTitleVi(title);
        return scenario;
    }
}
