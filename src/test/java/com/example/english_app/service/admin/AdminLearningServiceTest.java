package com.example.english_app.service.admin;

import com.example.english_app.config.AdminDashboardProperties;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.admin.AdminLearningResponse;
import com.example.english_app.dto.response.admin.AdminLearningResponse.Levels;
import com.example.english_app.dto.response.admin.AdminLearningResponse.SkillStats;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.exception.AppException;
import com.example.english_app.repository.admin.AdminLearningStore;
import com.example.english_app.repository.admin.AdminLearningStore.ExerciseTotals;
import com.example.english_app.repository.admin.AdminLearningStore.LevelPair;
import com.example.english_app.repository.admin.AdminLearningStore.RoadmapNow;
import com.example.english_app.repository.admin.AdminLearningStore.RoadmapPeriod;
import com.example.english_app.repository.admin.AdminLearningStore.SkillActivity;
import com.example.english_app.repository.admin.AdminLearningStore.SkillMastery;
import com.example.english_app.repository.admin.AdminLearningStore.SpeakingTotals;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminLearningServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 24);

    private final AdminLearningStore store = mock(AdminLearningStore.class);
    private final AdminDashboardProperties properties = new AdminDashboardProperties();
    private final AdminLearningService service = new AdminLearningService(store, properties, Clock.fixed(
            ZonedDateTime.of(TODAY.atTime(9, 0), AppTimeZone.ZONE).toInstant(), AppTimeZone.ZONE));

    @Test
    void everySkillIsListedEvenWithoutActivityOrMastery() {
        List<SkillStats> skills = AdminLearningService.skills(
                List.of(new SkillActivity(LearnerSkill.READING, 12, 4, 71)),
                List.of(new SkillMastery(LearnerSkill.READING, 9, 64, 3, 1),
                        new SkillMastery(LearnerSkill.GRAMMAR, 2, 40, 0, 2)));

        assertThat(skills).extracting(SkillStats::skill).containsExactly(LearnerSkill.values());
        SkillStats reading = skills.stream().filter(s -> s.skill() == LearnerSkill.READING).findFirst().orElseThrow();
        assertThat(reading.events()).isEqualTo(12);
        assertThat(reading.averageScore()).isEqualTo(71);
        assertThat(reading.averageMastery()).isEqualTo(64);
        assertThat(reading.improving()).isEqualTo(3);
        SkillStats speaking = skills.stream().filter(s -> s.skill() == LearnerSkill.SPEAKING).findFirst().orElseThrow();
        assertThat(speaking.events()).isZero();
        assertThat(speaking.averageScore()).isNull();
        assertThat(speaking.averageMastery()).isNull();
    }

    @Test
    void levelsCompareThePlacementWithTheCurrentLevelInCefrOrder() {
        Levels levels = AdminLearningService.levels(List.of(
                new LevelPair(CefrLevel.A2, CefrLevel.B1, 5),
                new LevelPair(CefrLevel.B1, CefrLevel.B1, 3),
                new LevelPair(CefrLevel.C1, CefrLevel.B2, 1),
                new LevelPair(CefrLevel.A1, null, 4),
                new LevelPair(null, CefrLevel.A2, 2)));

        assertThat(levels.placement()).containsEntry(CefrLevel.A1, 4L).containsEntry(CefrLevel.A2, 5L)
                .containsEntry(CefrLevel.B1, 3L).containsEntry(CefrLevel.C1, 1L).containsEntry(CefrLevel.C2, 0L);
        assertThat(levels.current()).containsEntry(CefrLevel.B1, 8L).containsEntry(CefrLevel.A2, 2L)
                .containsEntry(CefrLevel.B2, 1L);
        assertThat(levels.compared()).isEqualTo(9);
        assertThat(levels.movedUp()).isEqualTo(5);
        assertThat(levels.unchanged()).isEqualTo(3);
        assertThat(levels.movedDown()).isEqualTo(1);
    }

    @Test
    void exerciseListsUseTheConfiguredThresholdsOverTheRange() {
        properties.setLowExerciseScore(40);
        properties.setMinExerciseAttempts(8);
        properties.setExerciseListSize(3);
        when(store.roadmapNow()).thenReturn(new RoadmapNow(0, null, 0));
        when(store.roadmapPeriod(any(), any())).thenReturn(new RoadmapPeriod(0, 0, 0));
        when(store.speaking(any(), any())).thenReturn(new SpeakingTotals(0, 0, 0, 0, 0, null, null, null));
        when(store.exercises(any(), any())).thenReturn(new ExerciseTotals(10, 2, 0, 0, null));
        LocalDate from = LocalDate.of(2026, 11, 1);

        AdminLearningResponse response = service.learning(from, TODAY);

        assertThat(response.exercises().lowScoreThreshold()).isEqualTo(40);
        assertThat(response.exercises().minAttempts()).isEqualTo(8);
        verify(store).lowScoringExercises(from.atStartOfDay(), TODAY.plusDays(1).atStartOfDay(), 8, 40, 3);
        verify(store).mostAttemptedExercises(from.atStartOfDay(), TODAY.plusDays(1).atStartOfDay(), 3);
    }

    @Test
    void rejectsARangeThatEndsBeforeItStarts() {
        assertThatThrownBy(() -> service.learning(TODAY, TODAY.minusDays(1))).isInstanceOf(AppException.class);
        verify(store, never()).exercises(any(), any());
        verify(store, never()).lowScoringExercises(any(), any(), anyInt(), anyInt(), anyInt());
    }
}
