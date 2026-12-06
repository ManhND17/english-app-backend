package com.example.english_app.service.adaptive.roadmap;

import com.example.english_app.config.AdaptiveRoadmapProperties;
import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapModuleDay;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.ToDoubleFunction;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;

class RoadmapDayPlannerTest {

    private static final ToDoubleFunction<String> MINUTES = new AdaptiveRoadmapProperties()::minutesPerItem;

    @Test
    void twelvePhonemesGiveOneOrTwoNamedPhonemesEveryDay() {
        List<RoadmapModuleDay> days = RoadmapDayPlanner.plan("IPA_PRONUNCIATION", ids(12), 1.5, new double[8]);

        assertThat(days).extracting(RoadmapModuleDay::getDayNumber).containsExactly(1, 2, 3, 4, 5, 6, 7);
        assertThat(days).allSatisfy(day -> assertThat(day.getContentItemIds()).hasSizeBetween(1, 2));
        assertThat(days).flatExtracting(RoadmapModuleDay::getContentItemIds).containsExactlyElementsOf(ids(12));
    }

    @Test
    void longerLessonsGoToTheirOwnDays() {
        assertThat(RoadmapDayPlanner.plan("GRAMMAR", ids(1), 7, new double[8]))
                .extracting(RoadmapModuleDay::getDayNumber).containsExactly(3);
        assertThat(RoadmapDayPlanner.plan("SPEAKING", ids(2), 8, new double[8]))
                .extracting(RoadmapModuleDay::getDayNumber).containsExactly(4, 5);
        assertThat(RoadmapDayPlanner.plan("READING", ids(1), 10, new double[8]))
                .extracting(RoadmapModuleDay::getDayNumber).containsExactly(6);
        assertThat(RoadmapDayPlanner.plan("LISTENING", ids(1), 10, new double[8]))
                .extracting(RoadmapModuleDay::getDayNumber).containsExactly(7);
    }

    @Test
    void daysOfAFullStageTakeAboutTheSameTime() {
        RoadmapMilestone stage = stage(
                module("VOCABULARY", ids(30), null),
                module("IPA_PRONUNCIATION", ids(12), null),
                module("SPEAKING", ids(2), null),
                module("READING", ids(1), null),
                module("LISTENING", ids(1), null),
                module("GRAMMAR", ids(1), null));

        assertThat(RoadmapDayPlanner.ensureDays(stage, MINUTES)).isTrue();

        double[] minutes = minutesPerDay(stage);
        double lightest = Double.MAX_VALUE;
        double heaviest = 0;
        for (int day = 1; day <= 7; day++) {
            lightest = Math.min(lightest, minutes[day]);
            heaviest = Math.max(heaviest, minutes[day]);
        }
        assertThat(heaviest - lightest).isLessThanOrEqualTo(5);
        List<RoadmapModuleDay> words = stage.getModules().getFirst().getDays();
        assertThat(words).flatExtracting(RoadmapModuleDay::getContentItemIds).containsExactlyElementsOf(ids(30));
        assertThat(words).allSatisfy(day -> {
            assertThat(day.getDayNumber()).isBetween(1, 5);
            assertThat(day.getContentItemIds()).hasSizeLessThanOrEqualTo(12);
        });
    }

    @Test
    void wordsGoToTheDaysWithoutALongerLesson() {
        RoadmapMilestone stage = stage(module("VOCABULARY", ids(12), null), module("GRAMMAR", ids(1), null));

        RoadmapDayPlanner.ensureDays(stage, MINUTES);

        assertThat(stage.getModules().getFirst().getDays()).extracting(RoadmapModuleDay::getDayNumber)
                .containsExactly(1, 2, 4, 5);
    }

    @Test
    void fewWordsStartOnTheFirstDays() {
        assertThat(RoadmapDayPlanner.plan("VOCABULARY", ids(3), 0.5, new double[8]))
                .extracting(RoadmapModuleDay::getDayNumber).containsExactly(1, 2, 3);
    }

    @Test
    void keepsValidDaysAndReplansDaysThatNoLongerMatchTheContent() {
        RoadmapModule planned = module("VOCABULARY", ids(2), List.of(
                RoadmapModuleDay.builder().dayNumber(2).contentItemIds(List.of(1L, 2L)).build()));
        RoadmapModule stale = module("VOCABULARY", ids(3), List.of(
                RoadmapModuleDay.builder().dayNumber(1).contentItemIds(List.of(1L, 9L)).build()));
        RoadmapMilestone stage = stage(planned, stale);

        assertThat(RoadmapDayPlanner.ensureDays(stage, MINUTES)).isTrue();

        assertThat(planned.getDays()).extracting(RoadmapModuleDay::getDayNumber).containsExactly(2);
        assertThat(stale.getDays()).flatExtracting(RoadmapModuleDay::getContentItemIds).containsExactly(1L, 2L, 3L);
        assertThat(stale.getDays()).extracting(RoadmapModuleDay::getDayNumber).doesNotContain(2);
        assertThat(RoadmapDayPlanner.ensureDays(stage, MINUTES)).isFalse();
    }

    private static double[] minutesPerDay(RoadmapMilestone stage) {
        double[] minutes = new double[8];
        for (RoadmapModule module : stage.getModules()) {
            for (RoadmapModuleDay day : module.getDays()) {
                minutes[day.getDayNumber()] += MINUTES.applyAsDouble(module.getType()) * day.getContentItemIds().size();
            }
        }
        return minutes;
    }

    private static List<Long> ids(int count) {
        return LongStream.rangeClosed(1, count).boxed().toList();
    }

    private static RoadmapMilestone stage(RoadmapModule... modules) {
        return RoadmapMilestone.builder().weekNumber(1).modules(List.of(modules)).build();
    }

    private static RoadmapModule module(String type, List<Long> ids, List<RoadmapModuleDay> days) {
        return RoadmapModule.builder().type(type).moduleKey(type + ":1").contentItemIds(ids)
                .itemCount(ids.size()).days(days).build();
    }
}
