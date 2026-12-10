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
     * Whether the student worked on roadmap item {@code i} of plan {@code p} on its date: finished lessons beyond those
     * done before it was offered (unitsDoneBefore), or practised one of its lessons still to do that date even without
     * passing (a word answered wrong, a phoneme under the threshold). Reviewing a word of the day already learned does
     * not count.
     */
    String WORKED_ON_ITEM = """
            (i.completed_units > COALESCE(CAST(i.source_snapshot ->> 'unitsDoneBefore' AS INTEGER), 0)
             OR EXISTS (
                 SELECT 1 FROM learning_events e
                 WHERE e.student_id = p.student_id
                   AND e.occurred_at >= p.plan_date AND e.occurred_at < p.plan_date + 1
                   AND COALESCE(i.navigation_json -> 'remainingContentItemIds',
                                i.source_snapshot -> 'contentItemIds') @> to_jsonb(CASE
                       WHEN i.source_snapshot ->> 'moduleType' = 'VOCABULARY' THEN CASE e.event_type
                           WHEN 'VOCAB_REVIEWED' THEN e.entity_id
                           WHEN 'VOCAB_ROUND_COMPLETED' THEN CAST(e.payload ->> 'vocabularyId' AS BIGINT) END
                       WHEN i.source_snapshot ->> 'moduleType' = 'IPA_PRONUNCIATION'
                            AND e.event_type = 'PRONUNCIATION_PRACTICED'
                           THEN CAST(e.payload ->> 'phonemeId' AS BIGINT)
                       WHEN i.source_snapshot ->> 'moduleType' = 'SPEAKING'
                            AND e.event_type = 'SPEAKING_SESSION_EVALUATED' THEN e.entity_id
                       WHEN i.source_snapshot ->> 'moduleType' IN ('READING', 'LISTENING', 'GRAMMAR')
                            AND e.event_type = 'SKILL_EXERCISE_COMPLETED' THEN e.entity_id END)))
            """;

    /**
     * How long one roadmap day has been in the student's plans: the first plan date that offered it, and on how
     * many earlier dates the student worked on it but left some of the lessons offered that date unfinished. A date
     * whose share (cut to the time budget) was all finished is progress, not a stall.
     */
    @Query(value = """
            WITH offered AS (
                SELECT p.plan_date,
                       BOOL_AND(i.status = 'COMPLETED') AS all_done,
                       BOOL_OR(""" + WORKED_ON_ITEM + """
            ) AS worked
                FROM today_plan_items i
                JOIN today_plans p ON p.id = i.plan_id
                WHERE p.student_id = :studentId
                  AND i.type = 'ROADMAP_MODULE'
                  AND i.status <> 'REMOVED'
                  AND i.target_json ->> 'roadmapVersion' = CAST(:roadmapVersion AS TEXT)
                  AND i.target_json ->> 'week' = CAST(:week AS TEXT)
                  AND i.target_json ->> 'day' = CAST(:day AS TEXT)
                GROUP BY p.plan_date)
            SELECT MIN(plan_date) AS firstPlannedOn,
                   COUNT(*) FILTER (WHERE worked AND NOT all_done AND plan_date < :today) AS workedDays
            FROM offered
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
     * work that did not finish the share offered that date; and the average calendar days from first offer to finish.
     * A day is finished on the first date whose items were all completed and covered every lesson still left of it
     * (dayLessonsLeft; items offered before it was recorded count as covering them), or, when the rest was learnt
     * outside the plan, on its last offered date if that share was done and the plans moved on to other days.
     */
    @Query(value = """
            WITH roadmap_items AS (
                SELECT p.student_id, i.target_json ->> 'roadmapVersion' AS roadmap_version,
                       i.target_json ->> 'week' AS week_number, CAST(i.target_json ->> 'day' AS INTEGER) AS day,
                       p.plan_date, i.status, CAST(i.source_snapshot ->> 'dayLessonsLeft' AS INTEGER) AS lessons_left,
                       """ + WORKED_ON_ITEM + """
             AS progressed
                FROM today_plan_items i
                JOIN today_plans p ON p.id = i.plan_id
                WHERE i.type = 'ROADMAP_MODULE' AND i.status <> 'REMOVED'
                  AND i.target_json ->> 'day' IS NOT NULL),
            offered AS (
                SELECT student_id, roadmap_version, week_number, day, plan_date,
                       BOOL_AND(status = 'COMPLETED') AS all_done,
                       BOOL_AND(status = 'COMPLETED') AND COUNT(*) >= COALESCE(MAX(lessons_left), 0) AS day_done,
                       BOOL_OR(progressed) AS worked
                FROM roadmap_items
                GROUP BY student_id, roadmap_version, week_number, day, plan_date),
            ranked AS (
                SELECT offered.*,
                       plan_date = MAX(plan_date) OVER (PARTITION BY student_id, roadmap_version, week_number, day)
                           AS last_offer,
                       plan_date < MAX(plan_date) OVER (PARTITION BY student_id, roadmap_version) AS moved_on
                FROM offered),
            roadmap_days AS (
                SELECT day, MIN(plan_date) AS first_date,
                       COALESCE(MIN(plan_date) FILTER (WHERE day_done),
                                MIN(plan_date) FILTER (WHERE last_offer AND all_done AND moved_on)) AS finish_date,
                       COUNT(*) FILTER (WHERE worked AND NOT all_done) AS unfinished_work_dates
                FROM ranked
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
