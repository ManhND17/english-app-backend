package com.example.english_app.service.subscription;

import com.example.english_app.dto.request.SubscriptionPlanRequest;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.subscription.SubscriptionPlan;
import com.example.english_app.repository.subscription.SubscriptionPlanRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SubscriptionPlanServiceTest {
    final SubscriptionPlanRepository plans = mock(SubscriptionPlanRepository.class);
    final SubscriptionPlanService service = new SubscriptionPlanService(plans);
    final SubscriptionPlan premium = SubscriptionPlan.builder().id(2L).name(PlanName.PREMIUM)
            .price(BigDecimal.valueOf(99000)).durationDays(30).customScenarioLimit(20).customSessionTurnLimit(20).build();

    SubscriptionPlanRequest request() {
        var request = new SubscriptionPlanRequest();
        request.setName(PlanName.PREMIUM);
        request.setPrice(BigDecimal.valueOf(89000));
        request.setDurationDays(30);
        return request;
    }

    @Test void updateFromAnOlderAdminClientKeepsTheScenarioLimits() {
        when(plans.findById(2L)).thenReturn(Optional.of(premium));
        when(plans.save(any())).thenAnswer(call -> call.getArgument(0));

        var response = service.updatePlan(2L, request());

        assertThat(response.getPrice()).isEqualByComparingTo("89000");
        assertThat(response.getCustomScenarioLimit()).isEqualTo(20);
        assertThat(response.getCustomSessionTurnLimit()).isEqualTo(20);
    }

    @Test void updateChangesTheScenarioLimitsWhenSent() {
        when(plans.findById(2L)).thenReturn(Optional.of(premium));
        when(plans.save(any())).thenAnswer(call -> call.getArgument(0));
        var request = request();
        request.setCustomScenarioLimit(30);
        request.setCustomSessionTurnLimit(25);

        var response = service.updatePlan(2L, request);

        assertThat(response.getCustomScenarioLimit()).isEqualTo(30);
        assertThat(response.getCustomSessionTurnLimit()).isEqualTo(25);
    }
}
