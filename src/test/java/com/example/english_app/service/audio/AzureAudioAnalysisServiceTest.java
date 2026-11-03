package com.example.english_app.service.audio;

import com.example.english_app.config.AzureSpeechConfig;
import com.example.english_app.dto.response.PronunciationScoreResult;
import com.example.english_app.exception.AppException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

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
        AppException exception = assertThrows(AppException.class, () -> {
            audioAnalysisService.assess(new byte[0], "hello");
        });
        assertEquals(5012, exception.getErrorCode().getCode());
    }

    @Test
    void assess_ShouldThrowException_WhenMagicBytesInvalid() {
        byte[] invalidAudio = "This is a fake audio file".getBytes();

        AppException exception = assertThrows(AppException.class, () -> {
            audioAnalysisService.assess(invalidAudio, "hello");
        });
        assertEquals(5010, exception.getErrorCode().getCode());
    }

    @Test
    void parseResponse_ShouldExtractPhonemesAndSyllables_WhenAzureReturnsDetailedJson() {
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

        assertNotNull(result.getSyllables());
        assertEquals(2, result.getSyllables().size());
        assertEquals("hə", result.getSyllables().get(0).syllable());
        assertEquals((short) 95, result.getSyllables().get(0).accuracyScore());
        assertEquals("loʊ", result.getSyllables().get(1).syllable());
        assertEquals((short) 89, result.getSyllables().get(1).accuracyScore());

        assertNotNull(result.getPhonemes());
        assertEquals(4, result.getPhonemes().size());
        assertEquals("h", result.getPhonemes().get(0).phoneme());
        assertEquals((short) 98, result.getPhonemes().get(0).accuracyScore());
        assertEquals("ə", result.getPhonemes().get(1).phoneme());
        assertEquals("l", result.getPhonemes().get(2).phoneme());
        assertEquals("oʊ", result.getPhonemes().get(3).phoneme());
    }

    @Test
    void parseResponse_ShouldReturnUnavailable_WhenRecognitionStatusNotSuccess() {
        String json = """
            {
              "RecognitionStatus": "InitialSilenceTimeout"
            }
            """;

        PronunciationScoreResult result = audioAnalysisService.parseResponse(json, "hello");

        assertEquals("UNAVAILABLE", result.getStatus());
        assertNull(result.getOverallScore());
        assertEquals("NONE", result.getScoreColor());
        assertTrue(result.getPhonemes().isEmpty());
        assertTrue(result.getSyllables().isEmpty());
    }
}
