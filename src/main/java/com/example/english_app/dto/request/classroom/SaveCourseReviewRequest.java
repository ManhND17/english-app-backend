package com.example.english_app.dto.request.classroom;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SaveCourseReviewRequest {

    @Min(value = 1, message = "Điểm đánh giá phải từ 1 đến 5")
    @Max(value = 5, message = "Điểm đánh giá phải từ 1 đến 5")
    private Integer overallRating;

    private Map<String, Integer> skillRatings;

    @Size(max = 5000, message = "Lời nhận xét không được vượt quá 5000 ký tự")
    private String commentText;

    @Size(max = 500, message = "URL ghi âm nhận xét không hợp lệ")
    private String commentAudioUrl;
}
