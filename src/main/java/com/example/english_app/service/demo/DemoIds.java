package com.example.english_app.service.demo;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * Hands out ids drawn from the tables' own sequences in blocks, so rows that point at each other (a learning event
 * naming its attempt, a turn its session) can be built in memory and inserted in batches.
 */
final class DemoIds {

    static final String ATTEMPTS = "skill_exercise_attempts_id_seq";
    static final String PRONUNCIATION_LOGS = "pronunciation_practice_logs_id_seq";
    static final String SPEAKING_SESSIONS = "speaking_sessions_id_seq";
    static final String SPEAKING_TURNS = "speaking_turns_id_seq";

    private static final int BLOCK = 1000;

    private final DemoSeedStore store;
    private final Map<String, Deque<Long>> blocks = new HashMap<>();

    DemoIds(DemoSeedStore store) {
        this.store = store;
    }

    long next(String sequence) {
        Deque<Long> block = blocks.computeIfAbsent(sequence, key -> new ArrayDeque<>());
        if (block.isEmpty()) block.addAll(store.nextIds(sequence, BLOCK));
        return block.pop();
    }
}
