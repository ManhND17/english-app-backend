package com.example.english_app.dto.request.roadmap;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** One chosen option index per question, in question order; null leaves a question unanswered. */
@Data
public class RoadmapCheckpointSubmitRequest {

    @NotNull(message = "Danh sách câu trả lời không được để trống")
    @Size(max = 30, message = "Bài kiểm tra có tối đa 30 câu")
    private List<@Min(value = 0, message = "Lựa chọn không hợp lệ")
            @Max(value = 3, message = "Lựa chọn không hợp lệ") Integer> answers;
}
