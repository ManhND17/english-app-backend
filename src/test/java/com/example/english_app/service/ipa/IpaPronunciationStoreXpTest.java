package com.example.english_app.service.ipa;

import com.example.english_app.entity.user.User;
import com.example.english_app.entity.ipa.PronunciationPracticeLog;
import com.example.english_app.event.PronunciationCompletedEvent;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository.WordMaxScoreProjection;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.adaptive.event.LearningActivityEvents;
import com.example.english_app.service.systemsetting.DefaultSystemSettings;
import com.example.english_app.service.systemsetting.config.PronunciationXpConfig;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The XP of a pronunciation attempt follows the admin-configured tiers and daily cap. */
class IpaPronunciationStoreXpTest {

    private static final long STUDENT = 7L;
    private static final long WORD = 10L;

    private final PronunciationPracticeLogRepository logs = mock(PronunciationPracticeLogRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);

    IpaPronunciationStoreXpTest() {
        when(users.findByIdForUpdate(STUDENT)).thenReturn(Optional.of(User.builder().id(STUDENT).build()));
        when(logs.save(any(PronunciationPracticeLog.class))).thenAnswer(call -> {
            PronunciationPracticeLog log = call.getArgument(0);
            log.setId(99L);
            return log;
        });
    }

    private IpaPronunciationStore store(PronunciationXpConfig config) {
        return new IpaPronunciationStore(logs, users, mock(StudentStatRepository.class), publisher,
                mock(LearningActivityEvents.class), DefaultSystemSettings.with(config));
    }

    private static WordMaxScoreProjection earlier(long wordId, int score) {
        return new WordMaxScoreProjection() {
            @Override
            public Long getRefId() {
                return wordId;
            }

            @Override
            public Short getMaxScore() {
                return (short) score;
            }
        };
    }

    private int awardedFor(PronunciationXpConfig config, int score) {
        store(config).recordAssessmentResult(STUDENT, WORD, (short) 1, (short) score, (short) 80, (short) 80, true, "[]");
        return mockingDetails(publisher).getInvocations().stream()
                .map(invocation -> invocation.getArgument(0))
                .filter(PronunciationCompletedEvent.class::isInstance)
                .mapToInt(event -> ((PronunciationCompletedEvent) event).getXpReward())
                .sum();
    }

    @Test
    void defaultsAwardTheOriginalTierAmounts() {
        assertThat(awardedFor(PronunciationXpConfig.DEFAULT, 85)).isEqualTo(20);
    }

    @Test
    void awardsTheConfiguredTierAmount() {
        var config = new PronunciationXpConfig(50, 70, 90, 3, 6, 9, 100);

        assertThat(awardedFor(config, 75)).isEqualTo(6);
    }

    @Test
    void awardsNothingBelowTheConfiguredMinimumScore() {
        var config = new PronunciationXpConfig(50, 70, 90, 3, 6, 9, 100);

        assertThat(awardedFor(config, 49)).isZero();
        verify(publisher, never()).publishEvent(any(PronunciationCompletedEvent.class));
    }

    @Test
    void theConfiguredDailyCapLimitsWhatIsLeftToday() {
        var config = new PronunciationXpConfig(40, 60, 80, 10, 15, 20, 25);
        when(logs.findDailyWordMaxScores(anyLong(), any(), any())).thenReturn(List.of(earlier(11L, 85)));

        assertThat(awardedFor(config, 85)).isEqualTo(5);
    }

    @Test
    void awardsNothingOnceTheConfiguredDailyCapIsReached() {
        var config = new PronunciationXpConfig(40, 60, 80, 10, 15, 20, 20);
        when(logs.findDailyWordMaxScores(anyLong(), any(), any())).thenReturn(List.of(earlier(11L, 85)));

        assertThat(awardedFor(config, 85)).isZero();
    }

    @Test
    void improvingOnAWordEarnsOnlyTheDifferenceBetweenTiers() {
        var config = new PronunciationXpConfig(40, 60, 80, 10, 15, 20, 100);
        when(logs.findDailyWordMaxScores(anyLong(), any(), any())).thenReturn(List.of(earlier(WORD, 65)));

        assertThat(awardedFor(config, 85)).isEqualTo(5);
    }
}
