package ru.ithub.desk.report

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import ru.ithub.desk.ticket.Priority
import ru.ithub.desk.ticket.Status
import ru.ithub.desk.ticket.Ticket
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class SummaryTest {
    private val start = Instant.parse("2026-03-01T10:00:00Z")
    private val end = start.plusSeconds(60)
    private val clock = Clock.fixed(end, ZoneOffset.UTC)

    private fun summary(vararg rows: ReportSource.Row): Summary {
        val source =
            ReportSource { from, to ->
                assertThat(from).isEqualTo(start)
                assertThat(to).isEqualTo(end)
                rows.toList()
            }
        return SummaryService(source, clock).summarize(start, end)
    }

    @Test
    fun emptyPeriodKeepsAllGroupsAndNullAverage() {
        val report = summary()
        assertThat(report.total).isZero()
        assertThat(report.byStatus).hasSize(4)
        assertThat(report.byStatus.values).containsOnly(0)
        assertThat(report.byPriority).hasSize(3)
        assertThat(report.byPriority.values).containsOnly(0)
        assertThat(report.averageResolutionSeconds).isNull()
    }

    @Test
    fun cancelledAndUnfinishedDoNotContributeToAverage() {
        val report =
            summary(
                ReportSource.Row(Status.CANCELLED, Priority.HIGH, start, start, end),
                ReportSource.Row(Status.IN_PROGRESS, Priority.HIGH, start, start, null),
                ReportSource.Row(Status.NEW, Priority.LOW, start, end, null),
            )
        assertThat(report.averageResolutionSeconds).isNull()
        assertThat(report.overdue).isEqualTo(1)
        assertThat(report.byPriority[Priority.HIGH]).isEqualTo(2)
        assertThat(report.byStatus[Status.IN_PROGRESS]).isEqualTo(1)
    }

    @Test
    fun usesFractionalSecondsEvenWhenResolvedOutsidePeriod() {
        val report =
            summary(
                ReportSource.Row(Status.RESOLVED, Priority.LOW, start, null, start.plusMillis(1500)),
                ReportSource.Row(Status.RESOLVED, Priority.HIGH, start, null, start.plusSeconds(90)),
                ReportSource.Row(Status.CANCELLED, Priority.HIGH, start, null, end),
            )
        assertThat(report.averageResolutionSeconds).isEqualTo(45.75)
        assertThat(report.total).isEqualTo(3)
    }

    @Test
    fun invalidPeriodDoesNotReadDatabase() {
        val service = SummaryService(ReportSource { _, _ -> error("Unexpected query") }, clock)
        assertThatThrownBy { service.summarize(end, start) }.isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { service.summarize(end, end) }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun javaOverdueRuleIsStrict() {
        assertThat(Ticket.isOverdue(Status.NEW, end, end)).isFalse()
        assertThat(Ticket.isOverdue(Status.IN_PROGRESS, start, end)).isTrue()
        assertThat(Ticket.isOverdue(Status.RESOLVED, start, end)).isFalse()
    }
}
