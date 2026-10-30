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

    /** The student's first attempt at the exercise submitted after {@code after}: the one an assignment counts. */
    Optional<SkillExerciseAttempt> findFirstByExerciseIdAndStudentIdAndStatusAndSubmittedAtAfterOrderBySubmittedAtAscIdAsc(
            Long exerciseId, Long studentId, ExerciseAttemptStatus status, LocalDateTime after);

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

    /**
     * Checks which of the given exercise IDs (lineage roots) have been completed (SUBMITTED) by the student,
     * either on the exercise version itself or on any newer descendant version.
     */
    @Query(value = """
            WITH RECURSIVE lineage AS (
                SELECT se.id AS current_id, se.id AS root_id
                FROM skill_exercises se
                WHERE se.id IN (:exerciseIds)
                UNION ALL
                SELECT child.id AS current_id, l.root_id
                FROM skill_exercises child
                JOIN lineage l ON child.previous_version_id = l.current_id
            )
            SELECT DISTINCT l.root_id
            FROM lineage l
            JOIN skill_exercise_attempts a ON a.exercise_id = l.current_id
            WHERE a.student_id = :studentId AND a.status = 'SUBMITTED'
            """, nativeQuery = true)
    List<Long> findSubmittedLineageRootIds(
            @Param("studentId") Long studentId,
            @Param("exerciseIds") Collection<Long> exerciseIds);

    /**
     * Every skill exercise the student has submitted, plus the newer versions of those exercises, so a new roadmap
     * does not hand back the same exercise under a new version.
     */
    @Query(value = """
            WITH RECURSIVE done AS (
                SELECT DISTINCT a.exercise_id AS id
                FROM skill_exercise_attempts a
                WHERE a.student_id = :studentId AND a.status = 'SUBMITTED'
                UNION
                SELECT child.id
                FROM skill_exercises child
                JOIN done d ON child.previous_version_id = d.id
            )
            SELECT id FROM done
            """, nativeQuery = true)
    List<Long> findSubmittedExerciseIdsWithNewerVersions(@Param("studentId") Long studentId);

    /** Submitted practice per skill in a time window: average score and attempts (end-of-roadmap report). */
    @Query("""
            SELECT e.skill AS skill, AVG(a.score) AS averageScore, COUNT(a.id) AS attempts
            FROM SkillExerciseAttempt a JOIN a.exercise e
            WHERE a.student.id = :studentId
              AND a.status = com.example.english_app.entity.enums.ExerciseAttemptStatus.SUBMITTED
              AND a.submittedAt >= :from AND a.submittedAt < :to
            GROUP BY e.skill
            """)
    List<SkillPracticeStat> summarizeSubmittedBySkill(
            @Param("studentId") Long studentId,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to);

    interface SkillPracticeStat {
        PracticeSkill getSkill();

        Double getAverageScore();

        Long getAttempts();
    }
}
