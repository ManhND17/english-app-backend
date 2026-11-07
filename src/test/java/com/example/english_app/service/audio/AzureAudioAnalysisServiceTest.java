package com.example.english_app.service.audio;

import com.example.english_app.config.AzureSpeechConfig;
import com.example.english_app.dto.response.PronunciationScoreResult;
import com.example.english_app.exception.AppException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class AzureAudioAnalysisServiceTest {

    @Mock
    private AzureSpeechConfig azureSpeechConfig;

    @InjectMocks
    private AzureAudioAnalysisService audioAnalysisService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        lenient().when(azureSpeechConfig.region()).thenReturn("southeastasia");
        lenient().when(azureSpeechConfig.subscriptionKey()).thenReturn("dummy_key");
        lenient().when(azureSpeechConfig.timeoutSeconds()).thenReturn(5);
        ReflectionTestUtils.setField(audioAnalysisService, "azureSpeechConfig", azureSpeechConfig);
        ReflectionTestUtils.setField(audioAnalysisService, "objectMapper", objectMapper);
    }

    @Test
    void assess_ShouldThrowException_WhenAudioIsEmpty() {
        AppException exception = assertThrows(AppException.class, () ->
                audioAnalysisService.assess(new byte[0], "hello"));
        assertEquals(5012, exception.getErrorCode().getCode());
    }

    @Test
    void assess_ShouldThrowException_WhenMagicBytesInvalid() {
        byte[] invalidAudio = "This is a fake audio file".getBytes();

        AppException exception = assertThrows(AppException.class, () ->
                audioAnalysisService.assess(invalidAudio, "hello"));
        assertEquals(5010, exception.getErrorCode().getCode());
    }

    @Test
    void buildPronunciationAssessHeader_ShouldDisableMiscueForSingleWordAndEnableForSentence() throws Exception {
        String singleWordEncoded = audioAnalysisService.buildPronunciationAssessHeader("ball");
        JsonNode singleWordJson = objectMapper.readTree(
                new String(Base64.getDecoder().decode(singleWordEncoded), StandardCharsets.UTF_8));

        assertEquals("ball", singleWordJson.path("ReferenceText").asText());
        assertEquals("HundredMark", singleWordJson.path("GradingSystem").asText());
        assertEquals("Comprehensive", singleWordJson.path("Dimension").asText());
        assertEquals("Phoneme", singleWordJson.path("Granularity").asText());
        assertEquals("IPA", singleWordJson.path("PhonemeAlphabet").asText());
        assertFalse(singleWordJson.path("EnableMiscue").asBoolean());
        assertEquals(5, singleWordJson.path("NBestPhonemeCount").asInt());

        String sentenceEncoded = audioAnalysisService.buildPronunciationAssessHeader("kick the ball");
        JsonNode sentenceJson = objectMapper.readTree(
                new String(Base64.getDecoder().decode(sentenceEncoded), StandardCharsets.UTF_8));
        assertTrue(sentenceJson.path("EnableMiscue").asBoolean());
    }

    @Test
    void normalizeWavTo16kMonoPcm_ShouldDownmixStereoAndResample48kHzWithJunkChunk() {
        int inputFrames = 480;
        int pcmBytes = inputFrames * 4;
        int junkBytes = 8;
        byte[] wav48kStereo = new byte[44 + 8 + junkBytes + pcmBytes];

        System.arraycopy("RIFF".getBytes(StandardCharsets.US_ASCII), 0, wav48kStereo, 0, 4);
        writeInt32Le(wav48kStereo, 4, wav48kStereo.length - 8);
        System.arraycopy("WAVE".getBytes(StandardCharsets.US_ASCII), 0, wav48kStereo, 8, 4);
        System.arraycopy("fmt ".getBytes(StandardCharsets.US_ASCII), 0, wav48kStereo, 12, 4);
        writeInt32Le(wav48kStereo, 16, 16);
        writeInt16Le(wav48kStereo, 20, 1);
        writeInt16Le(wav48kStereo, 22, 2);
        writeInt32Le(wav48kStereo, 24, 48_000);
        writeInt32Le(wav48kStereo, 28, 48_000 * 4);
        writeInt16Le(wav48kStereo, 32, 4);
        writeInt16Le(wav48kStereo, 34, 16);
        System.arraycopy("JUNK".getBytes(StandardCharsets.US_ASCII), 0, wav48kStereo, 36, 4);
        writeInt32Le(wav48kStereo, 40, junkBytes);
        int dataChunkStart = 44 + junkBytes;
        System.arraycopy("data".getBytes(StandardCharsets.US_ASCII), 0, wav48kStereo, dataChunkStart, 4);
        writeInt32Le(wav48kStereo, dataChunkStart + 4, pcmBytes);

        int samplesStart = dataChunkStart + 8;
        for (int i = 0; i < inputFrames; i++) {
            writeInt16Le(wav48kStereo, samplesStart + i * 4, 2000);
            writeInt16Le(wav48kStereo, samplesStart + i * 4 + 2, 4000);
        }

        byte[] normalized = audioAnalysisService.normalizeWavTo16kMonoPcm(wav48kStereo);

        assertEquals(44 + 160 * 2, normalized.length);
        assertEquals(1, readInt16Le(normalized, 20));
        assertEquals(1, readInt16Le(normalized, 22));
        assertEquals(16_000, readInt32Le(normalized, 24));
        assertEquals(16, readInt16Le(normalized, 34));
        assertEquals(3000, readInt16Le(normalized, 44));
    }

    @Test
    void parseResponse_ShouldExtractPhonemesAndSyllables_WhenAzureReturnsNestedSdkJson() {
        String json = """
            {
              "RecognitionStatus": "Success",
              "NBest": [
                {
                  "PronunciationAssessment": {
                    "AccuracyScore": 92.0,
                    "FluencyScore": 88.0,
                    "CompletenessScore": 100.0,
                    "PronScore": 90.0
                  },
                  "Words": [
                    {
                      "Word": "hello",
                      "PronunciationAssessment": {
                        "AccuracyScore": 92.0
                      },
                      "Syllables": [
                        {
                          "Syllable": "hə",
                          "PronunciationAssessment": { "AccuracyScore": 95.0 }
                        },
                        {
                          "Syllable": "loʊ",
                          "PronunciationAssessment": { "AccuracyScore": 89.0 }
                        }
                      ],
                      "Phonemes": [
                        {
                          "Phoneme": "h",
                          "PronunciationAssessment": { "AccuracyScore": 98.0, "ErrorType": "None" }
                        },
                        {
                          "Phoneme": "ə",
                          "PronunciationAssessment": { "AccuracyScore": 92.0 }
                        },
                        {
                          "Phoneme": "l",
                          "PronunciationAssessment": { "AccuracyScore": 85.0 }
                        },
                        {
                          "Phoneme": "oʊ",
                          "PronunciationAssessment": { "AccuracyScore": 93.0 }
                        }
                      ]
                    }
                  ]
                }
              ]
            }
            """;

        PronunciationScoreResult result = audioAnalysisService.parseResponse(json, "hello");

        assertEquals("SCORED", result.getStatus());
        assertEquals((short) 92, result.getAccuracyScore());
        assertEquals((short) 88, result.getFluencyScore());
        assertEquals((short) 100, result.getCompletenessScore());
        assertEquals("GREEN", result.getScoreColor());
        assertEquals("EXCELLENT", result.getScoreLevel());

        assertEquals(2, result.getSyllables().size());
        assertEquals("hə", result.getSyllables().get(0).syllable());
        assertEquals((short) 95, result.getSyllables().get(0).accuracyScore());
        assertEquals("loʊ", result.getSyllables().get(1).syllable());
        assertEquals((short) 89, result.getSyllables().get(1).accuracyScore());

        assertEquals(4, result.getPhonemes().size());
        assertEquals("h", result.getPhonemes().get(0).phoneme());
        assertEquals((short) 98, result.getPhonemes().get(0).accuracyScore());
    }

    @Test
    void parseResponse_ShouldExtractFlatRestApiScoresWithoutCompletenessInflation() {
        String flatRestJson = """
            {
              "RecognitionStatus": "Success",
              "NBest": [
                {
                  "AccuracyScore": 75.0,
                  "FluencyScore": 0.0,
                  "CompletenessScore": 100.0,
                  "PronScore": 75.0,
                  "Words": [
                    {
                      "Word": "ball",
                      "AccuracyScore": 75.0,
                      "ErrorType": "None",
                      "Syllables": [
                        {
                          "Syllable": "bɔl",
                          "AccuracyScore": 75.0
                        }
                      ],
                      "Phonemes": [
                        {
                          "Phoneme": "b",
                          "AccuracyScore": 90.0,
                          "NBestPhonemes": [
                            { "Phoneme": "b", "Score": 90.0 }
                          ]
                        },
                        {
                          "Phoneme": "ɔ",
                          "AccuracyScore": 55.0,
                          "NBestPhonemes": [
                            { "Phoneme": "ɑ", "Score": 82.0 },
                            { "Phoneme": "ɔ", "Score": 55.0 }
                          ]
                        },
                        {
                          "Phoneme": "l",
                          "AccuracyScore": 80.0
                        }
                      ]
                    }
                  ]
                }
              ]
            }
            """;

        PronunciationScoreResult result = audioAnalysisService.parseResponse(flatRestJson, "ball");

        assertEquals("SCORED", result.getStatus());
        assertEquals((short) 75, result.getOverallScore());
        assertEquals((short) 75, result.getAccuracyScore());
        assertEquals((short) 75, result.getFluencyScore());
        assertEquals("YELLOW", result.getScoreColor());
        assertEquals("GOOD", result.getScoreLevel());

        assertEquals(1, result.getSyllables().size());
        assertEquals("bɔl", result.getSyllables().get(0).syllable());
        assertEquals((short) 75, result.getSyllables().get(0).accuracyScore());

        assertEquals(3, result.getPhonemes().size());
        assertEquals((short) 90, result.getPhonemes().get(0).accuracyScore());
        assertEquals("b", result.getPhonemes().get(0).recognizedPhoneme());
        assertEquals((short) 55, result.getPhonemes().get(1).accuracyScore());
        assertEquals("ɑ", result.getPhonemes().get(1).recognizedPhoneme());
        assertEquals((short) 80, result.getPhonemes().get(2).accuracyScore());
    }

    @Test
    void parseResponse_ShouldReturnUnavailableWithNoSpeechReason_WhenRecognitionStatusInitialSilence() {
        String json = """
            {
              "RecognitionStatus": "InitialSilenceTimeout"
            }
            """;

        PronunciationScoreResult result = audioAnalysisService.parseResponse(json, "hello");

        assertEquals("UNAVAILABLE", result.getStatus());
        assertEquals(AzureAudioAnalysisService.FAILURE_NO_SPEECH, result.getFailureReason());
        assertNull(result.getOverallScore());
        assertEquals("NONE", result.getScoreColor());
        assertTrue(result.getPhonemes().isEmpty());
        assertTrue(result.getSyllables().isEmpty());
    }

    private static void writeInt16Le(byte[] buf, int off, int value) {
        buf[off] = (byte) (value & 0xFF);
        buf[off + 1] = (byte) ((value >>> 8) & 0xFF);
    }

    private static void writeInt32Le(byte[] buf, int off, int value) {
        buf[off] = (byte) (value & 0xFF);
        buf[off + 1] = (byte) ((value >>> 8) & 0xFF);
        buf[off + 2] = (byte) ((value >>> 16) & 0xFF);
        buf[off + 3] = (byte) ((value >>> 24) & 0xFF);
    }

    private static int readInt16Le(byte[] buf, int off) {
        return (short) ((buf[off] & 0xFF) | ((buf[off + 1] & 0xFF) << 8));
    }

    private static int readInt32Le(byte[] buf, int off) {
        return (buf[off] & 0xFF)
                | ((buf[off + 1] & 0xFF) << 8)
                | ((buf[off + 2] & 0xFF) << 16)
                | ((buf[off + 3] & 0xFF) << 24);
    }
}
