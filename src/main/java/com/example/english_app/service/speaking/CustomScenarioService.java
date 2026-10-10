package com.example.english_app.service.speaking;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.english_app.dto.request.CustomScenarioRequest;
import com.example.english_app.dto.request.ScenarioSuggestRequest;
import com.example.english_app.dto.response.AiUsageResponse;
import com.example.english_app.dto.response.CustomScenarioResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.ScenarioSuggestResponse;
import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.speaking.SpeakingScenario;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.LearnerProfileRepository;
import com.example.english_app.repository.speaking.SpeakingScenarioRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.integration.AiRateLimiterService;
import com.example.english_app.service.subscription.AiPlanLimits;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Learner-created speaking scenarios: private to their owner, limited per plan, never used by the library,
 * roadmap or class assignments. The learner never writes the AI system prompt; their fields fill the fixed
 * dialogue prompt ({@link SpeakingAiClient#replyInstructions}).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CustomScenarioService {
    static final CefrLevel DEFAULT_LEVEL = CefrLevel.A2;
    private static final Set<String> CHANGE_FIELDS =
            Set.of("title", "situation", "aiRole", "aiBehavior", "goals", "hints");

    private final SpeakingScenarioRepository scenarios;
    private final UserRepository users;
    private final LearnerProfileRepository profiles;
    private final SpeakingAccess access;
    private final AiPlanLimits planLimits;
    private final AiRateLimiterService usage;
    private final SpeakingAiClient ai;
    private final SpeakingJson json;
    private final ObjectMapper objectMapper;
    private final Validator validator;

    @Transactional(readOnly = true)
    public PageResponse<CustomScenarioResponse> list(Pageable pageable) {
        return PageResponse.of(scenarios.findByOwnerIdAndDeletedAtIsNull(access.userId(), pageable)
                .map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public CustomScenarioResponse get(Integer id) {
        return toResponse(owned(id, access.userId()));
    }

    @Transactional
    public CustomScenarioResponse create(CustomScenarioRequest request) {
        Long userId = access.userId();
        // Serializes concurrent creates of the same learner, so the plan limit cannot be passed twice at once.
        User user = users.findByIdForUpdate(userId).orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        if (scenarios.countByOwnerIdAndDeletedAtIsNull(userId) >= planLimits.of(user).customScenarioLimit()) {
            throw ErrorCode.CUSTOM_SCENARIO_LIMIT_REACHED.toException();
        }

        CustomScenarioRequest clean = validUserInput(request, userId);
        if (scenarios.existsByOwnerIdAndTitleEnIgnoreCaseAndDeletedAtIsNull(userId, clean.getTitle())) {
            throw ErrorCode.SCENARIO_ALREADY_EXISTS.toException();
        }

        SpeakingScenario scenario = new SpeakingScenario();
        scenario.setOwnerId(userId);
        scenario.setIsActive(true);
        apply(scenario, clean);
        return toResponse(scenarios.save(scenario));
    }

    /** Sessions already started keep their own snapshot, so editing never changes them. */
    @Transactional
    public CustomScenarioResponse update(Integer id, CustomScenarioRequest request) {
        Long userId = access.userId();
        SpeakingScenario scenario = owned(id, userId);
        CustomScenarioRequest clean = validUserInput(request, userId);
        if (scenarios.existsByOwnerIdAndTitleEnIgnoreCaseAndIdNotAndDeletedAtIsNull(userId, clean.getTitle(), id)) {
            throw ErrorCode.SCENARIO_ALREADY_EXISTS.toException();
        }
        apply(scenario, clean);
        return toResponse(scenarios.save(scenario));
    }

    /** Soft delete: reports of past sessions still reference the scenario. */
    @Transactional
    public void delete(Integer id) {
        SpeakingScenario scenario = owned(id, access.userId());
        scenario.setDeletedAt(LocalDateTime.now());
        scenario.setIsActive(false);
        scenarios.save(scenario);
    }

    /**
     * Completes what the learner typed into a full scenario. Nothing is saved: the learner applies the suggestion
     * as is or edits it, then calls {@link #create}.
     */
    public ScenarioSuggestResponse suggest(ScenarioSuggestRequest request) {
        Long userId = access.userId();
        CefrLevel level = request.getCefrLevel() != null ? request.getCefrLevel() : profileLevel(userId);

        Map<String, Object> draft = new LinkedHashMap<>();
        draft.put("title", request.getTitle());
        draft.put("situation", request.getSituation());
        draft.put("aiRole", request.getAiRole());
        draft.put("aiBehavior", request.getAiBehavior());
        draft.put("goals", request.getGoals());
        draft.put("hints", request.getHints());
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("description", request.getDescription() == null ? "" : request.getDescription());
        input.put("draft", draft);
        input.put("cefrLevel", level.name());

        // One retry: an occasional malformed answer should not cost the learner a second AI request.
        for (int attempt = 1; attempt <= 2; attempt++) {
            JsonNode result;
            try {
                result = ai.suggestScenario(input);
            } catch (Exception e) {
                log.warn("Scenario suggestion failed for user {} (attempt {}): {}", userId, attempt, e.getMessage());
                if (attempt == 2) throw ErrorCode.SPEAKING_UNAVAILABLE.toException();
                continue;
            }
            ScenarioSuggestResponse response = readSuggestion(result, level);
            if (response != null) return response;
            log.warn("Invalid scenario suggestion for user {} (attempt {})", userId, attempt);
        }
        throw ErrorCode.SCENARIO_SUGGESTION_INVALID.toException();
    }

    @Transactional(readOnly = true)
    public AiUsageResponse usage() {
        User user = access.user();
        AiPlanLimits.Limits limits = planLimits.of(user);
        int used = usage.usedToday(user.getEmail());
        return AiUsageResponse.builder()
                .plan(limits.plan())
                .dailyLimit(limits.dailyAiLimit())
                .usedToday(used)
                .remainingToday(limits.dailyAiLimit() == null ? null : Math.max(0, limits.dailyAiLimit() - used))
                .customScenarioCount(scenarios.countByOwnerIdAndDeletedAtIsNull(user.getId()))
                .customScenarioLimit(limits.customScenarioLimit())
                .customSessionTurnLimit(limits.customSessionTurnLimit())
                .build();
    }

    /** {@code null} when the AI answer does not have the expected shape or breaks the create rules. */
    ScenarioSuggestResponse readSuggestion(JsonNode result, CefrLevel level) {
        if (!result.isObject() || !result.path("rejected").isBoolean()) return null;
        if (result.path("rejected").asBoolean()) {
            String reason = result.path("rejectReason").asText("").strip();
            return ScenarioSuggestResponse.builder()
                    .rejected(true)
                    .rejectReason(reason.isEmpty() ? "Nội dung kịch bản không phù hợp để luyện nói." : reason)
                    .changes(List.of())
                    .build();
        }

        CustomScenarioRequest suggestion;
        try {
            suggestion = objectMapper.treeToValue(result.path("suggestion"), CustomScenarioRequest.class);
        } catch (Exception e) {
            return null;
        }
        if (suggestion == null) return null;
        suggestion.setCefrLevel(level);
        suggestion = normalize(suggestion);
        if (!validator.validate(suggestion).isEmpty()) return null;

        List<ScenarioSuggestResponse.Change> changes = new ArrayList<>();
        for (JsonNode change : result.path("changes")) {
            String field = change.path("field").asText("");
            String note = change.path("note").asText("").strip();
            if (CHANGE_FIELDS.contains(field) && !note.isEmpty() && changes.size() < 5) {
                changes.add(new ScenarioSuggestResponse.Change(field, note));
            }
        }
        return ScenarioSuggestResponse.builder().rejected(false).suggestion(suggestion).changes(changes).build();
    }

    private CustomScenarioRequest validUserInput(CustomScenarioRequest request, Long userId) {
        CustomScenarioRequest clean = normalize(request);
        if (clean.getCefrLevel() == null) clean.setCefrLevel(profileLevel(userId));
        Set<ConstraintViolation<CustomScenarioRequest>> violations = validator.validate(clean);
        if (!violations.isEmpty()) {
            throw new AppException(ErrorCode.INVALID_REQUEST, violations.stream()
                    .map(ConstraintViolation::getMessage).sorted().collect(Collectors.joining("; ")));
        }
        return clean;
    }

    /** Trims text; goals are stored joined by ";" so a goal cannot contain one. */
    static CustomScenarioRequest normalize(CustomScenarioRequest request) {
        return CustomScenarioRequest.builder()
                .title(strip(request.getTitle()))
                .situation(strip(request.getSituation()))
                .aiRole(strip(request.getAiRole()))
                .aiBehavior(strip(request.getAiBehavior()))
                .goals(lines(request.getGoals()).stream().map(g -> g.replaceAll("\\s*[;\\r\\n]+\\s*", ", ")).toList())
                .cefrLevel(request.getCefrLevel())
                .hints(lines(request.getHints()))
                .build();
    }

    private static String strip(String value) {
        return value == null ? null : value.strip();
    }

    private static List<String> lines(List<String> values) {
        if (values == null) return List.of();
        return values.stream().filter(v -> v != null && !v.isBlank()).map(String::strip).toList();
    }

    private void apply(SpeakingScenario scenario, CustomScenarioRequest clean) {
        scenario.setTitleEn(clean.getTitle());
        scenario.setTitleVi(clean.getTitle());
        scenario.setContextDescription(clean.getSituation());
        scenario.setAiRoleName(clean.getAiRole());
        scenario.setAiSystemPrompt(clean.getAiBehavior() == null ? "" : clean.getAiBehavior());
        scenario.setGoalDescription(String.join(";", clean.getGoals()));
        scenario.setHintPhrasesJson(json.encode(clean.getHints()));
        scenario.setCefrLevel(clean.getCefrLevel());
    }

    private SpeakingScenario owned(Integer id, Long userId) {
        return scenarios.findByIdAndOwnerIdAndDeletedAtIsNull(id, userId)
                .orElseThrow(ErrorCode.SCENARIO_NOT_FOUND::toException);
    }

    private CefrLevel profileLevel(Long userId) {
        return profiles.findById(userId).map(LearnerProfile::getCefrLevel).orElse(DEFAULT_LEVEL);
    }

    private CustomScenarioResponse toResponse(SpeakingScenario s) {
        List<String> hints = new ArrayList<>();
        json.read(s.getHintPhrasesJson()).forEach(h -> hints.add(h.asText()));
        return CustomScenarioResponse.builder()
                .id(s.getId())
                .title(s.getTitleEn())
                .situation(s.getContextDescription())
                .aiRole(s.getAiRoleName())
                .aiBehavior(s.getAiSystemPrompt() == null || s.getAiSystemPrompt().isEmpty() ? null : s.getAiSystemPrompt())
                .goals(Arrays.stream(s.getGoalDescription().split("[;\\n]+")).map(String::strip)
                        .filter(g -> !g.isEmpty()).toList())
                .cefrLevel(s.getCefrLevel())
                .hints(hints)
                .createdAt(s.getCreatedAt())
                .updatedAt(s.getUpdatedAt())
                .build();
    }
}
