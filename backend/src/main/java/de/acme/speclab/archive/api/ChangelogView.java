package de.acme.speclab.archive.api;

import de.acme.speclab.archive.domain.ChangelogEntry;
import de.acme.speclab.persona.PersonaView;
import java.time.LocalDateTime;
import java.util.UUID;

public record ChangelogView(
    UUID id,
    String entryType,
    String entryTypeLabel,
    String title,
    String description,
    PersonaView changedBy,
    LocalDateTime changedAt
) {
    public static ChangelogView from(ChangelogEntry entry) {
        var by = entry.getChangedBy();
        return new ChangelogView(
            entry.getId(),
            entry.getEntryType().name(),
            entry.getEntryType().label,
            entry.getTitle(),
            entry.getDescription(),
            by != null ? new PersonaView(by.getId(), by.getName(), by.getRole(), by.getAvatarColor()) : null,
            entry.getChangedAt()
        );
    }
}
