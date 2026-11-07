package com.example.english_app.service.practice;

import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.practice.SkillExerciseAttemptSummaryResponse;
import com.example.english_app.dto.response.practice.SkillExerciseResultResponse;
import com.example.english_app.dto.response.practice.SkillExerciseSummaryResponse;
import com.example.english_app.dto.response.practice.StudentSkillPracticeResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ExerciseAttemptStatus;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.practice.SkillExerciseAttemptRepository;
import com.example.english_app.repository.practice.SkillExerciseAttemptRepository.SkillStats;
import com.example.english_app.repository.practice.SkillExerciseRepository;
import com.example.english_app.service.classroom.CourseAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Skill exercises seen by a teacher: the published ones to pick from when assigning, and the reading, listening
 * and grammar tab of a student's profile (same access as the other tabs: a student active in one of the teacher's
 * courses, or any student for an admin).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SkillPracticeTeacherService {

    private final SkillExerciseRepository exerciseRepository;
    private final SkillExerciseAttemptRepository attemptRepository;
    private final SkillExerciseService skillExerciseService;
    private final CourseAccessService courseAccessService;

    /**
     * Published exercises a teacher can assign, by level (A1 first), newest first within a level; optionally those
     * whose title contains {@code keyword}.
     */
    public PageResponse<SkillExerciseSummaryResponse> catalog(PracticeSkill skill, CefrLevel cefr, Short topicId,
            Short grammarPointId, String keyword, int page, int size) {
        return SkillExerciseService.page(exerciseRepository
                .findPublished(skill, cefr, topicId, grammarPointId, SkillExerciseService.keyword(keyword), null,
                        false, PageRequest.of(page, size))
                .map(exercise -> SkillExerciseSummaryResponse.of(exercise).build()));
    }

    public StudentSkillPracticeResponse overview(Long actorId, Long studentId) {
        courseAccessService.requireStudentViewer(actorId, studentId);
        Map<PracticeSkill, SkillStats> stats = attemptRepository.statsBySkill(studentId).stream()
                .collect(Collectors.toMap(SkillStats::skill, Function.identity()));
        return StudentSkillPracticeResponse.builder()
                .skills(Arrays.stream(PracticeSkill.values()).map(skill -> {
                    SkillStats stat = stats.get(skill);
                    return StudentSkillPracticeResponse.Skill.builder()
                            .skill(skill)
                            .attemptCount(stat == null ? 0 : stat.attemptCount())
                            .exerciseCount(stat == null ? 0 : stat.exerciseCount())
                            .averageScore(stat == null || stat.averageScore() == null ? null
                                    : (int) Math.round(stat.averageScore()))
                            .lastSubmittedAt(stat == null ? null : stat.lastSubmittedAt())
                            .build();
                }).toList())
                .build();
    }

    public PageResponse<SkillExerciseAttemptSummaryResponse> attempts(Long actorId, Long studentId,
            PracticeSkill skill, int page, int size) {
        courseAccessService.requireStudentViewer(actorId, studentId);
        return skillExerciseService.history(studentId, skill, page, size);
    }

    /** One submitted attempt of the student, question by question. */
    public SkillExerciseResultResponse attempt(Long actorId, Long studentId, Long attemptId) {
        courseAccessService.requireStudentViewer(actorId, studentId);
        return attemptRepository.findByIdAndStudentIdAndStatus(attemptId, studentId, ExerciseAttemptStatus.SUBMITTED)
                .flatMap(attempt -> skillExerciseService.submittedResult(attempt.getId()))
                .orElseThrow(() -> ErrorCode.ATTEMPT_NOT_FOUND.toException());
    }
}
