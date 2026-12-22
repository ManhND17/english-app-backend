package com.example.english_app.service.demo;

import com.example.english_app.config.DemoSeederProperties;
import com.example.english_app.dto.response.demo.DemoShowcaseResponse;
import com.example.english_app.dto.response.demo.DemoShowcaseStatusResponse;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.adaptive.roadmap.RoadmapContentSnapshotService;
import com.example.english_app.service.adaptive.roadmap.RoadmapProgressService;
import com.example.english_app.service.onboarding.RoadmapGenerationService;
import com.example.english_app.service.onboarding.RoadmapOptions;
import com.example.english_app.util.EmailUtils;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * Adds one account that has used every part of the app: a finished roadmap, a second one part-way through, a streak,
 * a paid plan and the practice history behind them. Unlike a reseed it touches nothing else; running it again
 * replaces only this account, found by its e-mail in demo_seed_accounts.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DemoShowcaseSeeder {

    private static final String SURVEY =
            "{\"learningGoal\":\"COMMUNICATION\",\"focusSkills\":[\"SPEAKING\",\"LISTENING\"],\"dailyStudyMinutes\":30}";
    private static final double SECOND_ROADMAP_SHARE = 0.35;
    private static final int DAILY_GOAL_XP = 50;

    private final DemoSeederProperties properties;
    private final DemoSeedStore store;
    private final DemoShowcaseLearner learner;
    private final DemoBillingSeeder billingSeeder;
    private final DemoStudentSeeder reseeder;
    private final RoadmapGenerationService roadmapGeneration;
    private final RoadmapProgressService roadmapProgress;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactions;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile DemoShowcaseStatusResponse status = new DemoShowcaseStatusResponse(false, null, null, null, null);

    public DemoShowcaseStatusResponse status() {
        return status;
    }

    /** Runs on its own thread for the reason {@link DemoStudentSeeder#startReseed()} does. */
    public DemoShowcaseStatusResponse start(String rawEmail, String fullName, String password, CefrLevel level,
                                            boolean readyForFinalTest) {
        // Login looks the account up by the lower-cased e-mail, so one stored with capitals could never sign in.
        String email = EmailUtils.normalize(rawEmail);
        if (reseeder.status().running() || !running.compareAndSet(false, true)) {
            throw ErrorCode.DEMO_SEEDER_RUNNING.toException();
        }
        if (store.seededUserIdByEmail(email) == null && store.emailTaken(email)) {
            running.set(false);
            throw ErrorCode.EMAIL_ALREADY_EXISTS.toException();
        }
        LocalDateTime startedAt = LocalDateTime.now(clock);
        // The run may end before this method returns, so the caller gets this snapshot rather than the live status.
        DemoShowcaseStatusResponse started = new DemoShowcaseStatusResponse(
                true, startedAt, null, status.lastResult(), status.lastError());
        status = started;
        Thread.ofVirtual().name("demo-showcase").start(() -> {
            DemoShowcaseResponse result = null;
            String error = null;
            try {
                result = run(email, fullName, password, level, readyForFinalTest, startedAt);
            } catch (Exception exception) {
                log.error("Showcase account seeding failed", exception);
                error = exception.getMessage();
            } finally {
                status = new DemoShowcaseStatusResponse(false, startedAt, LocalDateTime.now(clock), result, error);
                running.set(false);
            }
        });
        return started;
    }

    /**
     * With readyForFinalTest the learner stops once the first roadmap is done, so the final test is left to take live;
     * otherwise they take it and are part-way through the next roadmap.
     */
    DemoShowcaseResponse run(String email, String fullName, String password, CefrLevel level, boolean readyForFinalTest,
                             LocalDateTime startedAt) {
        long started = System.currentTimeMillis();
        DemoCatalog catalog = store.loadCatalog();
        if (catalog.vocabularyByLevel().isEmpty()) {
            throw ErrorCode.DEMO_SEEDER_NO_VOCABULARY.toException();
        }
        LocalDate today = LocalDate.now(clock);
        Random random = new Random(properties.getRandomSeed() + email.toLowerCase().hashCode());

        CefrLevel secondLevel = next(level);
        RoadmapResponse first = roadmapGeneration.generateRoadmap(level, SURVEY);
        RoadmapResponse second = readyForFinalTest ? null : roadmapGeneration.generateRoadmap(secondLevel, SURVEY,
                new RoadmapOptions(next(secondLevel), Map.of(), exerciseIds(first)));
        int span = DemoShowcaseLearner.calendarSpan(DemoShowcaseLearner.studyDayCount(first, second,
                SECOND_ROADMAP_SHARE));
        LocalDateTime joined = today.minusDays(span).atTime(LocalTime.of(19, 0));
        String passwordHash = passwordEncoder.encode(password);

        Long previous = store.seededUserIdByEmail(email);
        if (previous != null) {
            transactions.executeWithoutResult(s -> store.purgeUsers(List.of(previous)));
        }
        long studentId = transactions.execute(s -> {
            long id = store.createUser(new DemoSeedStore.NewUser(email, fullName, passwordHash, "STUDENT", "LOCAL", null,
                    true, joined), DemoStudentSeeder.PERSONA);
            store.createOnboarding(new DemoSeedStore.Onboarding(id, level, false, 62, DAILY_GOAL_XP,
                    joined.plusMinutes(20)));
            store.saveGoalSurvey(id, SURVEY);
            store.activateRoadmap(id, 1, json(first), level, joined.plusMinutes(30));
            return id;
        });

        DemoShowcaseLearner.Result learned = learner.simulate(studentId, level, first, second,
                second == null ? null : json(second), SECOND_ROADMAP_SHARE, catalog, new DemoIds(store), today, random,
                startedAt);

        LocalDate subscribedFrom = today.minusDays(Math.min(45, span - 5L));
        DemoBillingSeeder.Result billing = billingSeeder.seedActive(
                new DemoBillingSeeder.Buyer(studentId, subscribedFrom, readyForFinalTest ? level : secondLevel), random);

        int percent = (int) Math.round(roadmapProgress.compute(studentId).progress().getPercentCompleted());
        log.info("Showcase account seeded: {} study days, second roadmap {}%", learned.activeDays(), percent);
        return new DemoShowcaseResponse(email, fullName, learned.activeDays(), learned.firstStageDays(),
                learned.secondStageDays(), percent, learned.missingContent(), billing.subscriptions() > 0,
                System.currentTimeMillis() - started);
    }

    private static CefrLevel next(CefrLevel level) {
        return CefrLevel.values()[Math.min(level.ordinal() + 1, CefrLevel.values().length - 1)];
    }

    /** Skill exercises a roadmap hands out; the next roadmap avoids them unless nothing else is left. */
    private static Set<Long> exerciseIds(RoadmapResponse roadmap) {
        return roadmap.getMilestones().stream()
                .flatMap(stage -> stage.getModules().stream())
                .filter(module -> isSkillExercises(module))
                .flatMap(module -> module.getContentItemIds().stream())
                .collect(Collectors.toSet());
    }

    private static boolean isSkillExercises(RoadmapModule module) {
        return switch (module.getType()) {
            case RoadmapContentSnapshotService.READING, RoadmapContentSnapshotService.LISTENING,
                 RoadmapContentSnapshotService.GRAMMAR -> true;
            default -> false;
        };
    }

    private String json(RoadmapResponse roadmap) {
        try {
            return objectMapper.writeValueAsString(roadmap);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot serialize roadmap", exception);
        }
    }
}
