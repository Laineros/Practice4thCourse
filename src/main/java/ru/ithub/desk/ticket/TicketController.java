package ru.ithub.desk.ticket;

import static ru.ithub.desk.ticket.TicketData.*;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@Tag(name = "Заявки")
public class TicketController {
    private final TicketService service;

    public TicketController(TicketService service) {
        this.service = service;
    }

    @GetMapping("/categories")
    @Operation(summary = "Получить справочник категорий")
    public List<Category> categories() {
        return service.categories();
    }

    @PostMapping("/tickets")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Зарегистрировать заявку")
    public ResponseEntity<Ticket> create(@Valid @RequestBody Create request) {
        Ticket ticket = service.create(request);
        return ResponseEntity.created(URI.create("/api/tickets/" + ticket.id())).body(ticket);
    }

    @GetMapping("/tickets/{id}")
    @Operation(summary = "Открыть карточку")
    public Ticket get(@PathVariable long id) {
        return service.get(id);
    }

    @PutMapping("/tickets/{id}")
    @Operation(summary = "Заменить описание, приоритет и срок")
    public Ticket edit(@PathVariable long id, @Valid @RequestBody Edit request) {
        return service.edit(id, request);
    }

    @PatchMapping("/tickets/{id}/status")
    @Operation(summary = "Изменить статус с записью в историю")
    public Ticket transition(@PathVariable long id, @Valid @RequestBody Transition request) {
        return service.transition(id, request.status());
    }

    @GetMapping("/tickets/{id}/history")
    @Operation(summary = "Просмотреть переходы в порядке выполнения")
    public List<HistoryEntry> history(@PathVariable long id) {
        return service.history(id);
    }

    @GetMapping("/tickets")
    @Operation(
            summary = "Найти заявки",
            description = "Страницы с 0, размер от 1 до 100. Сначала новые.")
    public Page list(
            @RequestParam(required = false) Status status,
            @RequestParam(required = false) Priority priority,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Boolean overdue,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.search(new Filter(status, priority, categoryId, overdue, page, size));
    }
}
