package com.example.english_app.service.ipa;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.PronunciationScoreResult;
import com.example.english_app.dto.response.ipa.PhonemeScoreDto;
import com.example.english_app.dto.response.ipa.PronunciationResultResponse;
import com.example.english_app.entity.enums.PracticeType;
import com.example.english_app.entity.ipa.IpaExampleWord;
import com.example.english_app.entity.ipa.PronunciationPracticeLog;
import com.example.english_app.entity.user.User;
import com.example.english_app.event.PronunciationCompletedEvent;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.repository.ipa.IpaExampleWordRepository;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository.WordMaxScoreProjection;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.adaptive.event.LearningActivityEvents;
import com.example.english_app.service.audio.AudioAssessmentPort;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

@Service
@RequiredArgsConstructor
@Slf4j
public class IpaPronunciationServiceImpl implements IpaPronunciationService {

    static final short MIN_SCORE_FOR_XP = 40;
    static final int XP_LOW = 10;
    static final int XP_MEDIUM = 15;
    static final int XP_HIGH = 20;
    static final int DAILY_XP_CAP = 100;

    private final AudioAssessmentPort audioAssessmentPort;
    private final IpaExampleWordRepository exampleWordRepository;
    private final PronunciationPracticeLogRepository practiceLogRepository;
    private final UserRepository userRepository;
    private final StudentStatRepository studentStatRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;
    private final LearningActivityEvents learningActivityEvents;

    @Value("${ipa.practice.max-attempts-per-minute:20}")
    private int maxAttemptsPerMinute = 20;

    private final Map<String, AtomicInteger> burstCounters = new ConcurrentHashMap<>();
    private final AtomicLong activeMinuteSlot = new AtomicLong(-1L);

    @Override
    @Transactional
    public PronunciationResultResponse assess(Long studentId, Long exampleWordId, MultipartFile audio) {
        if (studentId == null) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
        enforceBurstLimit(studentId);

        IpaExampleWord exampleWord = exampleWordRepository.findById(exampleWordId)
                .orElseThrow(() -> new AppException(ErrorCode.EXAMPLE_WORD_NOT_FOUND));

        byte[] audioBytes = readBytes(audio);
        PronunciationScoreResult azureResult = audioAssessmentPort.assess(audioBytes, exampleWord.getWord());

        if ("UNAVAILABLE".equals(azureResult.getStatus())) {
            throw new AppException(ErrorCode.PRONUNCIATION_UNAVAILABLE);
        }

        Boolean stressCorrect = calculateStressCorrect(exampleWord.getWord(), azureResult.getOverallScore());
        String scoreColor = azureResult.getScoreColor() != null ? azureResult.getScoreColor() : "GRAY";
        List<PhonemeScoreDto> phonemes = List.of(new PhonemeScoreDto(
                exampleWord.getIpaTranscription(),
                azureResult.getAccuracyScore(),
                scoreColor
        ));
        String phonemeJson = serializeToJson(phonemes);

        User student = userRepository.findByIdForUpdate(studentId)
                .orElseGet(() -> userRepository.getReferenceById(studentId));
        int xp = calculateAwardedXp(studentId, exampleWordId, azureResult.getOverallScore());

        PronunciationPracticeLog practiceLog = PronunciationPracticeLog.builder()
                .student(student)
                .practiceType(PracticeType.IPA_PHONEME)
                .refId(exampleWordId)
                .overallScore(azureResult.getOverallScore())
                .fluencyScore(azureResult.getFluencyScore())
                .completenessScore(azureResult.getCompletenessScore())
                .stressCorrect(stressCorrect)
                .phonemeDetailJson(phonemeJson)
                .build();

        PronunciationPracticeLog savedLog = practiceLogRepository.save(practiceLog);

        if (xp > 0) {
            eventPublisher.publishEvent(new PronunciationCompletedEvent(studentId, xp, savedLog.getId()));
        }

        if (azureResult.getOverallScore() != null) {
            studentStatRepository.recordActivityDay(studentId, LocalDate.now(AppTimeZone.ZONE));
        }

        Short phonemeId = exampleWord.getPhoneme() != null ? exampleWord.getPhoneme().getId() : null;
        learningActivityEvents.pronunciationPracticed(
                studentId, savedLog.getId(), exampleWord.getId(), phonemeId, azureResult.getOverallScore());
        String scoreLevel = azureResult.getScoreLevel() != null ? azureResult.getScoreLevel() : "GOOD";

        return new PronunciationResultResponse(
                savedLog.getId(),
                exampleWord.getId(),
                phonemeId,
                azureResult.getOverallScore(),
                scoreLevel,
                azureResult.getFluencyScore(),
                azureResult.getCompletenessScore(),
                stressCorrect,
                phonemes
        );
    }

    private void enforceBurstLimit(Long studentId) {
        if (maxAttemptsPerMinute <= 0) {
            return;
        }
        long minuteSlot = System.currentTimeMillis() / 60_000L;
        long previousSlot = activeMinuteSlot.get();
        if (previousSlot != minuteSlot && activeMinuteSlot.compareAndSet(previousSlot, minuteSlot)) {
            String currentSuffix = ":m:" + minuteSlot;
            burstCounters.keySet().removeIf(key -> !key.endsWith(currentSuffix));
        }
        String key = studentId + ":m:" + minuteSlot;
        int currentCount = burstCounters.computeIfAbsent(key, ignored -> new AtomicInteger(0)).incrementAndGet();
        if (currentCount > maxAttemptsPerMinute) {
            throw ErrorCode.RATE_LIMIT_EXCEEDED.toException();
        }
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

    private byte[] readBytes(MultipartFile audio) {
        try {
            return audio.getBytes();
        } catch (IOException e) {
            throw new AppException(ErrorCode.AUDIO_PROCESSING_FAILED);
        }
    }

    // Azure FullText granularity omits syllable stress; overallScore >= 70 proxies stress accuracy on multi-syllable words.
    private Boolean calculateStressCorrect(String word, Short overallScore) {
        int syllableCount = countSyllables(word);
        if (syllableCount <= 1) {
            return null;
        }
        return overallScore != null && overallScore >= 70;
    }

    private int countSyllables(String word) {
        return (int) word.toLowerCase().chars()
                .filter(c -> "aeiou".indexOf(c) >= 0)
                .count();
    }

    private String serializeToJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize phoneme detail to JSON", e);
            return "[]";
        }
    }

    void setMaxAttemptsPerMinute(int maxAttemptsPerMinute) {
        this.maxAttemptsPerMinute = maxAttemptsPerMinute;
    }

    void resetBurstCounters() {
        burstCounters.clear();
        activeMinuteSlot.set(-1L);
    }
}
