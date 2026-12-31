package de.acme.speclab.webhook.application;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class WebhookRetryPolicyTest {

    private static WebhookSender.Result status(int code) {
        return new WebhookSender.Result(code, null);
    }

    private static WebhookSender.Result connectionError() {
        return new WebhookSender.Result(null, "ConnectException");
    }

    @Test void twoHundredsAreDelivered() {
        assertThat(WebhookRetryPolicy.decide(status(200), 1)).isEqualTo(WebhookRetryPolicy.Decision.DELIVERED);
        assertThat(WebhookRetryPolicy.decide(status(204), 1)).isEqualTo(WebhookRetryPolicy.Decision.DELIVERED);
    }

    @Test void clientErrorsAreRejectedExceptTooManyRequests() {
        assertThat(WebhookRetryPolicy.decide(status(400), 1)).isEqualTo(WebhookRetryPolicy.Decision.REJECTED);
        assertThat(WebhookRetryPolicy.decide(status(410), 1)).isEqualTo(WebhookRetryPolicy.Decision.REJECTED);
        assertThat(WebhookRetryPolicy.decide(status(429), 1)).isEqualTo(WebhookRetryPolicy.Decision.RETRY);
    }

    @Test void redirectsAreRejectedBecauseTheyAreNotFollowed() {
        assertThat(WebhookRetryPolicy.decide(status(301), 1)).isEqualTo(WebhookRetryPolicy.Decision.REJECTED);
        assertThat(WebhookRetryPolicy.decide(status(302), 1)).isEqualTo(WebhookRetryPolicy.Decision.REJECTED);
    }

    @Test void serverErrorsAndConnectionErrorsRetryUntilLimit() {
        assertThat(WebhookRetryPolicy.decide(status(503), 1)).isEqualTo(WebhookRetryPolicy.Decision.RETRY);
        assertThat(WebhookRetryPolicy.decide(connectionError(), 2)).isEqualTo(WebhookRetryPolicy.Decision.RETRY);
        assertThat(WebhookRetryPolicy.decide(status(500), WebhookRetryPolicy.MAX_ATTEMPTS))
                .isEqualTo(WebhookRetryPolicy.Decision.FAILED);
    }

    @Test void backoffDoublesAndIsCapped() {
        assertThat(WebhookRetryPolicy.backoff(1)).isEqualTo(Duration.ofSeconds(30));
        assertThat(WebhookRetryPolicy.backoff(2)).isEqualTo(Duration.ofSeconds(60));
        assertThat(WebhookRetryPolicy.backoff(3)).isEqualTo(Duration.ofSeconds(120));
        assertThat(WebhookRetryPolicy.backoff(50)).isEqualTo(Duration.ofHours(1));
    }
}
