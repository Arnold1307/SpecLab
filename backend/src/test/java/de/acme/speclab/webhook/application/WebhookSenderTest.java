package de.acme.speclab.webhook.application;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class WebhookSenderTest {

    private HttpServer server;
    private final AtomicReference<String> lastEvent = new AtomicReference<>();
    private final AtomicReference<String> lastSignature = new AtomicReference<>();
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private final WebhookSender sender = new WebhookSender(Duration.ofSeconds(3));

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ok", ex -> {
            lastEvent.set(ex.getRequestHeaders().getFirst("X-Speclab-Event"));
            lastSignature.set(ex.getRequestHeaders().getFirst("X-Speclab-Signature"));
            lastBody.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respond(ex, 200, "");
        });
        server.createContext("/redirect", ex -> {
            ex.getResponseHeaders().add("Location", "/ok");
            respond(ex, 302, "");
        });
        server.createContext("/fail", ex -> respond(ex, 500, ""));
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private static void respond(com.sun.net.httpserver.HttpExchange ex, int code, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(code, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            try (OutputStream out = ex.getResponseBody()) {
                out.write(bytes);
            }
        }
        ex.close();
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path);
    }

    @Test void deliversBodyAndHeaders() {
        WebhookSender.Result result = sender.send(uri("/ok"), UUID.randomUUID(), "spec.approved",
                "{\"x\":1}", "t=1,v1=abc");

        assertThat(result.status()).isEqualTo(200);
        assertThat(lastEvent.get()).isEqualTo("spec.approved");
        assertThat(lastSignature.get()).isEqualTo("t=1,v1=abc");
        assertThat(lastBody.get()).isEqualTo("{\"x\":1}");
    }

    @Test void doesNotFollowRedirects() {
        WebhookSender.Result result = sender.send(uri("/redirect"), UUID.randomUUID(), "x", "{}", "s");

        assertThat(result.status()).isEqualTo(302);
        assertThat(lastBody.get()).isNull();
    }

    @Test void reportsServerErrorStatus() {
        assertThat(sender.send(uri("/fail"), UUID.randomUUID(), "x", "{}", "s").status()).isEqualTo(500);
    }

    @Test void reportsConnectionErrorWithoutStatus() {
        URI closed = uri("/ok");
        server.stop(0);
        WebhookSender.Result result = sender.send(closed, UUID.randomUUID(), "x", "{}", "s");

        assertThat(result.status()).isNull();
        assertThat(result.error()).isNotBlank();
    }
}
