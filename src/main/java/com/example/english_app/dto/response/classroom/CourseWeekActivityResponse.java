package com.example.english_app.dto.response.classroom;

import com.example.english_app.entity.enums.CourseActivityType;
import com.example.english_app.entity.enums.CourseLiveStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseWeekActivityResponse {
    private Long id;
    private Long weekId;
    private Short dayOfWeek;
    private CourseActivityType activityType;
    private Long refId;
    private List<Long> vocabularyIds;
    private Long grammarPointId;
    private List<Long> materialIds;
    private String title;
    private String note;
    private LocalDateTime customDeadlineAt;
    private LocalTime liveStartsAt;
    private Short liveDurationMinutes;
    private String liveMeetingUrl;
    private String liveRecordingUrl;
    private LocalDateTime exactStartsAt;
    private LocalDateTime exactEndsAt;
    private CourseLiveStatus liveStatus;
    private String rescheduleReason;
    private Long attendanceCount;
    private Boolean userAttended;
    private Short sortOrder;
    private Long assignmentId;
    /** True when the activity has a graded/required assignment attached (additive; also set in teacher views). */
    private Boolean hasAssignment;
    /** Student views only: the deadline that applies to the caller (approved personal extension, else the assignment's). */
    private LocalDateTime effectiveDeadlineAt;
    private Long createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}

