package com.example.english_app.service.gamification;

import com.example.english_app.config.AdaptiveFsrsProperties;
import com.example.english_app.config.AdaptiveReviewProperties;
import com.example.english_app.service.adaptive.model.WordMemory;
import com.example.english_app.service.systemsetting.DefaultSystemSettings;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.gamification.StudentStat;
import com.example.english_app.entity.user.User;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.classroom.SyllabusItemRepository;
import com.example.english_app.repository.gamification.IdempotencyKeyRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.service.adaptive.event.LearningActivityEvents;
import com.example.english_app.service.vocabulary.VocabularyService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.service.classroom.CourseContentAccess;
import org.mockito.Mockito;

/** Daily mission: new words come from the current syllabus week of EACH course. */
class GameficationServiceTest {

    private final StudentVocabularyProgressRepository progressRepository = mock(StudentVocabularyProgressRepository.class);
    private final VocabularyRepository vocabularyRepository = mock(VocabularyRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final CourseStudentRepository courseStudentRepository = mock(CourseStudentRepository.class);
    private final SyllabusItemRepository syllabusItemRepository = mock(SyllabusItemRepository.class);
    private final StudentStatRepository studentStatRepository = mock(StudentStatRepository.class);
    private final XpLedgerService xpLedger = mock(XpLedgerService.class);
    private final StudentDailyActivityRepository studentDailyActivityRepository = mock(StudentDailyActivityRepository.class);
    private final GameficationService service = new GameficationService(studentStatRepository,
            progressRepository, vocabularyRepository, userRepository, courseStudentRepository, syllabusItemRepository,
            mock(IdempotencyKeyRepository.class), mock(VocabularyService.class), mock(LearningActivityEvents.class),
            studentDailyActivityRepository, new CourseContentAccess(Mockito.mock(AssignmentRepository.class), Mockito.mock(UserRepository.class)), xpLedger,
            DefaultSystemSettings.defaults(), new WordMemory(new AdaptiveFsrsProperties(), new AdaptiveReviewProperties()));

    private final LocalDate today = LocalDate.now(AppTimeZone.ZONE);

    @BeforeEach
    void signIn() {
        ReflectionTestUtils.setField(service, "newWordsLimit", 5);
        ReflectionTestUtils.setField(service, "reviewWordsLimit", 15);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("student@example.com", null, List.of()));
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(User.builder().id(7L).build()));
        when(progressRepository.findVocabulariesToReview(eq(7L), any(), any())).thenReturn(new PageImpl<>(List.of()));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void eachCourseGivesTheTopicsOfItsOwnCurrentWeek() {
        Course startedToday = Course.builder().id(1L).startDate(today).build();          // week 1
        Course startedTwoWeeksAgo = Course.builder().id(2L).startDate(today.minusDays(14)).build(); // week 3
        when(courseStudentRepository.findActiveCoursesByStudentId(7L)).thenReturn(List.of(startedToday, startedTwoWeeksAgo));
        when(syllabusItemRepository.findTopicIdsByCourseAndWeek(1L, (short) 1)).thenReturn(List.of(10L));
        when(syllabusItemRepository.findTopicIdsByCourseAndWeek(2L, (short) 3)).thenReturn(List.of(30L, 10L));
        when(vocabularyRepository.findDeterministicNewVocabularies(any(), eq(7L), any()))
                .thenReturn(List.of(Vocabulary.builder().id(5L).build()));

        assertThat(service.getDailyMission().getNewWords()).hasSize(1);

        verify(syllabusItemRepository).findTopicIdsByCourseAndWeek(1L, (short) 1);
        verify(syllabusItemRepository).findTopicIdsByCourseAndWeek(2L, (short) 3);
        verify(syllabusItemRepository, never()).findTopicIdsByCourseAndWeek(1L, (short) 3);
        verify(syllabusItemRepository, never()).findTopicIdsByCourseAndWeek(2L, (short) 1);
        verify(vocabularyRepository).findDeterministicNewVocabularies(List.of(10L, 30L), 7L, PageRequest.of(0, 5));
    }

    @Test
    void courseWithoutStartDateGivesNoNewWords() {
        when(courseStudentRepository.findActiveCoursesByStudentId(7L)).thenReturn(List.of(Course.builder().id(1L).build()));

        assertThat(service.getDailyMission().getNewWords()).isEmpty();

        verify(vocabularyRepository, never()).findDeterministicNewVocabularies(any(), any(), any());
    }

    @Test
    void progressOfAnotherStudentIsNotFound() {
        when(progressRepository.findByIdAndStudentId(99L, 7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getVocabularyProgress(99L)).isInstanceOfSatisfying(AppException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.VOCABULARY_PROGRESS_NOT_FOUND));
    }

    @Test
    void weekCountsFromTheCourseStart() {
        Course course = Course.builder().startDate(LocalDate.of(2026, 10, 5)).build();

        assertThat(course.weekOn(LocalDate.of(2026, 10, 1))).isEqualTo((short) 1); // before the start
        assertThat(course.weekOn(LocalDate.of(2026, 10, 11))).isEqualTo((short) 1);
        assertThat(course.weekOn(LocalDate.of(2026, 10, 12))).isEqualTo((short) 2);
        assertThat(Course.builder().build().weekOn(LocalDate.of(2026, 10, 12))).isNull();
    }

    @Test
    void getStudentStat_returnsActiveStreakWhenStudiedYesterday() {
        StudentStat stat = StudentStat.builder()
                .currentStreak((short) 5)
                .lastActivityDate(today.minusDays(1))
                .build();
        when(studentStatRepository.findByStudentId(7L)).thenReturn(Optional.of(stat));
        when(studentDailyActivityRepository.sumTotalStudyMinutesByStudentId(7L)).thenReturn(45L);

        var response = service.getStudentStat();
        assertThat(response.getCurrentStreak()).isEqualTo((short) 5);
        assertThat(response.getTotalStudyMinutes()).isEqualTo(45);
    }

    @Test
    void getStudentStat_returnsZeroStreakWhenLastActivityIsBeforeYesterday() {
        StudentStat stat = StudentStat.builder()
                .currentStreak((short) 10)
                .lastActivityDate(today.minusDays(3))
                .build();
        when(studentStatRepository.findByStudentId(7L)).thenReturn(Optional.of(stat));

        assertThat(service.getStudentStat().getCurrentStreak()).isEqualTo((short) 0);
    }
}
