package de.acme.speclab.knowledge.api;

import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.knowledge.application.KnowledgeInputException;
import de.acme.speclab.knowledge.application.KnowledgeService;
import de.acme.speclab.knowledge.domain.KnowledgeKind;
import de.acme.speclab.knowledge.domain.KnowledgeSource;
import de.acme.speclab.knowledge.domain.KnowledgeStatus;
import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.project.ProjectAccess;
import de.acme.speclab.project.ProjectRole;
import de.acme.speclab.shared.WorkItemAccess;
import java.io.IOException;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/projects/{projectId}/knowledge")
public class KnowledgeController {

    /** Rollen, die Wissensquellen anlegen und löschen dürfen (Org-Admins dürfen immer). */
    private static final Set<ProjectRole> CURATORS = EnumSet.of(
            ProjectRole.RE, ProjectRole.BA, ProjectRole.PO, ProjectRole.PROJECT_ADMIN
    );

    private final KnowledgeService knowledge;
    private final ProjectAccess projectAccess;
    private final CurrentPersona currentPersona;

    private final WorkItems workItems;
    private final WorkItemAccess access;

    public KnowledgeController(KnowledgeService knowledge, ProjectAccess projectAccess, CurrentPersona currentPersona,
                               WorkItems workItems, WorkItemAccess access) {
        this.access = access;
        this.workItems = workItems;
        this.knowledge = knowledge;
        this.projectAccess = projectAccess;
        this.currentPersona = currentPersona;
    }

    public record KnowledgeView(UUID id, String title, KnowledgeKind kind, KnowledgeStatus status,
                                String fileName, int sizeChars, String createdBy, Instant createdAt,
                                UUID originRetroId, String originWorkItemKey) {
        public static KnowledgeView of(KnowledgeSource s, String originWorkItemKey) {
            return new KnowledgeView(s.getId(), s.getTitle(), s.getKind(), s.getStatus(),
                    s.getFileName(), s.getSizeChars(), s.getCreatedBy(), s.getCreatedAt(),
                    s.getOriginRetroId(), originWorkItemKey);
        }
    }

    public record KnowledgeDetailView(UUID id, String title, KnowledgeKind kind, KnowledgeStatus status,
                                      String fileName, int sizeChars, String createdBy, Instant createdAt,
                                      String content, UUID originWorkItemId, UUID originSpecVersionId,
                                      UUID originReleaseId, String originMergeRequest, String originCommitSha) {
        public static KnowledgeDetailView of(KnowledgeSource s) {
            return new KnowledgeDetailView(s.getId(), s.getTitle(), s.getKind(), s.getStatus(),
                    s.getFileName(), s.getSizeChars(), s.getCreatedBy(), s.getCreatedAt(),
                    s.getContent(), s.getOriginWorkItemId(), s.getOriginSpecVersionId(),
                    s.getOriginReleaseId(), s.getOriginMergeRequest(), s.getOriginCommitSha());
        }
    }

    public record TextRequest(String title, String content) {}

    public record CreateProposalRequest(String title, KnowledgeKind kind, String content,
                                        UUID originWorkItemId, UUID originSpecVersionId) {}

    public record AcceptProposalRequest(String title, String content) {}

    @GetMapping
    public List<KnowledgeView> list(@PathVariable UUID projectId, Authentication auth) {
        requireRead(projectId, auth);
        return knowledge.list(projectId).stream().map(this::view).toList();
    }

    /** Versionssicht für PO und BA: gemergte Specs mit Ticket, Release, Merge Request und Commit. */
    @GetMapping("/specs")
    public List<ReleasedSpecView> releasedSpecs(@PathVariable UUID projectId, Authentication auth) {
        requireRead(projectId, auth);
        return knowledge.releasedSpecs(projectId).stream().map(ReleasedSpecView::of).toList();
    }

    public record ReleasedSpecView(UUID id, String title, UUID workItemId, UUID specVersionId, UUID releaseId,
                                   String mergeRequest, String commitSha, Instant createdAt) {
        public static ReleasedSpecView of(KnowledgeSource s) {
            return new ReleasedSpecView(s.getId(), s.getTitle(), s.getOriginWorkItemId(), s.getOriginSpecVersionId(),
                    s.getOriginReleaseId(), s.getOriginMergeRequest(), s.getOriginCommitSha(), s.getCreatedAt());
        }
    }

    /** Eingangsliste für Vorschläge (z. B. aus Werkstatt, Retro oder von Nutzern). */
    @GetMapping("/proposals")
    public List<KnowledgeDetailView> listProposals(@PathVariable UUID projectId, Authentication auth) {
        requireRead(projectId, auth);
        return knowledge.listProposals(projectId).stream().map(KnowledgeDetailView::of).toList();
    }

    @PostMapping("/proposals")
    @ResponseStatus(HttpStatus.CREATED)
    public KnowledgeDetailView createProposal(@PathVariable UUID projectId,
                                              @RequestBody CreateProposalRequest req,
                                              Authentication auth) {
        requireRead(projectId, auth);
        String personaId = currentPersona.get().id();
        KnowledgeSource proposal = knowledge.propose(
                projectId, req.title(), req.kind(), req.content(), personaId,
                req.originWorkItemId(), req.originSpecVersionId()
        );
        return KnowledgeDetailView.of(proposal);
    }

    /** Vorschlag annehmen (Rollenprüfung gemäß Abschnitt 6.5). */
    @PostMapping("/proposals/{id}/accept")
    public KnowledgeView acceptProposal(@PathVariable UUID projectId,
                                        @PathVariable UUID id,
                                        @RequestBody(required = false) AcceptProposalRequest req,
                                        Authentication auth) {
        KnowledgeSource proposal = knowledge.get(projectId, id);
        requireCanManageProposal(projectId, proposal.getKind(), auth);
        KnowledgeSource accepted = knowledge.acceptProposal(
                projectId, id,
                req != null ? req.title() : null,
                req != null ? req.content() : null
        );
        return view(accepted);
    }

    /** Vorschlag ablehnen und verwerfen. */
    @DeleteMapping("/proposals/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void rejectProposal(@PathVariable UUID projectId,
                               @PathVariable UUID id,
                               Authentication auth) {
        KnowledgeSource proposal = knowledge.get(projectId, id);
        requireCanManageProposal(projectId, proposal.getKind(), auth);
        knowledge.rejectProposal(projectId, id);
    }

    @GetMapping("/{id}")
    public KnowledgeDetailView get(@PathVariable UUID projectId, @PathVariable UUID id, Authentication auth) {
        requireRead(projectId, auth);
        return KnowledgeDetailView.of(knowledge.get(projectId, id));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public KnowledgeView addText(@PathVariable UUID projectId, @RequestBody TextRequest req, Authentication auth) {
        String personaId = requireCurate(projectId, auth);
        return view(knowledge.addText(projectId, req.title(), req.content(), personaId));
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public KnowledgeView upload(@PathVariable UUID projectId, @RequestParam("file") MultipartFile file,
                                Authentication auth) throws IOException {
        String personaId = requireCurate(projectId, auth);
        return view(knowledge.addFile(projectId, file.getOriginalFilename(), file.getBytes(), personaId));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID projectId, @PathVariable UUID id, Authentication auth) {
        requireCurate(projectId, auth);
        knowledge.delete(projectId, id);
    }

    @ExceptionHandler(KnowledgeInputException.class)
    ProblemDetail invalidInput(KnowledgeInputException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    private KnowledgeView view(KnowledgeSource s) {
        String key = null;
        if (s.getOriginWorkItemId() != null) {
            try {
                key = workItems.getById(s.getOriginWorkItemId()).key();
            } catch (NotFoundException e) {
                key = null;
            }
        }
        return KnowledgeView.of(s, key);
    }

    /** Nicht-Mitglieder sehen das Projekt nicht (404), damit Projektnamen nicht aufzählbar sind. */
    private void requireRead(UUID projectId, Authentication auth) {
        access.checkToken(projectId, "project:read");
        projectAccess.checkAccess(projectId, currentPersona.get().id(), isOrgAdmin(auth));
    }

    /**
     * Berechtigungsprüfung für Annahme/Ablehnung von Vorschlägen gemäß Abschnitt 6.5:
     * - PO, BA, RE, PROJECT_ADMIN (und Org-Admin): dürfen alle Arten annehmen/ablehnen.
     * - DEV: darf ausschließlich STANDARD und DECISION annehmen/ablehnen.
     * - Andere (QA, VIEWER): keine Berechtigung (403).
     */
    private void requireCanManageProposal(UUID projectId, KnowledgeKind kind, Authentication auth) {
        String personaId = currentPersona.get().id();
        boolean admin = isOrgAdmin(auth);
        projectAccess.checkAccess(projectId, personaId, admin);

        if (admin) {
            return;
        }

        boolean isCurator = CURATORS.stream().anyMatch(role -> projectAccess.hasRole(projectId, personaId, role, false));
        if (isCurator) {
            return;
        }

        boolean isDev = projectAccess.hasRole(projectId, personaId, ProjectRole.DEV, false);
        if (isDev && (kind == KnowledgeKind.STANDARD || kind == KnowledgeKind.DECISION)) {
            return;
        }

        throw new AccessDeniedException("Keine Berechtigung zum Verwalten dieses Wissensvorschlags.");
    }

    private String requireCurate(UUID projectId, Authentication auth) {
        String personaId = currentPersona.get().id();
        boolean admin = isOrgAdmin(auth);
        projectAccess.checkAccess(projectId, personaId, admin);
        boolean allowed = CURATORS.stream().anyMatch(role -> projectAccess.hasRole(projectId, personaId, role, admin));
        if (!allowed) {
            throw new AccessDeniedException("Wissensquellen darf nur ein Requirements Engineer, Business Analyst, Product Owner oder Projekt-Admin ändern.");
        }
        return personaId;
    }

    private boolean isOrgAdmin(Authentication auth) {
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
