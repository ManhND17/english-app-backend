package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.classroom.StudentHistoryResponses.RoadmapHistoryItem;
import com.example.english_app.dto.response.classroom.StudentHistoryResponses.TestAnswerReview;
import com.example.english_app.dto.response.classroom.StudentHistoryResponses.TestDetail;
import com.example.english_app.dto.response.classroom.StudentHistoryResponses.TestHistoryItem;
import com.example.english_app.dto.response.classroom.StudentHistoryResponses.TestSkillResult;
import com.example.english_app.dto.response.classroom.StudentHistoryResponses.TestStatus;
import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapProgressResponse;
import com.example.english_app.dto.response.roadmap.RoadmapResponse;
import com.example.english_app.entity.adaptive.RoadmapModuleProgress;
import com.example.english_app.entity.adaptive.RoadmapVersion;
import com.example.english_app.entity.assessment.CourseAssessment;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.RoadmapItemStatus;
import com.example.english_app.entity.enums.RoadmapModuleStatus;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.enums.TestPurpose;
import com.example.english_app.entity.onboarding.PlacementTestAnswer;
import com.example.english_app.entity.onboarding.PlacementTestSession;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.entity.question.Question;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.RoadmapModuleProgressRepository;
import com.example.english_app.repository.adaptive.RoadmapVersionRepository;
import com.example.english_app.repository.assessment.CourseAssessmentRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.repository.question.PlacementTestAnswerRepository;
import com.example.english_app.repository.question.PlacementTestSessionRepository;
import com.example.english_app.service.assessment.CatSessionService;
import com.example.english_app.service.assessment.SessionScore;
import com.example.english_app.service.onboarding.PlacementQuestionContentMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * A student's history: every generated roadmap (the current one and those replaced after a final test) and every
 * placement or final test with its answers. Teachers and admins see it on the student page, with the viewers of the
 * student's progress (CourseAccessService.requireStudentViewer); students see their own through the {@code own*}
 * methods, which take the signed-in account and nothing else.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StudentHistoryService {

    private static final TypeReference<Map<String, Object>> CONTENT_TYPE = new TypeReference<>() {
    };

    private final CourseAccessService courseAccessService;
    private final RoadmapVersionRepository versionRepository;
    private final RoadmapModuleProgressRepository progressRepository;
    private final CourseAssessmentRepository assessmentRepository;
    private final OnboardingRepository onboardingRepository;
    private final PlacementTestSessionRepository sessionRepository;
    private final PlacementTestAnswerRepository answerRepository;
    private final CatSessionService catSessionService;
    private final PlacementQuestionContentMapper contentMapper;
    private final ObjectMapper objectMapper;

    // ---------------------------------------------------------------- roadmaps

    /** Every roadmap of the student, newest first, with its stored progress and the final test that closed it. */
    public List<RoadmapHistoryItem> roadmaps(Long actorId, Long studentId) {
        courseAccessService.requireStudentViewer(actorId, studentId);
        return roadmapsOf(studentId);
    }

    /** The signed-in student's own roadmaps. */
    public List<RoadmapHistoryItem> ownRoadmaps(Long studentId) {
        return roadmapsOf(studentId);
    }

    private List<RoadmapHistoryItem> roadmapsOf(Long studentId) {
        Map<Integer, CourseAssessment> finals = assessmentRepository.findByStudentIdOrderByCreatedAtDesc(studentId).stream()
                .collect(Collectors.toMap(CourseAssessment::getRoadmapVersion, Function.identity(), (newer, older) -> newer));
        return versionRepository.findByStudentIdOrderByRoadmapVersionDesc(studentId).stream()
                .map(version -> {
                    RoadmapProgressResponse progress = archivedProgress(studentId, version);
                    CourseAssessment closing = finals.get(version.getRoadmapVersion());
                    return new RoadmapHistoryItem(version.getRoadmapVersion(), version.getSupersededAt() == null,
                            progress.getCefrLevel(), progress.getTargetCefrLevel(), progress.getTotalWeeks(),
                            version.getGeneratedAt(), version.getSupersededAt(), progress.getCompletedModules(),
                            progress.getTotalModules(), progress.getPercentCompleted(),
                            closing == null ? null : closing.getCefrBefore(),
                            closing == null ? null : closing.getCefrAfter(),
                            closing != null && Boolean.TRUE.equals(closing.getSkipped()));
                })
                .toList();
    }

    /** One roadmap as it stood when it was replaced (or now, for the current one), in the shape of the live roadmap. */
    public RoadmapProgressResponse roadmap(Long actorId, Long studentId, int roadmapVersion) {
        courseAccessService.requireStudentViewer(actorId, studentId);
        return roadmapOf(studentId, roadmapVersion);
    }

    /** One of the signed-in student's own roadmaps; another student's version number finds nothing. */
    public RoadmapProgressResponse ownRoadmap(Long studentId, int roadmapVersion) {
        return roadmapOf(studentId, roadmapVersion);
    }

    private RoadmapProgressResponse roadmapOf(Long studentId, int roadmapVersion) {
        RoadmapVersion version = versionRepository.findByStudentIdAndRoadmapVersion(studentId, roadmapVersion)
                .orElseThrow(() -> ErrorCode.ROADMAP_NOT_GENERATED.toException());
        return archivedProgress(studentId, version);
    }

    /**
     * The stored modules of a version with the progress saved for them; nothing is locked (it is history) and a
     * module without a saved row counts as not started.
     */
    RoadmapProgressResponse archivedProgress(Long studentId, RoadmapVersion version) {
        RoadmapResponse roadmap;
        try {
            roadmap = objectMapper.readValue(version.getRoadmapJson(), RoadmapResponse.class);
        } catch (Exception exception) {
            throw new IllegalStateException("Stored roadmap cannot be read", exception);
        }
        Map<String, RoadmapModuleProgress> byKey = new HashMap<>();
        Map<String, RoadmapModuleProgress> byPosition = new HashMap<>();
        for (RoadmapModuleProgress row : progressRepository
                .findByStudentIdAndRoadmapVersionOrderByWeekNumberAscModuleIndexAsc(studentId, version.getRoadmapVersion())) {
            if (row.getModuleKey() != null) byKey.put(row.getModuleKey(), row);
            byPosition.put(row.getWeekNumber() + ":" + row.getModuleIndex(), row);
        }

        List<RoadmapMilestone> milestones = roadmap.getMilestones() == null ? List.of() : roadmap.getMilestones();
        int totalModules = 0;
        int completedModules = 0;
        int completedWeeks = 0;
        long doneItems = 0;
        long totalItems = 0;
        for (int weekIndex = 0; weekIndex < milestones.size(); weekIndex++) {
            RoadmapMilestone week = milestones.get(weekIndex);
            if (week.getWeekNumber() <= 0) week.setWeekNumber(weekIndex + 1);
            List<RoadmapModule> modules = week.getModules() == null ? List.of() : week.getModules();
            int weekDone = 0;
            long weekDoneItems = 0;
            long weekTotalItems = 0;
            for (int moduleIndex = 0; moduleIndex < modules.size(); moduleIndex++) {
                RoadmapModule module = modules.get(moduleIndex);
                RoadmapModuleProgress row = module.getModuleKey() != null && byKey.containsKey(module.getModuleKey())
                        ? byKey.get(module.getModuleKey())
                        : byPosition.get(week.getWeekNumber() + ":" + moduleIndex);
                if (module.getModuleKey() == null) module.setModuleKey("w" + week.getWeekNumber() + "-m" + moduleIndex);
                int total = row != null && row.getTotalCount() != null ? row.getTotalCount()
                        : module.getContentItemIds() != null ? module.getContentItemIds().size() : module.getItemCount();
                int done = row != null && row.getDoneCount() != null ? Math.min(total, row.getDoneCount()) : 0;
                boolean completed = row != null && row.getStatus() == RoadmapModuleStatus.COMPLETED;
                module.setStatus(completed ? RoadmapItemStatus.COMPLETED : done > 0 ? RoadmapItemStatus.IN_PROGRESS : RoadmapItemStatus.AVAILABLE);
                module.setCompleted(completed);
                module.setAccessible(true);
                module.setDoneCount(done);
                module.setTotalCount(total);
                module.setProgressPercent(percent(done, total));
                module.setUnlockCondition(null);
                module.setCompletedAt(row == null ? null : row.getCompletedAt());
                totalModules++;
                if (completed) {
                    completedModules++;
                    weekDone++;
                }
                weekDoneItems += done;
                weekTotalItems += total;
            }
            boolean weekCompleted = !modules.isEmpty() && weekDone == modules.size();
            if (weekCompleted) completedWeeks++;
            week.setStatus(weekCompleted ? RoadmapItemStatus.COMPLETED : weekDoneItems > 0 ? RoadmapItemStatus.IN_PROGRESS : RoadmapItemStatus.AVAILABLE);
            week.setCompleted(weekCompleted);
            week.setAccessible(true);
            week.setUnlockCondition(null);
            week.setProgressPercent(percent(weekDoneItems, weekTotalItems));
            doneItems += weekDoneItems;
            totalItems += weekTotalItems;
        }
        boolean completed = totalModules > 0 && completedModules == totalModules;
        return RoadmapProgressResponse.builder()
                .roadmapVersion(version.getRoadmapVersion())
                .schemaVersion(roadmap.getSchemaVersion())
                .status(completed ? RoadmapItemStatus.COMPLETED : doneItems > 0 ? RoadmapItemStatus.IN_PROGRESS : RoadmapItemStatus.AVAILABLE)
                .completed(completed)
                .currentCefrLevel(roadmap.getCurrentCefrLevel() != null ? roadmap.getCurrentCefrLevel() : roadmap.getCefrLevel())
                .targetCefrLevel(roadmap.getTargetCefrLevel())
                .cefrLevel(roadmap.getCefrLevel() != null ? roadmap.getCefrLevel() : version.getCefrLevel())
                .totalWeeks(milestones.size())
                .completedWeeks(completedWeeks)
                .currentWeek(null)
                .totalModules(totalModules)
                .completedModules(completedModules)
                .percentCompleted(percent(doneItems, totalItems))
                .currentModuleKey(null)
                .nextSuggestedModule(null)
                .milestones(milestones)
                .build();
    }

    // ---------------------------------------------------------------- tests

    /** Placement and final tests, newest first, with skipped ones that have no session. */
    public List<TestHistoryItem> tests(Long actorId, Long studentId) {
        courseAccessService.requireStudentViewer(actorId, studentId);
        return testsOf(studentId);
    }

    /** The signed-in student's own tests. */
    public List<TestHistoryItem> ownTests(Long studentId) {
        return testsOf(studentId);
    }

    private List<TestHistoryItem> testsOf(Long studentId) {
        Map<Long, CourseAssessment> finalsBySession = new HashMap<>();
        List<TestHistoryItem> items = new ArrayList<>();
        for (CourseAssessment assessment : assessmentRepository.findByStudentIdOrderByCreatedAtDesc(studentId)) {
            if (assessment.getSessionId() != null) {
                finalsBySession.put(assessment.getSessionId(), assessment);
            } else if (Boolean.TRUE.equals(assessment.getSkipped())) {
                items.add(new TestHistoryItem(null, TestPurpose.FINAL, assessment.getRoadmapVersion(), TestStatus.SKIPPED,
                        null, assessment.getCompletedAt(), assessment.getCefrBefore(), assessment.getCefrAfter(), 0, 0, 0));
            }
        }
        for (PlacementTestSession session : sessionRepository.findByStudentIdOrderByStartedAtDesc(studentId)) {
            List<PlacementTestAnswer> answers = answerRepository.findBySessionIdOrderByAnsweredAtAsc(session.getId());
            items.add(summary(session, answers, finalsBySession.get(session.getId()), score(session, answers)));
        }
        StudentOnboarding onboarding = onboardingRepository.findByStudentId(studentId).orElse(null);
        if (onboarding != null && Boolean.TRUE.equals(onboarding.getIsPlacementSkipped())
                && items.stream().noneMatch(item -> item.purpose() == TestPurpose.PLACEMENT && item.status() == TestStatus.COMPLETED)) {
            items.add(new TestHistoryItem(null, TestPurpose.PLACEMENT, null, TestStatus.SKIPPED, null, null, null,
                    onboarding.getPlacementCefrLevel(), 0, 0, 0));
        }
        items.sort(Comparator.comparing(StudentHistoryService::sortTime, Comparator.nullsLast(Comparator.reverseOrder())));
        return items;
    }

    /** One test with each skill's result and every answered question as the student saw it. */
    public TestDetail test(Long actorId, Long studentId, Long sessionId) {
        courseAccessService.requireStudentViewer(actorId, studentId);
        return testOf(studentId, sessionId);
    }

    /** One of the signed-in student's own tests; another student's session is not found. */
    public TestDetail ownTest(Long studentId, Long sessionId) {
        return testOf(studentId, sessionId);
    }

    private TestDetail testOf(Long studentId, Long sessionId) {
        PlacementTestSession session = sessionRepository.findByIdWithStudent(sessionId)
                .filter(found -> found.getStudent() != null && studentId.equals(found.getStudent().getId()))
                .orElseThrow(() -> ErrorCode.PLACEMENT_TEST_NOT_FOUND.toException());
        List<PlacementTestAnswer> answers = answerRepository.findBySessionIdOrderByAnsweredAtAsc(sessionId);
        SessionScore score = score(session, answers);
        CourseAssessment closing = session.getPurpose() == TestPurpose.FINAL
                ? assessmentRepository.findByStudentIdOrderByCreatedAtDesc(studentId).stream()
                        .filter(assessment -> sessionId.equals(assessment.getSessionId())).findFirst().orElse(null)
                : null;

        Map<Skill, int[]> counts = new LinkedHashMap<>();
        for (Skill skill : Skill.values()) counts.put(skill, new int[2]);
        List<TestAnswerReview> reviews = new ArrayList<>();
        for (int i = 0; i < answers.size(); i++) {
            PlacementTestAnswer answer = answers.get(i);
            Question question = answer.getQuestion();
            boolean correct = Boolean.TRUE.equals(answer.getIsCorrect());
            int[] count = counts.get(question.getSkill());
            if (count != null) {
                count[0]++;
                if (correct) count[1]++;
            }
            reviews.add(new TestAnswerReview(i + 1, question.getId(), question.getSkill(), question.getCefrLevel(),
                    question.getQuestionType() == null ? null : question.getQuestionType().name(),
                    content(question, sessionId), answer.getAnswerGiven(), question.getCorrectAnswer(),
                    explanation(question), correct, answer.getTimeSpentMs(), answer.getPronunciationOverallScore(),
                    answer.getPronunciationAccuracyScore(), answer.getPronunciationFluencyScore(),
                    answer.getPronunciationCompletenessScore(), answer.getAnsweredAt()));
        }
        List<TestSkillResult> skills = counts.entrySet().stream()
                .filter(entry -> entry.getValue()[0] > 0)
                .map(entry -> new TestSkillResult(entry.getKey(),
                        score == null ? null : score.skillCefrs().get(entry.getKey()),
                        entry.getValue()[0], entry.getValue()[1],
                        score == null ? null : (int) score.score(entry.getKey())))
                .toList();
        return new TestDetail(summary(session, answers, closing, score), skills, reviews);
    }

    private TestHistoryItem summary(PlacementTestSession session, List<PlacementTestAnswer> answers,
            CourseAssessment closing, SessionScore score) {
        boolean completed = Boolean.TRUE.equals(session.getIsCompleted());
        int correct = (int) answers.stream().filter(answer -> Boolean.TRUE.equals(answer.getIsCorrect())).count();
        CefrLevel cefr = closing != null ? closing.getCefrAfter() : score != null ? score.overall() : null;
        return new TestHistoryItem(session.getId(), session.getPurpose(), session.getRoadmapVersion(),
                completed ? TestStatus.COMPLETED : TestStatus.IN_PROGRESS, session.getStartedAt(),
                completed ? session.getLastActivityAt() : null, closing == null ? null : closing.getCefrBefore(), cefr,
                answers.size(), correct, catSessionService.maxQuestions(session.getPurpose()));
    }

    /** The test's own scoring, for a finished test only. */
    private SessionScore score(PlacementTestSession session, List<PlacementTestAnswer> answers) {
        if (!Boolean.TRUE.equals(session.getIsCompleted()) || answers.isEmpty()) return null;
        try {
            return catSessionService.scoreSession(session, answers);
        } catch (RuntimeException exception) {
            return null;
        }
    }

    /** The question as the learner saw it (same option order); the raw content when that cannot be built. */
    private Map<String, Object> content(Question question, Long sessionId) {
        try {
            return contentMapper.toLearnerContent(question, sessionId);
        } catch (RuntimeException exception) {
            try {
                return objectMapper.readValue(question.getContentJson(), CONTENT_TYPE);
            } catch (Exception ignored) {
                return Map.of();
            }
        }
    }

    private String explanation(Question question) {
        try {
            JsonNode root = objectMapper.readTree(question.getContentJson());
            return root.hasNonNull("explanation") ? root.get("explanation").asText() : null;
        } catch (Exception exception) {
            return null;
        }
    }

    private static double percent(long done, long total) {
        return total <= 0 ? 0.0 : Math.round(done * 1000.0 / total) / 10.0;
    }

    /** Sort key of a test row: when it ended, else when it started. */
    private static java.time.LocalDateTime sortTime(TestHistoryItem item) {
        return item.finishedAt() != null ? item.finishedAt() : item.startedAt();
    }
}
