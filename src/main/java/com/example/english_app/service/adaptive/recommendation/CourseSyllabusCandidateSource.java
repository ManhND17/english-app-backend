package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.config.AdaptiveRecommendationProperties;
import com.example.english_app.entity.course.Course;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.RecommendationReasonCode;
import com.example.english_app.entity.enums.TodayPlanItemType;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.repository.course.CourseStudentRepository;
import com.example.english_app.repository.course.SyllabusItemRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@RequiredArgsConstructor
public class CourseSyllabusCandidateSource implements TodayPlanCandidateSource {

    private final CourseStudentRepository courseStudentRepository;
    private final SyllabusItemRepository syllabusItemRepository;
    private final VocabularyRepository vocabularyRepository;
    private final ObjectMapper objectMapper;
    private final AdaptiveRecommendationProperties properties;

    @Override
    public List<TodayPlanCandidate> collect(TodayPlanContext context) {
        List<TodayPlanCandidate> candidates = new ArrayList<>();
        for (Course course : courseStudentRepository.findActiveCoursesByStudentId(context.studentId())) {
            if (course.getStatus() == CourseStatus.ENDED
                    || (course.getEndDate() != null && context.planDate().isAfter(course.getEndDate()))) continue;
            Short week = course.weekOn(context.planDate());
            if (week == null) continue;
            List<Long> topicIds = syllabusItemRepository.findTopicIdsByCourseAndWeek(course.getId(), week);
            if (topicIds.isEmpty()) continue;
            List<Vocabulary> words = vocabularyRepository.findDeterministicNewVocabularies(
                    topicIds, context.studentId(), PageRequest.of(0, properties.getCourseSyllabusWords()));
            if (words.isEmpty()) continue;
            Vocabulary first = words.getFirst();
            ArrayNode ids = objectMapper.createArrayNode();
            words.forEach(word -> ids.add(word.getId()));
            var snapshot = objectMapper.createObjectNode();
            snapshot.set("vocabularyIds", ids);
            candidates.add(new TodayPlanCandidate(
                    TodayPlanItemType.VOCABULARY_TOPIC,
                    "Từ mới theo khóa học: " + course.getName(),
                    TodayPlanWording.wordList(words.stream().map(Vocabulary::getWord).toList()),
                    LearnerSkill.VOCABULARY,
                    objectMapper.createObjectNode().put("topicId", first.getTopic().getId()),
                    objectMapper.createObjectNode().put("route", "VOCABULARY_TOPIC")
                            .put("topicId", first.getTopic().getId()),
                    RecommendationReasonCode.COURSE_SYLLABUS,
                    objectMapper.createObjectNode().put("courseId", course.getId()),
                    null,
                    5,
                    0,
                    words.size(),
                    snapshot,
                    // New words are not known yet: the whole gap is left, and recall is not predicted.
                    new RecommendationFeatures(1, 1, null, null,
                            CandidateSupport.goalFocus(context, LearnerSkill.VOCABULARY), false, null),
                    null));
        }
        return candidates;
    }
}
