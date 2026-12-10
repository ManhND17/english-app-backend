package com.example.english_app.service.onboarding;

import java.util.Map;
import java.util.EnumMap;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.example.english_app.repository.practice.SkillExerciseAttemptRepository;
import com.example.english_app.entity.onboarding.RoadmapGenerationJob;
import java.util.function.Function;
import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.LearningGoal;
import com.example.english_app.entity.enums.TopicCategory;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.config.AdaptiveRoadmapProperties;
import com.example.english_app.service.adaptive.roadmap.RoadmapDayPlanner;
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

    public static final int ROADMAP_SCHEMA_VERSION = 4;

    private final GoalSurveyParser goalSurveyParser;
    private final TopicRepository topicRepository;
    private final RoadmapContentSnapshotService contentSnapshotService;
    private final AdaptiveRoadmapProperties roadmapProperties;
    private final GrammarPointRepository grammarPointRepository;
    private final SkillExerciseAttemptRepository attemptRepository;
    private final ObjectMapper objectMapper;

    /** Builds a stable roadmap of stages, each spread over a fixed set of days that Today Plan follows. */
    @Transactional(readOnly = true)
    public RoadmapResponse generateRoadmap(CefrLevel level, String goalSurveyJson) {
        return generateRoadmap(level, goalSurveyJson, RoadmapOptions.NONE);
    }

    /**
     * The options stored on a job made after a final test: target, CEFR per skill, and the exercises the student
     * already did. A job without them (placement) gets {@link RoadmapOptions#NONE}.
     */
    @Transactional(readOnly = true)
    public RoadmapOptions optionsFor(RoadmapGenerationJob job) {
        if (job.getTargetCefr() == null && job.getSkillLevels() == null) {
            return RoadmapOptions.NONE;
        }
        Map<LearnerSkill, CefrLevel> skillLevels = new EnumMap<>(LearnerSkill.class);
        if (job.getSkillLevels() != null) {
            try {
                objectMapper.readTree(job.getSkillLevels()).fields().forEachRemaining(field ->
                        skillLevels.put(LearnerSkill.valueOf(field.getKey()), CefrLevel.valueOf(field.getValue().asText())));
            } catch (Exception e) {
                throw new IllegalStateException("Invalid skill_levels on roadmap job " + job.getId(), e);
            }
        }
        Set<Long> done = new HashSet<>(attemptRepository.findSubmittedExerciseIdsWithNewerVersions(job.getStudentId()));
        return new RoadmapOptions(job.getTargetCefr(), skillLevels, done);
    }

    /** Same, with the choices of a roadmap made after a final test (target, per-skill levels, no repeats). */
    @Transactional(readOnly = true)
    public RoadmapResponse generateRoadmap(CefrLevel level, String goalSurveyJson, RoadmapOptions options) {
        GoalSurveyParser.ParsedGoalSurvey survey = goalSurveyParser.parse(goalSurveyJson);
        return buildRoadmap(
                level,
                survey.categories(),
                survey.learningGoal(),
                survey.focusSkills(),
                options);
    }

    private RoadmapResponse buildRoadmap(
            CefrLevel level,
            List<TopicCategory> categories,
            LearningGoal learningGoal,
            List<LearnerSkill> focusSkills,
            RoadmapOptions options) {
        List<String> categoryNames = categories.stream().map(Enum::name).toList();
        List<Topic> topics = selectTopics(level, categoryNames);
        boolean includeSpeaking = learningGoal == LearningGoal.COMMUNICATION
                || focusSkills.contains(LearnerSkill.SPEAKING);
        List<RoadmapMilestone> milestones = assembleMilestones(
                level, topics, includeSpeaking, learningGoal, focusSkills, options);

        return RoadmapResponse.builder()
                .schemaVersion(ROADMAP_SCHEMA_VERSION)
                .currentCefrLevel(level.name())
                .targetCefrLevel((options.targetCefr() != null ? options.targetCefr() : nextLevel(level)).name())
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
            List<LearnerSkill> focusSkills,
            RoadmapOptions options) {
        List<RoadmapMilestone> milestones = new ArrayList<>();
        Set<Long> usedSkillExerciseIds = new HashSet<>();
        CefrLevel readingLevel = options.levelFor(LearnerSkill.READING, level);
        CefrLevel listeningLevel = options.levelFor(LearnerSkill.LISTENING, level);
        CefrLevel grammarLevel = options.levelFor(LearnerSkill.GRAMMAR, level);

        boolean includeReading = shouldIncludeReading(level, learningGoal, focusSkills);
        boolean includeListening = shouldIncludeListening(level, learningGoal, focusSkills);
        boolean includeGrammar = shouldIncludeGrammar(level, learningGoal, focusSkills);

        List<GrammarPoint> grammarPoints = includeGrammar
                ? grammarPointRepository.findAllByIsActiveTrueAndCefrLevelOrderBySortOrderAscIdAsc(grammarLevel)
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
                int w = week;
                notDone(exclude -> contentSnapshotService.readingModule(topic, readingLevel, exclude, w),
                        usedSkillExerciseIds, options).ifPresent(modules::add);
            }
            if (includeListening) {
                int w = week;
                notDone(exclude -> contentSnapshotService.listeningModule(topic, listeningLevel, exclude, w),
                        usedSkillExerciseIds, options).ifPresent(modules::add);
            }
            if (includeGrammar) {
                while (grammarIndex < grammarPoints.size()) {
                    GrammarPoint gp = grammarPoints.get(grammarIndex++);
                    int w = week;
                    Optional<RoadmapModule> gm = notDone(
                            exclude -> contentSnapshotService.grammarModule(gp, grammarLevel, exclude, w),
                            usedSkillExerciseIds, options);
                    if (gm.isPresent()) {
                        modules.add(gm.get());
                        break;
                    }
                }
            }
            if (!modules.isEmpty()) {
                milestones.add(RoadmapMilestone.builder()
                        .weekNumber(week)
                        .title(topic.getNameVi())
                        .modules(modules)
                        .build());
                week++;
            }
        }

        boolean includePronunciation = shouldIncludePronunciation(level, learningGoal, focusSkills);
        if (includePronunciation && milestones.isEmpty() && !topics.isEmpty()) {
            milestones.add(RoadmapMilestone.builder()
                    .weekNumber(1)
                    .title(RoadmapMilestoneText.PRONUNCIATION_STAGE_TITLE)
                    .description(RoadmapMilestoneText.PRONUNCIATION_STAGE_DESCRIPTION)
                    .modules(new ArrayList<>())
                    .build());
        }
        if (includePronunciation && !milestones.isEmpty()) {
            distributeIpaModules(milestones, contentSnapshotService.ipaModuleGroups(level));
        }
        milestones.removeIf(milestone ->
                milestone.getModules() == null || milestone.getModules().isEmpty());
        // Described only now: the pronunciation modules are spread over the stages by distributeIpaModules above.
        milestones.stream()
                .filter(milestone -> milestone.getDescription() == null)
                .forEach(milestone -> milestone.setDescription(
                        RoadmapMilestoneText.description(milestone.getTitle(), milestone.getModules())));
        milestones.forEach(milestone -> RoadmapDayPlanner.ensureDays(milestone, roadmapProperties::minutesPerItem));
        return milestones;
    }

    /**
     * Picks a skill exercise module that skips what the student already did (spec §6.3); only when nothing else is
     * left does it fall back to exercises done before. Exercises picked for this roadmap are added to {@code usedInRun}.
     */
    private static Optional<RoadmapModule> notDone(
            Function<Set<Long>, Optional<RoadmapModule>> picker,
            Set<Long> usedInRun,
            RoadmapOptions options) {
        Set<Long> exclude = new HashSet<>(usedInRun);
        exclude.addAll(options.doneExerciseIds());
        Optional<RoadmapModule> module = picker.apply(exclude);
        if (module.isEmpty() && !options.doneExerciseIds().isEmpty()) {
            exclude = new HashSet<>(usedInRun);
            module = picker.apply(exclude);
        }
        exclude.removeAll(options.doneExerciseIds());
        usedInRun.addAll(exclude);
        return module;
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
