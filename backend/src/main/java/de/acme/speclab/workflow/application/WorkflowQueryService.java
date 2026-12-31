package de.acme.speclab.workflow.application;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.persona.domain.Persona;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.shared.Role;
import de.acme.speclab.workflow.api.WorkflowDtos.CloneTemplateRequest;
import de.acme.speclab.workflow.api.WorkflowDtos.CreateTemplateRequest;
import de.acme.speclab.workflow.application.WorkflowViews.*;
import de.acme.speclab.workflow.domain.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import de.acme.speclab.workflow.domain.ApprovalDecision.Decision;
import de.acme.speclab.workflow.domain.WorkflowEvent.TriggeredBy;
import de.acme.speclab.workflow.infrastructure.*;
import java.time.Instant;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class WorkflowQueryService {

    private static final Logger log = LoggerFactory.getLogger(WorkflowQueryService.class);

    private final WorkflowInstanceRepository instances;
    private final WorkflowTemplateRepository templates;
    private final ApprovalDecisionRepository decisions;
    private final WorkflowEventRepository events;
    private final TemplateService templateService;
    private final ApprovalService approvals;
    private final WorkItems workItems;
    private final WorkflowPersonaRepository personas;

    public WorkflowQueryService(WorkflowInstanceRepository instances,
                                WorkflowTemplateRepository templates,
                                ApprovalDecisionRepository decisions,
                                WorkflowEventRepository events,
                                TemplateService templateService,
                                ApprovalService approvals,
                                WorkItems workItems,
                                WorkflowPersonaRepository personas) {
        this.instances = instances;
        this.templates = templates;
        this.decisions = decisions;
        this.events = events;
        this.templateService = templateService;
        this.approvals = approvals;
        this.workItems = workItems;
        this.personas = personas;
    }

    public WorkflowInstance resolveInstance(String featureIdOrKey) {
        if (featureIdOrKey == null || featureIdOrKey.isBlank()) {
            throw new NotFoundException("Feature-ID oder Key darf nicht leer sein");
        }
        try {
            UUID uuid = UUID.fromString(featureIdOrKey);
            var byWorkItem = instances.findByWorkItemId(uuid);
            if (byWorkItem.isPresent()) {
                return byWorkItem.get();
            }
            var byId = instances.findById(uuid);
            if (byId.isPresent()) {
                return byId.get();
            }
            try {
                workItems.getById(uuid);
                throw new NotFoundException("Keine aktive Workflow-Instanz f\u00fcr Feature " + uuid);
            } catch (NotFoundException e) {
                if (e.getMessage() != null && e.getMessage().contains("Keine aktive Workflow-Instanz")) {
                    throw e;
                }
                throw new NotFoundException("Feature oder Workflow-Instanz nicht gefunden: " + featureIdOrKey);
            }
        } catch (IllegalArgumentException notUuid) {
            try {
                WorkItemView item = workItems.get(featureIdOrKey);
                return instances.findByWorkItemId(item.id())
                        .orElseThrow(() -> new NotFoundException("Keine aktive Workflow-Instanz f\u00fcr Feature " + featureIdOrKey));
            } catch (NotFoundException e) {
                if (e.getMessage() != null && e.getMessage().contains("Keine aktive Workflow-Instanz")) {
                    throw e;
                }
                throw new NotFoundException("Feature nicht gefunden: " + featureIdOrKey);
            }
        }
    }

    public UUID resolveWorkItemId(String featureIdOrKey) {
        if (featureIdOrKey == null || featureIdOrKey.isBlank()) {
            throw new NotFoundException("Feature-ID oder Key darf nicht leer sein");
        }
        try {
            UUID uuid = UUID.fromString(featureIdOrKey);
            try {
                return workItems.getById(uuid).id();
            } catch (NotFoundException e) {
                return uuid;
            }
        } catch (IllegalArgumentException notUuid) {
            return workItems.get(featureIdOrKey).id();
        }
    }

    @Transactional
    public WorkflowStatusView getWorkflowStatus(WorkflowInstance instance) {
        WorkflowTemplate template = templates.findById(instance.getTemplateId())
                .orElseThrow(() -> new NotFoundException("Template nicht gefunden: " + instance.getTemplateId()));
        WorkflowTemplateDefinition def = templateService.parse(template.getDefinition());

        boolean paused = decisions.existsByWorkflowInstanceIdAndDecisionAndDecidedAtGreaterThanEqual(
                instance.getId(), Decision.REJECTED, instance.getStageEnteredAt());

        List<WorkflowStage> stages = def.stages() != null ? def.stages() : List.of();
        int currentIndex = -1;
        for (int i = 0; i < stages.size(); i++) {
            if (stages.get(i).getId().equals(instance.getCurrentStage())) {
                currentIndex = i;
                break;
            }
        }

        List<StageInfoView> stageViews = new ArrayList<>();
        for (int i = 0; i < stages.size(); i++) {
            WorkflowStage s = stages.get(i);
            String status;
            if (currentIndex == -1) {
                status = s.getId().equals(instance.getCurrentStage()) ? "CURRENT" : "UNKNOWN";
            } else if (i < currentIndex) {
                status = "COMPLETED";
            } else if (i == currentIndex) {
                status = "CURRENT";
            } else {
                status = "UPCOMING";
            }
            stageViews.add(new StageInfoView(
                    s.getId(),
                    s.getName(),
                    s.getDescription(),
                    s.getApprovers() != null ? s.getApprovers() : List.of(),
                    s.getRequiredApprovals(),
                    s.getTimeout(),
                    s.getTimeoutUnit(),
                    status));
        }

        ApprovalGateStatus gate = approvals.checkApprovalGate(instance.getId());
        ApprovalGateStatusView gateView = new ApprovalGateStatusView(
                gate.stage(), gate.requiredApprovals(), gate.approvedCount(), gate.met());

        List<ApprovalDecisionView> decisionViews = decisions.findByWorkflowInstanceId(instance.getId()).stream()
                .filter(d -> !d.getDecidedAt().isBefore(instance.getStageEnteredAt()))
                .sorted(Comparator.comparing(ApprovalDecision::getDecidedAt).reversed())
                .map(d -> new ApprovalDecisionView(
                        d.getId(), d.getPersonaId(), d.getDecision(), d.getComment(), d.getDecidedAt()))
                .toList();

        return new WorkflowStatusView(
                instance.getId(),
                instance.getWorkItemId(),
                template.getId(),
                template.getTemplateKey(),
                template.getName(),
                instance.getCurrentStage(),
                instance.getStageEnteredAt(),
                paused,
                stageViews,
                gateView,
                decisionViews);
    }

    @Transactional
    public WorkflowStatusView startWorkflow(UUID workItemId, String templateKey) {
        if (instances.findByWorkItemId(workItemId).isPresent()) {
            throw new DomainRuleViolation("Feature besitzt bereits eine aktive Workflow-Instanz");
        }
        WorkflowTemplate template = templates.findByTemplateKey(templateKey)
                .orElseThrow(() -> new NotFoundException("Template nicht gefunden: " + templateKey));
        WorkflowTemplateDefinition def = templateService.parse(template.getDefinition());
        if (def.stages() == null || def.stages().isEmpty()) {
            throw new DomainRuleViolation("Template besitzt keine Stages: " + templateKey);
        }
        String initialStage = def.stages().get(0).getId();
        Instant now = Instant.now();
        WorkflowInstance instance = instances.save(new WorkflowInstance(
                null, workItemId, template.getId(), initialStage, now, now, now));
        events.save(new WorkflowEvent(
                null, instance.getId(), "WorkflowStarted", null, initialStage, TriggeredBy.USER, "{}", now));
        return getWorkflowStatus(instance);
    }

    public List<TemplateView> listTemplates() {
        return templates.findByOrderByCreatedAtDesc().stream()
                .map(this::toTemplateView)
                .toList();
    }

    public TemplateView getTemplate(String idOrKey) {
        return toTemplateView(findTemplateEntity(idOrKey));
    }

    @Transactional
    public TemplateView createTemplate(CreateTemplateRequest req) {
        if (templates.findByTemplateKey(req.templateKey()).isPresent()) {
            throw new DomainRuleViolation("Template mit Key '" + req.templateKey() + "' existiert bereits");
        }
        templateService.parse(req.definition());
        Instant now = Instant.now();
        WorkflowTemplate saved = templates.save(new WorkflowTemplate(
                null, req.templateKey(), req.name(), req.version(), req.definition(), now, now));
        return toTemplateView(saved);
    }

    @Transactional
    public TemplateView cloneTemplate(String sourceIdOrKey, CloneTemplateRequest req) {
        WorkflowTemplate source = findTemplateEntity(sourceIdOrKey);
        if (templates.findByTemplateKey(req.newTemplateKey()).isPresent()) {
            throw new DomainRuleViolation("Template mit Key '" + req.newTemplateKey() + "' existiert bereits");
        }
        WorkflowTemplateDefinition sourceDef = templateService.parse(source.getDefinition());
        String newName = req.newName() != null && !req.newName().isBlank() ? req.newName() : "Copy of " + sourceDef.name();
        String newVersion = req.newVersion() != null && !req.newVersion().isBlank() ? req.newVersion() : sourceDef.version();
        WorkflowTemplateDefinition clonedDef = new WorkflowTemplateDefinition(
                req.newTemplateKey(), newName, newVersion, sourceDef.description(), sourceDef.stages());
        String clonedJson = templateService.toJson(clonedDef);
        Instant now = Instant.now();
        WorkflowTemplate saved = templates.save(new WorkflowTemplate(
                null, req.newTemplateKey(), newName, newVersion, clonedJson, now, now));
        return toTemplateView(saved);
    }

    public List<WorkflowEventView> getHistory(UUID instanceId) {
        return events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instanceId).stream()
                .map(e -> new WorkflowEventView(
                        e.getId(),
                        e.getWorkflowInstanceId(),
                        e.getEventType(),
                        e.getFromStage(),
                        e.getToStage(),
                        e.getTriggeredBy(),
                        e.getDetails(),
                        e.getCreatedAt()))
                .toList();
    }

    @Transactional
    /** workItemIds: Features, die die Person im betrachteten Projekt sehen darf. */
    public List<PendingApprovalView> getPendingApprovals(String personaId, java.util.Set<UUID> workItemIds) {
        Persona persona = personaId != null && !personaId.isBlank()
                ? personas.findById(personaId).orElse(null)
                : null;
        String mappedApproverRole = persona != null ? ApprovalService.approverRoleFor(persona.getRole()) : null;

        List<WorkflowInstance> all = instances.findAll();
        List<PendingApprovalView> pending = new ArrayList<>();

        for (WorkflowInstance instance : all) {
            if (!workItemIds.contains(instance.getWorkItemId())) continue;
            boolean paused = decisions.existsByWorkflowInstanceIdAndDecisionAndDecidedAtGreaterThanEqual(
                    instance.getId(), Decision.REJECTED, instance.getStageEnteredAt());
            if (paused) {
                continue;
            }

            var templateOpt = templates.findById(instance.getTemplateId());
            if (templateOpt.isEmpty()) {
                continue;
            }
            WorkflowTemplateDefinition def = templateService.parse(templateOpt.get().getDefinition());
            WorkflowStage currentStage = def.stages().stream()
                    .filter(s -> s.getId().equals(instance.getCurrentStage()))
                    .findFirst()
                    .orElse(null);

            if (currentStage == null || currentStage.getApprovers() == null || currentStage.getApprovers().isEmpty()) {
                continue;
            }

            if (persona != null) {
                if (mappedApproverRole == null || !currentStage.getApprovers().contains(mappedApproverRole)) {
                    continue;
                }
                boolean alreadyDecided = decisions.existsByWorkflowInstanceIdAndPersonaIdAndDecidedAtGreaterThanEqual(
                        instance.getId(), persona.getId(), instance.getStageEnteredAt());
                if (alreadyDecided) {
                    continue;
                }
            }

            ApprovalGateStatus gate = approvals.checkApprovalGate(instance.getId());
            if (gate.met()) {
                continue;
            }

            String key = null;
            String title = null;
            try {
                WorkItemView w = workItems.getById(instance.getWorkItemId());
                key = w.key();
                title = w.title();
            } catch (NotFoundException missing) {
                // The instance outlived its work item: list it without key and title.
            } catch (RuntimeException failure) {
                log.warn("Work item {} of workflow instance {} could not be loaded", instance.getWorkItemId(), instance.getId(), failure);
            }

            pending.add(new PendingApprovalView(
                    instance.getId(),
                    instance.getWorkItemId(),
                    key,
                    title,
                    instance.getCurrentStage(),
                    instance.getStageEnteredAt(),
                    gate.requiredApprovals(),
                    gate.approvedCount()));
        }

        return pending;
    }

    @Transactional
    public WorkflowBoardView getBoard(String filter, String personaId, java.util.Set<UUID> workItemIds) {
        Persona persona = personaId != null && !personaId.isBlank()
                ? personas.findById(personaId).orElse(null)
                : null;
        String mappedApproverRole = persona != null ? ApprovalService.approverRoleFor(persona.getRole()) : null;

        List<WorkflowInstance> all = instances.findAll();
        List<BoardCardView> allCards = new ArrayList<>();

        for (WorkflowInstance instance : all) {
            if (!workItemIds.contains(instance.getWorkItemId())) continue;
            boolean paused = decisions.existsByWorkflowInstanceIdAndDecisionAndDecidedAtGreaterThanEqual(
                    instance.getId(), Decision.REJECTED, instance.getStageEnteredAt());

            var templateOpt = templates.findById(instance.getTemplateId());
            WorkflowStage currentStage = null;
            if (templateOpt.isPresent()) {
                WorkflowTemplateDefinition def = templateService.parse(templateOpt.get().getDefinition());
                currentStage = def.stages().stream()
                        .filter(s -> s.getId().equals(instance.getCurrentStage()))
                        .findFirst()
                        .orElse(null);
            }

            boolean awaitingUser = false;
            if (persona != null && !paused && currentStage != null
                    && currentStage.getApprovers() != null && mappedApproverRole != null
                    && currentStage.getApprovers().contains(mappedApproverRole)) {
                boolean alreadyDecided = decisions.existsByWorkflowInstanceIdAndPersonaIdAndDecidedAtGreaterThanEqual(
                        instance.getId(), persona.getId(), instance.getStageEnteredAt());
                if (!alreadyDecided) {
                    ApprovalGateStatus gate = approvals.checkApprovalGate(instance.getId());
                    if (!gate.met()) {
                        awaitingUser = true;
                    }
                }
            }

            ApprovalGateStatus gate = approvals.checkApprovalGate(instance.getId());

            String key = null;
            String title = null;
            String priority = null;
            String category = null;
            try {
                WorkItemView w = workItems.getById(instance.getWorkItemId());
                key = w.key();
                title = w.title();
                priority = w.priority();
                category = w.category();
            } catch (NotFoundException missing) {
                // The instance outlived its work item: show the card without key, title and labels.
            } catch (RuntimeException failure) {
                log.warn("Work item {} of workflow instance {} could not be loaded", instance.getWorkItemId(), instance.getId(), failure);
            }

            allCards.add(new BoardCardView(
                    instance.getId(),
                    instance.getWorkItemId(),
                    key,
                    title,
                    priority,
                    category,
                    instance.getCurrentStage(),
                    instance.getStageEnteredAt(),
                    paused,
                    awaitingUser,
                    gate.approvedCount(),
                    gate.requiredApprovals()));
        }

        int total = allCards.size();
        int awaitingMe = (int) allCards.stream().filter(BoardCardView::awaitingUser).count();
        int blocked = (int) allCards.stream().filter(BoardCardView::paused).count();

        List<BoardCardView> filteredCards;
        if ("AWAITING_ME".equalsIgnoreCase(filter)) {
            filteredCards = allCards.stream().filter(BoardCardView::awaitingUser).toList();
        } else if ("BLOCKED".equalsIgnoreCase(filter)) {
            filteredCards = allCards.stream().filter(BoardCardView::paused).toList();
        } else {
            filteredCards = allCards;
        }

        List<String> standardStages = List.of("draft", "proposal", "approved", "deploy", "done");
        Map<String, String> stageLabels = Map.of(
                "draft", "Entwurf",
                "proposal", "Proposal",
                "approved", "Freigabe",
                "deploy", "Bereitstellung",
                "done", "Fertig");

        LinkedHashSet<String> stageOrder = new LinkedHashSet<>(standardStages);
        for (BoardCardView card : filteredCards) {
            stageOrder.add(card.currentStage());
        }

        List<BoardColumnView> columns = new ArrayList<>();
        for (String stageId : stageOrder) {
            List<BoardCardView> cardsInColumn = filteredCards.stream()
                    .filter(c -> c.currentStage().equalsIgnoreCase(stageId))
                    .toList();
            String label = stageLabels.getOrDefault(stageId, stageId.substring(0, 1).toUpperCase() + stageId.substring(1));
            columns.add(new BoardColumnView(stageId, label, cardsInColumn));
        }

        return new WorkflowBoardView(columns, new BoardCountsView(total, awaitingMe, blocked));
    }

    private WorkflowTemplate findTemplateEntity(String idOrKey) {
        if (idOrKey == null || idOrKey.isBlank()) {
            throw new NotFoundException("Template-ID oder Key darf nicht leer sein");
        }
        try {
            UUID uuid = UUID.fromString(idOrKey);
            var byId = templates.findById(uuid);
            if (byId.isPresent()) {
                return byId.get();
            }
        } catch (IllegalArgumentException ignored) {
        }
        return templates.findByTemplateKey(idOrKey)
                .orElseThrow(() -> new NotFoundException("Template nicht gefunden: " + idOrKey));
    }

    private TemplateView toTemplateView(WorkflowTemplate t) {
        return new TemplateView(
                t.getId(),
                t.getTemplateKey(),
                t.getName(),
                t.getVersion(),
                t.getDefinition(),
                t.getCreatedAt(),
                t.getUpdatedAt());
    }
}
