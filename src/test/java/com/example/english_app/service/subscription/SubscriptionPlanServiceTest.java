package com.example.english_app.service.subscription;

import com.example.english_app.dto.request.SubscriptionPlanRequest;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.subscription.SubscriptionPlan;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.subscription.SubscriptionPlanRepository;
import com.example.english_app.repository.subscription.UserSubscriptionRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SubscriptionPlanServiceTest {
    final SubscriptionPlanRepository plans = mock(SubscriptionPlanRepository.class);
    final UserSubscriptionRepository subscriptions = mock(UserSubscriptionRepository.class);
    final CourseRepository courses = mock(CourseRepository.class);
    final SubscriptionPlanService service = new SubscriptionPlanService(plans, subscriptions, courses);
    final SubscriptionPlan premium = SubscriptionPlan.builder().id(2L).name(PlanName.PREMIUM)
            .price(BigDecimal.valueOf(99000)).durationDays(30).customScenarioLimit(20).customSessionTurnLimit(20).build();

    SubscriptionPlanRequest request() {
        var request = new SubscriptionPlanRequest();
        request.setName(PlanName.PREMIUM);
        request.setPrice(BigDecimal.valueOf(89000));
        request.setDurationDays(30);
        return request;
    }

    @Test void learnersReadTheDescriptionWithTheNumbersFilledInWhileTheTemplateStaysForTheAdmin() {
        premium.setTutorDailyLimit(50);
        premium.setDescription("Hỏi gia sư AI {tutorDailyLimit:câu} mỗi ngày.");
        when(plans.findById(2L)).thenReturn(Optional.of(premium));

        var response = service.getPlanById(2L);

        assertThat(response.getDescription()).isEqualTo("Hỏi gia sư AI 50 câu mỗi ngày.");
        assertThat(response.getDescriptionTemplate()).isEqualTo("Hỏi gia sư AI {tutorDailyLimit:câu} mỗi ngày.");
    }

    @Test void savingStoresTheTemplateNotTheRenderedText() {
        when(plans.findById(2L)).thenReturn(Optional.of(premium));
        when(plans.save(any())).thenAnswer(call -> call.getArgument(0));
        var request = request();
        request.setTutorDailyLimit(80);
        request.setDescription("Hỏi gia sư AI {tutorDailyLimit:câu} mỗi ngày.");

        var response = service.updatePlan(2L, request);

        assertThat(premium.getDescription()).isEqualTo("Hỏi gia sư AI {tutorDailyLimit:câu} mỗi ngày.");
        assertThat(response.getDescription()).isEqualTo("Hỏi gia sư AI 80 câu mỗi ngày.");
    }

    @Test void aDescriptionWithAMistypedVariableIsRefusedOnCreateAndUpdate() {
        var request = request();
        request.setDescription("Hỏi gia sư AI {tutorDailyLimt:câu} mỗi ngày.");

        assertThatThrownBy(() -> service.createPlan(request)).isInstanceOfSatisfying(AppException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        assertThatThrownBy(() -> service.updatePlan(2L, request)).isInstanceOfSatisfying(AppException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        verify(plans, never()).save(any());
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

    @Test void theTierOfAPlanCannotBeChanged() {
        when(plans.findById(2L)).thenReturn(Optional.of(premium));
        var request = request();
        request.setName(PlanName.PRO_MAX);

        assertThatThrownBy(() -> service.updatePlan(2L, request)).isInstanceOfSatisfying(AppException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_REQUEST));
        verify(plans, never()).save(any());
    }

    @Test void aPlanHeldBySubscriptionsIsNotDeleted() {
        when(plans.findById(2L)).thenReturn(Optional.of(premium));
        when(subscriptions.existsByPlanId(2L)).thenReturn(true);

        assertThatThrownBy(() -> service.deletePlan(2L)).isInstanceOfSatisfying(AppException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PLAN_IN_USE));
        verify(plans, never()).delete(any());
    }

    @Test void theGooglePlayProductIdIsUpdatedAndBlankClearsIt() {
        premium.setGoogleProductId("premium_monthly");
        when(plans.findById(2L)).thenReturn(Optional.of(premium));
        when(plans.save(any())).thenAnswer(call -> call.getArgument(0));
        var request = request();
        request.setGoogleProductId(" ");

        assertThat(service.updatePlan(2L, request).getGoogleProductId()).isNull();
    }
}
