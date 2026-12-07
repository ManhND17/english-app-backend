package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.config.AdaptiveRecommendationProperties;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.RecommendationReasonCode;
import com.example.english_app.entity.enums.TodayPlanItemType;
import com.example.english_app.repository.ipa.PhonemeStatProjection;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class WeakPronunciationCandidateSource implements TodayPlanCandidateSource {

    private static final double PHONEME_CONFIDENCE_HALF = 20;

    private final PronunciationPracticeLogRepository practiceRepository;
    private final AdaptiveRecommendationProperties properties;
    private final ObjectMapper objectMapper;
    private final TodayPlanWording wording;

    @Override
    public List<TodayPlanCandidate> collect(TodayPlanContext context) {
        java.time.LocalDateTime recent = context.now().minusMinutes(properties.getRecentPracticeMinutes());
        List<PhonemeStatProjection> weak = practiceRepository.findPhonemeStatsByStudentId(context.studentId()).stream()
                .filter(stat -> stat.getAvgScore() != null
                        && stat.getAvgScore() < properties.getWeakPhonemeThreshold())
                .sorted(Comparator.comparingDouble(PhonemeStatProjection::getAvgScore)
                        .thenComparing(PhonemeStatProjection::getPhonemeId))
                // Freshness: a phoneme the learner just practiced waits until later instead of repeating at once.
                .filter(stat -> properties.getRecentPracticeMinutes() == 0
                        || practiceRepository.countPhonemePracticesSince(
                                context.studentId(), stat.getPhonemeId(), recent) == 0)
                .limit(properties.getMaxWeakPhonemes())
                .toList();
        Map<Short, TodayPlanWording.Wording> wordings = wording.weakPhonemes(
                weak.stream().map(PhonemeStatProjection::getPhonemeId).toList());
        return weak.stream()
                .map(stat -> candidate(context, stat, wordings.get(stat.getPhonemeId())))
                .toList();
    }

    /** The phoneme's gap from its average score, trusted more with more practice (same half point as Elo). */
    static RecommendationFeatures features(TodayPlanContext context, PhonemeStatProjection stat) {
        long practices = stat.getPracticeCount() == null ? 0 : stat.getPracticeCount();
        double confidence = practices / (practices + PHONEME_CONFIDENCE_HALF);
        double need = CandidateSupport.shrink(context, LearnerSkill.PRONUNCIATION,
                Math.max(0, 1 - stat.getAvgScore() / 100.0), confidence);
        return new RecommendationFeatures(need, confidence, null, null,
                CandidateSupport.goalFocus(context, LearnerSkill.PRONUNCIATION), false, null);
    }

    private TodayPlanCandidate candidate(TodayPlanContext context, PhonemeStatProjection stat,
                                         TodayPlanWording.Wording wording) {
        return new TodayPlanCandidate(
                TodayPlanItemType.PRONUNCIATION,
                wording == null ? null : wording.title(),
                wording == null ? null : wording.description(),
                LearnerSkill.PRONUNCIATION,
                objectMapper.createObjectNode().put("phonemeId", stat.getPhonemeId()),
                objectMapper.createObjectNode().put("route", "IPA_PHONEME")
                        .put("phonemeId", stat.getPhonemeId()),
                RecommendationReasonCode.WEAK_PHONEME,
                objectMapper.createObjectNode()
                        .put("phonemeId", stat.getPhonemeId())
                        .put("avgScore", Math.round(stat.getAvgScore())),
                null,
                3,
                0,
                1,
                objectMapper.createObjectNode()
                        .put("phonemeId", stat.getPhonemeId())
                        .put("baselinePracticeCount", stat.getPracticeCount()),
                features(context, stat),
                null);
    }
}
