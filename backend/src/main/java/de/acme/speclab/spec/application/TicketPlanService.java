package de.acme.speclab.spec.application;

import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.spec.domain.Requirement;
import de.acme.speclab.spec.domain.RequirementTicket;
import de.acme.speclab.spec.domain.Scenario;
import de.acme.speclab.spec.domain.SpecStatus;
import de.acme.speclab.spec.domain.SpecVersion;
import de.acme.speclab.spec.infrastructure.RequirementTicketRepository;
import de.acme.speclab.spec.infrastructure.SpecVersionRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.HexFormat;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Berechnet die Ticket-Vorschau einer freigegebenen Spec-Version. Schreibt nichts. */
@Service
@Transactional(readOnly = true)
public class TicketPlanService {
    private final SpecVersionRepository versions;
    private final RequirementTicketRepository mappings;

    public TicketPlanService(SpecVersionRepository versions, RequirementTicketRepository mappings) {
        this.versions = versions; this.mappings = mappings;
    }

    public TicketPlan preview(UUID vid) {
        SpecVersion v = versions.findById(vid).orElseThrow(() -> new NotFoundException("Diese Spec-Version gibt es nicht."));
        SpecVersion latest = versions.findTopByWorkItemIdOrderByVersionNoDesc(v.getWorkItemId()).orElseThrow();
        if (v.getStatus() != SpecStatus.APPROVED || !latest.getId().equals(vid)) {
            throw new DomainRuleViolation("Die Ticket-Vorschau gibt es nur für die aktuelle, freigegebene Version.");
        }
        Map<UUID, Requirement> byKey = new LinkedHashMap<>();
        v.getRequirements().forEach(r -> byKey.put(r.getRequirementKey(), r));
        for (Requirement r : byKey.values()) {
            for (UUID dep : dependencies(r)) {
                if (!byKey.containsKey(dep)) throw new DomainRuleViolation("Unbekannte Abhängigkeit bei „" + r.getTitle() + "“.");
            }
        }
        List<Requirement> ordered = topological(byKey);

        Map<UUID, RequirementTicket> existing = new HashMap<>();
        mappings.findByWorkItemId(v.getWorkItemId()).forEach(m -> existing.put(m.getRequirementKey(), m));
        List<PlanItem> items = new ArrayList<>();
        for (Requirement r : ordered) {
            List<String> scenarios = scenarioTitles(r);
            List<String> blockedBy = dependencies(r).stream().map(d -> byKey.get(d).getTitle()).toList();
            RequirementTicket m = existing.get(r.getRequirementKey());
            String hash = contentHash(r.getTitle(), r.getText(), scenarios, blockedBy);
            if (m == null || RequirementTicket.PENDING.equals(m.getState())) {
                items.add(new PlanItem(r.getRequirementKey().toString(), r.getTitle(), scenarios, blockedBy, TicketAction.CREATE, null));
            } else if (hash.equals(m.getContentHash()) && RequirementTicket.CREATED.equals(m.getState())) {
                items.add(new PlanItem(r.getRequirementKey().toString(), r.getTitle(), scenarios, blockedBy, TicketAction.UNCHANGED, m.getTicketKey()));
            } else {
                items.add(new PlanItem(r.getRequirementKey().toString(), r.getTitle(), scenarios, blockedBy, TicketAction.UPDATE, m.getTicketKey()));
            }
        }
        for (RequirementTicket m : existing.values()) {
            boolean removed = !byKey.containsKey(m.getRequirementKey());
            if (removed && RequirementTicket.CREATED.equals(m.getState())) {
                items.add(new PlanItem(m.getRequirementKey().toString(), m.getTitle(), List.of(), List.of(), TicketAction.CLOSE, m.getTicketKey()));
            }
        }
        return new TicketPlan(vid, items);
    }

    /**
     * Hash über Titel, Text, Szenario-Titel und „Blockiert durch“. Ändert sich einer davon, bekommt das Ticket ein Update.
     * Ohne Blocker bleibt der Hash wie zuvor, damit bestehende Zuordnungen nicht alle als UPDATE erscheinen.
     */
    public static String contentHash(String title, String text, List<String> scenarioTitles, List<String> blockedBy) {
        String raw = nz(title) + "\n" + nz(text) + "\n" + String.join("\n", scenarioTitles);
        if (!blockedBy.isEmpty()) raw += "\nblocked-by:" + String.join("\n", blockedBy);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    static List<UUID> dependencies(Requirement r) {
        return r.getDependsOn().stream().distinct().map(d -> {
            try {
                return UUID.fromString(d);
            } catch (IllegalArgumentException e) {
                throw new DomainRuleViolation("Unbekannte Abhängigkeit bei „" + r.getTitle() + "“.");
            }
        }).toList();
    }

    private static List<String> scenarioTitles(Requirement r) {
        return r.getScenarios().stream().map(Scenario::getTitle).toList();
    }

    /** Kahn: Blocker zuerst; bei gleichem Rang bleibt die Reihenfolge der Anforderungen erhalten. */
    private static List<Requirement> topological(Map<UUID, Requirement> byKey) {
        Map<UUID, Integer> waiting = new HashMap<>();
        Map<UUID, List<UUID>> dependents = new HashMap<>();
        for (Requirement r : byKey.values()) {
            List<UUID> deps = dependencies(r);
            waiting.put(r.getRequirementKey(), deps.size());
            for (UUID d : deps) dependents.computeIfAbsent(d, k -> new ArrayList<>()).add(r.getRequirementKey());
        }
        Deque<UUID> ready = new ArrayDeque<>();
        byKey.values().stream().filter(r -> waiting.get(r.getRequirementKey()) == 0)
                .forEach(r -> ready.add(r.getRequirementKey()));
        List<Requirement> ordered = new ArrayList<>();
        while (!ready.isEmpty()) {
            UUID key = ready.poll();
            ordered.add(byKey.get(key));
            for (UUID next : dependents.getOrDefault(key, List.of())) {
                if (waiting.merge(next, -1, Integer::sum) == 0) ready.add(next);
            }
        }
        if (ordered.size() != byKey.size()) {
            throw new DomainRuleViolation("Zirkuläre Abhängigkeit zwischen Anforderungen.");
        }
        return ordered;
    }

    private static String nz(String s) { return s == null ? "" : s; }
}
