package de.acme.speclab.audit;

import java.util.Map;
import java.util.UUID;

public record AuditEvent(
        String actorAccountId,
        ActorKind actorKind,
        UUID projectId,
        String action,
        String targetType,
        String targetId,
        Map<String, ?> details
) {
    public AuditEvent(String actorAccountId,
                      ActorKind actorKind,
                      UUID projectId,
                      String action,
                      String targetType,
                      String targetId) {
        this(actorAccountId, actorKind, projectId, action, targetType, targetId, Map.of());
    }
}
