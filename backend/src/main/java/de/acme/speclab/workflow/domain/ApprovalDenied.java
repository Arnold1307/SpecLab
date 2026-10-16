package de.acme.speclab.workflow.domain;

import java.util.UUID;

public record ApprovalDenied(UUID workflowInstanceId, String personaId) {}
