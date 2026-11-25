package com.example.english_app.service.assessment.cat;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.service.assessment.CatScoreCalculator.AbilityEstimate;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.EnumMap;
import java.util.Map;

/** The per-skill Bayesian estimates as stored on a session ({@code skill_estimates}) and sent in learning events. */
public final class AbilityJson {

    private AbilityJson() {
    }

    public static ObjectNode toJson(ObjectMapper mapper, Map<Skill, AbilityEstimate> abilities) {
        ObjectNode root = mapper.createObjectNode();
        abilities.forEach((skill, estimate) -> {
            ObjectNode node = root.putObject(skill.name());
            putInto(node, estimate);
            node.put("cefr", estimate.cefr().name()).put("boundaryMass", round(estimate.boundaryMass(), 4));
            ObjectNode probabilities = node.putObject("cefrProbabilities");
            estimate.cefrProbabilities().forEach((level, p) -> probabilities.put(level.name(), p));
        });
        return root;
    }

    /** Ability, its SD and the number of answers, added to a skill's node of a learning event. */
    public static void putInto(ObjectNode node, AbilityEstimate estimate) {
        node.put("ability", round(estimate.ability(), 2))
                .put("sd", round(estimate.sd(), 2))
                .put("answered", estimate.answered());
    }

    public static Map<Skill, AbilityEstimate> fromJson(JsonNode root) {
        Map<Skill, AbilityEstimate> abilities = new EnumMap<>(Skill.class);
        if (root == null || !root.isObject()) return abilities;
        root.fields().forEachRemaining(entry -> {
            Skill skill;
            try {
                skill = Skill.valueOf(entry.getKey());
            } catch (IllegalArgumentException unknown) {
                return;
            }
            JsonNode node = entry.getValue();
            Map<CefrLevel, Double> probabilities = new EnumMap<>(CefrLevel.class);
            node.path("cefrProbabilities").fields()
                    .forEachRemaining(p -> probabilities.put(CefrLevel.valueOf(p.getKey()), p.getValue().asDouble()));
            abilities.put(skill, new AbilityEstimate(node.path("ability").asDouble(), node.path("sd").asDouble(),
                    CefrLevel.valueOf(node.path("cefr").asText("A2")), probabilities, node.path("answered").asInt(),
                    node.path("boundaryMass").asDouble()));
        });
        return abilities;
    }

    private static double round(double value, int digits) {
        double scale = Math.pow(10, digits);
        return Math.round(value * scale) / scale;
    }
}
