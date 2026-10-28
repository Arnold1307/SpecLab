package de.acme.speclab.spec.application;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("speclab.pontix.factory-spec-validator")
public record PontixFactorySpecValidatorProperties(boolean enabled, URI baseUrl, String username,
                                                   String password, Duration timeout) {
    public PontixFactorySpecValidatorProperties {
        timeout = timeout == null ? Duration.ofSeconds(5) : timeout;
        if (timeout.isZero() || timeout.isNegative()) {
            throw new IllegalStateException("SPECLAB_PONTIX_VALIDATOR_TIMEOUT muss positiv sein.");
        }
        if (enabled) {
            if (baseUrl == null || !baseUrl.isAbsolute()
                    || !("https".equalsIgnoreCase(baseUrl.getScheme()) || "http".equalsIgnoreCase(baseUrl.getScheme()))) {
                throw new IllegalStateException("SPECLAB_PONTIX_VALIDATOR_BASE_URL muss eine absolute HTTP(S)-URL sein.");
            }
            if (username == null || username.isBlank()) {
                throw new IllegalStateException("SPECLAB_PONTIX_VALIDATOR_USERNAME fehlt.");
            }
            if (password == null || password.isBlank()) {
                throw new IllegalStateException("SPECLAB_PONTIX_VALIDATOR_PASSWORD fehlt.");
            }
        }
    }

    @Override
    public String toString() {
        return "PontixFactorySpecValidatorProperties[enabled=" + enabled + ", baseUrl=" + baseUrl
                + ", username=" + username + ", password=" + (password == null || password.isBlank() ? "<leer>" : "<gesetzt>")
                + ", timeout=" + timeout + "]";
    }
}
