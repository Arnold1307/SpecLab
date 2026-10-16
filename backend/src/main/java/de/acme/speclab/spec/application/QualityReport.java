package de.acme.speclab.spec.application;

import java.util.List;
import java.util.UUID;

public record QualityReport(String overall, List<Check> checks) {
    public record Check(String code, String label, String level, String reason, UUID anchorId) {}
}
