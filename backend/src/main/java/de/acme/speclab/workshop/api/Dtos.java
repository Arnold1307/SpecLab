package de.acme.speclab.workshop.api;

import de.acme.speclab.workshop.domain.Step;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

final class Dtos {
    private Dtos() {}
    record AnswerRequest(@NotNull(message = "Frage fehlt.") UUID questionId,
                         @NotBlank(message = "Bitte eine Antwort auswählen oder eingeben.")
                         @Size(max = 2000, message = "Höchstens 2000 Zeichen.") String text, de.acme.speclab.ai.ModelRef modelRef) {}
    record StepRequest(@NotNull(message = "Schritt fehlt.") Step step) {}
    record EditDecisionRequest(@NotBlank(message = "Bitte einen Text angeben.")
                               @Size(max = 2000, message = "Höchstens 2000 Zeichen.") String text) {}
}
