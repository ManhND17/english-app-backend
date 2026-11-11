package com.example.english_app.dto.response.systemsetting;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

/** {@code version} is 0 while the group uses its defaults; send it back unchanged when saving. */
@Getter
@Builder
public class SystemSettingResponse {
    private String group;
    private JsonNode value;
    private JsonNode defaultValue;
    private boolean customized;
    private int version;
    private Long updatedById;
    private String updatedByName;
    private LocalDateTime updatedAt;
}
