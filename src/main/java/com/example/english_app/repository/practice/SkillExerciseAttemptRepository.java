package com.example.english_app.repository.practice;

import com.example.english_app.entity.enums.ExerciseAttemptStatus;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.practice.SkillExerciseAttempt;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface SkillExerciseAttemptRepository extends JpaRepository<SkillExerciseAttempt, Long> {

    String SUBMITTED = "com.example.english_app.entity.enums.ExerciseAttemptStatus.SUBMITTED";
    String IN_PROGRESS = "com.example.english_app.entity.enums.ExerciseAttemptStatus.IN_PROGRESS";

    /** The student's open attempt at the exercise; at most one exists (unique index uk_skill_attempt_open). */
    Optional<SkillExerciseAttempt> findByExerciseIdAndStudentIdAndStatus(Long exerciseId, Long studentId,
            ExerciseAttemptStatus status);

    long countByExerciseIdAndStudentIdAndStatus(Long exerciseId, Long studentId, ExerciseAttemptStatus status);

    boolean existsByExerciseIdAndStudentIdAndStatusAndSubmittedAtAfter(Long exerciseId, Long studentId,
            ExerciseAttemptStatus status, LocalDateTime after);

    boolean existsByStudentIdAndStatusAndSubmittedAtGreaterThanEqual(Long studentId, ExerciseAttemptStatus status,
            LocalDateTime since);

    /** Locks only the attempt row: the exercise is shared by every student and must not be locked with it. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from SkillExerciseAttempt a where a.id = :id and a.student.id = :studentId")
    Optional<SkillExerciseAttempt> findByIdAndStudentIdForUpdate(@Param("id") Long id,
            @Param("studentId") Long studentId);

    @EntityGraph(attributePaths = "exercise")
    Optional<SkillExerciseAttempt> findByIdAndStudentIdAndStatus(Long id, Long studentId,
            ExerciseAttemptStatus status);

    /** The student's submitted attempts, newest first, optionally of one skill. */
    @EntityGraph(attributePaths = "exercise")
    @Query("select a from SkillExerciseAttempt a where a.student.id = :studentId and a.status = " + SUBMITTED + " " +
           "and (:skill is null or a.exercise.skill = :skill) order by a.submittedAt desc, a.id desc")
    Page<SkillExerciseAttempt> findHistory(@Param("studentId") Long studentId, @Param("skill") PracticeSkill skill,
            Pageable pageable);

    /** Best score, number of submissions and latest submission of the student for one exercise. */
    record ExerciseStats(Long exerciseId, Short bestScore, Long submittedCount, LocalDateTime lastSubmittedAt) {
    }

    @Query("select new com.example.english_app.repository.practice.SkillExerciseAttemptRepository$ExerciseStats(" +
           "a.exercise.id, max(a.score), count(a), max(a.submittedAt)) " +
           "from SkillExerciseAttempt a where a.student.id = :studentId and a.exercise.id in :exerciseIds " +
           "and a.status = " + SUBMITTED + " group by a.exercise.id")
    List<ExerciseStats> statsByExercise(@Param("studentId") Long studentId,
            @Param("exerciseIds") Collection<Long> exerciseIds);

    /** A student's submitted attempts summed up per skill. */
    record SkillStats(PracticeSkill skill, Long attemptCount, Long exerciseCount, Double averageScore,
            LocalDateTime lastSubmittedAt) {
    }

    @Query("select new com.example.english_app.repository.practice.SkillExerciseAttemptRepository$SkillStats(" +
           "e.skill, count(a), count(distinct e.id), avg(a.score), max(a.submittedAt)) " +
           "from SkillExerciseAttempt a join a.exercise e where a.student.id = :studentId " +
           "and a.status = " + SUBMITTED + " group by e.skill")
    List<SkillStats> statsBySkill(@Param("studentId") Long studentId);

    /** Attempts left open since before {@code cutoff}; never graded, so nothing else points at them. */
    @Modifying
    @Query("delete from SkillExerciseAttempt a where a.status = " + IN_PROGRESS + " and a.startedAt < :cutoff")
    int deleteOpenStartedBefore(@Param("cutoff") LocalDateTime cutoff);
}
