package com.example.english_app.service.league;

import com.example.english_app.config.LeagueProperties;
import com.example.english_app.entity.league.LeagueWeekSetting;
import com.example.english_app.repository.league.LeagueWeekSettingRepository;
import com.example.english_app.service.systemsetting.SettingChangeHook;
import com.example.english_app.service.systemsetting.SettingGroup;
import com.example.english_app.service.systemsetting.SystemSettingService;
import com.example.english_app.service.systemsetting.config.LeagueConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;

/**
 * The league rules of each week. A week's rules are fixed from the first time they are asked for (the daily job does it
 * when the week starts), so a change admins save applies from the next week and settling a week always uses the
 * rules it was played under.
 */
@Service
@RequiredArgsConstructor
public class LeagueWeekConfigService implements SettingChangeHook {

    private final LeagueWeekSettingRepository repository;
    private final SystemSettingService settings;
    private final LeagueProperties properties;
    private final Clock clock;

    /** Rules of the week; fixes them from the currently saved settings if the week has none yet. */
    @Transactional
    public LeagueConfig forWeek(LocalDate weekStart) {
        Optional<LeagueWeekSetting> existing = repository.findById(weekStart);
        if (existing.isPresent()) {
            return toConfig(existing.get());
        }
        LeagueConfig saved = settings.get(LeagueConfig.class);
        repository.insertIfAbsent(weekStart, saved.cohortSize(), saved.promoteCount(), saved.demoteCount(),
                saved.minXpToPromote());
        return repository.findById(weekStart).map(LeagueWeekConfigService::toConfig).orElse(saved);
    }

    /** Read-only counterpart of {@link #forWeek}: a week without fixed rules is shown under the currently saved ones. */
    @Transactional(readOnly = true)
    public LeagueConfig peek(LocalDate weekStart) {
        return find(weekStart).orElseGet(() -> settings.get(LeagueConfig.class));
    }

    @Transactional(readOnly = true)
    public Optional<LeagueConfig> find(LocalDate weekStart) {
        return repository.findById(weekStart).map(LeagueWeekConfigService::toConfig);
    }

    /**
     * Fixes the running week's rules before a change is saved. Without it a week nobody has asked about yet (the job
     * has not run, or the league was just enabled) would pick up the new values in the middle of the week.
     */
    @Override
    @Transactional
    public void beforeChange(SettingGroup group) {
        if (group == SettingGroup.LEAGUE && properties.isEnabled()) {
            forWeek(LeagueService.weekStartOf(LocalDate.now(clock)));
        }
    }

    private static LeagueConfig toConfig(LeagueWeekSetting row) {
        return new LeagueConfig(row.getCohortSize(), row.getPromoteCount(), row.getDemoteCount(), row.getMinXpToPromote());
    }
}
