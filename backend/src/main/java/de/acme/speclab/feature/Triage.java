package de.acme.speclab.feature;

import de.acme.speclab.persona.PersonaView;
import java.util.UUID;

/** Öffentliche Schnittstelle des Posteingangs (Triage) für andere Module. */
public interface Triage {
    WorkItemView intake(String title, String type, String priority, String description, PersonaView who, UUID projectId);
    void accept(String key, String personaId);
    void decline(String key, String reason, String personaId);
    void duplicate(String key, String ofKey, String personaId);
}
