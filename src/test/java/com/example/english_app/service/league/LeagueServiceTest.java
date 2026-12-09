package com.example.english_app.service.league;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.LeagueProperties;
import com.example.english_app.dto.response.league.LeagueStandingEntry;
import com.example.english_app.dto.response.league.LeagueZone;
import com.example.english_app.dto.response.league.MyLeagueResponse;
import com.example.english_app.entity.enums.LeagueTier;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.leaderboard.LeaderboardJobRunStore;
import com.example.english_app.repository.league.LeagueStore;
import com.example.english_app.repository.league.LeagueStore.CohortRef;
import com.example.english_app.repository.league.LeagueStore.Placement;
import com.example.english_app.repository.league.LeagueStore.RankedMember;
import com.example.english_app.repository.league.LeagueStore.ResultRecipient;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.league.LeagueSettlement.Outcome;
import com.example.english_app.service.notification.NotificationOutboxService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@DisplayName("LeagueService Unit Tests")
class LeagueServiceTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 9);
    private static final LocalDate PREVIOUS_MONDAY = MONDAY.minusWeeks(1);
    private static final LocalDate WEDNESDAY = LocalDate.of(2026, 11, 11);

    private final LeagueStore store = mock(LeagueStore.class);
    private final LeaderboardJobRunStore jobRunStore = mock(LeaderboardJobRunStore.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final NotificationOutboxService outbox = mock(NotificationOutboxService.class);
    private final LeagueProperties properties = new LeagueProperties();
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-11T03:00:00Z"), AppTimeZone.ZONE);
    private final LeagueService service = new LeagueService(store, jobRunStore, userRepository, outbox,
            new LeagueMessages(), properties, LeagueTestSupport.weekConfigsFrom(properties), clock);

    @BeforeEach
    void setUp() {
        properties.setEnabled(true);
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
        return new RankedMember(id, "Nguyen Van " + (char) ('A' + (int) id), "http://img/" + id, xp);
    }

    private static User student(long id) {
        return User.builder().id(id).role(Role.STUDENT).fullName("Nguyen Van " + (char) ('A' + (int) id)).build();
    }

    // ---- runDaily -------------------------------------------------------------------------------------------

    @Test
    @DisplayName("Chốt tuần cũ: xếp hạng nhóm đã kết thúc rồi lưu kết quả lên/xuống hạng")
    void settlesFinishedCohorts() {
        CohortRef cohort = new CohortRef(7L, PREVIOUS_MONDAY, LeagueTier.SILVER);
        when(store.activeCohortsBefore(MONDAY)).thenReturn(List.of(cohort));
        List<RankedMember> ranked = IntStream.rangeClosed(1, 30).mapToObj(i -> member(i, 1000 - i)).toList();
        when(store.rankedMembers(7L, PREVIOUS_MONDAY, PREVIOUS_MONDAY.plusDays(6))).thenReturn(ranked);
        when(store.finalizeCohort(eq(7L), anyList())).thenReturn(true);

        LeagueService.RunResult result = service.runDaily(MONDAY);

        assertEquals(1, result.cohortsSettled());
        ArgumentCaptor<List<Outcome>> outcomes = ArgumentCaptor.forClass(List.class);
        verify(store).finalizeCohort(eq(7L), outcomes.capture());
        assertEquals(10, outcomes.getValue().stream().filter(o -> o.result() == LeagueSettlement.Result.PROMOTED).count());
        assertEquals(5, outcomes.getValue().stream().filter(o -> o.result() == LeagueSettlement.Result.DEMOTED).count());
    }

    @Test
    @DisplayName("Nhóm đã được lần chạy khác chốt thì không tính lại")
    void alreadySettledCohortIsNotCounted() {
        when(store.activeCohortsBefore(MONDAY)).thenReturn(List.of(new CohortRef(7L, PREVIOUS_MONDAY, LeagueTier.GOLD)));
        when(store.rankedMembers(anyLong(), any(), any())).thenReturn(List.of(member(1, 50)));
        when(store.finalizeCohort(anyLong(), anyList())).thenReturn(false);

        assertEquals(0, service.runDaily(MONDAY).cohortsSettled());
    }

    @Test
    @DisplayName("Một nhóm lỗi không chặn các nhóm khác; kết quả ghi số lỗi")
    void failedCohortDoesNotStopOthers() {
        CohortRef broken = new CohortRef(1L, PREVIOUS_MONDAY, LeagueTier.GOLD);
        CohortRef fine = new CohortRef(2L, PREVIOUS_MONDAY, LeagueTier.GOLD);
        when(store.activeCohortsBefore(MONDAY)).thenReturn(List.of(broken, fine));
        when(store.rankedMembers(eq(1L), any(), any())).thenThrow(new IllegalStateException("boom"));
        when(store.rankedMembers(eq(2L), any(), any())).thenReturn(List.of(member(1, 50)));
        when(store.finalizeCohort(eq(2L), anyList())).thenReturn(true);

        LeagueService.RunResult result = service.runDaily(MONDAY);

        assertEquals(1, result.failures());
        assertEquals(1, result.cohortsSettled());
    }

    @Test
    @DisplayName("Thứ Hai: xếp người tham gia tuần trước vào nhóm mới theo hạng mới, bỏ qua người đã có nhóm")
    void mondayPlacesPreviousParticipantsByTier() {
        List<Placement> participants = IntStream.rangeClosed(1, 40)
                .mapToObj(i -> new Placement(i, i <= 32 ? LeagueTier.SILVER : LeagueTier.GOLD)).toList();
        when(store.participantsOf(PREVIOUS_MONDAY)).thenReturn(participants);
        when(store.memberIds(MONDAY)).thenReturn(Set.of(1L));

        LeagueService.RunResult result = service.runDaily(MONDAY);

        ArgumentCaptor<List<Long>> silver = ArgumentCaptor.forClass(List.class);
        verify(store, times(2)).createCohort(eq(MONDAY), eq(LeagueTier.SILVER), silver.capture());
        assertEquals(31, silver.getAllValues().stream().mapToInt(List::size).sum());
        assertTrue(silver.getAllValues().stream().noneMatch(group -> group.contains(1L)));
        verify(store).createCohort(eq(MONDAY), eq(LeagueTier.GOLD), argThat(group -> group.size() == 8));
        assertEquals(39, result.placed());
    }

    @Test
    @DisplayName("Giữa tuần không xếp lại người tham gia cũ khi tuần đã có nhóm")
    void midWeekDoesNotReplaceParticipantsWhenCohortsExist() {
        service.runDaily(WEDNESDAY);

        verify(store, never()).participantsOf(any());
        verify(store, never()).resultRecipients(any());
    }

    @Test
    @DisplayName("Giữa tuần nhưng tuần chưa có nhóm nào (job bị lỡ): xếp lại để khôi phục")
    void midWeekRecoversWhenNoCohortsExist() {
        when(store.cohortCount(MONDAY)).thenReturn(0);

        service.runDaily(WEDNESDAY);

        verify(store).participantsOf(PREVIOUS_MONDAY);
    }

    @Test
    @DisplayName("Người có XP giữa tuần chưa có nhóm được xếp vào nhóm theo hạng đang có (mặc định Đồng)")
    void lateJoinersArePlacedAtTheirTier() {
        when(store.unplacedWithXp(MONDAY, MONDAY, WEDNESDAY)).thenReturn(List.of(5L, 6L));
        when(store.tiersOf(List.of(5L, 6L))).thenReturn(java.util.Map.of(6L, LeagueTier.GOLD));

        LeagueService.RunResult result = service.runDaily(WEDNESDAY);

        verify(store).placeLateJoiner(5L, MONDAY, LeagueTier.BRONZE, 30);
        verify(store).placeLateJoiner(6L, MONDAY, LeagueTier.GOLD, 30);
        assertEquals(2, result.placed());
    }

    @Test
    @DisplayName("Thứ Hai gửi kết quả tuần trước, khóa idempotent theo tuần và người nhận")
    void mondaySendsResultNotifications() {
        when(store.resultRecipients(PREVIOUS_MONDAY)).thenReturn(List.of(
                new ResultRecipient(5L, "vi", LeagueTier.SILVER, 2, 400, "PROMOTED"),
                new ResultRecipient(6L, "en", LeagueTier.SILVER, 30, 15, "DEMOTED")));

        LeagueService.RunResult result = service.runDaily(MONDAY);

        assertEquals(2, result.notifications());
        verify(outbox).enqueue(eq(5L), eq(NotificationType.LEAGUE_RESULT), eq("Bạn lên giải Vàng! 🏆"), anyString(),
                eq("league:result:2026-11-02:5"), any());
        verify(outbox).enqueue(eq(6L), eq(NotificationType.LEAGUE_RESULT), eq("You moved down to Bronze"), anyString(),
                eq("league:result:2026-11-02:6"), any());
    }

    @Test
    @DisplayName("replay dựng lại tuần cũ nhưng không gửi thông báo kết quả")
    void replaySettlesWithoutNotifying() {
        when(store.resultRecipients(PREVIOUS_MONDAY)).thenReturn(List.of(
                new ResultRecipient(5L, "vi", LeagueTier.SILVER, 2, 400, "PROMOTED")));

        assertEquals(0, service.replay(MONDAY).notifications());
        verify(outbox, never()).enqueue(anyLong(), any(), anyString(), anyString(), anyString(), any());
    }

    @Test
    @DisplayName("Chạy lại: thông báo đã có không bị đếm lại")
    void rerunDoesNotCountDuplicateNotifications() {
        when(store.resultRecipients(PREVIOUS_MONDAY)).thenReturn(List.of(
                new ResultRecipient(5L, "vi", LeagueTier.SILVER, 2, 400, "PROMOTED")));
        when(outbox.enqueue(anyLong(), any(), anyString(), anyString(), anyString(), any())).thenReturn(false);

        assertEquals(0, service.runDaily(MONDAY).notifications());
    }

    @Test
    @DisplayName("runTracked ghi PARTIAL khi có nhóm lỗi, FAILED khi cả lần chạy lỗi và không ném exception")
    void runTrackedRecordsOutcome() {
        when(store.activeCohortsBefore(MONDAY)).thenReturn(List.of(new CohortRef(1L, PREVIOUS_MONDAY, LeagueTier.GOLD)));
        when(store.rankedMembers(anyLong(), any(), any())).thenThrow(new IllegalStateException("boom"));

        service.runTracked(MONDAY);
        verify(jobRunStore).finish(eq(LeagueService.JOB_TYPE), eq(MONDAY), eq("PARTIAL"), anyInt(), anyInt(), anyInt(), anyString(), any());

        when(store.cohortCount(any())).thenThrow(new IllegalStateException("db down"));
        when(store.activeCohortsBefore(any())).thenReturn(List.of());
        assertDoesNotThrow(() -> service.runTracked(WEDNESDAY));
        verify(jobRunStore).finish(eq(LeagueService.JOB_TYPE), eq(WEDNESDAY), eq("FAILED"), eq(0), eq(0), eq(0), contains("db down"), any());
    }

    @Test
    @DisplayName("Tuần bắt đầu từ thứ Hai")
    void weekStart() {
        assertEquals(MONDAY, LeagueService.weekStartOf(LocalDate.of(2026, 11, 15)));
        assertEquals(MONDAY, LeagueService.weekStartOf(MONDAY));
        assertEquals(LocalDate.of(2026, 11, 16), LeagueService.weekStartOf(LocalDate.of(2026, 11, 16)));
    }

    // ---- myLeague -------------------------------------------------------------------------------------------

    @Test
    @DisplayName("Tính năng tắt thì báo LEAGUE_DISABLED")
    void disabledFeature() {
        properties.setEnabled(false);

        AppException exception = assertThrows(AppException.class, () -> service.myLeague(1L));

        assertEquals(ErrorCode.LEAGUE_DISABLED, exception.getErrorCode());
    }

    @Test
    @DisplayName("Chưa có XP trong tuần: chưa tham gia, vẫn trả hạng hiện tại và kết quả tuần trước")
    void notParticipatingWithoutXp() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(student(1L)));
        when(store.tierOf(1L)).thenReturn(LeagueTier.GOLD);
        when(store.cohortOf(1L, MONDAY)).thenReturn(Optional.empty());
        when(store.weekXp(1L, MONDAY, WEDNESDAY)).thenReturn(0L);
        when(store.lastResult(1L, MONDAY)).thenReturn(Optional.of(
                new LeagueStore.PastResult(PREVIOUS_MONDAY, LeagueTier.SILVER, 3, 420, "PROMOTED")));

        MyLeagueResponse response = service.myLeague(1L);

        assertFalse(response.participating());
        assertEquals(LeagueTier.GOLD, response.tier());
        assertEquals("PROMOTED", response.lastResult().outcome());
        verify(store, never()).placeLateJoiner(anyLong(), any(), any(), anyInt());
    }

    @Test
    @DisplayName("Lần đầu có XP trong tuần: được xếp vào nhóm ngay khi mở màn giải đấu")
    void placesOnFirstRead() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(student(1L)));
        when(store.tierOf(1L)).thenReturn(LeagueTier.BRONZE);
        when(store.cohortOf(1L, MONDAY)).thenReturn(Optional.empty());
        when(store.weekXp(1L, MONDAY, WEDNESDAY)).thenReturn(25L);
        CohortRef cohort = new CohortRef(9L, MONDAY, LeagueTier.BRONZE);
        when(store.placeLateJoiner(1L, MONDAY, LeagueTier.BRONZE, 30)).thenReturn(cohort);
        when(store.rankedMembers(9L, MONDAY, MONDAY.plusDays(6))).thenReturn(List.of(member(1, 25)));
        when(store.lastResult(anyLong(), any())).thenReturn(Optional.empty());

        MyLeagueResponse response = service.myLeague(1L);

        assertTrue(response.participating());
        assertEquals(1, response.myRank());
        verify(store).placeLateJoiner(1L, MONDAY, LeagueTier.BRONZE, 30);
    }

    @Test
    @DisplayName("Bảng nhóm: tên người khác rút gọn, tên mình đầy đủ, vùng lên/xuống hạng đúng theo vị trí")
    void standingsMaskPeersAndMarkZones() {
        when(userRepository.findById(30L)).thenReturn(Optional.of(student(30L)));
        when(store.tierOf(30L)).thenReturn(LeagueTier.SILVER);
        CohortRef cohort = new CohortRef(9L, MONDAY, LeagueTier.SILVER);
        when(store.cohortOf(30L, MONDAY)).thenReturn(Optional.of(cohort));
        when(store.lastResult(anyLong(), any())).thenReturn(Optional.empty());
        List<RankedMember> ranked = IntStream.rangeClosed(1, 30).mapToObj(i -> member(i, 1000 - i)).toList();
        when(store.rankedMembers(9L, MONDAY, MONDAY.plusDays(6))).thenReturn(ranked);

        MyLeagueResponse response = service.myLeague(30L);

        assertEquals(30, response.cohortSize());
        assertEquals(30, response.myRank());
        assertEquals(LeagueZone.DEMOTION, response.myZone());
        assertEquals(10, response.promoteSlots());
        assertEquals(5, response.demoteSlots());
        LeagueStandingEntry first = response.standings().getFirst();
        assertEquals(LeagueZone.PROMOTION, first.zone());
        assertEquals("http://img/1", first.avatarUrl());
        assertEquals("Nguyen Van B", first.displayName());
        LeagueStandingEntry self = response.standings().getLast();
        assertTrue(self.currentViewer());
        assertEquals("Nguyen Van " + (char) ('A' + 30), self.displayName());
        assertEquals(LeagueZone.SAFE, response.standings().get(15).zone());
    }

    @Test
    @DisplayName("Học viên đã tắt hiển thị: hidden=true và không bị xếp vào nhóm")
    void hiddenStudentIsNotPlaced() {
        User hidden = student(1L);
        hidden.setLeaderboardVisible(false);
        when(userRepository.findById(1L)).thenReturn(Optional.of(hidden));
        when(store.tierOf(1L)).thenReturn(LeagueTier.BRONZE);
        when(store.lastResult(anyLong(), any())).thenReturn(Optional.empty());

        MyLeagueResponse response = service.myLeague(1L);

        assertTrue(response.hidden());
        verify(store, never()).placeLateJoiner(anyLong(), any(), any(), anyInt());
    }
}
