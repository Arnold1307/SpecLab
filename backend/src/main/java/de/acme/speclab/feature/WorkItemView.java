package de.acme.speclab.feature;

import de.acme.speclab.shared.Stage;
import java.time.Instant;
import java.util.UUID;

public record WorkItemView(UUID id, UUID projectId, String key, String type, String category, String priority, String title,
                           String description, String changeName, Stage stage, String stageHint,
                           String ticketStatus, String origin, String createdBy, Instant createdAt, Instant updatedAt) {

    public static final UUID DEFAULT_PROJECT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    public WorkItemView(UUID id, String key, String type, String category, String priority, String title,
                        String description, String changeName, Stage stage, String stageHint,
                        String ticketStatus, String origin, String createdBy, Instant createdAt, Instant updatedAt) {
        this(id, DEFAULT_PROJECT_ID, key, type, category, priority, title, description, changeName, stage,
                stageHint, ticketStatus, origin, createdBy, createdAt, updatedAt);
    }
}
