package ru.ithub.desk.report;

import java.time.Instant;
import java.util.List;
import ru.ithub.desk.ticket.Priority;
import ru.ithub.desk.ticket.Status;

public interface ReportSource {
    record Row(
            Status status, Priority priority, Instant createdAt, Instant dueAt, Instant closedAt) {}

    List<Row> createdBetween(Instant from, Instant to);
}
