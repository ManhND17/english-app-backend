package com.example.english_app.service.demo;

import com.example.english_app.config.DemoSeederProperties;
import com.example.english_app.dto.response.demo.DemoRoadmapCompletionStatusResponse;
import com.example.english_app.dto.response.demo.DemoSeedStatusResponse;
import com.example.english_app.dto.response.demo.DemoShowcaseStatusResponse;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import org.junit.jupiter.api.Test;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DemoCourseFillerTest {

    @Test
    void refusesToStartWhileAReseedIsRunning() {
        DemoCourseSeeder courseSeeder = mock(DemoCourseSeeder.class);
        DemoStudentSeeder reseeder = mock(DemoStudentSeeder.class);
        DemoShowcaseSeeder showcase = mock(DemoShowcaseSeeder.class);
        DemoRoadmapFinisher finisher = mock(DemoRoadmapFinisher.class);
        when(reseeder.status()).thenReturn(new DemoSeedStatusResponse(true, null, null, null, null));
        when(showcase.status()).thenReturn(new DemoShowcaseStatusResponse(false, null, null, null, null));
        when(finisher.status()).thenReturn(new DemoRoadmapCompletionStatusResponse(false, null, null, null, null));
        DemoCourseFiller filler = new DemoCourseFiller(courseSeeder, reseeder, showcase, finisher,
                new DemoSeederProperties(), Clock.systemDefaultZone());

        assertThatThrownBy(filler::start).isInstanceOf(AppException.class)
                .satisfies(e -> assertThat(((AppException) e).getErrorCode()).isEqualTo(ErrorCode.DEMO_SEEDER_RUNNING));
        assertThat(filler.status().running()).isFalse();
        verifyNoInteractions(courseSeeder);
    }

    @Test
    void reportsTheFailureOfABackgroundRun() throws InterruptedException {
        DemoCourseSeeder courseSeeder = mock(DemoCourseSeeder.class);
        DemoStudentSeeder reseeder = mock(DemoStudentSeeder.class);
        DemoShowcaseSeeder showcase = mock(DemoShowcaseSeeder.class);
        DemoRoadmapFinisher finisher = mock(DemoRoadmapFinisher.class);
        when(reseeder.status()).thenReturn(new DemoSeedStatusResponse(false, null, null, null, null));
        when(showcase.status()).thenReturn(new DemoShowcaseStatusResponse(false, null, null, null, null));
        when(finisher.status()).thenReturn(new DemoRoadmapCompletionStatusResponse(false, null, null, null, null));
        when(courseSeeder.fillRealCourses(any())).thenThrow(new IllegalStateException("boom"));
        DemoCourseFiller filler = new DemoCourseFiller(courseSeeder, reseeder, showcase, finisher,
                new DemoSeederProperties(), Clock.systemDefaultZone());

        assertThat(filler.start().running()).isTrue();
        for (int i = 0; i < 100 && filler.status().running(); i++) Thread.sleep(20);

        assertThat(filler.status().running()).isFalse();
        assertThat(filler.status().lastError()).isEqualTo("boom");
    }
}
