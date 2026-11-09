package com.example.english_app.service.league;

import com.example.english_app.entity.enums.LeagueTier;
import com.example.english_app.service.league.LeagueSettlement.Member;
import com.example.english_app.service.league.LeagueSettlement.Outcome;
import com.example.english_app.service.league.LeagueSettlement.Result;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("LeagueSettlement Unit Tests")
class LeagueSettlementTest {

    private static final int PROMOTE_MAX = 10;
    private static final int DEMOTE_MAX = 5;
    private static final int MIN_XP = 10;

    /** n members ranked best first with descending XP, all above the promotion minimum. */
    private static List<Member> cohort(int n) {
        return IntStream.range(0, n).mapToObj(i -> new Member(i + 1L, 1000L - i * 10L)).toList();
    }

    private static List<Outcome> settle(LeagueTier tier, List<Member> members) {
        return LeagueSettlement.settle(tier, members, PROMOTE_MAX, DEMOTE_MAX, MIN_XP);
    }

    private static long count(List<Outcome> outcomes, Result result) {
        return outcomes.stream().filter(o -> o.result() == result).count();
    }

    @Test
    @DisplayName("Nhóm 30 người: 10 người đầu lên hạng, 5 người cuối xuống hạng, còn lại giữ hạng")
    void fullCohortPromotesTenAndDemotesFive() {
        List<Outcome> outcomes = settle(LeagueTier.SILVER, cohort(30));

        assertEquals(10, count(outcomes, Result.PROMOTED));
        assertEquals(5, count(outcomes, Result.DEMOTED));
        assertEquals(15, count(outcomes, Result.STAY));
        assertEquals(Result.PROMOTED, outcomes.get(9).result());
        assertEquals(Result.STAY, outcomes.get(10).result());
        assertEquals(Result.STAY, outcomes.get(24).result());
        assertEquals(Result.DEMOTED, outcomes.get(25).result());
    }

    @Test
    @DisplayName("Hạng mới: lên một bậc, xuống một bậc, giữ nguyên")
    void newTierFollowsTheOutcome() {
        List<Outcome> outcomes = settle(LeagueTier.GOLD, cohort(30));

        assertEquals(LeagueTier.SAPPHIRE, outcomes.getFirst().newTier());
        assertEquals(LeagueTier.GOLD, outcomes.get(15).newTier());
        assertEquals(LeagueTier.SILVER, outcomes.getLast().newTier());
    }

    @Test
    @DisplayName("Hạng thấp nhất không có xuống hạng; hạng cao nhất không có lên hạng")
    void edgesOfTheLadder() {
        List<Outcome> bronze = settle(LeagueTier.BRONZE, cohort(30));
        List<Outcome> diamond = settle(LeagueTier.DIAMOND, cohort(30));

        assertEquals(0, count(bronze, Result.DEMOTED));
        assertEquals(10, count(bronze, Result.PROMOTED));
        assertEquals(0, count(diamond, Result.PROMOTED));
        assertEquals(5, count(diamond, Result.DEMOTED));
        assertEquals(LeagueTier.DIAMOND, diamond.getFirst().newTier());
    }

    @Test
    @DisplayName("Không có XP: bị xuống hạng (trừ hạng thấp nhất), kể cả khi đứng giữa nhóm")
    void inactiveMembersAreDemoted() {
        List<Member> members = new ArrayList<>(cohort(30));
        members.set(14, new Member(15L, 0));

        List<Outcome> silver = settle(LeagueTier.SILVER, members);
        List<Outcome> bronze = settle(LeagueTier.BRONZE, members);

        assertEquals(Result.DEMOTED, silver.get(14).result());
        assertEquals(Result.STAY, bronze.get(14).result());
    }

    @Test
    @DisplayName("Đứng trong vùng lên hạng nhưng XP dưới mức tối thiểu thì giữ hạng")
    void promotionNeedsMinimumXp() {
        List<Member> members = new ArrayList<>(cohort(30));
        members.set(0, new Member(1L, MIN_XP - 1));

        List<Outcome> outcomes = settle(LeagueTier.SILVER, members);

        assertEquals(Result.STAY, outcomes.getFirst().result());
        assertEquals(Result.PROMOTED, outcomes.get(1).result());
    }

    @Test
    @DisplayName("Nhóm nhỏ: dưới 3 người không ai lên hạng, dưới 6 người không ai xuống hạng vì thứ hạng")
    void tinyCohortsOnlyMoveByInactivity() {
        List<Outcome> pair = settle(LeagueTier.SILVER, cohort(2));
        List<Outcome> five = settle(LeagueTier.SILVER, cohort(5));

        assertEquals(2, count(pair, Result.STAY));
        assertEquals(1, count(five, Result.PROMOTED));
        assertEquals(0, count(five, Result.DEMOTED));
    }

    @Test
    @DisplayName("Hai vùng lên và xuống hạng không bao giờ chồng nhau, với mọi cỡ nhóm")
    void zonesNeverOverlap() {
        for (LeagueTier tier : LeagueTier.values()) {
            for (int size = 0; size <= 120; size++) {
                int promote = LeagueSettlement.promoteSlots(tier, size, PROMOTE_MAX);
                int demote = LeagueSettlement.demoteSlots(tier, size, DEMOTE_MAX);
                assertTrue(promote + demote <= size, "tier=" + tier + " size=" + size);
            }
        }
    }

    @Test
    @DisplayName("Hạng (rank) lưu theo thứ tự đầu vào, bắt đầu từ 1, và mang theo XP")
    void ranksFollowInputOrder() {
        List<Outcome> outcomes = settle(LeagueTier.SILVER, cohort(3));

        assertEquals(List.of(1, 2, 3), outcomes.stream().map(Outcome::rank).toList());
        assertEquals(1000L, outcomes.getFirst().xp());
    }

    @Test
    @DisplayName("Nhóm rỗng không có kết quả")
    void emptyCohort() {
        assertTrue(settle(LeagueTier.SILVER, List.of()).isEmpty());
    }
}
