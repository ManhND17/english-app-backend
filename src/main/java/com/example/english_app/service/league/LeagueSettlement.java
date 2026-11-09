package com.example.english_app.service.league;

import com.example.english_app.entity.enums.LeagueTier;

import java.util.ArrayList;
import java.util.List;

/** What happens to each member of a cohort when its week ends. Pure rules, no I/O. */
public final class LeagueSettlement {

    public enum Result { PROMOTED, DEMOTED, STAY }

    public record Member(long userId, long xp) {
    }

    public record Outcome(long userId, int rank, long xp, Result result, LeagueTier newTier) {
    }

    private LeagueSettlement() {
    }

    /** A third of the cohort at most, capped; cohorts under three people promote nobody. */
    public static int promoteSlots(LeagueTier tier, int size, int promoteMax) {
        return tier.isTop() ? 0 : Math.min(promoteMax, size / 3);
    }

    /** A sixth of the cohort at most, capped, so the two zones can never overlap. */
    public static int demoteSlots(LeagueTier tier, int size, int demoteMax) {
        return tier.isBottom() ? 0 : Math.min(demoteMax, size / 6);
    }

    /**
     * @param ordered members best first (position 1 is index 0)
     * Rules, in this order for each member:
     * no XP at all means demotion (inactivity), except at the bottom tier where there is nowhere to fall;
     * a place in the promotion zone with at least {@code minXpToPromote} XP is promotion;
     * a place in the demotion zone is demotion; everyone else stays.
     */
    public static List<Outcome> settle(LeagueTier tier, List<Member> ordered, int promoteMax, int demoteMax,
                                       int minXpToPromote) {
        int size = ordered.size();
        int promote = promoteSlots(tier, size, promoteMax);
        int demote = demoteSlots(tier, size, demoteMax);
        List<Outcome> outcomes = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            Member member = ordered.get(i);
            Result result;
            if (member.xp() <= 0) {
                result = tier.isBottom() ? Result.STAY : Result.DEMOTED;
            } else if (i < promote && member.xp() >= minXpToPromote) {
                result = Result.PROMOTED;
            } else if (i >= size - demote && !tier.isBottom()) {
                result = Result.DEMOTED;
            } else {
                result = Result.STAY;
            }
            LeagueTier next = switch (result) {
                case PROMOTED -> tier.up();
                case DEMOTED -> tier.down();
                case STAY -> tier;
            };
            outcomes.add(new Outcome(member.userId(), i + 1, member.xp(), result, next));
        }
        return outcomes;
    }
}
