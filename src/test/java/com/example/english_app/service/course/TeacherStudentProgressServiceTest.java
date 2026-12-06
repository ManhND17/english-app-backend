package com.example.english_app.service.course;

import com.example.english_app.dto.response.adaptive.ProgressHistoryResponse;
import com.example.english_app.dto.response.course.TeacherStudentProgressResponse;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.gamification.StudentStat;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.adaptive.learner.LearnerProfileService;
import com.example.english_app.service.adaptive.progress.ProgressHistoryService;
import com.example.english_app.service.adaptive.progress.ProgressSummaryService;
import com.example.english_app.service.onboarding.OnboardingLifecycleService;
import org.junit.jupiter.api.BeforeEach;
import com.example.english_app.dto.response.roadmap.RoadmapProgressResponse;
import com.example.english_app.entity.adaptive.RoadmapVersion;
import com.example.english_app.repository.adaptive.RoadmapVersionRepository;
import com.example.english_app.dto.response.roadmap.RoadmapDayStatus;
import com.example.english_app.service.adaptive.roadmap.RoadmapDayStatusService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import com.example.english_app.config.AppTimeZone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TeacherStudentProgressServiceTest {

    private static final long TEACHER_ID = 1L;
    private static final long STUDENT_ID = 7L;

    @Mock private CourseAccessService courseAccessService;
    @Mock private UserRepository userRepository;
    @Mock private StudentStatRepository studentStatRepository;
    @Mock private OnboardingRepository onboardingRepository;
    @Mock private LearnerProfileService learnerProfileService;
    @Mock private ProgressSummaryService progressSummaryService;
    @Mock private ProgressHistoryService progressHistoryService;
    @Mock private OnboardingLifecycleService onboardingLifecycleService;
    @Mock private RoadmapVersionRepository roadmapVersionRepository;
    @Mock private StudentDailyActivityRepository studentDailyActivityRepository;
    @Mock private RoadmapDayStatusService roadmapDayStatusService;
    @InjectMocks private TeacherStudentProgressService service;

    private final ProgressHistoryResponse history = mock(ProgressHistoryResponse.class);

    @BeforeEach
    void student() {
        lenient().when(userRepository.findById(STUDENT_ID)).thenReturn(Optional.of(
                User.builder().id(STUDENT_ID).role(Role.STUDENT).fullName("Lan").email("lan@x.vn").build()));
        lenient().when(progressHistoryService.history(STUDENT_ID, "30d")).thenReturn(history);
    }

    @Test
    void studentWithoutPlacementOrRoadmapGetsEmptySectionsInsteadOfAnError() {
        when(onboardingRepository.findByStudentId(STUDENT_ID)).thenReturn(Optional.empty());
        when(studentStatRepository.findByStudentId(STUDENT_ID)).thenReturn(Optional.empty());
        when(learnerProfileService.getProfile(STUDENT_ID))
                .thenThrow(new AppException(ErrorCode.PLACEMENT_TEST_INCOMPLETE));
        when(progressSummaryService.summary(STUDENT_ID))
                .thenThrow(new AppException(ErrorCode.PLACEMENT_TEST_INCOMPLETE));

        TeacherStudentProgressResponse response = service.getProgress(TEACHER_ID, STUDENT_ID, "30d");

        assertThat(response.getStudent().getFullName()).isEqualTo("Lan");
        assertThat(response.getProfile()).isNull();
        assertThat(response.getSummary()).isNull();
        assertThat(response.getStats()).isNull();
        assertThat(response.getRoadmap()).isNull();
        assertThat(response.getHistory()).isSameAs(history);
        verify(onboardingLifecycleService, never()).getRoadmapProgress(anyLong());
    }

    @Test
    void includesStreakAndRoadmapWhenTheStudentHasThem() {
        when(onboardingRepository.findByStudentId(STUDENT_ID)).thenReturn(Optional.of(
                StudentOnboarding.builder().roadmapJson("{}").build()));
        when(studentStatRepository.findByStudentId(STUDENT_ID)).thenReturn(Optional.of(
                StudentStat.builder()
                        .totalXp(120)
                        .currentStreak((short) 5)
                        .lastActivityDate(LocalDate.now(AppTimeZone.ZONE))
                        .build()));
        RoadmapProgressResponse roadmap = new RoadmapProgressResponse();
        roadmap.setRoadmapVersion(2);
        when(onboardingLifecycleService.getRoadmapProgress(STUDENT_ID)).thenReturn(roadmap);
        LocalDateTime generatedAt = LocalDateTime.of(2026, 10, 5, 8, 0);
        when(roadmapVersionRepository.findByStudentIdAndRoadmapVersion(STUDENT_ID, 2)).thenReturn(Optional.of(
                RoadmapVersion.builder().generatedAt(generatedAt).build()));
        when(studentDailyActivityRepository.sumTotalStudyMinutesByStudentId(STUDENT_ID)).thenReturn(120L);
        RoadmapDayStatus day = new RoadmapDayStatus(1, 3, generatedAt.toLocalDate(), 2, 2, true);
        when(roadmapDayStatusService.current(STUDENT_ID, roadmap, LocalDate.now(AppTimeZone.ZONE)))
                .thenReturn(Optional.of(day));

        TeacherStudentProgressResponse response = service.getProgress(TEACHER_ID, STUDENT_ID, "30d");

        assertThat(response.getRoadmapDay()).isSameAs(day);
        assertThat(response.getStats().getCurrentStreak()).isEqualTo((short) 5);
        assertThat(response.getStats().getTotalStudyMinutes()).isEqualTo(120);
        assertThat(response.getRoadmap()).isSameAs(roadmap);
        assertThat(response.getRoadmapStartedAt()).isEqualTo(generatedAt);
    }

    @Test
    void resetsStreakToZeroWhenLastActivityIsExpired() {
        when(onboardingRepository.findByStudentId(STUDENT_ID)).thenReturn(Optional.empty());
        when(studentStatRepository.findByStudentId(STUDENT_ID)).thenReturn(Optional.of(
                StudentStat.builder()
                        .totalXp(120)
                        .currentStreak((short) 5)
                        .lastActivityDate(LocalDate.now(AppTimeZone.ZONE).minusDays(2))
                        .build()));

        TeacherStudentProgressResponse response = service.getProgress(TEACHER_ID, STUDENT_ID, "30d");

        assertThat(response.getStats().getCurrentStreak()).isEqualTo((short) 0);
    }

    @Test
    void returnsDefaultStatsWithTotalStudyMinutesWhenStatIsAbsentButActivityExists() {
        when(onboardingRepository.findByStudentId(STUDENT_ID)).thenReturn(Optional.empty());
        when(studentStatRepository.findByStudentId(STUDENT_ID)).thenReturn(Optional.empty());
        when(studentDailyActivityRepository.sumTotalStudyMinutesByStudentId(STUDENT_ID)).thenReturn(45L);

        TeacherStudentProgressResponse response = service.getProgress(TEACHER_ID, STUDENT_ID, "30d");

        assertThat(response.getStats()).isNotNull();
        assertThat(response.getStats().getTotalStudyMinutes()).isEqualTo(45);
        assertThat(response.getStats().getTotalXp()).isEqualTo(0);
        assertThat(response.getStats().getCurrentStreak()).isEqualTo((short) 0);
    }

    @Test
    void unexpectedErrorsAreNotHidden() {
        when(onboardingRepository.findByStudentId(STUDENT_ID)).thenReturn(Optional.empty());
        when(studentStatRepository.findByStudentId(STUDENT_ID)).thenReturn(Optional.empty());
        when(learnerProfileService.getProfile(STUDENT_ID)).thenThrow(new AppException(ErrorCode.SYSTEM_ERROR));

        assertThatThrownBy(() -> service.getProgress(TEACHER_ID, STUDENT_ID, "30d"))
                .isInstanceOf(AppException.class);
    }

    @Test
    void teacherWithoutTheStudentIsRejectedBeforeAnyRead() {
        doThrow(new AppException(ErrorCode.COURSE_ACCESS_DENIED))
                .when(courseAccessService).requireStudentViewer(TEACHER_ID, STUDENT_ID);

        assertThatThrownBy(() -> service.getProgress(TEACHER_ID, STUDENT_ID, "30d"))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.COURSE_ACCESS_DENIED);
        verify(progressSummaryService, never()).summary(any());
    }
}
