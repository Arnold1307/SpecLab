package de.acme.speclab.approval.api;

import de.acme.speclab.approval.domain.Approval;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.shared.Role;

import java.time.LocalDateTime;
import java.util.UUID;

// Hinweis: persona.PersonaView hat keine statische from(Persona)-Fabrikmethode (nur
// PersonaService.view(Persona), package-private in persona.application) – daher wird der Record
// hier direkt aus den Gettern gebaut. approval.getPersona()/getSpecVersion() sind LAZY; from(...)
// darf deshalb nur innerhalb einer offenen Hibernate-Session aufgerufen werden (siehe
// ApprovalService.approvalsFor / Gate1ApprovalRepository.findBySpecVersionId mit JOIN FETCH).
public record ApprovalView(
    UUID id,
    UUID specVersionId,
    Role role,
    PersonaView persona,
    LocalDateTime approvedAt,
    String comment
) {
    public static ApprovalView from(Approval approval) {
        var p = approval.getPersona();
        return new ApprovalView(
            approval.getId(),
            approval.getSpecVersion().getId(),
            approval.getRole(),
            new PersonaView(p.getId(), p.getName(), p.getRole(), p.getAvatarColor()),
            approval.getApprovedAt(),
            approval.getComment()
        );
    }
}
