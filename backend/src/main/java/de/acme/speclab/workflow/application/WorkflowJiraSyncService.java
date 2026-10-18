package de.acme.speclab.workflow.application;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.integration.TicketSystem;
import de.acme.speclab.shared.NotFoundException;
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
import org.springframework.transaction.annotation.Transactional;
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

    public static final String EVENT_JIRA_SYNC_FAILED = "JIRA_SYNC_FAILED";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    public WorkflowJiraSyncService(
            TicketSystem ticketSystem,
            WorkItems workItems,
            WorkflowInstanceRepository instanceRepository,
            WorkflowTemplateRepository templateRepository,
            TemplateService templateService,
            WorkflowService workflowService,
            WorkflowEventRepository events) {
        this.ticketSystem = ticketSystem;
        this.workItems = workItems;
        this.instanceRepository = instanceRepository;
        this.templateRepository = templateRepository;
        this.templateService = templateService;
        this.workflowService = workflowService;
        this.events = events;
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

        WorkItemView workItem;
        try {
            workItem = workItems.get(ticketKey);
        } catch (NotFoundException e) {
            log.warn("Cannot sync from JIRA: WorkItem {} not found", ticketKey);
            return false;
        }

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

        Optional<WorkflowStage> matchingStage = stages.stream()
                .filter(s -> s.getSyncJiraStatus() != null && s.getSyncJiraStatus().equalsIgnoreCase(newJiraStatus.trim()))
                .findFirst();

        if (matchingStage.isEmpty()) {
            log.debug("No stage found in template {} matching JIRA status '{}'", template.getTemplateKey(), newJiraStatus);
            return false;
        }

        String targetStageId = matchingStage.get().getId();
        if (targetStageId.equals(instance.getCurrentStage())) {
            log.debug("Instance {} already in target stage {}", instance.getId(), targetStageId);
            return false;
        }

        log.info("Transitioning instance {} for ticket {} from {} to {} due to JIRA status '{}'",
                instance.getId(), ticketKey, instance.getCurrentStage(), targetStageId, newJiraStatus);

        workflowService.transitionStage(instance.getId(), targetStageId, TriggeredBy.EVENT, false);
        return true;
    }
}
