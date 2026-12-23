package de.acme.speclab.subissue.api;

import de.acme.speclab.access.WorkItemAccessService;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.subissue.application.SubIssueService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** Teilaufgaben eines Tickets. Lesen wie jedes Ticket; anlegen und zuordnen alle außer VIEWER. */
@RestController
@RequestMapping("/api/sub-issues")
class SubIssueController {
    private static final String[] WRITE_ROLES = {"RE", "PO", "BA", "DEV", "QA", "REVIEWER", "PROJECT_ADMIN"};

    private final SubIssueService subIssues;
    private final WorkItems items;
    private final WorkItemAccessService access;
    private final CurrentPersona persona;

    SubIssueController(SubIssueService subIssues, WorkItems items, WorkItemAccessService access, CurrentPersona persona) {
        this.subIssues = subIssues;
        this.items = items;
        this.access = access;
        this.persona = persona;
    }

    record CreateRequest(
            @NotBlank(message = "Bitte einen Titel angeben.") @Size(max = 200, message = "Höchstens 200 Zeichen.") String title,
            @NotBlank @Pattern(regexp = "Story|Task|Bug|Epic", message = "Unbekannter Typ.") String type,
            @NotBlank @Pattern(regexp = "HIGH|MEDIUM|LOW", message = "Unbekannte Priorität.") String priority,
            @Size(max = 4000, message = "Höchstens 4000 Zeichen.") String description) {}
    record AttachRequest(String parentKey) {}

    @GetMapping("/{key}")
    SubIssueService.View view(@PathVariable String key) {
        return subIssues.view(access.read(key));
    }

    @PostMapping("/{key}")
    @ResponseStatus(HttpStatus.CREATED)
    SubIssueService.Item create(@PathVariable String key, @Valid @RequestBody CreateRequest r) {
        WorkItemView parent = access.require(key, WRITE_ROLES);
        return subIssues.createChild(parent, r.title().trim(), r.type(), r.priority(),
                r.description() == null ? "" : r.description().trim(), persona.get());
    }

    @PutMapping("/{key}/parent")
    void attach(@PathVariable String key, @RequestBody AttachRequest r) {
        WorkItemView child = access.require(key, WRITE_ROLES);
        WorkItemView parent = r.parentKey() == null || r.parentKey().isBlank() ? null : access.read(r.parentKey());
        subIssues.attach(child, parent);
    }
}
