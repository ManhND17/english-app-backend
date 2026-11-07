package com.example.english_app.dto.request;

import jakarta.validation.constraints.Size;

import com.example.english_app.entity.enums.CefrLevel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import com.example.english_app.entity.enums.ContentScope;

@Data
public class SpeakingScenarioRequest {
    @NotBlank(message = "Không được để trống tiêu đề tiếng Việt")
    private String titleVi;
    
    @NotBlank(message = "Không được để trống tiêu đề tiếng Anh")
    private String titleEn;
    
    @NotBlank(message = "Không được để trống mô tả ngữ cảnh")
    private String contextDescription;
    
    @NotBlank(message = "Không được để trống tên nhân vật AI")
    private String aiRoleName;
    
    @NotBlank
    @Size(max=500)
    private String aiRoleAvatarUrl;
    
    @NotBlank(message = "Không được để trống prompt hệ thống cho AI")
    private String aiSystemPrompt;
    
    @NotBlank(message = "Không được để trống mô tả mục tiêu")
    private String goalDescription;
    
    @NotBlank
    private String hintPhrasesJson;
    
    @NotNull(message = "Không được để trống độ khó CEFR")
    private CefrLevel cefrLevel;
    
    private Short topicId;
    
    private Boolean isActive;
    /** SYSTEM = shared library (default), COURSE = course library. Not sent = unchanged on update. */
    private ContentScope contentScope;
}
