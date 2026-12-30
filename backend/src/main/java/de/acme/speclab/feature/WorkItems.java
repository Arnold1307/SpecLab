package de.acme.speclab.feature;

import java.util.List;
import java.util.UUID;

public interface WorkItems {
    WorkItemView get(String key);
    /** Non-throwing lookup: a missing key is a normal answer for inbound sync, not an exception. */
    boolean exists(String key);
    WorkItemView getById(UUID id);
    WorkItemView createFromIdea(String ideaRef, String title, String description,
                                String creatorPersonaId, UUID projectId);
    List<WorkItemView> all();
    List<WorkItemView> findByProjectId(UUID projectId);
    List<TransitionView> transitions(UUID workItemId);
    void updateStageHint(UUID workItemId, String hint);
}
