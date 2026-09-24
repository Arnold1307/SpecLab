package de.acme.speclab.overview.application;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.overview.api.Dtos.TimelineEntry;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.review.Reviews;
import de.acme.speclab.spec.SpecSummary;
import de.acme.speclab.spec.Specs;
import de.acme.speclab.workshop.WorkshopDecisions;
import org.springframework.stereotype.Service;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class TimelineService {
    private final WorkItems items;
    private final WorkshopDecisions workshop;
    private final Specs specs;
    private final Reviews reviews;
    private final Personas personas;

    public TimelineService(WorkItems items, WorkshopDecisions workshop, Specs specs, Reviews reviews, Personas personas) {
        this.items = items;
        this.workshop = workshop;
        this.specs = specs;
        this.reviews = reviews;
        this.personas = personas;
    }

    public List<TimelineEntry> timeline(String key) {
        WorkItemView w = items.get(key);
        List<TimelineEntry> out = new ArrayList<>();
        items.transitions(w.id()).forEach(t -> out.add(new TimelineEntry(t.at(), "STAGE",
                t.from() == null ? t.reason() : BoardService.LABELS.get(t.to()) + " · " + t.reason(), name(t.personaId()))));
        workshop.summary(w.id()).filter(s -> s.lastActivity() != null).ifPresent(s -> out.add(new TimelineEntry(s.lastActivity(),
                "WORKSHOP", s.questionCount() + " Fragen in der Werkstatt beantwortet", null)));
        for (SpecSummary s : specs.versionsOf(w.id())) {
            out.add(new TimelineEntry(s.createdAt(), "SPEC", "Spec v" + s.versionNo() + " erzeugt", null));
            reviews.approvalsFor(s.id()).forEach(a -> out.add(new TimelineEntry(a.at(), "APPROVAL",
                    ("APPROVED".equals(a.verdict()) ? "Freigegeben" : "Änderungen angefordert") + " (v" + s.versionNo() + ")", a.personaName())));
        }
        out.sort(Comparator.comparing(TimelineEntry::at));
        return out;
    }

    private String name(String id) {
        return id == null ? null : personas.find(id).map(PersonaView::name).orElse(id);
    }
}
