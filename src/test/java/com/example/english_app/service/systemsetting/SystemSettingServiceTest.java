package com.example.english_app.service.systemsetting;

import com.example.english_app.config.LeagueProperties;
import com.example.english_app.config.SystemSettingProperties;
import com.example.english_app.dto.response.systemsetting.SystemSettingResponse;
import com.example.english_app.entity.enums.SettingAuditAction;
import com.example.english_app.entity.systemsetting.SystemSetting;
import com.example.english_app.entity.systemsetting.SystemSettingAudit;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.systemsetting.SystemSettingAuditRepository;
import com.example.english_app.repository.systemsetting.SystemSettingRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.systemsetting.config.DailyGoalConfig;
import com.example.english_app.service.systemsetting.config.LeagueConfig;
import com.example.english_app.service.systemsetting.config.MinigameXpConfig;
import com.example.english_app.service.systemsetting.config.ReviewXpConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SystemSettingServiceTest {

    private static final long ADMIN_ID = 9L;

    private final ObjectMapper mapper = new ObjectMapper();
    private final SystemSettingRepository settings = mock(SystemSettingRepository.class);
    private final SystemSettingAuditRepository audits = mock(SystemSettingAuditRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final SystemSettingProperties properties = new SystemSettingProperties();
    private final LeagueProperties leagueProperties = new LeagueProperties();
    private final SettingChangeHook hook = mock(SettingChangeHook.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<SettingChangeHook> hooks = mock(ObjectProvider.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-11T03:00:00Z"), ZoneOffset.UTC);
    private ValidatorFactory validatorFactory;
    private SystemSettingService service;

    @BeforeEach
    void setUp() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        when(hooks.orderedStream()).thenAnswer(call -> Stream.of(hook));
        service = newService();
        when(users.findAllById(any())).thenReturn(List.of(User.builder().id(ADMIN_ID).fullName("Admin A").build()));
    }

    @AfterEach
    void tearDown() {
        validatorFactory.close();
    }

    private SystemSettingService newService() {
        return new SystemSettingService(settings, audits, users, mapper, validatorFactory.getValidator(), properties,
                leagueProperties, hooks, clock);
    }

    private SystemSetting row(SettingGroup group, String json, int version) {
        SystemSetting row = new SystemSetting();
        row.setSettingGroup(group.name());
        row.setValue(json);
        row.setVersion(version);
        return row;
    }

    private JsonNode json(String text) throws Exception {
        return mapper.readTree(text);
    }

    @Test
    void usesTheDefaultWhenNothingWasSaved() {
        when(settings.findById("MINIGAME_XP")).thenReturn(Optional.empty());

        assertThat(service.get(MinigameXpConfig.class)).isEqualTo(MinigameXpConfig.DEFAULT);
    }

    @Test
    void usesTheSavedValueWhenPresent() {
        when(settings.findById("REVIEW_XP")).thenReturn(Optional.of(
                row(SettingGroup.REVIEW_XP, "{\"again\":0,\"hard\":1,\"fair\":2,\"good\":3,\"easy\":4}", 1)));

        assertThat(service.get(ReviewXpConfig.class)).isEqualTo(new ReviewXpConfig(0, 1, 2, 3, 4));
    }

    @Test
    void fallsBackToTheDefaultWhenTheStoredValueIsUnreadable() {
        when(settings.findById("REVIEW_XP")).thenReturn(Optional.of(row(SettingGroup.REVIEW_XP, "{\"renamed\":1}", 1)));

        assertThat(service.get(ReviewXpConfig.class)).isEqualTo(ReviewXpConfig.DEFAULT);
    }

    @Test
    void cachesReadsWithinTheTtl() {
        when(settings.findById("MINIGAME_XP")).thenReturn(Optional.empty());

        service.get(MinigameXpConfig.class);
        service.get(MinigameXpConfig.class);

        verify(settings, times(1)).findById("MINIGAME_XP");
    }

    @Test
    void readsEveryTimeWhenCachingIsDisabled() {
        properties.setCacheTtl(Duration.ZERO);
        when(settings.findById("MINIGAME_XP")).thenReturn(Optional.empty());

        service.get(MinigameXpConfig.class);
        service.get(MinigameXpConfig.class);

        verify(settings, times(2)).findById("MINIGAME_XP");
    }

    @Test
    void savingTheFirstCustomValueCreatesVersionOneAndAnAuditEntry() throws Exception {
        when(settings.findForUpdate("MINIGAME_XP")).thenReturn(Optional.empty());

        SystemSettingResponse response = service.update(SettingGroup.MINIGAME_XP,
                json("{\"matchingFlash\":12,\"listenChoose\":10,\"wordScramble\":15,\"fillContext\":20,\"speedBonusXp\":5,\"fastAnswerSeconds\":3}"),
                0, ADMIN_ID);

        ArgumentCaptor<SystemSetting> saved = ArgumentCaptor.forClass(SystemSetting.class);
        verify(settings).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getVersion()).isEqualTo(1);
        assertThat(saved.getValue().getUpdatedBy()).isEqualTo(ADMIN_ID);
        assertThat(response.isCustomized()).isTrue();
        assertThat(response.getVersion()).isEqualTo(1);
        assertThat(response.getUpdatedByName()).isEqualTo("Admin A");
        assertThat(response.getValue().get("matchingFlash").asInt()).isEqualTo(12);
        assertThat(response.getDefaultValue().get("matchingFlash").asInt()).isEqualTo(MinigameXpConfig.DEFAULT.matchingFlash());

        ArgumentCaptor<SystemSettingAudit> audit = ArgumentCaptor.forClass(SystemSettingAudit.class);
        verify(audits).save(audit.capture());
        assertThat(audit.getValue().getAction()).isEqualTo(SettingAuditAction.UPDATE);
        assertThat(audit.getValue().getSettingGroup()).isEqualTo("MINIGAME_XP");
        assertThat(mapper.readTree(audit.getValue().getOldValue()).get("matchingFlash").asInt())
                .isEqualTo(MinigameXpConfig.DEFAULT.matchingFlash());
        assertThat(mapper.readTree(audit.getValue().getNewValue()).get("matchingFlash").asInt()).isEqualTo(12);
    }

    @Test
    void updatingAnExistingValueBumpsTheVersion() throws Exception {
        when(settings.findForUpdate("DAILY_GOAL")).thenReturn(Optional.of(row(SettingGroup.DAILY_GOAL, "{\"options\":[10,20]}", 3)));

        SystemSettingResponse response = service.update(SettingGroup.DAILY_GOAL, json("{\"options\":[15,25,35]}"), 3, ADMIN_ID);

        assertThat(response.getVersion()).isEqualTo(4);
        verify(audits).save(any(SystemSettingAudit.class));
    }

    @Test
    void rejectsAStaleVersion() throws Exception {
        when(settings.findForUpdate("DAILY_GOAL")).thenReturn(Optional.of(row(SettingGroup.DAILY_GOAL, "{\"options\":[10,20]}", 3)));

        assertThatThrownBy(() -> service.update(SettingGroup.DAILY_GOAL, json("{\"options\":[15,25]}"), 2, ADMIN_ID))
                .isInstanceOfSatisfying(AppException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SETTING_VERSION_CONFLICT));
        verify(settings, never()).saveAndFlush(any());
        verify(audits, never()).save(any());
    }

    @Test
    void aFirstSaveThatLosesTheRaceIsReportedAsAConflict() throws Exception {
        when(settings.findForUpdate("DAILY_GOAL")).thenReturn(Optional.empty());
        when(settings.saveAndFlush(any())).thenThrow(new org.springframework.dao.DataIntegrityViolationException("duplicate key"));

        assertThatThrownBy(() -> service.update(SettingGroup.DAILY_GOAL, json("{\"options\":[15,25]}"), 0, ADMIN_ID))
                .isInstanceOfSatisfying(AppException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SETTING_VERSION_CONFLICT));
        verify(audits, never()).save(any());
    }

    @Test
    void savingTheValueAlreadyInEffectChangesNothing() throws Exception {
        when(settings.findForUpdate("DAILY_GOAL")).thenReturn(Optional.empty());

        SystemSettingResponse response = service.update(SettingGroup.DAILY_GOAL, json("{\"options\":[10,20,30,50]}"), 0, ADMIN_ID);

        assertThat(response.isCustomized()).isFalse();
        assertThat(response.getVersion()).isZero();
        verify(settings, never()).saveAndFlush(any());
        verify(audits, never()).save(any());
    }

    @Test
    void reportsEveryInvalidFieldAndSavesNothing() throws Exception {
        assertThatThrownBy(() -> service.update(SettingGroup.MINIGAME_XP,
                json("{\"matchingFlash\":-5,\"listenChoose\":10,\"wordScramble\":15,\"fillContext\":200,\"speedBonusXp\":5,\"fastAnswerSeconds\":3}"),
                0, ADMIN_ID))
                .isInstanceOfSatisfying(AppException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SETTING_INVALID);
                    @SuppressWarnings("unchecked")
                    List<SystemSettingService.FieldError> errors = (List<SystemSettingService.FieldError>) e.getData();
                    assertThat(errors).extracting(SystemSettingService.FieldError::field)
                            .containsExactlyInAnyOrder("matchingFlash", "fillContext");
                });
        verify(settings, never()).findForUpdate(any());
        verify(settings, never()).saveAndFlush(any());
    }

    @Test
    void reportsAnInvalidCrossFieldRule() throws Exception {
        assertThatThrownBy(() -> service.update(SettingGroup.REVIEW_XP,
                json("{\"again\":0,\"hard\":5,\"fair\":4,\"good\":5,\"easy\":8}"), 0, ADMIN_ID))
                .isInstanceOfSatisfying(AppException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SETTING_INVALID));
    }

    @Test
    void rejectsUnknownFieldsInsteadOfIgnoringThem() throws Exception {
        assertThatThrownBy(() -> service.update(SettingGroup.DAILY_GOAL, json("{\"options\":[10,20],\"optionz\":[1]}"), 0, ADMIN_ID))
                .isInstanceOfSatisfying(AppException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SETTING_INVALID));
    }

    @Test
    void rejectsFractionalNumbersForWholeNumberFields() throws Exception {
        assertThatThrownBy(() -> service.update(SettingGroup.DAILY_GOAL, json("{\"options\":[10.5,20]}"), 0, ADMIN_ID))
                .isInstanceOfSatisfying(AppException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SETTING_INVALID));
    }

    @Test
    void rejectsAnObjectOfTheWrongShape() throws Exception {
        assertThatThrownBy(() -> service.update(SettingGroup.DAILY_GOAL, json("[1,2]"), 0, ADMIN_ID))
                .isInstanceOfSatisfying(AppException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SETTING_INVALID));
    }

    @Test
    void resetDeletesTheRowAndAuditsTheChangeBackToTheDefault() throws Exception {
        SystemSetting existing = row(SettingGroup.DAILY_GOAL, "{\"options\":[15,25]}", 2);
        when(settings.findForUpdate("DAILY_GOAL")).thenReturn(Optional.of(existing));

        SystemSettingResponse response = service.reset(SettingGroup.DAILY_GOAL, ADMIN_ID);

        verify(settings).delete(existing);
        assertThat(response.isCustomized()).isFalse();
        assertThat(response.getVersion()).isZero();
        assertThat(mapper.convertValue(response.getValue(), DailyGoalConfig.class)).isEqualTo(DailyGoalConfig.DEFAULT);

        ArgumentCaptor<SystemSettingAudit> audit = ArgumentCaptor.forClass(SystemSettingAudit.class);
        verify(audits).save(audit.capture());
        assertThat(audit.getValue().getAction()).isEqualTo(SettingAuditAction.RESET);
        assertThat(mapper.readTree(audit.getValue().getOldValue()).get("options")).hasSize(2);
        assertThat(mapper.readTree(audit.getValue().getNewValue()).get("options")).hasSize(4);
    }

    @Test
    void resettingAGroupThatWasNeverCustomizedDoesNothing() {
        when(settings.findForUpdate("DAILY_GOAL")).thenReturn(Optional.empty());

        SystemSettingResponse response = service.reset(SettingGroup.DAILY_GOAL, ADMIN_ID);

        assertThat(response.isCustomized()).isFalse();
        verify(settings, never()).delete(any());
        verify(audits, never()).save(any());
    }

    @Test
    void listCoversEveryGroupAndMarksTheCustomizedOnes() {
        when(settings.findAll()).thenReturn(List.of(row(SettingGroup.DAILY_GOAL, "{\"options\":[15,25]}", 1)));

        List<SystemSettingResponse> all = service.list();

        assertThat(all).extracting(SystemSettingResponse::getGroup)
                .containsExactly(java.util.Arrays.stream(SettingGroup.values()).map(Enum::name).toArray(String[]::new));
        assertThat(all).filteredOn(SystemSettingResponse::isCustomized).extracting(SystemSettingResponse::getGroup)
                .containsExactly("DAILY_GOAL");
    }

    @Test
    void theLeagueDefaultFollowsTheDeploymentsLeagueProperties() {
        leagueProperties.setCohortSize(20);
        leagueProperties.setPromoteCount(4);
        leagueProperties.setDemoteCount(2);
        leagueProperties.setMinXpToPromote(50);
        when(settings.findById("LEAGUE")).thenReturn(Optional.empty());
        when(settings.findAll()).thenReturn(List.of());

        assertThat(service.get(LeagueConfig.class)).isEqualTo(new LeagueConfig(20, 4, 2, 50));
        SystemSettingResponse league = service.list().stream().filter(r -> r.getGroup().equals("LEAGUE")).findFirst().orElseThrow();
        assertThat(league.getDefaultValue().get("cohortSize").asInt()).isEqualTo(20);
        assertThat(league.isCustomized()).isFalse();
    }

    @Test
    void hooksRunBeforeTheChangeIsWritten() throws Exception {
        when(settings.findForUpdate("LEAGUE")).thenReturn(Optional.empty());

        service.update(SettingGroup.LEAGUE,
                json("{\"cohortSize\":20,\"promoteCount\":4,\"demoteCount\":2,\"minXpToPromote\":50}"), 0, ADMIN_ID);

        InOrder order = inOrder(hook, settings);
        order.verify(hook).beforeChange(SettingGroup.LEAGUE);
        order.verify(settings).saveAndFlush(any());
    }

    @Test
    void hooksRunBeforeAResetToo() {
        when(settings.findForUpdate("LEAGUE")).thenReturn(Optional.of(row(SettingGroup.LEAGUE,
                "{\"cohortSize\":20,\"promoteCount\":4,\"demoteCount\":2,\"minXpToPromote\":50}", 1)));

        service.reset(SettingGroup.LEAGUE, ADMIN_ID);

        InOrder order = inOrder(hook, settings);
        order.verify(hook).beforeChange(SettingGroup.LEAGUE);
        order.verify(settings).delete(any());
    }

    @Test
    void hooksDoNotRunForAnInvalidValue() throws Exception {
        assertThatThrownBy(() -> service.update(SettingGroup.LEAGUE,
                json("{\"cohortSize\":10,\"promoteCount\":8,\"demoteCount\":3,\"minXpToPromote\":50}"), 0, ADMIN_ID))
                .isInstanceOfSatisfying(AppException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SETTING_INVALID));

        verify(hook, never()).beforeChange(any());
    }

    @Test
    void anUnknownGroupNameIsNotFound() {
        assertThatThrownBy(() -> service.requireGroup("NOPE"))
                .isInstanceOfSatisfying(AppException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SETTING_GROUP_NOT_FOUND));
        assertThat(service.requireGroup("DAILY_GOAL")).isEqualTo(SettingGroup.DAILY_GOAL);
    }
}
