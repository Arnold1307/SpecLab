package de.acme.speclab.spec.application;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

@Service
public class LodestarIdeaImportService {
    public record Receipt(String status, String reason) {}

    private record InboxEntry(UUID eventId, String eventType, String ideaRef, String status) {}

    private final JdbcClient jdbc;
    private final WorkItems workItems;
    private final SpecService specs;

    public LodestarIdeaImportService(JdbcClient jdbc, WorkItems workItems, SpecService specs) {
        this.jdbc = jdbc;
        this.workItems = workItems;
        this.specs = specs;
    }

    @Transactional
    public Receipt importAcceptedIdea(LodestarIdeaEvent event, String creatorPersonaId, UUID projectId) {
        String invalidReason = validate(event);
        if (invalidReason != null) {
            return new Receipt("rejected", invalidReason);
        }

        String ideaRef = text(event.payload(), "idea_ref");
        jdbc.sql("""
                INSERT INTO lodestar_idea_inbox (event_id, event_type, idea_ref, status)
                VALUES (:eventId, :eventType, :ideaRef, 'PROCESSING')
                ON CONFLICT DO NOTHING
                """)
                .param("eventId", event.eventId())
                .param("eventType", event.eventType())
                .param("ideaRef", ideaRef)
                .update();

        List<InboxEntry> entries = jdbc.sql("""
                SELECT event_id, event_type, idea_ref, status
                FROM lodestar_idea_inbox
                WHERE event_id = :eventId OR idea_ref = :ideaRef
                FOR UPDATE
                """)
                .param("eventId", event.eventId())
                .param("ideaRef", ideaRef)
                .query((rs, row) -> inboxEntry(rs))
                .list();

        if (entries.size() != 1) {
            return new Receipt("rejected", "The event or idea reference is already linked to another import.");
        }
        InboxEntry existing = entries.getFirst();
        if (!existing.eventId().equals(event.eventId()) || !existing.eventType().equals(event.eventType())
                || !existing.ideaRef().equals(ideaRef)) {
            return new Receipt("rejected", "The event or idea reference is already linked to another import.");
        }
        if ("ACCEPTED".equals(existing.status()) || "IGNORED".equals(existing.status())) {
            return new Receipt("duplicate", null);
        }
        if (!"PROCESSING".equals(existing.status())) {
            throw new IllegalStateException("Unexpected Lodestar inbox status");
        }
        if ("idea.rejected".equals(event.eventType())) {
            jdbc.sql("""
                    UPDATE lodestar_idea_inbox SET status = 'IGNORED'
                    WHERE event_id = :eventId AND status = 'PROCESSING'
                    """)
                    .param("eventId", event.eventId())
                    .update();
            return new Receipt("accepted", null);
        }

        JsonNode payload = event.payload();
        String title = text(payload, "title");
        String problem = text(payload, "problem");
        String targetGroup = text(payload, "target_group");
        JsonNode outcome = payload.get("expected_outcome");
        String metric = text(outcome, "metric");
        String baseline = text(outcome, "baseline");
        String target = text(outcome, "target");
        String decisionReason = text(payload, "decision_reason");
        String description = targetGroup.isBlank() ? problem : problem + "\n\nZielgruppe: " + targetGroup;

        WorkItemView item = workItems.createFromIdea(
                ideaRef, title, description, creatorPersonaId, projectId);
        SpecView spec = specs.createFromAcceptedIdea(item.id(), ideaRef, title, problem, targetGroup,
                metric, baseline, target, decisionReason, creatorPersonaId);

        int updated = jdbc.sql("""
                UPDATE lodestar_idea_inbox
                SET status = 'ACCEPTED', work_item_id = :workItemId, spec_version_id = :specVersionId
                WHERE event_id = :eventId AND status = 'PROCESSING'
                """)
                .param("workItemId", item.id())
                .param("specVersionId", spec.id())
                .param("eventId", event.eventId())
                .update();
        if (updated != 1) {
            throw new IllegalStateException("Lodestar inbox entry could not be completed");
        }
        return new Receipt("accepted", null);
    }

    private static String validate(LodestarIdeaEvent event) {
        if (event == null || event.eventId() == null) return "event_id is required.";
        if (!"idea.accepted".equals(event.eventType()) && !"idea.rejected".equals(event.eventType())) {
            return "Only idea.accepted and idea.rejected events are supported.";
        }
        if (event.occurredAt() == null) return "occurred_at is required.";
        try {
            Instant.parse(event.occurredAt());
        } catch (DateTimeParseException ex) {
            return "occurred_at must be a valid ISO-8601 timestamp.";
        }
        if (event.traceId() == null || !event.traceId().matches("[a-fA-F0-9]{32}")) {
            return "trace_id must contain 32 hexadecimal characters.";
        }
        if (!"lodestar".equals(event.sourceSystem()) || blankOrTooLong(event.sourceInstance(), 100)) {
            return "source must identify a Lodestar instance.";
        }
        JsonNode payload = event.payload();
        if (payload == null || !payload.isObject()) return "payload must be an object.";
        String ideaRef = text(payload, "idea_ref");
        if (ideaRef == null || !ideaRef.matches("(?i)^IDEA-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")) {
            return "payload.idea_ref is invalid.";
        }
        String reason = text(payload, "decision_reason");
        if (reason == null || reason.trim().length() < 20 || reason.length() > 5_000) {
            return "payload.decision_reason is invalid.";
        }
        if ("idea.rejected".equals(event.eventType())) return null;
        if (blankOrTooLong(text(payload, "title"), 200)) return "payload.title is required and must be at most 200 characters.";
        if (blankOrTooLong(text(payload, "problem"), 10_000)) return "payload.problem is required and must be at most 10000 characters.";
        String targetGroup = text(payload, "target_group");
        if (targetGroup == null || targetGroup.length() > 250) return "payload.target_group is invalid.";
        JsonNode outcome = payload.get("expected_outcome");
        if (!validText(outcome, "metric", 200) || !validText(outcome, "baseline", 200)
                || !validText(outcome, "target", 200)) {
            return "payload.expected_outcome must include metric, baseline, and target.";
        }
        return null;
    }

    private static boolean validText(JsonNode node, String field, int maxLength) {
        String value = text(node, field);
        return value != null && !value.isBlank() && value.length() <= maxLength;
    }

    private static String text(JsonNode node, String field) {
        if (node == null) return null;
        JsonNode value = node.get(field);
        return value != null && value.isString() ? value.asString() : null;
    }

    private static boolean blankOrTooLong(String value, int maxLength) {
        return value == null || value.isBlank() || value.length() > maxLength;
    }

    private static InboxEntry inboxEntry(ResultSet rs) throws SQLException {
        return new InboxEntry(rs.getObject("event_id", UUID.class), rs.getString("event_type"),
                rs.getString("idea_ref"), rs.getString("status"));
    }
}
