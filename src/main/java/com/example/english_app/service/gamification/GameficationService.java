package com.example.english_app.service.gamification;

import com.example.english_app.service.adaptive.event.LearningActivityEvents;
import com.example.english_app.service.adaptive.model.WordMemory;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.List;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.util.StreakCalculator;
import com.example.english_app.dto.request.ReviewSubmitRequest;
import com.example.english_app.dto.response.DailyMissionResponse;
import com.example.english_app.dto.response.DueReviewPageResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.ReviewSubmitResponse;
import com.example.english_app.dto.response.StudentStatResponse;
import com.example.english_app.dto.response.StudentVocabularyProgressResponse;
import com.example.english_app.dto.response.VocabularyDueReviewResponse;
import com.example.english_app.dto.response.VocabularyResponse;
import com.example.english_app.dto.response.VocabularySummaryResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.GameType;
import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.ReviewRating;
import com.example.english_app.entity.gamification.IdempotencyKey;
import com.example.english_app.entity.gamification.StudentStat;
import com.example.english_app.entity.user.User;
import com.example.english_app.entity.vocabulary.StudentVocabularyProgress;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.gamification.IdempotencyKeyRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.classroom.SyllabusItemRepository;
import com.example.english_app.service.vocabulary.VocabularyService;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import lombok.RequiredArgsConstructor;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.exception.AppException;
import com.example.english_app.service.classroom.CourseContentAccess;
import com.example.english_app.service.systemsetting.SystemSettingService;
import com.example.english_app.service.systemsetting.config.ReviewXpConfig;
import java.util.Arrays;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class GameficationService {

    private static final String VOCABULARY_REVIEW_SUBMIT = "VOCABULARY_REVIEW_SUBMIT";

    private final StudentStatRepository studentStatRepository;
    private final StudentVocabularyProgressRepository studentVocabularyProgressRepository;
    private final VocabularyRepository vocabularyRepository;
    private final UserRepository userRepository;
    private final CourseStudentRepository courseStudentRepository;
    private final SyllabusItemRepository syllabusItemRepository;
    private final IdempotencyKeyRepository idempotencyKeyRepository;
    private final VocabularyService vocabularyService;
    private final LearningActivityEvents learningActivityEvents;
    private final StudentDailyActivityRepository studentDailyActivityRepository;
    private final CourseContentAccess courseContentAccess;
    private final XpLedgerService xpLedgerService;
    private final SystemSettingService systemSettings;
    private final WordMemory wordMemory;

    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule());

    @Value("${gamification.daily-mission.new-words-limit:5}")
    private int newWordsLimit;

    @Value("${gamification.daily-mission.review-words-limit:15}")
    private int reviewWordsLimit;

    // ═══════════════════════════════════════════════════════════════════════
    // SRS Review Submit (AGAIN / HARD / GOOD / EASY)
    // ═══════════════════════════════════════════════════════════════════════

    @Transactional
    public ReviewSubmitResponse processReviewSubmit(ReviewSubmitRequest request) {
        User user = getCurrentUser();
        String hash = hashRequest(VOCABULARY_REVIEW_SUBMIT, request.getVocabularyId(), request.getRating(),
                request.getDurationSeconds());
        claimOrGet(user.getId(), VOCABULARY_REVIEW_SUBMIT, request.getAttemptId(), hash,
                ReviewSubmitResponse.class, () -> processReviewSubmitMutation(request));
        return readCachedResult(user.getId(), VOCABULARY_REVIEW_SUBMIT, request.getAttemptId(),
                ReviewSubmitResponse.class);
    }

    private ReviewSubmitResponse processReviewSubmitMutation(ReviewSubmitRequest request) {
        User user = getCurrentUser();

        // Load vocabulary
        Vocabulary vocab = vocabularyRepository.findById(request.getVocabularyId())
                .filter(v -> v.getTopic() != null && courseContentAccess.usable(user.getId(),
                        v.getTopic().getContentScope(), ModuleType.VOCABULARY,
                        v.getTopic().getId().longValue()))
                .orElseThrow(() -> ErrorCode.VOCABULARY_NOT_FOUND.toException());

        // Load hoặc tạo progress
        StudentVocabularyProgress progress = studentVocabularyProgressRepository
                .findByStudentIdAndVocabularyId(user.getId(), vocab.getId())
                .orElseGet(() -> StudentVocabularyProgress.builder()
                        .student(user)
                        .vocabulary(vocab)
                        .status(LearningStatus.NEW)
                        .build());

        LearningStatus previousStatus = progress.getStatus();

        wordMemory.review(progress, request.getRating(), WordMemory.Evidence.NONE, now());
        studentVocabularyProgressRepository.save(progress);
        // attemptId is the idempotency key of this review, so a retried request maps to the same event.
        learningActivityEvents.vocabularyReviewed(user.getId(), request.getAttemptId(), vocab.getId(),
                vocab.getTopic() == null ? null : vocab.getTopic().getId(), request.getRating());

        short xpEarned = (short) systemSettings.get(ReviewXpConfig.class).xpFor(request.getRating());

        // Atomic statements: a concurrent reward (mini-game, speaking, IPA) is never overwritten.
        xpLedgerService.award(user.getId(), xpEarned);
        studentStatRepository.recordActivityDay(user.getId(), LocalDate.now(AppTimeZone.ZONE));
        StudentStat stat = studentStatRepository.findByStudentId(user.getId())
                .orElseThrow(() -> new IllegalStateException("student_stats row missing after addXp"));

        ReviewSubmitResponse response = ReviewSubmitResponse.builder()
                .vocabularyId(vocab.getId())
                .previousStatus(previousStatus)
                .newStatus(progress.getStatus())
                .nextReviewAt(progress.getNextReviewAt())
                .intervalDays(wordMemory.intervalDays(progress))
                .xpEarned(xpEarned)
                .totalXp(stat.getTotalXp())
                .currentStreak(StreakCalculator.activeStreakShort(stat))
                .build();

        // Cache idempotency result
        cacheIdempotencyResult(user.getId(), VOCABULARY_REVIEW_SUBMIT, request.getAttemptId(),
                hashRequest(VOCABULARY_REVIEW_SUBMIT, request.getVocabularyId(), request.getRating(),
                        request.getDurationSeconds()), response);

        return response;
    }

    // ═══════════════════════════════════════════════════════════════════════
    // SRS Due-Review Queue
    // ═══════════════════════════════════════════════════════════════════════

    public DueReviewPageResponse getDueReviews(int page, int size, Short topicId, CefrLevel cefrLevel) {
        User user = getCurrentUser();
        LocalDateTime now = now();
        Pageable pageable = PageRequest.of(page, size);

        long dueCount = studentVocabularyProgressRepository
                .countDueReviewsFiltered(user.getId(), now, topicId, cefrLevel);

        Page<StudentVocabularyProgress> dueItems = studentVocabularyProgressRepository
                .findDueReviews(user.getId(), now, topicId, cefrLevel, pageable);

        List<VocabularyDueReviewResponse> items = dueItems.getContent().stream()
                .map(p -> {
                    Vocabulary v = p.getVocabulary();
                    return VocabularyDueReviewResponse.builder()
                            .progressId(p.getId())
                            .status(p.getStatus())
                            .nextReviewAt(p.getNextReviewAt())
                            .vocabularyId(v.getId())
                            .word(v.getWord())
                            .ipaTranscription(v.getIpaTranscription())
                            .definitionVi(v.getDefinitionVi())
                            .imageUrl(v.getImageUrl())
                            .audioUsUrl(v.getAudioUsUrl())
                            .audioUkUrl(v.getAudioUkUrl())
                            .cefrLevel(v.getCefrLevel() != null ? v.getCefrLevel().name() : null)
                            .topicId(v.getTopic() != null ? v.getTopic().getId().longValue() : null)
                            .topicNameEn(v.getTopic() != null ? v.getTopic().getNameEn() : null)
                            .build();
                })
                .toList();

        return DueReviewPageResponse.builder()
                .dueCount(dueCount)
                .items(items)
                .page(dueItems.getNumber())
                .size(dueItems.getSize())
                .totalElements(dueItems.getTotalElements())
                .totalPages(dueItems.getTotalPages())
                .build();
    }

    // ═══════════════════════════════════════════════════════════════════════
    // Vocabulary Summary (cho Home screen)
    // ═══════════════════════════════════════════════════════════════════════

    public VocabularySummaryResponse getVocabularySummary() {
        User user = getCurrentUser();
        LocalDateTime now = now();
        Long studentId = user.getId();

        // Đếm theo status trong 1 query
        List<Object[]> statusCounts = studentVocabularyProgressRepository
                .countByStudentIdGroupByStatus(studentId);

        long newCount = 0, learningCount = 0, reviewingCount = 0, masteredCount = 0, proficientCount = 0;
        for (Object[] row : statusCounts) {
            LearningStatus status = (LearningStatus) row[0];
            long count = (long) row[1];
            switch (status) {
                case NEW      -> newCount = count;
                case LEARNING -> learningCount = count;
                case REVIEWING-> reviewingCount = count;
                case MASTERED -> masteredCount = count;
                case PROFICIENT -> proficientCount = count;
            }
        }

        // masteredCount keeps counting proficient words, which are mastered too, so older apps show the same total.
        masteredCount += proficientCount;
        long total = newCount + learningCount + reviewingCount + masteredCount;
        long dueTodayCount = studentVocabularyProgressRepository.countDueReviews(studentId, now);

        return VocabularySummaryResponse.builder()
                .total(total)
                .newCount(newCount)
                .learningCount(learningCount)
                .reviewingCount(reviewingCount)
                .masteredCount(masteredCount)
                .proficientCount(proficientCount)
                .dueTodayCount(dueTodayCount)
                .build();
    }

    // ═══════════════════════════════════════════════════════════════════════
    // Vocabulary Progress (với filter)
    // ═══════════════════════════════════════════════════════════════════════

    public PageResponse<StudentVocabularyProgressResponse> getVocabularyProgresses(
            LearningStatus status, boolean dueOnly, Pageable pageable) {
        User user = getCurrentUser();
        LocalDateTime now = now();

        Page<StudentVocabularyProgress> page = studentVocabularyProgressRepository
                .findByStudentIdWithFilters(user.getId(), status, dueOnly, now, pageable);

        List<StudentVocabularyProgressResponse> responses = page.getContent().stream()
                .map(p -> StudentVocabularyProgressResponse.builder()
                        .id(p.getId())
                        .vocabularyId(p.getVocabulary().getId())
                        .word(p.getVocabulary().getWord())
                        .status(p.getStatus())
                        .nextReviewAt(p.getNextReviewAt())
                        .correctCount(p.getCorrectCount())
                        .incorrectCount(p.getIncorrectCount())
                        .lastPracticedAt(p.getLastPracticedAt())
                        .build())
                .toList();

        return PageResponse.of(page, responses);
    }

    public StudentVocabularyProgressResponse getVocabularyProgress(Long id) {
        User user = getCurrentUser();
        StudentVocabularyProgress p = studentVocabularyProgressRepository
                .findByIdAndStudentId(id, user.getId())
                .orElseThrow(ErrorCode.VOCABULARY_PROGRESS_NOT_FOUND::toException);
        return StudentVocabularyProgressResponse.builder()
                .id(p.getId())
                .vocabularyId(p.getVocabulary().getId())
                .word(p.getVocabulary().getWord())
                .status(p.getStatus())
                .nextReviewAt(p.getNextReviewAt())
                .correctCount(p.getCorrectCount())
                .incorrectCount(p.getIncorrectCount())
                .lastPracticedAt(p.getLastPracticedAt())
                .build();
    }

    // ═══════════════════════════════════════════════════════════════════════
    // Gamification Stats
    // ═══════════════════════════════════════════════════════════════════════

    public StudentStatResponse getStudentStat() {
        User user = getCurrentUser();
        StudentStat stat = studentStatRepository.findByStudentId(user.getId())
                .orElse(StudentStat.builder().student(user).build());
        Long minutes = studentDailyActivityRepository.sumTotalStudyMinutesByStudentId(user.getId());
        int totalStudyMinutes = minutes == null ? 0 : minutes.intValue();
        return StudentStatResponse.builder()
                .totalXp(stat.getTotalXp())
                .currentStreak(StreakCalculator.activeStreakShort(stat))
                .longestStreak(stat.getLongestStreak())
                .streakFreezeCount(stat.getStreakFreezeCount())
                .lastActivityDate(stat.getLastActivityDate())
                .totalStudyMinutes(totalStudyMinutes)
                .updatedAt(stat.getUpdatedAt())
                .build();
    }

    // ═══════════════════════════════════════════════════════════════════════
    // Daily Mission
    // ═══════════════════════════════════════════════════════════════════════

    public DailyMissionResponse getDailyMission() {
        User user = getCurrentUser();
        Long studentId = user.getId();

        // 1. Lấy danh sách ÔN TẬP
        Pageable reviewPage = PageRequest.of(0, reviewWordsLimit);
        List<Vocabulary> reviewVocabs = studentVocabularyProgressRepository
               .findVocabulariesToReview(studentId, now(), reviewPage).getContent();

        // 2. Tính toán Tuần học hiện tại để tìm TỪ MỚI
        List<Course> activeCourses = courseStudentRepository.findActiveCoursesByStudentId(studentId);
        List<Vocabulary> newVocabs = new ArrayList<>();

        // Each course contributes the topics of ITS current week (course and week paired, not crossed).
        LocalDate today = LocalDate.now(AppTimeZone.ZONE);
        Set<Long> topicIds = new LinkedHashSet<>();
        for (Course course : activeCourses) {
            Short week = course.weekOn(today);
            if (week != null) {
                topicIds.addAll(syllabusItemRepository.findTopicIdsByCourseAndWeek(course.getId(), week));
            }
        }
        if (!topicIds.isEmpty()) {
            // Same stable order as the today plan, so the mission does not reshuffle on every reload.
            newVocabs = vocabularyRepository.findDeterministicNewVocabularies(
                    List.copyOf(topicIds), studentId, PageRequest.of(0, newWordsLimit));
        }

        return DailyMissionResponse.builder()
                .reviewWords(reviewVocabs.stream().map(v -> vocabularyService.toResponse(v, studentId)).toList())
                .newWords(newVocabs.stream().map(v -> vocabularyService.toResponse(v, studentId)).toList())
                .build();
    }

    // ═══════════════════════════════════════════════════════════════════════
    // Private helpers
    // ═══════════════════════════════════════════════════════════════════════

    /** SRS times (nextReviewAt, lastPracticedAt) use the business zone, like streaks and daily goals. */
    private LocalDateTime now() {
        return LocalDateTime.now(AppTimeZone.ZONE);
    }

    private User getCurrentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
    }

    /** Cache kết quả vào idempotency_keys để retry an toàn */
    private <T> void claimOrGet(Long userId, String operationType, String attemptId,
                                 String requestHash, Class<T> responseType, Supplier<T> mutation) {
        if (idempotencyKeyRepository.claim(userId, operationType, attemptId, requestHash) == 1) {
            mutation.get();
            return;
        }
        IdempotencyKey existing = idempotencyKeyRepository
                .findByUserIdAndOperationTypeAndAttemptId(userId, operationType, attemptId)
                .orElseThrow(() -> new IllegalStateException("Idempotency key disappeared after conflict"));
        if (!requestHash.equals(existing.getRequestHash())) {
            throw new AppException(
                    ErrorCode.DUPLICATE_ATTEMPT_CONFLICT,
                    "attemptId đã được dùng cho payload khác");
        }
    }

    private <T> T readCachedResult(Long userId, String operationType, String attemptId, Class<T> responseType) {
        IdempotencyKey key = idempotencyKeyRepository
                .findByUserIdAndOperationTypeAndAttemptId(userId, operationType, attemptId)
                .orElseThrow(() -> new IllegalStateException("Idempotency result was not stored"));
        try {
            return objectMapper.readValue(key.getResultJson(), responseType);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot deserialize idempotency result", e);
        }
    }

    private String hashRequest(String operationType, Object... values) {
        String payload = operationType + "|" + Arrays.stream(values)
                .map(String::valueOf)
                .collect(Collectors.joining("|"));
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(payload.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(64);
            for (byte b : digest) hex.append(String.format("%02x", b));
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    private void cacheIdempotencyResult(Long userId, String operationType, String attemptId,
                                        String requestHash, Object responseObj) {
        try {
            String resultJson = objectMapper.writeValueAsString(responseObj);
            IdempotencyKey key = idempotencyKeyRepository
                    .findByUserIdAndOperationTypeAndAttemptId(userId, operationType, attemptId)
                    .orElseGet(() -> IdempotencyKey.builder()
                            .attemptId(attemptId)
                            .userId(userId)
                            .operationType(operationType)
                            .requestHash(requestHash)
                            .createdAt(now())
                            .build());
            key.setRequestHash(requestHash);
            key.setResultJson(resultJson);
            idempotencyKeyRepository.save(key);
        } catch (JsonProcessingException e) {
            // Non-critical: nếu cache lỗi thì không fail request chính
        }
    }

}
