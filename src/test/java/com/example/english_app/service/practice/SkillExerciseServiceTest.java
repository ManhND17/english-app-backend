package com.example.english_app.service.practice;

import com.example.english_app.config.SkillPracticeProperties;
import com.example.english_app.dto.request.practice.SkillExerciseSubmitRequest;
import com.example.english_app.dto.response.practice.SkillExerciseAttemptResponse;
import com.example.english_app.dto.response.practice.SkillExerciseResultResponse;
import com.example.english_app.entity.enums.ContentScope;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ExerciseAttemptStatus;
import com.example.english_app.entity.enums.ExerciseItemType;
import com.example.english_app.entity.enums.ExerciseOrigin;
import com.example.english_app.entity.enums.ExerciseStatus;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.entity.practice.SkillExerciseAttempt;
import com.example.english_app.entity.practice.SkillExerciseAttemptAnswer;
import com.example.english_app.entity.practice.SkillExerciseAttemptAnswerId;
import com.example.english_app.entity.practice.SkillExerciseItem;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.LearnerProfileRepository;
import com.example.english_app.repository.adaptive.LearnerSkillStateRepository;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.practice.SkillExerciseAttemptAnswerRepository;
import com.example.english_app.repository.practice.SkillExerciseAttemptRepository;
import com.example.english_app.repository.practice.SkillExerciseItemRepository;
import com.example.english_app.repository.practice.SkillExerciseRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.adaptive.event.LearningActivityEvents;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.repository.gamification.StudentStatRepository;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SkillExerciseServiceTest {

    private static final long STUDENT = 7L;
    private static final long EXERCISE = 12L;
    private static final long ATTEMPT = 501L;
    private static final ObjectMapper JSON = new ObjectMapper();

    @Mock private SkillExerciseRepository exerciseRepository;
    @Mock private SkillExerciseItemRepository itemRepository;
    @Mock private SkillExerciseAttemptRepository attemptRepository;
    @Mock private SkillExerciseAttemptAnswerRepository answerRepository;
    @Mock private UserRepository userRepository;
    @Mock private LearnerSkillStateRepository skillStateRepository;
    @Mock private LearnerProfileRepository profileRepository;
    @Mock private StudentStatRepository studentStatRepository;
    @Mock private LearningActivityEvents learningActivityEvents;
    @Mock private AssignmentRepository assignmentRepository;
    @Mock private com.example.english_app.service.classroom.CourseContentAccess courseContentAccess;

    private SkillExerciseService service;
    private SkillExercise exercise;
    private List<SkillExerciseItem> items;

    @BeforeEach
    void setUp() {
        service = new SkillExerciseService(exerciseRepository, itemRepository, attemptRepository, answerRepository,
                userRepository, skillStateRepository, profileRepository, studentStatRepository, new SkillPracticeProperties(),
                learningActivityEvents, assignmentRepository, courseContentAccess);
        exercise = exercise(PracticeSkill.READING);
        items = List.of(
                item(101L, 1, ExerciseItemType.MULTIPLE_CHOICE, "B"),
                item(102L, 2, ExerciseItemType.TRUE_FALSE_NG, "NOT_GIVEN"),
                item(103L, 3, ExerciseItemType.FILL_BLANK, "waterfall"));
        when(exerciseRepository.findById(EXERCISE)).thenReturn(Optional.of(exercise));
        when(itemRepository.findAllByExerciseIdOrderByPositionAsc(EXERCISE)).thenReturn(items);
        when(userRepository.findByIdForUpdate(STUDENT)).thenReturn(Optional.of(User.builder().id(STUDENT).build()));
        when(attemptRepository.save(any())).thenAnswer(invocation -> {
            SkillExerciseAttempt attempt = invocation.getArgument(0);
            if (attempt.getId() == null) attempt.setId(ATTEMPT);
            return attempt;
        });
    }

    @Test
    void startNeverSendsAnswersExplanationsOrTranscript() throws Exception {
        exercise = exercise(PracticeSkill.LISTENING);
        exercise.setTranscript("A: Where are you going?\nB: To the market.");
        when(exerciseRepository.findById(EXERCISE)).thenReturn(Optional.of(exercise));
        when(attemptRepository.findByExerciseIdAndStudentIdAndStatus(EXERCISE, STUDENT,
                ExerciseAttemptStatus.IN_PROGRESS)).thenReturn(Optional.empty());

        SkillExerciseAttemptResponse response = service.start(STUDENT, EXERCISE);

        String json = JSON.findAndRegisterModules().writeValueAsString(response);
        assertThat(json).doesNotContain("expectedAnswer", "acceptedAnswers", "explanation", "transcript",
                "waterfall", "NOT_GIVEN", "market");
        assertThat(response.getItems()).hasSize(3);
        assertThat(response.getMaxListens()).isEqualTo(2);
    }

    @Test
    void startReturnsTheOpenAttempt() {
        SkillExerciseAttempt open = attempt(ExerciseAttemptStatus.IN_PROGRESS);
        when(attemptRepository.findByExerciseIdAndStudentIdAndStatus(EXERCISE, STUDENT,
                ExerciseAttemptStatus.IN_PROGRESS)).thenReturn(Optional.of(open));

        SkillExerciseAttemptResponse response = service.start(STUDENT, EXERCISE);

        assertThat(response.getAttemptId()).isEqualTo(ATTEMPT);
        verify(attemptRepository, never()).save(any());
    }

    @Test
    void newAttemptIsNumberedAfterTheSubmittedOnes() {
        when(attemptRepository.findByExerciseIdAndStudentIdAndStatus(EXERCISE, STUDENT,
                ExerciseAttemptStatus.IN_PROGRESS)).thenReturn(Optional.empty());
        when(attemptRepository.countByExerciseIdAndStudentIdAndStatus(EXERCISE, STUDENT,
                ExerciseAttemptStatus.SUBMITTED)).thenReturn(2L);

        assertThat(service.start(STUDENT, EXERCISE).getAttemptNo()).isEqualTo((short) 3);
    }

    @Test
    void unpublishedExerciseCannotBeStarted() {
        exercise.setStatus(ExerciseStatus.DRAFT);

        assertThatThrownBy(() -> service.start(STUDENT, EXERCISE))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.EXERCISE_NOT_AVAILABLE);
    }

    @Test
    void submitGradesEveryItemAndRevealsTheAnswers() {
        SkillExerciseAttempt attempt = attempt(ExerciseAttemptStatus.IN_PROGRESS);
        attempt.setStartedAt(LocalDateTime.now().minusMinutes(5));
        when(attemptRepository.findByIdAndStudentIdForUpdate(ATTEMPT, STUDENT)).thenReturn(Optional.of(attempt));

        SkillExerciseResultResponse result = service.submit(STUDENT, ATTEMPT, request(
                answer(101L, "b"), answer(102L, "FALSE"))); // 103 left out: wrong

        assertThat(result.getScore()).isEqualTo((short) 33);
        assertThat(result.getCorrectCount()).isEqualTo((short) 1);
        assertThat(result.getTotalCount()).isEqualTo((short) 3);
        assertThat(result.getItems()).extracting("correct").containsExactly(true, false, false);
        assertThat(result.getItems().get(2).getExpectedAnswer()).isEqualTo("waterfall");
        assertThat(result.getItems().get(2).getAnswer()).isNull();
        assertThat(attempt.getStatus()).isEqualTo(ExerciseAttemptStatus.SUBMITTED);
        assertThat(attempt.getDurationSeconds()).isBetween(299, 301);
        assertThat(attempt.getListenCount()).isNull(); // reading
        ArgumentCaptor<List<SkillExerciseAttemptAnswer>> saved = ArgumentCaptor.forClass(List.class);
        verify(answerRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).hasSize(3);
        verify(studentStatRepository).recordActivityDay(STUDENT, LocalDate.now(AppTimeZone.ZONE));
        verify(learningActivityEvents).skillExerciseCompleted(attempt, 2);
    }

    @Test
    void durationIsCappedAndRepeatWithinTheWindowIsFlagged() {
        SkillExerciseAttempt attempt = attempt(ExerciseAttemptStatus.IN_PROGRESS);
        attempt.setStartedAt(LocalDateTime.now().minusHours(2));
        when(attemptRepository.findByIdAndStudentIdForUpdate(ATTEMPT, STUDENT)).thenReturn(Optional.of(attempt));
        when(attemptRepository.existsByExerciseIdAndStudentIdAndStatusAndSubmittedAtAfter(eq(EXERCISE), eq(STUDENT),
                eq(ExerciseAttemptStatus.SUBMITTED), any())).thenReturn(true);

        service.submit(STUDENT, ATTEMPT, request());

        assertThat(attempt.getDurationSeconds()).isEqualTo(1800);
        assertThat(attempt.getRepeatWithin24h()).isTrue();
    }

    @Test
    void listeningKeepsTheListenCountAndRevealsTheTranscript() {
        exercise.setSkill(PracticeSkill.LISTENING);
        exercise.setTranscript("A: Hi.");
        SkillExerciseAttempt attempt = attempt(ExerciseAttemptStatus.IN_PROGRESS);
        when(attemptRepository.findByIdAndStudentIdForUpdate(ATTEMPT, STUDENT)).thenReturn(Optional.of(attempt));
        SkillExerciseSubmitRequest request = request(answer(101L, "B"));
        request.setListenCount(3);

        SkillExerciseResultResponse result = service.submit(STUDENT, ATTEMPT, request);

        assertThat(attempt.getListenCount()).isEqualTo((short) 3);
        assertThat(result.getTranscript()).isEqualTo("A: Hi.");
    }

    @Test
    void resubmittingReturnsTheStoredResultWithoutGradingAgain() {
        SkillExerciseAttempt attempt = attempt(ExerciseAttemptStatus.SUBMITTED);
        attempt.setScore((short) 100);
        when(attemptRepository.findByIdAndStudentIdForUpdate(ATTEMPT, STUDENT)).thenReturn(Optional.of(attempt));
        when(answerRepository.findByIdAttemptId(ATTEMPT)).thenReturn(List.of(SkillExerciseAttemptAnswer.builder()
                .id(new SkillExerciseAttemptAnswerId(ATTEMPT, 101L)).answer("B").correct(true).build()));

        SkillExerciseResultResponse result = service.submit(STUDENT, ATTEMPT, request(answer(101L, "C")));

        assertThat(result.getScore()).isEqualTo((short) 100);
        assertThat(result.getItems().get(0).getAnswer()).isEqualTo("B");
        verify(answerRepository, never()).saveAll(anyList());
        verify(attemptRepository, never()).save(any());
        verify(studentStatRepository, never()).recordActivityDay(any(), any());
        verify(learningActivityEvents, never()).skillExerciseCompleted(any(), anyInt());
    }

    @Test
    void attemptOfAnotherStudentIsNotFound() {
        when(attemptRepository.findByIdAndStudentIdForUpdate(ATTEMPT, STUDENT)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.submit(STUDENT, ATTEMPT, request()))
                .extracting("errorCode").isEqualTo(ErrorCode.ATTEMPT_NOT_FOUND);
    }

    @Test
    void archivedExerciseMeansItChangedWhileTheStudentWorked() {
        exercise.setStatus(ExerciseStatus.ARCHIVED);
        when(attemptRepository.findByIdAndStudentIdForUpdate(ATTEMPT, STUDENT))
                .thenReturn(Optional.of(attempt(ExerciseAttemptStatus.IN_PROGRESS)));

        assertThatThrownBy(() -> service.submit(STUDENT, ATTEMPT, request(answer(101L, "B"))))
                .extracting("errorCode").isEqualTo(ErrorCode.EXERCISE_CHANGED);
        verify(answerRepository, never()).saveAll(anyList());
    }

    @Test
    void archivedExerciseStaysOpenToAStudentItIsAssignedTo() {
        exercise.setStatus(ExerciseStatus.ARCHIVED);
        when(assignmentRepository.isSkillExerciseAssigned(STUDENT, EXERCISE)).thenReturn(true);
        when(attemptRepository.findByExerciseIdAndStudentIdAndStatus(EXERCISE, STUDENT,
                ExerciseAttemptStatus.IN_PROGRESS)).thenReturn(Optional.empty());
        SkillExerciseAttempt attempt = attempt(ExerciseAttemptStatus.IN_PROGRESS);
        when(attemptRepository.findByIdAndStudentIdForUpdate(ATTEMPT, STUDENT)).thenReturn(Optional.of(attempt));

        assertThat(service.start(STUDENT, EXERCISE).getExerciseId()).isEqualTo(EXERCISE);
        assertThat(service.submit(STUDENT, ATTEMPT, request(answer(101L, "B"))).getScore()).isEqualTo((short) 33);
    }

    @Test
    void courseExerciseOpensThroughAPublishedWeekActivityWithoutAnAssignment() {
        exercise.setContentScope(ContentScope.COURSE);
        when(assignmentRepository.isSkillExerciseAssigned(STUDENT, EXERCISE)).thenReturn(false);
        when(courseContentAccess.usable(STUDENT, ContentScope.COURSE, ModuleType.READING, EXERCISE)).thenReturn(true);
        when(attemptRepository.findByExerciseIdAndStudentIdAndStatus(EXERCISE, STUDENT,
                ExerciseAttemptStatus.IN_PROGRESS)).thenReturn(Optional.empty());

        assertThat(service.start(STUDENT, EXERCISE).getExerciseId()).isEqualTo(EXERCISE);
    }

    @Test
    void courseExerciseOfAnotherCourseCannotBeStarted() {
        exercise.setContentScope(ContentScope.COURSE);
        when(assignmentRepository.isSkillExerciseAssigned(STUDENT, EXERCISE)).thenReturn(false);
        when(courseContentAccess.usable(STUDENT, ContentScope.COURSE, ModuleType.READING, EXERCISE)).thenReturn(false);

        assertThatThrownBy(() -> service.start(STUDENT, EXERCISE))
                .extracting("errorCode").isEqualTo(ErrorCode.EXERCISE_NOT_AVAILABLE);
    }

    @Test
    void archivedExerciseNotAssignedCannotBeStarted() {
        exercise.setStatus(ExerciseStatus.ARCHIVED);

        assertThatThrownBy(() -> service.start(STUDENT, EXERCISE))
                .extracting("errorCode").isEqualTo(ErrorCode.EXERCISE_NOT_AVAILABLE);
    }

    @Test
    void findCurrentPublishedId_returnsSelfWhenAlreadyPublished() {
        when(exerciseRepository.findById(EXERCISE)).thenReturn(Optional.of(exercise));

        Long currentId = service.findCurrentPublishedId(EXERCISE);

        assertThat(currentId).isEqualTo(EXERCISE);
    }

    @Test
    void findCurrentPublishedId_followsChainToPublishedVersion() {
        SkillExercise v1 = SkillExercise.builder().id(10L).status(ExerciseStatus.ARCHIVED).build();
        SkillExercise v2 = SkillExercise.builder().id(20L).status(ExerciseStatus.PUBLISHED).previousVersion(v1).build();

        when(exerciseRepository.findById(10L)).thenReturn(Optional.of(v1));
        when(exerciseRepository.findByPreviousVersionId(10L)).thenReturn(Optional.of(v2));

        Long currentId = service.findCurrentPublishedId(10L);

        assertThat(currentId).isEqualTo(20L);
    }

    @Test
    void findCurrentPublishedId_throwsWhenExerciseNotFound() {
        when(exerciseRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findCurrentPublishedId(999L))
                .extracting("errorCode").isEqualTo(ErrorCode.EXERCISE_NOT_FOUND);
    }

    @Test
    void findCurrentPublishedId_throwsWhenArchivedWithoutPublishedVersion() {
        SkillExercise v1 = SkillExercise.builder().id(10L).status(ExerciseStatus.ARCHIVED).build();
        when(exerciseRepository.findById(10L)).thenReturn(Optional.of(v1));
        when(exerciseRepository.findByPreviousVersionId(10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findCurrentPublishedId(10L))
                .extracting("errorCode").isEqualTo(ErrorCode.EXERCISE_NOT_AVAILABLE);
    }

    @Test
    void findCurrentPublishedId_throwsWhenSuccessorIsStillDraft() {
        SkillExercise v1 = SkillExercise.builder().id(10L).status(ExerciseStatus.ARCHIVED).build();
        SkillExercise v2 = SkillExercise.builder().id(20L).status(ExerciseStatus.DRAFT).previousVersion(v1).build();
        when(exerciseRepository.findById(10L)).thenReturn(Optional.of(v1));
        when(exerciseRepository.findByPreviousVersionId(10L)).thenReturn(Optional.of(v2));
        when(exerciseRepository.findByPreviousVersionId(20L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findCurrentPublishedId(10L))
                .extracting("errorCode").isEqualTo(ErrorCode.EXERCISE_NOT_AVAILABLE);
    }

    @Test
    void unknownOrRepeatedItemIsRejected() {
        when(attemptRepository.findByIdAndStudentIdForUpdate(anyLong(), eq(STUDENT)))
                .thenReturn(Optional.of(attempt(ExerciseAttemptStatus.IN_PROGRESS)));

        assertThatThrownBy(() -> service.submit(STUDENT, ATTEMPT, request(answer(999L, "B"))))
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_REQUEST);
        assertThatThrownBy(() -> service.submit(STUDENT, ATTEMPT, request(answer(101L, "B"), answer(101L, "C"))))
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_REQUEST);
    }

    private SkillExercise exercise(PracticeSkill skill) {
        return SkillExercise.builder()
                .id(EXERCISE).skill(skill).cefrLevel(CefrLevel.A2).title("A weekend in Da Lat")
                .passage("Last weekend…").status(ExerciseStatus.PUBLISHED).origin(ExerciseOrigin.AI)
                .createdAt(LocalDateTime.now()).updatedAt(LocalDateTime.now()).build();
    }

    private SkillExerciseItem item(long id, int position, ExerciseItemType type, String expected) {
        return SkillExerciseItem.builder()
                .id(id).exercise(exercise).position((short) position).itemType(type)
                .prompt(JSON.createObjectNode().put("question", "Q" + position))
                .expectedAnswer(expected).explanationVi("Vì…").build();
    }

    private SkillExerciseAttempt attempt(ExerciseAttemptStatus status) {
        return SkillExerciseAttempt.builder()
                .id(ATTEMPT).exercise(exercise).student(User.builder().id(STUDENT).build()).attemptNo((short) 1)
                .status(status).startedAt(LocalDateTime.now().minusMinutes(3)).build();
    }

    private static SkillExerciseSubmitRequest request(SkillExerciseSubmitRequest.Answer... answers) {
        return SkillExerciseSubmitRequest.builder().answers(List.of(answers)).build();
    }

    private static SkillExerciseSubmitRequest.Answer answer(long itemId, String text) {
        return SkillExerciseSubmitRequest.Answer.builder().itemId(itemId).answer(text).build();
    }
}
