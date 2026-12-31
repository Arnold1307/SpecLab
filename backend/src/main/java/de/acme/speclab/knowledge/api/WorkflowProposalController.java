package de.acme.speclab.knowledge.api;

import de.acme.speclab.ai.*;
import de.acme.speclab.shared.WorkItemAccess;
import de.acme.speclab.knowledge.application.WorkflowProposalService;
import de.acme.speclab.persona.CurrentPersona;
import org.springframework.web.bind.annotation.*;

@RestController
public class WorkflowProposalController {
    private final de.acme.speclab.workshop.WorkshopDecisions workshop;
    private final WorkItemAccess workItemAccess;
    private final CurrentPersona persona;
    private final WorkflowProposalService proposals;
    public WorkflowProposalController(WorkItemAccess workItemAccess, CurrentPersona persona,
            WorkflowProposalService proposals, de.acme.speclab.workshop.WorkshopDecisions workshop) {
        this.workItemAccess = workItemAccess; this.persona = persona; this.proposals = proposals; this.workshop = workshop;
    }
    public record ModelRequest(ModelRef modelRef) {}
    @PostMapping("/api/workshops/{id}/grill-with-docs")
    public WorkflowProposalService.Result grill(@PathVariable java.util.UUID id,
        @RequestBody(required = false) ModelRequest request) {
        return runGrill(workshop.workItemKeyForSession(id), request);
    }
    @PostMapping("/api/work-items/{key}/knowledge-proposals")
    public WorkflowProposalService.Result generate(@PathVariable String key,
        @RequestBody(required = false) ModelRequest request) {
        return runGrill(key, request);
    }
    private WorkflowProposalService.Result runGrill(String key, ModelRequest request) {
        var who = persona.get();
        workItemAccess.require(key, new String[] {"PO", "BA", "RE", "DEV"});
        workItemAccess.requireTokenScope("workflow:trigger");
        return proposals.generate(key, who.id(), request == null ? null : request.modelRef());
    }
}
