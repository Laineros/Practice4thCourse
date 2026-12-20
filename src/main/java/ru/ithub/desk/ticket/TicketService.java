package ru.ithub.desk.ticket;

import static org.springframework.http.HttpStatus.*;
import static ru.ithub.desk.ticket.TicketData.*;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketService {
    private final TicketRepository repository;
    private final Clock clock;

    public TicketService(TicketRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public List<Category> categories() {
        return repository.categories();
    }

    @Transactional
    public Ticket create(Create request) {
        if (!repository.categoryExists(request.categoryId())) {
            throw new IllegalArgumentException("Категория не найдена");
        }
        return repository.insert(request, now());
    }

    public Ticket get(long id) {
        return require(id, false);
    }

    @Transactional
    public Ticket edit(long id, Edit request) {
        Ticket ticket = require(id, true);
        if (!ticket.status().isOpen()) {
            throw new TicketException(CONFLICT, "Нельзя редактировать закрытую заявку");
        }
        return repository.edit(id, request, now());
    }

    @Transactional
    public Ticket transition(long id, Status target) {
        Status current = require(id, true).status();
        if (!current.allows(target)) {
            throw new TicketException(CONFLICT, "Недопустимый переход " + current + " → " + target);
        }
        Instant changed = now();
        Ticket updated = repository.setStatus(id, target, changed);
        repository.appendHistory(id, current, target, changed);
        return updated;
    }

    public List<HistoryEntry> history(long id) {
        require(id, false);
        return repository.history(id);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page search(Filter filter) {
        return repository.search(filter, now());
    }

    private Ticket require(long id, boolean lock) {
        return repository
                .find(id, now(), lock)
                .orElseThrow(() -> new TicketException(NOT_FOUND, "Заявка " + id + " не найдена"));
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
