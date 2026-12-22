package de.acme.speclab.access.api;

import de.acme.speclab.access.WorkItemAccessService;
import de.acme.speclab.feature.StageLabels;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.Stage;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

/** Spaltennamen des Boards je Projekt. Lesen: jedes Projektmitglied. Ändern: PO, RE, Projektadmin. */
@RestController
@RequestMapping("/api/stage-labels")
class StageLabelController {
    private static final String[] RENAME_ROLES = {"RE", "PO", "PROJECT_ADMIN"};

    private final StageLabels labels;
    private final WorkItemAccessService access;

    StageLabelController(StageLabels labels, WorkItemAccessService access) {
        this.labels = labels;
        this.access = access;
    }

    record Column(String stage, String defaultLabel, String label) {}
    record RenameRequest(String stage, String label) {}

    @GetMapping
    List<Column> list(@RequestParam(required = false) UUID projectId) {
        UUID project = projectId != null ? projectId : WorkItemView.DEFAULT_PROJECT_ID;
        access.checkProject(project);
        Map<Stage, String> effective = labels.labelsFor(project);
        return StageLabels.BOARD_STAGES.stream()
                .map(s -> new Column(s.name(), StageLabels.DEFAULTS.get(s), effective.get(s)))
                .toList();
    }

    @PutMapping
    void rename(@RequestParam UUID projectId, @RequestBody RenameRequest r) {
        access.requireProject(projectId, RENAME_ROLES);
        Stage stage;
        try {
            stage = Stage.valueOf(r.stage());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new DomainRuleViolation("Unbekannte Phase.");
        }
        labels.rename(projectId, stage, r.label());
    }
}
