package com.example.english_app.service.league;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.LeagueProperties;
import com.example.english_app.entity.league.LeagueWeekSetting;
import com.example.english_app.repository.league.LeagueWeekSettingRepository;
import com.example.english_app.service.systemsetting.SettingGroup;
import com.example.english_app.service.systemsetting.SystemSettingService;
import com.example.english_app.service.systemsetting.config.LeagueConfig;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LeagueWeekConfigServiceTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 9);

    private final LeagueWeekSettingRepository repository = mock(LeagueWeekSettingRepository.class);
    private final SystemSettingService settings = mock(SystemSettingService.class);
    private final LeagueProperties properties = new LeagueProperties();
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-11T03:00:00Z"), AppTimeZone.ZONE);
    private final LeagueWeekConfigService service = new LeagueWeekConfigService(repository, settings, properties, clock);

    private static LeagueWeekSetting row(int cohort, int promote, int demote, int minXp) {
        LeagueWeekSetting row = new LeagueWeekSetting();
        ReflectionTestUtils.setField(row, "weekStart", MONDAY);
        ReflectionTestUtils.setField(row, "cohortSize", cohort);
        ReflectionTestUtils.setField(row, "promoteCount", promote);
        ReflectionTestUtils.setField(row, "demoteCount", demote);
        ReflectionTestUtils.setField(row, "minXpToPromote", minXp);
        return row;
    }

    @Test
    void aWeekThatAlreadyHasRulesKeepsThemWhateverIsSavedNow() {
        when(repository.findById(MONDAY)).thenReturn(Optional.of(row(30, 10, 5, 10)));
        when(settings.get(LeagueConfig.class)).thenReturn(new LeagueConfig(50, 20, 10, 100));

        assertThat(service.forWeek(MONDAY)).isEqualTo(new LeagueConfig(30, 10, 5, 10));
        verify(repository, never()).insertIfAbsent(any(), anyInt(), anyInt(), anyInt(), anyInt());
    }

    @Test
    void aNewWeekFixesItsRulesFromTheSavedSettings() {
        when(repository.findById(MONDAY)).thenReturn(Optional.empty(), Optional.of(row(50, 20, 10, 100)));
        when(settings.get(LeagueConfig.class)).thenReturn(new LeagueConfig(50, 20, 10, 100));

        assertThat(service.forWeek(MONDAY)).isEqualTo(new LeagueConfig(50, 20, 10, 100));
        verify(repository).insertIfAbsent(MONDAY, 50, 20, 10, 100);
    }

    @Test
    void whenAConcurrentCallFixedTheWeekFirstItsRulesWin() {
        when(repository.findById(MONDAY)).thenReturn(Optional.empty(), Optional.of(row(30, 10, 5, 10)));
        when(settings.get(LeagueConfig.class)).thenReturn(new LeagueConfig(50, 20, 10, 100));

        assertThat(service.forWeek(MONDAY)).isEqualTo(new LeagueConfig(30, 10, 5, 10));
    }

    @Test
    void findDoesNotCreateRules() {
        when(repository.findById(MONDAY)).thenReturn(Optional.empty());

        assertThat(service.find(MONDAY)).isEmpty();
        verify(repository, never()).insertIfAbsent(any(), anyInt(), anyInt(), anyInt(), anyInt());
    }

    @Test
    void savingLeagueRulesFirstFixesTheRunningWeek() {
        properties.setEnabled(true);
        when(repository.findById(MONDAY)).thenReturn(Optional.empty(), Optional.of(row(30, 10, 5, 10)));
        when(settings.get(LeagueConfig.class)).thenReturn(LeagueConfig.DEFAULT);

        service.beforeChange(SettingGroup.LEAGUE);

        verify(repository).insertIfAbsent(MONDAY, 30, 10, 5, 10);
    }

    @Test
    void changingAnotherGroupLeavesTheLeagueAlone() {
        properties.setEnabled(true);

        service.beforeChange(SettingGroup.MINIGAME_XP);

        verify(repository, never()).findById(any());
    }

    @Test
    void nothingIsFixedWhileTheLeagueIsOff() {
        properties.setEnabled(false);

        service.beforeChange(SettingGroup.LEAGUE);

        verify(repository, never()).findById(any());
    }
}
