package ru.ithub.desk.ticket;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ru.ithub.desk.ticket.Status.*;
import static ru.ithub.desk.ticket.TicketData.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpStatus;

class TicketServiceTest {
    private final Instant now = Instant.parse("2026-02-01T00:00:00Z");
    private final TicketRepository repository = mock(TicketRepository.class);
    private final TicketService service =
            new TicketService(repository, Clock.fixed(now, ZoneOffset.UTC));

    private void stubLocked(Status status) {
        Ticket ticket =
                new Ticket(
                        1,
                        "Почта",
                        null,
                        1,
                        Priority.HIGH,
                        status,
                        now.minusSeconds(2),
                        null,
                        status.isOpen() ? null : now,
                        false);
        when(repository.find(1L, now, true)).thenReturn(Optional.of(ticket));
    }

    @Test
    void historyUsesSameTimestampAsStatus() {
        stubLocked(IN_PROGRESS);
        service.transition(1L, RESOLVED);
        verify(repository).setStatus(1L, RESOLVED, now);
        verify(repository).appendHistory(1L, IN_PROGRESS, RESOLVED, now);
    }

    @Test
    void cannotSkipInProgress() {
        stubLocked(NEW);
        assertThatThrownBy(() -> service.transition(1L, RESOLVED))
                .isInstanceOf(TicketException.class);
        verify(repository).find(1L, now, true);
        verifyNoMoreInteractions(repository);
    }

    @ParameterizedTest
    @EnumSource(
            value = Status.class,
            names = {"RESOLVED", "CANCELLED"})
    void terminalTicketsAreImmutable(Status status) {
        stubLocked(status);
        assertThatThrownBy(() -> service.edit(1L, new Edit("Правка", Priority.LOW, now)))
                .isInstanceOfSatisfying(
                        TicketException.class,
                        e -> assertThat(e.status()).isEqualTo(HttpStatus.CONFLICT));
        verify(repository).find(1L, now, true);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void unknownCategoryPreventsInsert() {
        assertThatThrownBy(() -> service.create(new Create("Вход", null, 7L, null, null)))
                .isInstanceOf(IllegalArgumentException.class);
        verify(repository).categoryExists(7L);
        verifyNoMoreInteractions(repository);
    }
}
