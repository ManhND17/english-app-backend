package com.example.english_app.service.integration;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;

import org.springframework.stereotype.Service;

import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.storage.FileContentValidator;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class ImageGenerationService {
    static final String POLLINATIONS_URL = "https://image.pollinations.ai/prompt/";
    static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;

    private final CloudinaryService cloudinaryService;
    private final FileContentValidator contentValidator;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    /** Generates the picture of a vocabulary and stores it on Cloudinary; the caller deletes it if saving fails. */
    public CloudinaryService.UploadedFile generateImage(String word, String topic) {
        byte[] image = download(imageUrl(word, topic));
        return cloudinaryService.uploadWithMetadata(image, "image", "images/" + slug(word));
    }

    static String imageUrl(String word, String topic) {
        String prompt = "flat vector icon of " + word + " in the context of " + topic + ", white background";
        // Fully encoded: "?", "#", "/" or "&" in a word or topic must not change the request.
        return POLLINATIONS_URL + URLEncoder.encode(prompt, StandardCharsets.UTF_8).replace("+", "%20");
    }

    /** Cloudinary public id part: a word like "AC/DC" must not create folders. */
    public static String slug(String word) {
        String slug = word.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("(^_)|(_$)", "");
        return slug.isEmpty() ? "word" : slug;
    }

    byte[] download(String url) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60)).GET().build();
        HttpResponse<InputStream> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw ErrorCode.VOCABULARY_GENERATION_FAILED.toException();
        } catch (IOException e) {
            log.warn("Image provider unreachable: {}", e.getMessage());
            throw ErrorCode.VOCABULARY_GENERATION_FAILED.toException();
        }

        try (InputStream body = response.body()) {
            int status = response.statusCode();
            if (status >= 400 && status < 500) {
                // 402 = the free Pollinations endpoint now asks for payment; retrying does not help.
                log.warn("Image provider rejected the request with HTTP {}", status);
                throw ErrorCode.IMAGE_PROVIDER_REJECTED.toException();
            }
            String mime = response.headers().firstValue("Content-Type").orElse("").split(";")[0].strip();
            if (status != 200 || !mime.startsWith("image/")) {
                log.warn("Image provider returned HTTP {} {}", status, mime);
                throw ErrorCode.VOCABULARY_GENERATION_FAILED.toException();
            }
            byte[] image = body.readNBytes(MAX_IMAGE_BYTES + 1);
            if (image.length == 0 || image.length > MAX_IMAGE_BYTES || !contentValidator.isImage(image, mime)) {
                log.warn("Image provider returned an invalid image ({} bytes, {})", image.length, mime);
                throw ErrorCode.VOCABULARY_GENERATION_FAILED.toException();
            }
            return image;
        } catch (IOException e) {
            log.warn("Image download failed: {}", e.getMessage());
            throw ErrorCode.VOCABULARY_GENERATION_FAILED.toException();
        }
    }
}
