package com.example.english_app.service.demo;

import com.example.english_app.config.DemoSeederProperties;
import com.example.english_app.dto.response.demo.DemoSeedStatusResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.exception.AppException;
import com.example.english_app.service.adaptive.roadmap.RoadmapProgressService;
import com.example.english_app.service.onboarding.RoadmapGenerationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DemoShowcaseSeederTest {

    @Test
    void storesTheEmailLowerCasedSoTheAccountCanSignIn() {
        DemoSeedStore store = mock(DemoSeedStore.class);
        DemoStudentSeeder reseeder = mock(DemoStudentSeeder.class);
        when(reseeder.status()).thenReturn(new DemoSeedStatusResponse(false, null, null, null, null));
        when(store.seededUserIdByEmail("demoa1@gmail.com")).thenReturn(null);
        when(store.emailTaken("demoa1@gmail.com")).thenReturn(true);
        DemoShowcaseSeeder seeder = new DemoShowcaseSeeder(new DemoSeederProperties(), store,
                mock(DemoShowcaseLearner.class), mock(DemoBillingSeeder.class), reseeder,
                mock(RoadmapGenerationService.class), mock(RoadmapProgressService.class), mock(PasswordEncoder.class),
                mock(TransactionTemplate.class), new ObjectMapper(), Clock.systemDefaultZone());

        assertThatThrownBy(() -> seeder.start(" DemoA1@Gmail.com ", "Demo", "123456aA@", CefrLevel.A1, true))
                .isInstanceOf(AppException.class);
        verify(store).seededUserIdByEmail("demoa1@gmail.com");
        verify(store).emailTaken("demoa1@gmail.com");
    }
}
