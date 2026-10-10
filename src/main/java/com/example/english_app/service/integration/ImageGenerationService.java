package com.example.english_app.service.integration;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import com.example.english_app.repository.vocabulary.VocabularyRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class ImageGenerationService {
    static final int MAX_ATTEMPTS = 3;
    private static final String POLLINATIONS_URL = "https://image.pollinations.ai/prompt/";

    private final CloudinaryService cloudinaryService;
    private final VocabularyRepository vocabularyRepository;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    /**
     * Generates the picture of a saved vocabulary in the background and attaches it, so the admin does not wait
     * for the image service. A failure only leaves the vocabulary without a picture.
     */
    @Async
    public void generateForVocabulary(Long vocabularyId, String word) {
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                String url = generateImage(word);
                if (vocabularyRepository.attachImageIfMissing(vocabularyId, url) == 0) {
                    log.info("Vocabulary {} already has an image or was deleted; generated image unused", vocabularyId);
                }
                return;
            } catch (Exception e) {
                log.warn("Image generation for vocabulary {} failed (attempt {}/{}): {}",
                        vocabularyId, attempt, MAX_ATTEMPTS, e.getMessage());
                if (attempt < MAX_ATTEMPTS && !pause(attempt)) return;
            }
        }
        log.error("Gave up generating an image for vocabulary {} ('{}')", vocabularyId, word);
    }

    public String generateImage(String word) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(imageUrl(word)))
                .timeout(Duration.ofSeconds(60))
                .GET()
                .build();
        HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
        String contentType = response.headers().firstValue("Content-Type").orElse("");
        if (response.statusCode() != 200 || !contentType.startsWith("image/") || response.body().length == 0) {
            throw new IllegalStateException("Pollinations returned HTTP " + response.statusCode() + " " + contentType);
        }
        String publicId = "images/" + word.trim().toLowerCase().replaceAll("[^a-z0-9]+", "_");
        return cloudinaryService.uploadFile(response.body(), "image", publicId);
    }

    /** The prompt is only the word: adding the topic made the model draw the topic instead of the word. */
    static String imageUrl(String word) {
        String prompt = word.trim() + " cartoon illustration";
        return POLLINATIONS_URL + URLEncoder.encode(prompt, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private boolean pause(int attempt) {
        try {
            Thread.sleep(2000L * attempt);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
