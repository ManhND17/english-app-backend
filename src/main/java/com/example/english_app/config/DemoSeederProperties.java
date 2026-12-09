package com.example.english_app.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Simulated users with months of history (learners, teachers, courses, purchases) so the system looks in use.
 * Off unless {@code demo.seeder.enabled=true}; a reseed deletes only accounts listed in {@code demo_seed_accounts}.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "demo.seeder")
public class DemoSeederProperties {

    private boolean enabled = false;
    /** Seeds once at startup when no seeded account exists yet. */
    private boolean runOnStartup = false;
    /** Password of the scripted personas, teachers and e-mail learners; seeding refuses to run without one. */
    private String password;
    /** Background learners besides the scripted personas. */
    private int learnerCount = 296;
    private int teacherCount = 8;
    /** Sign-ups are spread over this many past days. */
    private int historyDays = 182;
    /** How many past league weeks are replayed before the current one. */
    private int leagueWeeks = 12;
    /** Share of learners holding a paid plan at some point. */
    private double payingShare = 0.18;
    /** Same seed, same history: a reseed reproduces the accounts a demo script was written against. */
    private long randomSeed = 20261208L;
}
