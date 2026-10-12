package com.example.english_app.service.adaptive.progress;

import com.example.english_app.entity.adaptive.RoadmapModuleProgress;
import com.example.english_app.entity.adaptive.RoadmapVersion;
import com.example.english_app.entity.enums.RoadmapModuleStatus;
import com.example.english_app.repository.adaptive.RoadmapModuleProgressRepository;
import com.example.english_app.repository.adaptive.RoadmapVersionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Position in the current roadmap from the stored module progress. Cheap enough to call after every event,
 * unlike {@code RoadmapProgressService.recalculateAll}, and always in line with what that service last stored.
 */
@Component
@RequiredArgsConstructor
public class CurrentRoadmapReader {

    private final RoadmapVersionRepository versionRepository;
    private final RoadmapModuleProgressRepository progressRepository;

    /**
     * @param week      first week with an unfinished module, or the last week when everything is done
     * @param moduleKey first unfinished module, {@code null} when the roadmap is completed
     */
    public record Position(int roadmapVersion, Integer week, String moduleKey, int completedModules, int totalModules) {
    }

    public Optional<Position> read(Long studentId) {
        return versionRepository.findByStudentIdAndSupersededAtIsNull(studentId).stream()
                .max(Comparator.comparing(RoadmapVersion::getRoadmapVersion))
                .map(version -> position(version.getRoadmapVersion(), progressRepository
                        .findByStudentIdAndRoadmapVersionOrderByWeekNumberAscModuleIndexAsc(
                                studentId, version.getRoadmapVersion())));
    }

    static Position position(int roadmapVersion, List<RoadmapModuleProgress> modules) {
        Optional<RoadmapModuleProgress> next = modules.stream()
                .filter(module -> module.getStatus() != RoadmapModuleStatus.COMPLETED)
                .findFirst();
        int completed = (int) modules.stream()
                .filter(module -> module.getStatus() == RoadmapModuleStatus.COMPLETED)
                .count();
        Integer week = next.map(RoadmapModuleProgress::getWeekNumber)
                .orElse(modules.isEmpty() ? null : modules.getLast().getWeekNumber());
        return new Position(roadmapVersion, week, next.map(RoadmapModuleProgress::getModuleKey).orElse(null),
                completed, modules.size());
    }
}
