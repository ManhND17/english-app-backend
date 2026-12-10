package com.example.english_app.service.demo;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.MilestoneType;
import com.example.english_app.entity.enums.ReviewRating;
import com.example.english_app.entity.vocabulary.StudentVocabularyProgress;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.repository.adaptive.LearnerMilestoneStore;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.service.adaptive.event.LearningEventProcessor;
import com.example.english_app.service.adaptive.milestone.MilestoneCatalog;
import com.example.english_app.service.adaptive.model.WordMemory;
import com.example.english_app.service.demo.DemoSeedStore.PendingEvent;
import com.example.english_app.service.systemsetting.SystemSettingService;
import com.example.english_app.service.systemsetting.config.PronunciationXpConfig;
import com.example.english_app.service.systemsetting.config.ReviewXpConfig;
import com.example.english_app.service.systemsetting.config.SpeakingXpConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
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
 * Plays one persona's study days in order. Each day writes word memory, XP and streak first, then replays the day's
 * learning events through the real consumers, which read that state at the event's own time.
 */
@Component
@RequiredArgsConstructor
class DemoLearnerSimulator {

    private static final int SECONDS_PER_CARD = 25;
    private static final int TOTAL_SKILLS = 5;

    private final DemoSeedStore store;
    private final WordMemory wordMemory;
    private final StudentStatRepository statRepository;
    private final LearningEventProcessor eventProcessor;
    private final LearnerMilestoneStore milestoneStore;
    private final SystemSettingService systemSettings;
    private final TransactionTemplate transactions;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    /** Returns the number of active days played. */
    int simulate(DemoPersona persona, long studentId, DemoCatalog catalog, DemoIds ids, LocalDate today, Random random) {
        ReviewXpConfig reviewXp = systemSettings.get(ReviewXpConfig.class);
        Map<CefrLevel, List<Long>> pool = catalog.vocabularyByLevel();
        DemoRows rows = new DemoRows();
        DemoPractice practice = newPractice(catalog, ids, rows);
        Deque<Long> unseen = unseenWords(pool, persona.startLevel(), random);
        Map<Long, StudentVocabularyProgress> memory = new LinkedHashMap<>();
        CefrLevel level = persona.startLevel();
        int activeDays = 0;
        int streak = 0;
        LocalDate lastActive = null;
        for (int daysAgo = persona.startDaysAgo(); daysAgo >= persona.lastDaysAgo(); daysAgo--) {
            int dayIndex = persona.startDaysAgo() - daysAgo;
            if (!isActive(persona, daysAgo, random)) continue;
            LocalDate day = today.minusDays(daysAgo);
            LocalDateTime time = day.atTime(LocalTime.of(18, 0)).plusMinutes(random.nextInt(240));
            LocalDateTime latest = LocalDateTime.now(clock).minusHours(1);
            if (time.isAfter(latest)) time = latest.isBefore(day.atStartOfDay()) ? day.atStartOfDay() : latest;
            rows.clear();
            List<PendingEvent> events = rows.events;
            List<StudentVocabularyProgress> touched = new ArrayList<>();
            int xp = 0;

            if (persona.hasFinalTest() && dayIndex == persona.finalTestDay()) {
                level = persona.finalTestLevel();
                unseen = mergeLevel(unseen, pool, level, random);
                events.add(finalTest(studentId, level, time, random));
                time = time.plusMinutes(25);
            }

            for (StudentVocabularyProgress progress : dueWords(memory, time, persona.reviewCap())) {
                xp += review(progress, time, random, reviewXp, events, studentId);
                touched.add(progress);
                time = time.plusSeconds(SECONDS_PER_CARD);
            }
            for (int i = 0; i < persona.newWordsPerDay() && !unseen.isEmpty(); i++) {
                StudentVocabularyProgress progress = newProgress(unseen.pop());
                memory.put(progress.getVocabulary().getId(), progress);
                xp += review(progress, time, random, reviewXp, events, studentId);
                touched.add(progress);
                time = time.plusSeconds(SECONDS_PER_CARD);
            }
            double growth = (double) dayIndex / Math.max(1, persona.startDaysAgo());
            double skill = 0.55 + 0.3 * growth;
            if (random.nextDouble() < persona.exerciseChance()) {
                DemoPractice.Outcome done = practice.exercise(studentId, level, time, skill, random);
                if (done != null) time = done.endedAt().plusMinutes(1);
            }
            // Nothing due and no new words left: the learner still practises, or the streak would break silently.
            if (events.isEmpty() || random.nextDouble() < persona.pronunciationChance()) {
                for (int i = 1 + random.nextInt(3); i > 0; i--) {
                    DemoPractice.Outcome done = practice.pronunciation(studentId, time, skill, random);
                    if (done == null) break;
                    xp += done.xp();
                    time = done.endedAt();
                }
            }
            if (random.nextDouble() < persona.speakingChance()) {
                DemoPractice.Outcome done = practice.speaking(studentId, level, time, skill - 0.1, random);
                if (done != null) {
                    xp += done.xp();
                    time = done.endedAt();
                }
            }
            if (events.isEmpty()) continue;
            streak = lastActive != null && lastActive.plusDays(1).equals(day) ? streak + 1 : 1;
            lastActive = day;
            writeDay(studentId, day, xp, time, touched, rows);
            recordStreakMilestone(studentId, streak, events.getLast());
            replay(events);
            activeDays++;
        }
        store.recordStudyMinutes(studentId);
        return activeDays;
    }

    ReviewXpConfig reviewXp() {
        return systemSettings.get(ReviewXpConfig.class);
    }

    DemoPractice newPractice(DemoCatalog catalog, DemoIds ids, DemoRows rows) {
        return new DemoPractice(catalog, ids, rows, objectMapper, systemSettings.get(SpeakingXpConfig.class),
                systemSettings.get(PronunciationXpConfig.class));
    }

    void writeDay(long studentId, LocalDate day, int xp, LocalDateTime at, List<StudentVocabularyProgress> touched,
                          DemoRows rows) {
        transactions.executeWithoutResult(status -> {
            store.insertPractice(rows);
            if (!touched.isEmpty()) store.saveProgress(studentId, touched);
            statRepository.recordActivityDay(studentId, day);
            if (xp > 0) store.awardXp(studentId, day, xp, at);
        });
    }

    /**
     * The milestone consumer measures the streak against the real today, so during a replay every past streak looks
     * broken; the day a threshold is reached is recorded here instead.
     */
    void recordStreakMilestone(long studentId, int streak, PendingEvent dayEvent) {
        if (MilestoneCatalog.STREAK_THRESHOLDS.contains(streak)) {
            milestoneStore.insertIfAbsent(studentId, MilestoneType.STREAK, Integer.toString(streak),
                    dayEvent.occurredAt(), "{\"streak\":" + streak + "}", null);
        }
    }

    void replay(List<PendingEvent> events) {
        String correlationId = "demo-seed-" + UUID.randomUUID();
        transactions.executeWithoutResult(status -> store.insertClaimed(events, correlationId, LocalDateTime.now(clock)));
        for (PendingEvent event : events) {
            eventProcessor.process(event.id(), correlationId, event.occurredAt());
        }
    }

    int review(StudentVocabularyProgress progress, LocalDateTime at, Random random, ReviewXpConfig reviewXp,
                       List<PendingEvent> events, long studentId) {
        ReviewRating rating = rate(progress, at, random);
        boolean correct = rating != ReviewRating.AGAIN && rating != ReviewRating.HARD;
        if (correct) progress.setCorrectCount((short) (progress.getCorrectCount() + 1));
        else progress.setIncorrectCount((short) (progress.getIncorrectCount() + 1));
        WordMemory.Evidence evidence = new WordMemory.Evidence(correct && random.nextDouble() < 0.4,
                correct && random.nextDouble() < 0.2);
        wordMemory.review(progress, rating, evidence, at);
        long vocabularyId = progress.getVocabulary().getId();
        events.add(new PendingEvent(UUID.randomUUID(), studentId, "VOCAB_REVIEWED", "VOCAB_REVIEW",
                "demo:" + UUID.randomUUID(), "VOCABULARY", "VOCABULARY", vocabularyId, ratingScore(rating),
                "{\"rating\":\"" + rating.name() + "\",\"vocabularyId\":" + vocabularyId + "}", at, null));
        return reviewXp.xpFor(rating);
    }

    /** A learner recalls a due word about as often as FSRS predicts; a new word is mostly guessed right. */
    private ReviewRating rate(StudentVocabularyProgress progress, LocalDateTime at, Random random) {
        double recall = progress.getLastReviewAt() == null ? 0.7 : wordMemory.recall(progress, at);
        double roll = random.nextDouble();
        if (roll < recall * 0.35) return ReviewRating.EASY;
        if (roll < recall) return ReviewRating.GOOD;
        return roll < recall + (1 - recall) * 0.5 ? ReviewRating.HARD : ReviewRating.AGAIN;
    }

    private static boolean isActive(DemoPersona persona, int daysAgo, Random random) {
        int sinceLast = daysAgo - persona.lastDaysAgo();
        if (sinceLast == persona.streakDays()) return false;
        return sinceLast < persona.streakDays() || random.nextDouble() < persona.activeChance();
    }

    static List<StudentVocabularyProgress> dueWords(Map<Long, StudentVocabularyProgress> memory,
                                                            LocalDateTime at, int cap) {
        return memory.values().stream()
                .filter(progress -> progress.getNextReviewAt() != null && !progress.getNextReviewAt().isAfter(at))
                .sorted(Comparator.comparing(StudentVocabularyProgress::getNextReviewAt))
                .limit(cap)
                .toList();
    }

    static StudentVocabularyProgress newProgress(long vocabularyId) {
        Vocabulary vocabulary = new Vocabulary();
        vocabulary.setId(vocabularyId);
        return StudentVocabularyProgress.builder().vocabulary(vocabulary).status(LearningStatus.NEW).build();
    }

    /** Words of the learner's level first, then the level below, each shuffled. */
    private static Deque<Long> unseenWords(Map<CefrLevel, List<Long>> pool, CefrLevel level, Random random) {
        Deque<Long> words = new ArrayDeque<>(shuffled(pool.getOrDefault(level, List.of()), random));
        if (level.ordinal() > 0) {
            words.addAll(shuffled(pool.getOrDefault(CefrLevel.values()[level.ordinal() - 1], List.of()), random));
        }
        return words;
    }

    private static Deque<Long> mergeLevel(Deque<Long> unseen, Map<CefrLevel, List<Long>> pool, CefrLevel level,
                                          Random random) {
        Deque<Long> merged = new ArrayDeque<>(shuffled(pool.getOrDefault(level, List.of()), random));
        merged.addAll(unseen);
        return merged;
    }

    private static List<Long> shuffled(List<Long> ids, Random random) {
        List<Long> copy = new ArrayList<>(ids);
        Collections.shuffle(copy, random);
        return copy;
    }

    static PendingEvent finalTest(long studentId, CefrLevel level, LocalDateTime at, Random random) {
        StringBuilder skills = new StringBuilder();
        String[] names = {"VOCABULARY", "GRAMMAR", "READING", "LISTENING", "PRONUNCIATION"};
        for (int i = 0; i < TOTAL_SKILLS; i++) {
            if (i > 0) skills.append(',');
            skills.append('"').append(names[i]).append("\":{\"score\":").append(64 + random.nextInt(16))
                    .append(",\"cefr\":\"").append(level.name()).append("\"}");
        }
        return new PendingEvent(UUID.randomUUID(), studentId, "FINAL_TEST_COMPLETED", "PLACEMENT_SESSION",
                "demo:" + UUID.randomUUID(), null, null, null, null,
                "{\"overallCefr\":\"" + level.name() + "\",\"skills\":{" + skills + "}}", at, null);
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
