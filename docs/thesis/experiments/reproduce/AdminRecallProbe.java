import com.example.english_app.config.*;
import com.example.english_app.repository.adaptive.ModelEvaluationStore;
import com.example.english_app.service.adaptive.evaluation.AdaptiveEvaluationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import java.nio.file.*;
import java.sql.*;
import java.time.LocalDate;
import java.util.Map;

/** Replay observed simulation events through the same SQL and service as the Admin calibration view. */
public class AdminRecallProbe {
    public static void main(String[] args) throws Exception {
        var scratch = Path.of(args[0]).resolve("cluster").toRealPath();
        var raw = Path.of(args[1]);
        try (var db = DriverManager.getConnection("jdbc:postgresql://127.0.0.1:58943/postgres","fixture","local-test");
             var sql = db.createStatement()) {
            try (var result = sql.executeQuery("SHOW data_directory")) {
                if (!result.next() || !Files.isSameFile(scratch,Path.of(result.getString(1))))
                    throw new IllegalStateException("Unrecognized test cluster");
            }
            db.setAutoCommit(false);
            sql.execute("CREATE TEMP TABLE vocabulary_review_words(id bigint, student_id bigint, vocabulary_id bigint, completed_at timestamp, rating text, recall_before float8, status_before text)");
            sql.execute("SET LOCAL search_path = pg_temp");
            int n = 0;
            try (var insert=db.prepareStatement("INSERT INTO pg_temp.vocabulary_review_words VALUES (?,?,?,?,?,?,?)");
                 var in=Files.newBufferedReader(raw.resolve("fsrs-events.csv"))) {
                in.readLine();
                String line;
                while ((line=in.readLine())!=null) {
                    var f=line.split(",");
                    if (!f[2].equals("FSRS"))continue;
                    insert.setInt(1,++n);
                    insert.setInt(2,Integer.parseInt(f[0]));
                    insert.setInt(3,Integer.parseInt(f[1]));
                    insert.setTimestamp(4,Timestamp.valueOf(LocalDate.of(2020,1,1).plusDays(Integer.parseInt(f[3])).atStartOfDay()));
                    insert.setString(5,Integer.parseInt(f[7])==1?"GOOD":"AGAIN");
                    insert.setDouble(6,Double.parseDouble(f[5]));
                    insert.setString(7,"REVIEW");
                    insert.addBatch();
                }
                insert.executeBatch();
            }
            var jdbc = new NamedParameterJdbcTemplate(new SingleConnectionDataSource(db,true));
            var service = new AdaptiveEvaluationService(new ModelEvaluationStore(jdbc),new AdaptiveEloProperties(),
                new AdaptiveKalmanProperties(),new AdaptiveReviewProperties(),new AdaptiveRecommendationProperties());
            var response = service.reviewCalibration(LocalDate.of(2020,1,1),LocalDate.of(2020,4,1));
            long total = response.fsrsCalibration().stream().mapToLong(x -> x.reviews()).sum();
            if (total!=n)throw new AssertionError("Coverage mismatch: "+total+" / "+n);
            new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(raw.resolve("admin-recall.json").toFile(),
                Map.of("simulated_reviews",n,"min_reviews",response.minReviews(),"ratings",response.ratings(),"fsrsCalibration",response.fsrsCalibration()));
            System.out.println("Admin recall calibration: "+n+" synthetic events, "+response.fsrsCalibration().size()+" observed bins");
            db.rollback();
        }
    }
}
