package de.acme.speclab.ai;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

public record LlmRequest(
        LlmPurpose purpose,
        String system,
        String user,
        UUID workItemId,
        String personaId,
        Duration timeout,
        Map<String, String> hints
) {}
