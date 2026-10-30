package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.classroom.LearningLogEntryResponse;
import com.example.english_app.entity.adaptive.LearningEvent;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.adaptive.LearningEventRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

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
    private final StudentActivityService activity = mock(StudentActivityService.class);
    private final TeacherLearningLogService service = new TeacherLearningLogService(access, courses, enrollments, events, activity);

    private final Course course = Course.builder().id(1L).name("IELTS 5.0").build();

    @BeforeEach
    void setUp() {
        when(courses.findByTeacherIdOrderByIdAsc(TEACHER)).thenReturn(List.of(course));
        User an = User.builder().id(11L).fullName("An").build();
        when(enrollments.findActiveInCourses(anyCollection()))
                .thenReturn(List.of(CourseStudent.builder().student(an).course(course).joinedAt(LocalDateTime.now()).build()));
        when(activity.titles(any())).thenReturn(new StudentActivityService.Titles(null, Map.of(), Map.of(), Map.of()));
    }

    @Test
    void listsTheStudyEventsOfTheTeachersStudentsWithTheirCourse() {
        LearningEvent event = LearningEvent.builder().studentId(11L).eventType(LearningEventType.SKILL_EXERCISE_COMPLETED)
                .score((short) 80).durationSeconds(300).occurredAt(TODAY.atTime(9, 0)).build();
        when(events.findLog(anyCollection(), anyCollection(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(event), PageRequest.of(0, 20), 1));

        PageResponse<LearningLogEntryResponse> page = service.log(TEACHER, null, null, null, null, null, 0, 20, TODAY);

        assertThat(page.getContent()).hasSize(1);
        LearningLogEntryResponse entry = page.getContent().get(0);
        assertThat(entry.studentName()).isEqualTo("An");
        assertThat(entry.courseName()).isEqualTo("IELTS 5.0");
        assertThat(entry.type()).isEqualTo("SKILL_EXERCISE_COMPLETED");
        verify(events).findLog(eq(java.util.Set.of(11L)), eq(TeacherLearningLogService.STUDY_TYPES),
                eq(TODAY.minusDays(6).atStartOfDay()), eq(TODAY.plusDays(1).atStartOfDay()), any());
    }

    @Test
    void aStudentACourseOrAKindOutsideTheScopeGivesAnEmptyPage() {
        assertThat(service.log(TEACHER, null, 99L, null, null, null, 0, 20, TODAY).getContent()).isEmpty();
        assertThat(service.log(TEACHER, 2L, null, null, null, null, 0, 20, TODAY).getContent()).isEmpty();
        assertThat(service.log(TEACHER, null, null, LearningEventType.ROADMAP_GENERATED, null, null, 0, 20, TODAY).getContent()).isEmpty();
        verify(events, never()).findLog(anyCollection(), anyCollection(), any(), any(), any());
    }
}
