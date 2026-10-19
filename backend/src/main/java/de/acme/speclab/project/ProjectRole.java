package de.acme.speclab.project;

public enum ProjectRole {
    RE,
    BA,
    DEV,
    QA,
    PO,
    VIEWER,
    PROJECT_ADMIN;

    public static ProjectRole fromString(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return ProjectRole.valueOf(value.trim().toUpperCase());
    }
}
