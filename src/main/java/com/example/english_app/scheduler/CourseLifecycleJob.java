package com.example.english_app.scheduler;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.service.classroom.CourseLifecycleService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Just after midnight: courses open for enrollment, start and end by their dates (CourseLifecycleService). */
@Component
@RequiredArgsConstructor
public class CourseLifecycleJob {

    private final CourseLifecycleService courseLifecycleService;

    @Scheduled(cron = "${classroom.lifecycle.cron:0 5 0 * * *}", zone = AppTimeZone.ID)
    public void advanceCourseStatus() {
        courseLifecycleService.advanceByDate();
    }
}
