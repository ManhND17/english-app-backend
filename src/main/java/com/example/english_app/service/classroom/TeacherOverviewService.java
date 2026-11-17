package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.Overview;
import com.example.english_app.service.classroom.TeacherDashboardService.Scope;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * The teacher overview in one request. The teacher's courses and active enrollments are read once and shared by the
 * panels; each panel then runs in its own read-only transaction (a call through the other services' proxies), so a
 * panel that fails is left empty instead of failing the page.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TeacherOverviewService {

    private final TeacherDashboardService dashboardService;
    private final TeacherCourseSummaryService courseSummaryService;

    public Overview overview(Long teacherId, Long courseId, int activityDays, int atRiskLimit, int feedLimit) {
        Scope scope = dashboardService.scope(teacherId, courseId);
        List<String> failed = new ArrayList<>();
        return new Overview(
                section("courses", () -> courseSummaryService.courseSummaries(scope), failed),
                section("activity", () -> dashboardService.submissionActivity(scope, activityDays), failed),
                section("skills", () -> dashboardService.skillSummary(scope), failed),
                section("atRisk", () -> dashboardService.atRiskStudents(scope, atRiskLimit), failed),
                section("recentActivity", () -> dashboardService.recentActivity(scope, feedLimit), failed),
                failed);
    }

    private static <T> List<T> section(String name, Supplier<List<T>> load, List<String> failed) {
        try {
            return load.get();
        } catch (RuntimeException e) {
            log.warn("Teacher overview: section {} failed", name, e);
            failed.add(name);
            return List.of();
        }
    }
}
