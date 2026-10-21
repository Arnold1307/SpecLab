package de.acme.speclab.shared;

import java.util.UUID;

/** Principal eines API-Tokens. Die Identity-Schicht implementiert es; andere Module lesen nur diese Sicht. */
public interface ApiClientPrincipal {
    UUID tokenId();
    UUID projectId();
    String creatorPersonaId();
}
