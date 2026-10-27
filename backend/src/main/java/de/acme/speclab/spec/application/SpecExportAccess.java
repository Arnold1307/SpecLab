package de.acme.speclab.spec.application;

import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.shared.ApiClientContext;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.shared.ProjectMemberships;
import de.acme.speclab.shared.Role;
import de.acme.speclab.spec.domain.SpecStatus;
import de.acme.speclab.spec.domain.SpecVersion;
import de.acme.speclab.spec.infrastructure.SpecVersionRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

/**
 * Prüft den Lesezugriff auf Spec-Versionen für API-Token-Clients (Export und MCP).
 * Eine fremde oder nicht exportierbare Version erscheint als „nicht gefunden“, damit nichts über Inhalte verraten wird.
 */
@Service
public class SpecExportAccess {
    private static final String NOT_FOUND = "Diese Spec-Version gibt es nicht.";

    private final SpecVersionRepository versions;
    private final WorkItems workItems;
    private final Personas personas;
    private final ProjectMemberships memberships;

    public SpecExportAccess(SpecVersionRepository versions, WorkItems workItems, Personas personas, ProjectMemberships memberships) {
        this.versions = versions; this.workItems = workItems; this.personas = personas; this.memberships = memberships;
    }

    public SpecVersion check(UUID specVersionId, ApiClientContext client) {
        if (client == null || client.projectId() == null) {
            throw new AccessDeniedException("Der Export braucht ein API-Token mit Projekt.");
        }
        // Rolle vor dem Nachschlagen prüfen: ohne Rolle sieht man nicht, ob eine Version existiert.
        if (!exportingRole(client)) {
            throw new AccessDeniedException("Der Export ist nur für Entwicklung und QA erlaubt.");
        }
        SpecVersion v = versions.findById(specVersionId).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        if (!client.projectId().equals(workItems.getById(v.getWorkItemId()).projectId())) {
            throw new NotFoundException(NOT_FOUND);
        }
        if (!exportable(v)) {
            throw new NotFoundException(NOT_FOUND);
        }
        return v;
    }

    /**
     * Sitzungszugriff für die Oberfläche. Die Leseberechtigung auf die Work Item prüft der Aufrufer, wie beim
     * ZIP-Export. Hier zählt nur, dass die Version übergabefähig ist.
     */
    public SpecVersion checkSession(UUID specVersionId) {
        SpecVersion v = versions.findById(specVersionId).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        if (!exportable(v)) {
            throw new NotFoundException(NOT_FOUND);
        }
        return v;
    }

    /** Alle exportierbaren Versionen des Token-Projekts; leer, wenn der Ersteller keine Export-Rolle hat. */
    public List<SpecVersion> exportable(ApiClientContext client) {
        if (client == null || client.projectId() == null || !exportingRole(client)) {
            return List.of();
        }
        return workItems.findByProjectId(client.projectId()).stream()
                .flatMap(w -> versions.findByWorkItemIdOrderByVersionNoAsc(w.id()).stream())
                .filter(SpecExportAccess::exportable)
                .toList();
    }

    /** Freigegebene Versionen und Überarbeitungen ohne Ablehnung. Entwürfe, Prüfungen und abgelehnte Fassungen nie. */
    private static boolean exportable(SpecVersion v) {
        return v.getStatus() == SpecStatus.APPROVED
                || (v.getStatus() == SpecStatus.SUPERSEDED && !v.isChangesRequested());
    }

    /**
     * Die Rolle gilt bei jedem Zugriff: der Ersteller braucht die globale Rolle DEV oder QA und eine
     * Mitgliedschaft im Token-Projekt mit DEV- oder QA-Rolle. Verliert er eines davon, verliert das Token den Zugriff.
     */
    private boolean exportingRole(ApiClientContext client) {
        boolean globalRole = personas.find(client.creatorPersonaId())
                .map(PersonaView::role)
                .filter(r -> r == Role.DEV || r == Role.QA)
                .isPresent();
        return globalRole && memberships.canExportSpecs(client.projectId(), client.creatorPersonaId());
    }
}
