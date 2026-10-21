package com.example.english_app.service.adaptive.activity;

import com.example.english_app.config.AdaptiveStudyTimeProperties;
import com.example.english_app.entity.adaptive.LearningEvent;
import com.example.english_app.entity.enums.DurationSource;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StudyTimeConsumerTest {

    private static final LocalDateTime OCCURRED = LocalDateTime.of(2026, 10, 9, 23, 50);

    private final StudentDailyActivityRepository repository = mock(StudentDailyActivityRepository.class);
    private final StudyTimeConsumer consumer = new StudyTimeConsumer(repository, new AdaptiveStudyTimeProperties());

    @Test
    void measuredDurationIsCappedPerActivity() {
        stubUpsert(1);

        consumer.apply(event(LearningEventType.SPEAKING_SESSION_EVALUATED, 2_000, DurationSource.MEASURED));

        verify(repository).accumulate(eq(7L), eq(LocalDate.of(2026, 10, 9)), eq(900), eq(0), any());
    }

    @Test
    void missingDurationUsesTheConfiguredEstimate() {
        stubUpsert(1);

        consumer.apply(event(LearningEventType.VOCAB_REVIEWED, null, null));

        verify(repository).accumulate(eq(7L), eq(LocalDate.of(2026, 10, 9)), eq(0), eq(10), any());
    }

    @Test
    void skillExerciseCountsItsMeasuredTimeOrTheEstimate() {
        stubUpsert(1);

        consumer.apply(event(LearningEventType.SKILL_EXERCISE_COMPLETED, 412, DurationSource.MEASURED));
        consumer.apply(event(LearningEventType.SKILL_EXERCISE_COMPLETED, null, null));

        verify(repository).accumulate(eq(7L), eq(LocalDate.of(2026, 10, 9)), eq(412), eq(0), any());
        verify(repository).accumulate(eq(7L), eq(LocalDate.of(2026, 10, 9)), eq(0), eq(300), any());
    }

    @Test
    void onlyPracticeEventsAreSupported() {
        assertThat(consumer.supports(LearningEventType.PRONUNCIATION_PRACTICED)).isTrue();
        assertThat(consumer.supports(LearningEventType.ASSIGNMENT_GRADED)).isFalse();
        assertThat(consumer.supports(LearningEventType.PLACEMENT_COMPLETED)).isFalse();
    }

    @Test
    void failedUpsertFailsTheEventSoItIsRetried() {
        stubUpsert(0);

        assertThatThrownBy(() -> consumer.apply(event(LearningEventType.VOCAB_REVIEWED, null, null)))
                .isInstanceOf(IllegalStateException.class);
    }

    private void stubUpsert(int affected) {
        when(repository.accumulate(anyLong(), any(), anyInt(), anyInt(), any())).thenReturn(affected);
    }

    private LearningEvent event(LearningEventType type, Integer seconds, DurationSource source) {
        return LearningEvent.builder()
                .studentId(7L).eventType(type).durationSeconds(seconds).durationSource(source)
                .occurredAt(OCCURRED).build();
    }
}
