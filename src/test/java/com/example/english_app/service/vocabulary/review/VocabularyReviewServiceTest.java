package com.example.english_app.service.vocabulary.review;

import com.example.english_app.config.AdaptiveFsrsProperties;
import com.example.english_app.config.AdaptiveReviewProperties;
import com.example.english_app.dto.request.vocabularyreview.VocabularyReviewAnswerRequest;
import com.example.english_app.dto.response.vocabularyreview.VocabularyReviewAnswerResponse;
import com.example.english_app.dto.response.vocabularyreview.VocabularyReviewSessionResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.FsrsState;
import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.ReviewRating;
import com.example.english_app.entity.enums.VocabularyExerciseGroup;
import com.example.english_app.entity.enums.VocabularyReviewMode;
import com.example.english_app.entity.enums.VocabularyReviewStatus;
import com.example.english_app.entity.enums.VocabularyStatus;
import com.example.english_app.entity.gamification.StudentStat;
import com.example.english_app.entity.user.User;
import com.example.english_app.entity.vocabulary.StudentVocabularyProgress;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.entity.vocabulary.VocabularyReviewAnswer;
import com.example.english_app.entity.vocabulary.VocabularyReviewSession;
import com.example.english_app.entity.vocabulary.VocabularyReviewWord;
import com.example.english_app.exception.AppException;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.repository.vocabulary.VocabularyReviewAnswerRepository;
import com.example.english_app.repository.vocabulary.VocabularyReviewSessionRepository;
import com.example.english_app.repository.vocabulary.VocabularyReviewWordRepository;
import com.example.english_app.service.adaptive.event.LearningActivityEvents;
import com.example.english_app.service.adaptive.model.WordMemory;
import com.example.english_app.service.course.CourseContentAccess;
import com.example.english_app.service.gamification.MinigameQuestions;
import com.example.english_app.service.gamification.XpLedgerService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The session flow over in-memory repositories: plan, grade, merge, FSRS once per word, retry, summary. */
class VocabularyReviewServiceTest {

    private static final Topic TOPIC = Topic.builder().id((short) 1).build();
    private static final String[] WORDS = {"decision", "journey", "harvest", "library", "weather"};

    private final User student = User.builder().id(7L).email("student@example.test").build();
    private final List<Vocabulary> vocabulary = new ArrayList<>();
    private final Map<Long, StudentVocabularyProgress> progress = new HashMap<>();
    private final Map<Long, VocabularyReviewSession> sessions = new HashMap<>();
    private final List<VocabularyReviewWord> words = new ArrayList<>();
    private final List<VocabularyReviewAnswer> answers = new ArrayList<>();
    private final AtomicLong ids = new AtomicLong();

    private final StudentVocabularyProgressRepository progressRepository = mock(StudentVocabularyProgressRepository.class);
    private final VocabularyRepository vocabularyRepository = mock(VocabularyRepository.class);
    private final XpLedgerService xpLedger = mock(XpLedgerService.class);
    private final LearningActivityEvents events = mock(LearningActivityEvents.class);
    private VocabularyReviewService service;

    @BeforeEach
    void setUp() {
        for (int i = 0; i < WORDS.length; i++) {
            vocabulary.add(Vocabulary.builder().id(i + 1L).topic(TOPIC).word(WORDS[i]).ipaTranscription("/x/")
                    .cefrLevel(CefrLevel.A2).definitionVi("nghia so " + i).audioUsUrl("https://a/" + i)
                    .exampleSentencesJson("[{\"sentence\":\"The " + WORDS[i] + " was long.\"}]")
                    .status(VocabularyStatus.PUBLISHED).build());
        }
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(student.getEmail(), null));

        UserRepository users = mock(UserRepository.class);
        when(users.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        StudentStatRepository stats = mock(StudentStatRepository.class);
        when(stats.findByStudentId(7L)).thenReturn(Optional.of(StudentStat.builder().student(student).build()));
        when(vocabularyRepository.findById(anyLong())).thenAnswer(call -> vocabulary.stream()
                .filter(v -> v.getId().equals(call.getArgument(0))).findFirst());
        when(vocabularyRepository.findDistractorsInTopic(any(), anyLong(), any())).thenAnswer(call ->
                vocabulary.stream().filter(v -> !v.getId().equals(call.getArgument(1))).toList());
        when(progressRepository.findDueReviews(eq(7L), any(), any(), any(), any())).thenAnswer(call ->
                new PageImpl<>(List.copyOf(progress.values())));
        when(progressRepository.findByStudentIdAndVocabularyId(eq(7L), anyLong())).thenAnswer(call ->
                Optional.ofNullable(progress.get((Long) call.getArgument(1))));
        when(progressRepository.findByStudentIdAndVocabularyIdIn(eq(7L), any())).thenAnswer(call ->
                List.copyOf(progress.values()));
        when(progressRepository.save(any())).thenAnswer(call -> {
            StudentVocabularyProgress saved = call.getArgument(0);
            progress.put(saved.getVocabulary().getId(), saved);
            return saved;
        });

        VocabularyReviewSessionRepository sessionRepository = mock(VocabularyReviewSessionRepository.class);
        when(sessionRepository.save(any())).thenAnswer(call -> {
            VocabularyReviewSession session = call.getArgument(0);
            if (session.getId() == null) session.setId(ids.incrementAndGet());
            sessions.put(session.getId(), session);
            return session;
        });
        when(sessionRepository.findByIdAndStudentIdForUpdate(anyLong(), eq(7L)))
                .thenAnswer(call -> Optional.ofNullable(sessions.get((Long) call.getArgument(0))));
        when(sessionRepository.findByIdAndStudentId(anyLong(), eq(7L)))
                .thenAnswer(call -> Optional.ofNullable(sessions.get((Long) call.getArgument(0))));
        when(sessionRepository.findFirstByStudentIdAndModeAndStatusOrderByStartedAtDesc(eq(7L), any(), any()))
                .thenAnswer(call -> sessions.values().stream()
                        .filter(s -> s.getMode() == call.getArgument(1) && s.getStatus() == call.getArgument(2))
                        .findFirst());

        VocabularyReviewWordRepository wordRepository = mock(VocabularyReviewWordRepository.class);
        when(wordRepository.save(any())).thenAnswer(call -> {
            VocabularyReviewWord word = call.getArgument(0);
            if (word.getId() == null) {
                word.setId(ids.incrementAndGet());
                words.add(word);
            }
            return word;
        });
        when(wordRepository.findBySessionIdOrderById(anyLong())).thenAnswer(call -> words.stream()
                .filter(w -> w.getSessionId().equals(call.getArgument(0))).toList());

        VocabularyReviewAnswerRepository answerRepository = mock(VocabularyReviewAnswerRepository.class);
        when(answerRepository.saveAll(any())).thenAnswer(call -> {
            Iterable<VocabularyReviewAnswer> rows = call.getArgument(0);
            rows.forEach(row -> {
                if (row.getId() == null) {
                    row.setId(ids.incrementAndGet());
                    answers.add(row);
                }
            });
            return rows;
        });
        when(answerRepository.findByReviewWordSessionIdOrderByPositionAscIdAsc(anyLong())).thenAnswer(call -> answers.stream()
                .filter(a -> a.getReviewWord().getSessionId().equals(call.getArgument(0)))
                .sorted(Comparator.comparing(VocabularyReviewAnswer::getPosition)
                        .thenComparing(VocabularyReviewAnswer::getId))
                .toList());

        CourseContentAccess access = mock(CourseContentAccess.class);
        when(access.usable(any(), any(), any(), any())).thenReturn(true);

        AdaptiveReviewProperties properties = new AdaptiveReviewProperties();
        ObjectMapper mapper = new ObjectMapper();
        VocabularyExercises exercises = new VocabularyExercises(new MinigameQuestions(vocabularyRepository, mapper),
                mapper);
        service = new VocabularyReviewService(sessionRepository, wordRepository, answerRepository, progressRepository,
                vocabularyRepository, users, stats, new VocabularyReviewPlanner(exercises, properties), exercises,
                new WordMemory(new AdaptiveFsrsProperties(), properties), properties, access, xpLedger, events);
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aWellRememberedWordGetsOneTypedExerciseAndItsScheduleMovesOnce() {
        StudentVocabularyProgress word = reviewing(vocabulary.get(0));

        VocabularyReviewSessionResponse session = service.start(null);

        assertThat(session.exercises()).hasSize(1);
        VocabularyReviewSessionResponse.Exercise exercise = session.exercises().get(0);
        assertThat(exercise.exerciseGroup()).isEqualTo(VocabularyExerciseGroup.PRODUCTION);
        assertThat(exercise.result()).isNull();
        assertThat(exercise.question().toString()).doesNotContain("decision");
        LocalDateTime before = word.getNextReviewAt();

        VocabularyReviewAnswerResponse result = service.answer(session.id(), 1,
                new VocabularyReviewAnswerRequest("Decision", null, 2500));

        assertThat(result.correct()).isTrue();
        assertThat(result.rating()).isEqualTo(ReviewRating.GOOD);
        assertThat(result.xpEarned()).isEqualTo(4);
        assertThat(result.nextPosition()).isNull();
        assertThat(result.wordResults()).singleElement().satisfies(w -> {
            assertThat(w.rating()).isEqualTo(ReviewRating.GOOD);
            assertThat(w.stabilityDays()).isGreaterThan(BigDecimal.TEN);
        });
        assertThat(word.getNextReviewAt()).isAfter(before);
        assertThat(word.getTypedCorrectCount()).isEqualTo((short) 1);
        verify(events).vocabularyReviewed(eq(7L), any(), eq(1L), eq((short) 1), eq(ReviewRating.GOOD));

        VocabularyReviewAnswerResponse retried = service.answer(session.id(), 1,
                new VocabularyReviewAnswerRequest("whatever", null, 2500));
        assertThat(retried.correct()).isTrue();
        verify(xpLedger, times(1)).award(7L, 4);

        var summary = service.complete(session.id());
        assertThat(summary.status()).isEqualTo(VocabularyReviewStatus.COMPLETED);
        assertThat(summary.rememberedWords()).isEqualTo(1);
        assertThat(summary.unfinishedWords()).isZero();
    }

    @Test
    void aWeakWordIsUpdatedOnlyAfterItsLastExerciseAndOnlyTheCurrentExerciseCanBeAnswered() {
        StudentVocabularyProgress weak = reviewing(vocabulary.get(1));
        weak.setLastReviewAt(LocalDateTime.now().minusDays(60));
        weak.setFsrsStability(BigDecimal.valueOf(2));

        VocabularyReviewSessionResponse session = service.start(null);
        assertThat(session.exercises()).hasSize(3);
        assertThatThrownBy(() -> service.answer(session.id(), 2, new VocabularyReviewAnswerRequest("x", null, null)))
                .isInstanceOf(AppException.class);

        VocabularyReviewAnswerResponse first = service.answer(session.id(), 1,
                new VocabularyReviewAnswerRequest("Z", null, null));
        assertThat(first.correct()).isFalse();
        assertThat(first.wordResults()).isEmpty();
        verify(events, never()).vocabularyReviewed(any(), any(), any(), any(), any());

        service.answer(session.id(), 2, new VocabularyReviewAnswerRequest("journey", null, null));
        VocabularyReviewAnswerResponse last = service.answer(session.id(), 3,
                new VocabularyReviewAnswerRequest("journey", null, null));

        assertThat(last.rating()).isEqualTo(ReviewRating.HARD);
        assertThat(last.wordResults()).singleElement()
                .satisfies(w -> assertThat(w.rating()).isEqualTo(ReviewRating.AGAIN));
        assertThat(weak.getStatus()).isEqualTo(LearningStatus.LEARNING);
        assertThat(weak.getFsrsState()).isEqualTo(FsrsState.RELEARNING);
        verify(events, times(1)).vocabularyReviewed(any(), any(), any(), any(), eq(ReviewRating.AGAIN));
    }

    @Test
    void knowingANewWordIsCheckedByTypingItWithoutHint() {
        VocabularyReviewSessionResponse session = service.knownCheck(3L);

        assertThat(session.mode()).isEqualTo(VocabularyReviewMode.KNOWN_CHECK);
        assertThat(session.exercises()).singleElement().satisfies(e -> {
            assertThat(e.hintProvided()).isFalse();
            assertThat(e.hintAvailable()).isFalse();
        });

        VocabularyReviewAnswerResponse result = service.answer(session.id(), 1,
                new VocabularyReviewAnswerRequest("harvest", null, null));

        assertThat(result.rating()).isEqualTo(ReviewRating.EASY);
        StudentVocabularyProgress started = progress.get(3L);
        assertThat(started.getStatus()).isEqualTo(LearningStatus.REVIEWING);
        assertThat(started.getTypedCorrectCount()).isEqualTo((short) 1);
        assertThatThrownBy(() -> service.knownCheck(3L)).isInstanceOf(AppException.class);
        verify(xpLedger).award(eq(7L), anyInt());
    }

    private StudentVocabularyProgress reviewing(Vocabulary word) {
        StudentVocabularyProgress p = StudentVocabularyProgress.builder()
                .student(student)
                .vocabulary(word)
                .status(LearningStatus.REVIEWING)
                .fsrsStability(BigDecimal.valueOf(10))
                .fsrsDifficulty(BigDecimal.valueOf(5))
                .fsrsState(FsrsState.REVIEW)
                .lastReviewAt(LocalDateTime.now().minusDays(1))
                .nextReviewAt(LocalDateTime.now().minusHours(1))
                .build();
        progress.put(word.getId(), p);
        return p;
    }
}
