package de.acme.speclab.feature.api;

import de.acme.speclab.integration.TicketView;
import de.acme.speclab.shared.Stage;
import jakarta.validation.constraints.*;

final class Dtos {
    private Dtos() {}
    record WikiHint(String title, String ref, String excerpt) {}
    record TicketDetail(TicketView ticket, WikiHint hint) {}
    record CreateTicketRequest(
            @NotBlank(message = "Bitte einen Titel angeben.") @Size(max = 200, message = "Höchstens 200 Zeichen.") String title,
            @NotBlank @Pattern(regexp = "Story|Task|Bug|Epic", message = "Unbekannter Typ.") String type,
            @NotBlank @Pattern(regexp = "HIGH|MEDIUM|LOW", message = "Unbekannte Priorität.") String priority,
            @Size(max = 4000, message = "Höchstens 4000 Zeichen.") String description) {}
    record FromTicketRequest(@NotBlank(message = "Bitte ein Ticket wählen.") String ticketKey) {}
    record MoveRequest(@NotNull(message = "Bitte eine Spalte wählen.") Stage stage,
                       @Size(max = 300, message = "Höchstens 300 Zeichen.") String reason) {}
}
