package de.acme.speclab.workflow.domain;

import java.util.UUID;

public record WorkflowStageChanged(UUID workflowInstanceId, String toStage) {}
