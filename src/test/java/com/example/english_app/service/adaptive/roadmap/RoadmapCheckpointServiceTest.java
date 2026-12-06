package com.example.english_app.service.adaptive.roadmap;

import com.example.english_app.config.AdaptiveRoadmapProperties;
import com.example.english_app.dto.response.roadmap.RoadmapCheckpointInfo;
import com.example.english_app.dto.response.roadmap.RoadmapCheckpointResponse;
import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapProgressResponse;
import com.example.english_app.dto.response.roadmap.RoadmapResponse;
import com.example.english_app.entity.adaptive.RoadmapStageCheckpoint;
import com.example.english_app.entity.enums.RoadmapCheckpointState;
import com.example.english_app.entity.enums.RoadmapCheckpointStatus;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.entity.user.User;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.RoadmapStageCheckpointRepository;
import com.example.english_app.repository.adaptive.TodayPlanRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RoadmapCheckpointServiceTest {

    @Mock private OnboardingRepository onboardingRepository;
    @Mock private UserRepository userRepository;
    @Mock private RoadmapProgressService progressService;
    @Mock private RoadmapStageCheckpointRepository checkpointRepository;
    @Mock private VocabularyRepository vocabularyRepository;
    @Mock private TodayPlanRepository todayPlanRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private RoadmapCheckpointService service;
    private StudentOnboarding onboarding;

    @BeforeEach
    void setUp() {
        service = new RoadmapCheckpointService(onboardingRepository, userRepository, progressService,
                checkpointRepository, vocabularyRepository, todayPlanRepository, new AdaptiveRoadmapProperties(),
                objectMapper);
        onboarding = StudentOnboarding.builder().student(User.builder().id(7L).build())
                .roadmapJson("{}").roadmapGenerationVersion(2).build();
    }

    @Test
    void startAsksEachWordWithItsMeaningAmongFourOptions() {
        stubStage(RoadmapCheckpointState.AVAILABLE, 4);
        when(vocabularyRepository.findAllById(List.of(1L, 2L, 3L, 4L, 5L))).thenReturn(
                LongStream.rangeClosed(1, 5).mapToObj(this::word).toList());
        when(checkpointRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        RoadmapCheckpointResponse response = service.start(7L, 1);

        assertThat(response.getStatus()).isEqualTo(RoadmapCheckpointStatus.IN_PROGRESS);
        assertThat(response.getTotalCount()).isEqualTo(4);
        assertThat(response.getPassPercent()).isEqualTo(70);
        assertThat(response.getQuestions()).hasSize(4).allSatisfy(question -> {
            assertThat(question.getOptions()).hasSize(4).doesNotHaveDuplicates()
                    .contains("nghĩa " + question.getVocabularyId());
            assertThat(question.getCorrectOption()).isNull();
        });
        ArgumentCaptor<RoadmapStageCheckpoint> saved = ArgumentCaptor.forClass(RoadmapStageCheckpoint.class);
        verify(checkpointRepository).save(saved.capture());
        saved.getValue().getQuestions().forEach(question -> assertThat(
                question.path("options").get(question.path("answer").asInt()).asText())
                .isEqualTo("nghĩa " + question.path("vocabularyId").asLong()));
        assertThat(saved.getValue().getRoadmapVersion()).isEqualTo(2);
    }

    @Test
    void wordsSharingAMeaningBorrowDistractorsFromOtherTopicsOfTheLevel() {
        stubStage(RoadmapCheckpointState.AVAILABLE, 4);
        List<Vocabulary> stageWords = LongStream.rangeClosed(1, 5).mapToObj(this::word).toList();
        stageWords.forEach(word -> word.setDefinitionVi(word.getId() <= 3 ? "lớn" : "nhỏ"));
        stageWords.forEach(word -> word.setCefrLevel(CefrLevel.A1));
        stageWords.forEach(word -> word.setTopic(Topic.builder().id((short) 5).build()));
        when(vocabularyRepository.findAllById(List.of(1L, 2L, 3L, 4L, 5L))).thenReturn(stageWords);
        when(vocabularyRepository.findDistractorsByCefr(eq(CefrLevel.A1), eq((short) 5), any())).thenReturn(
                LongStream.rangeClosed(20, 23).mapToObj(this::word).toList());
        when(checkpointRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        RoadmapCheckpointResponse response = service.start(7L, 1);

        assertThat(response.getQuestions()).hasSize(4).allSatisfy(question ->
                assertThat(question.getOptions()).hasSize(4).doesNotHaveDuplicates());
    }

    @Test
    void startIsRefusedWhileLessonsOfTheStageRemain() {
        stubStage(RoadmapCheckpointState.LOCKED, 4);

        assertThatThrownBy(() -> service.start(7L, 1)).isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ROADMAP_CHECKPOINT_NOT_AVAILABLE);
        verify(checkpointRepository, never()).save(any());
    }

    @Test
    void startResumesTheAttemptNotYetSubmitted() {
        when(userRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(User.builder().id(7L).build()));
        when(onboardingRepository.findByStudentId(7L)).thenReturn(Optional.of(onboarding));
        RoadmapStageCheckpoint open = attempt(0, 0, 0, 0);
        when(checkpointRepository.findFirstByStudentIdAndRoadmapVersionAndWeekNumberAndStatus(
                7L, 2, 1, RoadmapCheckpointStatus.IN_PROGRESS)).thenReturn(Optional.of(open));

        assertThat(service.start(7L, 1).getCheckpointId()).isEqualTo(40L);
        verify(progressService, never()).compute(any(StudentOnboarding.class));
    }

    @Test
    void submittingAtThePassMarkPassesAndRefreshesTodaysPlan() {
        when(checkpointRepository.findForUpdate(40L, 7L)).thenReturn(Optional.of(attempt(0, 1, 2, 3)));
        when(checkpointRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        RoadmapCheckpointResponse result = service.submit(7L, 40L, Arrays.asList(0, 1, 2, 0));

        assertThat(result.getCorrectCount()).isEqualTo(3);
        assertThat(result.getScorePercent()).isEqualTo(75);
        assertThat(result.getPassed()).isTrue();
        assertThat(result.getQuestions().get(3).getCorrect()).isFalse();
        assertThat(result.getQuestions().get(3).getCorrectOption()).isEqualTo(3);
        verify(todayPlanRepository).markDirty(eq(7L), any(), any());
    }

    @Test
    void submittingBelowThePassMarkFailsAndKeepsTheStageClosed() {
        when(checkpointRepository.findForUpdate(40L, 7L)).thenReturn(Optional.of(attempt(0, 1, 2, 3)));
        when(checkpointRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        RoadmapCheckpointResponse result = service.submit(7L, 40L, Arrays.asList(0, 1, null, 0));

        assertThat(result.getScorePercent()).isEqualTo(50);
        assertThat(result.getStatus()).isEqualTo(RoadmapCheckpointStatus.FAILED);
        assertThat(result.getQuestions().get(2).getChosenOption()).isNull();
        verify(todayPlanRepository, never()).markDirty(any(), any(), any());
    }

    @Test
    void submittedAttemptCannotBeSubmittedAgain() {
        RoadmapStageCheckpoint done = attempt(0, 1, 2, 3);
        done.setStatus(RoadmapCheckpointStatus.PASSED);
        when(checkpointRepository.findForUpdate(40L, 7L)).thenReturn(Optional.of(done));

        assertThatThrownBy(() -> service.submit(7L, 40L, List.of(0, 1, 2, 3)))
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ROADMAP_CHECKPOINT_ALREADY_SUBMITTED);
    }

    @Test
    void answersMustMatchTheQuestions() {
        when(checkpointRepository.findForUpdate(40L, 7L)).thenReturn(Optional.of(attempt(0, 1, 2, 3)));

        assertThatThrownBy(() -> service.submit(7L, 40L, List.of(0, 1)))
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ROADMAP_CHECKPOINT_ANSWERS_MISMATCH);
    }

    @Test
    void anotherStudentsAttemptIsNotFound() {
        when(checkpointRepository.findForUpdate(40L, 8L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.submit(8L, 40L, List.of(0)))
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ROADMAP_CHECKPOINT_NOT_FOUND);
    }

    private void stubStage(RoadmapCheckpointState state, int questions) {
        when(userRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(User.builder().id(7L).build()));
        when(onboardingRepository.findByStudentId(7L)).thenReturn(Optional.of(onboarding));
        RoadmapModule vocabulary = RoadmapModule.builder().type("VOCABULARY").moduleKey("VOCABULARY:1")
                .contentItemIds(List.of(1L, 2L, 3L, 4L, 5L)).itemCount(5).build();
        RoadmapMilestone stage = RoadmapMilestone.builder().weekNumber(1).accessible(true)
                .modules(List.of(vocabulary))
                .checkpoint(RoadmapCheckpointInfo.builder().state(state).questionCount(questions).passPercent(70)
                        .build())
                .build();
        RoadmapProgressResponse progress = RoadmapProgressResponse.builder().roadmapVersion(2)
                .milestones(List.of(stage)).build();
        when(progressService.compute(onboarding))
                .thenReturn(new RoadmapProgressService.RoadmapProgressResult(new RoadmapResponse(), progress));
    }

    private Vocabulary word(long id) {
        return Vocabulary.builder().id(id).word("word" + id).ipaTranscription("/w/").audioUsUrl("a" + id)
                .definitionVi("nghĩa " + id).build();
    }

    /** A four-question attempt whose right options are the given indexes. */
    private RoadmapStageCheckpoint attempt(int... answers) {
        ArrayNode questions = objectMapper.createArrayNode();
        for (int index = 0; index < answers.length; index++) {
            var question = questions.addObject().put("vocabularyId", index + 1).put("word", "w" + index)
                    .put("answer", answers[index]);
            question.putArray("options").add("a").add("b").add("c").add("d");
        }
        return RoadmapStageCheckpoint.builder().id(40L).studentId(7L).roadmapVersion(2).weekNumber(1)
                .questions(questions).status(RoadmapCheckpointStatus.IN_PROGRESS).totalCount(answers.length)
                .passPercent(70).build();
    }
}
