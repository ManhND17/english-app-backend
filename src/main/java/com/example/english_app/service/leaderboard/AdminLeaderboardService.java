package com.example.english_app.service.leaderboard;

import com.example.english_app.audit.AdminAudited;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.leaderboard.AdminLeaderboardEntryResponse;
import com.example.english_app.dto.response.leaderboard.AdminLeaderboardPageResponse;
import com.example.english_app.dto.response.leaderboard.LeaderboardExclusionResponse;
import com.example.english_app.dto.response.leaderboard.LeaderboardJobRunResponse;
import com.example.english_app.entity.enums.AdminAuditAction;
import com.example.english_app.entity.enums.LeaderboardMetric;
import com.example.english_app.entity.enums.LeaderboardPeriod;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.leaderboard.AdminLeaderboardStore;
import com.example.english_app.repository.leaderboard.AdminLeaderboardStore.RankedStudent;
import com.example.english_app.repository.leaderboard.LeaderboardJobRunStore;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.util.CsvCell;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
public class AdminLeaderboardService {

    static final int MAX_PAGE_SIZE = 100;
    static final int MAX_EXPORT_ROWS = 50_000;
    private static final int MAX_SEARCH_LENGTH = 100;
    private static final int MAX_JOB_RUNS = 100;
    /** A RUNNING row older than this is a crashed run and must not block a new one. */
    private static final long STALE_RUN_MINUTES = 60;

    private final AdminLeaderboardStore store;
    private final LeaderboardJobRunStore jobRunStore;
    private final LeaderboardNotificationService notificationService;
    private final UserRepository userRepository;
    private final TaskExecutor taskExecutor;
    private final Clock clock;
    private final boolean notificationEnabled;

    public AdminLeaderboardService(AdminLeaderboardStore store, LeaderboardJobRunStore jobRunStore,
                                   LeaderboardNotificationService notificationService, UserRepository userRepository,
                                   @Qualifier("applicationTaskExecutor") TaskExecutor taskExecutor,
                                   Clock clock,
                                   @Value("${leaderboard.notification.enabled:false}") boolean notificationEnabled) {
        this.store = store;
        this.jobRunStore = jobRunStore;
        this.notificationService = notificationService;
        this.userRepository = userRepository;
        this.taskExecutor = taskExecutor;
        this.clock = clock;
        this.notificationEnabled = notificationEnabled;
    }

    public AdminLeaderboardPageResponse page(LeaderboardMetric metric, LeaderboardPeriod period, String search,
                                             int page, int size) {
        return page(metric, period, null, null, search, page, size);
    }

    public AdminLeaderboardPageResponse page(LeaderboardMetric metric, LeaderboardPeriod period,
                                             LocalDate from, LocalDate to, String search,
                                             int page, int size) {
        return page(metric, period, from, to, search, page, size, Set.of());
    }

    public AdminLeaderboardPageResponse page(LeaderboardMetric metric, LeaderboardPeriod period,
                                             LocalDate from, LocalDate to, String search,
                                             int page, int size, Set<Long> myStudentIds) {
        int safeSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
        int safePage = Math.max(page, 0);
        LeaderboardWindow window = LeaderboardWindow.resolve(period, from, to, LocalDate.now(clock));
        List<RankedStudent> rows = store.page(metric.name(), window.start(), window.end(), normalize(search),
                safeSize, safePage * safeSize);
        return new AdminLeaderboardPageResponse(metric, period, window.start(), window.end(), window.resetsAt(),
                rows.isEmpty() ? 0 : rows.getFirst().totalParticipants(),
                rows.isEmpty() ? 0 : rows.getFirst().matched(), safePage, safeSize,
                rows.stream().map(row -> toEntry(row, myStudentIds.contains(row.userId()))).toList());
    }

    /** UTF-8 with a BOM so Excel reads Vietnamese names correctly. */
    public String exportCsv(LeaderboardMetric metric, LeaderboardPeriod period) {
        return exportCsv(metric, period, null, null);
    }

    /** UTF-8 with a BOM so Excel reads Vietnamese names correctly. */
    public String exportCsv(LeaderboardMetric metric, LeaderboardPeriod period, LocalDate from, LocalDate to) {
        LeaderboardWindow window = LeaderboardWindow.resolve(period, from, to, LocalDate.now(clock));
        List<RankedStudent> rows = store.page(metric.name(), window.start(), window.end(), "", MAX_EXPORT_ROWS, 0);
        StringBuilder csv = new StringBuilder("\uFEFF")
                .append("Hạng,Họ tên,Email,").append(metric == LeaderboardMetric.XP ? "XP" : "Phút học").append("\r\n");
        for (RankedStudent row : rows) {
            csv.append(row.rank()).append(',').append(CsvCell.escape(row.fullName())).append(',')
                    .append(CsvCell.escape(row.email())).append(',').append(row.score()).append("\r\n");
        }
        return csv.toString();
    }

    public List<LeaderboardExclusionResponse> exclusions() {
        return store.exclusions().stream()
                .map(e -> new LeaderboardExclusionResponse(e.userId(), e.fullName(), e.email(), e.reason(),
                        e.excludedByName(), e.createdAt()))
                .toList();
    }

    @AdminAudited(action = AdminAuditAction.LEADERBOARD_EXCLUDED, targetId = "#userId", detail = "#reason")
    public void exclude(Long adminId, Long userId, String reason) {
        User user = userRepository.findById(userId).orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        if (user.getRole() != Role.STUDENT) {
            throw ErrorCode.LEADERBOARD_USER_NOT_RANKABLE.toException();
        }
        store.exclude(userId, reason.trim(), adminId);
        log.info("Leaderboard exclusion added: userId={}, by adminId={}", userId, adminId);
    }

    @AdminAudited(action = AdminAuditAction.LEADERBOARD_INCLUDED, targetId = "#userId")
    public void include(Long adminId, Long userId) {
        if (store.include(userId)) {
            log.info("Leaderboard exclusion removed: userId={}, by adminId={}", userId, adminId);
        }
    }

    public List<LeaderboardJobRunResponse> jobRuns(int limit) {
        return jobRunStore.recent(LeaderboardNotificationService.JOB_TYPE, Math.clamp(limit, 1, MAX_JOB_RUNS)).stream()
                .map(r -> new LeaderboardJobRunResponse(r.id(), r.jobType(), r.runDate(), r.status(), r.dryRun(),
                        r.globalNotifications(), r.courseCount(), r.courseNotifications(), r.error(),
                        r.startedAt(), r.finishedAt()))
                .toList();
    }

    /**
     * Re-runs today's job in the background. Only today: the run ranks everyone as of now, so labelling it with a
     * past date would write a wrong snapshot. Safe to repeat, as notifications carry a per-day key.
     */
    public void rerunToday(boolean dryRun, Long adminId) {
        if (!dryRun && !notificationEnabled) {
            throw ErrorCode.LEADERBOARD_NOTIFICATION_DISABLED.toException();
        }
        LocalDate today = LocalDate.now(clock);
        LocalDateTime staleBefore = AppTimeZone.now().minusMinutes(STALE_RUN_MINUTES);
        if (jobRunStore.isRunning(LeaderboardNotificationService.JOB_TYPE, today, staleBefore)) {
            throw ErrorCode.LEADERBOARD_JOB_RUNNING.toException();
        }
        log.info("Leaderboard daily job re-run requested: dryRun={}, by adminId={}", dryRun, adminId);
        taskExecutor.execute(() -> notificationService.runDaily(today, dryRun));
    }

    private LeaderboardWindow window(LeaderboardPeriod period) {
        return LeaderboardWindow.of(period, LocalDate.now(clock));
    }

    private static String normalize(String search) {
        if (search == null) return "";
        String trimmed = search.trim();
        return trimmed.length() > MAX_SEARCH_LENGTH ? trimmed.substring(0, MAX_SEARCH_LENGTH) : trimmed;
    }

    private static AdminLeaderboardEntryResponse toEntry(RankedStudent row, boolean myStudent) {
        return new AdminLeaderboardEntryResponse(row.rank(), row.userId(), row.fullName(), row.email(),
                row.avatarUrl(), row.score(), myStudent);
    }
}
