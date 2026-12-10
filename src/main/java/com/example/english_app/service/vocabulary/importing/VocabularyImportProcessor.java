package com.example.english_app.service.vocabulary.importing;

import com.example.english_app.config.VocabularyContentProperties;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.audio.AzureTtsService;
import com.example.english_app.service.integration.CloudinaryService;
import com.example.english_app.service.integration.ImageGenerationService;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;

/**
 * Turns the PENDING rows of an import batch into vocabulary awaiting review, word by word: American and British
 * pronunciation from Azure TTS, uploaded to Cloudinary, then the word is saved. A row whose provider call fails is
 * marked FAILED and can be retried; a batch interrupted by a restart keeps its PENDING rows and resumes on retry.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class VocabularyImportProcessor {

    private static final int PAGE_SIZE = 50;
    static final String PROVIDER_FAILED = "Không tạo được phát âm hoặc không lưu được từ; có thể thử lại";

    private final VocabularyImportStore store;
    private final AzureTtsService azureTts;
    private final CloudinaryService cloudinaryService;
    private final VocabularyContentProperties properties;

    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final Set<Long> activeBatches = ConcurrentHashMap.newKeySet();
    /** One batch at a time: batches in parallel would multiply the Azure TTS request rate. */
    private final Semaphore turn = new Semaphore(1);

    public void start(Long batchId) {
        if (!activeBatches.add(batchId)) {
            throw ErrorCode.VOCABULARY_IMPORT_BATCH_RUNNING.toException();
        }
        executor.execute(() -> {
            try {
                turn.acquire();
                try {
                    run(batchId);
                } finally {
                    turn.release();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (RuntimeException e) {
                log.error("Vocabulary import batch {} stopped; retry resumes its pending rows", batchId, e);
            } finally {
                activeBatches.remove(batchId);
            }
        });
    }

    public boolean isRunning(Long batchId) {
        return activeBatches.contains(batchId);
    }

    void run(Long batchId) throws InterruptedException {
        List<Long> itemIds;
        while (!(itemIds = store.pendingIds(batchId, PAGE_SIZE)).isEmpty()) {
            for (Long itemId : itemIds) {
                process(itemId);
                Thread.sleep(properties.getImporting().getDelayBetweenWords());
            }
        }
        store.finish(batchId);
    }

    void process(Long itemId) {
        VocabularyImportStore.PendingItem item = store.pending(itemId).orElse(null);
        if (item == null) {
            return;
        }
        if (store.wordExists(item.word())) {
            store.markSkipped(itemId, VocabularyImportStore.ALREADY_EXISTS);
            return;
        }
        List<CloudinaryService.UploadedFile> uploaded = new ArrayList<>();
        try {
            uploaded.add(pronounce(item.word(), AzureTtsService.VOICE_FEMALE_US, "us"));
            uploaded.add(pronounce(item.word(), AzureTtsService.VOICE_FEMALE_UK, "uk"));
            if (!store.create(itemId, uploaded.get(0).url(), uploaded.get(1).url())) {
                deleteUploaded(uploaded);
            }
        } catch (RuntimeException e) {
            deleteUploaded(uploaded);
            log.warn("Vocabulary import row {} ('{}') failed", itemId, item.word(), e);
            store.markFailed(itemId, e instanceof AppException app ? app.getMessage() : PROVIDER_FAILED);
        }
    }

    private CloudinaryService.UploadedFile pronounce(String word, String voice, String accent) {
        byte[] audio = azureTts.synthesizeWord(word, voice);
        if (audio == null || audio.length == 0) {
            throw ErrorCode.SPEAKING_TTS_INVALID_OUTPUT.toException();
        }
        return cloudinaryService.uploadWithMetadata(audio, "video",
                "audio/" + ImageGenerationService.slug(word) + "-" + accent);
    }

    private void deleteUploaded(List<CloudinaryService.UploadedFile> files) {
        for (CloudinaryService.UploadedFile file : files) {
            try {
                cloudinaryService.deleteFile(file.publicId(), file.resourceType());
            } catch (RuntimeException e) {
                log.warn("Could not delete orphan Cloudinary file {}", file.publicId());
            }
        }
    }

    @PreDestroy
    void close() {
        executor.shutdownNow();
    }
}
