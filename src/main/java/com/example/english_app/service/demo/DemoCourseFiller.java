package com.example.english_app.service.demo;

import com.example.english_app.config.DemoSeederProperties;
import com.example.english_app.dto.response.demo.DemoCourseFillResponse;
import com.example.english_app.dto.response.demo.DemoCourseFillStatusResponse;
import com.example.english_app.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Puts the seeded learners into the courses real teachers run, for a demo of the course pages. Only the learners'
 * rows and the missing weeks are added; nothing already in those courses is changed. A full reseed deletes the
 * learners and so takes these rows with them, while the added weeks stay.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DemoCourseFiller {

    private final DemoCourseSeeder courseSeeder;
    private final DemoStudentSeeder reseeder;
    private final DemoShowcaseSeeder showcaseSeeder;
    private final DemoRoadmapFinisher roadmapFinisher;
    private final DemoSeederProperties properties;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile DemoCourseFillStatusResponse status =
            new DemoCourseFillStatusResponse(false, null, null, null, null);

    public DemoCourseFillStatusResponse status() {
        return status;
    }

    /** Runs on its own thread for the reason {@link DemoStudentSeeder#startReseed()} does. */
    public DemoCourseFillStatusResponse start() {
        if (reseeder.status().running() || showcaseSeeder.status().running() || roadmapFinisher.status().running()
                || !running.compareAndSet(false, true)) {
            throw ErrorCode.DEMO_SEEDER_RUNNING.toException();
        }
        LocalDateTime startedAt = LocalDateTime.now(clock);
        // The run may end before this method returns, so the caller gets this snapshot rather than the live status.
        DemoCourseFillStatusResponse started = new DemoCourseFillStatusResponse(
                true, startedAt, null, status.lastResult(), status.lastError());
        status = started;
        Thread.ofVirtual().name("demo-course-filler").start(() -> {
            DemoCourseFillResponse result = null;
            String error = null;
            try {
                result = courseSeeder.fillRealCourses(new Random(properties.getRandomSeed() + startedAt.hashCode()));
            } catch (Exception exception) {
                log.error("Filling real courses with demo learners failed", exception);
                error = exception.getMessage();
            } finally {
                status = new DemoCourseFillStatusResponse(false, startedAt, LocalDateTime.now(clock), result, error);
                running.set(false);
            }
        });
        return started;
    }
}
