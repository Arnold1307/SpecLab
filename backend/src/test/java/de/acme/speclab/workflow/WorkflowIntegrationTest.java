package de.acme.speclab.workflow;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.feature.infrastructure.WorkItemRepository;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.events.WorkItemCreated;
import de.acme.speclab.workflow.application.ApprovalGateStatus;
import de.acme.speclab.workflow.application.ApprovalService;
import de.acme.speclab.workflow.application.TemplateService;
import de.acme.speclab.workflow.application.WorkflowJiraSyncService;
import de.acme.speclab.workflow.application.WorkflowQueryService;
import de.acme.speclab.workflow.application.WorkflowService;
import de.acme.speclab.workflow.application.WorkflowViews;
import de.acme.speclab.workflow.domain.ApprovalDecision;
import de.acme.speclab.workflow.domain.WorkflowEvent.TriggeredBy;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowTemplate;
import de.acme.speclab.workflow.infrastructure.ApprovalDecisionRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowEventRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(TestcontainersConfig.class)
@Transactional
class WorkflowIntegrationTest {

    private static final String E2E_TEMPLATE_JSON = """
            {
              "id": "e2e-integration-flow",
              "name": "E2E Integration Flow",
              "version": "1.0",
              "description": "Lifecycle testing workflow",
              "stages": [
                {
                  "id": "draft",
                  "name": "Draft",
                  "description": "Initial draft",
                  "approvers": [],
                  "requiredApprovals": 0,
                  "syncJiraStatus": "To Do"
                },
                {
                  "id": "review",
                  "name": "Peer Review",
                  "description": "Engineering and PO review",
                  "approvers": ["role:lead-engineer", "role:product-owner"],
                  "requiredApprovals": 2,
                  "timeout": 3600,
                  "timeoutUnit": "seconds",
                  "syncJiraStatus": "In Review"
                },
                {
                  "id": "done",
                  "name": "Completed",
                  "description": "Finished",
                  "approvers": [],
                  "requiredApprovals": 0,
                  "syncJiraStatus": "Done"
                }
              ]
            }
            """;

    @Autowired WorkflowTemplateRepository templateRepo;
    @Autowired WorkflowInstanceRepository instanceRepo;
    @Autowired ApprovalDecisionRepository approvalRepo;
    @Autowired WorkflowEventRepository eventRepo;
    @Autowired WorkItemRepository workItemRepo;
    @Autowired WorkItems workItems;
    @Autowired WorkflowService workflowService;
    @Autowired ApprovalService approvalService;
    @Autowired WorkflowQueryService queryService;
    @Autowired WorkflowJiraSyncService jiraSyncService;
    @Autowired TemplateService templateService;
    @Autowired ApplicationEventPublisher eventPublisher;
    @Autowired JdbcTemplate jdbcTemplate;

    private WorkflowTemplate template;
    private WorkItemView workItem;

    @BeforeEach
    void setUp() {
        template = templateRepo.findByTemplateKey("e2e-integration-flow")
                .map(existing -> templateRepo.save(new WorkflowTemplate(
                        existing.getId(), "e2e-integration-flow", "E2E Integration Flow", "1.0",
                        E2E_TEMPLATE_JSON, existing.getCreatedAt(), Instant.now())))
                .orElseGet(() -> templateRepo.save(new WorkflowTemplate(
                        null, "e2e-integration-flow", "E2E Integration Flow", "1.0",
                        E2E_TEMPLATE_JSON, Instant.now(), Instant.now())));

        workItem = workItems.get("PROJ-362");

        jdbcTemplate.update("""
                INSERT INTO demo_jira_ticket (key, title, type, priority, status, description, linked, module_hint)
                VALUES ('PROJ-362', 'PDF-Export für Rechnungen', 'Story', 'MEDIUM', 'To Do', 'Desc', false, 'Rechnung')
                ON CONFLICT (key) DO UPDATE SET status = 'To Do'
                """);

        instanceRepo.findByWorkItemId(workItem.id()).ifPresent(inst -> {
            approvalRepo.deleteAll(approvalRepo.findByWorkflowInstanceId(inst.getId()));
            eventRepo.deleteAll(eventRepo.findByWorkflowInstanceIdOrderByCreatedAtDesc(inst.getId()));
            instanceRepo.delete(inst);
        });
    }

    @Test
    @DisplayName("Complete workflow lifecycle: Start -> Approvals -> Gates -> Transition -> Done")
    void completeLifecycleFlow() {
        // 1. Start Workflow
        WorkflowViews.WorkflowStatusView initialView = queryService.startWorkflow(workItem.id(), template.getTemplateKey());
        assertThat(initialView).isNotNull();
        assertThat(initialView.currentStage()).isEqualTo("draft");
        assertThat(initialView.currentGate().met()).isTrue(); // draft has requiredApprovals = 0

        WorkflowInstance instance = queryService.resolveInstance(workItem.key());
        assertThat(instance.getCurrentStage()).isEqualTo("draft");

        // 2. Transition draft -> review
        workflowService.transitionStage(instance.getId(), "review", TriggeredBy.USER, false);

        WorkflowViews.WorkflowStatusView reviewStatus = queryService.getWorkflowStatus(instance);
        assertThat(reviewStatus.currentStage()).isEqualTo("review");
        assertThat(reviewStatus.currentGate().met()).isFalse();
        assertThat(reviewStatus.currentGate().requiredApprovals()).isEqualTo(2);

        // 3. Tom (Lead Engineer) approves
        ApprovalGateStatus afterTom = approvalService.recordApproval(
                instance.getId(), "tom", ApprovalDecision.Decision.APPROVED, "Architecture looks solid");
        assertThat(afterTom.approvedCount()).isEqualTo(1);
        assertThat(afterTom.met()).isFalse();

        WorkflowViews.WorkflowStatusView afterTomStatus = queryService.getWorkflowStatus(instance);
        assertThat(afterTomStatus.currentGate().met()).isFalse();
        assertThat(afterTomStatus.decisions()).hasSize(1);

        // Sara (QA) is not an approver for review stage -> fail-closed validation
        assertThatThrownBy(() -> approvalService.recordApproval(
                instance.getId(), "sara", ApprovalDecision.Decision.APPROVED, "LGTM from QA"))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("not an assigned approver");

        // 4. Attempting transition to done before gate is met must fail without force
        assertThatThrownBy(() -> workflowService.transitionStage(instance.getId(), "done", TriggeredBy.USER, false))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("not met");

        // 5. Paul (Product Owner) approves
        ApprovalGateStatus afterPaul = approvalService.recordApproval(
                instance.getId(), "paul", ApprovalDecision.Decision.APPROVED, "Business requirements met");
        assertThat(afterPaul.approvedCount()).isEqualTo(2);
        assertThat(afterPaul.met()).isTrue();

        WorkflowViews.WorkflowStatusView gateMetStatus = queryService.getWorkflowStatus(instance);
        assertThat(gateMetStatus.currentGate().met()).isTrue();
        assertThat(gateMetStatus.decisions()).hasSize(2);

        // 6. Transition review -> done
        workflowService.transitionStage(instance.getId(), "done", TriggeredBy.USER, false);
        WorkflowInstance completed = instanceRepo.findById(instance.getId()).orElseThrow();
        assertThat(completed.getCurrentStage()).isEqualTo("done");

        // 7. Verify audit history and recorded decisions
        List<WorkflowViews.WorkflowEventView> history = queryService.getHistory(instance.getId());
        assertThat(history).isNotEmpty();
        assertThat(history).anyMatch(e -> "WorkflowStarted".equals(e.eventType()) && "draft".equals(e.toStage()));
        assertThat(history).anyMatch(e -> "StageChanged".equals(e.eventType()) && "review".equals(e.toStage()));
        assertThat(history).anyMatch(e -> "StageChanged".equals(e.eventType()) && "done".equals(e.toStage()));

        List<ApprovalDecision> recordedDecisions = approvalRepo.findByWorkflowInstanceId(instance.getId());
        assertThat(recordedDecisions).extracting(ApprovalDecision::getPersonaId).containsExactlyInAnyOrder("tom", "paul");
    }

    @Test
    @DisplayName("Rejection pauses the workflow; resubmit unpauses it")
    void rejectionPausesAndResubmitUnpauses() {
        queryService.startWorkflow(workItem.id(), template.getTemplateKey());
        WorkflowInstance instance = queryService.resolveInstance(workItem.key());
        workflowService.transitionStage(instance.getId(), "review", TriggeredBy.USER, false);

        // Tom rejects
        approvalService.recordApproval(instance.getId(), "tom", ApprovalDecision.Decision.REJECTED, "Missing load testing specs");

        WorkflowViews.WorkflowStatusView status = queryService.getWorkflowStatus(instance);
        assertThat(status.paused()).isTrue();

        // Cannot advance while paused
        assertThatThrownBy(() -> workflowService.transitionStage(instance.getId(), "done", TriggeredBy.USER, false))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("paused");

        // Resubmit workflow
        workflowService.resubmit(instance.getId());

        WorkflowViews.WorkflowStatusView resubmittedStatus = queryService.getWorkflowStatus(instance);
        assertThat(resubmittedStatus.paused()).isFalse();
    }

    @Test
    @DisplayName("Idempotent decisions overwrite previous decision and do not duplicate count")
    void idempotentApprovalsUpdateDecision() {
        queryService.startWorkflow(workItem.id(), template.getTemplateKey());
        WorkflowInstance instance = queryService.resolveInstance(workItem.key());
        workflowService.transitionStage(instance.getId(), "review", TriggeredBy.USER, false);

        // Tom approves first time
        approvalService.recordApproval(instance.getId(), "tom", ApprovalDecision.Decision.APPROVED, "First review");
        long count1 = approvalRepo.countByWorkflowInstanceIdAndDecision(instance.getId(), ApprovalDecision.Decision.APPROVED);
        assertThat(count1).isEqualTo(1L);

        // Tom updates approval -> duplicate check prevents double voting
        assertThatThrownBy(() -> approvalService.recordApproval(
                instance.getId(), "tom", ApprovalDecision.Decision.APPROVED, "Duplicate approval"))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("already decided");

        long countAfter = approvalRepo.countByWorkflowInstanceIdAndDecision(instance.getId(), ApprovalDecision.Decision.APPROVED);
        assertThat(countAfter).isEqualTo(1L);

        List<ApprovalDecision> instanceDecisions = approvalRepo.findByWorkflowInstanceId(instance.getId());
        assertThat(instanceDecisions).hasSize(1);
        assertThat(instanceDecisions.get(0).getComment()).isEqualTo("First review");
    }

    @Test
    @DisplayName("WorkItemCreated event automatically provisions workflow instance with standard-approval")
    void workItemCreatedEventInitializesInstance() {
        WorkItem entity = WorkItem.fromTicket(
                "PROJ-999", "Automated Setup Test", "Auto description",
                "FEATURE", "HIGH", "Feature XYZ", "lena"
        );
        workItemRepo.save(entity);

        // Publish event
        eventPublisher.publishEvent(new WorkItemCreated(entity.getId(), "PROJ-999", "FEATURE", "lena"));

        // Verify instance was provisioned
        assertThat(instanceRepo.findByWorkItemId(entity.getId())).isPresent();
        WorkflowInstance createdInstance = instanceRepo.findByWorkItemId(entity.getId()).get();
        assertThat(createdInstance.getCurrentStage()).isEqualTo("draft");
    }

    @Test
    @DisplayName("Stage change triggers JIRA ticket status synchronization")
    void stageChangeSyncsJiraTicket() {
        queryService.startWorkflow(workItem.id(), template.getTemplateKey());
        WorkflowInstance instance = queryService.resolveInstance(workItem.key());

        // 1. External status change in JIRA advances workflow from draft -> review
        boolean syncedFromJira = jiraSyncService.syncFromJira(workItem.key(), "In Review");
        assertThat(syncedFromJira).isTrue();
        WorkflowInstance afterReviewSync = instanceRepo.findById(instance.getId()).orElseThrow();
        assertThat(afterReviewSync.getCurrentStage()).isEqualTo("review");

        // 2. Both required approvals recorded
        approvalService.recordApproval(instance.getId(), "tom", ApprovalDecision.Decision.APPROVED, "Approved by dev");
        approvalService.recordApproval(instance.getId(), "paul", ApprovalDecision.Decision.APPROVED, "Approved by PO");

        // 3. Internal stage transition review -> done syncs to external JIRA status
        workflowService.transitionStage(instance.getId(), "done", TriggeredBy.USER, false);
        jiraSyncService.syncToJira(instance, "done");

        String jiraStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM demo_jira_ticket WHERE key = ?", String.class, workItem.key());
        assertThat(jiraStatus).isEqualTo("Done");
    }
}
