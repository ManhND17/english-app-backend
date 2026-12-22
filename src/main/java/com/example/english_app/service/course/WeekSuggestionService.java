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
import com.example.english_app.entity.speaking.SpeakingScenario;
import com.example.english_app.entity.user.User;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.course.TeachingMaterialRepository;
import com.example.english_app.repository.ipa.IpaExampleWordRepository;
import com.example.english_app.repository.practice.GrammarPointRepository;
import com.example.english_app.repository.practice.SkillExerciseRepository;
import com.example.english_app.repository.speaking.SpeakingScenarioRepository;
import com.example.english_app.repository.vocabulary.TopicRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Picks the activities of a suggested week. Every one points at published content the course has not used yet, so the
 * week can be published as is; a skill without such content at the course level is left out.
 */
@Service
@RequiredArgsConstructor
public class WeekSuggestionService {

    private static final int MAX_TITLE_LENGTH = 200;
    private static final Pageable FIRST = PageRequest.of(0, 1);
    /** Matches no row: JPQL {@code NOT IN} needs a non-empty list, and an ID comparison needs a value. */
    private static final long NO_ID = -1L;

    private final TopicRepository topicRepository;
    private final GrammarPointRepository grammarPointRepository;
    private final SkillExerciseRepository exerciseRepository;
    private final IpaExampleWordRepository wordRepository;
    private final SpeakingScenarioRepository scenarioRepository;
    private final TeachingMaterialRepository teachingMaterialRepository;
    private final VocabularyAssignmentService vocabularyAssignmentService;

    public List<CourseWeekActivity> suggest(Course course, CourseWeek week, Long requestedTopicId,
            List<CourseWeekActivity> existing, User actor) {
        CefrLevel cefr = course.getCefrTarget() != null ? course.getCefrTarget() : CefrLevel.B1;
        Topic topic = pickTopic(requestedTopicId, cefr, usedRefIds(existing, CourseActivityType.VOCABULARY));

        return Stream.of(
                        Optional.ofNullable(topic).map(this::vocabulary),
                        grammar(cefr, existing),
                        pronunciation(usedRefIds(existing, CourseActivityType.PRONUNCIATION)),
                        reading(cefr, topic, usedRefIds(existing, CourseActivityType.READING)),
                        speaking(cefr, topic, usedRefIds(existing, CourseActivityType.SPEAKING)),
                        material(course.getId()))
                .flatMap(Optional::stream)
                .map(activity -> activity.week(week).createdBy(actor).sortOrder((short) 0).build())
                .toList();
    }

    private Topic pickTopic(Long requestedTopicId, CefrLevel cefr, Set<Long> usedIds) {
        if (requestedTopicId != null) {
            Topic requested = topicRepository.findById(requestedTopicId.shortValue()).orElse(null);
            if (requested != null) {
                if (!vocabularyAssignmentService.isPlayable(requested.getId())) {
                    throw ErrorCode.TOPIC_NOT_PLAYABLE.toException();
                }
                return requested;
            }
        }
        List<Topic> unused = topicRepository.findAll().stream()
                .filter(topic -> Boolean.TRUE.equals(topic.getIsActive()) && !usedIds.contains(topic.getId().longValue()))
                .toList();
        return Stream.concat(
                        unused.stream().filter(topic -> topic.getCefrLevel() == cefr),
                        unused.stream().filter(topic -> topic.getCefrLevel() != cefr))
                .filter(topic -> vocabularyAssignmentService.isPlayable(topic.getId()))
                .findFirst()
                .orElse(null);
    }

    private CourseWeekActivity.CourseWeekActivityBuilder vocabulary(Topic topic) {
        return activity(1, CourseActivityType.VOCABULARY, topic.getId().longValue(),
                "Từ vựng: " + (topic.getNameVi() != null ? topic.getNameVi() : topic.getNameEn()),
                "Học và ghi nhớ toàn bộ từ vựng chủ đề " + topic.getNameEn());
    }

    private Optional<CourseWeekActivity.CourseWeekActivityBuilder> grammar(
            CefrLevel cefr, List<CourseWeekActivity> existing) {
        Set<Long> usedPointIds = existing.stream()
                .filter(activity -> activity.getActivityType() == CourseActivityType.GRAMMAR)
                .map(CourseWeekActivity::getGrammarPointId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Collection<Long> usedExerciseIds = excluding(usedRefIds(existing, CourseActivityType.GRAMMAR));

        for (GrammarPoint point : grammarPointRepository.findAllByIsActiveTrueAndCefrLevelOrderBySortOrderAscIdAsc(cefr)) {
            if (usedPointIds.contains(point.getId().longValue())) {
                continue;
            }
            List<Long> exerciseIds = exerciseRepository.findGrammarCandidateIdsForRoadmap(
                    cefr, point.getId(), usedExerciseIds, FIRST);
            if (!exerciseIds.isEmpty()) {
                String name = point.getNameVi() != null && !point.getNameVi().isBlank()
                        ? point.getNameVi() : point.getNameEn();
                return Optional.of(activity(2, CourseActivityType.GRAMMAR, exerciseIds.getFirst(),
                        "Ngữ pháp: " + name, "Nắm vững cấu trúc và hoàn thành bài tập áp dụng")
                        .grammarPointId(point.getId().longValue()));
            }
        }
        return Optional.empty();
    }

    private Optional<CourseWeekActivity.CourseWeekActivityBuilder> pronunciation(Set<Long> usedIds) {
        return wordRepository.findUnusedSystemWords(excluding(usedIds), FIRST).stream().findFirst()
                .map((IpaExampleWord word) -> activity(3, CourseActivityType.PRONUNCIATION, word.getId(),
                        "Luyện phát âm: " + word.getWord() + " " + word.getIpaTranscription(),
                        "Nghe mẫu, luyện đọc và ghi âm để AI chấm điểm"));
    }

    private Optional<CourseWeekActivity.CourseWeekActivityBuilder> reading(
            CefrLevel cefr, Topic topic, Set<Long> usedIds) {
        Collection<Long> excluded = excluding(usedIds);
        List<Long> ids = topic == null ? List.of() : exerciseRepository.findCandidateIdsForRoadmap(
                PracticeSkill.READING, cefr, topic.getId(), false, excluded, FIRST);
        if (ids.isEmpty()) {
            ids = exerciseRepository.findCandidateIdsForRoadmap(
                    PracticeSkill.READING, cefr, null, false, excluded, FIRST);
        }
        return ids.stream().findFirst()
                .flatMap(exerciseRepository::findById)
                .map(exercise -> activity(4, CourseActivityType.READING, exercise.getId(),
                        "Đọc hiểu: " + exercise.getTitle(),
                        "Đọc kỹ đoạn văn và trả lời các câu hỏi kiểm tra độ hiểu"));
    }

    private Optional<CourseWeekActivity.CourseWeekActivityBuilder> speaking(
            CefrLevel cefr, Topic topic, Set<Long> usedIds) {
        Short preferredTopicId = topic != null ? topic.getId() : (short) NO_ID;
        List<Integer> excluded = excluding(usedIds).stream().map(Long::intValue).toList();
        return scenarioRepository.findUnusedSystemScenarios(cefr, preferredTopicId, excluded, FIRST).stream().findFirst()
                .map((SpeakingScenario scenario) -> activity(5, CourseActivityType.SPEAKING, scenario.getId().longValue(),
                        "Thực hành nói: " + scenario.getTitleVi(),
                        "Hội thoại theo tình huống và hoàn thành các nhiệm vụ giao tiếp"));
    }

    private Optional<CourseWeekActivity.CourseWeekActivityBuilder> material(Long courseId) {
        return teachingMaterialRepository.findAllByCourseId(courseId).stream().findFirst()
                .map((TeachingMaterial material) -> activity(6, CourseActivityType.MATERIAL, material.getId(),
                        "Tài liệu tự học: " + material.getTitle(),
                        "Nghiên cứu tài liệu bổ trợ và tự ôn tập kiến thức trong tuần"));
    }

    private CourseWeekActivity.CourseWeekActivityBuilder activity(
            int dayOfWeek, CourseActivityType type, Long refId, String title, String note) {
        return CourseWeekActivity.builder()
                .dayOfWeek((short) dayOfWeek)
                .activityType(type)
                .refId(refId)
                .title(title.length() > MAX_TITLE_LENGTH ? title.substring(0, MAX_TITLE_LENGTH) : title)
                .note(note);
    }

    private Set<Long> usedRefIds(List<CourseWeekActivity> existing, CourseActivityType type) {
        return existing.stream()
                .filter(activity -> activity.getActivityType() == type)
                .map(CourseWeekActivity::getRefId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    private Collection<Long> excluding(Set<Long> usedIds) {
        Set<Long> excluded = new HashSet<>(usedIds);
        excluded.add(NO_ID);
        return excluded;
    }
}
