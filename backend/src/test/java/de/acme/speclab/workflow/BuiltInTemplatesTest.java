package de.acme.speclab.workflow;

import de.acme.speclab.workflow.application.TemplateService;
import de.acme.speclab.workflow.domain.WorkflowStage;
import de.acme.speclab.workflow.domain.WorkflowTemplateDefinition;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BuiltInTemplatesTest {

    private final TemplateService templateService = new TemplateService("classpath:workflows/*.json");

    @Test
    void shouldLoadAllFourBuiltInTemplates() {
        var templates = templateService.loadBuiltIn();

        assertThat(templates).hasSize(4);
        Map<String, WorkflowTemplateDefinition> byId = templates.stream()
                .collect(Collectors.toMap(WorkflowTemplateDefinition::id, Function.identity()));

        assertThat(byId.keySet()).containsExactlyInAnyOrder(
                "standard-approval",
                "fast-track",
                "security-review",
                "urgent-hotfix");

        // 1. Standard Approval
        var standard = byId.get("standard-approval");
        assertThat(standard.name()).isEqualTo("Standard Approval");
        assertThat(standard.version()).isEqualTo("1.0");
        assertThat(standard.stages()).extracting(WorkflowStage::getId)
                .containsExactly("draft", "proposal", "approved", "deploy");

        var standardDraft = standard.stages().get(0);
        assertThat(standardDraft.getAutoTransitionOn()).containsExactly("SpecSubmitted");

        var standardProposal = standard.stages().get(1);
        // Q-1: Gate 1 wird von Reviewer und PO freigegeben (vorher lead-engineer = DEV).
        assertThat(standardProposal.getApprovers())
                .containsExactly("role:reviewer", "role:product-owner");
        assertThat(standardProposal.getRequiredApprovals()).isEqualTo(2);
        assertThat(standardProposal.getTimeout()).isEqualTo(172800L);
        assertThat(standardProposal.getTimeoutUnit()).isEqualTo("seconds");
        assertThat(standardProposal.isEscalateAfterTimeout()).isTrue();
        assertThat(standardProposal.getEscalateTo()).containsExactly("role:manager");

        // 2. Fast-Track
        var fastTrack = byId.get("fast-track");
        assertThat(fastTrack.name()).isEqualTo("Fast-Track Approval");
        assertThat(fastTrack.version()).isEqualTo("1.0");
        assertThat(fastTrack.stages()).extracting(WorkflowStage::getId)
                .containsExactly("draft", "approval", "deploy");

        var fastDraft = fastTrack.stages().get(0);
        assertThat(fastDraft.getAutoTransitionOn()).containsExactly("SpecSubmitted");

        var fastApproval = fastTrack.stages().get(1);
        assertThat(fastApproval.getApprovers()).containsExactly("role:lead-engineer");
        assertThat(fastApproval.getRequiredApprovals()).isEqualTo(1);
        assertThat(fastApproval.getTimeout()).isEqualTo(86400L);
        assertThat(fastApproval.getTimeoutUnit()).isEqualTo("seconds");

        // 3. Security Review
        var security = byId.get("security-review");
        assertThat(security.name()).isEqualTo("Security Review");
        assertThat(security.version()).isEqualTo("1.0");
        assertThat(security.stages()).extracting(WorkflowStage::getId)
                .containsExactly("draft", "proposal", "security-review", "approved", "deploy");

        var securityGate = security.stages().get(2);
        assertThat(securityGate.getApprovers()).contains("role:security-lead", "role:lead-engineer");
        assertThat(securityGate.getRequiredApprovals()).isEqualTo(1);
        assertThat(securityGate.getTimeout()).isEqualTo(259200L);
        assertThat(securityGate.getTimeoutUnit()).isEqualTo("seconds");
        assertThat(securityGate.isEscalateAfterTimeout()).isTrue();
        assertThat(securityGate.getEscalateTo()).containsExactly("role:manager");

        // 4. Urgent Hotfix
        var hotfix = byId.get("urgent-hotfix");
        assertThat(hotfix.name()).isEqualTo("Urgent Hotfix");
        assertThat(hotfix.version()).isEqualTo("1.0");
        assertThat(hotfix.stages()).extracting(WorkflowStage::getId)
                .containsExactly("draft", "approval", "deploy");

        var hotfixDraft = hotfix.stages().get(0);
        assertThat(hotfixDraft.getAutoTransitionOn()).containsExactly("IncidentCreated");

        var hotfixApproval = hotfix.stages().get(1);
        assertThat(hotfixApproval.getApprovers()).containsExactly("role:manager");
        assertThat(hotfixApproval.getRequiredApprovals()).isEqualTo(1);
        assertThat(hotfixApproval.getTimeout()).isEqualTo(7200L);
        assertThat(hotfixApproval.getTimeoutUnit()).isEqualTo("seconds");
        assertThat(hotfixApproval.isEscalateAfterTimeout()).isTrue();
        assertThat(hotfixApproval.getEscalateTo()).containsExactly("role:cto");
    }
}
