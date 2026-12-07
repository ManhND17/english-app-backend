package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.config.AdaptiveRecommendationProperties;
import com.example.english_app.entity.course.Assignment;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.enums.RecommendationPriority;
import com.example.english_app.entity.enums.RecommendationReasonCode;
import com.example.english_app.entity.enums.TodayPlanItemType;
import com.example.english_app.repository.course.AssignmentRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.service.subscription.PlanAccessService;

@Component
@RequiredArgsConstructor
public class AssignmentCandidateSource implements TodayPlanCandidateSource {

    private final AssignmentRepository assignmentRepository;
    private final AdaptiveRecommendationProperties properties;
    private final ObjectMapper objectMapper;
    private final PlanAccessService planAccessService;

    /** Upcoming assignments considered per day; nearest deadline first, so the ones due within 24 h come first. */
    private static final int UPCOMING_LIMIT = 10;

    /**
     * Overdue (P0) and upcoming assignments are fetched separately: overdue ones are capped so a backlog of old
     * assignments cannot fill the plan, and they can never push an assignment due within 24 h (P1) out of the list.
     */
    @Override
    public List<TodayPlanCandidate> collect(TodayPlanContext context) {
        List<Assignment> assignments = new ArrayList<>();
        List<PlanName> plans = planAccessService.attendablePlans(context.studentId());
        if (properties.getMaxOverdueAssignments() > 0) {
            assignments.addAll(assignmentRepository.findNotSubmittedOverdue(context.studentId(), plans, context.now(),
                    PageRequest.of(0, properties.getMaxOverdueAssignments())));
        }
        assignments.addAll(assignmentRepository.findNotSubmittedDueBetween(context.studentId(), plans, context.now(),
                context.now().plusDays(properties.getAssignmentHorizonDays()), PageRequest.of(0, UPCOMING_LIMIT)));
        List<TodayPlanCandidate> candidates = new ArrayList<>();
        for (Assignment assignment : assignments) {
            candidates.add(candidate(context, assignment));
        }
        return candidates;
    }

    private TodayPlanCandidate candidate(TodayPlanContext context, Assignment assignment) {
        long hours = Duration.between(context.now(), assignment.getDeadlineAt()).toHours();
        RecommendationPriority priority = hours < 0
                ? RecommendationPriority.P0
                : hours < 24 ? RecommendationPriority.P1 : null;
        RecommendationReasonCode reason = priority == RecommendationPriority.P0
                ? RecommendationReasonCode.ASSIGNMENT_OVERDUE
                : RecommendationReasonCode.ASSIGNMENT_DUE;
        LearnerSkill skill = skill(assignment.getModuleType());
        int estimate = switch (assignment.getModuleType()) {
            case SPEAKING -> 8;
            case PRONUNCIATION -> 3;
            case VOCABULARY -> 5;
            case READING, LISTENING, GRAMMAR -> 6;
        };
        var reasonParams = objectMapper.createObjectNode();
        if (priority == RecommendationPriority.P0) {
            reasonParams.put("daysOverdue", Math.max(1,
                    Duration.between(assignment.getDeadlineAt(), context.now()).toDays()));
        } else {
            reasonParams.put("hoursRemaining", Math.max(0, hours));
        }
        return new TodayPlanCandidate(
                TodayPlanItemType.ASSIGNMENT,
                assignment.getTitle(),
                TodayPlanWording.assignment(assignment),
                skill,
                objectMapper.createObjectNode()
                        .put("courseId", assignment.getCourse().getId())
                        .put("assignmentId", assignment.getId()),
                objectMapper.createObjectNode()
                        .put("route", "ASSIGNMENT")
                        .put("courseId", assignment.getCourse().getId())
                        .put("assignmentId", assignment.getId()),
                reason,
                reasonParams,
                priority,
                estimate,
                0,
                1,
                objectMapper.createObjectNode().put("assignmentId", assignment.getId()),
                // Assigned work has to be done whatever the learner's mastery: the whole gap counts.
                new RecommendationFeatures(1, 1, null, null, CandidateSupport.goalFocus(context, skill), false,
                        (double) Math.max(0, hours)),
                assignment.getDeadlineAt());
    }

    private LearnerSkill skill(ModuleType type) {
        return switch (type) {
            case PRONUNCIATION -> LearnerSkill.PRONUNCIATION;
            case SPEAKING -> LearnerSkill.SPEAKING;
            case VOCABULARY -> LearnerSkill.VOCABULARY;
            case READING -> LearnerSkill.READING;
            case LISTENING -> LearnerSkill.LISTENING;
            case GRAMMAR -> LearnerSkill.GRAMMAR;
        };
    }
}
