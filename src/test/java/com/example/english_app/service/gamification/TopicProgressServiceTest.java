package com.example.english_app.service.gamification;

import com.example.english_app.dto.response.TopicHistoryResponse;
import com.example.english_app.dto.response.WordListResponse;
import com.example.english_app.dto.response.WrongWordResponse;
import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.MinigameRoundStatus;
import com.example.english_app.entity.enums.VocabularyStatus;
import com.example.english_app.entity.enums.WordStatus;
import com.example.english_app.entity.user.User;
import com.example.english_app.entity.vocabulary.MinigameRound;
import com.example.english_app.entity.vocabulary.StudentVocabularyProgress;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.gamification.MinigameRoundQuestionRepository;
import com.example.english_app.repository.gamification.MinigameRoundRepository;
import com.example.english_app.repository.gamification.MinigameRoundRepository.WordRoundSummary;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import com.example.english_app.service.classroom.CourseContentAccess;
import com.example.english_app.service.subscription.PlanAccessService;
import org.mockito.Mockito;

class TopicProgressServiceTest {

    private static final LocalDateTime GIVEN_AT = LocalDateTime.of(2026, 10, 10, 9, 0);

    private final TopicRepository topicRepository = mock(TopicRepository.class);
    private final VocabularyRepository vocabularyRepository = mock(VocabularyRepository.class);
    private final MinigameRoundRepository roundRepository = mock(MinigameRoundRepository.class);
    private final MinigameRoundQuestionRepository questionRepository = mock(MinigameRoundQuestionRepository.class);
    private final StudentVocabularyProgressRepository progressRepository = mock(StudentVocabularyProgressRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final AssignmentRepository assignmentRepository = mock(AssignmentRepository.class);
    private final MinigameQuestions minigameQuestions = mock(MinigameQuestions.class);
    private final TopicProgressService service = new TopicProgressService(topicRepository, vocabularyRepository,
            roundRepository, questionRepository, progressRepository, userRepository, assignmentRepository,
            minigameQuestions, mock(PlanAccessService.class), new CourseContentAccess(Mockito.mock(AssignmentRepository.class), Mockito.mock(UserRepository.class)));

    private final Topic topic = Topic.builder().id((short) 4).nameEn("Travel").nameVi("Du lịch").build();
    private final Vocabulary luggage = word(1L, "luggage");
    private final Vocabulary ticket = word(2L, "ticket");
    private final Vocabulary passport = word(3L, "passport");
    private final Vocabulary visa = word(4L, "visa");

    @BeforeEach
    void signIn() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("student@example.com", null, List.of()));
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(User.builder().id(7L).build()));
        when(topicRepository.findByIdAndIsActiveTrue((short) 4)).thenReturn(Optional.of(topic));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void completionAfterTheCutoffCounts() {
        assertThat(TopicProgressService.status(row(1L, GIVEN_AT.plusDays(1), GIVEN_AT.plusDays(1), 0), true))
                .isEqualTo(WordStatus.COMPLETED);
    }

    @Test
    void openRoundIsContinuedEvenIfTheWordWasCompletedBefore() {
        assertThat(TopicProgressService.status(row(1L, null, GIVEN_AT.minusDays(1), 1), true))
                .isEqualTo(WordStatus.IN_PROGRESS);
    }

    @Test
    void completionOnlyBeforeTheCutoffMustBeReplayed() {
        assertThat(TopicProgressService.status(row(1L, null, GIVEN_AT.minusDays(1), 0), true))
                .isEqualTo(WordStatus.REPLAY_NEEDED);
    }

    @Test
    void freePlayNeverAsksToReplay() {
        assertThat(TopicProgressService.status(row(1L, null, GIVEN_AT.minusDays(1), 0), false))
                .isEqualTo(WordStatus.NOT_STARTED);
        assertThat(TopicProgressService.status(null, false)).isEqualTo(WordStatus.NOT_STARTED);
    }

    @Test
    void wordsToPlayComeFirstWithProgressAndNextWord() {
        when(roundRepository.summarizeWords(List.of(7L), (short) 4, GIVEN_AT)).thenReturn(List.of(
                row(1L, GIVEN_AT.plusDays(1), GIVEN_AT.plusDays(1), 0),   // luggage: completed
                row(2L, null, GIVEN_AT.minusDays(1), 0),                  // ticket: replay
                row(3L, null, null, 1)));                                 // passport: in progress
        when(roundRepository.findLatestCompletedRounds(eq(7L), any())).thenReturn(List.of(
                MinigameRound.builder().vocabulary(luggage).score((short) 75).build()));
        when(progressRepository.findByStudentIdAndVocabularyIdIn(eq(7L), any())).thenReturn(List.of(
                StudentVocabularyProgress.builder().vocabulary(luggage).status(LearningStatus.MASTERED).build()));

        WordListResponse list = service.wordList(7L, topic, List.of(luggage, ticket, passport, visa), GIVEN_AT);

        assertThat(list.getWords()).extracting(WordListResponse.Item::getWord)
                .containsExactly("passport", "ticket", "visa", "luggage");
        assertThat(list.getTopic().getDone()).isEqualTo(1L);
        assertThat(list.getTopic().getTotal()).isEqualTo(4L);
        assertThat(list.getTopic().getReplayNeeded()).isEqualTo(1L);
        assertThat(list.getTopic().getMastered()).isEqualTo(1L);
        assertThat(list.getTopic().getNameEn()).isEqualTo("Travel");
        assertThat(list.getNextVocabularyId()).isEqualTo(3L);
        assertThat(list.getWords().get(3).getLastScore()).isEqualTo((short) 75);
        assertThat(list.getActiveAssignments()).isEmpty();
    }

    @Test
    void freePlayListsThePublishedWordsWithoutReplayCount() {
        when(vocabularyRepository.findByTopicIdAndStatusOrderById((short) 4, VocabularyStatus.PUBLISHED))
                .thenReturn(List.of(luggage, ticket));
        when(roundRepository.summarizeWords(List.of(7L), (short) 4, TopicProgressService.NO_CUTOFF)).thenReturn(List.of(
                row(1L, GIVEN_AT, GIVEN_AT, 0)));

        WordListResponse list = service.topicWords((short) 4);

        assertThat(list.getWords()).extracting(WordListResponse.Item::getStatus)
                .containsExactly(WordStatus.NOT_STARTED, WordStatus.COMPLETED);
        assertThat(list.getTopic().getReplayNeeded()).isNull();
        assertThat(list.getNextVocabularyId()).isEqualTo(2L);
    }

    @Test
    void wordsTheGameCannotPlayAreLeftOutSoTheTopicCanBeFinished() {
        when(vocabularyRepository.findByTopicIdAndStatusOrderById((short) 4, VocabularyStatus.PUBLISHED))
                .thenReturn(List.of(luggage, ticket));
        when(minigameQuestions.missingForGames(ticket)).thenReturn(List.of("EXAMPLE_SENTENCE"));
        when(roundRepository.summarizeWords(List.of(7L), (short) 4, TopicProgressService.NO_CUTOFF)).thenReturn(List.of(
                row(1L, GIVEN_AT, GIVEN_AT, 0)));

        WordListResponse list = service.topicWords((short) 4);

        assertThat(list.getWords()).extracting(WordListResponse.Item::getWord).containsExactly("luggage");
        assertThat(list.getTopic().getDone()).isEqualTo(1L);
        assertThat(list.getTopic().getTotal()).isEqualTo(1L);
        assertThat(list.getNextVocabularyId()).isNull();
    }

    @Test
    void inactiveOrMissingTopicIsNotFound() {
        when(topicRepository.findByIdAndIsActiveTrue((short) 9)).thenReturn(Optional.empty());

        AppException error = assertThrows(AppException.class, () -> service.topicWords((short) 9));

        assertEquals(ErrorCode.TOPIC_NOT_FOUND, error.getErrorCode());
    }

    @Test
    void historySumsUpTheTopic() {
        when(vocabularyRepository.findByTopicIdAndStatusOrderById((short) 4, VocabularyStatus.PUBLISHED))
                .thenReturn(List.of(luggage, ticket, passport, visa));
        when(roundRepository.summarizeWords(List.of(7L), (short) 4, TopicProgressService.NO_CUTOFF)).thenReturn(List.of(
                row(1L, GIVEN_AT, GIVEN_AT, 0), row(2L, GIVEN_AT, GIVEN_AT, 0), row(3L, GIVEN_AT, GIVEN_AT, 0)));
        when(progressRepository.findByStudentIdAndVocabularyIdIn(eq(7L), any())).thenReturn(List.of(
                StudentVocabularyProgress.builder().vocabulary(luggage).status(LearningStatus.MASTERED).build(),
                StudentVocabularyProgress.builder().vocabulary(ticket).status(LearningStatus.MASTERED).build()));
        when(roundRepository.averageScoreInTopic(7L, (short) 4)).thenReturn(82.5);
        when(roundRepository.totalXpInTopic(7L, (short) 4)).thenReturn(140L);
        when(questionRepository.findMostWrongWords(eq(7L), eq((short) 4), any()))
                .thenReturn(List.of(new WrongWordResponse(41L, "itinerary", 3L)));
        when(roundRepository.findHistory(eq(7L), isNull(), eq((short) 4), any())).thenReturn(new PageImpl<>(List.of(
                MinigameRound.builder().id(11L).topic(topic).vocabulary(word(41L, "itinerary"))
                        .status(MinigameRoundStatus.COMPLETED).score((short) 75).build())));

        TopicHistoryResponse history = service.history((short) 4);

        assertThat(history.getTopic().getDone()).isEqualTo(3L);
        assertThat(history.getTopic().getTotal()).isEqualTo(4L);
        assertThat(history.getTopic().getMastered()).isEqualTo(2L);
        assertThat(history.getAverageScore()).isEqualTo(82.5);
        assertThat(history.getTotalXp()).isEqualTo(140L);
        assertThat(history.getFrequentlyWrongWords()).extracting(WrongWordResponse::wrongAnswers).containsExactly(3L);
        assertThat(history.getRecentRounds()).singleElement()
                .satisfies(round -> assertThat(round.getWord()).isEqualTo("itinerary"));
    }

    private static WordRoundSummary row(Long vocabularyId, LocalDateTime completedAfterCutoff,
            LocalDateTime lastCompletedAt, long openRounds) {
        return new WordRoundSummary(7L, vocabularyId, completedAfterCutoff, lastCompletedAt, openRounds);
    }

    private Vocabulary word(Long id, String text) {
        return Vocabulary.builder().id(id).word(text).topic(topic).status(VocabularyStatus.PUBLISHED).build();
    }
}
