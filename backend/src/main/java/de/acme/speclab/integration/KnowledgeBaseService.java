package de.acme.speclab.integration;

import de.acme.speclab.integration.infrastructure.RepoMarkdownReader;
import de.acme.speclab.shared.DomainRuleViolation;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Übernimmt Markdown-Dokumente aus dem Repository in die Wissensbasis (CodeWiki). */
@Service
public class KnowledgeBaseService {
    /** Branch der Wissensbasis, auf dem auch die Suche für Fragen an den Code sucht. */
    static final String BRANCH = "dev";

    private final RepoMarkdownReader reader;
    private final CodeWiki wiki;

    public KnowledgeBaseService(RepoMarkdownReader reader, CodeWiki wiki) {
        this.reader = reader;
        this.wiki = wiki;
    }

    public List<KnowledgeEntry> list() {
        return reader.readAll().stream().map(this::entryFor).toList();
    }

    public Optional<RepoDocument> read(String path) {
        return reader.readAll().stream().filter(doc -> doc.path().equals(path)).findFirst();
    }

    /** Alle angegebenen Pfade oder keiner: ein unbekannter Pfad bricht den ganzen Import ab. */
    @Transactional
    public List<KnowledgeEntry> importDocuments(List<String> paths) {
        Map<String, RepoDocument> available = reader.readAll().stream()
                .collect(Collectors.toMap(RepoDocument::path, Function.identity()));
        List<RepoDocument> selected = new ArrayList<>();
        for (String path : new LinkedHashSet<>(paths)) {
            RepoDocument doc = available.get(path);
            if (doc == null) throw new DomainRuleViolation("Dokument nicht im Repository gefunden: " + path);
            selected.add(doc);
        }
        Instant now = Instant.now();
        for (RepoDocument doc : selected) {
            wiki.upsert(new WikiPage(doc.path(), BRANCH, doc.title(), doc.contentMd(), doc.contentHash(), now));
        }
        return selected.stream().map(this::entryFor).toList();
    }

    private KnowledgeEntry entryFor(RepoDocument doc) {
        KnowledgeStatus status = wiki.get(doc.path(), BRANCH)
                .map(stored -> doc.contentHash().equals(stored.commitHash()) ? KnowledgeStatus.CURRENT : KnowledgeStatus.OUTDATED)
                .orElse(KnowledgeStatus.NEW);
        return new KnowledgeEntry(doc.path(), doc.title(), doc.contentHash(), status);
    }
}
