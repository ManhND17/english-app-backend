package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.classroom.CourseLeaderboardEntryResponse;
import com.example.english_app.dto.response.classroom.CourseLeaderboardResponse;
import com.example.english_app.entity.classroom.*;
import com.example.english_app.entity.enums.AssignmentSubmissionStatus;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.entity.enums.CourseLeaderboardMetric;
import com.example.english_app.entity.enums.CourseLeaderboardPeriod;
import com.example.english_app.entity.enums.CourseWeekStatus;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.classroom.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CourseLeaderboardServiceTest {

    @Mock private CourseRepository courseRepository;
    @Mock private CourseStudentRepository courseStudentRepository;
    @Mock private CourseWeekRepository courseWeekRepository;
    @Mock private CourseWeekActivityRepository courseWeekActivityRepository;
    @Mock private AssignmentRepository assignmentRepository;
    @Mock private AssignmentSubmissionRepository assignmentSubmissionRepository;
    @Mock private StudentDailyActivityRepository studentDailyActivityRepository;
    @Mock private CourseAccessService courseAccessService;
    @Mock private com.example.english_app.repository.user.UserRepository userRepository;

    @InjectMocks private CourseLeaderboardService courseLeaderboardService;

    private Course course;
    private User studentA;
    private User studentB;
    private User studentC;
    private User studentD;
    private CourseWeek week1;
    private Assignment assign1;
    private Assignment assign2;
    private Assignment assign3;

    @BeforeEach
    void setUp() {
        course = Course.builder()
                .id(100L)
                .name("IELTS Masterclass")
                .startDate(LocalDate.of(2026, 11, 1))
                .endDate(LocalDate.of(2026, 12, 31))
                .build();

        studentA = User.builder().id(1L).fullName("Nguyen Van An").email("an@gmail.com").role(Role.STUDENT).build();
        studentB = User.builder().id(2L).fullName("Tran Thi Binh").email("binh@gmail.com").role(Role.STUDENT).build();
        studentC = User.builder().id(3L).fullName("Le Van Cuong").email("cuong@gmail.com").role(Role.STUDENT).build();
        studentD = User.builder().id(4L).fullName("Pham Thi Dung").email("dung@gmail.com").role(Role.STUDENT).build();

        week1 = CourseWeek.builder()
                .id(10L)
                .course(course)
                .weekNumber((short) 1)
                .startDate(LocalDate.of(2026, 11, 2))
                .status(CourseWeekStatus.PUBLISHED)
                .build();

        assign1 = Assignment.builder().id(101L).course(course).title("Bài tập 1").build();
        assign2 = Assignment.builder().id(102L).course(course).title("Bài tập 2").build();
        assign3 = Assignment.builder().id(103L).course(course).title("Bài tập 3").build();
    }

    @Test
    @DisplayName("Bảng xếp hạng rỗng khi khóa học chưa có học viên nào ACTIVE")
    void testGetLeaderboard_NoActiveStudents() {
        when(courseRepository.findById(100L)).thenReturn(Optional.of(course));
        when(courseStudentRepository.findByCourseIdAndStatus(100L, ClassStudentStatus.ACTIVE)).thenReturn(List.of());

        CourseLeaderboardResponse res = courseLeaderboardService.getLeaderboard(100L, CourseLeaderboardPeriod.COURSE, null, 1L);

        assertNotNull(res);
        assertEquals(0, res.getTotalActiveStudents());
        assertTrue(res.getRankings().isEmpty());
    }

    @Test
    @DisplayName("Thứ tự ưu tiên xếp hạng: 1. Số bài nộp DESC -> 2. Điểm TB DESC -> 3. Thời gian học DESC -> 4. Nộp sớm hơn ASC")
    void testGetLeaderboard_MultiTierRankingOrder() {
        when(courseRepository.findById(100L)).thenReturn(Optional.of(course));

        CourseStudent csA = CourseStudent.builder().course(course).student(studentA).status(ClassStudentStatus.ACTIVE).build();
        CourseStudent csB = CourseStudent.builder().course(course).student(studentB).status(ClassStudentStatus.ACTIVE).build();
        CourseStudent csC = CourseStudent.builder().course(course).student(studentC).status(ClassStudentStatus.ACTIVE).build();
        CourseStudent csD = CourseStudent.builder().course(course).student(studentD).status(ClassStudentStatus.ACTIVE).build();
        when(courseStudentRepository.findByCourseIdAndStatus(100L, ClassStudentStatus.ACTIVE))
                .thenReturn(List.of(csA, csB, csC, csD));

        when(courseWeekRepository.findByCourseIdOrderByWeekNumberAsc(100L)).thenReturn(List.of(week1));

        CourseWeekActivity act1 = CourseWeekActivity.builder().id(1L).week(week1).assignment(assign1).build();
        CourseWeekActivity act2 = CourseWeekActivity.builder().id(2L).week(week1).assignment(assign2).build();
        CourseWeekActivity act3 = CourseWeekActivity.builder().id(3L).week(week1).assignment(assign3).build();
        when(courseWeekActivityRepository.findByWeekIdInOrderByDayOfWeekAscSortOrderAscIdAsc(List.of(10L)))
                .thenReturn(List.of(act1, act2, act3));

        when(assignmentRepository.findAllByCourseId(100L)).thenReturn(List.of(assign1, assign2, assign3));

        // Submissions:
        // Student A: 3 bài, điểm [8, 8, 8] -> TB 8.0, nộp lúc 10:00
        AssignmentSubmission subA1 = AssignmentSubmission.builder().assignment(assign1).student(studentA).status(AssignmentSubmissionStatus.SUBMITTED).score(BigDecimal.valueOf(8.0)).submittedAt(LocalDateTime.of(2026, 11, 3, 10, 0)).build();
        AssignmentSubmission subA2 = AssignmentSubmission.builder().assignment(assign2).student(studentA).status(AssignmentSubmissionStatus.SUBMITTED).score(BigDecimal.valueOf(8.0)).submittedAt(LocalDateTime.of(2026, 11, 4, 10, 0)).build();
        AssignmentSubmission subA3 = AssignmentSubmission.builder().assignment(assign3).student(studentA).status(AssignmentSubmissionStatus.SUBMITTED).score(BigDecimal.valueOf(8.0)).submittedAt(LocalDateTime.of(2026, 11, 5, 10, 0)).build();

        // Student B: 2 bài, điểm [9.5, 9.5] -> TB 9.5, study 200 mins
        AssignmentSubmission subB1 = AssignmentSubmission.builder().assignment(assign1).student(studentB).status(AssignmentSubmissionStatus.SUBMITTED).score(BigDecimal.valueOf(9.5)).submittedAt(LocalDateTime.of(2026, 11, 3, 11, 0)).build();
        AssignmentSubmission subB2 = AssignmentSubmission.builder().assignment(assign2).student(studentB).status(AssignmentSubmissionStatus.SUBMITTED).score(BigDecimal.valueOf(9.5)).submittedAt(LocalDateTime.of(2026, 11, 4, 11, 0)).build();

        // Student C: 2 bài, điểm [9.5, 9.5] -> TB 9.5, study 150 mins, nộp bài cuối lúc 12:00
        AssignmentSubmission subC1 = AssignmentSubmission.builder().assignment(assign1).student(studentC).status(AssignmentSubmissionStatus.SUBMITTED).score(BigDecimal.valueOf(9.5)).submittedAt(LocalDateTime.of(2026, 11, 3, 12, 0)).build();
        AssignmentSubmission subC2 = AssignmentSubmission.builder().assignment(assign2).student(studentC).status(AssignmentSubmissionStatus.SUBMITTED).score(BigDecimal.valueOf(9.5)).submittedAt(LocalDateTime.of(2026, 11, 4, 12, 0)).build();

        // Student D: 2 bài, điểm [9.5, 9.5] -> TB 9.5, study 150 mins, nộp bài cuối lúc 11:30 (sớm hơn C)
        AssignmentSubmission subD1 = AssignmentSubmission.builder().assignment(assign1).student(studentD).status(AssignmentSubmissionStatus.SUBMITTED).score(BigDecimal.valueOf(9.5)).submittedAt(LocalDateTime.of(2026, 11, 3, 11, 30)).build();
        AssignmentSubmission subD2 = AssignmentSubmission.builder().assignment(assign2).student(studentD).status(AssignmentSubmissionStatus.SUBMITTED).score(BigDecimal.valueOf(9.5)).submittedAt(LocalDateTime.of(2026, 11, 4, 11, 30)).build();

        when(assignmentSubmissionRepository.findByAssignmentIdIn(any()))
                .thenReturn(List.of(subA1, subA2, subA3, subB1, subB2, subC1, subC2, subD1, subD2));

        // Mock study minutes projections
        StudentDailyActivityRepository.CourseActivityTotals projA = mock(StudentDailyActivityRepository.CourseActivityTotals.class);
        when(projA.getStudentId()).thenReturn(1L);
        when(projA.getStudyMinutes()).thenReturn(100L);

        StudentDailyActivityRepository.CourseActivityTotals projB = mock(StudentDailyActivityRepository.CourseActivityTotals.class);
        when(projB.getStudentId()).thenReturn(2L);
        when(projB.getStudyMinutes()).thenReturn(200L);

        StudentDailyActivityRepository.CourseActivityTotals projC = mock(StudentDailyActivityRepository.CourseActivityTotals.class);
        when(projC.getStudentId()).thenReturn(3L);
        when(projC.getStudyMinutes()).thenReturn(150L);

        StudentDailyActivityRepository.CourseActivityTotals projD = mock(StudentDailyActivityRepository.CourseActivityTotals.class);
        when(projD.getStudentId()).thenReturn(4L);
        when(projD.getStudyMinutes()).thenReturn(150L);

        when(studentDailyActivityRepository.sumCourseActivity(any(), any(), any()))
                .thenReturn(List.of(projA, projB, projC, projD));

        CourseLeaderboardResponse res = courseLeaderboardService.getLeaderboard(100L, CourseLeaderboardPeriod.COURSE, null, 1L);

        List<CourseLeaderboardEntryResponse> rankings = res.getRankings();
        assertEquals(4, rankings.size());

        // 1. Student A: 3 bài nộp -> Hạng 1 (Thủ khoa)
        assertEquals(1L, rankings.get(0).getStudentId());
        assertEquals(1, rankings.get(0).getRank());
        assertEquals(3, rankings.get(0).getSubmittedCount());
        assertEquals(8.0, rankings.get(0).getAverageScore());
        assertEquals("THỦ KHOA", rankings.get(0).getBadge());
        assertTrue(rankings.get(0).getIsCurrentViewer());

        // 2. Student B: 2 bài nộp, 9.5 điểm, 200 phút -> Hạng 2 (Á khoa 1)
        assertEquals(2L, rankings.get(1).getStudentId());
        assertEquals(2, rankings.get(1).getRank());
        assertEquals(2, rankings.get(1).getSubmittedCount());
        assertEquals(9.5, rankings.get(1).getAverageScore());
        assertEquals(200L, rankings.get(1).getStudyMinutes());
        assertEquals("Á KHOA 1", rankings.get(1).getBadge());

        // 3. Student D: 2 bài nộp, 9.5 điểm, 150 phút, nộp lúc 11:30 (sớm hơn C) -> Hạng 3 (Á khoa 2)
        assertEquals(4L, rankings.get(2).getStudentId());
        assertEquals(3, rankings.get(2).getRank());
        assertEquals("Á KHOA 2", rankings.get(2).getBadge());

        // 4. Student C: 2 bài nộp, 9.5 điểm, 150 phút, nộp lúc 12:00 -> Hạng 4
        assertEquals(3L, rankings.get(3).getStudentId());
        assertEquals(4, rankings.get(3).getRank());
    }

    @Test
    @DisplayName("Ẩn danh tên học viên khác khi classroom.leaderboard.show-names = false")
    void testGetLeaderboard_MaskNamesWhenDisabled() {
        ReflectionTestUtils.setField(courseLeaderboardService, "showNames", false);
        when(courseRepository.findById(100L)).thenReturn(Optional.of(course));

        CourseStudent csA = CourseStudent.builder().course(course).student(studentA).status(ClassStudentStatus.ACTIVE).build();
        CourseStudent csB = CourseStudent.builder().course(course).student(studentB).status(ClassStudentStatus.ACTIVE).build();
        when(courseStudentRepository.findByCourseIdAndStatus(100L, ClassStudentStatus.ACTIVE)).thenReturn(List.of(csA, csB));
        when(courseWeekRepository.findByCourseIdOrderByWeekNumberAsc(100L)).thenReturn(List.of());
        when(assignmentRepository.findAllByCourseId(100L)).thenReturn(List.of());
        when(studentDailyActivityRepository.sumCourseActivity(any(), any(), any())).thenReturn(List.of());

        // Viewer is Student A (id = 1L)
        CourseLeaderboardResponse res = courseLeaderboardService.getLeaderboard(100L, CourseLeaderboardPeriod.COURSE, null, 1L);

        List<CourseLeaderboardEntryResponse> rankings = res.getRankings();
        // Student A (viewer): not masked
        CourseLeaderboardEntryResponse entryA = rankings.stream().filter(r -> r.getStudentId().equals(1L)).findFirst().orElseThrow();
        assertEquals("Nguyen Van An", entryA.getDisplayName());
        assertNull(entryA.getEmail());
        assertTrue(entryA.getIsCurrentViewer());

        // Student B (peer): masked!
        CourseLeaderboardEntryResponse entryB = rankings.stream().filter(r -> r.getStudentId().equals(2L)).findFirst().orElseThrow();
        assertEquals("T. T. Binh", entryB.getDisplayName());
        assertNull(entryB.getEmail());
        assertNull(entryB.getAvatarUrl());
        assertFalse(entryB.getIsCurrentViewer());
    }

    @Test
    @DisplayName("Admin xem bảng xếp hạng không bị lỗi và thấy đầy đủ tên học viên")
    void testGetLeaderboard_AdminViewer() {
        ReflectionTestUtils.setField(courseLeaderboardService, "showNames", false);
        when(courseRepository.findById(100L)).thenReturn(Optional.of(course));

        User admin = User.builder().id(999L).role(Role.ADMIN).fullName("Admin User").build();
        when(userRepository.findById(999L)).thenReturn(Optional.of(admin));

        CourseStudent csA = CourseStudent.builder().course(course).student(studentA).status(ClassStudentStatus.ACTIVE).build();
        when(courseStudentRepository.findByCourseIdAndStatus(100L, ClassStudentStatus.ACTIVE)).thenReturn(List.of(csA));
        when(courseWeekRepository.findByCourseIdOrderByWeekNumberAsc(100L)).thenReturn(List.of());
        when(assignmentRepository.findAllByCourseId(100L)).thenReturn(List.of());
        when(studentDailyActivityRepository.sumCourseActivity(any(), any(), any())).thenReturn(List.of());

        CourseLeaderboardResponse res = courseLeaderboardService.getLeaderboard(100L, CourseLeaderboardPeriod.COURSE, null, 999L);

        assertNotNull(res);
        verify(courseAccessService).requireCourseViewer(999L, course);
        assertEquals(1, res.getRankings().size());
        assertEquals("Nguyen Van An", res.getRankings().get(0).getDisplayName());
        assertEquals("an@gmail.com", res.getRankings().get(0).getEmail());
    }

    private void givenFourStudentsWithActivity(long[][] xpAndMinutesById) {
        when(courseRepository.findById(100L)).thenReturn(Optional.of(course));
        List<CourseStudent> students = List.of(studentA, studentB, studentC, studentD).stream()
                .map(s -> CourseStudent.builder().course(course).student(s).status(ClassStudentStatus.ACTIVE).build())
                .toList();
        when(courseStudentRepository.findByCourseIdAndStatus(100L, ClassStudentStatus.ACTIVE)).thenReturn(students);
        when(courseWeekRepository.findByCourseIdOrderByWeekNumberAsc(100L)).thenReturn(List.of());
        when(assignmentRepository.findAllByCourseId(100L)).thenReturn(List.of());
        List<StudentDailyActivityRepository.CourseActivityTotals> totals = new java.util.ArrayList<>();
        for (int i = 0; i < xpAndMinutesById.length; i++) {
            StudentDailyActivityRepository.CourseActivityTotals row = mock(StudentDailyActivityRepository.CourseActivityTotals.class);
            when(row.getStudentId()).thenReturn((long) (i + 1));
            when(row.getXp()).thenReturn(xpAndMinutesById[i][0]);
            when(row.getStudyMinutes()).thenReturn(xpAndMinutesById[i][1]);
            totals.add(row);
        }
        when(studentDailyActivityRepository.sumCourseActivity(any(), any(), any())).thenReturn(totals);
    }

    @Test
    @DisplayName("Metric XP: xếp theo XP, bằng XP thì cùng hạng, người 0 XP không có huy hiệu")
    void testGetLeaderboard_XpMetric() {
        // A: 50xp, B: 120xp/200m, C: 120xp/150m, D: 0xp
        givenFourStudentsWithActivity(new long[][]{{50, 10}, {120, 200}, {120, 150}, {0, 0}});

        CourseLeaderboardResponse res = courseLeaderboardService.getLeaderboard(
                100L, CourseLeaderboardMetric.XP, CourseLeaderboardPeriod.COURSE, null, 1L);

        List<CourseLeaderboardEntryResponse> r = res.getRankings();
        assertEquals(CourseLeaderboardMetric.XP, res.getMetric());
        assertEquals(List.of(2L, 3L, 1L, 4L), r.stream().map(CourseLeaderboardEntryResponse::getStudentId).toList());
        assertEquals(List.of(1, 1, 3, 4), r.stream().map(CourseLeaderboardEntryResponse::getRank).toList());
        assertEquals("THỦ KHOA", r.get(0).getBadge());
        assertEquals("THỦ KHOA", r.get(1).getBadge());
        assertEquals(120L, r.get(0).getXpEarned());
        assertNull(r.get(3).getBadge());
    }

    @Test
    @DisplayName("Metric STUDY_TIME: xếp theo phút học")
    void testGetLeaderboard_StudyTimeMetric() {
        givenFourStudentsWithActivity(new long[][]{{500, 10}, {1, 200}, {1, 150}, {0, 150}});

        CourseLeaderboardResponse res = courseLeaderboardService.getLeaderboard(
                100L, CourseLeaderboardMetric.STUDY_TIME, CourseLeaderboardPeriod.COURSE, null, 1L);

        List<CourseLeaderboardEntryResponse> r = res.getRankings();
        assertEquals(List.of(2L, 3L, 4L, 1L), r.stream().map(CourseLeaderboardEntryResponse::getStudentId).toList());
        assertEquals(List.of(1, 2, 2, 4), r.stream().map(CourseLeaderboardEntryResponse::getRank).toList());
    }

    @Test
    @DisplayName("Metric null được coi là COURSE_POINTS")
    void testGetLeaderboard_NullMetricDefaultsToCoursePoints() {
        givenFourStudentsWithActivity(new long[][]{});

        CourseLeaderboardResponse res = courseLeaderboardService.getLeaderboard(
                100L, null, CourseLeaderboardPeriod.COURSE, null, 1L);

        assertEquals(CourseLeaderboardMetric.COURSE_POINTS, res.getMetric());
    }
}
