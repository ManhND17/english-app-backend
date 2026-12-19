package com.example.english_app.service.demo;

import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapModuleDay;
import com.example.english_app.dto.response.roadmap.RoadmapResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.service.adaptive.roadmap.RoadmapContentSnapshotService;
import com.example.english_app.service.demo.DemoCatalog.Exercise;
import com.example.english_app.service.demo.DemoCatalog.Scenario;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * A roadmap keeps the content ids it was made with; when an admin later deletes or unpublishes one, that lesson can
 * never be done and the roadmap never completes. This swaps such ids for unused published content of the same kind and
 * level, so a demo account can still reach the final test.
 */
final class DemoRoadmapRepair {

    private DemoRoadmapRepair() {
    }

    /** Modules whose content changed, edited in place. Phonemes are never swapped: their set is fixed. */
    static List<RoadmapModule> replaceUnavailable(RoadmapResponse roadmap, DemoCatalog catalog) {
        Set<Long> vocabulary = new HashSet<>();
        catalog.vocabularyByLevel().values().forEach(vocabulary::addAll);
        Map<Long, Exercise> exercises = new HashMap<>();
        catalog.exercisesByLevel().values().forEach(list -> list.stream()
                .filter(exercise -> !exercise.items().isEmpty()).forEach(e -> exercises.put(e.id(), e)));
        Map<Long, Scenario> scenarios = new HashMap<>();
        catalog.scenariosByLevel().values().forEach(list -> list.forEach(s -> scenarios.put((long) s.id(), s)));

        Map<String, Set<Long>> used = new HashMap<>();
        modules(roadmap).forEach(module -> used.computeIfAbsent(module.getType(), type -> new HashSet<>())
                .addAll(module.getContentItemIds()));
        Map<String, Map<Long, Long>> swaps = new HashMap<>();
        List<RoadmapModule> changed = new ArrayList<>();

        for (RoadmapModule module : modules(roadmap).toList()) {
            String type = module.getType();
            CefrLevel level = level(module, roadmap);
            Set<Long> taken = used.computeIfAbsent(type, key -> new HashSet<>());
            Map<Long, Long> swap = swaps.computeIfAbsent(type, key -> new HashMap<>());
            boolean moduleChanged = false;
            for (Long id : module.getContentItemIds()) {
                if (available(type, id, vocabulary, exercises, scenarios) || swap.containsKey(id)) {
                    moduleChanged |= swap.containsKey(id);
                    continue;
                }
                Long replacement = switch (type) {
                    case RoadmapContentSnapshotService.VOCABULARY -> pick(Stream.concat(
                            catalog.vocabularyByLevel().getOrDefault(level, List.of()).stream(),
                            vocabulary.stream().sorted()), taken);
                    case RoadmapContentSnapshotService.READING, RoadmapContentSnapshotService.LISTENING,
                         RoadmapContentSnapshotService.GRAMMAR -> pick(exercises.values().stream()
                            .filter(e -> e.skill().equals(type))
                            .sorted((a, b) -> Integer.compare(distance(a.level(), level), distance(b.level(), level)))
                            .map(Exercise::id), taken);
                    case RoadmapContentSnapshotService.SPEAKING -> pick(scenarios.values().stream()
                            .sorted((a, b) -> Integer.compare(distance(a.level(), level), distance(b.level(), level)))
                            .map(s -> (long) s.id()), taken);
                    default -> null;
                };
                if (replacement == null) continue;
                taken.add(replacement);
                swap.put(id, replacement);
                moduleChanged = true;
            }
            if (!moduleChanged) continue;
            module.setContentItemIds(swapped(module.getContentItemIds(), swap));
            if (module.getDays() != null) {
                for (RoadmapModuleDay day : module.getDays()) {
                    day.setContentItemIds(swapped(day.getContentItemIds(), swap));
                }
            }
            changed.add(module);
        }
        return changed;
    }

    private static boolean available(String type, Long id, Set<Long> vocabulary, Map<Long, Exercise> exercises,
                                     Map<Long, Scenario> scenarios) {
        return switch (type) {
            case RoadmapContentSnapshotService.VOCABULARY -> vocabulary.contains(id);
            case RoadmapContentSnapshotService.READING, RoadmapContentSnapshotService.LISTENING,
                 RoadmapContentSnapshotService.GRAMMAR -> exercises.containsKey(id);
            case RoadmapContentSnapshotService.SPEAKING -> scenarios.containsKey(id);
            default -> true;
        };
    }

    private static Long pick(Stream<Long> candidates, Set<Long> taken) {
        return candidates.filter(id -> !taken.contains(id)).findFirst().orElse(null);
    }

    private static List<Long> swapped(List<Long> ids, Map<Long, Long> swap) {
        return ids.stream().map(id -> swap.getOrDefault(id, id)).toList();
    }

    private static CefrLevel level(RoadmapModule module, RoadmapResponse roadmap) {
        String level = module.getCefrLevel() != null ? module.getCefrLevel() : roadmap.getCefrLevel();
        return level == null ? CefrLevel.A2 : CefrLevel.valueOf(level);
    }

    private static int distance(CefrLevel a, CefrLevel b) {
        return Math.abs(a.ordinal() - b.ordinal());
    }

    private static Stream<RoadmapModule> modules(RoadmapResponse roadmap) {
        return roadmap.getMilestones().stream().map(RoadmapMilestone::getModules).flatMap(List::stream)
                .filter(module -> module.getContentItemIds() != null);
    }
}
