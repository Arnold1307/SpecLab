package de.acme.speclab.audit.application;

import de.acme.speclab.audit.AuditEvent;
import de.acme.speclab.audit.ActorKind;
import de.acme.speclab.audit.AuditTrail;
import de.acme.speclab.shared.events.SpecSubmittedWithFindings;
import java.util.Map;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class AuditEventListener {

    private final AuditTrail auditTrail;

    public AuditEventListener(AuditTrail auditTrail) {
        this.auditTrail = auditTrail;
    }

    @EventListener
    public void onAuditEvent(AuditEvent event) {
        auditTrail.recordEvent(
                event.actorAccountId(),
                event.actorKind(),
                event.projectId(),
                event.action(),
                event.targetType(),
                event.targetId(),
                event.details()
        );
    }

    /** Owned by the spec module; audit only records it, so spec needs no dependency on audit. */
    @EventListener
    public void onSpecSubmittedWithFindings(SpecSubmittedWithFindings event) {
        auditTrail.recordEvent(
                event.actorPersonaId(),
                ActorKind.USER,
                null,
                "SPEC_SUBMITTED_WITH_FINDINGS",
                "SPEC_VERSION",
                event.specVersionId().toString(),
                Map.of("reason", event.reason(), "findings", event.findingCodes())
        );
    }
}
