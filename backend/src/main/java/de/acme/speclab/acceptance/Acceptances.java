package de.acme.speclab.acceptance;

import java.util.UUID;

public interface Acceptances {
    boolean hasPersonaAccepted(UUID specVersionId, String personaId);
}
