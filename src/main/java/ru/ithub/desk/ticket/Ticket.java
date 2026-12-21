package ru.ithub.desk.ticket;

import java.time.Instant;

public record Ticket(
        long id,
        String title,
        String description,
        long categoryId,
        Priority priority,
        Status status,
        Instant createdAt,
        Instant dueAt,
        Instant closedAt,
        boolean overdue) {

    public static boolean isOverdue(Status status, Instant dueAt, Instant now) {
        return status.isOpen() && dueAt != null && dueAt.isBefore(now);
    }
}
