package com.example.english_app.service.speaking;

import com.example.english_app.config.AzureSpeechConfig;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SpeakingTranscriberTest {

    private final SpeakingAiClient ai = mock(SpeakingAiClient.class);
    private final AtomicReference<String> contentType = new AtomicReference<>();
    private final AtomicReference<byte[]> requestAudio = new AtomicReference<>();
    private HttpServer server;
    private SpeakingTranscriber transcriber;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        transcriber = new SpeakingTranscriber(ai, new AzureSpeechConfig("test-only", "japaneast", 10, 60), new ObjectMapper());
        ReflectionTestUtils.setField(transcriber, "baseUrl", "http://127.0.0.1:" + server.getAddress().getPort());
        when(ai.transcribe(any(), anyString())).thenReturn(new SpeakingAiClient.Transcription("from gemini", null));
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private void azureAnswers(int status, String body) {
        server.createContext("/speech", exchange -> {
            contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            requestAudio.set(exchange.getRequestBody().readAllBytes());
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    private static byte[] wav(int sampleRate, int channels) {
        ByteBuffer header = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN);
        header.put("RIFF".getBytes()).putInt(56).put("WAVE".getBytes()).put("fmt ".getBytes()).putInt(16)
                .putShort((short) 1).putShort((short) channels).putInt(sampleRate)
                .putInt(sampleRate * channels * 2).putShort((short) (channels * 2)).putShort((short) 16)
                .put("data".getBytes()).putInt(20);
        return header.array();
    }

    @Test
    void azureTranscribesA16kWav() throws Exception {
        azureAnswers(200, "{\"RecognitionStatus\":\"Success\",\"DisplayText\":\"x\",\"NBest\":[{\"Display\":\"I want two coffees.\"}]}");

        SpeakingAiClient.Transcription result = transcriber.transcribe(wav(16000, 1), "audio/wav");

        assertThat(result.text()).isEqualTo("I want two coffees.");
        assertThat(contentType.get()).startsWith("audio/wav; codecs=audio/pcm; samplerate=16000");
        verify(ai, never()).transcribe(any(), anyString());
    }

    @Test
    void noSpeechIsReportedWithoutAskingGemini() throws Exception {
        azureAnswers(200, "{\"RecognitionStatus\":\"InitialSilenceTimeout\"}");

        assertThatThrownBy(() -> transcriber.transcribe(wav(16000, 1), "audio/wav"))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SPEAKING_AUDIO_NO_SPEECH));
        verify(ai, never()).transcribe(any(), anyString());
    }

    @Test
    void anAzureErrorFallsBackToGemini() throws Exception {
        azureAnswers(429, "{}");

        assertThat(transcriber.transcribe(wav(16000, 1), "audio/wav").text()).isEqualTo("from gemini");
    }

    @Test
    void recordingsAzureCannotReadGoToGemini() throws Exception {
        azureAnswers(200, "{\"RecognitionStatus\":\"Success\",\"DisplayText\":\"azure\"}");

        byte[] m4a = new byte[64];
        System.arraycopy("....ftypM4A ".getBytes(), 0, m4a, 0, 12);
        assertThat(transcriber.transcribe(m4a, "audio/mp4").text()).isEqualTo("from gemini");
        assertThat(contentType.get()).isNull();
    }

    @Test
    void geminiProviderOrMissingKeySkipsAzure() throws Exception {
        azureAnswers(200, "{\"RecognitionStatus\":\"Success\",\"DisplayText\":\"azure\"}");
        ReflectionTestUtils.setField(transcriber, "provider", "gemini");
        assertThat(transcriber.transcribe(wav(16000, 1), "audio/wav").text()).isEqualTo("from gemini");

        SpeakingTranscriber noKey = new SpeakingTranscriber(ai, new AzureSpeechConfig("", "japaneast", 10, 60), new ObjectMapper());
        assertThat(noKey.transcribe(wav(16000, 1), "audio/wav").text()).isEqualTo("from gemini");
        assertThat(contentType.get()).isNull();
    }

    @Test
    void opusContainersAreSentWithTheirType() {
        byte[] webm = new byte[64];
        webm[0] = 0x1A; webm[1] = 0x45; webm[2] = (byte) 0xDF; webm[3] = (byte) 0xA3;
        byte[] ogg = new byte[64];
        System.arraycopy("OggS".getBytes(), 0, ogg, 0, 4);

        assertThat(SpeakingTranscriber.azureContentType(webm)).isEqualTo("audio/webm; codecs=opus");
        assertThat(SpeakingTranscriber.azureContentType(ogg)).isEqualTo("audio/ogg; codecs=opus");
    }

    @Test
    void iosChunksAreRemovedWithoutChangingPcmAndAndroidBytesAreUnchanged() throws Exception {
        azureAnswers(200, "{\"RecognitionStatus\":\"Success\",\"DisplayText\":\"azure\"}");
        byte[] android = wav(16000, 1);
        android[44] = 42;
        byte[] ios = new byte[android.length + 14];
        System.arraycopy(android, 0, ios, 0, 12);
        ByteBuffer.wrap(ios).order(ByteOrder.LITTLE_ENDIAN).putInt(4, ios.length - 8);
        ByteBuffer.wrap(ios, 12, 14).order(ByteOrder.LITTLE_ENDIAN)
                .put("JUNK".getBytes(StandardCharsets.US_ASCII)).putInt(5).put(new byte[6]);
        System.arraycopy(android, 12, ios, 26, android.length - 12);

        assertThat(transcriber.transcribe(ios, "audio/wav").text()).isEqualTo("azure");
        assertThat(requestAudio.get()).isEqualTo(android);
        assertThat(SpeakingTranscriber.prepareAudio(android, "audio/wav")).isSameAs(android);
        verify(ai, never()).transcribe(any(), anyString());
    }

    @Test
    void nativeSampleRateIsNormalizedBeforeAzure() throws Exception {
        azureAnswers(200, "{\"RecognitionStatus\":\"Success\",\"DisplayText\":\"azure\"}");
        assertThat(transcriber.transcribe(wav(48000, 2), "audio/wav").text()).isEqualTo("azure");
        assertThat(SpeakingTranscriber.azureContentType(requestAudio.get())).startsWith("audio/wav;");
        verify(ai, never()).transcribe(any(), anyString());
    }

    @Test
    void invalidFinalizationNeverCallsEitherProvider() throws Exception {
        for (byte[] broken : new byte[][] {Arrays.copyOf(wav(16000, 1), 63), wav(16000, 1)}) {
            if (broken.length == 64) ByteBuffer.wrap(broken).order(ByteOrder.LITTLE_ENDIAN).putInt(40, -1);
            assertThatThrownBy(() -> transcriber.transcribe(broken, "audio/wav"))
                    .isInstanceOfSatisfying(AppException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AUDIO_EMPTY_OR_CORRUPT));
        }
        verify(ai, never()).transcribe(any(), anyString());
        assertThat(contentType.get()).isNull();
    }

    @Test
    void fallbackReceivesTheSameNormalizedWav() throws Exception {
        azureAnswers(503, "{}");
        byte[] input = wav(48000, 2);
        byte[] expected = SpeakingTranscriber.prepareAudio(input, "audio/wav");
        assertThat(transcriber.transcribe(input, "audio/mp4").text()).isEqualTo("from gemini");
        verify(ai).transcribe(org.mockito.AdditionalMatchers.aryEq(expected), org.mockito.ArgumentMatchers.eq("audio/wav"));
        assertThat(requestAudio.get()).isEqualTo(expected);
    }
}
