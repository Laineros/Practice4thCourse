package ru.ithub.desk.report;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "Отчёты")
@RequestMapping("/api/reports")
public class ReportController {
    private final SummaryService service;

    public ReportController(SummaryService service) {
        this.service = service;
    }

    @GetMapping("/summary")
    @Operation(
            summary = "Получить сводку по дате регистрации",
            description =
                    "Интервал [from, to), даты с зоной. Среднее время в секундах только для RESOLVED.")
    public Summary summary(
            @Parameter(
                            description = "Начало периода включительно",
                            example = "2020-01-01T00:00:00Z")
                    @RequestParam
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    Instant from,
            @Parameter(
                            description = "Верхняя граница в выборку не входит",
                            example = "2100-01-01T00:00:00Z")
                    @RequestParam
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    Instant to) {
        return service.summarize(from, to);
    }
}
