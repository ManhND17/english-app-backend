package com.example.english_app.service.speaking;

import com.example.english_app.config.AzureSpeechConfig;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;

/**
 * Speech to text of a learner's turn. Azure Speech (short-audio REST) answers in well under half the time of Gemini
 * and is not bound by the Gemini quota, so it goes first when configured and the recording is one it reads:
 * 16 kHz 16-bit mono PCM WAV, WebM/Opus or OGG/Opus. Any other recording, or an Azure failure other than "no speech",
 * falls back to Gemini (SpeakingAiClient.transcribe), so a turn never fails because of the provider.
 */
@Component
@Slf4j
public class SpeakingTranscriber {

    static final String AZURE = "azure";
    private static final String STT_PATH =
            "/speech/recognition/conversation/cognitiveservices/v1?language=en-US&format=detailed";
    private static final byte[] WAV_MAGIC = {0x52, 0x49, 0x46, 0x46};
    private static final byte[] WEBM_MAGIC = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3};
    private static final byte[] OGG_MAGIC = {0x4F, 0x67, 0x67, 0x53};

    private final SpeakingAiClient ai;
    private final AzureSpeechConfig azure;
    private final ObjectMapper objectMapper;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    /** azure (default) or gemini. */
    @Value("${speaking.stt-provider:azure}")
    private String provider = AZURE;

    /** Overrides the regional endpoint (tests). */
    private String baseUrl;

    public SpeakingTranscriber(SpeakingAiClient ai, AzureSpeechConfig azure, ObjectMapper objectMapper) {
        this.ai = ai;
        this.azure = azure;
        this.objectMapper = objectMapper;
    }

    public SpeakingAiClient.Transcription transcribe(byte[] audio, String mime) throws Exception {
        boolean azureOn = AZURE.equalsIgnoreCase(provider) && configured();
        String contentType = azureOn ? azureContentType(audio) : null;
        if (azureOn && contentType == null) {
            // Gemini is 1-2.5 s slower; this shows which app builds still record in a format Azure cannot read.
            log.info("Azure speech-to-text cannot read this recording (declared {}, {} bytes); using Gemini",
                    mime, audio == null ? 0 : audio.length);
        }
        if (contentType != null) {
            try {
                return azureTranscribe(audio, contentType);
            } catch (Exception failure) {
                if (failure instanceof AppException app
                        && app.getErrorCode() == ErrorCode.SPEAKING_AUDIO_NO_SPEECH) {
                    throw failure;
                }
                log.warn("Azure speech-to-text failed ({}); falling back to Gemini", failure.getClass().getSimpleName());
            }
        }
        return ai.transcribe(audio, mime);
    }

    private boolean configured() {
        return azure != null && azure.subscriptionKey() != null && !azure.subscriptionKey().isBlank()
                && azure.region() != null && !azure.region().isBlank();
    }

    /** The Content-Type Azure needs for this recording, or null when Azure cannot read it. */
    static String azureContentType(byte[] audio) {
        if (audio == null || audio.length < 44) return null;
        byte[] magic = Arrays.copyOf(audio, 4);
        if (Arrays.equals(magic, WEBM_MAGIC)) return "audio/webm; codecs=opus";
        if (Arrays.equals(magic, OGG_MAGIC)) return "audio/ogg; codecs=opus";
        if (!Arrays.equals(magic, WAV_MAGIC)) return null;
        // The short-audio API reads 16 kHz 16-bit mono PCM only; other WAVs go to Gemini.
        int format = le16(audio, 20);
        int channels = le16(audio, 22);
        int sampleRate = le32(audio, 24);
        int bits = le16(audio, 34);
        return format == 1 && channels == 1 && sampleRate == 16000 && bits == 16
                ? "audio/wav; codecs=audio/pcm; samplerate=16000" : null;
    }

    private SpeakingAiClient.Transcription azureTranscribe(byte[] audio, String contentType) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create((baseUrl != null ? baseUrl : azure.sttEndpoint()) + STT_PATH))
                .timeout(Duration.ofSeconds(Math.max(5, azure.timeoutSeconds())))
                .header("Ocp-Apim-Subscription-Key", azure.subscriptionKey())
                .header("Content-Type", contentType)
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(audio))
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("Azure speech-to-text returned HTTP " + response.statusCode());
        }
        JsonNode result = objectMapper.readTree(response.body());
        String status = result.path("RecognitionStatus").asText("");
        if ("NoMatch".equals(status) || "InitialSilenceTimeout".equals(status) || "BabbleTimeout".equals(status)) {
            throw ErrorCode.SPEAKING_AUDIO_NO_SPEECH.toException();
        }
        if (!"Success".equals(status)) {
            throw new IOException("Azure speech-to-text status " + status);
        }
        // Display keeps punctuation for the evaluator and the transcript shown to the learner.
        JsonNode best = result.path("NBest").path(0);
        String text = best.path("Display").asText(result.path("DisplayText").asText("")).strip();
        if (text.isBlank()) throw ErrorCode.SPEAKING_AUDIO_NO_SPEECH.toException();
        if (text.length() > 4000) throw new IOException("Invalid transcription");
        // Like Gemini, no duration: AudioMetricsService measures the recording itself.
        return new SpeakingAiClient.Transcription(text, null);
    }

    private static int le16(byte[] bytes, int at) {
        return (bytes[at] & 0xFF) | (bytes[at + 1] & 0xFF) << 8;
    }

    private static int le32(byte[] bytes, int at) {
        return le16(bytes, at) | le16(bytes, at + 2) << 16;
    }
}
