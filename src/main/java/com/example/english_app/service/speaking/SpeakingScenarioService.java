package com.example.english_app.service.speaking;

import com.example.english_app.entity.enums.CefrLevel;

import com.example.english_app.audit.AdminAudited;
import com.example.english_app.entity.enums.AdminAuditAction;
import com.example.english_app.dto.request.SpeakingScenarioRequest;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.SpeakingScenarioResponse;
import com.example.english_app.entity.speaking.SpeakingScenario;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.mapper.SpeakingMapper;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.repository.course.AssignmentRepository;
import com.example.english_app.repository.speaking.SpeakingScenarioRepository;
import com.example.english_app.repository.speaking.SpeakingSessionRepository;
import com.example.english_app.repository.speaking.SpeakingStartRequestRepository;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.service.user.ContentAuthorAccess;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.HashSet;
import java.util.Locale;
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

    @Transactional(readOnly = true)
    public PageResponse<SpeakingScenarioResponse> filterScenarios(Boolean custom, Integer id, String title, Short topicId,
            Boolean isActive, CefrLevel cefrLevel, Pageable pageable) {
        // Learners only see system scenarios here; their own scenarios are under /me/speaking-scenarios.
        boolean customOnly = SpeakingAccess.managesScenarios() && Boolean.TRUE.equals(custom);
        Page<SpeakingScenario> speakingScenarios = speakingScenarioRepository.filterScenarios(customOnly, id, title, topicId,
                !SpeakingAccess.managesScenarios(),
                SpeakingAccess.managesScenarios() ? isActive : Boolean.TRUE, cefrLevel, pageable);
        return PageResponse.of(speakingScenarios.map(this::visibleResponse));
    }

    @Transactional(readOnly = true)
    public SpeakingScenarioResponse getScenarioById(Integer id) {
        SpeakingScenario scenario = (SpeakingAccess.managesScenarios()
                ? speakingScenarioRepository.findById(id)
                : speakingScenarioRepository.findByIdAndOwnerIdIsNull(id))
                .orElseThrow(() -> ErrorCode.SCENARIO_NOT_FOUND.toException());
        if (!SpeakingAccess.managesScenarios()
                && (!Boolean.TRUE.equals(scenario.getIsActive())
                        || (scenario.getTopic() != null && !Boolean.TRUE.equals(scenario.getTopic().getIsActive()))
                        || !courseContentAccess.usable(courseContentAccess.currentStudentId(), scenario.getContentScope(),
                                ModuleType.SPEAKING, scenario.getId().longValue())))
            throw ErrorCode.SCENARIO_NOT_FOUND.toException();
        return visibleResponse(scenario);
    }

    @AdminAudited(action = AdminAuditAction.SPEAKING_SCENARIO_CREATED, targetId = "#result.id", targetLabel = "#result.titleVi", detail = "#result.titleEn")
    public SpeakingScenarioResponse create(SpeakingScenarioRequest request) {
        validate(request);
        Long authorId = authorAccess.currentUser().getId();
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
                .createdById(authorId)
                .build();

        scenario = speakingScenarioRepository.save(scenario);
        return speakingMapper.toScenarioResponse(scenario);
    }

    @AdminAudited(action = AdminAuditAction.SPEAKING_SCENARIO_UPDATED, targetId = "#id", targetLabel = "#result.titleVi", detail = "#result.titleEn")
    public SpeakingScenarioResponse update(Integer id, SpeakingScenarioRequest request) {
        validate(request);
        SpeakingScenario scenario = speakingScenarioRepository.findByIdAndOwnerIdIsNull(id)
                .orElseThrow(() -> ErrorCode.SCENARIO_NOT_FOUND.toException());
        requireMayChange(scenario);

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

        scenario = speakingScenarioRepository.save(scenario);
        return speakingMapper.toScenarioResponse(scenario);
    }

    /**
     * Hard-deletes a system scenario nobody has used yet (admins only, see the controller). Once a session, a start
     * request or a SPEAKING assignment refers to it, deleting would break history or assignments: it fails with
     * SCENARIO_IN_USE and the scenario should be deactivated instead. Learner-created scenarios are deleted by their
     * owner (soft delete); admins can only deactivate them.
     */
    @AdminAudited(action = AdminAuditAction.SPEAKING_SCENARIO_DELETED, targetId = "#id")
    public void delete(Integer id) {
        SpeakingScenario scenario = speakingScenarioRepository.findByIdAndOwnerIdIsNull(id)
                .orElseThrow(() -> ErrorCode.SCENARIO_NOT_FOUND.toException());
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

    /** Teachers change only system scenarios they created; learner scenarios and older ones stay with admins. */
    private void requireMayChange(SpeakingScenario scenario) {
        authorAccess.requireAdminOrAuthor(authorAccess.currentUser(),
                scenario.getOwnerId() == null ? scenario.getCreatedById() : null);
    }

    private SpeakingScenarioResponse visibleResponse(SpeakingScenario scenario) {
        var response = speakingMapper.toScenarioResponse(scenario);
        if (!SpeakingAccess.managesScenarios()) {
            response.setHintPhrases(null);
            response.setAiSystemPrompt(null);
            response.setCreatedById(null);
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
