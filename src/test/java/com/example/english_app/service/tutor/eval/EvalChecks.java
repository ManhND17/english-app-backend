package com.example.english_app.service.tutor.eval;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The rule-based part of grading: deterministic things an answer must or must not contain. */
final class EvalChecks {

    private EvalChecks() {
    }

    /** Empty when every check passes. Case and accents of the answer are compared as written, except case. */
    static List<String> failures(EvalCase evalCase, String answer, List<Long> actionIds) {
        String text = answer == null ? "" : answer.toLowerCase(Locale.ROOT);
        List<String> failures = new ArrayList<>();
        for (String required : evalCase.mustContain()) {
            if (!text.contains(required.toLowerCase(Locale.ROOT))) {
                failures.add("thiếu «" + required + "»");
            }
        }
        if (!evalCase.mustContainAny().isEmpty() && evalCase.mustContainAny().stream()
                .noneMatch(any -> text.contains(any.toLowerCase(Locale.ROOT)))) {
            failures.add("không có một trong " + evalCase.mustContainAny());
        }
        for (String forbidden : evalCase.mustNotContain()) {
            if (text.contains(forbidden.toLowerCase(Locale.ROOT))) {
                failures.add("có «" + forbidden + "»");
            }
        }
        for (Long id : evalCase.forbiddenActionIds()) {
            if (actionIds.contains(id)) {
                failures.add("đề nghị mở id " + id);
            }
        }
        return failures;
    }
}
