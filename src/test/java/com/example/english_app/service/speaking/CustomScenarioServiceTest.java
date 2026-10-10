package com.example.english_app.service.speaking;

import com.example.english_app.dto.request.CustomScenarioRequest;
import com.example.english_app.dto.request.ScenarioSuggestRequest;
import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.speaking.SpeakingScenario;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.LearnerProfileRepository;
import com.example.english_app.repository.speaking.SpeakingScenarioRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.integration.AiRateLimiterService;
import com.example.english_app.service.subscription.AiPlanLimits;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CustomScenarioServiceTest {
    final SpeakingScenarioRepository scenarios = mock(SpeakingScenarioRepository.class);
    final UserRepository users = mock(UserRepository.class);
    final LearnerProfileRepository profiles = mock(LearnerProfileRepository.class);
    final SpeakingAccess access = mock(SpeakingAccess.class);
    final AiPlanLimits planLimits = mock(AiPlanLimits.class);
    final SpeakingAiClient ai = mock(SpeakingAiClient.class);
    final ObjectMapper mapper = new ObjectMapper();
    final SpeakingJson json = new SpeakingJson(mapper);
    final CustomScenarioService service = new CustomScenarioService(scenarios, users, profiles, access, planLimits,
            mock(AiRateLimiterService.class), ai, json, mapper,
            Validation.buildDefaultValidatorFactory().getValidator());
    final User user = User.builder().id(7L).email("learner@test.invalid").build();

    @BeforeEach void setup() {
        when(access.userId()).thenReturn(7L);
        when(access.user()).thenReturn(user);
        when(users.findByIdForUpdate(7L)).thenReturn(Optional.of(user));
        when(planLimits.of(user)).thenReturn(new AiPlanLimits.Limits(PlanName.BASIC, 5, 3, 10));
        when(scenarios.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    CustomScenarioRequest request() {
        return CustomScenarioRequest.builder()
                .title("  Ordering dinner ")
                .situation("A busy Italian restaurant on Friday evening.")
                .aiRole("Marco, a waiter")
                .goals(List.of("Order a main dish", "Ask about one ingredient; politely", " "))
                .hints(List.of())
                .build();
    }

    @Test void createdScenarioIsPrivateAndFillsTheDialoguePromptFields() {
        when(profiles.findById(7L)).thenReturn(Optional.of(LearnerProfile.builder().cefrLevel(CefrLevel.B1).build()));

        var response = service.create(request());

        var saved = ArgumentCaptor.forClass(SpeakingScenario.class);
        verify(scenarios).save(saved.capture());
        SpeakingScenario s = saved.getValue();
        assertThat(s.getOwnerId()).isEqualTo(7L);
        assertThat(s.getTitleEn()).isEqualTo("Ordering dinner").isEqualTo(s.getTitleVi());
        assertThat(s.getContextDescription()).isEqualTo("A busy Italian restaurant on Friday evening.");
        assertThat(s.getAiRoleName()).isEqualTo("Marco, a waiter");
        assertThat(s.getAiSystemPrompt()).isEmpty();
        // A ";" inside a goal would split it into two goals when the dialogue prompt is built.
        assertThat(s.getGoalDescription()).isEqualTo("Order a main dish;Ask about one ingredient, politely");
        assertThat(s.getCefrLevel()).isEqualTo(CefrLevel.B1);
        assertThat(s.getHintPhrasesJson()).isEqualTo("[]");
        assertThat(response.getGoals()).containsExactly("Order a main dish", "Ask about one ingredient, politely");
        assertThat(response.getAiBehavior()).isNull();
    }

    @Test void planLimitStopsCreation() {
        when(scenarios.countByOwnerIdAndDeletedAtIsNull(7L)).thenReturn(3L);

        assertThatThrownBy(() -> service.create(request()))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.CUSTOM_SCENARIO_LIMIT_REACHED);
        verify(scenarios, never()).save(any());
    }

    @Test void duplicateTitleOfTheSameLearnerIsRejected() {
        when(scenarios.existsByOwnerIdAndTitleEnIgnoreCaseAndDeletedAtIsNull(7L, "Ordering dinner")).thenReturn(true);

        assertThatThrownBy(() -> service.create(request()))
                .extracting("errorCode").isEqualTo(ErrorCode.SCENARIO_ALREADY_EXISTS);
    }

    @Test void blankGoalsAfterTrimmingAreInvalid() {
        var request = request();
        request.setGoals(List.of(" ", ""));

        assertThatThrownBy(() -> service.create(request))
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_REQUEST);
    }

    @Test void anotherLearnersScenarioIsNotFound() {
        when(scenarios.findByIdAndOwnerIdAndDeletedAtIsNull(5, 7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(5)).extracting("errorCode").isEqualTo(ErrorCode.SCENARIO_NOT_FOUND);
        assertThatThrownBy(() -> service.delete(5)).extracting("errorCode").isEqualTo(ErrorCode.SCENARIO_NOT_FOUND);
    }

    @Test void deleteIsSoft() {
        SpeakingScenario s = SpeakingScenario.builder().id(5).ownerId(7L).isActive(true).build();
        when(scenarios.findByIdAndOwnerIdAndDeletedAtIsNull(5, 7L)).thenReturn(Optional.of(s));

        service.delete(5);

        assertThat(s.getDeletedAt()).isNotNull();
        assertThat(s.getIsActive()).isFalse();
        verify(scenarios, never()).delete(any());
    }

    static final String VALID_SUGGESTION = """
            {"rejected":false,"rejectReason":null,
             "suggestion":{"title":"Ordering dinner","situation":"A busy Italian restaurant on Friday evening.",
               "aiRole":"Marco, a waiter","aiBehavior":"Friendly and patient.",
               "goals":["Order a main dish","Ask for the bill"],"cefrLevel":"C2",
               "hints":["Could I have the pasta?","Can I have the bill, please?"]},
             "changes":[{"field":"goals","note":"Tách mục tiêu cho rõ."},{"field":"prompt","note":"x"}]}""";

    ScenarioSuggestRequest suggestRequest() {
        var request = new ScenarioSuggestRequest();
        request.setDescription("Tôi muốn luyện gọi món");
        request.setCefrLevel(CefrLevel.A2);
        return request;
    }

    @Test void suggestionHasTheCreateShapeAndKeepsTheLearnersLevel() throws Exception {
        when(ai.suggestScenario(any())).thenReturn(mapper.readTree(VALID_SUGGESTION));

        var response = service.suggest(suggestRequest());

        assertThat(response.isRejected()).isFalse();
        assertThat(response.getSuggestion().getGoals()).containsExactly("Order a main dish", "Ask for the bill");
        assertThat(response.getSuggestion().getCefrLevel()).isEqualTo(CefrLevel.A2);
        assertThat(response.getChanges()).extracting("field").containsExactly("goals");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> input = ArgumentCaptor.forClass(Map.class);
        verify(ai).suggestScenario(input.capture());
        assertThat(input.getValue()).containsEntry("description", "Tôi muốn luyện gọi món")
                .containsEntry("cefrLevel", "A2").containsKey("draft");
        verifyNoInteractions(scenarios);
    }

    @Test void rejectedContentIsReturnedWithoutSuggestion() throws Exception {
        when(ai.suggestScenario(any())).thenReturn(mapper.readTree(
                "{\"rejected\":true,\"rejectReason\":\"Nội dung không phù hợp.\",\"suggestion\":null,\"changes\":[]}"));

        var response = service.suggest(suggestRequest());

        assertThat(response.isRejected()).isTrue();
        assertThat(response.getRejectReason()).isEqualTo("Nội dung không phù hợp.");
        assertThat(response.getSuggestion()).isNull();
    }

    @Test void invalidAnswerIsRetriedOnce() throws Exception {
        when(ai.suggestScenario(any())).thenReturn(
                mapper.readTree("{\"rejected\":false,\"suggestion\":{\"title\":\"x\",\"goals\":[]}}"),
                mapper.readTree(VALID_SUGGESTION));

        assertThat(service.suggest(suggestRequest()).getSuggestion().getTitle()).isEqualTo("Ordering dinner");
        verify(ai, times(2)).suggestScenario(any());
    }

    @Test void twoInvalidAnswersAreAnError() throws Exception {
        when(ai.suggestScenario(any())).thenReturn(mapper.readTree("{\"rejected\":false,\"suggestion\":null}"));

        assertThatThrownBy(() -> service.suggest(suggestRequest()))
                .extracting("errorCode").isEqualTo(ErrorCode.SCENARIO_SUGGESTION_INVALID);
        verify(ai, times(2)).suggestScenario(any());
    }
}
