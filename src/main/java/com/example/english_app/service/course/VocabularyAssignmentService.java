package com.example.english_app.service.course;

import com.example.english_app.dto.response.VocabularyAssignmentProgressResponse;
import com.example.english_app.dto.response.WordListResponse;
import com.example.english_app.entity.course.Assignment;
import com.example.english_app.entity.course.AssignmentSubmission;
import com.example.english_app.entity.course.CourseStudent;
import com.example.english_app.entity.enums.AssignmentSubmissionStatus;
import com.example.english_app.entity.enums.CourseStudentStatus;
import com.example.english_app.entity.enums.GameType;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.enums.VocabularyStatus;
import com.example.english_app.entity.enums.WordStatus;
import com.example.english_app.entity.vocabulary.MinigameRound;
import com.example.english_app.entity.vocabulary.MinigameRoundQuestion;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.course.AssignmentRepository;
import com.example.english_app.repository.course.AssignmentSubmissionRepository;
import com.example.english_app.repository.course.CourseStudentRepository;
import com.example.english_app.repository.gamification.MinigameRoundQuestionRepository;
import com.example.english_app.repository.gamification.MinigameRoundRepository;
import com.example.english_app.repository.gamification.MinigameRoundRepository.WordRoundSummary;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.service.gamification.MinigameQuestions;
import com.example.english_app.service.gamification.TopicProgressService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.example.english_app.constant.MinigameConstants.OPTION_KEYS;

/**
 * Vocabulary assignments: the words are fixed when the assignment is given; a word counts once the student completes
 * a round of it after that time; the student can submit when every word counts, and the result is frozen then.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VocabularyAssignmentService {

    private final AssignmentRepository assignmentRepository;
    private final AssignmentSubmissionRepository submissionRepository;
    private final CourseStudentRepository courseStudentRepository;
    private final TopicRepository topicRepository;
    private final VocabularyRepository vocabularyRepository;
    private final MinigameRoundRepository roundRepository;
    private final MinigameRoundQuestionRepository questionRepository;
    private final TopicProgressService topicProgressService;
    private final MinigameQuestions minigameQuestions;
    private final CourseAccessService courseAccessService;
    private final ObjectMapper objectMapper;

    /** Fixes the topic's playable published words on the assignment; a topic needs at least four to be assigned. */
    public void fixWords(Assignment assignment) {
        List<Long> playable = playableWordIds(topicId(assignment));
        if (playable.size() < OPTION_KEYS.size()) {
            throw ErrorCode.TOPIC_NOT_PLAYABLE.toException();
        }
        assignment.setVocabularyIds(playable);
    }

    /** Whether an assignment on the topic can be created, i.e. {@link #fixWords} would accept it. */
    public boolean isPlayable(Short topicId) {
        return playableWordIds(topicId).size() >= OPTION_KEYS.size();
    }

    private List<Long> playableWordIds(Short topicId) {
        return vocabularyRepository.findByTopicIdAndStatusOrderById(topicId, VocabularyStatus.PUBLISHED).stream()
                .filter(word -> minigameQuestions.missingForGames(word).isEmpty())
                .map(Vocabulary::getId)
                .toList();
    }

    /** The assignment's words with the student's status of each, and whether it can be submitted. */
    public WordListResponse studentProgress(Long studentId, Long courseId, Long assignmentId) {
        Assignment assignment = vocabularyAssignment(courseId, assignmentId);
        courseAccessService.requireAlumniViewer(studentId, assignment.getCourse());
        if (!assignment.isOpenAt(LocalDateTime.now())) {
            throw ErrorCode.ASSIGNMENT_NOT_FOUND.toException();
        }
        Topic topic = topic(assignment);
        List<Vocabulary> words = topicProgressService.assignmentWords(assignment);
        WordListResponse list = topicProgressService.wordList(studentId, topic, words, assignment.getContentUpdatedAt());
        AssignmentSubmissionStatus submission = submissionRepository
                .findByAssignmentIdAndStudentId(assignmentId, studentId)
                .map(AssignmentSubmission::getStatus).orElse(null);
        boolean available = available(topic, words);
        list.setAssignment(WordListResponse.Assignment.builder()
                .assignmentId(assignment.getId())
                .title(assignment.getTitle())
                .assignedAt(assignment.getContentUpdatedAt())
                .deadlineAt(assignment.getDeadlineAt())
                .available(available)
                .canSubmit(available && list.getTopic().getDone() == words.size()
                        && submission != AssignmentSubmissionStatus.GRADED)
                .submissionStatus(submission)
                .build());
        return list;
    }

    /** How far each ACTIVE student of the course is: not submitted first, then by words done. */
    public VocabularyAssignmentProgressResponse teacherProgress(Long teacherId, Long courseId, Long assignmentId) {
        Assignment assignment = vocabularyAssignment(courseId, assignmentId);
        courseAccessService.requireCourseTeacher(teacherId, assignment.getCourse());
        List<Vocabulary> words = topicProgressService.assignmentWords(assignment);
        List<CourseStudent> enrolled = courseStudentRepository
                .findWithStudentByCourseIdAndStatus(courseId, CourseStudentStatus.ACTIVE);
        Map<Long, AssignmentSubmissionStatus> submissions = submissionRepository.findByAssignmentId(assignmentId)
                .stream()
                .collect(Collectors.toMap(submission -> submission.getStudent().getId(), AssignmentSubmission::getStatus));
        List<Long> studentIds = enrolled.stream().map(enrollment -> enrollment.getStudent().getId()).toList();
        Map<Long, Map<Long, WordRoundSummary>> rounds = studentIds.isEmpty() ? Map.of() : roundRepository
                .summarizeWords(studentIds, topicId(assignment), assignment.getContentUpdatedAt()).stream()
                .collect(Collectors.groupingBy(WordRoundSummary::studentId,
                        Collectors.toMap(WordRoundSummary::vocabularyId, Function.identity())));

        List<VocabularyAssignmentProgressResponse.Student> students = enrolled.stream()
                .map(enrollment -> {
                    Long studentId = enrollment.getStudent().getId();
                    Map<Long, WordRoundSummary> rows = rounds.getOrDefault(studentId, Map.of());
                    Map<WordStatus, Long> statuses = words.stream().collect(Collectors.groupingBy(
                            word -> TopicProgressService.status(rows.get(word.getId()), true), Collectors.counting()));
                    return VocabularyAssignmentProgressResponse.Student.builder()
                            .studentId(studentId)
                            .fullName(enrollment.getStudent().getFullName())
                            .done(statuses.getOrDefault(WordStatus.COMPLETED, 0L).intValue())
                            .replayNeeded(statuses.getOrDefault(WordStatus.REPLAY_NEEDED, 0L).intValue())
                            .submissionStatus(submissions.get(studentId))
                            .lastPlayedAt(rows.values().stream().map(WordRoundSummary::lastCompletedAt)
                                    .filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(null))
                            .build();
                })
                .sorted(Comparator.comparing((VocabularyAssignmentProgressResponse.Student student) ->
                                student.getSubmissionStatus() != null)
                        .thenComparing(VocabularyAssignmentProgressResponse.Student::getDone, Comparator.reverseOrder()))
                .toList();
        return VocabularyAssignmentProgressResponse.builder()
                .assignmentId(assignmentId)
                .total(words.size())
                .students(students)
                .build();
    }

    /**
     * The result to store on a vocabulary submission, from the latest round of each word completed after the
     * assignment was given. Rejects the submission while the assignment is unavailable or a word is not done yet.
     */
    public JsonNode snapshot(Assignment assignment, Long studentId, LocalDateTime submittedAt) {
        Topic topic = topic(assignment);
        List<Vocabulary> words = topicProgressService.assignmentWords(assignment);
        if (!available(topic, words)) {
            throw ErrorCode.ASSIGNMENT_CONTENT_UNAVAILABLE.toException();
        }
        Map<Long, List<MinigameRound>> rounds = roundRepository
                .findCompletedAfter(studentId, words.stream().map(Vocabulary::getId).toList(),
                        assignment.getContentUpdatedAt()).stream()
                .collect(Collectors.groupingBy(round -> round.getVocabulary().getId(), LinkedHashMap::new,
                        Collectors.toList()));
        List<Long> missing = words.stream().map(Vocabulary::getId).filter(id -> !rounds.containsKey(id)).toList();
        if (!missing.isEmpty()) {
            throw ErrorCode.VOCABULARY_ASSIGNMENT_INCOMPLETE.toException(Map.of("missingVocabularyIds", missing));
        }

        List<MinigameRound> latest = words.stream().map(word -> rounds.get(word.getId()).get(0)).toList();
        Map<Long, List<GameType>> wrongGames = questionRepository
                .findByRoundIdIn(latest.stream().map(MinigameRound::getId).toList()).stream()
                .filter(question -> Boolean.FALSE.equals(question.getCorrect()))
                .collect(Collectors.groupingBy(question -> question.getRound().getId(),
                        Collectors.mapping(MinigameRoundQuestion::getGameType, Collectors.toList())));
        List<WordResult> results = latest.stream()
                .map(round -> new WordResult(round.getVocabulary().getId(), round.getVocabulary().getWord(),
                        round.getId(), round.getScore(), rounds.get(round.getVocabulary().getId()).size(),
                        wrongGames.getOrDefault(round.getId(), List.of()), round.getCompletedAt()))
                .toList();
        double average = latest.stream().mapToInt(round -> round.getScore() == null ? 0 : round.getScore())
                .average().orElse(0);
        return objectMapper.valueToTree(new Snapshot(1, assignment.getContentUpdatedAt(), submittedAt, results.size(),
                Math.round(average * 10) / 10.0, latest.stream().mapToInt(MinigameRound::getDurationSeconds).sum(),
                results));
    }

    /** The word-list assignment of the course; other assignments are not found here. */
    private Assignment vocabularyAssignment(Long courseId, Long assignmentId) {
        Assignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> ErrorCode.ASSIGNMENT_NOT_FOUND.toException());
        if (!assignment.getCourse().getId().equals(courseId) || assignment.getModuleType() != ModuleType.VOCABULARY
                || assignment.getVocabularyIds() == null) {
            throw ErrorCode.ASSIGNMENT_NOT_FOUND.toException();
        }
        return assignment;
    }

    private Topic topic(Assignment assignment) {
        return topicRepository.findById(topicId(assignment)).orElseThrow(() -> ErrorCode.TOPIC_NOT_FOUND.toException());
    }

    private static Short topicId(Assignment assignment) {
        return assignment.getRefId().shortValue();
    }

    /** A word list can be played while its topic is on and at least one of its words is still published. */
    private static boolean available(Topic topic, List<Vocabulary> words) {
        return Boolean.TRUE.equals(topic.getIsActive()) && !words.isEmpty();
    }

    /** Stored as {@code assignment_submissions.result_snapshot}; {@code version} lets the shape change later. */
    record Snapshot(int version, LocalDateTime assignedAt, LocalDateTime submittedAt, int wordCount,
            double averageScore, int totalDurationSeconds, List<WordResult> words) {
    }

    /** One word: its latest round after the assignment was given, how many such rounds, the games answered wrong. */
    record WordResult(Long vocabularyId, String word, Long roundId, Short score, int attempts,
            List<GameType> wrongGameTypes, LocalDateTime completedAt) {
    }
}
