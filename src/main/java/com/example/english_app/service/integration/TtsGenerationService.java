package com.example.english_app.service.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.exception.AppException;
import com.example.english_app.service.speaking.AudioMetricsService;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class TtsGenerationService {
    @Value("${elevenlabs.api-key}")
    private String apiKey;

    private final CloudinaryService cloudinaryService;
    private final ObjectMapper objectMapper;
    private final RestClient restClient = RestClient.builder()
            .requestFactory(timeouts())
            .build();
    private final HttpClient audioHttpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();

    @Value("${elevenlabs.default-voice-id:pNInz6obpgDQGcFmaJgB}")
    private String defaultVoiceId;

    /**
     * Model of the speaking partner's voice. The replies are two or three sentences, so the most natural model costs
     * little extra time; eleven_flash_v2_5 or eleven_turbo_v2_5 can be set if latency matters more.
     */
    @Value("${elevenlabs.speaking-model-id:eleven_multilingual_v2}")
    private String speakingModelId = "eleven_multilingual_v2";

    @Value("${elevenlabs.api-url}")
    private String apiUrl;

    /** Pronunciation of a vocabulary stored on Cloudinary; the caller deletes it if saving fails. */
    public CloudinaryService.UploadedFile generateAudio(String word) {
        String url = apiUrl + "/" + defaultVoiceId;

        Map<String, Object> requestBody = Map.of(
                "text", word,
                "model_id", "eleven_multilingual_v2",
                "voice_settings", Map.of("stability", 0.5, "similarity_boost", 0.5));

        try {
            byte[] audioBytes = restClient.post()
                    .uri(url)
                    .header("xi-api-key", apiKey)
                    .body(requestBody)
                    .retrieve()
                    .body(byte[].class);
            if (audioBytes == null || audioBytes.length == 0) throw ErrorCode.SPEAKING_TTS_INVALID_OUTPUT.toException();
            validateMp3(audioBytes);

            return cloudinaryService.uploadWithMetadata(audioBytes, "video",
                    "audio/" + ImageGenerationService.slug(word));
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            log.error("ElevenLabs vocabulary audio failed: {}", e.getMessage());
            throw ErrorCode.SPEAKING_TTS_UNAVAILABLE.toException();
        }
    }

    private static SimpleClientHttpRequestFactory timeouts() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(30));
        return factory;
    }

    public byte[] generateAudioStream(String text, String customVoiceId) {
        return generateAudioStream(text, customVoiceId, null);
    }

    /**
     * {@code previousText}: what the same voice just read (the reply's earlier sentences), so a reply read sentence by
     * sentence keeps a continuous intonation (ElevenLabs request stitching). Null for a whole reply.
     */
    public byte[] generateAudioStream(String text, String customVoiceId, String previousText) {
        if (text == null || text.trim().isEmpty()) {
            return new byte[0];
        }

        String voiceId = (customVoiceId != null && !customVoiceId.trim().isEmpty()) ? customVoiceId : defaultVoiceId;
        String url = apiUrl + "/" + voiceId + "?optimize_streaming_latency=2&output_format=mp3_44100_128";

        try {
            Map<String, Object> body = new java.util.LinkedHashMap<>();
            body.put("text", text);
            body.put("model_id", speakingModelId);
            body.put("voice_settings", Map.of("stability", 0.5, "similarity_boost", 0.75));
            if (previousText != null && !previousText.isBlank()) {
                body.put("previous_text", previousText);
            }
            var request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(60))
                    .header("xi-api-key", apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                    .build();
            var response = audioHttpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() < 200 || response.statusCode() >= 300 || response.body().length == 0)
                throw ErrorCode.SPEAKING_TTS_INVALID_OUTPUT.toException();
            validateMp3(response.body());
            return response.body();
        } catch (AppException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw ErrorCode.SPEAKING_TTS_INTERRUPTED.toException();
        } catch (Exception e) {
            throw ErrorCode.SPEAKING_TTS_UNAVAILABLE.toException();
        }
    }

    private void validateMp3(byte[] audio) {
        try {
            if (!"audio/mpeg".equals(AudioMetricsService.detectMime(audio))) {
                throw ErrorCode.SPEAKING_TTS_INVALID_OUTPUT.toException();
            }
        } catch (AppException invalidAudio) {
            throw ErrorCode.SPEAKING_TTS_INVALID_OUTPUT.toException();
        }
    }
}
