package com.example.english_app.service.ipa;

import com.example.english_app.entity.ipa.IpaExampleWord;
import com.example.english_app.entity.ipa.IpaMinimalPair;
import com.example.english_app.entity.ipa.IpaPhoneme;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.ipa.IpaExampleWordRepository;
import com.example.english_app.repository.ipa.IpaMinimalPairRepository;
import com.example.english_app.repository.ipa.IpaPhonemeRepository;
import com.example.english_app.service.audio.AzureTtsService;
import com.example.english_app.service.integration.CloudinaryService;
import com.example.english_app.service.speaking.AudioMetricsService;
import com.example.english_app.service.storage.AzureBlobStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class IpaMediaGeneratorService {

    private static final int MIN_MP3_BYTES = 512;
    private static final int MAX_WORD_LENGTH = 150;
    private static final Pattern ALLOWED_TEXT_PATTERN = Pattern.compile("[\\p{L}0-9 '\\-.,!?]+");

    private final IpaPhonemeRepository phonemeRepository;
    private final IpaExampleWordRepository exampleWordRepository;
    private final IpaMinimalPairRepository minimalPairRepository;
    private final AzureTtsService ttsService;
    private final AzureBlobStorageService blobStorageService;
    private final CloudinaryService cloudinaryService;

    public record GeneratedWordAudio(
            String word,
            String accent,
            String gender,
            String voiceName,
            String audioUrl
    ) {}

    public GeneratedWordAudio generateWordAudio(String rawWord, String rawAccent, String rawGender) {
        if (rawWord == null || rawWord.isBlank()) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Vui lòng nhập từ vựng cần sinh audio");
        }
        String word = rawWord.trim();
        if (word.length() > MAX_WORD_LENGTH || !ALLOWED_TEXT_PATTERN.matcher(word).matches()) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Từ vựng không hợp lệ (chỉ gồm chữ cái, số, dấu câu cơ bản và tối đa 150 ký tự)");
        }

        String accent = (rawAccent == null || rawAccent.isBlank())
                ? "US"
                : rawAccent.trim().toUpperCase(Locale.ROOT);
        if (!"US".equals(accent) && !"UK".equals(accent)) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Giọng vùng miền phải là US hoặc UK");
        }

        String gender = (rawGender == null || rawGender.isBlank())
                ? "FEMALE"
                : rawGender.trim().toUpperCase(Locale.ROOT);
        if (!"MALE".equals(gender) && !"FEMALE".equals(gender)) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Giới tính giọng đọc phải là MALE hoặc FEMALE");
        }

        String voiceName = resolveVoiceName(accent, gender);
        byte[] audioBytes = ttsService.synthesizeWord(word, voiceName);
        if (audioBytes == null || audioBytes.length < MIN_MP3_BYTES
                || !"audio/mpeg".equals(AudioMetricsService.detectMime(audioBytes))) {
            throw new AppException(ErrorCode.AUDIO_PROCESSING_FAILED);
        }

        String slug = sanitize(word.toLowerCase(Locale.ROOT)) + "_" + accent.toLowerCase(Locale.ROOT) + "_" + gender.toLowerCase(Locale.ROOT);
        String audioUrl = blobStorageService.isConfigured()
                ? blobStorageService.uploadAudio("audio/words/" + slug + ".mp3", audioBytes, "audio/mpeg")
                : cloudinaryService.uploadFile(audioBytes, "video", "audio/words/" + slug);

        return new GeneratedWordAudio(word, accent, gender, voiceName, audioUrl);
    }

    private static String resolveVoiceName(String accent, String gender) {
        if ("UK".equals(accent)) {
            return "MALE".equals(gender) ? AzureTtsService.VOICE_MALE_UK : AzureTtsService.VOICE_FEMALE_UK;
        }
        return "MALE".equals(gender) ? AzureTtsService.VOICE_MALE_US : AzureTtsService.VOICE_JENNY_US;
    }

    @CacheEvict(value = {"ipa_phonemes_v2", "ipa_phoneme_detail_v2"}, allEntries = true)
    public Map<String, Object> generateAllIpaAudio(boolean overwriteAll) {
        log.info("Starting batch IPA audio generation with Azure TTS (overwriteAll={})...", overwriteAll);

        int phonemesUpdated = 0;
        int wordsUpdated = 0;
        int pairsUpdated = 0;

        List<IpaPhoneme> phonemes = phonemeRepository.findAll();
        for (IpaPhoneme phoneme : phonemes) {
            boolean needMale = overwriteAll || isPlaceholder(phoneme.getAudioMaleUrl());
            boolean needFemale = overwriteAll || isPlaceholder(phoneme.getAudioFemaleUrl());

            if (needMale) {
                try {
                    byte[] maleAudio = ttsService.synthesizePhoneme(phoneme.getSymbol(), AzureTtsService.VOICE_MALE_US);
                    String blobName = "audio/phonemes/" + sanitize(phoneme.getSymbol()) + "_male.mp3";
                    String url = blobStorageService.uploadAudio(blobName, maleAudio, "audio/mpeg");
                    phoneme.setAudioMaleUrl(url);
                } catch (Exception e) {
                    log.error("Failed to generate male audio for phoneme {}: {}", phoneme.getSymbol(), e.getMessage());
                }
            }

            if (needFemale) {
                try {
                    byte[] femaleAudio = ttsService.synthesizePhoneme(phoneme.getSymbol(), AzureTtsService.VOICE_FEMALE_US);
                    String blobName = "audio/phonemes/" + sanitize(phoneme.getSymbol()) + "_female.mp3";
                    String url = blobStorageService.uploadAudio(blobName, femaleAudio, "audio/mpeg");
                    phoneme.setAudioFemaleUrl(url);
                } catch (Exception e) {
                    log.error("Failed to generate female audio for phoneme {}: {}", phoneme.getSymbol(), e.getMessage());
                }
            }

            if (needMale || needFemale) {
                phonemeRepository.save(phoneme);
                phonemesUpdated++;
            }
        }

        List<IpaExampleWord> words = exampleWordRepository.findAll();
        for (IpaExampleWord word : words) {
            if (overwriteAll || isPlaceholder(word.getAudioUrl())) {
                try {
                    byte[] wordAudio = ttsService.synthesizeWord(word.getWord(), AzureTtsService.VOICE_MALE_US);
                    String blobName = "audio/words/" + sanitize(word.getWord()) + ".mp3";
                    String url = blobStorageService.uploadAudio(blobName, wordAudio, "audio/mpeg");
                    word.setAudioUrl(url);
                    exampleWordRepository.save(word);
                    wordsUpdated++;
                } catch (Exception e) {
                    log.error("Failed to generate audio for word {}: {}", word.getWord(), e.getMessage());
                }
            }
        }

        List<IpaMinimalPair> pairs = minimalPairRepository.findAll();
        for (IpaMinimalPair pair : pairs) {
            boolean needAudio1 = overwriteAll || isPlaceholder(pair.getAudio1Url());
            boolean needAudio2 = overwriteAll || isPlaceholder(pair.getAudio2Url());

            if (needAudio1) {
                try {
                    byte[] audio1 = ttsService.synthesizeWord(pair.getWord1(), AzureTtsService.VOICE_MALE_US);
                    String blobName = "audio/minimal_pairs/" + sanitize(pair.getWord1()) + ".mp3";
                    String url = blobStorageService.uploadAudio(blobName, audio1, "audio/mpeg");
                    pair.setAudio1Url(url);
                } catch (Exception e) {
                    log.error("Failed to generate audio for pair word1 {}: {}", pair.getWord1(), e.getMessage());
                }
            }

            if (needAudio2) {
                try {
                    byte[] audio2 = ttsService.synthesizeWord(pair.getWord2(), AzureTtsService.VOICE_MALE_US);
                    String blobName = "audio/minimal_pairs/" + sanitize(pair.getWord2()) + ".mp3";
                    String url = blobStorageService.uploadAudio(blobName, audio2, "audio/mpeg");
                    pair.setAudio2Url(url);
                } catch (Exception e) {
                    log.error("Failed to generate audio for pair word2 {}: {}", pair.getWord2(), e.getMessage());
                }
            }

            if (needAudio1 || needAudio2) {
                minimalPairRepository.save(pair);
                pairsUpdated++;
            }
        }

        log.info("Batch generation complete! Updated {} phonemes, {} example words, and {} minimal pairs.", phonemesUpdated, wordsUpdated, pairsUpdated);

        Map<String, Object> result = new HashMap<>();
        result.put("phonemesUpdated", phonemesUpdated);
        result.put("wordsUpdated", wordsUpdated);
        result.put("minimalPairsUpdated", pairsUpdated);
        result.put("status", "SUCCESS");
        result.put("message", String.format("Đã tự động tạo và lưu trữ thành công %d âm vị, %d từ vựng và %d cặp âm lên Azure Blob Storage!", phonemesUpdated, wordsUpdated, pairsUpdated));
        return result;
    }

    private boolean isPlaceholder(String url) {
        return url == null || url.isBlank() || !url.contains(".blob.core.windows.net");
    }

    private String sanitize(String input) {
        if (input == null) return "unknown";
        return input.replaceAll("[^a-zA-Z0-9_-]", "_");
    }
}
