package de.acme.speclab.spec.application;

import java.net.URI;
import java.util.UUID;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("speclab.handoff")
public record ActorHandoffProperties(URI actorUrl, UUID teamId, String token) {
    public boolean enabled() { return token != null && !token.isBlank(); }
    @Override public String toString() {
        return "ActorHandoffProperties[actorUrl=" + actorUrl + ", teamId=" + teamId
                + ", token=" + (enabled() ? "<gesetzt>" : "<fehlt>") + "]";
    }
}
