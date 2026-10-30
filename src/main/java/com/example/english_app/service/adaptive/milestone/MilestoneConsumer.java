package com.example.english_app.service.adaptive.milestone;

import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.adaptive.LearningEvent;
import com.example.english_app.entity.enums.LearnerEvidenceSource;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.repository.adaptive.LearnerMilestoneStore;
import com.example.english_app.repository.adaptive.LearnerProfileRepository;
import com.example.english_app.repository.adaptive.LearnerSkillStateRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.service.adaptive.event.LearningEventConsumer;
import com.example.english_app.service.adaptive.event.LearningEventConsumerStage;
import com.example.english_app.service.notification.NotificationOutboxService;
import com.example.english_app.util.StreakCalculator;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class MilestoneConsumer implements LearningEventConsumer {

    private static final Set<LearningEventType> STATE_EVENTS = EnumSet.of(
            LearningEventType.PLACEMENT_COMPLETED,
            LearningEventType.VOCAB_REVIEWED,
            LearningEventType.VOCAB_ROUND_COMPLETED,
            LearningEventType.PRONUNCIATION_PRACTICED,
            LearningEventType.SPEAKING_SESSION_EVALUATED,
            LearningEventType.SKILL_EXERCISE_COMPLETED,
            LearningEventType.ASSIGNMENT_GRADED);
    private static final Set<LearningEventType> ROADMAP_EVENTS = EnumSet.of(
            LearningEventType.ROADMAP_MODULE_COMPLETED,
            LearningEventType.ROADMAP_WEEK_COMPLETED,
            LearningEventType.ROADMAP_COMPLETED);

    private final LearnerProfileRepository profileRepository;
    private final LearnerSkillStateRepository skillRepository;
    private final StudentStatRepository statRepository;
    private final MilestoneDetector detector;
    private final LearnerMilestoneStore milestoneStore;
    private final MilestoneCatalog catalog;
    private final NotificationOutboxService notificationOutboxService;
    private final ObjectMapper objectMapper;

    @Override
    public LearningEventConsumerStage stage() {
        return LearningEventConsumerStage.MILESTONE;
    }

    @Override
    public boolean supports(LearningEventType eventType) {
        return STATE_EVENTS.contains(eventType) || ROADMAP_EVENTS.contains(eventType);
    }

    @Override
    public void apply(LearningEvent event) {
        List<MilestoneCandidate> candidates = ROADMAP_EVENTS.contains(event.getEventType())
                ? List.of(detector.detectRoadmap(event.getEventType(), event.getPayload()))
                : stateCandidates(event.getStudentId());

        List<MilestoneCandidate> inserted = candidates.stream()
                .filter(candidate -> milestoneStore.insertIfAbsent(
                        event.getStudentId(),
                        candidate.type(),
                        candidate.key(),
                        event.getOccurredAt(),
                        payload(candidate),
                        event.getEventId()))
                .toList();

        inserted.stream()
                .map(candidate -> catalog.notification(candidate)
                        .map(message -> new NotificationCandidate(candidate, message)))
                .flatMap(Optional::stream)
                .max(Comparator.comparingInt(value -> value.message().priority()))
                .ifPresent(value -> enqueueNotification(event.getStudentId(), value));
    }

    private void enqueueNotification(Long studentId, NotificationCandidate value) {
        String idempotencyKey = "milestone:" + studentId + ":"
                + value.candidate().type() + ":" + value.candidate().key();
        if (value.message().target() != null) {
            notificationOutboxService.enqueue(
                    studentId,
                    NotificationType.SYSTEM,
                    value.message().title(),
                    value.message().body(),
                    idempotencyKey,
                    value.message().target());
            return;
        }
        notificationOutboxService.enqueue(
                studentId,
                NotificationType.SYSTEM,
                value.message().title(),
                value.message().body(),
                idempotencyKey);
    }

    private List<MilestoneCandidate> stateCandidates(Long studentId) {
        LearnerProfile profile = profileRepository.findById(studentId).orElse(null);
        if (profile == null) {
            // Practice before placement deliberately has no learner profile and no milestones.
            return List.of();
        }
        List<MilestoneDetector.SkillMastery> practisedSkills = skillRepository
                .findByStudentIdOrderBySkillAsc(studentId).stream()
                .filter(state -> state.getSource() == LearnerEvidenceSource.PRACTICE)
                .map(this::skillMastery)
                .toList();
        return detector.detectState(
                StreakCalculator.activeStreak(statRepository.findByStudentId(studentId).orElse(null)),
                profile.getTotalActivities() == null ? 0 : profile.getTotalActivities(),
                practisedSkills);
    }

    private MilestoneDetector.SkillMastery skillMastery(LearnerSkillState state) {
        return new MilestoneDetector.SkillMastery(state.getSkill().name(), state.getMastery());
    }

    private String payload(MilestoneCandidate candidate) {
        try {
            return objectMapper.writeValueAsString(candidate.payload());
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize milestone payload", exception);
        }
    }

    private record NotificationCandidate(
            MilestoneCandidate candidate,
            MilestoneCatalog.NotificationMessage message) {
    }
}
