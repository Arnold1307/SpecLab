package de.acme.speclab.audit.application;

public record ComplianceGap(
        String code,
        String message,
        String severity
) {}
