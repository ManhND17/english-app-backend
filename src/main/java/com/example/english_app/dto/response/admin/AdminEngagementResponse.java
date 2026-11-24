package com.example.english_app.dto.response.admin;

import java.time.LocalDate;
import java.util.List;

/**
 * How much learners study and how many keep coming back. A learner is active on a day when they had at least one study
 * session; a day with only an XP award does not count.
 *
 * @param activity active learners in the day, 7 and 30 days ending on {@code to}
 * @param funnel   learners who signed up in [from, to], and how far each has got since
 * @param cohorts  weekly sign-up cohorts, oldest first, the last one being the week of {@code to}
 * @param streaks  learners' current streak today, whatever the range
 */
public record AdminEngagementResponse(
        LocalDate from,
        LocalDate to,
        Activity activity,
        StudyTime studyTime,
        Funnel funnel,
        List<Cohort> cohorts,
        Streaks streaks,
        Churn churn) {

    /**
     * @param averageDau mean daily active learners over the 30 days
     * @param stickiness averageDau / mau in percent; null without any active learner
     */
    public record Activity(LocalDate day, long dau, long wau, long mau, double averageDau, Integer stickiness) {
    }

    /**
     * Study time in [from, to], measured and estimated together.
     *
     * @param learnerDays            one per learner and day studied
     * @param averageMinutesPerDay   per learner-day; null when nobody studied
     * @param averageDaysPerLearner  null when nobody studied
     */
    public record StudyTime(long activeLearners, long learnerDays, long totalMinutes, Integer averageMinutesPerDay,
                            Double averageDaysPerLearner) {
    }

    /**
     * Each stage counts learners who reached it, so a later stage is not always a subset of the one before.
     *
     * @param placementSkipped skipped the placement test instead of taking it
     * @param paid             bought a plan on Google Play at any time since signing up
     */
    public record Funnel(long signups, long placementDone, long placementSkipped, long onboarded, long studied,
                         long paid) {
    }

    /**
     * @param week      Monday of the sign-up week
     * @param retention percent of the cohort who studied in week k after it (k = 0 is the sign-up week); null for a
     *                  week that has not started yet or an empty cohort
     */
    public record Cohort(LocalDate week, long size, List<Integer> retention) {
    }

    public record Streaks(long none, long oneToTwoDays, long threeToSixDays, long oneToFourWeeks, long monthOrMore) {
    }

    /**
     * @param lapsedLearners   studied in the 30 days before the last 30 days ending on {@code to}, but not since
     * @param deletionRequests account deletion requests made in [from, to]
     */
    public record Churn(long lapsedLearners, long deletionRequests) {
    }
}
