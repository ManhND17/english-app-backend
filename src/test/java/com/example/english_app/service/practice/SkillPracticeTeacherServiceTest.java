package com.example.english_app.service.practice;

import com.example.english_app.dto.response.practice.StudentSkillPracticeResponse;
import com.example.english_app.entity.enums.ExerciseAttemptStatus;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.practice.SkillExerciseAttemptRepository;
import com.example.english_app.repository.practice.SkillExerciseAttemptRepository.SkillStats;
import com.example.english_app.repository.practice.SkillExerciseRepository;
import com.example.english_app.service.classroom.CourseAccessService;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Page;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.mockito.ArgumentMatchers;

class SkillPracticeTeacherServiceTest {

    private final SkillExerciseRepository exerciseRepository = mock(SkillExerciseRepository.class);
    private final SkillExerciseAttemptRepository attemptRepository = mock(SkillExerciseAttemptRepository.class);
    private final SkillExerciseService skillExerciseService = mock(SkillExerciseService.class);
    private final CourseAccessService courseAccessService = mock(CourseAccessService.class);
    private final SkillPracticeTeacherService service = new SkillPracticeTeacherService(
            exerciseRepository, attemptRepository, skillExerciseService, courseAccessService);

    @Test
    void overviewListsAllThreeSkillsEvenBeforePractice() {
        LocalDateTime last = LocalDateTime.of(2026, 10, 21, 9, 0);
        when(attemptRepository.statsBySkill(7L)).thenReturn(List.of(
                new SkillStats(PracticeSkill.READING, 5L, 3L, 72.6, last)));

        StudentSkillPracticeResponse overview = service.overview(2L, 7L);

        assertThat(overview.getSkills()).extracting(StudentSkillPracticeResponse.Skill::getSkill)
                .containsExactly(PracticeSkill.READING, PracticeSkill.LISTENING, PracticeSkill.GRAMMAR);
        StudentSkillPracticeResponse.Skill reading = overview.getSkills().get(0);
        assertThat(reading.getAttemptCount()).isEqualTo(5);
        assertThat(reading.getExerciseCount()).isEqualTo(3);
        assertThat(reading.getAverageScore()).isEqualTo(73);
        assertThat(reading.getLastSubmittedAt()).isEqualTo(last);
        StudentSkillPracticeResponse.Skill listening = overview.getSkills().get(1);
        assertThat(listening.getAttemptCount()).isZero();
        assertThat(listening.getAverageScore()).isNull();
    }

    @Test
    void teacherWithoutTheStudentSeesNothing() {
        doThrow(ErrorCode.COURSE_ACCESS_DENIED.toException()).when(courseAccessService).requireStudentViewer(2L, 7L);

        assertThatThrownBy(() -> service.overview(2L, 7L)).isInstanceOf(AppException.class);
        verifyNoInteractions(attemptRepository);
    }

    @Test
    void attemptOfAnotherStudentIsNotFound() {
        when(attemptRepository.findByIdAndStudentIdAndStatus(501L, 7L, ExerciseAttemptStatus.SUBMITTED))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.attempt(2L, 7L, 501L))
                .extracting("errorCode").isEqualTo(ErrorCode.ATTEMPT_NOT_FOUND);
        verifyNoInteractions(skillExerciseService);
    }

    @Test
    void catalogSearchesTheTitleWithATrimmedKeywordAndIgnoresABlankOne() {
        when(exerciseRepository.findPublished(any(), any(), any(), any(), any(), any(), ArgumentMatchers.anyBoolean(), any())).thenReturn(Page.empty());

        service.catalog(PracticeSkill.READING, null, null, null, "  farm  ", 0, 20);
        service.catalog(PracticeSkill.LISTENING, null, null, null, "   ", 0, 20);

        verify(exerciseRepository).findPublished(ArgumentMatchers.eq(PracticeSkill.READING), isNull(), isNull(),
                isNull(), ArgumentMatchers.eq("farm"), isNull(), ArgumentMatchers.eq(false), any());
        verify(exerciseRepository).findPublished(ArgumentMatchers.eq(PracticeSkill.LISTENING), isNull(), isNull(),
                isNull(), isNull(), isNull(), ArgumentMatchers.eq(false), any());
    }
}
