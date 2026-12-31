package de.acme.speclab.spec.application;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.shared.ApiClientContext;
import de.acme.speclab.shared.KnowledgeContext;
import de.acme.speclab.shared.events.FactorySpecExportRejected;
import de.acme.speclab.shared.events.FactorySpecExported;
import de.acme.speclab.spec.application.FactorySpecValidator.Invalid;
import de.acme.speclab.spec.application.FactorySpecValidator.Problem;
import de.acme.speclab.spec.application.FactorySpecValidator.Unavailable;
import de.acme.speclab.spec.application.FactorySpecValidator.Valid;
import de.acme.speclab.spec.application.FactorySpecValidator.ValidationOutcome;
import de.acme.speclab.spec.application.SpecPackageRenderer.DecisionEntry;
import de.acme.speclab.spec.domain.SpecStatus;
import de.acme.speclab.spec.domain.SpecVersion;
import de.acme.speclab.spec.infrastructure.SpecVersionRepository;
import de.acme.speclab.spec.infrastructure.ActorHandoffOutbox;
import de.acme.speclab.workshop.WorkshopDecisions;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Baut und prüft das Übergabepaket factory-spec/v1. Die Zugriffsregeln kommen aus {@link SpecExportAccess}, damit
 * Markdown, MCP und dieses Paket dieselben Freigaben haben.
 *
 * Ablehnungen werden als Ergebnis zurückgegeben und nicht als Exception. So bleibt die Audit-Zeile in derselben
 * Transaktion erhalten, die normal committet.
 */
@Service
public class FactorySpecExportService {

    private static final Set<String> KNOWLEDGE_KINDS = Set.of("GLOSSARY", "STANDARD");
    private final SpecExportAccess access;
    private final WorkItems workItems;
    private final WorkshopDecisions decisions;
    private final KnowledgeContext knowledge;
    private final FactorySpecMapper mapper;
    private final FactorySpecMarkdownRenderer markdownRenderer;
    private final TicketPlanService ticketPlans;
    private final FactorySpecValidator validator;
    private final ApplicationEventPublisher events;
    private final SpecVersionRepository versions;
    private final ActorHandoffOutbox handoffOutbox;

    @Autowired
    public FactorySpecExportService(SpecExportAccess access, WorkItems workItems, WorkshopDecisions decisions,
                                    KnowledgeContext knowledge, FactorySpecMapper mapper,
                                    FactorySpecMarkdownRenderer markdownRenderer, TicketPlanService ticketPlans,
                                    FactorySpecValidator validator, ApplicationEventPublisher events,
                                    SpecVersionRepository versions,
                                    ActorHandoffOutbox handoffOutbox) {
        this.access = access; this.workItems = workItems; this.decisions = decisions;
        this.knowledge = knowledge; this.mapper = mapper; this.markdownRenderer = markdownRenderer;
        this.ticketPlans = ticketPlans; this.validator = validator; this.events = events;
        this.versions = versions;
        this.handoffOutbox = handoffOutbox;
    }

    public FactorySpecExportService(SpecExportAccess access, WorkItems workItems, WorkshopDecisions decisions,
                                    KnowledgeContext knowledge, FactorySpecMapper mapper,
                                    FactorySpecMarkdownRenderer markdownRenderer, TicketPlanService ticketPlans,
                                    FactorySpecValidator validator, ApplicationEventPublisher events) {
        this(access, workItems, decisions, knowledge, mapper, markdownRenderer, ticketPlans, validator, events, null, null);
    }

    public FactorySpecExportService(SpecExportAccess access, WorkItems workItems, WorkshopDecisions decisions,
                                    KnowledgeContext knowledge, FactorySpecMapper mapper,
                                    FactorySpecMarkdownRenderer markdownRenderer, TicketPlanService ticketPlans,
                                    FactorySpecValidator validator, ApplicationEventPublisher events,
                                    SpecVersionRepository versions) {
        this(access, workItems, decisions, knowledge, mapper, markdownRenderer, ticketPlans, validator, events, versions, null);
    }

    /** Ergebnis eines Exports: genau eines der drei Fälle. Zugriffsfehler werden als Exception geworfen. */
    public sealed interface Result permits Delivered, Rejected, NotConfigured {}

    public record Delivered(String markdown, String sha256) implements Result {}

    public record Rejected(List<Problem> errors) implements Result {}

    public record NotConfigured(String reason) implements Result {}

    /** Export für ein API-Token. Die Zugriffsregeln prüft {@link SpecExportAccess#check}. */
    @Transactional
    public Result export(UUID specVersionId, ApiClientContext client) {
        return deliver(access.check(specVersionId, client), client.creatorPersonaId());
    }

    /** Export für die angemeldete Person in der Oberfläche. Der Aufrufer prüft die Leseberechtigung. */
    @Transactional
    public Result exportForSession(UUID specVersionId, String personaId) {
        return deliver(access.checkSession(specVersionId), personaId);
    }

    private Result deliver(SpecVersion v, String actor) {
        WorkItemView item = workItems.getById(v.getWorkItemId());
        List<DecisionEntry> decisionEntries = decisions.decisionsFor(v.getWorkItemId()).stream()
                .map(d -> new DecisionEntry(d.topic(), d.status(), d.text())).toList();
        List<KnowledgeContext.AcceptedEntry> knowledgeEntries =
                knowledge.acceptedOfKinds(item.projectId(), KNOWLEDGE_KINDS);
        List<PlanItem> plan = v.getStatus() == SpecStatus.APPROVED
                ? ticketPlans.preview(v.getId()).items()
                : List.of();
        List<SpecVersion> history = versions != null
                ? versions.findByWorkItemIdOrderByVersionNoAsc(v.getWorkItemId())
                : List.of(v);
        String markdown = markdownRenderer.render(mapper.map(item.key(), item.title(), v, history, decisionEntries,
                knowledgeEntries, plan));

        ValidationOutcome outcome = validator.validate(markdown);
        if (outcome instanceof Valid) {
            String hash = sha256(markdown);
            if (handoffOutbox != null) handoffOutbox.enqueue(v.getId(), actor, hash, markdown);
            events.publishEvent(new FactorySpecExported(v.getId(), actor, hash));
            return new Delivered(markdown, hash);
        }
        if (outcome instanceof Invalid invalid) {
            events.publishEvent(new FactorySpecExportRejected(v.getId(), actor, "INVALID",
                    invalid.errors().size() + " Validierungsfehler"));
            return new Rejected(invalid.errors());
        }
        Unavailable unavailable = (Unavailable) outcome;
        events.publishEvent(new FactorySpecExportRejected(v.getId(), actor, "VALIDATOR_UNAVAILABLE", unavailable.reason()));
        return new NotConfigured(unavailable.reason());
    }

    static String sha256(String markdown) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(markdown.getBytes(StandardCharsets.UTF_8));
            return "sha256:" + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 ist in jeder Java-Laufzeit verfügbar", e);
        }
    }
}
