package com.example.english_app.service.vocabulary.review;

import com.example.english_app.config.AdaptiveReviewProperties;
import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.VocabularyExerciseType;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.service.vocabulary.review.VocabularyExercises.Draft;
import com.example.english_app.service.vocabulary.review.VocabularyExercises.Material;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.random.RandomGenerator;

import static com.example.english_app.entity.enums.VocabularyExerciseType.*;

/**
 * Picks 1–3 exercises per word from its current recall (adaptive v2 §2.3) and interleaves them (§2.4): never two
 * exercises of one word within {@link #GAP} positions, easier before harder for the same word, a type at most twice
 * in a row, and weak words share one matching exercise instead of a recognition exercise each.
 */
@Component
public class VocabularyReviewPlanner {

    static final int GAP = 2;
    private static final int MAX_SAME_TYPE_IN_ROW = 2;
    private static final int MIN_MATCH_WORDS = 4;
    /** A proficient word is checked on its usage one review in three. */
    private static final int USAGE_CHECK_ONE_IN = 3;

    private static final List<VocabularyExerciseType> RECOGNITION =
            List.of(LISTEN_PICK_WORD, LISTEN_PICK_MEANING, IMAGE_PICK_WORD, PICK_IPA);
    private static final List<VocabularyExerciseType> EARLY_RECALL = List.of(SCRAMBLE, CLOZE_PICK);
    private static final List<VocabularyExerciseType> USAGE = List.of(COLLOCATION_PICK, DIALOGUE_FILL, PICK_CORRECT_USAGE);
    private static final List<VocabularyExerciseType> LATE_PRODUCTION = List.of(DICTATION, CLOZE_TYPE);
    private static final List<VocabularyExerciseType> PRODUCTION = List.of(TYPE_FROM_MEANING, DICTATION);
    private static final List<VocabularyExerciseType> TYPED_USAGE =
            List.of(CLOZE_TYPE, COLLOCATION_PICK, DIALOGUE_FILL, PICK_CORRECT_USAGE);

    private final VocabularyExercises exercises;
    private final AdaptiveReviewProperties properties;
    private final RandomGenerator random;

    @Autowired
    public VocabularyReviewPlanner(VocabularyExercises exercises, AdaptiveReviewProperties properties) {
        this(exercises, properties, new SecureRandom());
    }

    VocabularyReviewPlanner(VocabularyExercises exercises, AdaptiveReviewProperties properties,
                            RandomGenerator random) {
        this.exercises = exercises;
        this.properties = properties;
        this.random = random;
    }

    /** A word to review with its recall now (0 for a word never reviewed). */
    public record Candidate(Vocabulary word, double recall, LearningStatus status) {
    }

    public enum HintPolicy {
        /** The hint is shown with the exercise. */
        PROVIDED,
        /** The learner may ask for it. */
        ON_REQUEST,
        NONE
    }

    /** An exercise at its place in the session; {@code words} are the words it grades. */
    public record Planned(int position, Draft draft, List<Vocabulary> words, HintPolicy hint) {
    }

    public List<Planned> plan(List<Candidate> candidates) {
        List<Candidate> weak = candidates.stream()
                .filter(c -> !settled(c.status()) && c.recall() < properties.getLowRecall())
                .toList();
        Optional<Draft> match = weak.size() >= MIN_MATCH_WORDS
                ? exercises.matchPairs(weak.stream().map(Candidate::word).toList())
                : Optional.empty();
        List<Long> matched = match.map(d -> List.copyOf(d.expectedByWord().keySet())).orElse(List.of());

        List<Deque<Item>> queues = new ArrayList<>();
        for (Candidate candidate : candidates) {
            List<Item> items = exercisesOf(candidate, matched.contains(candidate.word().getId()));
            if (!items.isEmpty() || matched.contains(candidate.word().getId())) {
                queues.add(new ArrayDeque<>(items));
            }
        }

        List<Planned> planned = new ArrayList<>();
        Map<Long, Integer> lastPosition = new HashMap<>();
        match.ifPresent(draft -> {
            List<Vocabulary> words = candidates.stream().map(Candidate::word)
                    .filter(word -> draft.expectedByWord().containsKey(word.getId())).toList();
            planned.add(new Planned(1, draft, words, HintPolicy.NONE));
            words.forEach(word -> lastPosition.put(word.getId(), 1));
        });
        interleave(queues, planned, lastPosition);
        return planned;
    }

    /** The exercises of one word, easiest first; a matched word skips its own recognition exercise. */
    List<Item> exercisesOf(Candidate candidate, boolean inMatch) {
        Material material = exercises.material(candidate.word());
        List<Item> items = new ArrayList<>();
        if (settled(candidate.status())) {
            boolean usage = candidate.status() == LearningStatus.PROFICIENT && random.nextInt(USAGE_CHECK_ONE_IN) == 0;
            first(material, usage ? TYPED_USAGE : shuffled(PRODUCTION), candidate, HintPolicy.NONE).ifPresent(items::add);
        } else if (candidate.recall() < properties.getLowRecall()) {
            if (!inMatch) first(material, shuffled(RECOGNITION), candidate, HintPolicy.NONE).ifPresent(items::add);
            first(material, shuffled(EARLY_RECALL), candidate, HintPolicy.NONE).ifPresent(items::add);
            first(material, List.of(TYPE_FROM_MEANING), candidate, HintPolicy.PROVIDED).ifPresent(items::add);
        } else if (candidate.recall() < properties.getHighRecall()) {
            List<VocabularyExerciseType> recall = new ArrayList<>(shuffled(USAGE));
            recall.addAll(shuffled(EARLY_RECALL));
            first(material, recall, candidate, HintPolicy.ON_REQUEST).ifPresent(items::add);
            List<VocabularyExerciseType> production = new ArrayList<>(shuffled(LATE_PRODUCTION));
            production.add(TYPE_FROM_MEANING);
            first(material, production, candidate, HintPolicy.ON_REQUEST).ifPresent(items::add);
        } else {
            first(material, shuffled(PRODUCTION), candidate, HintPolicy.NONE).ifPresent(items::add);
        }
        return items;
    }

    private Optional<Item> first(Material material, List<VocabularyExerciseType> types, Candidate candidate,
                                 HintPolicy hint) {
        for (VocabularyExerciseType type : types) {
            Optional<Draft> draft = exercises.build(type, material);
            if (draft.isPresent()) {
                HintPolicy policy = draft.get().hint() == null ? HintPolicy.NONE : hint;
                return Optional.of(new Item(candidate.word(), draft.get(), policy));
            }
        }
        return Optional.empty();
    }

    /**
     * Greedy: at each position, among the words allowed there (far enough from their last exercise, not a third
     * same type in a row) take the one with most exercises left, so no word is left to bunch up at the end. When no
     * word is allowed (few words left), the one waiting longest goes.
     */
    static void interleave(List<Deque<Item>> queues, List<Planned> planned, Map<Long, Integer> lastPosition) {
        int position = planned.size();
        while (queues.stream().anyMatch(queue -> !queue.isEmpty())) {
            position++;
            Deque<Item> chosen = null;
            boolean chosenRepeatsType = true;
            for (Deque<Item> queue : queues) {
                if (queue.isEmpty()) continue;
                Item next = queue.peekFirst();
                Integer last = lastPosition.get(next.word().getId());
                if (last != null && position - last <= GAP) continue;
                boolean repeatsType = repeatsType(planned, next.draft().type());
                if (chosen == null || (chosenRepeatsType && !repeatsType)
                        || (chosenRepeatsType == repeatsType && queue.size() > chosen.size())) {
                    chosen = queue;
                    chosenRepeatsType = repeatsType;
                }
            }
            if (chosen == null) {
                chosen = queues.stream().filter(queue -> !queue.isEmpty())
                        .min((a, b) -> Integer.compare(
                                lastPosition.getOrDefault(a.peekFirst().word().getId(), 0),
                                lastPosition.getOrDefault(b.peekFirst().word().getId(), 0)))
                        .orElseThrow();
            }
            Item item = chosen.pollFirst();
            planned.add(new Planned(position, item.draft(), List.of(item.word()), item.hint()));
            lastPosition.put(item.word().getId(), position);
        }
    }

    private static boolean repeatsType(List<Planned> planned, VocabularyExerciseType type) {
        int size = planned.size();
        if (size < MAX_SAME_TYPE_IN_ROW) return false;
        for (int i = size - MAX_SAME_TYPE_IN_ROW; i < size; i++) {
            if (planned.get(i).draft().type() != type) return false;
        }
        return true;
    }

    private static boolean settled(LearningStatus status) {
        return status == LearningStatus.MASTERED || status == LearningStatus.PROFICIENT;
    }

    private List<VocabularyExerciseType> shuffled(List<VocabularyExerciseType> types) {
        List<VocabularyExerciseType> copy = new ArrayList<>(types);
        Collections.shuffle(copy, random);
        return copy;
    }

    record Item(Vocabulary word, Draft draft, HintPolicy hint) {
    }
}
