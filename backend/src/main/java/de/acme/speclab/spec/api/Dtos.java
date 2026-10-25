package de.acme.speclab.spec.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

final class Dtos {
    private Dtos() {}
    record ScenarioRequest(@NotNull(message = "Anforderung fehlt.") UUID requirementId,
                           @NotBlank(message = "Bitte einen Titel angeben.") @Size(max = 200, message = "Höchstens 200 Zeichen.") String title,
                           @NotBlank(message = "Bitte „Angenommen“ ausfüllen.") @Size(max = 1000, message = "Höchstens 1000 Zeichen.") String given,
                           @NotBlank(message = "Bitte „Wenn“ ausfüllen.") @Size(max = 1000, message = "Höchstens 1000 Zeichen.") String when,
                           @NotBlank(message = "Bitte „Dann“ ausfüllen.") @Size(max = 1000, message = "Höchstens 1000 Zeichen.") String then) {}
    record TaskRequest(@NotBlank(message = "Bitte einen Text angeben.") @Size(max = 500, message = "Höchstens 500 Zeichen.") String text,
                       boolean done) {}
    record SubmitRequest(boolean confirmWarnings, String overrideReason) {}
    record DependencyRequest(@NotNull(message = "Bitte Abhängigkeiten angeben.") List<@NotNull(message = "Ungültige Abhängigkeit.") UUID> dependsOn) {}
}
