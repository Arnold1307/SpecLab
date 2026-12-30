package de.acme.speclab.integration;

/** Repo-Anbindung nicht konfiguriert, nicht erreichbar oder Zeitüberschreitung. Enthält nie das Token. */
public class RepoUnavailableException extends RuntimeException {
    public RepoUnavailableException(String message) {
        super(message);
    }

    public RepoUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
