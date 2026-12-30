package de.acme.speclab.ai;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

/** modelRef == null: gespeicherte Wahl pro Person und Phase, sonst erstes passendes Katalogmodell. */
public record LlmRequest(
        LlmPurpose purpose,
        String system,
        String user,
        UUID workItemId,
        String personaId,
        Duration timeout,
        Map<String, String> hints,
        ModelRef modelRef
) {
    public LlmRequest(LlmPurpose purpose, String system, String user, UUID workItemId, String personaId,
                      Duration timeout, Map<String, String> hints) {
        this(purpose, system, user, workItemId, personaId, timeout, hints, null);
    }
}
