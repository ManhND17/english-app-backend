package com.example.english_app.service.vocabulary.review;

import com.example.english_app.dto.response.VocabularyResponse;
import com.example.english_app.entity.enums.VocabularyExerciseType;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.service.gamification.MinigameQuestions;
import com.example.english_app.service.gamification.MinigameQuestions.Blank;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.example.english_app.constant.MinigameConstants.BLANK;
import static com.example.english_app.util.TextUtils.isBlank;
import static com.example.english_app.util.TextUtils.normalize;

/**
 * Builds the exercises of a vocabulary review (adaptive v2 §2.2) from the word's own data; a type whose data the word
 * lacks is simply not built. Choice answers are option keys, typed answers are the word as written in the source.
 */
@Component
public class VocabularyExercises {

    static final List<String> KEYS = List.of("A", "B", "C", "D", "E", "F");
    private static final int CHOICES = 4;
    private static final int IPA_CHOICES = 3;
    private static final int USAGE_SENTENCES = 3;

    private final MinigameQuestions minigameQuestions;
    private final ObjectMapper objectMapper;
    private final RandomGenerator random;

    @Autowired
    public VocabularyExercises(MinigameQuestions minigameQuestions, ObjectMapper objectMapper) {
        this(minigameQuestions, objectMapper, new SecureRandom());
    }

    VocabularyExercises(MinigameQuestions minigameQuestions, ObjectMapper objectMapper, RandomGenerator random) {
        this.minigameQuestions = minigameQuestions;
        this.objectMapper = objectMapper;
        this.random = random;
    }

    /** What exercises of one word are built from; read once per word and session. */
    public record Material(Vocabulary word, List<Vocabulary> distractors, List<Blank> blanks,
                           List<Blank> collocations, Optional<DialogueBlank> dialogue, List<Blank> otherWordsBlanks) {
    }

    public record DialogueBlank(List<VocabularyResponse.DialogueLine> lines, String answer) {
    }

    /** An exercise ready to store: the expected answer of each word it grades, and its hint if it has one. */
    public record Draft(VocabularyExerciseType type, ObjectNode question, Map<Long, String> expectedByWord,
                        ObjectNode hint) {
    }

    public Material material(Vocabulary word) {
        List<Vocabulary> distractors = minigameQuestions.distractors(word);
        List<Blank> otherBlanks = new ArrayList<>();
        for (Vocabulary other : distractors) {
            List<Blank> blanks = minigameQuestions.blanks(other);
            if (!blanks.isEmpty()) otherBlanks.add(blanks.get(random.nextInt(blanks.size())));
        }
        return new Material(word, distractors, minigameQuestions.blanks(word), collocationBlanks(word),
                dialogueBlank(word), otherBlanks);
    }

    public Optional<Draft> build(VocabularyExerciseType type, Material m) {
        Vocabulary word = m.word();
        String audio = MinigameQuestions.audioUrl(word);
        return switch (type) {
            case LISTEN_PICK_WORD -> audio == null ? Optional.empty()
                    : pickWord(type, m, node().put("audioUrl", audio));
            case LISTEN_PICK_MEANING -> audio == null ? Optional.empty() : pickMeaning(m, audio);
            case IMAGE_PICK_WORD -> isBlank(word.getImageUrl()) ? Optional.empty()
                    : pickWord(type, m, node().put("imageUrl", word.getImageUrl()));
            case PICK_IPA -> pickIpa(m);
            case SCRAMBLE -> Optional.of(scramble(word));
            case CLOZE_PICK -> pick(m.blanks()).flatMap(blank -> pickWord(type, m, sentence(blank)));
            case COLLOCATION_PICK -> pick(m.collocations()).flatMap(blank -> pickWord(type, m,
                    node().put("phrase", blank.sentence()).put("meaningVi", blank.translationVi())));
            case DIALOGUE_FILL -> m.dialogue().flatMap(dialogue -> pickWord(type, m, dialogueQuestion(dialogue)));
            case PICK_CORRECT_USAGE -> pickUsage(m);
            case TYPE_FROM_MEANING -> Optional.of(typed(type, word, node().put("definitionVi", word.getDefinitionVi()),
                    word.getWord().trim()));
            case DICTATION -> audio == null ? Optional.empty()
                    : Optional.of(typed(type, word, node().put("audioUrl", audio), word.getWord().trim()));
            case CLOZE_TYPE -> pick(m.blanks()).map(blank -> typed(type, word, sentence(blank), blank.answer()));
            case MATCH_PAIRS -> Optional.empty();
        };
    }

    /** One matching exercise over several words with distinct meanings: each word is graded on its own pair. */
    public Optional<Draft> matchPairs(List<Vocabulary> words) {
        Set<String> meanings = new HashSet<>();
        List<Vocabulary> playable = words.stream()
                .filter(word -> !isBlank(word.getDefinitionVi()) && meanings.add(normalize(word.getDefinitionVi())))
                .limit(KEYS.size())
                .toList();
        if (playable.size() < CHOICES) {
            return Optional.empty();
        }
        List<Vocabulary> shuffled = new ArrayList<>(playable);
        Collections.shuffle(shuffled, random);
        ArrayNode wordNodes = objectMapper.createArrayNode();
        ArrayNode meaningNodes = objectMapper.createArrayNode();
        Map<Long, String> expected = new LinkedHashMap<>();
        for (int i = 0; i < shuffled.size(); i++) {
            meaningNodes.addObject().put("key", KEYS.get(i)).put("text", shuffled.get(i).getDefinitionVi());
            expected.put(shuffled.get(i).getId(), KEYS.get(i));
        }
        playable.forEach(word -> wordNodes.addObject().put("vocabularyId", word.getId()).put("word", word.getWord()));
        ObjectNode question = node();
        question.set("words", wordNodes);
        question.set("meanings", meaningNodes);
        Map<Long, String> ordered = new LinkedHashMap<>();
        playable.forEach(word -> ordered.put(word.getId(), expected.get(word.getId())));
        return Optional.of(new Draft(VocabularyExerciseType.MATCH_PAIRS, question, ordered, null));
    }

    private Optional<Draft> pickWord(VocabularyExerciseType type, Material m, ObjectNode question) {
        if (m.distractors().size() < CHOICES - 1) return Optional.empty();
        List<String> wrong = m.distractors().stream().map(Vocabulary::getWord).toList();
        return Optional.of(choice(type, m.word(), question, m.word().getWord(), wrong));
    }

    private Optional<Draft> pickMeaning(Material m, String audio) {
        if (m.distractors().size() < CHOICES - 1) return Optional.empty();
        List<String> wrong = m.distractors().stream().map(Vocabulary::getDefinitionVi).toList();
        return Optional.of(choice(VocabularyExerciseType.LISTEN_PICK_MEANING, m.word(), node().put("audioUrl", audio),
                m.word().getDefinitionVi(), wrong));
    }

    private Optional<Draft> pickIpa(Material m) {
        String ipa = m.word().getIpaTranscription();
        if (isBlank(ipa)) return Optional.empty();
        Set<String> seen = new HashSet<>(Set.of(normalize(ipa)));
        List<String> wrong = m.distractors().stream().map(Vocabulary::getIpaTranscription)
                .filter(other -> !isBlank(other) && seen.add(normalize(other)))
                .limit(IPA_CHOICES - 1L)
                .toList();
        if (wrong.size() < IPA_CHOICES - 1) return Optional.empty();
        return Optional.of(choice(VocabularyExerciseType.PICK_IPA, m.word(), node().put("word", m.word().getWord()),
                ipa, wrong));
    }

    /** Which of three blanked sentences the word fits: its own example against examples of other words. */
    private Optional<Draft> pickUsage(Material m) {
        if (m.blanks().isEmpty() || m.otherWordsBlanks().size() < USAGE_SENTENCES - 1) return Optional.empty();
        List<String> wrong = m.otherWordsBlanks().stream().map(Blank::sentence).toList();
        String right = m.blanks().get(random.nextInt(m.blanks().size())).sentence();
        return Optional.of(choice(VocabularyExerciseType.PICK_CORRECT_USAGE, m.word(),
                node().put("word", m.word().getWord()), right, wrong.subList(0, USAGE_SENTENCES - 1)));
    }

    /** Shuffles the right option among the wrong ones; the hint leaves only one wrong option. */
    private Draft choice(VocabularyExerciseType type, Vocabulary word, ObjectNode question, String right,
                         List<String> wrong) {
        List<String> options = new ArrayList<>(wrong.subList(0, Math.min(wrong.size(), CHOICES - 1)));
        options.add(right);
        Collections.shuffle(options, random);
        ArrayNode optionNodes = objectMapper.createArrayNode();
        String expected = null;
        List<String> wrongKeys = new ArrayList<>();
        for (int i = 0; i < options.size(); i++) {
            optionNodes.addObject().put("key", KEYS.get(i)).put("text", options.get(i));
            if (options.get(i).equals(right) && expected == null) {
                expected = KEYS.get(i);
            } else {
                wrongKeys.add(KEYS.get(i));
            }
        }
        question.set("options", optionNodes);
        Collections.shuffle(wrongKeys, random);
        ArrayNode removed = objectMapper.createArrayNode();
        wrongKeys.subList(0, Math.max(0, wrongKeys.size() - 1)).forEach(removed::add);
        ObjectNode hint = node();
        hint.set("removedKeys", removed);
        return new Draft(type, question, Map.of(word.getId(), expected), removed.isEmpty() ? null : hint);
    }

    private Draft scramble(Vocabulary word) {
        String target = word.getWord().trim();
        ArrayNode letters = objectMapper.createArrayNode();
        for (String token : target.split("\\s+")) {
            minigameQuestions.scramble(token).forEach(letters::add);
        }
        ObjectNode question = node().put("definitionVi", word.getDefinitionVi());
        question.set("letters", letters);
        return typed(VocabularyExerciseType.SCRAMBLE, word, question, target);
    }

    /** A typed exercise; its hint is the first letter and the length of each word of the answer. */
    private Draft typed(VocabularyExerciseType type, Vocabulary word, ObjectNode question, String answer) {
        ObjectNode hint = node().put("firstLetter", answer.substring(0, 1));
        ArrayNode lengths = objectMapper.createArrayNode();
        for (String token : answer.split("\\s+")) lengths.add(token.length());
        hint.set("wordLengths", lengths);
        return new Draft(type, question, Map.of(word.getId(), answer), hint);
    }

    private ObjectNode sentence(Blank blank) {
        return node().put("sentence", blank.sentence()).put("translationVi", blank.translationVi());
    }

    private ObjectNode dialogueQuestion(DialogueBlank dialogue) {
        ArrayNode lines = objectMapper.createArrayNode();
        dialogue.lines().forEach(line -> lines.addObject().put("speaker", line.getSpeaker()).put("text", line.getText()));
        ObjectNode question = node();
        question.set("lines", lines);
        return question;
    }

    /** Collocations containing the word, with the word blanked: "make a ____". */
    private List<Blank> collocationBlanks(Vocabulary word) {
        Pattern pattern = MinigameQuestions.wordPattern(word.getWord().trim());
        List<Blank> blanks = new ArrayList<>();
        for (VocabularyResponse.Collocation collocation : read(word.getCollocationJson(),
                new TypeReference<List<VocabularyResponse.Collocation>>() { })) {
            if (collocation == null || isBlank(collocation.getPhrase())) continue;
            Matcher matcher = pattern.matcher(collocation.getPhrase());
            if (matcher.find() && !normalize(collocation.getPhrase()).equals(normalize(matcher.group()))) {
                blanks.add(new Blank(blankOut(collocation.getPhrase(), matcher), collocation.getMeaningVi(),
                        matcher.group()));
            }
        }
        return blanks;
    }

    /** The dialogue with the first line that contains the word blanked out. */
    private Optional<DialogueBlank> dialogueBlank(Vocabulary word) {
        List<VocabularyResponse.DialogueLine> lines = read(word.getDialogueJson(),
                new TypeReference<List<VocabularyResponse.DialogueLine>>() { });
        Pattern pattern = MinigameQuestions.wordPattern(word.getWord().trim());
        List<VocabularyResponse.DialogueLine> blanked = new ArrayList<>();
        String answer = null;
        for (VocabularyResponse.DialogueLine line : lines) {
            if (line == null || isBlank(line.getText())) continue;
            Matcher matcher = pattern.matcher(line.getText());
            if (answer == null && matcher.find()) {
                answer = matcher.group();
                blanked.add(VocabularyResponse.DialogueLine.builder().speaker(line.getSpeaker())
                        .text(blankOut(line.getText(), matcher)).build());
            } else {
                blanked.add(line);
            }
        }
        return answer == null || blanked.size() < 2 ? Optional.empty() : Optional.of(new DialogueBlank(blanked, answer));
    }

    private static String blankOut(String text, Matcher matcher) {
        return text.substring(0, matcher.start()) + BLANK + text.substring(matcher.end());
    }

    private <T> List<T> read(String json, TypeReference<List<T>> type) {
        if (isBlank(json)) return List.of();
        try {
            List<T> values = objectMapper.readValue(json, type);
            return values == null ? List.of() : values;
        } catch (Exception e) {
            return List.of();
        }
    }

    private <T> Optional<T> pick(List<T> values) {
        return values.isEmpty() ? Optional.empty() : Optional.of(values.get(random.nextInt(values.size())));
    }

    private ObjectNode node() {
        return objectMapper.createObjectNode();
    }
}
