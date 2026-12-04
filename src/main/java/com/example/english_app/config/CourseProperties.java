package com.example.english_app.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Course settings: capacity defaults, nightly lifecycle sweeps, and enrollment limits. */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "course")
public class CourseProperties {

    private int defaultMaxStudents = 30;
    private Lifecycle lifecycle = new Lifecycle();
    private PlanExpiry planExpiry = new PlanExpiry();
    private Enrollment enrollment = new Enrollment();
    private Extension extension = new Extension();
    private Live live = new Live();

    @Getter
    @Setter
    public static class Live {
        private String remindCron = "0 */5 * * * *";
        /** Students and the teacher are reminded once a session starts within this duration. */
        private Duration remindBefore = Duration.ofMinutes(30);
    }

    @Getter
    @Setter
    public static class Extension {
        /** Maximum days a personal assignment deadline can be extended beyond the general deadline. */
        private int maxDays = 7;
    }

    @Getter
    @Setter
    public static class Lifecycle {
        private String cron = "0 5 0 * * *";
    }

    @Getter
    @Setter
    public static class PlanExpiry {
        private String cron = "0 0 0 * * *";
        private Duration grace = Duration.ofHours(24);
    }

    @Getter
    @Setter
    public static class Enrollment {
        /** Running courses accept new students until the end of this week when enrollmentCloseAt is null. */
        private int lateJoinWeeks = 2;
        /** Maximum simultaneous PENDING enrollment requests per student. */
        private int maxPending = 3;
        /** Remind admins once a PENDING request has been waiting longer than this duration. */
        private Duration remindAfter = Duration.ofDays(2);
        private String cleanupCron = "0 10 0 * * *";
        private String reminderCron = "0 0 9 * * *";
    }
}

