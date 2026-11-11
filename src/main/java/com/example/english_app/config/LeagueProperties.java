package com.example.english_app.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Weekly league settings; the whole feature is off until {@code league.enabled=true}. The cohort and promotion values
 * are only the defaults: once an admin saves league rules (system settings) those apply, from the next week.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "league")
public class LeagueProperties {

    private boolean enabled = false;
    /** Target number of students per cohort; cohorts are balanced so none exceeds it. */
    private int cohortSize = 30;
    /** At most this many of the top finishers of a cohort move up a tier. */
    private int promoteCount = 10;
    /** At most this many of the last finishers of a cohort move down a tier. */
    private int demoteCount = 5;
    /** Finishing in the promotion zone is not enough without at least this much XP in the week. */
    private int minXpToPromote = 10;
}
