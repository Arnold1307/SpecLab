package de.acme.speclab.integration.api;

import de.acme.speclab.integration.JiraUnavailableException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** A Jira outage is a temporary failure of an external system, so the user sees 503 with the readable reason. */
@RestControllerAdvice
public class JiraExceptionHandler {

    @ExceptionHandler(JiraUnavailableException.class)
    ProblemDetail unavailable(JiraUnavailableException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
        problem.setTitle("Jira nicht erreichbar");
        return problem;
    }
}
