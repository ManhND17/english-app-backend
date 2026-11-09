package com.example.english_app.dto.response.classroom;

import com.example.english_app.entity.enums.CourseLeaderboardMetric;
import com.example.english_app.entity.enums.CourseLeaderboardPeriod;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseLeaderboardResponse {
    private Long courseId;
    private String courseName;
    private CourseLeaderboardMetric metric;
    private CourseLeaderboardPeriod period;
    private Long weekId;
    private Short weekNumber;
    private LocalDate periodStartDate;
    private LocalDate periodEndDate;
    private int totalActiveStudents;
    private int totalAssignments;
    private List<CourseLeaderboardEntryResponse> rankings;
}
