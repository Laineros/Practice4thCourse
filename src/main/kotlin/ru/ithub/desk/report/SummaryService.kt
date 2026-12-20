package ru.ithub.desk.report

import org.springframework.stereotype.Service
import ru.ithub.desk.ticket.Priority
import ru.ithub.desk.ticket.Status
import ru.ithub.desk.ticket.Ticket
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

@Service
class SummaryService(
    private val source: ReportSource,
    private val clock: Clock,
) {
    fun summarize(
        from: Instant,
        to: Instant,
    ): Summary {
        require(from < to) { "Начало периода должно быть раньше конца" }
        val rows = source.createdBetween(from, to)
        val now = clock.instant().truncatedTo(ChronoUnit.MICROS)
        val statuses = rows.groupingBy { it.status() }.eachCount()
        val priorities = rows.groupingBy { it.priority() }.eachCount()
        val seconds =
            rows
                .filter { it.status() == Status.RESOLVED }
                .mapNotNull { row ->
                    row.closedAt()?.let { end ->
                        val duration = Duration.between(row.createdAt(), end)
                        duration.seconds + duration.nano / 1e9
                    }
                }

        return Summary(
            total = rows.size,
            byStatus = Status.values().associateWith { statuses[it] ?: 0 },
            byPriority = Priority.values().associateWith { priorities[it] ?: 0 },
            overdue = rows.count { Ticket.isOverdue(it.status(), it.dueAt(), now) },
            averageResolutionSeconds = seconds.takeIf { it.isNotEmpty() }?.average(),
        )
    }
}
