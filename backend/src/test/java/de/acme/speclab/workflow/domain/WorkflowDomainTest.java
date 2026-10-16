package de.acme.speclab.workflow.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class WorkflowDomainTest {

    @Test
    void shouldCreateWorkflowTemplateWithValidJson() {
        var templateJson = """
            {
              "id": "standard-approval",
              "name": "Standard Approval",
              "stages": [
                {"id": "draft", "name": "Draft", "approvers": [], "autoTransitionOn": ["SpecGrilled"]},
                {"id": "proposal", "name": "Proposal", "approvers": ["role:lead-engineer"], "requiredApprovals": 1}
              ]
            }
            """;

        var template = new WorkflowTemplate(
            UUID.randomUUID(),
            "standard-approval",
            "Standard Approval",
            "1.0",
            templateJson,
            Instant.now(),
            Instant.now()
        );

        assertThat(template.getId()).isNotNull();
        assertThat(template.getTemplateKey()).isEqualTo("standard-approval");
    }

    @Test
    void shouldCreateWorkflowInstanceWithStages() {
        var instance = new WorkflowInstance(
            UUID.randomUUID(),
            UUID.randomUUID(), // work item ID
            UUID.randomUUID(), // template ID
            "draft",
            Instant.now(),
            Instant.now(),
            Instant.now()
        );

        assertThat(instance.getCurrentStage()).isEqualTo("draft");
    }

    @Test
    void shouldCreateApprovalDecision() {
        var approval = new ApprovalDecision(
            UUID.randomUUID(),
            UUID.randomUUID(), // workflow instance ID
            "dana-lead",       // persona ID
            ApprovalDecision.Decision.APPROVED,
            "Looks good",
            Instant.now(),
            Instant.now()
        );

        assertThat(approval.getDecision()).isEqualTo(ApprovalDecision.Decision.APPROVED);
        assertThat(approval.getComment()).isEqualTo("Looks good");
    }
}
