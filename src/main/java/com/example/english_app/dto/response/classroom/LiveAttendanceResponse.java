package com.example.english_app.dto.response.classroom;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LiveAttendanceResponse {
    private Long activityId;
    private String activityTitle;
    private LocalDateTime exactStartsAt;
    private LocalDateTime exactEndsAt;
    private int totalStudents;
    private int attendedCount;
    private int lateCount;
    private int absentCount;
    private List<StudentLiveAttendanceDto> students;
}
