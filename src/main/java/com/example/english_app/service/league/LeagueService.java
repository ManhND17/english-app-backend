package com.example.english_app.service.league;

import com.example.english_app.config.LeagueProperties;
import com.example.english_app.service.systemsetting.config.LeagueConfig;
import com.example.english_app.dto.response.league.LeagueLastResult;
import com.example.english_app.dto.response.league.LeagueOverviewResponse;
import com.example.english_app.dto.response.league.LeagueStandingEntry;
import com.example.english_app.dto.response.league.LeagueZone;
import com.example.english_app.dto.response.league.MyLeagueResponse;
import com.example.english_app.entity.enums.LeagueTier;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.repository.leaderboard.LeaderboardJobRunStore;
import com.example.english_app.repository.league.LeagueStore;
import com.example.english_app.repository.league.LeagueStore.CohortRef;
import com.example.english_app.repository.league.LeagueStore.RankedMember;
import com.example.english_app.repository.league.LeagueStore.ResultRecipient;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.league.LeagueSettlement.Member;
import com.example.english_app.service.league.LeagueSettlement.Outcome;
import com.example.english_app.service.league.LeagueSettlement.Result;
import com.example.english_app.service.notification.NotificationOutboxService;
import com.example.english_app.util.NameMasker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Weekly leagues. Students earning XP are grouped into cohorts of about thirty at the same tier; when the week ends
 * the top of each cohort moves up and the bottom moves down. {@link #runDaily} does the settling and placing and is
 * safe to repeat any number of times.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LeagueService {

    public static final String JOB_TYPE = "LEAGUE_DAILY";

    /** Mapped onto leaderboard_job_runs: notifications, cohorts settled, students placed. */
    public record RunResult(int notifications, int cohortsSettled, int placed, int failures) {
    }

    private final LeagueStore store;
    private final LeaderboardJobRunStore jobRunStore;
    private final UserRepository userRepository;
    private final NotificationOutboxService outboxService;
    private final LeagueMessages messages;
    private final LeagueProperties properties;
    private final LeagueWeekConfigService weekConfigs;
    private final Clock clock;

    @Value("${leaderboard.global.mask-names:true}")
    private boolean maskNames = true;

    public static LocalDate weekStartOf(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    @Transactional
    public MyLeagueResponse myLeague(Long userId) {
        requireEnabled();
        User user = userRepository.findById(userId).orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        LocalDate today = LocalDate.now(clock);
        LocalDate weekStart = weekStartOf(today);
        LocalDate weekEnd = weekStart.plusDays(6);
        LeagueConfig rules = weekConfigs.forWeek(weekStart);
        LeagueTier tier = store.tierOf(userId);
        LeagueLastResult last = store.lastResult(userId, weekStart)
                .map(r -> new LeagueLastResult(r.weekStart(), r.tier(), r.rank(), r.xp(), r.outcome())).orElse(null);

        if (!Boolean.TRUE.equals(user.getLeaderboardVisible()) || user.getRole() != Role.STUDENT) {
            return new MyLeagueResponse(true, false, tier, weekStart, weekEnd, weekStart.plusWeeks(1).atStartOfDay(),
                    rules.cohortSize(), null, 0, null, 0, 0, rules.minXpToPromote(), List.of(), last);
        }

        CohortRef cohort = store.cohortOf(userId, weekStart).orElse(null);
        if (cohort == null && store.weekXp(userId, weekStart, today) > 0) {
            cohort = store.placeLateJoiner(userId, weekStart, tier, rules.cohortSize());
        }
        if (cohort == null) {
            return new MyLeagueResponse(false, false, tier, weekStart, weekEnd, weekStart.plusWeeks(1).atStartOfDay(),
                    rules.cohortSize(), null, 0, null, 0, 0, rules.minXpToPromote(), List.of(), last);
        }

        List<RankedMember> ranked = store.rankedMembers(cohort.id(), weekStart, weekEnd);
        List<Outcome> projected = LeagueSettlement.settle(cohort.tier(), toMembers(ranked), rules.promoteCount(),
                rules.demoteCount(), rules.minXpToPromote());
        List<LeagueStandingEntry> standings = new ArrayList<>(ranked.size());
        LeagueStandingEntry mine = null;
        for (int i = 0; i < ranked.size(); i++) {
            RankedMember member = ranked.get(i);
            boolean self = member.userId() == userId;
            boolean showFull = !maskNames || self;
            LeagueStandingEntry entry = new LeagueStandingEntry(i + 1, member.userId(),
                    showFull ? member.fullName() : NameMasker.mask(member.fullName()),
                    showFull ? member.avatarUrl() : null, member.xp(), zoneOf(projected.get(i).result()), self);
            standings.add(entry);
            if (self) mine = entry;
        }
        return new MyLeagueResponse(false, true, cohort.tier(), weekStart, weekEnd, weekStart.plusWeeks(1).atStartOfDay(),
                ranked.size(), mine == null ? null : mine.rank(), mine == null ? 0 : mine.xp(),
                mine == null ? null : mine.zone(),
                LeagueSettlement.promoteSlots(cohort.tier(), ranked.size(), rules.promoteCount()),
                LeagueSettlement.demoteSlots(cohort.tier(), ranked.size(), rules.demoteCount()),
                rules.minXpToPromote(), standings, last);
    }

    @Transactional(readOnly = true)
    public LeagueOverviewResponse overview() {
        LocalDate weekStart = weekStartOf(LocalDate.now(clock));
        List<LeagueOverviewResponse.TierStat> tiers = store.overview(weekStart).stream()
                .map(t -> new LeagueOverviewResponse.TierStat(t.tier(), t.cohorts(), t.members())).toList();
        LeagueConfig activeRules = weekConfigs.find(weekStart).orElse(null);
        return new LeagueOverviewResponse(weekStart, weekStart.plusDays(6),
                tiers.stream().mapToInt(LeagueOverviewResponse.TierStat::members).sum(), tiers, activeRules);
    }

    /** {@link #runDaily} with its outcome recorded in leaderboard_job_runs; never throws. */
    public RunResult runTracked(LocalDate today) {
        jobRunStore.start(JOB_TYPE, today, false, AppTimeZone.now());
        try {
            RunResult result = runDaily(today);
            jobRunStore.finish(JOB_TYPE, today, result.failures() > 0 ? "PARTIAL" : "SUCCESS", result.notifications(),
                    result.cohortsSettled(), result.placed(),
                    result.failures() > 0 ? result.failures() + " cohort(s) failed" : null, AppTimeZone.now());
            log.info("League daily run {}: {}", today, result);
            return result;
        } catch (Exception exception) {
            log.error("League daily run {} failed", today, exception);
            jobRunStore.finish(JOB_TYPE, today, "FAILED", 0, 0, 0,
                    exception.getClass().getSimpleName() + ": " + exception.getMessage(), AppTimeZone.now());
            return new RunResult(0, 0, 0, 0);
        }
    }

    /** Settles finished weeks, places the next one and tells students how last week ended. Idempotent. */
    public RunResult runDaily(LocalDate today) {
        LocalDate weekStart = weekStartOf(today);
        // Fixes this week's rules from what is saved now, before anything below can read them: a later change applies from next week.
        weekConfigs.forWeek(weekStart);
        int settled = 0;
        int failures = 0;
        for (CohortRef cohort : store.activeCohortsBefore(weekStart)) {
            try {
                if (settle(cohort)) settled++;
            } catch (Exception exception) {
                // One broken cohort must not stop the others from being settled.
                failures++;
                log.error("League settle failed for cohort {}", cohort.id(), exception);
            }
        }
        boolean weekJustStarted = today.getDayOfWeek() == DayOfWeek.MONDAY || today.getDayOfWeek() == DayOfWeek.TUESDAY;
        int placed = 0;
        if (weekJustStarted || store.cohortCount(weekStart) == 0) {
            placed += placeParticipants(weekStart);
        }
        placed += placeLateJoiners(weekStart, today);
        int notifications = weekJustStarted ? sendResults(weekStart.minusWeeks(1)) : 0;
        return new RunResult(notifications, settled, placed, failures);
    }

    private boolean settle(CohortRef cohort) {
        List<RankedMember> ranked = store.rankedMembers(cohort.id(), cohort.weekStart(), cohort.weekStart().plusDays(6));
        // The rules the week was played under, not whatever is saved now.
        LeagueConfig rules = weekConfigs.forWeek(cohort.weekStart());
        List<Outcome> outcomes = LeagueSettlement.settle(cohort.tier(), toMembers(ranked), rules.promoteCount(),
                rules.demoteCount(), rules.minXpToPromote());
        return store.finalizeCohort(cohort.id(), outcomes);
    }

    private int placeParticipants(LocalDate weekStart) {
        var existing = store.memberIds(weekStart);
        Map<LeagueTier, List<Long>> byTier = new EnumMap<>(LeagueTier.class);
        store.participantsOf(weekStart.minusWeeks(1)).stream()
                .filter(p -> !existing.contains(p.userId()))
                .forEach(p -> byTier.computeIfAbsent(p.tier(), t -> new ArrayList<>()).add(p.userId()));
        int cohortSize = weekConfigs.forWeek(weekStart).cohortSize();
        int placed = 0;
        for (Map.Entry<LeagueTier, List<Long>> entry : byTier.entrySet()) {
            long seed = weekStart.toEpochDay() * 10 + entry.getKey().level();
            for (List<Long> group : LeagueCohortPlanner.split(entry.getValue(), cohortSize, seed)) {
                store.createCohort(weekStart, entry.getKey(), group);
                placed += group.size();
            }
        }
        return placed;
    }

    private int placeLateJoiners(LocalDate weekStart, LocalDate today) {
        List<Long> unplaced = store.unplacedWithXp(weekStart, weekStart, today);
        Map<Long, LeagueTier> tiers = store.tiersOf(unplaced);
        int cohortSize = weekConfigs.forWeek(weekStart).cohortSize();
        int placed = 0;
        for (Long userId : unplaced) {
            try {
                store.placeLateJoiner(userId, weekStart, tiers.getOrDefault(userId, LeagueTier.BRONZE), cohortSize);
                placed++;
            } catch (Exception exception) {
                log.warn("League placement failed for user {}", userId, exception);
            }
        }
        return placed;
    }

    private int sendResults(LocalDate settledWeek) {
        int queued = 0;
        for (ResultRecipient r : store.resultRecipients(settledWeek)) {
            var message = messages.result(r.tier(), Result.valueOf(r.outcome()), r.rank(), r.xp(), r.locale());
            if (outboxService.enqueue(r.userId(), NotificationType.LEAGUE_RESULT, message.title(), message.body(),
                    "league:result:" + settledWeek + ":" + r.userId(), NotificationOutboxService.target("LEAGUE"))) {
                queued++;
            }
        }
        return queued;
    }

    private static List<Member> toMembers(List<RankedMember> ranked) {
        return ranked.stream().map(m -> new Member(m.userId(), m.xp())).toList();
    }

    private static LeagueZone zoneOf(Result result) {
        return switch (result) {
            case PROMOTED -> LeagueZone.PROMOTION;
            case DEMOTED -> LeagueZone.DEMOTION;
            case STAY -> LeagueZone.SAFE;
        };
    }

    private void requireEnabled() {
        if (!properties.isEnabled()) {
            throw ErrorCode.LEAGUE_DISABLED.toException();
        }
    }
}
