package com.example.english_app.service.adaptive.roadmap;

import com.example.english_app.dto.response.roadmap.RoadmapProgressResponse;
import com.example.english_app.dto.response.roadmap.RoadmapResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The roadmap as the learner's app sees it: stages and modules with their progress. The study days of a stage only
 * decide what Today Plan offers, so they are cut from a copy and the roadmap that Today Plan and the admin web read
 * keeps them.
 */
@Component
@RequiredArgsConstructor
public class RoadmapLearnerView {

    private final ObjectMapper objectMapper;

    public RoadmapProgressResponse of(RoadmapProgressResponse progress) {
        return copyWithoutDays(progress, RoadmapProgressResponse.class);
    }

    public RoadmapResponse of(RoadmapResponse roadmap) {
        return copyWithoutDays(roadmap, RoadmapResponse.class);
    }

    private <T> T copyWithoutDays(T roadmap, Class<T> type) {
        ObjectNode tree = objectMapper.valueToTree(roadmap);
        tree.remove("currentDay");
        for (JsonNode stage : tree.path("milestones")) {
            ObjectNode stageNode = (ObjectNode) stage;
            stageNode.remove("currentDay");
            stageNode.remove("days");
            for (JsonNode module : stageNode.path("modules")) {
                ((ObjectNode) module).remove("days");
            }
        }
        try {
            return objectMapper.treeToValue(tree, type);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot copy the roadmap without its study days", exception);
        }
    }
}
