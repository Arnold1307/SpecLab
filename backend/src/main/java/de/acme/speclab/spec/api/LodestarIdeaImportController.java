package de.acme.speclab.spec.api;

import de.acme.speclab.persona.PersonaPrincipal;
import de.acme.speclab.shared.WorkItemAccess;
import de.acme.speclab.spec.application.LodestarIdeaEvent;
import de.acme.speclab.spec.application.LodestarIdeaImportService;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

@RestController
public class LodestarIdeaImportController {
    private final LodestarIdeaImportService imports;
    private final WorkItemAccess access;

    public LodestarIdeaImportController(LodestarIdeaImportService imports, WorkItemAccess access) {
        this.imports = imports;
        this.access = access;
    }

    @PostMapping("/api/integrations/lodestar/events")
    @PreAuthorize("hasAuthority('SCOPE_idea:import')")
    public ResponseEntity<Map<String, Object>> receive(
            @RequestBody JsonNode body,
            @AuthenticationPrincipal PersonaPrincipal principal) {
        if (principal == null || !principal.apiToken() || principal.tokenProjectId() == null) {
            throw new AccessDeniedException("An API token assigned to a project is required.");
        }
        access.requireTokenScope("idea:import");
        access.requireProject(principal.tokenProjectId(), "PO");

        UUID eventId = eventId(body);
        JsonNode source = body.get("source");
        LodestarIdeaEvent event = new LodestarIdeaEvent(
                eventId,
                text(body, "event_type"),
                text(body, "occurred_at"),
                text(body, "trace_id"),
                text(source, "system"),
                text(source, "instance"),
                body.get("payload"));
        LodestarIdeaImportService.Receipt result =
                imports.importAcceptedIdea(event, principal.personaId(), principal.tokenProjectId());

        Map<String, Object> receipt = new LinkedHashMap<>();
        receipt.put("event_id", eventId.toString());
        receipt.put("receiver", "speclab");
        receipt.put("status", result.status());
        if (result.reason() != null) receipt.put("reason", result.reason());
        receipt.put("received_at", Instant.now().toString());
        return ResponseEntity.ok(Map.of("receipt", receipt));
    }

    private static UUID eventId(JsonNode body) {
        String value = text(body, "event_id");
        if (value == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "event_id must be a UUID.");
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "event_id must be a UUID.", ex);
        }
    }

    private static String text(JsonNode node, String field) {
        if (node == null) return null;
        JsonNode value = node.get(field);
        return value != null && value.isString() ? value.asString() : null;
    }
}
