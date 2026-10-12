package com.example.english_app.dto.response.adaptive;

import lombok.Builder;
import lombok.Value;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Value
@Builder
public class ProgressSummaryResponse {
    String cefr;
    BigDecimal overallMastery;
    /** Null when the student has no roadmap yet. */
    CurrentRoadmap currentRoadmap;
    StudyDayResponse today;
    Streak streak;
    /** Up to two practised skills with the lowest mastery. */
    List<String> focusSkills;
    Changes changes;
    /** Closest milestone not reached yet; null until milestones (F7) exist. */
    UpcomingMilestoneResponse nextMilestone;

    /** {@code moduleKey} is null once the roadmap is completed. */
    public record CurrentRoadmap(int roadmapVersion, Integer week, String moduleKey) {
    }

    /** {@code current} is 0 once a day was missed, even if the stored streak was not reset yet. */
    public record Streak(int current, boolean studiedToday) {
    }

    /** Practised skills compared with the snapshot of {@code comparedWith}; empty when there is none. */
    public record Changes(LocalDate comparedWith, List<SkillChange> skills) {
    }

    public record SkillChange(String skill, BigDecimal from, BigDecimal to, BigDecimal delta) {
    }
}
