package com.example.english_app.service.gamification;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.request.MinigameRoundStartRequest;
import com.example.english_app.dto.request.QuestionAnswerRequest;
import com.example.english_app.dto.response.AnswerResultResponse;
import com.example.english_app.dto.response.AnsweredQuestionResponse;
import com.example.english_app.dto.response.MinigameRoundResponse;
import com.example.english_app.dto.response.OptionResponse;
import com.example.english_app.dto.response.QuestionResponse;
import com.example.english_app.dto.response.RoundResultResponse;
import com.example.english_app.dto.response.TopicProgressResponse;
import com.example.english_app.dto.response.WordLearningResponse;
import com.example.english_app.entity.enums.LearningStatus;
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
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.example.english_app.constant.MinigameConstants.*;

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
    private final MinigameQuestionGenerator questionGenerator;
    private final XpCalculator xpCalculator;
    private final SpacedRepetition spacedRepetition;
    private final LearningActivityEvents learningActivityEvents;

    /** Starts a round of the word, or returns the student's open round of it so it can be continued. */
    @Transactional
    public MinigameRoundResponse start(MinigameRoundStartRequest request) {
        User student = currentUser();
        // Serializes the student's starts, so two devices cannot open two rounds of the same word.
        userRepository.findByIdForUpdate(student.getId());
        Optional<MinigameRound> open = roundRepository.findOpenRound(student.getId(), request.getVocabularyId());
        if (open.isPresent()) {
            return toResponse(open.get(), questionRepository.findByRoundIdOrderByPosition(open.get().getId()));
        }
        Vocabulary word = vocabularyRepository.findById(request.getVocabularyId())
                .orElseThrow(() -> ErrorCode.VOCABULARY_NOT_FOUND.toException());
        List<MinigameRoundQuestion> questions = questionGenerator.generate(word);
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
        return toResponse(round, questionRepository.saveAll(questions));
    }

    public MinigameRoundResponse get(Long roundId) {
        MinigameRound round = roundRepository.findByIdAndStudentId(roundId, currentUser().getId())
                .orElseThrow(() -> ErrorCode.MINIGAME_ROUND_NOT_FOUND.toException());
        return toResponse(round, questionRepository.findByRoundIdOrderByPosition(roundId));
    }

    /**
     * Grades the answer to the round's current question. Resending the same attempt id returns the stored result,
     * so a lost response can be retried without answering twice or earning XP twice.
     */
    @Transactional
    public AnswerResultResponse answer(Long roundId, Long questionId, QuestionAnswerRequest request) {
        User student = currentUser();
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
            return answerResult(retried.get(), questions, studentStat(student));
        }
        if (round.getStatus() != MinigameRoundStatus.IN_PROGRESS) {
            throw ErrorCode.MINIGAME_ROUND_CLOSED.toException();
        }
        MinigameRoundQuestion question = currentQuestion(questions)
                .filter(current -> current.getId().equals(questionId))
                .orElseThrow(() -> ErrorCode.MINIGAME_QUESTION_NOT_CURRENT.toException());

        LocalDateTime now = now();
        boolean correct = AnswerMatcher.matches(question.getGameType(), request.getAnswer(), question.getExpectedAnswer());
        short xp = xpCalculator.answerXp(question.getGameType(), measuredSeconds(question.getIssuedAt(), now), correct);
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
        round.setDurationSeconds(round.getDurationSeconds()
                + (int) Duration.between(question.getIssuedAt(), now).toSeconds());
        roundRepository.save(round);

        StudentStat stat = studentStat(student);
        stat.setTotalXp(stat.getTotalXp() + xp);
        xpCalculator.updateStreak(stat, LocalDate.now(AppTimeZone.ZONE));
        studentStatRepository.save(stat);
        return answerResult(question, questions, stat);
    }

    /** Closes a fully answered round: score, the word's review schedule, learning event. Repeating it is harmless. */
    @Transactional
    public RoundResultResponse complete(Long roundId) {
        User student = currentUser();
        MinigameRound round = roundRepository.findByIdAndStudentIdForUpdate(roundId, student.getId())
                .orElseThrow(() -> ErrorCode.MINIGAME_ROUND_NOT_FOUND.toException());
        List<MinigameRoundQuestion> questions = questionRepository.findByRoundIdOrderByPosition(roundId);
        if (round.getStatus() == MinigameRoundStatus.COMPLETED) {
            return result(round, questions, student);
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
        spacedRepetition.apply(progress, SpacedRepetition.qualityFromCorrectCount(correct),
                LocalDateTime.now(AppTimeZone.ZONE).truncatedTo(ChronoUnit.MICROS));
        progressRepository.save(progress);

        learningActivityEvents.minigameRoundCompleted(round);
        return result(round, questions, student);
    }

    private RoundResultResponse result(MinigameRound round, List<MinigameRoundQuestion> questions, User student) {
        Vocabulary word = round.getVocabulary();
        WordLearningResponse wordLearning = word == null ? null : progressRepository
                .findByStudentIdAndVocabularyId(student.getId(), word.getId())
                .map(progress -> WordLearningResponse.builder()
                        .vocabularyId(word.getId())
                        .learningStatus(progress.getStatus())
                        .nextReviewAt(progress.getNextReviewAt())
                        .build())
                .orElse(null);
        Short topicId = round.getTopic().getId();
        return RoundResultResponse.builder()
                .roundId(round.getId())
                .status(round.getStatus())
                .score(round.getScore())
                .correctCount(round.getCorrectCount())
                .xpEarned(round.getXpEarned())
                .durationSeconds(round.getDurationSeconds())
                .completedAt(round.getCompletedAt())
                .questions(questions.stream().map(MinigameRoundService::answered).toList())
                .word(wordLearning)
                .topic(TopicProgressResponse.builder()
                        .topicId(topicId)
                        .completedWords(roundRepository.countCompletedWordsInTopic(student.getId(), topicId))
                        .totalWords(vocabularyRepository.countVocabulariesByTopicId(topicId, true))
                        .masteredWords(progressRepository.countMasteredInTopic(student.getId(), topicId))
                        .build())
                .build();
    }

    private AnswerResultResponse answerResult(MinigameRoundQuestion question, List<MinigameRoundQuestion> questions,
            StudentStat stat) {
        boolean correct = Boolean.TRUE.equals(question.getCorrect());
        return AnswerResultResponse.builder()
                .questionId(question.getId())
                .correct(correct)
                .correctAnswer(question.getExpectedAnswer())
                .xpEarned(question.getXpEarned())
                .speedBonus(correct && measuredSeconds(question.getIssuedAt(), question.getAnsweredAt())
                        <= FAST_ANSWER_SECONDS)
                .totalXp(stat.getTotalXp())
                .currentStreak(stat.getCurrentStreak())
                .nextQuestion(nextQuestion(questions, question).map(MinigameRoundService::question).orElse(null))
                .build();
    }

    private static MinigameRoundResponse toResponse(MinigameRound round, List<MinigameRoundQuestion> questions) {
        Vocabulary word = round.getVocabulary();
        return MinigameRoundResponse.builder()
                .roundId(round.getId())
                .vocabularyId(word == null ? null : word.getId())
                .word(word == null ? null : word.getWord())
                .topicId(round.getTopic().getId())
                .status(round.getStatus())
                .startedAt(round.getStartedAt())
                .completedAt(round.getCompletedAt())
                .answered(questions.stream().filter(q -> q.getAnsweredAt() != null)
                        .map(MinigameRoundService::answered).toList())
                .currentQuestion(currentQuestion(questions).map(MinigameRoundService::question).orElse(null))
                .build();
    }

    private static QuestionResponse question(MinigameRoundQuestion question) {
        return QuestionResponse.builder()
                .questionId(question.getId())
                .position(question.getPosition())
                .gameType(question.getGameType())
                .prompt(question.getPrompt())
                .options(options(question.getOptions()))
                .build();
    }

    private static AnsweredQuestionResponse answered(MinigameRoundQuestion question) {
        return AnsweredQuestionResponse.builder()
                .questionId(question.getId())
                .position(question.getPosition())
                .gameType(question.getGameType())
                .answer(question.getAnswer())
                .correct(question.getCorrect())
                .correctAnswer(question.getAnsweredAt() == null ? null : question.getExpectedAnswer())
                .xpEarned(question.getXpEarned())
                .build();
    }

    private static List<OptionResponse> options(JsonNode options) {
        if (options == null || !options.isArray()) {
            return null;
        }
        List<OptionResponse> result = new ArrayList<>();
        options.forEach(option -> result.add(new OptionResponse(option.path("key").asText(), option.path("text").asText())));
        return result;
    }

    /** The first unanswered question; empty once all four are answered. */
    private static Optional<MinigameRoundQuestion> currentQuestion(List<MinigameRoundQuestion> questions) {
        return questions.stream().filter(question -> question.getAnsweredAt() == null).findFirst();
    }

    private static Optional<MinigameRoundQuestion> nextQuestion(List<MinigameRoundQuestion> questions,
            MinigameRoundQuestion answered) {
        return questions.stream()
                .filter(question -> question.getPosition() == answered.getPosition() + 1)
                .findFirst();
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
