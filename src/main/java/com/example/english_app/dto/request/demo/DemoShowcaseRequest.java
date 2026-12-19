package com.example.english_app.dto.request.demo;

import com.example.english_app.entity.enums.CefrLevel;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** level defaults to A2; readyForFinalTest stops after the first roadmap instead of starting a second one. */
public record DemoShowcaseRequest(
        @NotBlank @Email @Size(max = 150) String email,
        @NotBlank @Size(max = 100) String fullName,
        @NotBlank @Size(min = 8, max = 100) String password,
        CefrLevel level,
        Boolean readyForFinalTest) {
}
