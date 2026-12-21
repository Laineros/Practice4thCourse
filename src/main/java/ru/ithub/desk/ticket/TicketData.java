package ru.ithub.desk.ticket;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

public final class TicketData {
    private TicketData() {}

    public record Create(
            @Schema(example = "Сбой входа в почту", minLength = 1) @NotBlank @Size(max = 200)
                    String title,
            @Schema(example = "Ошибка при авторизации") @Size(max = 5000) String description,
            @Schema(example = "1", minimum = "1") @NotNull @Positive Long categoryId,
            @Schema(defaultValue = "MEDIUM") Priority priority,
            @Schema(example = "2027-01-03T08:30:00Z") Instant dueAt) {
        public Create {
            title = title == null ? null : title.strip();
            if (priority == null) priority = Priority.MEDIUM;
        }
    }

    public record Edit(
            @Size(max = 5000) String description, @NotNull Priority priority, Instant dueAt) {}

    public record Transition(@Schema(example = "IN_PROGRESS") @NotNull Status status) {}

    public record Category(long id, String name) {}

    public record HistoryEntry(Status fromStatus, Status toStatus, Instant changedAt) {}

    public record Filter(
            Status status,
            Priority priority,
            Long categoryId,
            Boolean overdue,
            int page,
            int size) {
        public Filter {
            if (page < 0 || size < 1 || size > 100 || (categoryId != null && categoryId <= 0)) {
                throw new IllegalArgumentException(
                        "Проверьте page ≥ 0, size от 1 до 100 и categoryId > 0");
            }
        }
    }

    public record Page(List<Ticket> items, int page, int size, long total) {}
}
