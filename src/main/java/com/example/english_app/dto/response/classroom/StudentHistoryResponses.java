package com.example.english_app.dto.response.classroom;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.enums.TestPurpose;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** A student's earlier roadmaps and tests, as teachers and admins see them on the student page. */
public final class StudentHistoryResponses {

    private StudentHistoryResponses() {
    }

    /**
     * One generated roadmap, newest first: its levels, when it was used, how far the student got, and the final test
     * that closed it, if any.
     */
    public record RoadmapHistoryItem(
            int version,
            boolean current,
            String cefrLevel,
            String targetCefrLevel,
            int totalWeeks,
            LocalDateTime generatedAt,
            LocalDateTime supersededAt,
            int completedModules,
            int totalModules,
            double percentCompleted,
            CefrLevel finalCefrBefore,
            CefrLevel finalCefrAfter,
            boolean finalSkipped) {
    }

    /** How a test ended: finished, left before the last question, or skipped without a session. */
    public enum TestStatus { COMPLETED, IN_PROGRESS, SKIPPED }

    /** One placement or final test, newest first; a skipped test has no session and no answers. */
    public record TestHistoryItem(
            Long sessionId,
            TestPurpose purpose,
            Integer roadmapVersion,
            TestStatus status,
            LocalDateTime startedAt,
            LocalDateTime finishedAt,
            CefrLevel cefrBefore,
            CefrLevel cefr,
            int answered,
            int correct,
            int totalQuestions) {
    }

    /** One skill of a test: questions answered and right, and the level the test gave it (null while unfinished). */
    public record TestSkillResult(Skill skill, CefrLevel cefr, int answered, int correct, Integer score) {
    }

    /**
     * One answered question, in the order the student met it: the question as they saw it (same option order), what
     * they answered, the right answer, and the pronunciation scores of a spoken one.
     */
    public record TestAnswerReview(
            int index,
            Long questionId,
            Skill skill,
            CefrLevel cefrLevel,
            String questionType,
            Map<String, Object> content,
            String answerGiven,
            String correctAnswer,
            String explanation,
            boolean correct,
            Integer timeSpentMs,
            Short pronunciationScore,
            Short accuracyScore,
            Short fluencyScore,
            Short completenessScore,
            LocalDateTime answeredAt) {
    }

    public record TestDetail(TestHistoryItem summary, List<TestSkillResult> skills, List<TestAnswerReview> answers) {
    }
}
