package com.example.english_app.service.onboarding;

import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.service.adaptive.roadmap.RoadmapContentSnapshotService;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Text of a roadmap stage. V122 rewrites stored roadmaps with the same wording, so change both together.
 */
public final class RoadmapMilestoneText {

    public static final String PRONUNCIATION_STAGE_TITLE = "Nền tảng phát âm";
    public static final String PRONUNCIATION_STAGE_DESCRIPTION = "Xây dựng nền tảng phát âm tiếng Anh";

    private RoadmapMilestoneText() {
    }

    /** Skills practised on the stage's topic, in the order a learner meets them. */
    private static final List<TopicSkill> TOPIC_SKILLS = List.of(
            new TopicSkill(RoadmapContentSnapshotService.VOCABULARY, "từ vựng"),
            new TopicSkill(RoadmapContentSnapshotService.LISTENING, "nghe hiểu"),
            new TopicSkill(RoadmapContentSnapshotService.READING, "đọc hiểu"),
            new TopicSkill(RoadmapContentSnapshotService.SPEAKING, "giao tiếp"));

    /** Skills that are not tied to the stage's topic. */
    private static final List<TopicSkill> SUPPORT_SKILLS = List.of(
            new TopicSkill(RoadmapContentSnapshotService.GRAMMAR, "ngữ pháp"),
            new TopicSkill(RoadmapContentSnapshotService.IPA_PRONUNCIATION, "phát âm"));

    /** Mastery goal of a stage, built from the modules it really holds. */
    public static String description(String topicName, List<RoadmapModule> modules) {
        Set<String> types = modules.stream().map(RoadmapModule::getType).collect(Collectors.toSet());
        List<String> topicSkills = labels(TOPIC_SKILLS, types);
        List<String> supportSkills = labels(SUPPORT_SKILLS, types);

        if (topicSkills.isEmpty() && supportSkills.isEmpty()) {
            return "Học và luyện tập chủ đề " + topicName + ".";
        }
        if (topicSkills.isEmpty()) {
            return "Củng cố " + join(supportSkills) + " làm nền tảng cho các chặng tiếp theo.";
        }
        String goal = "Thành thạo " + join(topicSkills) + " trong chủ đề " + topicName + ".";
        return supportSkills.isEmpty() ? goal : goal + " Củng cố thêm " + join(supportSkills) + ".";
    }

    private static List<String> labels(List<TopicSkill> skills, Set<String> presentTypes) {
        List<String> result = new ArrayList<>();
        for (TopicSkill skill : skills) {
            if (presentTypes.contains(skill.moduleType())) {
                result.add(skill.label());
            }
        }
        return result;
    }

    private static String join(List<String> parts) {
        if (parts.size() == 1) {
            return parts.getFirst();
        }
        String head = String.join(", ", parts.subList(0, parts.size() - 1));
        return head + " và " + parts.getLast();
    }

    private record TopicSkill(String moduleType, String label) {
    }
}
