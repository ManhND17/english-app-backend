package com.example.english_app.service.demo;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.service.demo.DemoCatalog.ExampleWord;
import com.example.english_app.service.demo.DemoCatalog.Exercise;
import com.example.english_app.service.demo.DemoCatalog.Item;
import com.example.english_app.service.demo.DemoCatalog.Scenario;
import com.example.english_app.service.demo.DemoSeedStore.PendingEvent;
import com.example.english_app.service.systemsetting.config.PronunciationXpConfig;
import com.example.english_app.service.systemsetting.config.SpeakingXpConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Builds one practice activity the way the app records it: the source row (attempt, pronunciation log, speaking
 * session) plus the learning event that names it, with the XP and time it is worth.
 */
final class DemoPractice {

    record Outcome(int xp, int measuredSeconds, LocalDateTime endedAt) {
    }

    @FunctionalInterface
    interface Factory {
        DemoPractice create(DemoCatalog catalog, DemoIds ids, DemoRows rows);
    }

    private static final int MAX_ATTEMPT_SECONDS = 1800;
    private static final String[] AI_REPLIES = {
            "Sure, no problem. Is there anything else you need?",
            "Great, let me check that for you.",
            "Of course! Could you tell me a little more?",
            "That sounds good. Anything else?",
            "Alright, I've got that. What else can I do for you?",
            "Perfect. Just a moment, please."};
    private static final String[] STRENGTHS = {
            "Bạn dùng được các mẫu câu lịch sự và giữ được mạch hội thoại.",
            "Câu trả lời rõ ràng, đúng trọng tâm tình huống.",
            "Từ vựng phù hợp với tình huống, phản hồi khá tự nhiên.",
            "Bạn chủ động đặt câu hỏi để hoàn thành mục tiêu."};
    private static final String[] WEAKNESSES = {
            "Câu còn ngắn, nên mở rộng thêm chi tiết.",
            "Đôi chỗ chưa dùng đúng thì của động từ.",
            "Nên dùng thêm từ nối để câu trôi chảy hơn.",
            "Còn bỏ sót một phần yêu cầu của tình huống."};
    private static final String[] FEEDBACK_HIGH = {
            "Bạn đã hoàn thành tốt tình huống. Hãy thử tình huống khó hơn để nâng trình độ.",
            "Hội thoại tự nhiên và đạt mục tiêu. Tiếp tục duy trì nhé!"};
    private static final String[] FEEDBACK_LOW = {
            "Bạn đã cố gắng, nhưng chưa đạt hết mục tiêu. Hãy dùng các câu gợi ý và thử lại.",
            "Hãy đọc kỹ mục tiêu trước khi bắt đầu và luyện lại tình huống này."};

    private final DemoCatalog catalog;
    private final DemoIds ids;
    private final DemoRows rows;
    private final ObjectMapper json;
    private final SpeakingXpConfig speakingXp;
    private final PronunciationXpConfig pronunciationXp;
    private final Map<Long, Integer> attemptsByExercise = new HashMap<>();
    private final Map<Long, LocalDateTime> lastAttemptAt = new HashMap<>();

    DemoPractice(DemoCatalog catalog, DemoIds ids, DemoRows rows, ObjectMapper json, SpeakingXpConfig speakingXp,
                 PronunciationXpConfig pronunciationXp) {
        this.catalog = catalog;
        this.ids = ids;
        this.rows = rows;
        this.json = json;
        this.speakingXp = speakingXp;
        this.pronunciationXp = pronunciationXp;
    }

    /** Numbers the next attempts after those a real learner already made. */
    void continueAttempts(Map<Long, Integer> lastAttemptNoByExercise) {
        attemptsByExercise.putAll(lastAttemptNoByExercise);
    }

    /** Null when no published exercise exists near the level. Skill exercises earn no XP in the app. */
    Outcome exercise(long studentId, CefrLevel level, LocalDateTime start, double skill, Random random) {
        List<Exercise> exercises = DemoCatalog.near(catalog.exercisesByLevel(), level);
        if (exercises.isEmpty()) return null;
        return exercise(studentId, exercises.get(random.nextInt(exercises.size())), start, skill, random);
    }

    /** Null when the exercise has no items to answer. */
    Outcome exercise(long studentId, Exercise exercise, LocalDateTime start, double skill, Random random) {
        if (exercise.items().isEmpty()) return null;
        int attemptNo = attemptsByExercise.merge(exercise.id(), 1, Integer::sum);
        LocalDateTime previous = lastAttemptAt.put(exercise.id(), start);
        boolean repeat = previous != null && Duration.between(previous, start).toHours() < 24;

        long attemptId = ids.next(DemoIds.ATTEMPTS);
        double chance = Math.min(0.97, skill + (attemptNo - 1) * 0.08);
        int correct = 0;
        for (Item item : exercise.items()) {
            boolean right = random.nextDouble() < chance;
            if (right) correct++;
            rows.answers.add(new DemoRows.Answer(attemptId, item.id(),
                    right ? item.expectedAnswer() : wrongAnswer(item, exercise, random), right));
        }
        int total = exercise.items().size();
        int score = Math.round(100f * correct / total);
        int seconds = Math.min(MAX_ATTEMPT_SECONDS, total * (35 + random.nextInt(50)));
        LocalDateTime end = start.plusSeconds(seconds);
        rows.attempts.add(new DemoRows.Attempt(attemptId, exercise.id(), studentId, attemptNo, start, end, seconds,
                correct, total, score, repeat));

        ObjectNode payload = json.createObjectNode()
                .put("exerciseId", exercise.id())
                .put("exerciseVersion", exercise.version())
                .put("title", exercise.title())
                .put("skill", exercise.skill())
                .put("cefr", exercise.level().name())
                .put("correctCount", correct)
                .put("totalCount", total)
                .put("attemptNo", attemptNo)
                .put("repeatWithin24h", repeat);
        if (exercise.topicId() != null) payload.put("topicId", exercise.topicId());
        if (exercise.grammarPointId() != null) payload.put("grammarPointId", exercise.grammarPointId());
        rows.events.add(new PendingEvent(UUID.randomUUID(), studentId, "SKILL_EXERCISE_COMPLETED",
                "SKILL_EXERCISE_ATTEMPT", Long.toString(attemptId), exercise.skill(), "SKILL_EXERCISE", exercise.id(),
                score, payload.toString(), end, seconds));
        return new Outcome(0, seconds, end);
    }

    Outcome pronunciation(long studentId, LocalDateTime at, double skill, Random random) {
        List<ExampleWord> words = catalog.exampleWords();
        if (words.isEmpty()) return null;
        ExampleWord word = words.get(random.nextInt(words.size()));
        return pronunciation(studentId, word, clamp((int) Math.round(skill * 100 + random.nextGaussian() * 9)), at, random);
    }

    Outcome pronunciation(long studentId, ExampleWord word, int overall, LocalDateTime at, Random random) {
        int fluency = clamp(overall + random.nextInt(11) - 5);
        int completeness = clamp(overall + 5 + random.nextInt(8));
        long logId = ids.next(DemoIds.PRONUNCIATION_LOGS);
        rows.pronunciationLogs.add(new DemoRows.PronunciationLog(logId, studentId, word.id(), overall, fluency,
                completeness, overall >= 60 && random.nextDouble() < 0.8, at));
        ObjectNode payload = json.createObjectNode().put("exampleWordId", word.id()).put("phonemeId", word.phonemeId());
        rows.events.add(new PendingEvent(UUID.randomUUID(), studentId, "PRONUNCIATION_PRACTICED", "PRONUNCIATION_LOG",
                Long.toString(logId), "PRONUNCIATION", "EXAMPLE_WORD", word.id(), overall, payload.toString(), at, null));
        int seconds = 20 + random.nextInt(40);
        return new Outcome(pronunciationXp.tierXp((short) overall), seconds, at.plusSeconds(seconds));
    }

    Outcome speaking(long studentId, CefrLevel level, LocalDateTime start, double skill, Random random) {
        List<Scenario> scenarios = DemoCatalog.near(catalog.scenariosByLevel(), level);
        if (scenarios.isEmpty()) return null;
        return speaking(studentId, scenarios.get(random.nextInt(scenarios.size())), start, skill, false, random);
    }

    /** A learner who must complete the scenario reaches every goal, as one finishing a roadmap lesson would. */
    Outcome speaking(long studentId, Scenario scenario, LocalDateTime start, double skill, boolean mustComplete,
                     Random random) {
        long sessionId = ids.next(DemoIds.SPEAKING_SESSIONS);
        List<String> hints = new ArrayList<>(scenario.hints());
        if (hints.isEmpty()) hints.add("Hello, could you help me, please?");
        boolean complete = mustComplete || random.nextDouble() < skill + 0.15;
        int spoken = complete ? hints.size() : Math.max(1, hints.size() - 1 - random.nextInt(Math.max(1, hints.size() - 1)));
        int hintsUsed = random.nextDouble() < 0.4 ? 1 + random.nextInt(2) : 0;

        LocalDateTime time = start;
        int index = 1;
        addTurn(sessionId, index++, "AI", "Hello! I'm " + scenario.aiRoleName() + ". How can I help you today?", time,
                null);
        Long evidenceTurn = null;
        String evidence = null;
        for (int i = 0; i < spoken; i++) {
            time = time.plusSeconds(20 + random.nextInt(25));
            String text = hints.get(i);
            long turnId = addTurn(sessionId, index++, "STUDENT", text, time, random);
            if (i == spoken - 1) {
                evidenceTurn = turnId;
                evidence = text;
            }
            time = time.plusSeconds(6 + random.nextInt(6));
            addTurn(sessionId, index++, "AI", AI_REPLIES[random.nextInt(AI_REPLIES.length)], time, null);
        }

        String[] goals = scenario.goal().split("[;\n]+");
        ObjectNode report = json.createObjectNode();
        ArrayNode criteria = report.putArray("criteria");
        int achieved = 0;
        for (int i = 0; i < goals.length; i++) {
            String goal = goals[i].strip();
            if (goal.isEmpty()) continue;
            boolean met = complete || (i < goals.length - 1 && random.nextBoolean());
            ObjectNode criterion = criteria.addObject().put("goal_index", criteria.size() - 1).put("achieved", met)
                    .put("goal", goal)
                    .put("explanation", met ? "Người học đã thực hiện được yêu cầu này trong hội thoại."
                            : "Người học chưa thực hiện yêu cầu này.");
            if (met) {
                criterion.put("turn_id", evidenceTurn).put("evidence", evidence);
                achieved++;
            } else {
                criterion.putNull("turn_id").put("evidence", "");
            }
        }
        int taskCompletion = criteria.isEmpty() ? 0 : Math.round(100f * achieved / criteria.size());
        report.putObject("general_feedback")
                .put("strengths", STRENGTHS[random.nextInt(STRENGTHS.length)])
                .put("weaknesses", WEAKNESSES[random.nextInt(WEAKNESSES.length)])
                .put("overall_feedback", taskCompletion >= 70 ? FEEDBACK_HIGH[random.nextInt(FEEDBACK_HIGH.length)]
                        : FEEDBACK_LOW[random.nextInt(FEEDBACK_LOW.length)]);
        report.put("task_completion_score", taskCompletion);
        int words = hints.subList(0, spoken).stream().mapToInt(text -> text.split("\\s+").length).sum();
        report.putObject("fluency").put("wordCount", words).put("fillerCount", random.nextInt(3))
                .put("cefr", scenario.level().name()).put("scoreStatus", "INSUFFICIENT_DATA")
                .put("measurementStatus", "INSUFFICIENT_DATA").put("pauseStatus", "UNAVAILABLE");
        report.put("intonationStatus", "NOT_ASSESSED");

        LocalDateTime end = time.plusSeconds(30);
        int xp = speakingXp.xpFor(false, hintsUsed);
        rows.speakingSessions.add(new DemoRows.SpeakingSession(sessionId, studentId, scenario.id(), start, end,
                report.toString(), taskCompletion, hintsUsed, xp, scenario.snapshotJson()));
        ObjectNode payload = json.createObjectNode().put("sessionId", sessionId).put("scenarioId", scenario.id())
                .put("hintUsedCount", hintsUsed);
        rows.events.add(new PendingEvent(UUID.randomUUID(), studentId, "SPEAKING_SESSION_EVALUATED", "SPEAKING_SESSION",
                Long.toString(sessionId), "SPEAKING", "SCENARIO", (long) scenario.id(), taskCompletion,
                payload.toString(), end, null));
        return new Outcome(xp, (int) Duration.between(start, end).getSeconds(), end);
    }

    private long addTurn(long sessionId, int index, String speaker, String text, LocalDateTime at, Random random) {
        long id = ids.next(DemoIds.SPEAKING_TURNS);
        Double duration = random == null ? null : text.split("\\s+").length * (0.45 + random.nextDouble() * 0.2);
        rows.speakingTurns.add(new DemoRows.SpeakingTurn(id, sessionId, index, speaker, text, at, duration));
        return id;
    }

    private static String wrongAnswer(Item item, Exercise exercise, Random random) {
        return switch (item.type()) {
            case "MULTIPLE_CHOICE" -> otherOption(item, random);
            case "TRUE_FALSE_NG" -> other(List.of("TRUE", "FALSE", "NOT_GIVEN"), item.expectedAnswer(), random);
            case "ORDERING" -> shuffledWords(item.expectedAnswer(), random);
            default -> exercise.items().stream()
                    .filter(other -> other.type().equals(item.type()) && !other.expectedAnswer().equals(item.expectedAnswer()))
                    .map(Item::expectedAnswer)
                    .findAny()
                    .orElse("");
        };
    }

    private static String otherOption(Item item, Random random) {
        List<String> keys = item.optionKeys().isEmpty() ? List.of("A", "B", "C", "D") : item.optionKeys();
        return other(keys, item.expectedAnswer(), random);
    }

    private static String other(List<String> values, String expected, Random random) {
        List<String> candidates = values.stream().filter(value -> !value.equalsIgnoreCase(expected)).toList();
        return candidates.isEmpty() ? "" : candidates.get(random.nextInt(candidates.size()));
    }

    private static String shuffledWords(String sentence, Random random) {
        List<String> words = new ArrayList<>(List.of(sentence.split(" ")));
        if (words.size() < 2) return "";
        Collections.swap(words, 0, 1 + random.nextInt(words.size() - 1));
        return String.join(" ", words);
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(100, value));
    }
}
