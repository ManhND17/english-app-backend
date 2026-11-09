package com.example.english_app.service.league;

import com.example.english_app.entity.enums.LeagueTier;
import com.example.english_app.service.league.LeagueSettlement.Result;
import org.springframework.stereotype.Component;

/** Weekly league result notification text, Vietnamese by default and English for English-locale users. */
@Component
public class LeagueMessages {

    public record Message(String title, String body) {
    }

    public Message result(LeagueTier tier, Result result, int rank, long xp, String locale) {
        boolean english = locale != null && locale.toLowerCase().startsWith("en");
        LeagueTier next = switch (result) {
            case PROMOTED -> tier.up();
            case DEMOTED -> tier.down();
            case STAY -> tier;
        };
        String current = name(tier, english);
        String target = name(next, english);
        return switch (result) {
            case PROMOTED -> english
                    ? new Message("You moved up to " + target + " 🏆",
                    "Last week you finished %d with %d XP in %s and earned a promotion to %s. Good luck this week!"
                            .formatted(rank, xp, current, target))
                    : new Message("Bạn lên giải " + target + "! 🏆",
                    "Tuần qua bạn đứng thứ %d với %d XP ở giải %s và được thăng lên giải %s. Chúc may mắn tuần mới!"
                            .formatted(rank, xp, current, target));
            case DEMOTED -> english
                    ? new Message("You moved down to " + target,
                    "Last week you finished %d with %d XP in %s. Earn more XP to climb back to %s."
                            .formatted(rank, xp, current, current))
                    : new Message("Bạn xuống giải " + target,
                    "Tuần qua bạn đứng thứ %d với %d XP ở giải %s. Học thêm để quay lại giải %s nhé!"
                            .formatted(rank, xp, current, current));
            case STAY -> english
                    ? new Message("Last week's league result",
                    "You finished %d in %s with %d XP and stay in the same league.".formatted(rank, current, xp))
                    : new Message("Kết quả giải đấu tuần qua",
                    "Bạn đứng thứ %d ở giải %s với %d XP và giữ nguyên giải.".formatted(rank, current, xp));
        };
    }

    public static String name(LeagueTier tier, boolean english) {
        return switch (tier) {
            case BRONZE -> english ? "Bronze" : "Đồng";
            case SILVER -> english ? "Silver" : "Bạc";
            case GOLD -> english ? "Gold" : "Vàng";
            case SAPPHIRE -> english ? "Sapphire" : "Lam ngọc";
            case DIAMOND -> english ? "Diamond" : "Kim cương";
        };
    }
}
