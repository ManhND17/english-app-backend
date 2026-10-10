package com.example.english_app.dto.request;

import java.util.List;

import com.example.english_app.entity.enums.CefrLevel;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A learner-created speaking scenario. The same shape is returned as the AI suggestion, so the app can save a
 * suggestion as is or after editing it. The AI system prompt is never written by the learner.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CustomScenarioRequest {
    @NotBlank(message = "Không được để trống tiêu đề")
    @Size(min = 3, max = 100, message = "Tiêu đề dài 3–100 ký tự")
    private String title;

    @NotBlank(message = "Không được để trống tình huống")
    @Size(min = 10, max = 500, message = "Tình huống dài 10–500 ký tự")
    private String situation;

    @NotBlank(message = "Không được để trống vai của AI")
    @Size(min = 2, max = 80, message = "Vai của AI dài 2–80 ký tự")
    private String aiRole;

    @Size(max = 300, message = "Tính cách của AI tối đa 300 ký tự")
    private String aiBehavior;

    @NotNull(message = "Cần ít nhất 1 mục tiêu")
    @Size(min = 1, max = 3, message = "Cần 1–3 mục tiêu")
    private List<@NotBlank(message = "Mục tiêu không được để trống")
            @Size(max = 150, message = "Mỗi mục tiêu tối đa 150 ký tự") String> goals;

    /** Optional; defaults to the learner's profile level. */
    private CefrLevel cefrLevel;

    @Size(max = 5, message = "Tối đa 5 câu gợi ý")
    private List<@NotBlank(message = "Câu gợi ý không được để trống")
            @Size(max = 120, message = "Mỗi câu gợi ý tối đa 120 ký tự") String> hints;
}
