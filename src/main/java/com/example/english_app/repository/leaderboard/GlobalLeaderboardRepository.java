package com.example.english_app.repository.leaderboard;

import com.example.english_app.entity.adaptive.StudentDailyActivity;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface GlobalLeaderboardRepository extends Repository<StudentDailyActivity, Long> {

    interface RankedRow {
        Long getStudentId();
        Long getScore();
        /** Competition rank: equal scores share it (1, 2, 2, 4). */
        Long getRnk();
        /** Unique 1-based order: ties broken by who reached the score first. */
        Long getPos();
        Long getTotal();
    }

    /**
     * Ranks eligible students for the period and returns the first {@code limit} plus the viewer and the
     * {@code radius} rows around them. Pass limit 0 and a viewer to fetch only the viewer's row.
     */
    @Query(value = LeaderboardSql.RANKED_CTE + """
            SELECT r.student_id AS "studentId", r.score AS "score", r.rnk AS "rnk", r.pos AS "pos", r.total AS "total"
            FROM ranked r
            WHERE r.pos <= :limit
               OR r.student_id = :viewerId
               OR r.pos BETWEEN (SELECT x.pos FROM ranked x WHERE x.student_id = :viewerId) - :radius
                            AND (SELECT x.pos FROM ranked x WHERE x.student_id = :viewerId) + :radius
            ORDER BY r.pos
            """, nativeQuery = true)
    List<RankedRow> findRanked(
            @Param("metric") String metric,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to,
            @Param("limit") int limit,
            @Param("viewerId") long viewerId,
            @Param("radius") int radius);
}
