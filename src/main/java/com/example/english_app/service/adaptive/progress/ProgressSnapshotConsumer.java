package com.example.english_app.service.adaptive.progress;

import com.example.english_app.entity.adaptive.LearningEvent;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.service.adaptive.event.LearningEventConsumer;
import com.example.english_app.service.adaptive.event.LearningEventConsumerStage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.Set;

/** Keeps the snapshot of the day the event happened in line with the learner state (F6). */
@Component
@RequiredArgsConstructor
public class ProgressSnapshotConsumer implements LearningEventConsumer {

    private static final Set<LearningEventType> SUPPORTED_EVENTS = EnumSet.of(
            LearningEventType.PLACEMENT_COMPLETED,
            LearningEventType.VOCAB_REVIEWED,
            LearningEventType.VOCAB_ROUND_COMPLETED,
            LearningEventType.PRONUNCIATION_PRACTICED,
            LearningEventType.SPEAKING_SESSION_EVALUATED,
            LearningEventType.SKILL_EXERCISE_COMPLETED,
            LearningEventType.ASSIGNMENT_GRADED,
            LearningEventType.ROADMAP_GENERATED,
            LearningEventType.ROADMAP_MODULE_COMPLETED,
            LearningEventType.ROADMAP_WEEK_COMPLETED,
            LearningEventType.ROADMAP_COMPLETED);

    private final ProgressSnapshotWriter writer;

    @Override
    public LearningEventConsumerStage stage() {
        return LearningEventConsumerStage.PROGRESS_SNAPSHOT;
    }

    @Override
    public boolean supports(LearningEventType eventType) {
        return SUPPORTED_EVENTS.contains(eventType);
    }

    /** The day of the event, not of processing: an event processed after midnight still belongs to its day. */
    @Override
    public void apply(LearningEvent event) {
        writer.write(event.getStudentId(), event.getOccurredAt().toLocalDate());
    }
}
