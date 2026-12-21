package com.example.english_app.service.demo;

import com.example.english_app.dto.response.demo.DemoCourseFillResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.service.course.AssignmentDeadlines;
import com.example.english_app.service.course.CourseReviewStatsService;
import com.example.english_app.service.demo.DemoCourseCatalog.CourseSpec;
import com.example.english_app.service.demo.DemoCourseCatalog.WeekTheme;
import com.example.english_app.service.demo.DemoCourseStore.ActivityRow;
import com.example.english_app.service.demo.DemoCourseStore.AnswerRow;
import com.example.english_app.service.demo.DemoCourseStore.AssignmentRow;
import com.example.english_app.service.demo.DemoCourseStore.AttemptRow;
import com.example.english_app.service.demo.DemoCourseStore.AttendanceRow;
import com.example.english_app.service.demo.DemoCourseStore.CourseRow;
import com.example.english_app.service.demo.DemoCourseStore.EnrollmentRow;
import com.example.english_app.service.demo.DemoCourseStore.ExistingAssignment;
import com.example.english_app.service.demo.DemoCourseStore.ExistingCourse;
import com.example.english_app.service.demo.DemoCourseStore.ExistingLive;
import com.example.english_app.service.demo.DemoCourseStore.ExistingWeek;
import com.example.english_app.service.demo.DemoCourseStore.ExtensionRow;
import com.example.english_app.service.demo.DemoCourseStore.Exercise;
import com.example.english_app.service.demo.DemoCourseStore.Item;
import com.example.english_app.service.demo.DemoCourseStore.Named;
import com.example.english_app.service.demo.DemoCourseStore.PronunciationRow;
import com.example.english_app.service.demo.DemoCourseStore.RequestRow;
import com.example.english_app.service.demo.DemoCourseStore.ReviewRow;
import com.example.english_app.service.demo.DemoCourseStore.SubmissionRow;
import com.example.english_app.service.demo.DemoCourseStore.TopicWords;
import com.example.english_app.service.demo.DemoCourseStore.WeekRow;
import com.example.english_app.service.demo.DemoCourseStore.Word;
import com.example.english_app.service.subscription.PlanAccessService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Builds the demo teachers' courses the way the course services would have left them: dated weeks, activities on
 * real library content, an assignment per gradable activity of a published week, enrollments behind approved
 * requests, and submissions backed by real attempts or practice logs so the grading pages can open them.
 * Run it after billing is seeded: a paid course that is still running only takes students whose plan covers it,
 * or the daily plan-expiry job would remove them.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class DemoCourseSeeder {

    private static final int MAX_COURSES_PER_STUDENT = 2;
    private static final int MIN_TOPIC_WORDS = 4;
    private static final int MAX_TOPIC_WORDS = 8;
    private static final int PREPARED_WEEKS = 4;
    private static final int LIVE_MINUTES = 90;
    private static final LocalTime LIVE_START = LocalTime.of(19, 30);
    private static final int ID_CHUNK = 500;
    private static final String[] GAME_TYPES = {"LISTEN_CHOOSE", "WORD_SCRAMBLE", "FILL_CONTEXT"};
    private static final DateTimeFormatter JSON_TIME = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final int FILL_COURSES_PER_STUDENT = 4;
    private static final int REVIEW_DUE_DAYS = 3;

    private final DemoCourseStore store;
    private final PlanAccessService planAccessService;
    private final TransactionTemplate transactions;
    private final ObjectMapper objectMapper;
    private final CourseReviewStatsService reviewStats;
    private final Clock clock;

    /** Deletes every course (and all its child rows) whose teacher is in teacherIds. Called before the users are purged. */
    void purgeCoursesOf(List<Long> teacherIds) {
        transactions.executeWithoutResult(status -> store.deleteCourses(store.courseIdsOfTeachers(teacherIds)));
    }

    /** Creates courses for the given (already existing) teachers and enrolls some of the students. */
    DemoCourseResult seed(List<Long> teacherIds, List<DemoStudent> students, LocalDate today, Random random) {
        if (teacherIds.isEmpty()) {
            return new DemoCourseResult(0, 0, 0, 0, 0);
        }
        Build build = new Build(today, LocalDateTime.now(clock), random, loadContent(), students, Map.of(),
                MAX_COURSES_PER_STUDENT);
        for (int i = 0; i < DemoCourseCatalog.COURSES.size(); i++) {
            build.course(i, DemoCourseCatalog.COURSES.get(i), teacherIds.get(i % teacherIds.size()));
        }
        transactions.executeWithoutResult(status -> build.write());
        DemoCourseResult result = new DemoCourseResult(build.courses.size(), build.enrollments.size(),
                build.requests.size(), build.assignments.size(), build.submissions.size());
        log.info("Demo courses seeded: {}", result);
        return result;
    }

    /**
     * Fills the courses real teachers run (those the seeder did not create) with the seeded learners: the weeks
     * still missing, enrollments and requests, submissions, extensions, live attendance and teacher reviews. Weeks,
     * activities and students already there are kept; a rerun only adds what is still missing.
     */
    DemoCourseFillResponse fillRealCourses(Random random) {
        long started = System.currentTimeMillis();
        // Running paid courses first: few learners hold a plan that covers them.
        List<ExistingCourse> targets = store.realCourses().stream()
                .sorted(Comparator.comparingInt((ExistingCourse course) -> fillOrder(course.status()))
                        .thenComparing(ExistingCourse::plan, Comparator.reverseOrder()))
                .toList();
        List<Long> ids = targets.stream().map(ExistingCourse::id).toList();
        Map<Long, List<ExistingWeek>> weeks = store.weeks(ids).stream()
                .collect(Collectors.groupingBy(ExistingWeek::courseId));
        Map<Long, List<ExistingAssignment>> assignments = store.assignments(ids).stream()
                .collect(Collectors.groupingBy(ExistingAssignment::courseId));
        Map<Long, List<ExistingLive>> lives = store.finishedLiveSessions(ids).stream()
                .collect(Collectors.groupingBy(ExistingLive::courseId));
        Map<Long, Set<Long>> taken = store.takenStudents(ids);
        Map<Long, String> words = store.words(assignments.values().stream().flatMap(List::stream)
                .flatMap(a -> parseIds(a.vocabularyIdsJson()).stream()).distinct().toList());

        Build build = new Build(LocalDate.now(clock), LocalDateTime.now(clock), random, loadContent(),
                store.seededLearners(), store.activeEnrollmentCounts(), FILL_COURSES_PER_STUDENT);
        build.keepStudying = true;
        for (ExistingCourse course : targets) {
            build.existing(course, weeks.getOrDefault(course.id(), List.of()),
                    assignments.getOrDefault(course.id(), List.of()), lives.getOrDefault(course.id(), List.of()),
                    taken.getOrDefault(course.id(), Set.of()), words);
        }
        transactions.executeWithoutResult(status -> build.write());
        // Review stats are read back from the submissions just written, as the review job does.
        List<ReviewRow> reviews = build.reviews();
        Integer insertedReviews = transactions.execute(status -> store.insertReviews(reviews));
        DemoCourseFillResponse result = new DemoCourseFillResponse(targets.size(), build.weeks.size(),
                build.assignments.size(), build.enrollments.size(), build.requests.size(), build.submissions.size(),
                build.extensions.size(), build.attendance.size(), insertedReviews == null ? 0 : insertedReviews,
                System.currentTimeMillis() - started);
        log.info("Real courses filled with demo learners: {}", result);
        return result;
    }

    private static int fillOrder(String status) {
        return switch (status) {
            case "IN_PROGRESS" -> 0;
            case "ENROLLING" -> 1;
            default -> 2;
        };
    }

    private List<Long> parseIds(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            List<Long> ids = new ArrayList<>();
            objectMapper.readTree(json).forEach(node -> ids.add(node.asLong()));
            return ids;
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }

    private Content loadContent() {
        Map<PracticeSkill, Map<CefrLevel, List<Exercise>>> exercises = new EnumMap<>(PracticeSkill.class);
        for (Exercise exercise : store.publishedExercises()) {
            exercises.computeIfAbsent(exercise.skill(), skill -> new EnumMap<>(CefrLevel.class))
                    .computeIfAbsent(exercise.level(), level -> new ArrayList<>()).add(exercise);
        }
        return new Content(exercises, store.playableTopics(MIN_TOPIC_WORDS, MAX_TOPIC_WORDS), store.exampleWords(),
                store.publicScenarios(), new HashMap<>());
    }

    private record Content(Map<PracticeSkill, Map<CefrLevel, List<Exercise>>> exercises, List<TopicWords> topics,
                           List<Named> exampleWords, List<Named> scenarios, Map<Long, List<Item>> items) {

        Exercise byId(long id) {
            return exercises.values().stream().flatMap(byLevel -> byLevel.values().stream())
                    .flatMap(List::stream).filter(exercise -> exercise.id() == id).findFirst().orElse(null);
        }

        /** The course's level first, then the nearest levels, so a sparse library still fills the plan. */
        Exercise exercise(PracticeSkill skill, CefrLevel level, int index) {
            Map<CefrLevel, List<Exercise>> byLevel = exercises.get(skill);
            if (byLevel == null) return null;
            for (int distance = 0; distance < CefrLevel.values().length; distance++) {
                for (int sign : new int[]{-1, 1}) {
                    int ordinal = level.ordinal() + sign * distance;
                    if (ordinal < 0 || ordinal >= CefrLevel.values().length) continue;
                    List<Exercise> list = byLevel.get(CefrLevel.values()[ordinal]);
                    if (list != null && !list.isEmpty()) return list.get(Math.floorMod(index, list.size()));
                }
            }
            return null;
        }
    }

    /** A filled course: its newly enrolled members get the teacher's periodic reviews. */
    private record Filled(ExistingCourse course, PlanName plan, List<Member> members) {
    }

    private record PlannedAssignment(AssignmentRow row, LocalDate activityDate, Exercise exercise, TopicWords topic,
                                     Long exampleWordId) {
    }

    private record Member(DemoStudent student, LocalDateTime joinedAt, LocalDate activeThrough, double diligence,
                          double accuracy, boolean active) {
    }

    /** Ids come from the real sequences in chunks, so rows can reference each other before anything is written. */
    private final class IdPool {
        private final String table;
        private final Deque<Long> ids = new ArrayDeque<>();

        IdPool(String table) {
            this.table = table;
        }

        long next() {
            if (ids.isEmpty()) ids.addAll(store.reserveIds(table, ID_CHUNK));
            return ids.pop();
        }
    }

    private final class Build {
        private final LocalDate today;
        private final LocalDateTime now;
        private final LocalDate monday;
        private final Random random;
        private final Content content;
        private final List<DemoStudent> students;
        private final Map<Long, PlanName> plans;
        private final Map<Long, Integer> coursesPerStudent;
        private final int maxCoursesPerStudent;
        /**
         * Filling real courses after the reseed: members of a course still running keep doing its work up to today,
         * though their own practice history stops on the day of the reseed.
         */
        private boolean keepStudying;
        private final IdPool courseIds = new IdPool("courses");
        private final IdPool weekIds = new IdPool("course_weeks");
        private final IdPool activityIds = new IdPool("course_week_activities");
        private final IdPool assignmentIds = new IdPool("assignments");
        private final IdPool attemptIds = new IdPool("skill_exercise_attempts");
        private final IdPool logIds = new IdPool("pronunciation_practice_logs");
        private int featuredOrder = 0;

        final List<CourseRow> courses = new ArrayList<>();
        final List<WeekRow> weeks = new ArrayList<>();
        final List<ActivityRow> activities = new ArrayList<>();
        final List<AssignmentRow> assignments = new ArrayList<>();
        final List<EnrollmentRow> enrollments = new ArrayList<>();
        final List<RequestRow> requests = new ArrayList<>();
        final List<AttemptRow> attempts = new ArrayList<>();
        final List<AnswerRow> answers = new ArrayList<>();
        final List<PronunciationRow> pronunciationLogs = new ArrayList<>();
        final List<SubmissionRow> submissions = new ArrayList<>();
        final List<AttendanceRow> attendance = new ArrayList<>();
        final List<ExtensionRow> extensions = new ArrayList<>();
        final List<Filled> filled = new ArrayList<>();

        Build(LocalDate today, LocalDateTime now, Random random, Content content, List<DemoStudent> students,
              Map<Long, Integer> coursesPerStudent, int maxCoursesPerStudent) {
            this.today = today;
            this.coursesPerStudent = new HashMap<>(coursesPerStudent);
            this.maxCoursesPerStudent = maxCoursesPerStudent;
            this.now = now;
            this.monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            this.random = random;
            this.content = content;
            this.students = students;
            this.plans = planAccessService.currentPlans(students.stream().map(DemoStudent::id).toList());
        }

        void course(int index, CourseSpec spec, long teacherId) {
            LocalDate start = monday.plusWeeks(spec.startWeekOffset());
            LocalDate end = start.plusWeeks(spec.weeks()).minusDays(1);
            LocalDate openAt = start.minusWeeks(spec.draft() ? 5 : 3);
            CourseStatus status = spec.draft() ? CourseStatus.DRAFT
                    : end.isBefore(today) ? CourseStatus.ENDED
                    : start.isAfter(today) ? CourseStatus.ENROLLING : CourseStatus.IN_PROGRESS;
            long courseId = courseIds.next();
            LocalDateTime createdAt = openAt.minusDays(5 + random.nextInt(10)).atTime(9, random.nextInt(60));
            courses.add(new CourseRow(courseId, teacherId, spec.name(), spec.shortDescription(), spec.description(),
                    spec.cefr().name(), spec.plan().name(), spec.maxStudents(), status.name(), openAt,
                    start.minusDays(1), start, end, spec.featured(), spec.featured() ? ++featuredOrder : null,
                    createdAt));

            boolean running = status == CourseStatus.ENDED || status == CourseStatus.IN_PROGRESS;
            int weekCount = running ? spec.weeks() : Math.min(PREPARED_WEEKS, spec.weeks());
            List<PlannedAssignment> planned = new ArrayList<>();
            List<ActivityRow> liveSessions = new ArrayList<>();
            for (int n = 1; n <= weekCount; n++) {
                week(index, spec.cefr(), spec.plan(), courseId, teacherId, n, start.plusWeeks(n - 1L), running,
                        createdAt, planned, liveSessions);
            }
            if (status == CourseStatus.DRAFT) return;
            List<Member> members = enroll(courseId, teacherId, status, start, openAt, spec.cefr(), spec.plan(),
                    spec.maxStudents(), Set.of());
            loadItems(planned);
            for (PlannedAssignment assignment : planned) {
                submit(assignment, members, teacherId, start);
            }
            for (ActivityRow live : liveSessions) {
                attend(live, members);
            }
        }

        private void week(int courseIndex, CefrLevel level, PlanName plan, long courseId, long teacherId, int number,
                          LocalDate weekStart, boolean running, LocalDateTime courseCreatedAt,
                          List<PlannedAssignment> planned, List<ActivityRow> liveSessions) {
            WeekTheme theme = DemoCourseCatalog.THEMES.get((number - 1) % DemoCourseCatalog.THEMES.size());
            LocalDateTime publishedAt = weekStart.minusDays(1).atTime(20, random.nextInt(60));
            boolean published = running && publishedAt.isBefore(now);
            long weekId = weekIds.next();
            LocalDateTime createdAt = published ? publishedAt.minusDays(1 + random.nextInt(4)) : courseCreatedAt;
            if (createdAt.isBefore(courseCreatedAt)) createdAt = courseCreatedAt;
            weeks.add(new WeekRow(weekId, courseId, number, weekStart, theme.title(), theme.goal(),
                    published ? "PUBLISHED" : "DRAFT", published ? publishedAt : null, teacherId, createdAt));

            int seed = courseIndex * 7 + number;
            List<ActivityRow> weekActivities = new ArrayList<>();
            Map<Long, PlannedAssignment> pending = new LinkedHashMap<>();

            TopicWords topic = content.topics().isEmpty() ? null
                    : content.topics().get(Math.floorMod(seed * 3, content.topics().size()));
            if (topic != null) {
                ActivityRow row = activity(weekId, 1, "VOCABULARY", topic.topicId(), wordIds(topic),
                        "Từ vựng: " + topic.name(), "Hoàn thành tất cả từ trong danh sách trước Chủ nhật.",
                        0, teacherId, createdAt);
                weekActivities.add(row);
                pending.put(row.id(), new PlannedAssignment(null, weekStart, null, topic, null));
            }
            addExercise(weekActivities, pending, weekId, 2, PracticeSkill.GRAMMAR, level, seed, "Ngữ pháp: ",
                    teacherId, createdAt, weekStart);
            addExercise(weekActivities, pending, weekId, 3, PracticeSkill.READING, level, seed, "Đọc hiểu: ",
                    teacherId, createdAt, weekStart);
            addExercise(weekActivities, pending, weekId, 4, PracticeSkill.LISTENING, level, seed, "Nghe hiểu: ",
                    teacherId, createdAt, weekStart);
            if (!content.exampleWords().isEmpty() && number % 2 == 0) {
                Named word = content.exampleWords().get(Math.floorMod(seed * 11, content.exampleWords().size()));
                ActivityRow row = activity(weekId, 5, "PRONUNCIATION", word.id(), null,
                        "Phát âm: " + word.name(), "Ghi âm và đạt từ 70 điểm trở lên.", 0, teacherId, createdAt);
                weekActivities.add(row);
                pending.put(row.id(), new PlannedAssignment(null, weekStart.plusDays(4), null, null, word.id()));
            }
            // A speaking result needs a full evaluated session; only weeks nobody has finished yet carry one.
            if (!content.scenarios().isEmpty() && number % 2 == 1 && !weekStart.isBefore(monday)) {
                Named scenario = content.scenarios().get(Math.floorMod(seed * 5, content.scenarios().size()));
                weekActivities.add(activity(weekId, 5, "SPEAKING", scenario.id(), null,
                        "Luyện nói: " + scenario.name(), "Hoàn thành hội thoại và xem nhận xét của AI.", 1,
                        teacherId, createdAt));
            }
            if (plan == PlanName.PRO_MAX) {
                ActivityRow live = live(weekId, weekStart, number, teacherId, createdAt);
                weekActivities.add(live);
                if ("COMPLETED".equals(live.liveStatus())) liveSessions.add(live);
            }
            activities.addAll(weekActivities);
            if (!published) return;
            for (ActivityRow activity : weekActivities) {
                if ("LIVE_SESSION".equals(activity.type())) continue;
                LocalDate activityDate = weekStart.plusDays(activity.dayOfWeek() - 1L);
                LocalDateTime deadline = AssignmentDeadlines.forActivity(weekStart, activity.dayOfWeek(), null);
                AssignmentRow row = new AssignmentRow(assignmentIds.next(), courseId, teacherId, activity.title(),
                        activity.note(), activity.type(), activity.refId(), activity.vocabularyIdsJson(),
                        activityDate.atStartOfDay(), deadline, activity.id(), publishedAt);
                assignments.add(row);
                PlannedAssignment pendingPlan = pending.get(activity.id());
                if (pendingPlan != null) {
                    planned.add(new PlannedAssignment(row, activityDate, pendingPlan.exercise(), pendingPlan.topic(),
                            pendingPlan.exampleWordId()));
                }
            }
        }

        private void addExercise(List<ActivityRow> weekActivities, Map<Long, PlannedAssignment> pending, long weekId,
                                 int day, PracticeSkill skill, CefrLevel level, int seed, String prefix,
                                 long teacherId, LocalDateTime createdAt, LocalDate weekStart) {
            Exercise exercise = content.exercise(skill, level, seed);
            if (exercise == null) return;
            ActivityRow row = activity(weekId, day, skill.name(), exercise.id(), null, prefix + exercise.title(),
                    null, 0, teacherId, createdAt);
            weekActivities.add(row);
            pending.put(row.id(), new PlannedAssignment(null, weekStart.plusDays(day - 1L), exercise, null, null));
        }

        private ActivityRow activity(long weekId, int day, String type, Long refId, String vocabularyIds,
                                     String title, String note, int sortOrder, long teacherId,
                                     LocalDateTime createdAt) {
            return new ActivityRow(activityIds.next(), weekId, day, type, refId, vocabularyIds, null,
                    truncate(title, 200), note, null, null, null, null, null, null, null, sortOrder, null,
                    teacherId, createdAt);
        }

        private ActivityRow live(long weekId, LocalDate weekStart, int number, long teacherId,
                                 LocalDateTime createdAt) {
            LocalDateTime startsAt = weekStart.plusDays(5).atTime(LIVE_START);
            LocalDateTime endsAt = startsAt.plusMinutes(LIVE_MINUTES);
            boolean done = endsAt.isBefore(now);
            String recording = done && random.nextDouble() < 0.6
                    ? "https://drive.google.com/file/d/" + randomCode(28) + "/view" : null;
            return new ActivityRow(activityIds.next(), weekId, 6, "LIVE_SESSION", null, null, null,
                    "Buổi học trực tuyến tuần " + number, "Chữa bài tập trong tuần và luyện nói theo nhóm.",
                    LIVE_START, LIVE_MINUTES, "https://meet.google.com/" + randomCode(3) + "-" + randomCode(4) + "-"
                    + randomCode(3), recording, startsAt, endsAt, done ? "COMPLETED" : "SCHEDULED", 2, null,
                    teacherId, createdAt);
        }

        /** cefr null: any level may join. Students in {@code taken} already hold a seat or a request. */
        private List<Member> enroll(long courseId, long teacherId, CourseStatus status, LocalDate start,
                                    LocalDate openAt, CefrLevel cefr, PlanName plan, int maxStudents,
                                    Set<Long> taken) {
            boolean enrolling = status == CourseStatus.ENROLLING;
            int recentDays = keepStudying ? 30 : 14;
            boolean checkPlan = status != CourseStatus.ENDED && plan != PlanName.BASIC;
            LocalDate joinBefore = enrolling ? today : start.plusDays(7);
            List<DemoStudent> candidates = students.stream()
                    .filter(s -> s.lastActiveDay() != null)
                    .filter(s -> s.joinedAt().toLocalDate().isBefore(joinBefore))
                    .filter(s -> enrolling ? !s.lastActiveDay().isBefore(today.minusDays(recentDays))
                            : !s.lastActiveDay().isBefore(start))
                    .filter(s -> cefr == null || Math.abs(s.level().ordinal() - cefr.ordinal()) <= 1)
                    .filter(s -> coursesPerStudent.getOrDefault(s.id(), 0) < maxCoursesPerStudent)
                    .filter(s -> !taken.contains(s.id()))
                    .filter(s -> !checkPlan || plans.getOrDefault(s.id(), PlanName.BASIC).covers(plan))
                    .collect(Collectors.toCollection(ArrayList::new));
            Collections.shuffle(candidates, random);

            // Fixed per course, so filling a course again only tops it up to the same size.
            double share = new Random(courseId).nextDouble();
            double fill = enrolling ? 0.25 + share * 0.25 : 0.6 + share * 0.35;
            // An enrolling course keeps some candidates back for the requests still waiting for the teacher.
            int waiting = enrolling ? Math.min(4, candidates.size() / 3) : 0;
            int target = Math.min(candidates.size() - waiting, (int) Math.round(maxStudents * fill) - taken.size());
            if (target <= 0) return List.of();
            LocalDateTime windowStart = openAt.atTime(8, 0);
            LocalDateTime windowEnd = enrolling ? now.minusHours(2) : start.plusDays(5).atTime(22, 0);
            if (windowEnd.isAfter(now)) windowEnd = now.minusHours(2);

            List<Member> members = new ArrayList<>();
            int next = 0;
            for (; next < candidates.size() && members.size() < target; next++) {
                DemoStudent student = candidates.get(next);
                LocalDateTime earliest = later(windowStart, student.joinedAt().plusHours(6));
                if (!earliest.isBefore(windowEnd)) continue;
                LocalDateTime joinedAt = between(earliest, windowEnd);
                LocalDateTime requestedAt = later(student.joinedAt().plusHours(1),
                        joinedAt.minusMinutes(60 + random.nextInt(30 * 60)));
                requests.add(new RequestRow(courseId, student.id(), "APPROVED", message(), null, teacherId,
                        requestedAt, joinedAt));
                LocalDate activeThrough = keepStudying && status != CourseStatus.ENDED ? today
                        : student.lastActiveDay();
                String enrollmentStatus = "ACTIVE";
                LocalDateTime updatedAt = joinedAt;
                if (status == CourseStatus.IN_PROGRESS && random.nextDouble() < 0.08) {
                    LocalDateTime leftAt = between(joinedAt.plusDays(7), now.minusDays(1));
                    if (leftAt.isAfter(joinedAt) && leftAt.isBefore(now)) {
                        enrollmentStatus = "INACTIVE";
                        updatedAt = leftAt;
                        if (leftAt.toLocalDate().isBefore(activeThrough)) activeThrough = leftAt.toLocalDate();
                    }
                }
                enrollments.add(new EnrollmentRow(courseId, student.id(), enrollmentStatus, joinedAt, updatedAt));
                coursesPerStudent.merge(student.id(), 1, Integer::sum);
                int gap = cefr == null ? 0 : student.level().ordinal() - cefr.ordinal();
                double accuracy = 0.72 + gap * 0.12 + random.nextGaussian() * 0.07;
                members.add(new Member(student, joinedAt, activeThrough, 0.55 + random.nextDouble() * 0.4,
                        Math.max(0.3, Math.min(0.97, accuracy)), "ACTIVE".equals(enrollmentStatus)));
            }
            next = declineSome(candidates, next, courseId, teacherId, windowStart, enrolling);
            if (enrolling) addPending(candidates, next, courseId);
            return members;
        }

        private int declineSome(List<DemoStudent> candidates, int next, long courseId, long teacherId,
                                LocalDateTime windowStart, boolean enrolling) {
            int declined = random.nextInt(3);
            for (int i = 0; i < declined && next < candidates.size(); i++, next++) {
                DemoStudent student = candidates.get(next);
                LocalDateTime requestedAt = between(later(windowStart, student.joinedAt().plusHours(6)),
                        now.minusDays(2));
                if (!requestedAt.isBefore(now.minusDays(2))) continue;
                boolean cancelled = random.nextDouble() < 0.3;
                LocalDateTime decidedAt = later(requestedAt.plusHours(2 + random.nextInt(30)), requestedAt);
                if (decidedAt.isAfter(now)) decidedAt = now.minusHours(1);
                String note = DemoCourseCatalog.REJECT_NOTES.get(random.nextInt(DemoCourseCatalog.REJECT_NOTES.size()));
                requests.add(new RequestRow(courseId, student.id(), cancelled ? "CANCELLED" : "REJECTED", message(),
                        cancelled ? null : note, cancelled ? null : teacherId, requestedAt, decidedAt));
            }
            return next;
        }

        /** Requests still waiting; one is past the admin's overdue threshold so the alert has something to show. */
        private void addPending(List<DemoStudent> candidates, int next, long courseId) {
            int pending = 3 + random.nextInt(4);
            for (int i = 0; i < pending && next < candidates.size(); i++, next++) {
                DemoStudent student = candidates.get(next);
                long hoursAgo = i == 0 ? 60 + random.nextInt(24) : 1 + random.nextInt(40);
                LocalDateTime requestedAt = later(now.minusHours(hoursAgo), student.joinedAt().plusHours(1));
                requests.add(new RequestRow(courseId, student.id(), "PENDING", message(), null, null, requestedAt,
                        null));
            }
        }

        private void loadItems(List<PlannedAssignment> planned) {
            List<Long> missing = planned.stream().map(PlannedAssignment::exercise).filter(Objects::nonNull)
                    .map(Exercise::id).distinct().filter(id -> !content.items().containsKey(id)).toList();
            content.items().putAll(store.items(missing));
            missing.forEach(id -> content.items().putIfAbsent(id, List.of()));
        }

        private void submit(PlannedAssignment planned, List<Member> members, long teacherId, LocalDate courseStart) {
            AssignmentRow assignment = planned.row();
            int weekIndex = (int) ChronoUnit.WEEKS.between(courseStart, planned.activityDate());
            for (Member member : members) {
                if (member.joinedAt().toLocalDate().isAfter(planned.activityDate().plusDays(2))) continue;
                if (member.activeThrough().isBefore(planned.activityDate())) continue;
                if (random.nextDouble() >= member.diligence()) {
                    askForMoreTime(assignment, member, teacherId);
                    continue;
                }
                LocalDateTime submittedAt = submittedAt(planned, assignment, member);
                if (submittedAt == null) {
                    askForMoreTime(assignment, member, teacherId);
                    continue;
                }
                double accuracy = Math.min(0.98, member.accuracy() + weekIndex * 0.006);
                Result result = switch (assignment.moduleType()) {
                    case "VOCABULARY" -> vocabulary(planned, member, submittedAt, accuracy, assignment);
                    case "PRONUNCIATION" -> pronunciation(planned, member, submittedAt, accuracy);
                    default -> exercise(planned.exercise(), member, submittedAt, accuracy);
                };
                if (result == null) continue;
                LocalDateTime deadline = assignment.deadlineAt();
                if (submittedAt.isAfter(deadline) && random.nextDouble() < 0.4) {
                    deadline = extend(assignment, member, submittedAt, teacherId);
                }
                boolean late = AssignmentDeadlines.isLate(submittedAt, deadline, assignment.availableFrom(),
                        member.joinedAt());
                submissions.add(grade(assignment, member, result, submittedAt, late, teacherId));
            }
        }

        /** An approved extension asked for the day before the deadline, long enough to cover the late work. */
        private LocalDateTime extend(AssignmentRow assignment, Member member, LocalDateTime submittedAt,
                                     long teacherId) {
            LocalDateTime requestedDeadline = submittedAt.toLocalDate().plusDays(1 + random.nextInt(2))
                    .atTime(23, 59, 59);
            LocalDateTime askedAt = later(later(assignment.deadlineAt().minusHours(6 + random.nextInt(30)),
                    assignment.availableFrom()), member.joinedAt());
            LocalDateTime decidedAt = askedAt.plusHours(1 + random.nextInt(10));
            if (decidedAt.isAfter(submittedAt)) decidedAt = between(askedAt, submittedAt);
            extensions.add(new ExtensionRow(assignment.id(), member.student().id(), requestedDeadline,
                    extensionReason(), "APPROVED", teacherId, decidedAt, askedAt));
            return requestedDeadline;
        }

        /**
         * Work not handed in: while it is still open a few students ask for more time (waiting for the teacher);
         * after the deadline a few turned-down requests remain.
         */
        private void askForMoreTime(AssignmentRow assignment, Member member, long teacherId) {
            LocalDateTime deadline = assignment.deadlineAt();
            LocalDateTime opened = later(assignment.availableFrom(), member.joinedAt());
            if (deadline.isAfter(now) && opened.isBefore(now.minusHours(2)) && random.nextDouble() < 0.2) {
                extensions.add(new ExtensionRow(assignment.id(), member.student().id(),
                        deadline.plusDays(2 + random.nextInt(4)), extensionReason(), "REQUESTED", null, null,
                        between(opened, now.minusHours(1))));
            } else if (deadline.isBefore(now.minusDays(1)) && opened.isBefore(deadline.minusHours(12))
                    && random.nextDouble() < 0.08) {
                LocalDateTime askedAt = between(later(opened, deadline.minusDays(2)), deadline.minusHours(2));
                extensions.add(new ExtensionRow(assignment.id(), member.student().id(),
                        deadline.plusDays(3 + random.nextInt(5)), extensionReason(), "REJECTED", teacherId,
                        askedAt.plusHours(1 + random.nextInt(8)), askedAt));
            }
        }

        private String extensionReason() {
            return DemoCourseCatalog.EXTENSION_REASONS.get(random.nextInt(DemoCourseCatalog.EXTENSION_REASONS.size()));
        }

        /** Most work is done the evening it opens; some a day or two later, a few after the deadline. */
        private LocalDateTime submittedAt(PlannedAssignment planned, AssignmentRow assignment, Member member) {
            double roll = random.nextDouble();
            LocalDate day;
            if (roll < 0.84) {
                day = planned.activityDate();
            } else if (roll < 0.95) {
                day = planned.activityDate().plusDays(1 + random.nextInt(2));
            } else {
                day = assignment.deadlineAt().toLocalDate().plusDays(1 + random.nextInt(3));
            }
            LocalDateTime at = day.atTime(18 + random.nextInt(5), random.nextInt(60), random.nextInt(60));
            if (at.isBefore(member.joinedAt())) at = member.joinedAt().plusMinutes(30 + random.nextInt(600));
            if (at.isAfter(now) || at.toLocalDate().isAfter(member.activeThrough())) return null;
            return at;
        }

        private record Result(Long refId, String snapshot, int score) {
        }

        private Result exercise(Exercise exercise, Member member, LocalDateTime submittedAt, double accuracy) {
            List<Item> items = content.items().getOrDefault(exercise.id(), List.of());
            if (items.isEmpty()) return null;
            long attemptId = attemptIds.next();
            int correct = 0;
            for (Item item : items) {
                boolean right = random.nextDouble() < accuracy;
                if (right) correct++;
                answers.add(new AnswerRow(attemptId, item.id(), right ? item.expected() : wrongAnswer(item), right));
            }
            int duration = Math.min(1800, items.size() * (35 + random.nextInt(50)));
            int score = Math.round(100f * correct / items.size());
            Integer listens = exercise.skill() == PracticeSkill.LISTENING ? 1 + random.nextInt(3) : null;
            attempts.add(new AttemptRow(attemptId, exercise.id(), member.student().id(),
                    submittedAt.minusSeconds(duration), submittedAt, duration, listens, correct, items.size(), score));
            return new Result(attemptId, null, score);
        }

        private Result pronunciation(PlannedAssignment planned, Member member, LocalDateTime submittedAt,
                                     double accuracy) {
            int overall = clamp((int) Math.round(45 + accuracy * 45 + random.nextGaussian() * 6));
            long logId = logIds.next();
            pronunciationLogs.add(new PronunciationRow(logId, member.student().id(), planned.exampleWordId(), overall,
                    clamp(overall + random.nextInt(11) - 5), clamp(overall + random.nextInt(9) - 2),
                    random.nextDouble() < accuracy, submittedAt.minusSeconds(20 + random.nextInt(60))));
            return new Result(logId, null, overall);
        }

        /** The frozen word list VocabularyAssignmentService stores; rounds are not seeded, so roundId stays empty. */
        private Result vocabulary(PlannedAssignment planned, Member member, LocalDateTime submittedAt,
                                  double accuracy, AssignmentRow assignment) {
            List<Map<String, Object>> words = new ArrayList<>();
            LocalDateTime completedAt = submittedAt.minusMinutes(2L * planned.topic().words().size());
            int totalScore = 0;
            int totalDuration = 0;
            for (Word word : planned.topic().words()) {
                int score = clamp((int) Math.round(48 + accuracy * 48 + random.nextGaussian() * 8));
                List<String> wrong = new ArrayList<>();
                if (score < 100) {
                    for (String game : GAME_TYPES) {
                        if (random.nextDouble() > accuracy) wrong.add(game);
                    }
                }
                int duration = 30 + random.nextInt(60);
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("vocabularyId", word.id());
                entry.put("word", word.word());
                entry.put("roundId", null);
                entry.put("score", score);
                entry.put("attempts", score < 70 ? 2 : 1);
                entry.put("wrongGameTypes", wrong);
                entry.put("completedAt", JSON_TIME.format(completedAt));
                words.add(entry);
                completedAt = completedAt.plusSeconds(duration + 20L);
                totalScore += score;
                totalDuration += duration;
            }
            double average = Math.round(10.0 * totalScore / words.size()) / 10.0;
            Map<String, Object> snapshot = new LinkedHashMap<>();
            snapshot.put("version", 1);
            snapshot.put("assignedAt", JSON_TIME.format(assignment.createdAt()));
            snapshot.put("submittedAt", JSON_TIME.format(submittedAt));
            snapshot.put("wordCount", words.size());
            snapshot.put("averageScore", average);
            snapshot.put("totalDurationSeconds", totalDuration);
            snapshot.put("words", words);
            return new Result(null, json(snapshot), (int) Math.round(average));
        }

        /**
         * An auto-scored result is GRADED on submit; the teacher's comment later bumps the revision and sometimes
         * overrides the score. Recent work is mostly still uncommented, which is what the grading queue shows.
         */
        private SubmissionRow grade(AssignmentRow assignment, Member member, Result result,
                                    LocalDateTime submittedAt, boolean late, long teacherId) {
            boolean old = submittedAt.isBefore(now.minusDays(3));
            if (random.nextDouble() >= (old ? 0.7 : 0.25)) {
                return new SubmissionRow(assignment.id(), member.student().id(), result.refId(), result.snapshot(),
                        result.score(), result.score(), null, null, late, submittedAt, null, null, submittedAt, 1);
            }
            LocalDateTime commentedAt = submittedAt.plusHours(4 + random.nextInt(60));
            if (commentedAt.isAfter(now)) commentedAt = between(submittedAt, now);
            int score = result.score();
            Long overriddenBy = null;
            LocalDateTime overriddenAt = null;
            if (random.nextDouble() < 0.06) {
                score = clamp(score + (random.nextBoolean() ? 5 : 10) * (score > 90 ? -1 : 1));
                overriddenBy = teacherId;
                overriddenAt = commentedAt;
            }
            List<String> pool = score >= 85 ? DemoCourseCatalog.GOOD_COMMENTS
                    : score >= 65 ? DemoCourseCatalog.AVERAGE_COMMENTS : DemoCourseCatalog.WEAK_COMMENTS;
            return new SubmissionRow(assignment.id(), member.student().id(), result.refId(), result.snapshot(),
                    result.score(), score, overriddenBy, overriddenAt, late, submittedAt,
                    pool.get(random.nextInt(pool.size())), commentedAt, commentedAt, 2);
        }

        /** Only students who joined have a row (ON_TIME within 15 minutes of the start, LATE after); absence is no row. */
        private void attend(ActivityRow live, List<Member> members) {
            for (Member member : members) {
                LocalDate day = live.exactStartsAt().toLocalDate();
                if (member.joinedAt().isAfter(live.exactStartsAt()) || member.activeThrough().isBefore(day)) continue;
                double roll = random.nextDouble();
                if (roll >= 0.84) continue;
                boolean late = roll >= 0.72;
                LocalDateTime joinedAt = live.exactStartsAt().plusMinutes(late ? 16 + random.nextInt(20)
                        : random.nextInt(14) - 5L);
                attendance.add(new AttendanceRow(live.id(), member.student().id(), joinedAt,
                        late ? "LATE" : "ON_TIME", LIVE_MINUTES));
            }
        }

        void existing(ExistingCourse course, List<ExistingWeek> oldWeeks, List<ExistingAssignment> oldAssignments,
                      List<ExistingLive> oldLives, Set<Long> taken, Map<Long, String> words) {
            CourseStatus status = CourseStatus.valueOf(course.status());
            PlanName plan = PlanName.valueOf(course.plan());
            CefrLevel level = course.cefr() == null ? CefrLevel.A2 : course.cefr();
            LocalDate start = course.startDate();
            boolean running = status == CourseStatus.ENDED || status == CourseStatus.IN_PROGRESS;
            int totalWeeks = (int) Math.max(1, (ChronoUnit.DAYS.between(start, course.endDate()) + 7) / 7);
            int weekCount = running ? totalWeeks : Math.min(PREPARED_WEEKS, totalWeeks);
            Set<Integer> existingNumbers = oldWeeks.stream().map(ExistingWeek::weekNumber).collect(Collectors.toSet());
            List<PlannedAssignment> planned = new ArrayList<>();
            List<ActivityRow> liveSessions = new ArrayList<>();
            for (int n = 1; n <= weekCount; n++) {
                if (existingNumbers.contains(n)) continue;
                week((int) course.id(), level, plan, course.id(), course.teacherId(), n, start.plusWeeks(n - 1L),
                        running, course.createdAt(), planned, liveSessions);
            }
            for (ExistingAssignment assignment : oldAssignments) {
                PlannedAssignment rebuilt = existingPlan(course, level, assignment, words);
                if (rebuilt != null) planned.add(rebuilt);
            }
            for (ExistingLive live : oldLives) {
                liveSessions.add(new ActivityRow(live.activityId(), 0, 6, "LIVE_SESSION", null, null, null, "", null,
                        null, null, null, null, live.startsAt(), live.startsAt().plusMinutes(LIVE_MINUTES),
                        "COMPLETED", 2, null, course.teacherId(), live.startsAt()));
            }
            LocalDate openAt = course.enrollmentOpenAt() != null ? course.enrollmentOpenAt() : start.minusWeeks(3);
            List<Member> members = enroll(course.id(), course.teacherId(), status, start, openAt, course.cefr(), plan,
                    course.maxStudents(), taken);
            loadItems(planned);
            planned.sort(Comparator.comparing(PlannedAssignment::activityDate));
            for (PlannedAssignment assignment : planned) {
                submit(assignment, members, course.teacherId(), start);
            }
            for (ActivityRow live : liveSessions) {
                attend(live, members);
            }
            filled.add(new Filled(course, plan, members));
        }

        /** An assignment the teacher made: rebuilt from its stored content so the seeded learners can hand it in. */
        private PlannedAssignment existingPlan(ExistingCourse course, CefrLevel level, ExistingAssignment assignment,
                                               Map<Long, String> words) {
            LocalDateTime availableFrom = assignment.availableFrom() != null ? assignment.availableFrom()
                    : assignment.createdAt();
            LocalDateTime deadline = assignment.deadlineAt() != null ? assignment.deadlineAt()
                    : availableFrom.toLocalDate().plusDays(6).atTime(23, 59, 59);
            AssignmentRow row = new AssignmentRow(assignment.id(), course.id(), course.teacherId(), "", null,
                    assignment.moduleType(), assignment.refId(), assignment.vocabularyIdsJson(), availableFrom,
                    deadline, 0L, assignment.createdAt());
            LocalDate day = availableFrom.toLocalDate();
            return switch (assignment.moduleType()) {
                case "READING", "LISTENING", "GRAMMAR" -> {
                    Exercise exercise = content.byId(assignment.refId());
                    yield new PlannedAssignment(row, day, exercise != null ? exercise : new Exercise(
                            assignment.refId(), PracticeSkill.valueOf(assignment.moduleType()), level, ""), null, null);
                }
                case "VOCABULARY" -> {
                    List<Word> list = parseIds(assignment.vocabularyIdsJson()).stream().filter(words::containsKey)
                            .map(id -> new Word(id, words.get(id))).toList();
                    yield list.isEmpty() ? null
                            : new PlannedAssignment(row, day, null, new TopicWords(assignment.refId(), "", list), null);
                }
                case "PRONUNCIATION" -> new PlannedAssignment(row, day, null, null, assignment.refId());
                default -> null;
            };
        }

        /**
         * The reviews the daily job opens for Pro Max courses (each ended week, every fourth week, the whole course),
         * for the members this run added. Older ones are mostly published; the latest still wait for the teacher.
         */
        List<ReviewRow> reviews() {
            List<ReviewRow> rows = new ArrayList<>();
            for (Filled course : filled) {
                if (course.plan() != PlanName.PRO_MAX) continue;
                long courseId = course.course().id();
                List<Member> active = course.members().stream().filter(Member::active).toList();
                Set<Long> seeded = active.stream().map(member -> member.student().id()).collect(Collectors.toSet());
                // Students already in the course get an open review for the new weeks too: otherwise the review job
                // would open them itself, already overdue, and alert the teacher and every admin.
                List<Member> others = store.activeMembers(courseId).entrySet().stream()
                        .filter(entry -> !seeded.contains(entry.getKey()))
                        .map(entry -> new Member(new DemoStudent(entry.getKey(), entry.getValue(), null, null),
                                entry.getValue(), today, 0, 0, true))
                        .toList();
                if (active.isEmpty() && others.isEmpty()) continue;
                List<ExistingWeek> published = store.weeks(List.of(courseId)).stream()
                        .filter(ExistingWeek::published).toList();
                Map<Integer, LocalDate> startsByNumber = published.stream()
                        .collect(Collectors.toMap(ExistingWeek::weekNumber, ExistingWeek::startDate));
                for (ExistingWeek week : published) {
                    LocalDate end = week.startDate().plusDays(6);
                    if (!end.isBefore(today)) continue;
                    LocalDate blockStart = startsByNumber.getOrDefault(week.weekNumber() - 3,
                            week.startDate().minusWeeks(3));
                    for (Member member : active) {
                        if (member.joinedAt().toLocalDate().isAfter(end)) continue;
                        rows.add(review(course, member, "WEEK", week.weekNumber(), week.startDate(), end, true));
                        if (week.weekNumber() % 4 == 0) {
                            rows.add(review(course, member, "BLOCK", week.weekNumber() / 4, blockStart, end, true));
                        }
                    }
                    for (Member member : others) {
                        rows.add(review(course, member, "WEEK", week.weekNumber(), week.startDate(), end, false));
                        if (week.weekNumber() % 4 == 0) {
                            rows.add(review(course, member, "BLOCK", week.weekNumber() / 4, blockStart, end, false));
                        }
                    }
                }
                if (CourseStatus.ENDED.name().equals(course.course().status())) {
                    for (Member member : active) {
                        rows.add(review(course, member, "FINAL", 1, course.course().startDate(),
                                course.course().endDate(), true));
                    }
                    for (Member member : others) {
                        rows.add(review(course, member, "FINAL", 1, course.course().startDate(),
                                course.course().endDate(), false));
                    }
                }
            }
            return rows;
        }

        /** written=false: left open for the teacher, whatever its age. */
        private ReviewRow review(Filled course, Member member, String type, int index, LocalDate from, LocalDate to,
                                 boolean written) {
            long courseId = course.course().id();
            long teacherId = course.course().teacherId();
            Map<String, Object> stats = reviewStats.aggregatePeriodStats(courseId, member.student().id(), from, to);
            LocalDateTime createdAt = to.plusDays(1).atTime(8, 0);
            LocalDateTime dueAt = to.atTime(23, 59, 59).plusDays(REVIEW_DUE_DAYS);
            double roll = random.nextDouble();
            String status = !written ? "PENDING"
                    : dueAt.isBefore(now) ? (roll < 0.85 ? "PUBLISHED" : roll < 0.93 ? "PENDING" : "DRAFT")
                    : (roll < 0.55 ? "PENDING" : roll < 0.8 ? "DRAFT" : "PUBLISHED");
            // Overdue ones count as already notified, so the review job does not send a burst of alerts.
            LocalDateTime notified = dueAt.isBefore(now) ? later(dueAt.plusHours(9), createdAt) : null;
            if (notified != null && notified.isAfter(now)) notified = now.minusMinutes(1);
            if ("PENDING".equals(status)) {
                return new ReviewRow(courseId, member.student().id(), type, index, from, to, dueAt, status, null, null,
                        null, json(stats), null, null, notified, createdAt, createdAt);
            }
            Object average = stats.get("averageScore");
            int rating = average instanceof Number number ? stars(number.doubleValue()) : 3;
            Map<String, Integer> skills = new LinkedHashMap<>();
            Object averages = stats.get("skillAverages");
            for (String skill : DemoCourseCatalog.REVIEW_SKILLS) {
                Object value = averages instanceof Map<?, ?> map ? map.get(skill) : null;
                skills.put(skill, value instanceof Number number ? stars(number.doubleValue())
                        : Math.max(1, Math.min(5, rating + random.nextInt(3) - 1)));
            }
            List<String> pool = rating >= 5 ? DemoCourseCatalog.STRONG_REVIEWS
                    : rating >= 3 ? DemoCourseCatalog.STEADY_REVIEWS : DemoCourseCatalog.WEAK_REVIEWS;
            LocalDateTime limit = dueAt.isBefore(now) ? dueAt : now.minusMinutes(30);
            LocalDateTime writtenAt = between(createdAt.plusHours(2), limit);
            if (writtenAt.isAfter(now)) writtenAt = now.minusMinutes(5);
            boolean published = "PUBLISHED".equals(status);
            return new ReviewRow(courseId, member.student().id(), type, index, from, to, dueAt, status, rating,
                    json(skills), pool.get(random.nextInt(pool.size())), json(stats), teacherId,
                    published ? writtenAt : null, published ? null : notified, createdAt, writtenAt);
        }

        private int stars(double score) {
            return score >= 88 ? 5 : score >= 75 ? 4 : score >= 60 ? 3 : score >= 45 ? 2 : 1;
        }

        void write() {
            store.insertCourses(courses);
            store.insertWeeks(weeks);
            store.insertActivities(activities);
            store.insertAssignments(assignments);
            store.insertEnrollments(enrollments);
            store.insertRequests(requests);
            store.insertAttempts(attempts, answers);
            store.insertPronunciationLogs(pronunciationLogs);
            store.insertSubmissions(submissions);
            store.insertAttendance(attendance);
            store.insertExtensions(extensions);
        }

        private String wordIds(TopicWords topic) {
            return topic.words().stream().map(word -> Long.toString(word.id()))
                    .collect(Collectors.joining(",", "[", "]"));
        }

        private String wrongAnswer(Item item) {
            String expected = item.expected() == null ? "" : item.expected();
            return switch (item.type()) {
                case "MULTIPLE_CHOICE" -> otherKey(item.options(), expected);
                case "TRUE_FALSE_NG" -> {
                    List<String> others = new ArrayList<>(List.of("TRUE", "FALSE", "NOT_GIVEN"));
                    others.remove(expected);
                    yield others.get(random.nextInt(others.size()));
                }
                case "ORDERING" -> {
                    List<String> parts = new ArrayList<>(List.of(expected.split(" ")));
                    if (parts.size() > 1) Collections.swap(parts, 0, 1 + random.nextInt(parts.size() - 1));
                    yield String.join(" ", parts);
                }
                case "MATCHING" -> "1-a,2-b,3-c".equals(expected) ? "1-b,2-a,3-c" : "1-a,2-b,3-c";
                default -> expected.length() > 2 ? expected.substring(0, expected.length() - 1) : expected + "s";
            };
        }

        private String otherKey(String optionsJson, String expected) {
            List<String> keys = new ArrayList<>();
            try {
                objectMapper.readTree(optionsJson == null ? "[]" : optionsJson)
                        .forEach(option -> keys.add(option.path("key").asText()));
            } catch (JsonProcessingException ignored) {
                // Malformed options: fall through to the fixed key set.
            }
            keys.remove(expected);
            if (keys.isEmpty()) keys.addAll(List.of("A", "B", "C", "D").stream().filter(k -> !k.equals(expected)).toList());
            return keys.get(random.nextInt(keys.size()));
        }

        private String message() {
            String text = DemoCourseCatalog.REQUEST_MESSAGES.get(random.nextInt(DemoCourseCatalog.REQUEST_MESSAGES.size()));
            return text.isEmpty() ? null : text;
        }

        private LocalDateTime between(LocalDateTime from, LocalDateTime to) {
            long seconds = ChronoUnit.SECONDS.between(from, to);
            return seconds <= 0 ? from : from.plusSeconds((long) (random.nextDouble() * seconds));
        }

        private String randomCode(int length) {
            StringBuilder code = new StringBuilder();
            for (int i = 0; i < length; i++) code.append((char) ('a' + random.nextInt(26)));
            return code.toString();
        }
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static LocalDateTime later(LocalDateTime a, LocalDateTime b) {
        return a.isAfter(b) ? a : b;
    }

    private static int clamp(int score) {
        return Math.max(0, Math.min(100, score));
    }

    private static String truncate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }
}
