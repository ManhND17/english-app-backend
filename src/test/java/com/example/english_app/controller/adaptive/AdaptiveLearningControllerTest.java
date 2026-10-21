package com.example.english_app.controller.adaptive;

import com.example.english_app.dto.response.adaptive.AchievedMilestoneResponse;
import com.example.english_app.dto.response.adaptive.MilestonesResponse;
import com.example.english_app.dto.response.adaptive.UpcomingMilestoneResponse;
import com.example.english_app.service.adaptive.activity.StudyTimeService;
import com.example.english_app.service.adaptive.learner.LearnerProfileService;
import com.example.english_app.service.adaptive.milestone.MilestoneProgressService;
import com.example.english_app.service.adaptive.progress.ProgressHistoryService;
import com.example.english_app.service.adaptive.progress.ProgressSummaryService;
import com.example.english_app.service.adaptive.recommendation.TodayPlanService;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdaptiveLearningControllerTest {

    @Test
    void milestonesUsesAuthenticatedStudentAndDisablesCaching() {
        MilestoneProgressService milestoneService = mock(MilestoneProgressService.class);
        var expected = new MilestonesResponse(
                List.of(new AchievedMilestoneResponse(
                        "STREAK", "7", LocalDateTime.of(2026, 10, 15, 8, 0), Map.of("streak", 7))),
                List.of(new UpcomingMilestoneResponse(
                        "STREAK", "14", BigDecimal.valueOf(9), BigDecimal.valueOf(14),
                        new BigDecimal("64.29"))));
        when(milestoneService.milestones(7L)).thenReturn(expected);
        AdaptiveLearningController controller = new AdaptiveLearningController(
                mock(TodayPlanService.class), mock(LearnerProfileService.class), mock(StudyTimeService.class),
                mock(ProgressSummaryService.class), mock(ProgressHistoryService.class), milestoneService);

        var response = controller.milestones(authentication(7L));

        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getData()).isEqualTo(expected);
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        verify(milestoneService).milestones(7L);
    }

    private JwtAuthenticationToken authentication(Long userId) {
        Jwt jwt = new Jwt(
                "token", Instant.now(), Instant.now().plusSeconds(300),
                Map.of("alg", "none"), Map.of("sub", "student", "userId", userId));
        return new JwtAuthenticationToken(jwt);
    }
}
