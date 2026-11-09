package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.classroom.CourseLeaderboardEntryResponse;
import com.example.english_app.dto.response.classroom.CourseLeaderboardResponse;
import com.example.english_app.entity.classroom.*;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.entity.enums.CourseLeaderboardPeriod;
import com.example.english_app.entity.enums.CourseWeekStatus;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.classroom.*;
import com.example.english_app.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CourseLeaderboardService {

    private final CourseRepository courseRepository;
    private final CourseStudentRepository courseStudentRepository;
    private final CourseWeekRepository courseWeekRepository;
    private final CourseWeekActivityRepository courseWeekActivityRepository;
    private final AssignmentRepository assignmentRepository;
    private final AssignmentSubmissionRepository assignmentSubmissionRepository;
    private final StudentDailyActivityRepository studentDailyActivityRepository;
    private final CourseAccessService courseAccessService;
    private final UserRepository userRepository;

    @Value("${classroom.leaderboard.show-names:true}")
    private boolean showNames = true;

    @Transactional(readOnly = true)
    public CourseLeaderboardResponse getLeaderboard(
            Long courseId,
            CourseLeaderboardPeriod period,
            Long requestedWeekId,
            Long viewerId) {

        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());

        // Check view access: active students, teachers/admins, or alumni viewers if course ENDED
        boolean isStaff = false;
        if (viewerId != null) {
            courseAccessService.requireCourseViewer(viewerId, course);
            isStaff = userRepository.findById(viewerId)
                    .map(u -> u.getRole() == Role.ADMIN || (course.getTeacher() != null && course.getTeacher().getId().equals(viewerId)))
                    .orElse(false);
        }

        if (period == null) {
            period = CourseLeaderboardPeriod.COURSE;
        }

        List<CourseStudent> activeStudents = courseStudentRepository
                .findByCourseIdAndStatus(courseId, ClassStudentStatus.ACTIVE);
        if (activeStudents.isEmpty()) {
            return CourseLeaderboardResponse.builder()
                    .courseId(courseId)
                    .courseName(course.getName())
                    .period(period)
                    .totalActiveStudents(0)
                    .totalAssignments(0)
                    .rankings(List.of())
                    .build();
        }

        List<Long> studentIds = activeStudents.stream().map(cs -> cs.getStudent().getId()).toList();

        // Determine period boundaries & relevant assignments
        LocalDate startDate;
        LocalDate endDate;
        List<Assignment> relevantAssignments;
        CourseWeek targetWeek = null;

        if (period == CourseLeaderboardPeriod.WEEK) {
            if (requestedWeekId != null) {
                targetWeek = courseWeekRepository.findById(requestedWeekId)
                        .filter(w -> w.getCourse().getId().equals(courseId))
                        .orElse(null);
            }
            if (targetWeek == null) {
                LocalDate today = LocalDate.now();
                List<CourseWeek> weeks = courseWeekRepository.findByCourseIdOrderByWeekNumberAsc(courseId);
                targetWeek = weeks.stream()
                        .filter(w -> !today.isBefore(w.getStartDate()) && !today.isAfter(w.getStartDate().plusDays(6)))
                        .findFirst()
                        .orElse(weeks.stream()
                                .filter(w -> w.getStatus() == CourseWeekStatus.PUBLISHED)
                                .reduce((first, second) -> second)
                                .orElse(weeks.isEmpty() ? null : weeks.get(0)));
            }

            if (targetWeek != null) {
                startDate = targetWeek.getStartDate();
                endDate = targetWeek.getStartDate().plusDays(6);
                List<CourseWeekActivity> activities = courseWeekActivityRepository
                        .findByWeekIdOrderByDayOfWeekAscSortOrderAsc(targetWeek.getId());
                Set<Long> assignmentIds = activities.stream()
                        .map(CourseWeekActivity::getAssignment)
                        .filter(Objects::nonNull)
                        .map(Assignment::getId)
                        .collect(Collectors.toSet());
                relevantAssignments = assignmentRepository.findAllByCourseId(courseId).stream()
                        .filter(a -> assignmentIds.contains(a.getId()))
                        .toList();
            } else {
                startDate = course.getStartDate() != null ? course.getStartDate() : LocalDate.now();
                endDate = startDate.plusDays(6);
                relevantAssignments = List.of();
            }
        } else {
            // Period COURSE
            startDate = course.getStartDate() != null ? course.getStartDate() : LocalDate.now().minusWeeks(4);
            endDate = course.getEndDate() != null ? course.getEndDate() : LocalDate.now().plusWeeks(8);

            List<CourseWeek> publishedWeeks = courseWeekRepository.findByCourseIdOrderByWeekNumberAsc(courseId).stream()
                    .filter(w -> w.getStatus() == CourseWeekStatus.PUBLISHED)
                    .toList();
            Set<Long> publishedWeekIds = publishedWeeks.stream().map(CourseWeek::getId).collect(Collectors.toSet());
            List<CourseWeekActivity> activities = publishedWeekIds.isEmpty() ? List.of() :
                    courseWeekActivityRepository.findByWeekIdInOrderByDayOfWeekAscSortOrderAscIdAsc(new ArrayList<>(publishedWeekIds));
            Set<Long> assignmentIds = activities.stream()
                    .map(CourseWeekActivity::getAssignment)
                    .filter(Objects::nonNull)
                    .map(Assignment::getId)
                    .collect(Collectors.toSet());
            relevantAssignments = assignmentRepository.findAllByCourseId(courseId).stream()
                    .filter(a -> assignmentIds.contains(a.getId()))
                    .toList();
        }

        int totalAssignments = relevantAssignments.size();
        Set<Long> assignmentIds = relevantAssignments.stream().map(Assignment::getId).collect(Collectors.toSet());

        // Query submissions
        List<AssignmentSubmission> submissions = assignmentIds.isEmpty() ? List.of() :
                assignmentSubmissionRepository.findByAssignmentIdIn(assignmentIds);

        Map<Long, List<AssignmentSubmission>> subsByStudent = submissions.stream()
                .collect(Collectors.groupingBy(s -> s.getStudent().getId()));

        // Query study minutes in period
        List<StudentDailyActivityRepository.StudentStudyMinutesProjection> studyMinutesProjections =
                studentDailyActivityRepository.sumStudyMinutesByStudentIdInBetween(studentIds, startDate, endDate);
        Map<Long, Long> studyMinutesMap = studyMinutesProjections.stream()
                .collect(Collectors.toMap(
                        StudentDailyActivityRepository.StudentStudyMinutesProjection::getStudentId,
                        p -> p.getTotalStudyMinutes() != null ? p.getTotalStudyMinutes() : 0L,
                        (a, b) -> a));

        // Build raw entry objects
        List<CourseLeaderboardEntryResponse> entries = new ArrayList<>();
        long maxStudyMinutes = 0;

        for (CourseStudent cs : activeStudents) {
            Long studentId = cs.getStudent().getId();
            User student = cs.getStudent();
            List<AssignmentSubmission> studentSubs = subsByStudent.getOrDefault(studentId, List.of());

            int submittedCount = (int) studentSubs.stream()
                    .filter(s -> s.getStatus() != null)
                    .count();

            double totalScore = studentSubs.stream()
                    .filter(s -> s.getStatus() != null)
                    .mapToDouble(s -> s.getScore() != null ? s.getScore().doubleValue()
                            : (s.getAutoScore() != null ? s.getAutoScore().doubleValue() : 0.0))
                    .sum();

            double averageScore = submittedCount > 0
                    ? round(totalScore / submittedCount, 1)
                    : 0.0;

            LocalDate studentJoinedDate = cs.getJoinedAt() != null ? cs.getJoinedAt().toLocalDate() : null;
            LocalDate effectiveStartDate;
            if (studentJoinedDate == null) {
                effectiveStartDate = course.getStartDate();
            } else {
                int dow = studentJoinedDate.getDayOfWeek().getValue();
                // If joined Friday..Sunday, official required assignments start next Monday (day 8 - dow)
                effectiveStartDate = dow >= 5 ? studentJoinedDate.plusDays(8 - dow) : studentJoinedDate;
            }

            int studentRequiredAssignments = (int) relevantAssignments.stream()
                    .filter(a -> {
                        if (effectiveStartDate == null || a.getAvailableFrom() == null) return true;
                        return !a.getAvailableFrom().toLocalDate().isBefore(effectiveStartDate);
                    })
                    .count();

            int studentTotalAssignments = period == CourseLeaderboardPeriod.WEEK
                    ? totalAssignments
                    : (studentRequiredAssignments > 0 ? studentRequiredAssignments : totalAssignments);
            int effectiveDenominator = Math.max(submittedCount, studentTotalAssignments);

            double completionRate = effectiveDenominator > 0
                    ? round(((double) submittedCount / effectiveDenominator) * 100.0, 1)
                    : 0.0;
            completionRate = Math.min(100.0, completionRate);

            double leaderboardScore = effectiveDenominator > 0
                    ? round(averageScore * Math.min(1.0, ((double) submittedCount / effectiveDenominator)), 2)
                    : averageScore;

            long studyMinutes = studyMinutesMap.getOrDefault(studentId, 0L);
            if (studyMinutes > maxStudyMinutes) {
                maxStudyMinutes = studyMinutes;
            }

            LocalDateTime lastSubmittedAt = studentSubs.stream()
                    .map(AssignmentSubmission::getSubmittedAt)
                    .filter(Objects::nonNull)
                    .max(LocalDateTime::compareTo)
                    .orElse(null);

            boolean isCurrentViewer = viewerId != null && viewerId.equals(studentId);

            String displayName;
            String email;
            String avatarUrl;

            // Anonymization check: teachers and admins always see full student names
            if (!showNames && viewerId != null && !isCurrentViewer && !isStaff) {
                displayName = maskName(student.getFullName());
                email = null;
                avatarUrl = null;
            } else {
                displayName = student.getFullName() != null ? student.getFullName() : student.getEmail();
                email = isStaff ? student.getEmail() : null;
                avatarUrl = student.getAvatarUrl();
            }

            entries.add(CourseLeaderboardEntryResponse.builder()
                    .studentId(studentId)
                    .displayName(displayName)
                    .email(email)
                    .avatarUrl(avatarUrl)
                    .submittedCount(submittedCount)
                    .totalAssignments(studentTotalAssignments)
                    .completionRate(completionRate)
                    .averageScore(averageScore)
                    .leaderboardScore(leaderboardScore)
                    .studyMinutes(studyMinutes)
                    .lastSubmittedAt(lastSubmittedAt)
                    .isCurrentViewer(isCurrentViewer)
                    .build());
        }

        // Multi-tier Sorting:
        // 1. submittedCount DESC
        // 2. averageScore DESC
        // 3. studyMinutes DESC
        // 4. lastSubmittedAt ASC (earlier is better, nulls last)
        Comparator<CourseLeaderboardEntryResponse> comparator = Comparator
                .comparingInt(CourseLeaderboardEntryResponse::getSubmittedCount).reversed()
                .thenComparing(Comparator.comparingDouble(CourseLeaderboardEntryResponse::getAverageScore).reversed())
                .thenComparing(Comparator.comparingLong(CourseLeaderboardEntryResponse::getStudyMinutes).reversed())
                .thenComparing(CourseLeaderboardEntryResponse::getLastSubmittedAt, Comparator.nullsLast(Comparator.naturalOrder()));

        entries.sort(comparator);

        // Assign rank & badges
        for (int i = 0; i < entries.size(); i++) {
            CourseLeaderboardEntryResponse entry = entries.get(i);
            // Competition ranking (1, 2, 2, 4): equal standings share a rank so badges never depend on sort order.
            boolean tiedWithPrevious = i > 0 && hasSameStanding(entries.get(i - 1), entry);
            int rank = tiedWithPrevious ? entries.get(i - 1).getRank() : i + 1;
            entry.setRank(rank);

            if (rank == 1 && entry.getSubmittedCount() > 0) {
                entry.setBadge("THỦ KHOA");
            } else if (rank == 2 && entry.getSubmittedCount() > 0) {
                entry.setBadge("Á KHOA 1");
            } else if (rank == 3 && entry.getSubmittedCount() > 0) {
                entry.setBadge("Á KHOA 2");
            } else if (maxStudyMinutes > 0 && entry.getStudyMinutes() == maxStudyMinutes) {
                entry.setBadge("CHĂM CHỈ");
            } else if (entry.getCompletionRate() >= 100.0) {
                entry.setBadge("HOÀN THÀNH");
            }
        }

        return CourseLeaderboardResponse.builder()
                .courseId(courseId)
                .courseName(course.getName())
                .period(period)
                .weekId(targetWeek != null ? targetWeek.getId() : null)
                .weekNumber(targetWeek != null ? targetWeek.getWeekNumber() : null)
                .periodStartDate(startDate)
                .periodEndDate(endDate)
                .totalActiveStudents(activeStudents.size())
                .totalAssignments(totalAssignments)
                .rankings(entries)
                .build();
    }

    private static boolean hasSameStanding(CourseLeaderboardEntryResponse a, CourseLeaderboardEntryResponse b) {
        return a.getSubmittedCount() == b.getSubmittedCount()
                && Double.compare(a.getAverageScore(), b.getAverageScore()) == 0
                && a.getStudyMinutes() == b.getStudyMinutes()
                && Objects.equals(a.getLastSubmittedAt(), b.getLastSubmittedAt());
    }

    private static double round(double value, int places) {
        if (Double.isNaN(value) || Double.isInfinite(value)) return 0.0;
        return BigDecimal.valueOf(value).setScale(places, RoundingMode.HALF_UP).doubleValue();
    }

    private static String maskName(String fullName) {
        if (fullName == null || fullName.isBlank()) return "Học viên";
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length <= 1) return parts[0];
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length - 1; i++) {
            sb.append(parts[i].charAt(0)).append(". ");
        }
        sb.append(parts[parts.length - 1]);
        return sb.toString();
    }
}
