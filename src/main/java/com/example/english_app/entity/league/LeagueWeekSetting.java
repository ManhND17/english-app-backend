package com.example.english_app.entity.league;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Entity
@Table(name = "league_week_settings")
@Getter
@NoArgsConstructor
public class LeagueWeekSetting {

    @Id
    @Column(name = "week_start")
    private LocalDate weekStart;

    @Column(name = "cohort_size", nullable = false)
    private int cohortSize;

    @Column(name = "promote_count", nullable = false)
    private int promoteCount;

    @Column(name = "demote_count", nullable = false)
    private int demoteCount;

    @Column(name = "min_xp_to_promote", nullable = false)
    private int minXpToPromote;
}
