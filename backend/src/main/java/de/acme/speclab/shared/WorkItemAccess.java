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
}
