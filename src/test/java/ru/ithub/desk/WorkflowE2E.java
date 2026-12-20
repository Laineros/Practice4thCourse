package ru.ithub.desk;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class WorkflowE2E extends PostgresApi {
    @Test
    void registerEditWorkResolveAndReport() throws Exception {
        String path = create("Не открывается почта");
        var initial = get(path);
        assertThat(initial.get("status").asText()).isEqualTo("NEW");
        assertThat(initial.get("priority").asText()).isEqualTo("MEDIUM");
        assertThat(initial.get("createdAt").asText()).isEqualTo(NOW.toString());
        assertThat(initial.get("closedAt").isNull()).isTrue();
        assertThat(get(path + "/history").size()).isZero();

        var updated =
                call(
                        "PUT",
                        path,
                        """
            {"priority":"HIGH","description":"Код 403","dueAt":"2026-02-28T15:00:00Z"}
            """,
                        200);
        assertThat(updated.get("overdue").asBoolean()).isTrue();
        assertThat(updated.get("description").asText()).isEqualTo("Код 403");
        assertThat(updated.get("priority").asText()).isEqualTo("HIGH");
        assertThat(transition(path, "IN_PROGRESS", 200).get("closedAt").isNull()).isTrue();
        var closed = transition(path, "RESOLVED", 200);
        assertThat(closed.get("closedAt").asText()).isEqualTo(NOW.toString());
        assertThat(closed.get("overdue").asBoolean()).isFalse();
        assertThat(get(path)).isEqualTo(closed);
        var log = get(path + "/history");
        assertThat(log.size()).isEqualTo(2);
        assertThat(log.get(0).get("fromStatus").asText()).isEqualTo("NEW");
        assertThat(log.get(0).get("toStatus").asText()).isEqualTo("IN_PROGRESS");
        assertThat(log.get(1).get("fromStatus").asText()).isEqualTo("IN_PROGRESS");
        assertThat(log.get(1).get("toStatus").asText()).isEqualTo("RESOLVED");
        assertThat(log.get(1).get("changedAt")).isEqualTo(closed.get("closedAt"));
        var report = get(SUMMARY);
        assertThat(report.at("/byStatus/RESOLVED").asInt()).isOne();
        assertThat(report.at("/byPriority/HIGH").asInt()).isOne();
        assertThat(report.get("averageResolutionSeconds").asDouble()).isZero();
    }

    @Test
    void rejectedReopeningAndEditLeaveTicketAndHistoryUntouched() throws Exception {
        String path = create("Восстановить доступ");
        transition(path, "IN_PROGRESS", 200);
        var closed = transition(path, "RESOLVED", 200);
        var history = get(path + "/history");
        assertThat(transition(path, "IN_PROGRESS", 409).get("code").asText()).isEqualTo("CONFLICT");
        call(
                "PUT",
                path,
                """
            {"priority":"LOW","description":"Попытка правки"}
            """,
                409);
        assertThat(get(path)).isEqualTo(closed);
        assertThat(get(path + "/history")).isEqualTo(history);
        assertThat(get(SUMMARY).at("/byStatus/RESOLVED").asInt()).isOne();
    }
}
