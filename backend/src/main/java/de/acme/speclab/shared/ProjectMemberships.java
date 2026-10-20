package de.acme.speclab.shared;

import java.util.UUID;

/** Projektmitgliedschaft für Lesezugriffe von außen. Die Projekt-Schicht implementiert es; andere Module kennen nur diese Sicht. */
public interface ProjectMemberships {
    /** Der Mensch ist im Projekt mit DEV- oder QA-Rolle eingetragen. */
    boolean canExportSpecs(UUID projectId, String personaId);
}
