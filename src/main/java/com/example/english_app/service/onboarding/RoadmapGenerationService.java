package com.example.english_app.service.onboarding;

import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.LearningGoal;
import com.example.english_app.entity.enums.TopicCategory;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.config.AdaptiveRoadmapProperties;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.service.adaptive.roadmap.RoadmapContentSnapshotService;
import com.example.english_app.entity.practice.GrammarPoint;
import com.example.english_app.repository.practice.GrammarPointRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class RoadmapGenerationService {

    public static final int ROADMAP_SCHEMA_VERSION = 3;

    private final GoalSurveyParser goalSurveyParser;
    private final TopicRepository topicRepository;
    private final RoadmapContentSnapshotService contentSnapshotService;
    private final AdaptiveRoadmapProperties roadmapProperties;
    private final GrammarPointRepository grammarPointRepository;

    /** Builds a stable weekly roadmap. Daily allocation belongs to Today Plan. */
    @Transactional(readOnly = true)
    public RoadmapResponse generateRoadmap(CefrLevel level, String goalSurveyJson) {
        GoalSurveyParser.ParsedGoalSurvey survey = goalSurveyParser.parse(goalSurveyJson);
        return buildRoadmap(
                level,
                survey.categories(),
                survey.learningGoal(),
                survey.focusSkills());
    }

    private RoadmapResponse buildRoadmap(
            CefrLevel level,
            List<TopicCategory> categories,
            LearningGoal learningGoal,
            List<LearnerSkill> focusSkills) {
        List<String> categoryNames = categories.stream().map(Enum::name).toList();
        List<Topic> topics = selectTopics(level, categoryNames);
        boolean includeSpeaking = learningGoal == LearningGoal.COMMUNICATION
                || focusSkills.contains(LearnerSkill.SPEAKING);
        List<RoadmapMilestone> milestones = assembleMilestones(
                level, topics, includeSpeaking, learningGoal, focusSkills);

        return RoadmapResponse.builder()
                .schemaVersion(ROADMAP_SCHEMA_VERSION)
                .currentCefrLevel(level.name())
                .targetCefrLevel(nextLevel(level).name())
                .cefrLevel(level.name())
                .totalWeeks(milestones.size())
                .milestones(milestones)
                .build();
    }

    private List<Topic> selectTopics(CefrLevel level, List<String> categories) {
        PageRequest weeks = PageRequest.of(0, roadmapProperties.getMaxWeeks());
        List<Topic> topics = topicRepository.findForRoadmap(level, categories, weeks);
        if (topics.isEmpty()) {
            topics = topicRepository.findForRoadmap(level, null, weeks);
        }
        if (topics.isEmpty()) {
            topics = topicRepository.findForRoadmap(null, null, weeks);
        }
        return topics;
    }

    private List<RoadmapMilestone> assembleMilestones(
            CefrLevel level,
            List<Topic> topics,
            boolean includeSpeaking,
            LearningGoal learningGoal,
            List<LearnerSkill> focusSkills) {
        List<RoadmapMilestone> milestones = new ArrayList<>();
        Set<Long> usedSkillExerciseIds = new HashSet<>();

        boolean includeReading = shouldIncludeReading(level, learningGoal, focusSkills);
        boolean includeListening = shouldIncludeListening(level, learningGoal, focusSkills);
        boolean includeGrammar = shouldIncludeGrammar(level, learningGoal, focusSkills);

        List<GrammarPoint> grammarPoints = includeGrammar
                ? grammarPointRepository.findAllByIsActiveTrueAndCefrLevelOrderBySortOrderAscIdAsc(level)
                : List.of();
        int grammarIndex = 0;

        int week = 1;
        for (int i = 0; i < topics.size(); i++) {
            Topic topic = topics.get(i);
            List<RoadmapModule> modules = new ArrayList<>();
            contentSnapshotService.vocabularyModule(topic, level).ifPresent(modules::add);
            if (includeSpeaking) {
                contentSnapshotService.speakingModule(topic, level).ifPresent(modules::add);
            }
            if (includeReading) {
                contentSnapshotService.readingModule(topic, level, usedSkillExerciseIds, week).ifPresent(modules::add);
            }
            if (includeListening) {
                contentSnapshotService.listeningModule(topic, level, usedSkillExerciseIds, week).ifPresent(modules::add);
            }
            if (includeGrammar) {
                while (grammarIndex < grammarPoints.size()) {
                    GrammarPoint gp = grammarPoints.get(grammarIndex++);
                    Optional<RoadmapModule> gm = contentSnapshotService.grammarModule(
                            gp, level, usedSkillExerciseIds, week);
                    if (gm.isPresent()) {
                        modules.add(gm.get());
                        break;
                    }
                }
            }
            if (!modules.isEmpty()) {
                milestones.add(RoadmapMilestone.builder()
                        .weekNumber(week)
                        .title("Tuần " + week + ": " + topic.getNameVi())
                        .description("Hoàn thiện từ vựng và kỹ năng liên quan đến chủ đề "
                                + topic.getNameVi())
                        .modules(modules)
                        .build());
                week++;
            }
        }

        boolean includePronunciation = shouldIncludePronunciation(level, learningGoal, focusSkills);
        if (includePronunciation && milestones.isEmpty() && !topics.isEmpty()) {
            Topic topic = topics.getFirst();
            milestones.add(RoadmapMilestone.builder()
                    .weekNumber(1)
                    .title("Tuần 1: " + topic.getNameVi())
                    .description("Xây dựng nền tảng phát âm tiếng Anh")
                    .modules(new ArrayList<>())
                    .build());
        }
        if (includePronunciation && !milestones.isEmpty()) {
            distributeIpaModules(milestones, contentSnapshotService.ipaModuleGroups(level));
        }
        milestones.removeIf(milestone ->
                milestone.getModules() == null || milestone.getModules().isEmpty());
        return milestones;
    }

    private boolean shouldIncludeReading(
            CefrLevel level,
            LearningGoal learningGoal,
            List<LearnerSkill> focusSkills) {
        return learningGoal == LearningGoal.EXAM
                || learningGoal == LearningGoal.WORK
                || learningGoal == LearningGoal.GENERAL
                || focusSkills.contains(LearnerSkill.READING);
    }

    private boolean shouldIncludeListening(
            CefrLevel level,
            LearningGoal learningGoal,
            List<LearnerSkill> focusSkills) {
        return learningGoal == LearningGoal.COMMUNICATION
                || learningGoal == LearningGoal.EXAM
                || learningGoal == LearningGoal.TRAVEL
                || learningGoal == LearningGoal.WORK
                || learningGoal == LearningGoal.GENERAL
                || focusSkills.contains(LearnerSkill.LISTENING);
    }

    private boolean shouldIncludeGrammar(
            CefrLevel level,
            LearningGoal learningGoal,
            List<LearnerSkill> focusSkills) {
        return level == CefrLevel.A1
                || level == CefrLevel.A2
                || level == CefrLevel.B1
                || learningGoal == LearningGoal.EXAM
                || focusSkills.contains(LearnerSkill.GRAMMAR);
    }

    private boolean shouldIncludePronunciation(
            CefrLevel level,
            LearningGoal learningGoal,
            List<LearnerSkill> focusSkills) {
        return level == CefrLevel.A1
                || level == CefrLevel.A2
                || learningGoal == LearningGoal.COMMUNICATION
                || focusSkills.contains(LearnerSkill.PRONUNCIATION)
                || focusSkills.contains(LearnerSkill.SPEAKING);
    }

    private void distributeIpaModules(
            List<RoadmapMilestone> milestones,
            List<RoadmapContentSnapshotService.IpaModuleGroup> groups) {
        int lastWeekIndex = milestones.size() - 1;
        for (int groupIndex = 0; groupIndex < groups.size(); groupIndex++) {
            RoadmapMilestone milestone = milestones.get(Math.min(groupIndex, lastWeekIndex));
            if (milestone.getModules() == null) {
                milestone.setModules(new ArrayList<>());
            } else if (!(milestone.getModules() instanceof ArrayList<?>)) {
                milestone.setModules(new ArrayList<>(milestone.getModules()));
            }
            milestone.getModules().addAll(groups.get(groupIndex).modules());
        }
    }

    private CefrLevel nextLevel(CefrLevel level) {
        return switch (level) {
            case A1 -> CefrLevel.A2;
            case A2 -> CefrLevel.B1;
            case B1 -> CefrLevel.B2;
            case B2 -> CefrLevel.C1;
            case C1, C2 -> CefrLevel.C2;
        };
    }
}
