package com.example.english_app.service.audio;

import com.example.english_app.config.AzureSpeechConfig;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Service gọi Azure Text-to-Speech (TTS) REST API để sinh giọng đọc chuẩn bản ngữ từ văn bản hoặc ký hiệu IPA.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AzureTtsService {

    public static final String VOICE_MALE_US = "en-US-GuyNeural";
    public static final String VOICE_FEMALE_US = "en-US-AriaNeural";

    private final AzureSpeechConfig azureSpeechConfig;
    private HttpClient httpClient;

    @PostConstruct
    void init() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(azureSpeechConfig.timeoutSeconds()))
                .build();
    }

    /**
     * Chuyển đổi một từ hoặc câu tiếng Anh thành file âm thanh MP3.
     *
     * @param text      Từ vựng hoặc câu cần đọc
     * @param voiceName Tên giọng đọc (VD: VOICE_MALE_US hoặc VOICE_FEMALE_US)
     * @return Mảng byte chứa định dạng MP3
     */
    public byte[] synthesizeWord(String text, String voiceName) {
        String ssml = String.format(
                "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='en-US'>" +
                "  <voice name='%s'>" +
                "    <prosody rate='-5%%'>%s</prosody>" +
                "  </voice>" +
                "</speak>",
                voiceName != null ? voiceName : VOICE_MALE_US,
                escapeXml(text)
        );

        return callTtsApi(ssml);
    }

    /** Synthesizes trusted SSML built by an internal service, including multi-voice listening scripts. */
    public byte[] synthesizeSsml(String ssml) {
        if (ssml == null || ssml.isBlank() || ssml.length() > 30_000
                || !ssml.stripLeading().startsWith("<speak")) {
            throw new IllegalArgumentException("SSML must contain a valid speak document");
        }
        Duration timeout = Duration.ofSeconds(azureSpeechConfig.effectiveLongFormTimeoutSeconds());
        return callTtsApiWithRetry(ssml, timeout);
    }

    /**
     * Chuyển đổi âm vị IPA thành âm thanh MP3 chuẩn xác bằng thẻ SSML phoneme.
     *
     * @param ipaSymbol Ký hiệu IPA (VD: "iː", "ʃ", "æ")
     * @param voiceName Tên giọng đọc (VD: VOICE_MALE_US hoặc VOICE_FEMALE_US)
     * @return Mảng byte MP3
     */
    public byte[] synthesizePhoneme(String ipaSymbol, String voiceName) {
        // Dùng thẻ SSML phoneme với bảng mã alphabet="ipa"
        String cleanIpa = ipaSymbol.replace("/", "").trim();
        String ssml = String.format(
                "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='en-US'>" +
                "  <voice name='%s'>" +
                "    <phoneme alphabet='ipa' ph='%s'>%s</phoneme>" +
                "  </voice>" +
                "</speak>",
                voiceName != null ? voiceName : VOICE_MALE_US,
                escapeXml(cleanIpa),
                escapeXml(cleanIpa)
        );

        try {
            return callTtsApi(ssml);
        } catch (Exception e) {
            log.warn("Direct IPA synthesis failed for '{}', falling back to raw pronunciation: {}", cleanIpa, e.getMessage());
            return synthesizeWord(cleanIpa, voiceName);
        }
    }

    private byte[] callTtsApi(String ssml) {
        return callTtsApiWithRetry(ssml, defaultTimeout());
    }

    private Duration defaultTimeout() {
        return Duration.ofSeconds(Math.max(azureSpeechConfig.timeoutSeconds() * 2L, 10L));
    }

    private byte[] callTtsApiWithRetry(String ssml, Duration timeout) {
        if (azureSpeechConfig.subscriptionKey() == null || azureSpeechConfig.subscriptionKey().isBlank()) {
            throw new IllegalStateException("Azure Speech Subscription Key is missing. Please set AZURE_SPEECH_KEY in your environment.");
        }

        int maxAttempts = 2;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(azureSpeechConfig.ttsEndpoint()))
                        .timeout(timeout)
                        .header("Ocp-Apim-Subscription-Key", azureSpeechConfig.subscriptionKey())
                        .header("Content-Type", "application/ssml+xml")
                        .header("X-Microsoft-OutputFormat", "audio-16khz-128kbitrate-mono-mp3")
                        .header("User-Agent", "EnglishAppBackend")
                        .POST(HttpRequest.BodyPublishers.ofString(ssml))
                        .build();

                HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
                int status = response.statusCode();

                if (status == 200) {
                    return response.body();
                }

                String responseBody = response.body() != null
                        ? new String(response.body(), java.nio.charset.StandardCharsets.UTF_8)
                        : "";
                log.error("Azure TTS API returned HTTP {} on attempt {}/{}: {}",
                        status, attempt, maxAttempts, responseBody);

                boolean isTransient = status == 429 || (status >= 500 && status < 600);
                if (!isTransient || attempt == maxAttempts) {
                    throw new AppException(ErrorCode.AUDIO_PROCESSING_FAILED);
                }

                try {
                    Thread.sleep(500L);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new AppException(ErrorCode.AUDIO_PROCESSING_FAILED);
                }
            } catch (AppException e) {
                throw e;
            } catch (Exception e) {
                log.warn("Azure TTS call error on attempt {}/{}: {}", attempt, maxAttempts, e.getMessage());
                if (attempt == maxAttempts) {
                    log.error("Azure TTS failed after {} attempts: {}", maxAttempts, e.getMessage(), e);
                    throw new AppException(ErrorCode.AUDIO_PROCESSING_FAILED);
                }
                try {
                    Thread.sleep(500L);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new AppException(ErrorCode.AUDIO_PROCESSING_FAILED);
                }
            }
        }
        throw new AppException(ErrorCode.AUDIO_PROCESSING_FAILED);
    }

    private static String escapeXml(String input) {
        if (input == null) return "";
        return input.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
