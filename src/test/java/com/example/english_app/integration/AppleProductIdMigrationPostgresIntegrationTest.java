package com.example.english_app.integration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class AppleProductIdMigrationPostgresIntegrationTest {

    @Test
    void correctsOnlyLegacyAppleIdAndPreservesGoogleAndCustomIds() throws Exception {
        try (var connection = DriverManager.getConnection(System.getenv("ONBOARDING_TEST_JDBC_URL"),
                System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"),
                System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"))) {
            connection.setAutoCommit(false);
            try (var sql = connection.createStatement()) {
                // A connection-local table keeps this check isolated from existing database contents.
                sql.execute("CREATE TEMP TABLE subscription_plans "
                        + "(name TEXT, apple_product_id TEXT UNIQUE, google_product_id TEXT) ON COMMIT DROP");
                sql.execute("INSERT INTO subscription_plans VALUES "
                        + "('PREMIUM', 'premium', 'premium'), ('PRO_MAX', 'pro_max', 'pro_max')");
                sql.execute(migration());
                sql.execute(migration());
                try (var rows = sql.executeQuery("SELECT * FROM subscription_plans ORDER BY name")) {
                    assertThat(rows.next()).isTrue();
                    assertThat(rows.getString("apple_product_id")).isEqualTo("premium");
                    assertThat(rows.getString("google_product_id")).isEqualTo("premium");
                    assertThat(rows.next()).isTrue();
                    assertThat(rows.getString("apple_product_id")).isEqualTo("promax");
                    assertThat(rows.getString("google_product_id")).isEqualTo("pro_max");
                }
                sql.execute("UPDATE subscription_plans SET apple_product_id = 'custom.apple' WHERE name = 'PRO_MAX'");
                sql.execute(migration());
                try (var rows = sql.executeQuery("SELECT apple_product_id FROM subscription_plans WHERE name = 'PRO_MAX'")) {
                    assertThat(rows.next()).isTrue();
                    assertThat(rows.getString(1)).isEqualTo("custom.apple");
                }
            } finally {
                connection.rollback();
            }
        }
    }

    @Test
    void alignsAppleProMaxAfterHistoricalMigrationAndPreservesCustomIds() throws Exception {
        try (var connection = DriverManager.getConnection(System.getenv("ONBOARDING_TEST_JDBC_URL"),
                System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"),
                System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"))) {
            connection.setAutoCommit(false);
            try (var sql = connection.createStatement()) {
                sql.execute("CREATE TEMP TABLE subscription_plans "
                        + "(name TEXT, apple_product_id TEXT UNIQUE, google_product_id TEXT) ON COMMIT DROP");
                sql.execute("INSERT INTO subscription_plans VALUES "
                        + "('PREMIUM', 'premium', 'premium'), ('PRO_MAX', 'pro_max', 'pro_max')");
                sql.execute(migration());
                String alignment = Files.readString(
                        Path.of("src/main/resources/db/migration/V178__align_apple_pro_max_product_id.sql"),
                        StandardCharsets.UTF_8);
                sql.execute(alignment);
                sql.execute(alignment);
                try (var rows = sql.executeQuery("SELECT * FROM subscription_plans ORDER BY name")) {
                    assertThat(rows.next()).isTrue();
                    assertThat(rows.getString("apple_product_id")).isEqualTo("premium");
                    assertThat(rows.getString("google_product_id")).isEqualTo("premium");
                    assertThat(rows.next()).isTrue();
                    assertThat(rows.getString("apple_product_id")).isEqualTo("pro_max");
                    assertThat(rows.getString("google_product_id")).isEqualTo("pro_max");
                    assertThat(rows.next()).isFalse();
                }
                sql.execute("UPDATE subscription_plans SET apple_product_id = 'custom.apple' WHERE name = 'PRO_MAX'");
                sql.execute(alignment);
                try (var rows = sql.executeQuery("SELECT apple_product_id FROM subscription_plans WHERE name = 'PRO_MAX'")) {
                    assertThat(rows.next()).isTrue();
                    assertThat(rows.getString(1)).isEqualTo("custom.apple");
                }
            } finally {
                connection.rollback();
            }
        }
    }

    private static String migration() throws IOException {
        return Files.readString(Path.of("src/main/resources/db/migration/V169__correct_apple_pro_max_product_id.sql"),
                StandardCharsets.UTF_8);
    }
}
