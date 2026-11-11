package com.example.english_app.dto.response.systemsetting;

import com.example.english_app.entity.enums.SettingAuditAction;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class SystemSettingAuditResponse {
    private Long id;
    private String group;
    private SettingAuditAction action;
    private JsonNode oldValue;
    private JsonNode newValue;
    private Long changedById;
    private String changedByName;
    private LocalDateTime changedAt;
}
