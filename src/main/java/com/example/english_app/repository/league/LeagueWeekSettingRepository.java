package com.example.english_app.repository.league;

import com.example.english_app.entity.league.LeagueWeekSetting;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;

public interface LeagueWeekSettingRepository extends JpaRepository<LeagueWeekSetting, LocalDate> {

    /** A no-op when the week already has rules, so concurrent callers all end up reading the same row. */
    @Modifying
    @Query(value = """
            INSERT INTO league_week_settings (week_start, cohort_size, promote_count, demote_count, min_xp_to_promote)
            VALUES (:weekStart, :cohortSize, :promoteCount, :demoteCount, :minXpToPromote)
            ON CONFLICT (week_start) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("weekStart") LocalDate weekStart, @Param("cohortSize") int cohortSize,
                       @Param("promoteCount") int promoteCount, @Param("demoteCount") int demoteCount,
                       @Param("minXpToPromote") int minXpToPromote);
}
