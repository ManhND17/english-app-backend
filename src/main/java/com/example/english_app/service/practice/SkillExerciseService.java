package com.example.english_app.service.practice;

import com.example.english_app.config.SkillPracticeProperties;
import com.example.english_app.dto.request.practice.SkillExerciseSubmitRequest;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.practice.SkillExerciseAttemptResponse;
import com.example.english_app.dto.response.practice.SkillExerciseAttemptSummaryResponse;
import com.example.english_app.dto.response.practice.SkillExerciseItemResponse;
import com.example.english_app.dto.response.practice.SkillExerciseItemResultResponse;
import com.example.english_app.dto.response.practice.SkillExerciseResultResponse;
import com.example.english_app.dto.response.practice.SkillExerciseSummaryResponse;
import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ExerciseAttemptStatus;
import com.example.english_app.entity.enums.ExerciseStatus;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.entity.practice.SkillExerciseAttempt;
import com.example.english_app.entity.practice.SkillExerciseAttemptAnswer;
import com.example.english_app.entity.practice.SkillExerciseAttemptAnswerId;
import com.example.english_app.entity.practice.SkillExerciseItem;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.LearnerProfileRepository;
import com.example.english_app.repository.adaptive.LearnerSkillStateRepository;
import com.example.english_app.repository.course.AssignmentRepository;
import com.example.english_app.repository.practice.SkillExerciseAttemptAnswerRepository;
import com.example.english_app.repository.practice.SkillExerciseAttemptRepository;
import com.example.english_app.repository.practice.SkillExerciseItemRepository;
import com.example.english_app.repository.practice.SkillExerciseRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.adaptive.event.LearningActivityEvents;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.repository.gamification.StudentStatRepository;
import static com.example.english_app.repository.practice.SkillExerciseAttemptRepository.ExerciseStats;
import com.example.english_app.entity.enums.ContentScope;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.service.course.CourseContentAccess;

/**
 * Reading, listening and grammar exercises for students (docs/skill_practice/skill_practice_design.md §4): browse the
 * published ones, start an attempt, submit it once for grading, look back at past attempts. Answers, explanations
 * and the listening transcript never leave the server before the attempt is submitted.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SkillExerciseService {

    private final SkillExerciseRepository exerciseRepository;
    private final SkillExerciseItemRepository itemRepository;
    private final SkillExerciseAttemptRepository attemptRepository;
    private final SkillExerciseAttemptAnswerRepository answerRepository;
    private final UserRepository userRepository;
    private final LearnerSkillStateRepository skillStateRepository;
    private final LearnerProfileRepository profileRepository;
    private final StudentStatRepository studentStatRepository;
    private final SkillPracticeProperties properties;
    private final LearningActivityEvents learningActivityEvents;
    private final AssignmentRepository assignmentRepository;
    private final CourseContentAccess courseContentAccess;

    /** A search term trimmed, or null when blank (no title filter). */
    static String keyword(String keyword) {
        return keyword == null || keyword.isBlank() ? null : keyword.trim();
    }

    /**
     * Published exercises with the student's best score on each, optionally those whose title contains
     * {@code keyword}. With a skill, those at the student's current level in that skill come first.
     */
    public PageResponse<SkillExerciseSummaryResponse> list(Long studentId, PracticeSkill skill, CefrLevel cefr,
            Short topicId, Short grammarPointId, String keyword, int page, int size) {
        CefrLevel preferred = skill == null ? null : currentCefr(studentId, skill);
        Page<SkillExercise> exercises = exerciseRepository.findPublished(skill, cefr, topicId, grammarPointId,
                keyword(keyword), preferred, true, PageRequest.of(page, size));
        List<Long> ids = exercises.getContent().stream().map(SkillExercise::getId).toList();
        Map<Long, ExerciseStats> stats = ids.isEmpty() ? Map.of()
                : attemptRepository.statsByExercise(studentId, ids).stream()
                        .collect(Collectors.toMap(ExerciseStats::exerciseId, Function.identity()));
        return page(exercises.map(exercise -> summary(exercise, stats.get(exercise.getId()))));
    }

    /**
     * Finds the current published exercise ID in the version chain.
     * If the exercise is already published, returns its own ID.
     * If archived and replaced by a newer version, follows previous_version_id forwards to the published one.
     */
    public Long findCurrentPublishedId(Long exerciseId) {
        SkillExercise exercise = exerciseRepository.findById(exerciseId)
                .orElseThrow(() -> ErrorCode.EXERCISE_NOT_FOUND.toException());
        return currentPublished(exercise).orElseThrow(() -> ErrorCode.EXERCISE_NOT_AVAILABLE.toException());
    }

    /** Empty when the exercise does not exist or its version chain ends without a published version. */
    public Optional<Long> currentPublishedId(Long exerciseId) {
        return exerciseRepository.findById(exerciseId).flatMap(this::currentPublished);
    }

    private Optional<Long> currentPublished(SkillExercise exercise) {
        Optional<SkillExercise> current = Optional.of(exercise);
        while (current.isPresent() && current.get().getStatus() != ExerciseStatus.PUBLISHED) {
            current = exerciseRepository.findByPreviousVersionId(current.get().getId());
        }
        return current.map(SkillExercise::getId);
    }

    /** Starts an attempt, or returns the student's open one so it can be continued (also after a lost response). */
    @Transactional
    public SkillExerciseAttemptResponse start(Long studentId, Long exerciseId) {
        SkillExercise exercise = exerciseRepository.findById(exerciseId)
                .orElseThrow(() -> ErrorCode.EXERCISE_NOT_FOUND.toException());
        if (!available(exercise, studentId)) {
            throw ErrorCode.EXERCISE_NOT_AVAILABLE.toException();
        }
        // Serializes the student's starts, so two devices cannot open two attempts (uk_skill_attempt_open).
        User student = userRepository.findByIdForUpdate(studentId)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
        SkillExerciseAttempt attempt = attemptRepository
                .findByExerciseIdAndStudentIdAndStatus(exerciseId, studentId, ExerciseAttemptStatus.IN_PROGRESS)
                .orElseGet(() -> attemptRepository.save(SkillExerciseAttempt.builder()
                        .exercise(exercise)
                        .student(student)
                        .attemptNo((short) (attemptRepository.countByExerciseIdAndStudentIdAndStatus(
                                exerciseId, studentId, ExerciseAttemptStatus.SUBMITTED) + 1))
                        .startedAt(now())
                        .build()));
        return inProgress(attempt, exercise, itemRepository.findAllByExerciseIdOrderByPositionAsc(exerciseId));
    }

    /**
     * Grades the whole attempt once. Submitting again returns the stored result. An attempt whose exercise has
     * been archived meanwhile (replaced by a new version or hidden) is refused, so the app starts the current one,
     * unless that version is assigned to the student.
     */
    @Transactional
    public SkillExerciseResultResponse submit(Long studentId, Long attemptId, SkillExerciseSubmitRequest request) {
        SkillExerciseAttempt attempt = attemptRepository.findByIdAndStudentIdForUpdate(attemptId, studentId)
                .orElseThrow(() -> ErrorCode.ATTEMPT_NOT_FOUND.toException());
        SkillExercise exercise = attempt.getExercise();
        List<SkillExerciseItem> items = itemRepository.findAllByExerciseIdOrderByPositionAsc(exercise.getId());
        if (attempt.getStatus() == ExerciseAttemptStatus.SUBMITTED) {
            return result(attempt, exercise, items, answerRepository.findByIdAttemptId(attemptId));
        }
        if (!available(exercise, studentId)) {
            throw ErrorCode.EXERCISE_CHANGED.toException();
        }
        Map<Long, String> answers = answersByItem(request, items);

        LocalDateTime now = now();
        // Before this attempt is marked SUBMITTED, or the query would flush it and count it as its own repeat.
        boolean repeat = attemptRepository.existsByExerciseIdAndStudentIdAndStatusAndSubmittedAtAfter(
                exercise.getId(), studentId, ExerciseAttemptStatus.SUBMITTED,
                now.minusHours(properties.getRepeatWindowHours()));

        List<SkillExerciseAttemptAnswer> graded = new ArrayList<>();
        int correct = 0;
        for (SkillExerciseItem item : items) {
            String answer = answers.get(item.getId());
            boolean right = ExerciseGrader.isCorrect(item, answer);
            correct += right ? 1 : 0;
            graded.add(SkillExerciseAttemptAnswer.builder()
                    .id(new SkillExerciseAttemptAnswerId(attempt.getId(), item.getId()))
                    .attempt(attempt)
                    .item(item)
                    .answer(answer)
                    .correct(right)
                    .build());
        }

        attempt.setStatus(ExerciseAttemptStatus.SUBMITTED);
        attempt.setSubmittedAt(now);
        attempt.setDurationSeconds((int) Math.min(properties.getMaxAttemptSeconds(),
                Math.max(0, Duration.between(attempt.getStartedAt(), now).toSeconds())));
        attempt.setCorrectCount((short) correct);
        attempt.setTotalCount((short) items.size());
        attempt.setScore(ExerciseGrader.score(correct, items.size()));
        attempt.setRepeatWithin24h(repeat);
        if (exercise.getSkill() == PracticeSkill.LISTENING) {
            attempt.setListenCount(request.getListenCount() == null ? null : request.getListenCount().shortValue());
        }
        attemptRepository.save(attempt);
        answerRepository.saveAll(graded);
        studentStatRepository.recordActivityDay(studentId, LocalDate.now(AppTimeZone.ZONE));
        learningActivityEvents.skillExerciseCompleted(attempt, properties.getMaxListens());
        return result(attempt, exercise, items, graded);
    }

    /** A submitted attempt of the student, graded question by question. */
    public SkillExerciseResultResponse getResult(Long studentId, Long attemptId) {
        SkillExerciseAttempt attempt = attemptRepository
                .findByIdAndStudentIdAndStatus(attemptId, studentId, ExerciseAttemptStatus.SUBMITTED)
                .orElseThrow(() -> ErrorCode.ATTEMPT_NOT_FOUND.toException());
        SkillExercise exercise = attempt.getExercise();
        return result(attempt, exercise, itemRepository.findAllByExerciseIdOrderByPositionAsc(exercise.getId()),
                answerRepository.findByIdAttemptId(attemptId));
    }

    /** Any student's submitted attempt, for a teacher reviewing an assignment; empty if not submitted. */
    public Optional<SkillExerciseResultResponse> submittedResult(Long attemptId) {
        return attemptRepository.findById(attemptId)
                .filter(attempt -> attempt.getStatus() == ExerciseAttemptStatus.SUBMITTED)
                .map(attempt -> result(attempt, attempt.getExercise(),
                        itemRepository.findAllByExerciseIdOrderByPositionAsc(attempt.getExercise().getId()),
                        answerRepository.findByIdAttemptId(attemptId)));
    }

    /** The student's submitted attempts, newest first. */
    public PageResponse<SkillExerciseAttemptSummaryResponse> history(Long studentId, PracticeSkill skill, int page,
            int size) {
        return page(attemptRepository.findHistory(studentId, skill, PageRequest.of(page, size))
                .map(SkillExerciseAttemptSummaryResponse::from));
    }

    /** Daily cleanup of attempts started and never submitted. */
    @Transactional
    public int deleteAbandonedAttempts() {
        return attemptRepository.deleteOpenStartedBefore(now().minusHours(properties.getOpenAttemptTtlHours()));
    }

    /**
     * Published exercises are open to everyone. An archived one (replaced by a newer version or hidden) stays open
     * to a student it is assigned to, who must do the exact version the teacher picked. Drafts never are.
     */
    private boolean available(SkillExercise exercise, Long studentId) {
        boolean assigned = assignmentRepository.isSkillExerciseAssigned(studentId, exercise.getId());
        // The course library is done only through an (open) assignment or a published activity of the student's course.
        // Also open as a self-study activity of a published week (no assignment attached).
        if (exercise.getContentScope() == ContentScope.COURSE && !assigned
                && !courseContentAccess.usable(studentId, ContentScope.COURSE,
                        ModuleType.valueOf(exercise.getSkill().name()), exercise.getId())) {
            return false;
        }
        return exercise.getStatus() == ExerciseStatus.PUBLISHED
                || exercise.getStatus() == ExerciseStatus.ARCHIVED && assigned;
    }

    /** The student's level in the skill from placement, else the overall level of the profile. */
    private CefrLevel currentCefr(Long studentId, PracticeSkill skill) {
        return skillStateRepository.findByStudentIdAndSkill(studentId, LearnerSkill.valueOf(skill.name()))
                .map(LearnerSkillState::getCefrLevel)
                .or(() -> profileRepository.findById(studentId).map(LearnerProfile::getCefrLevel))
                .orElse(null);
    }

    /** Answers by item id; an unknown or repeated item id is a client bug, reported instead of guessed. */
    private static Map<Long, String> answersByItem(SkillExerciseSubmitRequest request, List<SkillExerciseItem> items) {
        Map<Long, String> answers = new HashMap<>();
        List<Long> itemIds = items.stream().map(SkillExerciseItem::getId).toList();
        for (SkillExerciseSubmitRequest.Answer answer : request.getAnswers()) {
            if (!itemIds.contains(answer.getItemId()) || answers.containsKey(answer.getItemId())) {
                throw ErrorCode.INVALID_REQUEST.toException();
            }
            String text = answer.getAnswer() == null ? null : answer.getAnswer().trim();
            answers.put(answer.getItemId(), text == null || text.isEmpty() ? null : text);
        }
        return answers;
    }

    private SkillExerciseAttemptResponse inProgress(SkillExerciseAttempt attempt, SkillExercise exercise,
            List<SkillExerciseItem> items) {
        boolean listening = exercise.getSkill() == PracticeSkill.LISTENING;
        return SkillExerciseAttemptResponse.builder()
                .attemptId(attempt.getId())
                .attemptNo(attempt.getAttemptNo())
                .startedAt(attempt.getStartedAt())
                .exerciseId(exercise.getId())
                .skill(exercise.getSkill())
                .cefrLevel(exercise.getCefrLevel())
                .title(exercise.getTitle())
                .topicName(exercise.getTopic() == null ? null : exercise.getTopic().getNameVi())
                .grammarPointName(exercise.getGrammarPoint() == null ? null : exercise.getGrammarPoint().getNameVi())
                .passage(listening ? null : exercise.getPassage())
                .audioUrl(exercise.getAudioUrl())
                .audioDurationSeconds(exercise.getAudioDurationSeconds())
                .maxListens(listening ? properties.getMaxListens() : null)
                .estimatedMinutes(exercise.getEstimatedMinutes())
                .items(items.stream().map(SkillExerciseItemResponse::from).toList())
                .build();
    }

    private static SkillExerciseResultResponse result(SkillExerciseAttempt attempt, SkillExercise exercise,
            List<SkillExerciseItem> items, List<SkillExerciseAttemptAnswer> answers) {
        Map<Long, SkillExerciseAttemptAnswer> byItem = answers.stream()
                .collect(Collectors.toMap(answer -> answer.getId().getItemId(), Function.identity()));
        return SkillExerciseResultResponse.builder()
                .attemptId(attempt.getId())
                .attemptNo(attempt.getAttemptNo())
                .exerciseId(exercise.getId())
                .skill(exercise.getSkill())
                .cefrLevel(exercise.getCefrLevel())
                .title(exercise.getTitle())
                .score(attempt.getScore())
                .correctCount(attempt.getCorrectCount())
                .totalCount(attempt.getTotalCount())
                .durationSeconds(attempt.getDurationSeconds())
                .listenCount(attempt.getListenCount())
                .startedAt(attempt.getStartedAt())
                .submittedAt(attempt.getSubmittedAt())
                .passage(exercise.getPassage())
                .transcript(exercise.getTranscript())
                .audioUrl(exercise.getAudioUrl())
                .items(items.stream().map(item -> {
                    SkillExerciseAttemptAnswer answer = byItem.get(item.getId());
                    return SkillExerciseItemResultResponse.builder()
                            .id(item.getId())
                            .position(item.getPosition())
                            .itemType(item.getItemType())
                            .prompt(item.getPrompt())
                            .options(item.getOptions())
                            .answer(answer == null ? null : answer.getAnswer())
                            .correct(answer != null && Boolean.TRUE.equals(answer.getCorrect()))
                            .expectedAnswer(item.getExpectedAnswer())
                            .explanationVi(item.getExplanationVi())
                            .build();
                }).toList())
                .build();
    }

    private static SkillExerciseSummaryResponse summary(SkillExercise exercise, ExerciseStats stats) {
        return SkillExerciseSummaryResponse.of(exercise)
                .bestScore(stats == null ? null : stats.bestScore())
                .submittedCount(stats == null ? 0L : stats.submittedCount())
                .lastSubmittedAt(stats == null ? null : stats.lastSubmittedAt())
                .build();
    }

    static <T> PageResponse<T> page(Page<T> page) {
        return PageResponse.of(page);
    }

    /** Kept at PostgreSQL's microsecond precision, so a resent submit returns exactly the stored times. */
    private static LocalDateTime now() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
    }
}
