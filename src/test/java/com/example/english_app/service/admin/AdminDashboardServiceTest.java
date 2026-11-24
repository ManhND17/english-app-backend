package com.example.english_app.service.admin;

import com.example.english_app.config.AdminDashboardProperties;
import com.example.english_app.dto.response.admin.AdminDashboardOverviewResponse.Alert;
import com.example.english_app.dto.response.admin.AdminDashboardOverviewResponse.EnrollmentRequests;
import com.example.english_app.dto.response.admin.AdminDashboardOverviewResponse.PlacementMatrix;
import com.example.english_app.dto.response.subscription.AdminSubscriptionSummaryResponse;
import com.example.english_app.entity.enums.AdminAlertCode;
import com.example.english_app.entity.enums.AlertSeverity;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.repository.admin.AdminDashboardStore;
import com.example.english_app.repository.admin.AdminDashboardStore.ContentCounts;
import com.example.english_app.repository.admin.AdminDashboardStore.QuestionCell;
import com.example.english_app.repository.admin.AdminDashboardStore.Sample;
import com.example.english_app.service.subscription.AdminSubscriptionService;
import com.example.english_app.service.user.AdminUserService;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class AdminDashboardServiceTest {

    private static final Sample NONE = new Sample(0, List.of());
    private static final EnrollmentRequests NO_REQUESTS = new EnrollmentRequests(0, 0, 48);
    private static final AdminSubscriptionSummaryResponse NOTHING_ENDING =
            new AdminSubscriptionSummaryResponse(0, Map.of(PlanName.PREMIUM, 0L), 0, 7, 0);
    private static final PlacementMatrix FULL_MATRIX = new PlacementMatrix(30, 0, 0, 5, 300);
    private static final ContentCounts READY = new ContentCounts(10, 10, 2, 0, 0, 4, 3, 3, 44, 1);

    private final AdminDashboardService service = new AdminDashboardService(mock(AdminDashboardStore.class),
            mock(AdminUserService.class), mock(AdminSubscriptionService.class), new AdminDashboardProperties(),
            Clock.systemDefaultZone());

    @Test
    void noAlertsWhenEverythingIsInOrder() {
        assertThat(AdminDashboardService.alerts(NONE, NONE, NO_REQUESTS, 0, NOTHING_ENDING, FULL_MATRIX, READY, 0,
                NONE, 50, 30)).isEmpty();
    }

    @Test
    void alertsComeMostSevereFirstWithTheAffectedCourseNames() {
        List<Alert> alerts = AdminDashboardService.alerts(
                new Sample(4, List.of("IELTS 6.5", "TOEIC 500")),
                new Sample(2, List.of("Giao tiếp A2")),
                new EnrollmentRequests(9, 3, 48), 1,
                new AdminSubscriptionSummaryResponse(5, Map.of(PlanName.PREMIUM, 5L), 2, 7, 1),
                FULL_MATRIX, new ContentCounts(10, 8, 5, 1, 6, 4, 3, 3, 44, 1), 2,
                new Sample(1, List.of("Reading A2: My family")), 50, 30);

        assertThat(alerts).extracting(Alert::code).containsExactly(
                AdminAlertCode.BACKGROUND_JOBS_STUCK,
                AdminAlertCode.COURSE_TEACHER_UNAVAILABLE,
                AdminAlertCode.SUBSCRIPTION_PAYMENT_ISSUE,
                AdminAlertCode.ENROLLMENT_REQUESTS_OVERDUE,
                AdminAlertCode.SUBSCRIPTIONS_ENDING_SOON,
                AdminAlertCode.EXERCISES_LOW_SCORE,
                AdminAlertCode.COURSE_UNSCHEDULED,
                AdminAlertCode.TOPICS_WITHOUT_WORDS,
                AdminAlertCode.EXERCISES_IN_DRAFT);
        assertThat(alerts.getFirst().count()).isEqualTo(2);
        Alert first = alerts.get(1);
        assertThat(first.severity()).isEqualTo(AlertSeverity.CRITICAL);
        assertThat(first.count()).isEqualTo(4);
        assertThat(first.samples()).containsExactly("IELTS 6.5", "TOEIC 500");
        assertThat(alerts.get(3).message()).contains("3 yêu cầu", "48 giờ");
        Alert lowScore = alerts.get(5);
        assertThat(lowScore.message()).contains("dưới 50", "30 ngày");
        assertThat(lowScore.samples()).containsExactly("Reading A2: My family");
    }

    @Test
    void anEmptyPlacementCellIsAWarningAndOnlySparseCellsAreInformation() {
        List<Alert> empty = AdminDashboardService.alerts(NONE, NONE, NO_REQUESTS, 0, NOTHING_ENDING,
                new PlacementMatrix(30, 2, 4, 5, 100), READY, 0, NONE, 50, 30);
        List<Alert> sparse = AdminDashboardService.alerts(NONE, NONE, NO_REQUESTS, 0, NOTHING_ENDING,
                new PlacementMatrix(30, 0, 4, 5, 100), READY, 0, NONE, 50, 30);

        assertThat(empty).singleElement().satisfies(alert -> {
            assertThat(alert.code()).isEqualTo(AdminAlertCode.PLACEMENT_MATRIX_GAPS);
            assertThat(alert.severity()).isEqualTo(AlertSeverity.WARNING);
            assertThat(alert.count()).isEqualTo(2);
        });
        assertThat(sparse).singleElement().satisfies(alert -> {
            assertThat(alert.severity()).isEqualTo(AlertSeverity.INFO);
            assertThat(alert.count()).isEqualTo(4);
        });
    }

    @Test
    void placementMatrixCountsEmptyAndSparseCellsOfAllLevelsAndSkills() {
        PlacementMatrix matrix = service.placementMatrix(List.of(
                new QuestionCell(CefrLevel.A1, Skill.VOCABULARY, 12),
                new QuestionCell(CefrLevel.A1, Skill.GRAMMAR, 4),
                new QuestionCell(CefrLevel.B2, Skill.READING, 1)));

        assertThat(matrix.cells()).isEqualTo(30);
        assertThat(matrix.emptyCells()).isEqualTo(27);
        assertThat(matrix.sparseCells()).isEqualTo(2);
        assertThat(matrix.activeQuestions()).isEqualTo(17);
    }
}
