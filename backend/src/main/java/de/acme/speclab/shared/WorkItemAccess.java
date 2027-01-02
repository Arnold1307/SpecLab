package de.acme.speclab.shared;

import de.acme.speclab.feature.WorkItemView;
import java.util.UUID;

/** Authorization boundary for work item and project scoped API operations. */
public interface WorkItemAccess {
    WorkItemView read(String key);
    WorkItemView read(UUID id);
    WorkItemView require(String key, String... roles);
    WorkItemView require(UUID id, String... roles);
    void checkProject(UUID projectId);
    void requireProject(UUID projectId, String... roles);
    void requireTokenScope(String scope);

    /** Nur für API-Tokens: Das Projekt muss das des Tokens sein (sonst 404) und der Scope vergeben (sonst 403). */
    void checkToken(UUID projectId, String scope);

    /** Mitarbeit im Projekt: jede Projektrolle außer VIEWER. */
    default WorkItemView contribute(String key) { return require(key, contributors()); }
    default WorkItemView contribute(UUID id) { return require(id, contributors()); }

    private static String[] contributors() {
        return new String[] {"PROJECT_ADMIN", "PO", "BA", "RE", "DEV", "QA", "REVIEWER"};
    }
}
