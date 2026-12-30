package de.acme.speclab.shared.events;
import de.acme.speclab.shared.Stage;
import java.util.UUID;
public record StageChanged(UUID workItemId, String key, Stage from, Stage to, String personaId) {}
