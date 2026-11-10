package com.example.english_app.dto.request.classroom;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.PlanName;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseRequest {
    @NotBlank(message = "Course name is required")
    private String name;

    @NotNull(message = "Teacher ID is required")
    private Long teacherId;

    private String description;
    
    private CefrLevel cefrTarget;

    /** Lowest plan a student needs to join; default PREMIUM. */
    private PlanName requiredPlan;

    /** Null keeps the current value on update; create falls back to classroom.default-max-students. */
    @Min(value = 1, message = "Sĩ số tối đa phải từ 1 trở lên")
    @Max(value = 500, message = "Sĩ số tối đa không vượt quá 500")
    private Short maxStudents;

    private CourseStatus status;

    private LocalDate enrollmentOpenAt;

    private LocalDate enrollmentCloseAt;
    
    private LocalDate startDate;
    
    private LocalDate endDate;
    
    /** Null keeps the current value on update; a new course is active. */
    private Boolean isActive;

    /** Catalog teaser; null keeps the current value, blank clears it. */
    @Size(max = 300, message = "Mô tả ngắn tối đa 300 ký tự")
    private String shortDescription;

    /** https image URL (from POST /upload-image); null keeps the current value, blank clears it. */
    @Size(max = 500, message = "Đường dẫn ảnh tối đa 500 ký tự")
    @Pattern(regexp = "^$|^https://\\S+$", message = "Ảnh bìa phải là đường dẫn https hợp lệ")
    private String thumbnailUrl;

    /** Null keeps the current value. Turning it off also clears {@code featuredOrder}. */
    private Boolean isFeatured;

    @Min(value = 0, message = "Thứ tự nổi bật phải từ 0 trở lên")
    @Max(value = 999, message = "Thứ tự nổi bật không vượt quá 999")
    private Short featuredOrder;
}
