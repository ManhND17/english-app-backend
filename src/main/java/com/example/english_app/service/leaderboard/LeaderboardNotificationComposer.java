package com.example.english_app.service.leaderboard;

import com.example.english_app.entity.enums.LeaderboardMetric;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Picks the one thing worth telling a student about their ranking today, or nothing. Messages never name other
 * learners: names on the leaderboard are masked for strangers, so a push must not undo that.
 */
@Component
public class LeaderboardNotificationComposer {

    /** Declaration order is the priority: the earliest applicable kind wins. */
    public enum Kind { DROPPED, CLIMBED, NEAR_PASS, PODIUM, TOP_TEN }

    public record Message(Kind kind, String title, String body) {
    }

    static final int MOVEMENT_THRESHOLD = 3;
    static final int TOP_TEN = 10;
    static final int PODIUM_SIZE = 3;
    private static final long MIN_NEAR_GAP = 10;
    private static final double NEAR_GAP_SHARE = 0.2;

    /**
     * @param scopeName course name for a course ranking, null for the global one
     * @param locale user locale such as "vi" or "en"; anything not English is sent in Vietnamese
     */
    public Optional<Message> compose(LeaderboardStanding standing, LeaderboardMetric metric, String scopeName,
                                     String locale) {
        if (standing.score() <= 0) {
            return Optional.empty();
        }
        boolean english = locale != null && locale.toLowerCase().startsWith("en");
        Texts texts = english ? Texts.EN : Texts.VI;
        String where = scopeName == null ? texts.thisWeek : texts.inCourse.formatted(scopeName);
        String unit = metric == LeaderboardMetric.XP ? "XP" : texts.minutes;
        int rank = standing.rank();
        int total = standing.total();

        Integer previous = standing.previousRank();
        if (previous != null && rank - previous >= MOVEMENT_THRESHOLD) {
            return message(Kind.DROPPED, texts.droppedTitle, texts.dropped.formatted(rank - previous, rank, total, where));
        }
        if (previous != null && previous - rank >= MOVEMENT_THRESHOLD) {
            return message(Kind.CLIMBED, texts.climbedTitle, texts.climbed.formatted(previous - rank, rank, total, where));
        }
        Long gap = standing.gapToNext();
        if (gap != null && gap > 0 && gap <= Math.max(MIN_NEAR_GAP, Math.round(standing.score() * NEAR_GAP_SHARE))) {
            return message(Kind.NEAR_PASS, texts.nearTitle, texts.near.formatted(gap, unit, standing.nextRank(), where));
        }
        if (rank <= PODIUM_SIZE && total >= PODIUM_SIZE) {
            return message(Kind.PODIUM, texts.podiumTitle, texts.podium.formatted(rank, where));
        }
        if (rank <= TOP_TEN && total > TOP_TEN) {
            return message(Kind.TOP_TEN, texts.topTenTitle, texts.topTen.formatted(rank, total, where));
        }
        return Optional.empty();
    }

    private static Optional<Message> message(Kind kind, String title, String body) {
        return Optional.of(new Message(kind, title, body));
    }

    private record Texts(String thisWeek, String inCourse, String minutes,
                         String droppedTitle, String dropped, String climbedTitle, String climbed,
                         String nearTitle, String near, String podiumTitle, String podium,
                         String topTenTitle, String topTen) {

        static final Texts VI = new Texts(
                "tuần này", "trong khóa \"%s\"", "phút",
                "Bạn vừa bị vượt qua",
                "Bạn tụt %d hạng, hiện đứng thứ %d/%d %s. Học thêm một chút để lấy lại vị trí nhé!",
                "Bạn đang lên hạng 🚀",
                "Bạn tăng %d hạng, hiện đứng thứ %d/%d %s. Cố lên nào!",
                "Sắp vượt được rồi!",
                "Còn %d %s nữa là bạn lên hạng %d %s.",
                "Bạn đang trên bục vinh quang 🏆",
                "Bạn đang giữ hạng %d %s. Giữ vững phong độ nhé!",
                "Bạn nằm trong top 10!",
                "Bạn đang đứng thứ %d/%d %s.");

        static final Texts EN = new Texts(
                "this week", "in \"%s\"", "minutes",
                "You were just overtaken",
                "You dropped %d places and are now %d of %d %s. A little more study wins it back!",
                "You're climbing 🚀",
                "You moved up %d places and are now %d of %d %s. Keep going!",
                "Almost there!",
                "Only %d %s to reach rank %d %s.",
                "You're on the podium 🏆",
                "You're holding rank %d %s. Keep it up!",
                "You're in the top 10!",
                "You're %d of %d %s.");
    }
}
