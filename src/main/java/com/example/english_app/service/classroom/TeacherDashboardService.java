package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.ActivityDay;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.ActivityType;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.AtRiskReason;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.AtRiskStudent;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.CommonMistakes;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.FinalResult;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.PhonemeWeakness;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.RecentActivity;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.RiskSignal;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.ScoreBucket;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.ScoreDistribution;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.SkillSummary;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.WordMistake;
import com.example.english_app.entity.adaptive.StudentDailyActivity;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseStudent;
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
import com.example.english_app.service.subscription.PlanAccessService;
import lombok.RequiredArgsConstructor;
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

    /**
     * The teacher's courses (with the teacher) and the active enrollments in them (with student and course): what
     * most panels start from, read once when the overview loads them all.
     */
    public record Scope(List<Course> courses, List<Long> courseIds, List<CourseStudent> activeEnrollments) {
        public Set<Long> activeStudentIds() {
            return activeEnrollments.stream().map(cs -> cs.getStudent().getId()).collect(Collectors.toSet());
        }
    }

    public Scope scope(Long teacherId) {
        return scope(teacherId, null);
    }

    /**
     * Narrowed to one course when {@code courseId} is set; a course the teacher does not run gives an empty scope, so
     * ids cannot be probed.
     */
    public Scope scope(Long teacherId, Long courseId) {
        List<Course> courses = courseRepository.findByTeacherIdOrderByIdAsc(teacherId);
        if (courseId != null) {
            courses = courses.stream().filter(course -> courseId.equals(course.getId())).toList();
        }
        List<Long> courseIds = courses.stream().map(Course::getId).toList();
        return new Scope(courses, courseIds,
                courseIds.isEmpty() ? List.of() : courseStudentRepository.findActiveInCourses(courseIds));
    }

    public List<ActivityDay> submissionActivity(Long teacherId, int days) {
        return submissionActivity(teacherId, days, LocalDate.now());
    }

    public List<ActivityDay> submissionActivity(Scope scope, int days) {
        return submissionActivity(scope, days, LocalDate.now());
    }

    List<ActivityDay> submissionActivity(Long teacherId, int days, LocalDate today) {
        return submissionActivity(scope(teacherId), days, today);
    }

    /** One row per day, oldest first, today last; days without anything are zeros. */
    List<ActivityDay> submissionActivity(Scope scope, int days, LocalDate today) {
        int span = Math.max(1, Math.min(days, MAX_DAYS));
        LocalDate first = today.minusDays(span - 1L);
        Map<LocalDate, long[]> byDay = new LinkedHashMap<>();
        for (int i = 0; i < span; i++) {
            byDay.put(first.plusDays(i), new long[4]);
        }
        List<Long> courseIds = scope.courseIds();
        if (!courseIds.isEmpty()) {
            LocalDateTime from = first.atStartOfDay();
            submissionRepository.findSubmittedTimes(courseIds, from).forEach(at -> count(byDay, at, 0));
            submissionRepository.findGradedTimes(courseIds, from).forEach(at -> count(byDay, at, 1));
            Set<Long> students = scope.activeStudentIds();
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

    public List<SkillSummary> skillSummary(Long teacherId) {
        return skillSummary(teacherId, LocalDateTime.now());
    }

    public List<SkillSummary> skillSummary(Scope scope) {
        return skillSummary(scope.courseIds(), LocalDateTime.now());
    }

    List<SkillSummary> skillSummary(Long teacherId, LocalDateTime now) {
        return skillSummary(courseIds(teacherId), now);
    }

    /** Every kind of assignment, in ModuleType order; averages are rounded, null without gradings. */
    private List<SkillSummary> skillSummary(List<Long> courseIds, LocalDateTime now) {
        LocalDateTime currentFrom = now.minusDays(WINDOW_DAYS);
        Map<ModuleType, double[]> totals = new EnumMap<>(ModuleType.class);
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

    public List<AtRiskStudent> atRiskStudents(Long teacherId, int limit) {
        return atRiskStudents(teacherId, limit, LocalDateTime.now());
    }

    public List<AtRiskStudent> atRiskStudents(Scope scope, int limit) {
        return atRiskStudents(scope, limit, LocalDateTime.now());
    }

    List<AtRiskStudent> atRiskStudents(Long teacherId, int limit, LocalDateTime now) {
        return atRiskStudents(scope(teacherId), limit, now);
    }

    /**
     * Each flagged student once, with every reason in every course and the worst of them (AtRiskReason order) up
     * front; worst reasons first, then the larger value (more idle days, more late work, lower score).
     */
    private List<AtRiskStudent> atRiskStudents(Scope scope, int limit, LocalDateTime now) {
        Map<Long, List<Flagged>> byStudent = flaggedEnrollments(scope, now).stream()
                .collect(Collectors.groupingBy(flagged -> flagged.enrollment().getStudent().getId()));
        return byStudent.values().stream()
                .map(TeacherDashboardService::merge)
                .sorted(RISK_ORDER)
                .limit(clamp(limit))
                .toList();
    }

    /** An active enrollment with the reasons it is flagged, and the student's last day of study (null: never). */
    public record Flagged(CourseStudent enrollment, List<RiskSignal> signals, LocalDate lastActiveOn) {
    }

    /** Every active enrollment of the scope that has at least one reason to be flagged. */
    public List<Flagged> flaggedEnrollments(Scope scope, LocalDateTime now) {
        List<Long> courseIds = scope.courseIds();
        List<CourseStudent> enrollments = scope.activeEnrollments();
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

        List<Flagged> flagged = new ArrayList<>();
        for (CourseStudent enrollment : enrollments) {
            List<RiskSignal> signals = signals(enrollment, today, lastActive, plans, scores, late);
            if (!signals.isEmpty()) {
                flagged.add(new Flagged(enrollment, signals, lastActive.get(enrollment.getStudent().getId())));
            }
        }
        return flagged;
    }

    private static final Comparator<RiskSignal> SIGNAL_ORDER = Comparator
            .comparing(RiskSignal::reason)
            .thenComparing(signal -> signal.reason() == AtRiskReason.LOW_SCORE
                    ? signal.value() : -(signal.value() == null ? 0 : signal.value()));

    private static final Comparator<AtRiskStudent> RISK_ORDER = Comparator
            .comparing((AtRiskStudent student) -> student.reasons().get(0), SIGNAL_ORDER)
            .thenComparing(AtRiskStudent::fullName, Comparator.nullsLast(Comparator.naturalOrder()));

    private static AtRiskStudent merge(List<Flagged> flagged) {
        CourseStudent enrollment = flagged.get(0).enrollment();
        List<RiskSignal> signals = flagged.stream().flatMap(f -> f.signals().stream()).sorted(SIGNAL_ORDER).toList();
        RiskSignal worst = signals.get(0);
        return new AtRiskStudent(enrollment.getStudent().getId(), enrollment.getStudent().getFullName(),
                enrollment.getStudent().getAvatarUrl(), worst.courseId(), worst.courseName(), worst.reason(),
                worst.value(), signals, flagged.get(0).lastActiveOn());
    }

    /**
     * A plan that no longer covers the course is the only reason given, as the others follow from it; otherwise
     * idleness, late or missed work and a low average are all reported.
     */
    private List<RiskSignal> signals(CourseStudent enrollment, LocalDate today, Map<Long, LocalDate> lastActive,
            Map<Long, PlanName> plans, Map<String, double[]> scores, Map<String, Integer> late) {
        Long studentId = enrollment.getStudent().getId();
        Course course = enrollment.getCourse();
        PlanName required = course.getRequiredPlan() == null ? PlanName.BASIC : course.getRequiredPlan();
        if (!plans.getOrDefault(studentId, PlanName.BASIC).covers(required)) {
            return List.of(signal(course, AtRiskReason.NO_PLAN, null));
        }
        List<RiskSignal> signals = new ArrayList<>();
        LocalDate since = lastActive.getOrDefault(studentId, enrollment.getJoinedAt().toLocalDate());
        long idle = ChronoUnit.DAYS.between(since, today);
        if (idle >= INACTIVE_DAYS) {
            signals.add(signal(course, AtRiskReason.INACTIVE, (int) idle));
        }
        String key = key(studentId, course.getId());
        int lateCount = late.getOrDefault(key, 0);
        if (lateCount >= LATE_THRESHOLD) {
            signals.add(signal(course, AtRiskReason.LATE_SUBMISSIONS, lateCount));
        }
        double[] score = scores.get(key);
        if (score != null && score[1] >= MIN_GRADED_FOR_LOW_SCORE && score[0] / score[1] < LOW_SCORE) {
            signals.add(signal(course, AtRiskReason.LOW_SCORE, (int) Math.round(score[0] / score[1])));
        }
        return signals;
    }

    private static RiskSignal signal(Course course, AtRiskReason reason, Integer value) {
        return new RiskSignal(reason, value, course.getId(), course.getName());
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
    public List<RecentActivity> recentActivity(Long teacherId, int limit) {
        return recentActivity(courseIds(teacherId), limit);
    }

    public List<RecentActivity> recentActivity(Scope scope, int limit) {
        return recentActivity(scope.courseIds(), limit);
    }

    private List<RecentActivity> recentActivity(List<Long> courseIds, int limit) {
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
    public List<FinalResult> recentFinalAssessments(Long teacherId, int limit) {
        return recentFinalAssessments(scope(teacherId), limit);
    }

    public List<FinalResult> recentFinalAssessments(Scope scope, int limit) {
        Map<Long, CourseStudent> byStudent = new HashMap<>();
        scope.activeEnrollments().forEach(cs -> byStudent.putIfAbsent(cs.getStudent().getId(), cs));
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

    public CommonMistakes commonMistakes(Long teacherId) {
        return commonMistakes(scope(teacherId), LocalDateTime.now());
    }

    public CommonMistakes commonMistakes(Scope scope) {
        return commonMistakes(scope, LocalDateTime.now());
    }

    /** The most missed words (all time) and the weakest sounds with enough practice (last 30 days). */
    CommonMistakes commonMistakes(Scope scope, LocalDateTime now) {
        Set<Long> students = scope.activeStudentIds();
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

    private static String key(Long a, Long b) {
        return a + ":" + b;
    }
}
