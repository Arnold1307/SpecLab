package de.acme.speclab.identity.application;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "speclab.auth")
public class AuthProperties {
    private boolean localLoginEnabled = true;
    /** Lets the first SSO login take over an existing local account or persona with the same name. Off by default. */
    private boolean linkSsoByUsername = false;

    public boolean isLocalLoginEnabled() {
        return localLoginEnabled;
    }

    public boolean isLinkSsoByUsername() {
        return linkSsoByUsername;
    }

    public void setLinkSsoByUsername(boolean linkSsoByUsername) {
        this.linkSsoByUsername = linkSsoByUsername;
    }

    public void setLocalLoginEnabled(boolean localLoginEnabled) {
        this.localLoginEnabled = localLoginEnabled;
    }
}
