package de.acme.speclab.spec.api;

import de.acme.speclab.integration.RepoFile;
import de.acme.speclab.shared.ApiClientContext;
import de.acme.speclab.shared.WorkItemAccess;
import de.acme.speclab.spec.application.SpecComparison;
import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.shared.SseSupport;
import de.acme.speclab.spec.application.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import java.util.List;
import java.util.UUID;

@RestController
class SpecController {
    public record ModelRequest(de.acme.speclab.ai.ModelRef modelRef) {}
    private final de.acme.speclab.ai.ModelChoices modelChoices;
    private final SpecService specs;
    private final SpecGenerationService generation;
    private final CurrentPersona persona;
    private final SseSupport sse;
    private final WorkItemAccess access;
    private final TicketPlanService tickets;
    private final TicketCreationService ticketCreation;
    private final FactorySpecExportService factorySpec;

    SpecController(SpecService specs, SpecGenerationService generation, CurrentPersona persona, SseSupport sse,
                   WorkItemAccess access,
                   de.acme.speclab.ai.ModelChoices modelChoices,
                   TicketPlanService tickets, TicketCreationService ticketCreation,
                   FactorySpecExportService factorySpec) {
        this.specs = specs; this.generation = generation; this.persona = persona; this.sse = sse; this.access = access;
        this.modelChoices = modelChoices; this.tickets = tickets;
        this.ticketCreation = ticketCreation; this.factorySpec = factorySpec;
    }

    record TicketConfirmRequest(boolean confirm) {}

    @GetMapping("/api/specs/{vid}/ticket-plan") TicketPlan ticketPlan(@PathVariable UUID vid) { read(vid); return tickets.preview(vid); }

    @PostMapping("/api/specs/{vid}/tickets")
    List<PlanItem> createTickets(@PathVariable UUID vid, @RequestBody TicketConfirmRequest r) {
        ticketAccess(vid);
        return ticketCreation.confirm(vid, r.confirm());
    }

    @PostMapping("/api/work-items/{key}/spec")
    SseEmitter generate(@PathVariable String key, @RequestBody(required = false) ModelRequest request) {
        access.require(key, "BA", "RE", "PO");
        access.requireTokenScope("spec:write");
        PersonaView who = persona.get();
        if (request != null && request.modelRef() != null)
            modelChoices.choose(who.id(), de.acme.speclab.ai.LlmPurpose.SPEC_GENERATE, request.modelRef());
        return sse.run(status -> generation.generate(key, who, status));
    }

    @GetMapping("/api/work-items/{key}/spec") SpecView current(@PathVariable String key) { access.read(key); access.requireTokenScope("spec:read"); return specs.current(key); }
    @GetMapping("/api/specs/{vid}") SpecView get(@PathVariable UUID vid) { read(vid); return specs.get(vid); }

    @PostMapping("/api/specs/{vid}/scenarios")
    SpecView addScenario(@PathVariable UUID vid, @Valid @RequestBody Dtos.ScenarioRequest r) {
        write(vid);
        return specs.addScenario(vid, new ScenarioInput(r.requirementId(), r.title().trim(), r.given().trim(), r.when().trim(), r.then().trim()));
    }

    @PutMapping("/api/specs/{vid}/scenarios/{sid}")
    SpecView updateScenario(@PathVariable UUID vid, @PathVariable UUID sid, @Valid @RequestBody Dtos.ScenarioRequest r) {
        write(vid);
        return specs.updateScenario(vid, sid, new ScenarioInput(r.requirementId(), r.title().trim(), r.given().trim(), r.when().trim(), r.then().trim()));
    }

    @DeleteMapping("/api/specs/{vid}/scenarios/{sid}")
    SpecView deleteScenario(@PathVariable UUID vid, @PathVariable UUID sid) { write(vid); return specs.deleteScenario(vid, sid); }

    @PostMapping("/api/specs/{vid}/tasks")
    SpecView addTask(@PathVariable UUID vid, @Valid @RequestBody Dtos.TaskRequest r) { write(vid); return specs.addTask(vid, r.text().trim()); }

    @PutMapping("/api/specs/{vid}/tasks/{tid}")
    SpecView updateTask(@PathVariable UUID vid, @PathVariable UUID tid, @Valid @RequestBody Dtos.TaskRequest r) {
        write(vid);
        return specs.updateTask(vid, tid, r.text().trim(), r.done());
    }

    @PutMapping("/api/specs/{vid}/requirements/{rid}/dependencies")
    SpecView setDependencies(@PathVariable UUID vid, @PathVariable UUID rid, @Valid @RequestBody Dtos.DependencyRequest r) {
        write(vid);
        return specs.setDependencies(vid, rid, r.dependsOn());
    }

    @DeleteMapping("/api/specs/{vid}/tasks/{tid}")
    SpecView deleteTask(@PathVariable UUID vid, @PathVariable UUID tid) { write(vid); return specs.deleteTask(vid, tid); }

    @GetMapping("/api/specs/{vid}/files") List<RepoFile> files(@PathVariable UUID vid) { read(vid); return specs.files(vid); }
    @GetMapping("/api/specs/{vid}/compare/{otherVid}") SpecComparison compare(@PathVariable UUID vid, @PathVariable UUID otherVid) { read(vid); read(otherVid); return specs.compare(vid, otherVid); }
    @GetMapping("/api/specs/{vid}/quality") QualityReport quality(@PathVariable UUID vid) { read(vid); return specs.quality(vid); }

    @PostMapping("/api/specs/{vid}/submit")
    SpecView submit(@PathVariable UUID vid, @RequestBody Dtos.SubmitRequest r) {
        write(vid);
        return specs.submit(vid, r.confirmWarnings(), r.overrideReason(), persona.get());
    }

    @GetMapping("/api/specs/{vid}/handoff")
    SpecHandoff handoff(@PathVariable UUID vid) {
        read(vid);
        SpecView spec = specs.get(vid);
        requireApproved(spec);
        return new SpecHandoff(vid, spec.versionNo(), spec.workItemKey(), specs.renderedMarkdown(vid), specs.files(vid));
    }

    /**
     * Übergabepaket factory-spec/v1 für die Oberfläche (Sitzung). Lesezugriff wie beim ZIP-Export.
     * API-Token nutzen den Export unter /api/export/specs/{vid}/factory-spec mit Scope spec:export.
     */
    @GetMapping("/api/specs/{vid}/factory-spec")
    ResponseEntity<?> factorySpec(@PathVariable UUID vid) {
        if (ApiClientContext.current().isPresent()) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "API-Token nutzen /api/export/specs/{vid}/factory-spec.");
        }
        read(vid);
        return FactorySpecResponses.of(vid, factorySpec.exportForSession(vid, persona.get().id()));
    }

    @GetMapping("/api/specs/{vid}/export")
    ResponseEntity<byte[]> export(@PathVariable UUID vid) throws IOException {
        read(vid);
        SpecView spec = specs.get(vid);
        requireApproved(spec);
        access.requireTokenScope("spec:export");
        String safeKey = spec.workItemKey().replaceAll("[^A-Za-z0-9._-]", "-");
        String filename = "spec-" + safeKey + "-v" + spec.versionNo() + ".zip";
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (RepoFile file : specs.files(vid)) {
                String path = file.path().replace('\\', '/');
                if (path.startsWith("/") || java.util.Arrays.asList(path.split("/")).contains("..")) continue;
                zip.putNextEntry(new ZipEntry(path));
                zip.write(file.content().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(bytes.toByteArray());
    }

    private void read(UUID vid) {
        access.require(specs.summary(vid).workItemId(), "VIEWER", "BA", "RE", "DEV", "QA", "PO", "PROJECT_ADMIN");
        access.requireTokenScope("spec:read");
    }

    private void write(UUID vid) {
        access.require(specs.summary(vid).workItemId(), "BA", "RE", "PO", "PROJECT_ADMIN");
        access.requireTokenScope("spec:write");
    }

    private void ticketAccess(UUID vid) {
        access.require(specs.summary(vid).workItemId(), "DEV", "PROJECT_ADMIN");
        access.requireTokenScope("spec:write");
    }

    private static void requireApproved(SpecView spec) {
        if (!"APPROVED".equals(spec.status()) && !"ARCHIVED".equals(spec.status()))
            throw new org.springframework.security.access.AccessDeniedException("Nur freigegebene Specs können exportiert werden.");
    }
}
