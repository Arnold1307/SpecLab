package de.acme.speclab.spec.application;

import java.util.List;

/**
 * Prüft ein Markdown-Dokument im Format factory-spec/v1 vor der Auslieferung.
 */
public interface FactorySpecValidator {

    ValidationOutcome validate(String markdown);

    sealed interface ValidationOutcome permits Valid, Invalid, Unavailable {}

    record Valid() implements ValidationOutcome {}

    record Invalid(List<Problem> errors) implements ValidationOutcome {}

    record Unavailable(String reason) implements ValidationOutcome {}

    record Problem(String path, String message) {}
}
