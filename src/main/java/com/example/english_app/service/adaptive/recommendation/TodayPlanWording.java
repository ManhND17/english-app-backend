package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.entity.course.Assignment;
import com.example.english_app.entity.enums.ContentScope;
import com.example.english_app.entity.ipa.IpaExampleWord;
import com.example.english_app.entity.ipa.IpaPhoneme;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.entity.speaking.SpeakingScenario;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.repository.ipa.IpaPhonemeRepository;
import com.example.english_app.repository.practice.SkillExerciseRepository;
import com.example.english_app.repository.speaking.SpeakingScenarioRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Titles and descriptions naming what an item of the plan teaches (which phoneme, which words, which lesson), so the
 * learner knows it before opening the item.
 */
@Component
@RequiredArgsConstructor
public class TodayPlanWording {

    static final int TITLE_LENGTH = 250;
    static final int DESCRIPTION_LENGTH = 500;
    static final int LISTED = 5;
    static final int EXAMPLE_WORDS = 3;
    private static final int SCENARIO_CONTEXT_LENGTH = 160;
    private static final DateTimeFormatter DEADLINE = DateTimeFormatter.ofPattern("HH:mm dd/MM");

    private final IpaPhonemeRepository phonemeRepository;
    private final VocabularyRepository vocabularyRepository;
    private final SpeakingScenarioRepository scenarioRepository;
    private final SkillExerciseRepository exerciseRepository;

    public record Wording(String title, String description) {
    }

    Map<Short, Wording> weakPhonemes(Collection<Short> phonemeIds) {
        Map<Short, Wording> wordings = new HashMap<>();
        if (phonemeIds.isEmpty()) return wordings;
        for (IpaPhoneme phoneme : phonemeRepository.findAllWithWordsByIdIn(phonemeIds)) {
            wordings.put(phoneme.getId(), new Wording("Luyện phát âm " + symbol(phoneme),
                    practiseWith(exampleWords(phoneme).limit(EXAMPLE_WORDS).toList())));
        }
        return wordings;
    }

    /** The lessons of one roadmap day still to do, named under the module's title. */
    Wording roadmapDay(RoadmapModule module, List<Long> lessonIds) {
        String title = module.getTitle();
        return switch (module.getType()) {
            case "IPA_PRONUNCIATION" -> {
                List<IpaPhoneme> phonemes = inOrder(phonemeRepository.findAllWithWordsByIdIn(
                        lessonIds.stream().map(Long::shortValue).toList()), phoneme -> (long) phoneme.getId(), lessonIds);
                yield new Wording(
                        phonemes.isEmpty() ? title : title + ": " + list(phonemes.stream().map(this::symbol).toList()),
                        practiseWith(phonemes.stream()
                                .flatMap(phoneme -> exampleWords(phoneme).limit(1))
                                .limit(LISTED)
                                .toList()));
            }
            case "VOCABULARY" -> {
                List<Vocabulary> words = inOrder(vocabularyRepository.findAllById(lessonIds), Vocabulary::getId,
                        lessonIds);
                yield new Wording(title + " (" + lessonIds.size() + " từ)",
                        wordList(words.stream().map(Vocabulary::getWord).toList()));
            }
            case "SPEAKING" -> new Wording(title, labelled("Kịch bản: ", inOrder(
                    scenarioRepository.findAllById(lessonIds.stream().map(Long::intValue).toList()),
                    scenario -> (long) scenario.getId(), lessonIds).stream().map(SpeakingScenario::getTitleVi).toList()));
            case "READING", "LISTENING", "GRAMMAR" -> new Wording(title, labelled("Bài: ", inOrder(
                    exerciseRepository.findAllById(lessonIds), SkillExercise::getId, lessonIds).stream()
                    .map(SkillExercise::getTitle).toList()));
            default -> new Wording(title, null);
        };
    }

    static String wordList(List<String> words) {
        return labelled("Gồm các từ: ", words);
    }

    static String exercise(SkillExercise exercise) {
        String subject = exercise.getGrammarPoint() != null ? exercise.getGrammarPoint().getNameVi()
                : exercise.getTopic() != null ? exercise.getTopic().getNameVi() : null;
        return String.join(" · ", Stream.of(skillLabel(exercise), subject, exercise.getCefrLevel().name())
                .filter(Objects::nonNull)
                .toList());
    }

    static String scenario(SpeakingScenario scenario) {
        String context = scenario.getContextDescription();
        if (context == null || context.isBlank()) return null;
        return clip(context.strip(), SCENARIO_CONTEXT_LENGTH);
    }

    static String assignment(Assignment assignment) {
        return "Khóa " + assignment.getCourse().getName() + " · hạn " + DEADLINE.format(assignment.getDeadlineAt());
    }

    static String clip(String text, int length) {
        if (text == null || text.length() <= length) return text;
        return text.substring(0, length - 1).stripTrailing() + "…";
    }

    private static String skillLabel(SkillExercise exercise) {
        return switch (exercise.getSkill()) {
            case READING -> "Đọc hiểu";
            case LISTENING -> "Luyện nghe";
            case GRAMMAR -> "Ngữ pháp";
        };
    }

    private String symbol(IpaPhoneme phoneme) {
        return "/" + phoneme.getSymbol() + "/";
    }

    /** The phoneme's example words of the system library: a teacher's course words are not shown to every learner. */
    private Stream<String> exampleWords(IpaPhoneme phoneme) {
        return phoneme.getExampleWords().stream()
                .filter(word -> word.getContentScope() == ContentScope.SYSTEM)
                .sorted(Comparator.comparing(IpaExampleWord::getId))
                .map(IpaExampleWord::getWord);
    }

    private static String practiseWith(List<String> words) {
        return words.isEmpty() ? null : "Nghe mẫu và luyện phát âm qua các từ " + String.join(", ", words) + ".";
    }

    private static String labelled(String label, List<String> names) {
        String listed = list(names);
        return listed.isEmpty() ? null : label + listed;
    }

    private static String list(List<String> names) {
        List<String> present = names.stream().filter(name -> name != null && !name.isBlank()).toList();
        String listed = String.join(", ", present.subList(0, Math.min(LISTED, present.size())));
        return present.size() > LISTED ? listed + "…" : listed;
    }

    private static <T> List<T> inOrder(List<T> items, Function<T, Long> id, List<Long> ids) {
        return items.stream().sorted(Comparator.comparingInt(item -> ids.indexOf(id.apply(item)))).toList();
    }
}
