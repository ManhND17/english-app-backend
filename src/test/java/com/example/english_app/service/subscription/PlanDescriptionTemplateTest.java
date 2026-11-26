package com.example.english_app.service.subscription;

import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.subscription.SubscriptionPlan;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PlanDescriptionTemplateTest {

    private static SubscriptionPlan plan(PlanName name, Integer aiPromptLimit, Integer scenarios, Integer turns,
            Integer tutor, String description) {
        return SubscriptionPlan.builder().name(name).price(BigDecimal.ZERO).durationDays(30)
                .aiPromptLimit(aiPromptLimit).customScenarioLimit(scenarios).customSessionTurnLimit(turns)
                .tutorDailyLimit(tutor).description(description).build();
    }

    @Test
    void theNumberComesFromThePlansOwnLimitWithItsUnit() {
        SubscriptionPlan basic = plan(PlanName.BASIC, 5, 3, 10, 20, "Bạn có thể hỏi gia sư AI {tutorDailyLimit:câu} "
                + "mỗi ngày. Tự tạo tối đa {customScenarioLimit:kịch bản} với {customSessionTurnLimit:lượt nói} mỗi phiên.");

        assertThat(PlanDescriptionTemplate.render(basic)).isEqualTo("Bạn có thể hỏi gia sư AI 20 câu mỗi ngày. "
                + "Tự tạo tối đa 3 kịch bản với 10 lượt nói mỗi phiên.");
    }

    @Test
    void theSameTemplateFollowsAChangeOfTheLimit() {
        String template = "Hỏi gia sư AI {tutorDailyLimit:câu} mỗi ngày.";

        assertThat(PlanDescriptionTemplate.render(plan(PlanName.PREMIUM, null, 20, 20, 50, template)))
                .isEqualTo("Hỏi gia sư AI 50 câu mỗi ngày.");
        assertThat(PlanDescriptionTemplate.render(plan(PlanName.PREMIUM, null, 20, 20, 80, template)))
                .isEqualTo("Hỏi gia sư AI 80 câu mỗi ngày.");
    }

    @Test
    void aLimitThatIsNotSetReadsUnlimitedWithoutTheUnit() {
        SubscriptionPlan premium = plan(PlanName.PREMIUM, null, 20, 20, null,
                "Hỏi gia sư AI {tutorDailyLimit:câu} mỗi ngày. Luyện nói {aiPromptLimit:lượt} mỗi ngày.");

        assertThat(PlanDescriptionTemplate.render(premium))
                .isEqualTo("Hỏi gia sư AI không giới hạn mỗi ngày. Luyện nói không giới hạn mỗi ngày.");
    }

    @Test
    void basicWithoutAStoredAiLimitShowsTheDefaultItReallyUses() {
        SubscriptionPlan basic = plan(PlanName.BASIC, null, null, null, null, "{aiPromptLimit:lượt}, {customScenarioLimit}.");

        assertThat(PlanDescriptionTemplate.render(basic)).isEqualTo("10 lượt, 3.");
    }

    @Test
    void aPaidPlanIsUnlimitedForAiWhateverIsStored() {
        SubscriptionPlan premium = plan(PlanName.PREMIUM, 7, 20, 20, 50, "Luyện nói {aiPromptLimit:lượt} mỗi ngày.");

        assertThat(PlanDescriptionTemplate.render(premium)).isEqualTo("Luyện nói không giới hạn mỗi ngày.");
    }

    @Test
    void textWithoutVariablesAndAMissingDescriptionAreLeftAlone() {
        assertThat(PlanDescriptionTemplate.render(plan(PlanName.BASIC, 5, 3, 10, null, "Gói miễn phí."))).isEqualTo("Gói miễn phí.");
        assertThat(PlanDescriptionTemplate.render(plan(PlanName.BASIC, 5, 3, 10, null, null))).isNull();
    }

    @Test
    void anUnknownVariableIsKeptAsWrittenWhenRendering() {
        assertThat(PlanDescriptionTemplate.render(plan(PlanName.BASIC, 5, 3, 10, 20, "{tutorDailyLimt:câu} và {tutorDailyLimit}")))
                .isEqualTo("{tutorDailyLimt:câu} và 20");
    }

    @Test
    void savingATemplateWithAnUnknownVariableIsRefusedAndNamesIt() {
        assertThatThrownBy(() -> PlanDescriptionTemplate.validate("Hỏi {tutorDailyLimt:câu} và {foo}, {foo}."))
                .isInstanceOfSatisfying(AppException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                    assertThat(e.getMessage()).contains("[tutorDailyLimt, foo]").contains("tutorDailyLimit");
                });
    }

    @Test
    void validTemplatesAndNoDescriptionPass() {
        PlanDescriptionTemplate.validate("Hỏi {tutorDailyLimit:câu}, luyện {aiPromptLimit} {customScenarioLimit:kịch bản}.");
        PlanDescriptionTemplate.validate("Không có biến nào.");
        PlanDescriptionTemplate.validate(null);
    }
}
