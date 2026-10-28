package com.example.english_app.service.assessment;

import com.example.english_app.entity.assessment.CourseAssessment;
import com.example.english_app.entity.enums.CefrLevel;

/**
 * End-of-roadmap report (final_assessment_design.md §4, §5). The contract between the final test (Dev A: calls it
 * when a test is submitted or skipped) and the report (Dev B: builds the numbers, ranking, feedback, next roadmap).
 * Both calls run inside the caller's transaction; the unique (student, roadmap version) key makes a second report
 * for the same roadmap fail.
 */
public interface FinalAssessmentService {

    /**
     * Saves the report for a submitted final test as PENDING (numbers, strengths / weaknesses, recommendation) and
     * schedules the feedback to be written after commit.
     */
    CourseAssessment createPending(Long studentId, int roadmapVersion, Long sessionId, SessionScore score);

    /** The student skipped the final test: a READY report without a test, from the current level (spec §3.3). */
    CourseAssessment createSkipped(Long studentId, int roadmapVersion, CefrLevel currentLevel);
}
