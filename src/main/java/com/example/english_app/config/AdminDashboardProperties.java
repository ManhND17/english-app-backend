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

    /** Names returned with an alert (courses, exercises) so the admin sees which ones without opening the list. */
    private int alertSampleSize = 3;
    private int topTeachers = 5;
    /** A placement CEFR × skill cell with fewer active questions than this cannot vary the test enough. */
    private int sparseQuestionCell = 5;
    /** A pending enrollment request older than this is overdue. */
    private int enrollmentOverdueHours = 48;
    private int statsDefaultDays = 30;
    private int statsMaxDays = 366;
    /** A published exercise averaging below this score (0-100) may be too hard or wrong. */
    private int lowExerciseScore = 50;
    /** Fewer submitted attempts than this in the last statsDefaultDays days are too few to judge an exercise. */
    private int minExerciseAttempts = 5;
    /** A job waiting or running longer than this is stuck: its worker is down or keeps failing. */
    private int stuckJobMinutes = 30;
}
