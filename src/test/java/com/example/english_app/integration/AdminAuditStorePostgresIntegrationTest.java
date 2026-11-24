package com.example.english_app.integration;

import com.example.english_app.entity.enums.AdminAuditAction;
import com.example.english_app.entity.enums.AdminAuditTarget;
import com.example.english_app.repository.admin.AdminAuditStore;
import com.example.english_app.repository.admin.AdminAuditStore.Entry;
import com.example.english_app.repository.admin.AdminAuditStore.Filter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/** The audit log SQL against real PostgreSQL. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(AdminAuditStore.class)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class AdminAuditStorePostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    private static final LocalDateTime AT = LocalDateTime.of(2031, 3, 10, 9, 0);
    private static final Filter ALL_2031 = new Filter(null, null, null, null,
            LocalDateTime.of(2031, 1, 1, 0, 0), LocalDateTime.of(2032, 1, 1, 0, 0));

    @Autowired private AdminAuditStore audit;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void entriesComeNewestFirstWithTheActorAndAUserTargetsCurrentName() {
        Long admin = user("ADMIN", "IT Admin");
        Long teacher = user("TEACHER", "IT Teacher");
        Long gone = user("STUDENT", "IT Gone");
        audit.insert(admin, AdminAuditAction.USER_CREATED, teacher, null, "Vai trò TEACHER", AT);
        audit.insert(admin, AdminAuditAction.COURSE_DELETED, 5L, "IELTS 6.5", null, AT.plusMinutes(1));
        audit.insert(null, AdminAuditAction.USER_DEACTIVATED, gone, null, null, AT.plusMinutes(2));
        jdbc.update("UPDATE users SET deleted_at = now() WHERE id = ?", gone);

        List<Entry> entries = audit.page(ALL_2031, 10, 0);

        assertThat(entries).extracting(Entry::action, Entry::actorName, Entry::targetLabel).containsExactly(
                tuple(AdminAuditAction.USER_DEACTIVATED, null, null),
                tuple(AdminAuditAction.COURSE_DELETED, "IT Admin", "IELTS 6.5"),
                tuple(AdminAuditAction.USER_CREATED, "IT Admin", "IT Teacher"));
        assertThat(audit.count(ALL_2031)).isEqualTo(3);
    }

    @Test
    void filtersCombineAndPagesSlice() {
        Long admin = user("ADMIN", "IT Admin");
        Long other = user("ADMIN", "IT Other");
        for (int i = 0; i < 3; i++) {
            audit.insert(admin, AdminAuditAction.COURSE_UPDATED, 7L, "A2", null, AT.plusMinutes(i));
        }
        audit.insert(other, AdminAuditAction.COURSE_UPDATED, 7L, "A2", null, AT);
        audit.insert(admin, AdminAuditAction.SUBSCRIPTION_GRANTED, 9L, "Premium", "30 ngày", AT);

        Filter byAdminOnCourses = new Filter(admin, null, AdminAuditTarget.COURSE, 7L, ALL_2031.from(), ALL_2031.to());

        assertThat(audit.count(byAdminOnCourses)).isEqualTo(3);
        assertThat(audit.page(byAdminOnCourses, 2, 2)).hasSize(1);
        assertThat(audit.count(new Filter(null, AdminAuditAction.SUBSCRIPTION_GRANTED, null, null,
                ALL_2031.from(), ALL_2031.to()))).isEqualTo(1);
    }

    private Long user(String role, String name) {
        return jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active,
                    created_at, updated_at)
                VALUES (?, 'x', ?, ?, 'LOCAL', 'vi', true, now(), now())
                RETURNING id
                """, Long.class, "it-audit-" + UUID.randomUUID() + "@example.test", name, role);
    }
}
