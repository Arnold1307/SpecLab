package de.acme.speclab.spec.application;

import de.acme.speclab.integration.TicketDraft;
import de.acme.speclab.integration.TicketSystem;
import de.acme.speclab.integration.TicketView;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.spec.domain.Requirement;
import de.acme.speclab.spec.domain.RequirementTicket;
import de.acme.speclab.spec.domain.Scenario;
import de.acme.speclab.spec.infrastructure.RequirementTicketRepository;
import de.acme.speclab.spec.infrastructure.SpecVersionRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Legt die Tickets nach Bestätigung der Vorschau an. Jeder Schritt hat eine eigene Transaktion, damit ein Abbruch
 * zwischen Anlage und Statusspeicherung möglich ist. Ein Wiederholungslauf findet solche Tickets über den Marker wieder.
 */
@Service
public class TicketCreationService {
    private static final int MAX_TITLE = 200;
    private static final String DONE = "Done";

    private final TicketPlanService plans;
    private final SpecVersionRepository versions;
    private final RequirementTicketRepository mappings;
    private final TicketSystem tickets;
    private final TransactionTemplate tx;

    public TicketCreationService(TicketPlanService plans, SpecVersionRepository versions, RequirementTicketRepository mappings,
                                 TicketSystem tickets, PlatformTransactionManager transactions) {
        this.plans = plans; this.versions = versions; this.mappings = mappings; this.tickets = tickets;
        this.tx = new TransactionTemplate(transactions);
    }

    /** Anforderungen einer Version als reine Werte, damit sie außerhalb der Lesetransaktion nutzbar sind. */
    private record Current(String title, String text, List<String> scenarios, String hash) {}

    private record Snapshot(UUID workItemId, Map<UUID, Current> requirements) {}

    public List<PlanItem> confirm(UUID vid, boolean confirm) {
        if (!confirm) throw new DomainRuleViolation("Bitte die Ticket-Vorschau bestätigen.");
        TicketPlan plan = plans.preview(vid);
        Snapshot snap = tx.execute(s -> snapshot(vid));
        for (PlanItem item : plan.items()) {
            UUID key = UUID.fromString(item.requirementKey());
            switch (item.action()) {
                case CREATE -> create(snap, vid, key, item);
                case UPDATE -> update(snap, vid, key, item);
                case CLOSE -> close(vid, key, item);
                case UNCHANGED -> tx.executeWithoutResult(s -> mappings.findById(key).orElseThrow().touch(vid));
            }
        }
        return plan.items();
    }

    private Snapshot snapshot(UUID vid) {
        var v = versions.findById(vid).orElseThrow();
        Map<UUID, Current> reqs = new HashMap<>();
        for (Requirement r : v.getRequirements()) {
            List<String> scenarios = r.getScenarios().stream().map(Scenario::getTitle).toList();
            reqs.put(r.getRequirementKey(),
                    new Current(r.getTitle(), r.getText(), scenarios, TicketPlanService.contentHash(r.getTitle(), r.getText(), scenarios)));
        }
        return new Snapshot(v.getWorkItemId(), reqs);
    }

    private void create(Snapshot snap, UUID vid, UUID key, PlanItem item) {
        Current cur = snap.requirements().get(key);
        String marker = marker(key);
        String title = ticketTitle(cur.title());
        tx.executeWithoutResult(s -> {
            if (mappings.findById(key).isEmpty()) {
                mappings.save(new RequirementTicket(key, snap.workItemId(), marker, cur.hash(), title, vid));
            }
        });
        TicketView ticket = tickets.findByMarker(marker).orElseGet(() -> tickets.create(draft(item, cur)));
        tx.executeWithoutResult(s -> mappings.findById(key).orElseThrow().markCreated(ticket.key(), cur.hash(), title, vid));
    }

    private void update(Snapshot snap, UUID vid, UUID key, PlanItem item) {
        Current cur = snap.requirements().get(key);
        String title = ticketTitle(cur.title());
        tickets.update(item.ticketKey(), draft(item, cur));
        tx.executeWithoutResult(s -> mappings.findById(key).orElseThrow().update(cur.hash(), title, vid));
    }

    private void close(UUID vid, UUID key, PlanItem item) {
        tickets.updateStatus(item.ticketKey(), DONE);
        tx.executeWithoutResult(s -> mappings.findById(key).orElseThrow().markClosed(vid));
    }

    private static TicketDraft draft(PlanItem item, Current cur) {
        StringBuilder description = new StringBuilder(cur.text() == null ? "" : cur.text()).append("\n\n");
        if (!item.blockedBy().isEmpty()) {
            description.append("Blockiert durch: ").append(String.join(", ", item.blockedBy())).append("\n");
        }
        description.append(marker(UUID.fromString(item.requirementKey())));
        return new TicketDraft(ticketTitle(cur.title()), "Story", "MEDIUM", description.toString());
    }

    private static String marker(UUID requirementKey) {
        return "speclab:" + requirementKey;
    }

    /** Ein Ticket-Titel bleibt einzeilig: Zeilenumbrüche werden zu Leerzeichen, die Länge ist begrenzt. */
    static String ticketTitle(String title) {
        String oneLine = title.replaceAll("\\s*[\\r\\n]+\\s*", " ").trim();
        return oneLine.length() > MAX_TITLE ? oneLine.substring(0, MAX_TITLE) : oneLine;
    }
}
