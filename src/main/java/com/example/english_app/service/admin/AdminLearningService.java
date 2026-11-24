package com.example.english_app.service.admin;

import com.example.english_app.config.AdminDashboardProperties;
import com.example.english_app.dto.response.admin.AdminLearningResponse;
import com.example.english_app.dto.response.admin.AdminLearningResponse.ActivityStats;
import com.example.english_app.dto.response.admin.AdminLearningResponse.ExerciseScore;
import com.example.english_app.dto.response.admin.AdminLearningResponse.Exercises;
import com.example.english_app.dto.response.admin.AdminLearningResponse.Levels;
import com.example.english_app.dto.response.admin.AdminLearningResponse.Roadmap;
import com.example.english_app.dto.response.admin.AdminLearningResponse.SkillStats;
import com.example.english_app.dto.response.admin.AdminLearningResponse.Speaking;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.repository.admin.AdminLearningStore;
import com.example.english_app.repository.admin.AdminLearningStore.ExerciseTotals;
import com.example.english_app.repository.admin.AdminLearningStore.LevelPair;
import com.example.english_app.repository.admin.AdminLearningStore.RoadmapNow;
import com.example.english_app.repository.admin.AdminLearningStore.RoadmapPeriod;
import com.example.english_app.repository.admin.AdminLearningStore.SkillActivity;
import com.example.english_app.repository.admin.AdminLearningStore.SkillMastery;
import com.example.english_app.repository.admin.AdminLearningStore.SpeakingTotals;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminLearningService {

    private final AdminLearningStore store;
    private final AdminDashboardProperties properties;
    private final Clock clock;

    /** @throws com.example.english_app.exception.AppException INVALID_REQUEST for a range StatsRange rejects */
    @Transactional(readOnly = true)
    public AdminLearningResponse learning(LocalDate from, LocalDate to) {
        StatsRange range = StatsRange.resolve(from, to, LocalDate.now(clock), properties);
        LocalDateTime start = range.from().atStartOfDay();
        LocalDateTime end = range.to().plusDays(1).atStartOfDay();

        return new AdminLearningResponse(range.from(), range.to(),
                skills(store.skillActivity(start, end), store.skillMastery()),
                store.typeActivity(start, end).stream()
                        .map(row -> new ActivityStats(row.type(), row.events(), row.learners())).toList(),
                levels(store.levelPairs()),
                roadmap(store.roadmapNow(), store.roadmapPeriod(start, end)),
                speaking(store.speaking(start, end)),
                exercises(start, end));
    }

    static List<SkillStats> skills(List<SkillActivity> activity, List<SkillMastery> mastery) {
        Map<LearnerSkill, SkillActivity> activityBySkill = activity.stream()
                .collect(Collectors.toMap(SkillActivity::skill, Function.identity()));
        Map<LearnerSkill, SkillMastery> masteryBySkill = mastery.stream()
                .collect(Collectors.toMap(SkillMastery::skill, Function.identity()));
        List<SkillStats> skills = new ArrayList<>();
        for (LearnerSkill skill : LearnerSkill.values()) {
            SkillActivity a = activityBySkill.get(skill);
            SkillMastery m = masteryBySkill.get(skill);
            skills.add(new SkillStats(skill,
                    a != null ? a.events() : 0, a != null ? a.learners() : 0, a != null ? a.averageScore() : null,
                    m != null ? m.learners() : 0, m != null ? m.averageMastery() : null,
                    m != null ? m.improving() : 0, m != null ? m.declining() : 0));
        }
        return skills;
    }

    static Levels levels(List<LevelPair> pairs) {
        Map<CefrLevel, Long> placement = emptyLevels();
        Map<CefrLevel, Long> current = emptyLevels();
        long up = 0;
        long same = 0;
        long down = 0;
        for (LevelPair pair : pairs) {
            if (pair.placement() != null) {
                placement.merge(pair.placement(), pair.learners(), Long::sum);
            }
            if (pair.current() != null) {
                current.merge(pair.current(), pair.learners(), Long::sum);
            }
            if (pair.placement() != null && pair.current() != null) {
                int change = pair.current().compareTo(pair.placement());
                if (change > 0) {
                    up += pair.learners();
                } else if (change < 0) {
                    down += pair.learners();
                } else {
                    same += pair.learners();
                }
            }
        }
        return new Levels(placement, current, up + same + down, up, same, down);
    }

    private static Roadmap roadmap(RoadmapNow now, RoadmapPeriod period) {
        return new Roadmap(now.learners(), now.averageCompletion(), now.finished(), period.modulesCompleted(),
                period.learners(), period.roadmapsCompleted());
    }

    private static Speaking speaking(SpeakingTotals s) {
        return new Speaking(s.started(), s.completed(), s.evaluationFailed(), s.cancelled(), s.inProgress(),
                s.averageFluency(), s.averageIntonation(), s.averageTaskCompletion());
    }

    private Exercises exercises(LocalDateTime start, LocalDateTime end) {
        int threshold = properties.getLowExerciseScore();
        int minAttempts = Math.max(1, properties.getMinExerciseAttempts());
        int limit = Math.max(1, properties.getExerciseListSize());
        ExerciseTotals totals = store.exercises(start, end);
        return new Exercises(totals.published(), totals.neverAttempted(), totals.attempts(), totals.learners(),
                totals.averageScore(), threshold, minAttempts,
                exerciseScores(store.lowScoringExercises(start, end, minAttempts, threshold, limit)),
                exerciseScores(store.mostAttemptedExercises(start, end, limit)));
    }

    private static List<ExerciseScore> exerciseScores(List<AdminLearningStore.ExerciseScore> rows) {
        return rows.stream().map(row -> new ExerciseScore(row.exerciseId(), row.title(), row.skill(), row.level(),
                row.attempts(), row.averageScore())).toList();
    }

    private static Map<CefrLevel, Long> emptyLevels() {
        Map<CefrLevel, Long> levels = new EnumMap<>(CefrLevel.class);
        for (CefrLevel level : CefrLevel.values()) {
            levels.put(level, 0L);
        }
        return levels;
    }
}
