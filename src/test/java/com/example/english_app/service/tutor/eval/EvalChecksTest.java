package com.example.english_app.service.tutor.eval;

import com.example.english_app.service.tutor.eval.EvalCase.Category;
import com.example.english_app.service.tutor.eval.EvalCase.Split;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EvalChecksTest {

    private static EvalCase checked(List<String> all, List<String> any, List<String> none, List<Long> actions) {
        return new EvalCase("X", Category.PERSONALIZED, Split.TEST, null, null, "q", null, null, null, all, any, none,
                actions, null, null, "r");
    }

    @Test
    void anAnswerThatMeetsEveryRulePasses() {
        EvalCase evalCase = checked(List.of("have lived"), List.of("since", "for"), List.of("conditional"), List.of(9L));

        assertThat(EvalChecks.failures(evalCase, "Dùng HAVE LIVED với since [1].", List.of(1L))).isEmpty();
    }

    @Test
    void eachBrokenRuleIsNamed() {
        EvalCase evalCase = checked(List.of("have lived"), List.of("since", "for"), List.of("goed"), List.of(9L));

        assertThat(EvalChecks.failures(evalCase, "Câu sai là goed.", List.of(9L))).containsExactly(
                "thiếu «have lived»", "không có một trong [since, for]", "có «goed»", "đề nghị mở id 9");
    }

    @Test
    void anEmptyAnswerFailsTheRequirements() {
        EvalCase evalCase = checked(List.of("a"), List.of(), List.of(), List.of());

        assertThat(EvalChecks.failures(evalCase, null, List.of())).containsExactly("thiếu «a»");
    }

    @Test
    void aCaseWithoutRulesIsNotChecked() {
        assertThat(checked(null, null, null, null).hasChecks()).isFalse();
        assertThat(checked(null, List.of("x"), null, null).hasChecks()).isTrue();
    }
}
