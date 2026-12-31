package de.acme.speclab.webhook.application;

import java.time.Duration;

/** Entscheidet nach einem Versuch, ob der Eintrag fertig ist, erneut versucht wird oder endgültig scheitert. */
public final class WebhookRetryPolicy {

    public enum Decision { DELIVERED, REJECTED, RETRY, FAILED }

    public static final int MAX_ATTEMPTS = 6;
    private static final Duration BASE_BACKOFF = Duration.ofSeconds(30);
    private static final Duration MAX_BACKOFF = Duration.ofHours(1);

    private WebhookRetryPolicy() {}

    /**
     * 2xx: zugestellt. 3xx (Weiterleitung, wird nicht gefolgt) und anderes 4xx außer 429: abgelehnt, kein Wiederholen.
     * 429, 5xx und Verbindungsfehler: wiederholen, bis {@link #MAX_ATTEMPTS} erreicht ist.
     */
    public static Decision decide(WebhookSender.Result result, int attempts) {
        Integer status = result.status();
        if (status != null && status >= 200 && status < 300) {
            return Decision.DELIVERED;
        }
        // Weiterleitungen sind nicht erlaubt (der Versand folgt ihnen nicht): dauerhafte Fehlkonfiguration.
        if (status != null && status >= 300 && status < 400) {
            return Decision.REJECTED;
        }
        if (status != null && status >= 400 && status < 500 && status != 429) {
            return Decision.REJECTED;
        }
        return attempts >= MAX_ATTEMPTS ? Decision.FAILED : Decision.RETRY;
    }

    /** Wartezeit vor dem nächsten Versuch: 30 s, 60 s, 120 s, … bis höchstens 1 h. */
    public static Duration backoff(int attempts) {
        long seconds = BASE_BACKOFF.getSeconds() << Math.min(Math.max(attempts - 1, 0), 10);
        return Duration.ofSeconds(Math.min(seconds, MAX_BACKOFF.getSeconds()));
    }
}
