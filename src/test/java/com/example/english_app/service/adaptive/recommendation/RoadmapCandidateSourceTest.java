package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.config.AdaptiveRecommendationProperties;
import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapProgressResponse;
import com.example.english_app.entity.enums.LearningGoal;
import com.example.english_app.entity.enums.TodayPlanItemType;
import com.example.english_app.service.onboarding.GoalSurveyParser;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;

class RoadmapCandidateSourceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 5, 9, 0);

    private final RoadmapCandidateSource source =
            new RoadmapCandidateSource(new ObjectMapper(), new AdaptiveRecommendationProperties());

    @Test
    void largeVocabularyModuleGivesOnlyTodaysShare() {
        TodayPlanCandidate candidate = single(module("VOCABULARY", 30, 0));

        assertThat(candidate.type()).isEqualTo(TodayPlanItemType.ROADMAP_MODULE);
        assertThat(candidate.totalUnits()).isEqualTo(10);
        assertThat(candidate.completedUnits()).isZero();
        assertThat(candidate.estimatedMinutes()).isEqualTo(5);
        assertThat(candidate.sourceSnapshot().get("baselineDone").intValue()).isZero();
        assertThat(candidate.reasonParams().get("dailyUnits").intValue()).isEqualTo(10);
        assertThat(candidate.target().get("moduleKey").asText()).isEqualTo("VOCABULARY:5");
    }

    @Test
    void lastShareOfAModuleIsWhatRemains() {
        TodayPlanCandidate candidate = single(module("VOCABULARY", 30, 25));

        assertThat(candidate.totalUnits()).isEqualTo(5);
        assertThat(candidate.estimatedMinutes()).isEqualTo(3);
        assertThat(candidate.sourceSnapshot().get("baselineDone").intValue()).isEqualTo(25);
    }

    @Test
    void pronunciationModuleIsSplitIntoFewPhonemesADay() {
        TodayPlanCandidate candidate = single(module("IPA_PRONUNCIATION", 12, 0));

        assertThat(candidate.totalUnits()).isEqualTo(4);
        assertThat(candidate.estimatedMinutes()).isEqualTo(6);
    }

    @Test
    void singleExerciseModuleKeepsItsOneExercise() {
        TodayPlanCandidate candidate = single(module("READING", 1, 0));

        assertThat(candidate.totalUnits()).isEqualTo(1);
        assertThat(candidate.estimatedMinutes()).isEqualTo(10);
    }

    @Test
    void finishedModuleGivesNoCandidate() {
        assertThat(source.collect(context(module("VOCABULARY", 30, 30)))).isEmpty();
    }

    private TodayPlanCandidate single(RoadmapModule module) {
        List<TodayPlanCandidate> candidates = source.collect(context(module));
        assertThat(candidates).hasSize(1);
        return candidates.getFirst();
    }

    private static RoadmapModule module(String type, int total, int done) {
        List<Long> ids = LongStream.rangeClosed(1, total).boxed().toList();
        return RoadmapModule.builder()
                .type(type)
                .title(type + " module")
                .topicId((short) 5)
                .moduleKey(type + ":5")
                .contentItemIds(ids)
                .itemCount(total)
                .doneCount(done)
                .totalCount(total)
                .completed(done >= total)
                .build();
    }

    private static TodayPlanContext context(RoadmapModule module) {
        RoadmapProgressResponse progress = RoadmapProgressResponse.builder()
                .roadmapVersion(1)
                .currentWeek(1)
                .currentModuleKey(module.getModuleKey())
                .milestones(List.of(RoadmapMilestone.builder().weekNumber(1).modules(List.of(module)).build()))
                .build();
        return new TodayPlanContext(7L, NOW.toLocalDate(), NOW, null,
                new GoalSurveyParser.ParsedGoalSurvey(LearningGoal.GENERAL, List.of(), List.of(), 15),
                null, List.of(), null, progress);
    }
}
