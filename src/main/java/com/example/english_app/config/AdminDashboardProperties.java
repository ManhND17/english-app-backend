package com.example.english_app.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "admin-dashboard")
public class AdminDashboardProperties {

    /** Course names returned with an alert so the admin sees which ones without opening the list. */
    private int alertSampleSize = 3;
    private int topTeachers = 5;
    /** A placement CEFR × skill cell with fewer active questions than this cannot vary the test enough. */
    private int sparseQuestionCell = 5;
    /** A pending enrollment request older than this is overdue. */
    private int enrollmentOverdueHours = 48;
    private int statsDefaultDays = 30;
    private int statsMaxDays = 366;
    /** Weekly sign-up cohorts shown in the retention table, and weeks followed after each sign-up week. */
    private int cohortWeeks = 8;
    /** A published exercise averaging below this score (0-100) may be too hard or wrong. */
    private int lowExerciseScore = 50;
    /** Fewer submitted attempts than this in the range are too few to judge an exercise. */
    private int minExerciseAttempts = 5;
    private int exerciseListSize = 5;
    /** A job waiting or running longer than this is stuck: its worker is down or keeps failing. */
    private int stuckJobMinutes = 30;
    private int pushWindowDays = 7;
}
