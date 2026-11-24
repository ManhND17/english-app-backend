package com.example.english_app.service.gamification;

import com.example.english_app.dto.response.ActiveAssignmentResponse;
import com.example.english_app.dto.response.MinigameRoundResponse;
import com.example.english_app.dto.response.TopicHistoryResponse;
import com.example.english_app.dto.response.TopicProgressResponse;
import com.example.english_app.dto.response.WordListResponse;
import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.VocabularyStatus;
import com.example.english_app.entity.enums.WordStatus;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.user.User;
import com.example.english_app.entity.vocabulary.MinigameRound;
import com.example.english_app.entity.vocabulary.StudentVocabularyProgress;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.gamification.MinigameRoundQuestionRepository;
import com.example.english_app.repository.gamification.MinigameRoundRepository;
import com.example.english_app.repository.gamification.MinigameRoundRepository.WordRoundSummary;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static com.example.english_app.constant.MinigameConstants.HISTORY_RECENT_ROUNDS;
import static com.example.english_app.constant.MinigameConstants.HISTORY_WRONG_WORDS;
import com.example.english_app.service.subscription.PlanAccessService;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.service.classroom.CourseContentAccess;

/**
 * A student's progress in a topic: the word list with each word's status, the counts, and the topic history.
 * Word statuses are computed from the rounds each time: free play counts every completed round, an assignment
 * counts only rounds completed after it was given (its cutoff).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TopicProgressService {

    /** Cutoff of free play: earlier than any round, so every completion counts. */
    static final LocalDateTime NO_CUTOFF = LocalDateTime.of(2000, 1, 1, 0, 0);
    /** Words still to play come first. */
    private static final List<WordStatus> PLAY_ORDER =
            List.of(WordStatus.IN_PROGRESS, WordStatus.REPLAY_NEEDED, WordStatus.NOT_STARTED, WordStatus.COMPLETED);

    private final TopicRepository topicRepository;
    private final VocabularyRepository vocabularyRepository;
    private final MinigameRoundRepository roundRepository;
    private final MinigameRoundQuestionRepository questionRepository;
    private final StudentVocabularyProgressRepository progressRepository;
    private final UserRepository userRepository;
    private final AssignmentRepository assignmentRepository;
    private final MinigameQuestions minigameQuestions;
    private final PlanAccessService planAccessService;
    private final CourseContentAccess courseContentAccess;

    /** Free play: the topic's words in play with the student's status of each, and its open assignments. */
    public WordListResponse topicWords(Short topicId) {
        Topic topic = activeTopic(topicId);
        Long studentId = currentUser().getId();
        WordListResponse list = wordList(studentId, topic, wordsInPlay(topicId), null);
        list.setActiveAssignments(assignmentRepository.findOpenVocabularyAssignments(studentId, topicId.longValue(),
                        planAccessService.attendablePlans(studentId))
                .stream()
                .map(assignment -> {
                    List<Vocabulary> assigned = assignmentWords(assignment);
                    return ActiveAssignmentResponse.builder()
                            .assignmentId(assignment.getId())
                            .courseId(assignment.getCourse().getId())
                            .title(assignment.getTitle())
                            .done(countCompleted(studentId, topic, assigned, assignment.getContentUpdatedAt()))
                            .total(assigned.size())
                            .build();
                })
                .toList());
        return list;
    }

    /** Words of a vocabulary assignment now: the ones fixed when it was given, minus those no longer in play. */
    public List<Vocabulary> assignmentWords(Assignment assignment) {
        List<Long> ids = assignment.getVocabularyIds();
        return ids == null || ids.isEmpty() ? List.of()
                : vocabularyRepository.findByIdInAndStatusOrderById(ids, VocabularyStatus.PUBLISHED).stream()
                        .filter(this::playable)
                        .toList();
    }

    public TopicHistoryResponse history(Short topicId) {
        Topic topic = activeTopic(topicId);
        Long studentId = currentUser().getId();
        return TopicHistoryResponse.builder()
                .topic(progress(studentId, topic))
                .averageScore(roundRepository.averageScoreInTopic(studentId, topicId))
                .totalXp(roundRepository.totalXpInTopic(studentId, topicId))
                .frequentlyWrongWords(questionRepository.findMostWrongWords(studentId, topicId,
                        PageRequest.of(0, HISTORY_WRONG_WORDS)))
                .recentRounds(roundRepository.findHistory(studentId, null, topicId,
                                PageRequest.of(0, HISTORY_RECENT_ROUNDS))
                        .map(round -> MinigameRoundResponse.of(round).build()).getContent())
                .build();
    }

    /** Words in play of the topic the student has completed and mastered, out of all of them (free play). */
    public TopicProgressResponse progress(Long studentId, Topic topic) {
        return wordList(studentId, topic, wordsInPlay(topic.getId()), null).getTopic();
    }

    /**
     * The word list of {@code words}; {@code cutoff} is the assignment's given time, or null for free play. The
     * list's {@code activeAssignments} is left empty for the caller to fill.
     */
    public WordListResponse wordList(Long studentId, Topic topic, List<Vocabulary> words, LocalDateTime cutoff) {
        boolean hasCutoff = cutoff != null;
        Map<Long, WordRoundSummary> rounds = summaries(studentId, topic, cutoff);
        List<Long> wordIds = words.stream().map(Vocabulary::getId).toList();
        Map<Long, Short> lastScores = wordIds.isEmpty() ? Map.of() : roundRepository
                .findLatestCompletedRounds(studentId, wordIds).stream()
                .collect(Collectors.toMap(round -> round.getVocabulary().getId(), MinigameRound::getScore,
                        (first, second) -> first));
        Map<Long, LearningStatus> learning = wordIds.isEmpty() ? Map.of() : progressRepository
                .findByStudentIdAndVocabularyIdIn(studentId, wordIds).stream()
                .collect(Collectors.toMap(progress -> progress.getVocabulary().getId(),
                        StudentVocabularyProgress::getStatus));

        List<WordListResponse.Item> items = words.stream()
                .map(word -> {
                    WordRoundSummary row = rounds.get(word.getId());
                    return WordListResponse.Item.builder()
                            .vocabularyId(word.getId())
                            .word(word.getWord())
                            .imageUrl(word.getImageUrl())
                            .status(status(row, hasCutoff))
                            .lastScore(lastScores.get(word.getId()))
                            .lastCompletedAt(row == null ? null : row.lastCompletedAt())
                            .learningStatus(learning.get(word.getId()))
                            .build();
                })
                .sorted(Comparator.comparingInt(item -> PLAY_ORDER.indexOf(item.getStatus())))
                .toList();

        return WordListResponse.builder()
                .topic(TopicProgressResponse.of(topic)
                        .done(count(items, item -> item.getStatus() == WordStatus.COMPLETED))
                        .total((long) items.size())
                        .replayNeeded(hasCutoff ? count(items, item -> item.getStatus() == WordStatus.REPLAY_NEEDED) : null)
                        .mastered(count(items, item -> (item.getLearningStatus() == LearningStatus.MASTERED
                                || item.getLearningStatus() == LearningStatus.PROFICIENT)))
                        .build())
                .activeAssignments(List.of())
                .nextVocabularyId(items.stream()
                        .filter(item -> item.getStatus() != WordStatus.COMPLETED)
                        .map(WordListResponse.Item::getVocabularyId)
                        .findFirst().orElse(null))
                .words(items)
                .build();
    }

    /**
     * Completed after the cutoff counts; an open round is to be continued (it counts once completed); a word completed
     * only before the cutoff must be replayed. Without a cutoff every completion counts, so nothing is to replay.
     */
    public static WordStatus status(WordRoundSummary row, boolean hasCutoff) {
        if (row == null) return WordStatus.NOT_STARTED;
        if (row.completedAfterCutoff() != null) return WordStatus.COMPLETED;
        if (row.openRounds() != null && row.openRounds() > 0) return WordStatus.IN_PROGRESS;
        if (hasCutoff && row.lastCompletedAt() != null) return WordStatus.REPLAY_NEEDED;
        return WordStatus.NOT_STARTED;
    }

    /**
     * Words a round can be played for: published, with the data the four games need. Unplayable words are left out of
     * the lists and counts, so a topic can be finished and the next word can always be started.
     */
    private List<Vocabulary> wordsInPlay(Short topicId) {
        return vocabularyRepository.findByTopicIdAndStatusOrderById(topicId, VocabularyStatus.PUBLISHED).stream()
                .filter(this::playable)
                .toList();
    }

    private boolean playable(Vocabulary word) {
        return minigameQuestions.missingForGames(word).isEmpty();
    }

    private int countCompleted(Long studentId, Topic topic, List<Vocabulary> words, LocalDateTime cutoff) {
        Map<Long, WordRoundSummary> rounds = summaries(studentId, topic, cutoff);
        return (int) words.stream()
                .filter(word -> status(rounds.get(word.getId()), true) == WordStatus.COMPLETED)
                .count();
    }

    /** The student's rounds per word of the topic; a null cutoff (free play) counts every completion. */
    private Map<Long, WordRoundSummary> summaries(Long studentId, Topic topic, LocalDateTime cutoff) {
        return roundRepository.summarizeWords(List.of(studentId), topic.getId(), cutoff == null ? NO_CUTOFF : cutoff)
                .stream()
                .collect(Collectors.toMap(WordRoundSummary::vocabularyId, Function.identity()));
    }

    private static long count(List<WordListResponse.Item> items, Predicate<WordListResponse.Item> test) {
        return items.stream().filter(test).count();
    }

    private Topic activeTopic(Short topicId) {
        Long studentId = courseContentAccess.currentStudentId();
        return topicRepository.findByIdAndIsActiveTrue(topicId)
                // A course-library topic only through an open assignment of the student's course.
                .filter(t -> studentId == null || courseContentAccess.usable(studentId, t.getContentScope(),
                        ModuleType.VOCABULARY, topicId.longValue()))
                .orElseThrow(() -> ErrorCode.TOPIC_NOT_FOUND.toException());
    }

    private User currentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email).orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
    }
}
