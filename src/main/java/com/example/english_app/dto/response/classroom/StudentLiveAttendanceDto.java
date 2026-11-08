package com.example.english_app.dto.response.classroom;

import com.example.english_app.entity.enums.LiveAttendanceStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StudentLiveAttendanceDto {
    private Long studentId;
    private String studentName;
    private String email;
    private String avatarUrl;
    private LiveAttendanceStatus status;
    private LocalDateTime joinedAt;
    private Integer studyMinutes;
    private String note;
}
