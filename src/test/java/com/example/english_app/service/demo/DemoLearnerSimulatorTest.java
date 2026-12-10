package com.example.english_app.service.demo;

import com.example.english_app.entity.enums.CefrLevel;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class DemoLearnerSimulatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 9);

    @Test
    void everyPersonaHasADistinctAccountAndAConsistentTimeline() {
        assertThat(DemoPersona.MAIN).extracting(DemoPersona::email).doesNotHaveDuplicates();
        assertThat(DemoPersona.MAIN).allSatisfy(persona -> {
            assertThat(persona.startDaysAgo()).isGreaterThan(persona.lastDaysAgo());
            assertThat(persona.streakDays()).isLessThanOrEqualTo(persona.startDaysAgo() - persona.lastDaysAgo() + 1);
            if (persona.hasFinalTest()) {
                assertThat(persona.finalTestDay()).isLessThan(persona.startDaysAgo() - persona.lastDaysAgo());
            }
        });
    }

    @Test
    void generatedAddressesAreUniquePlainGmailAndAvoidReservedOnes() {
        DemoNames names = new DemoNames(new Random(3));
        names.reserve("Taken@gmail.com");
        Set<String> emails = new HashSet<>();
        for (int i = 0; i < 2_000; i++) {
            DemoNames.Identity identity = names.next(1994, 2010);
            assertThat(identity.email()).matches("[a-z0-9._]+@gmail\\.com").isNotEqualTo("taken@gmail.com");
            assertThat(identity.fullName().split(" ")).hasSize(3);
            emails.add(identity.email());
        }
        assertThat(emails).hasSize(2_000);
    }

    @Test
    void asciiDropsVietnameseDiacritics() {
        assertThat(DemoNames.ascii("Đặng Quỳnh")).isEqualTo("dangquynh");
    }

    @Test
    void learnerPlansStayWithinTheirHistory() {
        Random random = new Random(11);
        for (int i = 0; i < 1_000; i++) {
            LocalDate joined = TODAY.minusDays(random.nextInt(182));
            DemoCrowdSimulator.Plan plan = DemoCrowdSimulator.plan(i, joined, CefrLevel.A2, TODAY, random);
            assertThat(plan.activeChance()).isBetween(0.0, 1.0);
            assertThat(plan.skill()).isBetween(0.0, 1.0);
            if (plan.stopDay() != null) {
                assertThat(plan.stopDay()).isAfter(joined).isBefore(TODAY);
            }
            if (plan.archetype() == DemoCrowdSimulator.Archetype.DEVOTED) {
                assertThat(plan.stopDay()).isNull();
            }
        }
    }

    @Test
    void contentFallsBackToTheNearestLevelThatHasAny() {
        Map<CefrLevel, List<Integer>> byLevel = Map.of(CefrLevel.A1, List.of(1), CefrLevel.B2, List.of(4));
        assertThat(DemoCatalog.near(byLevel, CefrLevel.A2)).containsExactly(1);
        assertThat(DemoCatalog.near(byLevel, CefrLevel.C1)).containsExactly(4);
        assertThat(DemoCatalog.near(Map.<CefrLevel, List<Integer>>of(), CefrLevel.B1)).isEmpty();
    }
}
