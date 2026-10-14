package com.example.english_app.integration;

import com.example.english_app.dto.response.WrongWordResponse;
import com.example.english_app.entity.vocabulary.MinigameRound;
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

/** V82/V83 word rounds against a real database: the JPQL behind word statuses and topic history. */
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
        Map<Long, WordRoundSummary> rows = rounds.summarizeWords(student, topicId, GIVEN_AT).stream()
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
