package com.example.english_app.dto.request.classroom;

import com.example.english_app.entity.enums.LiveAttendanceStatus;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateLiveAttendanceRequest {

    @NotNull(message = "Attendance status is required")
    private LiveAttendanceStatus status;

    private String note;
}
