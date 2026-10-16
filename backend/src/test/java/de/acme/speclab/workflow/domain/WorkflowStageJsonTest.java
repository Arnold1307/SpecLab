package de.acme.speclab.workflow.domain;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.exc.UnrecognizedPropertyException;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkflowStageJsonTest {

    // Same unknown-key policy as TemplateService.
    private final JsonMapper json = JsonMapper.builder()
        .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .build();

    @Test
    void shouldParseAllSpecFieldsOfAStage() {
        var stage = json.readValue("""
            {
              "id": "proposal",
              "name": "Proposal Review",
              "description": "Technical and product review",
              "approvers": ["role:lead-engineer", "role:product-owner"],
              "requiredApprovals": 2,
              "autoTransitionOn": ["ApprovedByAll"],
              "timeout": 172800,
              "timeoutUnit": "seconds",
              "notifications": ["email", "in-app"],
              "escalateAfterTimeout": true,
              "escalateTo": ["role:manager"],
              "syncJiraStatus": "To Do"
            }
            """, WorkflowStage.class);

        assertThat(stage.getId()).isEqualTo("proposal");
        assertThat(stage.getName()).isEqualTo("Proposal Review");
        assertThat(stage.getDescription()).isEqualTo("Technical and product review");
        assertThat(stage.getApprovers()).containsExactly("role:lead-engineer", "role:product-owner");
        assertThat(stage.getRequiredApprovals()).isEqualTo(2);
        assertThat(stage.getAutoTransitionOn()).containsExactly("ApprovedByAll");
        assertThat(stage.getTimeout()).isEqualTo(172800L);
        assertThat(stage.getTimeoutUnit()).isEqualTo("seconds");
        assertThat(stage.getNotifications()).containsExactly("email", "in-app");
        assertThat(stage.isEscalateAfterTimeout()).isTrue();
        assertThat(stage.getEscalateTo()).containsExactly("role:manager");
        assertThat(stage.getSyncJiraStatus()).isEqualTo("To Do");
    }

    @Test
    void shouldParseExplicitNullTimeoutAsAbsentTimeout() {
        var stage = json.readValue("""
            {"id": "deploy", "name": "Deploy", "timeout": null}
            """, WorkflowStage.class);

        assertThat(stage.getTimeout()).isNull();
    }

    @Test
    void shouldRejectTypoedKeyInsteadOfSilentlyDroppingIt() {
        assertThatThrownBy(() -> json.readValue("""
            {"id": "proposal", "name": "Proposal", "approver": ["role:lead-engineer"]}
            """, WorkflowStage.class))
            .isInstanceOf(UnrecognizedPropertyException.class)
            .satisfies(e -> assertThat(((UnrecognizedPropertyException) e).getPropertyName()).isEqualTo("approver"));
    }
}
