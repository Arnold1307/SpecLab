package de.acme.speclab.integration.api;

import de.acme.speclab.integration.KnowledgeBaseService;
import de.acme.speclab.integration.KnowledgeEntry;
import de.acme.speclab.integration.RepoDocument;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Dokumente des Repositorys und ihre Übernahme in die Wissensbasis. Schreiben nur für Admins (SecurityConfig). */
@RestController
@RequestMapping("/api/knowledge/documents")
public class KnowledgeController {
    private final KnowledgeBaseService knowledge;

    public KnowledgeController(KnowledgeBaseService knowledge) {
        this.knowledge = knowledge;
    }

    public record ImportRequest(List<String> paths) {}

    @GetMapping
    public List<KnowledgeEntry> list() {
        return knowledge.list();
    }

    @GetMapping("/content")
    public RepoDocument content(@RequestParam String path) {
        return knowledge.read(path)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Dokument nicht gefunden"));
    }

    @PostMapping("/import")
    public List<KnowledgeEntry> importDocuments(@RequestBody ImportRequest body) {
        if (body == null || body.paths() == null || body.paths().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Keine Dokumente ausgewählt");
        }
        return knowledge.importDocuments(body.paths());
    }
}
