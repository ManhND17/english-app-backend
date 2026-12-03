import com.example.english_app.config.AdaptiveFsrsProperties;
import com.example.english_app.service.adaptive.model.Fsrs;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.SplittableRandom;

/** Seven real review decisions per card, followed by the same delayed probe. */
public class MatchedReviews {
    public static void main(String[] args) throws Exception {
        var fsrs = new Fsrs(new AdaptiveFsrsProperties().getWeights(), .90, 3650);
        var epoch = LocalDateTime.of(2020, 1, 1, 0, 0);
        try (var writer = Files.newBufferedWriter(Path.of(args[0]))) {
            writer.write("seed,card,method,reviews,elapsed_days,probe_delay,probability,observed\n");
            for (int seed : new int[]{601,709,809,907,1009}) {
                for (int card = 0; card < 150; card++) {
                    long pair = seed * 100003L + card;
                    for (String method : new String[]{"FSRS","Fixed7","Fixed12"}) {
                        var rng = new SplittableRandom(pair);
                        double half = 5 + 15 * rng.nextDouble();
                        var state = fsrs.review(Fsrs.Card.NEW, 3, epoch);
                        int day = 0;
                        for (int review = 0; review < 7; review++) {
                            int gap = method.equals("FSRS") ? fsrs.intervalDays(state.stability())
                                    : method.equals("Fixed7") ? 7 : 12;
                            day += gap;
                            boolean recalled = rng.nextDouble() < Math.pow(.5, gap / half);
                            half = recalled ? Math.min(150, half * 1.45) : Math.max(4, half * .88);
                            state = fsrs.review(state, recalled ? 3 : 1, epoch.plusDays(day));
                        }
                        double p = Math.pow(.5, 14 / half);
                        int y = new SplittableRandom(~pair).nextDouble() < p ? 1 : 0;
                        writer.write(seed+","+card+","+method+",7,"+day+",14,"+p+","+y+"\n");
                    }
                }
            }
        }
    }
}
