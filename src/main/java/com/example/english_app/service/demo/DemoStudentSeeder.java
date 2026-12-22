package com.example.english_app.service.demo;

import com.example.english_app.config.DemoSeederProperties;
import com.example.english_app.dto.response.demo.DemoSeedResponse;
import com.example.english_app.dto.response.demo.DemoSeedStatusResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.league.LeagueService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Builds the simulated user base from scratch: removes the accounts listed in demo_seed_accounts, then creates
 * teachers, the scripted personas (full replay through the learning-event consumers), background learners (history
 * written directly), their courses and Play subscriptions, and finally replays the league day by day. Real accounts
 * are never deleted, but the league replay does place them in past cohorts.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DemoStudentSeeder {

    static final String PERSONA = "PERSONA";
    static final String LEARNER = "LEARNER";
    static final String TEACHER = "TEACHER";

    private static final int DAILY_GOAL_XP = 50;
    private static final double GOOGLE_SIGN_IN_SHARE = 0.4;
    private static final double NEVER_ONBOARDED_SHARE = 0.05;
    private static final double PLACEMENT_SKIPPED_SHARE = 0.1;
    private static final int[] DAILY_GOALS = {20, 30, 50, 50, 80, 100};

    private final DemoSeederProperties properties;
    private final DemoSeedStore store;
    private final DemoLearnerSimulator personaSimulator;
    private final DemoCrowdSimulator crowdSimulator;
    private final DemoCourseSeeder courseSeeder;
    private final DemoBillingSeeder billingSeeder;
    private final LeagueService leagueService;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile DemoSeedStatusResponse status = new DemoSeedStatusResponse(false, null, null, null, null);

    public boolean hasDemoAccounts() {
        return store.hasSeededAccounts();
    }

    public DemoSeedStatusResponse status() {
        return status;
    }

    /**
     * Starts a reseed on its own thread and returns at once. It must not run on a request thread: open-in-view binds
     * one EntityManager to the request, every replayed event's transaction would share it, and the growing
     * persistence context slows the replay several times over.
     */
    public DemoSeedStatusResponse startReseed() {
        if (properties.getPassword() == null || properties.getPassword().isBlank()) {
            throw ErrorCode.DEMO_SEEDER_NOT_CONFIGURED.toException();
        }
        if (!running.compareAndSet(false, true)) {
            throw ErrorCode.DEMO_SEEDER_RUNNING.toException();
        }
        LocalDateTime startedAt = LocalDateTime.now(clock);
        // The run may end before this method returns, so the caller gets this snapshot rather than the live status.
        DemoSeedStatusResponse started = new DemoSeedStatusResponse(
                true, startedAt, null, status.lastResult(), status.lastError());
        status = started;
        Thread.ofVirtual().name("demo-seeder").start(() -> {
            DemoSeedResponse result = null;
            String error = null;
            try {
                result = run();
            } catch (Exception exception) {
                log.error("Demo reseed failed", exception);
                error = exception.getMessage();
            } finally {
                status = new DemoSeedStatusResponse(false, startedAt, LocalDateTime.now(clock), result, error);
                running.set(false);
            }
        });
        return started;
    }

    private DemoSeedResponse run() {
        long started = System.currentTimeMillis();
        DemoCatalog catalog = store.loadCatalog();
        if (catalog.vocabularyByLevel().isEmpty()) {
            throw ErrorCode.DEMO_SEEDER_NO_VOCABULARY.toException();
        }
        LocalDate today = LocalDate.now(clock);
        Random random = new Random(properties.getRandomSeed());
        String passwordHash = passwordEncoder.encode(properties.getPassword());
        String googleHash = passwordEncoder.encode(UUID.randomUUID().toString());

        int removed = removeSeededAccounts();
        DemoNames names = new DemoNames(random);
        Set<String> taken = Set.copyOf(store.existingEmails());
        taken.forEach(names::reserve);
        DemoPersona.MAIN.forEach(persona -> names.reserve(persona.email()));
        DemoIds ids = new DemoIds(store);

        List<DemoSeedResponse.Account> teachers = new ArrayList<>();
        List<Long> teacherIds = new ArrayList<>();
        for (int i = 0; i < properties.getTeacherCount(); i++) {
            DemoNames.Identity identity = names.next(1982, 1996);
            LocalDateTime joined = today.minusDays(properties.getHistoryDays() + 20L + random.nextInt(60))
                    .atTime(LocalTime.of(9, 0)).plusMinutes(random.nextInt(480));
            teacherIds.add(transactions.execute(s -> store.createUser(new DemoSeedStore.NewUser(identity.email(),
                    identity.fullName(), passwordHash, "TEACHER", "LOCAL", null, true, joined), TEACHER)));
            teachers.add(new DemoSeedResponse.Account(identity.email(), identity.fullName(), 0));
        }

        List<DemoStudent> students = new ArrayList<>();
        List<DemoSeedResponse.Account> personas = new ArrayList<>();
        for (DemoPersona persona : DemoPersona.MAIN) {
            if (taken.contains(persona.email())) {
                log.warn("Persona e-mail already belongs to a real account, persona skipped");
                continue;
            }
            LocalDate start = today.minusDays(persona.startDaysAgo());
            long studentId = transactions.execute(s -> {
                long id = store.createUser(new DemoSeedStore.NewUser(persona.email(), persona.fullName(), passwordHash,
                        "STUDENT", "LOCAL", null, true, start.atTime(LocalTime.of(17, 30))), PERSONA);
                store.createOnboarding(new DemoSeedStore.Onboarding(id, persona.startLevel(), false,
                        55 + random.nextInt(15), DAILY_GOAL_XP, start.atTime(LocalTime.of(17, 50))));
                return id;
            });
            int activeDays = personaSimulator.simulate(persona, studentId, catalog, ids, today, random);
            personas.add(new DemoSeedResponse.Account(persona.email(), persona.fullName(), activeDays));
            students.add(new DemoStudent(studentId, start.atTime(LocalTime.of(17, 30)),
                    persona.startLevel(), today.minusDays(persona.lastDaysAgo())));
            log.info("Demo persona seeded with {} active days", activeDays);
        }

        List<DemoBillingSeeder.Buyer> buyers = new ArrayList<>();
        int activeLearners = 0;
        for (int i = 0; i < properties.getLearnerCount(); i++) {
            Learner learner = seedLearner(names, catalog, ids, today, random, passwordHash, googleHash);
            students.add(learner.student());
            if (learner.result() == null) continue;
            if (learner.result().activeDays() > 0) activeLearners++;
            if (learner.result().activeDays() >= 5 && random.nextDouble() < properties.getPayingShare() * 1.6) {
                LocalDate from = learner.student().joinedAt().toLocalDate().plusDays(random.nextInt(21));
                if (from.isBefore(today)) {
                    buyers.add(new DemoBillingSeeder.Buyer(learner.student().id(), from, learner.student().level()));
                }
            }
            if ((i + 1) % 50 == 0) log.info("Demo learners seeded: {}/{}", i + 1, properties.getLearnerCount());
        }
        students.sort(Comparator.comparing(DemoStudent::joinedAt));

        // Courses read the plans the learners hold, so subscriptions must exist first.
        DemoBillingSeeder.Result billing = billingSeeder.seed(buyers, random);
        DemoCourseResult courses = courseSeeder.seed(teacherIds, students, today, random);
        int leagueDays = replayLeague(today);
        long duration = System.currentTimeMillis() - started;
        log.info("Demo data reseeded: {} teachers, {} personas, {} learners, {} courses, {} subscriptions, {} ms",
                teachers.size(), personas.size(), properties.getLearnerCount(), courses.courses(),
                billing.subscriptions(), duration);
        return new DemoSeedResponse(personas, teachers, properties.getLearnerCount(), activeLearners, courses.courses(),
                courses.enrollments(), billing.subscriptions(), billing.orders(), removed, leagueDays, duration);
    }

    private record Learner(DemoStudent student, DemoCrowdSimulator.Result result) {
    }

    private Learner seedLearner(DemoNames names, DemoCatalog catalog, DemoIds ids, LocalDate today, Random random,
                                String passwordHash, String googleHash) {
        DemoNames.Identity identity = names.next(1994, 2010);
        // Sign-ups grow over time: recent days get more of them.
        int daysAgo = (int) Math.round(properties.getHistoryDays() * (1 - Math.pow(random.nextDouble(), 0.65)));
        LocalDateTime joined = today.minusDays(daysAgo).atTime(LocalTime.of(6, 0)).plusMinutes(random.nextInt(17 * 60));
        if (joined.isAfter(LocalDateTime.now(clock))) joined = LocalDateTime.now(clock).minusHours(2);
        boolean google = random.nextDouble() < GOOGLE_SIGN_IN_SHARE;
        boolean onboarded = daysAgo > 30 || random.nextDouble() >= NEVER_ONBOARDED_SHARE * 4;
        CefrLevel level = placementLevel(random);
        boolean skipped = random.nextDouble() < PLACEMENT_SKIPPED_SHARE;
        CefrLevel studyLevel = skipped ? CefrLevel.A1 : level;
        LocalDateTime joinedAt = joined;
        long studentId = transactions.execute(s -> {
            long id = store.createUser(new DemoSeedStore.NewUser(identity.email(), identity.fullName(),
                    google ? googleHash : passwordHash, "STUDENT", google ? "GOOGLE" : "LOCAL",
                    google ? googleId(random) : null, onboarded, joinedAt), LEARNER);
            if (onboarded) {
                store.createOnboarding(new DemoSeedStore.Onboarding(id, level, skipped, 35 + random.nextInt(50),
                        DAILY_GOALS[random.nextInt(DAILY_GOALS.length)], joinedAt.plusMinutes(8 + random.nextInt(15))));
            }
            return id;
        });
        if (!onboarded) {
            return new Learner(new DemoStudent(studentId, joined, studyLevel, null), null);
        }
        DemoCrowdSimulator.Plan plan = DemoCrowdSimulator.plan(studentId, joined.toLocalDate(), studyLevel, today, random);
        DemoCrowdSimulator.Result result = crowdSimulator.simulate(plan, catalog, ids, personaSimulator::newPractice,
                today, random);
        return new Learner(new DemoStudent(studentId, joined, studyLevel, result.lastActiveDay()), result);
    }

    private static CefrLevel placementLevel(Random random) {
        double roll = random.nextDouble();
        if (roll < 0.25) return CefrLevel.A1;
        if (roll < 0.60) return CefrLevel.A2;
        if (roll < 0.88) return CefrLevel.B1;
        return roll < 0.98 ? CefrLevel.B2 : CefrLevel.C1;
    }

    private static String googleId(Random random) {
        StringBuilder id = new StringBuilder("1");
        for (int i = 0; i < 20; i++) id.append(random.nextInt(10));
        return id.toString();
    }

    private int removeSeededAccounts() {
        List<Long> teachers = store.seededAccountIds(TEACHER);
        List<Long> ids = store.seededAccountIds();
        if (ids.isEmpty()) return 0;
        courseSeeder.purgeCoursesOf(teachers);
        Integer removed = transactions.execute(s -> {
            int count = store.purgeUsers(ids);
            store.deleteEmptyCohorts();
            return count;
        });
        return removed == null ? 0 : removed;
    }

    private int replayLeague(LocalDate today) {
        LocalDate day = LeagueService.weekStartOf(today.minusWeeks(properties.getLeagueWeeks()));
        int days = 0;
        for (; !day.isAfter(today); day = day.plusDays(1)) {
            leagueService.replay(day);
            days++;
        }
        transactions.executeWithoutResult(s -> store.deleteEmptyCohorts());
        return days;
    }
}
