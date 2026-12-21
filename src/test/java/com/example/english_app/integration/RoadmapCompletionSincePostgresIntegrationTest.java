package com.example.english_app.integration;

import com.example.english_app.repository.adaptive.LearningEventRepository;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.example.english_app.repository.speaking.SpeakingSessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** The queries that count a roadmap lesson as done only from the moment the roadmap was made. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class RoadmapCompletionSincePostgresIntegrationTest {

    private static final LocalDateTime ROADMAP_STARTED = LocalDateTime.of(2026, 6, 1, 8, 0);

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    @Autowired private LearningEventRepository learningEventRepository;
    @Autowired private PronunciationPracticeLogRepository pronunciationRepository;
    @Autowired private SpeakingSessionRepository speakingRepository;
    @Autowired private JdbcTemplate jdbc;

    private long studentId;

    @BeforeEach
    void setUp() {
        studentId = jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active,
                    created_at, updated_at)
                VALUES (?, 'x', 'IT Roadmap Student', 'STUDENT', 'LOCAL', 'vi', true, now(), now())
                RETURNING id
                """, Long.class, "roadmap-it-" + UUID.randomUUID() + "@example.test");
    }

    @Test
    void wordCountsOnlyWhenRememberedSinceTheRoadmapStarted() {
        review(101L, "GOOD", ROADMAP_STARTED.minusDays(3));
        review(102L, "AGAIN", ROADMAP_STARTED.plusHours(1));
        review(103L, "FAIR", ROADMAP_STARTED.plusHours(2));
        review(104L, "EASY", ROADMAP_STARTED);

        assertThat(learningEventRepository.findVocabularyRememberedSince(studentId,
                List.of(101L, 102L, 103L, 104L, 105L), 1, ROADMAP_STARTED))
                .containsExactlyInAnyOrder(103L, 104L);
    }

    @Test
    void wordNeedsTheConfiguredNumberOfRightAnswers() {
        review(201L, "GOOD", ROADMAP_STARTED.plusHours(1));
        review(202L, "GOOD", ROADMAP_STARTED.plusHours(1));
        review(202L, "HARD", ROADMAP_STARTED.plusHours(2));
        review(202L, "GOOD", ROADMAP_STARTED.plusHours(3));

        assertThat(learningEventRepository.findVocabularyRememberedSince(studentId, List.of(201L, 202L), 2,
                ROADMAP_STARTED)).containsExactly(202L);
    }

    @Test
    void miniGameRoundCountsItsRightAnswersForItsWord() {
        round(301L, 2, ROADMAP_STARTED.plusHours(1));
        round(302L, 0, ROADMAP_STARTED.plusHours(1));
        round(303L, 4, ROADMAP_STARTED.minusDays(1));

        assertThat(learningEventRepository.findVocabularyRememberedSince(studentId, List.of(301L, 302L, 303L), 1,
                ROADMAP_STARTED)).containsExactly(301L);
        assertThat(learningEventRepository.findVocabularyRememberedSince(studentId, List.of(301L), 3,
                ROADMAP_STARTED)).isEmpty();
    }

    @Test
    void phonemeCountsOnlyWhenPassedSinceTheRoadmapStarted() {
        var words = jdbc.queryForList("SELECT id, phoneme_id FROM ipa_example_words ORDER BY id LIMIT 2");
        long oldWord = ((Number) words.get(0).get("id")).longValue();
        short oldPhoneme = ((Number) words.get(0).get("phoneme_id")).shortValue();
        long newWord = ((Number) words.get(1).get("id")).longValue();
        short newPhoneme = ((Number) words.get(1).get("phoneme_id")).shortValue();
        pronunciation(oldWord, 90, ROADMAP_STARTED.minusDays(1));
        pronunciation(newWord, 50, ROADMAP_STARTED.plusHours(1));

        assertThat(pronunciationRepository.findPassedPhonemeIdsSince(studentId, List.of(oldPhoneme, newPhoneme),
                (short) 60, ROADMAP_STARTED)).isEmpty();

        pronunciation(newWord, 75, ROADMAP_STARTED.plusHours(2));

        assertThat(pronunciationRepository.findPassedPhonemeIdsSince(studentId, List.of(oldPhoneme, newPhoneme),
                (short) 60, ROADMAP_STARTED)).containsExactly(newPhoneme);
    }

    @Test
    void scenarioCountsOnlyWhenCompletedSinceTheRoadmapStarted() {
        List<Integer> scenarios = jdbc.queryForList("SELECT id FROM speaking_scenarios ORDER BY id LIMIT 2",
                Integer.class);
        speaking(scenarios.get(0), ROADMAP_STARTED.minusDays(2));
        speaking(scenarios.get(1), ROADMAP_STARTED.plusDays(1));

        assertThat(speakingRepository.findCompletedScenarioIdsSince(studentId, scenarios, ROADMAP_STARTED))
                .containsExactly(scenarios.get(1));
    }

    private void review(long vocabularyId, String rating, LocalDateTime at) {
        learningEventRepository.insertIfAbsent(UUID.randomUUID(), studentId, "VOCAB_REVIEWED", "VOCAB_REVIEW",
                "it-" + UUID.randomUUID(), "VOCABULARY", "VOCABULARY", vocabularyId, null, null, null,
                "{\"rating\":\"" + rating + "\",\"vocabularyId\":" + vocabularyId + "}", (short) 1, at, null, at);
    }

    private void round(long vocabularyId, int correct, LocalDateTime at) {
        learningEventRepository.insertIfAbsent(UUID.randomUUID(), studentId, "VOCAB_ROUND_COMPLETED", "MINIGAME_ROUND",
                "it-" + UUID.randomUUID(), "VOCABULARY", "TOPIC", 9L, null, null, null,
                "{\"vocabularyId\":" + vocabularyId + ",\"totalQuestions\":4,\"correctCount\":" + correct + "}",
                (short) 1, at, null, at);
    }

    private void pronunciation(long exampleWordId, int score, LocalDateTime at) {
        jdbc.update("""
                INSERT INTO pronunciation_practice_logs (student_id, practice_type, ref_id, overall_score, practiced_at)
                VALUES (?, 'IPA_PHONEME', ?, ?, ?)
                """, studentId, exampleWordId, score, at);
    }

    private void speaking(int scenarioId, LocalDateTime endedAt) {
        jdbc.update("""
                INSERT INTO speaking_sessions (student_id, scenario_id, status, hint_used_count, started_at, ended_at)
                VALUES (?, ?, 'COMPLETED', 0, ?, ?)
                """, studentId, scenarioId, endedAt.minusMinutes(10), endedAt);
    }
}
