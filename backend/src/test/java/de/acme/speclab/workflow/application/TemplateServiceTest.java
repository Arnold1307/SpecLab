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
        // Q-1: Gate 1 wird von Reviewer und PO freigegeben (vorher lead-engineer = DEV).
        assertThat(proposal.getApprovers()).containsExactly("role:reviewer", "role:product-owner");
        assertThat(proposal.getRequiredApprovals()).isEqualTo(2);
        assertThat(proposal.getTimeout()).isEqualTo(172800L);
        assertThat(proposal.getEscalateTo()).containsExactly("role:manager");
        assertThat(template.stages().getFirst().getTimeout()).isNull();
    }

    @Test
    void shouldReturnEmptyListWhenLocationExistsButHoldsNoTemplates() {
        var none = new TemplateService("classpath:workflow-fixtures-empty/*.json");

        assertThat(none.loadBuiltIn()).isEmpty();
    }

    @Test
    void shouldFailLoudlyWhenTemplateLocationIsMissing() {
        var missing = new TemplateService("classpath:no-workflows-here/*.json");

        assertThatThrownBy(missing::loadBuiltIn)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("no-workflows-here")
            .hasCauseInstanceOf(java.io.FileNotFoundException.class);
    }

    @Test
    void shouldRejectBuiltInTemplateThatFailsValidationAndNameTheFile() {
        var broken = new TemplateService("classpath:workflow-fixtures-invalid/*.json");

        assertThatThrownBy(broken::loadBuiltIn)
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessageContaining("duplicate-stage-id.json")
            .hasMessageContaining("draft")
            .hasCauseInstanceOf(DomainRuleViolation.class)
            .satisfies(e -> assertThat(e.getCause()).hasMessage("Duplicate stage id: draft"));
    }

    @Test
    void shouldRejectPositiveRequiredApprovalsWithoutApprovers() {
        assertThatThrownBy(() -> service.parse("""
            {"id": "t", "stages": [{"id": "proposal", "requiredApprovals": 2}]}
            """))
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessage("Stage 'proposal': requiredApprovals must be 0 when no approvers are listed");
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

    @ParameterizedTest
    @ValueSource(strings = {"approver", "requiredApproval", "timout", "stage"})
    void shouldRejectUnknownStageKeyAndNameIt(String key) {
        assertThatThrownBy(() -> service.parse("""
            {"id": "t", "stages": [{"id": "proposal", "%s": ["role:lead-engineer"]}]}
            """.formatted(key)))
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessageContaining("Unknown key '" + key + "'");
    }

    @Test
    void shouldRejectUnknownTemplateLevelKey() {
        assertThatThrownBy(() -> service.parse("""
            {"id": "t", "owner": "x", "stages": [{"id": "draft"}]}
            """))
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessageContaining("Unknown key 'owner'");
    }

    @Test
    void shouldRejectDuplicateStageIds() {
        assertThatThrownBy(() -> service.parse("""
            {"id": "t", "stages": [{"id": "draft"}, {"id": "review"}, {"id": "draft"}]}
            """))
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessageContaining("Duplicate stage id: draft");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void shouldRejectBlankStageId(String id) {
        assertThatThrownBy(() -> service.parse("{\"id\": \"t\", \"stages\": [{\"id\": \"%s\"}]}".formatted(id)))
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessageContaining("Stage id must not be blank");
    }

    @Test
    void shouldRejectStageWithoutId() {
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
            {"id": "t", "stages": [{"id": "proposal", "approvers": ["%s"], "requiredApprovals": 1}]}
            """.formatted(approver)))
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessageContaining("must match role:<name>");
    }

    @ParameterizedTest
    @ValueSource(strings = {"manager", "role:", "role:Manager"})
    void shouldRejectEscalateToNotInRoleFormat(String role) {
        assertThatThrownBy(() -> service.parse("""
            {"id": "t", "stages": [{"id": "proposal", "approvers": ["role:lead-engineer"],
              "requiredApprovals": 1, "escalateTo": ["%s"]}]}
            """.formatted(role)))
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessageContaining("escalateTo entry");
    }

    @Test
    void shouldAcceptRoleFormattedApprovers() {
        var template = service.parse("""
            {"id": "t", "stages": [{"id": "proposal", "approvers": ["role:lead-engineer", "role:cto2"],
              "requiredApprovals": 2}]}
            """);

        assertThat(template.stages().getFirst().getApprovers()).containsExactly("role:lead-engineer", "role:cto2");
    }

    @Test
    void shouldRejectRequiredApprovalsOmittedWhenApproversListed() {
        assertThatThrownBy(() -> service.parse("""
            {"id": "t", "stages": [{"id": "proposal", "approvers": ["role:a", "role:b"]}]}
            """))
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessageContaining("requiredApprovals must be >= 1 when approvers are listed");
    }

    @Test
    void shouldRejectRequiredApprovalsAboveDistinctApproverCount() {
        assertThatThrownBy(() -> service.parse("""
            {"id": "t", "stages": [{"id": "proposal", "approvers": ["role:a", "role:b"], "requiredApprovals": 3}]}
            """))
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessageContaining("must not exceed the number of distinct approvers (2)");
    }

    @Test
    void shouldRejectDuplicateApproverEvenWhenRequiredApprovalsWouldOtherwiseFit() {
        assertThatThrownBy(() -> service.parse("""
            {"id": "t", "stages": [{"id": "proposal", "approvers": ["role:a", "role:a"], "requiredApprovals": 2}]}
            """))
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessageContaining("duplicate approver 'role:a'");
    }

    @Test
    void shouldAcceptRequiredApprovalsWithinDistinctApproverRange() {
        var template = service.parse("""
            {"id": "t", "stages": [{"id": "proposal", "approvers": ["role:a", "role:b"], "requiredApprovals": 1}]}
            """);

        assertThat(template.stages().getFirst().getRequiredApprovals()).isEqualTo(1);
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

    @ParameterizedTest
    @ValueSource(strings = {"hours", "minutes", "days", "Seconds"})
    void shouldRejectTimeoutUnitOtherThanSecondsAndNameTheStage(String unit) {
        assertThatThrownBy(() -> service.parse("""
            {"id": "t", "stages": [{"id": "proposal", "timeout": 2, "timeoutUnit": "%s"}]}
            """.formatted(unit)))
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessageContaining("proposal")
            .hasMessageContaining("timeoutUnit");
    }

    @Test
    void shouldAcceptTimeoutUnitSecondsAndDefaultToSecondsWhenAbsent() {
        var explicit = service.parse("""
            {"id": "t", "stages": [{"id": "proposal", "timeout": 60, "timeoutUnit": "seconds"}]}
            """);
        var absent = service.parse("""
            {"id": "t", "stages": [{"id": "proposal", "timeout": 60}]}
            """);

        assertThat(explicit.stages().getFirst().getTimeoutUnit()).isEqualTo("seconds");
        assertThat(absent.stages().getFirst().getTimeoutUnit()).isNull();
    }

    @Test
    void shouldAcceptZeroRequiredApprovalsAndZeroTimeoutWithoutApprovers() {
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
