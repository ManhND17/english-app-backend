package com.example.english_app.service.vocabulary;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Optional;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.springframework.stereotype.Service;

import com.example.english_app.dto.response.AiVocabularyResponse;
import com.example.english_app.dto.response.VocabularyResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.PartOfSpeech;
import com.example.english_app.entity.enums.VocabularyQualityFlag;
import com.example.english_app.entity.enums.VocabularySource;
import com.example.english_app.entity.enums.VocabularyStatus;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.service.integration.AiTextService;
import com.example.english_app.service.audio.AzureTtsService;
import com.example.english_app.service.integration.CloudinaryService;
import com.example.english_app.service.integration.ImageGenerationService;
import com.example.english_app.service.user.ContentAuthorAccess;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Creates a DRAFT vocabulary with AI: text (Gemini), picture (Pollinations) and the American and British pronunciation
 * (Azure TTS) run in parallel, and the request returns once all of them are stored, so the vocabulary always has its
 * image and audio URLs.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class VocabularyGenerationService {
    private final AiTextService aiTextService;
    private final ImageGenerationService imageGenerationService;
    private final AzureTtsService azureTts;
    private final CloudinaryService cloudinaryService;
    private final VocabularyRepository vocabularyRepository;
    private final TopicRepository topicRepository;
    private final VocabularyService vocabularyService;
    private final ObjectMapper objectMapper;
    private final ContentAuthorAccess authorAccess;
    /** Provider calls block on network I/O; they must not occupy the shared ForkJoin common pool. */
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    /** Returns the DTO, never the entity: its relations (createdBy → User) would be serialized as they are. */
    public VocabularyResponse generate(String rawWord, Short topicId, CefrLevel cefr) {
        String word = rawWord.strip();
        var author = authorAccess.currentUser();
        Topic topic = topicRepository.findById(topicId).orElseThrow(ErrorCode.TOPIC_NOT_FOUND::toException);
        // Checked before any provider call: a duplicate would otherwise cost three AI requests for nothing.
        if (vocabularyRepository.existsByWord(word)) {
            throw ErrorCode.VOCABULARY_ALREADY_EXISTS.toException();
        }

        var text = CompletableFuture.supplyAsync(
                () -> aiTextService.generateVocabularyData(word, topic.getNameEn(), cefr.name()), executor);
        var image = CompletableFuture.supplyAsync(
                () -> imageGenerationService.generateImage(word, topic.getNameEn()), executor);
        var audioUs = CompletableFuture.supplyAsync(
                () -> pronounce(word, AzureTtsService.VOICE_FEMALE_US, "us"), executor);
        var audioUk = CompletableFuture.supplyAsync(
                () -> pronounce(word, AzureTtsService.VOICE_FEMALE_UK, "uk"), executor);

        Vocabulary saved;
        try {
            CompletableFuture.allOf(text, image, audioUs, audioUk).join();
            Vocabulary draft = vocabulary(word, topic, cefr, text.join(), image.join(), audioUs.join(), audioUk.join());
            draft.setCreatedBy(author);
            draft.setUpdatedBy(author);
            saved = vocabularyRepository.save(draft);
        } catch (RuntimeException e) {
            // Waits for the other tasks so files they upload after the failure are removed as well.
            CompletableFuture.allOf(image, audioUs, audioUk).exceptionally(ignored -> null).join();
            deleteUploaded(List.of(image, audioUs, audioUk));
            throw toAppException(e);
        }
        return vocabularyService.toResponse(saved, null);
    }

    private CloudinaryService.UploadedFile pronounce(String word, String voice, String accent) {
        byte[] audio = azureTts.synthesizeWord(word, voice);
        if (audio == null || audio.length == 0) {
            throw ErrorCode.SPEAKING_TTS_INVALID_OUTPUT.toException();
        }
        return cloudinaryService.uploadWithMetadata(audio, "video",
                "audio/" + ImageGenerationService.slug(word) + "-" + accent);
    }

    private Vocabulary vocabulary(String word, Topic topic, CefrLevel cefr, AiVocabularyResponse textData,
            CloudinaryService.UploadedFile image, CloudinaryService.UploadedFile audioUs,
            CloudinaryService.UploadedFile audioUk) {
        try {
            List<PartOfSpeech> partsOfSpeech = textData.getPartsOfSpeech() == null ? List.of()
                    : textData.getPartsOfSpeech().stream()
                            .map(PartOfSpeech::fromAlias).flatMap(Optional::stream).distinct().toList();
            EnumSet<VocabularyQualityFlag> flags = EnumSet.of(VocabularyQualityFlag.AI_GENERATED);
            if (partsOfSpeech.isEmpty()) {
                flags.add(VocabularyQualityFlag.POS_MISSING);
            }
            return Vocabulary.builder()
                    .word(word)
                    .topic(topic)
                    .cefrLevel(cefr)
                    .ipaTranscription(textData.getIpaTranscription())
                    .definitionVi(textData.getDefinitionVi())
                    .nuanceNote(textData.getNuanceNote())
                    .partsOfSpeech(new ArrayList<>(partsOfSpeech))
                    .exampleSentencesJson(objectMapper.writeValueAsString(textData.getExampleSentencesJson()))
                    .collocationJson(objectMapper.writeValueAsString(textData.getCollocationJson()))
                    .dialogueJson(objectMapper.writeValueAsString(textData.getDialogueJson()))
                    .imageUrl(image.url())
                    .audioUsUrl(audioUs.url())
                    .audioUkUrl(audioUk.url())
                    .status(VocabularyStatus.DRAFT)
                    .source(VocabularySource.AI_GENERATED)
                    .qualityFlags(flags)
                    .build();
        } catch (Exception e) {
            throw ErrorCode.VOCABULARY_GENERATION_FAILED.toException();
        }
    }

    private void deleteUploaded(List<CompletableFuture<CloudinaryService.UploadedFile>> uploads) {
        for (var upload : uploads) {
            if (!upload.isDone() || upload.isCompletedExceptionally()) continue;
            CloudinaryService.UploadedFile file = upload.join();
            try {
                cloudinaryService.deleteFile(file.publicId(), file.resourceType());
            } catch (RuntimeException e) {
                log.warn("Could not delete orphan Cloudinary file {}", file.publicId());
            }
        }
    }

    /** Provider details stay in the log; the admin gets a stable error code. */
    private static AppException toAppException(Throwable failure) {
        Throwable cause = failure instanceof CompletionException && failure.getCause() != null
                ? failure.getCause()
                : failure;
        if (cause instanceof AppException appException) return appException;
        log.error("Vocabulary generation failed", cause);
        return ErrorCode.VOCABULARY_GENERATION_FAILED.toException();
    }

    @PreDestroy
    void close() {
        executor.shutdown();
    }
}
