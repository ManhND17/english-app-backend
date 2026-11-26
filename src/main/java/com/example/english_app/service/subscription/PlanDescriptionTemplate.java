package com.example.english_app.service.subscription;

import com.example.english_app.entity.subscription.SubscriptionPlan;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.subscription.AiPlanLimits.Limits;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A plan's description with its limits written as variables, e.g. {@code {tutorDailyLimit:câu}}: the number comes from
 * the plan's own limit fields, so the text cannot disagree with them. A limit that is not set reads "không giới hạn".
 */
public final class PlanDescriptionTemplate {

    public static final List<String> VARIABLES = List.of("aiPromptLimit", "customScenarioLimit",
            "customSessionTurnLimit", "tutorDailyLimit");
    static final String UNLIMITED = "không giới hạn";
    // {name} or {name:unit}; the unit follows the number, e.g. "20 câu", and is left out when there is no number.
    private static final Pattern VARIABLE = Pattern.compile("\\{(\\w+)(?::([^{}]+))?}");

    private PlanDescriptionTemplate() {
    }

    /** What a learner reads: the template with the plan's effective limits filled in. */
    public static String render(SubscriptionPlan plan) {
        return render(plan.getDescription(), AiPlanLimits.limitsOf(plan));
    }

    static String render(String template, Limits limits) {
        if (template == null) {
            return null;
        }
        Matcher matcher = VARIABLE.matcher(template);
        StringBuilder text = new StringBuilder();
        while (matcher.find()) {
            String name = matcher.group(1);
            String replacement = VARIABLES.contains(name) ? value(name, limits, matcher.group(2)) : matcher.group();
            matcher.appendReplacement(text, Matcher.quoteReplacement(replacement));
        }
        return matcher.appendTail(text).toString();
    }

    /**
     * @throws AppException VALIDATION_FAILED naming the variables that do not exist, so a typo is caught on save
     *         instead of showing "{tutorDailyLimt}" to learners
     */
    public static void validate(String template) {
        if (template == null) {
            return;
        }
        List<String> unknown = new ArrayList<>();
        Matcher matcher = VARIABLE.matcher(template);
        while (matcher.find()) {
            if (!VARIABLES.contains(matcher.group(1)) && !unknown.contains(matcher.group(1))) {
                unknown.add(matcher.group(1));
            }
        }
        if (!unknown.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_FAILED, "Mô tả có biến không hợp lệ: " + unknown
                    + ". Biến dùng được: " + VARIABLES);
        }
    }

    private static String value(String name, Limits limits, String unit) {
        Integer limit = switch (name) {
            case "aiPromptLimit" -> limits.dailyAiLimit();
            case "customScenarioLimit" -> limits.customScenarioLimit();
            case "customSessionTurnLimit" -> limits.customSessionTurnLimit();
            default -> limits.tutorDailyLimit();
        };
        if (limit == null) {
            return UNLIMITED;
        }
        return unit == null || unit.isBlank() ? String.valueOf(limit) : limit + " " + unit.strip();
    }
}
