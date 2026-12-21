package com.example.english_app.service.demo;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.PracticeSkill;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Time;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Repository
@RequiredArgsConstructor
class DemoCourseStore {

    private static final int BATCH_SIZE = 500;

    record Exercise(long id, PracticeSkill skill, CefrLevel level, String title) {
    }

    record Item(long id, long exerciseId, String type, String options, String expected) {
    }

    record Word(long id, String word) {
    }

    record TopicWords(long topicId, String name, List<Word> words) {
    }

    record Named(long id, String name) {
    }

    record GrammarPoint(long id, String name, CefrLevel level) {
    }

    record CourseRow(long id, long teacherId, String name, String shortDescription, String description, String cefr,
                     String plan, int maxStudents, String status, LocalDate enrollmentOpenAt,
                     LocalDate enrollmentCloseAt, LocalDate startDate, LocalDate endDate, boolean featured,
                     Integer featuredOrder, LocalDateTime createdAt) {
    }

    record WeekRow(long id, long courseId, int weekNumber, LocalDate startDate, String title, String goal,
                   String status, LocalDateTime publishedAt, long createdBy, LocalDateTime createdAt) {
    }

    record ActivityRow(long id, long weekId, int dayOfWeek, String type, Long refId, String vocabularyIdsJson,
                       Long grammarPointId, String title, String note, LocalTime liveStartsAt,
                       Integer liveDurationMinutes, String liveMeetingUrl, String liveRecordingUrl,
                       LocalDateTime exactStartsAt, LocalDateTime exactEndsAt, String liveStatus, int sortOrder,
                       Long assignmentId, long createdBy, LocalDateTime createdAt) {
    }

    record AssignmentRow(long id, long courseId, long teacherId, String title, String description, String moduleType,
                         long refId, String vocabularyIdsJson, LocalDateTime availableFrom, LocalDateTime deadlineAt,
                         long weekActivityId, LocalDateTime createdAt) {
    }

    record EnrollmentRow(long courseId, long studentId, String status, LocalDateTime joinedAt,
                         LocalDateTime updatedAt) {
    }

    record RequestRow(long courseId, long studentId, String status, String message, String decisionNote,
                      Long decidedBy, LocalDateTime createdAt, LocalDateTime decidedAt) {
    }

    record AttemptRow(long id, long exerciseId, long studentId, LocalDateTime startedAt, LocalDateTime submittedAt,
                      int durationSeconds, Integer listenCount, int correctCount, int totalCount, int score) {
    }

    record AnswerRow(long attemptId, long itemId, String answer, boolean correct) {
    }

    record PronunciationRow(long id, long studentId, long wordId, int overall, int fluency, int completeness,
                            boolean stressCorrect, LocalDateTime practicedAt) {
    }

    record SubmissionRow(long assignmentId, long studentId, Long resultRefId, String resultSnapshotJson,
                         int autoScore, int score, Long overriddenBy, LocalDateTime overriddenAt, boolean late,
                         LocalDateTime submittedAt, String comment, LocalDateTime commentedAt,
                         LocalDateTime gradedAt, int gradingRevision) {
    }

    record AttendanceRow(long activityId, long studentId, LocalDateTime joinedAt, String status, int studyMinutes) {
    }

    record ExtensionRow(long assignmentId, long studentId, LocalDateTime requestedDeadline, String reason,
                        String status, Long decidedBy, LocalDateTime decidedAt, LocalDateTime createdAt) {
    }

    record ReviewRow(long courseId, long studentId, String periodType, int periodIndex, LocalDate periodStart,
                     LocalDate periodEnd, LocalDateTime dueAt, String status, Integer overallRating,
                     String skillRatingsJson, String comment, String statsJson, Long reviewerId,
                     LocalDateTime publishedAt, LocalDateTime overdueNotifiedAt, LocalDateTime createdAt,
                     LocalDateTime updatedAt) {
    }

    /** cefr is null when the course has no target level. */
    record ExistingCourse(long id, long teacherId, CefrLevel cefr, String plan, int maxStudents, String status,
                          LocalDate enrollmentOpenAt, LocalDate startDate, LocalDate endDate,
                          LocalDateTime createdAt) {
    }

    record ExistingAssignment(long id, long courseId, String moduleType, long refId, String vocabularyIdsJson,
                              LocalDateTime availableFrom, LocalDateTime deadlineAt, LocalDateTime createdAt) {
    }

    record ExistingLive(long activityId, long courseId, LocalDateTime startsAt) {
    }

    record ExistingWeek(long courseId, int weekNumber, LocalDate startDate, boolean published) {
    }

    private final JdbcTemplate jdbc;

    List<Exercise> publishedExercises() {
        return jdbc.query("""
                SELECT id, skill, cefr_level, title FROM skill_exercises
                WHERE status = 'PUBLISHED' AND content_scope = 'SYSTEM' ORDER BY id
                """, (rs, i) -> new Exercise(rs.getLong("id"), PracticeSkill.valueOf(rs.getString("skill")),
                CefrLevel.valueOf(rs.getString("cefr_level")), rs.getString("title")));
    }

    Map<Long, List<Item>> items(List<Long> exerciseIds) {
        Map<Long, List<Item>> items = new LinkedHashMap<>();
        if (exerciseIds.isEmpty()) return items;
        jdbc.query(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    SELECT id, exercise_id, item_type, options::text AS options, expected_answer
                    FROM skill_exercise_items WHERE exercise_id = ANY(?) ORDER BY exercise_id, position, id
                    """);
            ps.setArray(1, con.createArrayOf("bigint", exerciseIds.toArray()));
            return ps;
        }, rs -> {
            items.computeIfAbsent(rs.getLong("exercise_id"), id -> new ArrayList<>()).add(new Item(rs.getLong("id"),
                    rs.getLong("exercise_id"), rs.getString("item_type"), rs.getString("options"),
                    rs.getString("expected_answer")));
        });
        return items;
    }

    /** Active system topics with at least {@code minWords} published words (the vocabulary assignment minimum). */
    List<TopicWords> playableTopics(int minWords, int maxWords) {
        Map<Long, TopicWords> topics = new LinkedHashMap<>();
        jdbc.query("""
                SELECT t.id AS topic_id, t.name_vi, v.id AS word_id, v.word
                FROM topics t JOIN vocabulary v ON v.topic_id = t.id AND v.status = 'PUBLISHED'
                WHERE t.is_active AND t.content_scope = 'SYSTEM'
                ORDER BY t.id, v.id
                """, rs -> {
            String name = rs.getString("name_vi");
            TopicWords topic = topics.computeIfAbsent(rs.getLong("topic_id"),
                    id -> new TopicWords(id, name, new ArrayList<>()));
            if (topic.words().size() < maxWords) topic.words().add(new Word(rs.getLong("word_id"), rs.getString("word")));
        });
        return topics.values().stream().filter(topic -> topic.words().size() >= minWords).toList();
    }

    List<Named> exampleWords() {
        return jdbc.query("SELECT id, word FROM ipa_example_words WHERE content_scope = 'SYSTEM' ORDER BY id",
                (rs, i) -> new Named(rs.getLong("id"), rs.getString("word")));
    }

    List<Named> publicScenarios() {
        return jdbc.query("""
                SELECT id, title_vi FROM speaking_scenarios
                WHERE owner_id IS NULL AND review_status = 'APPROVED' AND is_active AND deleted_at IS NULL ORDER BY id
                """, (rs, i) -> new Named(rs.getLong("id"), rs.getString("title_vi")));
    }

    List<GrammarPoint> grammarPoints() {
        return jdbc.query("SELECT id, name_vi, cefr_level FROM grammar_points WHERE is_active ORDER BY sort_order, id",
                (rs, i) -> new GrammarPoint(rs.getLong("id"), rs.getString("name_vi"),
                        CefrLevel.valueOf(rs.getString("cefr_level"))));
    }

    /** Takes ids from the table's own sequence up front, so parent and child rows can be batch-inserted together. */
    List<Long> reserveIds(String table, int count) {
        if (count == 0) return List.of();
        return jdbc.queryForList("SELECT nextval(pg_get_serial_sequence(?, 'id')) FROM generate_series(1, ?)",
                Long.class, table, count);
    }

    List<Long> courseIdsOfTeachers(List<Long> teacherIds) {
        if (teacherIds.isEmpty()) return List.of();
        return jdbc.query(con -> {
            PreparedStatement ps = con.prepareStatement("SELECT id FROM courses WHERE teacher_id = ANY(?) ORDER BY id");
            ps.setArray(1, con.createArrayOf("bigint", teacherIds.toArray()));
            return ps;
        }, (rs, i) -> rs.getLong(1));
    }

    /**
     * Child rows first: submissions and assignments have no cascade, and activities point back at assignments.
     * Attempts and practice logs made for submissions belong to the students and go with them.
     */
    void deleteCourses(List<Long> courseIds) {
        if (courseIds.isEmpty()) return;
        List<String> statements = List.of(
                "DELETE FROM assignment_submissions WHERE assignment_id IN (SELECT id FROM assignments WHERE course_id = ANY(?))",
                "UPDATE course_week_activities SET assignment_id = NULL WHERE week_id IN "
                        + "(SELECT id FROM course_weeks WHERE course_id = ANY(?))",
                "DELETE FROM assignments WHERE course_id = ANY(?)",
                "DELETE FROM course_weeks WHERE course_id = ANY(?)",
                "DELETE FROM course_students WHERE course_id = ANY(?)",
                "DELETE FROM syllabus_items WHERE course_id = ANY(?)",
                "DELETE FROM teaching_materials WHERE course_id = ANY(?)",
                "DELETE FROM courses WHERE id = ANY(?)");
        for (String sql : statements) {
            jdbc.update(con -> {
                PreparedStatement ps = con.prepareStatement(sql);
                ps.setArray(1, con.createArrayOf("bigint", courseIds.toArray()));
                return ps;
            });
        }
    }

    void insertCourses(List<CourseRow> rows) {
        jdbc.batchUpdate("""
                INSERT INTO courses (id, teacher_id, name, short_description, description, cefr_target, required_plan,
                    max_students, status, enrollment_open_at, enrollment_close_at, start_date, end_date, is_featured,
                    featured_order, is_active, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, TRUE, ?, ?)
                """, rows, BATCH_SIZE, (ps, row) -> {
            ps.setLong(1, row.id());
            ps.setLong(2, row.teacherId());
            ps.setString(3, row.name());
            ps.setString(4, row.shortDescription());
            ps.setString(5, row.description());
            ps.setString(6, row.cefr());
            ps.setString(7, row.plan());
            ps.setInt(8, row.maxStudents());
            ps.setString(9, row.status());
            ps.setDate(10, date(row.enrollmentOpenAt()));
            ps.setDate(11, date(row.enrollmentCloseAt()));
            ps.setDate(12, date(row.startDate()));
            ps.setDate(13, date(row.endDate()));
            ps.setBoolean(14, row.featured());
            ps.setObject(15, row.featuredOrder(), Types.SMALLINT);
            ps.setTimestamp(16, timestamp(row.createdAt()));
            ps.setTimestamp(17, timestamp(row.createdAt()));
        });
    }

    void insertWeeks(List<WeekRow> rows) {
        jdbc.batchUpdate("""
                INSERT INTO course_weeks (id, course_id, week_number, start_date, title, goal, status, published_at,
                    created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, rows, BATCH_SIZE, (ps, row) -> {
            ps.setLong(1, row.id());
            ps.setLong(2, row.courseId());
            ps.setInt(3, row.weekNumber());
            ps.setDate(4, date(row.startDate()));
            ps.setString(5, row.title());
            ps.setString(6, row.goal());
            ps.setString(7, row.status());
            ps.setTimestamp(8, timestamp(row.publishedAt()));
            ps.setLong(9, row.createdBy());
            ps.setTimestamp(10, timestamp(row.createdAt()));
            ps.setTimestamp(11, timestamp(row.publishedAt() != null ? row.publishedAt() : row.createdAt()));
        });
    }

    /** Activities go in before assignments (assignments.week_activity_id); the back link is set afterwards. */
    void insertActivities(List<ActivityRow> rows) {
        jdbc.batchUpdate("""
                INSERT INTO course_week_activities (id, week_id, day_of_week, activity_type, ref_id, vocabulary_ids,
                    grammar_point_id, title, note, live_starts_at, live_duration_minutes, live_meeting_url,
                    live_recording_url, exact_starts_at, exact_ends_at, live_status, sort_order, created_by,
                    created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, rows, BATCH_SIZE, (ps, row) -> {
            ps.setLong(1, row.id());
            ps.setLong(2, row.weekId());
            ps.setInt(3, row.dayOfWeek());
            ps.setString(4, row.type());
            ps.setObject(5, row.refId(), Types.BIGINT);
            ps.setString(6, row.vocabularyIdsJson());
            ps.setObject(7, row.grammarPointId(), Types.BIGINT);
            ps.setString(8, row.title());
            ps.setString(9, row.note());
            ps.setTime(10, row.liveStartsAt() == null ? null : Time.valueOf(row.liveStartsAt()));
            ps.setObject(11, row.liveDurationMinutes(), Types.SMALLINT);
            ps.setString(12, row.liveMeetingUrl());
            ps.setString(13, row.liveRecordingUrl());
            ps.setTimestamp(14, timestamp(row.exactStartsAt()));
            ps.setTimestamp(15, timestamp(row.exactEndsAt()));
            ps.setString(16, row.liveStatus());
            ps.setInt(17, row.sortOrder());
            ps.setLong(18, row.createdBy());
            ps.setTimestamp(19, timestamp(row.createdAt()));
            ps.setTimestamp(20, timestamp(row.createdAt()));
        });
    }

    void insertAssignments(List<AssignmentRow> rows) {
        jdbc.batchUpdate("""
                INSERT INTO assignments (id, course_id, teacher_id, title, description, module_type, ref_id,
                    vocabulary_ids, available_from, deadline_at, week_activity_id, content_updated_at, created_at,
                    updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?, ?, ?, ?, ?)
                """, rows, BATCH_SIZE, (ps, row) -> {
            ps.setLong(1, row.id());
            ps.setLong(2, row.courseId());
            ps.setLong(3, row.teacherId());
            ps.setString(4, row.title());
            ps.setString(5, row.description());
            ps.setString(6, row.moduleType());
            ps.setLong(7, row.refId());
            ps.setString(8, row.vocabularyIdsJson());
            ps.setTimestamp(9, timestamp(row.availableFrom()));
            ps.setTimestamp(10, timestamp(row.deadlineAt()));
            ps.setLong(11, row.weekActivityId());
            ps.setTimestamp(12, timestamp(row.createdAt()));
            ps.setTimestamp(13, timestamp(row.createdAt()));
            ps.setTimestamp(14, timestamp(row.createdAt()));
        });
        jdbc.batchUpdate("UPDATE course_week_activities SET assignment_id = ? WHERE id = ?", rows, BATCH_SIZE,
                (ps, row) -> {
                    ps.setLong(1, row.id());
                    ps.setLong(2, row.weekActivityId());
                });
    }

    void insertEnrollments(List<EnrollmentRow> rows) {
        jdbc.batchUpdate("""
                INSERT INTO course_students (course_id, student_id, status, joined_at, updated_at) VALUES (?, ?, ?, ?, ?)
                """, rows, BATCH_SIZE, (ps, row) -> {
            ps.setLong(1, row.courseId());
            ps.setLong(2, row.studentId());
            ps.setString(3, row.status());
            ps.setTimestamp(4, timestamp(row.joinedAt()));
            ps.setTimestamp(5, timestamp(row.updatedAt()));
        });
    }

    void insertRequests(List<RequestRow> rows) {
        jdbc.batchUpdate("""
                INSERT INTO enrollment_requests (course_id, student_id, status, message, decision_note, decided_by,
                    created_at, decided_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, rows, BATCH_SIZE, (ps, row) -> {
            ps.setLong(1, row.courseId());
            ps.setLong(2, row.studentId());
            ps.setString(3, row.status());
            ps.setString(4, row.message());
            ps.setString(5, row.decisionNote());
            ps.setObject(6, row.decidedBy(), Types.BIGINT);
            ps.setTimestamp(7, timestamp(row.createdAt()));
            ps.setTimestamp(8, timestamp(row.decidedAt()));
        });
    }

    void insertAttempts(List<AttemptRow> rows, List<AnswerRow> answers) {
        jdbc.batchUpdate("""
                INSERT INTO skill_exercise_attempts (id, exercise_id, student_id, attempt_no, status, started_at,
                    submitted_at, duration_seconds, listen_count, correct_count, total_count, score)
                VALUES (?, ?, ?, 1, 'SUBMITTED', ?, ?, ?, ?, ?, ?, ?)
                """, rows, BATCH_SIZE, (ps, row) -> {
            ps.setLong(1, row.id());
            ps.setLong(2, row.exerciseId());
            ps.setLong(3, row.studentId());
            ps.setTimestamp(4, timestamp(row.startedAt()));
            ps.setTimestamp(5, timestamp(row.submittedAt()));
            ps.setInt(6, row.durationSeconds());
            ps.setObject(7, row.listenCount(), Types.SMALLINT);
            ps.setInt(8, row.correctCount());
            ps.setInt(9, row.totalCount());
            ps.setInt(10, row.score());
        });
        jdbc.batchUpdate("""
                INSERT INTO skill_exercise_attempt_answers (attempt_id, item_id, answer, is_correct) VALUES (?, ?, ?, ?)
                """, answers, BATCH_SIZE, (ps, row) -> {
            ps.setLong(1, row.attemptId());
            ps.setLong(2, row.itemId());
            ps.setString(3, row.answer());
            ps.setBoolean(4, row.correct());
        });
    }

    void insertPronunciationLogs(List<PronunciationRow> rows) {
        jdbc.batchUpdate("""
                INSERT INTO pronunciation_practice_logs (id, student_id, practice_type, ref_id, overall_score,
                    fluency_score, completeness_score, stress_correct, practiced_at)
                VALUES (?, ?, 'WORD', ?, ?, ?, ?, ?, ?)
                """, rows, BATCH_SIZE, (ps, row) -> {
            ps.setLong(1, row.id());
            ps.setLong(2, row.studentId());
            ps.setLong(3, row.wordId());
            ps.setInt(4, row.overall());
            ps.setInt(5, row.fluency());
            ps.setInt(6, row.completeness());
            ps.setBoolean(7, row.stressCorrect());
            ps.setTimestamp(8, timestamp(row.practicedAt()));
        });
    }

    void insertSubmissions(List<SubmissionRow> rows) {
        jdbc.batchUpdate("""
                INSERT INTO assignment_submissions (assignment_id, student_id, result_ref_id, result_snapshot,
                    auto_score, score, score_overridden_by, score_overridden_at, late, status, submitted_at,
                    teacher_comment_text, commented_at, graded_at, grading_revision, updated_at)
                VALUES (?, ?, ?, CAST(? AS jsonb), ?, ?, ?, ?, ?, 'GRADED', ?, ?, ?, ?, ?, ?)
                """, rows, BATCH_SIZE, (ps, row) -> {
            ps.setLong(1, row.assignmentId());
            ps.setLong(2, row.studentId());
            ps.setObject(3, row.resultRefId(), Types.BIGINT);
            ps.setString(4, row.resultSnapshotJson());
            ps.setInt(5, row.autoScore());
            ps.setInt(6, row.score());
            ps.setObject(7, row.overriddenBy(), Types.BIGINT);
            ps.setTimestamp(8, timestamp(row.overriddenAt()));
            ps.setBoolean(9, row.late());
            ps.setTimestamp(10, timestamp(row.submittedAt()));
            ps.setString(11, row.comment());
            ps.setTimestamp(12, timestamp(row.commentedAt()));
            ps.setTimestamp(13, timestamp(row.gradedAt()));
            ps.setInt(14, row.gradingRevision());
            ps.setTimestamp(15, timestamp(row.commentedAt() != null ? row.commentedAt() : row.gradedAt()));
        });
    }

    void insertAttendance(List<AttendanceRow> rows) {
        jdbc.batchUpdate("""
                INSERT INTO course_live_attendances (activity_id, student_id, joined_at, status, study_minutes,
                    created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, rows, BATCH_SIZE, (ps, row) -> {
            ps.setLong(1, row.activityId());
            ps.setLong(2, row.studentId());
            ps.setTimestamp(3, timestamp(row.joinedAt()));
            ps.setString(4, row.status());
            ps.setInt(5, row.studyMinutes());
            ps.setTimestamp(6, timestamp(row.joinedAt()));
            ps.setTimestamp(7, timestamp(row.joinedAt()));
        });
    }

    /** Courses of teachers the seeder did not create, so a reseed never deletes what this fills in. */
    List<ExistingCourse> realCourses() {
        return jdbc.query("""
                SELECT c.id, c.teacher_id, c.cefr_target, c.required_plan, c.max_students, c.status,
                    c.enrollment_open_at, c.start_date, c.end_date, c.created_at
                FROM courses c
                WHERE c.is_active AND c.start_date IS NOT NULL AND c.end_date IS NOT NULL AND c.status <> 'DRAFT'
                  AND NOT EXISTS (SELECT 1 FROM demo_seed_accounts d WHERE d.user_id = c.teacher_id)
                ORDER BY c.id
                """, (rs, i) -> new ExistingCourse(rs.getLong("id"), rs.getLong("teacher_id"),
                rs.getString("cefr_target") == null ? null : CefrLevel.valueOf(rs.getString("cefr_target")),
                rs.getString("required_plan"), rs.getInt("max_students"), rs.getString("status"),
                localDate(rs.getDate("enrollment_open_at")), localDate(rs.getDate("start_date")),
                localDate(rs.getDate("end_date")), rs.getTimestamp("created_at").toLocalDateTime()));
    }

    List<ExistingWeek> weeks(List<Long> courseIds) {
        return queryByIds("""
                SELECT course_id, week_number, start_date, status FROM course_weeks WHERE course_id = ANY(?)
                ORDER BY course_id, week_number
                """, courseIds, (rs, i) -> new ExistingWeek(rs.getLong("course_id"), rs.getInt("week_number"),
                localDate(rs.getDate("start_date")), "PUBLISHED".equals(rs.getString("status"))));
    }

    List<ExistingAssignment> assignments(List<Long> courseIds) {
        return queryByIds("""
                SELECT id, course_id, module_type, ref_id, vocabulary_ids::text AS vocabulary_ids, available_from,
                    deadline_at, created_at
                FROM assignments WHERE course_id = ANY(?) ORDER BY course_id, id
                """, courseIds, (rs, i) -> new ExistingAssignment(rs.getLong("id"), rs.getLong("course_id"),
                rs.getString("module_type"), rs.getLong("ref_id"), rs.getString("vocabulary_ids"),
                localDateTime(rs.getTimestamp("available_from")), localDateTime(rs.getTimestamp("deadline_at")),
                rs.getTimestamp("created_at").toLocalDateTime()));
    }

    List<ExistingLive> finishedLiveSessions(List<Long> courseIds) {
        return queryByIds("""
                SELECT a.id, w.course_id, a.exact_starts_at
                FROM course_week_activities a JOIN course_weeks w ON w.id = a.week_id
                WHERE w.course_id = ANY(?) AND a.activity_type = 'LIVE_SESSION' AND a.live_status = 'COMPLETED'
                  AND a.exact_starts_at IS NOT NULL
                ORDER BY a.id
                """, courseIds, (rs, i) -> new ExistingLive(rs.getLong("id"), rs.getLong("course_id"),
                rs.getTimestamp("exact_starts_at").toLocalDateTime()));
    }

    /** Student ids per course that already have an enrollment or any request, so a rerun adds nobody twice. */
    Map<Long, Set<Long>> takenStudents(List<Long> courseIds) {
        Map<Long, Set<Long>> taken = new LinkedHashMap<>();
        queryByIds("""
                SELECT course_id, student_id FROM course_students WHERE course_id = ANY(?)
                UNION SELECT course_id, student_id FROM enrollment_requests WHERE course_id = ANY(?)
                """, courseIds, (rs, i) -> {
            taken.computeIfAbsent(rs.getLong("course_id"), id -> new HashSet<>()).add(rs.getLong("student_id"));
            return null;
        });
        return taken;
    }

    Map<Long, Integer> activeEnrollmentCounts() {
        Map<Long, Integer> counts = new LinkedHashMap<>();
        jdbc.query("SELECT student_id, COUNT(*) AS n FROM course_students WHERE status = 'ACTIVE' GROUP BY student_id",
                rs -> {
                    counts.put(rs.getLong("student_id"), rs.getInt("n"));
                });
        return counts;
    }

    /** The seeder's simulated learners, with their placement level and last study day. */
    List<DemoStudent> seededLearners() {
        return jdbc.query("""
                SELECT u.id, u.created_at, o.placement_cefr_level, s.last_activity_date
                FROM demo_seed_accounts d
                JOIN users u ON u.id = d.user_id AND u.is_active
                LEFT JOIN student_onboarding o ON o.student_id = u.id
                LEFT JOIN student_stats s ON s.student_id = u.id
                WHERE d.kind IN ('LEARNER', 'PERSONA') AND u.role = 'STUDENT'
                ORDER BY u.created_at, u.id
                """, (rs, i) -> new DemoStudent(rs.getLong("id"), rs.getTimestamp("created_at").toLocalDateTime(),
                rs.getString("placement_cefr_level") == null ? CefrLevel.A1
                        : CefrLevel.valueOf(rs.getString("placement_cefr_level")),
                localDate(rs.getDate("last_activity_date"))));
    }

    Map<Long, String> words(List<Long> vocabularyIds) {
        Map<Long, String> words = new LinkedHashMap<>();
        queryByIds("SELECT id, word FROM vocabulary WHERE id = ANY(?)", vocabularyIds, (rs, i) -> {
            words.put(rs.getLong("id"), rs.getString("word"));
            return null;
        });
        return words;
    }

    void insertExtensions(List<ExtensionRow> rows) {
        jdbc.batchUpdate("""
                INSERT INTO assignment_extensions (assignment_id, student_id, requested_deadline, reason, status,
                    decided_by, decided_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (assignment_id, student_id) DO NOTHING
                """, rows, BATCH_SIZE, (ps, row) -> {
            ps.setLong(1, row.assignmentId());
            ps.setLong(2, row.studentId());
            ps.setTimestamp(3, timestamp(row.requestedDeadline()));
            ps.setString(4, row.reason());
            ps.setString(5, row.status());
            ps.setObject(6, row.decidedBy(), Types.BIGINT);
            ps.setTimestamp(7, timestamp(row.decidedAt()));
            ps.setTimestamp(8, timestamp(row.createdAt()));
            ps.setTimestamp(9, timestamp(row.decidedAt() != null ? row.decidedAt() : row.createdAt()));
        });
    }

    /** Returns how many were new: a review that already exists for the period is left as it is. */
    int insertReviews(List<ReviewRow> rows) {
        int[][] counts = jdbc.batchUpdate("""
                INSERT INTO course_reviews (course_id, student_id, period_type, period_index, period_start,
                    period_end, due_at, status, overall_rating, skill_ratings, comment_text, stats_snapshot, ai_draft,
                    reviewer_id, published_at, overdue_notified_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?, CAST(? AS jsonb), FALSE, ?, ?, ?, ?, ?)
                ON CONFLICT (course_id, student_id, period_type, period_index) DO NOTHING
                """, rows, BATCH_SIZE, (ps, row) -> {
            ps.setLong(1, row.courseId());
            ps.setLong(2, row.studentId());
            ps.setString(3, row.periodType());
            ps.setShort(4, (short) row.periodIndex());
            ps.setDate(5, date(row.periodStart()));
            ps.setDate(6, date(row.periodEnd()));
            ps.setTimestamp(7, timestamp(row.dueAt()));
            ps.setString(8, row.status());
            ps.setObject(9, row.overallRating(), Types.SMALLINT);
            ps.setString(10, row.skillRatingsJson());
            ps.setString(11, row.comment());
            ps.setString(12, row.statsJson());
            ps.setObject(13, row.reviewerId(), Types.BIGINT);
            ps.setTimestamp(14, timestamp(row.publishedAt()));
            ps.setTimestamp(15, timestamp(row.overdueNotifiedAt()));
            ps.setTimestamp(16, timestamp(row.createdAt()));
            ps.setTimestamp(17, timestamp(row.updatedAt()));
        });
        return Arrays.stream(counts).flatMapToInt(Arrays::stream).map(n -> Math.max(n, 0)).sum();
    }

    Map<Long, LocalDateTime> activeMembers(long courseId) {
        Map<Long, LocalDateTime> members = new LinkedHashMap<>();
        jdbc.query("""
                SELECT student_id, COALESCE(joined_at, updated_at) AS joined_at FROM course_students
                WHERE course_id = ? AND status = 'ACTIVE'
                """, rs -> {
                    members.put(rs.getLong("student_id"), rs.getTimestamp("joined_at").toLocalDateTime());
                }, courseId);
        return members;
    }

    private <T> List<T> queryByIds(String sql, List<Long> ids, RowMapper<T> mapper) {
        if (ids.isEmpty()) return List.of();
        long placeholders = sql.chars().filter(c -> c == '?').count();
        return jdbc.query(con -> {
            PreparedStatement ps = con.prepareStatement(sql);
            for (int i = 1; i <= placeholders; i++) ps.setArray(i, con.createArrayOf("bigint", ids.toArray()));
            return ps;
        }, mapper);
    }

    private static LocalDate localDate(Date value) {
        return value == null ? null : value.toLocalDate();
    }

    private static LocalDateTime localDateTime(Timestamp value) {
        return value == null ? null : value.toLocalDateTime();
    }

    private static Date date(LocalDate value) {
        return value == null ? null : Date.valueOf(value);
    }

    private static Timestamp timestamp(LocalDateTime value) {
        return value == null ? null : Timestamp.valueOf(value);
    }
}
