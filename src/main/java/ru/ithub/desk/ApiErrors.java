package ru.ithub.desk;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import ru.ithub.desk.ticket.TicketException;

@RestControllerAdvice
public class ApiErrors {
    private static final Logger log = LoggerFactory.getLogger(ApiErrors.class);

    public record ErrorBody(int status, String code, String message, String path) {}

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorBody> handle(Exception e, HttpServletRequest request) {
        HttpStatus status = HttpStatus.BAD_REQUEST;
        String message;
        if (e instanceof TicketException error) {
            status = error.status();
            message = error.getMessage();
        } else if (e instanceof MethodArgumentNotValidException error) {
            message =
                    "Проверьте поле " + error.getBindingResult().getFieldErrors().get(0).getField();
        } else if (e instanceof IllegalArgumentException) {
            message = e.getMessage();
        } else if (e instanceof HttpMessageNotReadableException) {
            message = "Проверьте JSON, формат даты и допустимые значения полей";
        } else if (e instanceof MethodArgumentTypeMismatchException error) {
            message = "Неверное значение параметра " + error.getName();
        } else if (e instanceof ErrorResponse error) {
            status = HttpStatus.valueOf(error.getStatusCode().value());
            message = status.getReasonPhrase();
        } else {
            log.error("Ошибка обработки {}", request.getRequestURI(), e);
            status = HttpStatus.INTERNAL_SERVER_ERROR;
            message = "Внутренняя ошибка сервиса";
        }
        String code = status == HttpStatus.BAD_REQUEST ? "VALIDATION" : status.name();
        return ResponseEntity.status(status)
                .body(new ErrorBody(status.value(), code, message, request.getRequestURI()));
    }
}
