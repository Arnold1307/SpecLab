package de.acme.speclab.workflow.infrastructure;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.feature.infrastructure.WorkItemRepository;
import de.acme.speclab.workflow.domain.ApprovalDecision;
import de.acme.speclab.workflow.domain.WorkflowEvent;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowTemplate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// Die Fremdschluessel aus V4 verlangen echte Elternzeilen: work_item (per WorkItem.fromTicket),
// workflow_templates (per templateRepo.save) und persona (lena/tom aus db/fixtures/V2__seed.sql).
@DataJpaTest
@Import(TestcontainersConfig.class)
class WorkflowRepositoriesTest {

    @Autowired WorkflowTemplateRepository templateRepo;
    @Autowired WorkflowInstanceRepository instanceRepo;
    @Autowired ApprovalDecisionRepository approvalRepo;
    @Autowired WorkflowEventRepository eventRepo;
    @Autowired WorkItemRepository workItems;

    @Test
    void shouldSaveAndRetrieveWorkflowTemplate() {
        var template = new WorkflowTemplate(null, "test-template", "Test Template", "1.0",
                "{\"stages\":[]}", Instant.now(), Instant.now());

        var saved = templateRepo.save(template);
        assertThat(saved.getId()).isNotNull();

        var retrieved = templateRepo.findByTemplateKey("test-template");
        assertThat(retrieved).isPresent();
        assertThat(retrieved.get().getName()).isEqualTo("Test Template");
    }

    @Test
    void shouldListTemplatesNewestFirst() {
        templateRepo.save(newTemplate("order-older", Instant.parse("2026-01-01T10:00:00Z")));
        templateRepo.save(newTemplate("order-newer", Instant.parse("2026-02-01T10:00:00Z")));

        var keys = templateRepo.findByOrderByCreatedAtDesc().stream()
                .map(WorkflowTemplate::getTemplateKey).toList();
        assertThat(keys).containsSubsequence("order-newer", "order-older");
    }

    @Test
    void shouldSaveAndRetrieveWorkflowInstance() {
        var workItemId = newWorkItem("WF-TEST-1");
        var templateId = templateRepo.save(newTemplate("instance-by-item", Instant.now())).getId();
        var instance = new WorkflowInstance(null, workItemId, templateId, "draft",
                Instant.now(), Instant.now(), Instant.now());

        var saved = instanceRepo.save(instance);
        assertThat(saved.getId()).isNotNull();

        var retrieved = instanceRepo.findByWorkItemId(workItemId);
        assertThat(retrieved).isPresent();
        assertThat(retrieved.get().getCurrentStage()).isEqualTo("draft");
    }

    @Test
    void shouldFindInstancesByStageAndOrderByStageEntryTime() {
        var templateId = templateRepo.save(newTemplate("instance-by-stage", Instant.now())).getId();
        var older = instanceRepo.save(newInstance(templateId, "WF-TEST-2", "review",
                Instant.parse("2026-03-01T08:00:00Z")));
        var newer = instanceRepo.save(newInstance(templateId, "WF-TEST-3", "review",
                Instant.parse("2026-03-02T08:00:00Z")));
        instanceRepo.save(newInstance(templateId, "WF-TEST-4", "draft",
                Instant.parse("2026-03-01T09:00:00Z")));

        var inReview = instanceRepo.findByCurrentStageOrderByStageEnteredAtAsc("review");
        assertThat(inReview).extracting(WorkflowInstance::getId)
                .containsExactly(older.getId(), newer.getId());

        var inDraftOrReview = instanceRepo.findByCurrentStageIn(List.of("draft", "review"));
        assertThat(inDraftOrReview).extracting(WorkflowInstance::getId)
                .contains(older.getId(), newer.getId());
    }

    @Test
    void shouldFindApprovalsByWorkflowInstance() {
        var templateId = templateRepo.save(newTemplate("approvals-by-instance", Instant.now())).getId();
        var instance = instanceRepo.save(newInstance(templateId, "WF-TEST-5", "proposal", Instant.now()));

        approvalRepo.save(new ApprovalDecision(null, instance.getId(), "lena",
                ApprovalDecision.Decision.APPROVED, "Looks good", Instant.now(), Instant.now()));

        var retrieved = approvalRepo.findByWorkflowInstanceId(instance.getId());
        assertThat(retrieved).hasSize(1);
        assertThat(retrieved.get(0).getDecision()).isEqualTo(ApprovalDecision.Decision.APPROVED);
    }

    @Test
    void shouldFindApprovalsByPersonaNewestFirst() {
        var templateId = templateRepo.save(newTemplate("approvals-by-persona", Instant.now())).getId();
        var instance = instanceRepo.save(newInstance(templateId, "WF-TEST-6", "proposal", Instant.now()));

        approvalRepo.save(new ApprovalDecision(null, instance.getId(), "lena",
                ApprovalDecision.Decision.REJECTED, "Old", Instant.parse("2026-04-01T10:00:00Z"), Instant.now()));
        approvalRepo.save(new ApprovalDecision(null, instance.getId(), "lena",
                ApprovalDecision.Decision.APPROVED, "New", Instant.parse("2026-04-02T10:00:00Z"), Instant.now()));

        var decisions = approvalRepo.findByPersonaIdOrderByDecidedAtDesc("lena");
        assertThat(decisions).extracting(ApprovalDecision::getComment).containsExactly("New", "Old");
    }

    @Test
    void shouldCountApprovalsByDecision() {
        var templateId = templateRepo.save(newTemplate("count-approvals", Instant.now())).getId();
        var instance = instanceRepo.save(newInstance(templateId, "WF-TEST-7", "proposal", Instant.now()));

        approvalRepo.save(new ApprovalDecision(null, instance.getId(), "lena",
                ApprovalDecision.Decision.APPROVED, null, Instant.now(), Instant.now()));
        approvalRepo.save(new ApprovalDecision(null, instance.getId(), "tom",
                ApprovalDecision.Decision.APPROVED, null, Instant.now(), Instant.now()));
        approvalRepo.save(new ApprovalDecision(null, instance.getId(), "tom",
                ApprovalDecision.Decision.REJECTED, null, Instant.now(), Instant.now()));

        assertThat(approvalRepo.countByWorkflowInstanceIdAndDecision(
                instance.getId(), ApprovalDecision.Decision.APPROVED)).isEqualTo(2);
    }

    @Test
    void shouldFindEventsByInstanceAndTypeNewestFirst() {
        var templateId = templateRepo.save(newTemplate("events", Instant.now())).getId();
        var instance = instanceRepo.save(newInstance(templateId, "WF-TEST-8", "draft", Instant.now()));

        eventRepo.save(new WorkflowEvent(null, instance.getId(), "STAGE_CHANGED", "draft", "review",
                WorkflowEvent.TriggeredBy.USER, null, Instant.parse("2026-05-01T10:00:00Z")));
        eventRepo.save(new WorkflowEvent(null, instance.getId(), "STAGE_CHANGED", "review", "proposal",
                WorkflowEvent.TriggeredBy.EVENT, null, Instant.parse("2026-05-02T10:00:00Z")));

        var byInstance = eventRepo.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId());
        assertThat(byInstance).extracting(WorkflowEvent::getToStage).containsExactly("proposal", "review");

        var byType = eventRepo.findByEventTypeOrderByCreatedAtDesc("STAGE_CHANGED");
        assertThat(byType).extracting(WorkflowEvent::getToStage).containsSubsequence("proposal", "review");
    }

    private WorkflowTemplate newTemplate(String key, Instant createdAt) {
        return new WorkflowTemplate(null, key, "Template " + key, "1.0",
                "{\"stages\":[]}", createdAt, createdAt);
    }

    private WorkflowInstance newInstance(UUID templateId, String workItemKey, String stage, Instant enteredAt) {
        return new WorkflowInstance(null, newWorkItem(workItemKey), templateId, stage,
                enteredAt, enteredAt, enteredAt);
    }

    private UUID newWorkItem(String key) {
        WorkItem item = WorkItem.fromTicket(key, "Workflow test " + key, "", "FEATURE", "HIGH", "test", "lena");
        return workItems.save(item).getId();
    }
}
