package de.acme.speclab.knowledge.api;

import de.acme.speclab.knowledge.application.KnowledgeInputException;
import de.acme.speclab.knowledge.application.KnowledgeService;
import de.acme.speclab.knowledge.domain.KnowledgeKind;
import de.acme.speclab.knowledge.domain.KnowledgeSource;
import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.project.ProjectAccess;
import de.acme.speclab.project.ProjectRole;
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
    private static final Set<ProjectRole> CURATORS = EnumSet.of(ProjectRole.RE, ProjectRole.PO, ProjectRole.PROJECT_ADMIN);

    private final KnowledgeService knowledge;
    private final ProjectAccess projectAccess;
    private final CurrentPersona currentPersona;

    public KnowledgeController(KnowledgeService knowledge, ProjectAccess projectAccess, CurrentPersona currentPersona) {
        this.knowledge = knowledge;
        this.projectAccess = projectAccess;
        this.currentPersona = currentPersona;
    }

    public record KnowledgeView(UUID id, String title, KnowledgeKind kind, String fileName, int sizeChars,
                                String createdBy, Instant createdAt) {
        public static KnowledgeView of(KnowledgeSource s) {
            return new KnowledgeView(s.getId(), s.getTitle(), s.getKind(), s.getFileName(), s.getSizeChars(),
                    s.getCreatedBy(), s.getCreatedAt());
        }
    }

    public record KnowledgeDetailView(UUID id, String title, KnowledgeKind kind, String fileName, int sizeChars,
                                      String createdBy, Instant createdAt, String content) {
        public static KnowledgeDetailView of(KnowledgeSource s) {
            return new KnowledgeDetailView(s.getId(), s.getTitle(), s.getKind(), s.getFileName(), s.getSizeChars(),
                    s.getCreatedBy(), s.getCreatedAt(), s.getContent());
        }
    }

    public record TextRequest(String title, String content) {}

    @GetMapping
    public List<KnowledgeView> list(@PathVariable UUID projectId, Authentication auth) {
        requireRead(projectId, auth);
        return knowledge.list(projectId).stream().map(KnowledgeView::of).toList();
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

    @GetMapping("/{id}")
    public KnowledgeDetailView get(@PathVariable UUID projectId, @PathVariable UUID id, Authentication auth) {
        requireRead(projectId, auth);
        return KnowledgeDetailView.of(knowledge.get(projectId, id));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public KnowledgeView addText(@PathVariable UUID projectId, @RequestBody TextRequest req, Authentication auth) {
        String personaId = requireCurate(projectId, auth);
        return KnowledgeView.of(knowledge.addText(projectId, req.title(), req.content(), personaId));
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public KnowledgeView upload(@PathVariable UUID projectId, @RequestParam("file") MultipartFile file,
                                Authentication auth) throws IOException {
        String personaId = requireCurate(projectId, auth);
        return KnowledgeView.of(knowledge.addFile(projectId, file.getOriginalFilename(), file.getBytes(), personaId));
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

    /** Nicht-Mitglieder sehen das Projekt nicht (404), damit Projektnamen nicht aufzählbar sind. */
    private void requireRead(UUID projectId, Authentication auth) {
        projectAccess.checkAccess(projectId, currentPersona.get().id(), isOrgAdmin(auth));
    }

    private String requireCurate(UUID projectId, Authentication auth) {
        String personaId = currentPersona.get().id();
        boolean admin = isOrgAdmin(auth);
        projectAccess.checkAccess(projectId, personaId, admin);
        boolean allowed = CURATORS.stream().anyMatch(role -> projectAccess.hasRole(projectId, personaId, role, admin));
        if (!allowed) {
            throw new AccessDeniedException("Wissensquellen darf nur ein Requirements Engineer, Product Owner oder Projekt-Admin ändern.");
        }
        return personaId;
    }

    private boolean isOrgAdmin(Authentication auth) {
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
