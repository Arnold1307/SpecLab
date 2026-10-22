package de.acme.speclab.retro.application;

import de.acme.speclab.approval.Gate1Approvals;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.review.Reviews;
import de.acme.speclab.spec.SpecSummary;
import de.acme.speclab.spec.Specs;
import de.acme.speclab.workshop.WorkshopDecisions;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Stellt die Spur eines Arbeitspunkts (Werkstatt bis Freigabe) als referenzierbare Ereignisse zusammen. */
@Service
public class RetroTrailBuilder {

    /** Reihenfolge bei gleichem Zeitpunkt. */
    static final List<String> KIND_ORDER =
            List.of("workshop", "decision", "spec", "review", "gate1", "question", "stage", "external");
    /** Kürzungsreihenfolge: diese Arten fallen zuerst weg (älteste zuerst). */
    private static final List<String> DROPPABLE = List.of("stage", "workshop", "decision", "spec", "gate1");

    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(ZoneId.of("Europe/Berlin"));

    private final WorkItems workItems;
    private final WorkshopDecisions workshop;
    private final Specs specs;
    private final Reviews reviews;
    private final Gate1Approvals gate1;
    private final Personas personas;

    public RetroTrailBuilder(WorkItems workItems, WorkshopDecisions workshop, Specs specs, Reviews reviews,
                             Gate1Approvals gate1, Personas personas) {
        this.workItems = workItems;
        this.workshop = workshop;
        this.specs = specs;
        this.reviews = reviews;
        this.gate1 = gate1;
        this.personas = personas;
    }

    public List<TrailEvent> build(UUID workItemId, List<NoteInput> notes, int budgetChars) {
        Map<String, String> names = new HashMap<>();
        List<TrailEvent> events = new ArrayList<>();

        var transcript = workshop.transcript(workItemId);
        Instant firstWorkshop = transcript.stream().map(x -> x.createdAt()).filter(java.util.Objects::nonNull)
                .min(Comparator.naturalOrder()).orElse(Instant.EPOCH);
        for (var x : transcript) {
            String who = x.personaName() != null ? x.personaName() : ("AI".equals(x.sender()) ? "KI" : null);
            events.add(new TrailEvent("workshop:" + x.id(), "workshop", x.createdAt(), who,
                    x.content(), "Werkstatt-Nachricht " + x.seq() + (who != null ? " von " + who : "")));
        }
        for (var d : workshop.decisionsFor(workItemId)) {
            events.add(new TrailEvent("decision:" + d.id(), "decision",
                    d.createdAt() != null ? d.createdAt() : firstWorkshop, null,
                    d.topic() + ": " + d.text() + " (" + d.status() + ")", "Entscheidung " + d.topic()));
        }
        for (var t : workItems.transitions(workItemId)) {
            String who = name(names, t.personaId());
            String reason = t.reason() != null && !t.reason().isBlank() ? " (" + t.reason() + ")" : "";
            events.add(new TrailEvent("stage:" + t.id(), "stage", t.at(), who,
                    t.from() + " -> " + t.to() + reason, "Stufenwechsel " + t.from() + " -> " + t.to()));
        }

        List<SpecSummary> versions = new ArrayList<>(specs.versionsOf(workItemId));
        versions.sort(Comparator.comparingInt(SpecSummary::versionNo));
        SpecSummary previous = null;
        for (var v : versions) {
            StringBuilder c = new StringBuilder("Version " + v.versionNo() + ", Status " + v.status());
            if (v.changesRequested()) c.append(", Änderungen verlangt");
            String md = specs.renderedMarkdown(v.id());
            if (previous == null) {
                c.append("\n").append(md);
            } else {
                String diff = TextDiff.lines(specs.renderedMarkdown(previous.id()), md);
                if (!diff.isEmpty()) c.append("\n").append(diff);
            }
            events.add(new TrailEvent("spec:" + v.id(), "spec", v.createdAt(), null, c.toString(),
                    "Spec v" + v.versionNo()));
            for (var rc : reviews.commentsFor(v.id())) {
                String who = name(names, rc.personaId());
                events.add(new TrailEvent("review:" + rc.id(), "review", rc.at(), who, rc.text(),
                        "Review-Kommentar von " + orId(who, rc.personaId())));
            }
            for (var ap : reviews.approvalsFor(v.id())) {
                String who = ap.personaName() != null ? ap.personaName() : name(names, ap.personaId());
                String comment = ap.comment() != null && !ap.comment().isBlank() ? ": " + ap.comment() : "";
                events.add(new TrailEvent("review:" + ap.id(), "review", ap.at(), who, ap.verdict() + comment,
                        "Review-Votum von " + orId(who, ap.personaId())));
            }
            for (var g : gate1.approvalsFor(v.id())) {
                String who = name(names, g.personaId());
                String comment = g.comment() != null && !g.comment().isBlank() ? ": " + g.comment() : "";
                events.add(new TrailEvent("gate1:" + g.id(), "gate1", g.at(), who, g.role() + comment,
                        "Gate-1-Freigabe (" + g.role() + ") von " + orId(who, g.personaId())));
            }
            previous = v;
        }
        for (var q : specs.questionsOf(workItemId)) {
            String who = name(names, q.askedBy());
            events.add(new TrailEvent("question:" + q.id(), "question", q.createdAt(), who,
                    "Frage: " + q.text() + "\nAntwort: " + (q.answer() != null ? q.answer() : "(offen)")
                            + "\nStatus: " + q.status(),
                    "Rückfrage vom " + DATE.format(q.createdAt()) + " von " + orId(who, q.askedBy())));
        }
        int n = 0;
        for (var note : notes) {
            n++;
            String source = note.source() != null && !note.source().isBlank() ? "\nQuelle: " + note.source() : "";
            events.add(new TrailEvent("external:" + note.id(), "external", note.at(), null,
                    note.text() + source, "Externe Rückmeldung " + n));
        }

        events.sort(Comparator.comparing(TrailEvent::at, Comparator.nullsFirst(Comparator.<Instant>naturalOrder()))
                .thenComparingInt(e -> KIND_ORDER.indexOf(e.kind())));
        return truncate(events, budgetChars);
    }

    private List<TrailEvent> truncate(List<TrailEvent> sorted, int budget) {
        List<TrailEvent> kept = new ArrayList<>(sorted);
        long total = kept.stream().mapToLong(RetroTrailBuilder::size).sum();
        for (String kind : DROPPABLE) {
            for (var it = kept.iterator(); it.hasNext() && total > budget; ) {
                var e = it.next();
                if (e.kind().equals(kind) && !changesRequested(e)) {
                    total -= size(e);
                    it.remove();
                }
            }
        }
        // Verlangte Änderungen bleiben zitierbar: zuerst nur der Diff fällt weg, die Kopfzeile bleibt.
        for (int i = 0; i < kept.size() && total > budget; i++) {
            var e = kept.get(i);
            if (changesRequested(e) && e.content().contains("\n")) {
                var shortened = new TrailEvent(e.ref(), e.kind(), e.at(), e.personaName(),
                        e.content().substring(0, e.content().indexOf('\n')), e.label());
                total -= size(e) - size(shortened);
                kept.set(i, shortened);
            }
        }
        // Letzter Ausweg: älteste Ereignisse der geschützten Arten.
        for (var it = kept.iterator(); it.hasNext() && total > budget; ) {
            total -= size(it.next());
            it.remove();
        }
        return kept;
    }

    private static boolean changesRequested(TrailEvent e) {
        if (!"spec".equals(e.kind()) || e.content() == null) return false;
        int nl = e.content().indexOf('\n');
        return (nl < 0 ? e.content() : e.content().substring(0, nl)).contains(", Änderungen verlangt");
    }

    private static long size(TrailEvent e) {
        return (e.content() == null ? 0 : e.content().length()) + e.label().length() + e.ref().length();
    }

    private String name(Map<String, String> cache, String personaId) {
        if (personaId == null) return null;
        return cache.computeIfAbsent(personaId, id -> personas.find(id).map(PersonaView::name).orElse(id));
    }

    private static String orId(String name, String id) {
        return name != null ? name : (id != null ? id : "unbekannt");
    }
}
