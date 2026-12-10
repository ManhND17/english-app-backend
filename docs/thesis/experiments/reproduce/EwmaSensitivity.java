package com.example.english_app.service.assessment.cat;

import com.example.english_app.repository.adaptive.ModelEvaluationStore.SkillScore;
import com.example.english_app.service.adaptive.evaluation.KalmanEvaluation;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;

public class EwmaSensitivity {
    static double rmse(List<SkillScore> rows, LocalDateTime cutoff, double alpha) {
        var estimates = new HashMap<Long,Double>();
        int n = 0;
        double sum = 0;
        for (var row : rows) {
            var before = estimates.get(row.studentId());
            if (before == null) {
                estimates.put(row.studentId(),row.score());
                continue;
            }
            double error = row.score()-before;
            if (!row.at().isBefore(cutoff)) { n++; sum += error*error; }
            estimates.put(row.studentId(),before+alpha*error);
        }
        return Math.sqrt(sum/n);
    }

    public static void main(String[] args) throws Exception {
        var out = Path.of(args[0]);
        System.setProperty("bench.out",out.toString());
        var fixture = new AdaptiveBenchTest();
        var cut = fixture.epoch.plusDays(64);
        var grid = new ArrayList<String>(List.of("skill,method,parameter,validation_rmse"));
        var result = new ArrayList<String>(List.of("skill,seed,alpha,q,ewma_rmse,kalman_rmse,n"));
        for (String skill : List.of("SPEAKING","PRONUNCIATION")) {
            double r = skill.equals("SPEAKING") ? 144 : 100;
            var dev = fixture.scores(71,skill);
            double alpha = 0, q = 0, best = Double.POSITIVE_INFINITY;
            for (double candidate : new double[]{.05,.10,.15,.20,.25,.30,.40}) {
                double loss = rmse(dev,cut,candidate);
                grid.add(skill+",EWMA,"+candidate+","+loss);
                if (loss<best) { best=loss;alpha=candidate; }
            }
            best = Double.POSITIVE_INFINITY;
            for (double candidate : new double[]{0,.25,.5,1,2,4,8}) {
                double loss = KalmanEvaluation.kalman(dev,cut,candidate,r,400).rmse();
                grid.add(skill+",Kalman,"+candidate+","+loss);
                if (loss<best) { best=loss;q=candidate; }
            }
            for (int seed : new int[]{601,709,809,907,1009}) {
                var test = fixture.scores(seed,skill);
                if (Math.abs(rmse(test,cut,.20)-KalmanEvaluation.movingAverage(test,cut).rmse())>1e-8)
                    throw new AssertionError("EWMA baseline differs from application");
                var model = KalmanEvaluation.kalman(test,cut,q,r,400);
                result.add(skill+","+seed+","+alpha+","+q+","+rmse(test,cut,alpha)+","+model.rmse()+","+model.scores());
            }
        }
        Files.write(out.resolve("ewma-grid.csv"),grid);
        Files.write(out.resolve("ewma-independent.csv"),result);
    }
}
