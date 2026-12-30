package de.acme.speclab.acceptance.api;

import de.acme.speclab.acceptance.domain.Acceptance;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.shared.Role;

import java.time.LocalDateTime;
import java.util.UUID;

// Hinweis: persona.PersonaView hat keine statische from(Persona)-Fabrikmethode (nur
// PersonaService.view(Persona), package-private in persona.application) - daher wird der Record
// hier direkt aus den Gettern gebaut, exakt wie approval.api.ApprovalView (Task 2).
// acceptance.getPersona()/getSpecVersion() sind LAZY; from(...) darf deshalb nur innerhalb einer
// offenen Hibernate-Session aufgerufen werden (siehe AcceptanceService.acceptancesFor /
// AcceptanceRepository.findBySpecVersionId mit JOIN FETCH).
public record AcceptanceView(
    UUID id,
    UUID specVersionId,
    Role role,
    PersonaView persona,
    String status,
    LocalDateTime acceptedAt,
    String retestReason,
    String comment
) {
    public static AcceptanceView from(Acceptance acceptance) {
        var p = acceptance.getPersona();
        return new AcceptanceView(
            acceptance.getId(),
            acceptance.getSpecVersion().getId(),
            acceptance.getRole(),
            new PersonaView(p.getId(), p.getName(), p.getRole(), p.getAvatarColor()),
            acceptance.getStatus().name(),
            acceptance.getAcceptedAt(),
            acceptance.getRetestReason(),
            acceptance.getComment()
        );
    }
}
