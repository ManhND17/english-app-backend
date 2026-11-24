package com.example.english_app.service.vocabulary.review;

import com.example.english_app.config.AdaptiveReviewProperties;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.request.vocabularyreview.VocabularyReviewAnswerRequest;
import com.example.english_app.dto.request.vocabularyreview.VocabularyReviewStartRequest;
import com.example.english_app.dto.response.vocabularyreview.VocabularyReviewAnswerResponse;
import com.example.english_app.dto.response.vocabularyreview.VocabularyReviewHintResponse;
import com.example.english_app.dto.response.vocabularyreview.VocabularyReviewSessionResponse;
import com.example.english_app.dto.response.vocabularyreview.VocabularyReviewSessionResponse.Exercise;
import com.example.english_app.dto.response.vocabularyreview.VocabularyReviewSessionResponse.PairResult;
import com.example.english_app.dto.response.vocabularyreview.VocabularyReviewSessionResponse.Result;
import com.example.english_app.dto.response.vocabularyreview.VocabularyReviewSummaryResponse;
import com.example.english_app.dto.response.vocabularyreview.VocabularyReviewWordResult;
import com.example.english_app.dto.response.vocabularyreview.VocabularyWordHistoryResponse;
import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.enums.ReviewRating;
import com.example.english_app.entity.enums.VocabularyExerciseType;
import com.example.english_app.entity.enums.VocabularyReviewMode;
import com.example.english_app.entity.enums.VocabularyReviewStatus;
import com.example.english_app.entity.enums.VocabularyStatus;
import com.example.english_app.entity.gamification.StudentStat;
import com.example.english_app.entity.user.User;
import com.example.english_app.entity.vocabulary.StudentVocabularyProgress;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.entity.vocabulary.VocabularyReviewAnswer;
import com.example.english_app.entity.vocabulary.VocabularyReviewSession;
import com.example.english_app.entity.vocabulary.VocabularyReviewWord;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.repository.vocabulary.VocabularyReviewAnswerRepository;
import com.example.english_app.repository.vocabulary.VocabularyReviewSessionRepository;
import com.example.english_app.repository.vocabulary.VocabularyReviewWordRepository;
import com.example.english_app.service.adaptive.event.LearningActivityEvents;
import com.example.english_app.service.adaptive.model.WordMemory;
import com.example.english_app.service.classroom.CourseContentAccess;
import com.example.english_app.service.gamification.XpLedgerService;
import com.example.english_app.service.vocabulary.review.VocabularyExercises.Draft;
import com.example.english_app.service.vocabulary.review.VocabularyExercises.Material;
import com.example.english_app.service.vocabulary.review.VocabularyReviewGrading.Graded;
import com.example.english_app.service.vocabulary.review.VocabularyReviewGrading.Rated;
import com.example.english_app.service.vocabulary.review.VocabularyReviewGrading.Timing;
import com.example.english_app.service.vocabulary.review.VocabularyReviewPlanner.Candidate;
import com.example.english_app.service.vocabulary.review.VocabularyReviewPlanner.HintPolicy;
import com.example.english_app.service.vocabulary.review.VocabularyReviewPlanner.Planned;
import com.example.english_app.util.StreakCalculator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Vocabulary review graded by the server (adaptive v2 §2): the session is planned when it starts, answers are kept on
 * the server, each exercise is graded on submit, and after a word's last exercise its exercises are merged into one
 * rating that updates FSRS once and may change the word's level.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VocabularyReviewService {

    /** Past answers the learner's usual time is taken from. */
    private static final int TIMING_WINDOW = 100;
    /** Faster than this the app's timing is not a human answer time. */
    private static final int MIN_RESPONSE_MS = 300;
    private static final long NETWORK_ALLOWANCE_MS = 2000;
    /** Due words fetched per word of the session, before keeping those with the lowest recall. */
    private static final int CANDIDATE_POOL_FACTOR = 3;
    private static final int HISTORY_LIMIT = 50;
    private static final int MAX_ANSWER_LENGTH = 500;

    private final VocabularyReviewSessionRepository sessionRepository;
    private final VocabularyReviewWordRepository wordRepository;
    private final VocabularyReviewAnswerRepository answerRepository;
    private final StudentVocabularyProgressRepository progressRepository;
    private final VocabularyRepository vocabularyRepository;
    private final UserRepository userRepository;
    private final StudentStatRepository studentStatRepository;
    private final VocabularyReviewPlanner planner;
    private final VocabularyExercises exercises;
    private final WordMemory wordMemory;
    private final AdaptiveReviewProperties properties;
    private final CourseContentAccess courseContentAccess;
    private final XpLedgerService xpLedgerService;
    private final LearningActivityEvents learningActivityEvents;

    /** Starts a session of the due words with the lowest recall, or returns the open one so it can be continued. */
    @Transactional
    public VocabularyReviewSessionResponse start(VocabularyReviewStartRequest request) {
        User student = currentUser();
        // Serializes the student's starts, so two devices cannot open two sessions at once.
        userRepository.findByIdForUpdate(student.getId());
        LocalDateTime now = now();
        Optional<VocabularyReviewSession> open = sessionRepository
                .findFirstByStudentIdAndModeAndStatusOrderByStartedAtDesc(student.getId(), VocabularyReviewMode.REVIEW,
                        VocabularyReviewStatus.IN_PROGRESS);
        if (open.isPresent()) {
            if (!expired(open.get(), now)) {
                return response(open.get(), now);
            }
            open.get().setStatus(VocabularyReviewStatus.EXPIRED);
            sessionRepository.save(open.get());
        }
        int words = request == null || request.words() == null ? properties.getSessionWords() : request.words();
        Short topicId = request == null ? null : request.topicId();
        List<Candidate> candidates = progressRepository
                .findDueReviews(student.getId(), now, topicId, null, PageRequest.of(0, words * CANDIDATE_POOL_FACTOR))
                .stream()
                .filter(progress -> usable(student.getId(), progress.getVocabulary()))
                .map(progress -> new Candidate(progress.getVocabulary(), wordMemory.recall(progress, now),
                        progress.getStatus()))
                .sorted(Comparator.comparingDouble(Candidate::recall))
                .limit(words)
                .toList();
        List<Planned> plan = candidates.isEmpty() ? List.of() : planner.plan(candidates);
        if (plan.isEmpty()) {
            throw ErrorCode.VOCABULARY_REVIEW_NOTHING_DUE.toException();
        }
        return response(persist(student.getId(), VocabularyReviewMode.REVIEW, candidates, plan, now), now);
    }

    /** "I already know this word": one typed exercise without hint; right starts the word as Easy, wrong as Again. */
    @Transactional
    public VocabularyReviewSessionResponse knownCheck(Long vocabularyId) {
        User student = currentUser();
        LocalDateTime now = now();
        Vocabulary word = vocabularyRepository.findById(vocabularyId)
                .filter(candidate -> usable(student.getId(), candidate))
                .orElseThrow(ErrorCode.VOCABULARY_NOT_FOUND::toException);
        progressRepository.findByStudentIdAndVocabularyId(student.getId(), vocabularyId)
                .filter(progress -> progress.getStatus() != LearningStatus.NEW)
                .ifPresent(progress -> {
                    throw ErrorCode.VOCABULARY_REVIEW_WORD_ALREADY_STUDIED.toException();
                });
        Material material = new Material(word, List.of(), List.of(), List.of(), Optional.empty(), List.of());
        Draft draft = exercises.build(VocabularyExerciseType.TYPE_FROM_MEANING, material).orElseThrow();
        List<Planned> plan = List.of(new Planned(1, draft, List.of(word), HintPolicy.NONE));
        return response(persist(student.getId(), VocabularyReviewMode.KNOWN_CHECK,
                List.of(new Candidate(word, 0, LearningStatus.NEW)), plan, now), now);
    }

    public VocabularyReviewSessionResponse get(Long sessionId) {
        VocabularyReviewSession session = sessionRepository.findByIdAndStudentId(sessionId, currentUser().getId())
                .orElseThrow(ErrorCode.VOCABULARY_REVIEW_SESSION_NOT_FOUND::toException);
        return response(session, now());
    }

    /** The hint of the current exercise; asking for it makes a right answer count as Hard. */
    @Transactional
    public VocabularyReviewHintResponse hint(Long sessionId, int position) {
        User student = currentUser();
        LocalDateTime now = now();
        openSession(sessionId, student.getId(), now);
        List<VocabularyReviewAnswer> answers = answerRepository.findBySessionIdOrderByPositionAscIdAsc(sessionId);
        List<VocabularyReviewAnswer> exercise = current(answers, position);
        VocabularyReviewAnswer first = exercise.get(0);
        if (first.getHint() == null) {
            throw ErrorCode.VOCABULARY_REVIEW_HINT_UNAVAILABLE.toException();
        }
        if (!first.getHintProvided() && !first.getHintUsed()) {
            exercise.forEach(row -> row.setHintUsed(true));
            answerRepository.saveAll(exercise);
        }
        return new VocabularyReviewHintResponse(position, first.getHint());
    }

    /**
     * Grades the current exercise. Sending the answer of an exercise already graded returns the stored result, so a
     * lost response can be retried without earning XP twice.
     */
    @Transactional
    public VocabularyReviewAnswerResponse answer(Long sessionId, int position, VocabularyReviewAnswerRequest request) {
        User student = currentUser();
        LocalDateTime now = now();
        VocabularyReviewSession session = sessionRepository.findByIdAndStudentIdForUpdate(sessionId, student.getId())
                .orElseThrow(ErrorCode.VOCABULARY_REVIEW_SESSION_NOT_FOUND::toException);
        List<VocabularyReviewAnswer> answers = answerRepository.findBySessionIdOrderByPositionAscIdAsc(sessionId);
        List<VocabularyReviewAnswer> exercise = rowsAt(answers, position);
        if (exercise.isEmpty()) {
            throw ErrorCode.VOCABULARY_REVIEW_EXERCISE_NOT_CURRENT.toException();
        }
        if (exercise.get(0).getAnsweredAt() != null) {
            return answerResponse(session, exercise, answers, student);
        }
        if (session.getStatus() != VocabularyReviewStatus.IN_PROGRESS || expired(session, now)) {
            throw ErrorCode.VOCABULARY_REVIEW_SESSION_CLOSED.toException();
        }
        current(answers, position);

        VocabularyReviewAnswer first = exercise.get(0);
        VocabularyExerciseType type = first.getExerciseType();
        boolean hinted = first.getHintProvided() || first.getHintUsed();
        Integer responseMs = trustedResponseMs(request.responseMs(), first.getIssuedAt(), now);
        Map<Long, String> answerByWord = answersByWord(type, exercise, request);
        Timing timing = type == VocabularyExerciseType.MATCH_PAIRS || session.getMode() == VocabularyReviewMode.KNOWN_CHECK
                ? Timing.NONE : timing(student.getId(), type);

        int xp = 0;
        boolean allCorrect = true;
        for (VocabularyReviewAnswer row : exercise) {
            String answer = answerByWord.get(row.getReviewWord().getVocabulary().getId());
            Graded graded = VocabularyReviewGrading.grade(type, answer, row.getExpectedAnswer());
            ReviewRating rating = session.getMode() == VocabularyReviewMode.KNOWN_CHECK
                    ? (graded.correct() ? ReviewRating.EASY : ReviewRating.AGAIN)
                    : VocabularyReviewGrading.rate(type, graded, row.getExpectedAnswer().length(), hinted, responseMs,
                            timing, properties);
            int rowXp = VocabularyReviewGrading.xp(type.group(), graded.correct(), hinted, properties);
            row.setAnswer(answer == null ? null : truncate(answer.trim()));
            row.setCorrect(graded.correct());
            row.setEditDistance(graded.editDistance() == null ? null : (short) Math.min(graded.editDistance(), Short.MAX_VALUE));
            row.setResponseMs(responseMs);
            row.setRating(rating);
            row.setXpEarned((short) rowXp);
            row.setAnsweredAt(now);
            xp += rowXp;
            allCorrect &= graded.correct();
        }
        rowsAt(answers, position + 1).forEach(next -> next.setIssuedAt(now));

        int bonus = 0;
        for (VocabularyReviewAnswer row : exercise) {
            VocabularyReviewWord word = row.getReviewWord();
            List<VocabularyReviewAnswer> rows = answers.stream()
                    .filter(other -> other.getReviewWord().getId().equals(word.getId())).toList();
            if (rows.stream().allMatch(other -> other.getAnsweredAt() != null)) {
                bonus += finishWord(session, word, rows, student, now);
            }
        }
        answerRepository.saveAll(answers);

        session.setCorrectCount((short) (session.getCorrectCount() + (allCorrect ? 1 : 0)));
        session.setXpEarned(session.getXpEarned() + xp + bonus);
        sessionRepository.save(session);
        if (xp + bonus > 0) {
            xpLedgerService.award(student.getId(), xp + bonus);
        }
        studentStatRepository.recordActivityDay(student.getId(), now.toLocalDate());
        return answerResponse(session, exercise, answers, student);
    }

    /** Ends the session; words left before their last exercise keep their schedule. Repeating it is harmless. */
    @Transactional
    public VocabularyReviewSummaryResponse complete(Long sessionId) {
        User student = currentUser();
        VocabularyReviewSession session = sessionRepository.findByIdAndStudentIdForUpdate(sessionId, student.getId())
                .orElseThrow(ErrorCode.VOCABULARY_REVIEW_SESSION_NOT_FOUND::toException);
        if (session.getStatus() == VocabularyReviewStatus.IN_PROGRESS) {
            session.setStatus(VocabularyReviewStatus.COMPLETED);
            session.setCompletedAt(now());
            sessionRepository.save(session);
        }
        List<VocabularyReviewWord> words = wordRepository.findBySessionIdOrderById(sessionId);
        List<VocabularyReviewAnswer> answers = answerRepository.findBySessionIdOrderByPositionAscIdAsc(sessionId);
        Map<Long, StudentVocabularyProgress> progress = progressByWord(student.getId(), words);
        List<VocabularyReviewWordResult> results = words.stream()
                .filter(word -> word.getCompletedAt() != null)
                .map(word -> wordResult(word, progress.get(word.getVocabulary().getId())))
                .toList();
        int answered = (int) answers.stream().filter(row -> row.getAnsweredAt() != null)
                .map(VocabularyReviewAnswer::getPosition).distinct().count();
        int forgotten = (int) results.stream().filter(result -> result.rating() == ReviewRating.AGAIN).count();
        int levelUps = (int) results.stream()
                .filter(result -> result.statusAfter().ordinal() > result.statusBefore().ordinal()).count();
        int levelDowns = (int) results.stream()
                .filter(result -> result.statusAfter().ordinal() < result.statusBefore().ordinal()).count();
        return new VocabularyReviewSummaryResponse(session.getId(), session.getStatus(), session.getWordCount(),
                session.getExerciseCount(), answered, session.getCorrectCount(), session.getXpEarned(),
                results.size() - forgotten, forgotten, words.size() - results.size(), levelUps, levelDowns, results);
    }

    /** The word's memory state and its latest graded exercises, newest first. */
    public VocabularyWordHistoryResponse history(Long vocabularyId) {
        User student = currentUser();
        Vocabulary word = vocabularyRepository.findById(vocabularyId)
                .orElseThrow(ErrorCode.VOCABULARY_NOT_FOUND::toException);
        Optional<StudentVocabularyProgress> progress =
                progressRepository.findByStudentIdAndVocabularyId(student.getId(), vocabularyId);
        List<VocabularyWordHistoryResponse.Entry> entries = answerRepository
                .findHistory(student.getId(), vocabularyId, PageRequest.of(0, HISTORY_LIMIT)).stream()
                .map(row -> new VocabularyWordHistoryResponse.Entry(row.getAnsweredAt(), row.getSessionId(),
                        row.getExerciseType(), row.getExerciseGroup(), Boolean.TRUE.equals(row.getCorrect()),
                        row.getHintProvided() || row.getHintUsed(), row.getRating()))
                .toList();
        return new VocabularyWordHistoryResponse(word.getId(), word.getWord(),
                progress.map(StudentVocabularyProgress::getStatus).orElse(LearningStatus.NEW),
                progress.map(p -> percent(wordMemory.recall(p, now()))).orElse(null),
                progress.map(StudentVocabularyProgress::getFsrsStability).orElse(null),
                progress.map(StudentVocabularyProgress::getNextReviewAt).orElse(null),
                progress.map(p -> (int) p.getTypedCorrectCount()).orElse(0),
                progress.map(p -> (int) p.getUsageCorrectCount()).orElse(0),
                entries);
    }

    private VocabularyReviewSession persist(Long studentId, VocabularyReviewMode mode, List<Candidate> candidates,
                                            List<Planned> plan, LocalDateTime now) {
        Map<Long, Long> exercisesPerWord = plan.stream().flatMap(planned -> planned.words().stream())
                .collect(Collectors.groupingBy(Vocabulary::getId, Collectors.counting()));
        List<Candidate> used = candidates.stream()
                .filter(candidate -> exercisesPerWord.containsKey(candidate.word().getId())).toList();
        VocabularyReviewSession session = sessionRepository.save(VocabularyReviewSession.builder()
                .studentId(studentId)
                .mode(mode)
                .wordCount((short) used.size())
                .exerciseCount((short) plan.size())
                .startedAt(now)
                .build());
        Map<Long, VocabularyReviewWord> words = new LinkedHashMap<>();
        for (Candidate candidate : used) {
            words.put(candidate.word().getId(), wordRepository.save(VocabularyReviewWord.builder()
                    .sessionId(session.getId())
                    .studentId(studentId)
                    .vocabulary(candidate.word())
                    .recallBefore(BigDecimal.valueOf(candidate.recall()).setScale(3, RoundingMode.HALF_UP))
                    .statusBefore(candidate.status())
                    .plannedExercises(exercisesPerWord.get(candidate.word().getId()).shortValue())
                    .build()));
        }
        List<VocabularyReviewAnswer> rows = new ArrayList<>();
        for (Planned planned : plan) {
            Draft draft = planned.draft();
            for (Vocabulary word : planned.words()) {
                rows.add(VocabularyReviewAnswer.builder()
                        .sessionId(session.getId())
                        .reviewWord(words.get(word.getId()))
                        .position((short) planned.position())
                        .exerciseType(draft.type())
                        .exerciseGroup(draft.type().group())
                        .question(draft.question())
                        .expectedAnswer(draft.expectedByWord().get(word.getId()))
                        .hint(planned.hint() == HintPolicy.NONE ? null : draft.hint())
                        .hintProvided(planned.hint() == HintPolicy.PROVIDED)
                        .issuedAt(now)
                        .build());
            }
        }
        answerRepository.saveAll(rows);
        return session;
    }

    /** Merges the word's exercises, updates FSRS once and the word's level; returns the level-up bonus XP. */
    private int finishWord(VocabularyReviewSession session, VocabularyReviewWord word,
                           List<VocabularyReviewAnswer> rows, User student, LocalDateTime now) {
        ReviewRating rating = VocabularyReviewGrading.merge(rows.stream()
                .map(row -> new Rated(row.getExerciseType(), row.getRating())).toList());
        boolean typedCorrect = rows.stream().anyMatch(row -> row.getExerciseType().typedProduction()
                && Boolean.TRUE.equals(row.getCorrect()) && !row.getHintProvided() && !row.getHintUsed());
        boolean usageCorrect = rows.stream()
                .anyMatch(row -> row.getExerciseType().usage() && Boolean.TRUE.equals(row.getCorrect()));
        long correct = rows.stream().filter(row -> Boolean.TRUE.equals(row.getCorrect())).count();

        Vocabulary vocabulary = word.getVocabulary();
        StudentVocabularyProgress progress = progressRepository
                .findByStudentIdAndVocabularyId(student.getId(), vocabulary.getId())
                .orElseGet(() -> StudentVocabularyProgress.builder()
                        .student(student)
                        .vocabulary(vocabulary)
                        .status(LearningStatus.NEW)
                        .build());
        progress.setCorrectCount((short) (progress.getCorrectCount() + correct));
        progress.setIncorrectCount((short) (progress.getIncorrectCount() + rows.size() - correct));
        wordMemory.review(progress, rating, new WordMemory.Evidence(typedCorrect, usageCorrect), now);
        progressRepository.save(progress);

        word.setRating(rating);
        word.setStabilityAfter(progress.getFsrsStability());
        word.setStatusAfter(progress.getStatus());
        word.setCompletedAt(now);
        wordRepository.save(word);

        // The review word is unique per session and word, so a replayed job maps to the same learning event.
        learningActivityEvents.vocabularyReviewed(student.getId(), "vocabulary-review-word-" + word.getId(),
                vocabulary.getId(), vocabulary.getTopic() == null ? null : vocabulary.getTopic().getId(), rating);
        return bonusXp(word.getStatusBefore(), word.getStatusAfter());
    }

    private int bonusXp(LearningStatus before, LearningStatus after) {
        if (after == null || before == null || after.ordinal() <= before.ordinal()) return 0;
        if (after == LearningStatus.PROFICIENT) return properties.getProficientBonusXp();
        return after == LearningStatus.MASTERED ? properties.getMasteredBonusXp() : 0;
    }

    private Map<Long, String> answersByWord(VocabularyExerciseType type, List<VocabularyReviewAnswer> exercise,
                                            VocabularyReviewAnswerRequest request) {
        Map<Long, String> answers = new LinkedHashMap<>();
        if (type == VocabularyExerciseType.MATCH_PAIRS) {
            if (request.pairs() == null || request.pairs().isEmpty()) {
                throw ErrorCode.VOCABULARY_REVIEW_ANSWER_INVALID.toException();
            }
            request.pairs().forEach(pair -> answers.putIfAbsent(pair.vocabularyId(), pair.key()));
            return answers;
        }
        if (request.answer() == null || request.answer().isBlank()) {
            throw ErrorCode.VOCABULARY_REVIEW_ANSWER_INVALID.toException();
        }
        answers.put(exercise.get(0).getReviewWord().getVocabulary().getId(), request.answer());
        return answers;
    }

    private Timing timing(Long studentId, VocabularyExerciseType type) {
        VocabularyReviewAnswerRepository.TimingSummary summary =
                answerRepository.summarizeTiming(studentId, type.name(), TIMING_WINDOW);
        return summary == null ? Timing.NONE : new Timing(summary.getAnswers(), summary.getMedianMs());
    }

    /** The app's answer time, unless it is impossible: too fast for a person or longer than the exercise was open. */
    static Integer trustedResponseMs(Integer responseMs, LocalDateTime issuedAt, LocalDateTime now) {
        if (responseMs == null || responseMs < MIN_RESPONSE_MS) return null;
        long open = Duration.between(issuedAt, now).toMillis() + NETWORK_ALLOWANCE_MS;
        return responseMs > open ? null : responseMs;
    }

    private VocabularyReviewSession openSession(Long sessionId, Long studentId, LocalDateTime now) {
        VocabularyReviewSession session = sessionRepository.findByIdAndStudentIdForUpdate(sessionId, studentId)
                .orElseThrow(ErrorCode.VOCABULARY_REVIEW_SESSION_NOT_FOUND::toException);
        if (session.getStatus() != VocabularyReviewStatus.IN_PROGRESS || expired(session, now)) {
            throw ErrorCode.VOCABULARY_REVIEW_SESSION_CLOSED.toException();
        }
        return session;
    }

    /** The rows of the exercise at this position, which must be the first unanswered one. */
    private static List<VocabularyReviewAnswer> current(List<VocabularyReviewAnswer> answers, int position) {
        Integer current = currentPosition(answers);
        List<VocabularyReviewAnswer> rows = rowsAt(answers, position);
        if (rows.isEmpty() || !Objects.equals(current, position)) {
            throw ErrorCode.VOCABULARY_REVIEW_EXERCISE_NOT_CURRENT.toException();
        }
        return rows;
    }

    private static List<VocabularyReviewAnswer> rowsAt(List<VocabularyReviewAnswer> answers, int position) {
        return answers.stream().filter(row -> row.getPosition() == position).toList();
    }

    private static Integer currentPosition(List<VocabularyReviewAnswer> answers) {
        return answers.stream().filter(row -> row.getAnsweredAt() == null).findFirst()
                .map(row -> (int) row.getPosition()).orElse(null);
    }

    private VocabularyReviewSessionResponse response(VocabularyReviewSession session, LocalDateTime now) {
        List<VocabularyReviewAnswer> answers = answerRepository.findBySessionIdOrderByPositionAscIdAsc(session.getId());
        Map<Short, List<VocabularyReviewAnswer>> byPosition = answers.stream()
                .collect(Collectors.groupingBy(VocabularyReviewAnswer::getPosition, LinkedHashMap::new,
                        Collectors.toList()));
        List<Exercise> exercises = byPosition.values().stream().map(this::exercise).toList();
        VocabularyReviewStatus status = expired(session, now) ? VocabularyReviewStatus.EXPIRED : session.getStatus();
        return new VocabularyReviewSessionResponse(session.getId(), session.getMode(), status, session.getWordCount(),
                session.getExerciseCount(), session.getCorrectCount(), session.getXpEarned(), session.getStartedAt(),
                expiresAt(session), session.getCompletedAt(), currentPosition(answers), exercises);
    }

    private Exercise exercise(List<VocabularyReviewAnswer> rows) {
        VocabularyReviewAnswer first = rows.get(0);
        JsonNode question = first.getQuestion();
        if ((first.getHintProvided() || first.getHintUsed()) && first.getHint() != null
                && question instanceof ObjectNode object) {
            question = object.deepCopy().set("hint", first.getHint());
        }
        boolean hintAvailable = first.getHint() != null && !first.getHintProvided() && !first.getHintUsed()
                && first.getAnsweredAt() == null;
        return new Exercise(first.getPosition(), first.getExerciseType(), first.getExerciseGroup(), question,
                first.getHintProvided(), hintAvailable,
                rows.stream().map(row -> row.getReviewWord().getVocabulary().getId()).toList(),
                first.getAnsweredAt() == null ? null : result(rows));
    }

    private static Result result(List<VocabularyReviewAnswer> rows) {
        VocabularyReviewAnswer first = rows.get(0);
        int xp = rows.stream().mapToInt(row -> row.getXpEarned()).sum();
        if (first.getExerciseType() == VocabularyExerciseType.MATCH_PAIRS) {
            List<PairResult> pairs = rows.stream()
                    .map(row -> new PairResult(row.getReviewWord().getVocabulary().getId(), row.getAnswer(),
                            row.getExpectedAnswer(), Boolean.TRUE.equals(row.getCorrect())))
                    .toList();
            return new Result(null, pairs.stream().allMatch(PairResult::correct), null, pairs, null, xp);
        }
        return new Result(first.getAnswer(), Boolean.TRUE.equals(first.getCorrect()), first.getExpectedAnswer(), null,
                first.getRating(), xp);
    }

    private VocabularyReviewAnswerResponse answerResponse(VocabularyReviewSession session,
                                                          List<VocabularyReviewAnswer> exercise,
                                                          List<VocabularyReviewAnswer> answers, User student) {
        Result result = result(exercise);
        int position = exercise.get(0).getPosition();
        Map<Long, VocabularyReviewWord> finished = exercise.stream()
                .map(VocabularyReviewAnswer::getReviewWord)
                .filter(word -> word.getCompletedAt() != null && lastPosition(answers, word) == position)
                .collect(Collectors.toMap(VocabularyReviewWord::getId, Function.identity(), (a, b) -> a,
                        LinkedHashMap::new));
        Map<Long, StudentVocabularyProgress> progress = progressByWord(student.getId(), List.copyOf(finished.values()));
        List<VocabularyReviewWordResult> wordResults = finished.values().stream()
                .map(word -> wordResult(word, progress.get(word.getVocabulary().getId())))
                .toList();
        Integer next = answers.stream().map(row -> (int) row.getPosition()).filter(p -> p > position)
                .findFirst().orElse(null);
        StudentStat stat = studentStatRepository.findByStudentId(student.getId()).orElse(null);
        ReviewRating rating = exercise.size() == 1 ? exercise.get(0).getRating() : null;
        return new VocabularyReviewAnswerResponse(position, result.correct(), result.expectedAnswer(), result.pairs(),
                rating, result.xpEarned(), session.getXpEarned(), next, wordResults,
                stat == null ? null : stat.getTotalXp(),
                stat == null ? null : StreakCalculator.activeStreakShort(stat));
    }

    private static int lastPosition(List<VocabularyReviewAnswer> answers, VocabularyReviewWord word) {
        return answers.stream().filter(row -> row.getReviewWord().getId().equals(word.getId()))
                .mapToInt(VocabularyReviewAnswer::getPosition).max().orElse(0);
    }

    private VocabularyReviewWordResult wordResult(VocabularyReviewWord word, StudentVocabularyProgress progress) {
        return new VocabularyReviewWordResult(word.getVocabulary().getId(), word.getVocabulary().getWord(),
                word.getRating(),
                word.getRecallBefore() == null ? null : percent(word.getRecallBefore().doubleValue()),
                word.getStatusBefore(), word.getStatusAfter(), word.getStabilityAfter(),
                progress == null ? null : progress.getNextReviewAt(),
                bonusXp(word.getStatusBefore(), word.getStatusAfter()));
    }

    private Map<Long, StudentVocabularyProgress> progressByWord(Long studentId, List<VocabularyReviewWord> words) {
        if (words.isEmpty()) return Map.of();
        return progressRepository.findByStudentIdAndVocabularyIdIn(studentId,
                        words.stream().map(word -> word.getVocabulary().getId()).toList()).stream()
                .collect(Collectors.toMap(progress -> progress.getVocabulary().getId(), Function.identity(),
                        (a, b) -> a));
    }

    private boolean usable(Long studentId, Vocabulary word) {
        return word != null && word.getStatus() == VocabularyStatus.PUBLISHED && word.getTopic() != null
                && courseContentAccess.usable(studentId, word.getTopic().getContentScope(), ModuleType.VOCABULARY,
                word.getTopic().getId().longValue());
    }

    private boolean expired(VocabularyReviewSession session, LocalDateTime now) {
        return session.getStatus() == VocabularyReviewStatus.IN_PROGRESS && now.isAfter(expiresAt(session));
    }

    private LocalDateTime expiresAt(VocabularyReviewSession session) {
        return session.getStartedAt().plusHours(properties.getSessionTtlHours());
    }

    private static int percent(double recall) {
        return (int) Math.round(recall * 100);
    }

    private static String truncate(String answer) {
        return answer.length() <= MAX_ANSWER_LENGTH ? answer : answer.substring(0, MAX_ANSWER_LENGTH);
    }

    /** Kept at PostgreSQL's microsecond precision so a retried request returns exactly the stored times. */
    private static LocalDateTime now() {
        return LocalDateTime.now(AppTimeZone.ZONE).truncatedTo(ChronoUnit.MICROS);
    }

    private User currentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email).orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
    }
}
