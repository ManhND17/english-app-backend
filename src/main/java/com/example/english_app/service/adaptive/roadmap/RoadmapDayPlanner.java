package com.example.english_app.service.adaptive.roadmap;

import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapModuleDay;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/**
 * Spreads every stage over {@link #DAYS_PER_STAGE} days and stores the result in the roadmap. Phonemes are spread
 * evenly (one or two a day), longer lessons keep their fixed days, and words go to the lighter of days 1-5 so that
 * the days of a stage take about the same number of minutes.
 */
public final class RoadmapDayPlanner {

    public static final int DAYS_PER_STAGE = 7;

    /** A day takes at most this many times its even share of a module's words, so words stay spread out. */
    private static final int WORD_CAP_FACTOR = 2;

    private static final Map<String, int[]> WINDOWS = Map.of(
            RoadmapContentSnapshotService.VOCABULARY, new int[] {1, 5},
            RoadmapContentSnapshotService.IPA_PRONUNCIATION, new int[] {1, 7},
            RoadmapContentSnapshotService.GRAMMAR, new int[] {3, 3},
            RoadmapContentSnapshotService.SPEAKING, new int[] {4, 5},
            RoadmapContentSnapshotService.READING, new int[] {6, 6},
            RoadmapContentSnapshotService.LISTENING, new int[] {7, 7});

    private RoadmapDayPlanner() {
    }

    /**
     * Schedules the modules whose days are missing or no longer match their content, around the days already
     * scheduled; true when one changed.
     */
    public static boolean ensureDays(RoadmapMilestone milestone, ToDoubleFunction<String> minutesPerItem) {
        if (milestone.getModules() == null) return false;
        double[] load = new double[DAYS_PER_STAGE + 1];
        List<RoadmapModule> pending = new ArrayList<>();
        for (RoadmapModule module : milestone.getModules()) {
            if (hasValidDays(module)) {
                double minutes = minutesPerItem.applyAsDouble(module.getType());
                module.getDays().forEach(day -> load[day.getDayNumber()] += minutes * day.getContentItemIds().size());
            } else {
                pending.add(module);
            }
        }
        pending.sort(Comparator.comparingInt(module -> phase(module.getType())));
        for (RoadmapModule module : pending) {
            module.setDays(plan(module.getType(), module.getContentItemIds(),
                    minutesPerItem.applyAsDouble(module.getType()), load));
        }
        return !pending.isEmpty();
    }

    static List<RoadmapModuleDay> plan(String type, List<Long> contentItemIds, double itemMinutes, double[] load) {
        int[] window = WINDOWS.getOrDefault(type, new int[] {1, DAYS_PER_STAGE});
        int span = window[1] - window[0] + 1;
        int count = contentItemIds.size();
        int[] perDay = new int[DAYS_PER_STAGE + 1];
        if (RoadmapContentSnapshotService.IPA_PRONUNCIATION.equals(type)) {
            for (int index = 0; index < count; index++) {
                int day = window[0] + index * span / count;
                perDay[day]++;
                load[day] += itemMinutes;
            }
        } else {
            int evenShare = (count + span - 1) / span;
            int cap = RoadmapContentSnapshotService.VOCABULARY.equals(type) ? evenShare * WORD_CAP_FACTOR : evenShare;
            for (int index = 0; index < count; index++) {
                int day = lightestDay(load, perDay, window, cap);
                perDay[day]++;
                load[day] += itemMinutes;
            }
        }
        List<RoadmapModuleDay> days = new ArrayList<>();
        int next = 0;
        for (int day = 1; day <= DAYS_PER_STAGE; day++) {
            if (perDay[day] == 0) continue;
            days.add(RoadmapModuleDay.builder()
                    .dayNumber(day)
                    .contentItemIds(List.copyOf(contentItemIds.subList(next, next + perDay[day])))
                    .build());
            next += perDay[day];
        }
        return days;
    }

    private static int lightestDay(double[] load, int[] perDay, int[] window, int cap) {
        int best = -1;
        for (int day = window[0]; day <= window[1]; day++) {
            if (perDay[day] >= cap) continue;
            if (best < 0 || load[day] < load[best]) best = day;
        }
        return best;
    }

    /** Phonemes first (fixed spread), then the fixed-day lessons, then words fill what is left light. */
    private static int phase(String type) {
        return switch (type) {
            case RoadmapContentSnapshotService.IPA_PRONUNCIATION -> 0;
            case RoadmapContentSnapshotService.VOCABULARY -> 2;
            default -> 1;
        };
    }

    private static boolean hasValidDays(RoadmapModule module) {
        List<Long> contentIds = module.getContentItemIds();
        if (module.getDays() == null || contentIds == null || contentIds.isEmpty()) return false;
        Set<Long> scheduled = new HashSet<>();
        Set<Integer> dayNumbers = new HashSet<>();
        for (RoadmapModuleDay day : module.getDays()) {
            if (day == null || day.getDayNumber() < 1 || day.getDayNumber() > DAYS_PER_STAGE
                    || !dayNumbers.add(day.getDayNumber())
                    || day.getContentItemIds() == null || day.getContentItemIds().isEmpty()) {
                return false;
            }
            for (Long id : day.getContentItemIds()) {
                if (id == null || !scheduled.add(id)) return false;
            }
        }
        return scheduled.equals(new HashSet<>(contentIds));
    }
}
