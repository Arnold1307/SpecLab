package de.acme.speclab.spec.application;

import java.util.List;

/**
 * Prüft ein Paket im Format factory-spec/v1 vor der Auslieferung. Die Implementierung hängt von der Form des
 * Pontix-Validators ab (Design, offene Frage 1). Ohne Implementierung gilt fail closed: es wird nichts ausgeliefert.
 */
public interface FactorySpecValidator {

    ValidationOutcome validate(String json);

    sealed interface ValidationOutcome permits Valid, Invalid, Unavailable {}

    record Valid() implements ValidationOutcome {}

    record Invalid(List<Problem> errors) implements ValidationOutcome {}

    record Unavailable(String reason) implements ValidationOutcome {}

    record Problem(String path, String message) {}
}
