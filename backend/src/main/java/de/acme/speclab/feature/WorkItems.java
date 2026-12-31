package de.acme.speclab.feature;

import de.acme.speclab.persona.PersonaView;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface WorkItems {
    WorkItemView get(String key);
    /** Non-throwing lookup: a missing key is a normal answer for inbound sync, not an exception. */
    boolean exists(String key);
    WorkItemView getById(UUID id);
    WorkItemView createFromIdea(String ideaRef, String title, String description, String createdBy, UUID projectId);
    /** Legt ein Ticket im Tracker an und sofort als Feature (Phase Entwurf) im Projekt. */
    WorkItemView create(String title, String type, String priority, String description, PersonaView who, UUID projectId);
    List<WorkItemView> all();
    List<WorkItemView> findByProjectId(UUID projectId);
    List<TransitionView> transitions(UUID workItemId);
    void updateStageHint(UUID workItemId, String hint);
    /** Tickets, die gerade im Posteingang (Triage) liegen. Das Team-Board blendet sie aus. */
    Set<UUID> triageOpenIds();
}
