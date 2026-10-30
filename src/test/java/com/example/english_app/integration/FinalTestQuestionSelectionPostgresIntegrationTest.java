package com.example.english_app.integration;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.QuestionType;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.enums.TestPurpose;
import com.example.english_app.entity.onboarding.PlacementTestAnswer;
import com.example.english_app.entity.onboarding.PlacementTestSession;
import com.example.english_app.entity.question.Question;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.question.PlacementTestAnswerRepository;
import com.example.english_app.repository.question.PlacementTestSessionRepository;
import com.example.english_app.repository.question.QuestionRepository;
import com.example.english_app.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class FinalTestQuestionSelectionPostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    @Autowired private QuestionRepository questionRepository;
    @Autowired private PlacementTestSessionRepository sessionRepository;
    @Autowired private PlacementTestAnswerRepository answerRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcTemplate jdbc;

    private User student;
    private User anotherStudent;

    @BeforeEach
    void setUp() {
        jdbc.update("UPDATE questions SET is_active = false WHERE skill = 'VOCABULARY'");
        student = createStudent("final-it-student");
        anotherStudent = createStudent("final-it-other");
    }

    @Test
    void findBestAvailableForStudent_prefersUnseenQuestionOverQuestionAnsweredInPlacement() {
        Question seenInPlacement = saveVocabQuestion(CefrLevel.B1, "A");
        Question unseenForStudent = saveVocabQuestion(CefrLevel.B1, "B");

        PlacementTestSession placementSession = saveSession(student, TestPurpose.PLACEMENT, null, true);
        saveAnswer(placementSession, seenInPlacement, LocalDateTime.now().minusDays(14));

        PlacementTestSession otherStudentSession = saveSession(anotherStudent, TestPurpose.PLACEMENT, null, true);
        saveAnswer(otherStudentSession, unseenForStudent, LocalDateTime.now().minusDays(1));

        PlacementTestSession finalSession = saveSession(student, TestPurpose.FINAL, 1, false);

        for (int i = 0; i < 5; i++) {
            Question selected = questionRepository.findBestAvailableForStudent(
                            finalSession.getId(), student.getId(), Skill.VOCABULARY.name(), CefrLevel.B1.ordinal())
                    .orElseThrow();
            assertThat(selected.getId()).isEqualTo(unseenForStudent.getId());
        }
    }

    @Test
    void findBestAvailableForStudent_reusesOldestAnsweredQuestionAtClosestCefrWhenAllSeen() {
        Question olderB1 = saveVocabQuestion(CefrLevel.B1, "A");
        Question newerB1 = saveVocabQuestion(CefrLevel.B1, "B");
        Question oldestA1 = saveVocabQuestion(CefrLevel.A1, "C");
        Question answeredInCurrentFinal = saveVocabQuestion(CefrLevel.B1, "D");

        PlacementTestSession placementSession = saveSession(student, TestPurpose.PLACEMENT, null, true);
        saveAnswer(placementSession, oldestA1, LocalDateTime.now().minusDays(30));
        saveAnswer(placementSession, olderB1, LocalDateTime.now().minusDays(10));
        saveAnswer(placementSession, newerB1, LocalDateTime.now().minusDays(2));

        PlacementTestSession finalSession = saveSession(student, TestPurpose.FINAL, 1, false);
        saveAnswer(finalSession, answeredInCurrentFinal, LocalDateTime.now().minusMinutes(5));

        Question selected = questionRepository.findBestAvailableForStudent(
                        finalSession.getId(), student.getId(), Skill.VOCABULARY.name(), CefrLevel.B1.ordinal())
                .orElseThrow();

        assertThat(selected.getId()).isEqualTo(olderB1.getId());
    }

    @Test
    void partialUniqueIndex_allowsConcurrentPlacementAndFinalButRejectsSecondActiveFinal() {
        PlacementTestSession activePlacement = saveSession(student, TestPurpose.PLACEMENT, null, false);
        PlacementTestSession activeFinal = saveSession(student, TestPurpose.FINAL, 1, false);

        assertThat(activePlacement.getId()).isNotNull();
        assertThat(activeFinal.getId()).isNotNull();

        assertThatThrownBy(() -> saveSession(student, TestPurpose.FINAL, 1, false))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private User createStudent(String prefix) {
        Long id = jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active,
                    created_at, updated_at)
                VALUES (?, 'x', 'IT Final Student', 'STUDENT', 'LOCAL', 'vi', true, now(), now())
                RETURNING id
                """, Long.class, prefix + "-" + UUID.randomUUID() + "@example.test");
        return userRepository.findById(id).orElseThrow();
    }

    private Question saveVocabQuestion(CefrLevel level, String correctAnswer) {
        return questionRepository.saveAndFlush(Question.builder()
                .cefrLevel(level)
                .skill(Skill.VOCABULARY)
                .questionType(QuestionType.MULTIPLE_CHOICE)
                .contentJson("{\"question\":\"Pick one\",\"options\":[\"A\",\"B\",\"C\",\"D\"]}")
                .correctAnswer(correctAnswer)
                .timeoutSeconds(30)
                .isActive(true)
                .build());
    }

    private PlacementTestSession saveSession(
            User owner, TestPurpose purpose, Integer roadmapVersion, boolean completed) {
        LocalDateTime now = LocalDateTime.now();
        return sessionRepository.saveAndFlush(PlacementTestSession.builder()
                .student(owner)
                .purpose(purpose)
                .roadmapVersion(roadmapVersion)
                .startedAt(now)
                .lastActivityAt(now)
                .isCompleted(completed)
                .build());
    }

    private void saveAnswer(PlacementTestSession session, Question question, LocalDateTime answeredAt) {
        answerRepository.saveAndFlush(PlacementTestAnswer.builder()
                .session(session)
                .question(question)
                .answerGiven(question.getCorrectAnswer())
                .isCorrect(true)
                .submissionId(UUID.randomUUID())
                .requestHash("hash")
                .submissionType("ANSWER")
                .answeredAt(answeredAt)
                .build());
    }
}

