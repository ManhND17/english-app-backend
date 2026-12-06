package com.example.english_app.repository.adaptive;

import com.example.english_app.entity.adaptive.RoadmapStageCheckpoint;
import com.example.english_app.entity.enums.RoadmapCheckpointStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface RoadmapStageCheckpointRepository extends JpaRepository<RoadmapStageCheckpoint, Long> {

    @Query("SELECT c.weekNumber AS weekNumber, COUNT(c.id) AS attempts, MAX(c.scorePercent) AS bestScorePercent, "
            + "SUM(CASE WHEN c.status = com.example.english_app.entity.enums.RoadmapCheckpointStatus.PASSED "
            + "THEN 1 ELSE 0 END) AS passedCount "
            + "FROM RoadmapStageCheckpoint c "
            + "WHERE c.studentId = :studentId AND c.roadmapVersion = :roadmapVersion "
            + "AND c.status <> com.example.english_app.entity.enums.RoadmapCheckpointStatus.IN_PROGRESS "
            + "GROUP BY c.weekNumber")
    List<StageSummary> summarize(@Param("studentId") Long studentId, @Param("roadmapVersion") int roadmapVersion);

    Optional<RoadmapStageCheckpoint> findFirstByStudentIdAndRoadmapVersionAndWeekNumberAndStatus(
            Long studentId, Integer roadmapVersion, Integer weekNumber, RoadmapCheckpointStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM RoadmapStageCheckpoint c WHERE c.id = :id AND c.studentId = :studentId")
    Optional<RoadmapStageCheckpoint> findForUpdate(@Param("id") Long id, @Param("studentId") Long studentId);

    boolean existsByStudentIdAndRoadmapVersionAndWeekNumberAndStatus(
            Long studentId, Integer roadmapVersion, Integer weekNumber, RoadmapCheckpointStatus status);

    interface StageSummary {
        Integer getWeekNumber();

        Long getAttempts();

        Integer getBestScorePercent();

        Long getPassedCount();
    }

    @Query(value = """
            SELECT COUNT(*) AS attempts,
                   COUNT(*) FILTER (WHERE status = 'PASSED') AS passed,
                   COUNT(DISTINCT (student_id, roadmap_version, week_number)) AS stages,
                   CAST(AVG(score_percent) AS DOUBLE PRECISION) AS avgScorePercent
            FROM roadmap_stage_checkpoints
            WHERE status <> 'IN_PROGRESS'
              AND CAST(submitted_at AS DATE) BETWEEN :from AND :to
            """, nativeQuery = true)
    CheckpointMetric metric(@Param("from") LocalDate from, @Param("to") LocalDate to);

    interface CheckpointMetric {
        Long getAttempts();

        Long getPassed();

        Long getStages();

        Double getAvgScorePercent();
    }
}
