package com.example.english_app.service.adaptive.roadmap;

import com.example.english_app.entity.adaptive.RoadmapModuleProgress;
import com.example.english_app.entity.adaptive.RoadmapVersion;
import com.example.english_app.entity.enums.RoadmapModuleStatus;
import com.example.english_app.exception.AppException;
import com.example.english_app.repository.adaptive.RoadmapModuleProgressRepository;
import com.example.english_app.repository.adaptive.RoadmapVersionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RoadmapHistoryServiceTest {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 10, 1, 9, 0);

    private final RoadmapVersionRepository versions = mock(RoadmapVersionRepository.class);
    private final RoadmapModuleProgressRepository progress = mock(RoadmapModuleProgressRepository.class);
    private final RoadmapHistoryService service =
            new RoadmapHistoryService(versions, progress, new ObjectMapper().findAndRegisterModules());

    @Test
    void historyMarksOnlyTheUnsupersededRoadmapAsCurrent() {
        when(versions.findByStudentIdOrderByRoadmapVersionDesc(7L)).thenReturn(List.of(
                version(2, "B1", T0.plusDays(5), null),
                version(1, "A2", T0, T0.plusDays(5))));
        when(progress.findByStudentId(7L)).thenReturn(List.of(
                module(1, 10, 10, RoadmapModuleStatus.COMPLETED),
                module(1, 5, 30, RoadmapModuleStatus.IN_PROGRESS)));

        var history = service.history(7L);

        assertThat(history).extracting(row -> row.getVersion() + ":" + row.isCurrent())
                .containsExactly("2:true", "1:false");
        assertThat(history.get(1).getProgressPercent()).isEqualByComparingTo("37.50");
        assertThat(history.get(1).getCompletedModules()).isEqualTo(1);
        assertThat(history.get(1).getTotalModules()).isEqualTo(2);
        assertThat(history.get(0).getTotalModules()).isZero();
    }

    @Test
    void detailReturnsTheStoredRoadmap() {
        RoadmapVersion stored = version(1, "A2", T0, T0.plusDays(5));
        stored.setRoadmapJson("{\"totalWeeks\":3}");
        when(versions.findByStudentIdAndRoadmapVersion(7L, 1)).thenReturn(Optional.of(stored));
        when(progress.findByStudentIdAndRoadmapVersionOrderByWeekNumberAscModuleIndexAsc(7L, 1)).thenReturn(List.of());

        var detail = service.version(7L, 1);

        assertThat(detail.getRoadmap().getTotalWeeks()).isEqualTo(3);
        assertThat(detail.getSummary().isCurrent()).isFalse();
    }

    @Test
    void unknownVersionIsNotFound() {
        when(versions.findByStudentIdAndRoadmapVersion(7L, 9)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.version(7L, 9)).isInstanceOf(AppException.class);
    }

    private RoadmapVersion version(int number, String cefr, LocalDateTime generatedAt, LocalDateTime supersededAt) {
        return RoadmapVersion.builder().studentId(7L).roadmapVersion(number).cefrLevel(cefr)
                .generatedAt(generatedAt).supersededAt(supersededAt).build();
    }

    private RoadmapModuleProgress module(int version, int done, int total, RoadmapModuleStatus status) {
        return RoadmapModuleProgress.builder().studentId(7L).roadmapVersion(version)
                .doneCount(done).totalCount(total).status(status).build();
    }
}
