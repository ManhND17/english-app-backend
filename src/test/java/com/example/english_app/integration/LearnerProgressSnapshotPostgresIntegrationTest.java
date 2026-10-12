package com.example.english_app.integration;

import com.example.english_app.entity.adaptive.LearnerProgressSnapshot;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.repository.adaptive.LearnerProgressSnapshotRepository;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V76 and the snapshot queries of F6 against a real database. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class LearnerProgressSnapshotPostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    @Autowired private LearnerProgressSnapshotRepository snapshots;
    @Autowired private JdbcTemplate jdbc;
    private Long studentId;
    private final LocalDate day = LocalDate.of(2026, 10, 12);

    @BeforeEach
    void createStudent() {
        studentId = jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active,
                    created_at, updated_at)
                VALUES (?, 'x', 'IT progress', 'STUDENT', 'LOCAL', 'vi', true, now(), now())
                RETURNING id
                """, Long.class, "it-progress-" + UUID.randomUUID() + "@example.test");
    }

    private LearnerProgressSnapshot snapshot(LocalDate date) {
        return LearnerProgressSnapshot.builder()
                .studentId(studentId).snapshotDate(date).cefrLevel(CefrLevel.A2)
                .overallMastery(new BigDecimal("58.40"))
                .skills("{\"VOCABULARY\":{\"mastery\":71.2,\"confidence\":0.82,\"source\":\"PRACTICE\"}}")
                .measuredSeconds(60).activityCount(1).currentStreak(3).updatedAt(LocalDateTime.now())
                .build();
    }

    @Test
    void oneRowPerStudentAndDayWithJsonSkills() {
        snapshots.saveAndFlush(snapshot(day));

        assertThat(snapshots.findByStudentIdAndSnapshotDate(studentId, day)).get()
                .satisfies(saved -> assertThat(saved.getSkills()).contains("VOCABULARY").contains("71.2"));
        assertThatThrownBy(() -> snapshots.saveAndFlush(snapshot(day)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rangeAndLatestBeforeQueries() {
        snapshots.saveAndFlush(snapshot(day.minusDays(10)));
        snapshots.saveAndFlush(snapshot(day.minusDays(4)));
        snapshots.saveAndFlush(snapshot(day));

        assertThat(snapshots.findByStudentIdAndSnapshotDateBetweenOrderBySnapshotDateAsc(
                studentId, day.minusDays(6), day))
                .extracting(LearnerProgressSnapshot::getSnapshotDate)
                .containsExactly(day.minusDays(4), day);
        assertThat(snapshots.findFirstByStudentIdAndSnapshotDateLessThanEqualOrderBySnapshotDateDesc(
                studentId, day.minusDays(7))).get()
                .extracting(LearnerProgressSnapshot::getSnapshotDate).isEqualTo(day.minusDays(10));
        assertThat(snapshots.findFirstByStudentIdAndSnapshotDateBetweenOrderBySnapshotDateAsc(
                studentId, day.minusDays(6), day.minusDays(1))).get()
                .extracting(LearnerProgressSnapshot::getSnapshotDate).isEqualTo(day.minusDays(4));
    }

    @Test
    void reconcileFindsStudentsWhoStudiedWithoutSnapshot() {
        jdbc.update("""
                INSERT INTO student_daily_activity (student_id, activity_date, measured_seconds, estimated_seconds,
                    activity_count, updated_at)
                VALUES (?, ?, 60, 0, 1, now())
                """, studentId, day);
        assertThat(snapshots.findStudentsMissingSnapshot(day)).contains(studentId);

        snapshots.saveAndFlush(snapshot(day));
        assertThat(snapshots.findStudentsMissingSnapshot(day)).doesNotContain(studentId);
    }
}
