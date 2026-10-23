package com.example.english_app.service.classroom;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.adaptive.AchievedMilestoneResponse;
import com.example.english_app.dto.response.classroom.StudentActivityResponse;
import com.example.english_app.entity.adaptive.LearnerMilestone;
import com.example.english_app.entity.adaptive.StudentDailyActivity;
import com.example.english_app.entity.adaptive.LearningEvent;
import com.example.english_app.entity.classroom.AssignmentSubmission;
import com.example.english_app.entity.enums.AssignmentSubmissionStatus;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.ipa.IpaExampleWord;
import com.example.english_app.entity.speaking.SpeakingScenario;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.repository.adaptive.LearnerMilestoneRepository;
import com.example.english_app.repository.adaptive.LearningEventRepository;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.ipa.IpaExampleWordRepository;
import com.example.english_app.repository.speaking.SpeakingScenarioRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.service.adaptive.recommendation.TodayPlanService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * A student's activities on one day, read from the learning events (flashcard, mini-game, pronunciation, speaking,
 * grading, roadmap) plus the assignment submissions, with the name of what each one was about.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StudentActivityService {

    static final String ASSIGNMENT_SUBMITTED = "ASSIGNMENT_SUBMITTED";
    /** Bookkeeping events the student did not do themselves. */
    /**
     * Not shown as activities: generating a roadmap is not studying, grading is the teacher's action (its score is
     * shown on the student's submission instead), and roadmap steps are listed as milestones.
     */
    private static final Set<LearningEventType> HIDDEN = Set.of(
            LearningEventType.ROADMAP_GENERATED,
            LearningEventType.ASSIGNMENT_GRADED,
            LearningEventType.ROADMAP_MODULE_COMPLETED,
            LearningEventType.ROADMAP_WEEK_COMPLETED,
            LearningEventType.ROADMAP_COMPLETED);
    private static final TypeReference<Map<String, Object>> PAYLOAD_TYPE = new TypeReference<>() {
    };

    private final CourseAccessService courseAccessService;
    private final LearningEventRepository learningEventRepository;
    private final AssignmentSubmissionRepository submissionRepository;
    private final VocabularyRepository vocabularyRepository;
    private final IpaExampleWordRepository exampleWordRepository;
    private final SpeakingScenarioRepository scenarioRepository;
    private final TodayPlanService todayPlanService;
    private final LearnerMilestoneRepository milestoneRepository;
    private final StudentDailyActivityRepository dailyActivityRepository;
    private final ObjectMapper objectMapper;

    /** {@code date} null = today (Vietnam time). Same access as the progress endpoint. */
    private static boolean taughtBy(AssignmentSubmission submission, Long teacherId) {
        var course = submission.getAssignment().getCourse();
        return course != null && course.getTeacher() != null && teacherId.equals(course.getTeacher().getId());
    }

    public StudentActivityResponse activities(Long actorId, Long studentId, LocalDate date) {
        courseAccessService.requireStudentViewer(actorId, studentId);
        LocalDate day = date != null ? date : LocalDate.now(AppTimeZone.ZONE);
        LocalDateTime from = day.atStartOfDay();
        LocalDateTime to = day.plusDays(1).atStartOfDay();

        List<LearningEvent> events = learningEventRepository
                .findByStudentIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThan(studentId, from, to).stream()
                .filter(event -> !HIDDEN.contains(event.getEventType()))
                .toList();
        // Assignments and grades stay per course: a teacher sees only the submissions of courses they teach.
        boolean everyCourse = courseAccessService.seesEveryCourse(actorId);
        List<AssignmentSubmission> submissions = submissionRepository
                .findByStudentIdAndSubmittedAtGreaterThanEqualAndSubmittedAtLessThan(studentId, from, to).stream()
                .filter(submission -> everyCourse || taughtBy(submission, actorId))
                .toList();
        Titles titles = titles(events);

        List<StudentActivityResponse.Item> items = new ArrayList<>();
        events.forEach(event -> items.add(StudentActivityResponse.Item.builder()
                .occurredAt(event.getOccurredAt())
                .type(event.getEventType().name())
                .skill(event.getSkill())
                .title(titles.of(event))
                .score(event.getScore())
                .durationSeconds(event.getDurationSeconds())
                .build()));
        submissions.forEach(submission -> items.add(StudentActivityResponse.Item.builder()
                .occurredAt(submission.getSubmittedAt())
                .type(ASSIGNMENT_SUBMITTED)
                .skill(submission.getAssignment().getModuleType() == null ? null
                        : LearnerSkill.valueOf(submission.getAssignment().getModuleType().name()))
                .title(submission.getAssignment().getTitle())
                .score(submission.getStatus() == AssignmentSubmissionStatus.GRADED && submission.getScore() != null
                        ? (short) Math.round(submission.getScore().doubleValue()) : null)
                .build()));
        items.sort(Comparator.comparing(StudentActivityResponse.Item::getOccurredAt).reversed());

        return StudentActivityResponse.builder()
                .date(day)
                // The study time chart's own figure (capped, estimated when unmeasured), so the two never disagree.
                .totalSeconds(dailyActivityRepository.findByStudentIdAndActivityDate(studentId, day)
                        .map(activity -> activity.getMeasuredSeconds() + activity.getEstimatedSeconds())
                        .orElse(0))
                .items(items)
                .milestones(milestoneRepository
                        .findByStudentIdAndAchievedAtGreaterThanEqualAndAchievedAtLessThanOrderByAchievedAtDescIdDesc(
                                studentId, from, to).stream()
                        .map(this::toMilestone)
                        .toList())
                .plan(todayPlanService.storedPlan(studentId, day).orElse(null))
                .build();
    }

    private AchievedMilestoneResponse toMilestone(LearnerMilestone milestone) {
        Map<String, Object> payload;
        try {
            payload = milestone.getPayload() == null ? Map.of() : objectMapper.readValue(milestone.getPayload(), PAYLOAD_TYPE);
        } catch (JsonProcessingException exception) {
            payload = Map.of();
        }
        return new AchievedMilestoneResponse(milestone.getMilestoneType().name(), milestone.getMilestoneKey(),
                milestone.getAchievedAt(), payload);
    }

    /** Loads the names of the words and scenarios the events point at, one query per kind. */
    private Titles titles(List<LearningEvent> events) {
        Map<Long, String> words = vocabularyRepository.findAllById(ids(events, this::vocabularyId)).stream()
                .collect(Collectors.toMap(Vocabulary::getId, Vocabulary::getWord));
        Map<Long, String> exampleWords = exampleWordRepository
                .findAllById(ids(events, event -> event.getEventType() == LearningEventType.PRONUNCIATION_PRACTICED
                        ? event.getEntityId() : null)).stream()
                .collect(Collectors.toMap(IpaExampleWord::getId, IpaExampleWord::getWord));
        Map<Long, String> scenarios = scenarioRepository
                .findAllById(ids(events, event -> event.getEventType() == LearningEventType.SPEAKING_SESSION_EVALUATED
                        ? event.getEntityId() : null).stream().map(Long::intValue).toList()).stream()
                .collect(Collectors.toMap(scenario -> scenario.getId().longValue(), SpeakingScenario::getTitleVi));
        return new Titles(this, words, exampleWords, scenarios);
    }

    private record Titles(StudentActivityService service, Map<Long, String> words, Map<Long, String> exampleWords,
                          Map<Long, String> scenarios) {
        String of(LearningEvent event) {
            return switch (event.getEventType()) {
                case VOCAB_REVIEWED, VOCAB_ROUND_COMPLETED -> words.get(service.vocabularyId(event));
                case PRONUNCIATION_PRACTICED -> exampleWords.get(event.getEntityId());
                case SPEAKING_SESSION_EVALUATED -> scenarios.get(event.getEntityId());
                case SKILL_EXERCISE_COMPLETED -> text(event.getPayload(), "title");
                case PLACEMENT_COMPLETED -> text(event.getPayload(), "overallCefr");
                default -> null;
            };
        }
    }

    /** The word of a flashcard review (the event's entity) or of a mini-game round (in its payload). */
    private Long vocabularyId(LearningEvent event) {
        return switch (event.getEventType()) {
            case VOCAB_REVIEWED -> event.getEntityId();
            case VOCAB_ROUND_COMPLETED -> {
                JsonNode id = event.getPayload() == null ? null : event.getPayload().get("vocabularyId");
                yield id == null || id.isNull() ? null : id.asLong();
            }
            default -> null;
        };
    }

    private static List<Long> ids(List<LearningEvent> events, Function<LearningEvent, Long> id) {
        return events.stream().map(id).filter(Objects::nonNull).distinct().toList();
    }

    private static String text(JsonNode payload, String field) {
        return payload == null || !payload.hasNonNull(field) ? null : payload.get(field).asText();
    }
}
