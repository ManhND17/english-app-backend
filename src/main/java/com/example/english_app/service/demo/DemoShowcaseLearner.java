package com.example.english_app.service.demo;

import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapModuleDay;
import com.example.english_app.dto.response.roadmap.RoadmapResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.vocabulary.StudentVocabularyProgress;
import com.example.english_app.service.adaptive.roadmap.RoadmapContentSnapshotService;
import com.example.english_app.service.demo.DemoCatalog.ExampleWord;
import com.example.english_app.service.demo.DemoCatalog.Exercise;
import com.example.english_app.service.demo.DemoCatalog.Scenario;
import com.example.english_app.service.demo.DemoSeedStore.PendingEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A learner who works through two roadmaps: the first from start to finish, the second only part of the way, so the
 * account shows a finished path and one in progress. Each study day does the content of one roadmap stage-day through
 * the same learning events and consumers a real learner triggers, which is what moves the roadmap progress.
 */
@Component
@RequiredArgsConstructor
class DemoShowcaseLearner {

    /** Share of a calendar span that is study days; the rest are rest days. */
    private static final double ACTIVE_SHARE = 0.85;
    private static final int STREAK_DAYS = 24;
    private static final int REVIEW_CAP = 18;
    private static final int PRONUNCIATION_PASS_SCORE = 72;
    private static final int RETRIES_FOR_CORRECT_ANSWER = 4;
    private static final double EXTRA_EXERCISE_CHANCE = 0.3;
    private static final double EXTRA_PRONUNCIATION_CHANCE = 0.4;
    private static final double EXTRA_SPEAKING_CHANCE = 0.12;

    record StudyDay(int version, int stage, int day, List<Item> items) {
    }

    record Item(String type, long id) {
    }

    record Result(int activeDays, int firstStageDays, int secondStageDays, int missingContent) {
    }

    private final DemoSeedStore store;
    private final DemoLearnerSimulator simulator;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    /** Study days of a roadmap in the order its stages unlock; a stage's days follow the days its modules plan. */
    static List<StudyDay> studyDays(int version, RoadmapResponse roadmap) {
        List<StudyDay> days = new ArrayList<>();
        for (RoadmapMilestone stage : roadmap.getMilestones()) {
            Map<Integer, List<Item>> byDay = new LinkedHashMap<>();
            for (RoadmapModule module : stage.getModules()) {
                if (module.getDays() == null || module.getDays().isEmpty()) {
                    addItems(byDay.computeIfAbsent(1, key -> new ArrayList<>()), module, module.getContentItemIds());
                    continue;
                }
                for (RoadmapModuleDay day : module.getDays()) {
                    addItems(byDay.computeIfAbsent(day.getDayNumber(), key -> new ArrayList<>()), module,
                            day.getContentItemIds());
                }
            }
            byDay.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry ->
                    days.add(new StudyDay(version, stage.getWeekNumber(), entry.getKey(), entry.getValue())));
        }
        return days;
    }

    private static void addItems(List<Item> items, RoadmapModule module, List<Long> ids) {
        ids.forEach(id -> items.add(new Item(module.getType(), id)));
    }

    /**
     * Calendar of {@code span} days ending today with the given number of study days; the last days are never rest
     * days, so the streak is current.
     */
    static boolean[] studyCalendar(int span, int studyDays, Random random) {
        boolean[] active = new boolean[span];
        Arrays.fill(active, true);
        List<Integer> restable = new ArrayList<>();
        for (int i = 1; i < span - STREAK_DAYS; i++) restable.add(i);
        Collections.shuffle(restable, random);
        for (int i = 0; i < Math.min(span - studyDays, restable.size()); i++) active[restable.get(i)] = false;
        return active;
    }

    /** Without a second roadmap the learner stops once the first is done, just before its final test. */
    static int studyDayCount(RoadmapResponse first, RoadmapResponse second, double secondShare) {
        int firstDays = studyDays(1, first).size();
        return second == null ? firstDays : firstDays + secondStageDays(studyDays(2, second).size(), secondShare);
    }

    static int secondStageDays(int total, double share) {
        return Math.max(1, (int) Math.ceil(total * share));
    }

    static int calendarSpan(int studyDays) {
        return (int) Math.ceil(studyDays / ACTIVE_SHARE) + 2;
    }

    Result simulate(long studentId, CefrLevel firstLevel, RoadmapResponse first, RoadmapResponse second,
                    String secondJson, double secondShare, DemoCatalog catalog, DemoIds ids, LocalDate today,
                    Random random, LocalDateTime seedStartedAt) {
        CefrLevel secondLevel = CefrLevel.values()[Math.min(firstLevel.ordinal() + 1, CefrLevel.values().length - 1)];
        List<StudyDay> firstDays = studyDays(1, first);
        List<StudyDay> secondAll = second == null ? List.of() : studyDays(2, second);
        int secondCount = second == null ? 0 : secondStageDays(secondAll.size(), secondShare);
        List<StudyDay> plan = new ArrayList<>(firstDays);
        plan.addAll(secondAll.subList(0, secondCount));

        int span = calendarSpan(plan.size());
        boolean[] active = studyCalendar(span, plan.size(), random);
        List<StudyDay> reservedDays = new ArrayList<>(firstDays);
        reservedDays.addAll(secondAll);
        Lookup lookup = new Lookup(catalog, reservedDays);
        DemoRows rows = new DemoRows();
        DemoPractice practice = simulator.newPractice(catalog, ids, rows);
        Map<Long, StudentVocabularyProgress> memory = new LinkedHashMap<>();
        int missing = 0;
        int activeDays = 0;
        int streak = 0;
        int cursor = 0;
        LocalDate lastActive = null;
        boolean secondStarted = false;

        for (int i = 0; i < span && cursor < plan.size(); i++) {
            if (!active[i]) continue;
            LocalDate day = today.minusDays(span - 1L - i);
            LocalDateTime time = day.atTime(LocalTime.of(18, 0)).plusMinutes(random.nextInt(180));
            LocalDateTime latest = LocalDateTime.now(clock).minusHours(1);
            if (time.isAfter(latest)) time = latest.isBefore(day.atStartOfDay()) ? day.atStartOfDay() : latest;
            StudyDay study = plan.get(cursor++);
            rows.clear();
            List<PendingEvent> events = rows.events;
            List<StudentVocabularyProgress> touched = new ArrayList<>();
            int xp = 0;

            if (study.version() == 2 && !secondStarted) {
                secondStarted = true;
                events.add(DemoLearnerSimulator.finalTest(studentId, secondLevel, time, random));
                time = time.plusMinutes(25);
                store.activateRoadmap(studentId, 2, secondJson, secondLevel, time);
            }

            double skill = 0.6 + 0.3 * cursor / plan.size();
            for (StudentVocabularyProgress progress : DemoLearnerSimulator.dueWords(memory, time, REVIEW_CAP)) {
                xp += simulator.review(progress, time, random, simulator.reviewXp(), events, studentId);
                if (!touched.contains(progress)) touched.add(progress);
                time = time.plusSeconds(25);
            }
            Studied studied = studyItems(studentId, study.items(), lookup, practice, memory, touched, events, time,
                    skill, random);
            xp += studied.xp();
            time = studied.endedAt();
            missing += studied.missing();
            int[] extraXp = {0};
            time = extraPractice(studentId, study.version() == 1 ? firstLevel : secondLevel, lookup, practice, time,
                    skill, random, extraXp);
            xp += extraXp[0];
            if (events.isEmpty()) continue;
            streak = lastActive != null && lastActive.plusDays(1).equals(day) ? streak + 1 : 1;
            lastActive = day;
            simulator.writeDay(studentId, day, xp, time, touched, rows);
            simulator.recordStreakMilestone(studentId, streak, events.getLast());
            simulator.replay(events);
            store.dateRoadmapProgress(studentId, study.version(), seedStartedAt, time);
            activeDays++;
        }
        store.recordStudyMinutes(studentId);
        return new Result(activeDays, firstDays.size(), secondCount, missing);
    }

    record Studied(int xp, LocalDateTime endedAt, int missing) {
    }

    /** Does each roadmap item the way that counts it as done; words are retried until answered right. */
    Studied studyItems(long studentId, List<Item> items, Lookup lookup, DemoPractice practice,
                       Map<Long, StudentVocabularyProgress> memory, List<StudentVocabularyProgress> touched,
                       List<PendingEvent> events, LocalDateTime time, double skill, Random random) {
        int xp = 0;
        int missing = 0;
        for (Item item : items) {
            switch (item.type()) {
                case RoadmapContentSnapshotService.VOCABULARY -> {
                    StudentVocabularyProgress progress = memory.computeIfAbsent(item.id(),
                            DemoLearnerSimulator::newProgress);
                    // A roadmap counts only answers given since it was made, so a word known before is answered again.
                    int correctBefore = progress.getCorrectCount();
                    for (int attempt = 0; attempt < RETRIES_FOR_CORRECT_ANSWER
                            && progress.getCorrectCount() == correctBefore; attempt++) {
                        xp += simulator.review(progress, time, random, simulator.reviewXp(), events, studentId);
                        time = time.plusSeconds(25);
                        if (!touched.contains(progress)) touched.add(progress);
                    }
                }
                case RoadmapContentSnapshotService.READING, RoadmapContentSnapshotService.LISTENING,
                     RoadmapContentSnapshotService.GRAMMAR -> {
                    Exercise exercise = lookup.exercises.get(item.id());
                    DemoPractice.Outcome done = exercise == null ? null
                            : practice.exercise(studentId, exercise, time, skill, random);
                    if (done == null) missing++;
                    else time = done.endedAt().plusMinutes(1);
                }
                case RoadmapContentSnapshotService.IPA_PRONUNCIATION -> {
                    List<ExampleWord> words = lookup.wordsByPhoneme.getOrDefault((int) item.id(), List.of());
                    if (words.isEmpty()) {
                        missing++;
                        break;
                    }
                    int score = PRONUNCIATION_PASS_SCORE + random.nextInt(24);
                    DemoPractice.Outcome done = practice.pronunciation(studentId,
                            words.get(random.nextInt(words.size())), score, time, random);
                    xp += done.xp();
                    time = done.endedAt();
                }
                case RoadmapContentSnapshotService.SPEAKING -> {
                    Scenario scenario = lookup.scenarios.get((int) item.id());
                    if (scenario == null) {
                        missing++;
                        break;
                    }
                    DemoPractice.Outcome done = practice.speaking(studentId, scenario, time, skill, true, random);
                    xp += done.xp();
                    time = done.endedAt();
                }
                default -> missing++;
            }
        }
        return new Studied(xp, time, missing);
    }

    /**
     * Practice outside the roadmap, on content neither roadmap hands out, so it cannot finish a lesson ahead of its
     * stage. Skill exercises earn no XP; pronunciation and speaking add theirs to the day.
     */
    private LocalDateTime extraPractice(long studentId, CefrLevel level, Lookup lookup, DemoPractice practice,
                                        LocalDateTime time, double skill, Random random, int[] xpEarned) {
        if (random.nextDouble() < EXTRA_EXERCISE_CHANCE && !lookup.extraExercises.isEmpty()) {
            List<Exercise> pool = lookup.extraExercises.stream()
                    .filter(exercise -> Math.abs(exercise.level().ordinal() - level.ordinal()) <= 1).toList();
            if (!pool.isEmpty()) {
                DemoPractice.Outcome done = practice.exercise(studentId, pool.get(random.nextInt(pool.size())), time,
                        skill, random);
                if (done != null) time = done.endedAt().plusMinutes(1);
            }
        }
        if (random.nextDouble() < EXTRA_PRONUNCIATION_CHANCE && !lookup.extraWords.isEmpty()) {
            DemoPractice.Outcome done = practice.pronunciation(studentId,
                    lookup.extraWords.get(random.nextInt(lookup.extraWords.size())),
                    (int) Math.round(skill * 100 + random.nextGaussian() * 8), time, random);
            xpEarned[0] += done.xp();
            time = done.endedAt();
        }
        if (random.nextDouble() < EXTRA_SPEAKING_CHANCE && !lookup.extraScenarios.isEmpty()) {
            DemoPractice.Outcome done = practice.speaking(studentId,
                    lookup.extraScenarios.get(random.nextInt(lookup.extraScenarios.size())), time, skill - 0.1, false,
                    random);
            xpEarned[0] += done.xp();
            time = done.endedAt();
        }
        return time;
    }

    static final class Lookup {
        final Map<Long, Exercise> exercises = new HashMap<>();
        final Map<Integer, List<ExampleWord>> wordsByPhoneme;
        final Map<Integer, Scenario> scenarios = new HashMap<>();
        final List<Exercise> extraExercises;
        final List<ExampleWord> extraWords;
        final List<Scenario> extraScenarios;

        Lookup(DemoCatalog catalog, List<StudyDay> reservedDays) {
            catalog.exercisesByLevel().values().forEach(list -> list.forEach(e -> exercises.put(e.id(), e)));
            catalog.scenariosByLevel().values().forEach(list -> list.forEach(s -> scenarios.put(s.id(), s)));
            wordsByPhoneme = catalog.exampleWords().stream().collect(Collectors.groupingBy(ExampleWord::phonemeId));
            Set<String> reserved = reservedDays.stream().flatMap(day -> day.items().stream())
                    .map(item -> item.type() + ":" + item.id()).collect(Collectors.toSet());
            extraExercises = exercises.values().stream()
                    .filter(e -> !reserved.contains(e.skill() + ":" + e.id())).toList();
            extraWords = catalog.exampleWords().stream()
                    .filter(w -> !reserved.contains(RoadmapContentSnapshotService.IPA_PRONUNCIATION + ":" + w.phonemeId()))
                    .toList();
            extraScenarios = scenarios.values().stream()
                    .filter(s -> !reserved.contains(RoadmapContentSnapshotService.SPEAKING + ":" + s.id())).toList();
        }
    }
}
