package com.example.english_app.repository.speaking;

import com.example.english_app.entity.speaking.SpeakingSession;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.time.LocalDateTime;

@Repository
public interface SpeakingSessionRepository extends JpaRepository<SpeakingSession, Long> {
    boolean existsByScenarioId(Integer scenarioId);

    long countByStudentIdAndEndedAtGreaterThanEqual(Long studentId, LocalDateTime since);

    List<SpeakingSession> findTop20ByStudentIdAndStatusInOrderByStartedAtDescIdDesc(
            Long studentId, Collection<String> statuses);

    /** Every session of the student, newest first (teacher's list). */
    @EntityGraph(attributePaths = "scenario")
    Page<SpeakingSession> findByStudentIdOrderByStartedAtDescIdDesc(Long studentId, Pageable pageable);

    /** Sessions of the student in the given statuses (the learner's speaking history). */
    @EntityGraph(attributePaths = "scenario")
    Page<SpeakingSession> findByStudentIdAndStatusIn(Long studentId, Collection<String> statuses, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SpeakingSession s WHERE s.id = :id")
    Optional<SpeakingSession> lockById(@Param("id") Long id);

    @Query("SELECT COUNT(DISTINCT s.scenario.id) FROM SpeakingSession s " +
           "WHERE s.student.id = :studentId " +
           "AND s.status = 'COMPLETED' " +
           "AND s.scenario.id IN :scenarioIds")
    long countCompletedScenarioIds(
            @Param("studentId") Long studentId,
            @Param("scenarioIds") List<Integer> scenarioIds);

    @Query("SELECT DISTINCT s.scenario.id FROM SpeakingSession s " +
           "WHERE s.student.id = :studentId " +
           "AND s.status = 'COMPLETED' " +
           "AND s.scenario.id IN :scenarioIds")
    List<Integer> findCompletedScenarioIds(
            @Param("studentId") Long studentId,
            @Param("scenarioIds") List<Integer> scenarioIds);

    @Query("SELECT DISTINCT s.scenario.id FROM SpeakingSession s " +
           "WHERE s.student.id = :studentId " +
           "AND s.status = 'COMPLETED' " +
           "AND s.scenario.id IN :scenarioIds AND s.endedAt >= :since")
    List<Integer> findCompletedScenarioIdsSince(
            @Param("studentId") Long studentId,
            @Param("scenarioIds") List<Integer> scenarioIds,
            @Param("since") LocalDateTime since);

    @Query("SELECT COUNT(s.id) FROM SpeakingSession s " +
           "WHERE s.student.id = :studentId AND s.status = 'COMPLETED' " +
           "AND s.scenario.id = :scenarioId AND s.endedAt >= :since")
    long countCompletedScenarioSince(
            @Param("studentId") Long studentId,
            @Param("scenarioId") Integer scenarioId,
            @Param("since") LocalDateTime since);
}
