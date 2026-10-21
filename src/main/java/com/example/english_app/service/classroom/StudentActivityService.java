package com.example.english_app.service.classroom;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.classroom.StudentActivityResponse;
import com.example.english_app.entity.adaptive.LearningEvent;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.AssignmentSubmission;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.ipa.IpaExampleWord;
import com.example.english_app.entity.speaking.SpeakingScenario;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.repository.adaptive.LearningEventRepository;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.ipa.IpaExampleWordRepository;
import com.example.english_app.repository.speaking.SpeakingScenarioRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.service.adaptive.recommendation.TodayPlanService;
import com.fasterxml.jackson.databind.JsonNode;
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
    private static final Set<LearningEventType> HIDDEN = Set.of(LearningEventType.ROADMAP_GENERATED);

    private final CourseAccessService courseAccessService;
    private final LearningEventRepository learningEventRepository;
    private final AssignmentSubmissionRepository submissionRepository;
    private final AssignmentRepository assignmentRepository;
    private final VocabularyRepository vocabularyRepository;
    private final IpaExampleWordRepository exampleWordRepository;
    private final SpeakingScenarioRepository scenarioRepository;
    private final TodayPlanService todayPlanService;

    /** {@code date} null = today (Vietnam time). Same access as the progress endpoint. */
    public StudentActivityResponse activities(Long actorId, Long studentId, LocalDate date) {
        courseAccessService.requireStudentViewer(actorId, studentId);
        LocalDate day = date != null ? date : LocalDate.now(AppTimeZone.ZONE);
        LocalDateTime from = day.atStartOfDay();
        LocalDateTime to = day.plusDays(1).atStartOfDay();

        List<LearningEvent> events = learningEventRepository
                .findByStudentIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThan(studentId, from, to).stream()
                .filter(event -> !HIDDEN.contains(event.getEventType()))
                .toList();
        List<AssignmentSubmission> submissions = submissionRepository
                .findByStudentIdAndSubmittedAtGreaterThanEqualAndSubmittedAtLessThan(studentId, from, to);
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
                .build()));
        items.sort(Comparator.comparing(StudentActivityResponse.Item::getOccurredAt).reversed());

        return StudentActivityResponse.builder()
                .date(day)
                .totalSeconds(items.stream().map(StudentActivityResponse.Item::getDurationSeconds)
                        .filter(Objects::nonNull).mapToInt(Integer::intValue).sum())
                .items(items)
                .plan(todayPlanService.storedPlan(studentId, day).orElse(null))
                .build();
    }

    /** Loads the names of the words, scenarios and assignments the events point at, one query per kind. */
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
        Map<Long, String> assignments = assignmentRepository
                .findAllById(ids(events, event -> event.getEventType() == LearningEventType.ASSIGNMENT_GRADED
                        ? event.getEntityId() : null)).stream()
                .collect(Collectors.toMap(Assignment::getId, Assignment::getTitle));
        return new Titles(this, words, exampleWords, scenarios, assignments);
    }

    private record Titles(StudentActivityService service, Map<Long, String> words, Map<Long, String> exampleWords,
                          Map<Long, String> scenarios, Map<Long, String> assignments) {
        String of(LearningEvent event) {
            return switch (event.getEventType()) {
                case VOCAB_REVIEWED, VOCAB_ROUND_COMPLETED -> words.get(service.vocabularyId(event));
                case PRONUNCIATION_PRACTICED -> exampleWords.get(event.getEntityId());
                case SPEAKING_SESSION_EVALUATED -> scenarios.get(event.getEntityId());
                case SKILL_EXERCISE_COMPLETED -> text(event.getPayload(), "title");
                case ASSIGNMENT_GRADED -> assignments.get(event.getEntityId());
                case PLACEMENT_COMPLETED -> text(event.getPayload(), "overallCefr");
                case ROADMAP_MODULE_COMPLETED, ROADMAP_WEEK_COMPLETED -> {
                    JsonNode week = event.getPayload() == null ? null : event.getPayload().get("weekNumber");
                    yield week == null ? null : "Tuần " + week.asInt();
                }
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
