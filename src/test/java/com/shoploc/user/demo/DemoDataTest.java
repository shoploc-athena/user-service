package com.shoploc.user.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.testcontainers.postgresql.PostgreSQLContainer;
import com.shoploc.user.UserServiceApplication;
import com.shoploc.user.dto.LoginRequest;
import com.shoploc.user.exception.InvalidCredentialsException;
import com.shoploc.user.service.AuthService;
import com.shoploc.user.testcontainers.TestcontainersConfiguration;

/**
 * The "demo" profile loads the fictitious accounts of the instance's city (GLOP-109).
 * Each test starts the real application on its own database, like one city instance of the docker-compose.
 */
class DemoDataTest {

    private static final String PASSWORD = "ShopLoc-Demo-2026";
    private static final UUID LILLE_CUSTOMER = UUID.fromString("00000000-0000-4000-8000-110000000001");
    private static final UUID LILLE_MERCHANT = UUID.fromString("00000000-0000-4000-8000-110000000011");
    private static final UUID PARIS_CUSTOMER = UUID.fromString("00000000-0000-4000-8000-210000000001");
    private static final String COUNT_DEMO_USERS = "SELECT count(*) FROM app_user WHERE email LIKE '%@shoploc.example'";

    @Test
    void lilleAccountsCanLogInAndRestartingCreatesNoDuplicate() throws IOException {
        String url = createDatabase("user_demo_lille");

        try (ConfigurableApplicationContext app = start(url, "lille", "demo")) {
            assertThat(login(app, "client.lille@shoploc.example").getSubject()).isEqualTo(LILLE_CUSTOMER.toString());
            Jwt merchant = login(app, "commercant.lille@shoploc.example");
            assertThat(merchant.getSubject()).isEqualTo(LILLE_MERCHANT.toString());
            assertThat(merchant.getClaimAsString("role")).isEqualTo("MERCHANT");
            assertThat(merchant.getClaimAsString("city")).isEqualTo("lille");

            JdbcTemplate jdbc = app.getBean(JdbcTemplate.class);
            assertThat(count(jdbc, COUNT_DEMO_USERS)).isEqualTo(4);
            assertThat(count(jdbc, "SELECT count(*) FROM app_user WHERE role = 'MERCHANT'")).isEqualTo(3);
            assertThat(count(jdbc, "SELECT count(*) FROM app_user WHERE email_verified AND status = 'ACTIVE'"))
                    .isEqualTo(4);

            // Flyway replays a repeatable migration when the file changes: no duplicate either
            replay(jdbc, "db/demo/lille/R__demo_lille.sql", "lille");
            assertThat(count(jdbc, COUNT_DEMO_USERS)).isEqualTo(4);
        }

        try (ConfigurableApplicationContext restarted = start(url, "lille", "demo")) {
            assertThat(count(restarted.getBean(JdbcTemplate.class), COUNT_DEMO_USERS)).isEqualTo(4);
        }
    }

    @Test
    void parisInstanceGetsOnlyTheParisAccounts() {
        String url = createDatabase("user_demo_paris");

        try (ConfigurableApplicationContext app = start(url, "paris", "demo")) {
            assertThat(login(app, "client.paris@shoploc.example").getSubject()).isEqualTo(PARIS_CUSTOMER.toString());
            assertThat(count(app.getBean(JdbcTemplate.class), COUNT_DEMO_USERS)).isEqualTo(2);

            AuthService auth = app.getBean(AuthService.class);
            LoginRequest lilleCustomer = new LoginRequest("client.lille@shoploc.example", PASSWORD);
            assertThatThrownBy(() -> auth.login(lilleCustomer)).isInstanceOf(InvalidCredentialsException.class);
        }
    }

    @Test
    void withoutTheDemoProfileNoDemoAccountIsCreated() {
        String url = createDatabase("user_demo_off");

        try (ConfigurableApplicationContext app = start(url, "lille", "test")) {
            assertThat(count(app.getBean(JdbcTemplate.class), COUNT_DEMO_USERS)).isZero();
        }
    }

    private static Jwt login(ConfigurableApplicationContext app, String email) {
        String token = app.getBean(AuthService.class).login(new LoginRequest(email, PASSWORD)).accessToken();
        return app.getBean(JwtDecoder.class).decode(token);
    }

    private static long count(JdbcTemplate jdbc, String sql) {
        Long count = jdbc.queryForObject(sql, Long.class);
        return count == null ? 0 : count;
    }

    /** Runs the demo file again, with the placeholder replaced like Flyway does. */
    private static void replay(JdbcTemplate jdbc, String path, String city) throws IOException {
        String sql = new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8).replace("${city}", city);
        jdbc.execute(sql);
    }

    private static String createDatabase(String name) {
        PostgreSQLContainer postgres = TestcontainersConfiguration.postgres();
        try (Connection connection = DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE " + name);
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot create database " + name, e);
        }
        return "jdbc:postgresql://" + postgres.getHost() + ":" + postgres.getMappedPort(5432) + "/" + name;
    }

    private static ConfigurableApplicationContext start(String url, String city, String profile) {
        PostgreSQLContainer postgres = TestcontainersConfiguration.postgres();
        return new SpringApplicationBuilder(UserServiceApplication.class).run(
                "--spring.profiles.active=" + profile,
                "--shoploc.city=" + city,
                "--server.port=0",
                "--spring.datasource.url=" + url,
                "--spring.datasource.username=" + postgres.getUsername(),
                "--spring.datasource.password=" + postgres.getPassword());
    }
}
