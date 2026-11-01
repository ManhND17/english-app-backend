package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.classroom.LearningLogEntryResponse;
import com.example.english_app.entity.adaptive.LearnerMilestone;
import com.example.english_app.entity.adaptive.LearningEvent;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.AssignmentSubmission;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.enums.AssignmentSubmissionStatus;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.enums.MilestoneType;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.adaptive.LearnerMilestoneRepository;
import com.example.english_app.repository.adaptive.LearningEventRepository;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeacherLearningLogServiceTest {

    private static final long TEACHER = 9L;
    private static final LocalDate TODAY = LocalDate.of(2026, 10, 30);

    private final CourseAccessService access = mock(CourseAccessService.class);
    private final CourseRepository courses = mock(CourseRepository.class);
    private final CourseStudentRepository enrollments = mock(CourseStudentRepository.class);
    private final LearningEventRepository events = mock(LearningEventRepository.class);
    private final LearnerMilestoneRepository milestones = mock(LearnerMilestoneRepository.class);
    private final AssignmentSubmissionRepository submissions = mock(AssignmentSubmissionRepository.class);
    private final AssignmentRepository assignments = mock(AssignmentRepository.class);
    private final StudentActivityService activity = mock(StudentActivityService.class);
    private final TeacherLearningLogService service = new TeacherLearningLogService(access, courses, enrollments, events,
            milestones, submissions, assignments, activity, new ObjectMapper());

    private final Course course = Course.builder().id(1L).name("IELTS 5.0").build();

    @BeforeEach
    void setUp() {
        when(courses.findByTeacherIdOrderByIdAsc(TEACHER)).thenReturn(List.of(course));
        User an = User.builder().id(11L).fullName("An").build();
        when(enrollments.findActiveInCourses(anyCollection()))
                .thenReturn(List.of(CourseStudent.builder().student(an).course(course).joinedAt(LocalDateTime.now()).build()));
        when(activity.titles(any())).thenReturn(new StudentActivityService.Titles(null, Map.of(), Map.of(), Map.of()));
        when(events.findLog(anyCollection(), anyCollection(), any(), any(), any())).thenReturn(Page.empty());
        when(submissions.findLog(anyCollection(), anyCollection(), any(), any(), any())).thenReturn(Page.empty());
        when(milestones.findByStudentIdInAndAchievedAtGreaterThanEqualAndAchievedAtLessThanOrderByAchievedAtDescIdDesc(
                anyCollection(), any(), any(), any())).thenReturn(Page.empty());
    }

    @Test
    void mergesStudySubmissionsAndMilestonesNewestFirst() {
        when(events.findLog(anyCollection(), anyCollection(), any(), any(), any())).thenReturn(new PageImpl<>(List.of(
                LearningEvent.builder().studentId(11L).eventType(LearningEventType.SKILL_EXERCISE_COMPLETED)
                        .score((short) 80).occurredAt(TODAY.atTime(9, 0)).build()), PageRequest.of(0, 20), 1));
        Assignment assignment = Assignment.builder().id(5L).title("Unit 3").course(course).moduleType(ModuleType.READING).build();
        when(submissions.findLog(anyCollection(), anyCollection(), any(), any(), any())).thenReturn(new PageImpl<>(List.of(
                AssignmentSubmission.builder().assignment(assignment).student(User.builder().id(11L).build())
                        .status(AssignmentSubmissionStatus.GRADED).score(BigDecimal.valueOf(72))
                        .submittedAt(TODAY.atTime(10, 0)).build()), PageRequest.of(0, 20), 1));
        when(milestones.findByStudentIdInAndAchievedAtGreaterThanEqualAndAchievedAtLessThanOrderByAchievedAtDescIdDesc(
                anyCollection(), any(), any(), any())).thenReturn(new PageImpl<>(List.of(
                LearnerMilestone.builder().studentId(11L).milestoneType(MilestoneType.STREAK).milestoneKey("STREAK:7")
                        .payload("{\"streak\":7}").achievedAt(TODAY.atTime(8, 0)).build()), PageRequest.of(0, 20), 1));

        PageResponse<LearningLogEntryResponse> page = service.log(TEACHER, null, null, null, null, null, 0, 20, TODAY);

        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getContent()).extracting(LearningLogEntryResponse::type)
                .containsExactly("ASSIGNMENT_SUBMITTED", "SKILL_EXERCISE_COMPLETED", "MILESTONE");
        assertThat(page.getContent().get(0).title()).isEqualTo("Unit 3");
        assertThat(page.getContent().get(0).score()).isEqualTo((short) 72);
        assertThat(page.getContent().get(2).subtype()).isEqualTo("STREAK");
        assertThat(page.getContent().get(2).payload()).containsEntry("streak", 7);
        verify(events).findLog(eq(Set.of(11L)), eq(TeacherLearningLogService.STUDY_TYPES),
                eq(TODAY.minusDays(6).atStartOfDay()), eq(TODAY.plusDays(1).atStartOfDay()), any());
    }

    @Test
    void aKindReadsOnlyItsSource() {
        service.log(TEACHER, null, null, "MILESTONE", null, null, 0, 20, TODAY);

        verify(events, never()).findLog(anyCollection(), anyCollection(), any(), any(), any());
        verify(submissions, never()).findLog(anyCollection(), anyCollection(), any(), any(), any());
    }

    @Test
    void aStudentACourseOrAKindOutsideTheScopeGivesAnEmptyPage() {
        assertThat(service.log(TEACHER, null, 99L, null, null, null, 0, 20, TODAY).getContent()).isEmpty();
        assertThat(service.log(TEACHER, 2L, null, null, null, null, 0, 20, TODAY).getContent()).isEmpty();
        assertThat(service.log(TEACHER, null, null, "ROADMAP_GENERATED", null, null, 0, 20, TODAY).getContent()).isEmpty();
        verify(events, never()).findLog(anyCollection(), anyCollection(), any(), any(), any());
    }
}
