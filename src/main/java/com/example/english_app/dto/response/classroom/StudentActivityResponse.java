package com.example.english_app.dto.response.classroom;

import com.example.english_app.dto.response.adaptive.AchievedMilestoneResponse;
import com.example.english_app.dto.response.adaptive.TodayPlanResponse;
import com.example.english_app.entity.enums.LearnerSkill;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** What a student did on one day, newest first, for the teacher's student page. */
@Data
@Builder
public class StudentActivityResponse {
    private LocalDate date;
    /** Sum of the measured durations of the day's activities. */
    private int totalSeconds;
    private List<Item> items;
    /** Milestones reached that day, newest first (streaks, activity counts, skill scores, roadmap steps). */
    private List<AchievedMilestoneResponse> milestones;
    /** The plan suggested to the student that day, as stored; null when the student did not open it. */
    private TodayPlanResponse plan;

    @Data
    @Builder
    public static class Item {
        private LocalDateTime occurredAt;
        /** A LearningEventType name, or ASSIGNMENT_SUBMITTED for a submission. */
        private String type;
        private LearnerSkill skill;
        /** What the activity was about: the word, scenario, assignment…; null when there is nothing to name. */
        private String title;
        private Short score;
        private Integer durationSeconds;
    }
}
