package com.example.english_app.service.league;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.LeagueProperties;
import com.example.english_app.dto.response.leaderboard.LeaderboardJobRunResponse;
import com.example.english_app.dto.response.league.LeagueCohortDetail;
import com.example.english_app.dto.response.league.LeagueCohortMember;
import com.example.english_app.dto.response.league.LeagueCohortPage;
import com.example.english_app.dto.response.league.LeagueCohortSummary;
import com.example.english_app.dto.response.league.LeagueIneligibleReason;
import com.example.english_app.dto.response.league.LeagueOverviewResponse;
import com.example.english_app.dto.response.league.LeagueStudentDetail;
import com.example.english_app.dto.response.league.LeagueStudentHistoryEntry;
import com.example.english_app.dto.response.league.LeagueStudentHit;
import com.example.english_app.dto.response.league.LeagueStudentWeek;
import com.example.english_app.dto.response.league.LeagueWeekResponse;
import com.example.english_app.dto.response.league.LeagueZone;
import com.example.english_app.entity.enums.LeagueTier;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.leaderboard.LeaderboardJobRunStore;
import com.example.english_app.repository.league.LeagueAdminStore;
import com.example.english_app.repository.league.LeagueAdminStore.CohortAggregate;
import com.example.english_app.repository.league.LeagueAdminStore.CohortInfo;
import com.example.english_app.repository.league.LeagueAdminStore.CohortPageRows;
import com.example.english_app.repository.league.LeagueAdminStore.MemberRow;
import com.example.english_app.repository.league.LeagueAdminStore.StudentRow;
import com.example.english_app.repository.league.LeagueStore;
import com.example.english_app.service.league.LeagueSettlement.Member;
import com.example.english_app.service.league.LeagueSettlement.Outcome;
import com.example.english_app.service.league.LeagueSettlement.Result;
import com.example.english_app.service.systemsetting.config.LeagueConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
public class AdminLeagueService {

    static final int MAX_WEEKS = 52;
    static final int MAX_PAGE_SIZE = 100;
    static final int MAX_SEARCH_LENGTH = 100;
    static final int SEARCH_LIMIT = 20;
    static final int HISTORY_LIMIT = 52;
    private static final int MAX_RUNS = 100;
    private static final long STALE_RUN_MINUTES = 60;

    private final LeagueService leagueService;
    private final LeagueStore leagueStore;
    private final LeagueAdminStore adminStore;
    private final LeagueWeekConfigService weekConfigs;
    private final LeaderboardJobRunStore jobRunStore;
    private final LeagueProperties properties;
    private final TaskExecutor taskExecutor;
    private final Clock clock;

    public AdminLeagueService(LeagueService leagueService, LeagueStore leagueStore, LeagueAdminStore adminStore,
                              LeagueWeekConfigService weekConfigs, LeaderboardJobRunStore jobRunStore,
                              LeagueProperties properties, @Qualifier("applicationTaskExecutor") TaskExecutor taskExecutor,
                              Clock clock) {
        this.leagueService = leagueService;
        this.leagueStore = leagueStore;
        this.adminStore = adminStore;
        this.weekConfigs = weekConfigs;
        this.jobRunStore = jobRunStore;
        this.properties = properties;
        this.taskExecutor = taskExecutor;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<LeagueWeekResponse> weeks(int limit) {
        LocalDate current = currentWeek();
        List<LeagueWeekResponse> weeks = new ArrayList<>(adminStore.weeks(Math.clamp(limit, 1, MAX_WEEKS)).stream()
                .map(row -> new LeagueWeekResponse(row.weekStart(), row.weekStart().plusDays(6),
                        row.weekStart().equals(current), row.settled(), row.members()))
                .toList());
        if (weeks.stream().noneMatch(LeagueWeekResponse::current)) {
            weeks.addFirst(new LeagueWeekResponse(current, current.plusDays(6), true, false, 0));
        }
        return weeks;
    }

    @Transactional(readOnly = true)
    public LeagueOverviewResponse overview(LocalDate weekStart) {
        LocalDate week = resolveWeek(weekStart);
        List<LeagueOverviewResponse.TierStat> tiers = adminStore.tiers(week).stream()
                .map(t -> new LeagueOverviewResponse.TierStat(t.tier(), t.cohorts(), t.members(), t.promoted(),
                        t.demoted(), t.kept()))
                .toList();
        return new LeagueOverviewResponse(properties.isEnabled(), week, week.plusDays(6), adminStore.isSettled(week),
                tiers.stream().mapToInt(LeagueOverviewResponse.TierStat::members).sum(), tiers,
                weekConfigs.find(week).orElse(null));
    }

    @Transactional(readOnly = true)
    public LeagueCohortPage cohorts(LocalDate weekStart, LeagueTier tier, int page, int size) {
        LocalDate week = resolveWeek(weekStart);
        int safeSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
        int safePage = Math.max(page, 0);
        CohortPageRows rows = adminStore.cohorts(week, tier, safeSize, safePage * safeSize);
        Map<Long, CohortAggregate> aggregates = adminStore.aggregates(week, rows.rows().stream().map(r -> r.id()).toList());
        CohortAggregate empty = new CohortAggregate(0, 0, 0, 0, 0);
        List<LeagueCohortSummary> cohorts = rows.rows().stream().map(row -> {
            CohortAggregate a = aggregates.getOrDefault(row.id(), empty);
            return new LeagueCohortSummary(row.id(), row.number(), tier, row.settled(), a.members(), a.totalXp(),
                    a.topXp(), a.promoted(), a.demoted());
        }).toList();
        return new LeagueCohortPage(week, tier, safePage, safeSize, rows.total(), cohorts);
    }

    @Transactional(readOnly = true)
    public LeagueCohortDetail cohort(long cohortId) {
        return buildDetail(adminStore.cohort(cohortId).orElseThrow(ErrorCode.LEAGUE_COHORT_NOT_FOUND::toException));
    }

    @Transactional(readOnly = true)
    public List<LeagueStudentHit> searchStudents(String search) {
        String text = search == null ? "" : search.trim();
        if (text.isEmpty()) {
            return List.of();
        }
        String bounded = text.length() > MAX_SEARCH_LENGTH ? text.substring(0, MAX_SEARCH_LENGTH) : text;
        return adminStore.searchStudents(bounded, currentWeek(), SEARCH_LIMIT).stream()
                .map(hit -> new LeagueStudentHit(hit.student().userId(), hit.student().fullName(), hit.student().email(),
                        hit.student().avatarUrl(), hit.tier(), hit.cohortId(), hit.cohortNumber()))
                .toList();
    }

    @Transactional(readOnly = true)
    public LeagueStudentDetail student(long userId) {
        StudentRow student = adminStore.student(userId).orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        LeagueStudentWeek currentWeek = leagueStore.cohortOf(userId, currentWeek())
                .flatMap(cohort -> adminStore.cohort(cohort.id()))
                .flatMap(info -> currentWeekOf(info, userId))
                .orElse(null);
        List<LeagueStudentHistoryEntry> history = adminStore.history(userId, HISTORY_LIMIT).stream()
                .map(h -> new LeagueStudentHistoryEntry(h.weekStart(), h.tier(), h.cohortId(), h.cohortNumber(),
                        h.rank(), h.xp(), h.outcome()))
                .toList();
        return new LeagueStudentDetail(student.userId(), student.fullName(), student.email(), student.avatarUrl(),
                leagueStore.tierOf(userId), ineligibleReason(student.active(), student.excluded(), student.visible()),
                currentWeek, history);
    }

    /** Columns are reused: globalNotifications = notifications, courseCount = cohorts settled, courseNotifications = students placed. */
    public List<LeaderboardJobRunResponse> runs(int limit) {
        return jobRunStore.recent(LeagueService.JOB_TYPE, Math.clamp(limit, 1, MAX_RUNS)).stream()
                .map(r -> new LeaderboardJobRunResponse(r.id(), r.jobType(), r.runDate(), r.status(), r.dryRun(),
                        r.globalNotifications(), r.courseCount(), r.courseNotifications(), r.error(),
                        r.startedAt(), r.finishedAt()))
                .toList();
    }

    public void rerun(Long adminId) {
        if (!properties.isEnabled()) {
            throw ErrorCode.LEAGUE_DISABLED.toException();
        }
        LocalDate today = LocalDate.now(clock);
        LocalDateTime staleBefore = AppTimeZone.now().minusMinutes(STALE_RUN_MINUTES);
        if (jobRunStore.isRunning(LeagueService.JOB_TYPE, today, staleBefore)) {
            throw ErrorCode.LEADERBOARD_JOB_RUNNING.toException();
        }
        log.info("League daily job re-run requested by adminId={}", adminId);
        taskExecutor.execute(() -> leagueService.runTracked(today));
    }

    private Optional<LeagueStudentWeek> currentWeekOf(CohortInfo info, long userId) {
        LeagueCohortDetail detail = buildDetail(info);
        return detail.members().stream().filter(m -> m.userId() == userId).findFirst()
                .map(m -> new LeagueStudentWeek(info.weekStart(), info.id(), info.number(), info.tier(),
                        detail.rankedCount(), m.rank(), m.xp(), m.zone()));
    }

    /**
     * Ranked members first (eligible ones, in standing order), then everyone who is not ranked. A week in progress
     * projects the zones with the week's own rules; a settled one reports the frozen rank, XP and outcome.
     */
    private LeagueCohortDetail buildDetail(CohortInfo info) {
        LeagueConfig rules = weekConfigs.peek(info.weekStart());
        LocalDate weekEnd = info.weekStart().plusDays(6);
        List<MemberRow> rows = adminStore.members(info.id(), info.weekStart(), weekEnd);

        List<MemberRow> eligible = rows.stream().filter(r -> reasonOf(r) == null).toList();
        List<MemberRow> ranked = info.settled()
                ? eligible.stream().filter(r -> r.finalRank() != null).sorted(Comparator.comparing(MemberRow::finalRank)).toList()
                : eligible.stream().sorted(LIVE_ORDER).toList();
        List<MemberRow> unranked = rows.stream().filter(r -> !ranked.contains(r))
                .sorted(Comparator.comparingLong(MemberRow::xp).reversed().thenComparingLong(MemberRow::userId)).toList();

        List<Outcome> projected = info.settled() ? List.of() : LeagueSettlement.settle(info.tier(),
                ranked.stream().map(r -> new Member(r.userId(), r.xp())).toList(), rules.promoteCount(),
                rules.demoteCount(), rules.minXpToPromote());

        List<LeagueCohortMember> members = new ArrayList<>(rows.size());
        for (int i = 0; i < ranked.size(); i++) {
            MemberRow row = ranked.get(i);
            LeagueZone zone = info.settled() ? zoneOf(row.outcome()) : zoneOf(projected.get(i).result().name());
            long xp = info.settled() && row.finalXp() != null ? row.finalXp() : row.xp();
            members.add(new LeagueCohortMember(i + 1, row.userId(), row.fullName(), row.email(), row.avatarUrl(), xp,
                    zone, info.settled() ? row.outcome() : null, null));
        }
        for (MemberRow row : unranked) {
            members.add(new LeagueCohortMember(null, row.userId(), row.fullName(), row.email(), row.avatarUrl(),
                    row.xp(), null, null, reasonOf(row)));
        }
        return new LeagueCohortDetail(info.id(), info.number(), info.weekStart(), weekEnd, info.tier(), info.settled(),
                ranked.size(), LeagueSettlement.promoteSlots(info.tier(), ranked.size(), rules.promoteCount()),
                LeagueSettlement.demoteSlots(info.tier(), ranked.size(), rules.demoteCount()), rules.minXpToPromote(),
                members);
    }

    private static final Comparator<MemberRow> LIVE_ORDER = Comparator.comparingLong(MemberRow::xp).reversed()
            .thenComparing(MemberRow::lastScoredAt, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparingLong(MemberRow::userId);

    private static LeagueIneligibleReason reasonOf(MemberRow row) {
        return ineligibleReason(row.active(), row.excluded(), row.visible());
    }

    static LeagueIneligibleReason ineligibleReason(boolean active, boolean excluded, boolean visible) {
        if (!active) return LeagueIneligibleReason.INACTIVE;
        if (excluded) return LeagueIneligibleReason.EXCLUDED;
        if (!visible) return LeagueIneligibleReason.HIDDEN;
        return null;
    }

    private static LeagueZone zoneOf(String outcome) {
        return switch (Result.valueOf(outcome)) {
            case PROMOTED -> LeagueZone.PROMOTION;
            case DEMOTED -> LeagueZone.DEMOTION;
            case STAY -> LeagueZone.SAFE;
        };
    }

    private LocalDate currentWeek() {
        return LeagueService.weekStartOf(LocalDate.now(clock));
    }

    /** A null week means the current one; otherwise it must be a Monday that has already started. */
    private LocalDate resolveWeek(LocalDate weekStart) {
        LocalDate current = currentWeek();
        if (weekStart == null) {
            return current;
        }
        if (weekStart.getDayOfWeek() != DayOfWeek.MONDAY || weekStart.isAfter(current)) {
            throw ErrorCode.LEAGUE_WEEK_INVALID.toException();
        }
        return weekStart;
    }
}
