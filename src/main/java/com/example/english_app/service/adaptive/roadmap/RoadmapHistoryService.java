package com.example.english_app.service.adaptive.roadmap;

import com.example.english_app.dto.response.roadmap.RoadmapResponse;
import com.example.english_app.dto.response.roadmap.RoadmapVersionDetailResponse;
import com.example.english_app.dto.response.roadmap.RoadmapVersionModuleResponse;
import com.example.english_app.dto.response.roadmap.RoadmapVersionSummaryResponse;
import com.example.english_app.entity.adaptive.RoadmapModuleProgress;
import com.example.english_app.entity.adaptive.RoadmapVersion;
import com.example.english_app.entity.enums.RoadmapModuleStatus;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.RoadmapModuleProgressRepository;
import com.example.english_app.repository.adaptive.RoadmapVersionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Read side of the roadmap history: every generated roadmap with the progress stored for it. */
@Service
@RequiredArgsConstructor
public class RoadmapHistoryService {

    private final RoadmapVersionRepository versionRepository;
    private final RoadmapModuleProgressRepository progressRepository;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public List<RoadmapVersionSummaryResponse> history(Long studentId) {
        Map<Integer, List<RoadmapModuleProgress>> progressByVersion = progressRepository.findByStudentId(studentId)
                .stream()
                .collect(Collectors.groupingBy(RoadmapModuleProgress::getRoadmapVersion));
        return versionRepository.findByStudentIdOrderByRoadmapVersionDesc(studentId).stream()
                .map(version -> summary(version,
                        progressByVersion.getOrDefault(version.getRoadmapVersion(), List.of())))
                .toList();
    }

    @Transactional(readOnly = true)
    public RoadmapVersionDetailResponse version(Long studentId, int roadmapVersion) {
        RoadmapVersion version = versionRepository.findByStudentIdAndRoadmapVersion(studentId, roadmapVersion)
                .orElseThrow(() -> ErrorCode.ROADMAP_NOT_GENERATED.toException());
        List<RoadmapModuleProgress> progress = progressRepository
                .findByStudentIdAndRoadmapVersionOrderByWeekNumberAscModuleIndexAsc(studentId, roadmapVersion);
        return RoadmapVersionDetailResponse.builder()
                .summary(summary(version, progress))
                .roadmap(parse(version.getRoadmapJson()))
                .modules(progress.stream().map(this::module).toList())
                .build();
    }

    private RoadmapVersionSummaryResponse summary(RoadmapVersion version, List<RoadmapModuleProgress> progress) {
        long done = progress.stream().mapToLong(module -> valueOrZero(module.getDoneCount())).sum();
        long total = progress.stream().mapToLong(module -> valueOrZero(module.getTotalCount())).sum();
        int completed = (int) progress.stream()
                .filter(module -> module.getStatus() == RoadmapModuleStatus.COMPLETED)
                .count();
        return RoadmapVersionSummaryResponse.builder()
                .version(version.getRoadmapVersion())
                .cefrLevel(version.getCefrLevel())
                .generatedAt(version.getGeneratedAt())
                .supersededAt(version.getSupersededAt())
                .current(version.getSupersededAt() == null)
                .completedModules(completed)
                .totalModules(progress.size())
                .progressPercent(total == 0
                        ? BigDecimal.ZERO.setScale(2)
                        : BigDecimal.valueOf(done * 100.0 / total).setScale(2, RoundingMode.HALF_UP))
                .build();
    }

    private RoadmapVersionModuleResponse module(RoadmapModuleProgress progress) {
        return RoadmapVersionModuleResponse.builder()
                .weekNumber(progress.getWeekNumber())
                .moduleKey(progress.getModuleKey())
                .moduleType(progress.getModuleType())
                .doneCount(valueOrZero(progress.getDoneCount()))
                .totalCount(valueOrZero(progress.getTotalCount()))
                .status(progress.getStatus() == null ? null : progress.getStatus().name())
                .build();
    }

    private RoadmapResponse parse(String json) {
        try {
            return objectMapper.readValue(json, RoadmapResponse.class);
        } catch (Exception exception) {
            throw new IllegalStateException("Stored roadmap cannot be read", exception);
        }
    }

    private static int valueOrZero(Integer value) {
        return value == null ? 0 : value;
    }
}
