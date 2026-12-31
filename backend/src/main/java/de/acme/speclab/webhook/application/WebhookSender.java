package de.acme.speclab.webhook.application;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

/** HTTP-Versand eines Webhooks. Folgt keinen Weiterleitungen (sonst Umgehung der URL-Prüfung). */
public final class WebhookSender {

    /** Ergebnis eines Versuchs: HTTP-Status, oder {@code error} wenn keine Antwort kam. */
    public record Result(Integer status, String error) {}

    private final HttpClient client;
    private final Duration timeout;

    public WebhookSender(Duration timeout) {
        this.timeout = timeout;
        this.client = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public Result send(URI uri, UUID deliveryId, String eventType, String body, String signature) {
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(timeout)
                .header("Content-Type", "application/json")
                .header("X-Speclab-Event", eventType)
                .header("X-Speclab-Delivery", deliveryId.toString())
                .header("X-Speclab-Signature", signature)
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        try {
            HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
            return new Result(response.statusCode(), null);
        } catch (IOException e) {
            return new Result(null, e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Result(null, "InterruptedException");
        }
    }
}
