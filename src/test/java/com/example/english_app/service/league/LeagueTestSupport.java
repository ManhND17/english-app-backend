package com.example.english_app.service.league;

import com.example.english_app.config.LeagueProperties;
import com.example.english_app.service.systemsetting.config.LeagueConfig;
import org.mockito.Mockito;

import java.time.LocalDate;
import java.util.Optional;

/** League rules taken from {@link LeagueProperties} for every week, so tests set them the way they always did. */
public final class LeagueTestSupport {

    private LeagueTestSupport() {
    }

    public static LeagueWeekConfigService weekConfigsFrom(LeagueProperties properties) {
        LeagueWeekConfigService weekConfigs = Mockito.mock(LeagueWeekConfigService.class);
        Mockito.when(weekConfigs.forWeek(Mockito.any(LocalDate.class)))
                .thenAnswer(call -> LeagueConfig.from(properties));
        Mockito.when(weekConfigs.find(Mockito.any(LocalDate.class)))
                .thenAnswer(call -> Optional.of(LeagueConfig.from(properties)));
        return weekConfigs;
    }
}
