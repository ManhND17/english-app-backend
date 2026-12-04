package com.example.english_app.repository.course;

import com.example.english_app.entity.course.CourseWeekActivity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface CourseWeekActivityRepository extends JpaRepository<CourseWeekActivity, Long> {

    /** Serializes concurrent joins of one live session so the attendance row and study minutes are created once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM CourseWeekActivity a WHERE a.id = :id")
    Optional<CourseWeekActivity> findByIdForUpdate(@Param("id") Long id);

    List<CourseWeekActivity> findByWeekIdOrderByDayOfWeekAscSortOrderAsc(Long weekId);

    List<CourseWeekActivity> findByWeekIdInOrderByDayOfWeekAscSortOrderAscIdAsc(List<Long> weekIds);

    List<CourseWeekActivity> findByWeekIdAndDayOfWeekOrderBySortOrderAscIdAsc(Long weekId, Short dayOfWeek);

    Optional<CourseWeekActivity> findByAssignmentId(Long assignmentId);

    long countByWeekId(Long weekId);

    @Query("""
        SELECT a FROM CourseWeekActivity a
        WHERE a.week.course.id = :courseId
          AND a.activityType = com.example.english_app.entity.enums.CourseActivityType.LIVE_SESSION
          AND (:excludeId IS NULL OR a.id <> :excludeId)
          AND (a.liveStatus IS NULL OR a.liveStatus <> com.example.english_app.entity.enums.CourseLiveStatus.CANCELLED)
          AND a.exactStartsAt IS NOT NULL
          AND a.exactEndsAt IS NOT NULL
          AND a.exactStartsAt < :endsAt
          AND a.exactEndsAt > :startsAt
    """)
    List<CourseWeekActivity> findConflictingLiveSessionsInCourse(
            @Param("courseId") Long courseId,
            @Param("startsAt") LocalDateTime startsAt,
            @Param("endsAt") LocalDateTime endsAt,
            @Param("excludeId") Long excludeId);

    @Query("""
        SELECT a FROM CourseWeekActivity a
        WHERE a.week.course.teacher.id = :teacherId
          AND a.week.course.id <> :courseId
          AND a.week.course.isActive = true
          AND a.week.course.status <> com.example.english_app.entity.enums.CourseStatus.ENDED
          AND a.activityType = com.example.english_app.entity.enums.CourseActivityType.LIVE_SESSION
          AND (:excludeId IS NULL OR a.id <> :excludeId)
          AND (a.liveStatus IS NULL OR a.liveStatus <> com.example.english_app.entity.enums.CourseLiveStatus.CANCELLED)
          AND a.exactStartsAt IS NOT NULL
          AND a.exactEndsAt IS NOT NULL
          AND a.exactStartsAt < :endsAt
          AND a.exactEndsAt > :startsAt
    """)
    List<CourseWeekActivity> findConflictingLiveSessionsForTeacher(
            @Param("teacherId") Long teacherId,
            @Param("courseId") Long courseId,
            @Param("startsAt") LocalDateTime startsAt,
            @Param("endsAt") LocalDateTime endsAt,
            @Param("excludeId") Long excludeId);

    @Query("""
        SELECT a FROM CourseWeekActivity a
        JOIN FETCH a.week w
        WHERE w.course.id = :courseId
          AND a.activityType = com.example.english_app.entity.enums.CourseActivityType.LIVE_SESSION
          AND (a.liveStatus IS NULL OR a.liveStatus <> com.example.english_app.entity.enums.CourseLiveStatus.CANCELLED)
          AND a.exactEndsAt > :from
        ORDER BY a.exactStartsAt
    """)
    List<CourseWeekActivity> findUpcomingLiveSessionsInCourse(
            @Param("courseId") Long courseId,
            @Param("from") LocalDateTime from);

    /** Transaction-scoped PostgreSQL advisory lock; released on commit or rollback. */
    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtext(:scope), CAST(:id AS integer))) AS l",
            nativeQuery = true)
    Integer lockLiveSchedule(@Param("scope") String scope, @Param("id") Long id);

    /** Live sessions of published weeks of some courses starting in [from, to), with week and course, soonest first. */
    @Query("""
        SELECT a FROM CourseWeekActivity a
        JOIN FETCH a.week w
        JOIN FETCH w.course c
        WHERE c.id IN :courseIds
          AND w.status = com.example.english_app.entity.enums.CourseWeekStatus.PUBLISHED
          AND a.activityType = com.example.english_app.entity.enums.CourseActivityType.LIVE_SESSION
          AND a.exactStartsAt >= :from
          AND a.exactStartsAt < :to
        ORDER BY a.exactStartsAt ASC, a.id ASC
    """)
    List<CourseWeekActivity> findLiveSessionsStartingBetween(@Param("courseIds") Collection<Long> courseIds,
            @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** Sessions students can join that start in (from, to]: published week of a running Pro Max course, not cancelled. */
    @Query("""
        SELECT a FROM CourseWeekActivity a
        JOIN FETCH a.week w
        JOIN FETCH w.course c
        JOIN FETCH c.teacher
        WHERE a.activityType = com.example.english_app.entity.enums.CourseActivityType.LIVE_SESSION
          AND (a.liveStatus IS NULL OR a.liveStatus <> com.example.english_app.entity.enums.CourseLiveStatus.CANCELLED)
          AND w.status = com.example.english_app.entity.enums.CourseWeekStatus.PUBLISHED
          AND c.requiredPlan = com.example.english_app.entity.enums.PlanName.PRO_MAX
          AND c.isActive = true
          AND c.status <> com.example.english_app.entity.enums.CourseStatus.ENDED
          AND a.exactStartsAt > :from
          AND a.exactStartsAt <= :to
        ORDER BY a.exactStartsAt ASC, a.id ASC
    """)
    List<CourseWeekActivity> findLiveSessionsToRemind(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** Activities with an assignment in published weeks of some courses starting in [from, to], with week and course. */
    @Query("""
        SELECT a FROM CourseWeekActivity a
        JOIN FETCH a.week w
        JOIN FETCH w.course c
        WHERE c.id IN :courseIds
          AND w.status = com.example.english_app.entity.enums.CourseWeekStatus.PUBLISHED
          AND w.startDate >= :from
          AND w.startDate <= :to
          AND a.assignment IS NOT NULL
    """)
    List<CourseWeekActivity> findAssignedInPublishedWeeksStartingBetween(@Param("courseIds") Collection<Long> courseIds,
            @Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("""
        SELECT COUNT(a) > 0 FROM CourseWeekActivity a
        JOIN a.week w
        JOIN w.course c
        JOIN CourseStudent cs ON cs.course.id = c.id
        WHERE cs.student.id = :studentId
          AND cs.status = com.example.english_app.entity.enums.CourseStudentStatus.ACTIVE
          AND c.isActive = true
          AND w.status = com.example.english_app.entity.enums.CourseWeekStatus.PUBLISHED
          AND a.activityType = :activityType
          AND a.refId = :refId
          AND (a.grammarPointId IS NULL OR a.grammarPointId <> a.refId)
    """)
    boolean existsInPublishedWeeksForStudent(@Param("studentId") Long studentId,
            @Param("activityType") com.example.english_app.entity.enums.CourseActivityType activityType,
            @Param("refId") Long refId);
}

