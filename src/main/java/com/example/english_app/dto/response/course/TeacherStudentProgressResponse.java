package com.example.english_app.dto.response.course;

import com.example.english_app.dto.response.StudentStatResponse;
import com.example.english_app.dto.response.UserResponse;
import com.example.english_app.dto.response.adaptive.LearnerProfileResponse;
import com.example.english_app.dto.response.adaptive.ProgressHistoryResponse;
import com.example.english_app.dto.response.adaptive.ProgressSummaryResponse;
import com.example.english_app.dto.response.roadmap.RoadmapDayStatus;
import com.example.english_app.dto.response.roadmap.RoadmapProgressResponse;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Learner-wide progress of a student for a teacher of one of their courses. Never carries assignments or grades,
 * which stay visible per course only. Sections are null until the student has the data (no placement, no roadmap).
 */
@Data
@Builder
public class TeacherStudentProgressResponse {
    private UserResponse student;
    /** XP, streak, total study minutes; null before the first activity. */
    private StudentStatResponse stats;
    /** CEFR and skill mastery; null before placement. */
    private LearnerProfileResponse profile;
    /** Today, live streak, focus skills, 7-day changes; null before placement. */
    private ProgressSummaryResponse summary;
    /** Day-by-day progress for charts. */
    private ProgressHistoryResponse history;
    /** Roadmap module completion; null until the roadmap is generated. */
    private RoadmapProgressResponse roadmap;
    /** The roadmap day the student is on and for how long; null without a current day. */
    private RoadmapDayStatus roadmapDay;
    /** When the current roadmap was generated: its week 1 starts that day; null without a roadmap. */
    private LocalDateTime roadmapStartedAt;
}
