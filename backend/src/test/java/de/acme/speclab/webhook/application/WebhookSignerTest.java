package de.acme.speclab.webhook.application;

import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;

class WebhookSignerTest {

    @Test void headerMatchesWhatAReceiverRecomputes() throws Exception {
        String secret = "whsec_test";
        String body = "{\"type\":\"spec.approved\"}";
        long ts = 1_800_000_000L;

        String header = WebhookSigner.header(secret, ts, body);

        // Empfängerseite unabhängig nachgerechnet: HMAC-SHA256 über "<t>.<body>".
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String expected = HexFormat.of().formatHex(mac.doFinal((ts + "." + body).getBytes(StandardCharsets.UTF_8)));

        assertThat(header).isEqualTo("t=" + ts + ",v1=" + expected);
    }

    @Test void signatureChangesWithBodyTimestampAndSecret() {
        String base = WebhookSigner.header("s1", 100L, "a");
        assertThat(WebhookSigner.header("s1", 100L, "b")).isNotEqualTo(base);
        assertThat(WebhookSigner.header("s1", 101L, "a")).isNotEqualTo(base);
        assertThat(WebhookSigner.header("s2", 100L, "a")).isNotEqualTo(base);
    }
}
