package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.VocabularyAssignmentProgressResponse;
import com.example.english_app.dto.response.WordListResponse;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.AssignmentSubmission;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.enums.AssignmentSubmissionStatus;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.entity.enums.GameType;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.enums.VocabularyStatus;
import com.example.english_app.entity.enums.WordStatus;
import com.example.english_app.entity.user.User;
import com.example.english_app.entity.vocabulary.MinigameRound;
import com.example.english_app.entity.vocabulary.MinigameRoundQuestion;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.gamification.MinigameRoundQuestionRepository;
import com.example.english_app.repository.gamification.MinigameRoundRepository;
import com.example.english_app.repository.gamification.MinigameRoundRepository.WordRoundSummary;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.service.gamification.MinigameQuestions;
import com.example.english_app.service.gamification.TopicProgressService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import com.example.english_app.service.subscription.PlanAccessService;
import org.mockito.Mockito;

class VocabularyAssignmentServiceTest {

    private static final LocalDateTime GIVEN_AT = LocalDateTime.of(2026, 10, 10, 9, 0);

    private final AssignmentRepository assignmentRepository = mock(AssignmentRepository.class);
    private final AssignmentSubmissionRepository submissionRepository = mock(AssignmentSubmissionRepository.class);
    private final CourseStudentRepository courseStudentRepository = mock(CourseStudentRepository.class);
    private final TopicRepository topicRepository = mock(TopicRepository.class);
    private final VocabularyRepository vocabularyRepository = mock(VocabularyRepository.class);
    private final MinigameRoundRepository roundRepository = mock(MinigameRoundRepository.class);
    private final MinigameRoundQuestionRepository questionRepository = mock(MinigameRoundQuestionRepository.class);
    private final MinigameQuestions minigameQuestions = mock(MinigameQuestions.class);
    private final CourseAccessService courseAccessService = mock(CourseAccessService.class);
    private final TopicProgressService topicProgressService = new TopicProgressService(topicRepository,
            vocabularyRepository, roundRepository, questionRepository, mock(StudentVocabularyProgressRepository.class),
            mock(UserRepository.class), assignmentRepository, minigameQuestions,
            mock(PlanAccessService.class), new CourseContentAccess(Mockito.mock(AssignmentRepository.class), Mockito.mock(UserRepository.class)));
    private final VocabularyAssignmentService service = new VocabularyAssignmentService(assignmentRepository,
            submissionRepository, courseStudentRepository, topicRepository, vocabularyRepository, roundRepository,
            questionRepository, topicProgressService, minigameQuestions, courseAccessService,
            new ObjectMapper().registerModule(new JavaTimeModule()));

    private final Course course = Course.builder().id(10L).isActive(true).build();
    private final Topic topic = Topic.builder().id((short) 4).nameEn("Travel").isActive(true).build();
    private final Vocabulary luggage = word(1L, "luggage");
    private final Vocabulary ticket = word(2L, "ticket");
    private final Vocabulary passport = word(3L, "passport");
    private final Vocabulary visa = word(4L, "visa");
    private final Vocabulary hotel = word(5L, "hotel");
    private Assignment assignment;

    @BeforeEach
    void setUp() {
        assignment = Assignment.builder().id(3L).course(course).title("Travel words").moduleType(ModuleType.VOCABULARY)
                .refId(4L).contentUpdatedAt(GIVEN_AT).vocabularyIds(List.of(1L, 2L, 3L, 4L)).build();
        when(assignmentRepository.findById(3L)).thenReturn(Optional.of(assignment));
        when(topicRepository.findById((short) 4)).thenReturn(Optional.of(topic));
        when(minigameQuestions.missingForGames(any())).thenReturn(List.of());
        published(luggage, ticket, passport, visa);
    }

    @Test
    void onlyPlayableWordsAreFixed() {
        when(vocabularyRepository.findByTopicIdAndStatusOrderById((short) 4, VocabularyStatus.PUBLISHED))
                .thenReturn(List.of(luggage, ticket, passport, visa, hotel));
        when(minigameQuestions.missingForGames(hotel)).thenReturn(List.of("ipa"));

        service.fixWords(assignment);

        assertThat(assignment.getVocabularyIds()).containsExactly(1L, 2L, 3L, 4L);
    }

    @Test
    void topicWithFewerThanFourPlayableWordsCannotBeAssigned() {
        when(vocabularyRepository.findByTopicIdAndStatusOrderById((short) 4, VocabularyStatus.PUBLISHED))
                .thenReturn(List.of(luggage, ticket, passport, visa));
        when(minigameQuestions.missingForGames(visa)).thenReturn(List.of("image"));

        AppException error = assertThrows(AppException.class, () -> service.fixWords(assignment));

        assertEquals(ErrorCode.TOPIC_NOT_PLAYABLE, error.getErrorCode());
    }

    @Test
    void studentSeesOnlyTheFixedWordsStillPublishedAndCanSubmitWhenAllAreDone() {
        // hotel was added to the topic later and is not part of the assignment; visa was hidden by the admin.
        published(luggage, ticket, passport);
        summaries(row(1L, GIVEN_AT.plusHours(1), 0), row(2L, GIVEN_AT.plusHours(2), 0), row(3L, GIVEN_AT.plusHours(3), 0));

        WordListResponse list = service.studentProgress(7L, 10L, 3L);

        assertThat(list.getWords()).extracting(WordListResponse.Item::getWord)
                .containsExactlyInAnyOrder("luggage", "ticket", "passport");
        assertThat(list.getTopic().getDone()).isEqualTo(3L);
        assertThat(list.getAssignment().getAvailable()).isTrue();
        assertThat(list.getAssignment().getCanSubmit()).isTrue();
        assertThat(list.getAssignment().getAssignedAt()).isEqualTo(GIVEN_AT);
    }

    @Test
    void wordThatCanNoLongerBePlayedLeavesTheAssignment() {
        when(minigameQuestions.missingForGames(visa)).thenReturn(List.of("EXAMPLE_SENTENCE"));
        summaries(row(1L, GIVEN_AT.plusHours(1), 0), row(2L, GIVEN_AT.plusHours(1), 0), row(3L, GIVEN_AT.plusHours(1), 0));

        WordListResponse list = service.studentProgress(7L, 10L, 3L);

        assertThat(list.getWords()).extracting(WordListResponse.Item::getWord).doesNotContain("visa");
        assertThat(list.getAssignment().getCanSubmit()).isTrue();
    }

    @Test
    void wordsPlayedBeforeTheAssignmentMustBeReplayed() {
        summaries(row(1L, null, 0), row(2L, GIVEN_AT.plusHours(1), 0));

        WordListResponse list = service.studentProgress(7L, 10L, 3L);

        assertThat(list.getWords()).filteredOn(item -> item.getWord().equals("luggage"))
                .extracting(WordListResponse.Item::getStatus).containsExactly(WordStatus.REPLAY_NEEDED);
        assertThat(list.getTopic().getReplayNeeded()).isEqualTo(1L);
        assertThat(list.getAssignment().getCanSubmit()).isFalse();
    }

    @Test
    void gradedAssignmentCannotBeSubmittedAgain() {
        summaries(row(1L, GIVEN_AT.plusHours(1), 0), row(2L, GIVEN_AT.plusHours(1), 0),
                row(3L, GIVEN_AT.plusHours(1), 0), row(4L, GIVEN_AT.plusHours(1), 0));
        when(submissionRepository.findByAssignmentIdAndStudentId(3L, 7L)).thenReturn(Optional.of(
                AssignmentSubmission.builder().status(AssignmentSubmissionStatus.GRADED).build()));

        WordListResponse list = service.studentProgress(7L, 10L, 3L);

        assertThat(list.getAssignment().getCanSubmit()).isFalse();
        assertThat(list.getAssignment().getSubmissionStatus()).isEqualTo(AssignmentSubmissionStatus.GRADED);
    }

    @Test
    void otherAssignmentsAreNotFoundAsWordLists() {
        assignment.setModuleType(ModuleType.PRONUNCIATION);

        AppException error = assertThrows(AppException.class, () -> service.studentProgress(7L, 10L, 3L));

        assertEquals(ErrorCode.ASSIGNMENT_NOT_FOUND, error.getErrorCode());
    }

    @Test
    void teacherSeesStudentsWhoHaveNotSubmittedFirst() {
        when(courseStudentRepository.findWithStudentByCourseIdAndStatus(10L, ClassStudentStatus.ACTIVE)).thenReturn(List.of(
                enrolled(7L, "An"), enrolled(8L, "Binh"), enrolled(9L, "Chi")));
        when(submissionRepository.findByAssignmentId(3L)).thenReturn(List.of(AssignmentSubmission.builder()
                .student(User.builder().id(7L).build()).status(AssignmentSubmissionStatus.SUBMITTED).build()));
        when(roundRepository.summarizeWords(List.of(7L, 8L, 9L), (short) 4, GIVEN_AT)).thenReturn(List.of(
                new WordRoundSummary(7L, 1L, GIVEN_AT.plusHours(1), GIVEN_AT.plusHours(1), 0L),
                new WordRoundSummary(9L, 1L, GIVEN_AT.plusHours(2), GIVEN_AT.plusHours(2), 0L),
                new WordRoundSummary(9L, 2L, GIVEN_AT.plusHours(3), GIVEN_AT.plusHours(3), 0L),
                new WordRoundSummary(8L, 1L, null, GIVEN_AT.minusDays(1), 0L)));

        VocabularyAssignmentProgressResponse progress = service.teacherProgress(1L, 10L, 3L);

        assertThat(progress.getTotal()).isEqualTo(4);
        assertThat(progress.getStudents()).extracting(VocabularyAssignmentProgressResponse.Student::getFullName)
                .containsExactly("Chi", "Binh", "An");
        VocabularyAssignmentProgressResponse.Student chi = progress.getStudents().get(0);
        assertThat(chi.getDone()).isEqualTo(2);
        assertThat(chi.getLastPlayedAt()).isEqualTo(GIVEN_AT.plusHours(3));
        assertThat(progress.getStudents().get(1).getReplayNeeded()).isEqualTo(1);
    }

    @Test
    void submittingWithWordsLeftNamesThem() {
        when(roundRepository.findCompletedAfter(7L, List.of(1L, 2L, 3L, 4L), GIVEN_AT)).thenReturn(List.of(
                round(11L, luggage, 80, GIVEN_AT.plusHours(1)), round(12L, passport, 90, GIVEN_AT.plusHours(1))));

        AppException error = assertThrows(AppException.class, () -> service.snapshot(assignment, 7L, GIVEN_AT.plusDays(1)));

        assertEquals(ErrorCode.VOCABULARY_ASSIGNMENT_INCOMPLETE, error.getErrorCode());
        assertEquals(Map.of("missingVocabularyIds", List.of(2L, 4L)), error.getData());
    }

    @Test
    void inactiveTopicMakesTheAssignmentUnavailable() {
        topic.setIsActive(false);

        AppException error = assertThrows(AppException.class, () -> service.snapshot(assignment, 7L, GIVEN_AT.plusDays(1)));

        assertEquals(ErrorCode.ASSIGNMENT_CONTENT_UNAVAILABLE, error.getErrorCode());
    }

    @Test
    void assignmentWithEveryWordHiddenIsUnavailable() {
        published();

        AppException error = assertThrows(AppException.class, () -> service.snapshot(assignment, 7L, GIVEN_AT.plusDays(1)));

        assertEquals(ErrorCode.ASSIGNMENT_CONTENT_UNAVAILABLE, error.getErrorCode());
    }

    @Test
    void snapshotKeepsTheLatestRoundOfEachWord() {
        MinigameRound latestLuggage = round(13L, luggage, 100, GIVEN_AT.plusHours(5));
        when(roundRepository.findCompletedAfter(7L, List.of(1L, 2L, 3L, 4L), GIVEN_AT)).thenReturn(List.of(
                latestLuggage, round(11L, luggage, 60, GIVEN_AT.plusHours(1)), round(12L, ticket, 80, GIVEN_AT.plusHours(2)),
                round(14L, passport, 70, GIVEN_AT.plusHours(3)), round(15L, visa, 90, GIVEN_AT.plusHours(4))));
        when(questionRepository.findByRoundIdIn(List.of(13L, 12L, 14L, 15L))).thenReturn(List.of(
                MinigameRoundQuestion.builder().round(round(14L, passport, 70, null)).gameType(GameType.WORD_SCRAMBLE)
                        .correct(false).build(),
                MinigameRoundQuestion.builder().round(round(14L, passport, 70, null)).gameType(GameType.LISTEN_CHOOSE)
                        .correct(true).build()));

        JsonNode snapshot = service.snapshot(assignment, 7L, GIVEN_AT.plusDays(1));

        assertThat(snapshot.get("wordCount").asInt()).isEqualTo(4);
        assertThat(snapshot.get("averageScore").asDouble()).isEqualTo(85.0);
        assertThat(snapshot.get("totalDurationSeconds").asInt()).isEqualTo(120);
        JsonNode first = snapshot.get("words").get(0);
        assertThat(first.get("roundId").asLong()).isEqualTo(13L);
        assertThat(first.get("score").asInt()).isEqualTo(100);
        assertThat(first.get("attempts").asInt()).isEqualTo(2);
        assertThat(snapshot.get("words").get(2).get("wrongGameTypes").get(0).asText()).isEqualTo("WORD_SCRAMBLE");
    }

    @Test
    void twoAssignmentsOfTheSameTopicCountFromTheirOwnStart() {
        Assignment later = Assignment.builder().id(5L).course(course).moduleType(ModuleType.VOCABULARY).refId(4L)
                .contentUpdatedAt(GIVEN_AT.plusDays(2)).vocabularyIds(List.of(1L, 2L, 3L, 4L)).build();
        when(assignmentRepository.findById(5L)).thenReturn(Optional.of(later));
        summaries(row(1L, GIVEN_AT.plusHours(1), 0));
        when(roundRepository.summarizeWords(List.of(7L), (short) 4, GIVEN_AT.plusDays(2)))
                .thenReturn(List.of(row(1L, null, 0)));

        assertThat(service.studentProgress(7L, 10L, 3L).getTopic().getDone()).isEqualTo(1L);
        assertThat(service.studentProgress(7L, 10L, 5L).getTopic().getDone()).isZero();
    }

    private void published(Vocabulary... words) {
        List<Vocabulary> list = List.of(words);
        when(vocabularyRepository.findByIdInAndStatusOrderById(any(), any())).thenReturn(new ArrayList<>(list));
    }

    private void summaries(WordRoundSummary... rows) {
        when(roundRepository.summarizeWords(List.of(7L), (short) 4, GIVEN_AT)).thenReturn(List.of(rows));
    }

    private static WordRoundSummary row(Long vocabularyId, LocalDateTime completedAfterCutoff, long openRounds) {
        LocalDateTime last = completedAfterCutoff != null ? completedAfterCutoff : GIVEN_AT.minusDays(1);
        return new WordRoundSummary(7L, vocabularyId, completedAfterCutoff, last, openRounds);
    }

    private static CourseStudent enrolled(Long id, String name) {
        return CourseStudent.builder().student(User.builder().id(id).fullName(name).build()).build();
    }

    private static MinigameRound round(Long id, Vocabulary word, int score, LocalDateTime completedAt) {
        return MinigameRound.builder().id(id).vocabulary(word).score((short) score).durationSeconds(30)
                .completedAt(completedAt).build();
    }

    private Vocabulary word(Long id, String text) {
        return Vocabulary.builder().id(id).word(text).topic(topic).status(VocabularyStatus.PUBLISHED).build();
    }
}
