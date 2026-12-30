package de.acme.speclab.identity.api;

import de.acme.speclab.identity.application.InvalidAccountInput;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

/**
 * {@link InvalidAccountInput} extends DomainRuleViolation, which the shared GlobalExceptionHandler maps
 * to 409. Controller-local {@code @ExceptionHandler}s take precedence over that advice, so the identity
 * controllers use this to answer 400 instead.
 */
final class IdentityProblems {
    private IdentityProblems() {}

    static ProblemDetail invalidInput(InvalidAccountInput e) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
        pd.setTitle("Eingabe prüfen");
        return pd;
    }
}
