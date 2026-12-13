package de.acme.speclab.spec.infrastructure;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.shared.events.SpecApproved;
import de.acme.speclab.spec.domain.SpecVersion;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * WS-06 / WS-25 A-1: Baut {@code spec.approved} ({@code sdlc-event/v1}) und reiht es in der Transaktion
 * der Freigabe in die {@link SpecEventOutbox} ein. Der Versand an {@code company-mcp} erfolgt danach
 * durch das Relay. Fehlt die freigebende Person, wird nichts eingereiht (AK-2).
 */
@Component
public class SpecApprovedEventPublisher {

    public static final String EVENT_TYPE = "spec.approved";
    public static final String SYSTEM = "speclab";
    private static final String EVENTS_PATH = "/api/v1/events";
    private static final Logger LOG = LoggerFactory.getLogger(SpecApprovedEventPublisher.class);

    private final SpecVersionRepository versions;
    private final WorkItems workItems;
    private final ObjectProvider<Tracer> tracerProvider;
    private final SpecEventOutbox outbox;
    private final Clock clock;
    private final String instance;

    @Autowired
    public SpecApprovedEventPublisher(
            SpecVersionRepository versions,
            WorkItems workItems,
            ObjectProvider<Tracer> tracerProvider,
            SpecEventOutbox outbox,
            @Value("${speclab.events.instance:speclab-1}") String instance) {
        this(versions, workItems, tracerProvider, outbox, Clock.systemUTC(), instance);
    }

    SpecApprovedEventPublisher(
            SpecVersionRepository versions,
            WorkItems workItems,
            ObjectProvider<Tracer> tracerProvider,
            SpecEventOutbox outbox,
            Clock clock,
            String instance) {
        this.versions = versions;
        this.workItems = workItems;
        this.tracerProvider = tracerProvider;
        this.outbox = outbox;
        this.clock = clock;
        this.instance = (instance == null || instance.isBlank()) ? "speclab-1" : instance.strip();
    }

    /**
     * Läuft synchron in der Transaktion, die {@link SpecApproved} veröffentlicht. Damit gilt: Die Freigabe
     * und das Einreihen werden gemeinsam committet oder verworfen.
     */
    @EventListener
    public void onSpecApproved(SpecApproved event) {
        if (event == null || event.specVersionId() == null) {
            return;
        }
        if (event.approvedBy() == null || event.approvedBy().isBlank()) {
            // AK-2: ohne freigebende Person wird kein Ereignis eingereiht, statt die Autorin einzutragen.
            LOG.warn("spec.approved not queued: approver unknown for spec version {}", event.specVersionId());
            return;
        }
        SpecVersion version = versions.findById(event.specVersionId()).orElse(null);
        if (version == null) {
            LOG.warn("spec.approved not queued: spec version {} not found", event.specVersionId());
            return;
        }
        WorkItemView item = workItems.getById(version.getWorkItemId());
        UUID eventId = UUID.randomUUID();
        Map<String, Object> envelope = buildEnvelope(item, version, event.approvedBy().strip(), resolveTraceId(), eventId);
        outbox.enqueue(eventId, version.getId(), EVENT_TYPE, envelope);
    }

    Map<String, Object> buildEnvelope(WorkItemView item, SpecVersion version, String approvedBy, String traceId, UUID eventId) {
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
        envelope.put("event_id", eventId.toString());
        envelope.put("event_type", EVENT_TYPE);
        envelope.put("occurred_at", clock.instant().toString());
        envelope.put("trace_id", traceId);
        envelope.put("source", Map.of("system", SYSTEM, "instance", instance));
        envelope.put("spec_ref", specRef);
        envelope.put("payload", payload);
        return envelope;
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
