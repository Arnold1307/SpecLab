package de.acme.speclab.spec.application;

import de.acme.speclab.ai.*;
import de.acme.speclab.integration.TicketDraft;
import de.acme.speclab.integration.TicketSystem;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.spec.domain.SpecStatus;
import de.acme.speclab.spec.infrastructure.SpecVersionRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class TicketBreakdownService {
    private final SpecService specs;
    private final SpecVersionRepository versions;
    private final LlmGateway llm;
    private final ModelChoices choices;
    private final JdbcClient db;
    private final TicketSystem tickets;

    public TicketBreakdownService(SpecService specs, SpecVersionRepository versions, LlmGateway llm,
                                  ModelChoices choices, JdbcClient db, TicketSystem tickets) {
        this.specs = specs; this.versions = versions; this.llm = llm; this.choices = choices;
        this.db = db; this.tickets = tickets;
    }

    public record TicketDraftView(String clientId, String title, String description, String type, String priority,
                                  List<String> requirementIds, List<String> scenarioIds, List<String> blockedBy) {}
    public record Preview(UUID previewId, UUID specVersionId, int versionNo, ModelRef modelRef,
                          List<TicketDraftView> tickets) {}
    public record TicketResult(String clientId, String key, String status, String error) {}
    public record Confirmation(UUID previewId, UUID specVersionId, String status, List<TicketResult> tickets) {}
    public record GeneratedTicket(String clientId, String title, String description, String type, String priority,
                                  List<String> requirementIds, List<String> scenarioIds, List<String> blockedBy) {}
    public record Generated(List<GeneratedTicket> tickets) {}
    private record Item(String clientId, String title, String description, String type, String priority,
                        String requirementIds, String scenarioIds, String blockedBy, String status, String ticketKey, String error) {}
    private record Link(String clientId, String blockedByClientId, String status) {}

    public Preview preview(UUID specId, String personaId, ModelRef requested) {
        var version = versions.findById(specId).orElseThrow(() -> new de.acme.speclab.shared.NotFoundException("Diese Spec-Version gibt es nicht."));
        if (version.getStatus() != SpecStatus.APPROVED && version.getStatus() != SpecStatus.ARCHIVED)
            throw new DomainRuleViolation("Ticketvorschau ist nur fuer freigegebene Spec-Versionen verfuegbar.");
        SpecView spec = specs.get(specId);
        ModelRef selected = requested == null ? choices.selected(personaId, LlmPurpose.TICKETS)
                : choices.choose(personaId, LlmPurpose.TICKETS, requested);
        String user = "Freigegebene Spec " + spec.workItemKey() + " v" + spec.versionNo() + "\n"
                + specs.renderedMarkdown(specId) + "\n\nrequirements=" + spec.requirements().stream()
                .map(r -> r.id() + ": " + r.title() + " | " + r.text() + " scenarios=" + r.scenarios().stream()
                        .map(s -> s.id() + ": " + s.title() + " [Given " + s.given() + "; When " + s.when() + "; Then " + s.then() + "]")
                        .collect(Collectors.joining("; "))).collect(Collectors.joining("\n"));
        Generated generated = llm.structured(new LlmRequest(LlmPurpose.TICKETS,
                "Zerlege ausschliesslich die freigegebene Spec in umsetzbare Jira-Tickets. Gib JSON {tickets:[{clientId,title,description,type,priority,requirementIds,scenarioIds,blockedBy}]}. "
                        + "Nutze clientIds T1, T2 usw. type muss Story, Task oder Bug sein; priority muss Highest, High, Medium, Low oder Lowest sein. "
                        + "Jedes Ticket muss mindestens eine bekannte requirementId und mindestens eine passende scenarioId referenzieren. "
                        + "blockedBy enthaelt nur clientIds anderer Tickets. Erzeuge keinen Code und erfinde keine Quellen.",
                user, version.getWorkItemId(), personaId, Duration.ofSeconds(60), Map.of("ticketKey", spec.workItemKey(), "specVersionId", specId.toString()), selected), Generated.class);
        List<TicketDraftView> validated = validate(generated, spec);
        UUID previewId = UUID.randomUUID();
        db.sql("INSERT INTO spec_ticket_breakdown_preview(preview_id,spec_version_id,requested_by,model_provider,model_name) VALUES (:id,:s,:p,:mp,:mn)")
                .param("id", previewId).param("s", specId).param("p", personaId).param("mp", selected.provider()).param("mn", selected.model()).update();
        for (var t : validated) {
            db.sql("INSERT INTO spec_ticket_breakdown_item(preview_id,client_id,title,description,issue_type,priority,requirement_ids,scenario_ids,blocked_by) VALUES (:p,:c,:t,:d,:ty,:pr,:r,:s,:b)")
                    .param("p", previewId).param("c", t.clientId()).param("t", t.title()).param("d", t.description())
                    .param("ty", t.type()).param("pr", t.priority()).param("r", String.join(",", t.requirementIds()))
                    .param("s", String.join(",", t.scenarioIds())).param("b", String.join(",", t.blockedBy())).update();
            for (String blocker : t.blockedBy()) db.sql("INSERT INTO spec_ticket_breakdown_link(preview_id,client_id,blocked_by_client_id) VALUES (:p,:c,:b)")
                    .param("p", previewId).param("c", t.clientId()).param("b", blocker).update();
        }
        return new Preview(previewId, specId, spec.versionNo(), selected, validated);
    }

    public Confirmation confirm(UUID specId, UUID previewId, String personaId) {
        UUID storedSpec = db.sql("SELECT spec_version_id FROM spec_ticket_breakdown_preview WHERE preview_id=:p AND requested_by=:u")
                .param("p", previewId).param("u", personaId).query(UUID.class).optional()
                .orElseThrow(() -> new de.acme.speclab.shared.NotFoundException("Ticketvorschau nicht gefunden."));
        if (!storedSpec.equals(specId)) throw new de.acme.speclab.shared.NotFoundException("Ticketvorschau nicht gefunden.");
        var version = versions.findById(specId).orElseThrow(() -> new de.acme.speclab.shared.NotFoundException("Diese Spec-Version gibt es nicht."));
        if (version.getStatus() != SpecStatus.APPROVED && version.getStatus() != SpecStatus.ARCHIVED)
            throw new DomainRuleViolation("Nur freigegebene Specs koennen Tickets erzeugen.");
        List<Item> items = items(previewId);
        Set<String> createdClientIds = items.stream().filter(i -> "CREATED".equals(i.status())).map(Item::clientId).collect(Collectors.toSet());
        Set<String> attempted = new HashSet<>();
        boolean progress;
        do {
            progress = false;
            for (Item item : items) {
                if ("CREATED".equals(item.status()) || "UNCERTAIN".equals(item.status())
                        || "CREATING".equals(item.status()) || !attempted.add(item.clientId())) continue;
                List<String> blockers = split(item.blockedBy());
                if (!createdClientIds.containsAll(blockers)) continue;
                int claimed = db.sql("UPDATE spec_ticket_breakdown_item SET status='CREATING',error=NULL WHERE preview_id=:p AND client_id=:c AND status IN ('PENDING','FAILED')")
                        .param("p", previewId).param("c", item.clientId()).update();
                if (claimed == 0) continue;
                try {
                    String trace = "\n\nSpec-Version: " + specId + "\nAnforderungen: " + item.requirementIds()
                            + "\nSzenarien: " + item.scenarioIds();
                    var created = tickets.create(new TicketDraft(item.title(), item.type(), item.priority(), item.description() + trace));
                    db.sql("UPDATE spec_ticket_breakdown_item SET status='CREATED',ticket_key=:k,error=NULL WHERE preview_id=:p AND client_id=:c")
                            .param("k", created.key()).param("p", previewId).param("c", item.clientId()).update();
                    createdClientIds.add(item.clientId()); progress = true;
                } catch (RuntimeException e) {
                    boolean uncertain = e instanceof de.acme.speclab.integration.JiraUnavailableException;
                    db.sql("UPDATE spec_ticket_breakdown_item SET status=:s,error=:e WHERE preview_id=:p AND client_id=:c")
                            .param("s", uncertain ? "UNCERTAIN" : "FAILED")
                            .param("e", (uncertain ? "UNKNOWN: " : "") + safeError(e)).param("p", previewId).param("c", item.clientId()).update();
                }
            }
        } while (progress);
        db.sql("UPDATE spec_ticket_breakdown_item SET status='FAILED',error='Ein vorausgesetztes Ticket wurde nicht erstellt.' WHERE preview_id=:p AND status='PENDING'")
                .param("p", previewId).update();
        List<Item> refreshed = items(previewId);
        for (Item item : refreshed) {
            if (!"CREATED".equals(item.status())) continue;
            for (String blockerId : split(item.blockedBy())) {
                Item blocker = refreshed.stream().filter(x -> x.clientId().equals(blockerId)).findFirst().orElseThrow();
                Link link = db.sql("SELECT status FROM spec_ticket_breakdown_link WHERE preview_id=:p AND client_id=:c AND blocked_by_client_id=:b")
                        .param("p", previewId).param("c", item.clientId()).param("b", blockerId)
                        .query((rs, n) -> new Link(item.clientId(), blockerId, rs.getString(1))).single();
                if ("LINKED".equals(link.status())) continue;
                int claimed = db.sql("UPDATE spec_ticket_breakdown_link SET status='LINKING' WHERE preview_id=:p AND client_id=:c AND blocked_by_client_id=:b AND status IN ('PENDING','FAILED')")
                        .param("p", previewId).param("c", item.clientId()).param("b", blockerId).update();
                if (claimed == 0) continue;
                try {
                    tickets.linkBlockedBy(item.ticketKey(), blocker.ticketKey());
                    db.sql("UPDATE spec_ticket_breakdown_link SET status='LINKED' WHERE preview_id=:p AND client_id=:c AND blocked_by_client_id=:b")
                            .param("p", previewId).param("c", item.clientId()).param("b", blockerId).update();
                } catch (RuntimeException e) {
                    db.sql("UPDATE spec_ticket_breakdown_link SET status='FAILED' WHERE preview_id=:p AND client_id=:c AND blocked_by_client_id=:b")
                            .param("p", previewId).param("c", item.clientId()).param("b", blockerId).update();
                }
            }
        }
        refreshed = items(previewId);
        List<TicketResult> result = refreshed.stream().map(i -> new TicketResult(i.clientId(), i.ticketKey(),
                "CREATED".equals(i.status()) ? "CREATED" : "FAILED", i.error())).toList();
        boolean allCreated = refreshed.stream().allMatch(i -> "CREATED".equals(i.status()));
        boolean anyCreated = refreshed.stream().anyMatch(i -> "CREATED".equals(i.status()));
        boolean linksDone = db.sql("SELECT count(*) FROM spec_ticket_breakdown_link WHERE preview_id=:p AND status<>'LINKED'")
                .param("p", previewId).query(Long.class).single() == 0;
        String status = allCreated && linksDone ? "COMPLETED" : anyCreated ? "PARTIAL" : "FAILED";
        return new Confirmation(previewId, specId, status, result);
    }

    private List<Item> items(UUID id) {
        return db.sql("SELECT client_id,title,description,issue_type,priority,requirement_ids,scenario_ids,blocked_by,status,ticket_key,error FROM spec_ticket_breakdown_item WHERE preview_id=:p ORDER BY client_id")
                .param("p", id).query((rs, n) -> new Item(rs.getString("client_id"), rs.getString("title"), rs.getString("description"),
                        rs.getString("issue_type"), rs.getString("priority"), rs.getString("requirement_ids"), rs.getString("scenario_ids"),
                        rs.getString("blocked_by"), rs.getString("status"), rs.getString("ticket_key"), rs.getString("error"))).list();
    }
    private static List<String> split(String ids) { return ids == null || ids.isBlank() ? List.of() : Arrays.asList(ids.split(",")); }
    private static String safeError(RuntimeException e) {
        String value = e.getMessage() == null ? "Ticket konnte nicht angelegt werden." : e.getMessage();
        return value.length() > 500 ? value.substring(0, 500) : value;
    }
    private static List<TicketDraftView> validate(Generated generated, SpecView spec) {
        if (generated == null || generated.tickets() == null || generated.tickets().isEmpty() || generated.tickets().size() > 30)
            throw new DomainRuleViolation("Die KI hat keine gueltige Ticketvorschau geliefert.");
        Set<String> requirementIds = spec.requirements().stream().map(r -> r.id().toString()).collect(Collectors.toSet());
        Set<String> scenarioIds = spec.requirements().stream().flatMap(r -> r.scenarios().stream()).map(s -> s.id().toString()).collect(Collectors.toSet());
        Set<String> clientIds = new HashSet<>();
        for (GeneratedTicket t : generated.tickets()) {
            if (t == null || t.clientId() == null || !t.clientId().matches("[A-Z0-9_-]{1,40}") || !clientIds.add(t.clientId())
                    || blank(t.title()) || t.title().length() > 255 || blank(t.description())
                    || blank(t.type()) || !Set.of("Story", "Task", "Bug").contains(t.type())
                    || blank(t.priority()) || !Set.of("Highest", "High", "Medium", "Low", "Lowest").contains(t.priority())
                    || t.requirementIds() == null || t.requirementIds().isEmpty() || !requirementIds.containsAll(t.requirementIds())
                    || t.scenarioIds() == null || t.scenarioIds().isEmpty() || !scenarioIds.containsAll(t.scenarioIds()))
                throw new DomainRuleViolation("Die KI hat ein Ticket ohne gueltige Quellen oder Ticketdaten geliefert.");
        }
        for (GeneratedTicket t : generated.tickets()) if (t.blockedBy() != null && t.blockedBy().stream().anyMatch(id -> id.equals(t.clientId()) || !generated.tickets().stream().anyMatch(x -> x.clientId().equals(id))))
            throw new DomainRuleViolation("Die KI hat eine ungueltige Ticketabhaengigkeit geliefert.");
        Map<String, GeneratedTicket> byId = generated.tickets().stream().collect(Collectors.toMap(GeneratedTicket::clientId, t -> t));
        Set<String> visiting = new HashSet<>(), visited = new HashSet<>();
        for (String id : byId.keySet()) if (hasCycle(id, byId, visiting, visited))
            throw new DomainRuleViolation("Die KI hat zyklische Ticketabhaengigkeiten geliefert.");
        return generated.tickets().stream().map(t -> new TicketDraftView(t.clientId(), t.title().trim(), t.description().trim(), t.type(), t.priority(),
                List.copyOf(t.requirementIds()), List.copyOf(t.scenarioIds()), t.blockedBy() == null ? List.of() : List.copyOf(t.blockedBy()))).toList();
    }
    private static boolean hasCycle(String id, Map<String, GeneratedTicket> byId, Set<String> visiting, Set<String> visited) {
        if (visited.contains(id)) return false;
        if (!visiting.add(id)) return true;
        List<String> blockers = byId.get(id).blockedBy() == null ? List.of() : byId.get(id).blockedBy();
        for (String blocker : blockers) if (hasCycle(blocker, byId, visiting, visited)) return true;
        visiting.remove(id); visited.add(id); return false;
    }
    private static boolean blank(String s) { return s == null || s.isBlank(); }
}
