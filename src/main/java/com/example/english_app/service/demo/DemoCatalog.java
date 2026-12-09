package com.example.english_app.service.demo;

import com.example.english_app.entity.enums.CefrLevel;

import java.util.List;
import java.util.Map;

/** Published content a simulated learner can practise, read once per reseed. */
record DemoCatalog(
        Map<CefrLevel, List<Long>> vocabularyByLevel,
        Map<CefrLevel, List<Exercise>> exercisesByLevel,
        List<ExampleWord> exampleWords,
        Map<CefrLevel, List<Scenario>> scenariosByLevel) {

    record Item(long id, String type, String expectedAnswer, List<String> optionKeys) {
    }

    record Exercise(long id, String skill, CefrLevel level, int version, String title, Integer topicId,
                    Integer grammarPointId, List<Item> items) {
    }

    record ExampleWord(long id, int phonemeId, String word) {
    }

    record Scenario(int id, CefrLevel level, String titleEn, String snapshotJson, String goal, List<String> hints,
                    String aiRoleName) {
    }

    /** Content at the learner's level, falling back to the nearest level that has any. */
    static <T> List<T> near(Map<CefrLevel, List<T>> byLevel, CefrLevel level) {
        for (int distance = 0; distance < CefrLevel.values().length; distance++) {
            for (int sign : new int[]{-1, 1}) {
                int index = level.ordinal() + sign * distance;
                if (index < 0 || index >= CefrLevel.values().length) continue;
                List<T> values = byLevel.get(CefrLevel.values()[index]);
                if (values != null && !values.isEmpty()) return values;
            }
        }
        return List.of();
    }
}
