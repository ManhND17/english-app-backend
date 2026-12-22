package com.example.english_app.service.demo;

import com.example.english_app.dto.response.demo.DemoRoadmapCompletionResponse;
import com.example.english_app.dto.response.demo.DemoRoadmapCompletionStatusResponse;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapResponse;
import com.example.english_app.entity.vocabulary.StudentVocabularyProgress;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import com.example.english_app.service.adaptive.roadmap.RoadmapContentCompletion;
import com.example.english_app.service.adaptive.roadmap.RoadmapContentSnapshotService;
import com.example.english_app.service.adaptive.roadmap.RoadmapProgressService;
import com.example.english_app.service.demo.DemoShowcaseLearner.Item;
import com.example.english_app.service.demo.DemoShowcaseLearner.StudyDay;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * Finishes the current roadmap of an existing student, for a demo: content deleted since the roadmap was made is
 * swapped for available content first, then every lesson not yet done is done through the same learning events the
 * app records, spread over the days since the roadmap was made. The final test is left for the
 * student to take. The account is not registered as seeded, so a reseed never deletes it.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DemoRoadmapFinisher {

    private static final double SKILL = 0.82;
    private static final LocalTime EVENING = LocalTime.of(18, 0);
    private static final LocalTime MORNING = LocalTime.of(7, 0);

    private final DemoSeedStore store;
    private final DemoShowcaseLearner learner;
    private final DemoLearnerSimulator simulator;
    private final DemoStudentSeeder reseeder;
    private final DemoShowcaseSeeder showcaseSeeder;
    private final RoadmapProgressService roadmapProgress;
    private final RoadmapContentCompletion completion;
    private final StudentVocabularyProgressRepository vocabularyProgress;
    private final RoadmapContentSnapshotService snapshots;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile DemoRoadmapCompletionStatusResponse status =
            new DemoRoadmapCompletionStatusResponse(false, null, null, null, null);

    public DemoRoadmapCompletionStatusResponse status() {
        return status;
    }

    /** Runs on its own thread for the reason {@link DemoStudentSeeder#startReseed()} does. */
    public DemoRoadmapCompletionStatusResponse start(String email) {
        if (reseeder.status().running() || showcaseSeeder.status().running() || !running.compareAndSet(false, true)) {
            throw ErrorCode.DEMO_SEEDER_RUNNING.toException();
        }
        DemoSeedStore.CurrentRoadmap current;
        try {
            current = store.currentRoadmap(email);
            if (current == null) throw ErrorCode.USER_NOT_FOUND.toException();
            if (!current.ready()) throw ErrorCode.ROADMAP_NOT_GENERATED.toException();
        } catch (RuntimeException exception) {
            running.set(false);
            throw exception;
        }
        LocalDateTime startedAt = LocalDateTime.now(clock);
        // The run may end before this method returns, so the caller gets this snapshot rather than the live status.
        DemoRoadmapCompletionStatusResponse started = new DemoRoadmapCompletionStatusResponse(
                true, startedAt, null, status.lastResult(), status.lastError());
        status = started;
        Thread.ofVirtual().name("demo-roadmap-finisher").start(() -> {
            DemoRoadmapCompletionResponse result = null;
            String error = null;
            try {
                result = run(email, current, startedAt);
            } catch (Exception exception) {
                log.error("Finishing the demo roadmap failed", exception);
                error = exception.getMessage();
            } finally {
                status = new DemoRoadmapCompletionStatusResponse(false, startedAt, LocalDateTime.now(clock), result,
                        error);
                running.set(false);
            }
        });
        return started;
    }

    DemoRoadmapCompletionResponse run(String email, DemoSeedStore.CurrentRoadmap current, LocalDateTime startedAt) {
        long started = System.currentTimeMillis();
        long studentId = current.studentId();
        roadmapProgress.compute(studentId);
        DemoCatalog catalog = store.loadCatalog();
        int replaced = replaceUnavailableContent(studentId, current.version(), catalog);
        RoadmapResponse roadmap = roadmapProgress.compute(studentId).roadmap();
        List<StudyDay> allDays = DemoShowcaseLearner.studyDays(current.version(), roadmap);
        List<StudyDay> remaining = remainingDays(studentId, allDays);
        int items = remaining.stream().mapToInt(day -> day.items().size()).sum();

        LocalDate today = LocalDate.now(clock);
        List<LocalDate> dates = schedule(remaining.size(), current.generatedAt().toLocalDate(), today);
        DemoShowcaseLearner.Lookup lookup = new DemoShowcaseLearner.Lookup(catalog, allDays);
        DemoRows rows = new DemoRows();
        DemoPractice practice = simulator.newPractice(catalog, new DemoIds(store), rows);
        practice.continueAttempts(store.lastAttemptNumbers(studentId));
        Map<Long, StudentVocabularyProgress> memory = knownWords(studentId, remaining);
        Random random = new Random(studentId);

        int missing = 0;
        LocalDateTime time = current.generatedAt().plusMinutes(10);
        for (int i = 0; i < remaining.size(); i++) {
            LocalDate day = dates.get(i);
            boolean sharesDay = (i > 0 && dates.get(i - 1).equals(day))
                    || (i + 1 < dates.size() && dates.get(i + 1).equals(day));
            LocalDateTime planned = day.atTime(sharesDay ? MORNING : EVENING).plusMinutes(random.nextInt(90));
            if (planned.isAfter(time)) time = planned;
            LocalDate activityDay = time.toLocalDate();
            rows.clear();
            List<StudentVocabularyProgress> touched = new ArrayList<>();
            DemoShowcaseLearner.Studied studied = learner.studyItems(studentId, remaining.get(i).items(), lookup,
                    practice, memory, touched, rows.events, time, SKILL, random);
            time = studied.endedAt().plusMinutes(2);
            missing += studied.missing();
            if (rows.events.isEmpty()) continue;
            simulator.writeDay(studentId, activityDay, studied.xp(), studied.endedAt(), touched, rows);
            simulator.replay(rows.events);
            store.dateRoadmapProgress(studentId, current.version(), startedAt, studied.endedAt());
        }
        store.recordStudyMinutes(studentId);

        int percent = (int) Math.round(roadmapProgress.compute(studentId).progress().getPercentCompleted());
        int calendarDays = (int) dates.stream().distinct().count();
        log.info("Demo roadmap finished: {} items over {} days, {}%", items, calendarDays, percent);
        return new DemoRoadmapCompletionResponse(email, current.version(), items, remaining.size(), calendarDays,
                percent, replaced, missing, System.currentTimeMillis() - started);
    }

    /** Runs after a first compute, which stores any upgrade of a legacy roadmap, so this edits the final shape. */
    private int replaceUnavailableContent(long studentId, int version, DemoCatalog catalog) {
        RoadmapResponse stored = read(store.roadmapJson(studentId));
        Map<RoadmapModule, List<Long>> before = new IdentityHashMap<>();
        stored.getMilestones().forEach(stage -> stage.getModules().forEach(module ->
                before.put(module, module.getContentItemIds())));
        List<RoadmapModule> changed = DemoRoadmapRepair.replaceUnavailable(stored, catalog);
        if (changed.isEmpty()) return 0;
        int replaced = 0;
        for (RoadmapModule module : changed) {
            List<Long> old = before.get(module);
            for (int i = 0; i < old.size(); i++) {
                if (!old.get(i).equals(module.getContentItemIds().get(i))) replaced++;
            }
            module.setContentVersion(snapshots.contentVersion(module.getContentItemIds()));
        }
        try {
            store.replaceRoadmapJson(studentId, version, objectMapper.writeValueAsString(stored));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot serialize roadmap", exception);
        }
        log.info("Replaced {} unavailable roadmap items for the demo roadmap", replaced);
        return replaced;
    }

    private RoadmapResponse read(String json) {
        try {
            return objectMapper.readValue(json, RoadmapResponse.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot parse roadmap JSON", exception);
        }
    }

    /** Study days with only the lessons the student has not done yet; days left empty are dropped. */
    private List<StudyDay> remainingDays(long studentId, List<StudyDay> days) {
        Map<String, Set<Long>> idsByType = new HashMap<>();
        days.forEach(day -> day.items().forEach(item ->
                idsByType.computeIfAbsent(item.type(), type -> new HashSet<>()).add(item.id())));
        Map<String, Set<Long>> done = new HashMap<>();
        idsByType.forEach((type, ids) -> done.put(type, completion.doneIds(studentId, type, ids)));
        List<StudyDay> remaining = new ArrayList<>();
        for (StudyDay day : days) {
            List<Item> open = day.items().stream()
                    .filter(item -> !done.getOrDefault(item.type(), Set.of()).contains(item.id())).toList();
            if (!open.isEmpty()) remaining.add(new StudyDay(day.version(), day.stage(), day.day(), open));
        }
        return remaining;
    }

    /**
     * One date per study day, oldest first, from the day the roadmap was made up to yesterday (today when it was made
     * today), so the student can still study today without the history running into the future. With fewer dates than
     * study days, several study days share a date.
     */
    static List<LocalDate> schedule(int studyDays, LocalDate from, LocalDate today) {
        LocalDate last = from.isBefore(today) ? today.minusDays(1) : today;
        int available = (int) ChronoUnit.DAYS.between(from, last) + 1;
        int span = Math.max(1, Math.min(available, DemoShowcaseLearner.calendarSpan(studyDays)));
        List<LocalDate> dates = new ArrayList<>(studyDays);
        for (int k = 0; k < studyDays; k++) {
            long back = (long) (studyDays - 1 - k) * span / studyDays;
            dates.add(last.minusDays(back));
        }
        return dates;
    }

    /** The student's own memory of the roadmap words, so a word already seen keeps its history. */
    private Map<Long, StudentVocabularyProgress> knownWords(long studentId, List<StudyDay> days) {
        Set<Long> words = days.stream().flatMap(day -> day.items().stream())
                .filter(item -> RoadmapContentSnapshotService.VOCABULARY.equals(item.type()))
                .map(Item::id).collect(Collectors.toSet());
        Map<Long, StudentVocabularyProgress> memory = new LinkedHashMap<>();
        if (words.isEmpty()) return memory;
        vocabularyProgress.findByStudentIdAndVocabularyIdIn(studentId, words)
                .forEach(progress -> memory.put(progress.getVocabulary().getId(), progress));
        return memory;
    }
}
