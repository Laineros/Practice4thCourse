package ru.ithub.desk;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;

class TicketApiIT extends PostgresApi {
    @Test
    void migrationsSeedCategoriesAndExposeOpenApi() throws Exception {
        assertThat(
                        db.queryForObject(
                                "SELECT count(*) FROM flyway_schema_history WHERE success AND version IN ('1','2')",
                                Integer.class))
                .isEqualTo(2);
        var categories = get("/api/categories");
        assertThat(categories.size()).isEqualTo(3);
        assertThat(categories.get(0).get("name").asText()).isEqualTo("Доступы");
        var paths = get("/v3/api-docs").get("paths");
        assertThat(paths.has("/api/reports/summary")).isTrue();
        assertThat(paths.get("/api/tickets").has("post")).isTrue();
        assertThat(paths.get("/api/tickets").at("/post/responses").has("201")).isTrue();
        assertThat(get("/actuator/health/readiness").get("status").asText()).isEqualTo("UP");
    }

    @Test
    void invalidRequestsCreateNothing() throws Exception {
        for (String body :
                List.of(
                        "{\"title\":\" \",\"categoryId\":1}",
                        "{\"title\":\"VPN\"}",
                        "{\"title\":\"VPN\",\"categoryId\":99}",
                        "{\"title\":\"VPN\",\"categoryId\":1,\"priority\":\"URGENT\"}",
                        "{\"title\":\"VPN\",\"categoryId\":1,\"priority\":1}",
                        "{\"title\":\"VPN\",\"categoryId\":1,\"status\":\"RESOLVED\"}")) {
            assertThat(call("POST", TICKETS, body, 400).get("code").asText())
                    .isEqualTo("VALIDATION");
        }
        assertThat(get(TICKETS).get("total").asLong()).isZero();
        call("GET", TICKETS + "?size=101", null, 400);
        call("GET", TICKETS + "?priority=URGENT", null, 400);
    }

    @Test
    void unknownTicketIsNotAnEmptyHistory() throws Exception {
        String path = TICKETS + "/725";
        call("GET", path, null, 404);
        call("GET", path + "/history", null, 404);
        call("PUT", path, "{\"priority\":\"HIGH\"}", 404);
        transition(path, "IN_PROGRESS", 404);
    }

    @Test
    void filtersIntersectAndPagesUseStableIdOrder() throws Exception {
        for (int i = 0; i < 3; i++) {
            call(
                    "POST",
                    TICKETS,
                    """
                {"title":"Принтер","categoryId":2,"priority":"HIGH","dueAt":"2026-03-01T09:00:00Z"}
                """,
                    201);
        }
        create("Другая категория");
        transition(TICKETS + "/2", "IN_PROGRESS", 200);
        String query = TICKETS + "?categoryId=2&priority=HIGH&overdue=true&status=NEW&size=1&page=";
        var first = get(query + "0");
        assertThat(first.get("total").asInt()).isEqualTo(2);
        assertThat(first.at("/items/0/id").asInt()).isEqualTo(3);
        assertThat(get(query + "1").at("/items/0/id").asInt()).isOne();
        assertThat(get(query + "2").get("items").size()).isZero();
        assertThat(get(query + "2").get("total").asInt()).isEqualTo(2);
    }

    @Test
    void noDeadlineBelongsToNonOverdueFilter() throws Exception {
        String path = create("Без срока");
        assertThat(get(path).get("overdue").asBoolean()).isFalse();
        assertThat(get(TICKETS + "?overdue=false").get("total").asInt()).isOne();
        assertThat(get(TICKETS + "?overdue=true").get("total").asInt()).isZero();
    }

    @Test
    void deadlineIsStrictAndCanBeCleared() throws Exception {
        String path = create("Пароль");
        var atDeadline =
                call(
                        "PUT",
                        path,
                        """
            {"priority":"LOW","dueAt":"2026-03-01T10:00:00Z"}
            """,
                        200);
        assertThat(atDeadline.get("overdue").asBoolean()).isFalse();
        assertThat(get(TICKETS + "?overdue=false").get("total").asInt()).isOne();
        assertThat(get(SUMMARY).get("overdue").asInt()).isZero();
        var cleared = call("PUT", path, "{\"priority\":\"MEDIUM\"}", 200);
        assertThat(cleared.get("dueAt").isNull()).isTrue();
    }

    @Test
    void cancellationFromBothOpenStatesIsFinal() throws Exception {
        for (boolean started : List.of(false, true)) {
            String path = create("Отмена");
            if (started) transition(path, "IN_PROGRESS", 200);
            var cancelled = transition(path, "CANCELLED", 200);
            assertThat(cancelled.get("closedAt").asText()).isEqualTo(NOW.toString());
            transition(path, "NEW", 409);
            call("PUT", path, "{\"priority\":\"LOW\"}", 409);
            assertThat(get(path)).isEqualTo(cancelled);
            assertThat(get(path + "/history").size()).isEqualTo(started ? 2 : 1);
        }
        assertThat(get(SUMMARY).get("averageResolutionSeconds").isNull()).isTrue();
    }

    @Test
    void failedHistoryInsertRollsBackStatus() throws Exception {
        String path = create("Проверка транзакции");
        db.execute("ALTER TABLE status_history ADD CONSTRAINT test_reject CHECK (false)");
        try {
            transition(path, "IN_PROGRESS", 500);
            assertThat(get(path).get("status").asText()).isEqualTo("NEW");
            assertThat(get(path + "/history").size()).isZero();
        } finally {
            db.execute("ALTER TABLE status_history DROP CONSTRAINT test_reject");
        }
    }

    @Test
    void concurrentStartsWriteOnlyOneHistoryEntry() throws Exception {
        String path = create("Конкуренция");
        var pool = Executors.newFixedThreadPool(2);
        var barrier = new CyclicBarrier(2);
        Callable<Integer> start =
                () -> {
                    barrier.await();
                    try {
                        service.transition(1L, ru.ithub.desk.ticket.Status.IN_PROGRESS);
                        return 200;
                    } catch (ru.ithub.desk.ticket.TicketException e) {
                        return e.status().value();
                    }
                };
        try {
            var responses = pool.invokeAll(List.of(start, start));
            assertThat(List.of(responses.get(0).get(), responses.get(1).get()))
                    .containsExactlyInAnyOrder(200, 409);
            assertThat(get(path + "/history").size()).isOne();
        } finally {
            pool.shutdownNow();
        }
    }

    @org.springframework.beans.factory.annotation.Autowired
    private ru.ithub.desk.ticket.TicketService service;

    @Test
    void reportUsesOnlyCreationTimeWithExclusiveUpperBound() throws Exception {
        db.execute(
                """
            INSERT INTO tickets(title,category_id,priority,status,created_at,due_at,closed_at) VALUES
            ('Раньше',1,'HIGH','NEW','2026-03-01 09:59:59Z','2026-03-01 09:00Z',null),
            ('Слева',1,'LOW','RESOLVED','2026-03-01 10:00Z',null,'2026-03-01 13:00Z'),
            ('Внутри',1,'MEDIUM','NEW','2026-03-01 10:00Z','2026-03-01 09:00Z',null),
            ('Справа',1,'HIGH','RESOLVED','2026-03-01 12:00Z',null,'2026-03-01 12:10Z')
            """);
        JsonNode report = get(SUMMARY);
        assertThat(report.get("total").asInt()).isEqualTo(2);
        assertThat(report.at("/byStatus/RESOLVED").asInt()).isOne();
        assertThat(report.at("/byStatus/NEW").asInt()).isOne();
        assertThat(report.at("/byPriority/HIGH").asInt()).isZero();
        assertThat(report.get("overdue").asInt()).isOne();
        assertThat(report.get("averageResolutionSeconds").asDouble()).isEqualTo(10800.0);
    }

    @Test
    void emptyAndInvalidPeriods() throws Exception {
        JsonNode empty = get(SUMMARY);
        assertThat(empty.get("total").asInt()).isZero();
        assertThat(empty.get("averageResolutionSeconds").isNull()).isTrue();
        call("GET", SUMMARY.replace("T12", "T10"), null, 400);
        call("GET", SUMMARY.replace("T12", "T09"), null, 400);
        call("GET", "/api/reports/summary", null, 400);
    }
}
