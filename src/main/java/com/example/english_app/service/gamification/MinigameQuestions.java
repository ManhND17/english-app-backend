package com.example.english_app.service.gamification;

import com.example.english_app.dto.response.VocabularyResponse;
import com.example.english_app.entity.enums.GameType;
import com.example.english_app.entity.enums.VocabularyStatus;
import com.example.english_app.entity.vocabulary.MinigameRoundQuestion;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static com.example.english_app.constant.MinigameConstants.*;
import static com.example.english_app.util.TextUtils.isBlank;
import static com.example.english_app.util.TextUtils.normalize;

/**
 * The four questions of a word round, easiest first: Matching Flash, Listen &amp; Choose, Word Scramble, Fill Context.
 * Builds them (wrong choices from other words of the topic, then from the same CEFR level) and grades the answers.
 */
@Component
public class MinigameQuestions {

    private final VocabularyRepository vocabularyRepository;
    private final ObjectMapper objectMapper;
    private final RandomGenerator random;

    @Autowired
    public MinigameQuestions(VocabularyRepository vocabularyRepository, ObjectMapper objectMapper) {
        this(vocabularyRepository, objectMapper, new SecureRandom());
    }

    MinigameQuestions(VocabularyRepository vocabularyRepository, ObjectMapper objectMapper,
            RandomGenerator random) {
        this.vocabularyRepository = vocabularyRepository;
        this.objectMapper = objectMapper;
        this.random = random;
    }

    /** The four questions in play order, without round or issue time; throws if the word cannot be played. */
    public List<MinigameRoundQuestion> generate(Vocabulary word) {
        if (word.getStatus() != VocabularyStatus.PUBLISHED || !missingForGames(word).isEmpty()) {
            throw ErrorCode.VOCABULARY_NOT_PLAYABLE.toException();
        }
        List<Vocabulary> distractors = distractors(word);
        if (distractors.size() < WRONG_CHOICES) {
            throw ErrorCode.VOCABULARY_NOT_PLAYABLE.toException();
        }
        List<Blank> blanks = blanks(word);
        return List.of(
                matchingFlash(word, distractors),
                listenChoose(word, distractors),
                wordScramble(word),
                fillContext(blanks.get(random.nextInt(blanks.size()))));
    }

    /** Choice games compare option keys; typed games compare words, ignoring case, extra spaces and curly quotes. */
    public static boolean isCorrect(GameType gameType, String answer, String expected) {
        if (answer == null || expected == null) {
            return false;
        }
        return switch (gameType) {
            case MATCHING_FLASH, LISTEN_CHOOSE -> answer.trim().equalsIgnoreCase(expected);
            case WORD_SCRAMBLE, FILL_CONTEXT -> normalize(answer).equals(normalize(expected));
        };
    }

    /** What the word lacks for the four games (meaning, audio, an example sentence containing it); empty if playable. */
    public List<String> missingForGames(Vocabulary word) {
        List<String> missing = new ArrayList<>();
        if (isBlank(word.getDefinitionVi())) missing.add(MISSING_DEFINITION);
        if (audioUrl(word) == null) missing.add(MISSING_AUDIO);
        if (blanks(word).isEmpty()) missing.add(MISSING_EXAMPLE_SENTENCE);
        return missing;
    }

    private MinigameRoundQuestion matchingFlash(Vocabulary word, List<Vocabulary> distractors) {
        ObjectNode prompt = objectMapper.createObjectNode()
                .put("word", word.getWord())
                .put("ipaTranscription", word.getIpaTranscription())
                .put("imageUrl", word.getImageUrl());
        List<String> choices = new ArrayList<>(distractors.stream().map(Vocabulary::getDefinitionVi).toList());
        return choiceQuestion(1, GameType.MATCHING_FLASH, prompt, word.getDefinitionVi(), choices);
    }

    private MinigameRoundQuestion listenChoose(Vocabulary word, List<Vocabulary> distractors) {
        ObjectNode prompt = objectMapper.createObjectNode().put("audioUrl", audioUrl(word));
        List<String> choices = new ArrayList<>(distractors.stream().map(Vocabulary::getWord).toList());
        return choiceQuestion(2, GameType.LISTEN_CHOOSE, prompt, word.getWord(), choices);
    }

    private MinigameRoundQuestion wordScramble(Vocabulary word) {
        String target = word.getWord().trim();
        List<String> tokens = List.of(target.split("\\s+"));
        ArrayNode letters = objectMapper.createArrayNode();
        ArrayNode wordLengths = objectMapper.createArrayNode();
        for (String token : tokens) {
            scramble(token).forEach(letters::add);
            wordLengths.add(token.length());
        }
        ObjectNode prompt = objectMapper.createObjectNode().put("definitionVi", word.getDefinitionVi());
        prompt.set("letters", letters);
        prompt.set("wordLengths", wordLengths);
        return question(3, GameType.WORD_SCRAMBLE, prompt, null, target);
    }

    private MinigameRoundQuestion fillContext(Blank blank) {
        ObjectNode prompt = objectMapper.createObjectNode()
                .put("sentence", blank.sentence())
                .put("translationVi", blank.translationVi());
        return question(4, GameType.FILL_CONTEXT, prompt, null, blank.answer());
    }

    /** Shuffles the right choice among the wrong ones and keys them A–D; the expected answer is the right key. */
    private MinigameRoundQuestion choiceQuestion(int position, GameType gameType, ObjectNode prompt, String right,
            List<String> wrong) {
        List<String> choices = new ArrayList<>(wrong.subList(0, WRONG_CHOICES));
        choices.add(right);
        Collections.shuffle(choices, random);
        ArrayNode options = objectMapper.createArrayNode();
        String expectedKey = null;
        for (int i = 0; i < choices.size(); i++) {
            options.addObject().put("key", OPTION_KEYS.get(i)).put("text", choices.get(i));
            if (choices.get(i).equals(right)) expectedKey = OPTION_KEYS.get(i);
        }
        return question(position, gameType, prompt, options, expectedKey);
    }

    private static MinigameRoundQuestion question(int position, GameType gameType, JsonNode prompt, JsonNode options,
            String expectedAnswer) {
        return MinigameRoundQuestion.builder()
                .position((short) position)
                .gameType(gameType)
                .prompt(prompt)
                .options(options)
                .expectedAnswer(expectedAnswer)
                .build();
    }

    /** Three other words whose spelling and meaning both differ from the target and from each other. */
    public List<Vocabulary> distractors(Vocabulary word) {
        Set<String> usedWords = new HashSet<>(Set.of(normalize(word.getWord())));
        Set<String> usedMeanings = new HashSet<>(Set.of(normalize(word.getDefinitionVi())));
        List<Vocabulary> picked = new ArrayList<>();
        Short topicId = word.getTopic().getId();
        pickDistinct(vocabularyRepository.findDistractorsInTopic(topicId, word.getId(),
                PageRequest.of(0, DISTRACTOR_POOL)), usedWords, usedMeanings, picked);
        if (picked.size() < WRONG_CHOICES && word.getCefrLevel() != null) {
            pickDistinct(vocabularyRepository.findDistractorsByCefr(word.getCefrLevel(), topicId,
                    PageRequest.of(0, DISTRACTOR_POOL)), usedWords, usedMeanings, picked);
        }
        return picked;
    }

    private void pickDistinct(List<Vocabulary> pool, Set<String> usedWords, Set<String> usedMeanings,
            List<Vocabulary> picked) {
        List<Vocabulary> shuffled = new ArrayList<>(pool);
        Collections.shuffle(shuffled, random);
        for (Vocabulary candidate : shuffled) {
            if (picked.size() == WRONG_CHOICES) return;
            if (isBlank(candidate.getDefinitionVi())) continue;
            if (usedWords.add(normalize(candidate.getWord())) && usedMeanings.add(normalize(candidate.getDefinitionVi()))) {
                picked.add(candidate);
            }
        }
    }

    /** Shuffles a word's letters; retries so the shuffle differs from the word whenever its letters allow it. */
    public List<String> scramble(String token) {
        List<String> letters = token.codePoints().mapToObj(Character::toString).collect(Collectors.toList());
        boolean canDiffer = new HashSet<>(letters).size() > 1;
        for (int attempt = 0; attempt < SHUFFLE_ATTEMPTS; attempt++) {
            Collections.shuffle(letters, random);
            if (!canDiffer || !String.join("", letters).equals(token)) break;
        }
        return letters;
    }

    /** Example sentences that contain the word (or an inflected form of it), with that occurrence blanked out. */
    public List<Blank> blanks(Vocabulary word) {
        if (isBlank(word.getWord()) || isBlank(word.getExampleSentencesJson())) {
            return List.of();
        }
        Pattern pattern = wordPattern(word.getWord().trim());
        List<Blank> blanks = new ArrayList<>();
        for (VocabularyResponse.ExampleSentence example : exampleSentences(word.getExampleSentencesJson())) {
            if (isBlank(example.getSentence())) continue;
            Matcher matcher = pattern.matcher(example.getSentence());
            if (matcher.find()) {
                String sentence = example.getSentence();
                blanks.add(new Blank(sentence.substring(0, matcher.start()) + BLANK + sentence.substring(matcher.end()),
                        example.getTranslationVi(), matcher.group()));
            }
        }
        return blanks;
    }

    /** The word or a regular inflection of it, as a whole word: travel → travels, travelled, travelling. */
    public static Pattern wordPattern(String word) {
        Set<String> forms = new LinkedHashSet<>(List.of(word));
        if (!word.contains(" ")) {
            String lower = word.toLowerCase(Locale.ROOT);
            char last = lower.charAt(lower.length() - 1);
            for (String suffix : List.of("s", "es", "ed", "d", "ing")) forms.add(word + suffix);
            forms.add(word + last + "ed");
            forms.add(word + last + "ing");
            if (lower.endsWith("e") && word.length() > 2) {
                String stem = word.substring(0, word.length() - 1);
                forms.add(stem + "ing");
            }
            if (lower.endsWith("y") && word.length() > 2) {
                String stem = word.substring(0, word.length() - 1);
                forms.add(stem + "ies");
                forms.add(stem + "ied");
            }
        }
        String alternatives = forms.stream()
                .sorted(Comparator.comparingInt(String::length).reversed())
                .map(Pattern::quote)
                .collect(Collectors.joining("|"));
        return Pattern.compile("(?<![\\p{L}])(?:" + alternatives + ")(?![\\p{L}])",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    private List<VocabularyResponse.ExampleSentence> exampleSentences(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<List<VocabularyResponse.ExampleSentence>>() { });
        } catch (Exception e) {
            return List.of();
        }
    }

    public static String audioUrl(Vocabulary word) {
        if (!isBlank(word.getAudioUsUrl())) return word.getAudioUsUrl();
        return isBlank(word.getAudioUkUrl()) ? null : word.getAudioUkUrl();
    }

    public record Blank(String sentence, String translationVi, String answer) {
    }
}
