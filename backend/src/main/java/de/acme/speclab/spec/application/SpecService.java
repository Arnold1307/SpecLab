package de.acme.speclab.spec.application;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.shared.ApiClientContext;
import de.acme.speclab.spec.SpecExportRef;
import de.acme.speclab.spec.SpecSummary;
import de.acme.speclab.spec.Specs;
import de.acme.speclab.spec.domain.*;
import de.acme.speclab.spec.infrastructure.SpecVersionRepository;
import de.acme.speclab.workshop.DecisionView;
import de.acme.speclab.workshop.WorkshopDecisions;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional
public class SpecService implements Specs {
    private final SpecVersionRepository repo;
    private final WorkItems workItems;
    private final WorkshopDecisions decisions;
    private final OpenSpecRenderer renderer;
    private final SpecQualityService qualityService;
    private final org.springframework.context.ApplicationEventPublisher events;
    private final de.acme.speclab.persona.Personas personas;
    private final de.acme.speclab.spec.infrastructure.SpecQuestionRepository questionRepo;
    private final SpecExportAccess exportAccess;

    public SpecService(SpecVersionRepository repo, WorkItems workItems, WorkshopDecisions decisions,
                       OpenSpecRenderer renderer, SpecQualityService qualityService,
                       org.springframework.context.ApplicationEventPublisher events,
                       de.acme.speclab.persona.Personas personas,
                       de.acme.speclab.spec.infrastructure.SpecQuestionRepository questionRepo,
                       SpecExportAccess exportAccess) {
        this.exportAccess = exportAccess;
        this.questionRepo = questionRepo;
        this.repo = repo; this.workItems = workItems; this.decisions = decisions;
        this.renderer = renderer; this.qualityService = qualityService; this.events = events;
        this.personas = personas;
    }

    // ---- Lesen ----
    @Transactional(readOnly = true)
    public SpecView current(String key) {
        WorkItemView item = workItems.get(key);
        return repo.findTopByWorkItemIdOrderByVersionNoDesc(item.id()).map(this::view)
                .orElseThrow(() -> new NotFoundException("Für " + key + " gibt es noch keine Spec."));
    }

    @Transactional(readOnly = true)
    public SpecView get(UUID vid) { return view(entity(vid)); }

    /** Both versions must belong to the same work item; anything else answers as not found, so no foreign data leaks. */
    @Transactional(readOnly = true)
    public SpecComparison compare(UUID vid, UUID otherVid) {
        SpecVersion from = entity(vid);
        SpecVersion to = entity(otherVid);
        if (!from.getWorkItemId().equals(to.getWorkItemId())) throw new NotFoundException("Diese Spec-Version gibt es nicht.");
        return SpecComparison.between(view(from), view(to));
    }

    @Override
    @Transactional(readOnly = true)
    public SpecExportRef exportRef(UUID vid, ApiClientContext client) {
        SpecVersion v = exportAccess.check(vid, client);
        return new SpecExportRef(workItems.getById(v.getWorkItemId()).key(), v.getVersionNo());
    }

    @Override
    @Transactional(readOnly = true)
    public String renderedMarkdown(UUID vid) { return SpecMarkdown.render(get(vid)); }

    // ---- Erzeugen (von SpecGenerationService) ----
    SpecView applyDraft(UUID workItemId, SpecDraft draft, String authorPersonaId) {
        Optional<SpecVersion> latest = repo.findTopByWorkItemIdOrderByVersionNoDesc(workItemId);
        SpecVersion target;
        List<Scenario> manual = List.of();
        if (latest.isEmpty()) {
            target = new SpecVersion(workItemId, 1);
        } else if (latest.get().getStatus() == SpecStatus.DRAFT) {
            target = latest.get();
            manual = target.getRequirements().stream().flatMap(r -> r.getScenarios().stream())
                    .filter(s -> "MANUAL".equals(s.getOrigin())).toList();
        } else {
            throw new DomainRuleViolation("Die Spec liegt zur Freigabe vor oder ist freigegeben und kann nicht neu erzeugt werden.");
        }
        record Kept(String reqTitle, String title, String given, String when, String then, List<String> topics,
                    UUID scenarioKey, Integer criterionNumber) {}
        List<Kept> kept = manual.stream().map(s -> new Kept(s.getRequirement().getTitle(), s.getTitle(), s.getGiven(),
                s.getWhen(), s.getThen(), s.getDecisionTopics(), s.getScenarioKey(), s.getCriterionNumber())).toList();
        // Schlüssel und Abhängigkeiten gehen über den Titel auf die neu erzeugte Anforderung über.
        record Identity(UUID key, List<String> dependsOn) {}
        record ScenarioIdentity(UUID key, Integer criterionNumber) {}
        Map<String, Identity> identities = new HashMap<>();
        Map<String, ScenarioIdentity> existingScenariosBySemantic = new HashMap<>();
        Map<String, ScenarioIdentity> existingScenariosByTitle = new HashMap<>();
        if (target.getStatus() == SpecStatus.DRAFT) {
            target.getRequirements().forEach(r -> {
                identities.putIfAbsent(r.getTitle(),
                        new Identity(r.getRequirementKey(), List.copyOf(r.getDependsOn())));
                r.getScenarios().forEach(s -> {
                    ScenarioIdentity si = new ScenarioIdentity(s.getScenarioKey(), s.getCriterionNumber());
                    existingScenariosBySemantic.putIfAbsent(semanticKey(s.getGiven(), s.getWhen(), s.getThen()), si);
                    existingScenariosByTitle.putIfAbsent(s.getTitle(), si);
                });
            });
        }

        target.recordAuthorIfAbsent(authorPersonaId);
        target.clearGenerated();
        target.setTexts(draft.why(), draft.what(), draft.designMd());
        target.setAssumptions(draft.assumptions());
        repo.saveAndFlush(target);
        for (SpecDraft.RequirementDraft rd : draft.requirements()) {
            Requirement r = target.addRequirement(rd.capability() == null ? "core" : rd.capability(), rd.title(), rd.text(), rd.sources());
            for (SpecDraft.ScenarioDraft sd : rd.scenarios()) {
                Scenario s = r.addScenario(sd.title(), sd.given(), sd.when(), sd.then(), "GENERATED", sd.decisionTopics());
                ScenarioIdentity matched = existingScenariosBySemantic.remove(semanticKey(sd.given(), sd.when(), sd.then()));
                if (matched == null) {
                    matched = existingScenariosByTitle.remove(sd.title());
                }
                if (matched != null) {
                    s.keepKey(matched.key());
                    if (matched.criterionNumber() != null) {
                        s.assignCriterionNumber(matched.criterionNumber());
                    }
                }
            }
            Identity id = identities.remove(rd.title());
            if (id != null) {
                r.keepKey(id.key());
                r.setDependsOn(id.dependsOn());
            }
        }
        Set<String> present = target.getRequirements().stream().map(r -> r.getRequirementKey().toString()).collect(Collectors.toSet());
        target.getRequirements().forEach(r -> r.setDependsOn(r.getDependsOn().stream().filter(present::contains).toList()));
        for (Kept k : kept) {
            Requirement home = target.getRequirements().stream().filter(r -> r.getTitle().equals(k.reqTitle()))
                    .findFirst().orElse(target.getRequirements().get(0));
            Scenario s = home.addScenario(k.title(), k.given(), k.when(), k.then(), "MANUAL", k.topics());
            if (k.scenarioKey() != null) s.keepKey(k.scenarioKey());
            if (k.criterionNumber() != null) s.assignCriterionNumber(k.criterionNumber());
        }
        int nextNum = target.nextCriterionNumber();
        for (Requirement r : target.getRequirements()) {
            for (Scenario s : r.getScenarios()) {
                if (s.getCriterionNumber() == null) {
                    s.assignCriterionNumber(nextNum++);
                }
            }
        }
        draft.tasks().forEach(target::addTask);
        target.markOutdated(false);
        SpecVersion saved = repo.save(target);
        workItems.updateStageHint(workItemId, "Spec-Entwurf v" + saved.getVersionNo());
        return view(saved);
    }

    public SpecView createFromAcceptedIdea(UUID workItemId, String ideaRef, String title, String problem,
                                           String targetGroup, String metric, String baseline, String target,
                                           String decisionReason, String authorPersonaId) {
        String audience = targetGroup == null || targetGroup.isBlank() ? "" : "\n\nZielgruppe: " + targetGroup;
        String outcome = "Erwartetes Ergebnis: " + metric + " (Ausgangswert: " + baseline + "; Ziel: " + target + ")";
        String requirementText = problem + audience + "\n\n" + outcome;
        SpecDraft draft = new SpecDraft(
                problem + audience,
                outcome + "\n\nGate-G0-Entscheidungsgrund: " + decisionReason,
                List.of(new SpecDraft.RequirementDraft("core", title, requirementText, List.of(),
                        List.of("Lodestar " + ideaRef))),
                "",
                List.of(),
                List.of());
        return applyDraft(workItemId, draft, authorPersonaId);
    }

    // ---- Bearbeiten ----
    public SpecView addScenario(UUID vid, ScenarioInput in) {
        SpecVersion v = entity(vid);
        v.requireEditable();
        Requirement r = v.getRequirements().stream().filter(x -> x.getId().equals(in.requirementId())).findFirst()
                .orElseThrow(() -> new NotFoundException("Diese Anforderung gibt es nicht."));
        Scenario s = r.addScenario(in.title(), in.given(), in.when(), in.then(), "MANUAL", List.of());
        s.assignCriterionNumber(v.nextCriterionNumber());
        return view(repo.save(v));
    }

    public SpecView updateScenario(UUID vid, UUID sid, ScenarioInput in) {
        SpecVersion v = entity(vid);
        v.requireEditable();
        scenario(v, sid).update(in.title(), in.given(), in.when(), in.then());
        return view(repo.save(v));
    }

    public SpecView deleteScenario(UUID vid, UUID sid) {
        SpecVersion v = entity(vid);
        v.requireEditable();
        Scenario s = scenario(v, sid);
        s.getRequirement().getScenarios().remove(s);
        return view(repo.save(v));
    }

    /** Abhängigkeiten einer Anforderung in der Entwurfsversion. Nur Verweise auf andere Anforderungen derselben Version, ohne Zyklen. */
    public SpecView setDependencies(UUID vid, UUID rid, List<UUID> dependsOn) {
        // Sperre: zwei gleichzeitige Änderungen (A→B und B→A) dürfen zusammen keinen Zyklus speichern.
        SpecVersion v = repo.findForUpdate(vid).orElseThrow(() -> new NotFoundException("Diese Spec-Version gibt es nicht."));
        v.requireEditable();
        Requirement r = v.getRequirements().stream().filter(x -> x.getId().equals(rid)).findFirst()
                .orElseThrow(() -> new NotFoundException("Diese Anforderung gibt es nicht."));
        Set<UUID> keys = v.getRequirements().stream().map(Requirement::getRequirementKey).collect(Collectors.toSet());
        for (UUID d : dependsOn) {
            if (d.equals(r.getRequirementKey())) throw new DomainRuleViolation("Eine Anforderung kann nicht von sich selbst abhängen.");
            if (!keys.contains(d)) throw new DomainRuleViolation("Unbekannte Abhängigkeit.");
        }
        Map<UUID, List<UUID>> graph = new HashMap<>();
        for (Requirement x : v.getRequirements()) {
            graph.put(x.getRequirementKey(), x == r ? dependsOn : TicketPlanService.dependencies(x));
        }
        if (reaches(graph, r.getRequirementKey(), r.getRequirementKey(), new HashSet<>())) {
            throw new DomainRuleViolation("Zirkuläre Abhängigkeit zwischen Anforderungen.");
        }
        r.setDependsOn(dependsOn.stream().distinct().map(UUID::toString).toList());
        return view(repo.save(v));
    }

    private static boolean reaches(Map<UUID, List<UUID>> graph, UUID from, UUID target, Set<UUID> seen) {
        for (UUID next : graph.getOrDefault(from, List.of())) {
            if (next.equals(target)) return true;
            if (seen.add(next) && reaches(graph, next, target, seen)) return true;
        }
        return false;
    }

    public SpecView addTask(UUID vid, String text) {
        SpecVersion v = entity(vid);
        v.requireEditable();
        v.addTask(text);
        return view(repo.save(v));
    }

    public SpecView updateTask(UUID vid, UUID tid, String text, boolean done) {
        SpecVersion v = entity(vid);
        SpecTask t = v.getTasks().stream().filter(x -> x.getId().equals(tid)).findFirst()
                .orElseThrow(() -> new NotFoundException("Diese Aufgabe gibt es nicht."));
        v.requireEditable();
        t.update(text, done);
        return view(repo.save(v));
    }

    public SpecView deleteTask(UUID vid, UUID tid) {
        SpecVersion v = entity(vid);
        v.requireEditable();
        v.getTasks().removeIf(t -> t.getId().equals(tid));
        return view(repo.save(v));
    }

    // ---- Einreichen & Qualität ----
    @Transactional(readOnly = true)
    public QualityReport quality(UUID vid) {
        SpecVersion v = entity(vid);
        return qualityService.assess(view(v), decisions.decisionsFor(v.getWorkItemId()),
                decisions.challengeAreasDone(v.getWorkItemId()));
    }

    @Transactional(readOnly = true)
    public List<de.acme.speclab.integration.RepoFile> files(UUID vid) {
        SpecVersion v = entity(vid);
        return renderer.render(view(v), workItems.getById(v.getWorkItemId()).changeName());
    }

    /** Ticket und Spec als Text für „Code fragen“: die Fragen an den Code bekommen so denselben Kontext wie die Werkstatt. */
    @Transactional(readOnly = true)
    public String codeQuestionContext(UUID vid) {
        SpecVersion v = entity(vid);
        WorkItemView item = workItems.getById(v.getWorkItemId());
        SpecView spec = view(v);
        String requirements = spec.requirements().stream()
                .map(r -> "- " + r.title() + ": " + r.text())
                .collect(java.util.stream.Collectors.joining("\n"));
        return "Ticket " + item.key() + ": " + item.title() + "\n" + nz(item.description()) + "\n\n"
                + "Spec v" + spec.versionNo() + "\nWarum: " + nz(spec.why()) + "\nWas: " + nz(spec.what()) + "\n"
                + "Anforderungen:\n" + requirements;
    }

    private static String nz(String s) { return s == null ? "" : s; }

    /** Shortest justification a reviewer must give to submit a spec with open quality findings. */
    static final int MIN_OVERRIDE_REASON_LENGTH = 10;

    public SpecView submit(UUID vid, boolean confirmWarnings, String overrideReason, de.acme.speclab.persona.PersonaView who) {
        SpecVersion v = entity(vid);
        SpecVersion latest = repo.findTopByWorkItemIdOrderByVersionNoDesc(v.getWorkItemId()).orElseThrow();
        if (v.getStatus() != SpecStatus.DRAFT || !latest.getId().equals(vid))
            throw new DomainRuleViolation("Diese Version wurde bereits eingereicht.");
        QualityReport report = quality(vid);
        if (!"GREEN".equals(report.overall())) {
            List<QualityReport.Check> findings = report.checks().stream().filter(c -> !"GREEN".equals(c.level())).toList();
            if (!confirmWarnings)
                throw new DomainRuleViolation("Vor dem Einreichen klären: "
                        + findings.stream().map(QualityReport.Check::reason).collect(Collectors.joining(" ")));
            String reason = overrideReason == null ? "" : overrideReason.strip();
            if (reason.length() < MIN_OVERRIDE_REASON_LENGTH)
                throw new DomainRuleViolation("Für eine Einreichung trotz offener Befunde ist eine Begründung mit mindestens "
                        + MIN_OVERRIDE_REASON_LENGTH + " Zeichen nötig.");
            events.publishEvent(new de.acme.speclab.shared.events.SpecSubmittedWithFindings(vid, who.id(), reason,
                    findings.stream().map(QualityReport.Check::code).collect(Collectors.joining(","))));
        }
        v.submit();
        repo.save(v);
        events.publishEvent(new de.acme.speclab.shared.events.SpecSubmitted(v.getWorkItemId(), v.getId()));
        return view(v);
    }

    // ---- Reaktionen auf Events ----
    public void markOutdated(UUID workItemId) {
        repo.findTopByWorkItemIdOrderByVersionNoDesc(workItemId)
                .filter(v -> v.getStatus() == SpecStatus.DRAFT).ifPresent(v -> v.markOutdated(true));
    }

    public void markApproved(UUID vid) {
        repo.findById(vid).ifPresent(SpecVersion::approve);
    }

    public SpecView reviseAfterChanges(UUID vid) {
        return repo.findById(vid).map(old -> {
            if (old.getStatus() != SpecStatus.IN_REVIEW) return view(old);
            SpecVersion next = old.copyAsNext();
            old.supersedeAfterChanges();
            repo.saveAndFlush(old);
            return view(repo.save(next));
        }).orElseThrow(() -> new NotFoundException("Spec version not found"));
    }

    // ---- Specs (öffentlich) ----
    @Override @Transactional(readOnly = true)
    public SpecSummary summary(UUID vid) { return summaryOf(entity(vid)); }

    @Override @Transactional(readOnly = true)
    public Optional<SpecSummary> latestFor(UUID workItemId) {
        return repo.findTopByWorkItemIdOrderByVersionNoDesc(workItemId).map(SpecService::summaryOf);
    }

    @Override @Transactional(readOnly = true)
    public List<SpecSummary> versionsOf(UUID workItemId) {
        return repo.findByWorkItemIdOrderByVersionNoAsc(workItemId).stream().map(SpecService::summaryOf).toList();
    }

    @Override @Transactional(readOnly = true)
    public List<de.acme.speclab.spec.SpecProvenance> provenanceOf(UUID workItemId) {
        String changeName = workItems.getById(workItemId).changeName();
        return repo.findByWorkItemIdOrderByVersionNoAsc(workItemId).stream().map(v -> {
            String content = renderer.render(view(v), changeName).stream()
                    .sorted(java.util.Comparator.comparing(de.acme.speclab.integration.RepoFile::path))
                    .map(f -> "# " + f.path() + "\n" + f.content()).collect(java.util.stream.Collectors.joining("\n"));
            String authorName = personas.find(v.getCreatedBy()).map(de.acme.speclab.persona.PersonaView::name).orElse(null);
            return new de.acme.speclab.spec.SpecProvenance(v.getId(), v.getVersionNo(), v.getCreatedBy(), authorName, content);
        }).toList();
    }

    @Override @Transactional(readOnly = true)
    public List<de.acme.speclab.spec.SpecQuestionSummary> questionsOf(UUID workItemId) {
        return repo.findByWorkItemIdOrderByVersionNoAsc(workItemId).stream()
                .flatMap(v -> questionRepo.findBySpecVersionIdOrderByCreatedAtAsc(v.getId()).stream())
                .map(q -> new de.acme.speclab.spec.SpecQuestionSummary(q.getId(), q.getSpecVersionId(), q.getText(),
                        q.getAskedBy(), q.getStatus().name(), q.getAnswer(), q.getAnsweredBy(), q.getCreatedAt(),
                        q.getAnsweredAt()))
                .sorted(java.util.Comparator.comparing(de.acme.speclab.spec.SpecQuestionSummary::createdAt))
                .toList();
    }

    // ---- intern ----
    SpecVersion entity(UUID vid) {
        return repo.findById(vid).orElseThrow(() -> new NotFoundException("Diese Spec-Version gibt es nicht."));
    }

    private static Scenario scenario(SpecVersion v, UUID sid) {
        return v.getRequirements().stream().flatMap(r -> r.getScenarios().stream()).filter(s -> s.getId().equals(sid))
                .findFirst().orElseThrow(() -> new NotFoundException("Dieses Szenario gibt es nicht."));
    }

    private static SpecSummary summaryOf(SpecVersion v) {
        return new SpecSummary(v.getId(), v.getWorkItemId(), v.getVersionNo(), v.getStatus().name(),
                v.isChangesRequested(), v.isOutdated(), v.getMergeRequestRef(), v.getCreatedAt(), v.getCreatedBy());
    }

    SpecView view(SpecVersion v) {
        String key = workItems.getById(v.getWorkItemId()).key();
        var reqs = v.getRequirements().stream().map(r -> new SpecView.RequirementView(r.getId(),
                r.getRequirementKey().toString(), r.getCapability(), r.getTitle(), r.getText(),
                r.getScenarios().stream().map(s -> new SpecView.ScenarioView(s.getId(),
                        s.getTitle(), s.getGiven(), s.getWhen(), s.getThen(), s.getOrigin(), s.getDecisionTopics())).toList(),
                r.getSources(), r.getDependsOn()))
                .toList();
        var tasks = v.getTasks().stream().map(t -> new SpecView.TaskView(t.getId(), t.getSeq(), t.getText(), t.isDone())).toList();
        var versions = repo.findByWorkItemIdOrderByVersionNoAsc(v.getWorkItemId()).stream()
                .map(x -> new SpecView.VersionRef(x.getId(), x.getVersionNo(), x.getStatus().name())).toList();
        var open = decisions.decisionsFor(v.getWorkItemId()).stream().filter(d -> "OPEN".equals(d.status()))
                .map(DecisionView::text).toList();
        return new SpecView(v.getId(), key, v.getVersionNo(), v.getStatus().name(), v.getWhy(), v.getWhat(), v.getDesignMd(),
                v.isOutdated(), v.isChangesRequested(), v.getMergeRequestRef(), v.getCreatedAt(), reqs, tasks, versions, open,
                v.getAssumptions());
    }

    private static String semanticKey(String given, String when, String then) {
        return clean(given) + "|" + clean(when) + "|" + clean(then);
    }

    private static String clean(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ").toLowerCase(java.util.Locale.ROOT);
    }
}
