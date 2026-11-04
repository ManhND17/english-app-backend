package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.ActivityDay;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.ActivityType;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.AtRiskReason;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.AtRiskStudent;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.CourseSummary;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.RecentActivity;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.ScoreBucket;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.ScoreDistribution;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.SkillSummary;
import com.example.english_app.entity.adaptive.StudentDailyActivity;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.classroom.TeachingMaterial;
import com.example.english_app.entity.enums.AssignmentSubmissionStatus;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository.LastActiveDay;
import com.example.english_app.repository.assessment.CourseAssessmentRepository;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository.GradedScore;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository.LateSubmission;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository.SubmissionEvent;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository.Submitter;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.classroom.TeachingMaterialRepository;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import com.example.english_app.mapper.ClassroomMapper;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository.SubmissionStatusCount;
import com.example.english_app.repository.classroom.CourseStudentRepository.CourseStudentCount;
import com.example.english_app.service.subscription.PlanAccessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeacherDashboardServiceTest {

    private static final long TEACHER = 9L;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 30, 10, 0);

    private final CourseRepository courses = mock(CourseRepository.class);
    private final CourseStudentRepository enrollments = mock(CourseStudentRepository.class);
    private final AssignmentRepository assignments = mock(AssignmentRepository.class);
    private final AssignmentSubmissionRepository submissions = mock(AssignmentSubmissionRepository.class);
    private final StudentDailyActivityRepository dailyActivity = mock(StudentDailyActivityRepository.class);
    private final TeachingMaterialRepository materials = mock(TeachingMaterialRepository.class);
    private final CourseAssessmentRepository assessments = mock(CourseAssessmentRepository.class);
    private final StudentVocabularyProgressRepository vocabulary = mock(StudentVocabularyProgressRepository.class);
    private final PronunciationPracticeLogRepository pronunciation = mock(PronunciationPracticeLogRepository.class);
    private final PlanAccessService plans = mock(PlanAccessService.class);
    private final ClassroomMapper classroomMapper = new ClassroomMapper();
    private final TeacherDashboardService service = new TeacherDashboardService(courses, enrollments, assignments,
            submissions, dailyActivity, materials, assessments, vocabulary, pronunciation, plans, classroomMapper);

    private Course course;

    @BeforeEach
    void setUp() {
        course = Course.builder().id(1L).name("IELTS 5.0").requiredPlan(PlanName.BASIC).build();
        when(courses.findByTeacherIdOrderByIdAsc(TEACHER)).thenReturn(List.of(course));
    }

    @Test
    void aTeacherWithoutCoursesGetsZeroDaysAndEmptyLists() {
        when(courses.findByTeacherIdOrderByIdAsc(TEACHER)).thenReturn(List.of());

        List<ActivityDay> days = service.submissionActivity(TEACHER, 7, NOW.toLocalDate());

        assertThat(days).hasSize(7).allSatisfy(day -> assertThat(day.submitted()).isZero());
        assertThat(days.get(6).date()).isEqualTo(NOW.toLocalDate());
        assertThat(service.atRiskStudents(TEACHER, 5, NOW)).isEmpty();
        assertThat(service.recentActivity(TEACHER, 5)).isEmpty();
        verify(submissions, never()).findSubmittedTimes(anyCollection(), any());
    }

    @Test
    void activityCountsSubmissionsGradingsAndTheStudentsOwnStudyPerDay() {
        LocalDate today = NOW.toLocalDate();
        when(submissions.findSubmittedTimes(anyCollection(), any())).thenReturn(List.of(
                today.atTime(8, 0), today.atTime(9, 0), today.minusDays(1).atTime(20, 0)));
        when(submissions.findGradedTimes(anyCollection(), any())).thenReturn(List.of(today.atTime(9, 30)));
        when(enrollments.findActiveInCourses(anyCollection())).thenReturn(List.of(enrollment(11L, "An", NOW.minusDays(40))));
        when(dailyActivity.findByStudentIdInAndActivityDateBetween(anyCollection(), any(), any())).thenReturn(List.of(
                StudentDailyActivity.builder().studentId(11L).activityDate(today).activityCount(3)
                        .measuredSeconds(600).estimatedSeconds(300).build()));

        List<ActivityDay> days = service.submissionActivity(TEACHER, 14, today);

        ActivityDay last = days.get(13);
        assertThat(last.submitted()).isEqualTo(2);
        assertThat(last.graded()).isEqualTo(1);
        assertThat(last.activeLearners()).isEqualTo(1);
        assertThat(last.studyMinutes()).isEqualTo(15);
        assertThat(days.get(12).submitted()).isEqualTo(1);
    }

    @Test
    void skillSummaryComparesTheLast30DaysWithThe30Before() {
        when(submissions.findGradedScores(anyCollection(), any())).thenReturn(List.of(
                graded(11L, ModuleType.READING, 80, NOW.minusDays(2)),
                graded(12L, ModuleType.READING, 70, NOW.minusDays(5)),
                graded(11L, ModuleType.READING, 60, NOW.minusDays(40))));

        List<SkillSummary> summary = service.skillSummary(TEACHER, NOW);

        assertThat(summary).hasSize(ModuleType.values().length);
        SkillSummary reading = summary.stream().filter(s -> s.moduleType() == ModuleType.READING).findFirst().orElseThrow();
        assertThat(reading.averageScore()).isEqualTo(75);
        assertThat(reading.previousAverage()).isEqualTo(60);
        assertThat(reading.attempts()).isEqualTo(2);
        SkillSummary speaking = summary.stream().filter(s -> s.moduleType() == ModuleType.SPEAKING).findFirst().orElseThrow();
        assertThat(speaking.averageScore()).isNull();
    }

    @Test
    void atRiskFlagsEachStudentOnceWithTheWorstReasonFirst() {
        Course premium = Course.builder().id(2L).name("Business").requiredPlan(PlanName.PREMIUM).build();
        when(courses.findByTeacherIdOrderByIdAsc(TEACHER)).thenReturn(List.of(course, premium));
        CourseStudent idle = enrollment(11L, "An", NOW.minusDays(60));
        CourseStudent lapsedPlanInBasic = enrollment(12L, "Bình", NOW.minusDays(60));
        CourseStudent lapsedPlan = CourseStudent.builder().student(lapsedPlanInBasic.getStudent()).course(premium)
                .joinedAt(NOW.minusDays(60)).build();
        CourseStudent lowScore = enrollment(13L, "Chi", NOW.minusDays(60));
        CourseStudent missing = enrollment(14L, "Dung", NOW.minusDays(60));
        CourseStudent fine = enrollment(15L, "Em", NOW.minusDays(60));
        when(enrollments.findActiveInCourses(anyCollection()))
                .thenReturn(List.of(idle, lapsedPlanInBasic, lapsedPlan, lowScore, missing, fine));
        when(plans.currentPlans(anyCollection())).thenReturn(Map.of(12L, PlanName.BASIC));
        LocalDate today = NOW.toLocalDate();
        when(dailyActivity.findLastActiveDays(anyCollection())).thenReturn(List.of(
                new LastActiveDay(11L, today.minusDays(9)), new LastActiveDay(12L, today),
                new LastActiveDay(13L, today), new LastActiveDay(14L, today), new LastActiveDay(15L, today)));
        when(submissions.findGradedScores(anyCollection(), any())).thenReturn(List.of(
                graded(13L, ModuleType.VOCABULARY, 30, NOW.minusDays(3)),
                graded(13L, ModuleType.VOCABULARY, 40, NOW.minusDays(2)),
                graded(15L, ModuleType.VOCABULARY, 90, NOW.minusDays(2))));
        when(submissions.findLateSubmissions(anyCollection(), any())).thenReturn(List.of(new LateSubmission(14L, 1L)));
        Assignment overdue = Assignment.builder().id(100L).course(course).deadlineAt(NOW.minusDays(1)).build();
        when(assignments.findByCourseIdInAndDeadlineAtBetween(anyCollection(), any(), any())).thenReturn(List.of(overdue));
        when(submissions.findSubmitters(anyCollection())).thenReturn(List.of(
                new Submitter(100L, 11L), new Submitter(100L, 12L), new Submitter(100L, 13L), new Submitter(100L, 15L)));

        List<AtRiskStudent> flagged = service.atRiskStudents(TEACHER, 10, NOW);

        assertThat(flagged).extracting(AtRiskStudent::studentId).containsExactly(12L, 11L, 14L, 13L);
        assertThat(flagged.get(0).reason()).isEqualTo(AtRiskReason.NO_PLAN);
        assertThat(flagged.get(0).courseId()).isEqualTo(2L);
        assertThat(flagged.get(1).reason()).isEqualTo(AtRiskReason.INACTIVE);
        assertThat(flagged.get(1).value()).isEqualTo(9);
        assertThat(flagged.get(2).reason()).isEqualTo(AtRiskReason.LATE_SUBMISSIONS);
        assertThat(flagged.get(2).value()).isEqualTo(2);
        assertThat(flagged.get(3).reason()).isEqualTo(AtRiskReason.LOW_SCORE);
        assertThat(flagged.get(3).value()).isEqualTo(35);
        assertThat(service.atRiskStudents(TEACHER, 2, NOW)).hasSize(2);
    }

    @Test
    void recentActivityMergesTheFourSourcesNewestFirst() {
        when(submissions.findRecentSubmitted(anyCollection(), any())).thenReturn(List.of(
                new SubmissionEvent("An", 1L, "IELTS 5.0", "Unit 3", NOW.minusMinutes(5))));
        when(submissions.findRecentTeacherGraded(anyCollection(), any())).thenReturn(List.of(
                new SubmissionEvent("Bình", 1L, "IELTS 5.0", "Unit 2", NOW.minusMinutes(30))));
        when(enrollments.findRecentJoins(anyCollection(), any())).thenReturn(List.of(enrollment(13L, "Chi", NOW.minusMinutes(1))));
        when(materials.findRecentUploads(anyCollection(), any())).thenReturn(List.of(
                TeachingMaterial.builder().title("Slide Unit 4").course(course).uploadedAt(NOW.minusHours(2)).build()));

        List<RecentActivity> feed = service.recentActivity(TEACHER, 3);

        assertThat(feed).extracting(RecentActivity::type)
                .containsExactly(ActivityType.ENROLLED, ActivityType.SUBMITTED, ActivityType.GRADED);
        assertThat(feed.get(1).title()).isEqualTo("Unit 3");
    }

    @Test
    void scoreDistributionCountsEachBandWithAverageAndMedian() {
        when(submissions.findGradedScores(anyCollection(), any())).thenReturn(List.of(
                graded(11L, ModuleType.READING, 30, NOW.minusDays(1)),
                graded(11L, ModuleType.READING, 64, NOW.minusDays(1)),
                graded(12L, ModuleType.GRAMMAR, 79, NOW.minusDays(1)),
                graded(13L, ModuleType.GRAMMAR, 85, NOW.minusDays(1)),
                graded(13L, ModuleType.GRAMMAR, 100, NOW.minusDays(1))));

        ScoreDistribution distribution = service.scoreDistribution(TEACHER, null, null, null, NOW.toLocalDate());

        assertThat(distribution.from()).isEqualTo(NOW.toLocalDate().minusDays(29));
        assertThat(distribution.to()).isEqualTo(NOW.toLocalDate());
        assertThat(distribution.buckets()).extracting(ScoreBucket::count).containsExactly(1L, 1L, 1L, 1L, 1L);
        assertThat(distribution.buckets()).extracting(ScoreBucket::from).containsExactly(0, 50, 65, 80, 90);
        assertThat(distribution.buckets().get(4).to()).isEqualTo(100);
        assertThat(distribution.submissions()).isEqualTo(5);
        assertThat(distribution.students()).isEqualTo(3);
        assertThat(distribution.average()).isEqualTo(72);
        assertThat(distribution.median()).isEqualTo(79);
    }

    @Test
    void aCourseTheTeacherDoesNotRunHasNoScores() {
        ScoreDistribution distribution = service.scoreDistribution(TEACHER, 99L, null, null, NOW.toLocalDate());

        assertThat(distribution.submissions()).isZero();
        assertThat(distribution.average()).isNull();
        verify(submissions, never()).findGradedScores(anyCollection(), any());
    }

    @Test
    void aChosenRangeKeepsOnlyScoresGradedInsideIt() {
        LocalDate day = NOW.toLocalDate();
        when(submissions.findGradedScores(anyCollection(), any())).thenReturn(List.of(
                graded(11L, ModuleType.READING, 40, day.minusDays(10).atTime(9, 0)),
                graded(12L, ModuleType.READING, 90, day.minusDays(3).atTime(23, 59)),
                graded(13L, ModuleType.READING, 70, day.minusDays(2).atTime(0, 0))));

        ScoreDistribution distribution = service.scoreDistribution(TEACHER, null, day.minusDays(3), day.minusDays(10), day);

        assertThat(distribution.from()).isEqualTo(day.minusDays(10));
        assertThat(distribution.to()).isEqualTo(day.minusDays(3));
        assertThat(distribution.submissions()).isEqualTo(2);
        assertThat(distribution.average()).isEqualTo(65);
    }

    @Test
    void courseSummariesAggregatesDataCorrectly() {
        when(courses.findByTeacherIdOrderByIdAsc(TEACHER)).thenReturn(List.of(course));

        when(enrollments.countByCourseIdInGroupByStatus(List.of(1L))).thenReturn(List.of(
                new CourseStudentCount(1L, ClassStudentStatus.ACTIVE, 10L),
                new CourseStudentCount(1L, ClassStudentStatus.INACTIVE, 2L)
        ));

        Assignment assignment = Assignment.builder()
                .id(100L)
                .course(course)
                .title("Unit 1 Homework")
                .moduleType(ModuleType.READING)
                .build();
        when(assignments.findByCourseIdInOrderByIdDesc(List.of(1L))).thenReturn(List.of(assignment));

        SubmissionStatusCount submittedCount = mock(SubmissionStatusCount.class);
        when(submittedCount.getAssignmentId()).thenReturn(100L);
        when(submittedCount.getStatus()).thenReturn(AssignmentSubmissionStatus.SUBMITTED);
        when(submittedCount.getTotal()).thenReturn(5L);
        when(submittedCount.getLate()).thenReturn(1L);

        SubmissionStatusCount gradedCount = mock(SubmissionStatusCount.class);
        when(gradedCount.getAssignmentId()).thenReturn(100L);
        when(gradedCount.getStatus()).thenReturn(AssignmentSubmissionStatus.GRADED);
        when(gradedCount.getTotal()).thenReturn(3L);
        when(gradedCount.getLate()).thenReturn(0L);

        when(submissions.countByAssignmentIdsAndStatus(List.of(100L), ClassStudentStatus.ACTIVE))
                .thenReturn(List.of(submittedCount, gradedCount));

        List<CourseSummary> summaries = service.courseSummaries(TEACHER);

        assertThat(summaries).hasSize(1);
        CourseSummary summary = summaries.get(0);
        assertThat(summary.course().getName()).isEqualTo("IELTS 5.0");
        assertThat(summary.totalStudents()).isEqualTo(12L);
        assertThat(summary.activeStudents()).isEqualTo(10L);
        assertThat(summary.pendingGrading()).isEqualTo(5L);
        assertThat(summary.assignments()).hasSize(1);

        var assignmentSummary = summary.assignments().get(0);
        assertThat(assignmentSummary.getTitle()).isEqualTo("Unit 1 Homework");
        assertThat(assignmentSummary.getSubmissionStats().getActiveStudents()).isEqualTo(10L);
        assertThat(assignmentSummary.getSubmissionStats().getSubmittedCount()).isEqualTo(8L);
        assertThat(assignmentSummary.getSubmissionStats().getGradedCount()).isEqualTo(3L);
        assertThat(assignmentSummary.getSubmissionStats().getLateCount()).isEqualTo(1L);
        assertThat(assignmentSummary.getSubmissionStats().getNotSubmittedCount()).isEqualTo(2L);
    }

    private CourseStudent enrollment(long studentId, String name, LocalDateTime joinedAt) {
        User student = User.builder().id(studentId).fullName(name).build();
        return CourseStudent.builder().student(student).course(course).joinedAt(joinedAt).build();
    }

    private GradedScore graded(long studentId, ModuleType type, int score, LocalDateTime at) {
        return new GradedScore(studentId, 1L, type, BigDecimal.valueOf(score), at);
    }
}
