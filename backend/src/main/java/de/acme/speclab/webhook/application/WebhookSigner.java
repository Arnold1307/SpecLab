package de.acme.speclab.webhook.application;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Signatur im Header {@code X-Speclab-Signature}: {@code t=<unix>,v1=<hex>}, wobei hex der
 * HMAC-SHA256 über {@code <t>.<body>} mit dem Geheimnis des Abos ist. Der Zeitstempel verhindert,
 * dass ein mitgeschnittener Aufruf später erneut eingespielt wird.
 */
public final class WebhookSigner {

    private WebhookSigner() {}

    public static String header(String secret, long timestampSeconds, String body) {
        return "t=" + timestampSeconds + ",v1=" + hmac(secret, timestampSeconds + "." + body);
    }

    static String hmac(String secret, String message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(message.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 nicht verfügbar", e);
        }
    }
}
