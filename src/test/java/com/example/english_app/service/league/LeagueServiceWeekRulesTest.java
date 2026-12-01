package com.example.english_app.service.league;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.LeagueProperties;
import com.example.english_app.dto.response.league.LeagueOverviewResponse;
import com.example.english_app.entity.enums.LeagueTier;
import com.example.english_app.repository.leaderboard.LeaderboardJobRunStore;
import com.example.english_app.repository.league.LeagueStore;
import com.example.english_app.repository.league.LeagueStore.CohortRef;
import com.example.english_app.repository.league.LeagueStore.Placement;
import com.example.english_app.repository.league.LeagueStore.RankedMember;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.league.LeagueSettlement.Outcome;
import com.example.english_app.service.notification.NotificationOutboxService;
import com.example.english_app.service.systemsetting.config.LeagueConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A week is settled and placed under the rules fixed for that week, not under whatever admins have saved since. */
class LeagueServiceWeekRulesTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 9);
    private static final LocalDate PREVIOUS_MONDAY = MONDAY.minusWeeks(1);
    private static final LocalDate WEDNESDAY = LocalDate.of(2026, 11, 11);

    private static final LeagueConfig LAST_WEEK_RULES = new LeagueConfig(30, 10, 5, 10);
    private static final LeagueConfig THIS_WEEK_RULES = new LeagueConfig(10, 2, 1, 5);

    private final LeagueStore store = mock(LeagueStore.class);
    private final LeagueWeekConfigService weekConfigs = mock(LeagueWeekConfigService.class);
    private final LeagueProperties properties = new LeagueProperties();
    private final NotificationOutboxService outbox = mock(NotificationOutboxService.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-11T03:00:00Z"), AppTimeZone.ZONE);
    private final LeagueService service = new LeagueService(store, mock(LeaderboardJobRunStore.class),
            mock(UserRepository.class), outbox, new LeagueMessages(), properties, weekConfigs, clock);

    @BeforeEach
    void setUp() {
        properties.setEnabled(true);
        when(weekConfigs.forWeek(PREVIOUS_MONDAY)).thenReturn(LAST_WEEK_RULES);
        when(weekConfigs.forWeek(MONDAY)).thenReturn(THIS_WEEK_RULES);
        when(outbox.enqueue(anyLong(), any(), anyString(), anyString(), anyString(), any())).thenReturn(true);
        when(store.activeCohortsBefore(any())).thenReturn(List.of());
        when(store.memberIds(any())).thenReturn(Set.of());
        when(store.participantsOf(any())).thenReturn(List.of());
        when(store.unplacedWithXp(any(), any(), any())).thenReturn(List.of());
        when(store.resultRecipients(any())).thenReturn(List.of());
        when(store.tiersOf(any())).thenReturn(java.util.Map.of());
        when(store.cohortCount(any())).thenReturn(5);
    }

    private static RankedMember member(long id, long xp) {
        return new RankedMember(id, "Student " + id, "http://img/" + id, xp);
    }

    @Test
    void aFinishedWeekIsSettledUnderItsOwnRules() {
        CohortRef cohort = new CohortRef(7L, PREVIOUS_MONDAY, LeagueTier.SILVER);
        when(store.activeCohortsBefore(MONDAY)).thenReturn(List.of(cohort));
        when(store.rankedMembers(7L, PREVIOUS_MONDAY, PREVIOUS_MONDAY.plusDays(6)))
                .thenReturn(IntStream.rangeClosed(1, 30).mapToObj(i -> member(i, 1000 - i)).toList());
        when(store.finalizeCohort(eq(7L), anyList())).thenReturn(true);

        service.runDaily(MONDAY);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Outcome>> outcomes = ArgumentCaptor.forClass(List.class);
        verify(store).finalizeCohort(eq(7L), outcomes.capture());
        assertThat(outcomes.getValue().stream().filter(o -> o.result() == LeagueSettlement.Result.PROMOTED)).hasSize(10);
        assertThat(outcomes.getValue().stream().filter(o -> o.result() == LeagueSettlement.Result.DEMOTED)).hasSize(5);
    }

    @Test
    void theNewWeekIsSplitIntoCohortsOfThisWeeksSize() {
        when(store.participantsOf(PREVIOUS_MONDAY)).thenReturn(IntStream.rangeClosed(1, 20)
                .mapToObj(i -> new Placement(i, LeagueTier.SILVER)).toList());

        service.runDaily(MONDAY);

        verify(store, times(2)).createCohort(eq(MONDAY), eq(LeagueTier.SILVER), any());
    }

    @Test
    void lateJoinersAreFilledUpToThisWeeksCohortSize() {
        when(store.unplacedWithXp(MONDAY, MONDAY, WEDNESDAY)).thenReturn(List.of(5L));

        service.runDaily(WEDNESDAY);

        verify(store).placeLateJoiner(5L, MONDAY, LeagueTier.BRONZE, 10);
    }

    @Test
    void theWeeksRulesAreFixedBeforeAnythingElseRuns() {
        service.runDaily(MONDAY);

        InOrder order = inOrder(weekConfigs, store);
        order.verify(weekConfigs).forWeek(MONDAY);
        order.verify(store).activeCohortsBefore(MONDAY);
    }

    @Test
    void overviewShowsTheRulesThisWeekRunsUnder() {
        when(weekConfigs.find(MONDAY)).thenReturn(Optional.of(THIS_WEEK_RULES));
        when(store.overview(MONDAY)).thenReturn(List.of());

        LeagueOverviewResponse overview = service.overview();

        assertThat(overview.activeRules()).isEqualTo(THIS_WEEK_RULES);
    }

    @Test
    void overviewHasNoRulesBeforeTheWeekIsFixed() {
        when(weekConfigs.find(MONDAY)).thenReturn(Optional.empty());
        when(store.overview(MONDAY)).thenReturn(List.of());

        assertThat(service.overview().activeRules()).isNull();
    }

    @Test
    void overviewTellsAdminsWhetherTheLeagueIsOn() {
        when(weekConfigs.find(MONDAY)).thenReturn(Optional.empty());
        when(store.overview(MONDAY)).thenReturn(List.of());

        assertThat(service.overview().enabled()).isTrue();
        properties.setEnabled(false);
        assertThat(service.overview().enabled()).isFalse();
    }
}
