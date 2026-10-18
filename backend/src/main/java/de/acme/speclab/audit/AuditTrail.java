package de.acme.speclab.audit;

import de.acme.speclab.audit.domain.ActorKind;
import de.acme.speclab.audit.domain.AuditLogEntry;

import java.util.Map;
import java.util.UUID;

public interface AuditTrail {

    AuditLogEntry recordEvent(String actorAccountId,
                              ActorKind actorKind,
                              UUID projectId,
                              String action,
                              String targetType,
                              String targetId,
                              Map<String, ?> details);
}
