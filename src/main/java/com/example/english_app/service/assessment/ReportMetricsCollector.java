package com.example.english_app.service.assessment;

import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.adaptive.RoadmapVersion;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.repository.adaptive.LearnerSkillStateRepository;
import com.example.english_app.repository.adaptive.LearningEventRepository;
import com.example.english_app.repository.adaptive.RoadmapVersionRepository;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.example.english_app.repository.practice.SkillExerciseAttemptAnswerRepository;
import com.example.english_app.repository.practice.SkillExerciseAttemptRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Gathers the numbers of an end-of-roadmap report (final_assessment_design.md §4.1, plan B decisions D1–D4): before /
 * after per skill, practice during the roadmap, details for weak spots and an overview of the study time.
 * The time window runs from the roadmap version's generation to the report.
 */
@Component
@RequiredArgsConstructor
public class ReportMetricsCollector {

    /** Fallback window when the roadmap version row is missing: twelve weeks, the longest roadmap. */
    static final Duration FALLBACK_WINDOW = Duration.ofDays(84);
    static final int WEAK_PHONEMES = 3;
    static final int FORGOTTEN_WORDS = 5;
    static final int MIN_ANSWERS_FOR_QUESTION_TYPE = 3;

    private final RoadmapVersionRepository roadmapVersionRepository;
    private final SkillExerciseAttemptRepository attemptRepository;
    private final SkillExerciseAttemptAnswerRepository answerRepository;
    private final LearningEventRepository learningEventRepository;
    private final PronunciationPracticeLogRepository pronunciationRepository;
    private final StudentVocabularyProgressRepository vocabularyProgressRepository;
    private final StudentDailyActivityRepository dailyActivityRepository;
    private final LearnerSkillStateRepository skillStateRepository;
    private final ObjectMapper objectMapper;

    /** Level and 0–100 score of one skill after the roadmap. */
    public record Level(CefrLevel cefr, Integer score) {
    }

    public record Overview(int weeks, long studyMinutes, long activeDays, long activities) {
    }

    public record ReportMetrics(List<SkillMetric> skills, Map<LearnerSkill, ObjectNode> details, Overview overview) {
    }

    /**
     * @param after         level per skill measured by the final test (empty when the test was skipped)
     * @param onboarding    placement result ("before"); null or skipped placement gives no "before"
     */
    public ReportMetrics collect(Long studentId, int roadmapVersion, Map<LearnerSkill, Level> after,
                                 StudentOnboarding onboarding, LocalDateTime now) {
        LocalDateTime from = roadmapVersionRepository.findByStudentIdAndRoadmapVersion(studentId, roadmapVersion)
                .map(RoadmapVersion::getGeneratedAt)
                .orElse(now.minus(FALLBACK_WINDOW));
        boolean hasPlacement = onboarding != null && !Boolean.TRUE.equals(onboarding.getIsPlacementSkipped())
                && onboarding.getPlacementCefrLevel() != null;

        Map<PracticeSkill, SkillExerciseAttemptRepository.SkillPracticeStat> exercises = attemptRepository
                .summarizeSubmittedBySkill(studentId, from, now).stream()
                .collect(Collectors.toMap(SkillExerciseAttemptRepository.SkillPracticeStat::getSkill, Function.identity()));
        LearningEventRepository.VocabularyRecall recall =
                learningEventRepository.summarizeVocabularyRecall(studentId, from, now);
        PronunciationPracticeLogRepository.PracticeTotals pronunciation =
                pronunciationRepository.findTotalsBetween(studentId, from, now);
        Map<LearnerSkill, LearnerSkillState> states = skillStateRepository.findByStudentIdOrderBySkillAsc(studentId)
                .stream().collect(Collectors.toMap(LearnerSkillState::getSkill, Function.identity()));

        List<SkillMetric> skills = new ArrayList<>();
        for (LearnerSkill skill : LearnerSkill.values()) {
            if (skill == LearnerSkill.SPEAKING) {
                skills.add(speaking(studentId, states.get(skill), from, now));
                continue;
            }
            Level level = after.get(skill);
            Integer practiceScore;
            int evidence;
            switch (skill) {
                case VOCABULARY -> {
                    long answered = recall == null || recall.getAnswered() == null ? 0 : recall.getAnswered();
                    practiceScore = answered == 0 ? null
                            : (int) Math.round(100.0 * recall.getRemembered() / answered);
                    evidence = recall == null || recall.getEvents() == null ? 0 : recall.getEvents().intValue();
                }
                case PRONUNCIATION -> {
                    practiceScore = pronunciation == null || pronunciation.getAverageScore() == null ? null
                            : (int) Math.round(pronunciation.getAverageScore());
                    evidence = pronunciation == null || pronunciation.getPracticeCount() == null ? 0
                            : pronunciation.getPracticeCount().intValue();
                }
                default -> {
                    SkillExerciseAttemptRepository.SkillPracticeStat stat = exercises.get(PracticeSkill.valueOf(skill.name()));
                    practiceScore = stat == null || stat.getAverageScore() == null ? null
                            : (int) Math.round(stat.getAverageScore());
                    evidence = stat == null ? 0 : stat.getAttempts().intValue();
                }
            }
            LearnerSkillState state = states.get(skill);
            skills.add(new SkillMetric(
                    skill,
                    level != null,
                    hasPlacement ? placementCefr(onboarding, skill) : null,
                    level != null ? level.cefr() : state == null ? null : state.getCefrLevel(),
                    hasPlacement ? placementScore(onboarding, skill) : null,
                    level != null ? level.score() : state == null ? null : round(state.getMastery()),
                    practiceScore,
                    evidence));
        }

        return new ReportMetrics(skills, details(studentId, from, now), overview(studentId, from, now));
    }

    /** Speaking is not tested: its level and score come from the learner model, evidence from evaluated sessions. */
    private SkillMetric speaking(Long studentId, LearnerSkillState state, LocalDateTime from, LocalDateTime to) {
        long sessions = learningEventRepository.countByStudentIdAndEventTypeAndOccurredAtGreaterThanEqualAndOccurredAtLessThan(
                studentId, LearningEventType.SPEAKING_SESSION_EVALUATED, from, to);
        Integer score = state == null ? null : round(state.getMastery());
        return new SkillMetric(LearnerSkill.SPEAKING, false, null, state == null ? null : state.getCefrLevel(),
                null, score, sessions > 0 ? score : null, (int) sessions);
    }

    /** Weak spots per skill: forgotten words, low phonemes, question types answered wrong most often. */
    private Map<LearnerSkill, ObjectNode> details(Long studentId, LocalDateTime from, LocalDateTime to) {
        Map<LearnerSkill, ObjectNode> details = new EnumMap<>(LearnerSkill.class);

        ObjectNode vocabulary = objectMapper.createObjectNode()
                .put("masteredWords", vocabularyProgressRepository.countByStudentIdAndStatusIn(studentId,
                        List.of(LearningStatus.MASTERED, LearningStatus.PROFICIENT)));
        vocabularyProgressRepository.findMostForgottenWords(studentId, PageRequest.of(0, FORGOTTEN_WORDS))
                .forEach(vocabulary.putArray("forgottenWords")::add);
        details.put(LearnerSkill.VOCABULARY, vocabulary);

        ObjectNode pronunciation = objectMapper.createObjectNode();
        var phonemes = pronunciation.putArray("weakPhonemes");
        pronunciationRepository.findPhonemeScoresBetween(studentId, from, to, PageRequest.of(0, WEAK_PHONEMES))
                .forEach(phoneme -> phonemes.addObject()
                        .put("symbol", phoneme.getSymbol())
                        .put("score", Math.round(phoneme.getAverageScore())));
        details.put(LearnerSkill.PRONUNCIATION, pronunciation);

        Map<PracticeSkill, List<SkillExerciseAttemptAnswerRepository.ItemTypeStat>> byType = answerRepository
                .summarizeByItemType(studentId, from, to).stream()
                .filter(stat -> stat.getAnswered() >= MIN_ANSWERS_FOR_QUESTION_TYPE && stat.getWrong() > 0)
                .collect(Collectors.groupingBy(SkillExerciseAttemptAnswerRepository.ItemTypeStat::getSkill));
        for (PracticeSkill practiceSkill : PracticeSkill.values()) {
            ObjectNode detail = objectMapper.createObjectNode();
            var types = detail.putArray("weakQuestionTypes");
            byType.getOrDefault(practiceSkill, List.of()).stream()
                    .sorted(Comparator.comparingDouble((SkillExerciseAttemptAnswerRepository.ItemTypeStat stat) ->
                            (double) stat.getWrong() / stat.getAnswered()).reversed())
                    .limit(2)
                    .forEach(stat -> types.addObject()
                            .put("type", stat.getItemType().name())
                            .put("wrongRate", Math.round(100.0 * stat.getWrong() / stat.getAnswered())));
            details.put(LearnerSkill.valueOf(practiceSkill.name()), detail);
        }
        return details;
    }

    private Overview overview(Long studentId, LocalDateTime from, LocalDateTime to) {
        StudentDailyActivityRepository.StudyOverview study =
                dailyActivityRepository.summarizeBetween(studentId, from.toLocalDate(), to.toLocalDate());
        long days = Math.max(1, Duration.between(from, to).toDays());
        return new Overview(
                (int) Math.max(1, (days + 6) / 7),
                study == null || study.getStudyMinutes() == null ? 0 : study.getStudyMinutes(),
                study == null || study.getActiveDays() == null ? 0 : study.getActiveDays(),
                study == null || study.getActivities() == null ? 0 : study.getActivities());
    }

    private static Integer round(BigDecimal value) {
        return value == null ? null : value.setScale(0, java.math.RoundingMode.HALF_UP).intValue();
    }

    static CefrLevel placementCefr(StudentOnboarding onboarding, LearnerSkill skill) {
        return switch (skill) {
            case VOCABULARY -> onboarding.getPlacementVocabCefr();
            case GRAMMAR -> onboarding.getPlacementGrammarCefr();
            case READING -> onboarding.getPlacementReadingCefr();
            case LISTENING -> onboarding.getPlacementListeningCefr();
            case PRONUNCIATION -> onboarding.getPlacementPronunciationCefr();
            case SPEAKING -> null;
        };
    }

    static Integer placementScore(StudentOnboarding onboarding, LearnerSkill skill) {
        Short score = switch (skill) {
            case VOCABULARY -> onboarding.getPlacementVocabScore();
            case GRAMMAR -> onboarding.getPlacementGrammarScore();
            case READING -> onboarding.getPlacementReadingScore();
            case LISTENING -> onboarding.getPlacementListeningScore();
            case PRONUNCIATION -> onboarding.getPlacementPronunciationScore();
            case SPEAKING -> null;
        };
        return Optional.ofNullable(score).map(Short::intValue).orElse(null);
    }
}
