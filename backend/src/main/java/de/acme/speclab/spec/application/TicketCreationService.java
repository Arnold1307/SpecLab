package de.acme.speclab.spec.application;

import de.acme.speclab.integration.LocalTickets;
import de.acme.speclab.integration.TicketDraft;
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
 * Legt die Tickets nach Bestätigung der Vorschau an, ausschließlich lokal. Anlage und Zuordnung je Anforderung
 * laufen in einer Transaktion unter Sperre; ein Wiederholungslauf findet vorhandene Tickets über den Marker.
 */
@Service
public class TicketCreationService {
    private static final int MAX_TITLE = 200;
    private static final String DONE = "Done";

    private final TicketPlanService plans;
    private final SpecVersionRepository versions;
    private final RequirementTicketRepository mappings;
    private final LocalTickets tickets;
    private final TransactionTemplate tx;

    public TicketCreationService(TicketPlanService plans, SpecVersionRepository versions, RequirementTicketRepository mappings,
                                 LocalTickets tickets, PlatformTransactionManager transactions) {
        this.plans = plans; this.versions = versions; this.mappings = mappings; this.tickets = tickets;
        this.tx = new TransactionTemplate(transactions);
    }

    /** Anforderungen einer Version als reine Werte, damit sie außerhalb der Lesetransaktion nutzbar sind. */
    private record Current(String title, String text, List<String> scenarios) {
        String hash(PlanItem item) { return TicketPlanService.contentHash(title, text, scenarios, item.blockedBy()); }
    }

    private record Snapshot(UUID workItemId, int versionNo, Map<UUID, Current> requirements) {}

    /**
     * Die ganze Bestätigung läuft in einer Transaktion unter Sperre der Version. Eine zweite gleichzeitige Bestätigung
     * wartet und sieht danach die Zuordnungen des ersten Laufs, statt sie doppelt anzulegen.
     */
    public List<PlanItem> confirm(UUID vid, boolean confirm) {
        if (!confirm) throw new DomainRuleViolation("Bitte die Ticket-Vorschau bestätigen.");
        return tx.execute(s -> {
            versions.findForUpdate(vid).orElseThrow();
            TicketPlan plan = plans.preview(vid);
            Snapshot snap = snapshot(vid);
            for (PlanItem item : plan.items()) {
                UUID key = UUID.fromString(item.requirementKey());
                switch (item.action()) {
                    case CREATE -> create(snap, vid, key, item);
                    case UPDATE -> update(snap, vid, key, item);
                    case CLOSE -> close(vid, key, item);
                    case UNCHANGED -> mappings.findById(key).orElseThrow().touch(vid);
                }
            }
            return plan.items();
        });
    }

    private Snapshot snapshot(UUID vid) {
        var v = versions.findById(vid).orElseThrow();
        Map<UUID, Current> reqs = new HashMap<>();
        for (Requirement r : v.getRequirements()) {
            List<String> scenarios = r.getScenarios().stream().map(Scenario::getTitle).toList();
            reqs.put(r.getRequirementKey(),
                    new Current(r.getTitle(), r.getText(), scenarios));
        }
        return new Snapshot(v.getWorkItemId(), v.getVersionNo(), reqs);
    }

    /**
     * Zuordnungszeile sperren (oder anlegen), Ticket über den Marker suchen oder anlegen, Zuordnung setzen.
     * Alles in einer Transaktion: ein Abbruch nimmt Zeile und Ticket gemeinsam zurück, ein zweiter Lauf legt nichts doppelt an.
     */
    private void create(Snapshot snap, UUID vid, UUID key, PlanItem item) {
        Current cur = snap.requirements().get(key);
        String marker = marker(key);
        String title = ticketTitle(cur.title());
        tx.executeWithoutResult(s -> {
            RequirementTicket row = mappings.findForUpdate(key).orElseGet(() ->
                    mappings.saveAndFlush(new RequirementTicket(key, snap.workItemId(), marker, cur.hash(item), title, vid)));
            TicketView ticket = tickets.findByMarker(marker).orElseGet(() -> tickets.create(draft(item, cur, null)));
            row.markCreated(ticket.key(), cur.hash(item), title, vid);
        });
    }

    private void update(Snapshot snap, UUID vid, UUID key, PlanItem item) {
        Current cur = snap.requirements().get(key);
        String title = ticketTitle(cur.title());
        boolean reopening = tx.execute(s -> RequirementTicket.CLOSED.equals(mappings.findById(key).orElseThrow().getState()));
        if (reopening) tickets.setStatus(item.ticketKey(), "To Do");
        tickets.update(item.ticketKey(), draft(item, cur, "Aktualisiert mit Spec v" + snap.versionNo()));
        tx.executeWithoutResult(s -> mappings.findById(key).orElseThrow().update(cur.hash(item), title, vid));
    }

    private void close(UUID vid, UUID key, PlanItem item) {
        tickets.setStatus(item.ticketKey(), DONE);
        tx.executeWithoutResult(s -> mappings.findById(key).orElseThrow().markClosed(vid));
    }

    private static TicketDraft draft(PlanItem item, Current cur, String note) {
        StringBuilder description = new StringBuilder(cur.text() == null ? "" : cur.text()).append("\n\n");
        if (!item.blockedBy().isEmpty()) {
            description.append("Blockiert durch: ").append(item.blockedBy().stream().map(b -> TitleText.oneLine(b, Integer.MAX_VALUE)).collect(java.util.stream.Collectors.joining(", "))).append("\n");
        }
        if (note != null) description.append(note).append("\n");
        description.append(marker(UUID.fromString(item.requirementKey())));
        return new TicketDraft(ticketTitle(cur.title()), "Story", "MEDIUM", description.toString());
    }

    private static String marker(UUID requirementKey) {
        return "speclab:" + requirementKey;
    }

    /** Ein Ticket-Titel bleibt einzeilig: Zeilenumbrüche werden zu Leerzeichen, die Länge ist begrenzt. */
    static String ticketTitle(String title) {
        return TitleText.oneLine(title, MAX_TITLE);
    }
}
