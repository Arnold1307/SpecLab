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
    public record Request(ModelRef modelRef, LlmPurpose purpose) {}
    @PostMapping("/api/workshops/{id}/grill-with-docs")
    public WorkflowProposalService.Result grill(@PathVariable java.util.UUID id,
        @RequestBody(required = false) ModelRequest request) {
        return generate(workshop.workItemKeyForSession(id), new Request(request == null ? null : request.modelRef(), LlmPurpose.GRILL));
    }
    @PostMapping("/api/work-items/{key}/retro")
    public WorkflowProposalService.Result retro(@PathVariable String key,
        @RequestBody(required = false) ModelRequest request) {
        return generate(key, new Request(request == null ? null : request.modelRef(), LlmPurpose.RETRO));
    }
    @PostMapping("/api/work-items/{key}/knowledge-proposals")
    public WorkflowProposalService.Result generate(@PathVariable String key, @RequestBody Request request) {
        String[] roles = request.purpose() == LlmPurpose.RETRO
            ? new String[] {"PO", "BA", "RE", "DEV", "QA"}
            : new String[] {"PO", "BA", "RE", "DEV"};
        var who = persona.get();
        workItemAccess.require(key, roles);
        workItemAccess.requireTokenScope("workflow:trigger");
        return proposals.generate(key, who.id(), request.purpose(), request.modelRef());
    }
}
