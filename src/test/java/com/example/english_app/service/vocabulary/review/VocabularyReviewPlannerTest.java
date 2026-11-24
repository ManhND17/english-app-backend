package com.example.english_app.service.vocabulary.review;

import com.example.english_app.config.AdaptiveReviewProperties;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.VocabularyExerciseGroup;
import com.example.english_app.entity.enums.VocabularyExerciseType;
import com.example.english_app.entity.enums.VocabularyStatus;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.service.gamification.MinigameQuestions;
import com.example.english_app.service.vocabulary.review.VocabularyReviewPlanner.Candidate;
import com.example.english_app.service.vocabulary.review.VocabularyReviewPlanner.HintPolicy;
import com.example.english_app.service.vocabulary.review.VocabularyReviewPlanner.Planned;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class VocabularyReviewPlannerTest {

    private static final Topic TOPIC = Topic.builder().id((short) 1).build();
    private static final String[] WORDS = {"decision", "journey", "harvest", "library", "weather", "kitchen",
            "teacher", "village", "holiday", "picture"};

    private final List<Vocabulary> vocabulary = LongStream.range(0, WORDS.length)
            .mapToObj(i -> word(i + 1, WORDS[(int) i])).toList();
    private final VocabularyExercises exercises;
    private final VocabularyReviewPlanner planner;

    VocabularyReviewPlannerTest() {
        VocabularyRepository repository = mock(VocabularyRepository.class);
        when(repository.findDistractorsInTopic(any(), anyLong(), any())).thenAnswer(call -> vocabulary.stream()
                .filter(v -> !v.getId().equals(call.getArgument(1))).toList());
        ObjectMapper mapper = new ObjectMapper();
        exercises = new VocabularyExercises(new MinigameQuestions(repository, mapper), mapper);
        planner = new VocabularyReviewPlanner(exercises, new AdaptiveReviewProperties());
    }

    @RepeatedTest(5)
    void weakWordsShareAMatchingExerciseThenRecallThenTypeWithTheHintShown() {
        List<Candidate> candidates = new ArrayList<>(vocabulary.subList(0, 5).stream()
                .map(v -> new Candidate(v, 0.2, LearningStatus.LEARNING)).toList());
        vocabulary.subList(5, 8).forEach(v -> candidates.add(new Candidate(v, 0.9, LearningStatus.REVIEWING)));

        List<Planned> plan = planner.plan(candidates);

        assertThat(plan.get(0).draft().type()).isEqualTo(VocabularyExerciseType.MATCH_PAIRS);
        assertThat(plan.get(0).words()).hasSize(5);
        assertThat(plan).hasSize(1 + 5 * 2 + 3);
        assertThat(plan.stream().filter(p -> p.hint() == HintPolicy.PROVIDED))
                .hasSize(5).allMatch(p -> p.draft().type() == VocabularyExerciseType.TYPE_FROM_MEANING);
        assertSpacedAndEasiestFirst(plan);
    }

    @RepeatedTest(5)
    void theNumberOfExercisesFallsAsRecallRises() {
        List<Candidate> candidates = List.of(
                new Candidate(vocabulary.get(0), 0.3, LearningStatus.LEARNING),
                new Candidate(vocabulary.get(1), 0.6, LearningStatus.REVIEWING),
                new Candidate(vocabulary.get(2), 0.85, LearningStatus.REVIEWING),
                new Candidate(vocabulary.get(3), 0.7, LearningStatus.MASTERED),
                new Candidate(vocabulary.get(4), 0.4, LearningStatus.LEARNING));

        List<Planned> plan = planner.plan(candidates);

        Map<Long, List<Planned>> byWord = byWord(plan);
        assertThat(byWord.get(1L)).hasSize(3);
        assertThat(byWord.get(2L)).hasSize(2).allMatch(p -> p.hint() == HintPolicy.ON_REQUEST);
        assertThat(byWord.get(2L).get(1).draft().type().group()).isEqualTo(VocabularyExerciseGroup.PRODUCTION);
        assertThat(byWord.get(3L)).hasSize(1).allMatch(p -> p.hint() == HintPolicy.NONE
                && p.draft().type().group() == VocabularyExerciseGroup.PRODUCTION);
        assertThat(byWord.get(4L)).hasSize(1).allMatch(p -> p.hint() == HintPolicy.NONE);
        assertSpacedAndEasiestFirst(plan);
        assertThat(plan).extracting(Planned::position)
                .containsExactlyElementsOf(IntStream.rangeClosed(1, plan.size()).boxed().toList());
    }

    @Test
    void choiceExercisesHideTheWordAmongFourOptions() {
        VocabularyExercises.Material material = exercises.material(vocabulary.get(0));

        var draft = exercises.build(VocabularyExerciseType.CLOZE_PICK, material).orElseThrow();

        assertThat(draft.question().get("options")).hasSize(4);
        assertThat(draft.question().get("sentence").asText()).contains("____").doesNotContain("decision");
        assertThat(draft.expectedByWord().get(1L)).isIn("A", "B", "C", "D");
        assertThat(draft.hint().get("removedKeys")).hasSize(2);
        assertThat(exercises.build(VocabularyExerciseType.COLLOCATION_PICK, material)).isPresent();
        assertThat(exercises.build(VocabularyExerciseType.PICK_CORRECT_USAGE, material)).isPresent();
        assertThat(exercises.build(VocabularyExerciseType.IMAGE_PICK_WORD, material)).isEmpty();
        assertThat(exercises.build(VocabularyExerciseType.DIALOGUE_FILL, material)).isEmpty();
    }

    @Test
    void typedExercisesExpectTheWordAndHintItsShape() {
        VocabularyExercises.Material material = exercises.material(vocabulary.get(1));

        var draft = exercises.build(VocabularyExerciseType.TYPE_FROM_MEANING, material).orElseThrow();

        assertThat(draft.expectedByWord()).containsEntry(2L, "journey");
        assertThat(draft.question().toString()).doesNotContain("journey");
        assertThat(draft.hint().get("firstLetter").asText()).isEqualTo("j");
        assertThat(draft.hint().get("wordLengths").get(0).asInt()).isEqualTo(7);
    }

    /** Exercises of a word are never closer than the gap while other words remain, and go easiest first. */
    private static void assertSpacedAndEasiestFirst(List<Planned> plan) {
        Map<Long, Integer> last = new HashMap<>();
        Map<Long, Integer> lastGroup = new HashMap<>();
        for (Planned planned : plan) {
            for (Vocabulary word : planned.words()) {
                Integer previous = last.put(word.getId(), planned.position());
                if (previous != null && planned.position() <= plan.size() - VocabularyReviewPlanner.GAP) {
                    assertThat(planned.position() - previous).isGreaterThan(VocabularyReviewPlanner.GAP);
                }
                Integer group = lastGroup.put(word.getId(), planned.draft().type().group().ordinal());
                if (group != null) {
                    assertThat(planned.draft().type().group().ordinal()).isGreaterThanOrEqualTo(group);
                }
            }
        }
    }

    private static Map<Long, List<Planned>> byWord(List<Planned> plan) {
        Map<Long, List<Planned>> map = new HashMap<>();
        plan.forEach(p -> p.words().forEach(w -> map.computeIfAbsent(w.getId(), k -> new ArrayList<>()).add(p)));
        return map;
    }

    private static Vocabulary word(long id, String text) {
        return Vocabulary.builder()
                .id(id)
                .topic(TOPIC)
                .word(text)
                .ipaTranscription("/" + text + "/")
                .cefrLevel(CefrLevel.A2)
                .definitionVi("nghia so " + id)
                .audioUsUrl("https://audio/" + text + ".mp3")
                .exampleSentencesJson("[{\"sentence\":\"This " + text + " is good.\",\"translationVi\":\"Cau.\"}]")
                .collocationJson("[{\"phrase\":\"a big " + text + "\",\"meaningVi\":\"cum\"}]")
                .status(VocabularyStatus.PUBLISHED)
                .build();
    }
}
