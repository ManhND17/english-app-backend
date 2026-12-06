package com.example.english_app.service.course;

import com.example.english_app.dto.response.StudentStatResponse;
import com.example.english_app.dto.response.UserResponse;
import com.example.english_app.dto.response.course.TeacherStudentProgressResponse;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.roadmap.RoadmapProgressResponse;
import com.example.english_app.entity.adaptive.RoadmapVersion;
import com.example.english_app.repository.adaptive.RoadmapVersionRepository;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.gamification.StudentStat;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.adaptive.learner.LearnerProfileService;
import com.example.english_app.service.adaptive.progress.ProgressHistoryService;
import com.example.english_app.service.adaptive.progress.ProgressSummaryService;
import com.example.english_app.service.adaptive.roadmap.RoadmapDayStatusService;
import com.example.english_app.service.onboarding.OnboardingLifecycleService;
import com.example.english_app.util.StreakCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.function.Supplier;

/**
 * Learner-wide progress of a student for the teachers of their courses, built from the same services that serve
 * the student's own progress screens. Not transactional on purpose: each section runs in its own transaction, so
 * a section the student has no data for yet is left null without rolling back the others.
 */
@Service
@RequiredArgsConstructor
public class TeacherStudentProgressService {

    private final CourseAccessService courseAccessService;
    private final UserRepository userRepository;
    private final StudentStatRepository studentStatRepository;
    private final OnboardingRepository onboardingRepository;
    private final LearnerProfileService learnerProfileService;
    private final ProgressSummaryService progressSummaryService;
    private final ProgressHistoryService progressHistoryService;
    private final OnboardingLifecycleService onboardingLifecycleService;
    private final RoadmapVersionRepository roadmapVersionRepository;
    private final StudentDailyActivityRepository studentDailyActivityRepository;
    private final RoadmapDayStatusService roadmapDayStatusService;

    public TeacherStudentProgressResponse getProgress(Long actorId, Long studentId, String range) {
        courseAccessService.requireStudentViewer(actorId, studentId);
        User student = userRepository.findById(studentId)
                .filter(user -> user.getRole() == Role.STUDENT)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());

        boolean hasRoadmap = onboardingRepository.findByStudentId(studentId)
                .map(onboarding -> onboarding.getRoadmapJson() != null)
                .orElse(false);
        RoadmapProgressResponse roadmap = hasRoadmap ? onboardingLifecycleService.getRoadmapProgress(studentId) : null;

        StudentStat stat = studentStatRepository.findByStudentId(studentId).orElse(null);
        Long minutes = studentDailyActivityRepository.sumTotalStudyMinutesByStudentId(studentId);
        int totalStudyMinutes = minutes == null ? 0 : minutes.intValue();
        StudentStatResponse statResponse = null;
        if (stat != null) {
            statResponse = StudentStatResponse.builder()
                    .totalXp(stat.getTotalXp())
                    .currentStreak(StreakCalculator.activeStreakShort(stat))
                    .longestStreak(stat.getLongestStreak())
                    .streakFreezeCount(stat.getStreakFreezeCount())
                    .lastActivityDate(stat.getLastActivityDate())
                    .totalStudyMinutes(totalStudyMinutes)
                    .updatedAt(stat.getUpdatedAt())
                    .build();
        } else if (totalStudyMinutes > 0) {
            statResponse = StudentStatResponse.builder()
                    .totalXp(0)
                    .currentStreak((short) 0)
                    .longestStreak((short) 0)
                    .streakFreezeCount((short) 0)
                    .totalStudyMinutes(totalStudyMinutes)
                    .build();
        }

        return TeacherStudentProgressResponse.builder()
                .student(UserResponse.builder()
                        .id(student.getId())
                        .email(student.getEmail())
                        .fullName(student.getFullName())
                        .avatarUrl(student.getAvatarUrl())
                        // The admin's learning profile has no course row to take these from.
                        .phone(student.getPhone())
                        .isActive(student.getIsActive())
                        .createdAt(student.getCreatedAt())
                        .build())
                .stats(statResponse)
                .profile(unlessNoPlacement(() -> learnerProfileService.getProfile(studentId)))
                .summary(unlessNoPlacement(() -> progressSummaryService.summary(studentId)))
                .history(progressHistoryService.history(studentId, range))
                .roadmap(roadmap)
                .roadmapDay(roadmap == null ? null : roadmapDayStatusService
                        .current(studentId, roadmap, LocalDate.now(AppTimeZone.ZONE))
                        .orElse(null))
                .roadmapStartedAt(roadmap == null ? null : roadmapVersionRepository
                        .findByStudentIdAndRoadmapVersion(studentId, roadmap.getRoadmapVersion())
                        .map(RoadmapVersion::getGeneratedAt)
                        .orElse(null))
                .build();
    }

    /** Profile and summary need a placement result to exist; before that they are simply absent. */
    private static <T> T unlessNoPlacement(Supplier<T> section) {
        try {
            return section.get();
        } catch (AppException e) {
            if (e.getErrorCode() == ErrorCode.PLACEMENT_TEST_INCOMPLETE) {
                return null;
            }
            throw e;
        }
    }
}
