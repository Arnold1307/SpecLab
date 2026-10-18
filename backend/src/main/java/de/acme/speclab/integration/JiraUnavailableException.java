package de.acme.speclab.integration;

/**
 * Jira cannot be reached or refuses the request (network, token, rate limit). Callers record this in the
 * workflow audit trail; the message never contains the API token.
 */
public class JiraUnavailableException extends RuntimeException {
    public JiraUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }

    public JiraUnavailableException(String message) {
        super(message);
    }
}
