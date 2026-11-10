package com.example.english_app.service.league;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Splits the students of one tier into cohorts of nearly equal size, none above the target. */
public final class LeagueCohortPlanner {

    private LeagueCohortPlanner() {
    }

    /**
     * The shuffle is seeded (the week), so planning the same week twice gives the same groups, but nobody can
     * pick their cohort mates.
     */
    public static List<List<Long>> split(List<Long> userIds, int targetSize, long seed) {
        if (userIds.isEmpty()) {
            return List.of();
        }
        int cohorts = (int) Math.ceil(userIds.size() / (double) Math.max(1, targetSize));
        List<Long> shuffled = new ArrayList<>(userIds);
        Collections.shuffle(shuffled, new Random(seed));
        List<List<Long>> groups = new ArrayList<>(cohorts);
        for (int i = 0; i < cohorts; i++) {
            groups.add(new ArrayList<>());
        }
        for (int i = 0; i < shuffled.size(); i++) {
            groups.get(i % cohorts).add(shuffled.get(i));
        }
        return groups;
    }
}
