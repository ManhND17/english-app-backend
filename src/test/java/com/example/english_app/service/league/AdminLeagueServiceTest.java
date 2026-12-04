package com.example.english_app.service.league;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.LeagueProperties;
import com.example.english_app.dto.response.league.LeagueCohortDetail;
import com.example.english_app.dto.response.league.LeagueCohortMember;
import com.example.english_app.dto.response.league.LeagueCohortPage;
import com.example.english_app.dto.response.league.LeagueIneligibleReason;
import com.example.english_app.dto.response.league.LeagueOverviewResponse;
import com.example.english_app.dto.response.league.LeagueStudentDetail;
import com.example.english_app.dto.response.league.LeagueWeekResponse;
import com.example.english_app.dto.response.league.LeagueZone;
import com.example.english_app.entity.enums.LeagueTier;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.leaderboard.LeaderboardJobRunStore;
import com.example.english_app.repository.league.LeagueAdminStore;
import com.example.english_app.repository.league.LeagueAdminStore.CohortAggregate;
import com.example.english_app.repository.league.LeagueAdminStore.CohortInfo;
import com.example.english_app.repository.league.LeagueAdminStore.CohortPageRows;
import com.example.english_app.repository.league.LeagueAdminStore.CohortRow;
import com.example.english_app.repository.league.LeagueAdminStore.HistoryRow;
import com.example.english_app.repository.league.LeagueAdminStore.MemberRow;
import com.example.english_app.repository.league.LeagueAdminStore.StudentHit;
import com.example.english_app.repository.league.LeagueAdminStore.StudentRow;
import com.example.english_app.repository.league.LeagueAdminStore.TierRow;
import com.example.english_app.repository.league.LeagueAdminStore.WeekRow;
import com.example.english_app.repository.league.LeagueStore;
import com.example.english_app.repository.league.LeagueStore.CohortRef;
import com.example.english_app.service.systemsetting.config.LeagueConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskExecutor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminLeagueServiceTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 9);
    private static final LocalDate PREVIOUS_MONDAY = MONDAY.minusWeeks(1);
    private static final LeagueConfig RULES = new LeagueConfig(30, 10, 5, 10);

    private final LeagueService leagueService = mock(LeagueService.class);
    private final LeagueStore leagueStore = mock(LeagueStore.class);
    private final LeagueAdminStore adminStore = mock(LeagueAdminStore.class);
    private final LeagueWeekConfigService weekConfigs = mock(LeagueWeekConfigService.class);
    private final LeaderboardJobRunStore jobRunStore = mock(LeaderboardJobRunStore.class);
    private final LeagueProperties properties = new LeagueProperties();
    private final TaskExecutor directExecutor = Runnable::run;
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-11T03:00:00Z"), AppTimeZone.ZONE);
    private final AdminLeagueService service = new AdminLeagueService(leagueService, leagueStore, adminStore,
            weekConfigs, jobRunStore, properties, directExecutor, clock);

    @BeforeEach
    void setUp() {
        properties.setEnabled(true);
        when(weekConfigs.peek(any())).thenReturn(RULES);
    }

    private static MemberRow member(long id, long xp) {
        return new MemberRow(id, "Student " + id, id + "@x.com", null, xp, LocalDateTime.of(2026, 11, 10, 9, 0), null,
                null, null, true, true, false);
    }

    private static MemberRow settled(long id, int rank, long xp, String outcome) {
        return new MemberRow(id, "Student " + id, id + "@x.com", null, 0, null, rank, xp, outcome, true, true, false);
    }

    private static CohortInfo cohort(boolean settled) {
        return new CohortInfo(7L, settled ? PREVIOUS_MONDAY : MONDAY, LeagueTier.SILVER, settled, 3);
    }

    @Test
    void weeksAlwaysIncludeTheCurrentOne() {
        when(adminStore.weeks(20)).thenReturn(List.of(new WeekRow(PREVIOUS_MONDAY, 120, true)));

        List<LeagueWeekResponse> weeks = service.weeks(20);

        assertThat(weeks).extracting(LeagueWeekResponse::weekStart).containsExactly(MONDAY, PREVIOUS_MONDAY);
        assertThat(weeks.getFirst().current()).isTrue();
        assertThat(weeks.getFirst().members()).isZero();
        assertThat(weeks.get(1).settled()).isTrue();
    }

    @Test
    void weeksDoNotDuplicateTheCurrentWeekWhenItHasCohorts() {
        when(adminStore.weeks(20)).thenReturn(List.of(new WeekRow(MONDAY, 40, false), new WeekRow(PREVIOUS_MONDAY, 120, true)));

        assertThat(service.weeks(20)).hasSize(2);
    }

    @Test
    void weekMustBeAMondayThatHasStarted() {
        assertThatThrownBy(() -> service.overview(LocalDate.of(2026, 11, 10)))
                .isInstanceOfSatisfying(AppException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.LEAGUE_WEEK_INVALID));
        assertThatThrownBy(() -> service.overview(MONDAY.plusWeeks(1)))
                .isInstanceOfSatisfying(AppException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.LEAGUE_WEEK_INVALID));
        assertThatThrownBy(() -> service.cohorts(LocalDate.of(2026, 11, 8), LeagueTier.GOLD, 0, 20))
                .isInstanceOf(AppException.class);
    }

    @Test
    void overviewDefaultsToTheCurrentWeekAndReportsOutcomesOfASettledOne() {
        when(adminStore.tiers(PREVIOUS_MONDAY)).thenReturn(List.of(new TierRow(LeagueTier.BRONZE, 2, 50, 10, 0, 40)));
        when(adminStore.isSettled(PREVIOUS_MONDAY)).thenReturn(true);
        when(weekConfigs.find(PREVIOUS_MONDAY)).thenReturn(Optional.of(RULES));

        LeagueOverviewResponse overview = service.overview(PREVIOUS_MONDAY);

        assertThat(overview.settled()).isTrue();
        assertThat(overview.totalMembers()).isEqualTo(50);
        assertThat(overview.tiers().getFirst().promoted()).isEqualTo(10);
        assertThat(overview.activeRules()).isEqualTo(RULES);
        service.overview(null);
        verify(adminStore).tiers(MONDAY);
    }

    @Test
    void overviewTellsWhetherTheLeagueIsOnAndHasNoRulesUntilTheyAreFixed() {
        when(weekConfigs.find(MONDAY)).thenReturn(Optional.empty());

        assertThat(service.overview(null).enabled()).isTrue();
        assertThat(service.overview(null).activeRules()).isNull();
        properties.setEnabled(false);
        assertThat(service.overview(null).enabled()).isFalse();
    }

    @Test
    void cohortListClampsPageSizeAndFillsTotalsPerCohort() {
        when(adminStore.cohorts(MONDAY, LeagueTier.GOLD, 100, 0)).thenReturn(
                new CohortPageRows(3, List.of(new CohortRow(1L, 1, false), new CohortRow(2L, 2, true))));
        when(adminStore.aggregates(eq(MONDAY), any())).thenReturn(Map.of(1L, new CohortAggregate(30, 900, 120, 0, 0)));

        LeagueCohortPage page = service.cohorts(null, LeagueTier.GOLD, -2, 5000);

        assertThat(page.total()).isEqualTo(3);
        assertThat(page.size()).isEqualTo(100);
        assertThat(page.page()).isZero();
        assertThat(page.cohorts().getFirst().totalXp()).isEqualTo(900);
        assertThat(page.cohorts().get(1).members()).isZero();
        assertThat(page.cohorts().get(1).settled()).isTrue();
    }

    @Test
    void aWeekInProgressProjectsZonesWithThatWeeksRules() {
        List<MemberRow> rows = IntStream.rangeClosed(1, 12).mapToObj(i -> member(i, 1000 - i * 10L)).toList();
        when(adminStore.cohort(7L)).thenReturn(Optional.of(cohort(false)));
        when(adminStore.members(7L, MONDAY, MONDAY.plusDays(6))).thenReturn(rows);

        LeagueCohortDetail detail = service.cohort(7L);

        assertThat(detail.settled()).isFalse();
        assertThat(detail.rankedCount()).isEqualTo(12);
        assertThat(detail.promoteSlots()).isEqualTo(4);
        assertThat(detail.demoteSlots()).isEqualTo(2);
        assertThat(detail.members().subList(0, 4)).allMatch(m -> m.zone() == LeagueZone.PROMOTION);
        assertThat(detail.members().subList(4, 10)).allMatch(m -> m.zone() == LeagueZone.SAFE);
        assertThat(detail.members().subList(10, 12)).allMatch(m -> m.zone() == LeagueZone.DEMOTION);
        assertThat(detail.members()).extracting(LeagueCohortMember::outcome).containsOnlyNulls();
    }

    @Test
    void rankingBreaksTiesByWhoScoredFirst() {
        MemberRow late = new MemberRow(1L, "Late", "1@x.com", null, 50, LocalDateTime.of(2026, 11, 11, 9, 0), null, null,
                null, true, true, false);
        MemberRow early = new MemberRow(2L, "Early", "2@x.com", null, 50, LocalDateTime.of(2026, 11, 10, 9, 0), null, null,
                null, true, true, false);
        when(adminStore.cohort(7L)).thenReturn(Optional.of(cohort(false)));
        when(adminStore.members(any(Long.class), any(), any())).thenReturn(List.of(late, early));

        assertThat(service.cohort(7L).members()).extracting(LeagueCohortMember::userId).containsExactly(2L, 1L);
    }

    @Test
    void aSettledCohortReportsWhatHappenedNotAProjection() {
        List<MemberRow> rows = List.of(settled(1, 1, 500, "PROMOTED"), settled(2, 2, 300, "STAY"), settled(3, 3, 0, "DEMOTED"));
        when(adminStore.cohort(7L)).thenReturn(Optional.of(cohort(true)));
        when(adminStore.members(7L, PREVIOUS_MONDAY, PREVIOUS_MONDAY.plusDays(6))).thenReturn(rows);

        LeagueCohortDetail detail = service.cohort(7L);

        assertThat(detail.settled()).isTrue();
        assertThat(detail.members()).extracting(LeagueCohortMember::zone)
                .containsExactly(LeagueZone.PROMOTION, LeagueZone.SAFE, LeagueZone.DEMOTION);
        assertThat(detail.members()).extracting(LeagueCohortMember::outcome).containsExactly("PROMOTED", "STAY", "DEMOTED");
        assertThat(detail.members().getFirst().xp()).isEqualTo(500);
        assertThat(detail.members()).extracting(LeagueCohortMember::rank).containsExactly(1, 2, 3);
    }

    @Test
    void membersWhoCannotBeRankedAreListedLastWithTheirReason() {
        MemberRow excluded = new MemberRow(9L, "Cheater", "9@x.com", null, 9000, null, null, null, null, true, true, true);
        MemberRow hidden = new MemberRow(8L, "Shy", "8@x.com", null, 10, null, null, null, null, true, false, false);
        MemberRow locked = new MemberRow(7L, "Locked", "7@x.com", null, 5, null, null, null, null, false, true, true);
        when(adminStore.cohort(7L)).thenReturn(Optional.of(cohort(false)));
        when(adminStore.members(any(Long.class), any(), any())).thenReturn(List.of(excluded, hidden, locked, member(1, 40)));

        LeagueCohortDetail detail = service.cohort(7L);

        assertThat(detail.rankedCount()).isEqualTo(1);
        assertThat(detail.members().getFirst().userId()).isEqualTo(1L);
        List<LeagueCohortMember> unranked = detail.members().subList(1, 4);
        assertThat(unranked).extracting(LeagueCohortMember::rank).containsOnlyNulls();
        assertThat(unranked).extracting(LeagueCohortMember::zone).containsOnlyNulls();
        assertThat(unranked).extracting(LeagueCohortMember::userId).containsExactly(9L, 8L, 7L);
        assertThat(unranked).extracting(LeagueCohortMember::ineligibleReason).containsExactly(
                LeagueIneligibleReason.EXCLUDED, LeagueIneligibleReason.HIDDEN, LeagueIneligibleReason.INACTIVE);
    }

    @Test
    void unknownCohortIsNotFound() {
        when(adminStore.cohort(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.cohort(99L))
                .isInstanceOfSatisfying(AppException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.LEAGUE_COHORT_NOT_FOUND));
    }

    @Test
    void blankSearchReturnsNothingWithoutHittingTheDatabase() {
        assertThat(service.searchStudents("   ")).isEmpty();
        assertThat(service.searchStudents(null)).isEmpty();

        verify(adminStore, never()).searchStudents(any(), any(), anyInt());
    }

    @Test
    void searchIsTrimmedBoundedAndLimited() {
        StudentRow student = new StudentRow(5L, "An", "an@x.com", null, true, true, false);
        when(adminStore.searchStudents(any(), eq(MONDAY), eq(20))).thenReturn(
                List.of(new StudentHit(student, LeagueTier.GOLD, 7L, 3)));

        var hits = service.searchStudents("  " + "a".repeat(300) + "  ");

        assertThat(hits).singleElement().satisfies(hit -> {
            assertThat(hit.tier()).isEqualTo(LeagueTier.GOLD);
            assertThat(hit.cohortNumber()).isEqualTo(3);
        });
        verify(adminStore).searchStudents("a".repeat(100), MONDAY, 20);
    }

    @Test
    void studentDetailShowsTheCurrentStandingAndSettledHistory() {
        when(adminStore.student(2L)).thenReturn(Optional.of(new StudentRow(2L, "Student 2", "2@x.com", null, true, true, false)));
        when(leagueStore.tierOf(2L)).thenReturn(LeagueTier.SILVER);
        when(leagueStore.cohortOf(2L, MONDAY)).thenReturn(Optional.of(new CohortRef(7L, MONDAY, LeagueTier.SILVER)));
        when(adminStore.cohort(7L)).thenReturn(Optional.of(cohort(false)));
        when(adminStore.members(7L, MONDAY, MONDAY.plusDays(6))).thenReturn(List.of(member(1, 90), member(2, 60), member(3, 10)));
        when(adminStore.history(2L, 52)).thenReturn(List.of(new HistoryRow(PREVIOUS_MONDAY, LeagueTier.BRONZE, 4L, 12, 3, 540, "PROMOTED")));

        LeagueStudentDetail detail = service.student(2L);

        assertThat(detail.tier()).isEqualTo(LeagueTier.SILVER);
        assertThat(detail.ineligibleReason()).isNull();
        assertThat(detail.currentWeek().rank()).isEqualTo(2);
        assertThat(detail.currentWeek().xp()).isEqualTo(60);
        assertThat(detail.currentWeek().cohortNumber()).isEqualTo(3);
        assertThat(detail.currentWeek().size()).isEqualTo(3);
        assertThat(detail.history()).singleElement().satisfies(h -> {
            assertThat(h.outcome()).isEqualTo("PROMOTED");
            assertThat(h.cohortNumber()).isEqualTo(12);
        });
    }

    @Test
    void studentWithoutXpThisWeekHasNoCurrentWeekAndExcludedStudentsAreFlagged() {
        when(adminStore.student(2L)).thenReturn(Optional.of(new StudentRow(2L, "Student 2", "2@x.com", null, true, true, true)));
        when(leagueStore.tierOf(2L)).thenReturn(LeagueTier.BRONZE);
        when(leagueStore.cohortOf(anyLong(), any())).thenReturn(Optional.empty());
        when(adminStore.history(anyLong(), anyInt())).thenReturn(List.of());

        LeagueStudentDetail detail = service.student(2L);

        assertThat(detail.currentWeek()).isNull();
        assertThat(detail.history()).isEmpty();
        assertThat(detail.ineligibleReason()).isEqualTo(LeagueIneligibleReason.EXCLUDED);
    }

    @Test
    void unknownOrNonStudentUserIsNotFound() {
        when(adminStore.student(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.student(5L))
                .isInstanceOfSatisfying(AppException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.USER_NOT_FOUND));
    }

    @Test
    void rerunRunsTodayInTheBackgroundAndIsRefusedWhileOneIsRunningOrTheLeagueIsOff() {
        service.rerun(1L);
        verify(leagueService).runTracked(MONDAY.plusDays(2));

        when(jobRunStore.isRunning(eq(LeagueService.JOB_TYPE), any(), any())).thenReturn(true);
        assertThatThrownBy(() -> service.rerun(1L))
                .isInstanceOfSatisfying(AppException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.LEADERBOARD_JOB_RUNNING));

        properties.setEnabled(false);
        assertThatThrownBy(() -> service.rerun(1L))
                .isInstanceOfSatisfying(AppException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.LEAGUE_DISABLED));
    }
}
