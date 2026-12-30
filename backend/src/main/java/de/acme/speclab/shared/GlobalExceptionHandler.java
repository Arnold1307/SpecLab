package de.acme.speclab.shared;

import jakarta.persistence.OptimisticLockException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.util.LinkedHashMap;
import java.util.Map;

// @Order stellt sicher, dass diese Advice vor Spring Boots eigener
// ProblemDetailsExceptionHandler (aktiviert über spring.mvc.problemdetails.enabled=true)
// greift; sonst gewinnt bei gleichrangigen @ControllerAdvice-Beans für
// MethodArgumentNotValidException Boots Standardtext statt unserer "fields"-Map.
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(DomainRuleViolation.class)
    ProblemDetail rule(DomainRuleViolation e) {
        return problem(HttpStatus.CONFLICT, "Aktion nicht möglich", e.getMessage());
    }

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail notFound(NotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "Nicht gefunden", e.getMessage());
    }

    @ExceptionHandler(AiUnavailableException.class)
    ProblemDetail ai(AiUnavailableException e) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "KI nicht erreichbar", e.getMessage());
    }

    @ExceptionHandler({OptimisticLockingFailureException.class, OptimisticLockException.class})
    ProblemDetail conflict(Exception e) {
        return problem(HttpStatus.CONFLICT, "Gleichzeitige Änderung",
                "Jemand hat das gerade geändert. Bitte neu laden.");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalid(MethodArgumentNotValidException e) {
        ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, "Eingabe prüfen", "Bitte die markierten Felder prüfen.");
        Map<String, String> fields = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors().forEach(f -> fields.put(f.getField(), f.getDefaultMessage()));
        pd.setProperty("fields", fields);
        return pd;
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setTitle(title);
        return pd;
    }
}
