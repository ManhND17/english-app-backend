package com.example.english_app.service.adaptive.learner;

import com.example.english_app.config.AdaptiveLearnerProperties;
import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.adaptive.LearningEvent;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerEvidenceSource;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.enums.MasteryTrend;
import com.example.english_app.repository.adaptive.LearnerProfileRepository;
import com.example.english_app.repository.adaptive.LearnerSkillStateRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.repository.adaptive.TodayPlanRepository;
import com.example.english_app.service.adaptive.progress.ProgressSnapshotConsumer;
import com.example.english_app.service.adaptive.progress.ProgressSnapshotWriter;
import com.example.english_app.service.adaptive.recommendation.TodayPlanInvalidationConsumer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LearnerProfileServiceTest {

    private static final long STUDENT = 7L;

    @Mock private LearnerProfileRepository profileRepository;
    @Mock private LearnerSkillStateRepository skillRepository;
    @Mock private OnboardingRepository onboardingRepository;

    private LearnerProfileService service;
    private LearnerProfile profile;

    @BeforeEach
    void setUp() {
        service = new LearnerProfileService(profileRepository, skillRepository, onboardingRepository,
                new AdaptiveLearnerProperties());
        profile = LearnerProfile.builder().studentId(STUDENT).profileVersion(3L).totalActivities(0)
                .createdAt(LocalDateTime.now()).updatedAt(LocalDateTime.now()).build();
        when(profileRepository.findById(STUDENT)).thenReturn(Optional.of(profile));
        when(skillRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void practiceMovesMasteryByEmaAndRecentScoreFaster() {
        LearnerSkillState state = placementState(LearnerSkill.PRONUNCIATION, 50);
        stubState(state);

        service.applyPractice(event(LearningEventType.PRONUNCIATION_PRACTICED, (short) 90, null));

        assertThat(state.getMastery()).isEqualByComparingTo("54.80");
        assertThat(state.getRecentScore()).isEqualByComparingTo("70.00");
        assertThat(state.getConfidence()).isEqualByComparingTo("0.113");
        assertThat(state.getTrend()).isEqualTo(MasteryTrend.UP);
        assertThat(state.getSource()).isEqualTo(LearnerEvidenceSource.PRACTICE);
        assertThat(state.getEvidenceCount()).isEqualTo(1);
        assertThat(profile.getProfileVersion()).isEqualTo(4L);
        assertThat(profile.getTotalActivities()).isEqualTo(1);
    }

    @Test
    void firstObservationOfASkillBecomesItsMastery() {
        when(skillRepository.findByStudentIdAndSkill(STUDENT, LearnerSkill.SPEAKING)).thenReturn(Optional.empty());

        service.applyPractice(event(LearningEventType.SPEAKING_SESSION_EVALUATED, (short) 70, null));

        verify(skillRepository).save(org.mockito.ArgumentMatchers.argThat(state ->
                state.getSkill() == LearnerSkill.SPEAKING
                        && state.getMastery().compareTo(new BigDecimal("70")) == 0
                        && state.getTrend() == MasteryTrend.STABLE));
    }

    @Test
    void firstSkillExerciseStartsFromThePlacementScore() {
        LearnerSkillState reading = placementState(LearnerSkill.READING, 50);
        stubState(reading);

        service.applyPractice(skillExercise(LearnerSkill.READING, 90, exercisePayload(6, false)));

        assertThat(reading.getMastery()).isEqualByComparingTo("54.80");
        assertThat(reading.getSource()).isEqualTo(LearnerEvidenceSource.PRACTICE);
    }

    @Test
    void repeatWithinTheWindowWeighsHalf() {
        LearnerSkillState grammar = placementState(LearnerSkill.GRAMMAR, 50);
        stubState(grammar);

        service.applyPractice(skillExercise(LearnerSkill.GRAMMAR, 90, exercisePayload(6, true)));

        assertThat(grammar.getMastery()).isEqualByComparingTo("52.40");
    }

    @Test
    void listeningPlayedTooOftenWeighsHalf() {
        LearnerSkillState listening = placementState(LearnerSkill.LISTENING, 50);
        stubState(listening);
        ObjectNode payload = exercisePayload(8, false).put("listenCount", 3).put("maxListens", 2);

        service.applyPractice(skillExercise(LearnerSkill.LISTENING, 90, payload));

        assertThat(listening.getMastery()).isEqualByComparingTo("53.20");
    }

    @Test
    void vocabularyReviewUsesTheRatingScale() {
        LearnerSkillState state = placementState(LearnerSkill.VOCABULARY, 75);
        stubState(state);
        ObjectNode payload = new ObjectMapper().createObjectNode().put("rating", "AGAIN");

        service.applyPractice(event(LearningEventType.VOCAB_REVIEWED, null, payload));

        assertThat(state.getMastery()).isEqualByComparingTo("70.50");
        assertThat(state.getTrend()).isEqualTo(MasteryTrend.DOWN);
    }

    @Test
    void placementDoesNotOverwriteAPracticedSkill() {
        LearnerSkillState practiced = placementState(LearnerSkill.VOCABULARY, 82);
        practiced.setSource(LearnerEvidenceSource.PRACTICE);
        stubState(practiced);
        ObjectNode payload = new ObjectMapper().createObjectNode().put("overallCefr", "B1");
        payload.putObject("skills").putObject("VOCABULARY").put("score", 40).put("cefr", "A2");

        service.applyPlacement(event(LearningEventType.PLACEMENT_COMPLETED, null, payload));

        assertThat(practiced.getMastery()).isEqualByComparingTo("82");
        assertThat(practiced.getSource()).isEqualTo(LearnerEvidenceSource.PRACTICE);
    }

    @Test
    void finalTestOverwritesPracticedSkillUpdatesCefrSourceAndLeavesSpeakingUntouched() {
        LearnerSkillState practicedVocab = placementState(LearnerSkill.VOCABULARY, 55);
        practicedVocab.setSource(LearnerEvidenceSource.PRACTICE);
        practicedVocab.setEvidenceCount(6);
        practicedVocab.setEvidenceWeight(new BigDecimal("2.400"));

        LearnerSkillState speaking = placementState(LearnerSkill.SPEAKING, 72);
        speaking.setSource(LearnerEvidenceSource.PRACTICE);
        speaking.setConfidence(new BigDecimal("0.600"));

        when(skillRepository.findByStudentIdAndSkill(STUDENT, LearnerSkill.VOCABULARY))
                .thenReturn(Optional.of(practicedVocab));
        when(skillRepository.findByStudentIdOrderBySkillAsc(STUDENT))
                .thenReturn(List.of(practicedVocab, speaking));

        ObjectNode payload = new ObjectMapper().createObjectNode()
                .put("overallCefr", "B2")
                .put("assessmentId", 77L)
                .put("roadmapVersion", 2);
        ObjectNode skills = payload.putObject("skills");
        skills.putObject("VOCABULARY").put("score", 84).put("cefr", "B2");
        skills.putObject("SPEAKING").put("score", 20).put("cefr", "A1");

        LearningEvent finalEvent = event(LearningEventType.FINAL_TEST_COMPLETED, null, payload);
        LearnerModelConsumer consumer = new LearnerModelConsumer(service);
        assertThat(consumer.supports(LearningEventType.FINAL_TEST_COMPLETED)).isTrue();
        consumer.apply(finalEvent);

        assertThat(profile.getCefrLevel()).isEqualTo(CefrLevel.B2);
        assertThat(profile.getCefrSource()).isEqualTo("FINAL_TEST");
        assertThat(profile.getProfileVersion()).isEqualTo(4L);

        assertThat(practicedVocab.getCefrLevel()).isEqualTo(CefrLevel.B2);
        assertThat(practicedVocab.getMastery()).isEqualByComparingTo("84.00");
        assertThat(practicedVocab.getRecentScore()).isEqualByComparingTo("84.00");
        assertThat(practicedVocab.getConfidence()).isEqualByComparingTo("0.800");
        assertThat(practicedVocab.getSource()).isEqualTo(LearnerEvidenceSource.PRACTICE);
        assertThat(practicedVocab.getEvidenceCount()).isEqualTo(6);

        assertThat(speaking.getMastery()).isEqualByComparingTo("72");
        verify(skillRepository, never()).findByStudentIdAndSkill(STUDENT, LearnerSkill.SPEAKING);
    }

    @Test
    void finalTestNeverLowersConfidenceAndDownstreamConsumersSupportFinalTestCompleted() {
        LearnerSkillState heavilyPracticed = placementState(LearnerSkill.READING, 60);
        heavilyPracticed.setSource(LearnerEvidenceSource.PRACTICE);
        heavilyPracticed.setEvidenceWeight(new BigDecimal("15.000"));
        heavilyPracticed.setConfidence(new BigDecimal("0.950"));
        stubState(heavilyPracticed);

        ObjectNode payload = new ObjectMapper().createObjectNode().put("overallCefr", "B1");
        payload.putObject("skills").putObject("READING").put("score", 70).put("cefr", "B1");
        LearningEvent finalEvent = event(LearningEventType.FINAL_TEST_COMPLETED, null, payload);

        service.applyFinalTest(finalEvent);

        assertThat(heavilyPracticed.getConfidence()).isGreaterThanOrEqualTo(new BigDecimal("0.950"));

        ProgressSnapshotWriter snapshotWriter = mock(ProgressSnapshotWriter.class);
        ProgressSnapshotConsumer snapshotConsumer = new ProgressSnapshotConsumer(snapshotWriter);
        assertThat(snapshotConsumer.supports(LearningEventType.FINAL_TEST_COMPLETED)).isTrue();
        snapshotConsumer.apply(finalEvent);
        verify(snapshotWriter).write(STUDENT, finalEvent.getOccurredAt().toLocalDate());

        TodayPlanRepository planRepository = mock(TodayPlanRepository.class);
        TodayPlanInvalidationConsumer planConsumer = new TodayPlanInvalidationConsumer(planRepository);
        assertThat(planConsumer.supports(LearningEventType.FINAL_TEST_COMPLETED)).isTrue();
    }

    @Test
    void practiceAfterPlacementNeverLowersConfidence() {
        LearnerSkillState state = LearnerSkillState.builder().studentId(STUDENT).skill(LearnerSkill.PRONUNCIATION)
                .source(LearnerEvidenceSource.PLACEMENT).confidence(BigDecimal.ZERO).evidenceWeight(BigDecimal.ZERO)
                .evidenceCount(0).trend(MasteryTrend.STABLE).updatedAt(LocalDateTime.now()).build();
        stubState(state);
        ObjectNode payload = new ObjectMapper().createObjectNode().put("overallCefr", "A2");
        payload.putObject("skills").putObject("PRONUNCIATION").put("score", 50).put("cefr", "A2");
        service.applyPlacement(event(LearningEventType.PLACEMENT_COMPLETED, null, payload));
        assertThat(state.getConfidence()).isEqualByComparingTo("0.300");

        service.applyPractice(event(LearningEventType.PRONUNCIATION_PRACTICED, (short) 90, null));

        assertThat(state.getConfidence()).isGreaterThan(new BigDecimal("0.300"));
    }

    @Test
    void practiceBeforePlacementIsSkippedInsteadOfFailingTheEvent() {
        when(profileRepository.findById(STUDENT)).thenReturn(Optional.empty());
        when(onboardingRepository.findByStudentId(STUDENT)).thenReturn(Optional.empty());

        service.applyPractice(event(LearningEventType.PRONUNCIATION_PRACTICED, (short) 90, null));

        verify(skillRepository, never()).save(any());
        verify(profileRepository, never()).save(any());
    }

    private void stubState(LearnerSkillState state) {
        when(skillRepository.findByStudentIdAndSkill(STUDENT, state.getSkill())).thenReturn(Optional.of(state));
        when(skillRepository.findByStudentIdOrderBySkillAsc(STUDENT)).thenReturn(List.of(state));
    }

    private LearnerSkillState placementState(LearnerSkill skill, int score) {
        return LearnerSkillState.builder()
                .studentId(STUDENT).skill(skill).source(LearnerEvidenceSource.PLACEMENT)
                .mastery(new BigDecimal(score)).recentScore(new BigDecimal(score))
                .confidence(new BigDecimal("0.300")).evidenceWeight(BigDecimal.ZERO).evidenceCount(0)
                .trend(MasteryTrend.STABLE).updatedAt(LocalDateTime.now()).build();
    }

    private ObjectNode exercisePayload(int totalCount, boolean repeat) {
        return new ObjectMapper().createObjectNode().put("totalCount", totalCount).put("repeatWithin24h", repeat);
    }

    private LearningEvent skillExercise(LearnerSkill skill, int score, ObjectNode payload) {
        LearningEvent event = event(LearningEventType.SKILL_EXERCISE_COMPLETED, (short) score, payload);
        event.setSkill(skill);
        return event;
    }

    private LearningEvent event(LearningEventType type, Short score, ObjectNode payload) {
        return LearningEvent.builder()
                .studentId(STUDENT).eventType(type).score(score)
                .payload(payload == null ? new ObjectMapper().createObjectNode() : payload)
                .occurredAt(LocalDateTime.now()).build();
    }
}
