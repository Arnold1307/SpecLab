package de.acme.speclab.workflow.application;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.integration.TicketSystem;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.workflow.domain.WorkflowEvent;
import de.acme.speclab.workflow.domain.WorkflowEvent.TriggeredBy;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowStage;
import de.acme.speclab.workflow.domain.WorkflowTemplate;
import de.acme.speclab.workflow.domain.WorkflowTemplateDefinition;
import de.acme.speclab.workflow.infrastructure.WorkflowEventRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@Transactional
public class WorkflowJiraSyncService {
    private static final Logger log = LoggerFactory.getLogger(WorkflowJiraSyncService.class);

    private final TicketSystem ticketSystem;
    private final WorkItems workItems;
    private final WorkflowInstanceRepository instanceRepository;
    private final WorkflowTemplateRepository templateRepository;
    private final TemplateService templateService;
    private final WorkflowService workflowService;
    private final WorkflowEventRepository events;
    private final TransactionTemplate ownTransaction;

    public static final String EVENT_JIRA_SYNC_FAILED = "JIRA_SYNC_FAILED";
    public static final String EVENT_JIRA_DIVERGENCE = "JIRA_DIVERGENCE";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    public WorkflowJiraSyncService(
            TicketSystem ticketSystem,
            WorkItems workItems,
            WorkflowInstanceRepository instanceRepository,
            WorkflowTemplateRepository templateRepository,
            TemplateService templateService,
            WorkflowService workflowService,
            WorkflowEventRepository events,
            PlatformTransactionManager transactionManager) {
        this.ticketSystem = ticketSystem;
        this.workItems = workItems;
        this.instanceRepository = instanceRepository;
        this.templateRepository = templateRepository;
        this.templateService = templateService;
        this.workflowService = workflowService;
        this.events = events;
        this.ownTransaction = new TransactionTemplate(transactionManager);
        this.ownTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * Synchronizes a stage change from the SpecLab workflow to the external ticket system (e.g. JIRA).
     */
    public void syncToJira(WorkflowInstance instance, String toStageId) {
        WorkflowTemplate template = templateRepository.findById(instance.getTemplateId()).orElse(null);
        if (template == null) {
            log.warn("Cannot sync to JIRA: Template {} not found", instance.getTemplateId());
            return;
        }

        WorkflowTemplateDefinition def = templateService.parse(template.getDefinition());
        List<WorkflowStage> stages = def.stages() != null ? def.stages() : List.of();
        Optional<WorkflowStage> stageOpt = stages.stream()
                .filter(s -> s.getId().equals(toStageId))
                .findFirst();

        if (stageOpt.isEmpty()) {
            return;
        }

        WorkflowStage stage = stageOpt.get();
        if (stage.getSyncJiraStatus() != null && !stage.getSyncJiraStatus().isBlank()) {
            WorkItemView workItem = workItems.getById(instance.getWorkItemId());
            if (workItem != null && workItem.key() != null) {
                try {
                    ticketSystem.updateStatus(workItem.key(), stage.getSyncJiraStatus());
                    log.info("Synced JIRA ticket {} status to '{}' for stage {}",
                            workItem.key(), stage.getSyncJiraStatus(), toStageId);
                } catch (Exception e) {
                    log.error("Failed to sync JIRA status for ticket {}: {}", workItem.key(), e.getMessage(), e);
                    events.save(new WorkflowEvent(null, instance.getId(), EVENT_JIRA_SYNC_FAILED, null, toStageId,
                        TriggeredBy.EVENT, failureDetails(workItem.key(), stage.getSyncJiraStatus(), e), Instant.now()));
                }
            }
        }
    }

    private void recordDivergence(WorkflowInstance instance, String ticketKey, String jiraStatus, List<String> candidates) {
        // Inbound polls re-read recent changes, so the same divergence would repeat every poll. Record it once.
        if (events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId()).stream()
                .filter(e -> EVENT_JIRA_DIVERGENCE.equals(e.getEventType()))
                .findFirst()
                .map(e -> sameDivergence(e.getDetails(), jiraStatus, instance.getCurrentStage()))
                .orElse(false)) {
            return;
        }
        events.save(new WorkflowEvent(null, instance.getId(), EVENT_JIRA_DIVERGENCE, instance.getCurrentStage(), null,
            TriggeredBy.EVENT, JSON.writeValueAsString(Map.of("ticketKey", ticketKey, "jiraStatus", jiraStatus,
                "currentStage", String.valueOf(instance.getCurrentStage()), "candidateStages", candidates)),
            Instant.now()));
    }

    private static boolean sameDivergence(String details, String jiraStatus, String currentStage) {
        try {
            var node = JSON.readTree(details);
            return jiraStatus.equals(node.path("jiraStatus").asString())
                && String.valueOf(currentStage).equals(node.path("currentStage").asString());
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static int stageIndex(List<WorkflowStage> stages, String stageId) {
        for (int i = 0; i < stages.size(); i++) {
            if (stages.get(i).getId().equals(stageId)) return i;
        }
        return -1;
    }

    private static String failureDetails(String ticketKey, String targetStatus, Exception e) {
        String error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        return JSON.writeValueAsString(Map.of("ticketKey", ticketKey, "targetStatus", targetStatus, "error", error));
    }

    /**
     * Synchronizes an incoming status update from JIRA into the SpecLab workflow engine.
     * Finds the corresponding stage that configures `syncJiraStatus` matching the incoming status.
     */
    public boolean syncFromJira(String ticketKey, String newJiraStatus) {
        if (ticketKey == null || newJiraStatus == null) return false;

        // Checked before loading: a thrown NotFoundException would mark this transaction rollback-only and
        // fail the whole poll, even though it is caught here.
        if (!workItems.exists(ticketKey)) {
            log.warn("Cannot sync from JIRA: WorkItem {} not found", ticketKey);
            return false;
        }
        WorkItemView workItem = workItems.get(ticketKey);

        WorkflowInstance instance = instanceRepository.findByWorkItemId(workItem.id()).orElse(null);
        if (instance == null) {
            log.warn("Cannot sync from JIRA: WorkflowInstance for {} not found", ticketKey);
            return false;
        }

        WorkflowTemplate template = templateRepository.findById(instance.getTemplateId()).orElse(null);
        if (template == null) {
            log.warn("Cannot sync from JIRA: Template {} not found", instance.getTemplateId());
            return false;
        }

        WorkflowTemplateDefinition def = templateService.parse(template.getDefinition());
        List<WorkflowStage> stages = def.stages() != null ? def.stages() : List.of();

        List<String> candidates = stages.stream()
                .filter(s -> s.getSyncJiraStatus() != null && s.getSyncJiraStatus().equalsIgnoreCase(newJiraStatus.trim()))
                .map(WorkflowStage::getId)
                .toList();

        // Forward-only: no match, or several stages behind one Jira status, is recorded and never guessed.
        if (candidates.contains(instance.getCurrentStage())) {
            log.debug("Instance {} already in a stage matching JIRA status '{}'", instance.getId(), newJiraStatus);
            return false;
        }
        if (candidates.size() != 1) {
            log.info("Divergence for ticket {}: JIRA status '{}' matches {} stages", ticketKey, newJiraStatus, candidates.size());
            recordDivergence(instance, ticketKey, newJiraStatus, candidates);
            return false;
        }

        String targetStageId = candidates.get(0);
        // Forward-only: the engine checks forward jumps, but a backward target would pass it silently.
        if (stageIndex(stages, targetStageId) < stageIndex(stages, instance.getCurrentStage())) {
            log.info("Ticket {}: JIRA status '{}' points backward to {}, not applied", ticketKey, newJiraStatus, targetStageId);
            recordDivergence(instance, ticketKey, newJiraStatus, candidates);
            return false;
        }

        log.info("Transitioning instance {} for ticket {} from {} to {} due to JIRA status '{}'",
                instance.getId(), ticketKey, instance.getCurrentStage(), targetStageId, newJiraStatus);

        try {
            // Own transaction: a refused jump marks only this one rollback-only, so the poll keeps going and the
            // divergence below is committed with the caller.
            ownTransaction.executeWithoutResult(s ->
                workflowService.transitionStage(instance.getId(), targetStageId, TriggeredBy.EVENT, false));
        } catch (DomainRuleViolation e) {
            // The engine's gates decide, not the inbound poll: the refusal is recorded so it stays visible.
            log.info("Jira status '{}' for ticket {} rejected by workflow: {}", newJiraStatus, ticketKey, e.getMessage());
            recordDivergence(instance, ticketKey, newJiraStatus, List.of(targetStageId));
            return false;
        }
        return true;
    }
}
