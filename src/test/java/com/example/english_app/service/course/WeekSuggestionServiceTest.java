package com.example.english_app.service.course;

import com.example.english_app.entity.course.Course;
import com.example.english_app.entity.course.CourseWeek;
import com.example.english_app.entity.course.CourseWeekActivity;
import com.example.english_app.entity.course.TeachingMaterial;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseActivityType;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.ipa.IpaExampleWord;
import com.example.english_app.entity.practice.GrammarPoint;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.entity.speaking.SpeakingScenario;
import com.example.english_app.entity.user.User;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.course.TeachingMaterialRepository;
import com.example.english_app.repository.ipa.IpaExampleWordRepository;
import com.example.english_app.repository.practice.GrammarPointRepository;
import com.example.english_app.repository.practice.SkillExerciseRepository;
import com.example.english_app.repository.speaking.SpeakingScenarioRepository;
import com.example.english_app.repository.vocabulary.TopicRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyShort;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WeekSuggestionServiceTest {

    @Mock private TopicRepository topicRepository;
    @Mock private GrammarPointRepository grammarPointRepository;
    @Mock private SkillExerciseRepository exerciseRepository;
    @Mock private IpaExampleWordRepository wordRepository;
    @Mock private SpeakingScenarioRepository scenarioRepository;
    @Mock private TeachingMaterialRepository teachingMaterialRepository;
    @Mock private VocabularyAssignmentService vocabularyAssignmentService;
    @InjectMocks private WeekSuggestionService service;

    private final Course course = Course.builder().id(10L).cefrTarget(CefrLevel.A2).build();
    private final CourseWeek week = CourseWeek.builder().id(50L).build();
    private final User actor = User.builder().id(1L).build();

    @BeforeEach
    void content() {
        when(topicRepository.findById((short) 5)).thenReturn(Optional.of(topic(5, CefrLevel.A2)));
        when(vocabularyAssignmentService.isPlayable(anyShort())).thenReturn(true);
        when(grammarPointRepository.findAllByIsActiveTrueAndCefrLevelOrderBySortOrderAscIdAsc(CefrLevel.A2))
                .thenReturn(List.of(point(1), point(2)));
        when(exerciseRepository.findGrammarCandidateIdsForRoadmap(eq(CefrLevel.A2), eq((short) 1), any(), any()))
                .thenReturn(List.of(301L));
        when(exerciseRepository.findGrammarCandidateIdsForRoadmap(eq(CefrLevel.A2), eq((short) 2), any(), any()))
                .thenReturn(List.of(302L));
        when(exerciseRepository.findCandidateIdsForRoadmap(
                eq(PracticeSkill.READING), eq(CefrLevel.A2), eq((short) 5), eq(false), any(), any()))
                .thenReturn(List.of(401L));
        when(exerciseRepository.findById(any())).thenAnswer(call -> Optional.of(
                SkillExercise.builder().id(call.getArgument(0)).title("A trip").build()));
        when(wordRepository.findUnusedSystemWords(any(), any())).thenReturn(List.of(
                IpaExampleWord.builder().id(201L).word("bed").ipaTranscription("/bed/").build()));
        when(scenarioRepository.findUnusedSystemScenarios(eq(CefrLevel.A2), any(), any(), any())).thenReturn(List.of(
                SpeakingScenario.builder().id(501).titleVi("Gọi món").build()));
        when(teachingMaterialRepository.findAllByCourseId(10L)).thenReturn(List.of(
                TeachingMaterial.builder().id(601L).title("Slide").build()));
    }

    @Test
    void everyActivityPointsAtRealContent() {
        List<CourseWeekActivity> suggested = service.suggest(course, week, 5L, List.of(), actor);

        assertThat(suggested)
                .extracting(CourseWeekActivity::getActivityType, CourseWeekActivity::getRefId,
                        CourseWeekActivity::getDayOfWeek)
                .containsExactly(
                        tuple(CourseActivityType.VOCABULARY, 5L, (short) 1),
                        tuple(CourseActivityType.GRAMMAR, 301L, (short) 2),
                        tuple(CourseActivityType.PRONUNCIATION, 201L, (short) 3),
                        tuple(CourseActivityType.READING, 401L, (short) 4),
                        tuple(CourseActivityType.SPEAKING, 501L, (short) 5),
                        tuple(CourseActivityType.MATERIAL, 601L, (short) 6));
        assertThat(suggested.get(1).getGrammarPointId()).isEqualTo(1L);
        assertThat(suggested).allSatisfy(activity -> {
            assertThat(activity.getWeek()).isSameAs(week);
            assertThat(activity.getCreatedBy()).isSameAs(actor);
        });
    }

    @Test
    void skillWithoutContentIsLeftOut() {
        when(exerciseRepository.findGrammarCandidateIdsForRoadmap(any(), any(), any(), any())).thenReturn(List.of());
        when(exerciseRepository.findCandidateIdsForRoadmap(any(), any(), any(), eq(false), any(), any()))
                .thenReturn(List.of());
        when(wordRepository.findUnusedSystemWords(any(), any())).thenReturn(List.of());
        when(scenarioRepository.findUnusedSystemScenarios(any(), any(), any(), any())).thenReturn(List.of());
        when(teachingMaterialRepository.findAllByCourseId(10L)).thenReturn(List.of());

        assertThat(service.suggest(course, week, 5L, List.of(), actor))
                .extracting(CourseWeekActivity::getActivityType).containsExactly(CourseActivityType.VOCABULARY);
    }

    @Test
    void contentAlreadyInTheCourseIsNotRepeated() {
        CourseWeekActivity grammar = CourseWeekActivity.builder()
                .activityType(CourseActivityType.GRAMMAR).refId(300L).grammarPointId(1L).build();
        CourseWeekActivity reading = CourseWeekActivity.builder()
                .activityType(CourseActivityType.READING).refId(401L).build();
        when(exerciseRepository.findCandidateIdsForRoadmap(any(), any(), any(), eq(false),
                argThat(excluded -> excluded != null && excluded.contains(401L)), any())).thenReturn(List.of(402L));

        assertThat(service.suggest(course, week, 5L, List.of(grammar, reading), actor))
                .extracting(CourseWeekActivity::getRefId).contains(302L, 402L).doesNotContain(301L, 401L);
    }

    @Test
    void readingFallsBackToAnotherTopic() {
        when(exerciseRepository.findCandidateIdsForRoadmap(any(), any(), eq((short) 5), eq(false), any(), any()))
                .thenReturn(List.of());
        when(exerciseRepository.findCandidateIdsForRoadmap(any(), any(), eq(null), eq(false), any(), any()))
                .thenReturn(List.of(409L));

        assertThat(service.suggest(course, week, 5L, List.of(), actor))
                .extracting(CourseWeekActivity::getRefId).contains(409L);
    }

    @Test
    void requestedTopicWithTooFewWordsIsRejected() {
        when(vocabularyAssignmentService.isPlayable((short) 5)).thenReturn(false);

        assertThatThrownBy(() -> service.suggest(course, week, 5L, List.of(), actor))
                .isInstanceOfSatisfying(AppException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.TOPIC_NOT_PLAYABLE));
    }

    @Test
    void automaticTopicIsPlayableAndAtTheCourseLevelFirst() {
        when(topicRepository.findAll()).thenReturn(List.of(
                topic(7, CefrLevel.B2), topic(8, CefrLevel.A2), topic(9, CefrLevel.A2)));
        when(vocabularyAssignmentService.isPlayable((short) 8)).thenReturn(false);

        assertThat(service.suggest(course, week, null, List.of(), actor).getFirst().getRefId()).isEqualTo(9L);
    }

    private Topic topic(int id, CefrLevel level) {
        return Topic.builder().id((short) id).nameVi("Chủ đề " + id).nameEn("Topic " + id).cefrLevel(level).build();
    }

    private GrammarPoint point(int id) {
        return GrammarPoint.builder().id((short) id).nameVi("Điểm " + id).nameEn("Point " + id).build();
    }
}
