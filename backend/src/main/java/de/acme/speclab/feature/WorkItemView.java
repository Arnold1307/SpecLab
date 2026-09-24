package de.acme.speclab.feature;

import de.acme.speclab.shared.Stage;
import java.time.Instant;
import java.util.UUID;

public record WorkItemView(UUID id, String key, String type, String category, String priority, String title,
                           String description, String changeName, Stage stage, String stageHint,
                           String ticketStatus, String origin, String createdBy, Instant createdAt, Instant updatedAt) {}
