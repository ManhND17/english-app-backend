package com.example.english_app.dto.response.classroom;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApplyLiveScheduleResponse {
    private int appliedCount;
    private int skippedCount;
    private List<String> messages;
    private List<CourseWeekActivityResponse> createdActivities;
}
