package com.example.english_app.service.ipa;

import com.example.english_app.dto.response.PronunciationScoreResult;
import com.example.english_app.dto.response.ipa.PhonemeScoreDto;
import com.example.english_app.dto.response.ipa.PronunciationResultResponse;
import com.example.english_app.dto.response.ipa.SyllableScoreDto;
import com.example.english_app.entity.ipa.IpaExampleWord;
import com.example.english_app.entity.ipa.PronunciationPracticeLog;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.ipa.IpaExampleWordRepository;
import com.example.english_app.service.audio.AudioAssessmentPort;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

@Service
@RequiredArgsConstructor
@Slf4j
public class IpaPronunciationServiceImpl implements IpaPronunciationService {

    static final short MIN_SCORE_FOR_XP = IpaPronunciationStore.MIN_SCORE_FOR_XP;
    static final int XP_LOW = IpaPronunciationStore.XP_LOW;
    static final int XP_MEDIUM = IpaPronunciationStore.XP_MEDIUM;
    static final int XP_HIGH = IpaPronunciationStore.XP_HIGH;
    static final int DAILY_XP_CAP = IpaPronunciationStore.DAILY_XP_CAP;

    private final AudioAssessmentPort audioAssessmentPort;
    private final IpaExampleWordRepository exampleWordRepository;
    private final ObjectMapper objectMapper;
    private final IpaPronunciationStore pronunciationStore;

    @Value("${ipa.practice.max-attempts-per-minute:20}")
    private int maxAttemptsPerMinute = 20;

    private final Map<String, AtomicInteger> burstCounters = new ConcurrentHashMap<>();
    private final AtomicLong activeMinuteSlot = new AtomicLong(-1L);

    @Override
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

        String scoreColor = azureResult.getScoreColor() != null ? azureResult.getScoreColor() : "GRAY";

        List<PhonemeScoreDto> phonemes;
        if (azureResult.getPhonemes() != null && !azureResult.getPhonemes().isEmpty()) {
            phonemes = azureResult.getPhonemes().stream()
                    .map(p -> new PhonemeScoreDto(
                            p.phoneme(),
                            p.accuracyScore(),
                            p.errorType(),
                            classifyColor(p.accuracyScore())
                    ))
                    .toList();
        } else {
            phonemes = List.of(new PhonemeScoreDto(
                    exampleWord.getIpaTranscription(),
                    azureResult.getAccuracyScore(),
                    scoreColor
            ));
        }

        List<SyllableScoreDto> syllables = (azureResult.getSyllables() != null && !azureResult.getSyllables().isEmpty())
                ? azureResult.getSyllables().stream()
                        .map(s -> new SyllableScoreDto(s.syllable(), s.accuracyScore()))
                        .toList()
                : List.of();

        int syllableCount = !syllables.isEmpty() ? syllables.size() : countSyllables(exampleWord.getWord());
        Boolean stressCorrect = calculateStressCorrect(syllableCount, azureResult.getOverallScore());

        String phonemeJson = serializeToJson(phonemes);

        Short phonemeId = exampleWord.getPhoneme() != null ? exampleWord.getPhoneme().getId() : null;
        PronunciationPracticeLog savedLog = pronunciationStore.recordAssessmentResult(
                studentId,
                exampleWordId,
                phonemeId,
                azureResult.getOverallScore(),
                azureResult.getFluencyScore(),
                azureResult.getCompletenessScore(),
                stressCorrect,
                phonemeJson
        );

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
                phonemes,
                syllables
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

    static int tierXp(Short overallScore) {
        return IpaPronunciationStore.tierXp(overallScore);
    }

    private byte[] readBytes(MultipartFile audio) {
        try {
            return audio.getBytes();
        } catch (IOException e) {
            throw new AppException(ErrorCode.AUDIO_PROCESSING_FAILED);
        }
    }

    private Boolean calculateStressCorrect(int syllableCount, Short overallScore) {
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

    private String classifyColor(Short score) {
        if (score == null) return "GRAY";
        if (score >= 80) return "GREEN";
        if (score >= 60) return "YELLOW";
        return "RED";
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
