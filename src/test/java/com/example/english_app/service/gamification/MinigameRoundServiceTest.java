package com.example.english_app.service.gamification;

import com.example.english_app.config.AdaptiveFsrsProperties;
import com.example.english_app.config.AdaptiveReviewProperties;
import com.example.english_app.service.adaptive.model.WordMemory;
import com.example.english_app.service.systemsetting.DefaultSystemSettings;
import com.example.english_app.service.systemsetting.SystemSettingService;
import com.example.english_app.service.systemsetting.config.MinigameXpConfig;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.request.MinigameRoundStartRequest;
import com.example.english_app.dto.request.QuestionAnswerRequest;
import com.example.english_app.dto.response.AnswerResultResponse;
import com.example.english_app.dto.response.MinigameRoundResponse;
import com.example.english_app.dto.response.TopicProgressResponse;
import com.example.english_app.entity.enums.GameType;
import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.MinigameRoundStatus;
import com.example.english_app.entity.gamification.StudentStat;
import com.example.english_app.entity.user.User;
import com.example.english_app.entity.vocabulary.MinigameRound;
import com.example.english_app.entity.vocabulary.MinigameRoundQuestion;
import com.example.english_app.entity.vocabulary.StudentVocabularyProgress;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.gamification.MinigameRoundQuestionRepository;
import com.example.english_app.repository.gamification.MinigameRoundRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.service.adaptive.event.LearningActivityEvents;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.example.english_app.constant.MinigameConstants.MAX_COUNTED_QUESTION_SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.service.classroom.CourseContentAccess;
import org.mockito.Mockito;

class MinigameRoundServiceTest {

    private final MinigameRoundRepository roundRepository = mock(MinigameRoundRepository.class);
    private final MinigameRoundQuestionRepository questionRepository = mock(MinigameRoundQuestionRepository.class);
    private final VocabularyRepository vocabularyRepository = mock(VocabularyRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final StudentStatRepository statRepository = mock(StudentStatRepository.class);
    private final XpLedgerService xpLedger = mock(XpLedgerService.class);
    private final StudentVocabularyProgressRepository progressRepository = mock(StudentVocabularyProgressRepository.class);
    private final MinigameQuestions generator = mock(MinigameQuestions.class);
    private final TopicProgressService topicProgressService = mock(TopicProgressService.class);
    private final LearningActivityEvents events = mock(LearningActivityEvents.class);
    private final SystemSettingService settings = DefaultSystemSettings.defaults();
    private final MinigameRoundService service = new MinigameRoundService(roundRepository, questionRepository,
            vocabularyRepository, userRepository, statRepository, progressRepository, generator, topicProgressService,
            events, new CourseContentAccess(Mockito.mock(AssignmentRepository.class), Mockito.mock(UserRepository.class)), xpLedger,
            settings, new WordMemory(new AdaptiveFsrsProperties(), new AdaptiveReviewProperties()));

    private final User student = User.builder().id(7L).email("student@example.com").build();
    private final Topic topic = Topic.builder().id((short) 3).build();
    private final Vocabulary word = Vocabulary.builder().id(41L).word("travel").topic(topic).build();
    private final StudentStat stat = StudentStat.builder().student(student).totalXp(100).build();

    @BeforeEach
    void signIn() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("student@example.com", null, List.of()));
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(student));
        when(statRepository.findByStudentId(7L)).thenReturn(Optional.of(stat));
        // the atomic UPDATE, as the database would apply it
        doAnswer(invocation -> {
            stat.setTotalXp(stat.getTotalXp() + invocation.<Integer>getArgument(1));
            return null;
        }).when(xpLedger).award(eq(7L), anyInt());
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void startBuildsFourQuestionsAndHidesTheAnswers() throws Exception {
        when(roundRepository.findOpenRound(7L, 41L)).thenReturn(Optional.empty());
        when(vocabularyRepository.findById(41L)).thenReturn(Optional.of(word));
        when(generator.generate(word)).thenReturn(questions(null));
        when(roundRepository.save(any(MinigameRound.class))).thenAnswer(invocation -> {
            MinigameRound saved = invocation.getArgument(0);
            saved.setId(11L);
            return saved;
        });
        when(questionRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        MinigameRoundResponse response = service.start(start(41L));

        assertThat(response.getRoundId()).isEqualTo(11L);
        assertThat(response.getStatus()).isEqualTo(MinigameRoundStatus.IN_PROGRESS);
        assertThat(response.getAnswered()).isEmpty();
        assertThat(response.getCurrentQuestion().getGameType()).isEqualTo(GameType.MATCHING_FLASH);
        assertThat(response.getCurrentQuestion().getOptions()).hasSize(4);
        String json = new ObjectMapper().findAndRegisterModules().writeValueAsString(response);
        assertThat(json).doesNotContain("expectedAnswer").doesNotContain("travelled");
        verify(userRepository).findByIdForUpdate(7L);
    }

    @Test
    void startContinuesTheOpenRoundOfTheWord() {
        MinigameRound open = round(MinigameRoundStatus.IN_PROGRESS);
        List<MinigameRoundQuestion> questions = questions(open);
        answer(questions.get(0), "B", true);
        when(roundRepository.findOpenRound(7L, 41L)).thenReturn(Optional.of(open));
        when(questionRepository.findByRoundIdOrderByPosition(11L)).thenReturn(questions);

        MinigameRoundResponse response = service.start(start(41L));

        assertThat(response.getAnswered()).hasSize(1);
        assertThat(response.getAnswered().get(0).getCorrectAnswer()).isEqualTo("B");
        assertThat(response.getCurrentQuestion().getPosition()).isEqualTo((short) 2);
        verify(generator, never()).generate(any());
    }

    @Test
    void fastCorrectAnswerEarnsTheSpeedBonus() {
        List<MinigameRoundQuestion> questions = givenOpenRound();
        questions.get(0).setIssuedAt(LocalDateTime.now().minusSeconds(2));

        AnswerResultResponse result = service.answer(11L, 101L, answerRequest("b", "a1"));

        assertThat(result.getAnswered().getCorrect()).isTrue();
        assertThat(result.getAnswered().getXpEarned()).isEqualTo((short) 15);
        assertThat(result.getSpeedBonus()).isTrue();
        assertThat(result.getTotalXp()).isEqualTo(115);
        assertThat(result.getNextQuestion().getPosition()).isEqualTo((short) 2);
        assertThat(questions.get(0).getAttemptId()).isEqualTo("a1");
        assertThat(questions.get(1).getIssuedAt()).isEqualTo(questions.get(0).getAnsweredAt());
        verify(xpLedger).award(7L, 15);
        verify(statRepository).recordActivityDay(7L, LocalDate.now(AppTimeZone.ZONE));
        verify(statRepository, never()).save(any());
    }

    @Test
    void slowCorrectAnswerEarnsTheBaseXpOnly() {
        List<MinigameRoundQuestion> questions = givenOpenRound();
        questions.get(0).setIssuedAt(LocalDateTime.now().minusSeconds(10));

        AnswerResultResponse result = service.answer(11L, 101L, answerRequest("B", "a1"));

        assertThat(result.getAnswered().getXpEarned()).isEqualTo((short) 10);
        assertThat(result.getSpeedBonus()).isFalse();
    }

    @Test
    void awardsTheXpConfiguredByAdmins() {
        when(settings.get(MinigameXpConfig.class)).thenReturn(new MinigameXpConfig(12, 2, 3, 4, 7, 6));
        List<MinigameRoundQuestion> questions = givenOpenRound();
        questions.get(0).setIssuedAt(LocalDateTime.now().minusSeconds(5));

        AnswerResultResponse result = service.answer(11L, 101L, answerRequest("B", "a1"));

        // The first question is Matching Flash: 12 base, and 5 s is within the 6 s threshold, so +7.
        assertThat(result.getAnswered().getXpEarned()).isEqualTo((short) 19);
        assertThat(result.getSpeedBonus()).isTrue();
        verify(xpLedger).award(7L, 19);
    }

    @Test
    void noSpeedBonusIsReportedWhenTheConfiguredBonusIsZero() {
        when(settings.get(MinigameXpConfig.class)).thenReturn(new MinigameXpConfig(10, 10, 15, 20, 0, 3));
        List<MinigameRoundQuestion> questions = givenOpenRound();
        questions.get(0).setIssuedAt(LocalDateTime.now().minusSeconds(1));

        AnswerResultResponse result = service.answer(11L, 101L, answerRequest("B", "a1"));

        assertThat(result.getAnswered().getXpEarned()).isEqualTo((short) 10);
        assertThat(result.getSpeedBonus()).isFalse();
    }

    @Test
    void aQuestionLeftOpenForHoursAddsAtMostTwoMinutesOfStudyTime() {
        List<MinigameRoundQuestion> questions = givenOpenRound();
        questions.get(0).setIssuedAt(LocalDateTime.now().minusHours(5));

        service.answer(11L, 101L, answerRequest("B", "a1"));

        assertThat(questions.get(0).getRound().getDurationSeconds()).isEqualTo(MAX_COUNTED_QUESTION_SECONDS);
    }

    @Test
    void wrongAnswerEarnsNothingAndRevealsTheRightKey() {
        givenOpenRound();

        AnswerResultResponse result = service.answer(11L, 101L, answerRequest("C", "a1"));

        assertThat(result.getAnswered().getCorrect()).isFalse();
        assertThat(result.getAnswered().getXpEarned()).isZero();
        assertThat(result.getAnswered().getCorrectAnswer()).isEqualTo("B");
    }

    @Test
    void onlyTheCurrentQuestionCanBeAnswered() {
        givenOpenRound();

        AppException error = assertThrows(AppException.class,
                () -> service.answer(11L, 102L, answerRequest("A", "a1")));

        assertEquals(ErrorCode.MINIGAME_QUESTION_NOT_CURRENT, error.getErrorCode());
    }

    @Test
    void resentAttemptReturnsTheStoredResultWithoutXpAgain() {
        List<MinigameRoundQuestion> questions = givenOpenRound();
        answer(questions.get(0), "B", true);
        questions.get(0).setAttemptId("a1");
        questions.get(0).setXpEarned((short) 15);

        AnswerResultResponse result = service.answer(11L, 101L, answerRequest("B", "a1"));

        assertThat(result.getAnswered().getCorrect()).isTrue();
        assertThat(result.getAnswered().getXpEarned()).isEqualTo((short) 15);
        assertThat(result.getTotalXp()).isEqualTo(100);
        verify(xpLedger, never()).award(anyLong(), anyInt());
    }

    @Test
    void completedRoundTakesNoMoreAnswers() {
        MinigameRound completed = round(MinigameRoundStatus.COMPLETED);
        when(roundRepository.findByIdAndStudentIdForUpdate(11L, 7L)).thenReturn(Optional.of(completed));
        when(questionRepository.findByRoundIdOrderByPosition(11L)).thenReturn(questions(completed));

        AppException error = assertThrows(AppException.class,
                () -> service.answer(11L, 101L, answerRequest("B", "a9")));

        assertEquals(ErrorCode.MINIGAME_ROUND_CLOSED, error.getErrorCode());
    }

    @Test
    void roundCannotCompleteBeforeAllFourAnswers() {
        List<MinigameRoundQuestion> questions = givenOpenRound();
        answer(questions.get(0), "B", true);

        AppException error = assertThrows(AppException.class, () -> service.complete(11L));

        assertEquals(ErrorCode.MINIGAME_ROUND_EMPTY, error.getErrorCode());
    }

    @Test
    void completeScoresTheRoundAndSchedulesTheWordOnce() {
        MinigameRound round = round(MinigameRoundStatus.IN_PROGRESS);
        round.setCorrectCount(3);
        List<MinigameRoundQuestion> questions = questions(round);
        questions.forEach(question -> answer(question, question.getExpectedAnswer(), true));
        when(roundRepository.findByIdAndStudentIdForUpdate(11L, 7L)).thenReturn(Optional.of(round));
        when(questionRepository.findByRoundIdOrderByPosition(11L)).thenReturn(questions);
        StudentVocabularyProgress progress = StudentVocabularyProgress.builder().student(student).vocabulary(word).build();
        when(progressRepository.findByStudentIdAndVocabularyId(7L, 41L)).thenReturn(Optional.of(progress));
        when(topicProgressService.progress(7L, topic))
                .thenReturn(TopicProgressResponse.builder().topicId((short) 3).done(6L).total(10L).build());

        MinigameRoundResponse result = service.complete(11L);

        assertThat(result.getStatus()).isEqualTo(MinigameRoundStatus.COMPLETED);
        assertThat(result.getScore()).isEqualTo((short) 75);
        // Three of four right is Hard: a new word's first FSRS stability is short, so it stays in learning.
        assertThat(result.getLearningStatus()).isEqualTo(LearningStatus.LEARNING);
        assertThat(result.getAnswered()).hasSize(4);
        assertThat(progress.getFsrsStability()).isNotNull();
        assertThat(progress.getNextReviewAt()).isAfter(progress.getLastReviewAt());
        assertThat(progress.getCorrectCount()).isEqualTo((short) 3);
        assertThat(progress.getIncorrectCount()).isEqualTo((short) 1);
        assertThat(result.getTopic().getDone()).isEqualTo(6L);
        assertThat(result.getTopic().getTotal()).isEqualTo(10L);
        verify(events).minigameRoundCompleted(round);
        verify(statRepository).recordActivityDay(eq(7L), any(LocalDate.class));
    }

    @Test
    void completingAgainReturnsTheSameResultWithoutReschedulingTheWord() {
        MinigameRound completed = round(MinigameRoundStatus.COMPLETED);
        when(roundRepository.findByIdAndStudentIdForUpdate(11L, 7L)).thenReturn(Optional.of(completed));
        when(questionRepository.findByRoundIdOrderByPosition(11L)).thenReturn(questions(completed));

        MinigameRoundResponse result = service.complete(11L);

        assertThat(result.getStatus()).isEqualTo(MinigameRoundStatus.COMPLETED);
        verify(progressRepository, never()).save(any());
        verify(events, never()).minigameRoundCompleted(any());
    }

    private List<MinigameRoundQuestion> givenOpenRound() {
        MinigameRound round = round(MinigameRoundStatus.IN_PROGRESS);
        List<MinigameRoundQuestion> questions = questions(round);
        when(roundRepository.findByIdAndStudentIdForUpdate(11L, 7L)).thenReturn(Optional.of(round));
        when(questionRepository.findByRoundIdOrderByPosition(11L)).thenReturn(questions);
        return questions;
    }

    private MinigameRound round(MinigameRoundStatus status) {
        return MinigameRound.builder().id(11L).student(student).topic(topic).vocabulary(word).status(status)
                .startedAt(LocalDateTime.now().minusMinutes(1)).build();
    }

    private List<MinigameRoundQuestion> questions(MinigameRound round) {
        ObjectMapper mapper = new ObjectMapper();
        List<MinigameRoundQuestion> questions = new ArrayList<>();
        GameType[] types = {GameType.MATCHING_FLASH, GameType.LISTEN_CHOOSE, GameType.WORD_SCRAMBLE, GameType.FILL_CONTEXT};
        String[] expected = {"B", "D", "travel", "travelled"};
        for (int i = 0; i < 4; i++) {
            boolean choice = i < 2;
            questions.add(MinigameRoundQuestion.builder()
                    .id(101L + i).round(round).position((short) (i + 1)).gameType(types[i])
                    .prompt(mapper.createObjectNode().put("word", "travel"))
                    .options(choice ? options(mapper) : null)
                    .expectedAnswer(expected[i])
                    .issuedAt(LocalDateTime.now().minusSeconds(30))
                    .build());
        }
        return questions;
    }

    private static ArrayNode options(ObjectMapper mapper) {
        ArrayNode options = mapper.createArrayNode();
        for (String key : List.of("A", "B", "C", "D")) {
            options.addObject().put("key", key).put("text", key.toLowerCase());
        }
        return options;
    }

    private static void answer(MinigameRoundQuestion question, String answer, boolean correct) {
        question.setAnswer(answer);
        question.setCorrect(correct);
        question.setAnsweredAt(LocalDateTime.now().minusSeconds(5));
    }

    private static MinigameRoundStartRequest start(Long vocabularyId) {
        MinigameRoundStartRequest request = new MinigameRoundStartRequest();
        request.setVocabularyId(vocabularyId);
        return request;
    }

    private static QuestionAnswerRequest answerRequest(String answer, String attemptId) {
        QuestionAnswerRequest request = new QuestionAnswerRequest();
        request.setAnswer(answer);
        request.setAttemptId(attemptId);
        return request;
    }
}
