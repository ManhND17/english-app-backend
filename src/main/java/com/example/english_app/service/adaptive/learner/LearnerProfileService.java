package com.example.english_app.service.adaptive.learner;

import com.example.english_app.config.AdaptiveLearnerProperties;
import com.example.english_app.dto.response.adaptive.LearnerProfileResponse;
import com.example.english_app.dto.response.adaptive.LearnerSkillResponse;
import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.adaptive.LearningEvent;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerEvidenceSource;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.MasteryTrend;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.LearnerProfileRepository;
import com.example.english_app.repository.adaptive.LearnerSkillStateRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class LearnerProfileService {

    /** How fast the displayed "recent score" follows each new observation; mastery itself comes from the models. */
    public static final double RECENT_SCORE_WEIGHT = 0.5;

    private static final String CEFR_SOURCE_PLACEMENT = "PLACEMENT";
    private static final String CEFR_SOURCE_FINAL_TEST = "FINAL_TEST";

    private final LearnerProfileRepository profileRepository;
    private final LearnerSkillStateRepository skillRepository;
    private final OnboardingRepository onboardingRepository;
    private final AdaptiveLearnerProperties properties;
    private final SkillMasteryModels models;

    @Transactional
    public LearnerProfile ensureProfile(Long studentId) {
        return findOrBootstrapProfile(studentId)
                .orElseThrow(ErrorCode.PLACEMENT_TEST_INCOMPLETE::toException);
    }

    private Optional<LearnerProfile> findOrBootstrapProfile(Long studentId) {
        return profileRepository.findById(studentId)
                .or(() -> onboardingRepository.findByStudentId(studentId)
                        .filter(value -> value.getPlacementCefrLevel() != null)
                        .map(onboarding -> bootstrapFromOnboarding(onboarding, false)));
    }

    @Transactional
    public LearnerProfileResponse getProfile(Long studentId) {
        LearnerProfile profile = ensureProfile(studentId);
        return toResponse(profile, skillRepository.findByStudentIdOrderBySkillAsc(studentId));
    }

    @Transactional
    public void applyPlacement(LearningEvent event) {
        applyAssessment(event, CEFR_SOURCE_PLACEMENT, properties.getPlacementConfidence(), false);
    }

    @Transactional
    public void applyFinalTest(LearningEvent event) {
        applyAssessment(event, CEFR_SOURCE_FINAL_TEST, properties.getFinalTestConfidence(), true);
    }

    private void applyAssessment(
            LearningEvent event,
            String cefrSource,
            double confidence,
            boolean overwritePracticed) {
        JsonNode payload = event.getPayload();
        if (payload == null || payload.path("overallCefr").isMissingNode()) {
            throw new IllegalArgumentException(event.getEventType() + " payload is missing overallCefr");
        }

        LearnerProfile profile = profileRepository.findById(event.getStudentId()).orElseGet(() -> newProfile(
                event.getStudentId(), event.getOccurredAt()));
        profile.setCefrLevel(CefrLevel.valueOf(payload.path("overallCefr").asText()));
        profile.setCefrSource(cefrSource);
        profile.setCefrAssessedAt(event.getOccurredAt());
        profile.setProfileVersion(profile.getProfileVersion() + 1);
        profile.setUpdatedAt(LocalDateTime.now());
        profileRepository.save(profile);

        JsonNode skills = payload.path("skills");
        for (LearnerSkill skill : LearnerSkill.values()) {
            if (skill == LearnerSkill.SPEAKING) continue;
            JsonNode node = skills.path(skill.name());
            if (!node.isObject() || !node.path("score").canConvertToInt()) continue;
            if (node.path("ability").isNumber()) {
                applyAbility(event.getStudentId(), skill, node, confidence, event.getOccurredAt());
                continue;
            }
            applyAssessmentSkill(
                    event.getStudentId(),
                    skill,
                    node.path("score").intValue(),
                    parseCefr(node.path("cefr").asText(null)),
                    confidence,
                    overwritePracticed,
                    event.getOccurredAt());
            if (skill == LearnerSkill.PRONUNCIATION && node.path("answered").canConvertToInt()) {
                skillRepository.findByStudentIdAndSkill(event.getStudentId(), skill).ifPresent(state -> {
                    if (state.getSource() != LearnerEvidenceSource.PRACTICE) {
                        models.seedKalman(state, node.path("answered").intValue());
                        skillRepository.save(state);
                    }
                });
            }
        }
        recalculateOverall(profile);
    }

    @Transactional
    public void applyPractice(LearningEvent event) {
        PracticeObservation observation = observation(event);
        // Practice before placement still counts for study time and roadmap progress (other consumers of the
        // same event); failing here would roll those back and retry the event until FAILED.
        Optional<LearnerProfile> existing = findOrBootstrapProfile(event.getStudentId());
        if (existing.isEmpty()) {
            return;
        }
        LearnerProfile profile = existing.get();
        LocalDateTime now = LocalDateTime.now();
        LearnerSkillState state = skillRepository
                .findByStudentIdAndSkill(event.getStudentId(), observation.skill())
                .orElseGet(() -> newSkillState(event.getStudentId(), observation.skill(), now));

        switch (event.getEventType()) {
            case VOCAB_REVIEWED, VOCAB_ROUND_COMPLETED -> models.refreshVocabularyMastery(state, event.getOccurredAt());
            case SKILL_EXERCISE_COMPLETED -> models.applyExerciseAttempt(state,
                    Long.valueOf(event.getSourceReference()), event.getOccurredAt());
            default -> models.applyScore(state, observation.score(), event.getOccurredAt());
        }
        double recent = state.getRecentScore() == null
                ? observation.score()
                : state.getRecentScore().doubleValue()
                        + RECENT_SCORE_WEIGHT * (observation.score() - state.getRecentScore().doubleValue());
        double mastery = state.getMastery() == null ? recent : state.getMastery().doubleValue();

        state.setMastery(decimal(mastery, 2));
        state.setRecentScore(decimal(recent, 2));
        state.setEvidenceCount(state.getEvidenceCount() + 1);
        state.setTrend(trend(recent, mastery, SkillMasteryModels.standardDeviation(state)));
        state.setSource(LearnerEvidenceSource.PRACTICE);
        state.setLastPracticedAt(event.getOccurredAt());
        state.setUpdatedAt(now);
        skillRepository.save(state);

        profile.setProfileVersion(profile.getProfileVersion() + 1);
        profile.setTotalActivities(profile.getTotalActivities() + 1);
        profile.setUpdatedAt(now);
        recalculateOverall(profile);
    }

    private LearnerProfile bootstrapFromOnboarding(StudentOnboarding onboarding, boolean incrementVersion) {
        LocalDateTime now = LocalDateTime.now();
        Long studentId = onboarding.getStudent().getId();
        LearnerProfile profile = newProfile(studentId, now);
        profile.setCefrLevel(onboarding.getPlacementCefrLevel());
        profile.setCefrSource(CEFR_SOURCE_PLACEMENT);
        profile.setCefrAssessedAt(onboarding.getPlacementCompletedAt());
        profile.setProfileVersion(incrementVersion ? 1L : 0L);
        profileRepository.save(profile);

        Map<LearnerSkill, PlacementSkill> placement = new EnumMap<>(LearnerSkill.class);
        placement.put(LearnerSkill.VOCABULARY, new PlacementSkill(
                onboarding.getPlacementVocabScore(), onboarding.getPlacementVocabCefr()));
        placement.put(LearnerSkill.GRAMMAR, new PlacementSkill(
                onboarding.getPlacementGrammarScore(), onboarding.getPlacementGrammarCefr()));
        placement.put(LearnerSkill.READING, new PlacementSkill(
                onboarding.getPlacementReadingScore(), onboarding.getPlacementReadingCefr()));
        placement.put(LearnerSkill.LISTENING, new PlacementSkill(
                onboarding.getPlacementListeningScore(), onboarding.getPlacementListeningCefr()));
        placement.put(LearnerSkill.PRONUNCIATION, new PlacementSkill(
                onboarding.getPlacementPronunciationScore(), onboarding.getPlacementPronunciationCefr()));
        placement.forEach((skill, value) -> {
            if (value.score() != null) {
                applyAssessmentSkill(
                        studentId,
                        skill,
                        value.score(),
                        value.cefr(),
                        properties.getPlacementConfidence(),
                        false,
                        onboarding.getPlacementCompletedAt());
            }
        });
        recalculateOverall(profile);
        return profile;
    }

    private void applyAssessmentSkill(
            Long studentId,
            LearnerSkill skill,
            int score,
            CefrLevel cefr,
            double confidence,
            boolean overwritePracticed,
            LocalDateTime occurredAt) {
        LearnerSkillState state = skillRepository.findByStudentIdAndSkill(studentId, skill)
                .orElseGet(() -> newSkillState(studentId, skill, occurredAt));
        state.setCefrLevel(cefr);
        if (overwritePracticed || state.getSource() != LearnerEvidenceSource.PRACTICE) {
            // learner_skill_states.source only permits ('PLACEMENT', 'PRACTICE'); preserve PRACTICE if already set.
            if (state.getSource() != LearnerEvidenceSource.PRACTICE) {
                state.setSource(LearnerEvidenceSource.PLACEMENT);
                state.setEvidenceCount(0);
            }
            double targetWeight = evidenceWeightForConfidence(confidence);
            double existingWeight = state.getEvidenceWeight() == null
                    ? 0.0
                    : state.getEvidenceWeight().doubleValue();
            double resolvedWeight = overwritePracticed ? Math.max(existingWeight, targetWeight) : targetWeight;
            double resolvedConfidence = resolvedWeight > targetWeight
                    ? 1.0 - Math.exp(-resolvedWeight / 5.0)
                    : confidence;

            state.setMastery(decimal(score, 2));
            state.setRecentScore(decimal(score, 2));
            state.setConfidence(decimal(resolvedConfidence, 3));
            state.setEvidenceWeight(scaled(resolvedWeight, 3));
            state.setTrend(MasteryTrend.STABLE);
        }
        state.setUpdatedAt(LocalDateTime.now());
        skillRepository.save(state);
    }

    /**
     * A skill scored by the Bayesian test (adaptive testing v2). Mastery is the chance of answering right at the
     * skill's level, computed from the ability, never the share of right answers (an adaptive test keeps that near
     * 50% for everyone); confidence comes from the posterior SD. A skill already learnt through practice keeps its
     * mastery and Elo ability and only takes the new CEFR level, so the same evidence is not counted twice.
     */
    private void applyAbility(Long studentId, LearnerSkill skill, JsonNode node, double maxConfidence,
                              LocalDateTime occurredAt) {
        LearnerSkillState state = skillRepository.findByStudentIdAndSkill(studentId, skill)
                .orElseGet(() -> newSkillState(studentId, skill, occurredAt));
        CefrLevel cefr = parseCefr(node.path("cefr").asText(null));
        state.setCefrLevel(cefr);
        if (state.getSource() != LearnerEvidenceSource.PRACTICE) {
            double ability = node.path("ability").asDouble();
            double mastery = models.assessmentMastery(ability, cefr);
            double confidence = Math.min(maxConfidence, models.assessmentConfidence(node.path("sd").asDouble()));
            state.setSource(LearnerEvidenceSource.PLACEMENT);
            state.setEvidenceCount(0);
            state.setMastery(decimal(mastery, 2));
            state.setRecentScore(decimal(mastery, 2));
            state.setConfidence(decimal(confidence, 3));
            state.setEvidenceWeight(scaled(evidenceWeightForConfidence(confidence), 3));
            state.setTrend(MasteryTrend.STABLE);
            models.seedSkillAbility(studentId, skill, ability, node.path("answered").asInt(0), occurredAt);
        }
        state.setUpdatedAt(LocalDateTime.now());
        skillRepository.save(state);
    }

    private LearnerProfile newProfile(Long studentId, LocalDateTime now) {
        return LearnerProfile.builder()
                .studentId(studentId)
                .profileVersion(0L)
                .totalActivities(0)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    private LearnerSkillState newSkillState(Long studentId, LearnerSkill skill, LocalDateTime now) {
        return LearnerSkillState.builder()
                .studentId(studentId)
                .skill(skill)
                .source(LearnerEvidenceSource.PLACEMENT)
                .confidence(BigDecimal.ZERO.setScale(3))
                .evidenceWeight(BigDecimal.ZERO.setScale(3))
                .evidenceCount(0)
                .trend(MasteryTrend.STABLE)
                .updatedAt(now)
                .build();
    }

    private void recalculateOverall(LearnerProfile profile) {
        List<LearnerSkillState> states = skillRepository.findByStudentIdOrderBySkillAsc(profile.getStudentId());
        double weighted = 0;
        double confidence = 0;
        for (LearnerSkillState state : states) {
            if (state.getMastery() == null || state.getConfidence() == null) continue;
            double weight = state.getConfidence().doubleValue();
            weighted += state.getMastery().doubleValue() * weight;
            confidence += weight;
        }
        profile.setOverallMastery(confidence == 0 ? null : decimal(weighted / confidence, 2));
        profileRepository.save(profile);
    }

    private PracticeObservation observation(LearningEvent event) {
        return switch (event.getEventType()) {
            case VOCAB_REVIEWED -> new PracticeObservation(LearnerSkill.VOCABULARY, vocabularyScore(event.getPayload()));
            case VOCAB_ROUND_COMPLETED -> new PracticeObservation(LearnerSkill.VOCABULARY, requireScore(event));
            case PRONUNCIATION_PRACTICED -> new PracticeObservation(LearnerSkill.PRONUNCIATION, requireScore(event));
            case SPEAKING_SESSION_EVALUATED -> new PracticeObservation(LearnerSkill.SPEAKING, requireScore(event));
            case SKILL_EXERCISE_COMPLETED -> new PracticeObservation(requireSkill(event), requireScore(event));
            default -> throw new IllegalArgumentException(
                    "Unsupported learner observation: " + event.getEventType());
        };
    }

    private double vocabularyScore(JsonNode payload) {
        String rating = payload == null ? "" : payload.path("rating").asText("");
        return switch (rating) {
            case "AGAIN" -> 0;
            case "HARD" -> 25;
            case "FAIR" -> 50;
            case "GOOD" -> 75;
            case "EASY" -> 100;
            default -> throw new IllegalArgumentException("VOCAB_REVIEWED payload has invalid rating");
        };
    }

    private LearnerSkill requireSkill(LearningEvent event) {
        if (event.getSkill() == null) {
            throw new IllegalArgumentException(event.getEventType() + " is missing skill");
        }
        return event.getSkill();
    }

    private double requireScore(LearningEvent event) {
        if (event.getScore() == null) {
            throw new IllegalArgumentException(event.getEventType() + " is missing score");
        }
        return event.getScore();
    }

    // Inverts confidence = 1 - exp(-w/5) so subsequent practice accumulates from this baseline without dropping confidence.
    private double evidenceWeightForConfidence(double targetConfidence) {
        double clamped = Math.min(Math.max(targetConfidence, 0.0), 0.99);
        return -5.0 * Math.log(1.0 - clamped);
    }

    /** Recent scores a standard deviation (Kalman) or 3 points (other models) away from mastery set the trend. */
    private MasteryTrend trend(double recent, double mastery, double standardDeviation) {
        double threshold = Math.max(3, standardDeviation);
        double difference = recent - mastery;
        if (difference >= threshold) return MasteryTrend.UP;
        if (difference <= -threshold) return MasteryTrend.DOWN;
        return MasteryTrend.STABLE;
    }

    private BigDecimal decimal(double value, int scale) {
        return BigDecimal.valueOf(Math.max(0, Math.min(100, value)))
                .setScale(scale, RoundingMode.HALF_UP);
    }

    private BigDecimal scaled(double value, int scale) {
        return BigDecimal.valueOf(Math.max(0, value)).setScale(scale, RoundingMode.HALF_UP);
    }

    private CefrLevel parseCefr(String value) {
        return value == null || value.isBlank() ? null : CefrLevel.valueOf(value);
    }

    private LearnerProfileResponse toResponse(
            LearnerProfile profile,
            List<LearnerSkillState> states) {
        return LearnerProfileResponse.builder()
                .cefr(profile.getCefrLevel())
                .cefrSource(profile.getCefrSource())
                .cefrAssessedAt(profile.getCefrAssessedAt())
                .overallMastery(profile.getOverallMastery())
                .profileVersion(profile.getProfileVersion())
                .totalActivities(profile.getTotalActivities())
                .skills(states.stream().map(state -> LearnerSkillResponse.builder()
                        .skill(state.getSkill())
                        .cefrLevel(state.getCefrLevel())
                        .source(state.getSource())
                        .mastery(state.getMastery())
                        .recentScore(state.getRecentScore())
                        .confidence(state.getConfidence())
                        .trend(state.getTrend())
                        .evidenceCount(state.getEvidenceCount())
                        .lastPracticedAt(state.getLastPracticedAt())
                        .build()).toList())
                .build();
    }

    private record PlacementSkill(Short score, CefrLevel cefr) {
    }

    private record PracticeObservation(LearnerSkill skill, double score) {
    }
}
