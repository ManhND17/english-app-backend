package com.example.english_app.service.assessment;

import java.util.Set;
import java.util.EnumSet;
import java.util.ArrayList;
import org.springframework.beans.factory.annotation.Autowired;
import com.example.english_app.service.assessment.cat.BayesCat;
import com.example.english_app.entity.question.Question;
import com.example.english_app.config.AdaptiveEloProperties;
import com.example.english_app.config.AdaptiveAssessmentProperties;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.onboarding.PlacementTestAnswer;
import com.example.english_app.entity.onboarding.PlacementTestSession;
import com.example.english_app.service.onboarding.PlacementResultFactory;
import com.example.english_app.service.onboarding.PlacementResultFactory.SkillScores;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
public class CatScoreCalculator {

    public static final Skill[] SKILL_BLUEPRINT = {
            Skill.VOCABULARY, Skill.GRAMMAR, Skill.READING, Skill.LISTENING, Skill.PRONUNCIATION
    };

    /** Every skill starts its estimate here; each correct answer moves it up one CEFR level, each wrong one down one. */
    public static final CefrLevel START_LEVEL = CefrLevel.A2;

    /** Skills scored by the Bayesian model; pronunciation keeps its Azure score and staircase level (not binary). */
    public static final Set<Skill> IRT_SKILLS = EnumSet.of(Skill.VOCABULARY, Skill.GRAMMAR, Skill.READING, Skill.LISTENING);

    private final PlacementResultFactory resultFactory;
    private final AdaptiveAssessmentProperties properties;
    private final List<Double> anchors;
    private final BayesCat cat;

    @Autowired
    public CatScoreCalculator(PlacementResultFactory resultFactory, AdaptiveAssessmentProperties properties,
                              AdaptiveEloProperties eloProperties) {
        this.resultFactory = resultFactory;
        this.properties = properties;
        this.anchors = List.copyOf(eloProperties.getCefrAnchors());
        this.cat = new BayesCat(properties.getGridMin(), properties.getGridMax(), properties.getGridStep(),
                properties.getPriorMean(), properties.getPriorSd());
    }

    /** The staircase model with default settings. */
    public CatScoreCalculator(PlacementResultFactory resultFactory) {
        this(resultFactory, staircase(), new AdaptiveEloProperties());
    }

    private static AdaptiveAssessmentProperties staircase() {
        AdaptiveAssessmentProperties properties = new AdaptiveAssessmentProperties();
        properties.setModel(AdaptiveAssessmentProperties.Model.STAIRCASE);
        return properties;
    }

    /** Ability of one skill from the Bayesian model, on the Elo scale. */
    public record AbilityEstimate(double ability, double sd, CefrLevel cefr, Map<CefrLevel, Double> cefrProbabilities,
                                  int answered, double boundaryMass) {
    }

    /** Model version recorded on a new session. */
    public String newSessionVersion() {
        return properties.version();
    }

    public boolean isBayesian(PlacementTestSession session) {
        return AdaptiveAssessmentProperties.BAYES_VERSION.equals(session.getModelVersion());
    }

    public static boolean usesIrt(Skill skill) {
        return IRT_SKILLS.contains(skill);
    }

    public BayesCat cat() {
        return cat;
    }

    /** IRT difficulty of a question: calibrated value, else the anchor of its CEFR level. */
    public double difficulty(Question question) {
        if (question.getIrtDifficulty() != null) return question.getIrtDifficulty().doubleValue();
        return anchor(question.getCefrLevel());
    }

    /** The difficulty an answer was scored with; answers before the snapshot column use the question's. */
    public double difficulty(PlacementTestAnswer answer) {
        return answer.getItemDifficulty() != null ? answer.getItemDifficulty().doubleValue() : difficulty(answer.getQuestion());
    }

    /** Posterior of one skill from the persisted answers plus an optional answer not saved yet. */
    public double[] posterior(List<PlacementTestAnswer> answers, Skill skill, Question pending, Boolean pendingCorrect) {
        List<BayesCat.Response> responses = new ArrayList<>();
        for (PlacementTestAnswer answer : answers) {
            if (answer.getQuestion() == null || answer.getQuestion().getSkill() != skill || answer.getIsCorrect() == null) {
                continue;
            }
            responses.add(new BayesCat.Response(difficulty(answer), answer.getIsCorrect()));
        }
        if (pending != null && pending.getSkill() == skill && pendingCorrect != null) {
            responses.add(new BayesCat.Response(difficulty(pending), pendingCorrect));
        }
        return cat.posterior(responses);
    }

    /**
     * EAP ability, SD and CEFR of one skill. The CEFR is the band with the most posterior mass, at most one level
     * above the hardest question the learner actually answered, so a few lucky answers cannot claim C2.
     */
    public AbilityEstimate abilityEstimate(List<PlacementTestAnswer> answers, Skill skill) {
        double[] weights = posterior(answers, skill, null, null);
        BayesCat.Estimate estimate = cat.estimate(weights);
        double[] bands = cat.bandProbabilities(weights, anchors);
        Map<CefrLevel, Double> probabilities = new EnumMap<>(CefrLevel.class);
        int best = 0;
        for (int i = 0; i < bands.length && i < CefrLevel.values().length; i++) {
            probabilities.put(CefrLevel.values()[i], Math.round(bands[i] * 1000) / 1000.0);
            if (bands[i] > bands[best]) best = i;
        }
        int answered = 0;
        int hardest = -1;
        for (PlacementTestAnswer answer : answers) {
            if (answer.getQuestion() == null || answer.getQuestion().getSkill() != skill) continue;
            answered++;
            if (answer.getQuestion().getCefrLevel() != null) {
                hardest = Math.max(hardest, answer.getQuestion().getCefrLevel().ordinal());
            }
        }
        if (hardest >= 0) best = Math.min(best, Math.min(hardest + 1, CefrLevel.values().length - 1));
        return new AbilityEstimate(estimate.ability(), estimate.sd(), CefrLevel.values()[best], probabilities, answered,
                estimate.boundaryMass());
    }

    /** CEFR band of the current point estimate, kept on the session's per-skill level columns during the test. */
    public void updateBayesianEstimate(PlacementTestSession session, Skill skill, double[] weights, boolean isCorrect,
                                       int questionLimit) {
        setSkillEstimate(session, skill, CefrLevel.values()[Math.min(CefrLevel.values().length - 1,
                BayesCat.band(cat.estimate(weights).ability(), anchors))]);
        session.setCurrentWrongStreak(isCorrect ? 0 : session.getCurrentWrongStreak() + 1);
        double progress = (session.getCurrentQuestionIndex() / (double) questionLimit) * 100.0;
        session.setProgressPercent(BigDecimal.valueOf(Math.min(progress, 100.0)));
    }

    /**
     * Position of an ability on the whole CEFR scale, 0–100 (from the lower edge of A1 to the upper edge of C2).
     * Replaces the share of right answers, which an adaptive test keeps near 50% for every learner.
     */
    public short scalePosition(double ability) {
        double low = anchors.getFirst() - (anchors.get(1) - anchors.getFirst()) / 2;
        double high = anchors.getLast() + (anchors.getLast() - anchors.get(anchors.size() - 2)) / 2;
        return (short) Math.round(Math.max(0, Math.min(100, (ability - low) / (high - low) * 100)));
    }

    public double anchor(CefrLevel level) {
        return anchors.get((level == null ? CefrLevel.A2 : level).ordinal());
    }

    public List<Double> anchors() {
        return anchors;
    }

    public Skill getTargetSkill(int answeredCount) {
        return SKILL_BLUEPRINT[answeredCount % SKILL_BLUEPRINT.length];
    }

    public CefrLevel getSkillEstimate(PlacementTestSession session, Skill skill) {
        CefrLevel estimate = switch (skill) {
            case VOCABULARY -> session.getVocabCefrEstimate();
            case GRAMMAR -> session.getGrammarCefrEstimate();
            case READING -> session.getReadingCefrEstimate();
            case LISTENING -> session.getListeningCefrEstimate();
            case PRONUNCIATION -> session.getPronunciationCefrEstimate();
        };
        return estimate != null ? estimate : START_LEVEL;
    }

    public void setSkillEstimate(PlacementTestSession session, Skill skill, CefrLevel level) {
        switch (skill) {
            case VOCABULARY -> session.setVocabCefrEstimate(level);
            case GRAMMAR -> session.setGrammarCefrEstimate(level);
            case READING -> session.setReadingCefrEstimate(level);
            case LISTENING -> session.setListeningCefrEstimate(level);
            case PRONUNCIATION -> session.setPronunciationCefrEstimate(level);
        }
    }

    public Map<Skill, CefrLevel> getAllSkillEstimates(PlacementTestSession session) {
        Map<Skill, CefrLevel> estimates = new EnumMap<>(Skill.class);
        for (Skill skill : SKILL_BLUEPRINT) {
            estimates.put(skill, getSkillEstimate(session, skill));
        }
        return estimates;
    }

    public void updateSkillCatState(
            PlacementTestSession session,
            Skill skill,
            boolean isCorrect,
            int questionLimit) {
        CefrLevel[] levels = CefrLevel.values();
        int idx = getSkillEstimate(session, skill).ordinal();

        if (isCorrect) {
            if (idx < levels.length - 1) {
                setSkillEstimate(session, skill, levels[idx + 1]);
            }
            session.setCurrentWrongStreak(0);
        } else {
            if (idx > 0) {
                setSkillEstimate(session, skill, levels[idx - 1]);
            }
            session.setCurrentWrongStreak(session.getCurrentWrongStreak() + 1);
        }

        double progress = (session.getCurrentQuestionIndex() / (double) questionLimit) * 100.0;
        session.setProgressPercent(BigDecimal.valueOf(Math.min(progress, 100.0)));
    }

    public SessionScore scoreSession(PlacementTestSession session, List<PlacementTestAnswer> answers) {
        if (isBayesian(session)) {
            return scoreBayesian(session, answers);
        }
        SkillScores scores = resultFactory.calculateAllSkills(answers);
        // Bound each estimate by the hardest level the learner actually saw so an A2->C1 streak cannot report C2.
        Map<Skill, CefrLevel> skillCefrs = getEvidenceBoundedSkillEstimates(session, answers);
        CefrLevel overall = resultFactory.calculateFinalCefrMedian(skillCefrs);
        return new SessionScore(overall, skillCefrs, scores);
    }

    private SessionScore scoreBayesian(PlacementTestSession session, List<PlacementTestAnswer> answers) {
        Map<Skill, AbilityEstimate> abilities = new EnumMap<>(Skill.class);
        for (Skill skill : IRT_SKILLS) {
            abilities.put(skill, abilityEstimate(answers, skill));
        }
        Map<Skill, CefrLevel> skillCefrs = getEvidenceBoundedSkillEstimates(session, answers);
        abilities.forEach((skill, estimate) -> skillCefrs.put(skill, estimate.cefr()));
        Map<Skill, List<PlacementTestAnswer>> pronunciation = new EnumMap<>(Skill.class);
        pronunciation.put(Skill.PRONUNCIATION, answers.stream()
                .filter(answer -> answer.getQuestion() != null && answer.getQuestion().getSkill() == Skill.PRONUNCIATION)
                .toList());
        SkillScores scores = SkillScores.builder()
                .vocab(scalePosition(abilities.get(Skill.VOCABULARY).ability()))
                .grammar(scalePosition(abilities.get(Skill.GRAMMAR).ability()))
                .reading(scalePosition(abilities.get(Skill.READING).ability()))
                .listening(scalePosition(abilities.get(Skill.LISTENING).ability()))
                .pronunciation(resultFactory.calculatePronunciationScore(pronunciation.get(Skill.PRONUNCIATION)))
                .build();
        CefrLevel overall = resultFactory.calculateFinalCefrMedian(skillCefrs);
        return new SessionScore(overall, skillCefrs, scores, abilities, session.getModelVersion());
    }

    public boolean isLegacySession(PlacementTestSession session) {
        return session.getVocabCefrEstimate() == null
                && session.getGrammarCefrEstimate() == null
                && session.getReadingCefrEstimate() == null
                && session.getListeningCefrEstimate() == null
                && session.getPronunciationCefrEstimate() == null;
    }

    private Map<Skill, CefrLevel> getEvidenceBoundedSkillEstimates(
            PlacementTestSession session,
            List<PlacementTestAnswer> answers) {
        Map<Skill, CefrLevel> estimates = getAllSkillEstimates(session);
        Map<Skill, CefrLevel> hardestSeen = new EnumMap<>(Skill.class);
        for (PlacementTestAnswer answer : answers) {
            if (answer.getQuestion() == null
                    || answer.getQuestion().getSkill() == null
                    || answer.getQuestion().getCefrLevel() == null) {
                continue;
            }
            hardestSeen.merge(
                    answer.getQuestion().getSkill(),
                    answer.getQuestion().getCefrLevel(),
                    (left, right) -> left.ordinal() >= right.ordinal() ? left : right);
        }
        for (Skill skill : SKILL_BLUEPRINT) {
            CefrLevel evidenceCeiling = hardestSeen.get(skill);
            CefrLevel estimate = estimates.get(skill);
            if (evidenceCeiling != null && estimate.ordinal() > evidenceCeiling.ordinal()) {
                estimates.put(skill, evidenceCeiling);
            }
        }
        return estimates;
    }
}

