package de.acme.speclab.feature;

import java.util.List;
import java.util.UUID;

public interface WorkItems {
    WorkItemView get(String key);
    WorkItemView getById(UUID id);
    List<WorkItemView> all();
    List<TransitionView> transitions(UUID workItemId);
    void updateStageHint(UUID workItemId, String hint);
}
