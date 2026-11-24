package com.example.english_app.service.gamification;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.request.MinigameRoundStartRequest;
import com.example.english_app.dto.request.QuestionAnswerRequest;
import com.example.english_app.dto.response.AnswerResultResponse;
import com.example.english_app.dto.response.MinigameRoundResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.QuestionResponse;
import com.example.english_app.entity.enums.GameType;
import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.ReviewRating;
import com.example.english_app.entity.enums.MinigameRoundStatus;
import com.example.english_app.entity.gamification.StudentStat;
import com.example.english_app.entity.user.User;
import com.example.english_app.entity.vocabulary.MinigameRound;
import com.example.english_app.entity.vocabulary.MinigameRoundQuestion;
import com.example.english_app.entity.vocabulary.StudentVocabularyProgress;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.gamification.MinigameRoundQuestionRepository;
import com.example.english_app.repository.gamification.MinigameRoundRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.service.adaptive.event.LearningActivityEvents;
import com.example.english_app.service.adaptive.model.WordMemory;
import com.example.english_app.util.StreakCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static com.example.english_app.constant.MinigameConstants.*;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.service.classroom.CourseContentAccess;
import com.example.english_app.service.systemsetting.SystemSettingService;
import com.example.english_app.service.systemsetting.config.MinigameXpConfig;

/**
 * Word rounds: the backend builds four questions when a round starts, grades each answer (XP and streak right away)
 * and updates the word's SM-2 schedule once, when the round is completed.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MinigameRoundService {

    private final MinigameRoundRepository roundRepository;
    private final MinigameRoundQuestionRepository questionRepository;
    private final VocabularyRepository vocabularyRepository;
    private final UserRepository userRepository;
    private final StudentStatRepository studentStatRepository;
    private final StudentVocabularyProgressRepository progressRepository;
    private final MinigameQuestions minigameQuestions;
    private final TopicProgressService topicProgressService;
    private final LearningActivityEvents learningActivityEvents;
    private final CourseContentAccess courseContentAccess;
    private final XpLedgerService xpLedgerService;
    private final SystemSettingService systemSettings;
    private final WordMemory wordMemory;

    /** Starts a round of the word, or returns the student's open round of it so it can be continued. */
    @Transactional
    public MinigameRoundResponse start(MinigameRoundStartRequest request) {
        User student = currentUser();
        // Serializes the student's starts, so two devices cannot open two rounds of the same word.
        userRepository.findByIdForUpdate(student.getId());
        Optional<MinigameRound> open = roundRepository.findOpenRound(student.getId(), request.getVocabularyId());
        if (open.isPresent()) {
            return inPlay(open.get(), questionRepository.findByRoundIdOrderByPosition(open.get().getId()));
        }
        Vocabulary word = vocabularyRepository.findById(request.getVocabularyId())
                .filter(w -> w.getTopic() != null && courseContentAccess.usable(student.getId(),
                        w.getTopic().getContentScope(), ModuleType.VOCABULARY,
                        w.getTopic().getId().longValue()))
                .orElseThrow(() -> ErrorCode.VOCABULARY_NOT_FOUND.toException());
        List<MinigameRoundQuestion> questions = minigameQuestions.generate(word);
        MinigameRound round = roundRepository.save(MinigameRound.builder()
                .student(student)
                .topic(word.getTopic())
                .vocabulary(word)
                .build());
        LocalDateTime now = now();
        questions.forEach(question -> {
            question.setRound(round);
            question.setIssuedAt(now);
        });
        return inPlay(round, questionRepository.saveAll(questions));
    }

    public MinigameRoundResponse get(Long roundId) {
        MinigameRound round = roundRepository.findByIdAndStudentId(roundId, currentUser().getId())
                .orElseThrow(() -> ErrorCode.MINIGAME_ROUND_NOT_FOUND.toException());
        return inPlay(round, questionRepository.findByRoundIdOrderByPosition(roundId));
    }

    /** The student's word rounds, newest first, optionally of one word and/or one topic. */
    public PageResponse<MinigameRoundResponse> history(Long vocabularyId, Short topicId, int page, int size) {
        Page<MinigameRound> rounds = roundRepository.findHistory(currentUser().getId(), vocabularyId, topicId,
                PageRequest.of(page, size));
        return PageResponse.of(rounds.map(round -> MinigameRoundResponse.of(round).build()));
    }

    /**
     * Grades the answer to the round's current question. Resending the same attempt id returns the stored result,
     * so a lost response can be retried without answering twice or earning XP twice.
     */
    @Transactional
    public AnswerResultResponse answer(Long roundId, Long questionId, QuestionAnswerRequest request) {
        User student = currentUser();
        // One snapshot per request: the XP awarded and the speed-bonus flag returned must come from the same amounts.
        MinigameXpConfig xpConfig = systemSettings.get(MinigameXpConfig.class);
        MinigameRound round = roundRepository.findByIdAndStudentIdForUpdate(roundId, student.getId())
                .orElseThrow(() -> ErrorCode.MINIGAME_ROUND_NOT_FOUND.toException());
        List<MinigameRoundQuestion> questions = questionRepository.findByRoundIdOrderByPosition(roundId);

        Optional<MinigameRoundQuestion> retried = questions.stream()
                .filter(question -> request.getAttemptId().equals(question.getAttemptId()))
                .findFirst();
        if (retried.isPresent()) {
            if (!retried.get().getId().equals(questionId)) {
                throw ErrorCode.MINIGAME_QUESTION_NOT_CURRENT.toException();
            }
            return answerResult(retried.get(), questions, studentStat(student), xpConfig);
        }
        if (round.getStatus() != MinigameRoundStatus.IN_PROGRESS) {
            throw ErrorCode.MINIGAME_ROUND_CLOSED.toException();
        }
        MinigameRoundQuestion question = currentQuestion(questions)
                .filter(current -> current.getId().equals(questionId))
                .orElseThrow(() -> ErrorCode.MINIGAME_QUESTION_NOT_CURRENT.toException());

        LocalDateTime now = now();
        boolean correct = MinigameQuestions.isCorrect(question.getGameType(), request.getAnswer(),
                question.getExpectedAnswer());
        short xp = XpCalculator.answerXp(xpConfig, question.getGameType(), measuredSeconds(question.getIssuedAt(), now), correct);
        question.setAnswer(request.getAnswer().trim());
        question.setCorrect(correct);
        question.setXpEarned(xp);
        question.setAttemptId(request.getAttemptId());
        question.setAnsweredAt(now);
        currentQuestion(questions).ifPresent(next -> next.setIssuedAt(now));
        questionRepository.saveAll(questions);

        round.setTotalQuestions(round.getTotalQuestions() + 1);
        round.setCorrectCount(round.getCorrectCount() + (correct ? 1 : 0));
        round.setXpEarned(round.getXpEarned() + xp);
        round.setDurationSeconds(round.getDurationSeconds() + countedSeconds(question.getIssuedAt(), now));
        roundRepository.save(round);

        // Atomic statements: a concurrent reward (flashcards, speaking, IPA) is never overwritten.
        xpLedgerService.award(student.getId(), xp);
        studentStatRepository.recordActivityDay(student.getId(), LocalDate.now(AppTimeZone.ZONE));
        return answerResult(question, questions, studentStat(student), xpConfig);
    }

    /** Closes a fully answered round: score, the word's review schedule, learning event. Repeating it is harmless. */
    @Transactional
    public MinigameRoundResponse complete(Long roundId) {
        User student = currentUser();
        MinigameRound round = roundRepository.findByIdAndStudentIdForUpdate(roundId, student.getId())
                .orElseThrow(() -> ErrorCode.MINIGAME_ROUND_NOT_FOUND.toException());
        List<MinigameRoundQuestion> questions = questionRepository.findByRoundIdOrderByPosition(roundId);
        if (round.getStatus() == MinigameRoundStatus.COMPLETED) {
            return completed(round, questions, student);
        }
        if (round.getVocabulary() == null || questions.size() != QUESTIONS_PER_ROUND
                || currentQuestion(questions).isPresent()) {
            throw ErrorCode.MINIGAME_ROUND_EMPTY.toException();
        }

        int correct = round.getCorrectCount();
        round.setScore((short) Math.round(correct * (double) MAX_SCORE / QUESTIONS_PER_ROUND));
        round.setStatus(MinigameRoundStatus.COMPLETED);
        round.setCompletedAt(now());
        roundRepository.save(round);

        studentStatRepository.recordActivityDay(student.getId(), round.getCompletedAt().toLocalDate());

        Vocabulary word = round.getVocabulary();
        StudentVocabularyProgress progress = progressRepository
                .findByStudentIdAndVocabularyId(student.getId(), word.getId())
                .orElseGet(() -> StudentVocabularyProgress.builder()
                        .student(student)
                        .vocabulary(word)
                        .status(LearningStatus.NEW)
                        .build());
        progress.setCorrectCount((short) (progress.getCorrectCount() + correct));
        progress.setIncorrectCount((short) (progress.getIncorrectCount() + QUESTIONS_PER_ROUND - correct));
        boolean filledSentence = questions.stream().anyMatch(question ->
                question.getGameType() == GameType.FILL_CONTEXT && Boolean.TRUE.equals(question.getCorrect()));
        wordMemory.review(progress, roundRating(correct), new WordMemory.Evidence(filledSentence, filledSentence),
                LocalDateTime.now(AppTimeZone.ZONE).truncatedTo(ChronoUnit.MICROS));
        progressRepository.save(progress);

        learningActivityEvents.minigameRoundCompleted(round);
        return completed(round, questions, student);
    }

    /** All four right: Good (choice answers never prove Easy); one wrong: Hard; more: Again. */
    static ReviewRating roundRating(int correct) {
        if (correct >= QUESTIONS_PER_ROUND) return ReviewRating.GOOD;
        return correct == QUESTIONS_PER_ROUND - 1 ? ReviewRating.HARD : ReviewRating.AGAIN;
    }

    /** The round with its answered questions and the one to play now. */
    private static MinigameRoundResponse inPlay(MinigameRound round, List<MinigameRoundQuestion> questions) {
        return MinigameRoundResponse.of(round)
                .answered(questions.stream().filter(q -> q.getAnsweredAt() != null).map(QuestionResponse::from).toList())
                .currentQuestion(currentQuestion(questions).map(QuestionResponse::from).orElse(null))
                .build();
    }

    /** The finished round with the word's new schedule and the topic progress after it. */
    private MinigameRoundResponse completed(MinigameRound round, List<MinigameRoundQuestion> questions, User student) {
        MinigameRoundResponse.MinigameRoundResponseBuilder response = MinigameRoundResponse.of(round)
                .answered(questions.stream().map(QuestionResponse::from).toList())
                .topic(topicProgressService.progress(student.getId(), round.getTopic()));
        if (round.getVocabulary() != null) {
            progressRepository.findByStudentIdAndVocabularyId(student.getId(), round.getVocabulary().getId())
                    .ifPresent(progress -> response
                            .learningStatus(progress.getStatus())
                            .nextReviewAt(progress.getNextReviewAt()));
        }
        return response.build();
    }

    private static AnswerResultResponse answerResult(MinigameRoundQuestion question,
            List<MinigameRoundQuestion> questions, StudentStat stat, MinigameXpConfig xpConfig) {
        boolean correct = Boolean.TRUE.equals(question.getCorrect());
        return AnswerResultResponse.builder()
                .answered(QuestionResponse.from(question))
                .speedBonus(correct && xpConfig.earnsSpeedBonus(measuredSeconds(question.getIssuedAt(), question.getAnsweredAt())))
                .totalXp(stat.getTotalXp())
                .currentStreak(StreakCalculator.activeStreakShort(stat))
                .nextQuestion(questions.stream()
                        .filter(next -> next.getPosition() == question.getPosition() + 1)
                        .findFirst().map(QuestionResponse::from).orElse(null))
                .build();
    }

    /** The first unanswered question; empty once all four are answered. */
    private static Optional<MinigameRoundQuestion> currentQuestion(List<MinigameRoundQuestion> questions) {
        return questions.stream().filter(question -> question.getAnsweredAt() == null).findFirst();
    }

    /** Study time of one answer: time on the question, capped so an abandoned question adds at most a few minutes. */
    private static int countedSeconds(LocalDateTime issuedAt, LocalDateTime answeredAt) {
        long seconds = Duration.between(issuedAt, answeredAt).toSeconds();
        return (int) Math.max(0, Math.min(seconds, MAX_COUNTED_QUESTION_SECONDS));
    }

    /** Answer time on the server clock, minus the network allowance; never negative. */
    private static int measuredSeconds(LocalDateTime issuedAt, LocalDateTime answeredAt) {
        long seconds = Duration.between(issuedAt, answeredAt).toSeconds() - NETWORK_ALLOWANCE_SECONDS;
        return (int) Math.max(0, seconds);
    }

    private StudentStat studentStat(User student) {
        return studentStatRepository.findByStudentId(student.getId())
                .orElseGet(() -> StudentStat.builder().student(student).build());
    }

    /**
     * Round and question times use the server clock, like {@code startedAt}. Kept at PostgreSQL's microsecond
     * precision so a retried request returns exactly the times of the first response.
     */
    private static LocalDateTime now() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
    }

    private User currentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email).orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
    }
}
