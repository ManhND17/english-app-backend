package com.example.english_app.integration;

import com.example.english_app.entity.adaptive.RoadmapStageCheckpoint;
import com.example.english_app.entity.enums.RoadmapCheckpointStatus;
import com.example.english_app.repository.adaptive.RoadmapStageCheckpointRepository;
import com.example.english_app.repository.adaptive.TodayPlanItemRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The native queries over plan items (roadmap day activity, roadmap metrics) and the V160 checkpoint table. Dates
 * are in 2090 so that the population-wide metrics only see this test's rows.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class RoadmapDayPostgresIntegrationTest {

    private static final LocalDate D1 = LocalDate.of(2090, 1, 1);

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    @Autowired private TodayPlanItemRepository itemRepository;
    @Autowired private RoadmapStageCheckpointRepository checkpointRepository;
    @Autowired private JdbcTemplate jdbc;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private Long studentId;

    @BeforeEach
    void createStudentWithThreeRoadmapDays() {
        studentId = jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active,
                    created_at, updated_at)
                VALUES (?, 'x', 'IT roadmap days', 'STUDENT', 'LOCAL', 'vi', true, now(), now())
                RETURNING id
                """, Long.class, "it-roadmap-days-" + UUID.randomUUID() + "@example.test");
        long plan1 = plan(D1);
        long plan2 = plan(D1.plusDays(1));
        long plan3 = plan(D1.plusDays(2));
        long plan4 = plan(D1.plusDays(3));
        long plan5 = plan(D1.plusDays(4));
        item(plan1, "a", 1, "COMPLETED", 3, 0);
        item(plan1, "b", 1, "COMPLETED", 3, 0);
        item(plan2, "a", 2, "COMPLETED", 3, 0);
        item(plan2, "b", 2, "IN_PROGRESS", 1, 0);
        item(plan3, "b", 2, "COMPLETED", 3, 1);
        item(plan3, "c", 3, "IN_PROGRESS", 1, 0);
        item(plan4, "c", 3, "IN_PROGRESS", 2, 1);
        item(plan4, "d", 5, "REMOVED", 0, 0);
        item(plan5, "c", 3, "IN_PROGRESS", 2, 2);
        progress("VOCABULARY:1", 0);
        progress("IPA:BASIC", 1);
    }

    @Test
    void dayActivityCountsEarlierDatesWithNewLessonsDoneOnThatDay() {
        TodayPlanItemRepository.RoadmapDayActivity onFourthDay =
                itemRepository.roadmapDayActivity(studentId, 1, 1, 3, D1.plusDays(3));
        TodayPlanItemRepository.RoadmapDayActivity afterACarriedOverDayWithoutWork =
                itemRepository.roadmapDayActivity(studentId, 1, 1, 3, D1.plusDays(5));

        assertThat(onFourthDay.getFirstPlannedOn()).isEqualTo(D1.plusDays(2));
        assertThat(onFourthDay.getWorkedDays()).isEqualTo(1);
        assertThat(afterACarriedOverDayWithoutWork.getWorkedDays()).isEqualTo(2);
        assertThat(itemRepository.roadmapDayActivity(studentId, 1, 1, 5, D1.plusDays(4)).getFirstPlannedOn())
                .isNull();
    }

    @Test
    void practiceWithoutPassingCountsAndAFinishedShareIsNeitherAStallNorTheEndOfTheDay() {
        LocalDate first = D1.plusDays(40);
        lesson(plan(first), "e", 6, "IN_PROGRESS", "IPA_PRONUNCIATION", "[7, 8]", 2);
        practised("PRONUNCIATION_PRACTICED", "{\"phonemeId\": 7}", first);
        lesson(plan(first.plusDays(1)), "f", 6, "COMPLETED", "IPA_PRONUNCIATION", "[9]", 2);
        practised("PRONUNCIATION_PRACTICED", "{\"phonemeId\": 9}", first.plusDays(1));
        lesson(plan(first.plusDays(2)), "e", 6, "IN_PROGRESS", "IPA_PRONUNCIATION", "[7, 8]", "[8]", 1);
        practised("PRONUNCIATION_PRACTICED", "{\"phonemeId\": 3}", first.plusDays(2));
        practised("PRONUNCIATION_PRACTICED", "{\"phonemeId\": 7}", first.plusDays(2));
        lesson(plan(first.plusDays(3)), "v", 7, "TODO", "VOCABULARY", "[100, 101]", 1);
        practised("VOCAB_ROUND_COMPLETED", "{\"vocabularyId\": 101}", first.plusDays(3));

        assertThat(itemRepository.roadmapDayActivity(studentId, 1, 1, 6, first.plusDays(3)).getWorkedDays())
                .isEqualTo(1);
        assertThat(itemRepository.roadmapDayActivity(studentId, 1, 1, 7, first.plusDays(4)).getWorkedDays())
                .isEqualTo(1);
        assertThat(itemRepository.roadmapDayMetrics(first, first.plusDays(10), 1))
                .extracting(TodayPlanItemRepository.RoadmapDayMetric::getDayNumber,
                        TodayPlanItemRepository.RoadmapDayMetric::getFinished,
                        TodayPlanItemRepository.RoadmapDayMetric::getStalled)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(6, 0L, 1L),
                        org.assertj.core.groups.Tuple.tuple(7, 0L, 1L));
    }

    @Test
    void aDayWhoseRestWasLearntOnTheRoadmapScreenFinishesOnItsLastOfferedDate() {
        LocalDate first = D1.plusDays(60);
        lesson(plan(first), "g", 8, "COMPLETED", "VOCABULARY", "[1, 2]", 2);
        lesson(plan(first.plusDays(1)), "h", 9, "IN_PROGRESS", "VOCABULARY", "[3, 4]", 1);
        lesson(plan(first.plusDays(2)), "h", 9, "COMPLETED", "VOCABULARY", "[3, 4]", 2);

        assertThat(itemRepository.roadmapDayMetrics(first, first.plusDays(10), 2))
                .extracting(TodayPlanItemRepository.RoadmapDayMetric::getDayNumber,
                        TodayPlanItemRepository.RoadmapDayMetric::getFinished,
                        TodayPlanItemRepository.RoadmapDayMetric::getAvgCalendarDays)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(8, 1L, 1.0),
                        org.assertj.core.groups.Tuple.tuple(9, 0L, null));
    }

    @Test
    void dayMetricsTellFinishedSameDayFinishedLaterAndStalledDaysApart() {
        assertThat(itemRepository.roadmapDayMetrics(D1, D1.plusDays(30), 2))
                .extracting(TodayPlanItemRepository.RoadmapDayMetric::getDayNumber,
                        TodayPlanItemRepository.RoadmapDayMetric::getStarted,
                        TodayPlanItemRepository.RoadmapDayMetric::getFinished,
                        TodayPlanItemRepository.RoadmapDayMetric::getFinishedSameDay,
                        TodayPlanItemRepository.RoadmapDayMetric::getStalled,
                        TodayPlanItemRepository.RoadmapDayMetric::getAvgCalendarDays)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(1, 1L, 1L, 1L, 0L, 1.0),
                        org.assertj.core.groups.Tuple.tuple(2, 1L, 1L, 0L, 0L, 2.0),
                        org.assertj.core.groups.Tuple.tuple(3, 1L, 0L, 0L, 1L, null));
    }

    @Test
    void stageMetricMeasuresFromTheFirstPlannedDayToTheLastLessonDone() {
        TodayPlanItemRepository.RoadmapStageMetric metric = itemRepository.roadmapStageMetric(D1, D1.plusDays(30));

        assertThat(metric.getCompletedStages()).isEqualTo(1);
        assertThat(metric.getAvgCalendarDays()).isEqualTo(7.0);
        assertThat(metric.getMedianCalendarDays()).isEqualTo(7.0);
    }

    @Test
    void checkpointAttemptsAreSummarisedPerStageAndOnlyOneCanBeOpen() {
        checkpointRepository.saveAndFlush(checkpoint(RoadmapCheckpointStatus.FAILED, 50, D1.plusDays(7)));
        checkpointRepository.saveAndFlush(checkpoint(RoadmapCheckpointStatus.PASSED, 80, D1.plusDays(8)));
        checkpointRepository.saveAndFlush(checkpoint(RoadmapCheckpointStatus.IN_PROGRESS, null, null));

        assertThat(checkpointRepository.summarize(studentId, 1)).singleElement().satisfies(summary -> {
            assertThat(summary.getWeekNumber()).isEqualTo(1);
            assertThat(summary.getAttempts()).isEqualTo(2);
            assertThat(summary.getBestScorePercent()).isEqualTo(80);
            assertThat(summary.getPassedCount()).isEqualTo(1);
        });
        assertThat(checkpointRepository.existsByStudentIdAndRoadmapVersionAndWeekNumberAndStatus(
                studentId, 1, 1, RoadmapCheckpointStatus.PASSED)).isTrue();
        RoadmapStageCheckpointRepository.CheckpointMetric metric = checkpointRepository.metric(D1, D1.plusDays(30));
        assertThat(metric.getAttempts()).isEqualTo(2);
        assertThat(metric.getPassed()).isEqualTo(1);
        assertThat(metric.getStages()).isEqualTo(1);
        assertThat(metric.getAvgScorePercent()).isEqualTo(65.0);
        assertThatThrownBy(() -> checkpointRepository.saveAndFlush(
                checkpoint(RoadmapCheckpointStatus.IN_PROGRESS, null, null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private long plan(LocalDate date) {
        return jdbc.queryForObject("""
                INSERT INTO today_plans (student_id, plan_date, timezone, rules_version, budget_minutes,
                    input_hash, generated_at, expires_at)
                VALUES (?, ?, 'Asia/Ho_Chi_Minh', 'it', 15, 'hash', now(), now())
                RETURNING id
                """, Long.class, studentId, date);
    }

    /** An item of three lessons, {@code done} of them done, {@code doneBefore} already when it was offered. */
    private void item(long planId, String key, int day, String status, int done, int doneBefore) {
        jdbc.update("""
                INSERT INTO today_plan_items (plan_id, recommendation_id, type, target_json, navigation_json,
                    source_snapshot, reason_code, estimated_minutes, completed_units, total_units, status, position,
                    last_included_revision)
                VALUES (?, ?, 'ROADMAP_MODULE', CAST(? AS jsonb), '{}'::jsonb, CAST(? AS jsonb), 'ROADMAP_NEXT', 5,
                    ?, 3, ?, 0, 1)
                """, planId, key + day, "{\"roadmapVersion\":1,\"moduleKey\":\"" + key + "\",\"week\":1,\"day\":"
                + day + "}", "{\"unitsDoneBefore\":" + doneBefore + "}", done, status);
    }

    private void lesson(long planId, String key, int day, String status, String moduleType, String contentIds,
                        int lessonsLeft) {
        lesson(planId, key, day, status, moduleType, contentIds, contentIds, lessonsLeft);
    }

    /** An item with no lesson done on its date, offered when {@code lessonsLeft} lessons of its day were left. */
    private void lesson(long planId, String key, int day, String status, String moduleType, String contentIds,
                        String remainingIds, int lessonsLeft) {
        jdbc.update("""
                INSERT INTO today_plan_items (plan_id, recommendation_id, type, target_json, navigation_json,
                    source_snapshot, reason_code, estimated_minutes, completed_units, total_units, status, position,
                    last_included_revision)
                VALUES (?, ?, 'ROADMAP_MODULE', CAST(? AS jsonb), CAST(? AS jsonb), CAST(? AS jsonb), 'ROADMAP_NEXT', 5,
                    0, 3, ?, 0, 1)
                """, planId, key + day, "{\"roadmapVersion\":1,\"moduleKey\":\"" + key + "\",\"week\":1,\"day\":"
                + day + "}", "{\"remainingContentItemIds\":" + remainingIds + "}", "{\"unitsDoneBefore\":0,\"moduleType\":\"" + moduleType + "\",\"contentItemIds\":"
                + contentIds + ",\"dayLessonsLeft\":" + lessonsLeft + "}", status);
    }

    private void practised(String eventType, String payload, LocalDate on) {
        jdbc.update("""
                INSERT INTO learning_events (event_id, student_id, event_type, source, source_reference, payload,
                    score, occurred_at)
                VALUES (?, ?, ?, 'IT', ?, CAST(? AS jsonb), 40, ?)
                """, UUID.randomUUID(), studentId, eventType, UUID.randomUUID().toString(), payload, on.atTime(20, 0));
    }

    private void progress(String moduleKey, int index) {
        jdbc.update("""
                INSERT INTO roadmap_module_progress (student_id, roadmap_version, week_number, module_index,
                    module_key, module_type, done_count, total_count, status, completed_at)
                VALUES (?, 1, 1, ?, ?, 'VOCABULARY', 2, 2, 'COMPLETED', ?)
                """, studentId, index, moduleKey, D1.plusDays(6).atTime(10, 0));
    }

    private RoadmapStageCheckpoint checkpoint(RoadmapCheckpointStatus status, Integer score, LocalDate submittedOn) {
        return RoadmapStageCheckpoint.builder()
                .studentId(studentId)
                .roadmapVersion(1)
                .weekNumber(1)
                .questions(objectMapper.createArrayNode().add(objectMapper.createObjectNode().put("answer", 0)))
                .status(status)
                .totalCount(10)
                .correctCount(score == null ? null : score / 10)
                .scorePercent(score)
                .passPercent(70)
                .createdAt(LocalDateTime.now())
                .submittedAt(submittedOn == null ? null : submittedOn.atTime(9, 0))
                .build();
    }
}
