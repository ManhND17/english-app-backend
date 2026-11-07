package com.example.english_app.service.ipa;

import com.example.english_app.dto.response.PronunciationScoreResult;
import com.example.english_app.dto.response.ipa.IpaPracticeDetailPayload;
import com.example.english_app.dto.response.ipa.PhonemeScoreDto;
import com.example.english_app.dto.response.ipa.PronunciationResultResponse;
import com.example.english_app.dto.response.ipa.SyllableScoreDto;
import com.example.english_app.entity.ipa.IpaExampleWord;
import com.example.english_app.entity.ipa.IpaPhoneme;
import com.example.english_app.entity.ipa.PronunciationPracticeLog;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.ipa.IpaExampleWordRepository;
import com.example.english_app.service.audio.AudioAssessmentPort;
import com.example.english_app.service.audio.AzureAudioAnalysisService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.service.classroom.CourseContentAccess;

@Service
@RequiredArgsConstructor
@Slf4j
public class IpaPronunciationServiceImpl implements IpaPronunciationService {

    static final short MIN_SCORE_FOR_XP = IpaPronunciationStore.MIN_SCORE_FOR_XP;
    static final int XP_LOW = IpaPronunciationStore.XP_LOW;
    static final int XP_MEDIUM = IpaPronunciationStore.XP_MEDIUM;
    static final int XP_HIGH = IpaPronunciationStore.XP_HIGH;
    static final int DAILY_XP_CAP = IpaPronunciationStore.DAILY_XP_CAP;

    private static final float TARGET_PHONEME_WEIGHT = 0.60f;
    private static final float WORD_SCORE_WEIGHT = 0.40f;
    private static final int FAILED_TARGET_PHONEME_SCORE_CAP = 65;

    private final AudioAssessmentPort audioAssessmentPort;
    private final IpaExampleWordRepository exampleWordRepository;
    private final ObjectMapper objectMapper;
    private final IpaPronunciationStore pronunciationStore;
    private final CourseContentAccess courseContentAccess;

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
                .filter(word -> courseContentAccess.usable(studentId, word.getContentScope(),
                        ModuleType.PRONUNCIATION, word.getId()))
                .orElseThrow(() -> new AppException(ErrorCode.EXAMPLE_WORD_NOT_FOUND));

        byte[] audioBytes = readBytes(audio);
        PronunciationScoreResult azureResult = audioAssessmentPort.assess(audioBytes, exampleWord.getWord());

        if ("UNAVAILABLE".equals(azureResult.getStatus())) {
            if (AzureAudioAnalysisService.FAILURE_NO_SPEECH.equals(azureResult.getFailureReason())) {
                throw ErrorCode.SPEAKING_AUDIO_NO_SPEECH.toException();
            }
            throw new AppException(ErrorCode.PRONUNCIATION_UNAVAILABLE);
        }

        IpaPhoneme targetPhoneme = exampleWord.getPhoneme();
        Short phonemeId = targetPhoneme != null ? targetPhoneme.getId() : null;
        String targetSymbol = targetPhoneme != null ? targetPhoneme.getSymbol() : null;
        String customTargetTip = targetPhoneme != null ? targetPhoneme.getPronunciationTipVi() : null;

        List<PhonemeScoreDto> phonemes = mapPhonemes(azureResult, exampleWord, targetSymbol, customTargetTip);
        List<SyllableScoreDto> syllables = mapSyllables(azureResult);

        Short effectiveOverallScore = computeTargetWeightedOverallScore(
                azureResult.getOverallScore(),
                targetSymbol,
                azureResult.getPhonemes()
        );

        int syllableCount = !syllables.isEmpty()
                ? syllables.size()
                : countSyllables(exampleWord.getWord(), exampleWord.getIpaTranscription());
        Boolean stressCorrect = calculateStressCorrect(
                syllables,
                exampleWord.getIpaTranscription(),
                syllableCount,
                effectiveOverallScore
        );

        IpaPracticeDetailPayload detailPayload = new IpaPracticeDetailPayload(
                azureResult.getAccuracyScore(),
                phonemes,
                syllables
        );
        String detailJson = serializeToJson(detailPayload);

        PronunciationPracticeLog savedLog = pronunciationStore.recordAssessmentResult(
                studentId,
                exampleWordId,
                phonemeId,
                effectiveOverallScore,
                azureResult.getFluencyScore(),
                azureResult.getCompletenessScore(),
                stressCorrect,
                detailJson
        );

        String scoreLevel = effectiveOverallScore != null
                ? PhonemeScoreDto.classifyScoreLevel(effectiveOverallScore)
                : (azureResult.getScoreLevel() != null ? azureResult.getScoreLevel() : "GOOD");

        return new PronunciationResultResponse(
                savedLog.getId(),
                exampleWord.getId(),
                phonemeId,
                effectiveOverallScore,
                scoreLevel,
                azureResult.getFluencyScore(),
                azureResult.getCompletenessScore(),
                stressCorrect,
                phonemes,
                syllables
        );
    }

    private List<PhonemeScoreDto> mapPhonemes(
            PronunciationScoreResult azureResult,
            IpaExampleWord exampleWord,
            String targetSymbol,
            String customTargetTip
    ) {
        if (azureResult.getPhonemes() != null && !azureResult.getPhonemes().isEmpty()) {
            return azureResult.getPhonemes().stream()
                    .map(p -> {
                        String tipOverride = (targetSymbol != null && IpaSymbolMatcher.matches(targetSymbol, p.phoneme()))
                                ? customTargetTip
                                : null;
                        return new PhonemeScoreDto(
                                p.phoneme(),
                                p.recognizedPhoneme(),
                                p.accuracyScore(),
                                p.errorType(),
                                tipOverride,
                                PhonemeScoreDto.classifyColor(p.accuracyScore())
                        );
                    })
                    .toList();
        }

        Short fallbackScore = azureResult.getAccuracyScore() != null
                ? azureResult.getAccuracyScore()
                : azureResult.getOverallScore();
        String fallbackColor = azureResult.getScoreColor() != null
                ? azureResult.getScoreColor()
                : PhonemeScoreDto.classifyColor(fallbackScore);

        return List.of(new PhonemeScoreDto(
                exampleWord.getIpaTranscription(),
                exampleWord.getIpaTranscription(),
                fallbackScore,
                null,
                customTargetTip,
                fallbackColor
        ));
    }

    private List<SyllableScoreDto> mapSyllables(PronunciationScoreResult azureResult) {
        if (azureResult.getSyllables() == null || azureResult.getSyllables().isEmpty()) {
            return List.of();
        }
        return azureResult.getSyllables().stream()
                .map(s -> new SyllableScoreDto(s.syllable(), s.accuracyScore()))
                .toList();
    }

    private Short computeTargetWeightedOverallScore(
            Short wordOverallScore,
            String targetSymbol,
            List<PronunciationScoreResult.PhonemeDetailResult> rawPhonemes
    ) {
        if (wordOverallScore == null || targetSymbol == null || rawPhonemes == null || rawPhonemes.isEmpty()) {
            return wordOverallScore;
        }
        List<String> symbols = rawPhonemes.stream()
                .map(PronunciationScoreResult.PhonemeDetailResult::phoneme)
                .toList();
        List<Short> scores = rawPhonemes.stream()
                .map(PronunciationScoreResult.PhonemeDetailResult::accuracyScore)
                .toList();

        OptionalInt targetScoreOpt = IpaSymbolMatcher.findTargetPhonemeScore(targetSymbol, symbols, scores);
        if (targetScoreOpt.isEmpty()) {
            return wordOverallScore;
        }

        int targetScore = targetScoreOpt.getAsInt();
        int blended = Math.round((targetScore * TARGET_PHONEME_WEIGHT) + (wordOverallScore * WORD_SCORE_WEIGHT));
        // Prevent a learner from mastering a phoneme when the target sound itself was mispronounced.
        if (targetScore < 55) {
            blended = Math.min(blended, FAILED_TARGET_PHONEME_SCORE_CAP);
        }
        return (short) Math.max(0, Math.min(100, blended));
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

    private Boolean calculateStressCorrect(
            List<SyllableScoreDto> syllables,
            String ipaTranscription,
            int syllableCount,
            Short overallScore
    ) {
        if (syllableCount <= 1) {
            return null;
        }
        if (syllables.size() >= 2) {
            int stressedIndex = locatePrimaryStressSyllableIndex(ipaTranscription, syllables.size());
            Short stressedScore = syllables.get(stressedIndex).accuracyScore();
            if (stressedScore != null) {
                return stressedScore >= 70 && overallScore != null && overallScore >= 65;
            }
        }
        return overallScore != null && overallScore >= 70;
    }

    private int locatePrimaryStressSyllableIndex(String ipaTranscription, int syllableCount) {
        if (ipaTranscription == null || !ipaTranscription.contains("ˈ")) {
            return 0;
        }
        int stressPos = ipaTranscription.indexOf('ˈ');
        String beforeStress = ipaTranscription.substring(0, stressPos);
        int syllablesBefore = countIpaVowelGroups(beforeStress);
        return Math.min(Math.max(0, syllablesBefore), syllableCount - 1);
    }

    private int countSyllables(String word, String ipaTranscription) {
        if (ipaTranscription != null && (ipaTranscription.contains("ˈ") || ipaTranscription.contains("ˌ"))) {
            int ipaSyllables = countIpaVowelGroups(ipaTranscription);
            if (ipaSyllables > 0) {
                return ipaSyllables;
            }
        }
        if (word == null || word.isBlank()) {
            return 1;
        }
        String clean = word.trim().toLowerCase(Locale.ROOT);
        int groups = 0;
        boolean prevVowel = false;
        for (int i = 0; i < clean.length(); i++) {
            boolean isVowel = "aeiouy".indexOf(clean.charAt(i)) >= 0;
            if (isVowel && !prevVowel) {
                groups++;
            }
            prevVowel = isVowel;
        }
        if (clean.endsWith("e") && !clean.endsWith("le") && groups > 1) {
            groups--;
        }
        return Math.max(1, groups);
    }

    private int countIpaVowelGroups(String ipaFragment) {
        String vowels = "iɪeɛæɑɒɔʊuʌɜəɚɝ";
        int groups = 0;
        boolean prevVowel = false;
        for (int i = 0; i < ipaFragment.length(); i++) {
            char ch = ipaFragment.charAt(i);
            if (ch == 'ː') {
                continue;
            }
            boolean isVowel = vowels.indexOf(ch) >= 0;
            if (isVowel && !prevVowel) {
                groups++;
            }
            prevVowel = isVowel;
        }
        return groups;
    }

    private String serializeToJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize pronunciation detail to JSON", e);
            return "{}";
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
