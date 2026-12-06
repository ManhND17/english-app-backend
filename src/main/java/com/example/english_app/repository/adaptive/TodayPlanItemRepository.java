package com.example.english_app.repository.adaptive;

import com.example.english_app.entity.adaptive.TodayPlanItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface TodayPlanItemRepository extends JpaRepository<TodayPlanItem, Long> {

    List<TodayPlanItem> findByPlanIdOrderByPositionAsc(Long planId);

    List<TodayPlanItem> findByPlanIdAndStatusNotOrderByPositionAsc(
            Long planId,
            com.example.english_app.entity.enums.TodayPlanItemStatus status);

    /**
     * How long one roadmap day has been in the student's plans: the first plan date that offered it, and on how
     * many earlier dates the student worked on it. An item carried over to a new date already counts the lessons done
     * before, so only lessons beyond those recorded when it was offered (unitsDoneBefore) count as work that date.
     */
    @Query(value = """
            SELECT MIN(p.plan_date) AS firstPlannedOn,
                   COUNT(DISTINCT p.plan_date) FILTER (
                       WHERE i.completed_units > COALESCE(CAST(i.source_snapshot ->> 'unitsDoneBefore' AS INTEGER), 0)
                         AND p.plan_date < :today) AS workedDays
            FROM today_plan_items i
            JOIN today_plans p ON p.id = i.plan_id
            WHERE p.student_id = :studentId
              AND i.type = 'ROADMAP_MODULE'
              AND i.status <> 'REMOVED'
              AND i.target_json ->> 'roadmapVersion' = CAST(:roadmapVersion AS TEXT)
              AND i.target_json ->> 'week' = CAST(:week AS TEXT)
              AND i.target_json ->> 'day' = CAST(:day AS TEXT)
            """, nativeQuery = true)
    RoadmapDayActivity roadmapDayActivity(
            @Param("studentId") Long studentId,
            @Param("roadmapVersion") int roadmapVersion,
            @Param("week") int week,
            @Param("day") int day,
            @Param("today") LocalDate today);

    interface RoadmapDayActivity {
        LocalDate getFirstPlannedOn();

        Long getWorkedDays();
    }

    /**
     * Per day number of a stage, over the roadmap days first offered in [from, to]: how many were started, finished,
     * finished on the day they were first offered, and left unfinished after at least {@code stallDays} dates of
     * work; and the average calendar days from first offer to finish. A day is finished on the first date all its
     * offered items were completed.
     */
    @Query(value = """
            WITH roadmap_items AS (
                SELECT p.student_id, i.target_json ->> 'roadmapVersion' AS roadmap_version,
                       i.target_json ->> 'week' AS week_number, CAST(i.target_json ->> 'day' AS INTEGER) AS day,
                       p.plan_date, i.status,
                       i.completed_units > COALESCE(CAST(i.source_snapshot ->> 'unitsDoneBefore' AS INTEGER), 0)
                           AS progressed
                FROM today_plan_items i
                JOIN today_plans p ON p.id = i.plan_id
                WHERE i.type = 'ROADMAP_MODULE' AND i.status <> 'REMOVED'
                  AND i.target_json ->> 'day' IS NOT NULL),
            offered AS (
                SELECT student_id, roadmap_version, week_number, day, plan_date,
                       BOOL_AND(status = 'COMPLETED') AS all_done,
                       BOOL_OR(progressed) AS worked
                FROM roadmap_items
                GROUP BY student_id, roadmap_version, week_number, day, plan_date),
            roadmap_days AS (
                SELECT day, MIN(plan_date) AS first_date,
                       MIN(plan_date) FILTER (WHERE all_done) AS finish_date,
                       COUNT(*) FILTER (WHERE worked AND NOT all_done) AS unfinished_work_dates
                FROM offered
                GROUP BY student_id, roadmap_version, week_number, day)
            SELECT day AS dayNumber,
                   COUNT(*) AS started,
                   COUNT(finish_date) AS finished,
                   COUNT(*) FILTER (WHERE finish_date = first_date) AS finishedSameDay,
                   COUNT(*) FILTER (WHERE finish_date IS NULL AND unfinished_work_dates >= :stallDays) AS stalled,
                   CAST(AVG(finish_date - first_date + 1) AS DOUBLE PRECISION) AS avgCalendarDays
            FROM roadmap_days
            WHERE first_date BETWEEN :from AND :to
            GROUP BY day
            ORDER BY day
            """, nativeQuery = true)
    List<RoadmapDayMetric> roadmapDayMetrics(
            @Param("from") LocalDate from,
            @Param("to") LocalDate to,
            @Param("stallDays") int stallDays);

    /**
     * Stages whose lessons were all completed in [from, to], with the calendar days from the first plan that
     * offered one of their days to the last lesson completed.
     */
    @Query(value = """
            WITH stage_start AS (
                SELECT student_id, roadmap_version AS version, week_number AS week, MIN(plan_date) AS start_date
                FROM (SELECT p.student_id, CAST(i.target_json ->> 'roadmapVersion' AS INTEGER) AS roadmap_version,
                             CAST(i.target_json ->> 'week' AS INTEGER) AS week_number, p.plan_date
                      FROM today_plan_items i
                      JOIN today_plans p ON p.id = i.plan_id
                      WHERE i.type = 'ROADMAP_MODULE' AND i.status <> 'REMOVED'
                        AND i.target_json ->> 'week' IS NOT NULL) roadmap_items
                GROUP BY student_id, roadmap_version, week_number),
            stage_done AS (
                SELECT student_id, roadmap_version AS version, week_number AS week,
                       CAST(MAX(completed_at) AS DATE) AS done_date
                FROM roadmap_module_progress
                GROUP BY student_id, roadmap_version, week_number
                HAVING BOOL_AND(status = 'COMPLETED'))
            SELECT COUNT(*) AS completedStages,
                   CAST(AVG(d.done_date - s.start_date + 1) AS DOUBLE PRECISION) AS avgCalendarDays,
                   CAST(PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY d.done_date - s.start_date + 1)
                        AS DOUBLE PRECISION) AS medianCalendarDays
            FROM stage_done d
            JOIN stage_start s ON s.student_id = d.student_id AND s.version = d.version AND s.week = d.week
            WHERE d.done_date BETWEEN :from AND :to
            """, nativeQuery = true)
    RoadmapStageMetric roadmapStageMetric(@Param("from") LocalDate from, @Param("to") LocalDate to);

    interface RoadmapDayMetric {
        Integer getDayNumber();

        Long getStarted();

        Long getFinished();

        Long getFinishedSameDay();

        Long getStalled();

        Double getAvgCalendarDays();
    }

    interface RoadmapStageMetric {
        Long getCompletedStages();

        Double getAvgCalendarDays();

        Double getMedianCalendarDays();
    }
}
