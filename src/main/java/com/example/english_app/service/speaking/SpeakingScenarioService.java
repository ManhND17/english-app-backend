package com.example.english_app.service.speaking;

import com.example.english_app.entity.enums.CefrLevel;

import com.example.english_app.audit.AdminAudited;
import com.example.english_app.entity.enums.AdminAuditAction;
import com.example.english_app.dto.request.SpeakingScenarioRequest;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.SpeakingScenarioResponse;
import com.example.english_app.entity.enums.ScenarioReviewStatus;
import com.example.english_app.entity.speaking.SpeakingScenario;
import com.example.english_app.entity.user.User;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.mapper.SpeakingMapper;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.repository.course.AssignmentRepository;
import com.example.english_app.repository.speaking.SpeakingScenarioRepository;
import com.example.english_app.repository.speaking.SpeakingSessionRepository;
import com.example.english_app.repository.speaking.SpeakingStartRequestRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.service.user.ContentAuthorAccess;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import com.example.english_app.service.course.CourseContentAccess;
import com.example.english_app.entity.enums.ContentScope;

@Service
@RequiredArgsConstructor
@Slf4j
public class SpeakingScenarioService {

    private final SpeakingScenarioRepository speakingScenarioRepository;
    private final SpeakingSessionRepository speakingSessionRepository;
    private final SpeakingStartRequestRepository speakingStartRequestRepository;
    private final AssignmentRepository assignmentRepository;
    private final TopicRepository topicRepository;
    private final SpeakingMapper speakingMapper;
    private final SpeakingJson json;
    private final CourseContentAccess courseContentAccess;
    private final ContentAuthorAccess authorAccess;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public PageResponse<SpeakingScenarioResponse> filterScenarios(Boolean custom, ScenarioReviewStatus reviewStatus,
            Integer id, String title, Short topicId, Boolean isActive, CefrLevel cefrLevel, Pageable pageable) {
        Page<SpeakingScenario> page;
        if (!SpeakingAccess.managesScenarios()) {
            // Learners only see published system scenarios here; their own ones are under /me/speaking-scenarios.
            page = speakingScenarioRepository.filterScenarios(false, id, title, topicId, true, Boolean.TRUE, cefrLevel,
                    ScenarioReviewStatus.APPROVED, null, pageable);
        } else {
            User actor = authorAccess.currentUser();
            boolean admin = ContentAuthorAccess.isAdmin(actor);
            // Learner-created scenarios are reviewed by admins only.
            page = speakingScenarioRepository.filterScenarios(admin && Boolean.TRUE.equals(custom), id, title, topicId,
                    false, isActive, cefrLevel, reviewStatus, admin ? null : actor.getId(), pageable);
        }
        Map<Long, String> authors = authorNames(page.getContent());
        return PageResponse.of(page.map(scenario -> visibleResponse(scenario, authors)));
    }

    @Transactional(readOnly = true)
    public SpeakingScenarioResponse getScenarioById(Integer id) {
        if (SpeakingAccess.managesScenarios()) {
            User actor = authorAccess.currentUser();
            boolean admin = ContentAuthorAccess.isAdmin(actor);
            SpeakingScenario scenario = (admin
                    ? speakingScenarioRepository.findById(id)
                    : speakingScenarioRepository.findByIdAndOwnerIdIsNull(id))
                    .filter(s -> admin || s.isApproved() || Objects.equals(s.getCreatedById(), actor.getId()))
                    .orElseThrow(() -> ErrorCode.SCENARIO_NOT_FOUND.toException());
            return visibleResponse(scenario, authorNames(List.of(scenario)));
        }
        SpeakingScenario scenario = speakingScenarioRepository.findByIdAndOwnerIdIsNull(id)
                .orElseThrow(() -> ErrorCode.SCENARIO_NOT_FOUND.toException());
        if (!scenario.isApproved()
                || !Boolean.TRUE.equals(scenario.getIsActive())
                        || (scenario.getTopic() != null && !Boolean.TRUE.equals(scenario.getTopic().getIsActive()))
                        || !courseContentAccess.usable(courseContentAccess.currentStudentId(), scenario.getContentScope(),
                                ModuleType.SPEAKING, scenario.getId().longValue()))
            throw ErrorCode.SCENARIO_NOT_FOUND.toException();
        return visibleResponse(scenario, Map.of());
    }

    @AdminAudited(action = AdminAuditAction.SPEAKING_SCENARIO_CREATED, targetId = "#result.id", targetLabel = "#result.titleVi", detail = "#result.titleEn")
    public SpeakingScenarioResponse create(SpeakingScenarioRequest request) {
        validate(request);
        User author = authorAccess.currentUser();
        if (speakingScenarioRepository.existsByTitleViAndOwnerIdIsNull(request.getTitleVi())
                || speakingScenarioRepository.existsByTitleEnAndOwnerIdIsNull(request.getTitleEn())) {
            throw ErrorCode.SCENARIO_ALREADY_EXISTS.toException();
        }

        Topic topic = null;
        if (request.getTopicId() != null) {
            topic = topicRepository.findById(request.getTopicId())
                    .orElseThrow(() -> ErrorCode.TOPIC_NOT_FOUND.toException());
        }

        SpeakingScenario scenario = SpeakingScenario.builder()
                .titleVi(request.getTitleVi())
                .titleEn(request.getTitleEn())
                .contextDescription(request.getContextDescription())
                .aiRoleName(request.getAiRoleName())
                .aiRoleAvatarUrl(request.getAiRoleAvatarUrl())
                .aiSystemPrompt(request.getAiSystemPrompt())
                .goalDescription(request.getGoalDescription())
                .hintPhrasesJson(request.getHintPhrasesJson())
                .cefrLevel(request.getCefrLevel())
                .topic(topic)
                .isActive(request.getIsActive() != null ? request.getIsActive() : true)
                .contentScope(request.getContentScope() != null ? request.getContentScope() : ContentScope.SYSTEM)
                .createdById(author.getId())
                .build();
        if (ContentAuthorAccess.isAdmin(author)) {
            markReviewed(scenario, ScenarioReviewStatus.APPROVED, null, author);
        } else {
            scenario.setReviewStatus(ScenarioReviewStatus.PENDING);
        }

        scenario = speakingScenarioRepository.save(scenario);
        return managerResponse(scenario);
    }

    @AdminAudited(action = AdminAuditAction.SPEAKING_SCENARIO_UPDATED, targetId = "#id", targetLabel = "#result.titleVi", detail = "#result.titleEn")
    public SpeakingScenarioResponse update(Integer id, SpeakingScenarioRequest request) {
        validate(request);
        SpeakingScenario scenario = speakingScenarioRepository.findByIdAndOwnerIdIsNull(id)
                .orElseThrow(() -> ErrorCode.SCENARIO_NOT_FOUND.toException());
        User actor = requireMayChange(scenario);

        if (speakingScenarioRepository.existsByTitleViAndIdNotAndOwnerIdIsNull(request.getTitleVi(), id)
                || speakingScenarioRepository.existsByTitleEnAndIdNotAndOwnerIdIsNull(request.getTitleEn(), id)) {
            throw ErrorCode.SCENARIO_ALREADY_EXISTS.toException();
        }

        Topic topic = null;
        if (request.getTopicId() != null) {
            topic = topicRepository.findById(request.getTopicId())
                    .orElseThrow(() -> ErrorCode.TOPIC_NOT_FOUND.toException());
        }

        scenario.setTitleEn(request.getTitleEn());
        scenario.setTitleVi(request.getTitleVi());
        scenario.setContextDescription(request.getContextDescription());
        scenario.setAiRoleName(request.getAiRoleName());
        scenario.setAiRoleAvatarUrl(request.getAiRoleAvatarUrl());
        scenario.setAiSystemPrompt(request.getAiSystemPrompt());
        scenario.setGoalDescription(request.getGoalDescription());
        scenario.setHintPhrasesJson(request.getHintPhrasesJson());
        scenario.setCefrLevel(request.getCefrLevel());
        scenario.setTopic(topic);
        if (request.getIsActive() != null) {
            scenario.setIsActive(request.getIsActive());
        }
        if (request.getContentScope() != null) {
            scenario.setContentScope(request.getContentScope());
        }
        // A teacher's edit is unreviewed content again, so learners stop seeing it until an admin approves it.
        if (!ContentAuthorAccess.isAdmin(actor)) {
            scenario.setReviewStatus(ScenarioReviewStatus.PENDING);
            scenario.setReviewNote(null);
            scenario.setReviewedById(null);
            scenario.setReviewedAt(null);
        }

        scenario = speakingScenarioRepository.save(scenario);
        return managerResponse(scenario);
    }

    /**
     * Hard-deletes a system scenario nobody has used yet (admins, or the teacher who wrote it). Once a session, a start
     * request or a SPEAKING assignment refers to it, deleting would break history or assignments: it fails with
     * SCENARIO_IN_USE and the scenario should be deactivated instead. Learner-created scenarios are deleted by their
     * owner (soft delete); admins can only deactivate them.
     */
    @AdminAudited(action = AdminAuditAction.SPEAKING_SCENARIO_DELETED, targetId = "#id")
    public void delete(Integer id) {
        SpeakingScenario scenario = speakingScenarioRepository.findByIdAndOwnerIdIsNull(id)
                .orElseThrow(() -> ErrorCode.SCENARIO_NOT_FOUND.toException());
        requireMayChange(scenario);
        if (speakingSessionRepository.existsByScenarioId(id)
                || speakingStartRequestRepository.existsByScenarioId(id)
                || assignmentRepository.existsByModuleTypeAndRefId(ModuleType.SPEAKING, id.longValue())) {
            throw ErrorCode.SCENARIO_IN_USE.toException();
        }
        speakingScenarioRepository.delete(scenario);
    }

    public void activate(Integer id) {
        SpeakingScenario scenario = speakingScenarioRepository.findById(id)
                .orElseThrow(() -> ErrorCode.SCENARIO_NOT_FOUND.toException());
        requireMayChange(scenario);
        scenario.setIsActive(true);
        speakingScenarioRepository.save(scenario);
    }

    public void deactivate(Integer id) {
        SpeakingScenario scenario = speakingScenarioRepository.findById(id)
                .orElseThrow(() -> ErrorCode.SCENARIO_NOT_FOUND.toException());
        requireMayChange(scenario);
        scenario.setIsActive(false);
        speakingScenarioRepository.save(scenario);
    }

    @AdminAudited(action = AdminAuditAction.SPEAKING_SCENARIO_APPROVED, targetId = "#id", targetLabel = "#result.titleVi")
    public SpeakingScenarioResponse approve(Integer id) {
        return review(id, ScenarioReviewStatus.APPROVED, null);
    }

    @AdminAudited(action = AdminAuditAction.SPEAKING_SCENARIO_REJECTED, targetId = "#id", targetLabel = "#result.titleVi", detail = "#note")
    public SpeakingScenarioResponse reject(Integer id, String note) {
        return review(id, ScenarioReviewStatus.REJECTED, note.strip());
    }

    private SpeakingScenarioResponse review(Integer id, ScenarioReviewStatus status, String note) {
        SpeakingScenario scenario = speakingScenarioRepository.findByIdAndOwnerIdIsNull(id)
                .orElseThrow(() -> ErrorCode.SCENARIO_NOT_FOUND.toException());
        markReviewed(scenario, status, note, authorAccess.currentUser());
        return managerResponse(speakingScenarioRepository.save(scenario));
    }

    private static void markReviewed(SpeakingScenario scenario, ScenarioReviewStatus status, String note, User reviewer) {
        scenario.setReviewStatus(status);
        scenario.setReviewNote(note);
        scenario.setReviewedById(reviewer.getId());
        scenario.setReviewedAt(LocalDateTime.now());
    }

    /** Teachers change only system scenarios they created; learner scenarios and older ones stay with admins. */
    private User requireMayChange(SpeakingScenario scenario) {
        User actor = authorAccess.currentUser();
        authorAccess.requireAdminOrAuthor(actor, scenario.getOwnerId() == null ? scenario.getCreatedById() : null);
        return actor;
    }

    private SpeakingScenarioResponse managerResponse(SpeakingScenario scenario) {
        return visibleResponse(scenario, authorNames(List.of(scenario)));
    }

    private Map<Long, String> authorNames(Collection<SpeakingScenario> scenarios) {
        if (!SpeakingAccess.managesScenarios()) return Map.of();
        var ids = scenarios.stream().map(SpeakingScenario::getCreatedById).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) return Map.of();
        return userRepository.findAllById(ids).stream()
                .filter(user -> user.getFullName() != null)
                .collect(Collectors.toMap(User::getId, User::getFullName));
    }

    private SpeakingScenarioResponse visibleResponse(SpeakingScenario scenario, Map<Long, String> authors) {
        var response = speakingMapper.toScenarioResponse(scenario);
        if (!SpeakingAccess.managesScenarios()) {
            response.setHintPhrases(null);
            response.setAiSystemPrompt(null);
            response.setCreatedById(null);
            response.setReviewStatus(null);
            response.setReviewNote(null);
        } else if (scenario.getCreatedById() != null) {
            response.setCreatedByName(authors.get(scenario.getCreatedById()));
        }
        return response;
    }

    private void validate(SpeakingScenarioRequest request) {
        try {
            var hints = json.read(request.getHintPhrasesJson());
            if (!hints.isArray() || hints.size() < 3 || hints.size() > 5)
                throw ErrorCode.INVALID_REQUEST.toException();
            var uniqueHints = new HashSet<String>();
            for (var hint : hints) {
                if (!hint.isTextual() || hint.asText().isBlank() || hint.asText().length() > 250
                        || !uniqueHints.add(hint.asText().strip().toLowerCase(Locale.ROOT)))
                    throw ErrorCode.INVALID_REQUEST.toException();
            }
            if (request.getContextDescription().length() > 2000
                    || request.getAiRoleName().length() > 200
                    || request.getAiSystemPrompt().length() > 8000
                    || request.getGoalDescription().length() > 2000)
                throw ErrorCode.INVALID_REQUEST.toException();
        } catch (IllegalArgumentException e) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }
    }
}
