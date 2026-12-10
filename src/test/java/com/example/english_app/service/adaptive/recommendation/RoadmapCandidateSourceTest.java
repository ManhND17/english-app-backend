package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.config.AdaptiveRoadmapProperties;
import com.example.english_app.dto.response.roadmap.RoadmapDayStatus;
import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapModuleDay;
import com.example.english_app.dto.response.roadmap.RoadmapProgressResponse;
import com.example.english_app.dto.response.roadmap.RoadmapStageDay;
import com.example.english_app.entity.enums.ContentScope;
import com.example.english_app.entity.enums.LearningGoal;
import com.example.english_app.entity.enums.TodayPlanItemType;
import com.example.english_app.entity.ipa.IpaExampleWord;
import com.example.english_app.entity.ipa.IpaPhoneme;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.entity.speaking.SpeakingScenario;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.repository.ipa.IpaPhonemeRepository;
import com.example.english_app.repository.practice.SkillExerciseRepository;
import com.example.english_app.repository.speaking.SpeakingScenarioRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.service.adaptive.roadmap.RoadmapDayStatusService;
import com.example.english_app.service.onboarding.GoalSurveyParser;
import com.example.english_app.service.practice.SkillExerciseService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RoadmapCandidateSourceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 5, 9, 0);

    private final RoadmapDayStatusService dayStatusService = mock(RoadmapDayStatusService.class);
    private final SkillExerciseService skillExerciseService = mock(SkillExerciseService.class);
    private final IpaPhonemeRepository phonemeRepository = mock(IpaPhonemeRepository.class);
    private final VocabularyRepository vocabularyRepository = mock(VocabularyRepository.class);
    private final SpeakingScenarioRepository scenarioRepository = mock(SpeakingScenarioRepository.class);
    private final SkillExerciseRepository exerciseRepository = mock(SkillExerciseRepository.class);
    private final RoadmapCandidateSource source = new RoadmapCandidateSource(new ObjectMapper(),
            new AdaptiveRoadmapProperties(), dayStatusService, skillExerciseService,
            new TodayPlanWording(phonemeRepository, vocabularyRepository, scenarioRepository, exerciseRepository));

    @Test
    void givesOneItemPerModuleWithExactlyTheContentOfTheCurrentDay() {
        RoadmapModule vocabulary = module("VOCABULARY", false,
                day(2, List.of(1L, 2L), 0), day(3, List.of(3L, 4L, 5L, 6L), 1));
        RoadmapModule phonemes = module("IPA_PRONUNCIATION", false,
                day(3, List.of(20L, 21L), 0), day(4, List.of(22L), 0));
        RoadmapModule reading = module("READING", false, day(6, List.of(40L), 0));

        List<TodayPlanCandidate> candidates = source.collect(context(3, vocabulary, phonemes, reading));

        assertThat(candidates).extracting(TodayPlanCandidate::type)
                .containsOnly(TodayPlanItemType.ROADMAP_MODULE);
        assertThat(candidates).extracting(candidate -> candidate.target().get("moduleKey").asText())
                .containsExactly("VOCABULARY:5", "IPA_PRONUNCIATION:5");
        TodayPlanCandidate words = candidates.getFirst();
        assertThat(words.totalUnits()).isEqualTo(4);
        assertThat(words.completedUnits()).isEqualTo(1);
        assertThat(words.estimatedMinutes()).isEqualTo(2);
        assertThat(words.target().get("day").asInt()).isEqualTo(3);
        assertThat(words.reasonParams().get("day").asInt()).isEqualTo(3);
        assertThat(words.sourceSnapshot().get("moduleType").asText()).isEqualTo("VOCABULARY");
        assertThat(words.sourceSnapshot().get("contentItemIds")).hasSize(4);
        assertThat(words.sourceSnapshot().get("dayLessonsLeft").asInt()).isEqualTo(2);
        assertThat(words.navigation().get("dayNumber").asInt()).isEqualTo(3);
        assertThat(candidates.get(1).navigation().get("contentItemIds")).extracting(node -> node.asLong())
                .containsExactly(20L, 21L);
        assertThat(candidates.get(1).estimatedMinutes()).isEqualTo(3);
    }

    @Test
    void skipsADayAlreadyDoneAndACompletedModule() {
        RoadmapModule doneToday = module("VOCABULARY", false, day(3, List.of(1L, 2L), 2));
        RoadmapModule finished = module("SPEAKING", true, day(3, List.of(30L), 1));
        RoadmapModule grammar = module("GRAMMAR", false, day(3, List.of(50L), 0));

        List<TodayPlanCandidate> candidates = source.collect(context(3, doneToday, finished, grammar));

        assertThat(candidates).singleElement().satisfies(candidate -> {
            assertThat(candidate.target().get("moduleKey").asText()).isEqualTo("GRAMMAR:5");
            assertThat(candidate.navigation().get("exerciseId").asLong()).isEqualTo(50L);
            assertThat(candidate.estimatedMinutes()).isEqualTo(7);
        });
    }

    @Test
    void aCarriedOverDayListsAndTimesOnlyTheLessonsStillToDo() {
        RoadmapModuleDay today = day(3, List.of(3L, 4L, 5L), 1);
        today.setRemainingContentItemIds(List.of(4L, 5L));
        RoadmapModule phonemes = module("IPA_PRONUNCIATION", false, today);

        TodayPlanCandidate item = source.collect(context(3, phonemes)).getFirst();

        assertThat(item.navigation().get("contentItemIds")).hasSize(3);
        assertThat(item.navigation().get("remainingContentItemIds")).extracting(node -> node.asLong())
                .containsExactly(4L, 5L);
        assertThat(item.estimatedMinutes()).isEqualTo(3);
        assertThat(item.totalUnits()).isEqualTo(3);
        assertThat(item.sourceSnapshot().get("unitsDoneBefore").asInt()).isEqualTo(1);
        assertThat(item.navigation().get("destination").get("route").asText()).isEqualTo("IPA_PHONEME");
        assertThat(item.navigation().get("destination").get("phonemeId").asLong()).isEqualTo(4L);
        assertThat(item.navigation().get("destination").get("phonemeIds")).extracting(node -> node.asLong())
                .containsExactly(4L, 5L);
    }

    @Test
    void wordsAndScenariosOpenTheirOwnScreens() {
        RoadmapModuleDay words = day(3, List.of(3L, 4L, 5L), 1);
        words.setRemainingContentItemIds(List.of(4L, 5L));
        RoadmapModule vocabulary = module("VOCABULARY", false, words);
        RoadmapModule speaking = module("SPEAKING", false, day(3, List.of(30L, 31L), 0));

        List<TodayPlanCandidate> candidates = source.collect(context(3, vocabulary, speaking));

        JsonNode wordsScreen = candidates.getFirst().navigation().get("destination");
        assertThat(wordsScreen.get("route").asText()).isEqualTo("VOCABULARY_TOPIC");
        assertThat(wordsScreen.get("topicId").asInt()).isEqualTo(5);
        assertThat(wordsScreen.get("vocabularyIds")).extracting(JsonNode::asLong).containsExactly(4L, 5L);
        JsonNode scenarioScreen = candidates.get(1).navigation().get("destination");
        assertThat(scenarioScreen.get("route").asText()).isEqualTo("SPEAKING_SESSION");
        assertThat(scenarioScreen.get("scenarioId").asLong()).isEqualTo(30L);
    }

    @Test
    void titlesNameThePhonemesWordsAndLessonsStillToDoThatDay() {
        RoadmapModuleDay sounds = day(3, List.of(20L, 21L, 22L), 1);
        sounds.setRemainingContentItemIds(List.of(21L, 22L));
        when(phonemeRepository.findAllWithWordsByIdIn(List.of((short) 21, (short) 22)))
                .thenReturn(List.of(phoneme(22, "e", "bed"), phoneme(21, "æ", "cat")));
        when(vocabularyRepository.findAllById(List.of(1L, 2L)))
                .thenReturn(List.of(vocabulary(2L, "father"), vocabulary(1L, "mother")));
        SpeakingScenario scenario = new SpeakingScenario();
        scenario.setId(30);
        scenario.setTitleVi("Gọi món ở nhà hàng");
        when(scenarioRepository.findAllById(List.of(30))).thenReturn(List.of(scenario));
        SkillExercise exercise = new SkillExercise();
        exercise.setId(40L);
        exercise.setTitle("Thì hiện tại đơn");
        when(exerciseRepository.findAllById(List.of(40L))).thenReturn(List.of(exercise));

        List<TodayPlanCandidate> candidates = source.collect(context(3,
                module("IPA_PRONUNCIATION", false, sounds),
                module("VOCABULARY", false, day(3, List.of(1L, 2L), 0)),
                module("SPEAKING", false, day(3, List.of(30L), 0)),
                module("GRAMMAR", false, day(3, List.of(40L), 0))));

        assertThat(candidates).extracting(TodayPlanCandidate::title).containsExactly(
                "IPA_PRONUNCIATION module: /æ/, /e/",
                "VOCABULARY module (2 từ)",
                "SPEAKING module",
                "GRAMMAR module");
        assertThat(candidates).extracting(TodayPlanCandidate::description).containsExactly(
                "Nghe mẫu và luyện phát âm qua các từ cat, bed.",
                "Gồm các từ: mother, father",
                "Kịch bản: Gọi món ở nhà hàng",
                "Bài: Thì hiện tại đơn");
    }

    @Test
    void aRevisedExerciseOpensItsPublishedVersion() {
        when(skillExerciseService.currentPublishedId(50L)).thenReturn(Optional.of(77L));
        RoadmapModule grammar = module("GRAMMAR", false, day(3, List.of(50L), 0));

        TodayPlanCandidate item = source.collect(context(3, grammar)).getFirst();

        assertThat(item.navigation().get("exerciseId").asLong()).isEqualTo(77L);
        JsonNode exerciseScreen = item.navigation().get("destination");
        assertThat(exerciseScreen.get("route").asText()).isEqualTo("SKILL_EXERCISE");
        assertThat(exerciseScreen.get("exerciseId").asLong()).isEqualTo(77L);
        assertThat(exerciseScreen.get("skill").asText()).isEqualTo("GRAMMAR");
        assertThat(item.sourceSnapshot().get("contentItemIds")).extracting(node -> node.asLong())
                .containsExactly(50L);
    }

    @Test
    void reasonOfARoadmapItemKeepsWeekAndDay() {
        RoadmapModule vocabulary = module("VOCABULARY", false, day(2, List.of(1L), 0));

        TodayPlanCandidate words = source.collect(context(2, vocabulary)).getFirst();

        assertThat(words.reasonParams().get("week").asInt()).isEqualTo(1);
        assertThat(words.reasonParams().has("stalledDay")).isFalse();
    }

    @Test
    void aStalledDayAlsoBringsTheNextOpenDayIn() {
        when(dayStatusService.current(any(), any(), any()))
                .thenReturn(Optional.of(new RoadmapDayStatus(1, 3, NOW.toLocalDate().minusDays(3), 4, 2, true)));
        RoadmapModule speaking = module("SPEAKING", false, day(3, List.of(30L), 0));
        RoadmapModule vocabulary = module("VOCABULARY", false,
                day(3, List.of(1L), 1), day(4, List.of(2L), 1), day(5, List.of(3L, 4L), 0));

        List<TodayPlanCandidate> candidates = source.collect(context(3, List.of(
                stageDay(3, false), stageDay(4, true), stageDay(5, false)), speaking, vocabulary));

        assertThat(candidates).extracting(candidate -> candidate.target().get("day").asInt())
                .containsExactly(3, 5);
        assertThat(candidates.get(1).reasonParams().get("stalledDay").asInt()).isEqualTo(3);
        assertThat(candidates).extracting(candidate -> candidate.sourceSnapshot().get("dayLessonsLeft").asInt())
                .containsExactly(1, 1);
    }

    @Test
    void noCurrentDayGivesNoCandidate() {
        RoadmapModule vocabulary = module("VOCABULARY", false, day(1, List.of(1L), 0));

        assertThat(source.collect(context(null, vocabulary))).isEmpty();
    }

    private static IpaPhoneme phoneme(int id, String symbol, String exampleWord) {
        IpaPhoneme phoneme = IpaPhoneme.builder().id((short) id).symbol(symbol).build();
        phoneme.getExampleWords().add(IpaExampleWord.builder().id((long) id).phoneme(phoneme).word(exampleWord)
                .contentScope(ContentScope.SYSTEM).build());
        return phoneme;
    }

    private static Vocabulary vocabulary(long id, String word) {
        Vocabulary vocabulary = new Vocabulary();
        vocabulary.setId(id);
        vocabulary.setWord(word);
        return vocabulary;
    }

    private static RoadmapModuleDay day(int dayNumber, List<Long> ids, int done) {
        return RoadmapModuleDay.builder().dayNumber(dayNumber).contentItemIds(ids)
                .doneCount(done).completed(done >= ids.size()).build();
    }

    private static RoadmapModule module(String type, boolean completed, RoadmapModuleDay... days) {
        List<Long> ids = java.util.Arrays.stream(days).flatMap(day -> day.getContentItemIds().stream()).toList();
        return RoadmapModule.builder()
                .type(type)
                .title(type + " module")
                .topicId((short) 5)
                .moduleKey(type + ":5")
                .contentItemIds(ids)
                .itemCount(ids.size())
                .days(List.of(days))
                .completed(completed)
                .build();
    }

    private static RoadmapStageDay stageDay(int dayNumber, boolean completed) {
        return RoadmapStageDay.builder().dayNumber(dayNumber).totalCount(1).doneCount(completed ? 1 : 0)
                .completed(completed).build();
    }

    private static TodayPlanContext context(Integer currentDay, RoadmapModule... modules) {
        return context(currentDay, null, modules);
    }

    private static TodayPlanContext context(Integer currentDay, List<RoadmapStageDay> stageDays,
                                            RoadmapModule... modules) {
        return context(RoadmapProgressResponse.builder()
                .roadmapVersion(1)
                .currentWeek(1)
                .currentDay(currentDay)
                .milestones(List.of(RoadmapMilestone.builder().weekNumber(1).days(stageDays)
                        .modules(List.of(modules)).build()))
                .build());
    }

    private static TodayPlanContext context(RoadmapProgressResponse progress) {
        return new TodayPlanContext(7L, NOW.toLocalDate(), NOW, null,
                new GoalSurveyParser.ParsedGoalSurvey(LearningGoal.GENERAL, List.of(), List.of(), 15),
                null, List.of(), null, progress);
    }
}
