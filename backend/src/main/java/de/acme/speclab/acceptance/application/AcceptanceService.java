package de.acme.speclab.acceptance.application;

import de.acme.speclab.acceptance.Acceptances;
import de.acme.speclab.acceptance.api.AcceptanceView;
import de.acme.speclab.acceptance.domain.Acceptance;
import de.acme.speclab.acceptance.infrastructure.AcceptanceRepository;
import de.acme.speclab.feature.application.StageService;
import de.acme.speclab.persona.domain.Persona;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.shared.Role;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.spec.domain.SpecVersion;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class AcceptanceService implements Acceptances {
    private final AcceptanceRepository acceptances;
    private final StageService stages;
    private final EntityManager em;

    public AcceptanceService(AcceptanceRepository acceptances, StageService stages, EntityManager em) {
        this.acceptances = acceptances;
        this.stages = stages;
        this.em = em;
    }

    public void accept(UUID specVersionId, Role role, String personaId, String comment) {
        SpecVersion spec = em.getReference(SpecVersion.class, specVersionId);
        Persona persona = em.getReference(Persona.class, personaId);
        accept(spec, role, persona, comment);
    }

    public void accept(SpecVersion spec, Role role, Persona persona, String comment) {
        if (stages.currentStage(spec.getWorkItemId()) != Stage.IN_ACCEPTANCE) {
            throw new DomainRuleViolation("Spec ist nicht in Abnahme");
        }
        var existing = acceptances.findBySpecVersionIdAndPersonaId(spec.getId(), persona.getId());
        if (existing.isPresent() && existing.get().getStatus() == Acceptance.Status.ACCEPTED) {
            throw new DomainRuleViolation("Sie haben diese Spec bereits akzeptiert");
        }
        // After a retest the same person accepts again; the record is reused (one per person and version).
        var acceptance = existing.orElseGet(() -> new Acceptance(spec, role, persona));
        acceptance.setRole(role);
        acceptance.setRetestReason(null);
        acceptance.setStatus(Acceptance.Status.ACCEPTED);
        acceptance.setComment(comment == null ? "" : comment);
        acceptance.setAcceptedAt(LocalDateTime.now());
        acceptances.save(acceptance);
        checkGate2Complete(spec, persona);
    }

    public void requestRetest(UUID specVersionId, Role role, String personaId, String reason) {
        SpecVersion spec = em.getReference(SpecVersion.class, specVersionId);
        Persona persona = em.getReference(Persona.class, personaId);
        requestRetest(spec, role, persona, reason);
    }

    public void requestRetest(SpecVersion spec, Role role, Persona persona, String reason) {
        var existing = acceptances.findBySpecVersionIdAndPersonaId(spec.getId(), persona.getId());
        if (existing.isEmpty()) {
            throw new NotFoundException("Abnahme nicht gefunden");
        }
        Stage stage = stages.currentStage(spec.getWorkItemId());
        if (stage != Stage.IN_ACCEPTANCE && stage != Stage.ACCEPTED) {
            throw new DomainRuleViolation("Ein Nachtest ist nur während oder direkt nach der Abnahme möglich");
        }
        // The retest produces a new state, so every earlier acceptance of this version has to be given again.
        for (var acceptance : acceptances.findBySpecVersionId(spec.getId())) {
            acceptance.setStatus(Acceptance.Status.RETEST_NEEDED);
            acceptance.setRetestReason(reason);
            acceptances.save(acceptance);
        }

        stages.systemMove(spec.getWorkItemId(), Stage.DEMO_DONE, persona.getId(), reason);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasPersonaAccepted(UUID specVersionId, String personaId) {
        return acceptances.findBySpecVersionIdAndPersonaId(specVersionId, personaId)
                .map(a -> a.getStatus() == Acceptance.Status.ACCEPTED)
                .orElse(false);
    }

    private void checkGate2Complete(SpecVersion spec, Persona triggeredBy) {
        var allAcceptances = acceptances.findBySpecVersionId(spec.getId());
        var qa = allAcceptances.stream().filter(a -> a.getRole() == Role.QA).findAny();
        var re = allAcceptances.stream().filter(a -> a.getRole() == Role.RE).findAny();

        if (qa.isPresent() && re.isPresent() &&
            qa.get().getStatus() == Acceptance.Status.ACCEPTED &&
            re.get().getStatus() == Acceptance.Status.ACCEPTED) {
            stages.systemMove(spec.getWorkItemId(), Stage.ACCEPTED, triggeredBy.getId(),
                    "Gate 2: QA + RE haben abgenommen");
        }
    }

    public List<Acceptance> getAcceptancesFor(SpecVersion spec) {
        return acceptances.findBySpecVersionId(spec.getId());
    }

    @Transactional(readOnly = true)
    public List<AcceptanceView> acceptancesFor(UUID specVersionId) {
        return acceptances.findBySpecVersionId(specVersionId).stream().map(AcceptanceView::from).toList();
    }
}
