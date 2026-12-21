package de.acme.speclab.overview.application;

import de.acme.speclab.acceptance.Acceptances;
import de.acme.speclab.approval.Gate1Approvals;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.persona.domain.Persona;
import de.acme.speclab.review.Reviews;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.shared.Role;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.spec.SpecSummary;
import de.acme.speclab.spec.Specs;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

@Service
@Transactional(readOnly = true)
public class InboxService {
    private final WorkItems items;
    private final Specs specs;
    private final Reviews reviews;
    private final Gate1Approvals gate1Approvals;
    private final Acceptances acceptances;
    private final Personas personas;

    public InboxService(
            WorkItems items,
            Specs specs,
            Reviews reviews,
            Gate1Approvals gate1Approvals,
            Acceptances acceptances,
            Personas personas) {
        this.items = items;
        this.specs = specs;
        this.reviews = reviews;
        this.gate1Approvals = gate1Approvals;
        this.acceptances = acceptances;
        this.personas = personas;
    }

    public List<InboxItem> getInboxFor(Persona persona) {
        return getInboxFor(new PersonaView(persona.getId(), persona.getName(), persona.getRole(), persona.getAvatarColor()));
    }

    public List<InboxItem> getInboxFor(String personaId) {
        return getInboxFor(personas.find(personaId).orElseThrow(() -> new NotFoundException("Person nicht gefunden")));
    }

    public List<InboxItem> getInboxFor(PersonaView persona) {
        Set<Role> global = persona.role() == null ? Set.of() : Set.of(persona.role());
        return getInboxFor(persona, items.all(), projectId -> global);
    }

    /**
     * Posteingang für die übergebenen Items. Die Rollen gelten pro Projekt: rolesIn liefert die Projektrollen
     * der Person im Projekt des jeweiligen Items.
     */
    public List<InboxItem> getInboxFor(PersonaView persona, List<WorkItemView> candidates,
                                       Function<UUID, Set<Role>> rolesIn) {
        var result = new ArrayList<InboxItem>();

        for (WorkItemView item : candidates) {
            Set<Role> roles = rolesIn.apply(item.projectId());
            var latestOpt = specs.latestFor(item.id());
            if (latestOpt.isEmpty()) continue;
            SpecSummary latestSpec = latestOpt.get();

            // Gate 1: RE + DEV müssen freigeben (Stage APPROVAL)
            if (item.stage() == Stage.APPROVAL &&
                (roles.contains(Role.RE) || roles.contains(Role.DEV))) {
                boolean votedGate1 = gate1Approvals.hasPersonaApproved(latestSpec.id(), persona.id());
                boolean votedReview = reviews.approvalsFor(latestSpec.id()).stream()
                        .anyMatch(a -> a.personaId().equals(persona.id()) && "APPROVED".equals(a.verdict()));
                if (!votedGate1 && !votedReview) {
                    result.add(new InboxItem(
                        item.id(),
                        item.key(),
                        item.title(),
                        "GATE_1_APPROVAL",
                        "Bitte Spec freigeben (Gate 1)",
                        item.stage().name(),
                        LocalDateTime.ofInstant(item.updatedAt(), ZoneOffset.UTC)
                    ));
                }
            }

            // Gate 2: QA + RE müssen akzeptieren (Stage IN_ACCEPTANCE oder STAGING)
            if ((item.stage() == Stage.IN_ACCEPTANCE || item.stage() == Stage.STAGING) &&
                (roles.contains(Role.QA) || roles.contains(Role.RE))) {
                boolean accepted = acceptances.hasPersonaAccepted(latestSpec.id(), persona.id());
                if (!accepted) {
                    result.add(new InboxItem(
                        item.id(),
                        item.key(),
                        item.title(),
                        "GATE_2_ACCEPTANCE",
                        "Bitte Abnahme durchführen (Gate 2)",
                        item.stage().name(),
                        LocalDateTime.ofInstant(item.updatedAt(), ZoneOffset.UTC)
                    ));
                }
            }

            // Release: RE oder PO gibt nach Production frei (Stage ACCEPTED)
            if (item.stage() == Stage.ACCEPTED &&
                (roles.contains(Role.RE) || roles.contains(Role.PO))) {
                result.add(new InboxItem(
                    item.id(),
                    item.key(),
                    item.title(),
                    "RELEASE_TO_PROD",
                    "Bereit für Freigabe nach Production",
                    item.stage().name(),
                    LocalDateTime.ofInstant(item.updatedAt(), ZoneOffset.UTC)
                ));
            }
        }

        return result.stream()
            .sorted(Comparator.comparing(InboxItem::updatedAt).reversed())
            .toList();
    }

    public record InboxItem(
        UUID workItemId,
        String key,
        String title,
        String taskType,
        String actionLabel,
        String currentStage,
        LocalDateTime updatedAt
    ) {}
}
