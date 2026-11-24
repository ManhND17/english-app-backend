package com.example.english_app.service.practice;

import com.example.english_app.dto.request.practice.SkillExerciseItemRequest;
import com.example.english_app.audit.AdminAudited;
import com.example.english_app.entity.enums.AdminAuditAction;
import com.example.english_app.dto.request.practice.SkillExerciseUpsertRequest;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.practice.AdminSkillExerciseItemResponse;
import com.example.english_app.dto.response.practice.AdminSkillExerciseResponse;
import com.example.english_app.dto.response.practice.AdminSkillExerciseSummaryResponse;
import com.example.english_app.dto.response.practice.ExerciseContentIssueResponse;
import com.example.english_app.dto.response.practice.ExerciseContentValidationResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ExerciseOrigin;
import com.example.english_app.entity.enums.ExerciseStatus;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.practice.GrammarPoint;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.entity.practice.SkillExerciseItem;
import com.example.english_app.entity.user.User;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.practice.GrammarPointRepository;
import com.example.english_app.repository.practice.SkillExerciseItemRepository;
import com.example.english_app.repository.practice.SkillExerciseRepository;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.service.notification.NotificationOutboxService;
import com.example.english_app.service.storage.StoredFileStore;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class SkillExerciseAdminService {

    private final SkillExerciseRepository exerciseRepository;
    private final SkillExerciseItemRepository itemRepository;
    private final GrammarPointRepository grammarPointRepository;
    private final TopicRepository topicRepository;
    private final SkillExerciseEditorAccess editorAccess;
    private final ExerciseContentValidator contentValidator;
    private final StoredFileStore storedFileStore;
    private final NotificationOutboxService notificationOutboxService;

    @Transactional(readOnly = true)
    public PageResponse<AdminSkillExerciseSummaryResponse> list(
            PracticeSkill skill,
            CefrLevel cefrLevel,
            ExerciseStatus status,
            Short topicId,
            Short grammarPointId,
            String keyword,
            Pageable pageable) {
        Page<AdminSkillExerciseSummaryResponse> page = exerciseRepository.filterAdmin(
                skill,
                cefrLevel,
                status,
                topicId,
                grammarPointId,
                normalizeKeyword(keyword),
                pageable).map(this::toSummary);
        return PageResponse.of(page);
    }

    @Transactional(readOnly = true)
    public AdminSkillExerciseResponse get(Long id) {
        SkillExercise exercise = findDetailed(id);
        List<SkillExerciseItem> items = itemRepository.findAllByExerciseIdOrderByPositionAsc(id);
        return toResponse(exercise, items);
    }

    @Transactional
    @AdminAudited(action = AdminAuditAction.SKILL_EXERCISE_CREATED, targetId = "#result.id()", targetLabel = "#result.title()", detail = "#result.skill() + ' · ' + #result.cefrLevel()")
    public AdminSkillExerciseResponse create(SkillExerciseUpsertRequest request) {
        return createDraft(request, ExerciseOrigin.MANUAL, editorAccess.currentUser());
    }

    @Transactional
    public AdminSkillExerciseResponse createGeneratedDraft(SkillExerciseUpsertRequest request) {
        return createDraft(request, ExerciseOrigin.AI, editorAccess.currentUser());
    }

    @Transactional
    public AdminSkillExerciseResponse createGeneratedDraft(SkillExerciseUpsertRequest request, User author) {
        return createDraft(request, ExerciseOrigin.AI, author);
    }

    private AdminSkillExerciseResponse createDraft(
            SkillExerciseUpsertRequest request,
            ExerciseOrigin origin,
            User author) {
        if (author == null) {
            throw ErrorCode.UNAUTHORIZED.toException();
        }
        SkillExercise exercise = SkillExercise.builder()
                .status(ExerciseStatus.DRAFT)
                .version((short) 1)
                .origin(origin)
                .createdBy(author)
                .build();
        applyEditableFields(exercise, request);

        List<SkillExerciseItem> items = toItems(request.items(), exercise);
        requireValid(exercise, items, ExerciseContentValidator.Phase.DRAFT);
        return persistNew(exercise, items);
    }

    /**
     * Updates a DRAFT in place. Updating a PUBLISHED row creates its single successor DRAFT instead,
     * preserving the immutable content that attempts and assignments reference.
     */
    @Transactional
    @AdminAudited(action = AdminAuditAction.SKILL_EXERCISE_UPDATED, targetId = "#result.id()", targetLabel = "#result.title()", detail = "#result.skill() + ' · ' + #result.cefrLevel()")
    public AdminSkillExerciseResponse update(Long id, SkillExerciseUpsertRequest request) {
        SkillExercise current = findForUpdate(id);
        editorAccess.requireCanModify(current);
        requireMatchingLockVersion(current, request.lockVersion());

        if (current.getStatus() == ExerciseStatus.ARCHIVED) {
            throw ErrorCode.EXERCISE_NOT_EDITABLE.toException();
        }
        if (current.getStatus() == ExerciseStatus.PUBLISHED) {
            return createSuccessor(current, request);
        }

        applyEditableFields(current, request);
        List<SkillExerciseItem> items = toItems(request.items(), current);
        requireValid(current, items, ExerciseContentValidator.Phase.DRAFT);

        try {
            SkillExercise saved = exerciseRepository.saveAndFlush(current);
            itemRepository.deleteAllByExerciseId(saved.getId());
            items.forEach(item -> item.setExercise(saved));
            List<SkillExerciseItem> savedItems = itemRepository.saveAllAndFlush(items);
            return toResponse(saved, savedItems);
        } catch (ObjectOptimisticLockingFailureException exception) {
            throw ErrorCode.EXERCISE_EDIT_CONFLICT.toException();
        }
    }

    @Transactional
    @AdminAudited(action = AdminAuditAction.SKILL_EXERCISE_PUBLISHED, targetId = "#id", targetLabel = "#result.title()")
    public AdminSkillExerciseResponse publish(Long id) {
        SkillExercise draft = findForUpdate(id);
        if (draft.getStatus() != ExerciseStatus.DRAFT) {
            throw ErrorCode.EXERCISE_NOT_EDITABLE.toException();
        }

        List<SkillExerciseItem> items = itemRepository.findAllByExerciseIdOrderByPositionAsc(id);
        requireValid(draft, items, ExerciseContentValidator.Phase.PUBLISH);

        if (draft.getPreviousVersion() != null) {
            SkillExercise previous = findForUpdate(draft.getPreviousVersion().getId());
            if (previous.getStatus() == ExerciseStatus.DRAFT) {
                throw ErrorCode.EXERCISE_NOT_EDITABLE.toException();
            }
            if (previous.getStatus() == ExerciseStatus.PUBLISHED) {
                previous.setStatus(ExerciseStatus.ARCHIVED);
                exerciseRepository.save(previous);
            }
        }

        draft.setStatus(ExerciseStatus.PUBLISHED);
        draft.setPublishedBy(editorAccess.currentUser());
        draft.setPublishedAt(LocalDateTime.now());
        SkillExercise saved = exerciseRepository.saveAndFlush(draft);
        User author = saved.getCreatedBy();
        if (author != null && author.getRole() == Role.TEACHER) {
            notificationOutboxService.enqueue(author.getId(), NotificationType.SYSTEM, "Bài luyện đã được duyệt",
                    "Bài \"" + saved.getTitle() + "\" đã được xuất bản cho học viên.",
                    "exercise-published:" + saved.getId(),
                    NotificationOutboxService.target("SKILL_EXERCISE_MANAGEMENT", "exerciseId", saved.getId()));
        }
        return toResponse(saved, items);
    }

    @Transactional
    @AdminAudited(action = AdminAuditAction.SKILL_EXERCISE_ARCHIVED, targetId = "#id", targetLabel = "#result.title()")
    public AdminSkillExerciseResponse archive(Long id) {
        SkillExercise exercise = findForUpdate(id);
        if (exercise.getStatus() == ExerciseStatus.ARCHIVED) {
            return toResponse(exercise, itemRepository.findAllByExerciseIdOrderByPositionAsc(id));
        }
        if (exercise.getStatus() != ExerciseStatus.PUBLISHED) {
            throw ErrorCode.EXERCISE_NOT_EDITABLE.toException();
        }
        exercise.setStatus(ExerciseStatus.ARCHIVED);
        SkillExercise saved = exerciseRepository.saveAndFlush(exercise);
        return toResponse(saved, itemRepository.findAllByExerciseIdOrderByPositionAsc(id));
    }

    @Transactional
    @AdminAudited(action = AdminAuditAction.SKILL_EXERCISE_DELETED, targetId = "#id")
    public void delete(Long id) {
        SkillExercise exercise = findForUpdate(id);
        editorAccess.requireCanModify(exercise);
        if (exercise.getStatus() != ExerciseStatus.DRAFT) {
            throw ErrorCode.EXERCISE_NOT_EDITABLE.toException();
        }
        queueAudioDeletion(exercise.getAudioUrl());
        exerciseRepository.delete(exercise);
        exerciseRepository.flush();
    }

    private AdminSkillExerciseResponse createSuccessor(
            SkillExercise current,
            SkillExerciseUpsertRequest request) {
        if (exerciseRepository.existsByPreviousVersionId(current.getId())) {
            SkillExercise existing = exerciseRepository.findByPreviousVersionId(current.getId()).orElseThrow();
            throw ErrorCode.EXERCISE_VERSION_ALREADY_EXISTS.toException(Map.of("successorId", existing.getId()));
        }
        if (request.skill() != current.getSkill()) {
            throw invalidContent(
                    "IMMUTABLE_SKILL",
                    "skill",
                    "Không thể đổi kỹ năng khi tạo phiên bản mới của một bài đã xuất bản");
        }
        if (current.getVersion() == Short.MAX_VALUE) {
            throw invalidContent("VERSION_LIMIT", "version", "Bài luyện đã đạt giới hạn phiên bản");
        }

        SkillExercise successor = SkillExercise.builder()
                .contentScope(current.getContentScope())
                .status(ExerciseStatus.DRAFT)
                .version((short) (current.getVersion() + 1))
                .previousVersion(current)
                .origin(current.getOrigin())
                .createdBy(editorAccess.currentUser())
                .build();
        applyEditableFields(successor, request);
        List<SkillExerciseItem> items = toItems(request.items(), successor);
        requireValid(successor, items, ExerciseContentValidator.Phase.DRAFT);

        try {
            return persistNew(successor, items);
        } catch (DataIntegrityViolationException exception) {
            throw ErrorCode.EXERCISE_VERSION_ALREADY_EXISTS.toException();
        }
    }

    private AdminSkillExerciseResponse persistNew(
            SkillExercise exercise,
            List<SkillExerciseItem> items) {
        SkillExercise saved = exerciseRepository.saveAndFlush(exercise);
        items.forEach(item -> item.setExercise(saved));
        List<SkillExerciseItem> savedItems = itemRepository.saveAllAndFlush(items);
        return toResponse(saved, savedItems);
    }

    private void applyEditableFields(
            SkillExercise exercise,
            SkillExerciseUpsertRequest request) {
        if (request.audioUrl() != null || request.audioDurationSeconds() != null) {
            throw invalidContent(
                    "AUDIO_SERVER_MANAGED",
                    "audioUrl/audioDurationSeconds",
                    "Audio bài Nghe do server sinh; client không được tự đặt URL hoặc thời lượng");
        }
        exercise.setSkill(request.skill());
        exercise.setCefrLevel(request.cefrLevel());
        if (request.contentScope() != null) {
            exercise.setContentScope(request.contentScope());
        }
        exercise.setTitle(trimToNull(request.title()));
        exercise.setEstimatedMinutes(request.estimatedMinutes());

        if (request.skill() == PracticeSkill.GRAMMAR) {
            if (request.grammarPointId() == null || request.topicId() != null) {
                throw invalidTarget("Bài Ngữ pháp cần grammarPointId và không nhận topicId");
            }
            GrammarPoint grammarPoint = grammarPointRepository.findByIdAndIsActiveTrue(request.grammarPointId())
                    .orElseThrow(() -> ErrorCode.GRAMMAR_POINT_NOT_FOUND.toException());
            if (grammarPoint.getCefrLevel() != request.cefrLevel()) {
                throw invalidTarget("CEFR của bài phải trùng với CEFR của chủ điểm ngữ pháp");
            }
            exercise.setGrammarPoint(grammarPoint);
            exercise.setTopic(null);
            exercise.setPassage(trimToNull(request.passage()));
            exercise.setTranscript(null);
            exercise.setAudioUrl(null);
            exercise.setAudioDurationSeconds(null);
            return;
        }

        if (request.topicId() == null || request.grammarPointId() != null) {
            throw invalidTarget("Bài Đọc/Nghe cần topicId và không nhận grammarPointId");
        }
        Topic topic = topicRepository.findByIdAndIsActiveTrue(request.topicId())
                .orElseThrow(() -> ErrorCode.TOPIC_NOT_FOUND.toException());
        exercise.setTopic(topic);
        exercise.setGrammarPoint(null);

        if (request.skill() == PracticeSkill.READING) {
            exercise.setPassage(trimToNull(request.passage()));
            exercise.setTranscript(null);
            exercise.setAudioUrl(null);
            exercise.setAudioDurationSeconds(null);
        } else {
            String previousTranscript = exercise.getTranscript();
            String previousAudioUrl = exercise.getAudioUrl();
            String transcript = trimToNull(request.transcript());
            exercise.setPassage(null);
            exercise.setTranscript(transcript);
            if (exercise.getId() == null || !Objects.equals(previousTranscript, transcript)) {
                exercise.setAudioUrl(null);
                exercise.setAudioDurationSeconds(null);
                queueAudioDeletion(previousAudioUrl);
            }
        }
    }

    private List<SkillExerciseItem> toItems(
            List<SkillExerciseItemRequest> requests,
            SkillExercise exercise) {
        if (requests == null) {
            return List.of();
        }
        return requests.stream()
                .map(request -> SkillExerciseItem.builder()
                        .exercise(exercise)
                        .position(request.position())
                        .itemType(request.itemType())
                        .prompt(nullIfJsonNull(request.prompt()))
                        .options(nullIfJsonNull(request.options()))
                        .expectedAnswer(trimToNull(request.expectedAnswer()))
                        .acceptedAnswers(nullIfJsonNull(request.acceptedAnswers()))
                        .explanationVi(trimToNull(request.explanationVi()))
                        .build())
                .toList();
    }

    private void requireValid(
            SkillExercise exercise,
            List<SkillExerciseItem> items,
            ExerciseContentValidator.Phase phase) {
        ExerciseContentValidationResponse result = contentValidator.validate(exercise, items, phase);
        if (!result.valid()) {
            throw ErrorCode.EXERCISE_INVALID_CONTENT.toException(result);
        }
    }

    private void requireMatchingLockVersion(SkillExercise exercise, Long requestedVersion) {
        if (requestedVersion == null || !requestedVersion.equals(exercise.getLockVersion())) {
            throw ErrorCode.EXERCISE_EDIT_CONFLICT.toException();
        }
    }

    private SkillExercise findDetailed(Long id) {
        return exerciseRepository.findDetailedById(id)
                .orElseThrow(() -> ErrorCode.EXERCISE_NOT_FOUND.toException());
    }

    private SkillExercise findForUpdate(Long id) {
        return exerciseRepository.findByIdForUpdate(id)
                .orElseThrow(() -> ErrorCode.EXERCISE_NOT_FOUND.toException());
    }

    private AdminSkillExerciseSummaryResponse toSummary(SkillExercise exercise) {
        return new AdminSkillExerciseSummaryResponse(
                exercise.getId(),
                exercise.getSkill(),
                exercise.getCefrLevel(),
                exercise.getTopic() == null ? null : exercise.getTopic().getId(),
                exercise.getTopic() == null ? null : exercise.getTopic().getNameVi(),
                exercise.getGrammarPoint() == null ? null : exercise.getGrammarPoint().getId(),
                exercise.getGrammarPoint() == null ? null : exercise.getGrammarPoint().getCode(),
                exercise.getTitle(),
                exercise.getEstimatedMinutes(),
                exercise.getStatus(),
                exercise.getVersion(),
                exercise.getPreviousVersion() == null ? null : exercise.getPreviousVersion().getId(),
                exercise.getOrigin(),
                exercise.getCreatedBy() == null ? null : exercise.getCreatedBy().getId(),
                exercise.getPublishedBy() == null ? null : exercise.getPublishedBy().getId(),
                exercise.getPublishedAt(),
                exercise.getCreatedAt(),
                exercise.getUpdatedAt(),
                exercise.getLockVersion(),
                exercise.getContentScope());
    }

    private AdminSkillExerciseResponse toResponse(
            SkillExercise exercise,
            List<SkillExerciseItem> items) {
        List<SkillExerciseItem> sortedItems = items.stream()
                .sorted((left, right) -> Short.compare(left.getPosition(), right.getPosition()))
                .toList();
        ExerciseContentValidationResponse publishValidation = contentValidator.validate(
                exercise,
                sortedItems,
                ExerciseContentValidator.Phase.PUBLISH);
        return new AdminSkillExerciseResponse(
                exercise.getId(),
                exercise.getSkill(),
                exercise.getCefrLevel(),
                exercise.getTopic() == null ? null : exercise.getTopic().getId(),
                exercise.getTopic() == null ? null : exercise.getTopic().getNameVi(),
                exercise.getGrammarPoint() == null ? null : exercise.getGrammarPoint().getId(),
                exercise.getGrammarPoint() == null ? null : exercise.getGrammarPoint().getCode(),
                exercise.getGrammarPoint() == null ? null : exercise.getGrammarPoint().getNameVi(),
                exercise.getTitle(),
                exercise.getPassage(),
                exercise.getTranscript(),
                exercise.getAudioUrl(),
                exercise.getAudioDurationSeconds(),
                exercise.getEstimatedMinutes(),
                exercise.getStatus(),
                exercise.getVersion(),
                exercise.getPreviousVersion() == null ? null : exercise.getPreviousVersion().getId(),
                exercise.getOrigin(),
                toUserBrief(exercise.getCreatedBy()),
                toUserBrief(exercise.getPublishedBy()),
                exercise.getPublishedAt(),
                exercise.getCreatedAt(),
                exercise.getUpdatedAt(),
                exercise.getLockVersion(),
                sortedItems.stream().map(this::toItemResponse).toList(),
                publishValidation,
                exercise.getContentScope());
    }

    private AdminSkillExerciseItemResponse toItemResponse(SkillExerciseItem item) {
        return new AdminSkillExerciseItemResponse(
                item.getId(),
                item.getPosition(),
                item.getItemType(),
                item.getPrompt(),
                item.getOptions(),
                item.getExpectedAnswer(),
                item.getAcceptedAnswers(),
                item.getExplanationVi());
    }

    private AdminSkillExerciseResponse.UserBrief toUserBrief(User user) {
        return user == null ? null : new AdminSkillExerciseResponse.UserBrief(
                user.getId(), user.getEmail(), user.getFullName());
    }

    private RuntimeException invalidTarget(String message) {
        return invalidContent("INVALID_TARGET", "topicId/grammarPointId", message);
    }

    private RuntimeException invalidContent(String code, String field, String message) {
        ExerciseContentIssueResponse issue = new ExerciseContentIssueResponse(code, field, null, message);
        return ErrorCode.EXERCISE_INVALID_CONTENT.toException(
                new ExerciseContentValidationResponse(false, List.of(issue), List.of()));
    }

    private void queueAudioDeletion(String url) {
        if (url != null && !url.isBlank()) {
            storedFileStore.queueDeletionByUrl(url);
        }
    }

    private static String normalizeKeyword(String keyword) {
        return keyword == null || keyword.isBlank() ? null : keyword.trim();
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static JsonNode nullIfJsonNull(JsonNode node) {
        return node == null || node.isNull() || node.isMissingNode() ? null : node;
    }
}
