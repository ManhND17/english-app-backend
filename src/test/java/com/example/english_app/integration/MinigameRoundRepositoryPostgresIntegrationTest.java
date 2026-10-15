package com.example.english_app.integration;

import com.example.english_app.dto.response.WrongWordResponse;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.vocabulary.MinigameRound;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.gamification.MinigameRoundQuestionRepository;
import com.example.english_app.repository.gamification.MinigameRoundRepository;
import com.example.english_app.repository.gamification.MinigameRoundRepository.WordRoundSummary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** V82-V85 against a real database: the JPQL behind word statuses, topic history and vocabulary assignments. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class MinigameRoundRepositoryPostgresIntegrationTest {

    private static final LocalDateTime GIVEN_AT = LocalDateTime.of(2026, 10, 10, 9, 0);

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    @Autowired private MinigameRoundRepository rounds;
    @Autowired private MinigameRoundQuestionRepository questions;
    @Autowired private AssignmentRepository assignments;
    @Autowired private AssignmentSubmissionRepository submissions;
    @Autowired private JdbcTemplate jdbc;
    private Long student;
    private Short topicId;
    private Long done;
    private Long beforeOnly;
    private Long open;

    @BeforeEach
    void seed() {
        student = jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active, created_at, updated_at)
                VALUES (?, 'x', 'Round tester', 'STUDENT', 'LOCAL', 'vi', true, now(), now()) RETURNING id
                """, Long.class, "it-rounds-" + UUID.randomUUID() + "@example.test");
        topicId = jdbc.queryForObject("""
                SELECT topic_id FROM vocabulary WHERE status = 'PUBLISHED'
                GROUP BY topic_id HAVING count(*) >= 3 ORDER BY topic_id LIMIT 1
                """, Short.class);
        List<Long> words = jdbc.queryForList(
                "SELECT id FROM vocabulary WHERE topic_id = ? AND status = 'PUBLISHED' ORDER BY id LIMIT 3",
                Long.class, topicId);
        done = words.get(0);
        beforeOnly = words.get(1);
        open = words.get(2);

        // done: completed before and after the cutoff; beforeOnly: only before; open: an unfinished round.
        round(done, "COMPLETED", 50, 20, GIVEN_AT.minusDays(2));
        Long latest = round(done, "COMPLETED", 75, 35, GIVEN_AT.plusDays(1));
        round(beforeOnly, "COMPLETED", 100, 45, GIVEN_AT.minusDays(1));
        round(open, "IN_PROGRESS", null, 10, null);
        question(latest, 1, true);
        question(latest, 2, false);
        question(latest, 3, false);
        jdbc.update("INSERT INTO minigame_rounds (student_id, topic_id, status, total_questions, correct_count, "
                + "xp_earned, duration_seconds, started_at, completed_at) VALUES (?, ?, 'COMPLETED', 1, 1, 10, 3, ?, ?)",
                student, topicId, GIVEN_AT.plusDays(2), GIVEN_AT.plusDays(2));  // old-style round, no word
    }

    @Test
    void wordSummariesSplitCompletionsAtTheCutoff() {
        Map<Long, WordRoundSummary> rows = rounds.summarizeWords(List.of(student), topicId, GIVEN_AT).stream()
                .collect(Collectors.toMap(WordRoundSummary::vocabularyId, Function.identity()));

        assertThat(rows).hasSize(3);
        assertThat(rows.get(done).completedAfterCutoff()).isEqualTo(GIVEN_AT.plusDays(1));
        assertThat(rows.get(beforeOnly).completedAfterCutoff()).isNull();
        assertThat(rows.get(beforeOnly).lastCompletedAt()).isEqualTo(GIVEN_AT.minusDays(1));
        assertThat(rows.get(open).openRounds()).isEqualTo(1L);
        assertThat(rows.get(open).lastCompletedAt()).isNull();
    }

    @Test
    void latestCompletedRoundPerWord() {
        List<MinigameRound> latest = rounds.findLatestCompletedRounds(student, List.of(done, beforeOnly, open));

        assertThat(latest).extracting(round -> round.getVocabulary().getId()).containsExactlyInAnyOrder(done, beforeOnly);
        assertThat(latest).filteredOn(round -> round.getVocabulary().getId().equals(done))
                .extracting(MinigameRound::getScore).containsExactly((short) 75);
    }

    @Test
    void historyFiltersByWordAndTopicNewestFirstAndSkipsOldRounds() {
        assertThat(rounds.findHistory(student, null, null, PageRequest.of(0, 10)).getTotalElements()).isEqualTo(4);
        assertThat(rounds.findHistory(student, done, null, PageRequest.of(0, 10)).getContent())
                .extracting(MinigameRound::getScore).containsExactly((short) 75, (short) 50);
        assertThat(rounds.findHistory(student, null, topicId, PageRequest.of(0, 2)).getContent()).hasSize(2);
    }

    @Test
    void topicStatsAndCounts() {
        assertThat(rounds.averageScoreInTopic(student, topicId)).isCloseTo(75.0, org.assertj.core.data.Offset.offset(0.01));
        assertThat(rounds.totalXpInTopic(student, topicId)).isEqualTo(110L);
        assertThat(rounds.countCompletedWordsInTopic(student, topicId)).isEqualTo(2);
        assertThat(rounds.findOpenRound(student, open)).isPresent();
    }

    @Test
    void mostWrongWords() {
        List<WrongWordResponse> wrong = questions.findMostWrongWords(student, topicId, PageRequest.of(0, 5));

        assertThat(wrong).hasSize(1);
        assertThat(wrong.get(0).vocabularyId()).isEqualTo(done);
        assertThat(wrong.get(0).wrongAnswers()).isEqualTo(2L);
    }

    @Test
    void completedRoundsAfterTheCutoffNewestFirst() {
        Long again = round(done, "COMPLETED", 90, 10, GIVEN_AT.plusDays(2));

        List<MinigameRound> after = rounds.findCompletedAfter(student, List.of(done, beforeOnly, open), GIVEN_AT);

        assertThat(after).extracting(MinigameRound::getId).first().isEqualTo(again);
        assertThat(after).extracting(round -> round.getVocabulary().getId()).containsExactly(done, done);
    }

    @Test
    void openVocabularyAssignmentsOfTheTopicWithTheirWordListAndSnapshot() {
        Long teacher = jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active, created_at, updated_at)
                VALUES (?, 'x', 'Teacher', 'TEACHER', 'LOCAL', 'vi', true, now(), now()) RETURNING id
                """, Long.class, "it-teacher-" + UUID.randomUUID() + "@example.test");
        Long course = jdbc.queryForObject("INSERT INTO classes (name, teacher_id, is_active, created_at) "
                + "VALUES ('IT class', ?, true, now()) RETURNING id", Long.class, teacher);
        jdbc.update("INSERT INTO class_students (class_id, student_id, status, joined_at) VALUES (?, ?, 'ACTIVE', now())",
                course, student);
        Long open = assignment(course, teacher, "[" + done + "," + beforeOnly + "]", GIVEN_AT.plusDays(5));
        Long noDeadline = assignment(course, teacher, "[" + done + "]", null);
        Long graded = assignment(course, teacher, "[" + done + "]", GIVEN_AT.plusDays(1));
        assignment(course, teacher, null, GIVEN_AT.plusDays(1));  // given before word lists existed
        jdbc.update("INSERT INTO assignment_submissions (assignment_id, student_id, status, result_snapshot) "
                + "VALUES (?, ?, 'GRADED', '{\"version\":1,\"wordCount\":1}'::jsonb)", graded, student);

        List<Assignment> found = assignments.findOpenVocabularyAssignments(student, topicId.longValue());

        assertThat(found).extracting(Assignment::getId).containsExactly(open, noDeadline);
        assertThat(found.get(0).getVocabularyIds()).containsExactly(done, beforeOnly);
        assertThat(submissions.findByAssignmentId(graded)).singleElement()
                .satisfies(submission -> assertThat(submission.getResultSnapshot().get("wordCount").asInt()).isEqualTo(1));
    }

    private Long assignment(Long course, Long teacher, String vocabularyIds, LocalDateTime deadlineAt) {
        return jdbc.queryForObject("""
                INSERT INTO assignments (class_id, teacher_id, title, module_type, ref_id, vocabulary_ids, deadline_at,
                    content_updated_at, created_at)
                VALUES (?, ?, 'Words', 'VOCABULARY', ?, ?::jsonb, ?, ?, now()) RETURNING id
                """, Long.class, course, teacher, topicId.longValue(), vocabularyIds, deadlineAt, GIVEN_AT);
    }

    private Long round(Long vocabularyId, String status, Integer score, int xp, LocalDateTime completedAt) {
        LocalDateTime startedAt = completedAt == null ? GIVEN_AT.plusDays(3) : completedAt.minusMinutes(2);
        return jdbc.queryForObject("""
                INSERT INTO minigame_rounds (student_id, topic_id, vocabulary_id, status, total_questions, correct_count,
                    score, xp_earned, duration_seconds, started_at, completed_at)
                VALUES (?, ?, ?, ?, 4, 3, ?, ?, 60, ?, ?) RETURNING id
                """, Long.class, student, topicId, vocabularyId, status, score, xp, startedAt, completedAt);
    }

    private void question(Long roundId, int position, boolean correct) {
        jdbc.update("""
                INSERT INTO minigame_round_questions (round_id, position, game_type, prompt, expected_answer, answer,
                    is_correct, issued_at, answered_at)
                VALUES (?, ?, 'MATCHING_FLASH', '{}'::jsonb, 'A', 'A', ?, now(), now())
                """, roundId, position, correct);
    }
}
