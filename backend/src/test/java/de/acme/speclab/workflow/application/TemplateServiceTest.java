package de.acme.speclab.workflow.application;

import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.workflow.domain.WorkflowTemplateDefinition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TemplateServiceTest {

    private final TemplateService service = new TemplateService("classpath:workflow-fixtures/*.json");

    @Test
    void shouldLoadValidTemplateFromClasspath() {
        var templates = service.loadBuiltIn();

        assertThat(templates).hasSize(1);
        var template = templates.getFirst();
        assertThat(template.id()).isEqualTo("standard-approval");
        assertThat(template.version()).isEqualTo("1.0");
        assertThat(template.stages()).extracting("id").containsExactly("draft", "proposal", "approved", "deploy");

        var proposal = template.stages().get(1);
        assertThat(proposal.getApprovers()).containsExactly("role:lead-engineer", "role:product-owner");
        assertThat(proposal.getRequiredApprovals()).isEqualTo(2);
        assertThat(proposal.getTimeout()).isEqualTo(172800L);
        assertThat(proposal.getEscalateTo()).containsExactly("role:manager");
        assertThat(template.stages().getFirst().getTimeout()).isNull();
    }

    @Test
    void shouldReturnEmptyListWhenNoBuiltInTemplatesExist() {
        var empty = new TemplateService("classpath:no-workflows-here/*.json");

        assertThat(empty.loadBuiltIn()).isEmpty();
    }

    @Test
    void shouldRejectBuiltInTemplateThatFailsValidationAndNameTheFile() {
        var broken = new TemplateService("classpath:workflow-fixtures-invalid/*.json");

        assertThatThrownBy(broken::loadBuiltIn)
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessageContaining("duplicate-stage-id.json")
            .hasMessageContaining("draft");
    }

    @Test
    void shouldParseValidJsonDocument() {
        WorkflowTemplateDefinition template = service.parse("""
            {"id": "fast-track", "name": "Fast-Track", "version": "1.0",
             "stages": [{"id": "approval", "approvers": ["role:lead-engineer"], "requiredApprovals": 1, "timeout": 86400}]}
            """);

        assertThat(template.stages().getFirst().getTimeout()).isEqualTo(86400L);
    }

    @Test
    void shouldRejectMalformedJson() {
        assertThatThrownBy(() -> service.parse("{ not json"))
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessageContaining("Invalid workflow template JSON");
    }

    @Test
    void shouldRejectDuplicateStageIds() {
        assertThatThrownBy(() -> service.parse("""
            {"id": "t", "stages": [{"id": "draft"}, {"id": "review"}, {"id": "draft"}]}
            """))
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessageContaining("Duplicate stage id: draft");
    }

    @Test
    void shouldRejectBlankStageId() {
        assertThatThrownBy(() -> service.parse("""
            {"id": "t", "stages": [{"name": "No id"}]}
            """))
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessageContaining("Stage id must not be blank");
    }

    @ParameterizedTest
    @ValueSource(strings = {"lead-engineer", "role:", "role:Lead Engineer", "user:alice", "role:-manager", "ROLE:manager"})
    void shouldRejectApproverNotInRoleFormat(String approver) {
        assertThatThrownBy(() -> service.parse("""
            {"id": "t", "stages": [{"id": "proposal", "approvers": ["%s"]}]}
            """.formatted(approver)))
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessageContaining("must match role:<name>");
    }

    @Test
    void shouldAcceptRoleFormattedApprovers() {
        var template = service.parse("""
            {"id": "t", "stages": [{"id": "proposal", "approvers": ["role:lead-engineer", "role:cto2"]}]}
            """);

        assertThat(template.stages().getFirst().getApprovers()).containsExactly("role:lead-engineer", "role:cto2");
    }

    @Test
    void shouldRejectNegativeRequiredApprovals() {
        assertThatThrownBy(() -> service.parse("""
            {"id": "t", "stages": [{"id": "proposal", "requiredApprovals": -1}]}
            """))
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessageContaining("requiredApprovals must be >= 0");
    }

    @Test
    void shouldRejectNegativeTimeout() {
        assertThatThrownBy(() -> service.parse("""
            {"id": "t", "stages": [{"id": "proposal", "timeout": -5}]}
            """))
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessageContaining("timeout must be >= 0");
    }

    @Test
    void shouldAcceptZeroRequiredApprovalsAndZeroTimeout() {
        var template = service.parse("""
            {"id": "t", "stages": [{"id": "draft", "requiredApprovals": 0, "timeout": 0}]}
            """);

        assertThat(template.stages().getFirst().getTimeout()).isZero();
    }

    @Test
    void shouldRejectTemplateWithoutStages() {
        assertThatThrownBy(() -> service.parse("""
            {"id": "t", "stages": []}
            """))
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessageContaining("at least one stage");

        assertThatThrownBy(() -> service.parse("""
            {"id": "t"}
            """))
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessageContaining("at least one stage");
    }
}
