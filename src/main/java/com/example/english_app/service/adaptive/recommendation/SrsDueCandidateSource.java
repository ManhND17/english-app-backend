package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.RecommendationReasonCode;
import com.example.english_app.entity.enums.TodayPlanItemType;
import com.example.english_app.entity.vocabulary.StudentVocabularyProgress;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import com.example.english_app.service.adaptive.model.WordMemory;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class SrsDueCandidateSource implements TodayPlanCandidateSource {

    private static final int MAX_WORDS = 20;

    private final StudentVocabularyProgressRepository progressRepository;
    private final ObjectMapper objectMapper;
    private final WordMemory wordMemory;

    @Override
    public List<TodayPlanCandidate> collect(TodayPlanContext context) {
        long dueCount = progressRepository.countDueReviews(context.studentId(), context.now());
        if (dueCount == 0) return List.of();
        List<StudentVocabularyProgress> due = progressRepository.findDueReviews(
                context.studentId(), context.now(), null, null, PageRequest.of(0, MAX_WORDS)).getContent();
        if (due.isEmpty()) return List.of();

        ArrayNode ids = objectMapper.createArrayNode();
        due.forEach(progress -> ids.add(progress.getVocabulary().getId()));
        ObjectNode snapshot = objectMapper.createObjectNode();
        snapshot.set("vocabularyIds", ids);

        int estimatedMinutes = Math.max(1, (int) Math.ceil(Math.min(dueCount, MAX_WORDS) / 6.0));
        // FSRS gives each word its own recall, so the gap needs no pulling towards the population.
        double recall = due.stream().mapToDouble(progress -> wordMemory.recall(progress, context.now()))
                .average().orElse(0);
        RecommendationFeatures features = new RecommendationFeatures(1 - recall, 1, recall, null,
                CandidateSupport.goalFocus(context, LearnerSkill.VOCABULARY), false, null);
        return List.of(new TodayPlanCandidate(
                TodayPlanItemType.VOCABULARY_REVIEW,
                "Ôn " + due.size() + " từ đến hạn",
                TodayPlanWording.wordList(due.stream().map(progress -> progress.getVocabulary().getWord()).toList()),
                LearnerSkill.VOCABULARY,
                objectMapper.createObjectNode().put("mode", "DUE"),
                objectMapper.createObjectNode().put("route", "VOCABULARY_REVIEW").put("mode", "DUE"),
                RecommendationReasonCode.SRS_DUE,
                objectMapper.createObjectNode().put("dueCount", dueCount)
                        .put("recallPct", CandidateSupport.percent(recall))
                        .put("need", CandidateSupport.percent(features.need())),
                null,
                estimatedMinutes,
                0,
                due.size(),
                snapshot,
                features,
                null));
    }
}
