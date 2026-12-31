package de.acme.speclab.actuator;

import com.sun.net.httpserver.HttpServer;
import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.shared.TracingConfig;
import io.micrometer.tracing.BaggageInScope;
import io.micrometer.tracing.Tracer;
import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestClient;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "management.opentelemetry.tracing.export.enabled=false",
        "management.tracing.sampling.probability=1.0",
        // WS-25 T8: sdlcEvents ist ohne company-mcp-Konfiguration DOWN und ließe /actuator/health 503 liefern.
        "speclab.events.url=http://127.0.0.1:9/api/v1/events",
        "speclab.events.token=test-token-not-real",
        "speclab.events.tenant-id=00000000-0000-4000-8000-000000000001"
})
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, TracingIntegrationTest.TraceProbeConfig.class})
class TracingIntegrationTest {

    private static final String TRACE_ID = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    private static final String SPAN_ID = "bbbbbbbbbbbbbbbb";

    @Autowired MockMvc mvc;
    @Autowired Tracer tracer;
    @Autowired RestClient.Builder restClientBuilder;
    @Autowired AtomicReference<String> capturedTraceId;
    @Autowired AtomicReference<String> capturedSpecRef;

    @Test
    void continuesIncomingTraceparent() throws Exception {
        capturedTraceId.set(null);
        mvc.perform(get("/actuator/health")
                        .header("traceparent", "00-" + TRACE_ID + "-" + SPAN_ID + "-01"))
                .andExpect(status().isOk());
        assertThat(capturedTraceId.get()).isEqualTo(TRACE_ID);
    }

    @Test
    void mapsBaggageSpecRefToRequestAttribute() throws Exception {
        capturedSpecRef.set(null);
        mvc.perform(get("/actuator/health")
                        .header("traceparent", "00-" + TRACE_ID + "-" + SPAN_ID + "-01")
                        .header("baggage", TracingConfig.BAGGAGE_SPEC_REF + "=demo-spec@1.0.0"))
                .andExpect(status().isOk());
        assertThat(capturedSpecRef.get()).isEqualTo("demo-spec@1.0.0");
    }

    @Test
    void outboundRestClientSendsTraceparent() throws Exception {
        AtomicReference<String> outboundTraceparent = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ping", exchange -> {
            outboundTraceparent.set(exchange.getRequestHeaders().getFirst("traceparent"));
            byte[] body = "ok".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            try (BaggageInScope ignored = tracer.createBaggageInScope(
                    TracingConfig.BAGGAGE_SPEC_REF, "demo-spec@1.0.0")) {
                // Parent-Kontext setzen, damit der Client dieselbe Trace-ID sendet
                var span = tracer.nextSpan().name("outbound-test").start();
                try (Tracer.SpanInScope scope = tracer.withSpan(span)) {
                    // Trace-ID aus dem neu erzeugten Span übernehmen und vergleichen
                    String expectedTraceId = span.context().traceId();
                    restClientBuilder.build().get()
                            .uri(base + "/ping")
                            .retrieve()
                            .toBodilessEntity();
                    assertThat(outboundTraceparent.get())
                            .isNotBlank()
                            .startsWith("00-" + expectedTraceId + "-");
                } finally {
                    span.end();
                }
            }
        } finally {
            server.stop(0);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TraceProbeConfig {
        @Bean
        AtomicReference<String> capturedTraceId() {
            return new AtomicReference<>();
        }

        @Bean
        AtomicReference<String> capturedSpecRef() {
            return new AtomicReference<>();
        }

        @Bean
        @Order(Ordered.LOWEST_PRECEDENCE)
        Filter traceProbeFilter(Tracer tracer,
                                AtomicReference<String> capturedTraceId,
                                AtomicReference<String> capturedSpecRef) {
            return (request, response, chain) -> {
                chain.doFilter(request, response);
                var span = tracer.currentSpan();
                if (span != null) {
                    capturedTraceId.set(span.context().traceId());
                }
                if (request instanceof HttpServletRequest http) {
                    Object attr = http.getAttribute(TracingConfig.REQUEST_ATTR_SPEC_REF);
                    if (attr instanceof String s) {
                        capturedSpecRef.set(s);
                    }
                }
            };
        }
    }
}
