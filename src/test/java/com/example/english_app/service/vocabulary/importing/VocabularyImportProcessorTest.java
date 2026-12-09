package com.example.english_app.service.vocabulary.importing;

import com.example.english_app.config.VocabularyContentProperties;
import com.example.english_app.service.audio.AzureTtsService;
import com.example.english_app.service.integration.CloudinaryService;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VocabularyImportProcessorTest {

    private final VocabularyImportStore store = mock(VocabularyImportStore.class);
    private final AzureTtsService tts = mock(AzureTtsService.class);
    private final CloudinaryService cloudinary = mock(CloudinaryService.class);
    private final VocabularyContentProperties properties = new VocabularyContentProperties();
    private final VocabularyImportProcessor processor = new VocabularyImportProcessor(store, tts, cloudinary, properties);

    @Test
    void wordAlreadyInTheLibraryIsSkippedWithoutCallingTts() {
        when(store.pending(7L)).thenReturn(Optional.of(new VocabularyImportStore.PendingItem(7L, "abandon")));
        when(store.wordExists("abandon")).thenReturn(true);

        processor.process(7L);

        verify(store).markSkipped(7L, VocabularyImportStore.ALREADY_EXISTS);
        verify(tts, never()).synthesizeWord(anyString(), anyString());
    }

    @Test
    void wordGetsBothPronunciationsAndIsSaved() {
        givenPendingWord();
        when(cloudinary.uploadWithMetadata(any(), eq("video"), eq("audio/abandon-us"))).thenReturn(file("us"));
        when(cloudinary.uploadWithMetadata(any(), eq("video"), eq("audio/abandon-uk"))).thenReturn(file("uk"));
        when(store.create(7L, "https://cdn.test/us.mp3", "https://cdn.test/uk.mp3")).thenReturn(true);

        processor.process(7L);

        verify(store).create(7L, "https://cdn.test/us.mp3", "https://cdn.test/uk.mp3");
        verify(cloudinary, never()).deleteFile(anyString(), anyString());
    }

    @Test
    void failedTtsMarksTheRowRetryableAndRemovesUploadedAudio() {
        givenPendingWord();
        when(cloudinary.uploadWithMetadata(any(), eq("video"), eq("audio/abandon-us"))).thenReturn(file("us"));
        when(cloudinary.uploadWithMetadata(any(), eq("video"), eq("audio/abandon-uk")))
                .thenThrow(new IllegalStateException("Azure down"));

        processor.process(7L);

        verify(store).markFailed(7L, VocabularyImportProcessor.PROVIDER_FAILED);
        verify(cloudinary).deleteFile("us", "video");
        verify(store, never()).create(any(), any(), any());
    }

    @Test
    void uploadedAudioIsRemovedWhenTheWordIsNotCreated() {
        givenPendingWord();
        when(cloudinary.uploadWithMetadata(any(), eq("video"), startsWith("audio/abandon-"))).thenReturn(file("us"));
        when(store.create(any(), any(), any())).thenReturn(false);

        processor.process(7L);

        verify(cloudinary, org.mockito.Mockito.times(2)).deleteFile("us", "video");
    }

    @Test
    void runProcessesEveryPendingRowThenClosesTheBatch() throws InterruptedException {
        properties.getImporting().setDelayBetweenWords(Duration.ZERO);
        when(store.pendingIds(eq(3L), anyInt())).thenReturn(List.of(7L), List.of());
        when(store.pending(7L)).thenReturn(Optional.empty());

        processor.run(3L);

        verify(store).pending(7L);
        verify(store).finish(3L);
    }

    private void givenPendingWord() {
        when(store.pending(7L)).thenReturn(Optional.of(new VocabularyImportStore.PendingItem(7L, "abandon")));
        when(tts.synthesizeWord(eq("abandon"), anyString())).thenReturn(new byte[] {1, 2, 3});
    }

    private static CloudinaryService.UploadedFile file(String name) {
        return new CloudinaryService.UploadedFile("https://cdn.test/" + name + ".mp3", name, "video");
    }
}
