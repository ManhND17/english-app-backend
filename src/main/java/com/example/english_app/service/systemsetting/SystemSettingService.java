package com.example.english_app.service.systemsetting;

import com.example.english_app.config.LeagueProperties;
import com.example.english_app.config.SystemSettingProperties;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.systemsetting.SystemSettingAuditResponse;
import com.example.english_app.dto.response.systemsetting.SystemSettingResponse;
import com.example.english_app.entity.enums.SettingAuditAction;
import com.example.english_app.entity.systemsetting.SystemSetting;
import com.example.english_app.entity.systemsetting.SystemSettingAudit;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.systemsetting.SystemSettingAuditRepository;
import com.example.english_app.repository.systemsetting.SystemSettingRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.systemsetting.config.LeagueConfig;
import com.example.english_app.service.systemsetting.config.SettingValue;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Admin-tunable values of the game formulas. A group with no row uses its default from code, so behavior is
 * unchanged until an admin saves something. Changes apply to XP awarded afterwards; XP already awarded is never recomputed.
 */
@Slf4j
@Service
public class SystemSettingService {

    public record FieldError(String field, String message) {
    }

    private record Cached(SettingValue value, long loadedAtNanos) {
    }

    private final SystemSettingRepository settings;
    private final SystemSettingAuditRepository audits;
    private final UserRepository users;
    private final ObjectMapper objectMapper;
    private final ObjectMapper strictMapper;
    private final Validator validator;
    private final SystemSettingProperties properties;
    private final LeagueProperties leagueProperties;
    private final ObjectProvider<SettingChangeHook> hooks;
    private final Clock clock;
    private final Map<SettingGroup, Cached> cache = new ConcurrentHashMap<>();

    public SystemSettingService(SystemSettingRepository settings, SystemSettingAuditRepository audits,
                                UserRepository users, ObjectMapper objectMapper, Validator validator,
                                SystemSettingProperties properties, LeagueProperties leagueProperties,
                                ObjectProvider<SettingChangeHook> hooks, Clock clock) {
        this.settings = settings;
        this.audits = audits;
        this.users = users;
        this.objectMapper = objectMapper;
        // A misspelled field would otherwise be dropped silently and leave the intended value unchanged.
        this.strictMapper = objectMapper.copy()
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT);
        this.validator = validator;
        this.properties = properties;
        this.leagueProperties = leagueProperties;
        this.hooks = hooks;
        this.clock = clock;
    }

    public SettingGroup requireGroup(String name) {
        return SettingGroup.parse(name).orElseThrow(ErrorCode.SETTING_GROUP_NOT_FOUND::toException);
    }

    /** The league default is the deployment's own {@code league.*} properties, which an environment may override. */
    public SettingValue defaultOf(SettingGroup group) {
        return group == SettingGroup.LEAGUE ? LeagueConfig.from(leagueProperties) : group.defaultValue();
    }

    // Resolved per call: a hook may depend on this service, so it cannot be injected eagerly.
    private void runBeforeChangeHooks(SettingGroup group) {
        hooks.orderedStream().forEach(hook -> hook.beforeChange(group));
    }

    /** The value in effect: what an admin saved, else the default. Cached briefly per instance. */
    public <T extends SettingValue> T get(Class<T> type) {
        SettingGroup group = SettingGroup.of(type);
        long ttlNanos = properties.getCacheTtl().toNanos();
        long now = System.nanoTime();
        Cached cached = cache.get(group);
        if (ttlNanos > 0 && cached != null && now - cached.loadedAtNanos() < ttlNanos) {
            return type.cast(cached.value());
        }
        SettingValue value = settings.findById(group.name())
                .map(row -> readStored(group, row))
                .orElse(defaultOf(group));
        if (ttlNanos > 0) {
            cache.put(group, new Cached(value, now));
        }
        return type.cast(value);
    }

    @Transactional(readOnly = true)
    public List<SystemSettingResponse> list() {
        Map<String, SystemSetting> rows = settings.findAll().stream()
                .collect(Collectors.toMap(SystemSetting::getSettingGroup, row -> row));
        Map<Long, String> names = userNames(rows.values().stream().map(SystemSetting::getUpdatedBy).toList());
        return List.of(SettingGroup.values()).stream()
                .map(group -> toResponse(group, Optional.ofNullable(rows.get(group.name())), names))
                .toList();
    }

    /** {@code expectedVersion} is the version the admin loaded (0 while the group is at its defaults). */
    @Transactional
    public SystemSettingResponse update(SettingGroup group, JsonNode rawValue, int expectedVersion, Long adminId) {
        SettingValue newValue = parseAndValidate(group, rawValue);
        runBeforeChangeHooks(group);

        Optional<SystemSetting> locked = settings.findForUpdate(group.name());
        int currentVersion = locked.map(SystemSetting::getVersion).orElse(0);
        if (currentVersion != expectedVersion) {
            throw ErrorCode.SETTING_VERSION_CONFLICT.toException();
        }
        SettingValue oldValue = locked.map(row -> readStored(group, row)).orElse(defaultOf(group));
        if (Objects.equals(oldValue, newValue)) {
            return toResponse(group, locked, userNames(locked.map(SystemSetting::getUpdatedBy).stream().toList()));
        }

        SystemSetting row = locked.orElseGet(SystemSetting::new);
        LocalDateTime now = LocalDateTime.now(clock);
        row.setSettingGroup(group.name());
        row.setValue(toJson(newValue));
        row.setVersion(currentVersion + 1);
        row.setUpdatedBy(adminId);
        row.setUpdatedAt(now);
        try {
            settings.saveAndFlush(row);
        } catch (DataIntegrityViolationException concurrentFirstSave) {
            throw ErrorCode.SETTING_VERSION_CONFLICT.toException();
        }
        audit(group, SettingAuditAction.UPDATE, oldValue, newValue, adminId, now);
        evictAfterCommit(group);
        return toResponse(group, Optional.of(row), userNames(List.of(adminId)));
    }

    /** Back to the defaults in code. Resetting a group that was never customized does nothing. */
    @Transactional
    public SystemSettingResponse reset(SettingGroup group, Long adminId) {
        runBeforeChangeHooks(group);
        Optional<SystemSetting> locked = settings.findForUpdate(group.name());
        if (locked.isPresent()) {
            SettingValue oldValue = readStored(group, locked.get());
            settings.delete(locked.get());
            audit(group, SettingAuditAction.RESET, oldValue, defaultOf(group), adminId, LocalDateTime.now(clock));
            evictAfterCommit(group);
        }
        return toResponse(group, Optional.empty(), Map.of());
    }

    @Transactional(readOnly = true)
    public PageResponse<SystemSettingAuditResponse> history(SettingGroup group, Pageable pageable) {
        Page<SystemSettingAudit> page = group == null
                ? audits.findAll(pageable)
                : audits.findBySettingGroup(group.name(), pageable);
        Map<Long, String> names = userNames(page.getContent().stream().map(SystemSettingAudit::getChangedBy).toList());
        List<SystemSettingAuditResponse> content = page.getContent().stream()
                .map(audit -> SystemSettingAuditResponse.builder()
                        .id(audit.getId())
                        .group(audit.getSettingGroup())
                        .action(audit.getAction())
                        .oldValue(readTree(audit.getOldValue()))
                        .newValue(readTree(audit.getNewValue()))
                        .changedById(audit.getChangedBy())
                        .changedByName(names.get(audit.getChangedBy()))
                        .changedAt(audit.getChangedAt())
                        .build())
                .toList();
        return PageResponse.of(page, content);
    }

    private SettingValue parseAndValidate(SettingGroup group, JsonNode rawValue) {
        SettingValue value;
        try {
            value = strictMapper.treeToValue(rawValue, group.type());
        } catch (JsonProcessingException | IllegalArgumentException malformed) {
            throw ErrorCode.SETTING_INVALID.toException(
                    List.of(new FieldError("value", "Định dạng giá trị không đúng với nhóm " + group.name())));
        }
        if (value == null) {
            throw ErrorCode.SETTING_INVALID.toException(List.of(new FieldError("value", "Giá trị không được để trống")));
        }
        Set<ConstraintViolation<SettingValue>> violations = validator.validate(value);
        if (!violations.isEmpty()) {
            List<FieldError> errors = violations.stream()
                    .map(v -> new FieldError(v.getPropertyPath().toString(), v.getMessage()))
                    .sorted(Comparator.comparing(FieldError::field).thenComparing(FieldError::message))
                    .toList();
            throw ErrorCode.SETTING_INVALID.toException(errors);
        }
        return value;
    }

    /** A stored value that no longer fits the code (e.g. a field was renamed) falls back to the default rather than failing every request. */
    private SettingValue readStored(SettingGroup group, SystemSetting row) {
        try {
            return strictMapper.readValue(row.getValue(), group.type());
        } catch (JsonProcessingException unreadable) {
            log.error("Stored setting {} is unreadable, using the default", group, unreadable);
            return defaultOf(group);
        }
    }

    private void audit(SettingGroup group, SettingAuditAction action, SettingValue oldValue, SettingValue newValue,
                       Long adminId, LocalDateTime at) {
        SystemSettingAudit audit = new SystemSettingAudit();
        audit.setSettingGroup(group.name());
        audit.setAction(action);
        audit.setOldValue(toJson(oldValue));
        audit.setNewValue(toJson(newValue));
        audit.setChangedBy(adminId);
        audit.setChangedAt(at);
        audits.save(audit);
    }

    // Dropped again after commit: a read between the first drop and the commit would otherwise re-cache the old value.
    private void evictAfterCommit(SettingGroup group) {
        cache.remove(group);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    cache.remove(group);
                }
            });
        }
    }

    private SystemSettingResponse toResponse(SettingGroup group, Optional<SystemSetting> row, Map<Long, String> names) {
        SettingValue value = row.map(r -> readStored(group, r)).orElse(defaultOf(group));
        Long updatedBy = row.map(SystemSetting::getUpdatedBy).orElse(null);
        return SystemSettingResponse.builder()
                .group(group.name())
                .value(objectMapper.valueToTree(value))
                .defaultValue(objectMapper.valueToTree(defaultOf(group)))
                .customized(row.isPresent())
                .version(row.map(SystemSetting::getVersion).orElse(0))
                .updatedById(updatedBy)
                .updatedByName(updatedBy == null ? null : names.get(updatedBy))
                .updatedAt(row.map(SystemSetting::getUpdatedAt).orElse(null))
                .build();
    }

    private Map<Long, String> userNames(Collection<Long> ids) {
        Set<Long> distinct = ids.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (distinct.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> names = new HashMap<>();
        for (User user : users.findAllById(distinct)) {
            names.put(user.getId(), user.getFullName());
        }
        return names;
    }

    private String toJson(SettingValue value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize setting value", e);
        }
    }

    private JsonNode readTree(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot read stored setting value", e);
        }
    }
}
