package de.acme.speclab.audit.application;

import de.acme.speclab.audit.AuditEvent;
import de.acme.speclab.audit.AuditTrail;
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
}
