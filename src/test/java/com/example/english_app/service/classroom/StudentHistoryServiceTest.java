package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.classroom.StudentHistoryResponses.RoadmapHistoryItem;
import com.example.english_app.dto.response.classroom.StudentHistoryResponses.TestDetail;
import com.example.english_app.dto.response.classroom.StudentHistoryResponses.TestHistoryItem;
import com.example.english_app.dto.response.classroom.StudentHistoryResponses.TestStatus;
import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapProgressResponse;
import com.example.english_app.dto.response.roadmap.RoadmapResponse;
import com.example.english_app.entity.adaptive.RoadmapModuleProgress;
import com.example.english_app.entity.adaptive.RoadmapVersion;
import com.example.english_app.entity.assessment.CourseAssessment;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.QuestionType;
import com.example.english_app.entity.enums.RoadmapItemStatus;
import com.example.english_app.entity.enums.RoadmapModuleStatus;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.enums.TestPurpose;
import com.example.english_app.entity.onboarding.PlacementTestAnswer;
import com.example.english_app.entity.onboarding.PlacementTestSession;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.entity.question.Question;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.repository.adaptive.RoadmapModuleProgressRepository;
import com.example.english_app.repository.adaptive.RoadmapVersionRepository;
import com.example.english_app.repository.assessment.CourseAssessmentRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.repository.question.PlacementTestAnswerRepository;
import com.example.english_app.repository.question.PlacementTestSessionRepository;
import com.example.english_app.service.assessment.CatSessionService;
import com.example.english_app.service.onboarding.PlacementQuestionContentMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StudentHistoryServiceTest {

    private static final long ACTOR = 2L;
    private static final long STUDENT = 7L;

    private final CourseAccessService access = mock(CourseAccessService.class);
    private final RoadmapVersionRepository versions = mock(RoadmapVersionRepository.class);
    private final RoadmapModuleProgressRepository progress = mock(RoadmapModuleProgressRepository.class);
    private final CourseAssessmentRepository assessments = mock(CourseAssessmentRepository.class);
    private final OnboardingRepository onboardings = mock(OnboardingRepository.class);
    private final PlacementTestSessionRepository sessions = mock(PlacementTestSessionRepository.class);
    private final PlacementTestAnswerRepository answers = mock(PlacementTestAnswerRepository.class);
    private final CatSessionService cat = mock(CatSessionService.class);
    private final PlacementQuestionContentMapper contentMapper = mock(PlacementQuestionContentMapper.class);
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
    private final StudentHistoryService service = new StudentHistoryService(access, versions, progress, assessments,
            onboardings, sessions, answers, cat, contentMapper, objectMapper);

    @Test
    void anOldRoadmapShowsItsSavedProgressWithNothingLocked() throws Exception {
        RoadmapVersion v1 = version(1, LocalDateTime.of(2026, 10, 1, 0, 0));
        when(versions.findByStudentIdAndRoadmapVersion(STUDENT, 1)).thenReturn(Optional.of(v1));
        when(progress.findByStudentIdAndRoadmapVersionOrderByWeekNumberAscModuleIndexAsc(STUDENT, 1)).thenReturn(List.of(
                RoadmapModuleProgress.builder().moduleKey("a").weekNumber(1).moduleIndex(0).doneCount(5).totalCount(5)
                        .status(RoadmapModuleStatus.COMPLETED).build(),
                RoadmapModuleProgress.builder().moduleKey("b").weekNumber(1).moduleIndex(1).doneCount(1).totalCount(4)
                        .status(RoadmapModuleStatus.IN_PROGRESS).build()));

        RoadmapProgressResponse roadmap = service.roadmap(ACTOR, STUDENT, 1);

        assertThat(roadmap.getRoadmapVersion()).isEqualTo(1);
        assertThat(roadmap.getTotalModules()).isEqualTo(3);
        assertThat(roadmap.getCompletedModules()).isEqualTo(1);
        assertThat(roadmap.getPercentCompleted()).isEqualTo(50.0);
        List<RoadmapModule> week1 = roadmap.getMilestones().get(0).getModules();
        assertThat(week1).extracting(RoadmapModule::getStatus)
                .containsExactly(RoadmapItemStatus.COMPLETED, RoadmapItemStatus.IN_PROGRESS);
        RoadmapModule notStarted = roadmap.getMilestones().get(1).getModules().get(0);
        assertThat(notStarted.getStatus()).isEqualTo(RoadmapItemStatus.AVAILABLE);
        assertThat(notStarted.getAccessible()).isTrue();
        assertThat(notStarted.getTotalCount()).isEqualTo(3);
    }

    @Test
    void theRoadmapListTellsTheCurrentOneAndTheFinalTestThatClosedAnOldOne() throws Exception {
        RoadmapVersion v2 = version(2, null);
        RoadmapVersion v1 = version(1, LocalDateTime.of(2026, 10, 1, 0, 0));
        when(versions.findByStudentIdOrderByRoadmapVersionDesc(STUDENT)).thenReturn(List.of(v2, v1));
        when(assessments.findByStudentIdOrderByCreatedAtDesc(STUDENT)).thenReturn(List.of(CourseAssessment.builder()
                .roadmapVersion(1).cefrBefore(CefrLevel.A2).cefrAfter(CefrLevel.B1).skipped(false).build()));

        List<RoadmapHistoryItem> items = service.roadmaps(ACTOR, STUDENT);

        assertThat(items).extracting(RoadmapHistoryItem::version).containsExactly(2, 1);
        assertThat(items.get(0).current()).isTrue();
        assertThat(items.get(1).current()).isFalse();
        assertThat(items.get(1).finalCefrAfter()).isEqualTo(CefrLevel.B1);
        assertThat(items.get(0).targetCefrLevel()).isEqualTo("B1");
    }

    @Test
    void testsListFinishedUnfinishedAndSkippedOnes() {
        PlacementTestSession placement = session(10L, TestPurpose.PLACEMENT, true, LocalDateTime.of(2026, 9, 1, 9, 0));
        PlacementTestSession unfinished = session(11L, TestPurpose.FINAL, false, LocalDateTime.of(2026, 10, 20, 9, 0));
        when(sessions.findByStudentIdOrderByStartedAtDesc(STUDENT)).thenReturn(List.of(unfinished, placement));
        when(answers.findBySessionIdOrderByAnsweredAtAsc(10L)).thenReturn(List.of(answer(true), answer(false)));
        when(answers.findBySessionIdOrderByAnsweredAtAsc(11L)).thenReturn(List.of(answer(true)));
        when(cat.maxQuestions(any())).thenReturn(25);
        when(assessments.findByStudentIdOrderByCreatedAtDesc(STUDENT)).thenReturn(List.of(CourseAssessment.builder()
                .roadmapVersion(2).skipped(true).cefrAfter(CefrLevel.B1).completedAt(LocalDateTime.of(2026, 10, 25, 9, 0)).build()));
        when(onboardings.findByStudentId(STUDENT)).thenReturn(Optional.of(StudentOnboarding.builder().isPlacementSkipped(false).build()));

        List<TestHistoryItem> items = service.tests(ACTOR, STUDENT);

        assertThat(items).extracting(TestHistoryItem::status)
                .containsExactly(TestStatus.SKIPPED, TestStatus.IN_PROGRESS, TestStatus.COMPLETED);
        TestHistoryItem done = items.get(2);
        assertThat(done.answered()).isEqualTo(2);
        assertThat(done.correct()).isEqualTo(1);
        assertThat(done.totalQuestions()).isEqualTo(25);
    }

    @Test
    void aTestOfAnotherStudentIsNotFound() {
        PlacementTestSession other = session(10L, TestPurpose.PLACEMENT, true, LocalDateTime.now());
        other.setStudent(User.builder().id(99L).build());
        when(sessions.findByIdWithStudent(10L)).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> service.test(ACTOR, STUDENT, 10L)).isInstanceOf(AppException.class);
    }

    @Test
    void theTestDetailReviewsEachAnswerAsTheStudentSawIt() {
        PlacementTestSession unfinished = session(11L, TestPurpose.PLACEMENT, false, LocalDateTime.now());
        when(sessions.findByIdWithStudent(11L)).thenReturn(Optional.of(unfinished));
        when(answers.findBySessionIdOrderByAnsweredAtAsc(11L)).thenReturn(List.of(answer(false)));
        when(contentMapper.toLearnerContent(any(), eq(11L))).thenReturn(Map.of("question", "She ___ to school.", "options", List.of("go", "goes")));

        TestDetail detail = service.test(ACTOR, STUDENT, 11L);

        assertThat(detail.summary().status()).isEqualTo(TestStatus.IN_PROGRESS);
        assertThat(detail.answers()).hasSize(1);
        assertThat(detail.answers().get(0).answerGiven()).isEqualTo("go");
        assertThat(detail.answers().get(0).correctAnswer()).isEqualTo("goes");
        assertThat(detail.answers().get(0).content()).containsKey("options");
        assertThat(detail.skills()).hasSize(1);
        assertThat(detail.skills().get(0).cefr()).isNull();
    }

    @Test
    void aViewerOutsideTheStudentsClassesIsRefused() {
        doThrow(new AppException(com.example.english_app.exception.ErrorCode.COURSE_ACCESS_DENIED))
                .when(access).requireStudentViewer(ACTOR, STUDENT);

        assertThatThrownBy(() -> service.tests(ACTOR, STUDENT)).isInstanceOf(AppException.class);
    }

    @Test
    void aStudentSeesOnlyTheirOwnTestsAndNoViewerCheckIsNeeded() {
        PlacementTestSession someoneElses = session(10L, TestPurpose.PLACEMENT, true, LocalDateTime.now());
        someoneElses.setStudent(User.builder().id(99L).build());
        when(sessions.findByIdWithStudent(10L)).thenReturn(Optional.of(someoneElses));

        assertThatThrownBy(() -> service.ownTest(STUDENT, 10L)).isInstanceOf(AppException.class);
        org.mockito.Mockito.verifyNoInteractions(access);
    }

    @Test
    void aStudentAskingForAVersionTheyDoNotHaveFindsNothing() {
        when(versions.findByStudentIdAndRoadmapVersion(STUDENT, 5)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.ownRoadmap(STUDENT, 5)).isInstanceOf(AppException.class);
    }

    private RoadmapVersion version(int number, LocalDateTime supersededAt) throws Exception {
        RoadmapResponse roadmap = RoadmapResponse.builder().cefrLevel("A2").targetCefrLevel("B1").milestones(List.of(
                RoadmapMilestone.builder().weekNumber(1).title("Tuần 1").modules(List.of(
                        RoadmapModule.builder().moduleKey("a").type("VOCABULARY").title("Từ vựng").itemCount(5).build(),
                        RoadmapModule.builder().moduleKey("b").type("READING").title("Đọc").itemCount(4).build())).build(),
                RoadmapMilestone.builder().weekNumber(2).title("Tuần 2").modules(List.of(
                        RoadmapModule.builder().moduleKey("c").type("GRAMMAR").title("Ngữ pháp").itemCount(3).build())).build()))
                .build();
        return RoadmapVersion.builder().studentId(STUDENT).roadmapVersion(number)
                .roadmapJson(objectMapper.writeValueAsString(roadmap)).cefrLevel("A2")
                .generatedAt(LocalDateTime.of(2026, 9, 1, 0, 0)).supersededAt(supersededAt).build();
    }

    private PlacementTestSession session(Long id, TestPurpose purpose, boolean completed, LocalDateTime startedAt) {
        return PlacementTestSession.builder().id(id).student(User.builder().id(STUDENT).build()).purpose(purpose)
                .isCompleted(completed).startedAt(startedAt).lastActivityAt(startedAt.plusMinutes(20)).build();
    }

    private PlacementTestAnswer answer(boolean correct) {
        Question question = Question.builder().id(1L).skill(Skill.GRAMMAR).cefrLevel(CefrLevel.A2)
                .questionType(QuestionType.MULTIPLE_CHOICE).contentJson("{\"question\":\"x\"}").correctAnswer("goes").build();
        return PlacementTestAnswer.builder().question(question).answerGiven(correct ? "goes" : "go").isCorrect(correct)
                .timeSpentMs(4000).answeredAt(LocalDateTime.now()).build();
    }
}
