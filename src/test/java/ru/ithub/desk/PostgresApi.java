package ru.ithub.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest(webEnvironment = RANDOM_PORT)
@Import(PostgresApi.FixedTime.class)
abstract class PostgresApi {
    static final Instant NOW = Instant.parse("2026-03-01T10:00:00Z");
    static final String TICKETS = "/api/tickets";
    static final String SUMMARY =
            "/api/reports/summary?from=2026-03-01T10:00:00Z&to=2026-03-01T12:00:00Z";
    private static final HttpClient CLIENT = HttpClient.newHttpClient();
    private static final PostgreSQLContainer<?> DATABASE =
            new PostgreSQLContainer<>("postgres:17.6");

    @TestConfiguration
    static class FixedTime {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        DATABASE.start();
        properties.add("spring.datasource.url", DATABASE::getJdbcUrl);
        properties.add("spring.datasource.username", DATABASE::getUsername);
        properties.add("spring.datasource.password", DATABASE::getPassword);
    }

    @LocalServerPort private int port;
    @Autowired private ObjectMapper mapper;
    @Autowired JdbcTemplate db;

    @BeforeEach
    void reset() {
        db.execute("TRUNCATE status_history, tickets RESTART IDENTITY");
    }

    JsonNode call(String method, String path, String json, int expected) throws Exception {
        HttpRequest request =
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Content-Type", "application/json")
                        .timeout(Duration.ofSeconds(15))
                        .method(
                                method,
                                json == null
                                        ? HttpRequest.BodyPublishers.noBody()
                                        : HttpRequest.BodyPublishers.ofString(json))
                        .build();
        var response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode())
                .as("%s %s: %s", method, path, response.body())
                .isEqualTo(expected);
        var body = mapper.readTree(response.body());
        if (expected == 201) {
            assertThat(response.headers().firstValue("location"))
                    .contains(TICKETS + "/" + body.get("id").asLong());
        }
        if (expected >= 400) {
            assertThat(body.get("status").asInt()).isEqualTo(expected);
            assertThat(body.get("message").asText()).isNotBlank();
            assertThat(body.get("path").asText()).isEqualTo(request.uri().getPath());
            assertThat(body.get("code").asText()).isNotBlank();
            assertThat(body.size()).isEqualTo(4);
        }
        return body;
    }

    JsonNode get(String path) throws Exception {
        return call("GET", path, null, 200);
    }

    String create(String name) throws Exception {
        JsonNode ticket =
                call(
                        "POST",
                        TICKETS,
                        """
            {"title":"%s","categoryId":1}
            """
                                .formatted(name),
                        201);
        return TICKETS + "/" + ticket.get("id").asLong();
    }

    JsonNode transition(String path, String next, int expected) throws Exception {
        return call(
                "PATCH",
                path + "/status",
                """
            {"status":"%s"}
            """
                        .formatted(next),
                expected);
    }
}
