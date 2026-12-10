package com.example.english_app.service.audio;

import com.example.english_app.config.AzureSpeechConfig;
import com.example.english_app.dto.response.PronunciationScoreResult;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class AzureAudioAnalysisService implements AudioAssessmentPort {

    public static final String FAILURE_NO_SPEECH = "NO_SPEECH";
    public static final String FAILURE_PROVIDER = "PROVIDER_ERROR";

    private static final byte[] WAV_MAGIC = {0x52, 0x49, 0x46, 0x46};
    private static final byte[] WAVE_FOURCC = {0x57, 0x41, 0x56, 0x45};
    private static final byte[] WEBM_MAGIC = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3};
    private static final byte[] OGG_MAGIC = {0x4F, 0x67, 0x67, 0x53};
    private static final int AZURE_TARGET_SAMPLE_RATE = 16_000;

    private static final String SUBSCRIPTION_KEY_HEADER = "Ocp-Apim-Subscription-Key";
    private static final String PRONUNCIATION_ASSESS_HEADER = "Pronunciation-Assessment";
    private static final String STT_PATH =
            "/speech/recognition/conversation/cognitiveservices/v1?language=en-US&format=detailed";

    private static final int COLOR_GREEN_THRESHOLD = 80;
    private static final int COLOR_YELLOW_THRESHOLD = 60;

    private static final double WEIGHT_PRON = 0.50;
    private static final double WEIGHT_ACCURACY = 0.30;
    private static final double WEIGHT_COMPLETENESS = 0.20;

    private final AzureSpeechConfig azureSpeechConfig;
    private final ObjectMapper objectMapper;

    private HttpClient httpClient;

    @PostConstruct
    void initHttpClient() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(azureSpeechConfig.timeoutSeconds()))
                .build();
    }

    @Override
    public PronunciationScoreResult assess(byte[] audioBytes, String referenceText) {
        validateNotEmpty(audioBytes, referenceText);

        AudioFormat format = detectFormat(audioBytes);
        byte[] payload = format == AudioFormat.WAV ? normalizeWavTo16kMonoPcm(audioBytes) : audioBytes;
        log.debug("Pronunciation assessment: word='{}', format={}, size={}B",
                referenceText, format, payload.length);

        try {
            String responseBody = callAzureApi(payload, referenceText, format);
            return parseResponse(responseBody, referenceText);
        } catch (Exception ex) {
            log.warn("Azure pronunciation assessment failed for word='{}': {}",
                    referenceText, ex.getMessage());
            return buildUnavailableResult(referenceText, FAILURE_PROVIDER);
        }
    }

    private void validateNotEmpty(byte[] audioBytes, String referenceText) {
        if (audioBytes == null || audioBytes.length < 4) {
            throw new AppException(ErrorCode.AUDIO_EMPTY_OR_CORRUPT);
        }
        if (audioBytes.length > 5 * 1024 * 1024) {
            throw new AppException(ErrorCode.AUDIO_PAYLOAD_TOO_LARGE);
        }
        if (referenceText == null || referenceText.isBlank()) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "referenceText không được để trống");
        }
    }

    private AudioFormat detectFormat(byte[] audioBytes) {
        byte[] header = Arrays.copyOf(audioBytes, 4);

        if (Arrays.equals(header, WAV_MAGIC)) {
            return AudioFormat.WAV;
        }
        if (Arrays.equals(header, WEBM_MAGIC)) {
            return AudioFormat.WEBM;
        }
        if (Arrays.equals(header, OGG_MAGIC)) {
            return AudioFormat.OGG;
        }

        log.warn("Unsupported audio format. Magic bytes: {}",
                String.format("%02X %02X %02X %02X",
                        header[0], header[1], header[2], header[3]));
        throw new AppException(ErrorCode.UNSUPPORTED_AUDIO_FORMAT);
    }

    private String callAzureApi(byte[] audioBytes, String referenceText, AudioFormat format)
            throws Exception {

        String endpoint = azureSpeechConfig.sttEndpoint() + STT_PATH;
        String assessHeader = buildPronunciationAssessHeader(referenceText);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .timeout(Duration.ofSeconds(azureSpeechConfig.timeoutSeconds()))
                .header(SUBSCRIPTION_KEY_HEADER, azureSpeechConfig.subscriptionKey())
                .header(PRONUNCIATION_ASSESS_HEADER, assessHeader)
                .header(HttpHeaders.CONTENT_TYPE, format.contentType())
                .POST(HttpRequest.BodyPublishers.ofByteArray(audioBytes))
                .build();

        HttpResponse<String> response = httpClient.send(
                request, HttpResponse.BodyHandlers.ofString()
        );

        if (response.statusCode() != 200) {
            log.warn("Azure API returned HTTP {}: {}", response.statusCode(), response.body());
            throw new RestClientException("Azure Speech API error: HTTP " + response.statusCode());
        }

        return response.body();
    }

    String buildPronunciationAssessHeader(String referenceText) {
        try {
            Map<String, Object> config = new LinkedHashMap<>();
            config.put("ReferenceText", referenceText);
            config.put("GradingSystem", "HundredMark");
            config.put("Dimension", "Comprehensive");
            config.put("Granularity", "Phoneme");
            config.put("PhonemeAlphabet", "IPA");
            // Forced alignment (EnableMiscue=false) avoids false whole-word Omission=0 on single-word IPA drills.
            config.put("EnableMiscue", !isSingleWord(referenceText));
            config.put("NBestPhonemeCount", 5);
            String json = objectMapper.writeValueAsString(config);
            return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new AppException(ErrorCode.AUDIO_PROCESSING_FAILED);
        }
    }

    PronunciationScoreResult parseResponse(String responseBody, String word) {
        try {
            JsonNode root = objectMapper.readTree(responseBody);

            String recognitionStatus = root.path("RecognitionStatus").asText("");
            log.debug("Azure raw response for word='{}': {}", word, responseBody);
            if (isNoSpeechStatus(recognitionStatus)) {
                log.info("Azure detected no speech ({}) for word='{}'", recognitionStatus, word);
                return buildUnavailableResult(word, FAILURE_NO_SPEECH);
            }
            if (!"Success".equals(recognitionStatus)) {
                log.warn("Azure recognition status: {} for word='{}'", recognitionStatus, word);
                return buildUnavailableResult(word, FAILURE_PROVIDER);
            }

            JsonNode nBest = root.path("NBest").get(0);
            if (nBest == null) {
                return buildUnavailableResult(word, FAILURE_NO_SPEECH);
            }

            JsonNode targetWordNode = selectTargetWordNode(nBest.path("Words"), word);
            String wordErrorType = targetWordNode != null
                    ? readText(targetWordNode.path("PronunciationAssessment"), targetWordNode, "ErrorType")
                    : null;

            List<PronunciationScoreResult.SyllableDetailResult> syllables = extractSyllables(targetWordNode);
            List<PronunciationScoreResult.PhonemeDetailResult> phonemes = extractPhonemes(targetWordNode, wordErrorType);

            JsonNode pronNode = nBest.path("PronunciationAssessment");
            Double rawAcc = readDouble(pronNode, nBest, "AccuracyScore");
            Double rawPron = readDouble(pronNode, nBest, "PronScore");
            Double rawFluency = readDouble(pronNode, nBest, "FluencyScore");
            Double rawCompleteness = readDouble(pronNode, nBest, "CompletenessScore");

            if ((rawAcc == null || rawAcc == 0.0) && targetWordNode != null) {
                Double wordAcc = readDouble(targetWordNode.path("PronunciationAssessment"), targetWordNode, "AccuracyScore");
                if (wordAcc != null && wordAcc > 0.0) {
                    rawAcc = wordAcc;
                }
            }

            if ((rawAcc == null || rawAcc == 0.0) && !phonemes.isEmpty()) {
                double avgPhonemeScore = phonemes.stream()
                        .filter(p -> p.accuracyScore() != null)
                        .mapToInt(PronunciationScoreResult.PhonemeDetailResult::accuracyScore)
                        .average()
                        .orElse(0.0);
                if (avgPhonemeScore > 0.0) {
                    rawAcc = avgPhonemeScore;
                }
            }

            boolean wordOmitted = "Omission".equalsIgnoreCase(wordErrorType);
            if ((rawAcc == null || rawAcc == 0.0) && !wordOmitted && nBest.has("Confidence")) {
                double conf = nBest.path("Confidence").asDouble(0.0);
                if (conf > 0.0) {
                    rawAcc = conf * 100.0;
                }
            }

            boolean singleWord = isSingleWord(word);
            short accuracyScore = rawAcc != null ? clampScore(rawAcc) : 0;
            short completenessScore = wordOmitted
                    ? 0
                    : (rawCompleteness != null ? clampScore(rawCompleteness) : (accuracyScore > 0 ? (short) 100 : 0));
            // Azure REST API often omits FluencyScore or returns 0 for isolated single-word utterances.
            short fluencyScore = (rawFluency != null && (rawFluency > 0.0 || !singleWord))
                    ? clampScore(rawFluency)
                    : accuracyScore;
            short pronScore = (rawPron != null && rawPron > 0.0)
                    ? clampScore(rawPron)
                    : accuracyScore;

            short overallScore = singleWord
                    ? calculateSingleWordOverallScore(accuracyScore, fluencyScore, completenessScore)
                    : calculateMultiWordOverallScore(pronScore, accuracyScore, completenessScore);
            String scoreColor = classifyColor(overallScore);
            String scoreLevel = classifyLevel(overallScore);

            log.info("Azure scores for word='{}': overall={}, accuracy={}, pron={}, fluency={}, phonemes={}",
                    word, overallScore, accuracyScore, pronScore, fluencyScore, phonemes.size());

            return PronunciationScoreResult.builder()
                    .word(word)
                    .overallScore(overallScore)
                    .accuracyScore(accuracyScore)
                    .fluencyScore(fluencyScore)
                    .completenessScore(completenessScore)
                    .scoreColor(scoreColor)
                    .scoreLevel(scoreLevel)
                    .status("SCORED")
                    .phonemes(phonemes)
                    .syllables(syllables)
                    .build();

        } catch (Exception e) {
            log.warn("Failed to parse Azure response for word='{}': {}", word, e.getMessage());
            return buildUnavailableResult(word, FAILURE_PROVIDER);
        }
    }

    private JsonNode selectTargetWordNode(JsonNode wordsNode, String expectedWord) {
        if (!wordsNode.isArray() || wordsNode.isEmpty()) {
            return null;
        }
        if (wordsNode.size() == 1) {
            return wordsNode.get(0);
        }
        for (JsonNode candidate : wordsNode) {
            if (expectedWord != null && expectedWord.trim().equalsIgnoreCase(candidate.path("Word").asText(""))) {
                return candidate;
            }
        }
        return wordsNode.get(0);
    }

    private List<PronunciationScoreResult.SyllableDetailResult> extractSyllables(JsonNode targetWordNode) {
        if (targetWordNode == null) {
            return Collections.emptyList();
        }
        JsonNode syllablesNode = targetWordNode.path("Syllables");
        if (!syllablesNode.isArray() || syllablesNode.isEmpty()) {
            return Collections.emptyList();
        }
        List<PronunciationScoreResult.SyllableDetailResult> syllables = new ArrayList<>();
        for (JsonNode sNode : syllablesNode) {
            String syllable = sNode.path("Syllable").asText(null);
            if (syllable == null || syllable.isBlank()) {
                continue;
            }
            // Azure REST API places AccuracyScore directly on Syllable; Speech SDK nests it under PronunciationAssessment.
            Double rawScore = readDouble(sNode.path("PronunciationAssessment"), sNode, "AccuracyScore");
            Short score = rawScore != null ? clampScore(rawScore) : null;
            syllables.add(new PronunciationScoreResult.SyllableDetailResult(syllable, score));
        }
        return syllables;
    }

    private List<PronunciationScoreResult.PhonemeDetailResult> extractPhonemes(
            JsonNode targetWordNode,
            String wordErrorType
    ) {
        if (targetWordNode == null) {
            return Collections.emptyList();
        }
        JsonNode phonemesNode = targetWordNode.path("Phonemes");
        if (!phonemesNode.isArray() || phonemesNode.isEmpty()) {
            return Collections.emptyList();
        }
        List<PronunciationScoreResult.PhonemeDetailResult> phonemes = new ArrayList<>();
        for (JsonNode pNode : phonemesNode) {
            String phoneme = pNode.path("Phoneme").asText(null);
            if (phoneme == null || phoneme.isBlank()) {
                continue;
            }
            JsonNode pAssess = pNode.path("PronunciationAssessment");
            Double rawScore = readDouble(pAssess, pNode, "AccuracyScore");
            Short score = rawScore != null ? clampScore(rawScore) : null;
            String errorType = readText(pAssess, pNode, "ErrorType");
            if (errorType == null && "Omission".equalsIgnoreCase(wordErrorType)) {
                errorType = "Omission";
            }
            String recognizedPhoneme = extractTopRecognizedPhoneme(pAssess, pNode, phoneme);
            phonemes.add(new PronunciationScoreResult.PhonemeDetailResult(
                    phoneme, recognizedPhoneme, score, errorType));
        }
        return phonemes;
    }

    private String extractTopRecognizedPhoneme(JsonNode pAssess, JsonNode pNode, String expectedPhoneme) {
        JsonNode nBestPhonemes = pAssess.path("NBestPhonemes");
        if (!nBestPhonemes.isArray() || nBestPhonemes.isEmpty()) {
            nBestPhonemes = pNode.path("NBestPhonemes");
        }
        if (nBestPhonemes.isArray() && !nBestPhonemes.isEmpty()) {
            String top = nBestPhonemes.get(0).path("Phoneme").asText(null);
            if (top != null && !top.isBlank()) {
                return top;
            }
        }
        return expectedPhoneme;
    }

    private static Double readDouble(JsonNode primary, JsonNode fallback, String field) {
        if (primary != null && !primary.isMissingNode() && primary.hasNonNull(field)) {
            return primary.get(field).asDouble();
        }
        if (fallback != null && !fallback.isMissingNode() && fallback.hasNonNull(field)) {
            return fallback.get(field).asDouble();
        }
        return null;
    }

    private static String readText(JsonNode primary, JsonNode fallback, String field) {
        if (primary != null && !primary.isMissingNode() && primary.hasNonNull(field)) {
            String value = primary.get(field).asText();
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        if (fallback != null && !fallback.isMissingNode() && fallback.hasNonNull(field)) {
            String value = fallback.get(field).asText();
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private static boolean isNoSpeechStatus(String status) {
        return "NoMatch".equals(status)
                || "InitialSilenceTimeout".equals(status)
                || "BabbleTimeout".equals(status);
    }

    private static boolean isSingleWord(String referenceText) {
        return referenceText != null && !referenceText.trim().contains(" ");
    }

    private static short clampScore(double raw) {
        long rounded = Math.round(raw);
        if (rounded < 0) return 0;
        if (rounded > 100) return 100;
        return (short) rounded;
    }

    private short calculateSingleWordOverallScore(short accuracyScore, short fluencyScore, short completenessScore) {
        if (completenessScore == 0) {
            return 0;
        }
        return accuracyScore;
    }

    // Azure short-audio REST endpoint expects 16 kHz 16-bit mono PCM; mobile recorders often emit 44.1/48 kHz or JUNK chunks.
    public static byte[] normalizeWavTo16kMonoPcm(byte[] audioBytes) {
        if (audioBytes == null || audioBytes.length < 44) {
            return audioBytes;
        }
        if (!Arrays.equals(Arrays.copyOfRange(audioBytes, 8, 12), WAVE_FOURCC)) {
            return audioBytes;
        }

        int audioFormat = -1;
        int channels = -1;
        int sampleRate = -1;
        int bitsPerSample = -1;
        int dataOffset = -1;
        int dataLength = -1;

        int pos = 12;
        while (pos + 8 <= audioBytes.length) {
            String chunkId = new String(audioBytes, pos, 4, StandardCharsets.US_ASCII);
            int chunkSize = le32(audioBytes, pos + 4);
            if (chunkSize < 0) {
                return audioBytes;
            }
            int chunkDataStart = pos + 8;
            if ("fmt ".equals(chunkId) && chunkSize >= 16 && chunkDataStart + 16 <= audioBytes.length) {
                audioFormat = le16(audioBytes, chunkDataStart);
                channels = le16(audioBytes, chunkDataStart + 2);
                sampleRate = le32(audioBytes, chunkDataStart + 4);
                bitsPerSample = le16(audioBytes, chunkDataStart + 14);
            } else if ("data".equals(chunkId) && chunkDataStart <= audioBytes.length) {
                dataOffset = chunkDataStart;
                dataLength = Math.min(chunkSize, audioBytes.length - chunkDataStart);
                break;
            }
            long nextPos = (long) chunkDataStart + chunkSize + (chunkSize & 1);
            if (nextPos > audioBytes.length || nextPos <= pos) {
                break;
            }
            pos = (int) nextPos;
        }

        if (audioFormat != 1 || bitsPerSample != 16 || channels < 1 || channels > 2
                || sampleRate < 8_000 || sampleRate > 96_000 || dataOffset < 0 || dataLength <= 0) {
            return audioBytes;
        }
        if (channels == 1 && sampleRate == AZURE_TARGET_SAMPLE_RATE
                && dataOffset == 44 && audioBytes.length == 44 + dataLength) {
            return audioBytes;
        }

        int bytesPerFrame = channels * 2;
        int inputFrames = dataLength / bytesPerFrame;
        if (inputFrames <= 0) {
            return audioBytes;
        }

        short[] mono = new short[inputFrames];
        for (int i = 0; i < inputFrames; i++) {
            int frameOffset = dataOffset + i * bytesPerFrame;
            short left = le16Signed(audioBytes, frameOffset);
            mono[i] = channels == 1
                    ? left
                    : (short) ((left + le16Signed(audioBytes, frameOffset + 2)) / 2);
        }

        short[] resampled;
        if (sampleRate == AZURE_TARGET_SAMPLE_RATE) {
            resampled = mono;
        } else {
            int outputFrames = Math.max(1,
                    (int) Math.round((double) inputFrames * AZURE_TARGET_SAMPLE_RATE / sampleRate));
            resampled = new short[outputFrames];
            for (int i = 0; i < outputFrames; i++) {
                double srcPos = (double) i * sampleRate / AZURE_TARGET_SAMPLE_RATE;
                int idx = Math.min((int) srcPos, inputFrames - 1);
                int nextIdx = Math.min(idx + 1, inputFrames - 1);
                double frac = srcPos - idx;
                resampled[i] = (short) Math.round(mono[idx] * (1.0 - frac) + mono[nextIdx] * frac);
            }
        }

        int pcmByteLength = resampled.length * 2;
        byte[] out = new byte[44 + pcmByteLength];
        System.arraycopy(WAV_MAGIC, 0, out, 0, 4);
        writeLe32(out, 4, 36 + pcmByteLength);
        System.arraycopy(WAVE_FOURCC, 0, out, 8, 4);
        out[12] = 'f'; out[13] = 'm'; out[14] = 't'; out[15] = ' ';
        writeLe32(out, 16, 16);
        writeLe16(out, 20, 1);
        writeLe16(out, 22, 1);
        writeLe32(out, 24, AZURE_TARGET_SAMPLE_RATE);
        writeLe32(out, 28, AZURE_TARGET_SAMPLE_RATE * 2);
        writeLe16(out, 32, 2);
        writeLe16(out, 34, 16);
        out[36] = 'd'; out[37] = 'a'; out[38] = 't'; out[39] = 'a';
        writeLe32(out, 40, pcmByteLength);

        for (int i = 0; i < resampled.length; i++) {
            writeLe16(out, 44 + i * 2, resampled[i] & 0xFFFF);
        }
        return out;
    }

    private static int le16(byte[] b, int off) {
        return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8);
    }

    private static short le16Signed(byte[] b, int off) {
        return (short) le16(b, off);
    }

    private static int le32(byte[] b, int off) {
        return (b[off] & 0xFF)
                | ((b[off + 1] & 0xFF) << 8)
                | ((b[off + 2] & 0xFF) << 16)
                | ((b[off + 3] & 0xFF) << 24);
    }

    private static void writeLe16(byte[] b, int off, int val) {
        b[off] = (byte) (val & 0xFF);
        b[off + 1] = (byte) ((val >>> 8) & 0xFF);
    }

    private static void writeLe32(byte[] b, int off, int val) {
        b[off] = (byte) (val & 0xFF);
        b[off + 1] = (byte) ((val >>> 8) & 0xFF);
        b[off + 2] = (byte) ((val >>> 16) & 0xFF);
        b[off + 3] = (byte) ((val >>> 24) & 0xFF);
    }

    private short calculateMultiWordOverallScore(short pronScore, short accuracyScore, short completenessScore) {
        return clampScore((pronScore * WEIGHT_PRON)
                + (accuracyScore * WEIGHT_ACCURACY)
                + (completenessScore * WEIGHT_COMPLETENESS));
    }

    private String classifyColor(short score) {
        if (score >= COLOR_GREEN_THRESHOLD) return "GREEN";
        if (score >= COLOR_YELLOW_THRESHOLD) return "YELLOW";
        return "RED";
    }

    private String classifyLevel(short score) {
        if (score >= COLOR_GREEN_THRESHOLD) return "EXCELLENT";
        if (score >= COLOR_YELLOW_THRESHOLD) return "GOOD";
        return "NEEDS_PRACTICE";
    }

    private PronunciationScoreResult buildUnavailableResult(String word, String failureReason) {
        return PronunciationScoreResult.builder()
                .word(word)
                .overallScore(null)
                .accuracyScore(null)
                .fluencyScore(null)
                .completenessScore(null)
                .scoreColor("NONE")
                .scoreLevel("NONE")
                .status("UNAVAILABLE")
                .failureReason(failureReason)
                .phonemes(Collections.emptyList())
                .syllables(Collections.emptyList())
                .build();
    }

    private enum AudioFormat {
        WAV("audio/wav; codecs=audio/pcm; samplerate=16000"),
        WEBM("audio/webm; codecs=opus"),
        OGG("audio/ogg; codecs=opus");

        private final String contentType;

        AudioFormat(String contentType) {
            this.contentType = contentType;
        }

        public String contentType() {
            return contentType;
        }
    }
}
