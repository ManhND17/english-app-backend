package com.example.english_app.service.demo;

import com.example.english_app.config.AdaptiveStudyTimeProperties;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.ReviewRating;
import com.example.english_app.entity.vocabulary.StudentVocabularyProgress;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.service.adaptive.milestone.MilestoneCatalog;
import com.example.english_app.service.adaptive.model.WordMemory;
import com.example.english_app.service.demo.DemoSeedStore.PendingEvent;
import com.example.english_app.service.systemsetting.SystemSettingService;
import com.example.english_app.service.systemsetting.config.ReviewXpConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Background learners: thousands of study days that only need to look right, so their whole history is computed in
 * memory and written in one transaction per learner, with learning events stored as already processed instead of
 * replayed through the consumers. Study time follows the rules of the study-time consumer.
 */
@Component
@RequiredArgsConstructor
class DemoCrowdSimulator {

    /** How a learner behaves: drops out early, studies now and then, keeps a routine, or rarely misses a day. */
    enum Archetype { DROPOUT, CASUAL, REGULAR, DEVOTED }

    record Plan(long studentId, LocalDate joined, CefrLevel level, Archetype archetype, double activeChance,
                LocalDate stopDay, int newWords, int reviewCap, double exerciseChance, double pronunciationChance,
                double speakingChance, double skill, int preferredHour) {
    }

    record Result(int activeDays, LocalDate lastActiveDay, int totalXp) {
    }

    private static final int SECONDS_PER_CARD = 12;

    private final DemoSeedStore store;
    private final WordMemory wordMemory;
    private final SystemSettingService systemSettings;
    private final AdaptiveStudyTimeProperties studyTime;
    private final TransactionTemplate transactions;
    private final Clock clock;

    static Plan plan(long studentId, LocalDate joined, CefrLevel level, LocalDate today, Random random) {
        double roll = random.nextDouble();
        Archetype archetype = roll < 0.30 ? Archetype.DROPOUT : roll < 0.68 ? Archetype.CASUAL
                : roll < 0.91 ? Archetype.REGULAR : Archetype.DEVOTED;
        long span = Math.max(1, today.toEpochDay() - joined.toEpochDay());
        LocalDate stop = switch (archetype) {
            case DROPOUT -> joined.plusDays(2 + random.nextInt(14));
            case CASUAL -> random.nextDouble() < 0.45 ? joined.plusDays(10 + random.nextInt((int) Math.max(11, span))) : null;
            case REGULAR -> random.nextDouble() < 0.15 ? joined.plusDays(30 + random.nextInt((int) Math.max(31, span))) : null;
            case DEVOTED -> null;
        };
        if (stop != null && !stop.isBefore(today)) stop = null;
        double active = switch (archetype) {
            case DROPOUT -> 0.45 + random.nextDouble() * 0.3;
            case CASUAL -> 0.1 + random.nextDouble() * 0.22;
            case REGULAR -> 0.38 + random.nextDouble() * 0.3;
            case DEVOTED -> 0.85 + random.nextDouble() * 0.12;
        };
        int[] hours = {6, 7, 12, 12, 19, 20, 20, 21, 21, 22};
        return new Plan(studentId, joined, level, archetype, active, stop, 3 + random.nextInt(5), 6 + random.nextInt(10),
                0.15 + random.nextDouble() * 0.35, 0.1 + random.nextDouble() * 0.35, random.nextDouble() * 0.12,
                0.45 + random.nextDouble() * 0.35, hours[random.nextInt(hours.length)]);
    }

    Result simulate(Plan plan, DemoCatalog catalog, DemoIds ids, DemoPractice.Factory practices, LocalDate today,
                    Random random) {
        ReviewXpConfig reviewXp = systemSettings.get(ReviewXpConfig.class);
        DemoRows rows = new DemoRows();
        DemoPractice practice = practices.create(catalog, ids, rows);
        Deque<Long> unseen = unseenWords(catalog.vocabularyByLevel(), plan.level(), random);
        Map<Long, StudentVocabularyProgress> memory = new LinkedHashMap<>();
        long studentId = plan.studentId();
        LocalDate end = plan.stopDay() == null ? today : plan.stopDay();
        long span = Math.max(1, end.toEpochDay() - plan.joined().toEpochDay());
        int streak = 0;
        int longest = 0;
        int totalXp = 0;
        LocalDate lastActive = null;

        for (LocalDate day = plan.joined(); !day.isAfter(end); day = day.plusDays(1)) {
            if (!day.equals(plan.joined()) && random.nextDouble() >= plan.activeChance() * weekdayFactor(day)) continue;
            double growth = (double) (day.toEpochDay() - plan.joined().toEpochDay()) / span;
            double skill = Math.min(0.95, plan.skill() + 0.2 * growth);
            LocalDateTime time = day.atTime(LocalTime.of(plan.preferredHour(), 0)).plusMinutes(random.nextInt(110));
            if (day.equals(today)) {
                // Learners who usually study later in the day have not opened the app yet.
                if (plan.preferredHour() >= LocalDateTime.now(clock).getHour()) continue;
                LocalDateTime latest = LocalDateTime.now(clock).minusHours(1).minusMinutes(random.nextInt(60));
                if (time.isAfter(latest)) time = latest;
                if (!time.toLocalDate().equals(day)) continue;
            }
            int eventsBefore = rows.events.size();
            int xp = 0;

            for (StudentVocabularyProgress progress : due(memory, time, plan.reviewCap())) {
                xp += review(progress, time, random, reviewXp, rows, studentId);
                time = time.plusSeconds(SECONDS_PER_CARD + random.nextInt(10));
            }
            int fresh = Math.max(1, plan.newWords() + random.nextInt(3) - 1);
            for (int i = 0; i < fresh && !unseen.isEmpty(); i++) {
                StudentVocabularyProgress progress = newProgress(unseen.pop());
                memory.put(progress.getVocabulary().getId(), progress);
                xp += review(progress, time, random, reviewXp, rows, studentId);
                time = time.plusSeconds(SECONDS_PER_CARD + random.nextInt(10));
            }
            if (random.nextDouble() < plan.exerciseChance()) {
                DemoPractice.Outcome done = practice.exercise(studentId, plan.level(), time.plusMinutes(1), skill, random);
                if (done != null) time = done.endedAt();
            }
            if (rows.events.size() == eventsBefore || random.nextDouble() < plan.pronunciationChance()) {
                for (int i = 1 + random.nextInt(4); i > 0; i--) {
                    DemoPractice.Outcome done = practice.pronunciation(studentId, time.plusSeconds(15), skill, random);
                    if (done == null) break;
                    xp += done.xp();
                    time = done.endedAt();
                }
            }
            if (random.nextDouble() < plan.speakingChance()) {
                DemoPractice.Outcome done = practice.speaking(studentId, plan.level(), time.plusMinutes(2), skill - 0.1,
                        random);
                if (done != null) {
                    xp += done.xp();
                    time = done.endedAt();
                }
            }
            if (rows.events.size() == eventsBefore) continue;

            rows.days.add(day(day, xp, rows.events.subList(eventsBefore, rows.events.size()), time));
            totalXp += xp;
            streak = lastActive != null && lastActive.plusDays(1).equals(day) ? streak + 1 : 1;
            longest = Math.max(longest, streak);
            lastActive = day;
            if (MilestoneCatalog.STREAK_THRESHOLDS.contains(streak)) {
                rows.milestones.add(new DemoRows.Milestone(studentId, "STREAK", Integer.toString(streak), time,
                        "{\"streak\":" + streak + "}"));
            }
        }
        rows.progress.addAll(memory.values());
        int current = lastActive != null && !lastActive.isBefore(today.minusDays(1)) ? streak : 0;
        LocalDate last = lastActive;
        int xpTotal = totalXp;
        LocalDateTime updatedAt = last == null ? plan.joined().atTime(LocalTime.NOON) : last.atTime(LocalTime.of(23, 0));
        int finalLongest = longest;
        transactions.executeWithoutResult(status -> {
            if (!rows.progress.isEmpty()) store.saveProgress(studentId, rows.progress);
            store.insertPractice(rows);
            store.insertProcessed(rows.events);
            store.insertDays(studentId, rows.days);
            store.saveStats(new DemoSeedStore.Stats(studentId, xpTotal, current, finalLongest, last, updatedAt));
            store.insertMilestones(rows.milestones);
        });
        return new Result(rows.days.size(), last, totalXp);
    }

    /** Fewer learners open the app at the weekend. */
    private static double weekdayFactor(LocalDate day) {
        DayOfWeek dow = day.getDayOfWeek();
        return dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY ? 0.75 : 1.05;
    }

    private DemoRows.Day day(LocalDate day, int xp, List<PendingEvent> events, LocalDateTime last) {
        int measured = 0;
        int estimated = 0;
        for (PendingEvent event : events) {
            if (event.durationSeconds() != null) {
                measured += Math.min(event.durationSeconds(), studyTime.getMaxSecondsPerActivity());
            } else {
                estimated += Math.min(estimate(event.type()), studyTime.getMaxSecondsPerActivity());
            }
        }
        return new DemoRows.Day(day, xp, measured, estimated, events.size(), last);
    }

    private int estimate(String type) {
        return switch (type) {
            case "VOCAB_REVIEWED" -> studyTime.getVocabularyReviewedSeconds();
            case "PRONUNCIATION_PRACTICED" -> studyTime.getPronunciationSeconds();
            case "SPEAKING_SESSION_EVALUATED" -> studyTime.getSpeakingSeconds();
            case "SKILL_EXERCISE_COMPLETED" -> studyTime.getSkillExerciseSeconds();
            default -> 0;
        };
    }

    private int review(StudentVocabularyProgress progress, LocalDateTime at, Random random, ReviewXpConfig reviewXp,
                       DemoRows rows, long studentId) {
        double recall = progress.getLastReviewAt() == null ? 0.7 : wordMemory.recall(progress, at);
        double roll = random.nextDouble();
        ReviewRating rating = roll < recall * 0.3 ? ReviewRating.EASY : roll < recall ? ReviewRating.GOOD
                : roll < recall + (1 - recall) * 0.5 ? ReviewRating.HARD : ReviewRating.AGAIN;
        boolean correct = rating != ReviewRating.AGAIN && rating != ReviewRating.HARD;
        if (correct) progress.setCorrectCount((short) (progress.getCorrectCount() + 1));
        else progress.setIncorrectCount((short) (progress.getIncorrectCount() + 1));
        wordMemory.review(progress, rating, new WordMemory.Evidence(correct && random.nextDouble() < 0.4,
                correct && random.nextDouble() < 0.2), at);
        long vocabularyId = progress.getVocabulary().getId();
        rows.events.add(new PendingEvent(UUID.randomUUID(), studentId, "VOCAB_REVIEWED", "VOCAB_REVIEW",
                UUID.randomUUID().toString(), "VOCABULARY", "VOCABULARY", vocabularyId, ratingScore(rating),
                "{\"rating\":\"" + rating.name() + "\",\"vocabularyId\":" + vocabularyId + "}", at, null));
        return reviewXp.xpFor(rating);
    }

    private static List<StudentVocabularyProgress> due(Map<Long, StudentVocabularyProgress> memory, LocalDateTime at,
                                                       int cap) {
        return memory.values().stream()
                .filter(p -> p.getNextReviewAt() != null && !p.getNextReviewAt().isAfter(at))
                .sorted(Comparator.comparing(StudentVocabularyProgress::getNextReviewAt))
                .limit(cap)
                .toList();
    }

    private static StudentVocabularyProgress newProgress(long vocabularyId) {
        Vocabulary vocabulary = new Vocabulary();
        vocabulary.setId(vocabularyId);
        return StudentVocabularyProgress.builder().vocabulary(vocabulary).status(LearningStatus.NEW).build();
    }

    private static Deque<Long> unseenWords(Map<CefrLevel, List<Long>> pool, CefrLevel level, Random random) {
        List<Long> words = new ArrayList<>(DemoCatalog.near(pool, level));
        Collections.shuffle(words, random);
        return new ArrayDeque<>(words);
    }

    private static int ratingScore(ReviewRating rating) {
        return switch (rating) {
            case AGAIN -> 0;
            case HARD -> 25;
            case FAIR -> 50;
            case GOOD -> 75;
            case EASY -> 100;
        };
    }
}
