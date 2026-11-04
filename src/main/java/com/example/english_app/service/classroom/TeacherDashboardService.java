package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.classroom.AssignmentResponse;
import com.example.english_app.dto.response.classroom.AssignmentSubmissionStatsResponse;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.ActivityDay;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.ActivityType;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.AtRiskReason;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.AtRiskStudent;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.CommonMistakes;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.CourseSummary;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.FinalResult;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.PhonemeWeakness;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.RecentActivity;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.ScoreBucket;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.ScoreDistribution;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.SkillSummary;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.WordMistake;
import com.example.english_app.entity.adaptive.StudentDailyActivity;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.enums.AssignmentSubmissionStatus;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.assessment.CourseAssessmentRepository;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository.GradedScore;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository.SubmissionEvent;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.classroom.TeachingMaterialRepository;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import com.example.english_app.mapper.ClassroomMapper;
import com.example.english_app.repository.classroom.CourseStudentRepository.CourseStudentCount;
import com.example.english_app.service.subscription.PlanAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The insight panels of the teacher overview, over the courses the teacher runs and their active students:
 * submissions per day next to the students' own study time, average score per kind of assignment, students who need
 * attention, a feed of recent events, recent final assessments and the most missed words and weakest sounds.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TeacherDashboardService {

    /** Days without study before a student is flagged. */
    static final int INACTIVE_DAYS = 5;
    /** Average graded score under which a student is flagged, and the gradings it needs. */
    static final int LOW_SCORE = 50;
    static final int MIN_GRADED_FOR_LOW_SCORE = 2;
    /** Late or missed submissions in the window before a student is flagged. */
    static final int LATE_THRESHOLD = 2;
    /** Window of scores, lateness and sounds; the skill summary compares it with the window before. */
    static final int WINDOW_DAYS = 30;
    static final int MAX_DAYS = 60;
    static final int MAX_LIMIT = 20;
    static final int MISTAKES_LIMIT = 5;
    static final int MIN_PHONEME_PRACTICE = 3;

    private final CourseRepository courseRepository;
    private final CourseStudentRepository courseStudentRepository;
    private final AssignmentRepository assignmentRepository;
    private final AssignmentSubmissionRepository submissionRepository;
    private final StudentDailyActivityRepository dailyActivityRepository;
    private final TeachingMaterialRepository materialRepository;
    private final CourseAssessmentRepository assessmentRepository;
    private final StudentVocabularyProgressRepository vocabularyProgressRepository;
    private final PronunciationPracticeLogRepository pronunciationRepository;
    private final PlanAccessService planAccessService;
    private final ClassroomMapper classroomMapper;

    @Cacheable(value = "teacher_dashboard_course_summaries", key = "#teacherId", sync = true)
    public List<CourseSummary> courseSummaries(Long teacherId) {
        List<Course> courses = courseRepository.findByTeacherIdOrderByIdAsc(teacherId);
        if (courses.isEmpty()) {
            return List.of();
        }

        List<Long> courseIds = courses.stream().map(Course::getId).toList();

        Map<Long, Long> totalStudentsByCourse = new HashMap<>();
        Map<Long, Long> activeStudentsByCourse = new HashMap<>();
        for (CourseStudentCount count : courseStudentRepository.countByCourseIdInGroupByStatus(courseIds)) {
            totalStudentsByCourse.merge(count.courseId(), count.total(), Long::sum);
            if (count.status() == ClassStudentStatus.ACTIVE) {
                activeStudentsByCourse.merge(count.courseId(), count.total(), Long::sum);
            }
        }

        List<Assignment> assignments = assignmentRepository.findByCourseIdInOrderByIdDesc(courseIds);
        Map<Long, List<Assignment>> assignmentsByCourse = assignments.stream()
                .collect(Collectors.groupingBy(a -> a.getCourse().getId()));

        List<Long> assignmentIds = assignments.stream().map(Assignment::getId).toList();
        Map<Long, Map<AssignmentSubmissionStatus, Long>> submissionStatusByAssignment = new HashMap<>();
        Map<Long, Long> lateByAssignment = new HashMap<>();
        if (!assignmentIds.isEmpty()) {
            for (AssignmentSubmissionRepository.SubmissionStatusCount row
                    : submissionRepository.countByAssignmentIdsAndStatus(assignmentIds, ClassStudentStatus.ACTIVE)) {
                submissionStatusByAssignment
                        .computeIfAbsent(row.getAssignmentId(), id -> new EnumMap<>(AssignmentSubmissionStatus.class))
                        .put(row.getStatus(), row.getTotal());
                lateByAssignment.merge(row.getAssignmentId(), row.getLate() != null ? row.getLate() : 0L, Long::sum);
            }
        }

        List<CourseSummary> summaries = new ArrayList<>(courses.size());
        for (Course course : courses) {
            long totalStudents = totalStudentsByCourse.getOrDefault(course.getId(), 0L);
            long activeStudents = activeStudentsByCourse.getOrDefault(course.getId(), 0L);
            List<Assignment> courseAssignments = assignmentsByCourse.getOrDefault(course.getId(), List.of());

            long coursePendingGrading = 0L;
            List<AssignmentResponse> assignmentResponses = new ArrayList<>(courseAssignments.size());

            for (Assignment assignment : courseAssignments) {
                Map<AssignmentSubmissionStatus, Long> statuses =
                        submissionStatusByAssignment.getOrDefault(assignment.getId(), Map.of());
                long submitted = statuses.getOrDefault(AssignmentSubmissionStatus.SUBMITTED, 0L);
                long lateUngraded = statuses.getOrDefault(AssignmentSubmissionStatus.LATE, 0L);
                long graded = statuses.getOrDefault(AssignmentSubmissionStatus.GRADED, 0L);
                long submittedTotal = submitted + lateUngraded + graded;
                long lateCount = lateByAssignment.getOrDefault(assignment.getId(), 0L);

                long pending = Math.max(0L, submittedTotal - graded);
                coursePendingGrading += pending;

                AssignmentResponse response = classroomMapper.toAssignmentResponse(assignment);
                response.setSubmissionStats(AssignmentSubmissionStatsResponse.builder()
                        .activeStudents(activeStudents)
                        .submittedCount(submittedTotal)
                        .lateCount(lateCount)
                        .gradedCount(graded)
                        .notSubmittedCount(Math.max(0L, activeStudents - submittedTotal))
                        .build());
                assignmentResponses.add(response);
            }

            summaries.add(new CourseSummary(
                    classroomMapper.toCourseResponse(course),
                    totalStudents,
                    activeStudents,
                    assignmentResponses,
                    coursePendingGrading
            ));
        }

        return summaries;
    }

    @Cacheable(value = "teacher_dashboard_activity", key = "#teacherId + '-' + #days + '-' + T(java.time.LocalDate).now()", sync = true)
    public List<ActivityDay> submissionActivity(Long teacherId, int days) {
        return submissionActivity(teacherId, days, LocalDate.now());
    }

    /** One row per day, oldest first, today last; days without anything are zeros. */
    List<ActivityDay> submissionActivity(Long teacherId, int days, LocalDate today) {
        int span = Math.max(1, Math.min(days, MAX_DAYS));
        LocalDate first = today.minusDays(span - 1L);
        Map<LocalDate, long[]> byDay = new LinkedHashMap<>();
        for (int i = 0; i < span; i++) {
            byDay.put(first.plusDays(i), new long[4]);
        }
        List<Long> courseIds = courseIds(teacherId);
        if (!courseIds.isEmpty()) {
            LocalDateTime from = first.atStartOfDay();
            submissionRepository.findSubmittedTimes(courseIds, from).forEach(at -> count(byDay, at, 0));
            submissionRepository.findGradedTimes(courseIds, from).forEach(at -> count(byDay, at, 1));
            Set<Long> students = activeStudentIds(courseIds);
            if (!students.isEmpty()) {
                for (StudentDailyActivity day : dailyActivityRepository.findByStudentIdInAndActivityDateBetween(students, first, today)) {
                    long[] row = byDay.get(day.getActivityDate());
                    if (row == null) continue;
                    if (day.getActivityCount() != null && day.getActivityCount() > 0) row[2]++;
                    row[3] += seconds(day.getMeasuredSeconds()) + seconds(day.getEstimatedSeconds());
                }
            }
        }
        return byDay.entrySet().stream()
                .map(entry -> new ActivityDay(entry.getKey(), entry.getValue()[0], entry.getValue()[1],
                        entry.getValue()[2], entry.getValue()[3] / 60))
                .toList();
    }

    @Cacheable(value = "teacher_dashboard_skill", key = "#teacherId", sync = true)
    public List<SkillSummary> skillSummary(Long teacherId) {
        return skillSummary(teacherId, LocalDateTime.now());
    }

    /** Every kind of assignment, in ModuleType order; averages are rounded, null without gradings. */
    List<SkillSummary> skillSummary(Long teacherId, LocalDateTime now) {
        LocalDateTime currentFrom = now.minusDays(WINDOW_DAYS);
        Map<ModuleType, double[]> totals = new EnumMap<>(ModuleType.class);
        List<Long> courseIds = courseIds(teacherId);
        if (!courseIds.isEmpty()) {
            for (GradedScore graded : submissionRepository.findGradedScores(courseIds, now.minusDays(2L * WINDOW_DAYS))) {
                double[] sums = totals.computeIfAbsent(graded.moduleType(), type -> new double[4]);
                int at = graded.gradedAt().isBefore(currentFrom) ? 2 : 0;
                sums[at] += graded.score().doubleValue();
                sums[at + 1]++;
            }
        }
        List<SkillSummary> result = new ArrayList<>();
        for (ModuleType type : ModuleType.values()) {
            double[] sums = totals.getOrDefault(type, new double[4]);
            result.add(new SkillSummary(type, average(sums[0], sums[1]), average(sums[2], sums[3]), (long) sums[1]));
        }
        return result;
    }

    /** Lower bounds of the score bands; the last band ends at 100. */
    static final int[] SCORE_BANDS = {0, 50, 65, 80, 90};

    /** Longest range of the score distribution, in days. */
    static final int MAX_RANGE_DAYS = 366;

    @Cacheable(value = "teacher_dashboard_score", key = "#teacherId + '-' + (#courseId == null ? 'ALL' : #courseId) + '-' + (#from == null ? 'DEF' : #from) + '-' + (#to == null ? 'DEF' : #to) + '-' + T(java.time.LocalDate).now()", sync = true)
    public ScoreDistribution scoreDistribution(Long teacherId, Long courseId, LocalDate from, LocalDate to) {
        return scoreDistribution(teacherId, courseId, from, to, LocalDate.now());
    }

    /**
     * Scores graded between two days (inclusive) over the teacher's courses, or over one of them. Without dates the
     * range is the last 30 days; swapped dates are put in order, a future end becomes today and a range is at most a
     * year. A course the teacher does not run counts as none (empty bands), so ids cannot be probed.
     */
    ScoreDistribution scoreDistribution(Long teacherId, Long courseId, LocalDate from, LocalDate to, LocalDate today) {
        LocalDate end = to == null || to.isAfter(today) ? today : to;
        LocalDate start = from == null ? end.minusDays(WINDOW_DAYS - 1L) : from;
        if (start.isAfter(end)) {
            LocalDate swap = start;
            start = end;
            end = swap;
        }
        if (ChronoUnit.DAYS.between(start, end) >= MAX_RANGE_DAYS) {
            start = end.minusDays(MAX_RANGE_DAYS - 1L);
        }
        LocalDateTime endExclusive = end.plusDays(1).atStartOfDay();

        List<Long> courseIds = courseIds(teacherId);
        if (courseId != null) {
            courseIds = courseIds.contains(courseId) ? List.of(courseId) : List.of();
        }
        long[] counts = new long[SCORE_BANDS.length];
        List<Double> scores = new ArrayList<>();
        Set<Long> students = new HashSet<>();
        if (!courseIds.isEmpty()) {
            for (GradedScore graded : submissionRepository.findGradedScores(courseIds, start.atStartOfDay())) {
                if (!graded.gradedAt().isBefore(endExclusive)) continue;
                double score = Math.max(0, Math.min(100, graded.score().doubleValue()));
                scores.add(score);
                students.add(graded.studentId());
                counts[band(score)]++;
            }
        }
        List<ScoreBucket> buckets = new ArrayList<>();
        for (int i = 0; i < SCORE_BANDS.length; i++) {
            int upper = i + 1 < SCORE_BANDS.length ? SCORE_BANDS[i + 1] - 1 : 100;
            buckets.add(new ScoreBucket(SCORE_BANDS[i], upper, counts[i]));
        }
        Integer average = scores.isEmpty() ? null
                : (int) Math.round(scores.stream().mapToDouble(Double::doubleValue).average().orElse(0));
        return new ScoreDistribution(start, end, buckets, scores.size(), students.size(), average, median(scores));
    }

    /** Bands are whole points: 49.6 rounds to 50 and falls in the second band. */
    private static int band(double score) {
        long rounded = Math.round(score);
        for (int i = SCORE_BANDS.length - 1; i > 0; i--) {
            if (rounded >= SCORE_BANDS[i]) return i;
        }
        return 0;
    }

    private static Integer median(List<Double> scores) {
        if (scores.isEmpty()) return null;
        List<Double> sorted = scores.stream().sorted().toList();
        int middle = sorted.size() / 2;
        double value = sorted.size() % 2 == 1 ? sorted.get(middle) : (sorted.get(middle - 1) + sorted.get(middle)) / 2;
        return (int) Math.round(value);
    }

    @Cacheable(value = "teacher_dashboard_at_risk", key = "#teacherId + '-' + #limit", sync = true)
    public List<AtRiskStudent> atRiskStudents(Long teacherId, int limit) {
        return atRiskStudents(teacherId, limit, LocalDateTime.now());
    }

    /**
     * Each flagged student once, with their worst reason (AtRiskReason order) and the course it is about;
     * worst reasons first, then the larger value (more idle days, more late work, lower score).
     */
    List<AtRiskStudent> atRiskStudents(Long teacherId, int limit, LocalDateTime now) {
        List<Long> courseIds = courseIds(teacherId);
        List<CourseStudent> enrollments = courseIds.isEmpty() ? List.of() : courseStudentRepository.findActiveInCourses(courseIds);
        if (enrollments.isEmpty()) return List.of();

        Set<Long> studentIds = enrollments.stream().map(cs -> cs.getStudent().getId()).collect(Collectors.toSet());
        LocalDate today = now.toLocalDate();
        LocalDateTime windowFrom = now.minusDays(WINDOW_DAYS);
        Map<Long, LocalDate> lastActive = new HashMap<>();
        dailyActivityRepository.findLastActiveDays(studentIds).forEach(row -> lastActive.put(row.studentId(), row.day()));
        Map<Long, PlanName> plans = planAccessService.currentPlans(studentIds);

        Map<String, double[]> scores = new HashMap<>();
        for (GradedScore graded : submissionRepository.findGradedScores(courseIds, windowFrom)) {
            double[] sums = scores.computeIfAbsent(key(graded.studentId(), graded.courseId()), k -> new double[2]);
            sums[0] += graded.score().doubleValue();
            sums[1]++;
        }
        Map<String, Integer> late = new HashMap<>();
        submissionRepository.findLateSubmissions(courseIds, windowFrom)
                .forEach(row -> late.merge(key(row.studentId(), row.courseId()), 1, Integer::sum));
        countMissed(courseIds, enrollments, windowFrom, now, late);

        Map<Long, AtRiskStudent> worst = new HashMap<>();
        for (CourseStudent enrollment : enrollments) {
            AtRiskStudent flagged = flag(enrollment, today, lastActive, plans, scores, late);
            if (flagged != null) worst.merge(flagged.studentId(), flagged, (a, b) -> RISK_ORDER.compare(a, b) <= 0 ? a : b);
        }
        return worst.values().stream().sorted(RISK_ORDER).limit(clamp(limit)).toList();
    }

    private static final Comparator<AtRiskStudent> RISK_ORDER = Comparator
            .comparing(AtRiskStudent::reason)
            .thenComparing(student -> student.reason() == AtRiskReason.LOW_SCORE
                    ? student.value() : -(student.value() == null ? 0 : student.value()))
            .thenComparing(AtRiskStudent::fullName, Comparator.nullsLast(Comparator.naturalOrder()));

    private AtRiskStudent flag(CourseStudent enrollment, LocalDate today, Map<Long, LocalDate> lastActive,
            Map<Long, PlanName> plans, Map<String, double[]> scores, Map<String, Integer> late) {
        Long studentId = enrollment.getStudent().getId();
        Course course = enrollment.getCourse();
        PlanName required = course.getRequiredPlan() == null ? PlanName.BASIC : course.getRequiredPlan();
        if (!plans.getOrDefault(studentId, PlanName.BASIC).covers(required)) {
            return atRisk(enrollment, AtRiskReason.NO_PLAN, null);
        }
        LocalDate since = lastActive.getOrDefault(studentId, enrollment.getJoinedAt().toLocalDate());
        long idle = ChronoUnit.DAYS.between(since, today);
        if (idle >= INACTIVE_DAYS) {
            return atRisk(enrollment, AtRiskReason.INACTIVE, (int) idle);
        }
        String key = key(studentId, course.getId());
        int lateCount = late.getOrDefault(key, 0);
        if (lateCount >= LATE_THRESHOLD) {
            return atRisk(enrollment, AtRiskReason.LATE_SUBMISSIONS, lateCount);
        }
        double[] score = scores.get(key);
        if (score != null && score[1] >= MIN_GRADED_FOR_LOW_SCORE && score[0] / score[1] < LOW_SCORE) {
            return atRisk(enrollment, AtRiskReason.LOW_SCORE, (int) Math.round(score[0] / score[1]));
        }
        return null;
    }

    /** Adds to {@code late} the assignments past their deadline in the window that a student never submitted. */
    private void countMissed(List<Long> courseIds, List<CourseStudent> enrollments, LocalDateTime from,
            LocalDateTime now, Map<String, Integer> late) {
        List<Assignment> overdue = assignmentRepository.findByCourseIdInAndDeadlineAtBetween(courseIds, from, now);
        if (overdue.isEmpty()) return;
        Set<String> submitted = new HashSet<>();
        submissionRepository.findSubmitters(overdue.stream().map(Assignment::getId).toList())
                .forEach(row -> submitted.add(key(row.studentId(), row.assignmentId())));
        Map<Long, List<Assignment>> byCourse = overdue.stream().collect(Collectors.groupingBy(a -> a.getCourse().getId()));
        for (CourseStudent enrollment : enrollments) {
            Long studentId = enrollment.getStudent().getId();
            for (Assignment assignment : byCourse.getOrDefault(enrollment.getCourse().getId(), List.of())) {
                // Only deadlines the student was enrolled for.
                if (assignment.getDeadlineAt().isAfter(enrollment.getJoinedAt())
                        && !submitted.contains(key(studentId, assignment.getId()))) {
                    late.merge(key(studentId, enrollment.getCourse().getId()), 1, Integer::sum);
                }
            }
        }
    }

    /** Submissions, the teacher's gradings, joins and uploads, newest first. */
    @Cacheable(value = "teacher_dashboard_recent", key = "#teacherId + '-' + #limit", sync = true)
    public List<RecentActivity> recentActivity(Long teacherId, int limit) {
        List<Long> courseIds = courseIds(teacherId);
        if (courseIds.isEmpty()) return List.of();
        int size = clamp(limit);
        Pageable top = PageRequest.of(0, size);
        List<RecentActivity> events = new ArrayList<>();
        for (SubmissionEvent row : submissionRepository.findRecentSubmitted(courseIds, top)) {
            events.add(feed(ActivityType.SUBMITTED, row));
        }
        for (SubmissionEvent row : submissionRepository.findRecentTeacherGraded(courseIds, top)) {
            events.add(feed(ActivityType.GRADED, row));
        }
        courseStudentRepository.findRecentJoins(courseIds, top).forEach(join -> events.add(new RecentActivity(
                ActivityType.ENROLLED, join.getStudent().getFullName(), join.getCourse().getId(),
                join.getCourse().getName(), null, join.getJoinedAt())));
        materialRepository.findRecentUploads(courseIds, top).forEach(material -> events.add(new RecentActivity(
                ActivityType.MATERIAL_UPLOADED, null, material.getCourse().getId(), material.getCourse().getName(),
                material.getTitle(), material.getUploadedAt())));
        return events.stream()
                .sorted(Comparator.comparing(RecentActivity::occurredAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(size)
                .toList();
    }

    /** The latest final assessments of the teacher's active students. */
    @Cacheable(value = "teacher_dashboard_assessments", key = "#teacherId + '-' + #limit", sync = true)
    public List<FinalResult> recentFinalAssessments(Long teacherId, int limit) {
        List<Long> courseIds = courseIds(teacherId);
        if (courseIds.isEmpty()) return List.of();
        Map<Long, CourseStudent> byStudent = new HashMap<>();
        courseStudentRepository.findActiveInCourses(courseIds).forEach(cs -> byStudent.putIfAbsent(cs.getStudent().getId(), cs));
        if (byStudent.isEmpty()) return List.of();
        return assessmentRepository.findByStudentIdInOrderByCompletedAtDesc(byStudent.keySet(), PageRequest.of(0, clamp(limit)))
                .stream()
                .map(assessment -> {
                    CourseStudent enrollment = byStudent.get(assessment.getStudentId());
                    return new FinalResult(assessment.getId(), assessment.getStudentId(),
                            enrollment.getStudent().getFullName(), enrollment.getStudent().getAvatarUrl(),
                            enrollment.getCourse().getId(), enrollment.getCourse().getName(),
                            assessment.getCefrBefore(), assessment.getCefrAfter(), Boolean.TRUE.equals(assessment.getSkipped()),
                            assessment.getStatus(), assessment.getCompletedAt());
                })
                .toList();
    }

    @Cacheable(value = "teacher_dashboard_mistakes", key = "#teacherId", sync = true)
    public CommonMistakes commonMistakes(Long teacherId) {
        return commonMistakes(teacherId, LocalDateTime.now());
    }

    /** The most missed words (all time) and the weakest sounds with enough practice (last 30 days). */
    CommonMistakes commonMistakes(Long teacherId, LocalDateTime now) {
        List<Long> courseIds = courseIds(teacherId);
        Set<Long> students = courseIds.isEmpty() ? Set.of() : activeStudentIds(courseIds);
        if (students.isEmpty()) return new CommonMistakes(List.of(), List.of());
        Pageable top = PageRequest.of(0, MISTAKES_LIMIT);
        List<WordMistake> words = vocabularyProgressRepository.findMostMissedWords(students, top).stream()
                .map(row -> new WordMistake(row.vocabularyId(), row.word(), row.definitionVi(),
                        nonNull(row.incorrect()), nonNull(row.correct()), nonNull(row.students())))
                .toList();
        List<PhonemeWeakness> phonemes = pronunciationRepository
                .findClassPhonemeScores(students, now.minusDays(WINDOW_DAYS), now, MIN_PHONEME_PRACTICE, top).stream()
                .map(row -> new PhonemeWeakness(row.getSymbol(),
                        (int) Math.round(row.getAverageScore() == null ? 0 : row.getAverageScore()), nonNull(row.getPracticeCount())))
                .toList();
        return new CommonMistakes(words, phonemes);
    }

    private List<Long> courseIds(Long teacherId) {
        return courseRepository.findByTeacherIdOrderByIdAsc(teacherId).stream().map(Course::getId).toList();
    }

    private Set<Long> activeStudentIds(List<Long> courseIds) {
        return courseStudentRepository.findActiveInCourses(courseIds).stream()
                .map(cs -> cs.getStudent().getId())
                .collect(Collectors.toSet());
    }

    private static AtRiskStudent atRisk(CourseStudent enrollment, AtRiskReason reason, Integer value) {
        return new AtRiskStudent(enrollment.getStudent().getId(), enrollment.getStudent().getFullName(),
                enrollment.getStudent().getAvatarUrl(), enrollment.getCourse().getId(), enrollment.getCourse().getName(),
                reason, value);
    }

    private static RecentActivity feed(ActivityType type, SubmissionEvent row) {
        return new RecentActivity(type, row.studentName(), row.courseId(), row.courseName(), row.assignmentTitle(),
                row.occurredAt());
    }

    private static void count(Map<LocalDate, long[]> byDay, LocalDateTime at, int column) {
        if (at == null) return;
        long[] row = byDay.get(at.toLocalDate());
        if (row != null) row[column]++;
    }

    private static Integer average(double sum, double count) {
        return count == 0 ? null : (int) Math.round(sum / count);
    }

    private static int clamp(int limit) {
        return Math.max(1, Math.min(limit, MAX_LIMIT));
    }

    private static long seconds(Integer value) {
        return value == null ? 0 : value;
    }

    private static long nonNull(Long value) {
        return value == null ? 0 : value;
    }

    @CacheEvict(value = {
            "teacher_dashboard_course_summaries",
            "teacher_dashboard_activity",
            "teacher_dashboard_skill",
            "teacher_dashboard_score",
            "teacher_dashboard_at_risk",
            "teacher_dashboard_recent",
            "teacher_dashboard_assessments",
            "teacher_dashboard_mistakes"
    }, allEntries = true)
    public void evictTeacherDashboardCache() {
        // Evicts all cached teacher dashboard data across teachers
    }

    private static String key(Long a, Long b) {
        return a + ":" + b;
    }
}
