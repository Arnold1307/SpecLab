package de.acme.speclab.spec.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.shared.events.SpecApproved;
import de.acme.speclab.spec.domain.SpecVersion;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * WS-06: Emits {@code spec.approved} ({@code sdlc-event/v1}) to {@code company-mcp}
 * ({@code POST /api/v1/events}) after a spec approval commits.
 * Skips cleanly when {@code COMPANY_MCP_EVENTS_URL}, {@code COMPANY_MCP_SERVICE_TOKEN}
 * or {@code COMPANY_MCP_TENANT_ID} is unset, and never logs secret values.
 */
@Component
public class SpecApprovedEventPublisher {

    public static final String EVENT_TYPE = "spec.approved";
    public static final String SYSTEM = "speclab";
    private static final String EVENTS_PATH = "/api/v1/events";
    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final Logger LOG = LoggerFactory.getLogger(SpecApprovedEventPublisher.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final SpecVersionRepository versions;
    private final WorkItems workItems;
    private final ObjectProvider<Tracer> tracerProvider;
    private final HttpClient http;
    private final Clock clock;
    private final String eventsUrl;
    private final String serviceToken;
    private final String tenantId;
    private final String instance;

    @Autowired
    public SpecApprovedEventPublisher(
            SpecVersionRepository versions,
            WorkItems workItems,
            ObjectProvider<Tracer> tracerProvider,
            @Value("${speclab.events.url:}") String eventsUrl,
            @Value("${speclab.events.token:}") String serviceToken,
            @Value("${speclab.events.tenant-id:}") String tenantId,
            @Value("${speclab.events.instance:speclab-1}") String instance) {
        this(
                versions,
                workItems,
                tracerProvider,
                HttpClient.newBuilder().connectTimeout(TIMEOUT).build(),
                Clock.systemUTC(),
                eventsUrl,
                serviceToken,
                tenantId,
                instance);
    }

    SpecApprovedEventPublisher(
            SpecVersionRepository versions,
            WorkItems workItems,
            ObjectProvider<Tracer> tracerProvider,
            HttpClient http,
            Clock clock,
            String eventsUrl,
            String serviceToken,
            String tenantId,
            String instance) {
        this.versions = versions;
        this.workItems = workItems;
        this.tracerProvider = tracerProvider;
        this.http = http;
        this.clock = clock;
        this.eventsUrl = eventsUrl == null ? "" : eventsUrl.strip();
        this.serviceToken = serviceToken == null ? "" : serviceToken.strip();
        this.tenantId = tenantId == null ? "" : tenantId.strip();
        this.instance = (instance == null || instance.isBlank()) ? "speclab-1" : instance.strip();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public String onSpecApproved(SpecApproved event) {
        if (event == null || event.specVersionId() == null) {
            return "skipped";
        }
        if (eventsUrl.isEmpty() || serviceToken.isEmpty() || tenantId.isEmpty()) {
            LOG.warn("spec.approved not delivered: missing {}", missingSettings());
            return "skipped";
        }
        SpecVersion version = versions.findById(event.specVersionId()).orElse(null);
        if (version == null) {
            LOG.warn("spec.approved not delivered: spec version {} not found", event.specVersionId());
            return "skipped";
        }
        if (event.approvedBy() == null || event.approvedBy().isBlank()) {
            // AK-2: ohne freigebende Person wird kein Ereignis gesendet, statt die Autorin einzutragen.
            LOG.warn("spec.approved not delivered: approver unknown for spec version {}", event.specVersionId());
            return "skipped";
        }
        WorkItemView item = workItems.getById(version.getWorkItemId());
        Map<String, Object> envelope = buildEnvelope(item, version, event.approvedBy().strip(), resolveTraceId());
        return send(envelope);
    }

    Map<String, Object> buildEnvelope(WorkItemView item, SpecVersion version, String approvedBy, String traceId) {
        String specRefKey = item != null && item.key() != null && !item.key().isBlank()
                ? item.key()
                : version.getWorkItemId().toString();
        String checksum = "sha256:" + sha256Hex(specRefKey + "\n" + version.getVersionNo() + "\n"
                + nz(version.getWhy()) + "\n" + nz(version.getWhat()) + "\n" + nz(version.getDesignMd()));

        Map<String, Object> specRef = new LinkedHashMap<>();
        specRef.put("ref", specRefKey);
        specRef.put("version", Math.max(1, version.getVersionNo()));
        specRef.put("checksum", checksum);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("work_item_id", version.getWorkItemId().toString());
        payload.put("spec_version_id", version.getId().toString());
        payload.put("approved_by", approvedBy);
        // AK-2: Selbstfreigabe (Autorin = Freigebende) wird markiert; company-mcp kann daraus eine Lücke bilden.
        if (approvedBy.equals(version.getCreatedBy())) {
            payload.put("self_approved", true);
        }

        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("event_id", UUID.randomUUID().toString());
        envelope.put("event_type", EVENT_TYPE);
        envelope.put("occurred_at", clock.instant().toString());
        envelope.put("trace_id", traceId);
        envelope.put("source", Map.of("system", SYSTEM, "instance", instance));
        envelope.put("spec_ref", specRef);
        envelope.put("payload", payload);
        return envelope;
    }

    String send(Map<String, Object> envelope) {
        String endpoint = normalizeEndpoint(eventsUrl);
        try {
            byte[] body = JSON.writeValueAsBytes(envelope);
            HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(endpoint))
                    .timeout(TIMEOUT)
                    .header("Content-Type", "application/json")
                    .header("X-Company-Mcp-Token", serviceToken)
                    .header("X-SDLC-Tenant-Id", tenantId);
            String traceparent = currentTraceparent();
            if (traceparent != null) {
                req.header("traceparent", traceparent);
            }
            HttpResponse<Void> response = http.send(
                    req.POST(HttpRequest.BodyPublishers.ofByteArray(body)).build(),
                    HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() == 200 || response.statusCode() == 201) {
                return "sent";
            }
            LOG.warn("spec.approved delivery to {} answered HTTP {}", endpoint, response.statusCode());
            return "failed";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LOG.warn("spec.approved delivery interrupted");
            return "failed";
        } catch (Exception e) {
            LOG.warn("spec.approved delivery failed ({})", e.getClass().getSimpleName());
            return "failed";
        }
    }

    private String resolveTraceId() {
        Tracer tracer = tracerProvider != null ? tracerProvider.getIfAvailable() : null;
        Span span = tracer != null ? tracer.currentSpan() : null;
        if (span != null && span.context() != null) {
            String tid = span.context().traceId();
            if (tid != null && tid.matches("^[0-9a-f]{32}$")) {
                return tid;
            }
        }
        return UUID.randomUUID().toString().replace("-", "");
    }

    private String currentTraceparent() {
        Tracer tracer = tracerProvider != null ? tracerProvider.getIfAvailable() : null;
        Span span = tracer != null ? tracer.currentSpan() : null;
        if (span == null || span.context() == null) {
            return null;
        }
        String tid = span.context().traceId();
        String sid = span.context().spanId();
        if (tid != null && tid.matches("^[0-9a-f]{32}$") && sid != null && sid.matches("^[0-9a-f]{16}$")) {
            return "00-" + tid + "-" + sid + "-01";
        }
        return null;
    }

    private String missingSettings() {
        StringBuilder missing = new StringBuilder();
        if (eventsUrl.isEmpty()) missing.append("COMPANY_MCP_EVENTS_URL ");
        if (serviceToken.isEmpty()) missing.append("COMPANY_MCP_SERVICE_TOKEN ");
        if (tenantId.isEmpty()) missing.append("COMPANY_MCP_TENANT_ID ");
        return missing.toString().strip();
    }

    static String normalizeEndpoint(String rawUrl) {
        String trimmed = rawUrl.strip().replaceAll("/+$", "");
        return trimmed.endsWith(EVENTS_PATH) ? trimmed : trimmed + EVENTS_PATH;
    }

    private static String sha256Hex(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
