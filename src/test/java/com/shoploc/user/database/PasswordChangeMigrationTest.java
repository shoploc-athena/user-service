package com.shoploc.user.database;

import static org.assertj.core.api.Assertions.assertThat;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import com.shoploc.user.testcontainers.TestcontainersConfiguration;

/**
 * GLOP-164: upgrade of a database that already contains accounts (V2, then V3).
 * Each city has its own database; here, one separate schema per city is enough to replay the migrations.
 */
class PasswordChangeMigrationTest {

    @ParameterizedTest
    @ValueSource(strings = {"migration_lille", "migration_paris"})
    void onlyExistingAssociationAccountsMustChangeTheirPassword(String schema) {
        PostgreSQLContainer postgres = TestcontainersConfiguration.postgres();
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        FluentConfiguration flyway = Flyway.configure()
                .dataSource(dataSource).schemas(schema).locations("classpath:db/migration");

        try {
            flyway.target("2").load().migrate();
            insertUser(jdbc, schema, "ASSOCIATION");
            insertUser(jdbc, schema, "CUSTOMER");
            insertUser(jdbc, schema, "MERCHANT");

            flyway.target("3").load().migrate();

            assertThat(mustChangePassword(jdbc, schema, "ASSOCIATION")).isTrue();
            assertThat(mustChangePassword(jdbc, schema, "CUSTOMER")).isFalse();
            assertThat(mustChangePassword(jdbc, schema, "MERCHANT")).isFalse();
        } finally {
            jdbc.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }

    private static void insertUser(JdbcTemplate jdbc, String schema, String role) {
        jdbc.update("INSERT INTO " + schema + ".app_user (id, email, password_hash, first_name, last_name, role, status) "
                + "VALUES (gen_random_uuid(), ?, 'fake-hash', 'Test', 'User', ?, 'ACTIVE')", role + "@example.org", role);
    }

    private static Boolean mustChangePassword(JdbcTemplate jdbc, String schema, String role) {
        return jdbc.queryForObject("SELECT password_change_required FROM " + schema + ".app_user WHERE role = ?",
                Boolean.class, role);
    }
}
