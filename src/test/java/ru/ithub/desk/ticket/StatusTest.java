package ru.ithub.desk.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static ru.ithub.desk.ticket.Status.*;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class StatusTest {
    private static final Instant NOW = Instant.parse("2026-03-01T10:00:00Z");

    @ParameterizedTest
    @EnumSource(Status.class)
    void onlyFourDirectedTransitionsExist(Status from) {
        for (Status target : Status.values()) {
            boolean expected =
                    switch (from) {
                        case NEW -> target == IN_PROGRESS || target == CANCELLED;
                        case IN_PROGRESS -> target == RESOLVED || target == CANCELLED;
                        default -> false;
                    };
            assertThat(from.allows(target)).as("%s → %s", from, target).isEqualTo(expected);
        }
    }

    @Test
    void exactDeadlineIsStillOnTime() {
        assertThat(Ticket.isOverdue(NEW, NOW, NOW)).isFalse();
        assertThat(Ticket.isOverdue(NEW, NOW, NOW.plusNanos(1000))).isTrue();
    }

    @Test
    void missingAndFutureDeadlinesAreOnTime() {
        assertThat(Ticket.isOverdue(IN_PROGRESS, null, NOW)).isFalse();
        assertThat(Ticket.isOverdue(NEW, NOW.plusSeconds(5), NOW)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(Status.class)
    void onlyActiveTicketsCanBeOverdue(Status status) {
        assertThat(Ticket.isOverdue(status, NOW.minusSeconds(1), NOW))
                .isEqualTo(status == NEW || status == IN_PROGRESS);
    }
}
