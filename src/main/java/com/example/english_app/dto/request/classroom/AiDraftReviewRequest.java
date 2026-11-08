package com.example.english_app.dto.request.classroom;

import com.example.english_app.entity.enums.CourseReviewPeriodType;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiDraftReviewRequest {

    @NotNull(message = "Loại kỳ nhận xét không được để trống")
    private CourseReviewPeriodType periodType;

    @NotNull(message = "Số thứ tự kỳ không được để trống")
    private Integer periodIndex;

    /**
     * Optional list of student IDs to draft reviews for. If null or empty, drafts for all active students in the period.
     */
    private List<Long> studentIds;
}
