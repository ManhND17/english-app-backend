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
public class LiveSessionJoinResponse {
    private Long activityId;
    private String activityTitle;
    private String meetingUrl;
    private LocalDateTime startsAt;
    private LocalDateTime endsAt;
    private LiveAttendanceStatus attendanceStatus;
    private LocalDateTime joinedAt;
    private Integer studyMinutes;
}
