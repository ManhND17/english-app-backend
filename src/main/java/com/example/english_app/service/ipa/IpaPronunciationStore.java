package com.example.english_app.service.ipa;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.entity.enums.PracticeType;
import com.example.english_app.entity.ipa.PronunciationPracticeLog;
import com.example.english_app.entity.user.User;
import com.example.english_app.event.PronunciationCompletedEvent;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository.WordMaxScoreProjection;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.adaptive.event.LearningActivityEvents;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
public class IpaPronunciationStore {

    static final short MIN_SCORE_FOR_XP = 40;
    static final int XP_LOW = 10;
    static final int XP_MEDIUM = 15;
    static final int XP_HIGH = 20;
    static final int DAILY_XP_CAP = 100;

    private final PronunciationPracticeLogRepository practiceLogRepository;
    private final UserRepository userRepository;
    private final StudentStatRepository studentStatRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final LearningActivityEvents learningActivityEvents;

    @Transactional
    public PronunciationPracticeLog recordAssessmentResult(
            Long studentId,
            Long exampleWordId,
            Short phonemeId,
            Short overallScore,
            Short fluencyScore,
            Short completenessScore,
            Boolean stressCorrect,
            String phonemeJson
    ) {
        User student = userRepository.findByIdForUpdate(studentId)
                .orElseGet(() -> userRepository.getReferenceById(studentId));
        int xp = calculateAwardedXp(studentId, exampleWordId, overallScore);

        PronunciationPracticeLog practiceLog = PronunciationPracticeLog.builder()
                .student(student)
                .practiceType(PracticeType.IPA_PHONEME)
                .refId(exampleWordId)
                .overallScore(overallScore)
                .fluencyScore(fluencyScore)
                .completenessScore(completenessScore)
                .stressCorrect(stressCorrect)
                .phonemeDetailJson(phonemeJson)
                .build();

        PronunciationPracticeLog savedLog = practiceLogRepository.save(practiceLog);

        if (xp > 0) {
            eventPublisher.publishEvent(new PronunciationCompletedEvent(studentId, xp, savedLog.getId()));
        }

        if (overallScore != null) {
            studentStatRepository.recordActivityDay(studentId, LocalDate.now(AppTimeZone.ZONE));
        }

        learningActivityEvents.pronunciationPracticed(
                studentId, savedLog.getId(), exampleWordId, phonemeId, overallScore);

        return savedLog;
    }

    private int calculateAwardedXp(Long studentId, Long exampleWordId, Short overallScore) {
        int currentTierXp = tierXp(overallScore);
        if (currentTierXp <= 0) {
            return 0;
        }

        LocalDate today = LocalDate.now(AppTimeZone.ZONE);
        LocalDateTime dayStart = today.atStartOfDay();
        LocalDateTime dayEnd = today.plusDays(1).atStartOfDay();

        List<WordMaxScoreProjection> dailyWordScores =
                practiceLogRepository.findDailyWordMaxScores(studentId, dayStart, dayEnd);
        if (dailyWordScores == null || dailyWordScores.isEmpty()) {
            return Math.min(currentTierXp, DAILY_XP_CAP);
        }

        int xpEarnedToday = 0;
        int previousWordXp = 0;
        for (WordMaxScoreProjection row : dailyWordScores) {
            int wordXp = tierXp(row.getMaxScore());
            xpEarnedToday += wordXp;
            if (exampleWordId.equals(row.getRefId())) {
                previousWordXp = wordXp;
            }
        }
        xpEarnedToday = Math.min(DAILY_XP_CAP, xpEarnedToday);

        int remainingDailyXp = Math.max(0, DAILY_XP_CAP - xpEarnedToday);
        int wordDeltaXp = Math.max(0, currentTierXp - previousWordXp);
        return Math.min(wordDeltaXp, remainingDailyXp);
    }

    static int tierXp(Short overallScore) {
        if (overallScore == null || overallScore < MIN_SCORE_FOR_XP) {
            return 0;
        }
        if (overallScore >= 80) {
            return XP_HIGH;
        }
        if (overallScore >= 60) {
            return XP_MEDIUM;
        }
        return XP_LOW;
    }
}
