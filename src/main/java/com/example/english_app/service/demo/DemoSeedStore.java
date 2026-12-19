package com.example.english_app.service.demo;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.vocabulary.StudentVocabularyProgress;
import com.example.english_app.service.demo.DemoCatalog.ExampleWord;
import com.example.english_app.service.demo.DemoCatalog.Exercise;
import com.example.english_app.service.demo.DemoCatalog.Item;
import com.example.english_app.service.demo.DemoCatalog.Scenario;
import com.example.english_app.service.user.AccountDataPurgeService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Array;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
class DemoSeedStore {

    private static final int BATCH_SIZE = 500;

    /**
     * A learning event of a simulated learner. Replayed events are written already claimed, so the worker never races
     * them; the claim time must be the app's now (not the event time, not the database clock), or stale-claim
     * recovery takes the event back mid-replay.
     */
    record PendingEvent(UUID id, long studentId, String type, String source, String reference, String skill,
                        String entityType, Long entityId, Integer score, String payloadJson, LocalDateTime occurredAt,
                        Integer durationSeconds) {
    }

    record NewUser(String email, String fullName, String passwordHash, String role, String provider,
                   String providerId, boolean onboardingCompleted, LocalDateTime createdAt) {
    }

    record Onboarding(long studentId, CefrLevel level, boolean skipped, int score, int dailyGoalXp,
                      LocalDateTime completedAt) {
    }

    record Stats(long studentId, int totalXp, int currentStreak, int longestStreak, LocalDate lastActivity,
                 LocalDateTime updatedAt) {
    }

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    List<Long> seededAccountIds() {
        return jdbc.queryForList("SELECT user_id FROM demo_seed_accounts ORDER BY user_id", Long.class);
    }

    List<Long> seededAccountIds(String kind) {
        return jdbc.queryForList("SELECT user_id FROM demo_seed_accounts WHERE kind = ? ORDER BY user_id", Long.class,
                kind);
    }

    boolean hasSeededAccounts() {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM demo_seed_accounts)",
                Boolean.class));
    }

    /** Lower-cased addresses already taken by any account, seeded or real. */
    List<String> existingEmails() {
        return jdbc.queryForList("SELECT lower(email) FROM users", String.class);
    }

    long createUser(NewUser user, String kind) {
        Long id = jdbc.queryForObject("""
                INSERT INTO users (email, full_name, password_hash, role, provider, provider_id, locale, is_active,
                                   onboarding_completed, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'vi', TRUE, ?, ?, ?)
                RETURNING id
                """, Long.class, user.email(), user.fullName(), user.passwordHash(), user.role(), user.provider(),
                user.providerId(), user.onboardingCompleted(), Timestamp.valueOf(user.createdAt()),
                Timestamp.valueOf(user.createdAt()));
        long userId = id == null ? 0 : id;
        jdbc.update("INSERT INTO demo_seed_accounts (user_id, kind) VALUES (?, ?)", userId, kind);
        return userId;
    }

    void createOnboarding(Onboarding o) {
        String cefr = o.skipped() ? null : o.level().name();
        Timestamp completed = Timestamp.valueOf(o.completedAt());
        Timestamp placementAt = o.skipped() ? null : completed;
        jdbc.update("""
                INSERT INTO student_onboarding (student_id, onboarding_completed, onboarding_completed_at, daily_goal_xp,
                    placement_cefr_level, placement_completed_at, is_placement_skipped,
                    placement_vocab_score, placement_vocab_cefr, placement_grammar_score, placement_grammar_cefr,
                    placement_reading_score, placement_reading_cefr, placement_listening_score, placement_listening_cefr,
                    placement_pronunciation_score, placement_pronunciation_cefr,
                    roadmap_generation_version, roadmap_generation_attempts)
                VALUES (?, TRUE, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0)
                """, o.studentId(), completed, o.dailyGoalXp(), cefr, placementAt, o.skipped(),
                score(o, 0), cefr, score(o, -4), cefr, score(o, 3), cefr, score(o, -6), cefr, score(o, -8), cefr);
    }

    private static Integer score(Onboarding o, int delta) {
        return o.skipped() ? null : Math.max(0, Math.min(100, o.score() + delta));
    }

    List<Long> nextIds(String sequence, int count) {
        return jdbc.queryForList("SELECT nextval(CAST(? AS regclass)) FROM generate_series(1, ?)", Long.class,
                sequence, count);
    }

    DemoCatalog loadCatalog() {
        Map<CefrLevel, List<Long>> vocabulary = new EnumMap<>(CefrLevel.class);
        jdbc.query("SELECT id, cefr_level FROM vocabulary WHERE status = 'PUBLISHED' AND cefr_level IS NOT NULL ORDER BY id",
                rs -> {
                    vocabulary.computeIfAbsent(CefrLevel.valueOf(rs.getString("cefr_level")), l -> new ArrayList<>())
                            .add(rs.getLong("id"));
                });
        return new DemoCatalog(vocabulary, exercises(), exampleWords(), scenarios());
    }

    private Map<CefrLevel, List<Exercise>> exercises() {
        Map<Long, List<Item>> items = new LinkedHashMap<>();
        jdbc.query("""
                SELECT i.exercise_id, i.id, i.item_type, i.expected_answer, i.options
                FROM skill_exercise_items i JOIN skill_exercises e ON e.id = i.exercise_id
                WHERE e.status = 'PUBLISHED' AND e.content_scope = 'SYSTEM'
                ORDER BY i.exercise_id, i.position
                """, rs -> {
            items.computeIfAbsent(rs.getLong("exercise_id"), k -> new ArrayList<>()).add(new Item(rs.getLong("id"),
                    rs.getString("item_type"), rs.getString("expected_answer"), optionKeys(rs.getString("options"))));
        });
        Map<CefrLevel, List<Exercise>> byLevel = new EnumMap<>(CefrLevel.class);
        jdbc.query("""
                SELECT id, skill, cefr_level, version, title, topic_id, grammar_point_id FROM skill_exercises
                WHERE status = 'PUBLISHED' AND content_scope = 'SYSTEM' ORDER BY id
                """, rs -> {
            long id = rs.getLong("id");
            CefrLevel level = CefrLevel.valueOf(rs.getString("cefr_level"));
            byLevel.computeIfAbsent(level, l -> new ArrayList<>()).add(new Exercise(id, rs.getString("skill"), level,
                    rs.getInt("version"), rs.getString("title"), rs.getObject("topic_id", Integer.class),
                    rs.getObject("grammar_point_id", Integer.class), items.getOrDefault(id, List.of())));
        });
        return byLevel;
    }

    private List<String> optionKeys(String options) {
        if (options == null) return List.of();
        try {
            List<String> keys = new ArrayList<>();
            for (JsonNode option : json.readTree(options)) {
                if (option.hasNonNull("key")) keys.add(option.get("key").asText());
            }
            return keys;
        } catch (Exception e) {
            return List.of();
        }
    }

    private List<ExampleWord> exampleWords() {
        return jdbc.query("SELECT id, phoneme_id, word FROM ipa_example_words WHERE content_scope = 'SYSTEM' ORDER BY id",
                (rs, i) -> new ExampleWord(rs.getLong("id"), rs.getInt("phoneme_id"), rs.getString("word")));
    }

    private Map<CefrLevel, List<Scenario>> scenarios() {
        Map<CefrLevel, List<Scenario>> byLevel = new EnumMap<>(CefrLevel.class);
        jdbc.query("""
                SELECT id, title_en, ai_role_name, ai_system_prompt, context_description, goal_description,
                       hint_phrases_json, cefr_level
                FROM speaking_scenarios
                WHERE owner_id IS NULL AND is_active AND deleted_at IS NULL AND content_scope = 'SYSTEM'
                  AND review_status = 'APPROVED' AND goal_description IS NOT NULL
                ORDER BY id
                """, rs -> {
            CefrLevel level = CefrLevel.valueOf(rs.getString("cefr_level"));
            List<String> hints = hints(rs.getString("hint_phrases_json"));
            ObjectNode snapshot = json.createObjectNode()
                    .put("prompt", rs.getString("ai_system_prompt"))
                    .put("context", rs.getString("context_description"))
                    .put("persona", rs.getString("ai_role_name"))
                    .put("goal", rs.getString("goal_description"))
                    .put("cefr", level.name());
            snapshot.set("hints", json.valueToTree(hints));
            byLevel.computeIfAbsent(level, l -> new ArrayList<>()).add(new Scenario(rs.getInt("id"), level,
                    rs.getString("title_en"), snapshot.toString(), rs.getString("goal_description"), hints,
                    rs.getString("ai_role_name")));
        });
        return byLevel;
    }

    private List<String> hints(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        try {
            return json.readValue(raw, new TypeReference<List<String>>() { });
        } catch (Exception e) {
            return List.of();
        }
    }

    void saveProgress(long studentId, List<StudentVocabularyProgress> rows) {
        jdbc.batchUpdate("""
                INSERT INTO student_vocabulary_progress (student_id, vocabulary_id, status, next_review_at, correct_count,
                    incorrect_count, last_practiced_at, fsrs_stability, fsrs_difficulty, fsrs_state, last_review_at,
                    typed_correct_count, last_typed_correct_at, usage_correct_count, last_usage_correct_at, status_changed_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (student_id, vocabulary_id) DO UPDATE SET
                    status = EXCLUDED.status, next_review_at = EXCLUDED.next_review_at,
                    correct_count = EXCLUDED.correct_count, incorrect_count = EXCLUDED.incorrect_count,
                    last_practiced_at = EXCLUDED.last_practiced_at, fsrs_stability = EXCLUDED.fsrs_stability,
                    fsrs_difficulty = EXCLUDED.fsrs_difficulty, fsrs_state = EXCLUDED.fsrs_state,
                    last_review_at = EXCLUDED.last_review_at, typed_correct_count = EXCLUDED.typed_correct_count,
                    last_typed_correct_at = EXCLUDED.last_typed_correct_at,
                    usage_correct_count = EXCLUDED.usage_correct_count,
                    last_usage_correct_at = EXCLUDED.last_usage_correct_at, status_changed_at = EXCLUDED.status_changed_at
                """, rows, BATCH_SIZE, (ps, row) -> {
            ps.setLong(1, studentId);
            ps.setLong(2, row.getVocabulary().getId());
            ps.setString(3, row.getStatus().name());
            ps.setTimestamp(4, timestamp(row.getNextReviewAt()));
            ps.setShort(5, row.getCorrectCount());
            ps.setShort(6, row.getIncorrectCount());
            ps.setTimestamp(7, timestamp(row.getLastPracticedAt()));
            ps.setBigDecimal(8, row.getFsrsStability());
            ps.setBigDecimal(9, row.getFsrsDifficulty());
            ps.setString(10, row.getFsrsState() == null ? null : row.getFsrsState().name());
            ps.setTimestamp(11, timestamp(row.getLastReviewAt()));
            ps.setShort(12, row.getTypedCorrectCount());
            ps.setTimestamp(13, timestamp(row.getLastTypedCorrectAt()));
            ps.setShort(14, row.getUsageCorrectCount());
            ps.setTimestamp(15, timestamp(row.getLastUsageCorrectAt()));
            ps.setTimestamp(16, timestamp(row.getStatusChangedAt()));
        });
    }

    /** XP of one day, credited on that day so weekly leagues and period leaderboards see it where it was earned. */
    void awardXp(long studentId, LocalDate day, int xp, LocalDateTime at) {
        jdbc.update("""
                INSERT INTO student_stats (student_id, total_xp, current_streak, longest_streak, streak_freeze_count,
                                           total_study_minutes, updated_at)
                VALUES (?, ?, 0, 0, 0, 0, ?)
                ON CONFLICT (student_id) DO UPDATE SET total_xp = student_stats.total_xp + EXCLUDED.total_xp,
                                                       updated_at = EXCLUDED.updated_at
                """, studentId, xp, Timestamp.valueOf(at));
        jdbc.update("""
                INSERT INTO student_daily_activity (student_id, activity_date, measured_seconds, estimated_seconds,
                                                    activity_count, xp_earned, updated_at)
                VALUES (?, ?, 0, 0, 0, ?, ?)
                ON CONFLICT (student_id, activity_date) DO UPDATE SET
                    xp_earned = student_daily_activity.xp_earned + EXCLUDED.xp_earned, updated_at = EXCLUDED.updated_at
                """, studentId, Date.valueOf(day), xp, Timestamp.valueOf(at));
    }

    void recordStudyMinutes(long studentId) {
        jdbc.update("""
                UPDATE student_stats SET total_study_minutes = (
                    SELECT COALESCE(SUM(measured_seconds + estimated_seconds), 0) / 60
                    FROM student_daily_activity WHERE student_id = ?)
                WHERE student_id = ?
                """, studentId, studentId);
    }

    /** Source rows of practice (attempts, pronunciation logs, speaking sessions) that learning events point at. */
    void insertPractice(DemoRows rows) {
        jdbc.batchUpdate("""
                INSERT INTO skill_exercise_attempts (id, exercise_id, student_id, attempt_no, status, started_at,
                    submitted_at, duration_seconds, correct_count, total_count, score, repeat_within_24h)
                VALUES (?, ?, ?, ?, 'SUBMITTED', ?, ?, ?, ?, ?, ?, ?)
                """, rows.attempts, BATCH_SIZE, (ps, a) -> {
            ps.setLong(1, a.id());
            ps.setLong(2, a.exerciseId());
            ps.setLong(3, a.studentId());
            ps.setInt(4, a.attemptNo());
            ps.setTimestamp(5, Timestamp.valueOf(a.startedAt()));
            ps.setTimestamp(6, Timestamp.valueOf(a.submittedAt()));
            ps.setInt(7, a.durationSeconds());
            ps.setInt(8, a.correct());
            ps.setInt(9, a.total());
            ps.setInt(10, a.score());
            ps.setBoolean(11, a.repeatWithin24h());
        });
        jdbc.batchUpdate("""
                INSERT INTO skill_exercise_attempt_answers (attempt_id, item_id, answer, is_correct) VALUES (?, ?, ?, ?)
                """, rows.answers, BATCH_SIZE, (ps, a) -> {
            ps.setLong(1, a.attemptId());
            ps.setLong(2, a.itemId());
            ps.setString(3, a.answer());
            ps.setBoolean(4, a.correct());
        });
        jdbc.batchUpdate("""
                INSERT INTO pronunciation_practice_logs (id, student_id, practice_type, ref_id, overall_score,
                    fluency_score, completeness_score, stress_correct, practiced_at)
                VALUES (?, ?, 'IPA_PHONEME', ?, ?, ?, ?, ?, ?)
                """, rows.pronunciationLogs, BATCH_SIZE, (ps, l) -> {
            ps.setLong(1, l.id());
            ps.setLong(2, l.studentId());
            ps.setLong(3, l.exampleWordId());
            ps.setInt(4, l.overall());
            ps.setInt(5, l.fluency());
            ps.setInt(6, l.completeness());
            ps.setBoolean(7, l.stressCorrect());
            ps.setTimestamp(8, Timestamp.valueOf(l.practicedAt()));
        });
        jdbc.batchUpdate("""
                INSERT INTO speaking_sessions (id, student_id, scenario_id, status, started_at, ended_at,
                    evaluation_json, task_completion_score, hint_used_count, xp_earned, scenario_snapshot_json,
                    hint_requests_json)
                VALUES (?, ?, ?, 'COMPLETED', ?, ?, CAST(? AS jsonb), ?, ?, ?, CAST(? AS jsonb), '[]'::jsonb)
                """, rows.speakingSessions, BATCH_SIZE, (ps, s) -> {
            ps.setLong(1, s.id());
            ps.setLong(2, s.studentId());
            ps.setInt(3, s.scenarioId());
            ps.setTimestamp(4, Timestamp.valueOf(s.startedAt()));
            ps.setTimestamp(5, Timestamp.valueOf(s.endedAt()));
            ps.setString(6, s.evaluationJson());
            ps.setInt(7, s.taskCompletion());
            ps.setInt(8, s.hintsUsed());
            ps.setInt(9, s.xp());
            ps.setString(10, s.snapshotJson());
        });
        jdbc.batchUpdate("""
                INSERT INTO speaking_turns (id, session_id, turn_index, speaker, transcript_text, created_at, status,
                    evaluation_status, audio_status, audio_analysis_status, response_text_ready,
                    grammar_errors_json, vocabulary_suggestions_json, duration_seconds)
                VALUES (?, ?, ?, ?, ?, ?, 'COMPLETED', ?, 'NOT_APPLICABLE', 'INSUFFICIENT_DATA', TRUE,
                        CAST(? AS jsonb), CAST(? AS jsonb), ?)
                """, rows.speakingTurns, BATCH_SIZE, (ps, t) -> {
            boolean student = "STUDENT".equals(t.speaker());
            ps.setLong(1, t.id());
            ps.setLong(2, t.sessionId());
            ps.setInt(3, t.index());
            ps.setString(4, t.speaker());
            ps.setString(5, t.text());
            ps.setTimestamp(6, Timestamp.valueOf(t.at()));
            ps.setString(7, student ? "COMPLETED" : "NOT_APPLICABLE");
            ps.setString(8, student ? "[]" : null);
            ps.setString(9, student ? "[]" : null);
            if (t.durationSeconds() == null) ps.setNull(10, Types.DOUBLE);
            else ps.setDouble(10, t.durationSeconds());
        });
    }

    void insertClaimed(List<PendingEvent> events, String correlationId, LocalDateTime claimedAt) {
        jdbc.batchUpdate("""
                INSERT INTO learning_events (event_id, student_id, event_type, source, source_reference, skill, entity_type,
                    entity_id, score, payload, occurred_at, duration_seconds, duration_source, status, correlation_id,
                    processing_started_at, attempt_count)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?, ?, 'PROCESSING', ?, ?, 1)
                """, events, BATCH_SIZE, (ps, event) -> {
            bindEvent(ps, event);
            ps.setString(14, correlationId);
            ps.setTimestamp(15, Timestamp.valueOf(claimedAt));
        });
    }

    /** Events of learners whose derived state is written directly: stored as already processed. */
    void insertProcessed(List<PendingEvent> events) {
        jdbc.batchUpdate("""
                INSERT INTO learning_events (event_id, student_id, event_type, source, source_reference, skill, entity_type,
                    entity_id, score, payload, occurred_at, duration_seconds, duration_source, status, attempt_count,
                    next_retry_at, processed_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?, ?, 'DONE', 1, ?, ?, ?)
                """, events, BATCH_SIZE, (ps, event) -> {
            bindEvent(ps, event);
            Timestamp at = Timestamp.valueOf(event.occurredAt());
            ps.setTimestamp(14, at);
            ps.setTimestamp(15, Timestamp.valueOf(event.occurredAt().plusSeconds(2)));
            ps.setTimestamp(16, at);
        });
    }

    private static void bindEvent(PreparedStatement ps, PendingEvent event) throws SQLException {
        ps.setObject(1, event.id());
        ps.setLong(2, event.studentId());
        ps.setString(3, event.type());
        ps.setString(4, event.source());
        ps.setString(5, event.reference());
        ps.setString(6, event.skill());
        ps.setString(7, event.entityType());
        ps.setObject(8, event.entityId());
        ps.setObject(9, event.score());
        ps.setString(10, event.payloadJson());
        ps.setTimestamp(11, Timestamp.valueOf(event.occurredAt()));
        ps.setObject(12, event.durationSeconds());
        ps.setString(13, event.durationSeconds() == null ? null : "MEASURED");
    }

    void insertDays(long studentId, List<DemoRows.Day> days) {
        jdbc.batchUpdate("""
                INSERT INTO student_daily_activity (student_id, activity_date, measured_seconds, estimated_seconds,
                                                    activity_count, xp_earned, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, days, BATCH_SIZE, (ps, d) -> {
            ps.setLong(1, studentId);
            ps.setDate(2, Date.valueOf(d.day()));
            ps.setInt(3, d.measuredSeconds());
            ps.setInt(4, d.estimatedSeconds());
            ps.setInt(5, d.activities());
            ps.setInt(6, d.xp());
            ps.setTimestamp(7, Timestamp.valueOf(d.at()));
        });
    }

    void saveStats(Stats s) {
        jdbc.update("""
                INSERT INTO student_stats (student_id, total_xp, current_streak, longest_streak, last_activity_date,
                                           streak_freeze_count, total_study_minutes, updated_at)
                VALUES (?, ?, ?, ?, ?, 0, (SELECT COALESCE(SUM(measured_seconds + estimated_seconds), 0) / 60
                                           FROM student_daily_activity WHERE student_id = ?), ?)
                """, s.studentId(), s.totalXp(), s.currentStreak(), s.longestStreak(),
                s.lastActivity() == null ? null : Date.valueOf(s.lastActivity()), s.studentId(),
                Timestamp.valueOf(s.updatedAt()));
    }

    void insertMilestones(List<DemoRows.Milestone> milestones) {
        jdbc.batchUpdate("""
                INSERT INTO learner_milestones (student_id, milestone_type, milestone_key, achieved_at, payload)
                VALUES (?, ?, ?, ?, CAST(? AS jsonb))
                ON CONFLICT DO NOTHING
                """, milestones, BATCH_SIZE, (ps, m) -> {
            ps.setLong(1, m.studentId());
            ps.setString(2, m.type());
            ps.setString(3, m.key());
            ps.setTimestamp(4, Timestamp.valueOf(m.at()));
            ps.setString(5, m.payload());
        });
    }

    /**
     * Removes the given seeded users and everything they own with the account-deletion statements, set-based.
     * Billing rows go too: they are simulated, and keeping them would leave anonymised users behind on every reseed.
     */
    Long seededUserIdByEmail(String email) {
        return jdbc.query("""
                SELECT u.id FROM users u JOIN demo_seed_accounts d ON d.user_id = u.id WHERE lower(u.email) = lower(?)
                """, rs -> rs.next() ? rs.getLong(1) : null, email);
    }

    boolean emailTaken(String email) {
        Integer found = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE lower(email) = lower(?)", Integer.class,
                email);
        return found != null && found > 0;
    }

    record CurrentRoadmap(long studentId, int version, boolean ready, LocalDateTime generatedAt) {
    }

    /** Null when no student has this e-mail. */
    CurrentRoadmap currentRoadmap(String email) {
        return jdbc.query("""
                SELECT u.id, COALESCE(o.roadmap_generation_version, 0) AS version,
                       o.roadmap_status = 'READY' AND o.roadmap_json IS NOT NULL AS ready,
                       COALESCE(o.roadmap_updated_at, o.placement_completed_at, u.created_at) AS generated_at
                FROM users u LEFT JOIN student_onboarding o ON o.student_id = u.id
                WHERE lower(u.email) = lower(?) AND u.role = 'STUDENT'
                """, rs -> rs.next() ? new CurrentRoadmap(rs.getLong("id"), rs.getInt("version"),
                rs.getBoolean("ready"), rs.getTimestamp("generated_at").toLocalDateTime()) : null, email);
    }

    String roadmapJson(long studentId) {
        return jdbc.queryForObject("SELECT roadmap_json::text FROM student_onboarding WHERE student_id = ?",
                String.class, studentId);
    }

    void replaceRoadmapJson(long studentId, int version, String json) {
        jdbc.update("UPDATE student_onboarding SET roadmap_json = CAST(? AS jsonb) WHERE student_id = ?", json,
                studentId);
        jdbc.update("UPDATE roadmap_versions SET roadmap_json = CAST(? AS jsonb) WHERE student_id = ? AND version = ?",
                json, studentId, version);
    }

    Map<Long, Integer> lastAttemptNumbers(long studentId) {
        Map<Long, Integer> numbers = new HashMap<>();
        jdbc.query("SELECT exercise_id, MAX(attempt_no) AS last_no FROM skill_exercise_attempts WHERE student_id = ? "
                + "GROUP BY exercise_id", rs -> {
                    numbers.put(rs.getLong("exercise_id"), rs.getInt("last_no"));
                }, studentId);
        return numbers;
    }

    void saveGoalSurvey(long studentId, String goalSurveyJson) {
        jdbc.update("UPDATE student_onboarding SET goal_survey_json = CAST(? AS jsonb) WHERE student_id = ?",
                goalSurveyJson, studentId);
    }

    /** Makes the roadmap the student's current one and marks the versions before it as replaced. */
    void activateRoadmap(long studentId, int version, String roadmapJson, CefrLevel level, LocalDateTime at) {
        Timestamp when = timestamp(at);
        jdbc.update("UPDATE roadmap_versions SET superseded_at = ? WHERE student_id = ? AND version < ? "
                + "AND superseded_at IS NULL", when, studentId, version);
        jdbc.update("""
                INSERT INTO roadmap_versions (student_id, version, roadmap_json, cefr_level, generated_at)
                VALUES (?, ?, CAST(? AS jsonb), ?, ?)
                """, studentId, version, roadmapJson, level.name(), when);
        jdbc.update("""
                UPDATE student_onboarding SET roadmap_json = CAST(? AS jsonb), roadmap_status = 'READY',
                    roadmap_generation_version = ?, roadmap_generation_attempts = 1, roadmap_updated_at = ?
                WHERE student_id = ?
                """, roadmapJson, version, when, studentId);
    }

    /**
     * The roadmap progress service stamps real time on the modules it updates; moves the rows touched since the
     * replay started back to the simulated moment they were done.
     */
    void dateRoadmapProgress(long studentId, int version, LocalDateTime since, LocalDateTime at) {
        jdbc.update("""
                UPDATE roadmap_module_progress
                SET completed_at = CASE WHEN status = 'COMPLETED' AND completed_at >= ? THEN ? ELSE completed_at END,
                    updated_at = ?
                WHERE student_id = ? AND roadmap_version = ? AND updated_at >= ?
                """, timestamp(since), timestamp(at), timestamp(at), studentId, version, timestamp(since));
        // The consumer's own completion events and the milestones they produced carry real time too.
        jdbc.update("UPDATE learning_events SET occurred_at = ? WHERE student_id = ? AND status = 'PENDING' "
                + "AND occurred_at >= ?", timestamp(at), studentId, timestamp(since));
        jdbc.update("UPDATE learner_milestones SET achieved_at = ? WHERE student_id = ? AND achieved_at >= ?",
                timestamp(at), studentId, timestamp(since));
    }

    int purgeUsers(List<Long> userIds) {
        if (userIds.isEmpty()) return 0;
        Long[] ids = userIds.toArray(Long[]::new);
        for (String sql : AccountDataPurgeService.hardDeleteStatements()) {
            updateWithIds(sql.replace("= ?", "= ANY(?)"), ids);
        }
        updateWithIds("UPDATE vocabulary SET created_by = NULL WHERE created_by = ANY(?)", ids);
        return updateWithIds("DELETE FROM users WHERE id = ANY(?)", ids);
    }

    private int updateWithIds(String sql, Long[] ids) {
        return jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql);
            Array array = connection.createArrayOf("bigint", ids);
            int parameters = (int) sql.chars().filter(c -> c == '?').count();
            for (int i = 1; i <= parameters; i++) ps.setArray(i, array);
            return ps;
        });
    }

    int deleteEmptyCohorts() {
        return jdbc.update("""
                DELETE FROM league_cohorts c WHERE NOT EXISTS (SELECT 1 FROM league_members m WHERE m.cohort_id = c.id)
                """);
    }

    private static Timestamp timestamp(LocalDateTime value) {
        return value == null ? null : Timestamp.valueOf(value);
    }
}
